package vn.projectb.data

import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ShortcutRepository(private val dao: ShortcutDao) {
    /** Chữ tắt (chữ thường) → cụm từ thay thế. */
    val shortcuts: Flow<Map<String, String>> = dao.observeAll().map { rows -> rows.associate { it.abbreviation to it.expansion } }

    suspend fun put(abbreviation: String, expansion: String) {
        dao.put(ShortcutEntity(abbreviation.trim().lowercase(Locale.ROOT), expansion.trim()))
    }

    suspend fun delete(abbreviation: String) {
        dao.delete(abbreviation)
    }
}
