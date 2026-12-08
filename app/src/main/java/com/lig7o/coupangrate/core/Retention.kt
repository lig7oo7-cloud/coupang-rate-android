package com.lig7o.coupangrate.core

import java.util.Calendar
import java.util.TimeZone

/**
 * 보관 기간 규칙 (주인 결정 2026-12-08):
 * 배달 실수가 나면 쿠팡이 주소를 감추고 다음날 알려 주므로, 기록은 모두 남기되
 * 보관 기간(기본 3일, 1~7일)이 지나면 가게 이름·주소·주문번호 같은 개인정보만 지운다.
 * 금액·거리·시간 같은 숫자는 통계용으로 남긴다.
 */
object Retention {
    const val DEFAULT_DAYS = 3
    const val MIN_DAYS = 1
    const val MAX_DAYS = 7
    const val DAY_MS = 24 * 60 * 60 * 1000L

    fun clampDays(d: Int) = d.coerceIn(MIN_DAYS, MAX_DAYS)

    /** 이 시각 이전 것은 개인정보를 지운다. */
    fun cutoff(nowMs: Long, days: Int) = nowMs - clampDays(days) * DAY_MS

    fun expired(timeMs: Long, nowMs: Long, days: Int) = timeMs < cutoff(nowMs, days)

    private val HEAD = Regex("^(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2}):(\\d{2})")

    /**
     * 기록 파일(화면 배우기·진단)에서 보관 기간이 지난 항목을 뺀다.
     * 한 항목은 "MM-dd HH:mm:ss…" 로 시작하는 줄과 그 아래 이어지는 줄들이다.
     * 연도가 없으므로 지금보다 미래로 읽히면 작년으로 본다 (해 넘김).
     * 맨 앞의 시각 없는 줄들(옛 형식)은 지운다.
     */
    fun filterLog(text: String, nowMs: Long, days: Int, tz: TimeZone = TimeZone.getDefault()): String {
        if (text.isEmpty()) return text
        val cut = cutoff(nowMs, days)
        val lines = text.removeSuffix("\n").split('\n')
        val out = StringBuilder()
        var keep = false
        for (line in lines) {
            val m = HEAD.find(line)
            if (m != null) keep = entryTime(m, nowMs, tz) >= cut
            if (keep) out.append(line).append('\n')
        }
        return out.toString()
    }

    private fun entryTime(m: MatchResult, nowMs: Long, tz: TimeZone): Long {
        val (mo, d, h, mi, s) = m.destructured
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val year = cal.get(Calendar.YEAR)
        cal.clear()
        cal.timeZone = tz
        cal.set(year, mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toInt())
        if (cal.timeInMillis > nowMs + DAY_MS) cal.add(Calendar.YEAR, -1)
        return cal.timeInMillis
    }

    /** 찾기: 주소·주문번호·가게 이름에 검색어가 들어 있는지 (띄어쓰기·대소문자 무시). */
    fun matches(query: String, vararg fields: String?): Boolean {
        val q = norm(query)
        if (q.isEmpty()) return true
        return fields.any { it != null && norm(it).contains(q) }
    }

    private fun norm(s: String) = s.replace(" ", "").lowercase()
}
