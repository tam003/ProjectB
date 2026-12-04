package vn.projectb.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Kho sticker/GIF trên máy. Chỉ dùng sau khi máy đã mở khoá (xem [UserData]). */
class MediaRepository(
    private val dao: MediaDao,
    val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val items: Flow<List<MediaItem>> = dao.observeAll()

    val count: Flow<Int> = dao.observeCount()

    fun fileOf(item: MediaItem): File = File(dir, item.localPath)

    suspend fun findBySha(sha256: String): MediaItem? = dao.findBySha(sha256)

    /** false: đã có ảnh cùng sha256 (hai đợt nhập chạy cùng lúc). */
    suspend fun add(item: MediaItem): Boolean = dao.insert(item) != -1L

    suspend fun markUsed(id: Long) = dao.markUsed(id, clock())

    // Xoá bản ghi trước: bàn phím không bao giờ thấy một ô có bản ghi mà file đã bị xoá dở. NonCancellable để thoát màn hình ngay vẫn dọn xong file.
    suspend fun delete(item: MediaItem) {
        dao.delete(item.id)
        withContext(NonCancellable + Dispatchers.IO) { fileOf(item).delete() }
    }
}
