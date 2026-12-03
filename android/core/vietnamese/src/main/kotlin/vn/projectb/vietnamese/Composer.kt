package vn.projectb.vietnamese

internal data class ComposeResult(val text: String, val transformed: Boolean, val valid: Boolean)

/** Dựng một từ từ chuỗi phím thô. Luôn dựng lại từ đầu nên bỏ dấu ở vị trí nào cũng ra cùng kết quả. */
internal class Composer private constructor(private val config: EngineConfig) {
    private val letters = mutableListOf<Letter>()
    private var tone = Tone.NONE
    private var transformed = false
    private val disabledKeys = mutableSetOf<Char>()
    private var insertedUIndex = -1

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
            '[' -> config.telexBrackets && insertVowel(Letter('o', Mark.HORN))
            ']' -> config.telexBrackets && insertVowel(Letter('u', Mark.HORN))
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
        val uo = nucleus.firstOrNull { it < nucleus.last && letters[it].base == 'u' && letters[it + 1].base == 'o' }
        if (uo != null) return toggle(key, listOf(uo, uo + 1), Mark.HORN)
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
                letters.removeAt(insertedUIndex)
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

    private fun insertVowel(letter: Letter): Boolean {
        letters += letter
        return true
    }

    /** Gõ lặp phím dấu thì huỷ dấu, giữ phím đó làm chữ thường và không cho nó biến đổi nữa trong từ này. */
    private fun undo(key: Char, revert: () -> Unit): Boolean {
        revert()
        appendLiteral(key)
        disabledKeys += key.lowercaseChar()
        return true
    }

    private fun appendLiteral(key: Char) {
        letters += Letter(key.lowercaseChar(), Mark.NONE, key.isUpperCase())
    }

    private fun setMark(index: Int, mark: Mark) {
        letters[index] = letters[index].copy(mark = mark)
    }

    private fun lastInNucleus(predicate: (Letter) -> Boolean): Int? =
        Nucleus.find(letters)?.lastOrNull { predicate(letters[it]) }

    private fun result(): ComposeResult {
        normalizeHorns()
        val nucleus = Nucleus.find(letters)
        val tonePosition = if (tone != Tone.NONE && nucleus != null) {
            TonePlacement.position(letters, nucleus, config.newToneStyle)
        } else {
            -1
        }
        val text = buildString {
            letters.forEachIndexed { i, letter -> append(VietChars.render(letter, if (i == tonePosition) tone else Tone.NONE)) }
        }
        return ComposeResult(text, transformed, SyllableValidator.isValidPrefix(letters, tone))
    }

    /**
     * `ưo` luôn thành `ươ`. Còn `ươ` đứng cuối từ thì hiện là `uơ` (thuở, huơ), vì `ươ` không có âm cuối
     * không phải âm tiết tiếng Việt. Gõ thêm âm cuối thì từ được dựng lại và thành `ươ` (thương).
     */
    private fun normalizeHorns() {
        for (i in 0 until letters.lastIndex) {
            val next = letters[i + 1]
            if (letters[i].isHorned('u') && next.base == 'o' && next.mark == Mark.NONE) setMark(i + 1, Mark.HORN)
        }
        val last = letters.lastIndex
        if (last >= 1 && letters[last - 1].isHorned('u') && letters[last].isHorned('o')) setMark(last - 1, Mark.NONE)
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
