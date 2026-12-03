package vn.projectb.suggest

import java.util.Locale
import kotlin.math.ln

/** Gợi ý từ và đoán từ tiếp theo. Gọi từ luồng chính; riêng hai từ điển được gán từ luồng nền khi nạp xong. */
class Suggester(var user: UserStore = InMemoryUserStore()) {
    @Volatile
    var vietnamese: Dictionary? = null

    @Volatile
    var english: Dictionary? = null

    /**
     * Tối đa [MAX_SUGGESTIONS] gợi ý, tốt nhất đứng đầu. [composing] rỗng thì đoán từ sau [previousWord].
     * [includeEnglish]: đang gõ tiếng Việt mà chữ đang soạn không phải tiếng Việt thì gợi ý cả từ tiếng Anh.
     */
    fun suggest(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean = false): List<Suggestion> {
        val prev = previousWord?.lowercase(Locale.ROOT)
        val dictionaries = dictionaries(language, includeEnglish)
        if (composing.isEmpty()) return predictNext(prev, dictionaries)
        val typed = composing.lowercase(Locale.ROOT)
        val pool = Pool()
        val accentFree = Toneless.key(typed) == typed
        for (dict in dictionaries) {
            val prevId = prev?.let(dict::idOf) ?: -1
            for (id in dict.completions(typed, CANDIDATES)) {
                pool.offer(dict.word(id), kindFor(dict.word(id), typed), score(dict, id, prevId, prev))
            }
            // Chưa gõ dấu nào thì khớp cả từ có dấu (khong → không, khống).
            if (accentFree) {
                for (id in dict.tonelessMatches(typed, CANDIDATES)) {
                    pool.offer(dict.word(id), kindFor(dict.word(id), typed), score(dict, id, prevId, prev))
                }
            }
        }
        for (word in user.completions(typed, CANDIDATES)) pool.offer(word, kindFor(word, typed), USER_BASE + userBoost(prev, word))
        val ranked = pool.ranked().take(MAX_SUGGESTIONS).map { it.copy(text = CasePattern.apply(composing, it.text)) }
        // Luôn có chính chữ đang gõ để người dùng giữ nguyên được, nhất là khi chữ đó sắp bị tự sửa.
        if (ranked.any { it.kind == SuggestionKind.TYPED }) return ranked
        return ranked.take(MAX_SUGGESTIONS - 1) + Suggestion(composing, SuggestionKind.TYPED, 0.0)
    }

    private fun predictNext(prev: String?, dictionaries: List<Dictionary>): List<Suggestion> {
        if (prev == null) return emptyList()
        val pool = Pool()
        for (dict in dictionaries) {
            val prevId = dict.idOf(prev)
            if (prevId < 0) continue
            for ((id, bigram) in dict.nextWords(prevId, CANDIDATES)) {
                val word = dict.word(id)
                pool.offer(word, SuggestionKind.NEXT, W_BIGRAM * bigram / 255.0 + W_NEXT_FREQ * dict.frequency(id) / 255.0 + userBoost(prev, word))
            }
        }
        for (word in user.nextWords(prev, CANDIDATES)) pool.offer(word, SuggestionKind.NEXT, USER_BASE + userBoost(prev, word))
        return pool.ranked().take(MAX_SUGGESTIONS)
    }

    private fun dictionaries(language: Language, includeEnglish: Boolean): List<Dictionary> = when (language) {
        Language.VI -> listOfNotNull(vietnamese, english.takeIf { includeEnglish })
        Language.EN -> listOfNotNull(english)
    }

    private fun score(dict: Dictionary, id: Int, prevId: Int, prev: String?): Double {
        val bigram = if (prevId >= 0) dict.bigramScore(prevId, id) else 0
        return dict.frequency(id) / 255.0 + W_BIGRAM * bigram / 255.0 + userBoost(prev, dict.word(id))
    }

    private fun userBoost(prev: String?, word: String): Double {
        val pair = prev?.let { user.bigramCount(it, word) } ?: 0
        return W_USER * ln(1.0 + user.unigramCount(word)) + W_USER_BIGRAM * ln(1.0 + pair)
    }

    private fun kindFor(word: String, typed: String) =
        if (word == typed) SuggestionKind.TYPED else SuggestionKind.COMPLETION

    /** Mỗi từ một mục, giữ điểm cao nhất trong các nguồn (từ điển VI, EN, dữ liệu người dùng). */
    private inner class Pool {
        private val best = HashMap<String, Suggestion>()

        fun offer(word: String, kind: SuggestionKind, score: Double) {
            if (user.isBlocked(word)) return
            val adjusted = if (kind == SuggestionKind.TYPED) score + EXACT_BONUS else score
            val old = best[word]
            if (old == null || old.score < adjusted) best[word] = Suggestion(word, kind, adjusted)
        }

        fun ranked(): List<Suggestion> = best.values.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { it.text })
    }

    private companion object {
        const val MAX_SUGGESTIONS = 3
        const val CANDIDATES = 8
        const val W_BIGRAM = 1.5
        const val W_NEXT_FREQ = 0.25
        const val W_USER = 0.3
        const val W_USER_BIGRAM = 0.6
        const val USER_BASE = 0.4
        const val EXACT_BONUS = 0.2
    }
}
