package vn.projectb.suggest

import java.util.Locale
import kotlin.math.ln
import vn.projectb.vietnamese.VietnameseText

/** Gợi ý từ và đoán từ tiếp theo. Gọi từ luồng chính; riêng hai từ điển được gán từ luồng nền khi nạp xong. */
class Suggester(var user: UserStore = InMemoryUserStore()) {
    @Volatile
    var vietnamese: Dictionary? = null

    @Volatile
    var english: Dictionary? = null

    /**
     * Kiểu đặt dấu của người dùng (mặc định kiểu cũ, như `KeyboardSettings.newToneStyle`). Từ điển lưu một kiểu duy
     * nhất (kiểu cũ: hòa, khỏe, thủy); gợi ý và tự sửa được viết lại theo kiểu này (hoà, khoẻ, thuỷ).
     */
    @Volatile
    var newToneStyle: Boolean = false

    /**
     * Tối đa [MAX_SUGGESTIONS] gợi ý, tốt nhất đứng đầu. [composing] rỗng thì đoán từ sau [previousWord].
     * [includeEnglish]: đang gõ tiếng Việt mà chữ đang soạn không phải tiếng Việt thì gợi ý cả từ tiếng Anh.
     */
    fun suggest(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean = false): List<Suggestion> {
        val prev = previousWord?.let { canonical(it.lowercase(Locale.ROOT)) }
        val dictionaries = dictionaries(language, includeEnglish)
        if (composing.isEmpty()) return predictNext(prev, dictionaries)
        val raw = composing.lowercase(Locale.ROOT)
        val typed = canonical(raw)
        // Người gõ kiểu mới đang ở "hoà" có thể sắp gõ "hoàn": tra cả chữ gõ nguyên văn lẫn dạng chuẩn của từ điển.
        val prefixes = if (raw == typed) listOf(typed) else listOf(typed, raw)
        val typedKey = Toneless.key(typed)
        val match = when {
            typedKey == typed -> Match.TONELESS
            Toneless.toneOf(typed) == null -> Match.STRIPPED
            else -> Match.EXACT
        }
        val pool = Pool(exactBonus(language, typed))
        for (dict in dictionaries) {
            val prevId = prev?.let(dict::idOf) ?: -1
            val offer = { id: Int -> pool.offer(canonical(dict.word(id)), typed, score(dict, id, prevId, prev)) }
            for (prefix in prefixes) dict.completions(prefix, CANDIDATES, keepTies = true).forEach(offer)
            when (match) {
                // Chưa gõ dấu nào thì khớp cả từ có dấu (khong → không, khống).
                Match.TONELESS -> dict.tonelessMatches(typed, CANDIDATES, keepTies = true).forEach(offer)
                // Có dấu phụ mà chưa có dấu thanh: Telex/VNI gõ dấu thanh sau cùng (đươ → được, đường).
                Match.STRIPPED -> dict.strippedMatches(typed, CANDIDATES, keepTies = true).forEach(offer)
                Match.EXACT -> Unit
            }
            // Từ hay đi sau từ trước có thể hiếm hơn mọi từ lọt vào CANDIDATES (chúng t → tôi): xét cả hàng bigram.
            dict.forEachNext(prevId) { id, _ -> if (matches(dict, id, prefixes, typed, typedKey, match)) offer(id) }
        }
        // Chữ đang gõ đã là một từ (có hoặc không dấu) thì không cần sửa: hoc → học chứ không → hoa.
        if (typed.length >= MIN_CORRECT_LENGTH && dictionaries.none { it.idOf(typed) >= 0 } && !isKnownWord(typed, typedKey, language, dictionaries)) {
            // Đang có từ bắt đầu bằng chữ gõ (wor → work, world) thì sửa một lỗi gõ (wor → for) ít khả năng hơn nhiều.
            val factor = if (pool.hasCompletion) CORRECTION_FACTOR_WITH_COMPLETIONS else CORRECTION_FACTOR
            for (dict in dictionaries) {
                for (candidate in corrections(typed, prev, dict).take(CORRECTIONS_SHOWN)) {
                    pool.offer(canonical(candidate.word), SuggestionKind.CORRECTION, factor * dict.scaledFrequency(candidate.weight))
                }
            }
        }
        for (word in user.completions(raw, CANDIDATES)) {
            val key = canonical(word)
            pool.offer(key, typed, USER_BASE + userBoost(prev, key))
        }
        val ranked = pool.ranked().take(MAX_SUGGESTIONS).map {
            it.copy(text = if (it.kind == SuggestionKind.TYPED) composing else CasePattern.apply(composing, styled(it.text)))
        }
        // Luôn có chính chữ đang gõ để người dùng giữ nguyên được, nhất là khi chữ đó sắp bị tự sửa.
        if (ranked.any { it.kind == SuggestionKind.TYPED }) return ranked
        return ranked.take(MAX_SUGGESTIONS - 1) + Suggestion(composing, SuggestionKind.TYPED, 0.0)
    }

