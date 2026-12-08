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
            "빨간 차이 = 실제로 더 많이 달림. 한 건을 누르면 고치거나 지울 수 있어요.", 15f, color = Ui.GRAY))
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
        val fee = today.sumOf { it.fee ?: 0 }
        val ckm = today.sumOf { it.coupangKm ?: 0.0 }
        val rkm = today.sumOf { it.realKm }
        // 평균 원/km 는 금액과 거리가 둘 다 있는 건만으로 계산한다.
        val withFeeC = today.filter { it.fee != null && (it.coupangKm ?: 0.0) > 0 }
        val withFeeR = today.filter { it.fee != null && it.realKm > 0 }
        val avgC = CoreBridge.wonPerKm(withFeeC.sumOf { it.fee!! }, withFeeC.sumOf { it.coupangKm!! })
        val avgR = CoreBridge.wonPerKm(withFeeR.sumOf { it.fee!! }, withFeeR.sumOf { it.realKm })
        totalBox.text = "오늘 ${today.size}건 · ${TripRepo.won(fee)}원\n" +
            "쿠팡 거리 ${TripRepo.km(ckm)}km · 실제 ${TripRepo.km(rkm)}km\n" +
            "평균 원/km: 쿠팡 ${avgC?.let { TripRepo.won(it) } ?: "-"} · 실제 ${avgR?.let { TripRepo.won(it) } ?: "-"}"

        listBox.removeAllViews()
        if (all.isEmpty()) {
            listBox.addView(Ui.text(this, "\n아직 기록이 없어요. 쿠팡에서 콜을 수락하면 여기에 쌓여요.", 18f, color = Ui.GRAY))
            return
        }
        for (t in all.take(300)) {
            listBox.addView(Ui.gap(this, 10f))
            listBox.addView(tripCard(t))
        }
    }

    private fun tripCard(t: Trip): LinearLayout {
        val card = Ui.card(this, if (t.open) 0xFFFFF8E1.toInt() else 0xFFF1F3F4.toInt())
        val time = timeFmt.format(Date(t.startMs)) +
            (t.endMs?.let { " ~ " + hmFmt.format(Date(it)) } ?: "  🚗 진행 중")
        card.addView(Ui.text(this, time, 16f, color = Ui.GRAY))
        val where = listOfNotNull(
            t.orderNo?.let { "주문번호 $it" },
            t.storeName?.let { "🏪 $it" },
            t.pickupAddr?.let { "픽업: $it" },
            t.dropAddr?.let { "배달: $it" },
        )
        if (where.isNotEmpty()) card.addView(Ui.text(this, where.joinToString("\n"), 16f))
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
        return card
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
