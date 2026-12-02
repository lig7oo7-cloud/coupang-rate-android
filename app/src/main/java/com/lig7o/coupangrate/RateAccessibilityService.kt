package com.lig7o.coupangrate

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.Handler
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
    private val handler = Handler(Looper.getMainLooper())
    private var pendingScreenPkg: String? = null
    private val screenTask = Runnable { readScreen() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        store = Store(this)
        overlay = Overlay(this, store)
        buildTracker()
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        updateOverlay()
    }

    private fun updateOverlay() {
        if (store.overlayOn && !store.paused) overlay.show() else overlay.hide()
    }

    private fun buildTracker() {
        tracker = OfferTracker(
            offerKeywords = Store.splitKeywords(store.offerKeywords),
            acceptKeywords = Store.splitKeywords(store.acceptKeywords),
            rejectKeywords = Store.splitKeywords(store.rejectKeywords),
            onResult = { r -> handler.post { onResult(r) } },
        )
    }

    private fun onResult(r: OfferTracker.Result) {
        val accept = r == OfferTracker.Result.ACCEPT
        if (store.learning) LearnLog.note(this, "자동으로 셈: ${if (accept) "수락" else "거절"}")
        if (!store.autoCount || store.paused) return
        store.add(accept, auto = true)
        overlay.flash(accept)
    }

    private fun isTarget(pkg: String) = pkg == store.targetPackage

    /** 배우기 모드에서는 패키지 이름이 틀렸을 수도 있으니 coupang 이 들어간 앱은 다 기록한다. */
    private fun shouldLearn(pkg: String) =
        store.learning && (isTarget(pkg) || pkg.contains("coupang", ignoreCase = true))

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (store.paused) return
        val target = isTarget(pkg)
        val learn = shouldLearn(pkg)
        if (!target && !learn) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val text = clickedText(event)
                if (learn) LearnLog.click(this, pkg, text.ifEmpty { "(글자 없음)" })
                if (target && text.isNotEmpty()) {
                    // 누르기 직전 화면 상태를 먼저 반영한 뒤 클릭을 넘긴다.
                    if (pendingScreenPkg != null) {
                        handler.removeCallbacks(screenTask)
                        readScreen()
                    }
                    tracker.onClick(text, SystemClock.elapsedRealtime())
                }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // 화면이 바뀔 때마다 바로 읽으면 반쯤 그려진 화면을 볼 수 있어 잠깐 기다린다.
                pendingScreenPkg = pkg
                handler.removeCallbacks(screenTask)
                handler.postDelayed(screenTask, 250)
            }
        }
    }

    private fun readScreen() {
        val pkg = pendingScreenPkg ?: return
        pendingScreenPkg = null
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val texts = ArrayList<String>()
        collect(root, texts, 0)
        if (shouldLearn(pkg)) LearnLog.screen(this, pkg, texts)
        if (isTarget(pkg)) tracker.onScreen(texts, SystemClock.elapsedRealtime())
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
            Store.K_OFFER_KW, Store.K_ACCEPT_KW, Store.K_REJECT_KW, Store.K_PACKAGE -> buildTracker()
            Store.K_OVERLAY, Store.K_PAUSED -> {
                if (store.paused) {
                    handler.removeCallbacks(screenTask)
                    pendingScreenPkg = null
                    buildTracker() // 반쯤 본 콜 상태를 버린다
                }
                updateOverlay()
            }
            Store.K_EVENTS, Store.K_LW_ACCEPTED, Store.K_LW_RATE, Store.K_COMPACT -> overlay.refresh()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        if (::store.isInitialized) store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
    }
}
