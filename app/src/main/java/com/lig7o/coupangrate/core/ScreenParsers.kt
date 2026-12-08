package com.lig7o.coupangrate.core

/**
 * 쿠팡이츠 주문번호 읽기. 실제 기록(2026-12-08)에서 주문번호는 "4QWE5R", "2AB3CD" 처럼
 * 영문 대문자+숫자 6자리였고, "주문 번호" 글자 다음 줄이나 배달 화면에 단독으로 나왔다.
 *  - 키워드 바로 뒤(같은 글자 또는 다음 글자)의 6자리 영문/숫자
 *  - 키워드가 없으면 영문과 숫자가 섞인 6자리 글자 한 칸
 */
class OrderNoParser(
    private val keywords: List<String> = listOf("주문 번호", "주문번호", "주문No", "주문 No"),
) {
    fun parse(texts: List<String>): String? {
        val lines = texts.map { it.trim() }.filter { it.isNotEmpty() }
        for ((i, line) in lines.withIndex()) {
            for (k in keywords.filter { it.isNotBlank() }) {
                val at = line.indexOf(k, ignoreCase = true)
                if (at < 0) continue
                CODE_IN.find(line.substring(at + k.length))?.let { return it.value }
                lines.getOrNull(i + 1)?.let { next -> if (CODE_ONLY.matches(next)) return next }
            }
        }
        return lines.firstOrNull { isStandaloneCode(it) }
    }

    companion object {
        private val CODE_IN = Regex("(?<![0-9A-Za-z])[0-9A-Z]{6}(?![0-9A-Za-z])")
        private val CODE_ONLY = Regex("[0-9A-Z]{6}")

        /** 영문과 숫자가 섞인 6자리 한 칸 (예: 9ZQX1A). 숫자만 6자리는 키워드가 있을 때만 본다. */
        fun isStandaloneCode(s: String): Boolean =
            CODE_ONLY.matches(s) && s.any { it.isDigit() } && s.any { it.isLetter() }
    }
}

/** 포인트 화면에서 읽은 값. */
data class PointInfo(val accumulated: Int?, val remaining: Int?, val needed: Int?, val raw: String)

/**
 * 쿠팡 리워드 포인트 읽기. 실제 화면 글자:
 *  - 리워드 프로그램 탭: "4000P 필요", "3000P 누적", "50P 남음"
 *  - 홈(온라인·오프라인 모두): "골드 유지 도전 중", "50P 남음"
 * 콜 화면의 "9P"(이 콜로 받는 포인트)는 키워드가 없어서 잡지 않는다.
 */
class PointParser(
    private val accumulatedKeywords: List<String> = listOf("누적"),
    private val remainingKeywords: List<String> = listOf("남음"),
    private val neededKeywords: List<String> = listOf("필요"),
) {
    fun parse(texts: List<String>): PointInfo? {
        val lines = texts.map { it.trim() }.filter { it.isNotEmpty() }
        val acc = find(lines, accumulatedKeywords)
        val rem = find(lines, remainingKeywords)
        val need = find(lines, neededKeywords)
        if (acc == null && rem == null) return null
        val raw = listOfNotNull(acc?.second, rem?.second, need?.second).joinToString(" / ")
        return PointInfo(acc?.first, rem?.first, need?.first, raw)
    }

    private fun find(lines: List<String>, keywords: List<String>): Pair<Int, String>? {
        for (line in lines) {
            for (k in keywords.filter { it.isNotBlank() }) {
                if (!line.contains(k)) continue
                POINT.find(line)?.let { m -> m.groupValues[1].replace(",", "").toIntOrNull()?.let { return it to line } }
            }
        }
        return null
    }

    companion object {
        val POINT = Regex("(?<![0-9,.])([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*P(?![A-Za-z])")
    }
}

/**
 * 화면 상태 글자. 실제 기록에서:
 *  - 온라인: "온라인 상태입니다", "가까운 주문을 찾는 중"
 *  - 오프라인: "배달을 시작해보세요 ➔"
 *  - 오프 확인 창: "신규 주문을 그만 받으시겠어요?" + "그만 받기"
 *  - 배달 완료 화면: "가짜 커틀릿 배달 완료" (가게 이름 + 배달 완료) 다음에 금액
 *    ("배달 완료 사진", "배달 완료 후 인증 사진을…" 은 사진 단계라 완료가 아니다)
 */
object ScreenMarks {
    fun hasAny(texts: List<String>, keywords: List<String>) =
        texts.any { t -> keywords.any { it.isNotBlank() && t.contains(it) } }

    /** "가게이름 배달 완료" 모양이면 가게 이름을, 아니면 null. */
    fun deliveredStore(texts: List<String>, doneWords: List<String>): String? {
        for (t in texts.map { it.trim() }) {
            for (w in doneWords.filter { it.isNotBlank() }) {
                if (t.endsWith(w) && t.length > w.length + 1) return t.removeSuffix(w).trim()
            }
        }
        return null
    }
}
