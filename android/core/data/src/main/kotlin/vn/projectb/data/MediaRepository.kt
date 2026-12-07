package vn.projectb.data

import java.io.File
import java.text.Normalizer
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
    private val tagDao: TagDao? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val items: Flow<List<MediaItem>> = dao.observeAll()

    val favorites: Flow<List<MediaItem>> = dao.observeFavorites()

    val count: Flow<Int> = dao.observeCount()

    fun observeFavorites(): Flow<List<MediaItem>> = dao.observeFavorites()

    // Chỉ chấp nhận tên tệp đơn cấp an toàn để không bao giờ truy cập hay xoá tệp ngoài thư mục kho.
    fun fileOrNull(item: MediaItem): File? =
        item.localPath?.takeIf(::isSafeSingleSegmentName)?.let { File(dir, it) }

    // Trả về đường dẫn ảo không tồn tại khi mục chỉ đánh dấu online hoặc đường dẫn không an toàn để gọi fileOf(...).isFile/delete không chạm ngoài kho.
    fun fileOf(item: MediaItem): File = fileOrNull(item) ?: File(dir, ".online-${item.id}")

    suspend fun listAll(): List<MediaItem> = dao.listAll()

    suspend fun findById(id: Long): MediaItem? = dao.findById(id)

    suspend fun findBySha(sha256: String): MediaItem? = dao.findBySha(sha256)

    suspend fun findByRemoteId(source: MediaSource, remoteId: String): MediaItem? = dao.findByRemoteId(source, remoteId)

    /** false: đã có ảnh cùng sha256 hoặc cùng (source, remoteId) (hai đợt nhập chạy cùng lúc). */
    suspend fun add(item: MediaItem): Boolean = addReturningId(item) != -1L

    /** Trả id vừa chèn hoặc `-1L` nếu trùng khoá duy nhất / tên tệp không an toàn. */
    suspend fun addReturningId(item: MediaItem): Long {
        val localPath = item.localPath
        if (localPath != null && !isSafeSingleSegmentName(localPath)) return -1L
        return dao.insert(item)
    }

    suspend fun markUsed(id: Long) = dao.markUsed(id, clock())

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun setFavoriteMany(ids: List<Long>, favorite: Boolean) {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return
        for (chunk in uniqueIds.chunked(SQLITE_BIND_CHUNK)) {
            dao.setFavoriteMany(chunk, favorite)
        }
    }

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())

    suspend fun markDownloaded(id: Long, localPath: String, sha256: String, sizeBytes: Long, mime: String): Int {
        require(isSafeSingleSegmentName(localPath)) { "Tên tệp cục bộ không hợp lệ" }
        return dao.markDownloaded(id, localPath, sha256, sizeBytes, mime)
    }

    suspend fun clearLocalPath(id: Long) = dao.clearLocalPath(id)

    fun search(query: String): Flow<List<MediaItem>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return dao.observeAll()
        val rawNeedle = Normalizer.normalize(trimmed, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        val foldedNeedle = foldVietnamese(trimmed)
        // Khi người dùng gõ có dấu thì khớp đúng dấu (không phân biệt hoa thường); khi gõ không dấu thì khớp cả bản bỏ dấu tiếng Việt.
        val matchFolded = foldedNeedle == rawNeedle
        return dao.observeSearchRows().map { rows ->
            val matched = ArrayList<MediaItem>()
            val seen = HashSet<Long>()
            for (row in rows) {
                val id = row.item.id
                if (id in seen) continue
                val nameMatches = matchesQuery(row.item.name, rawNeedle, foldedNeedle, matchFolded)
                val tagMatches = row.tagName != null && matchesQuery(row.tagName, rawNeedle, foldedNeedle, matchFolded)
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
            localPath = item.localPath?.takeIf(::isSafeSingleSegmentName),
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

    // Xoá bản ghi trước: bàn phím không bao giờ thấy một ô có bản ghi mà file đã bị xoá dở.
    // Luôn đọc lại localPath mới nhất từ DB để không bỏ sót tệp nếu worker vừa tải xong sau khi UI chụp item.
    suspend fun delete(item: MediaItem) {
        val fresh = dao.findById(item.id)
        val file = fileOrNull(fresh ?: item)
        dao.delete(item.id)
        withContext(NonCancellable + Dispatchers.IO) {
            file?.delete()
            tagDao?.deleteUnusedTags()
        }
    }

    suspend fun deleteMany(ids: List<Long>) {
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return
        val existing = uniqueIds.chunked(SQLITE_BIND_CHUNK).flatMap { dao.findByIds(it) }
        for (chunk in uniqueIds.chunked(SQLITE_BIND_CHUNK)) {
            dao.deleteMany(chunk)
        }
        val files = existing.mapNotNull(::fileOrNull).distinctBy { it.path }
        withContext(NonCancellable + Dispatchers.IO) {
            for (file in files) file.delete()
            tagDao?.deleteUnusedTags()
        }
    }

    suspend fun deleteItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        deleteMany(items.map { it.id })
    }

    private fun matchesQuery(text: String, rawNeedle: String, foldedNeedle: String, matchFolded: Boolean): Boolean {
        if (text.isEmpty()) return false
        val rawText = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        if (rawText.contains(rawNeedle)) return true
        return matchFolded && foldVietnamese(text).contains(foldedNeedle)
    }

    companion object {
        private const val SQLITE_BIND_CHUNK = 500
        private val COMBINING_DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")

        /** Bỏ dấu tiếng Việt (kể cả `đ`/`Đ` -> `d`) và hạ chữ thường để hỗ trợ tìm nhanh không dấu. */
        fun foldVietnamese(text: String): String {
            val replaced = text.replace('đ', 'd').replace('Đ', 'd')
            val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
            return COMBINING_DIACRITICS.replace(decomposed, "").lowercase(Locale.ROOT)
        }
    }
}
