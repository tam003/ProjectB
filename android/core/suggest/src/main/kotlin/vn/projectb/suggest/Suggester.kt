package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import vn.projectb.vietnamese.VietnameseText

/** Gợi ý từ và đoán từ tiếp theo. Mọi hàm và thuộc tính (kể cả gán từ điển khi nạp xong) chỉ dùng từ luồng chính. */
class Suggester(var user: UserStore = InMemoryUserStore()) {
    var vietnamese: Dictionary? = null

    var english: Dictionary? = null

    /**
     * Kiểu đặt dấu của người dùng (mặc định kiểu cũ, như `KeyboardSettings.newToneStyle`). Từ điển lưu một kiểu duy
     * nhất (kiểu cũ: hòa, khỏe, thủy); gợi ý và tự sửa được viết lại theo kiểu này (hoà, khoẻ, thuỷ).
     */
    var newToneStyle: Boolean = false

    /**
     * Tối đa [MAX_SUGGESTIONS] gợi ý, tốt nhất đứng đầu. [composing] rỗng thì đoán từ sau [previousWord].
     * [includeEnglish]: đang gõ tiếng Việt mà chữ đang soạn không phải tiếng Việt thì gợi ý cả từ tiếng Anh.
     */
    fun suggest(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean = false): List<Suggestion> {
        val inputs = inputs()
        return compute(previousWord, composing, language, includeEnglish)
            .also { lastStrip = LastStrip(previousWord, composing, language, includeEnglish, inputs, it) }
    }

