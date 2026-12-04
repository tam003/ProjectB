package vn.projectb.keyboard.input

import vn.projectb.suggest.Apostrophes

object WordBoundary {
    /**
     * Số ký tự cuối [text] mà "xoá một từ" bỏ đi: các dấu cách cuối cùng với cái đứng trước chúng, là một từ (chữ,
     * số, dấu nháy trong từ, dấu kết hợp), một cụm dấu câu, hoặc một emoji. Dừng ở xuống dòng: vuốt xoá không được
     * nhảy lên dòng trên.
     */
    fun lastWordLength(text: CharSequence): Int {
        var end = text.length
        if (end == 0) return 0
        if (text[end - 1] == '\n') return 1
        while (end > 0 && isSpace(text[end - 1])) end--
        if (end == 0 || text[end - 1] == '\n') return text.length - end
        val last = Character.codePointBefore(text, end)
        val start = when {
            isWordPart(last) -> scanBack(text, end, ::isWordPart)
            isPunctuation(last) -> scanBack(text, end, ::isPunctuation)
            else -> end - Graphemes.lastLength(text.subSequence(0, end))
        }
        return text.length - start
    }

    private fun scanBack(text: CharSequence, end: Int, belongs: (Int) -> Boolean): Int {
        var i = end
        while (i > 0) {
            val cp = Character.codePointBefore(text, i)
            if (!belongs(cp)) break
            i -= Character.charCount(cp)
        }
        return i
    }

    private fun isSpace(c: Char): Boolean = c == ' ' || c == '\u00A0' || c == '\t'

    private fun isWordPart(cp: Int): Boolean {
        // Ký tự chọn biến thể (như U+FE0F sau ❤️) thuộc loại NON_SPACING_MARK nhưng thuộc cụm emoji, không phải dấu chữ.
        if (cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF) return false
        val type = Character.getType(cp)
        return Character.isLetterOrDigit(cp) ||
            (cp < Character.MIN_SUPPLEMENTARY_CODE_POINT && Apostrophes.isApostrophe(cp.toChar())) ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isPunctuation(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
        Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.OTHER_PUNCTUATION,
        -> true
        else -> false
    }
}