    /**
     * Chữ thay cho [typed] khi chốt bằng dấu cách/dấu câu, hoặc null nếu không đủ chắc. Chế độ tiếng Việt chỉ sửa theo
     * từ điển tiếng Việt: sửa theo tiếng Anh ở đây sẽ phá chữ viết tắt kiểu "hok", "mik" thành "how", "mix".
     */
    fun autocorrect(previousWord: String?, typed: String, language: Language): String? {
        if (typed.length !in MIN_CORRECT_LENGTH..MAX_CORRECT_LENGTH) return null
        if (!typed.all { it.isLetter() || it == '\'' }) return null
        val lower = typed.lowercase(Locale.ROOT)
        val word = canonical(lower)
        val dict = (if (language == Language.VI) vietnamese else english) ?: return null
        if (dict.idOf(word) >= 0 || user.isKnown(lower) || user.isKnown(word)) return null
        when (language) {
            Language.VI -> {
                // Bộ gõ để nguyên phím thô (link, team, hok, ntn): gõ toàn chữ không dấu khi bật Telex/VNI là cố ý.
                if (word.all { it < '\u0080' }) return null
                if ((english?.idOf(word) ?: -1) >= 0) return null
                // Âm tiết đúng chính tả mà từ điển không có (từ hiếm, tên riêng) vẫn là chữ người dùng muốn gõ.
                if (VietnameseText.isSyllable(word)) return null
            }
            // Tên tiếng Việt gõ không dấu (Anh, Linh, Duc) không được thành And, Line, Due.
            Language.EN -> if (vietnamese?.hasTonelessKey(word) == true) return null
        }
        // Chỉ thiếu dấu so với một từ có trong từ điển (hoc → học): thêm dấu chỉ là gợi ý. Cũng không sửa sang từ
        // khác cách một lỗi gõ (hoc → hoa) vì người gõ gần như chắc muốn chính từ có dấu kia.
        if (dict.hasTonelessKey(Toneless.key(word))) return null
        val ranked = corrections(word, previousWord?.let { canonical(it.lowercase(Locale.ROOT)) }, dict)
        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
        if (best.weight < MIN_CORRECTION_COUNT || best.weight < DOMINANCE * runnerUp) return null
        return CasePattern.apply(typed, styled(best.word))
    }

    private enum class Match { TONELESS, STRIPPED, EXACT }

    private class Candidate(val word: String, val weight: Double)

    /** Ứng viên cách [typed] một lỗi gõ trong [dict], trọng số giảm dần. */
    private fun corrections(typed: String, prev: String?, dict: Dictionary): List<Candidate> {
        val prevId = prev?.let(dict::idOf) ?: -1
        val typedKey = Toneless.key(typed)
        val typedTone = Toneless.toneOf(typed)
        val best = HashMap<String, Double>()
        for (edit in Edits.distanceOne(typed, dict.alphabet)) {
            val id = dict.idOf(edit.text)
            if (id < 0 || isBlocked(edit.text)) continue
            // Chỉ khác dấu (khong → không) thì chỉ gợi ý, không bao giờ tự sửa.
            if (Toneless.key(edit.text) == typedKey) continue
            // Dấu thanh người dùng đã gõ là chủ ý: kái → cái được, kái → khi thì không.
            if (typedTone != null && Toneless.toneOf(edit.text) != typedTone) continue
            var weight = dict.approxCount(id)
            if (edit.adjacentSubstitution) weight *= ADJACENT_BONUS
            // Đảo hai chữ (wnat → want), thiếu dấu nháy (youre → you're) và viết k thay c (kái → cái) hay gặp hơn
            // gõ sai hẳn một chữ.
            if (edit.transposition) weight *= TRANSPOSE_BONUS
            if (edit.apostropheInsertion) weight *= APOSTROPHE_BONUS
            if (edit.sameSound && dict === vietnamese) weight *= SAME_SOUND_BONUS
            if (prevId >= 0) weight *= 1.0 + dict.bigramScore(prevId, id) / BIGRAM_DIVISOR
            if (weight > (best[edit.text] ?: 0.0)) best[edit.text] = weight
        }
        return best.map { Candidate(it.key, it.value) }.sortedWith(compareByDescending<Candidate> { it.weight }.thenBy { it.word })
    }

