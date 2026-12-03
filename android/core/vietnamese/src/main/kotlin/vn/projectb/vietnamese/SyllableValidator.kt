package vn.projectb.vietnamese

internal object SyllableValidator {
    private val INITIALS = setOf(
        "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh",
        "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
    )
    private val FINALS = setOf("c", "ch", "m", "n", "ng", "nh", "p", "t")
    private val STOP_FINALS = setOf("c", "ch", "p", "t")
    private val STOP_TONES = setOf(Tone.SAC, Tone.NANG)

    // Lúc đang gõ, âm tắc chưa dấu vẫn hợp lệ vì dấu sắc/nặng thường gõ sau cùng (hoc → học).
    private val STOP_TONES_TYPING = STOP_TONES + Tone.NONE

    /** Cụm nguyên âm đứng cuối âm tiết được (không cần âm cuối). */
    private val OPEN = setOf(
        "a", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "ai", "ao", "au", "ay", "âu", "ây", "eo", "êu", "ia", "iu", "oa", "oe", "oi", "ôi", "ơi",
        "ua", "uê", "ui", "uơ", "uy", "ưa", "ưi", "ưu",
        "iêu", "oai", "oay", "oeo", "uây", "uôi", "uya", "uyu", "ươi", "ươu", "yêu",
    )

    /** `uơ` mở chỉ có trong huơ, khuơ, thuở. Quở cũng đúng nhưng `u` của `qu` không thuộc cụm nên cụm chỉ là `ơ`. */
    private val OPEN_UO_INITIALS = setOf("h", "kh", "th")

    /** Cụm nguyên âm có thể đi với phụ âm cuối. */
    private val CLOSED = setOf(
        "a", "ă", "â", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "oa", "oă", "oe", "oo", "uâ", "uê", "uô", "uy", "ươ", "iê", "yê", "uyê",
    )

    private val CLUSTER_PREFIXES = (OPEN + CLOSED).flatMap { c -> (1..c.length).map { c.take(it) } }.toSet()

    private val UNMARKED = mapOf('ă' to 'a', 'â' to 'a', 'ê' to 'e', 'ô' to 'o', 'ơ' to 'o', 'ư' to 'u')

    /** Đúng nếu [letters] là một âm tiết tiếng Việt, hoặc phần đầu của một âm tiết đang gõ dở. */
    fun isValidPrefix(letters: List<Letter>, tone: Tone): Boolean {
        val chars = letters.map { VietChars.toneless(it) }
        val nucleus = Nucleus.find(letters)
            ?: return chars.joinToString("").let { typed -> INITIALS.any { it.startsWith(typed) } }
        val initial = chars.subList(0, nucleus.first).joinToString("")
        val cluster = chars.subList(nucleus.first, nucleus.last + 1).joinToString("")
        val final = chars.subList(nucleus.last + 1, chars.size).joinToString("")
        if (initial !in INITIALS) return false
        if (cluster == "uơ" && initial !in OPEN_UO_INITIALS) return false
        if (final.isEmpty()) return completions(cluster, tone, CLUSTER_PREFIXES).isNotEmpty()
        if (final !in FINALS) return false
        // Âm cuối ch, nh chỉ đi sau a, ê, i, y (sách, ếch, ích, huých).
        val closed = completions(cluster, tone, CLOSED).filter { (final != "ch" && final != "nh") || it.last() in "aêiy" }
        if (closed.isEmpty()) return false
        return final !in STOP_FINALS || tone in STOP_TONES_TYPING
    }

    /**
     * Đúng nếu [letters] là một âm tiết trọn vẹn và viết đúng chính tả. Chặt hơn [isValidPrefix]: không nhận từ gõ dở
     * (tien, ech) và xét cả luật k/gh/ngh. Chỉ dùng cho chữ đã viết xong (lọc từ điển), không dùng lúc đang gõ để
     * cách khôi phục phím thô của M1 giữ nguyên.
     */
    fun isComplete(letters: List<Letter>, tone: Tone): Boolean {
        val nucleus = Nucleus.find(letters) ?: return false
        val chars = letters.map { VietChars.toneless(it) }
        val initial = chars.subList(0, nucleus.first).joinToString("")
        val cluster = chars.subList(nucleus.first, nucleus.last + 1).joinToString("")
        val final = chars.subList(nucleus.last + 1, chars.size).joinToString("")
        if (initial !in INITIALS || !initialFits(initial, cluster.first())) return false
        if (final.isEmpty()) return cluster in OPEN && (cluster != "uơ" || initial in OPEN_UO_INITIALS)
        if (final !in FINALS || cluster !in CLOSED) return false
        if ((final == "ch" || final == "nh") && cluster.last() !in "aêiy") return false
        // Âm cuối c, ch, p, t chỉ đi với sắc hoặc nặng: hoc, mot, chat không phải chữ đã viết xong.
        return final !in STOP_FINALS || tone in STOP_TONES
    }

    // k, gh, ngh chỉ đứng trước i, e, ê (k cả y); c, g, ng thì không (g trước i là gi: gì, gìn).
    private fun initialFits(initial: String, first: Char): Boolean = when (initial) {
        "k" -> first in "ieêy"
        "gh", "ngh" -> first in "ieê"
        "c" -> first !in "ieêy"
        "g" -> first !in "eê"
        "ng" -> first !in "ieê"
        else -> true
    }

    /**
     * Những cụm trong [pool] mà [cluster] còn có thể thành. Cụm chưa có dấu phụ nào và chưa có dấu thanh có thể
     * đang chờ dấu gõ sau (đuon → đương, tien → tiên), nên không coi là sai để khỏi khôi phục phím thô giữa chừng.
     * Đã có dấu thanh mà cụm vẫn trơn thì gần như chắc là chữ tiếng Anh (yes → ýe), không chờ nữa.
     */
    private fun completions(cluster: String, tone: Tone, pool: Set<String>): List<String> {
        val unmarked = cluster.none { it in UNMARKED }
        if (!unmarked || tone != Tone.NONE) return listOfNotNull(cluster.takeIf { it in pool })
        return pool.filter { full -> full.map { UNMARKED[it] ?: it }.joinToString("") == cluster }
    }
}
