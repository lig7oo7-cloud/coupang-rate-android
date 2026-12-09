package com.lig7o.coupangrate.core

import com.lig7o.coupangrate.core.WeekCalc.Counts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** 2주 합산 수락률 (가짜 숫자). */
class WeekCalcTest {
    private val tz = TimeZone.getTimeZone("Asia/Seoul")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) = Calendar.getInstance(tz).apply {
        clear(); set(y, mo - 1, d, h, mi, 0)
    }.timeInMillis

    @Test fun combinedRateIsSumOverSumNotAverageOfWeeks() {
        // 지난주 90/100 (90%), 이번주 10/20 (50%) → 100/120 = 83.3%, 두 주 평균(70%)이 아니다
        val r = WeekCalc.result(Counts(90, 10), Counts(10, 10))
        assertEquals(100, r.accepted)
        assertEquals(120, r.offered)
        assertEquals(83.333, r.rate, 0.001)
    }

    @Test fun fromCountsMatchesLegacyCompute() {
        val a = fromCounts(189, 252)
        val b = compute(189, 75.0, 0, 0)
        assertEquals(b, a)
    }

    @Test fun weekStartsWednesdayMidnight() {
        // 2026-12-08 은 화요일 → 그 주는 12-02(수) 0시에 시작
        assertEquals(ms(2026, 12, 2, 0), WeekCalc.weekStart(ms(2026, 12, 8, 23, 59), Calendar.WEDNESDAY, tz))
        // 수요일 0시 정각부터는 새 주
        assertEquals(ms(2026, 12, 9, 0), WeekCalc.weekStart(ms(2026, 12, 9, 0), Calendar.WEDNESDAY, tz))
        // 월요일 시작으로 바꾸면
        assertEquals(ms(2026, 12, 7, 0), WeekCalc.weekStart(ms(2026, 12, 8, 12), Calendar.MONDAY, tz))
    }

    @Test fun rolloverMovesThisWeekToLastWeek() {
        val w1 = ms(2026, 12, 2, 0)
        val w2 = ms(2026, 12, 9, 0)
        val (prev, reset) = WeekCalc.rollover(w1, w2, Counts(50, 5), Counts(30, 3))
        assertTrue(reset)
        assertEquals(Counts(30, 3), prev)
        // 두 주 넘게 안 썼으면 지난주는 0
        val (prev2, _) = WeekCalc.rollover(w1, ms(2026, 12, 16, 0), Counts(50, 5), Counts(30, 3))
        assertEquals(Counts(0, 0), prev2)
        // 같은 주면 그대로
        assertFalse(WeekCalc.rollover(w2, w2, Counts(1, 1), Counts(2, 2)).second)
    }

    @Test fun calibrateAddsRejectsOrAccepts() {
        // 지금 90/100 = 90%, 쿠팡은 80% → 거절을 더해 90/112.5 → 13건 더하면 90/113 = 79.6%
        val down = WeekCalc.calibrate(90, 100, 80.0)
        assertEquals(0, down.accepted)
        assertTrue(90.0 / (100 + down.rejected) <= 0.80 + 1e-9)
        assertTrue(90.0 / (100 + down.rejected - 1) > 0.80)
        // 지금 60/100 = 60%, 쿠팡은 75% → 수락을 더한다
        val up = WeekCalc.calibrate(60, 100, 75.0)
        assertEquals(0, up.rejected)
        assertTrue((60.0 + up.accepted) / (100 + up.accepted) >= 0.75 - 1e-9)
        // 기록이 없으면 100건 기준
        assertEquals(Counts(85, 15), WeekCalc.calibrate(0, 0, 85.0))
    }

    @Test fun rejectsFromOldRateSetting() {
        assertEquals(63, WeekCalc.rejectsFromRate(189, 75.0))
        assertEquals(0, WeekCalc.rejectsFromRate(0, 75.0))
    }

    @Test fun readsCoupangStatsFromScreen() {
        val s = CoupangStatsParser.parse(listOf("배달 완료율", "70% 이상", "81", "%", "지역에 따라"))!!
        assertNull(s.acceptRate)
        assertEquals(81.0, s.completionRate!!, 0.0)
        val t = CoupangStatsParser.parse(listOf("내 수락률 92.5%", "완료율 88%"))!!
        assertEquals(92.5, t.acceptRate!!, 0.0)
        assertEquals(88.0, t.completionRate!!, 0.0)
        assertNull(CoupangStatsParser.parse(listOf("배달을 수락한 시점부터 완료시까지 위치정보를 공유합니다")))
    }

    /**
     * 주인이 실제로 확인한 숫자 (2026-12-09, 개인정보 아님):
     * 그 전주 수락 189건·75%, 지난주 수락 252건, 화요일 쿠팡 수락률 82%,
     * 수요일 0시 주가 바뀌고 아직 0건인데 쿠팡 수락률 89%.
     * → 지난주 받은 콜 283건이면 두 숫자가 모두 맞는다 (직전 2주 합산 + 수요일 0시 넘김이 맞다는 확인).
     */
    @Test fun ownersRealNumbersConfirmTwoWeekWindow() {
        val twoWeeksAgo = Counts(189, WeekCalc.rejectsFromRate(189, 75.0))   // 189/252
        assertEquals(252, twoWeeksAgo.offered)
        val lastWeek = Counts(252, WeekCalc.rejectsFromRate(252, 89.0))      // 252/283
        assertEquals(283, lastWeek.offered)
        // 화요일(그 주가 '이번주'였을 때): 441/535 = 82.4%
        val tue = WeekCalc.result(twoWeeksAgo, lastWeek)
        assertEquals(82.4, Math.round(tue.rate * 10) / 10.0, 0.0)
        // 수요일 0시 넘김: 이번주 → 지난주, 이번주 0 → 252/283 = 89.0%
        val (prev, reset) = WeekCalc.rollover(ms(2026, 12, 2, 0), ms(2026, 12, 9, 0), twoWeeksAgo, lastWeek)
        assertTrue(reset)
        val wed = WeekCalc.result(prev, Counts(0, 0))
        assertEquals(89.0, Math.round(wed.rate * 10) / 10.0, 0.0)
    }
}
