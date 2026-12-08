package com.lig7o.coupangrate.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RetentionTest {
    private val tz = TimeZone.getTimeZone("Asia/Seoul")

    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) = Calendar.getInstance(tz).apply {
        clear(); set(y, mo - 1, d, h, mi, 0)
    }.timeInMillis

    @Test fun threeDaysIsDefaultAndClamped() {
        assertEquals(3, Retention.DEFAULT_DAYS)
        assertEquals(1, Retention.clampDays(0))
        assertEquals(7, Retention.clampDays(30))
    }

    @Test fun expiresAfterExactly72Hours() {
        val now = ms(2026, 12, 11, 12)
        assertFalse(Retention.expired(ms(2026, 12, 8, 12, 1), now, 3))
        assertTrue(Retention.expired(ms(2026, 12, 8, 11, 59), now, 3))
        assertFalse(Retention.expired(ms(2026, 12, 5, 13), now, 7))
    }

    @Test fun logKeepsOnlyRecentEntriesWithTheirLines() {
        val log = "12-07 10:00:00.000 [화면] 옛날\n  · 가짜로 1\n  · 4QWE5R\n" +
            "12-09 09:00:00.000 [알림] 남김\n" +
            "12-10 08:00:00.000 [콜 화면] 글자 2개\n  · 6,000원\n  · 주문 수락\n"
        val kept = Retention.filterLog(log, ms(2026, 12, 11, 12), 3, tz)
        assertEquals(
            "12-09 09:00:00.000 [알림] 남김\n12-10 08:00:00.000 [콜 화면] 글자 2개\n  · 6,000원\n  · 주문 수락\n",
            kept,
        )
    }

    @Test fun diagFormatWithoutMillisAndYearBoundary() {
        // 1월 1일에 본 12월 31일 기록은 작년 것이다 (내년으로 잘못 읽어 영원히 남지 않게).
        val now = ms(2027, 1, 1, 9)
        val log = "12-31 23:00:00 세기 서비스 연결됨\n12-20 10:00:00 오래된 줄\n"
        assertEquals("12-31 23:00:00 세기 서비스 연결됨\n", Retention.filterLog(log, now, 3, tz))
    }

    @Test fun headerlessOldLinesAreDropped() {
        assertEquals("", Retention.filterLog("  · 시각 없는 줄\n", ms(2026, 12, 11, 12), 3, tz))
        assertEquals("", Retention.filterLog("", ms(2026, 12, 11, 12), 3, tz))
    }

    @Test fun searchIgnoresSpacesAndCase() {
        assertTrue(Retention.matches("가짜로 7길", "서울 관악구 가짜로7길 12", null))
        assertTrue(Retention.matches("4qwe", null, "4QWE5R"))
        assertFalse(Retention.matches("없는주소", "서울 관악구 가짜로7길 12", "4QWE5R"))
        assertTrue(Retention.matches("", null))
    }
}
