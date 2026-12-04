package vn.projectb.vietnamese

import java.text.Normalizer

/** Tiện ích trên chữ đã viết (không phải phím đang gõ), cho module gợi ý và công cụ dựng từ điển. */
object VietnameseText {
    /** Đúng nếu [word] là một âm tiết tiếng Việt trọn vẹn, viết đúng chính tả, tối đa một dấu thanh. */
    fun isSyllable(word: String): Boolean = parse(word) != null

    /**
     * [word] với dấu thanh đặt theo kiểu mới ([newStyle], hoà, khoẻ, thuý) hoặc kiểu cũ (hòa, khỏe, thúy). Chữ không
     * phải âm tiết thì trả nguyên: dời dấu của chữ nước ngoài (café) sẽ làm hỏng chữ.
     */
    fun withToneStyle(word: String, newStyle: Boolean): String {
        if (word.all { it < '\u0080' }) return word
        val (letters, tone) = parse(word) ?: return word
        return TonePlacement.render(letters, tone, newStyle)
    }

    /** Chữ cái và dấu thanh của [word] nếu đó là âm tiết trọn vẹn với dấu đặt đúng chỗ (kiểu cũ hoặc mới), không thì null. */
    private fun parse(word: String): Pair<List<Letter>, Tone>? {
        // Chữ dán vào hoặc từ kho văn bản có thể ở dạng tách dấu (NFD): ghép lại để mỗi chữ cái là một ký tự.
        val text = Normalizer.normalize(word, Normalizer.Form.NFC)
        if (text.isEmpty() || text.length > MAX_SYLLABLE_LENGTH) return null
        var tone = Tone.NONE
        var tonePosition = -1
        val letters = ArrayList<Letter>(text.length)
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letter.base !in 'a'..'z') return null
            if (letterTone != Tone.NONE) {
                if (tone != Tone.NONE) return null
                tone = letterTone
                tonePosition = letters.size
            }
            letters += letter
        }
        if (!SyllableValidator.isComplete(letters, tone)) return null
        if (tone != Tone.NONE) {
            // qúy, hóan: kho văn bản có những lỗi đặt dấu này, không được lọt vào từ điển như một từ riêng.
            val nucleus = Nucleus.find(letters) ?: return null
            val old = TonePlacement.position(letters, nucleus, newStyle = false)
            val new = TonePlacement.position(letters, nucleus, newStyle = true)
            if (tonePosition != old && tonePosition != new) return null
        }
        return letters to tone
    }

    /** Chuỗi phím chuẩn để gõ ra [word] bằng [method] (Telex: đ → dd, ô → oo, dấu thanh ở cuối). */
    fun encodeKeys(word: String, method: InputMethod): String = Encoder.encode(word, method).joinToString("")

    // nghiêng, nghiệp: âm tiết dài nhất có 7 chữ cái.
    private const val MAX_SYLLABLE_LENGTH = 7
}
