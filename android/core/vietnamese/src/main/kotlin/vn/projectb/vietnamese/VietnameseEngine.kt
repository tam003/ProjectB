package vn.projectb.vietnamese

/** Bộ gõ cho một từ đang soạn. Không an toàn đa luồng: chỉ gọi từ luồng chính của IME. */
class VietnameseEngine(config: EngineConfig = EngineConfig()) {
    var config: EngineConfig = config
        set(value) {
            field = value
            recompute()
        }

    private val keys = mutableListOf<Char>()

    var composing: String = ""
        private set

    fun type(c: Char): String {
        keys += c
        recompute()
        return composing
    }

    fun reset() {
        keys.clear()
        composing = ""
    }

    private fun recompute() {
        composing = display(keys)
    }

    private fun display(input: List<Char>): String {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return if (restore) input.joinToString("") else result.text
    }
}
