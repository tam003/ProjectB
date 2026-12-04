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
    val keyboardHeightPercent: Int = DEFAULT_HEIGHT_PERCENT,
    val keyTextPercent: Int = DEFAULT_TEXT_PERCENT,
    /** Khoảng lùi vào mỗi cạnh khi vẽ phím; vùng nhận chạm không đổi. */
    val keyGapDp: Int = DEFAULT_KEY_GAP_DP,
    val oneHanded: OneHanded = OneHanded.OFF,
    val oneHandedSide: HandSide = HandSide.RIGHT,
    val numberRow: Boolean = false,
    val hapticsEnabled: Boolean = true,
) {
    fun toEngineConfig() = EngineConfig(
        method = inputMethod,
        newToneStyle = newToneStyle,
        restoreInvalid = restoreInvalid,
        telexWAsU = telexWAsU,
        telexBrackets = telexBrackets,
    )

    /** VNI dùng số để bỏ dấu nên luôn có hàng số, bất kể công tắc. */
    val numberRowShown: Boolean get() = numberRow || inputMethod == InputMethod.VNI

    fun withOneHanded(mode: OneHanded): KeyboardSettings = copy(
        oneHanded = mode,
        oneHandedSide = when (mode) {
            OneHanded.LEFT -> HandSide.LEFT
            OneHanded.RIGHT -> HandSide.RIGHT
            OneHanded.OFF -> oneHandedSide
        },
    )

    /** Nút một tay trên thanh công cụ: đang bật thì tắt, đang tắt thì bật lại bên đã dùng lần trước. */
    fun toggledOneHanded(): KeyboardSettings =
        if (oneHanded != OneHanded.OFF) {
            copy(oneHanded = OneHanded.OFF)
        } else {
            withOneHanded(if (oneHandedSide == HandSide.LEFT) OneHanded.LEFT else OneHanded.RIGHT)
        }

    fun switchedOneHandedSide(): KeyboardSettings = when (oneHanded) {
        OneHanded.LEFT -> withOneHanded(OneHanded.RIGHT)
        OneHanded.RIGHT -> withOneHanded(OneHanded.LEFT)
        OneHanded.OFF -> this
    }

    companion object {
        const val MIN_LONG_PRESS_MS = 200
        const val MAX_LONG_PRESS_MS = 800
        const val MIN_SIZE_PERCENT = 80
        const val MAX_SIZE_PERCENT = 130
        const val SIZE_PERCENT_STEP = 5
        const val DEFAULT_HEIGHT_PERCENT = 100
        const val DEFAULT_TEXT_PERCENT = 100
        const val MIN_KEY_GAP_DP = 0
        const val MAX_KEY_GAP_DP = 8
        const val DEFAULT_KEY_GAP_DP = 3

        /** Các lựa chọn app cài đặt đưa ra; giá trị khác (sửa tay file) vẫn được nhận nếu hợp lệ. */
        val CLIPBOARD_SIZES = listOf(20, 50, 100)
        val CLIPBOARD_EXPIRY_MINUTES = listOf(15, 60, 1_440, 0)
    }
}
