package com.lig7o.coupangrate

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.lig7o.coupangrate.core.OfferTracker

/**
 * 쿠팡이츠 배달파트너 앱 화면의 글자만 읽어서 OfferTracker 에 넘긴다.
 * 화면을 읽기만 하고 절대 대신 누르지 않는다 (performAction 을 쓰지 않는다).
 */
class RateAccessibilityService : AccessibilityService(),
    SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var store: Store
    private lateinit var overlay: Overlay
    private lateinit var tracker: OfferTracker
    private lateinit var autoStart: AutoStart
    private lateinit var parser: com.lig7o.coupangrate.core.OfferParser
    private var lastOffer: OfferSnapshot? = null
    private var lastLearnedOffer = ""
    private val handler = Handler(Looper.getMainLooper())
    /** 화면 글자 모으기는 무거워서(노드마다 시스템 호출) 따로 도는 스레드에서 한다. 멈춤(ANR) 방지. */
    private var readerThread: HandlerThread? = null
    private var reader: Handler? = null
    @Volatile private var pendingScreenPkg: String? = null
    private val screenTask = Runnable { collectInBackground() }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val on = getSystemService(PowerManager::class.java).isPowerSaveMode
            DiagLog.add(this@RateAccessibilityService, "절전 모드 " + if (on) "켜짐" else "꺼짐")
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        DiagLog.add(this, "세기 서비스 연결됨")
        installCrashLogger()
        try {
            store = Store(this)
            overlay = Overlay(this, store)
            autoStart = AutoStart(this, store) { overlay.notice(it) }
            buildTracker()
            readerThread = HandlerThread("screen-reader").also { it.start(); reader = Handler(it.looper) }
            store.prefs.registerOnSharedPreferenceChangeListener(this)
            // 끊겼다 다시 붙은 경우에도 표시와 GPS 를 원래대로 되살린다.
            updateOverlay()
            LocationService.sync(this)
            store.diag(Store.D_CONNECTED, clock() + " 연결됨")
            val f = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(powerReceiver, f, RECEIVER_NOT_EXPORTED)
            else registerReceiver(powerReceiver, f)
        } catch (t: Throwable) {
            DiagLog.error(this, "서비스 시작", t)
        }
    }

    /** 처리 못 한 오류로 앱이 죽으면 그 내용을 진단 기록에 남긴다. */
    private fun installCrashLogger() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        if (prev is CrashLogger) return
        Thread.setDefaultUncaughtExceptionHandler(CrashLogger(applicationContext, prev))
    }

    private class CrashLogger(val ctx: Context, val prev: Thread.UncaughtExceptionHandler?) :
        Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            DiagLog.error(ctx, "앱이 멈춤 (${t.name})", e)
            prev?.uncaughtException(t, e)
        }
    }

    private fun updateOverlay() {
        if (store.overlayOn && !store.paused) overlay.show() else overlay.hide()
    }

    private fun buildTracker() {
        tracker = OfferTracker(
            offerKeywords = Store.splitKeywords(store.offerKeywords),
            acceptKeywords = Store.splitKeywords(store.acceptKeywords),
            rejectKeywords = Store.splitKeywords(store.rejectKeywords),
            afterAcceptKeywords = Store.splitKeywords(store.afterAcceptKeywords),
            timeoutMs = store.timeoutSec * 1000L,
            onResult = { r -> handler.post { onResult(r) } },
        )
        parser = CoreBridge.parser(store)
    }

    private fun matches(text: String, keywords: String) =
        Store.splitKeywords(keywords).any { text.contains(it, ignoreCase = true) }

    /** OfferTracker 와 똑같은 기준으로 콜 화면인지 본다. */
    private fun offerVisible(texts: List<String>) = tracker.isOfferScreen(texts)

    private val diagLast = HashMap<String, Long>()

    /** 진단 값은 같은 칸을 3초에 한 번만 저장한다 (화면 바뀔 때마다 쓰면 무거움). */
    private fun diag(key: String, value: String, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - (diagLast[key] ?: 0L) < 3_000) return
        diagLast[key] = now
        store.diag(key, "${clock()} $value")
    }

    private fun clock() = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.KOREA)
        .format(java.util.Date())

    private fun onResult(r: OfferTracker.Result) {
        diag(Store.D_RESULT, when (r) {
            OfferTracker.Result.ACCEPT -> "수락으로 셈"
            OfferTracker.Result.REJECT -> "거절로 셈"
            OfferTracker.Result.TIMEOUT -> "시간 초과 거절로 셈"
            OfferTracker.Result.UNKNOWN -> "결과 모름 (안 셈)"
        }, force = true)
        if (store.learning) LearnLog.note(this, "자동 판정: " + when (r) {
            OfferTracker.Result.ACCEPT -> "수락"
            OfferTracker.Result.REJECT -> "거절"
            OfferTracker.Result.TIMEOUT -> "시간 초과(거절로 셈)"
            OfferTracker.Result.UNKNOWN -> "결과 모름(안 셈)"
        })
        if (store.paused) return
        if (r == OfferTracker.Result.UNKNOWN) {
            // 수락인지 거절인지 확실하지 않으면 세지 않는다. 틀리게 세는 것보다 낫다.
            lastOffer = null
            overlay.setOffer(null)
            if (store.autoCount) overlay.notice("콜 결과 못 읽음 · 안 셈", warn = true)
            return
        }
        val accept = r == OfferTracker.Result.ACCEPT
        val offer = lastOffer?.takeIf { SystemClock.elapsedRealtime() - it.timeMs < 3 * 60_000 }
        lastOffer = null
        overlay.setOffer(null)
        if (accept) {
            // 수락한 콜로 배달 기록 시작. 묶음 배달이 아니면 이전 기록은 마감.
            TripRepo.start(this, offer, closePrevious = !store.bundleMode)
            LocationService.sync(this)
        }
        if (!store.autoCount) return
        store.add(accept, auto = true)
        overlay.flash(accept)
    }

    private fun isTarget(pkg: String) = pkg == store.targetPackage

    /** 배우기 모드에서는 패키지 이름이 틀렸을 수도 있으니 coupang 이 들어간 앱은 다 기록한다. */
    private fun shouldLearn(pkg: String) =
        store.learning && (isTarget(pkg) || pkg.contains("coupang", ignoreCase = true))

    private var errorCount = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (!::store.isInitialized) return
        try {
            handleEvent(event)
        } catch (t: Throwable) {
            // 오류가 나도 서비스가 죽지 않게 잡고 기록만 한다 (기록이 넘치지 않게 50번까지).
            if (errorCount++ < 50) DiagLog.error(this, "화면 이벤트 처리", t)
        }
    }

    private fun handleEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        val target = isTarget(pkg)
        if (target) Health.lastEventMs = System.currentTimeMillis()
        // 누른 버튼 글자는 한 번만 읽는다.
        val clickText =
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && target) clickedText(event) else ""
        // 온/오프 감지는 멈춤 상태에서도 한다 (쿠팡에서 온 하면 자동 시작).
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) autoStart.onWindow(pkg)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && target) {
            if (store.paused && shouldLearn(pkg)) LearnLog.click(this, pkg, clickText.ifEmpty { "(글자 없음)" } + checkedNote(event))
            autoStart.onTargetClick(clickText, event)
        }
        if (store.paused) return
        val learn = shouldLearn(pkg)
        if (!target && pkg.contains("coupang", ignoreCase = true)) diag(Store.D_OTHER_PKG, pkg)
        if (!target && !learn) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val text = if (target) clickText else clickedText(event)
                if (learn) LearnLog.click(this, pkg, text.ifEmpty { "(글자 없음)" } + checkedNote(event))
                if (target) diag(Store.D_CLICK, text.ifEmpty { "(글자 없음)" }.take(60), force = true)
                if (target && text.isNotEmpty()) {
                    // 누르기 직전 화면 상태를 먼저 반영한 뒤 클릭을 넘긴다.
                    val p = pendingScreenPkg
                    if (p != null) {
                        reader?.removeCallbacks(screenTask)
                        pendingScreenPkg = null
                        collectTexts(p)?.let { processScreen(p, it, SystemClock.elapsedRealtime()) }
                    }
                    tracker.onClick(text, SystemClock.elapsedRealtime())
                    if (matches(text, store.doneKeywords)) onDelivered()
                }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // 화면이 바뀔 때마다 바로 읽으면 반쯤 그려진 화면을 볼 수 있어 잠깐 기다린다.
                // 이미 읽기가 예약돼 있으면 미루지 않는다: 지도·시계처럼 쉬지 않고 바뀌는 화면에서도
                // 0.3초마다는 꼭 읽게 (예전에는 계속 미뤄져 콜 화면을 못 읽을 수 있었다).
                val wasPending = pendingScreenPkg != null
                pendingScreenPkg = pkg
                if (!wasPending) reader?.postDelayed(screenTask, 300)
            }
        }
    }

    /** 스위치(온/오프 같은)를 눌렀으면 눌린 뒤 상태를 기록에 붙인다. */
    private fun checkedNote(event: AccessibilityEvent): String {
        val checkable = runCatching { event.source?.isCheckable == true }.getOrDefault(false)
        return if (!checkable) "" else if (event.isChecked) " [스위치 켜짐]" else " [스위치 꺼짐]"
    }

    /** 읽는 스레드에서: 화면 글자를 모은 뒤 처리는 메인 스레드로 넘긴다. */
    private fun collectInBackground() {
        val pkg = pendingScreenPkg ?: return
        pendingScreenPkg = null
        val now = SystemClock.elapsedRealtime()
        val texts = try {
            collectTexts(pkg)
        } catch (t: Throwable) {
            if (errorCount++ < 50) DiagLog.error(this, "화면 글자 읽기", t)
            null
        } ?: return
        handler.post {
            try {
                processScreen(pkg, texts, now)
            } catch (t: Throwable) {
                if (errorCount++ < 50) DiagLog.error(this, "화면 처리", t)
            }
        }
    }

    private fun collectTexts(pkg: String): List<String>? {
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != pkg) return null
        val texts = ArrayList<String>()
        collect(root, texts, 0)
        return texts
    }

    private fun processScreen(pkg: String, texts: List<String>, now: Long) {
        if (store.paused) return
        val snap = CoreBridge.parse(parser, texts, now)
        if (shouldLearn(pkg)) {
            LearnLog.screen(this, pkg, texts)
            // 금액·거리를 어떻게 읽었는지도 남긴다 (실제 쿠팡 글자 맞추기용).
            val read = "금액=${snap.fee ?: "-"} (글자: ${snap.rawFee ?: "-"}), " +
                "거리=${snap.distanceKm ?: "-"}km (글자: ${snap.rawDist ?: "-"}), " +
                "픽업=${snap.pickupKm ?: "-"} 배달=${snap.dropKm ?: "-"}, 콜화면=${offerVisible(texts)}"
            if ((snap.fee != null || snap.distanceKm != null) && read != lastLearnedOffer) {
                lastLearnedOffer = read
                LearnLog.note(this, "읽은 값: $read")
            }
        }
        if (!isTarget(pkg)) return
        diag(Store.D_SCREEN, "글자 ${texts.size}개")
        if (offerVisible(texts)) {
            diag(Store.D_OFFER, CoreBridge.offerLine(snap).ifEmpty { "금액 못 읽음" })
            if (snap.fee != null || snap.distanceKm != null) lastOffer = snap
            overlay.setOffer(lastOffer ?: snap)
        } else {
            overlay.setOffer(null)
        }
        tracker.onScreen(texts, now)
    }

    /** 쿠팡의 "배달 완료" 버튼을 누르면 가장 오래된 진행 중 배달을 마감한다. */
    private fun onDelivered() {
        val t = TripRepo.closeOldest(this) ?: return
        LocationService.sync(this)
        if (store.learning) LearnLog.note(this, "배달 완료 감지: 실제 ${TripRepo.km(t.realKm)}km")
        overlay.refreshTrip()
    }

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 40 || out.size > 400) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let {
            if (out.lastOrNull() != it) out += it
        }
        for (i in 0 until node.childCount) collect(node.getChild(i), out, depth + 1)
    }

    private fun clickedText(event: AccessibilityEvent): String {
        val fromEvent = event.text.joinToString(" ") { it.toString() }.trim()
        if (fromEvent.isNotEmpty()) return fromEvent
        event.contentDescription?.toString()?.trim()?.let { if (it.isNotEmpty()) return it }
        val list = ArrayList<String>()
        collect(event.source, list, 30)
        return list.joinToString(" ").take(200)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        when (key) {
            Store.K_OFFER_KW, Store.K_ACCEPT_KW, Store.K_REJECT_KW, Store.K_PACKAGE,
            Store.K_FEE_KW, Store.K_TOTAL_KW, Store.K_PICKUP_KW, Store.K_DROP_KW,
            Store.K_TIMEOUT, Store.K_AFTER_KW -> buildTracker()
            TripRepo.K_VERSION -> overlay.refreshTrip()
            Store.K_OVERLAY, Store.K_PAUSED -> {
                if (store.paused) {
                    reader?.removeCallbacks(screenTask)
                    pendingScreenPkg = null
                    buildTracker() // 반쯤 본 콜 상태를 버린다
                    lastOffer = null
                    overlay.setOffer(null)
                    TripRepo.closeAll(this) // 종료하면 GPS 도 멈춘다
                    autoStart.cancel()
                    if (store.shiftActive) store.shiftActive = false
                    store.lastStopMs = System.currentTimeMillis()
                }
                LocationService.sync(this)
                updateOverlay()
            }
            Store.K_EVENTS, Store.K_LW_ACCEPTED, Store.K_LW_RATE, Store.K_COMPACT -> overlay.refresh()
        }
    }

    override fun onInterrupt() {
        DiagLog.add(this, "세기 서비스 중단 신호(onInterrupt)")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        running = false
        DiagLog.add(this, "세기 서비스 끊김 (접근성 꺼짐 또는 폰이 멈춤)")
        if (::store.isInitialized) store.diag(Store.D_CONNECTED, clock() + " 끊김")
        return super.onUnbind(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_COMPLETE) DiagLog.add(this, "메모리 부족 신호 ($level)")
    }

    override fun onDestroy() {
        running = false
        DiagLog.add(this, "세기 서비스 종료(onDestroy)")
        handler.removeCallbacksAndMessages(null)
        readerThread?.quitSafely()
        runCatching { unregisterReceiver(powerReceiver) }
        if (::store.isInitialized) store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        if (::overlay.isInitialized) overlay.hide()
        if (::autoStart.isInitialized) autoStart.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
    }
}
