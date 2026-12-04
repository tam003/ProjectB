package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TagDao {
    @Query("SELECT * FROM tag ORDER BY name ASC")
    abstract fun observeAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM item_tag ORDER BY itemId ASC, tagId ASC")
    abstract fun observeAllItemTags(): Flow<List<ItemTagCrossRef>>

    @Query(
        """
        SELECT t.* FROM tag AS t
        INNER JOIN item_tag AS it ON it.tagId = t.id
        WHERE it.itemId = :itemId
        ORDER BY t.name ASC
        """,
    )
    abstract fun observeTagsForItem(itemId: Long): Flow<List<TagEntity>>

    @Query("SELECT * FROM tag WHERE name = :name")
    abstract suspend fun findByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCrossRef(ref: ItemTagCrossRef): Long

    @Query("DELETE FROM item_tag WHERE itemId = :itemId")
    abstract suspend fun deleteCrossRefsForItem(itemId: Long)

    @Query("DELETE FROM tag WHERE id NOT IN (SELECT DISTINCT tagId FROM item_tag)")
    abstract suspend fun deleteUnusedTags()

    @Query("SELECT id FROM media_item WHERE id IN (:itemIds)")
    abstract suspend fun existingItemIds(itemIds: List<Long>): List<Long>

    @Transaction
    open suspend fun setTagsForItemTx(itemId: Long, normalizedNames: List<String>) {
        val tagIds = upsertTagIds(normalizedNames)
        deleteCrossRefsForItem(itemId)
        for (tagId in tagIds) {
            insertCrossRef(ItemTagCrossRef(itemId = itemId, tagId = tagId))
        }
        // Dọn ngay tag mồ côi để danh sách gợi ý tag luôn gọn và phản ánh đúng dữ liệu đang dùng.
        deleteUnusedTags()
    }

    @Transaction
    open suspend fun addTagsToItemsTx(itemIds: List<Long>, normalizedNames: List<String>) {
        if (itemIds.isEmpty() || normalizedNames.isEmpty()) return
        val validItemIds = itemIds.distinct().chunked(SQLITE_BIND_CHUNK).flatMap { existingItemIds(it) }
        if (validItemIds.isEmpty()) return
        val tagIds = upsertTagIds(normalizedNames)
        for (itemId in validItemIds) {
            for (tagId in tagIds) {
                insertCrossRef(ItemTagCrossRef(itemId = itemId, tagId = tagId))
            }
        }
    }

    private suspend fun upsertTagIds(normalizedNames: List<String>): List<Long> {
        val ids = ArrayList<Long>(normalizedNames.size)
        for (name in normalizedNames) {
            val inserted = insertTag(TagEntity(name = name))
            val tagId = if (inserted != -1L) inserted else findByName(name)?.id
            if (tagId != null) ids.add(tagId)
        }
        return ids
    }

    private companion object {
        const val SQLITE_BIND_CHUNK = 500
    }
}
