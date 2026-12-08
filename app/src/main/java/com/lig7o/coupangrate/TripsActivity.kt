package com.lig7o.coupangrate

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 배달 기록: 건마다 금액·쿠팡거리·실제거리·차이·원/km, 오늘 합계, 고치기/지우기, CSV 보내기. */
class TripsActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: Store
    private lateinit var totalBox: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var search: EditText
    private val dayFmt = SimpleDateFormat("M월 d일 (E)", Locale.KOREA)
    private val timeFmt = SimpleDateFormat("M/d HH:mm", Locale.KOREA)
    private val hmFmt = SimpleDateFormat("HH:mm", Locale.KOREA)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val col = Ui.page(this)
        col.addView(Ui.text(this, "배달 기록", 26f, bold = true))
        totalBox = Ui.text(this, "", 19f)
        val totalCard = Ui.card(this, 0xFFE8F5E9.toInt())
        totalCard.addView(totalBox)
        col.addView(totalCard)
        col.addView(Ui.gap(this, 10f))
        col.addView(Ui.row(this,
            Ui.button(this, "CSV 보내기", Ui.GREEN, 18f) {
                val i = TripRepo.csvShareIntent(this)
                if (i == null) toast("아직 기록이 없어요") else startActivity(i)
            },
            Ui.button(this, "돌아가기", Ui.GRAY, 18f) { finish() },
        ))
        col.addView(Ui.text(this,
            "빨간 차이 = 실제로 더 많이 달림. 한 건을 누르면 고치거나 지울 수 있고, 길게 누르면 취소로 표시해요." +
                " 가게·주소·주문번호는 ${store.retentionDays}일 보관 뒤 저절로 지워져요.", 15f, color = Ui.GRAY))
        // 주소·주문번호·가게 이름으로 찾기
        search = Ui.field(this, "").apply {
            hint = "🔍 주소 · 주문번호 · 가게 이름으로 찾기"
            textSize = 20f
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) = refresh()
            })
        }
        col.addView(search)
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listBox)
    }

    override fun onResume() {
        super.onResume()
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        refresh()
    }

    override fun onPause() {
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == TripRepo.K_VERSION) refresh()
    }

    private fun refresh() {
        val all = TripRepo.all(this).sortedByDescending { it.startMs }
        val today = all.filter { it.startMs >= TripRepo.startOfToday() }
        // 취소된 주문은 금액 합계에서 빼고 따로 보여 준다.
        val fee = today.filter { !it.canceled }.sumOf { it.fee ?: 0 }
        val cxToday = today.filter { it.canceled }
        // 묶음은 같은 길을 함께 달리므로 거리는 묶음마다 한 번만 센다.
        val units = TripRepo.units(today)
        val ckm = units.sumOf { it.coupangKm ?: 0.0 }
        val rkm = units.sumOf { it.realKm }
        // 평균 원/km 는 금액과 거리가 둘 다 있는 건만으로 계산한다.
        val withFeeC = units.filter { it.fee != null && (it.coupangKm ?: 0.0) > 0 }
        val withFeeR = units.filter { it.fee != null && it.realKm > 0 }
        val avgC = CoreBridge.wonPerKm(withFeeC.sumOf { it.fee!! }, withFeeC.sumOf { it.coupangKm!! })
        val avgR = CoreBridge.wonPerKm(withFeeR.sumOf { it.fee!! }, withFeeR.sumOf { it.realKm })
        totalBox.text = "오늘 ${today.size - cxToday.size}건 · ${TripRepo.won(fee)}원\n" +
            (if (cxToday.isNotEmpty()) "취소 ${cxToday.size}건 (금액 ${TripRepo.won(cxToday.sumOf { it.fee ?: 0 })}원 빠짐)\n" else "") +
            "쿠팡 거리 ${TripRepo.km(ckm)}km · 실제 ${TripRepo.km(rkm)}km\n" +
            "평균 원/km: 쿠팡 ${avgC?.let { TripRepo.won(it) } ?: "-"} · 실제 ${avgR?.let { TripRepo.won(it) } ?: "-"}"

        listBox.removeAllViews()
        if (all.isEmpty()) {
            listBox.addView(Ui.text(this, "\n아직 기록이 없어요. 쿠팡에서 콜을 수락하면 여기에 쌓여요.", 18f, color = Ui.GRAY))
            return
        }
        val q = search.text.toString().trim()
        val shown = all.filter {
            com.lig7o.coupangrate.core.Retention.matches(q, it.pickupAddr, it.dropAddr, it.orderNo, it.storeName)
        }
        if (shown.isEmpty()) {
            listBox.addView(Ui.text(this, "\n'$q' 로 찾은 배달이 없어요.", 18f, color = Ui.GRAY))
            return
        }
        // 날짜별로 묶어서 보여 준다 (오늘 / 어제 / 날짜)
        var lastDay = ""
        var lastBundle: Long? = null
        for (t in shown.take(300)) {
            val day = dayLabel(t.startMs)
            if (day != lastDay) {
                lastDay = day
                lastBundle = null
                listBox.addView(Ui.gap(this, 16f))
                listBox.addView(Ui.text(this, "📅 $day", 22f, bold = true, color = Ui.BLUE))
            }
            if (t.bundleId != null && t.bundleId != lastBundle) {
                lastBundle = t.bundleId
                listBox.addView(Ui.gap(this, 10f))
                listBox.addView(bundleCard(all.filter { it.bundleId == t.bundleId }))
            }
            listBox.addView(Ui.gap(this, 8f))
            listBox.addView(tripCard(t))
        }
    }

    /** 묶음 머리 카드: 합계 금액·쿠팡 거리·실제 거리(같이 달린 길은 한 번만)·원/km. */
    private fun bundleCard(g: List<Trip>): LinearLayout {
        val card = Ui.card(this, 0xFFE3F2FD.toInt())
        val u = TripRepo.units(g).first()
        val open = g.any { it.open }
        card.addView(Ui.text(this, "📦 묶음 ${g.first().bundleSize ?: g.size}건" + (if (open) "  🚗 진행 중" else ""),
            21f, bold = true, color = Ui.BLUE))
        card.addView(Ui.text(this, "합계 " + (u.fee?.let { TripRepo.won(it) + "원" } ?: "?") +
            " · 쿠팡 ${u.coupangKm?.let { TripRepo.km(it) + "km" } ?: "?"} · 실제 ${TripRepo.km(u.realKm)}km", 20f, bold = true))
        CoreBridge.diff(u.coupangKm, u.realKm)?.let { (km, _) ->
            val sign = if (km > 0) "+" else ""
            card.addView(Ui.text(this, "차이 $sign${TripRepo.km(km)}km", 18f, bold = true,
                color = if (km > 0.05) Ui.RED else Ui.GREEN))
        }
        val wc = CoreBridge.wonPerKm(u.fee, u.coupangKm)
        val wr = CoreBridge.wonPerKm(u.fee, u.realKm)
        card.addView(Ui.text(this,
            "원/km: 쿠팡 기준 ${wc?.let { TripRepo.won(it) } ?: "-"} · 실제 기준 ${wr?.let { TripRepo.won(it) } ?: "-"}", 17f))
        card.addView(Ui.text(this, "같이 달린 길은 한 번만 셉니다. 아래는 주문별 가게·주소·주문번호.", 14f, color = Ui.GRAY))
        return card
    }

    private fun tripCard(t: Trip): LinearLayout {
        val card = Ui.card(this, if (t.open) 0xFFFFF8E1.toInt() else 0xFFF1F3F4.toInt())
        val time = hmFmt.format(Date(t.startMs)) +
            (t.endMs?.let { " ~ " + hmFmt.format(Date(it)) } ?: "  🚗 진행 중")
        card.addView(Ui.text(this, time, 20f, bold = true))
        if (t.canceled) {
            (card.background as? android.graphics.drawable.GradientDrawable)?.setColor(0xFFFFEBEE.toInt())
            card.addView(Ui.text(this, "❌ 취소 · ${t.cancelReason ?: "이유 모름"}" +
                (t.cancelMs?.let { " · " + hmFmt.format(Date(it)) } ?: "") + "  (수락률 영향 없음, 금액 합계에서 뺌)",
                17f, bold = true, color = Ui.RED))
        } else {
            t.endReason?.takeIf { it != "완료 화면" }?.let { card.addView(Ui.text(this, "(마감: $it)", 14f, color = Ui.GRAY)) }
        }
        // 배달 실수 확인용: 주문번호·가게·주소를 크게
        t.orderNo?.let { card.addView(Ui.text(this, "주문번호 $it", 24f, bold = true, color = Ui.RED)) }
        t.storeName?.let { card.addView(Ui.text(this, "🏪 $it", 20f, bold = true)) }
        t.pickupAddr?.let { card.addView(Ui.text(this, "픽업: $it", 19f)) }
        t.dropAddr?.let { card.addView(Ui.text(this, "배달: $it", 21f, bold = true)) }
        if (t.orderNo == null && t.storeName == null && t.pickupAddr == null && t.dropAddr == null &&
            com.lig7o.coupangrate.core.Retention.expired(t.startMs, System.currentTimeMillis(), store.retentionDays)) {
            card.addView(Ui.text(this, "(보관 기간이 지나 주소·주문번호는 지웠어요)", 15f, color = Ui.GRAY))
        }
        if (t.bundleId != null) {
            // 묶음의 한 건: 금액만 따로, 거리는 위 묶음 합계로 본다.
            card.addView(Ui.text(this, (t.fee?.let { TripRepo.won(it) + "원" } ?: "금액 ?") +
                " · 📦 묶음 ${t.bundleSize ?: "?"}건 중 하나 (거리는 위 묶음 합계)", 18f, bold = true))
            card.setOnClickListener { edit(t) }
            card.setOnLongClickListener { cancelDialog(t); true }
            return card
        }
        card.addView(Ui.text(this,
            (t.fee?.let { TripRepo.won(it) + "원" } ?: "금액 ?") +
                " · 쿠팡 ${t.coupangKm?.let { TripRepo.km(it) + "km" } ?: "?"}" +
                " · 실제 ${TripRepo.km(t.realKm)}km", 20f, bold = true))
        val d = CoreBridge.diff(t.coupangKm, t.realKm)
        if (d != null) {
            val (km, pct) = d
            val sign = if (km > 0) "+" else ""
            card.addView(Ui.text(this,
                "차이 $sign${TripRepo.km(km)}km" + (pct?.let { " ($sign${String.format(Locale.US, "%.0f", it)}%)" } ?: ""),
                18f, bold = true, color = if (km > 0.05) Ui.RED else Ui.GREEN))
        }
        val wc = CoreBridge.wonPerKm(t.fee, t.coupangKm)
        val wr = CoreBridge.wonPerKm(t.fee, t.realKm)
        card.addView(Ui.text(this,
            "원/km: 쿠팡 기준 ${wc?.let { TripRepo.won(it) } ?: "-"} · 실제 기준 ${wr?.let { TripRepo.won(it) } ?: "-"}", 17f))
        card.setOnClickListener { edit(t) }
        card.setOnLongClickListener { cancelDialog(t); true }
        return card
    }

    private fun dayLabel(ms: Long): String {
        val today = TripRepo.startOfToday()
        return when {
            ms >= today -> "오늘 · " + dayFmt.format(Date(ms))
            ms >= today - com.lig7o.coupangrate.core.Retention.DAY_MS -> "어제 · " + dayFmt.format(Date(ms))
            else -> dayFmt.format(Date(ms))
        }
    }

    /** 길게 누르면: 이 주문을 취소로 표시하거나 취소 표시를 뗀다. */
    private fun cancelDialog(t: Trip) {
        val cd = com.lig7o.coupangrate.core.CancelDetector
        val b = AlertDialog.Builder(this).setTitle(t.storeName ?: "이 배달")
        if (t.canceled) {
            b.setMessage("취소 표시를 뗄까요?")
                .setPositiveButton("취소 표시 떼기") { _, _ -> TripRepo.setCanceled(this, t.id, false, null) }
        } else {
            b.setItems(arrayOf("취소됨: " + cd.REASON_COOKING, "취소됨: " + cd.REASON_OTHER)) { _, i ->
                TripRepo.setCanceled(this, t.id, true, if (i == 0) cd.REASON_COOKING else cd.REASON_OTHER)
                toast("취소로 표시했어요 (수락률 영향 없음)")
            }
        }
        b.setNegativeButton("닫기", null).show()
    }

    private fun edit(t: Trip) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@TripsActivity, 20f)
            setPadding(p, p / 2, p, 0)
        }
        fun field(label: String, v: String, decimal: Boolean): EditText {
            box.addView(Ui.text(this, label, 17f))
            return Ui.number(this, v, decimal).also {
                if (!decimal) it.inputType = InputType.TYPE_CLASS_NUMBER
                box.addView(it)
            }
        }
        val fee = field("금액 (원)", t.fee?.toString() ?: "", false)
        val ckm = field("쿠팡 거리 (km)", t.coupangKm?.let { TripRepo.km(it) } ?: "", true)
        val rkm = field("실제 거리 (km)", TripRepo.km(t.realKm), true)
        val b = AlertDialog.Builder(this)
            .setTitle("기록 고치기")
            .setView(box)
            .setPositiveButton("저장") { _, _ ->
                TripRepo.update(this, t.copy(
                    fee = fee.text.toString().replace(",", "").trim().toIntOrNull(),
                    coupangKm = ckm.text.toString().replace(',', '.').trim().toDoubleOrNull(),
                    realKm = rkm.text.toString().replace(',', '.').trim().toDoubleOrNull() ?: t.realKm,
                ))
                toast("고쳤어요")
            }
            .setNeutralButton("지우기") { _, _ ->
                AlertDialog.Builder(this)
                    .setMessage("이 기록을 지울까요?")
                    .setPositiveButton("지우기") { _, _ ->
                        TripRepo.delete(this, t.id); LocationService.sync(this); toast("지웠어요")
                    }
                    .setNegativeButton("취소", null)
                    .show()
            }
            .setNegativeButton("취소", null)
        if (t.open) b.setTitle("기록 고치기 (진행 중 — 거리는 끝날 때 다시 계산돼요)")
        b.show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
