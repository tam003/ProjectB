package vn.projectb.app

object ShortcutInput {
    const val MAX_LENGTH = 16

    /** Lý do không lưu được cặp gõ tắt này, hoặc null nếu hợp lệ. Chữ tắt được bỏ khoảng trắng hai đầu trước khi xét. */
    fun validate(abbreviation: String, expansion: String): String? {
        val trimmed = abbreviation.trim()
        return when {
            trimmed.isEmpty() -> "Chưa nhập chữ tắt"
            trimmed.any { it.isWhitespace() } -> "Chữ tắt không được có dấu cách"
            !trimmed.all { it.isLetter() } -> "Chữ tắt chỉ gồm chữ cái"
            trimmed.length > MAX_LENGTH -> "Chữ tắt dài tối đa $MAX_LENGTH ký tự"
            expansion.isBlank() -> "Chưa nhập nội dung thay thế"
            else -> null
        }
    }
}
