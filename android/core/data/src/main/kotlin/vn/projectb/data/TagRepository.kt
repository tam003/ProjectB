package vn.projectb.data

import java.util.Locale
import kotlinx.coroutines.flow.Flow

/** Quản lý nhãn (tag) cho sticker/GIF để lọc và tìm kiếm nhanh trên bàn phím lẫn ứng dụng. */
class TagRepository(
    private val dao: TagDao,
) {
    val tags: Flow<List<TagEntity>> = dao.observeAllTags()

    fun observeAllTags(): Flow<List<TagEntity>> = dao.observeAllTags()

    fun observeAllItemTags(): Flow<List<ItemTagCrossRef>> = dao.observeAllItemTags()

    fun observeTagsForItem(itemId: Long): Flow<List<TagEntity>> = dao.observeTagsForItem(itemId)

    suspend fun setTagsForItem(itemId: Long, rawTagNames: List<String>) {
        val normalized = normalizeAll(rawTagNames)
        dao.setTagsForItemTx(itemId, normalized)
    }

    suspend fun addTagsToItems(itemIds: List<Long>, rawTagNames: List<String>) {
        val normalized = normalizeAll(rawTagNames)
        if (itemIds.isEmpty() || normalized.isEmpty()) return
        dao.addTagsToItemsTx(itemIds, normalized)
    }

    companion object {
        private val MULTI_SPACE = Regex("\\s+")

        fun normalize(raw: String): String =
            raw.trim().replace(MULTI_SPACE, " ").lowercase(Locale.ROOT)

        private fun normalizeAll(rawTagNames: List<String>): List<String> =
            rawTagNames.map(::normalize).filter { it.isNotEmpty() }.distinct()
    }
}
