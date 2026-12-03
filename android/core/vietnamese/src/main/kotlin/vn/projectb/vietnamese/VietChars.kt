package vn.projectb.vietnamese

internal object VietChars {
    // Thứ tự trong mỗi chuỗi phải khớp thứ tự enum Tone: không dấu, sắc, huyền, hỏi, ngã, nặng.
    private val TONED = mapOf(
        'a' to "aáàảãạ", 'ă' to "ăắằẳẵặ", 'â' to "âấầẩẫậ",
        'e' to "eéèẻẽẹ", 'ê' to "êếềểễệ",
        'i' to "iíìỉĩị",
        'o' to "oóòỏõọ", 'ô' to "ôốồổỗộ", 'ơ' to "ơớờởỡợ",
        'u' to "uúùủũụ", 'ư' to "ưứừửữự",
        'y' to "yýỳỷỹỵ",
    )

    private val MARKED = mapOf(
        ('a' to Mark.CIRCUMFLEX) to 'â',
        ('a' to Mark.BREVE) to 'ă',
        ('e' to Mark.CIRCUMFLEX) to 'ê',
        ('o' to Mark.CIRCUMFLEX) to 'ô',
        ('o' to Mark.HORN) to 'ơ',
        ('u' to Mark.HORN) to 'ư',
        ('d' to Mark.STROKE) to 'đ',
    )

    private val UNMARKED: Map<Char, Pair<Char, Mark>> = MARKED.entries.associate { (key, value) -> value to key }

    private val UNTONED: Map<Char, Pair<Char, Tone>> = buildMap {
        for ((plain, row) in TONED) row.forEachIndexed { i, c -> put(c, plain to Tone.entries[i]) }
    }

    /** Chữ thường có dấu phụ (â, ơ, đ...) nhưng chưa có dấu thanh. */
    fun toneless(letter: Letter): Char = MARKED[letter.base to letter.mark] ?: letter.base

    fun render(letter: Letter, tone: Tone): Char {
        val plain = toneless(letter)
        val toned = if (tone == Tone.NONE) plain else TONED[plain]?.get(tone.ordinal) ?: plain
        return if (letter.upper) toned.uppercaseChar() else toned
    }

    fun decompose(c: Char): Pair<Letter, Tone> {
        val lower = c.lowercaseChar()
        val (plain, tone) = UNTONED[lower] ?: (lower to Tone.NONE)
        val (base, mark) = UNMARKED[plain] ?: (plain to Mark.NONE)
        return Letter(base, mark, c.isUpperCase()) to tone
    }
}
