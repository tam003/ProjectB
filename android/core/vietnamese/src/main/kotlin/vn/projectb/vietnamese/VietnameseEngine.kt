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

    /** Từ đã bị xoá lùi hoặc mở lại: [keys] là phím mã hoá lại chứ không phải phím người dùng gõ, nên không khôi phục được. */
    private var edited = false

    /** Lần dựng gần nhất có ra (phần đầu của) một âm tiết tiếng Việt không. */
    private var composedValid = true

    var composing: String = ""
        private set

    /** Phím của từ đang soạn. Sau xoá lùi hoặc [restore] là phím mã hoá lại, không phải phím người dùng bấm. */
    val rawKeys: String get() = keys.joinToString("")

    /** Chữ đang hiện không phải (phần đầu của) âm tiết tiếng Việt: đã khôi phục phím thô (win) hoặc chưa từng hợp lệ (teh). */
    val looksForeign: Boolean get() = composing.isNotEmpty() && (frozen || !composedValid)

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
        val (text, valid) = display(encoded)
        // Xoá chữ mang dấu thanh có thể làm dấu đổi chỗ (toán → toá → tóa): vẫn là cùng từ, dấu về đúng chỗ.
        if (sameWord(text, target)) {
            keys += encoded
            composing = text
            composedValid = valid
        } else {
            keys += target.toList()
            frozen = true
        }
        return composing
    }

    /**
     * Soạn tiếp [word] đã có trong ô nhập (mở lại từ đã chốt). Trả về false và không đổi gì nếu [word] có ký tự không
     * phải chữ cái, hoặc gõ lại phím mã hoá của nó không ra đúng [word] (thuở mã hoá thành thưở).
     */
    fun restore(word: String): Boolean {
        if (word.isEmpty() || !word.all { it.isLetter() }) return false
        val encoded = Encoder.encode(word, config.method)
        if (display(encoded).first != word) return false
        val composed = Composer.compose(encoded, config)
        // Chốt sẽ viết lại từ này (hươ → huơ) mà người dùng chưa sửa gì: không nhận, để từ mở lại giữ đúng chữ đã thấy.
        if (composed.finished != null && composed.finished != word) return false
        reset()
        keys += encoded
        // Như sau xoá lùi, phím là phím mã hoá lại nên không khôi phục về phím thô được. Riêng từ toàn chữ thường
        // (encoded chưa biến đổi gì) thì phím mã hoá lại chính là phím người dùng gõ, vẫn khôi phục được.
        edited = composed.transformed
        recompute()
        return true
    }

    /**
     * Chốt từ đang soạn: trả về chữ cần ghi vào ô nhập rồi [reset] để bắt đầu từ mới.
     * Thường là [composing], trừ `ươ` cuối từ sau h/th/kh được viết lại là `uơ` (thươ → thuơ). Từ đã biến đổi
     * mà chốt không thành âm tiết tiếng Việt (two hiện tươ) thì trả về phím thô nếu bật [EngineConfig.restoreInvalid];
     * tắt thì giữ nguyên như đang hiện.
     */
    fun finishWord(): String = finalWord.also { reset() }

    /** Chữ [finishWord] sẽ trả về lúc này, nhưng không chốt: từ vẫn đang soạn. Rỗng khi không soạn gì. */
    val finalWord: String
        get() {
            if (frozen || keys.isEmpty()) return composing
            val result = Composer.compose(keys, config)
            return when {
                result.finished != null -> result.finished
                config.restoreInvalid && result.transformed && !edited -> keys.joinToString("")
                else -> composing
            }
        }

    fun reset() {
        keys.clear()
        frozen = false
        edited = false
        composedValid = true
        composing = ""
    }

    private fun recompute() {
        if (frozen) {
            composing = keys.joinToString("")
            return
        }
        val (text, valid) = display(keys)
        composing = text
        composedValid = valid
    }

    /** Hai chữ là một từ nếu cùng chữ cái và dấu thanh, chỉ có thể khác chỗ đặt dấu thanh. */
    private fun sameWord(a: String, b: String): Boolean {
        fun skeleton(text: String): Pair<List<Letter>, List<Tone>> {
            val parts = text.map(VietChars::decompose)
            return parts.map { it.first } to parts.map { it.second }.filter { it != Tone.NONE }
        }
        return skeleton(a) == skeleton(b)
    }

    /** Chữ hiện ra cho chuỗi phím [input], kèm cho biết chữ dựng được có là (phần đầu của) âm tiết hợp lệ không. */
    private fun display(input: List<Char>): Pair<String, Boolean> {
        val result = Composer.compose(input, config)
        val restore = result.transformed && !result.valid && config.restoreInvalid
        return (if (restore) input.joinToString("") else result.text) to result.valid
    }
}
