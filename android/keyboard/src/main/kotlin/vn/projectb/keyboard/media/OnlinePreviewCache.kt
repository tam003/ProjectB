package vn.projectb.keyboard.media

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.projectb.network.DownloadResult
import vn.projectb.network.FileVerifier
import vn.projectb.network.KeyboardApiClient

/**
 * Bộ đệm ảnh xem trước trên đĩa (`cacheDir/preview`), đặt tên theo SHA-256 của URL đã chuẩn hoá.
 * Giới hạn LRU 50 MB trên đĩa để cuộn bảng sticker/GIF online mượt mà không phình dung lượng máy.
 */
class OnlinePreviewCache(
    context: Context,
    private val client: KeyboardApiClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = MAX_DISK_BYTES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    // Chỉ giữ applicationContext để dùng chung giữa IME service và màn hình app mà không rò rỉ context.
    private val appContext: Context = context.applicationContext
    private val dir: File by lazy { File(appContext.cacheDir, DIR_NAME) }
    private val trimLock = Any()
    private val keyLocks = ConcurrentHashMap<String, Mutex>()

    /** Tải ảnh xem trước vào bộ đệm đĩa nếu chưa có; mọi thao tác đĩa/mạng chạy ngoài luồng chính. */
    suspend fun getOrFetch(baseUrl: String, rawUrl: String): File? = withContext(io) {
        val resolved = KeyboardApiClient.resolveUrl(baseUrl, rawUrl) ?: return@withContext null
        val key = FileVerifier.sha256Hex(resolved.toByteArray())
        val target = File(dir, key)

        if (target.isFile && target.length() > 0L) {
            target.setLastModified(clock())
            return@withContext target
        }

        // Khoá theo từng URL để nhiều ô dùng cùng ảnh không tải trùng đồng thời.
        val mutex = keyLocks.computeIfAbsent(key) { Mutex() }
        try {
            mutex.withLock {
                if (target.isFile && target.length() > 0L) {
                    target.setLastModified(clock())
                    return@withLock target
                }
                if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return@withLock null
                val result = client.downloadVerifiedFile(
                    baseUrl = baseUrl,
                    rawUrl = rawUrl,
                    target = target,
                    expectedSha256 = null,
                    maxBytes = MAX_PREVIEW_ITEM_BYTES,
                )
                if (result is DownloadResult.Success && target.isFile) {
                    target.setLastModified(clock())
                    trimIfNeeded(keep = target)
                    target
                } else {
                    null
                }
            }
        } finally {
            if (keyLocks.size > MAX_LOCK_KEYS) keyLocks.clear()
        }
    }

    /** Xoá toàn bộ tệp xem trước trong bộ đệm đĩa. */
    fun clear() {
        synchronized(trimLock) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun trimIfNeeded(keep: File) {
        synchronized(trimLock) {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: return
            var total = files.sumOf { it.length() }
            if (total <= maxBytes) return
            // Xoá các tệp lâu không dùng nhất theo lastModified, giữ lại tệp vừa tải về.
            val sorted = files.sortedBy { it.lastModified() }
            for (file in sorted) {
                if (total <= maxBytes) break
                if (file.name == keep.name) continue
                val size = file.length()
                if (file.delete()) {
                    total -= size
                }
            }
        }
    }

    companion object {
        const val DIR_NAME = "preview"
        const val MAX_DISK_BYTES = 50L * 1024L * 1024L
        const val MAX_PREVIEW_ITEM_BYTES = 4L * 1024L * 1024L
        private const val MAX_LOCK_KEYS = 256
    }
}
