package com.lig7o.coupangrate.core

class OfferTracker(
    private val offerKeywords: List<String> = listOf("배달 요청", "새로운 주문", "km", "원"),
    private val acceptKeywords: List<String> = listOf("수락"),
    private val rejectKeywords: List<String> = listOf("거절"),
    private val onResult: (Result) -> Unit,
) {
    enum class Result { ACCEPT, REJECT }

    private enum class State { IDLE, ACTIVE, RESOLVED }

    private var state = State.IDLE
    private var lastEventTimeMs = Long.MIN_VALUE

    fun onScreen(texts: List<String>, timeMs: Long) {
        if (timeMs < lastEventTimeMs) return
        lastEventTimeMs = timeMs

        val visible = texts.any { matches(it, acceptKeywords) && !matches(it, rejectKeywords) } &&
            texts.any { matches(it, offerKeywords) }
        if (visible) {
            if (state == State.IDLE) state = State.ACTIVE
        } else {
            val expired = state == State.ACTIVE
            state = State.IDLE
            if (expired) onResult(Result.REJECT)
        }
    }

    fun onClick(text: String, timeMs: Long) {
        if (timeMs < lastEventTimeMs) return
        lastEventTimeMs = timeMs
        if (state != State.ACTIVE) return

        val result = when {
            matches(text, rejectKeywords) -> Result.REJECT
            matches(text, acceptKeywords) -> Result.ACCEPT
            else -> return
        }
        state = State.RESOLVED
        onResult(result)
    }

    private fun matches(text: String, keywords: List<String>): Boolean =
        keywords.any { it.isNotBlank() && text.contains(it, ignoreCase = true) }
}
