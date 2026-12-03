package vn.projectb.vietnamese

internal object TonePlacement {
    private val NEW_STYLE_PAIRS = setOf("oa", "oe", "uy")

    /** Dựng [letters] thành chữ, đặt dấu [tone] vào đúng vị trí theo kiểu bỏ dấu. */
    fun render(letters: List<Letter>, tone: Tone, newStyle: Boolean): String {
        val nucleus = Nucleus.find(letters)
        val position = if (tone != Tone.NONE && nucleus != null) position(letters, nucleus, newStyle) else -1
        return buildString {
            letters.forEachIndexed { i, letter -> append(VietChars.render(letter, if (i == position) tone else Tone.NONE)) }
        }
    }

    fun position(letters: List<Letter>, nucleus: IntRange, newStyle: Boolean): Int {
        val marked = nucleus.lastOrNull { letters[it].mark != Mark.NONE }
        if (marked != null) return marked
        val size = nucleus.last - nucleus.first + 1
        val hasFinal = nucleus.last < letters.lastIndex
        val pair = "${letters[nucleus.first].base}${letters[nucleus.last].base}"
        return when {
            size == 1 -> nucleus.first
            size >= 3 -> nucleus.first + 1
            hasFinal -> nucleus.last
            newStyle && pair in NEW_STYLE_PAIRS -> nucleus.last
            else -> nucleus.first
        }
    }
}
