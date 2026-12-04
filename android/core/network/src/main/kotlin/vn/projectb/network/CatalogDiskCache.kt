package vn.projectb.network

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CachedPayload(
    val etag: String? = null,
    val body: String,
    val savedAt: Long,
)

/** Lưu bản JSON + ETag của danh mục xuống đĩa để dùng 304 Not Modified và hiển thị khi mất mạng. */
class CatalogDiskCache(
    private val dir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    private val json = Json { ignoreUnknownKeys = true }

    internal fun read(key: String): CachedPayload? {
        val file = fileFor(key)
        if (!file.isFile) return null
        return try {
            json.decodeFromString<CachedPayload>(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    internal fun write(key: String, etag: String?, body: String, now: Long = System.currentTimeMillis()) {
        var tmp: File? = null
        try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return
            val target = fileFor(key)
            // Tên tệp tạm duy nhất theo nanoTime để hai luồng ghi đồng thời cùng một khoá không giẫm lên nhau.
            tmp = File(dir, "${target.name}.${System.nanoTime()}.tmp")
            tmp.writeText(json.encodeToString(CachedPayload(etag, body, now)), Charsets.UTF_8)
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            if (now > 0L) {
                target.setLastModified(now)
            }
            evictIfNeeded(keep = target)
        } catch (_: IOException) {
            // Ghi cache là best-effort, không làm hỏng phản hồi mạng chính.
        } finally {
            tmp?.delete()
        }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun totalBytes(): Long = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    private fun evictIfNeeded(keep: File) {
        val limit = maxBytes.coerceAtLeast(0L)
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }.orEmpty()
        var total = files.sumOf { it.length() }
        if (total <= limit) return
        // Xoá các tệp cũ nhất trước khi dung lượng vượt ngưỡng tối đa (mặc định 10 MB).
        val oldestFirst = files
            .filter { it.absolutePath != keep.absolutePath }
            .sortedBy { it.lastModified() }
        for (file in oldestFirst) {
            if (total <= limit) break
            val size = file.length()
            if (file.delete()) {
                total -= size
            }
        }
        if (total > limit && keep.isFile) {
            keep.delete()
        }
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 10L * 1024L * 1024L
    }
}
