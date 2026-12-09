package com.lig7o.coupangrate

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** 홈 탭: 스크롤 없이 한 화면에 수락률·오늘 숫자·수락/거절 버튼. */
class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: Store
    private lateinit var statePill: TextView
    private lateinit var rateText: TextView
    private lateinit var rateBar: RateBar
    private lateinit var weeksText: TextView
    private lateinit var detailText: TextView
    private lateinit var statA: TextView
    private lateinit var statR: TextView
    private lateinit var statC: TextView
    private lateinit var earnText: TextView
    private lateinit var earnSub: TextView
    private lateinit var pointText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        store.migrateKeywords()
        Apps.guessTargetOnce(this, store)
        val col = Ui.tabPage(this, Ui.Tab.HOME)

        statePill = Ui.pill(this, "", Ui.GREEN, 0xFFE8F5E9.toInt())
        statePill.setOnClickListener { Ui.go(this, Ui.Tab.SETTINGS) }
        val exit = Ui.pill(this, "⏻ 종료", Ui.SUB, 0xFFE5E7EB.toInt())
        exit.setOnClickListener {
            AlertDialog.Builder(this).setMessage("세기를 멈추고 떠 있는 표시를 숨길까요?\n센 기록은 그대로 남아요.")
                .setPositiveButton("종료") { _, _ -> exitApp() }.setNegativeButton("취소", null).show()
        }
        col.addView(Ui.header(this, "쿠팡 수락률", statePill, exit))

        // ① 수락률 카드 (남는 높이를 이 카드가 차지)
        val rc = Ui.whiteCard(this).apply { gravity = Gravity.CENTER_VERTICAL }
        rc.addView(Ui.text(this, "2주 합산 수락률", 15f, color = Ui.SUB).apply { setPadding(0, 0, 0, 0) })
        rateText = Ui.text(this, "", 60f, bold = true, color = Ui.GREEN).apply { setPadding(0, 0, 0, 0) }
        rc.addView(rateText)
        rateBar = RateBar(this)
        rc.addView(rateBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 10f)))
        weeksText = Ui.text(this, "", 14f, color = Ui.SUB)
        rc.addView(weeksText)
        detailText = Ui.text(this, "", 17f, color = Ui.INK)
        rc.addView(detailText)
        col.addView(rc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ② 오늘 숫자 3칸
        col.addView(Ui.gap(this, 10f))
        val a = Ui.stat(this, "오늘 수락", "0", Ui.GREEN)
        val r = Ui.stat(this, "오늘 거절", "0", Ui.RED)
        val c = Ui.stat(this, "이번주 취소", "0", Ui.ORANGE)
        statA = a.getChildAt(1) as TextView; statR = r.getChildAt(1) as TextView; statC = c.getChildAt(1) as TextView
        c.setOnClickListener { Ui.go(this, Ui.Tab.TRIPS) }
        col.addView(Ui.row(this, a, r, c))

        // ③ 오늘 배달 (누르면 배달 기록)
        col.addView(Ui.gap(this, 10f))
        val ec = Ui.whiteCard(this)
        ec.addView(Ui.text(this, "오늘 배달  ›", 14f, color = Ui.SUB).apply { setPadding(0, 0, 0, 0) })
        earnText = Ui.text(this, "", 26f, bold = true, color = Ui.INK).apply { setPadding(0, Ui.dp(this@MainActivity, 2f), 0, 0) }
        ec.addView(earnText)
        earnSub = Ui.text(this, "", 14f, color = Ui.SUB).apply { setPadding(0, 0, 0, 0) }
        ec.addView(earnSub)
        pointText = Ui.text(this, "", 14f, color = Ui.BLUE).apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, 0) }
        pointText.setOnClickListener { showPoints() }
        ec.addView(pointText)
        ec.setOnClickListener { Ui.go(this, Ui.Tab.TRIPS) }
        col.addView(ec)

        // ④ 직접 세기 버튼
        col.addView(Ui.gap(this, 10f))
        col.addView(Ui.row(this,
            Ui.button(this, "수락 +1", Ui.GREEN, 20f) { store.add(true, auto = false) },
            Ui.button(this, "거절 +1", Ui.RED, 20f) { store.add(false, auto = false) },
            Ui.button(this, "↶ 되돌리기", Ui.GRAY, 18f) {
                val e = store.undo()
                toast(if (e == null) "지울 것이 없어요" else "${if (e.accept) "수락" else "거절"} 1건을 지웠어요")
            },
        ))
    }

    /** 접근성 설정은 그대로 두고, 세기만 멈추고 표시를 숨긴 뒤 화면을 닫는다. */
    private fun exitApp() {
        store.paused = true
        TripRepo.closeAll(this) // GPS 도 멈춘다
        LocationService.sync(this)
        toast("종료했어요. 다시 쓰려면 앱 아이콘을 누르세요")
        finishAndRemoveTask()
    }

    override fun onResume() {
        super.onResume()
        // 앱을 열 때마다 보관 기간이 지난 화면 배우기·진단 기록을 정리한다 (배달 기록은 안 지움).
        Cleanup.run(this)
        // 주가 바뀐 뒤 처음 열면 한 번 안내 (앱이 자동으로 넘긴 지난주 숫자는 앱 깔기 전 몫이 빠져 틀릴 수 있다).
        store.rolloverIfNeeded()
        if (store.prefs.getBoolean(Store.K_WEEK_NOTICE, false)) {
            store.prefs.edit().putBoolean(Store.K_WEEK_NOTICE, false).apply()
            AlertDialog.Builder(this)
                .setTitle("새 주가 시작됐어요")
                .setMessage("쿠팡 수락률을 넣어 맞춰 주세요.\n\n[수락률 맞추기] 탭의 '② 주 시작 맞추기'에 지난주 수락 건수와 " +
                    "지금 쿠팡에 보이는 수락률을 넣고 [주 시작 맞추기]를 누르면 돼요.")
                .setPositiveButton("맞추러 가기") { _, _ -> Ui.go(this, Ui.Tab.CALIB) }
                .setNegativeButton("나중에", null)
                .show()
        }
        // 앱을 열면 자동으로 다시 시작한다.
        if (store.paused) store.paused = false
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        refresh()
        // 앱을 열면 서비스가 막 다시 붙는 중일 수 있어 잠시 뒤 한 번 더 점검한다.
        rateText.postDelayed({ if (!isFinishing) refresh() }, 1500)
    }

    override fun onPause() {
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) = refresh()

    private fun refresh() {
        val (st, ok) = when {
            store.paused -> "⏸ 멈춤" to false
            !Health.settingsOn(this) -> "⚠ 접근성 꺼짐" to false
            !Health.connected() -> "⚠ 세기 멈춤" to false
            !store.autoCount -> "⏸ 자동 꺼둠" to false
            else -> "● 세는 중" to true
        }
        statePill.text = st
        statePill.setTextColor(if (ok) Ui.GREEN else Ui.RED)
        (statePill.background as? android.graphics.drawable.GradientDrawable)
            ?.setColor(if (ok) 0xFFE8F5E9.toInt() else 0xFFFFEBEE.toInt())

        val r = store.result()
        rateText.text = "${Store.pct(r.rate)}%"
        rateText.setTextColor(when { r.rate >= 90 -> Ui.GREEN; r.rate >= 80 -> Ui.ORANGE; else -> Ui.RED })
        rateBar.set(r.rate)
        val lw = store.lastWeekCounts
        val tw = store.thisWeekCounts()
        val seen = store.prefs.getString("coupang_seen", null)
        weeksText.text = "지난주 ${lw.rateText()} · 이번주 ${tw.rateText()} (수락/받은 콜)" +
            (seen?.let { "\n쿠팡 화면: $it" } ?: "")
        val lines = mutableListOf<String>()
        if (r.acceptsToNextPercent != null) lines += "▲ 수락 ${r.acceptsToNextPercent}건 더 → ${r.nextTarget}%"
        if (r.rejectsToDropPercent != null) lines += "▼ 거절 ${r.rejectsToDropPercent}건 → ${r.dropTarget}%"
        lines += "한 번 수락 ${signed(r.ifAccept)} · 거절 ${signed(r.ifReject)}"
        detailText.text = lines.joinToString("\n")

        val (ta, tr) = store.todayCounts()
        statA.text = "${ta}건"; statR.text = "${tr}건"
        val week = TripRepo.all(this).filter { it.startMs >= store.weekStartMs() }
        statC.text = "${week.count { it.canceled }}건"

        val today = TripRepo.all(this).filter { it.startMs >= TripRepo.startOfToday() }
        val done = today.filter { !it.canceled }
        val fee = done.sumOf { it.fee ?: 0 }
        val units = TripRepo.units(today)
        val rkm = units.sumOf { it.realKm }
        earnText.text = "${done.size}건 · ${TripRepo.won(fee)}원"
        val wr = CoreBridge.wonPerKm(units.filter { it.fee != null }.sumOf { it.fee!! }, rkm)
        earnSub.text = "실제 ${TripRepo.km(rkm)}km" + (wr?.let { " · ${TripRepo.won(it)}원/km" } ?: "") +
            (if (today.any { it.open }) " · 🚗 배달 중" else "")
        val pt = PointRepo.latest(this)
        pointText.text = if (pt == null) "포인트: 쿠팡 '리워드 프로그램' 탭을 한 번 열면 읽어요" else {
            val ch = PointRepo.todayChange(this)
            "포인트 ${TripRepo.won(pt.value)}P" + (ch?.let { " (오늘 " + (if (it >= 0) "+" else "") + TripRepo.won(it) + ")" } ?: "") + "  ›"
        }
    }

    private fun signed(v: Double) = (if (v >= 0) "+" else "") + String.format(java.util.Locale.US, "%.2f", v) + "%p"

    /** 포인트 기록 목록 (최근 것부터). */
    private fun showPoints() {
        val list = PointRepo.all(this).asReversed()
        if (list.isEmpty()) { toast("아직 포인트 기록이 없어요"); return }
        val f = java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.KOREA)
        val lines = list.take(200).mapIndexed { i, p ->
            val prev = list.getOrNull(i + 1)
            val ch = prev?.let { p.value - it.value }?.takeIf { it != 0 }
                ?.let { "  (" + (if (it > 0) "+" else "") + TripRepo.won(it) + ")" } ?: ""
            f.format(java.util.Date(p.timeMs)) + "  " + TripRepo.won(p.value) + "P" + ch
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("포인트 기록").setItems(lines, null)
            .setPositiveButton("닫기", null).show()
    }

    /** 이번주 취소 건수와 완료율(참고): 취소는 수락률에 영향 없음, 완료율 = (주문 - 취소) / 주문. */
    private fun weekCancelLine(): String {
        val from = store.weekStartMs()
        val week = TripRepo.all(this).filter { it.startMs >= from }
        if (week.isEmpty()) return ""
        val cx = week.count { it.canceled }
        val done = com.lig7o.coupangrate.core.CancelDetector.completionRate(week.size, cx)
        return "\n이번주 취소 ${cx}건 (수락률 영향 없음)" +
            (done?.let { " · 완료율(참고) ${Store.pct(it)}%" } ?: "")
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

/** 수락률 막대: 회색 바탕에 지금 수락률만큼 색칠, 90% 자리에 눈금. */
class RateBar(ctx: android.content.Context) : View(ctx) {
    private var rate = 0.0
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.LINE }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.INK }
    fun set(r: Double) { rate = r; invalidate() }
    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val w = width.toFloat()
        c.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, bg)
        fg.color = when { rate >= 90 -> Ui.GREEN; rate >= 80 -> Ui.ORANGE; else -> Ui.RED }
        val fw = (w * rate / 100).toFloat().coerceIn(0f, w)
        if (fw > 0) c.drawRoundRect(RectF(0f, 0f, fw.coerceAtLeast(h), h), h / 2, h / 2, fg)
        val x = w * 0.9f
        c.drawRect(x - 1.5f, 0f, x + 1.5f, h, mark)
    }
}
