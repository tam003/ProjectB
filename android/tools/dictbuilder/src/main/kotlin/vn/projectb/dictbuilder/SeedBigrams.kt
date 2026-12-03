package vn.projectb.dictbuilder

import java.io.File
import vn.projectb.suggest.Language

/**
 * Cặp từ hội thoại tự soạn (`seed/vi-bigrams.tsv`, mỗi dòng `từ trước<TAB>từ sau`, `#` là chú thích). Kho văn bản là
 * tin tức nên thiếu những cặp hay gõ khi nhắn tin (xin chào, cảm ơn, dạ vâng); các cặp này được cộng thêm lúc dựng.
 */
object SeedBigrams {
    /** Ném [IllegalArgumentException] kèm số dòng nếu dòng sai dạng hoặc có chữ không phải âm tiết tiếng Việt. */
    fun read(file: File): List<Pair<String, String>> {
        val tokenizer = Tokenizer(Language.VI)
        val pairs = ArrayList<Pair<String, String>>()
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
            pairs += words[0] to words[1]
        }
        return pairs
    }

    /**
     * Cộng [pairs] vào [counts]: mỗi cặp được thêm [BOOST] lần số lần của cặp mạnh nhất cùng từ trước (ít nhất
     * [FLOOR]). Bigram lưu theo log nên gấp vài lần mới đủ thắng từ sau phổ biến hơn hẳn (cảm thấy so với cảm ơn) khi
     * đoán từ tiếp theo. Không cặp nào vượt cặp mạnh nhất của cả kho văn bản: thang điểm bigram tính theo cặp lớn nhất,
     * đẩy nó lên sẽ kéo điểm mọi cặp khác xuống. Từ chưa có trong từ điển được thêm với [Limits.minCount] lần.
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
        for (pair in pairs) {
            val existing = counts.bigrams[pair] ?: 0L
            val boost = maxOf(BOOST * (strongest[pair.first] ?: 0L), FLOOR)
            bigrams[pair] = maxOf(existing, minOf(existing + boost, cap))
        }
        return Counts(unigrams, bigrams)
    }

    private const val BOOST = 3L
    private const val FLOOR = 100L
}
