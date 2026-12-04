package vn.projectb.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class EmojiRepository(private val dao: EmojiDao, private val clock: () -> Long = System::currentTimeMillis) {
    /** Emoji vừa dùng, mới nhất trước, đúng chuỗi đã chèn (kể cả màu da). */
    val recent: Flow<List<String>> = dao.observeRecent(MAX_RECENT)

    /** Emoji gốc → bản có màu da chọn lần gần nhất. */
    val tones: Flow<Map<String, String>> = dao.observeTones().map { rows -> rows.associate { it.base to it.toned } }

    suspend fun recordUse(emoji: String) {
        dao.putRecent(RecentEmoji(emoji, clock()))
        dao.trimRecent(MAX_RECENT)
    }

    suspend fun setTone(base: String, toned: String) {
        dao.putTone(EmojiTone(base, toned))
    }

    companion object {
        const val MAX_RECENT = 32
    }
}
