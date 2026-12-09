package com.lig7o.coupangrate

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var store: Store
    private lateinit var rateText: TextView
    private lateinit var detailText: TextView
    private lateinit var todayText: TextView
    private lateinit var stepsBox: LinearLayout
    private lateinit var stateText: TextView
    private lateinit var learnText: TextView
    private lateinit var learnBtn: android.widget.Button
    private lateinit var pointText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        store.migrateKeywords()
        Apps.guessTargetOnce(this, store)
        val col = Ui.page(this)

        stateText = Ui.text(this, "", 20f, bold = true)
        col.addView(stateText)
        col.addView(Ui.text(this, "쿠팡 수락률", 22f, bold = true, color = Ui.GRAY))
        rateText = Ui.text(this, "", 56f, bold = true, color = Ui.GREEN)
        col.addView(rateText)
        detailText = Ui.text(this, "", 20f)
        col.addView(detailText)
        todayText = Ui.text(this, "", 20f, bold = true)
        col.addView(todayText)
        pointText = Ui.text(this, "", 18f, color = Ui.BLUE)
        pointText.setOnClickListener { showPoints() }
        col.addView(pointText)
        col.addView(Ui.gap(this))

        col.addView(Ui.row(this,
            Ui.button(this, "수락 +1", Ui.GREEN, 24f) { store.add(true, auto = false) },
            Ui.button(this, "거절 +1", Ui.RED, 24f) { store.add(false, auto = false) },
        ))
        col.addView(Ui.gap(this, 10f))
        col.addView(Ui.button(this, "↶ 되돌리기 (마지막 1건 지우기)", Ui.GRAY, 20f) {
            val e = store.undo()
            toast(if (e == null) "지울 것이 없어요" else "${if (e.accept) "수락" else "거절"} 1건을 지웠어요")
        })

        col.addView(Ui.gap(this, 10f))
        col.addView(Ui.button(this, "🚗 배달 기록 (금액 · 거리)", Ui.BLUE, 20f) {
            startActivity(Intent(this, TripsActivity::class.java))
        })

        // 2주 합산 기준 (지난주 + 이번주)
        col.addView(Ui.gap(this, 24f))
        val base = Ui.card(this)
        base.addView(Ui.text(this, "수락률 계산 (지난주 + 이번주 합산)", 22f, bold = true))
        base.addView(Ui.text(this,
            "쿠팡은 직전 2주를 합쳐서 본다고 알려져 있어요 (공식 문서는 아니고 보도·블로그 기준). " +
                "그래서 (지난주 수락 + 이번주 수락) ÷ (지난주 받은 콜 + 이번주 받은 콜)로 계산해요. " +
                "주가 바뀌면 이번주가 저절로 지난주로 넘어가요.", 16f, color = Ui.GRAY))

        base.addView(Ui.text(this, "① 쿠팡 앱 숫자로 맞추기 (제일 쉬움)", 19f, bold = true))
        base.addView(Ui.text(this, "쿠팡 앱에 보이는 지금 수락률 (%)", 18f))
        val nowRate = Ui.number(this, Store.pct(store.result().rate), decimal = true)
        base.addView(nowRate)
        base.addView(Ui.button(this, "이 숫자로 맞추기", Ui.GREEN) {
            val r = nowRate.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (r == null || r <= 0 || r > 100) {
                toast("수락률은 1~100 사이로 넣어 주세요")
            } else {
                store.calibrate(r)
                toast("${Store.pct(r)}%로 맞췄어요")
            }
        })

        base.addView(Ui.gap(this, 16f))
        base.addView(Ui.text(this, "② 주 시작 맞추기 (수요일, 첫 콜 전에)", 19f, bold = true))
        base.addView(Ui.text(this,
            "주가 바뀌고 아직 한 건도 안 했을 때 쿠팡에 보이는 수락률은 지난주 수락률이에요. " +
                "지난주 수락 건수와 지금 쿠팡 수락률을 넣으면 지난주 받은 콜을 계산해 넣어요.", 15f, color = Ui.GRAY))
        base.addView(Ui.text(this, "지난주 수락 건수", 17f))
        val wsA = Ui.number(this, store.lastWeekCounts.accepted.toString(), decimal = false)
        base.addView(wsA)
        base.addView(Ui.text(this, "지금 쿠팡에 보이는 수락률 (%)", 17f))
        val wsR = Ui.number(this, "", decimal = true)
        base.addView(wsR)
        base.addView(Ui.button(this, "주 시작 맞추기", Ui.GREEN) {
            val a = wsA.text.toString().trim().toIntOrNull()
            val r = wsR.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (a == null || a <= 0 || r == null || r <= 0 || r > 100) {
                toast("지난주 수락 건수와 수락률(1~100)을 넣어 주세요")
            } else {
                store.setWeekStart(a, r)
                val lw = store.lastWeekCounts
                toast("지난주 ${lw.accepted}/${lw.offered}로 맞췄어요")
                recreate()
            }
        })

        base.addView(Ui.gap(this, 16f))
        base.addView(Ui.text(this, "③ 건수 직접 넣기", 19f, bold = true))
        val lw = store.lastWeekCounts
        val tb = store.thisWeekBase
        fun numField(label: String, v: Int): android.widget.EditText {
            base.addView(Ui.text(this, label, 17f))
            return Ui.number(this, v.toString(), decimal = false).also { base.addView(it) }
        }
        val lwA = numField("지난주 수락 건수", lw.accepted)
        val lwR = numField("지난주 거절 건수 (모르면 아래 수락률로 계산)", lw.rejected)
        base.addView(Ui.text(this, "지난주 수락률 (%) — 거절 건수를 모를 때만", 17f))
        val lwRate = Ui.number(this, "", decimal = true)
        base.addView(lwRate)
        val tbA = numField("이번주, 이 앱이 세기 전에 이미 한 수락", tb.accepted)
        val tbR = numField("이번주, 이 앱이 세기 전에 이미 한 거절", tb.rejected)
        base.addView(Ui.button(this, "건수 저장", Ui.BLUE) {
            val a = lwA.text.toString().trim().toIntOrNull()
            val rate = lwRate.text.toString().trim().replace(',', '.').toDoubleOrNull()
            val r = if (rate != null && a != null) com.lig7o.coupangrate.core.WeekCalc.rejectsFromRate(a, rate)
                else lwR.text.toString().trim().toIntOrNull()
            val ba = tbA.text.toString().trim().toIntOrNull()
            val br = tbR.text.toString().trim().toIntOrNull()
            if (a == null || r == null || ba == null || br == null || a < 0 || r < 0 || ba < 0 || br < 0) {
                toast("숫자를 다시 확인해 주세요")
            } else {
                store.lastWeekCounts = com.lig7o.coupangrate.core.WeekCalc.Counts(a, r)
                store.thisWeekBase = com.lig7o.coupangrate.core.WeekCalc.Counts(ba, br)
                toast("저장했어요 (지난주 $a/${a + r})")
                recreate()
            }
        })

        base.addView(Ui.gap(this, 16f))
        val days = arrayOf("일요일", "월요일", "화요일", "수요일", "목요일", "금요일", "토요일")
        base.addView(Ui.button(this, "한 주 시작: ${days[store.weekStartDay - 1]} 0시 (바꾸기)", Ui.GRAY, 17f) {
            AlertDialog.Builder(this).setTitle("한 주가 시작하는 요일")
                .setItems(days) { _, i -> store.weekStartDay = i + 1; toast("${days[i]} 0시로 바꿨어요"); recreate() }
                .setNegativeButton("취소", null).show()
        })
        base.addView(CheckBox(this).apply {
            text = "묶음 콜(주문 여러 건)을 주문 수만큼 세기 (끄면 콜 1번 = 1건)"
            textSize = 16f
            isChecked = store.bundleCountsEach
            setOnCheckedChangeListener { _, c -> store.bundleCountsEach = c }
        })
        col.addView(base)

        // 자동으로 세기 준비
        col.addView(Ui.gap(this, 24f))
        stepsBox = Ui.card(this, 0xFFFFF8E1.toInt())
        col.addView(stepsBox)

        // 화면 배우기
        col.addView(Ui.gap(this, 24f))
        val learn = Ui.card(this)
        learn.addView(Ui.text(this, "화면 배우기", 22f, bold = true))
        learn.addView(Ui.text(this,
            "켜 두고 쿠팡 앱으로 콜을 몇 번 받으면, 화면에 나온 글자와 누른 버튼 글자가 기록됩니다. " +
                "[기록 보내기]로 보내 주시면 자동 세기를 더 정확하게 맞춥니다. " +
                    "(콜 앞뒤 화면과 판정 근거는 배우기를 꺼 둬도 기록돼요)", 17f))
        learnText = Ui.text(this, "", 17f, color = Ui.GRAY)
        learn.addView(learnText)
        learnBtn = Ui.button(this, "", Ui.BLUE) { store.learning = !store.learning }
        learn.addView(learnBtn)
        learn.addView(Ui.gap(this, 8f))
        learn.addView(Ui.row(this,
            Ui.button(this, "기록 보내기", Ui.GREEN, 18f) {
                DiagLog.confirmAndShare(this)
            },
            Ui.button(this, "기록 지우기", Ui.GRAY, 18f) {
                LearnLog.clear(this); toast("기록을 지웠어요"); refresh()
            },
        ))
        col.addView(learn)

        col.addView(Ui.gap(this, 24f))
        col.addView(Ui.button(this, "설정 (쿠팡 앱 고르기 · 글자 맞추기)", Ui.GRAY, 18f) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        col.addView(Ui.gap(this, 24f))
        col.addView(Ui.button(this, "앱 종료", Ui.RED, 24f) { exitApp() })
        col.addView(Ui.text(this,
            "종료하면 세기를 멈추고 떠 있는 표시를 숨깁니다. 센 기록은 그대로 남아요. " +
                "앱 아이콘을 다시 누르거나 쿠팡에서 온(운행 시작)을 하면 저절로 다시 셉니다.", 16f, color = Ui.GRAY))
        col.addView(Ui.gap(this, 30f))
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
                .setMessage("쿠팡 수락률을 넣어 맞춰 주세요.\n\n아래 '② 주 시작 맞추기'에 지난주 수락 건수와 " +
                    "지금 쿠팡에 보이는 수락률을 넣고 [주 시작 맞추기]를 누르면 돼요.")
                .setPositiveButton("알겠어요", null)
                .show()
        }
        // 앱을 열면 자동으로 다시 시작한다.
        if (store.paused) store.paused = false
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        refresh()
        // 앱을 열면 서비스가 막 다시 붙는 중일 수 있어 잠시 뒤 한 번 더 점검한다.
        stateText.postDelayed({ if (!isFinishing) refresh() }, 1500)
    }

    override fun onPause() {
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) = refresh()

    private fun refresh() {
        stateText.text = when {
            store.paused -> "⏸ 멈춤"
            !Health.settingsOn(this) -> "⚠ 접근성이 꺼졌어요 (아래 '자동으로 세기 준비' 보기)"
            !Health.connected() -> "⚠ 켜져 있는데 멈췄어요 (아래 '자동으로 세기 준비' 보기)"
            !store.autoCount -> "⏸ 자동 세기 꺼둠 (직접 누르기만)"
            else -> "● 세는 중"
        }
        stateText.setTextColor(if (stateText.text.startsWith("●")) Ui.GREEN else Ui.RED)
        val r = store.result()
        rateText.text = "${Store.pct(r.rate)}%"
        val lines = mutableListOf<String>()
        if (r.acceptsToNextPercent != null) lines += "수락 ${r.acceptsToNextPercent}건 더 → ${r.nextTarget}%"
        if (r.rejectsToDropPercent != null) lines += "거절 ${r.rejectsToDropPercent}건 → ${r.dropTarget}%로 내려감"
        lines += "한 번 수락하면 ${signed(r.ifAccept)}, 거절하면 ${signed(r.ifReject)}"
        detailText.text = lines.joinToString("\n")
        val pt = PointRepo.latest(this)
        pointText.text = if (pt == null) "포인트: 아직 못 읽음 (쿠팡 앱 '리워드 프로그램' 탭을 한 번 열어 주세요)" else {
            val ch = PointRepo.todayChange(this)
            "최근 포인트 ${TripRepo.won(pt.value)}P (" +
                java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.KOREA).format(java.util.Date(pt.timeMs)) + ")" +
                (ch?.let { "\n오늘 변화 " + (if (it >= 0) "+" else "") + TripRepo.won(it) + "P" } ?: "")
        }
        val (ta, tr) = store.todayCounts()
        val lw = store.lastWeekCounts
        val tw = store.thisWeekCounts()
        val seen = store.prefs.getString("coupang_seen", null)
        todayText.text = "오늘: 수락 ${ta}건 · 거절 ${tr}건\n" +
            "지난주 ${lw.rateText()} · 이번주 ${tw.rateText()} · 2주 합산 ${Store.pct(r.rate)}%\n" +
            "(수락/받은 콜)" + (seen?.let { "\n쿠팡 화면: $it" } ?: "") + weekCancelLine()

        learnBtn.text = if (store.learning) "배우기 끄기" else "배우기 켜기"
        val kb = LearnLog.size(this) / 1024
        learnText.text = (if (store.learning) "● 지금 기록하는 중" else "○ 꺼져 있음") + " · 기록 ${kb}KB"
        buildSteps()
    }

    private fun signed(v: Double) = (if (v >= 0) "+" else "") + String.format(java.util.Locale.US, "%.2f", v) + "%p"

    private fun buildSteps() {
        val s = stepsBox
        s.removeAllViews()
        s.addView(Ui.text(this, "자동으로 세기 준비", 22f, bold = true))
        val on = Health.settingsOn(this)
        if (on && !Health.connected()) {
            // 삼성: 절전·초절전 뒤에 설정은 켜져 있는데 서비스가 끊긴 상태가 흔하다.
            s.addView(Ui.text(this,
                "⚠ 접근성은 켜져 있는데 세기가 멈췄어요." + "\n" +
                    "[바로 가기]를 누르고 '수락률 자동계산' 스위치를 한 번 껐다가 다시 켜 주세요.", 19f, color = Ui.RED))
            s.addView(Ui.button(this, "바로 가기", Ui.BLUE) { Health.openAccessibility(this, detail = true) })
            addDiagnosis(s)
        } else if (on) {
            s.addView(Ui.text(this, "✅ 접근성 켜져 있고 세기 서비스 작동 중", 19f, color = Ui.GREEN))
            addDiagnosis(s)
        } else {
            s.addView(Ui.text(this,
                "⚠ 접근성이 꺼졌어요. (초절전 모드를 켜면 폰이 꺼 버리기도 해요)", 19f, color = Ui.RED))
            s.addView(Ui.button(this, "접근성 켜러 가기", Ui.BLUE) { Health.openAccessibility(this, detail = true) })
            s.addView(Ui.gap(this, 8f))
            s.addView(Ui.text(this,
                "아래 순서대로 한 번만 해 주세요.\n\n" +
                    "1단계. [접근성 켜러 가기]를 누르세요.\n" +
                    "2단계. 스위치가 바로 보이면 켜세요. 목록이 나오면 '설치된 앱' → '수락률 자동계산' → 스위치를 켜세요.\n" +
                    "3단계. '허용'을 누르세요.", 19f))
            if (Build.VERSION.SDK_INT >= 33) {
                s.addView(Ui.gap(this, 8f))
                s.addView(Ui.text(this,
                    "스위치가 회색으로 눌리지 않으면 ('제한된 설정'):\n" +
                        "[앱 정보 열기] → 오른쪽 위 ⋮ 점 세 개 → '제한된 설정 허용' → 다시 1단계부터.", 17f, color = Ui.RED))
                s.addView(Ui.button(this, "앱 정보 열기", Ui.GRAY, 18f) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                })
            }
        }
        s.addView(Ui.gap(this, 8f))
        s.addView(CheckBox(this).apply {
            text = "쿠팡 화면 위에 수락률 띄우기"
            textSize = 19f
            isChecked = store.overlayOn
            setOnCheckedChangeListener { _, c -> store.overlayOn = c }
        })
        s.addView(CheckBox(this).apply {
            text = "수락·거절 자동으로 세기"
            textSize = 19f
            isChecked = store.autoCount
            setOnCheckedChangeListener { _, c -> store.autoCount = c }
        })
        s.addView(Ui.text(this,
            "떠 있는 표시: 끌어서 옮기고, 한 번 누르면 작게/크게, ↶ 누르면 마지막 1건 되돌리기.", 16f, color = Ui.GRAY))

        // 배터리: 폰이 세기 서비스를 재우지 않게
        s.addView(Ui.gap(this, 18f))
        s.addView(Ui.text(this, "배터리 제한 풀기", 22f, bold = true))
        if (Health.batteryUnrestricted(this)) {
            s.addView(Ui.text(this, "✅ 배터리 '제한 없음' 이에요.", 19f, color = Ui.GREEN))
        } else {
            s.addView(Ui.text(this,
                "⚠ 폰이 이 앱을 재울 수 있어요. [배터리 제한 풀기]를 누르고 '허용'을 누르세요." + "\n" +
                    "창이 안 뜨면 [앱 정보 → 배터리] → '제한 없음'을 고르세요.", 18f, color = Ui.RED))
            s.addView(Ui.button(this, "배터리 제한 풀기", Ui.BLUE) { Health.requestUnrestricted(this) })
        }
        s.addView(Ui.gap(this, 8f))
        s.addView(Ui.button(this, "앱 정보 → 배터리", Ui.GRAY, 18f) { Health.openAppInfo(this) })
        if (Health.powerSave(this)) {
            s.addView(Ui.text(this,
                "⚠ 지금 절전 모드가 켜져 있어요. 초절전 모드에서는 자동 세기가 꺼질 수 있어요.", 17f, color = Ui.RED))
        }
        s.addView(Ui.gap(this, 8f))
        s.addView(Ui.button(this, "기록 보내기 (진단 + 화면 배우기)", Ui.GRAY, 18f) {
            DiagLog.confirmAndShare(this)
        })

        // 실제 거리 재기 (위치 권한)
        s.addView(Ui.gap(this, 18f))
        s.addView(Ui.text(this, "실제 달린 거리 재기", 22f, bold = true))
        when {
            !LocationService.hasLocation(this) -> {
                s.addView(Ui.text(this,
                    "[위치 허용]을 누르고 '앱 사용 중에만 허용'을 고르세요.\n(알림 허용을 물으면 '허용'도 눌러 주세요)", 19f))
                s.addView(Ui.button(this, "위치 허용", Ui.BLUE) { askLocation() })
            }
            !LocationService.hasBackground(this) -> {
                s.addView(Ui.text(this,
                    "한 단계 더: 쿠팡 앱을 보고 있을 때도 거리를 재려면 '항상 허용'이 필요해요.\n" +
                        "[항상 허용 켜기] → 나오는 화면에서 '항상 허용'을 고르고 뒤로 오세요.\n" +
                        "안 되면 [앱 정보 열기] → 권한 → 위치 → '항상 허용'.", 18f))
                s.addView(Ui.button(this, "항상 허용 켜기", Ui.BLUE) {
                    if (Build.VERSION.SDK_INT >= 29)
                        requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
                })
                s.addView(Ui.gap(this, 8f))
                s.addView(Ui.button(this, "앱 정보 열기", Ui.GRAY, 18f) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                })
            }
            else -> s.addView(Ui.text(this,
                "✅ 위치 권한 켜짐. 콜을 수락하면 거리를 재기 시작하고, 쿠팡에서 '배달 완료'를 누르거나 " +
                    "떠 있는 표시의 [완료]를 누르면 멈춰요.", 18f, color = Ui.GREEN))
        }
        LocationService.lastError?.let { s.addView(Ui.text(this, "⚠ $it", 17f, color = Ui.RED)) }
        s.addView(CheckBox(this).apply {
            text = "다음 콜을 수락해도 앞 배달을 끝내지 않기 (추천: 배달 완료 화면으로 하나씩 끝남)"
            textSize = 17f
            isChecked = store.bundleMode
            setOnCheckedChangeListener { _, c -> store.bundleMode = c }
        })
    }

    /** 자동 세기가 어느 단계에서 막히는지 한눈에 보여 준다. */
    private fun addDiagnosis(s: LinearLayout) {
        s.addView(Ui.text(this, "자동 세기 점검 (쿠팡 콜 한 번 받은 뒤 보세요)", 19f, bold = true))
        val running = Health.connected()
        val lines = listOf(
            (if (running) "✅" else "❌") + " 1. 세기 서비스 " +
                (if (running) "작동 중" else "멈춰 있음 → 접근성에서 스위치를 껐다가 다시 켜 주세요") +
                (store.diag(Store.D_CONNECTED)?.let { " ($it)" } ?: ""),
            mark(Store.D_SCREEN) + " 2. 쿠팡 화면 읽음: " + (store.diag(Store.D_SCREEN) ?: "아직 없음"),
            mark(Store.D_OFFER) + " 3. 콜 화면 알아봄: " + (store.diag(Store.D_OFFER) ?: "아직 없음"),
            mark(Store.D_CLICK) + " 4. 누른 버튼 글자: " + (store.diag(Store.D_CLICK) ?: "아직 없음"),
            mark(Store.D_RESULT) + " 5. 판정: " + (store.diag(Store.D_RESULT) ?: "아직 없음"),
        )
        s.addView(Ui.text(this, lines.joinToString("\n"), 16f))
        val other = store.diag(Store.D_OTHER_PKG)
        if (store.diag(Store.D_SCREEN) == null && other != null) {
            val pkg = other.substringAfterLast(' ')
            s.addView(Ui.text(this,
                "⚠ 지금 고른 앱(${store.targetPackage})이 아니라 다른 쿠팡 앱($pkg)을 봤어요. " +
                    "배달 앱이 이것이면 아래 버튼을 누르세요.", 16f, color = Ui.RED))
            s.addView(Ui.button(this, "이 앱을 읽도록 바꾸기", Ui.BLUE, 18f) {
                store.targetPackage = pkg
                toast("바꿨어요. 콜을 한 번 더 받아 보세요")
            })
        }
    }

    private fun mark(key: String) = if (store.diag(key) == null) "⬜" else "✅"

    private fun askLocation() {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(list.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refresh()
    }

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
