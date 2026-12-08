package com.lig7o.coupangrate.core

/** 배달 화면에서 읽은 가게 이름과 주소. */
data class AddressInfo(
    val storeName: String?,
    val pickupAddress: String?,
    val dropAddress: String?,
)

/**
 * 화면 글자 목록에서 주소를 찾는다.
 * 주소 모양: "…로 12", "…길 3-4", "…동 123-4", "…리 56번지" 같은 '이름 + 로/길/동/리/가 + 번지'.
 * 픽업(가게)인지 배달(고객)인지는 주소 바로 앞(같은 글자 안이나 앞 3줄)에 나온 키워드로 정한다.
 * 키워드가 없으면 화면에서 처음 나온 주소를 픽업, 두 번째를 배달로 본다.
 */
class AddressParser(
    private val pickupKeywords: List<String> = listOf("가게", "픽업", "매장", "상호"),
    private val dropKeywords: List<String> = listOf("고객", "배달지", "도착지", "배달 주소", "전달"),
) {
    fun isAddress(text: String): Boolean {
        val t = text.trim()
        if (t.length < 5 || t.length > 90) return false
        return ADDRESS.containsMatchIn(t)
    }

    fun parse(texts: List<String>): AddressInfo {
        val lines = texts.map { it.trim() }.filter { it.isNotEmpty() }
        var pickup: String? = null
        var drop: String? = null
        var store: String? = null
        val unlabeled = mutableListOf<Int>()

        for ((i, line) in lines.withIndex()) {
            if (!isAddress(line)) continue
            val addr = clean(line)
            when (labelFor(lines, i)) {
                Label.PICKUP -> if (pickup == null) { pickup = addr; store = store ?: storeNameNear(lines, i) }
                Label.DROP -> if (drop == null) drop = addr
                null -> unlabeled += i
            }
        }
        for (i in unlabeled) {
            val addr = clean(lines[i])
            if (addr == pickup || addr == drop) continue
            if (pickup == null) { pickup = addr; store = store ?: storeNameNear(lines, i) }
            else if (drop == null) drop = addr
        }
        return AddressInfo(store, pickup, drop)
    }

    private enum class Label { PICKUP, DROP }

    /** 주소 글자 안 또는 바로 앞 3줄에서 가장 가까운 키워드. */
    private fun labelFor(lines: List<String>, i: Int): Label? {
        for (j in i downTo maxOf(0, i - 3)) {
            val t = if (j == i) lines[j].substringBefore(ADDRESS.find(lines[j])?.value ?: "") else lines[j]
            val p = lastIndex(t, pickupKeywords)
            val d = lastIndex(t, dropKeywords)
            if (p >= 0 || d >= 0) return if (p > d) Label.PICKUP else Label.DROP
            if (j != i && isAddress(lines[j])) return null // 다른 주소를 넘어가면 그만 본다
        }
        return null
    }

    /** 픽업 주소 바로 앞의 짧은 글자를 가게 이름으로 본다 (키워드·숫자·주소는 빼고). */
    private fun storeNameNear(lines: List<String>, i: Int): String? {
        for (j in i - 1 downTo maxOf(0, i - 3)) {
            val t = lines[j]
            if (isAddress(t)) return null
            if (t.length !in 2..30) continue
            if (lastIndex(t, pickupKeywords) >= 0 && t.length <= 6) continue // "가게" 같은 제목
            if (lastIndex(t, dropKeywords) >= 0) continue
            if (NOT_NAME.containsMatchIn(t)) continue
            return t
        }
        return null
    }

    private fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim()
        .removePrefix("주소").removePrefix(":").trim()

    private fun lastIndex(text: String, keywords: List<String>): Int =
        keywords.filter { it.isNotBlank() }.maxOfOrNull { text.lastIndexOf(it) } ?: -1

    companion object {
        // 이름이 2글자 이상이거나(강남대로·역삼동), 앞에 시/구/군이 있으면(중구 명동) 주소로 본다.
        // 뒤에 km·원·분 같은 단위가 붙으면 주소가 아니다 ("거리 2.3km", "추가 2개").
        val ADDRESS = Regex(
            "(?:[가-힣A-Za-z0-9]{2,}|(?<=[시구군]\\s)[가-힣0-9])(로|길|동|리|가)\\s*\\d{1,5}(-\\d{1,5})?(번지)?" +
                "(?![0-9.,])(?!\\s*(km|m|원|분|개|건|초|%|명|층|P|시간))",
        )
        /** 금액·거리·시간·버튼 같은 것은 가게 이름이 아니다. */
        val NOT_NAME = Regex("[0-9,]+\\s*(원|km|m|분|초|%)|수락|거절|도착|완료|전화|복사|지도|안내|[0-9]{2}:[0-9]{2}")
    }
}

/**
 * 포인트 읽기: "1,234P", "1,234 P", "포인트 1,234", "1,234 포인트".
 * 숫자가 키워드 바로 옆(같은 글자 또는 바로 다음 글자)에 있어야 한다.
 */
class PointParser(
    private val keywords: List<String> = listOf("포인트"),
    private val suffixes: List<String> = listOf("P"),
) {
    fun parse(texts: List<String>): Pair<Int, String>? {
        val lines = texts.map { it.trim() }.filter { it.isNotEmpty() }
        for ((i, line) in lines.withIndex()) {
            for (s in suffixes.filter { it.isNotBlank() }) {
                val m = Regex("(?<![0-9,.])([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*" + Regex.escape(s) + "(?![A-Za-z])")
                    .find(line)
                if (m != null) return num(m.groupValues[1])?.let { it to line }
            }
            for (k in keywords.filter { it.isNotBlank() }) {
                if (!line.contains(k)) continue
                NUM.find(line.substringAfter(k))?.let { m -> return num(m.value)?.let { it to line } }
                NUM.findAll(line.substringBefore(k)).lastOrNull()?.let { m -> return num(m.value)?.let { it to line } }
                // 숫자가 다음 줄에 따로 있는 경우 ("포인트" / "1,234")
                lines.getOrNull(i + 1)?.let { next ->
                    if (next.length <= 15) NUM.find(next)?.let { m -> return num(m.value)?.let { it to "$line $next" } }
                }
            }
        }
        return null
    }

    private fun num(s: String) = s.replace(",", "").toIntOrNull()

    companion object {
        val NUM = Regex("(?<![0-9,.])([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?![0-9])")
    }
}
