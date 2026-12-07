package com.lig7o.coupangrate.core

/**
 * 콜 화면이 떴다가 사라지는 것과 버튼 누름을 보고 수락·거절을 센다.
 *
 * 예전 판의 잘못:
 *  1) 콜 화면이 사라지기만 하면 무조건 "거절"로 셌다. 수락을 눌러 화면이 바로 바뀌거나
 *     누른 글자를 못 읽으면, 수락이 거절로 세어져 수락률이 거꾸로 내려갔다.
 *  2) "수락" 글자가 들어간 아무 글(수락률, 수락한 주문 …)과 "원"·"km" 만 보여도 콜 화면으로 봤다.
 *     그래서 배달 중 화면이나 홈 화면을 콜로 착각하고, 그 화면을 벗어날 때 거절을 더했다.
 *
 * 지금 규칙:
 *  - 수락 버튼은 짧은 글자(버튼 모양)이고 "수락률" 같은 말이 아니어야 한다.
 *  - 화면이 사라져도 [goneGraceMs] 동안은 기다린다. 그 사이 누름이 들어오면 그 누름으로 정한다.
 *  - 누름 없이 사라진 콜은 [timeoutMs] 이상 떠 있었을 때만 "시간 초과 거절"로 센다.
 *    그보다 짧게 떠 있다 사라지면 결과를 모르는 것이므로 세지 않고 UNKNOWN 으로 알린다.
 */
class OfferTracker(
    private val offerKeywords: List<String> = listOf("배달 요청", "새로운 주문", "km", "원"),
    private val acceptKeywords: List<String> = listOf("수락"),
    private val rejectKeywords: List<String> = listOf("거절"),
    /** 콜이 사라진 직후 이 글자가 보이면 수락한 것으로 본다 (누름을 못 읽었을 때 대비). */
    private val afterAcceptKeywords: List<String> = emptyList(),
    private val notButtonWords: List<String> = DEFAULT_NOT_BUTTON,
    private val goneGraceMs: Long = 2_000,
    private val timeoutMs: Long = 20_000,
    private val onResult: (Result) -> Unit,
) {
    enum class Result { ACCEPT, REJECT, TIMEOUT, UNKNOWN }

    private enum class State { IDLE, ACTIVE, RESOLVED }

    private var state = State.IDLE
    private var shownAt = 0L
    private var goneAt: Long? = null
    private var lastEventTimeMs = Long.MIN_VALUE

    /** 콜 화면인지: 버튼 모양의 수락 글자 + 콜 글자. */
    fun isOfferScreen(texts: List<String>): Boolean =
        texts.any { isAcceptButton(it) } && texts.any { matches(it, offerKeywords) }

    fun onScreen(texts: List<String>, timeMs: Long) {
        if (timeMs < lastEventTimeMs) return
        lastEventTimeMs = timeMs

        if (isOfferScreen(texts)) {
            when (state) {
                State.IDLE -> start(timeMs)
                State.ACTIVE -> {
                    val g = goneAt
                    if (g != null && timeMs - g >= goneGraceMs) {
                        // 앞 콜은 끝났고 새 콜이 왔다.
                        finishUnresolved(g)
                        start(timeMs)
                    } else {
                        goneAt = null // 잠깐 깜빡였던 것
                    }
                }
                State.RESOLVED -> Unit // 누른 뒤 같은 화면이 잠시 남아 있는 것
            }
        } else {
            when (state) {
                State.IDLE -> Unit
                State.RESOLVED -> state = State.IDLE
                State.ACTIVE -> {
                    val g = goneAt
                    if ((g == null || timeMs - g < goneGraceMs) &&
                        texts.any { matches(it, afterAcceptKeywords) }
                    ) {
                        // 누름은 못 읽었지만 배달 시작 화면으로 넘어갔다 → 수락
                        state = State.IDLE
                        goneAt = null
                        onResult(Result.ACCEPT)
                    } else if (g == null) goneAt = timeMs
                    else if (timeMs - g >= goneGraceMs) {
                        finishUnresolved(g)
                        state = State.IDLE
                    }
                }
            }
        }
    }

    fun onClick(text: String, timeMs: Long) {
        if (timeMs < lastEventTimeMs) return
        lastEventTimeMs = timeMs
        if (state != State.ACTIVE) return
        val g = goneAt
        if (g != null && timeMs - g >= goneGraceMs) return

        val t = text.trim()
        val hasReject = matches(t, rejectKeywords)
        val hasAccept = matches(t, acceptKeywords) && notButtonWords.none { t.contains(it) && it != "%" }
        val result = when {
            hasReject && hasAccept -> return // 두 버튼을 감싼 큰 칸을 누른 것: 판단 못 함
            hasReject -> Result.REJECT
            hasAccept -> Result.ACCEPT
            else -> return
        }
        state = State.RESOLVED
        goneAt = null
        onResult(result)
    }

    private fun start(timeMs: Long) {
        state = State.ACTIVE
        shownAt = timeMs
        goneAt = null
    }

    private fun finishUnresolved(goneTime: Long) {
        goneAt = null
        onResult(if (goneTime - shownAt >= timeoutMs) Result.TIMEOUT else Result.UNKNOWN)
    }

    private fun isAcceptButton(text: String): Boolean {
        val t = text.trim()
        if (t.length > MAX_BUTTON_LEN) return false
        if (matches(t, rejectKeywords)) return false
        if (notButtonWords.any { t.contains(it) }) return false
        return matches(t, acceptKeywords)
    }

    private fun matches(text: String, keywords: List<String>): Boolean =
        keywords.any { it.isNotBlank() && text.contains(it, ignoreCase = true) }

    companion object {
        const val MAX_BUTTON_LEN = 20
        val DEFAULT_NOT_BUTTON = listOf("수락률", "수락율", "수락한", "수락된", "수락됨", "수락 완료", "수락완료", "%")
    }
}
