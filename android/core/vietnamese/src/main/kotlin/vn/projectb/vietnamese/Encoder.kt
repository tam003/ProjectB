package vn.projectb.vietnamese

/** Chữ → chuỗi phím thô chuẩn: dấu phụ gõ ngay sau chữ cái, dấu thanh gõ ở cuối từ. */
internal object Encoder {
    fun encode(text: String, method: InputMethod): List<Char> {
        val keys = mutableListOf<Char>()
        var tone = Tone.NONE
        val vowelRun = StringBuilder()
        for (c in text) {
            val (letter, letterTone) = VietChars.decompose(c)
            if (letterTone != Tone.NONE) tone = letterTone
            val key = if (letter.upper) letter.base.uppercaseChar() else letter.base
            keys += key
            // Telex: o gõ khi trong cụm nguyên âm đã có o sẽ thành dấu mũ cho chữ o trước (boong → bông, ngoeo → ngôe).
            // Gõ o lần nữa huỷ dấu mũ và để lại chữ o. Tiếng Việt không có aa, ee nên không cần cho a, e.
            if (method == InputMethod.TELEX && letter.mark == Mark.NONE && letter.base == 'o' && 'o' in vowelRun) keys += key
            keys += markKeys(letter, method).toList()
            if (letter.isVowel) vowelRun.append(letter.base) else vowelRun.setLength(0)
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
