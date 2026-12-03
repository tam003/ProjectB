package vn.projectb.data

import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ShortcutRepository(private val dao: ShortcutDao) {
    /** Chữ tắt (chữ thường) → cụm từ thay thế. */
    val shortcuts: Flow<Map<String, String>> = dao.observeAll().map { rows -> rows.associate { it.abbreviation to it.expansion } }

    /** @throws IllegalArgumentException chữ tắt rỗng hoặc có khoảng trắng (không bao giờ khớp được khi gõ). */
    suspend fun put(abbreviation: String, expansion: String) {
        dao.put(ShortcutEntity(key(abbreviation), nfc(expansion).trim()))
    }

    suspend fun delete(abbreviation: String) {
        dao.delete(key(abbreviation))
    }

    private fun key(abbreviation: String): String {
        val key = nfc(abbreviation).trim().lowercase(Locale.ROOT)
        require(key.isNotEmpty() && key.none(Char::isWhitespace)) { "Chữ tắt không được rỗng hoặc chứa khoảng trắng" }
        return key
    }

    // Chữ tách dấu (NFD) khi dán vào phải khớp đúng chữ gõ ra.
    private fun nfc(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)
}
