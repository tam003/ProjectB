package vn.projectb.keyboard.input

import android.text.InputType
import android.view.inputmethod.EditorInfo

object FieldPolicy {
    private val RAW_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_URI,
    )

    private val PASSWORD_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    )

    fun allowsVietnamese(inputType: Int): Boolean {
        if ((inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
        return (inputType and InputType.TYPE_MASK_VARIATION) !in RAW_VARIATIONS
    }

    /** Ô mật khẩu, email, địa chỉ web không có chữ để gợi ý; ô tự xin `NO_SUGGESTIONS` thì tôn trọng. */
    fun allowsSuggestions(inputType: Int): Boolean =
        allowsVietnamese(inputType) && (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0

    // Tên người hay bị "sửa" thành từ thông dụng, nên ô tên chỉ gợi ý chứ không tự sửa.
    // Ô trên trang web thiếu cờ AUTO_CORRECT là trang đã đặt autocorrect="off" (Chrome bỏ cờ đó đi);
    // ở ô thường thiếu cờ không có nghĩa gì vì phần lớn app không đặt.
    fun allowsAutocorrect(inputType: Int): Boolean {
        if (!allowsSuggestions(inputType)) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PERSON_NAME -> false
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT -> (inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT) != 0
            else -> true
        }
    }

    /** Không học trong ô mật khẩu (kể cả mật khẩu số) và khi app xin chế độ ẩn danh. */
    fun allowsLearning(inputType: Int, imeOptions: Int): Boolean =
        (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0 && allowsSuggestions(inputType)

    /**
     * Ô có chữ không được giữ lại ở đâu: ô mật khẩu (kể cả mật khẩu số) hoặc app xin chế độ ẩn danh. Khác
     * [allowsLearning]: ô email, địa chỉ web không gợi ý nhưng chữ chép ở đó vẫn lưu vào bộ nhớ tạm được.
     */
    fun isPrivate(inputType: Int, imeOptions: Int): Boolean {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return true
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation in PASSWORD_VARIATIONS
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    fun prefersSymbols(inputType: Int): Boolean = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> true
        else -> false
    }

    fun enterPerformsAction(imeOptions: Int, inputType: Int): Boolean {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return false
        if ((inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return false
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        return action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
    }

    fun enterLabel(imeOptions: Int, inputType: Int): String {
        if (!enterPerformsAction(imeOptions, inputType)) return "↵"
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Đi"
            EditorInfo.IME_ACTION_SEARCH -> "Tìm"
            EditorInfo.IME_ACTION_SEND -> "Gửi"
            EditorInfo.IME_ACTION_NEXT -> "Tiếp"
            EditorInfo.IME_ACTION_PREVIOUS -> "Lùi"
            EditorInfo.IME_ACTION_DONE -> "Xong"
            else -> "↵"
        }
    }
}