    private fun compute(previousWord: String?, composing: String, language: Language, includeEnglish: Boolean): List<Suggestion> {
        val prev = previousWord?.let(UserStore::normalize)
        val learned = Learned(prev)
        val dictionaries = dictionaries(language, includeEnglish)
        if (composing.isEmpty()) return predictNext(prev, learned, dictionaries)
        // Dấu nháy cong (don’t) tra như dấu nháy thẳng của từ điển; ô chữ đang gõ vẫn hiện đúng chữ đã gõ.
        val raw = Apostrophes.normalize(composing).lowercase(Locale.ROOT)
        val typed = canonical(raw)
        // Kiểu cũ dời dấu khi có phụ âm cuối (hòa nhưng hoàn): "hòa" hay "hoà" đều có thể sắp thành "hoàn", nên tra cả
        // chữ gõ nguyên văn, dạng chuẩn của từ điển lẫn dạng dấu kiểu mới.
        val prefixes = listOf(typed, raw, VietnameseText.withToneStyle(typed, newStyle = true)).distinct()
        val typedKey = Toneless.key(typed)
        val match = when {
            typedKey == typed -> Match.TONELESS
            Toneless.toneOf(typed) == null -> Match.STRIPPED
            else -> Match.EXACT
        }
        val pool = Pool(exactBonus(language, typed))
        for (dict in dictionaries) {
            val prevId = prev?.let(dict::idOf) ?: -1
            // Từ trong từ điển đã ở dạng chuẩn (kiểu dấu cũ, chữ thường) nên tra thẳng, không chuẩn hoá lại.
            val offer = { id: Int -> pool.offer(dict.word(id), typed, score(dict, id, prevId, learned)) }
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
            // Gõ sai dấu (cuả, tòan, đuợc, gía) thì chữ gõ không phải từ nào: đưa các từ cùng khoá không dấu lên để
            // chọn. Dấu thanh đã gõ là chủ ý: từ cùng dấu thanh đứng trước (gía → giá chứ không gia), rồi tới từ giữ
            // đúng các dấu phụ đã gõ (dựơc → dược trước được).
            if (match != Match.TONELESS && dict.idOf(typed) < 0) {
                val typedTone = Toneless.toneOf(typed)
                val typedBare = Toneless.stripTones(typed)
                for (id in dict.idsWithKey(typedKey)) {
                    val word = dict.word(id)
                    var bonus = 0.0
                    if (Toneless.toneOf(word) == typedTone) {
                        val sameMarks = hasMarksOf(typedBare, Toneless.stripTones(word))
                        // Chưa gõ dấu thanh: chỉ từ đúng dấu phụ đã gõ (huơng → hương) mới được đẩy lên, không phải mọi
                        // từ không dấu thanh cùng khoá.
                        if (typedTone != null) bonus += SAME_TONE_BONUS
                        if (sameMarks) bonus += if (typedTone != null) SAME_TONE_BONUS else 2 * SAME_TONE_BONUS
                    }
                    pool.offer(word, typed, score(dict, id, prevId, learned) + bonus)
                }
            }
        }
        // Tên tiếng Việt gõ không dấu khi đang ở tiếng Anh (Anh, Minh): chữ gõ đứng đầu, không nhường cho Anheuser, Minhaj.
        // Chỉ khi viết hoa: chữ thường (goi, tra, thu) thường là phần đầu từ tiếng Anh (going, travel, thus).
        if (language == Language.EN && composing[0].isUpperCase() && typed.length >= MIN_CORRECT_LENGTH &&
            typed.all { it < '\u0080' } && vietnamese?.hasTonelessKey(typed) == true
        ) {
            pool.offer(typed, SuggestionKind.TYPED, NAME_SCORE)
        }
        // Chữ đang gõ đã là một từ (có hoặc không dấu) thì không cần sửa: hoc → học chứ không → hoa.
        val capitalized = composing[0].isUpperCase()
        if (typed.length >= MIN_CORRECT_LENGTH && dictionaries.none { it.idOf(typed) >= 0 } && !isKnownWord(typed, typedKey, language, dictionaries)) {
            // Đang có từ bắt đầu bằng chữ gõ (wor → work, world) thì sửa một lỗi gõ (wor → for) ít khả năng hơn nhiều.
            val factor = if (pool.hasCompletion) CORRECTION_FACTOR_WITH_COMPLETIONS else CORRECTION_FACTOR
            for (dict in dictionaries) {
                for (candidate in corrections(typed, prev, dict, capitalized).take(CORRECTIONS_SHOWN)) {
                    pool.offer(candidate.word, SuggestionKind.CORRECTION, factor * dict.scaledFrequency(candidate.weight))
                }
            }
        }
        // Từ học lưu kiểu dấu cũ: "hoà" (kiểu mới) khớp hòa qua dạng chuẩn, khớp hoàn qua chữ gõ nguyên văn.
        for (prefix in prefixes) {
            for (word in user.completions(prefix, CANDIDATES)) pool.offer(word, typed, USER_BASE + learned.boost(word))
        }
        val ranked = pool.ranked().take(MAX_SUGGESTIONS).map {
            it.copy(text = if (it.kind == SuggestionKind.TYPED) composing else CasePattern.apply(composing, styled(it.text)))
        }
        // Luôn có chính chữ đang gõ để người dùng giữ nguyên được, nhất là khi chữ đó sắp bị tự sửa.
        if (ranked.any { it.kind == SuggestionKind.TYPED }) return ranked
        return ranked.take(MAX_SUGGESTIONS - 1) + Suggestion(composing, SuggestionKind.TYPED, 0.0)
    }

