package vn.projectb.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PackStorageUsage(
    val packId: Long,
    val packName: String,
    val source: PackSource,
    val totalItems: Int,
    val downloadedItems: Int,
    val bytes: Long,
    val downloadedServerItems: Int = 0,
)

data class StorageSummary(
    val mediaBytes: Long,
    val themesBytes: Long,
    val cacheBytes: Long,
    val packs: List<PackStorageUsage>,
) {
    val totalBytes: Long get() = mediaBytes + themesBytes + cacheBytes
}

/** Tính toán dung lượng sticker/GIF, chủ đề, bộ nhớ đệm và dọn dẹp dữ liệu trên đĩa ngoài luồng chính. */
class StorageStatsRepository(
    context: Context,
    private val media: MediaRepository,
    private val packs: PackRepository,
    private val themesDir: File = ThemeStorage.dir(context.applicationContext),
    private val cacheRootDir: File = context.applicationContext.cacheDir,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val previewCacheDir: File get() = File(cacheRootDir, CACHE_PREVIEW)
    private val sendCacheDir: File get() = File(cacheRootDir, CACHE_SEND)
    private val catalogCacheDir: File get() = File(cacheRootDir, CACHE_CATALOG)
    private val themeDownloadsCacheDir: File get() = File(cacheRootDir, CACHE_THEME_DOWNLOADS)

    suspend fun computeSummary(): StorageSummary = withContext(io) {
        val mediaBytes = directorySizeBytes(media.dir)
        val themesBytes = directorySizeBytes(themesDir)
        val cacheBytes = directorySizeBytes(previewCacheDir) +
            directorySizeBytes(sendCacheDir) +
            directorySizeBytes(catalogCacheDir) +
            directorySizeBytes(themeDownloadsCacheDir)

        val packUsages = packs.listPacks().map { pack ->
            val items = packs.listPackItems(pack.id)
            var downloadedCount = 0
            var downloadedServerCount = 0
            var bytes = 0L
            for (item in items) {
                if (item.isDownloaded) {
                    downloadedCount++
                    if (item.source == MediaSource.SERVER && !item.fullUrl.isNullOrEmpty()) {
                        downloadedServerCount++
                    }
                    val file = media.fileOrNull(item)
                    if (file != null && file.isFile) {
                        bytes += file.length()
                    }
                }
            }
            PackStorageUsage(
                packId = pack.id,
                packName = pack.name,
                source = pack.source,
                totalItems = items.size,
                downloadedItems = downloadedCount,
                bytes = bytes,
                downloadedServerItems = downloadedServerCount,
            )
        }

        StorageSummary(
            mediaBytes = mediaBytes,
            themesBytes = themesBytes,
            cacheBytes = cacheBytes,
            packs = packUsages,
        )
    }

    suspend fun clearCaches() = withContext(io) {
        previewCacheDir.deleteRecursively()
        sendCacheDir.deleteRecursively()
        catalogCacheDir.deleteRecursively()
        themeDownloadsCacheDir.deleteRecursively()
    }

    suspend fun removeDownloadedServerFilesInPack(packId: Long): Int = withContext(io) {
        val items = packs.listPackItems(packId)
        var removed = 0
        for (item in items) {
            if (item.source == MediaSource.SERVER && item.isDownloaded && !item.fullUrl.isNullOrEmpty()) {
                if (media.removeLocalFileKeepBookmark(item)) removed++
            }
        }
        removed
    }

    suspend fun removeAllDownloadedServerFiles(): Int = withContext(io) {
        val items = media.listAll()
        var removed = 0
        for (item in items) {
            if (item.source == MediaSource.SERVER && item.isDownloaded && !item.fullUrl.isNullOrEmpty()) {
                if (media.removeLocalFileKeepBookmark(item)) removed++
            }
        }
        removed
    }

    private fun directorySizeBytes(root: File): Long {
        if (!root.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            // Bỏ qua symlink để tránh vòng lặp thư mục vô hạn khi thống kê dung lượng.
            if (Files.isSymbolicLink(current.toPath())) continue
            if (current.isFile) {
                total += current.length()
            } else if (current.isDirectory) {
                current.listFiles()?.forEach { stack.add(it) }
            }
        }
        return total
    }

    companion object {
        const val CACHE_PREVIEW = "preview"
        const val CACHE_SEND = "send"
        const val CACHE_CATALOG = "catalog"
        const val CACHE_THEME_DOWNLOADS = "theme-downloads"
    }
}
