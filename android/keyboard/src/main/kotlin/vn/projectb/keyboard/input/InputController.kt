package vn.projectb.keyboard.input

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

class InputController(private val engine: VietnameseEngine, private val editor: EditorPort) {
    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
        }

    var fieldAllowsVietnamese: Boolean = true

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty()

    fun onCharacter(text: String) {
        val c = text.singleOrNull()
        if (c != null && isVietnameseActive && engine.accepts(c)) {
            editor.setComposing(engine.type(c))
        } else {
            commitPending()
            editor.commit(text)
        }
    }

    fun onBackspace() {
        if (!isComposing) {
            editor.deleteBackward()
            return
        }
        val rest = engine.backspace()
        editor.setComposing(rest)
        if (rest.isEmpty()) editor.finishComposing()
    }

    fun onEnter() {
        commitPending()
        editor.performEnter()
    }

    /** Chốt từ đang soạn, giữ nguyên chữ đã hiện trong ô nhập. */
    fun commitPending() {
        if (!isComposing) return
        editor.finishComposing()
        engine.reset()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        engine.reset()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
    }
}
