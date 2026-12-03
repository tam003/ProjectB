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
        if (target.isNotEmpty()) {
            val encoded = Encoder.encode(target, config.method)
            if (display(encoded) == target) {
                keys += encoded
            } else {
                keys += target.toList()
                frozen = true
            }
        }
        recompute()
        return composing
    }

    fun reset() {
        keys.clear()
        frozen = false
        composing = ""
    }

    private fun recompute() {
        composing = if (frozen) keys.joinToString("") else display(keys)
    }

    private fun display(input: List<Char>): String {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return if (restore) input.joinToString("") else result.text
    }
}
