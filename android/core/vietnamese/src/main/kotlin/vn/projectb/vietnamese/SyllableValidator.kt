package vn.projectb.vietnamese

internal object SyllableValidator {
    private val INITIALS = setOf(
        "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh",
        "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
    )
    private val FINALS = setOf("c", "ch", "m", "n", "ng", "nh", "p", "t")
    private val STOP_FINALS = setOf("c", "ch", "p", "t")
    private val STOP_TONES = setOf(Tone.NONE, Tone.SAC, Tone.NANG)

    /** Cụm nguyên âm đứng cuối âm tiết được (không cần âm cuối). */
    private val OPEN = setOf(
        "a", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "ai", "ao", "au", "ay", "âu", "ây", "eo", "êu", "ia", "iu", "oa", "oe", "oi", "ôi", "ơi",
        "ua", "uê", "ui", "uơ", "uy", "ưa", "ưi", "ưu",
        "iêu", "oai", "oay", "oeo", "uây", "uôi", "uya", "uyu", "ươi", "ươu", "yêu",
    )

    /** Cụm nguyên âm có thể đi với phụ âm cuối. */
    private val CLOSED = setOf(
        "a", "ă", "â", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "oa", "oă", "oe", "oo", "uâ", "uê", "uô", "uy", "ươ", "iê", "yê", "uyê",
    )

    private val CLUSTER_PREFIXES = (OPEN + CLOSED).flatMap { c -> (1..c.length).map { c.take(it) } }.toSet()

    /** Đúng nếu [letters] là một âm tiết tiếng Việt, hoặc phần đầu của một âm tiết đang gõ dở. */
    fun isValidPrefix(letters: List<Letter>, tone: Tone): Boolean {
        val chars = letters.map { VietChars.toneless(it) }
        val nucleus = Nucleus.find(letters)
            ?: return chars.joinToString("").let { typed -> INITIALS.any { it.startsWith(typed) } }
        val initial = chars.subList(0, nucleus.first).joinToString("")
        val cluster = chars.subList(nucleus.first, nucleus.last + 1).joinToString("")
        val final = chars.subList(nucleus.last + 1, chars.size).joinToString("")
        if (initial !in INITIALS) return false
        if (final.isEmpty()) return cluster in CLUSTER_PREFIXES
        if (final !in FINALS || cluster !in CLOSED) return false
        if ((final == "ch" || final == "nh") && cluster.last() !in "aêiy") return false
        return final !in STOP_FINALS || tone in STOP_TONES
    }
}
