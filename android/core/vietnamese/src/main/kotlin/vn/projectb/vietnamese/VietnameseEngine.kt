package vn.projectb.vietnamese

/** Bộ gõ cho một từ đang soạn. Không an toàn đa luồng: chỉ gọi từ luồng chính của IME. */
class VietnameseEngine(config: EngineConfig = EngineConfig()) {
    var config: EngineConfig = config
        set(value) {
            field = value
            recompute()
        }

    private val keys = mutableListOf<Char>()

    /** Từ đã bị xoá lùi tới trạng thái không mã hoá ngược được: phím sau chỉ nối thẳng, không biến đổi. */
    private var frozen = false

    var composing: String = ""
        private set

    /** Phím [c] có thuộc về từ đang soạn không. Nếu không, IME phải chốt từ rồi gõ thẳng [c]. */
    fun accepts(c: Char): Boolean = when {
        c.isLetter() -> true
        config.method == InputMethod.TELEX -> config.telexBrackets && c in "[]"
        config.method == InputMethod.VNI -> keys.isNotEmpty() && c in "0123456789"
        else -> keys.isNotEmpty() && c in "'`?~.^+("
    }

    fun type(c: Char): String {
        keys += c
        recompute()
        return composing
    }

    fun backspace(): String {
        val target = composing.dropLast(1)
        keys.clear()
        frozen = false
        composing = target
        if (target.isEmpty()) return composing
        val encoded = Encoder.encode(target, config.method)
        when {
            display(encoded) == target -> keys += encoded
            sameWord(Composer.compose(encoded, config).text, target) -> {
                keys += encoded
                // Giữ nguyên chữ người dùng đang thấy (kể cả `ươ` cuối), chỉ đưa dấu thanh về đúng chỗ.
                val (letters, tones) = decompose(target)
                composing = TonePlacement.render(letters, tones.firstOrNull() ?: Tone.NONE, config.newToneStyle)
            }
            else -> {
                keys += target.toList()
                frozen = true
            }
        }
        return composing
    }

    /**
     * Chốt từ đang soạn: trả về chữ cần ghi vào ô nhập rồi [reset] để bắt đầu từ mới.
     * Thường là [composing]; riêng từ đã biến đổi mà không đứng được thành từ hoàn chỉnh (two → tuơ) thì trả về
     * phím thô nếu bật [EngineConfig.restoreInvalid].
     */
    fun finishWord(): String {
        val shown = composing
        val result = Composer.compose(keys, config)
        // Chỉ khôi phục khi chữ đang hiện đúng là chữ dựng từ [keys]: sau xoá lùi, [keys] là phím mã hoá lại chứ
        // không phải phím người dùng gõ, và chữ hiện có thể khác (dươ thay vì duơ).
        val restore = !frozen && config.restoreInvalid && result.transformed && !result.complete && result.text == shown
        val final = if (restore) keys.joinToString("") else shown
        reset()
        return final
    }

    fun reset() {
        keys.clear()
        frozen = false
        composing = ""
    }

    private fun recompute() {
        composing = if (frozen) keys.joinToString("") else display(keys)
    }

    /**
     * Hai chữ là một từ nếu chỉ khác vị trí dấu thanh (toá/tóa), hoặc khác ở `ươ` cuối từ mà Composer
     * luôn hiện là `uơ` (dươ/duơ). Khi xoá lùi giữa chừng, những khác biệt này không phải lỗi mã hoá.
     */
    private fun sameWord(a: String, b: String): Boolean {
        fun skeleton(text: String): Pair<List<Letter>, List<Tone>> {
            val (letters, tones) = decompose(text)
            val u = letters.getOrNull(letters.lastIndex - 1)
            val o = letters.last()
            if (u != null && u.base == 'u' && u.mark == Mark.HORN && o.base == 'o' && o.mark == Mark.HORN) {
                return (letters.dropLast(2) + u.copy(mark = Mark.NONE) + o) to tones
            }
            return letters to tones
        }
        return a.isNotEmpty() && skeleton(a) == skeleton(b)
    }

    /** Tách chữ thành các chữ cái và danh sách dấu thanh xuất hiện trong đó. */
    private fun decompose(text: String): Pair<List<Letter>, List<Tone>> {
        val parts = text.map(VietChars::decompose)
        return parts.map { it.first } to parts.map { it.second }.filter { it != Tone.NONE }
    }

    private fun display(input: List<Char>): String {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return if (restore) input.joinToString("") else result.text
    }
}
