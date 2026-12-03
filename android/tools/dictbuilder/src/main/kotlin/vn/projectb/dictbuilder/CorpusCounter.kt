package vn.projectb.dictbuilder

import vn.projectb.suggest.Language

data class Limits(val maxWords: Int, val minCount: Long, val maxBigrams: Int, val minBigramCount: Int) {
    companion object {
        val VI = Limits(maxWords = 10_000, minCount = 3, maxBigrams = 300_000, minBigramCount = 2)
        val EN = Limits(maxWords = 50_000, minCount = 3, maxBigrams = 200_000, minBigramCount = 3)

        fun forLanguage(language: Language): Limits = if (language == Language.VI) VI else EN
    }
}

data class Counts(val unigrams: Map<String, Long>, val bigrams: Map<Pair<String, String>, Long>)

/** Đếm từ và cặp từ liền nhau. Cặp từ lưu theo khoá Long (id trước << 32 | id sau) cho đỡ tốn bộ nhớ. */
class CorpusCounter {
    private val ids = HashMap<String, Int>()
    private val words = ArrayList<String>()
    private var counts = LongArray(1024)
    private val bigrams = HashMap<Long, Int>()

    fun add(run: List<String>) {
        var prev = -1
        for (token in run) {
            val id = idOf(token)
            counts[id]++
            if (prev >= 0) bigrams.merge((prev.toLong() shl 32) or id.toLong(), 1, Int::plus)
            prev = id
        }
    }

    /** Giữ [Limits.maxWords] từ nhiều nhất và bigram giữa các từ đó; cùng số lần thì xếp theo chữ để kết quả ổn định. */
    fun prune(limits: Limits): Counts {
        val kept = words.indices
            .filter { counts[it] >= limits.minCount }
            .sortedWith(compareByDescending<Int> { counts[it] }.thenBy { words[it] })
            .take(limits.maxWords)
        val keptSet = kept.toHashSet()
        val unigrams = kept.associate { words[it] to counts[it] }
        val pairs = bigrams.entries
            .filter { it.value >= limits.minBigramCount && prevOf(it.key) in keptSet && nextOf(it.key) in keptSet }
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .take(limits.maxBigrams)
            .associate { (words[prevOf(it.key)] to words[nextOf(it.key)]) to it.value.toLong() }
        return Counts(unigrams, pairs)
    }

    private fun idOf(token: String): Int = ids.getOrPut(token) {
        words += token
        if (words.size > counts.size) counts = counts.copyOf(counts.size * 2)
        words.size - 1
    }

    private fun prevOf(key: Long): Int = (key ushr 32).toInt()

    private fun nextOf(key: Long): Int = (key and 0xFFFFFFFFL).toInt()
}
