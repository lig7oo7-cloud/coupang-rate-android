package com.lig7o.coupangrate.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OfferTrackerTest {
    private val results = mutableListOf<OfferTracker.Result>()
    private val tracker = OfferTracker { results.add(it) }
    private val offer = listOf("새로운 주문", "수락하기")

    @Test fun countsAcceptedOfferOnceAndRearmsAfterDisappearance() {
        tracker.onScreen(offer, 1)
        tracker.onClick("수락하기", 2)
        tracker.onScreen(offer, 3)
        tracker.onClick("거절하기", 4)
        tracker.onScreen(emptyList(), 5)
        tracker.onScreen(offer, 6)
        tracker.onClick("거절하기", 7)
        tracker.onScreen(emptyList(), 8)
        assertEquals(listOf(OfferTracker.Result.ACCEPT, OfferTracker.Result.REJECT), results)
    }

    @Test fun disappearanceRejectsOnlyAnUnresolvedOffer() {
        tracker.onScreen(listOf("수락"), 1)
        tracker.onClick("수락", 2)
        tracker.onScreen(offer, 3)
        tracker.onScreen(offer, 4)
        tracker.onClick("상세 보기", 5)
        tracker.onScreen(emptyList(), 6)
        tracker.onScreen(emptyList(), 7)
        assertEquals(listOf(OfferTracker.Result.REJECT), results)
    }

    @Test fun supportsConfiguredKeywordsAndIgnoresOlderEvents() {
        val custom = OfferTracker(listOf("요청"), listOf("받기"), listOf("닫기")) { results.add(it) }
        custom.onScreen(listOf("요청", "받기"), 10)
        custom.onScreen(emptyList(), 9)
        custom.onClick("받기", 10)
        assertEquals(listOf(OfferTracker.Result.ACCEPT), results)
    }
}
