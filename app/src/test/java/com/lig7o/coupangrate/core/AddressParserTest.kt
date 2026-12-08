package com.lig7o.coupangrate.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressParserTest {
    private val p = AddressParser()

    @Test fun recognizesAddressesAndRejectsLookalikes() {
        assertTrue(p.isAddress("서울 강남구 테헤란로 123"))
        assertTrue(p.isAddress("역삼동 123-45"))
        assertTrue(p.isAddress("중구 명동 12"))
        assertTrue(p.isAddress("판교역로 235번지"))
        assertFalse(p.isAddress("거리 2.3km"))
        assertFalse(p.isAddress("추가 2개"))
        assertFalse(p.isAddress("배달비 4,200원"))
        assertFalse(p.isAddress("남은 시간 12초"))
    }

    @Test fun labelsPickupAndDropByKeywords() {
        val r = p.parse(listOf(
            "가게", "교촌치킨 역삼점", "서울 강남구 테헤란로 123",
            "고객", "서울 강남구 역삼로 45-6 101동 1203호",
        ))
        assertEquals("교촌치킨 역삼점", r.storeName)
        assertEquals("서울 강남구 테헤란로 123", r.pickupAddress)
        assertEquals("서울 강남구 역삼로 45-6 101동 1203호", r.dropAddress)
    }

    @Test fun dropFirstWhenLabeled() {
        val r = p.parse(listOf("배달지", "역삼로 45-6", "픽업", "맘스터치", "테헤란로 9"))
        assertEquals("역삼로 45-6", r.dropAddress)
        assertEquals("테헤란로 9", r.pickupAddress)
        assertEquals("맘스터치", r.storeName)
    }

    @Test fun unlabeledUsesOrder() {
        val r = p.parse(listOf("BBQ 선릉점", "선릉로 100", "삼성로 200"))
        assertEquals("선릉로 100", r.pickupAddress)
        assertEquals("삼성로 200", r.dropAddress)
        assertEquals("BBQ 선릉점", r.storeName)
    }

    @Test fun nothingWhenNoAddress() {
        val r = p.parse(listOf("6,775원", "1.3km", "수락"))
        assertNull(r.pickupAddress); assertNull(r.dropAddress); assertNull(r.storeName)
    }
}

class PointParserTest {
    private val p = PointParser()

    @Test fun readsPointFormats() {
        assertEquals(1234, p.parse(listOf("내 포인트", "1,234P"))?.first)
        assertEquals(560, p.parse(listOf("보유 560 P"))?.first)
        assertEquals(78, p.parse(listOf("포인트 78"))?.first)
        assertEquals(9000, p.parse(listOf("포인트", "9,000"))?.first)
    }

    @Test fun ignoresOtherTexts() {
        assertNull(p.parse(listOf("PM 12:30", "6,775원", "수락률 75%")))
        assertNull(p.parse(listOf("APP 2")))
    }
}
