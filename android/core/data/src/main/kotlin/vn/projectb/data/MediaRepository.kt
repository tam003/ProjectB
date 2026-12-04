package vn.projectb.data

import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Kho sticker/GIF trên máy. Chỉ dùng sau khi máy đã mở khoá (xem [UserData]). */
class MediaRepository(
    private val dao: MediaDao,
    val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val items: Flow<List<MediaItem>> = dao.observeAll()

    val favorites: Flow<List<MediaItem>> = dao.observeFavorites()

    val count: Flow<Int> = dao.observeCount()

    fun observeFavorites(): Flow<List<MediaItem>> = dao.observeFavorites()

    fun fileOrNull(item: MediaItem): File? = item.localPath?.takeIf { it.isNotEmpty() }?.let { File(dir, it) }

    // Trả về đường dẫn ảo không tồn tại khi mục chỉ đánh dấu online để gọi fileOf(...).isFile/delete không chạm vào thư mục gốc.
    fun fileOf(item: MediaItem): File = fileOrNull(item) ?: File(dir, ".online-${item.id}")

    suspend fun listAll(): List<MediaItem> = dao.listAll()

    suspend fun findById(id: Long): MediaItem? = dao.findById(id)

    suspend fun findBySha(sha256: String): MediaItem? = dao.findBySha(sha256)

    suspend fun findByRemoteId(source: MediaSource, remoteId: String): MediaItem? = dao.findByRemoteId(source, remoteId)

    /** false: đã có ảnh cùng sha256 hoặc cùng (source, remoteId) (hai đợt nhập chạy cùng lúc). */
    suspend fun add(item: MediaItem): Boolean = dao.insert(item) != -1L

    suspend fun markUsed(id: Long) = dao.markUsed(id, clock())

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())

    suspend fun markDownloaded(id: Long, localPath: String, sha256: String, sizeBytes: Long, mime: String) =
        dao.markDownloaded(id, localPath, sha256, sizeBytes, mime)

    suspend fun clearLocalPath(id: Long) = dao.clearLocalPath(id)

    fun search(query: String): Flow<List<MediaItem>> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return dao.observeAll()
        return dao.observeSearchRows().map { rows ->
            val matched = ArrayList<MediaItem>()
            val seen = HashSet<Long>()
            for (row in rows) {
                val id = row.item.id
                if (id in seen) continue
                val nameMatches = row.item.name.lowercase(Locale.ROOT).contains(needle)
                val tagMatches = row.tagName?.lowercase(Locale.ROOT)?.contains(needle) == true
                if (nameMatches || tagMatches) {
                    seen.add(id)
                    matched.add(row.item)
                }
            }
            matched
        }
    }

    /** Chèn hoặc lấy lại id của mục đánh dấu online theo `(source, remoteId)` hoặc `sha256` để tránh tạo bản trùng. */
    suspend fun upsertOnlineBookmark(item: MediaItem): Long {
        val cleanRemoteId = item.remoteId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSha = item.sha256?.trim()?.takeIf { it.isNotEmpty() }

        if (cleanRemoteId != null) {
            dao.findByRemoteId(item.source, cleanRemoteId)?.let { return it.id }
        }
        if (cleanSha != null) {
            dao.findBySha(cleanSha)?.let { return it.id }
        }

        val normalized = item.copy(
            id = 0,
            localPath = item.localPath?.takeIf { it.isNotBlank() },
            sha256 = cleanSha,
            remoteId = cleanRemoteId,
            previewUrl = item.previewUrl?.trim()?.takeIf { it.isNotEmpty() },
            fullUrl = item.fullUrl?.trim()?.takeIf { it.isNotEmpty() },
            name = item.name.trim(),
            addedAt = if (item.addedAt > 0L) item.addedAt else clock(),
        )
        val insertedId = dao.insert(normalized)
        if (insertedId != -1L) return insertedId

        // Hai luồng cùng đánh dấu một mục: đọc lại bản ghi của luồng thắng cuộc.
        if (cleanRemoteId != null) {
            dao.findByRemoteId(item.source, cleanRemoteId)?.let { return it.id }
        }
        if (cleanSha != null) {
            dao.findBySha(cleanSha)?.let { return it.id }
        }
        return -1L
    }

    /** Xoá tệp offline trên máy nhưng giữ nguyên bản ghi đánh dấu online (chỉ áp dụng cho mục không phải nhập cục bộ và có fullUrl). */
    suspend fun removeLocalFileKeepBookmark(item: MediaItem): Boolean {
        if (item.source == MediaSource.LOCAL_IMPORT || item.fullUrl.isNullOrEmpty()) return false
        val current = dao.findById(item.id) ?: return false
        if (current.source == MediaSource.LOCAL_IMPORT || current.fullUrl.isNullOrEmpty()) return false
        val file = fileOrNull(current) ?: return false
        // Cập nhật DB trước để giao diện/bàn phím không mở trúng tệp đang bị xoá; NonCancellable đảm bảo dọn xong file trên đĩa.
        dao.clearLocalPath(current.id)
        withContext(NonCancellable + Dispatchers.IO) { file.delete() }
        return true
    }

    // Xoá bản ghi trước: bàn phím không bao giờ thấy một ô có bản ghi mà file đã bị xoá dở. NonCancellable để thoát màn hình ngay vẫn dọn xong file.
    suspend fun delete(item: MediaItem) {
        dao.delete(item.id)
        val file = fileOrNull(item) ?: return
        withContext(NonCancellable + Dispatchers.IO) { file.delete() }
    }

    suspend fun deleteMany(ids: List<Long>) {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return
        val existing = uniqueIds.chunked(SQLITE_BIND_CHUNK).flatMap { dao.findByIds(it) }
        for (chunk in uniqueIds.chunked(SQLITE_BIND_CHUNK)) {
            dao.deleteMany(chunk)
        }
        val files = existing.mapNotNull(::fileOrNull)
        if (files.isNotEmpty()) {
            withContext(NonCancellable + Dispatchers.IO) {
                for (file in files) file.delete()
            }
        }
    }

    suspend fun deleteItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }.distinct()
        for (chunk in ids.chunked(SQLITE_BIND_CHUNK)) {
            dao.deleteMany(chunk)
        }
        val files = items.mapNotNull(::fileOrNull).distinctBy { it.path }
        if (files.isNotEmpty()) {
            withContext(NonCancellable + Dispatchers.IO) {
                for (file in files) file.delete()
            }
        }
    }

    private companion object {
        const val SQLITE_BIND_CHUNK = 500
    }
}
