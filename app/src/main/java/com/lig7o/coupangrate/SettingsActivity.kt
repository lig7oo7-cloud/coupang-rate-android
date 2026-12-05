package com.lig7o.coupangrate

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast

/** 설치된 앱 목록에서 쿠팡이츠 배달파트너 앱을 찾는다. */
object Apps {
    data class App(val label: String, val pkg: String)

    fun launchable(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedWith(compareByDescending<App> { score(it) }.thenBy { it.label })
    }

    /** 쿠팡이츠 배달파트너 앱일 가능성 점수. 고객용 쿠팡·쿠팡이츠 앱은 낮게. */
    fun score(a: App): Int {
        var s = 0
        val l = a.label.replace(" ", "")
        if (a.pkg.contains("coupang", true) || l.contains("쿠팡")) s += 1
        if (l.contains("배달") || l.contains("파트너") || l.contains("쿠리어")) s += 2
        if (a.pkg.contains("courier", true) || a.pkg.contains("partner", true) ||
            a.pkg.contains("driver", true) || a.pkg.contains("rider", true) ||
            a.pkg.contains("delivery", true)) s += 2
        if (s < 1) return 0
        return s
    }

    /** 처음 한 번, 쿠팡 배달 앱으로 보이는 것이 깔려 있으면 그걸로 정한다. */
    fun guessTargetOnce(ctx: Context, store: Store) {
        if (store.prefs.getBoolean("package_guessed", false)) return
        store.prefs.edit().putBoolean("package_guessed", true).apply()
        val best = launchable(ctx).firstOrNull { score(it) >= 3 } ?: return
        store.targetPackage = best.pkg
    }
}

class SettingsActivity : Activity() {
    private lateinit var store: Store
    private lateinit var pkgText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val col = Ui.page(this)
        col.addView(Ui.text(this, "설정", 26f, bold = true))

        val pkgCard = Ui.card(this)
        pkgCard.addView(Ui.text(this, "읽을 쿠팡 앱", 21f, bold = true))
        pkgText = Ui.text(this, "", 17f)
        pkgCard.addView(pkgText)
        pkgCard.addView(Ui.button(this, "설치된 앱에서 고르기", Ui.BLUE, 19f) { pickApp() })
        col.addView(pkgCard)
        showPackage()

        col.addView(Ui.gap(this, 20f))
        val kw = Ui.card(this)
        kw.addView(Ui.text(this, "화면 글자 맞추기", 21f, bold = true))
        kw.addView(Ui.text(this, "여러 개는 쉼표(,)로 나눕니다. 보통은 고칠 필요 없어요.", 16f, color = Ui.GRAY))
        kw.addView(Ui.text(this, "콜이 왔을 때 화면에 보이는 글자", 17f))
        val offer = Ui.field(this, store.offerKeywords)
        kw.addView(offer)
        kw.addView(Ui.text(this, "수락 버튼 글자", 17f))
        val acc = Ui.field(this, store.acceptKeywords)
        kw.addView(acc)
        kw.addView(Ui.text(this, "거절 버튼 글자", 17f))
        val rej = Ui.field(this, store.rejectKeywords)
        kw.addView(rej)
        kw.addView(Ui.text(this, "금액 뒤에 붙는 글자 (예: 원)", 17f))
        val fee = Ui.field(this, store.feeKeywords)
        kw.addView(fee)
        kw.addView(Ui.text(this, "전체 거리 앞 글자 (예: 총)", 17f))
        val total = Ui.field(this, store.totalKeywords)
        kw.addView(total)
        kw.addView(Ui.text(this, "가게까지 거리 앞 글자", 17f))
        val pickup = Ui.field(this, store.pickupKeywords)
        kw.addView(pickup)
        kw.addView(Ui.text(this, "고객까지 거리 앞 글자", 17f))
        val drop = Ui.field(this, store.dropKeywords)
        kw.addView(drop)
        kw.addView(Ui.text(this, "배달 완료 버튼 글자", 17f))
        val done = Ui.field(this, store.doneKeywords)
        kw.addView(done)
        kw.addView(Ui.text(this, "수락하면 바로 나오는 화면 글자 (누름을 못 읽을 때 대신 씀)", 17f))
        val after = Ui.field(this, store.afterAcceptKeywords)
        kw.addView(after)
        kw.addView(Ui.text(this, "콜이 몇 초 넘게 떠 있다 사라지면 '시간 초과 거절'로 셀까요 (초)", 17f))
        val timeout = Ui.number(this, store.timeoutSec.toString(), decimal = false)
        kw.addView(timeout)
        kw.addView(Ui.row(this,
            Ui.button(this, "저장", Ui.GREEN, 19f) {
                store.offerKeywords = offer.text.toString()
                store.acceptKeywords = acc.text.toString()
                store.rejectKeywords = rej.text.toString()
                store.feeKeywords = fee.text.toString()
                store.totalKeywords = total.text.toString()
                store.pickupKeywords = pickup.text.toString()
                store.dropKeywords = drop.text.toString()
                store.doneKeywords = done.text.toString()
                store.afterAcceptKeywords = after.text.toString()
                timeout.text.toString().trim().toIntOrNull()?.takeIf { it in 3..120 }
                    ?.let { store.timeoutSec = it }
                toast("저장했어요")
            },
            Ui.button(this, "처음 값으로", Ui.GRAY, 19f) {
                offer.setText(Store.DEFAULT_OFFER_KW)
                acc.setText(Store.DEFAULT_ACCEPT_KW)
                rej.setText(Store.DEFAULT_REJECT_KW)
                fee.setText(Store.DEFAULT_FEE_KW)
                total.setText(Store.DEFAULT_TOTAL_KW)
                pickup.setText(Store.DEFAULT_PICKUP_KW)
                drop.setText(Store.DEFAULT_DROP_KW)
                done.setText(Store.DEFAULT_DONE_KW)
                timeout.setText("15")
                after.setText(Store.DEFAULT_AFTER_KW)
            },
        ))
        col.addView(kw)

        col.addView(Ui.gap(this, 20f))
        col.addView(Ui.text(this,
            "이 앱은 쿠팡 앱 화면의 글자를 읽기만 합니다. 버튼을 대신 누르지 않고, 읽은 내용과 위치를 인터넷으로 보내지 않습니다. 위치는 배달 중에만 폰 안에 기록합니다.",
            15f, color = Ui.GRAY))
        col.addView(Ui.gap(this, 14f))
        col.addView(Ui.button(this, "돌아가기", Ui.GRAY, 19f) { finish() })
    }

    private fun showPackage() {
        val p = store.targetPackage
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
        }.getOrNull()
        pkgText.text = if (label != null) "✅ $label\n($p)" else "⚠ 이 폰에서 찾지 못한 앱\n($p)\n아래 버튼으로 골라 주세요."
    }

    private fun pickApp() {
        val apps = Apps.launchable(this)
        val names = apps.map { (if (Apps.score(it) >= 1) "★ " else "") + it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("쿠팡이츠 배달파트너 앱을 고르세요")
            .setItems(names) { _, i ->
                store.targetPackage = apps[i].pkg
                showPackage()
                toast("${apps[i].label} 을(를) 읽습니다")
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
