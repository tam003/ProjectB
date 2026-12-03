package vn.projectb.vietnamese

/** [finished] là chữ ghi ra khi chốt từ, null nếu chốt như vậy không phải âm tiết tiếng Việt. */
internal data class ComposeResult(val text: String, val transformed: Boolean, val valid: Boolean, val finished: String?)

/** Dựng một từ từ chuỗi phím thô. Luôn dựng lại từ đầu nên bỏ dấu ở vị trí nào cũng ra cùng kết quả. */
internal class Composer private constructor(private val config: EngineConfig) {
    private val letters = mutableListOf<Letter>()
    private var tone = Tone.NONE
    private var transformed = false
    private val disabledKeys = mutableSetOf<Char>()
    private var insertedUIndex = -1

    /** Vị trí các chữ sinh ra khi gõ lặp để huỷ dấu (ass → as). */
    private val undoLiterals = mutableSetOf<Int>()

    private fun feed(key: Char) {
        val k = key.lowercaseChar()
        if (k !in disabledKeys && transform(key, k)) {
            transformed = true
        } else {
            appendLiteral(key)
        }
    }

    private fun transform(key: Char, k: Char): Boolean = when (config.method) {
        InputMethod.TELEX -> telex(key, k)
        InputMethod.VNI -> vni(key, k)
        InputMethod.VIQR -> viqr(key, k)
    }

