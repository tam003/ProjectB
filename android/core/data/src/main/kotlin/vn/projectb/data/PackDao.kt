package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PackDao {
    @Query("SELECT * FROM pack ORDER BY sortOrder ASC, id ASC")
    abstract fun observePacks(): Flow<List<PackEntity>>

    @Query("SELECT * FROM pack ORDER BY sortOrder ASC, id ASC")
    abstract suspend fun listPacks(): List<PackEntity>

    @Query(
        """
        SELECT m.* FROM media_item AS m
        INNER JOIN pack_item AS pi ON pi.itemId = m.id
        WHERE pi.packId = :packId
        ORDER BY pi.sortOrder ASC, m.id ASC
        """,
    )
    abstract fun observePackItems(packId: Long): Flow<List<MediaItem>>

    @Query(
        """
        SELECT m.* FROM media_item AS m
        INNER JOIN pack_item AS pi ON pi.itemId = m.id
        WHERE pi.packId = :packId
        ORDER BY pi.sortOrder ASC, m.id ASC
        """,
    )
    abstract suspend fun listPackItems(packId: Long): List<MediaItem>

    @Query("SELECT * FROM pack_item ORDER BY packId ASC, sortOrder ASC, itemId ASC")
    abstract fun observeAllMemberships(): Flow<List<PackItemCrossRef>>

    @Query("SELECT * FROM pack WHERE serverSlug = :slug")
    abstract suspend fun findByServerSlug(slug: String): PackEntity?

    @Query("SELECT MAX(sortOrder) FROM pack")
    abstract suspend fun maxPackSortOrder(): Int?

    @Query("SELECT MAX(sortOrder) FROM pack_item WHERE packId = :packId")
    abstract suspend fun maxItemSortOrder(packId: Long): Int?

    @Query("SELECT id FROM pack ORDER BY sortOrder ASC, id ASC")
    abstract suspend fun listPackIds(): List<Long>

    @Query("SELECT itemId FROM pack_item WHERE packId = :packId ORDER BY sortOrder ASC, itemId ASC")
    abstract suspend fun listPackItemIds(packId: Long): List<Long>

    @Query(
        """
        SELECT itemId FROM pack_item
        WHERE packId = :packId
          AND itemId NOT IN (SELECT itemId FROM pack_item WHERE packId != :packId)
        """,
    )
    abstract suspend fun listExclusiveItemIds(packId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPack(pack: PackEntity): Long

    @Query("UPDATE pack SET name = :name WHERE id = :packId")
    abstract suspend fun renamePack(packId: Long, name: String)

    @Query("UPDATE pack SET name = :name, serverVersion = :version, coverItemId = :coverItemId WHERE id = :packId")
    abstract suspend fun updateServerPack(packId: Long, name: String, version: Int, coverItemId: Long?)

    @Query("UPDATE pack SET coverItemId = :itemId WHERE id = :packId")
    abstract suspend fun setCoverItem(packId: Long, itemId: Long?)

    @Query("UPDATE pack SET sortOrder = :sortOrder WHERE id = :packId")
    abstract suspend fun updatePackSortOrder(packId: Long, sortOrder: Int)

    @Query("DELETE FROM pack WHERE id = :packId")
    abstract suspend fun deletePack(packId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPackItem(ref: PackItemCrossRef): Long

    @Query("UPDATE pack_item SET sortOrder = :sortOrder WHERE packId = :packId AND itemId = :itemId")
    abstract suspend fun updatePackItemSortOrder(packId: Long, itemId: Long, sortOrder: Int)

    @Query("DELETE FROM pack_item WHERE packId = :packId AND itemId IN (:itemIds)")
    abstract suspend fun removeItemsChunk(packId: Long, itemIds: List<Long>)

    @Transaction
    open suspend fun createUserPackTx(name: String, createdAt: Long): Long {
        val nextOrder = (maxPackSortOrder() ?: -1) + 1
        return insertPack(
            PackEntity(
                name = name,
                source = PackSource.USER,
                sortOrder = nextOrder,
                createdAt = createdAt,
            ),
        )
    }

    @Transaction
    open suspend fun reorderPacksTx(orderedIds: List<Long>) {
        val current = listPackIds()
        val seen = LinkedHashSet<Long>(orderedIds.size + current.size)
        for (id in orderedIds) {
            if (id in current) seen.add(id)
        }
        // Các bộ không nằm trong danh sách truyền vào được xếp nối tiếp phía sau để không bao giờ bị trùng sortOrder.
        for (id in current) seen.add(id)
        seen.forEachIndexed { index, packId ->
            updatePackSortOrder(packId, index)
        }
    }

    @Transaction
    open suspend fun reorderPackItemsTx(packId: Long, orderedItemIds: List<Long>) {
        val current = listPackItemIds(packId)
        val currentSet = current.toHashSet()
        val seen = LinkedHashSet<Long>(orderedItemIds.size + current.size)
        for (id in orderedItemIds) {
            if (id in currentSet) seen.add(id)
        }
        for (id in current) seen.add(id)
        seen.forEachIndexed { index, itemId ->
            updatePackItemSortOrder(packId, itemId, index)
        }
    }

    @Transaction
    open suspend fun addItemsToPackTx(packId: Long, itemIds: List<Long>) {
        var nextOrder = (maxItemSortOrder(packId) ?: -1) + 1
        for (itemId in itemIds.distinct()) {
            // IGNORE giúp giữ nguyên sortOrder nếu mục đã có sẵn trong bộ.
            if (insertPackItem(PackItemCrossRef(packId = packId, itemId = itemId, sortOrder = nextOrder)) != -1L) {
                nextOrder++
            }
        }
    }

    @Transaction
    open suspend fun removeItemsFromPackTx(packId: Long, itemIds: List<Long>) {
        // Cắt lô để tránh vượt giới hạn 999 tham số bind của SQLite khi người dùng chọn nhiều mục.
        for (chunk in itemIds.distinct().chunked(SQLITE_BIND_CHUNK)) {
            removeItemsChunk(packId, chunk)
        }
    }

    // minSdk 26 chạy SQLite 3.18 chưa có UPSERT: kiểm tra theo serverSlug rồi cập nhật hoặc chèn trong một transaction.
    @Transaction
    open suspend fun upsertServerPackTx(
        slug: String,
        name: String,
        version: Int,
        coverItemId: Long?,
        createdAt: Long,
    ): Long {
        val existing = findByServerSlug(slug)
        if (existing != null) {
            updateServerPack(existing.id, name, version, coverItemId ?: existing.coverItemId)
            return existing.id
        }
        val nextOrder = (maxPackSortOrder() ?: -1) + 1
        val inserted = insertPack(
            PackEntity(
                name = name,
                coverItemId = coverItemId,
                source = PackSource.SERVER,
                serverSlug = slug,
                serverVersion = version,
                sortOrder = nextOrder,
                createdAt = createdAt,
            ),
        )
        if (inserted != -1L) return inserted
        return findByServerSlug(slug)?.id ?: -1L
    }

    /** Tạo mới hoặc cập nhật bộ người dùng nhập từ nguồn ngoài (`tg:...`, `zalo:...`) để nhập lại không bị nhân đôi bộ. */
    @Transaction
    open suspend fun upsertImportedPackTx(
        slug: String,
        name: String,
        coverItemId: Long?,
        createdAt: Long,
    ): Long {
        val existing = findByServerSlug(slug)
        if (existing != null) {
            renamePack(existing.id, name)
            if (coverItemId != null && existing.coverItemId == null) {
                setCoverItem(existing.id, coverItemId)
            }
            return existing.id
        }
        val nextOrder = (maxPackSortOrder() ?: -1) + 1
        val inserted = insertPack(
            PackEntity(
                name = name,
                coverItemId = coverItemId,
                source = PackSource.USER,
                serverSlug = slug,
                serverVersion = 1,
                sortOrder = nextOrder,
                createdAt = createdAt,
            ),
        )
        if (inserted != -1L) return inserted
        return findByServerSlug(slug)?.id ?: -1L
    }

    private companion object {
        const val SQLITE_BIND_CHUNK = 500
    }
}