    /**
     * Chữ thay cho [typed] khi chốt bằng dấu cách/dấu câu, hoặc null nếu không đủ chắc. Chỉ trả đúng từ đang đứng đầu
     * thanh gợi ý, để chữ được chèn không bao giờ là chữ người dùng chưa thấy. Chế độ tiếng Việt chỉ sửa theo từ điển
     * tiếng Việt: sửa theo tiếng Anh ở đây sẽ phá chữ viết tắt kiểu "hok", "mik" thành "how", "mix".
     */
    fun autocorrect(previousWord: String?, typed: String, language: Language): String? {
        if (typed.length !in MIN_CORRECT_LENGTH..MAX_CORRECT_LENGTH) return null
        if (!typed.all { it.isLetter() || Apostrophes.isApostrophe(it) }) return null
        val lower = Apostrophes.normalize(typed).lowercase(Locale.ROOT)
        val word = canonical(lower)
        val dict = (if (language == Language.VI) vietnamese else english) ?: return null
        if (dict.idOf(word) >= 0 || user.isKnown(lower) || user.isKnown(word)) return null
        val key = Toneless.key(word)
        when (language) {
            Language.VI -> {
                // Bộ gõ để nguyên phím thô (link, team, hok, ntn): gõ toàn chữ không dấu khi bật Telex/VNI là cố ý.
                if (word.all { it < '\u0080' }) return null
                // Âm tiết đúng chính tả mà từ điển không có (từ hiếm, tên riêng) vẫn là chữ người dùng muốn gõ.
                if (VietnameseText.isSyllable(word)) return null
                // Chưa có dấu thanh mà các dấu phụ đã gõ là phần đầu của một từ (đươ → được): người dùng đang gõ dở,
                // Telex/VNI gõ dấu thanh sau cùng. Sửa lúc này sẽ bỏ mất dấu đã gõ (đươ → đưa).
                if (Toneless.toneOf(word) == null && dict.strippedMatches(word, 1).isNotEmpty()) return null
            }
            Language.EN -> {
                if (lower in EN_SLANG) return null
                // Viết hoa, thêm s vào một từ có thật: tên riêng số nhiều (Bostons, Kennedys), không phải lỗi gõ.
                if (typed[0].isUpperCase() && lower.endsWith("s") && dict.idOf(lower.dropLast(1)) >= 0) return null
                // Tên tiếng Việt gõ không dấu (Anh, Linh, Duc) không được thành And, Line, Due.
                if (vietnamese?.hasTonelessKey(word) == true) return null
            }
        }
        val prev = previousWord?.let(UserStore::normalize)
        val best = if (dict.hasTonelessKey(key)) {
            // Chỉ thiếu dấu so với một từ (hoc → học) thì thêm dấu chỉ là gợi ý; sai chỗ dấu (cuả, tòan) thì sửa sang
            // từ cùng khoá, cùng dấu thanh, giữ dấu phụ đã gõ. Không sửa sang từ khác cách một lỗi gõ (hoc → hoa).
            if (language != Language.VI) return null
            sameKeyFix(word, key, dict) ?: return null
        } else {
            val ranked = corrections(word, prev, dict, typed[0].isUpperCase())
            val first = ranked.firstOrNull() ?: return null
            val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
            if (first.weight < MIN_CORRECTION_COUNT || first.weight < DOMINANCE * runnerUp) return null
            first
        }
        // Có từ bắt đầu bằng chữ đang gõ mà thông dụng ít nhất bằng từ sửa (sto → stock, story): có thể chỉ là gõ dở.
        val bestFrequency = dict.frequency(dict.idOf(best.word))
        if (dict.completions(word, 1).any { dict.frequency(it) >= bestFrequency }) return null
        val shown = shownStrip(previousWord, typed, language).firstOrNull() ?: return null
        if (shown.kind == SuggestionKind.TYPED || canonical(shown.text.lowercase(Locale.ROOT)) != best.word) return null
        return CasePattern.apply(typed, styled(best.word))
    }

    /**
     * Thanh gợi ý đang hiện cho [typed]: lúc chốt từ, IME vừa gọi [suggest] với đúng chữ đó nên dùng lại, không tính
     * lại. Chỉ dùng lại khi từ điển, kho dữ liệu học và kiểu dấu vẫn là những cái đã dùng để tính.
     */
    private fun shownStrip(previousWord: String?, typed: String, language: Language): List<Suggestion> {
        val last = lastStrip
        val inputs = inputs()
        // Thanh gợi ý có tiếng Anh (chữ không phải tiếng Việt) không dùng lại: tự sửa không được tuỳ vào thanh gợi ý có hiện
        // hay không.
        if (last != null && inputs.revision != null && last.previousWord == previousWord && last.composing == typed &&
            last.language == language && !last.includeEnglish && last.inputs == inputs
        ) {
            return last.result
        }
        return suggest(previousWord, typed, language)
    }

