package vn.projectb.data

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod

data class KeyboardSettings(
    val vietnameseEnabled: Boolean = true,
    val inputMethod: InputMethod = InputMethod.TELEX,
    val newToneStyle: Boolean = false,
    val restoreInvalid: Boolean = true,
    val telexWAsU: Boolean = true,
    val telexBrackets: Boolean = false,
    val suggestionsEnabled: Boolean = true,
    val autocorrectEnabled: Boolean = true,
    val learningEnabled: Boolean = true,
    val shortcutsEnabled: Boolean = true,
    val longPressMs: Int = 400,
    val showKeyHints: Boolean = true,
    val clipboardEnabled: Boolean = true,
    val clipboardMaxItems: Int = 50,
    /** 0: không tự xoá. Mục đã ghim không bao giờ tự xoá. */
    val clipboardExpiryMinutes: Int = 60,
) {
    fun toEngineConfig() = EngineConfig(
        method = inputMethod,
        newToneStyle = newToneStyle,
        restoreInvalid = restoreInvalid,
        telexWAsU = telexWAsU,
        telexBrackets = telexBrackets,
    )

    companion object {
        const val MIN_LONG_PRESS_MS = 200
        const val MAX_LONG_PRESS_MS = 800

        /** Các lựa chọn app cài đặt đưa ra; giá trị khác (sửa tay file) vẫn được nhận nếu hợp lệ. */
        val CLIPBOARD_SIZES = listOf(20, 50, 100)
        val CLIPBOARD_EXPIRY_MINUTES = listOf(15, 60, 1_440, 0)
    }
}