    private fun predictNext(prev: String?, dictionaries: List<Dictionary>): List<Suggestion> {
        if (prev == null) return emptyList()
        val pool = Pool(0.0)
        for (dict in dictionaries) {
            val prevId = dict.idOf(prev)
            if (prevId < 0) continue
            for ((id, bigram) in nextWords(dict, prevId)) {
                val word = canonical(dict.word(id))
                pool.offer(word, SuggestionKind.NEXT, W_BIGRAM * bigram / 255.0 + W_NEXT_FREQ * dict.frequency(id) / 255.0 + userBoost(prev, word))
            }
        }
        for (word in user.nextWords(styled(prev), CANDIDATES)) {
            val key = canonical(word)
            pool.offer(key, SuggestionKind.NEXT, USER_BASE + userBoost(prev, key))
        }
        return pool.ranked().take(MAX_SUGGESTIONS).map { it.copy(text = styled(it.text)) }
    }

    /** Bigram mạnh nhất sau [prevId], giữ cả các từ đồng hạng ở chỗ cắt để phần người dùng quyết định thứ tự. */
    private fun nextWords(dict: Dictionary, prevId: Int): List<Pair<Int, Int>> {
        val top = dict.nextWords(prevId, CANDIDATES)
        if (top.size < CANDIDATES) return top
        val cutoff = top.last().second
        val out = ArrayList(top)
        val seen = top.mapTo(HashSet()) { it.first }
        dict.forEachNext(prevId) { id, score -> if (score == cutoff && id !in seen && out.size < CANDIDATES * MAX_TIE_FACTOR) out += id to score }
        return out
    }

    private fun matches(dict: Dictionary, id: Int, prefixes: List<String>, typed: String, typedKey: String, match: Match): Boolean {
        val word = dict.word(id)
        if (prefixes.any { word.startsWith(it) }) return true
        return when (match) {
            Match.TONELESS -> dict.keyOf(id).startsWith(typed)
            Match.STRIPPED -> dict.keyOf(id).startsWith(typedKey) && Toneless.stripTones(word).startsWith(typed)
            Match.EXACT -> false
        }
    }

    private fun dictionaries(language: Language, includeEnglish: Boolean): List<Dictionary> = when (language) {
        Language.VI -> listOfNotNull(vietnamese, english.takeIf { includeEnglish })
        Language.EN -> listOfNotNull(english)
    }

    /**
     * [typed] là một từ có thật, chỉ có thể thiếu dấu: hoc (học) trong từ điển đang dùng; link, team ở tiếng Anh khi gõ
     * tiếng Việt; Anh, Linh ở tiếng Việt khi gõ tiếng Anh. Xét chéo ngôn ngữ chỉ khi chữ gõ toàn ASCII.
     */
    private fun isKnownWord(typed: String, typedKey: String, language: Language, dictionaries: List<Dictionary>): Boolean {
        if (dictionaries.any { it.hasTonelessKey(typedKey) }) return true
        if (typed.any { it >= '' }) return false
        return when (language) {
            Language.VI -> (english?.idOf(typed) ?: -1) >= 0
            Language.EN -> vietnamese?.hasTonelessKey(typedKey) == true
        }
    }

