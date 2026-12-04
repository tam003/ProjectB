package vn.projectb.dictbuilder

/**
 * Tin tức tiếng Anh vẫn có "dont", "cant", "thats" (lỗi gõ, chữ trong tên riêng): để trong từ điển thì gõ thiếu dấu
 * nháy không được tự sửa thành "don't". Bỏ chữ không dấu nháy khi dạng rút gọn có dấu nháy gặp nhiều hơn hẳn; chữ thật
 * sự là một từ (its, were, well) gặp nhiều ngang hoặc hơn dạng có dấu nháy nên được giữ.
 */
object ApostropheForms {
    const val DEFAULT_RATIO = 3

    // Chỉ các dạng rút gọn. 's sau danh từ là sở hữu (friday's, america's): dạng bỏ dấu nháy là số nhiều có thật
    // (fridays, americas), nên 's chỉ xét sau đại từ. 'd bỏ qua vì id, wed, shed là từ có thật; let's cũng bỏ qua vì lets
    // là động từ (it lets you).
    private val SUFFIXES = listOf("n't", "'re", "'ve", "'ll", "'m")
    private val S_BASES = setOf(
        "that", "it", "he", "she", "what", "there", "here", "who", "where", "how", "when", "why", "this",
        "everyone", "someone", "somebody", "nobody",
    )

    /** [counts] bỏ mọi chữ không có dấu nháy mà dạng rút gọn gặp ít nhất [ratio] lần nhiều hơn, cùng các cặp chứa nó. */
    fun dropBareForms(counts: Counts, ratio: Int = DEFAULT_RATIO): Counts {
        val contracted = HashMap<String, Long>()
        for ((word, count) in counts.unigrams) {
            if (isContraction(word)) contracted.merge(word.replace("'", ""), count, ::maxOf)
        }
        val dropped = counts.unigrams.filter { (word, count) ->
            '\'' !in word && (contracted[word] ?: 0L) >= ratio * count
        }.keys
        if (dropped.isEmpty()) return counts
        return Counts(
            counts.unigrams - dropped,
            counts.bigrams.filterKeys { it.first !in dropped && it.second !in dropped },
        )
    }

    private fun isContraction(word: String): Boolean =
        SUFFIXES.any { word.endsWith(it) } || (word.endsWith("'s") && word.dropLast(2) in S_BASES)
}
