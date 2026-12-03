package vn.projectb.vietnamese

/** Chữ → chuỗi phím thô chuẩn: dấu phụ gõ ngay sau chữ cái, dấu thanh gõ ở cuối từ. */
internal object Encoder {
    fun encode(text: String, method: InputMethod): List<Char> {
        val keys = mutableListOf<Char>()
        var tone = Tone.NONE
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letterTone != Tone.NONE) tone = letterTone
            keys += if (letter.upper) letter.base.uppercaseChar() else letter.base
            keys += markKeys(letter, method).toList()
        }
        if (tone != Tone.NONE) keys += toneKeys(method)[tone.ordinal - 1]
        return keys
    }

    private fun markKeys(letter: Letter, method: InputMethod): String = when (letter.mark) {
        Mark.NONE -> ""
        Mark.CIRCUMFLEX -> when (method) {
            InputMethod.TELEX -> letter.base.toString()
            InputMethod.VNI -> "6"
            InputMethod.VIQR -> "^"
        }
        Mark.BREVE -> when (method) {
            InputMethod.TELEX -> "w"
            InputMethod.VNI -> "8"
            InputMethod.VIQR -> "("
        }
        Mark.HORN -> when (method) {
            InputMethod.TELEX -> "w"
            InputMethod.VNI -> "7"
            InputMethod.VIQR -> "+"
        }
        Mark.STROKE -> when (method) {
            InputMethod.TELEX, InputMethod.VIQR -> "d"
            InputMethod.VNI -> "9"
        }
    }

    private fun toneKeys(method: InputMethod): String = when (method) {
        InputMethod.TELEX -> "sfrxj"
        InputMethod.VNI -> "12345"
        InputMethod.VIQR -> "'`?~."
    }
}
