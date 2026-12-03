package vn.projectb.app

import java.text.Normalizer
import java.util.Locale

object ShortcutInput {
    const val MAX_LENGTH = 16
    const val MAX_EXPANSION_LENGTH = 200

    // Bàn phím gõ ra NFC; chữ dán vào hoặc gõ từ bàn phím khác có thể là NFD (a + dấu rời) và sẽ không khớp từ đang gõ.
    fun normalizeAbbreviation(abbreviation: String): String = Normalizer.normalize(abbreviation, Normalizer.Form.NFC).trim()

    fun normalizeExpansion(expansion: String): String = Normalizer.normalize(expansion, Normalizer.Form.NFC).trim()

    /** Có đang ghi đè một gõ tắt đã có không. Khoá so theo cách repository lưu: bỏ khoảng trắng hai đầu và hạ chữ thường. */
    fun replacesExisting(abbreviation: String, existingKeys: Set<String>): Boolean {
        val key = normalizeAbbreviation(abbreviation).lowercase(Locale.ROOT)
        return key.isNotEmpty() && key in existingKeys
    }

    /** Lý do không lưu được cặp gõ tắt này, hoặc null nếu hợp lệ. Cả hai ô được chuẩn hoá NFC trước khi xét. */
    fun validate(abbreviation: String, expansion: String): String? {
        val trimmed = normalizeAbbreviation(abbreviation)
        val body = normalizeExpansion(expansion)
        return when {
            trimmed.isEmpty() -> "Chưa nhập chữ tắt"
            trimmed.any { it.isWhitespace() } -> "Chữ tắt không được có dấu cách"
            !trimmed.all { it.isLetter() } -> "Chữ tắt chỉ gồm chữ cái"
            trimmed.length > MAX_LENGTH -> "Chữ tắt dài tối đa $MAX_LENGTH ký tự"
            body.isEmpty() -> "Chưa nhập nội dung thay thế"
            body.length > MAX_EXPANSION_LENGTH -> "Nội dung thay thế dài tối đa $MAX_EXPANSION_LENGTH ký tự"
            else -> null
        }
    }
}
