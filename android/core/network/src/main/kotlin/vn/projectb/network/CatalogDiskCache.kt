package vn.projectb.network

import java.io.File
import java.io.IOException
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
class CatalogDiskCache(private val dir: File) {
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
        try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return
            val target = fileFor(key)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(json.encodeToString(CachedPayload(etag, body, now)), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (_: IOException) {
            // Ghi cache là best-effort, không làm hỏng phản hồi mạng chính.
        }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun totalBytes(): Long = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }
}