    /**
     * Chữ không dấu trùng một từ trong từ điển (ban, cam) được cộng [EXACT_BONUS] để người dùng gõ đúng chữ đó không bị
     * lấn. Trừ khi có từ cùng khoá thông dụng hơn hẳn (cam → cảm): khi đó chữ gõ vẫn có ô riêng ở cuối thanh gợi ý.
     */
    private fun exactBonus(language: Language, typed: String): Double {
        if (language != Language.VI || Toneless.key(typed) != typed) return EXACT_BONUS
        val dict = vietnamese ?: return EXACT_BONUS
        val id = dict.idOf(typed)
        if (id < 0) return EXACT_BONUS
        val own = dict.approxCount(id)
        return if (dict.idsWithKey(typed).any { it != id && dict.approxCount(it) >= ACCENTED_DOMINANCE * own }) 0.0 else EXACT_BONUS
    }

    private fun score(dict: Dictionary, id: Int, prevId: Int, prev: String?): Double {
        val bigram = if (prevId >= 0) dict.bigramScore(prevId, id) else 0
        return dict.frequency(id) / 255.0 + W_BIGRAM * bigram / 255.0 + userBoost(prev, canonical(dict.word(id)))
    }

    /** Dữ liệu học lưu chữ đúng như người dùng gõ, tức theo kiểu dấu của họ. */
    private fun userBoost(prev: String?, word: String): Double {
        val styledWord = styled(word)
        val pair = prev?.let { user.bigramCount(styled(it), styledWord) } ?: 0
        return W_USER * ln(1.0 + user.unigramCount(styledWord)) + W_USER_BIGRAM * ln(1.0 + pair)
    }

    private fun isBlocked(word: String): Boolean = user.isBlocked(word) || (newToneStyle && user.isBlocked(styled(word)))

    /** Dạng lưu trong từ điển: dấu đặt kiểu cũ. */
    private fun canonical(word: String): String = VietnameseText.withToneStyle(word, newStyle = false)

    private fun styled(word: String): String = if (newToneStyle) VietnameseText.withToneStyle(word, newStyle = true) else word

    /** Mỗi từ (dạng chuẩn) một mục, giữ điểm cao nhất trong các nguồn (từ điển VI, EN, dữ liệu người dùng). */
    private inner class Pool(private val exactBonus: Double) {
        private val best = HashMap<String, Suggestion>()

        /** Có ít nhất một từ khác chính chữ đang gõ. */
        var hasCompletion = false
            private set

        fun offer(word: String, typed: String, score: Double) =
            offer(word, if (word == typed) SuggestionKind.TYPED else SuggestionKind.COMPLETION, score)

        fun offer(word: String, kind: SuggestionKind, score: Double) {
            if (isBlocked(word)) return
            if (kind == SuggestionKind.COMPLETION) hasCompletion = true
            val adjusted = if (kind == SuggestionKind.TYPED) score + exactBonus else score
            val old = best[word]
            if (old == null || old.score < adjusted) best[word] = Suggestion(word, kind, adjusted)
        }

        fun ranked(): List<Suggestion> = best.values.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { it.text })
    }

    private companion object {
        const val MAX_SUGGESTIONS = 3
        const val CANDIDATES = 8
        const val MAX_TIE_FACTOR = 4
        const val W_BIGRAM = 1.5
        const val W_NEXT_FREQ = 0.25
        const val W_USER = 0.3
        const val W_USER_BIGRAM = 0.6
        const val USER_BASE = 0.4
        const val EXACT_BONUS = 0.2
        const val ACCENTED_DOMINANCE = 2.0
        const val MIN_CORRECT_LENGTH = 3
        const val MAX_CORRECT_LENGTH = 20
        const val MIN_CORRECTION_COUNT = 300.0
        const val DOMINANCE = 4.0
        const val ADJACENT_BONUS = 2.0
        const val TRANSPOSE_BONUS = 6.0
        const val APOSTROPHE_BONUS = 20.0
        const val SAME_SOUND_BONUS = 4.0
        const val BIGRAM_DIVISOR = 128.0
        const val CORRECTIONS_SHOWN = 2
        const val CORRECTION_FACTOR = 0.9
        const val CORRECTION_FACTOR_WITH_COMPLETIONS = 0.5
    }
}
