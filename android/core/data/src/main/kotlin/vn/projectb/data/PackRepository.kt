package vn.projectb.data

import kotlinx.coroutines.flow.Flow

/** Quản lý các bộ (pack) sticker/GIF của người dùng và bộ đồng bộ từ máy chủ. */
class PackRepository(
    private val dao: PackDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val packs: Flow<List<PackEntity>> = dao.observePacks()

    fun observePacks(): Flow<List<PackEntity>> = dao.observePacks()

    fun observePackItems(packId: Long): Flow<List<MediaItem>> = dao.observePackItems(packId)

    fun observeAllMemberships(): Flow<List<PackItemCrossRef>> = dao.observeAllMemberships()

    suspend fun listPacks(): List<PackEntity> = dao.listPacks()

    suspend fun listPackItems(packId: Long): List<MediaItem> = dao.listPackItems(packId)

    suspend fun createUserPack(name: String): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Tên bộ không được để trống" }
        return dao.createUserPackTx(clean, clock())
    }

    suspend fun renamePack(packId: Long, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        dao.renamePack(packId, clean)
    }

    suspend fun deletePack(packId: Long) = dao.deletePack(packId)

    /** Danh sách `itemId` chỉ nằm trong bộ [packId] (không thuộc bộ nào khác). */
    suspend fun listExclusiveItemIds(packId: Long): List<Long> = dao.listExclusiveItemIds(packId)

    suspend fun upsertImportedPack(
        slug: String,
        name: String,
        coverItemId: Long? = null,
    ): Long {
        val cleanSlug = slug.trim()
        require(cleanSlug.isNotEmpty()) { "Mã bộ nhập không được để trống" }
        val cleanName = name.trim().ifEmpty { cleanSlug }
        return dao.upsertImportedPackTx(cleanSlug, cleanName, coverItemId, clock())
    }

    suspend fun reorderPacks(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        dao.reorderPacksTx(orderedIds)
    }

    suspend fun reorderPackItems(packId: Long, orderedItemIds: List<Long>) {
        if (orderedItemIds.isEmpty()) return
        dao.reorderPackItemsTx(packId, orderedItemIds)
    }

    suspend fun addItemsToPack(packId: Long, itemIds: List<Long>) {
        if (itemIds.isEmpty()) return
        dao.addItemsToPackTx(packId, itemIds)
    }

    suspend fun removeItemsFromPack(packId: Long, itemIds: List<Long>) {
        if (itemIds.isEmpty()) return
        dao.removeItemsFromPackTx(packId, itemIds)
    }

    suspend fun upsertServerPack(
        slug: String,
        name: String,
        version: Int,
        coverItemId: Long? = null,
    ): Long {
        val cleanSlug = slug.trim()
        require(cleanSlug.isNotEmpty()) { "Mã bộ máy chủ không được để trống" }
        val cleanName = name.trim().ifEmpty { cleanSlug }
        return dao.upsertServerPackTx(cleanSlug, cleanName, version, coverItemId, clock())
    }

    suspend fun setCoverItem(packId: Long, itemId: Long?) = dao.setCoverItem(packId, itemId)

    suspend fun findByServerSlug(slug: String): PackEntity? = dao.findByServerSlug(slug.trim())
}