    private fun telex(key: Char, k: Char): Boolean {
        TELEX_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            'z' -> clearTone()
            'a', 'e', 'o' -> circumflex(key, k.toString())
            'w' -> hornOrBreve(key, allowBreve = true) || insertU(key)
            // `dd` chỉ thành `đ` khi gõ liền ở đầu từ, để "did", "dad" không bị biến đổi.
            'd' -> letters.size == 1 && stroke(key)
            '[' -> config.telexBrackets && insertHorned('o')
            ']' -> config.telexBrackets && insertHorned('u')
            else -> false
        }
    }

    private fun vni(key: Char, k: Char): Boolean {
        VNI_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            '0' -> clearTone()
            '6' -> circumflex(key, "aeo")
            '7' -> hornOrBreve(key, allowBreve = false)
            '8' -> breve(key)
            '9' -> stroke(key)
            else -> false
        }
    }

    private fun viqr(key: Char, k: Char): Boolean {
        VIQR_TONES[k]?.let { return setTone(it, key) }
        return when (k) {
            '^' -> circumflex(key, "aeo")
            '+' -> hornOrBreve(key, allowBreve = false)
            '(' -> breve(key)
            'd' -> letters.size == 1 && stroke(key)
            else -> false
        }
    }

    private fun breve(key: Char): Boolean {
        val i = lastInNucleus { it.base == 'a' } ?: return false
        return toggle(key, listOf(i), Mark.BREVE)
    }

    private fun setTone(newTone: Tone, key: Char): Boolean {
        if (Nucleus.find(letters) == null) return false
        if (tone == newTone) return undo(key) { tone = Tone.NONE }
        tone = newTone
        return true
    }

    private fun clearTone(): Boolean {
        if (tone == Tone.NONE) return false
        tone = Tone.NONE
        return true
    }

    private fun circumflex(key: Char, bases: String): Boolean {
        val i = lastInNucleus { it.base in bases } ?: return false
        if (letters[i].mark == Mark.CIRCUMFLEX) return undo(key) { setMark(i, Mark.NONE) }
        setMark(i, Mark.CIRCUMFLEX)
        return true
    }

    private fun hornOrBreve(key: Char, allowBreve: Boolean): Boolean {
        val nucleus = Nucleus.find(letters) ?: return false
        // `ua` + w là `ưa` (mưa, cửa), không phải `uă`: `uă` chỉ có sau `q`, mà `u` của `qu` không nằm trong cụm.
        val u = nucleus.firstOrNull { it < nucleus.last && letters[it].base == 'u' && letters[it + 1].base in "oa" }
        if (u != null) {
            val horned = if (letters[u + 1].base == 'o') listOf(u, u + 1) else listOf(u)
            return toggle(key, horned, Mark.HORN)
        }
        if (allowBreve) lastInNucleus { it.base == 'a' }?.let { return toggle(key, listOf(it), Mark.BREVE) }
        lastInNucleus { it.base == 'o' }?.let { return toggle(key, listOf(it), Mark.HORN) }
        nucleus.firstOrNull { letters[it].base == 'u' }?.let { return toggle(key, listOf(it), Mark.HORN) }
        return false
    }

    private fun stroke(key: Char): Boolean {
        if (letters.firstOrNull()?.base != 'd') return false
        if (letters[0].mark == Mark.STROKE) return undo(key) { setMark(0, Mark.NONE) }
        setMark(0, Mark.STROKE)
        return true
    }

    private fun toggle(key: Char, indices: List<Int>, mark: Mark): Boolean {
        if (indices.any { letters[it].mark != mark }) {
            indices.forEach { setMark(it, mark) }
            return true
        }
        return undo(key) {
            // `ư` sinh ra từ phím `w` đứng riêng thì huỷ bằng cách bỏ hẳn nó, để "ww" ra "w" chứ không ra "uw".
            if (indices == listOf(insertedUIndex)) {
                removeLetter(insertedUIndex)
                insertedUIndex = -1
            } else {
                indices.forEach { setMark(it, Mark.NONE) }
            }
        }
    }

    private fun insertU(key: Char): Boolean {
        if (!config.telexWAsU) return false
        insertedUIndex = letters.size
        letters += Letter('u', Mark.HORN, key.isUpperCase())
        return true
    }

    /**
     * Phím ngoặc không có dạng hoa nên theo hoa thường của từ: cả từ đã viết hoa thì viết hoa (TR] → TRƯ),
     * còn một chữ hoa đứng đầu chỉ là viết hoa chữ đầu (T] → Tư).
     */
    private fun insertHorned(base: Char): Boolean {
        letters += Letter(base, Mark.HORN, upper = letters.size >= 2 && letters.all { it.upper })
        return true
    }

    /** Gõ lặp phím dấu thì huỷ dấu, giữ phím đó làm chữ thường và không cho nó biến đổi nữa trong từ này. */
    private fun undo(key: Char, revert: () -> Unit): Boolean {
        revert()
        undoLiterals += letters.size
        appendLiteral(key)
        disabledKeys += key.lowercaseChar()
        return true
    }

    private fun appendLiteral(key: Char) {
        letters += Letter(key.lowercaseChar(), Mark.NONE, key.isUpperCase())
    }

    private fun removeLetter(index: Int) {
        letters.removeAt(index)
        val shifted = undoLiterals.filter { it != index }.map { if (it > index) it - 1 else it }
        undoLiterals.clear()
        undoLiterals += shifted
    }

    private fun setMark(index: Int, mark: Mark) {
        letters[index] = letters[index].copy(mark = mark)
    }

    private fun lastInNucleus(predicate: (Letter) -> Boolean): Int? =
        Nucleus.find(letters)?.lastOrNull { predicate(letters[it]) }

    private fun result(): ComposeResult {
        hornOAfterHornedU()
        val finished = finishedLetters()
        return ComposeResult(
            render(letters),
            transformed,
            isSpelled(letters),
            render(finished).takeIf { isSpelled(finished) },
        )
    }

    private fun render(word: List<Letter>) = TonePlacement.render(word, tone, config.newToneStyle)

    // Chữ huỷ dấu là người dùng chủ ý gõ thẳng nên không tính khi soát chính tả: "ass" ra "as" như Unikey,
    // còn "class", "staff" vẫn sai chính tả ở phần còn lại nên vẫn được khôi phục.
    private fun isSpelled(word: List<Letter>) =
        SyllableValidator.isValidPrefix(word.filterIndexed { i, _ -> i !in undoLiterals }, tone)

    /** `ưo` không phải cụm nguyên âm tiếng Việt nên luôn thành `ươ` (tw + o → tươ). */
    private fun hornOAfterHornedU() {
        for (i in 0 until letters.lastIndex) {
            val next = letters[i + 1]
            if (letters[i].isHorned('u') && next.base == 'o' && next.mark == Mark.NONE) setMark(i + 1, Mark.HORN)
        }
    }

    /**
     * `ươ` không có âm cuối thì viết là `uơ` (thuở, huơ). Chỉ đổi lúc chốt từ: đang gõ thì `ươ` còn có thể
     * thành người, được, tương, nên đổi sớm làm dấu móc của `u` mất rồi hiện lại.
     */
    private fun finishedLetters(): List<Letter> {
        val last = letters.lastIndex
        if (last < 1 || !letters[last - 1].isHorned('u') || !letters[last].isHorned('o')) return letters
        return letters.toMutableList().apply { this[last - 1] = this[last - 1].copy(mark = Mark.NONE) }
    }

    private fun Letter.isHorned(b: Char) = base == b && mark == Mark.HORN

    companion object {
        fun compose(keys: List<Char>, config: EngineConfig): ComposeResult {
            val composer = Composer(config)
            keys.forEach(composer::feed)
            return composer.result()
        }

        private val TELEX_TONES = mapOf(
            's' to Tone.SAC, 'f' to Tone.HUYEN, 'r' to Tone.HOI, 'x' to Tone.NGA, 'j' to Tone.NANG,
        )

        private val VNI_TONES = mapOf(
            '1' to Tone.SAC, '2' to Tone.HUYEN, '3' to Tone.HOI, '4' to Tone.NGA, '5' to Tone.NANG,
        )

        private val VIQR_TONES = mapOf(
            '\'' to Tone.SAC, '`' to Tone.HUYEN, '?' to Tone.HOI, '~' to Tone.NGA, '.' to Tone.NANG,
        )
    }
}
