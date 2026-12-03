package vn.projectb.vietnamese

/** Tiện ích trên chữ đã viết (không phải phím đang gõ), cho module gợi ý và công cụ dựng từ điển. */
object VietnameseText {
    /** Đúng nếu [word] là một âm tiết tiếng Việt trọn vẹn, viết đúng chính tả, tối đa một dấu thanh. */
    fun isSyllable(word: String): Boolean {
        if (word.isEmpty() || word.length > MAX_SYLLABLE_LENGTH) return false
        var tone = Tone.NONE
        val letters = ArrayList<Letter>(word.length)
        for (c in word) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letter.base !in 'a'..'z') return false
            if (letterTone != Tone.NONE) {
                if (tone != Tone.NONE) return false
                tone = letterTone
            }
            letters += letter
        }
        return SyllableValidator.isComplete(letters, tone)
    }

    /** Chuỗi phím chuẩn để gõ ra [word] bằng [method] (Telex: đ → dd, ô → oo, dấu thanh ở cuối). */
    fun encodeKeys(word: String, method: InputMethod): String = Encoder.encode(word, method).joinToString("")

    // nghiêng, nghiệp: âm tiết dài nhất có 7 chữ cái.
    private const val MAX_SYLLABLE_LENGTH = 7
}
