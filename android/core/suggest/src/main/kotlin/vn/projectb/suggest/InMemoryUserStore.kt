package vn.projectb.suggest

import java.util.TreeMap
import java.util.TreeSet

class InMemoryUserStore : UserStore {
    private val unigrams = TreeMap<String, Int>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private val personal = TreeSet<String>()
    private val blocked = HashSet<String>()
    private var changes = 0L

    override val revision: Long get() = changes

    fun load(snapshot: UserSnapshot) {
        clearLearned()
        // Dữ liệu ghi trước khi chuẩn hoá kiểu dấu có thể có cả hoà lẫn hòa: cộng lại thành một từ.
        snapshot.unigrams.forEach { (word, count) -> unigrams.merge(norm(word), count, Int::plus) }
        snapshot.bigrams.forEach { (pair, count) ->
            bigrams.getOrPut(norm(pair.first)) { HashMap() }.merge(norm(pair.second), count, Int::plus)
        }
        snapshot.personal.mapTo(personal, ::norm)
        snapshot.blocked.mapTo(blocked, ::norm)
    }

    override fun unigramCount(word: String): Int = unigrams[norm(word)] ?: 0

    override fun bigramCount(prev: String, word: String): Int = bigrams[norm(prev)]?.get(norm(word)) ?: 0

    override fun nextWords(prev: String, limit: Int): List<String> =
        bigrams[norm(prev)].orEmpty().entries
            // Cặp gõ một lần có thể là lỗi gõ, như với từ đơn (LEARNED_MIN).
            .filter { it.value >= UserStore.LEARNED_MIN && it.key !in blocked }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    override fun completions(prefix: String, limit: Int): List<String> {
        val start = UserStore.normalizePrefix(prefix)
        if (start.isEmpty()) return emptyList()
        val end = start + Char.MAX_VALUE
        val learned = unigrams.subMap(start, end).filterValues { it >= UserStore.LEARNED_MIN }.keys
        return (learned + personal.subSet(start, end))
            .filter { it !in blocked }
            .sortedByDescending { unigrams[it] ?: 0 }
            .take(limit)
    }

    override fun isKnown(word: String): Boolean {
        val w = norm(word)
        return w in personal || (unigrams[w] ?: 0) >= UserStore.LEARNED_MIN
    }

    override fun isBlocked(word: String): Boolean = norm(word) in blocked

    override fun unigramCountNormalized(word: String): Int = unigrams[word] ?: 0

    override fun isBlockedNormalized(word: String): Boolean = word in blocked

    override fun bigramRowNormalized(prev: String): Map<String, Int> = bigrams[prev] ?: emptyMap()

    override fun record(prev: String?, word: String) {
        changes++
        val w = norm(word)
        unigrams.merge(w, 1, Int::plus)
        if (prev != null) bigrams.getOrPut(norm(prev)) { HashMap() }.merge(w, 1, Int::plus)
    }

    override fun addPersonal(word: String) {
        changes++
        val w = norm(word)
        personal += w
        blocked -= w
    }

    override fun removeWord(word: String) {
        changes++
        val w = norm(word)
        personal -= w
        unigrams.remove(w)
        bigrams.remove(w)
        bigrams.values.forEach { it.remove(w) }
        blocked += w
    }

    override fun clearLearned() {
        changes++
        unigrams.clear()
        bigrams.clear()
        personal.clear()
        blocked.clear()
    }

    private fun norm(word: String) = UserStore.normalize(word)
}