    /** Từ cùng khoá không dấu với [word], cùng dấu thanh và đúng các dấu phụ đã gõ (cuả → của, gía → giá). */
    private fun sameKeyFix(word: String, key: String, dict: Dictionary): Candidate? {
        val tone = Toneless.toneOf(word)
        val bare = Toneless.stripTones(word)
        val ranked = dict.idsWithKey(key)
            .map(dict::word)
            .filter { Toneless.toneOf(it) == tone && hasMarksOf(bare, Toneless.stripTones(it)) && !isBlocked(it) }
            .map { Candidate(it, dict.approxCount(dict.idOf(it))) }
            .sortedByDescending { it.weight }
        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.weight ?: 0.0
        // Không cần [MIN_CORRECTION_COUNT]: cùng chữ, cùng dấu phụ, cùng dấu thanh, chỉ khác chỗ đặt dấu (chữ gõ không
        // phải âm tiết đúng), nên từ hiếm (đói, chuối) cũng chắc là từ người dùng muốn gõ.
        return best.takeIf { it.weight >= DOMINANCE * runnerUp }
    }

    /**
     * [candidate] (đã bỏ dấu thanh) có đúng các dấu phụ của [typed]: không thêm, không bớt, không đổi (dâù → dầu chứ
     * không đầu, lôị → lội chứ không lợi). Riêng uơ → ươ: Telex/VNI dễ để sót móc của u (đuợc → được).
     */
    private fun hasMarksOf(typed: String, candidate: String): Boolean =
        candidate == typed || candidate == typed.replace("uơ", "ươ")

    private enum class Match { TONELESS, STRIPPED, EXACT }

    private class Candidate(val word: String, val weight: Double)

