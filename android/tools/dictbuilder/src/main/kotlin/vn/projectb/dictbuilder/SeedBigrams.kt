package vn.projectb.dictbuilder

import java.io.File
import vn.projectb.suggest.Language

/**
 * Cặp từ hội thoại tự soạn (`seed/vi-bigrams.tsv`, mỗi dòng `từ trước<TAB>từ sau`, `#` là chú thích). Kho văn bản là
 * tin tức nên thiếu những cặp hay gõ khi nhắn tin (xin chào, cảm ơn, dạ vâng); các cặp này được cộng thêm lúc dựng.
 */
object SeedBigrams {
    /**
     * Ném [IllegalArgumentException] kèm số dòng nếu dòng sai dạng, có chữ không phải âm tiết tiếng Việt, hoặc một từ
     * trước có quá [MAX_PER_PREV] cặp: thanh gợi ý chỉ có ba ô, cặp tự soạn không được chiếm hết chỗ của kho văn bản.
     */
    fun read(file: File): List<Pair<String, String>> {
        val tokenizer = Tokenizer(Language.VI)
        val pairs = ArrayList<Pair<String, String>>()
        val perPrev = HashMap<String, Int>()
        file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
            val text = line.trim()
            if (text.isEmpty() || text.startsWith("#")) return@forEachIndexed
            val parts = text.split('\t')
            require(parts.size == 2) { "${file.name} dòng ${index + 1}: cần đúng hai từ cách nhau bằng tab" }
            val words = parts.map { part ->
                // Qua chính bộ tách từ của kho văn bản để cặp tự soạn rơi đúng vào mục đã đếm (cùng kiểu đặt dấu).
                tokenizer.runs(part).singleOrNull()?.singleOrNull()
                    ?: throw IllegalArgumentException("${file.name} dòng ${index + 1}: \"$part\" không phải âm tiết tiếng Việt")
            }
            val count = perPrev.merge(words[0], 1, Int::plus)!!
            require(count <= MAX_PER_PREV) { "${file.name} dòng ${index + 1}: \"${words[0]}\" đã có $MAX_PER_PREV cặp" }
            pairs += words[0] to words[1]
        }
        return pairs
    }

    /**
     * Nâng [pairs] trong [counts] theo thứ tự trong file: cặp đầu tiên của một từ trước lên [FIRST_FACTOR] lần cặp mạnh
     * nhất cùng từ trước trong kho văn bản, ít nhất [FLOOR] (đứng đầu, thắng cảm thấy so với cảm ơn); cặp thứ hai lên
     * [SECOND_FACTOR] lần (dưới cặp mạnh nhất của kho, để thanh gợi ý vẫn còn từ của kho văn bản). Không cộng dồn: cặp
     * kho văn bản đã đếm cao hơn thì giữ nguyên. Không cặp nào vượt cặp mạnh nhất của cả kho văn bản: thang điểm bigram
     * tính theo cặp lớn nhất, đẩy nó lên sẽ kéo điểm mọi cặp khác xuống. Từ chưa có trong từ điển được thêm với
     * [Limits.minCount] lần.
     */
    fun merge(counts: Counts, pairs: List<Pair<String, String>>, limits: Limits): Counts {
        val unigrams = counts.unigrams.toMutableMap()
        for ((prev, next) in pairs) {
            unigrams.putIfAbsent(prev, limits.minCount)
            unigrams.putIfAbsent(next, limits.minCount)
        }
        val strongest = HashMap<String, Long>()
        for ((pair, count) in counts.bigrams) strongest.merge(pair.first, count, ::maxOf)
        val cap = maxOf(counts.bigrams.values.maxOrNull() ?: 0L, FLOOR)
        val bigrams = counts.bigrams.toMutableMap()
        val rank = HashMap<String, Int>()
        for (pair in pairs) {
            val reference = strongest[pair.first] ?: 0L
            val target = if (rank.merge(pair.first, 1, Int::plus) == 1) {
                maxOf((FIRST_FACTOR * reference).toLong(), FLOOR)
            } else {
                // Không có sàn [FLOOR] ở đây: từ trước ít gặp thì sàn sẽ đẩy cặp thứ hai lên trên cặp của kho văn bản.
                maxOf((SECOND_FACTOR * (if (reference > 0) reference else FLOOR)).toLong(), 1L)
            }
            val existing = counts.bigrams[pair] ?: 0L
            bigrams[pair] = maxOf(existing, minOf(target, cap))
        }
        return Counts(unigrams, bigrams)
    }

    const val MAX_PER_PREV = 2
    private const val FIRST_FACTOR = 4.0
    private const val SECOND_FACTOR = 0.5
    private const val FLOOR = 100L
}
