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

    /** Từ đã bị xoá lùi: [keys] là phím mã hoá lại chứ không phải phím người dùng gõ, nên không khôi phục được. */
    private var edited = false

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
        edited = true
        composing = target
        if (target.isEmpty()) return composing
        val encoded = Encoder.encode(target, config.method)
        val text = display(encoded)
        // Xoá chữ mang dấu thanh có thể làm dấu đổi chỗ (toán → toá → tóa): vẫn là cùng từ, dấu về đúng chỗ.
        if (sameWord(text, target)) {
            keys += encoded
            composing = text
        } else {
            keys += target.toList()
            frozen = true
        }
        return composing
    }

    /**
     * Chốt từ đang soạn: trả về chữ cần ghi vào ô nhập rồi [reset] để bắt đầu từ mới.
     * Thường là [composing], trừ `ươ` cuối từ sau h/th/kh được viết lại là `uơ` (thươ → thuơ). Từ đã biến đổi
     * mà chốt không thành âm tiết tiếng Việt (two hiện tươ) thì trả về phím thô nếu bật [EngineConfig.restoreInvalid];
     * tắt thì giữ nguyên như đang hiện.
     */
    fun finishWord(): String {
        val result = Composer.compose(keys, config)
        val final = when {
            frozen -> composing
            result.finished != null -> result.finished
            config.restoreInvalid && result.transformed && !edited -> keys.joinToString("")
            else -> composing
        }
        reset()
        return final
    }

    fun reset() {
        keys.clear()
        frozen = false
        edited = false
        composing = ""
    }

    private fun recompute() {
        composing = if (frozen) keys.joinToString("") else display(keys)
    }

    /** Hai chữ là một từ nếu cùng chữ cái và dấu thanh, chỉ có thể khác chỗ đặt dấu thanh. */
    private fun sameWord(a: String, b: String): Boolean {
        fun skeleton(text: String): Pair<List<Letter>, List<Tone>> {
            val parts = text.map(VietChars::decompose)
            return parts.map { it.first } to parts.map { it.second }.filter { it != Tone.NONE }
        }
        return skeleton(a) == skeleton(b)
    }

    private fun display(input: List<Char>): String {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return if (restore) input.joinToString("") else result.text
    }
}