    /**
     * Ứng viên cách [typed] một lỗi gõ trong [dict], trọng số giảm dần. [capitalized]: chữ gõ viết hoa chữ đầu. Lúc chốt
     * từ, [autocorrect] cần đúng danh sách [suggest] vừa tính cho chữ đó: giữ lại kết quả gần nhất thay vì sinh lại
     * hơn nghìn phép sửa.
     */
    private fun corrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val key = CorrectionKey(typed, prev, dict, capitalized, inputs())
        lastCorrections?.let { (oldKey, result) -> if (key.inputs.revision != null && oldKey == key) return result }
        return computeCorrections(typed, prev, dict, capitalized).also { lastCorrections = key to it }
    }

    private fun computeCorrections(typed: String, prev: String?, dict: Dictionary, capitalized: Boolean): List<Candidate> {
        val prevId = prev?.let(dict::idOf) ?: -1
        // Sinh lỗi gõ từ dạng kiểu cũ như từ điển: hoàa (kiểu mới) → hòaa → hòa; xoá chữ a cuối của hoàa thì ra hoàn.
        val source = oldStyleVariant(typed)
        val typedKey = Toneless.key(source)
        val typedTone = Toneless.toneOf(source)
        val best = HashMap<String, Double>()
        for (edit in Edits.distanceOne(source, dict.alphabet)) {
            if (dropsMark(edit)) continue
            // Tên riêng số nhiều (Bostons) không phải sở hữu thiếu dấu nháy (Boston's).
            if (capitalized && edit.apostropheInsertion && edit.text.endsWith("'s") && source.endsWith("s")) continue
            val text = if (mayBeNewStyle(edit.text)) canonical(edit.text) else edit.text
            val id = dict.idOf(text)
            if (id < 0 || isBlocked(text)) continue
            // Chỉ khác dấu (khong → không) thì chỉ gợi ý, không bao giờ tự sửa.
            if (Toneless.key(text) == typedKey) continue
            // Dấu thanh người dùng đã gõ là chủ ý: kái → cái được, kái → khi thì không.
            if (typedTone != null && Toneless.toneOf(text) != typedTone) continue
            var weight = dict.approxCount(id)
            if (edit.adjacentSubstitution) weight *= ADJACENT_BONUS
            // Đảo hai chữ (wnat → want), thiếu dấu nháy (youre → you're) và viết k thay c (kái → cái) hay gặp hơn
            // gõ sai hẳn một chữ.
            if (edit.transposition) weight *= TRANSPOSE_BONUS
            if (edit.apostropheInsertion) weight *= APOSTROPHE_BONUS
            if (edit.sameSound && dict === vietnamese) weight *= SAME_SOUND_BONUS
            if (prevId >= 0) weight *= 1.0 + dict.bigramScore(prevId, id) / BIGRAM_DIVISOR
            if (weight > (best[text] ?: 0.0)) best[text] = weight
        }
        return best.map { Candidate(it.key, it.value) }.sortedWith(compareByDescending<Candidate> { it.weight }.thenBy { it.word })
    }

    /**
     * Dấu phụ đã gõ (â ă ê ô ơ ư đ) là chủ ý như dấu thanh: không xoá, không thay bằng chữ khác. Chỉ cho đổi sang chữ
     * cùng phím cùng dấu phụ khác (ô ↔ ơ, â ↔ ă) hoặc cùng chữ khác dấu thanh.
     */
    private fun dropsMark(edit: Edit): Boolean {
        val removed = edit.removed?.let { Toneless.stripTones(it.toString())[0] } ?: return false
        if (removed !in MARKED) return false
        val added = edit.added?.let { Toneless.stripTones(it.toString())[0] } ?: return true
        return !isSameKeyMark(removed, added)
    }

    private fun isSameKeyMark(typed: Char, other: Char): Boolean =
        typed == other || SIBLING_MARKS.any { typed in it && other in it }

    /** Có thể là dấu đặt kiểu mới: oà, oé, uỳ... Chỉ những chữ này mới cần đổi về kiểu cũ trước khi tra từ điển. */
    private fun mayBeNewStyle(text: String): Boolean {
        for (i in 1 until text.length) {
            val base = NEW_STYLE_TONED[text[i]] ?: continue
            if ((base == 'y' && text[i - 1] == 'u') || (base != 'y' && text[i - 1] == 'o')) return true
        }
        return false
    }

    /**
     * [typed] gõ kiểu mới mà thừa một chữ (hoàa, khoẻe, thuỷy, tuỳy) không phải âm tiết nên không đổi kiểu được: dời
     * dấu từ a, e (sau o) hay y (sau u) lên o, u khi sau đó là hết chữ hoặc chính chữ ấy gõ lặp. Có phụ âm cuối (hoàn)
     * thì kiểu cũ cũng đặt dấu như thế, giữ nguyên; qu + y (quý) là âm đệm nên cũng giữ nguyên.
     */
    private fun oldStyleVariant(typed: String): String {
        for (i in 1 until typed.length) {
            val base = NEW_STYLE_TONED[typed[i]] ?: continue
            val glide = typed[i - 1]
            if (!(base == 'y' && glide == 'u') && !(base != 'y' && glide == 'o')) continue
            if (i >= 2 && (typed[i - 2] in VOWELS || typed[i - 2] == 'q')) continue
            if (i + 1 < typed.length && typed[i + 1] != base) continue
            val tone = Toneless.toneOf(typed[i].toString()) ?: continue
            val toned = Normalizer.normalize("$glide$tone", Normalizer.Form.NFC)
            return typed.substring(0, i - 1) + toned + base + typed.substring(i + 1)
        }
        return typed
    }

    private fun predictNext(prev: String?, learned: Learned, dictionaries: List<Dictionary>): List<Suggestion> {
        if (prev == null) return emptyList()
        val pool = Pool(0.0)
        for (dict in dictionaries) {
            val prevId = dict.idOf(prev)
            if (prevId < 0) continue
            for ((id, bigram) in nextWords(dict, prevId)) {
                val word = dict.word(id)
                pool.offer(word, SuggestionKind.NEXT, W_BIGRAM * bigram / 255.0 + W_NEXT_FREQ * dict.frequency(id) / 255.0 + learned.boost(word))
            }
        }
        for (word in user.nextWords(prev, CANDIDATES)) pool.offer(word, SuggestionKind.NEXT, USER_BASE + learned.boost(word))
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
        if (typed.any { it >= '\u0080' }) return false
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

    private fun score(dict: Dictionary, id: Int, prevId: Int, learned: Learned): Double {
        val bigram = if (prevId >= 0) dict.bigramScore(prevId, id) else 0
        return dict.frequency(id) / 255.0 + W_BIGRAM * bigram / 255.0 + learned.boost(dict.word(id))
    }

    /**
     * Điểm cộng từ dữ liệu học cho một lần gợi ý sau [prev] (dạng chuẩn). Dữ liệu học lưu theo dạng chuẩn
     * ([UserStore.normalize]) như từ điển nên tra thẳng; hàng bigram của [prev] lấy một lần cho mọi ứng viên.
     */
    private inner class Learned(private val prev: String?) {
        private val row: Map<String, Int>? = prev?.let(user::bigramRowNormalized)

        fun boost(word: String): Double {
            val pair = when {
                prev == null -> 0
                row != null -> row[word] ?: 0
                else -> user.bigramCount(prev, word)
            }
            val uses = user.unigramCountNormalized(word)
            if (uses == 0 && pair == 0) return 0.0
            return W_USER * ln(1.0 + uses) + W_USER_BIGRAM * ln(1.0 + pair)
        }
    }

    /** [word] ở dạng chuẩn (từ điển, dữ liệu học); kho tự chuẩn hoá khi lưu nên chữ kiểu mới cũng đã thành dạng này. */
    private fun isBlocked(word: String): Boolean = user.isBlockedNormalized(word)

    /**
     * Những thứ quyết định kết quả [suggest] ngoài tham số: đổi một cái thì thanh gợi ý cũ không còn đúng. [revision]
     * theo dõi dữ liệu học (chặn từ sau khi thanh gợi ý đã tính); null thì không dùng lại kết quả nào.
     */
    private data class Inputs(
        val vietnamese: Dictionary?,
        val english: Dictionary?,
        val user: UserStore,
        val revision: Long?,
        val newToneStyle: Boolean,
    )

    private fun inputs() = Inputs(vietnamese, english, user, user.revision, newToneStyle)

    private class LastStrip(
        val previousWord: String?,
        val composing: String,
        val language: Language,
        val includeEnglish: Boolean,
        val inputs: Inputs,
        val result: List<Suggestion>,
    )

    // Thanh gợi ý tính gần nhất (luồng chính), để autocorrect lúc chốt từ không tính lại.
    private var lastStrip: LastStrip? = null

    private data class CorrectionKey(
        val typed: String,
        val prev: String?,
        val dict: Dictionary,
        val capitalized: Boolean,
        val inputs: Inputs,
    )

    private var lastCorrections: Pair<CorrectionKey, List<Candidate>>? = null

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
        const val APOSTROPHE_BONUS = 50.0
        const val SAME_SOUND_BONUS = 4.0
        const val BIGRAM_DIVISOR = 128.0
        const val CORRECTIONS_SHOWN = 2
        const val CORRECTION_FACTOR = 0.9
        const val CORRECTION_FACTOR_WITH_COMPLETIONS = 0.5

        // Cao hơn mọi điểm từ điển (tần suất + bigram + dữ liệu học đều dưới 10).
        const val NAME_SCORE = 10.0

        // Lớn hơn chênh lệch tần suất (0..1): từ cùng dấu thanh với chữ gõ sai chỗ dấu đứng trước từ khác dấu thanh.
        const val SAME_TONE_BONUS = 1.0

        const val MARKED = "âăêôơưđ"
        val SIBLING_MARKS = listOf("ôơ", "âă")
        const val VOWELS = "aăâeêioôơuưy"

        /** Chữ a, e, y có dấu thanh → chữ gốc: chỗ kiểu mới đặt dấu trong oa, oe, uy. */
        val NEW_STYLE_TONED: Map<Char, Char> = "áàảãạéèẻẽẹýỳỷỹỵ".associateWith { Toneless.key(it.toString())[0] }

        // Chữ tiếng Anh thân mật hay gõ tắt: đúng ý người gõ, không phải lỗi (pls → plus, hehe → here).
        val EN_SLANG = setOf(
            "pls", "plz", "hehe", "haha", "hows", "lol", "lmao", "omg", "btw", "idk", "imo", "tbh", "thx", "brb",
            "gonna", "wanna", "gotta", "kinda", "yep", "yup", "nope", "nah", "hmm", "ugh", "cuz", "tho",
        )
    }
}
