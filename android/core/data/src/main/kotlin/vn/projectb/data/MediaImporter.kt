package vn.projectb.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Chép ảnh người dùng chọn (Photo Picker) vào kho: GIF/WebP động giữ nguyên, ảnh tĩnh đổi sang WebP 512px. */
class MediaImporter(
    private val resolver: ContentResolver,
    private val repository: MediaRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Result(val added: Int = 0, val duplicates: Int = 0, val tooLarge: Int = 0, val unreadable: Int = 0)

    private enum class Outcome { ADDED, DUPLICATE, TOO_LARGE, UNREADABLE }

    /** Ném [IOException] khi không ghi được vào kho (đầy bộ nhớ): lỗi của cả đợt, không phải của một ảnh. */
    suspend fun import(uris: List<Uri>): Result = withContext(io) {
        val dir = repository.dir
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Không tạo được thư mục $dir")
        var result = Result()
        for (uri in uris) {
            result = when (importOne(uri, dir)) {
                Outcome.ADDED -> result.copy(added = result.added + 1)
                Outcome.DUPLICATE -> result.copy(duplicates = result.duplicates + 1)
                Outcome.TOO_LARGE -> result.copy(tooLarge = result.tooLarge + 1)
                Outcome.UNREADABLE -> result.copy(unreadable = result.unreadable + 1)
            }
        }
        result
    }

    private suspend fun importOne(uri: Uri, dir: File): Outcome {
        var source: File? = null
        var converted: File? = null
        try {
            source = File.createTempFile("import-", ".tmp", dir)
            when (copy(uri, source)) {
                CopyResult.UNREADABLE -> return Outcome.UNREADABLE
                CopyResult.TOO_LARGE -> return Outcome.TOO_LARGE
                CopyResult.OK -> Unit
            }
            val header = ImageSniffer.sniff(readHead(source))
            val stored = if (header?.animated == true) {
                if (source.length() > MAX_ANIMATED_BYTES) return Outcome.TOO_LARGE
                Stored(source, MediaKind.GIF, header.mime, header.width, header.height, extensionOf(header.mime))
            } else {
                val bitmap = decodeStatic(source) ?: return Outcome.UNREADABLE
                try {
                    val out = File.createTempFile("convert-", ".tmp", dir).also { converted = it }
                    val compressed = out.outputStream().use { bitmap.compress(webpFormat(), WEBP_QUALITY, it) }
                    // Không lưu file rỗng/hỏng nếu bộ mã hoá WebP trả false.
                    if (!compressed) return Outcome.UNREADABLE
                    Stored(out, MediaKind.STICKER, WEBP, bitmap.width, bitmap.height, "webp")
                } finally {
                    bitmap.recycle()
                }
            }
            val sha = sha256(stored.file)
            if (repository.findBySha(sha) != null) return Outcome.DUPLICATE
            val expectedSize = stored.file.length()
            val target = File(dir, "$sha.${stored.extension}")
            if (!target.isFile || target.length() != expectedSize) {
                // File mồ côi rỗng/hỏng cùng tên được thay thế; file hoàn chỉnh giữ nguyên để tránh hụt file khi đọc đồng thời.
                if (target.exists()) target.delete()
                if (!stored.file.renameTo(target) && (!target.isFile || target.length() != expectedSize)) {
                    throw IOException("Không đổi tên được $target")
                }
            }
            val item = MediaItem(
                kind = stored.kind,
                source = MediaSource.LOCAL_IMPORT,
                localPath = target.name,
                mime = stored.mime,
                width = stored.width,
                height = stored.height,
                sizeBytes = expectedSize,
                sha256 = sha,
                addedAt = clock(),
            )
            // Luồng khác vừa chèn cùng sha256: giữ nguyên target vì đó là file đang dùng của luồng thắng cuộc.
            if (!repository.add(item)) return Outcome.DUPLICATE
            return Outcome.ADDED
        } finally {
            source?.delete()
            converted?.delete()
        }
    }

    private class Stored(val file: File, val kind: MediaKind, val mime: String, val width: Int, val height: Int, val extension: String)

    private enum class CopyResult { OK, TOO_LARGE, UNREADABLE }

    // Chép có giới hạn: ảnh động quá 8 MB bị loại sau đó, còn giới hạn ở đây chỉ để một file khổng lồ không làm đầy đĩa.
    private fun copy(uri: Uri, target: File): CopyResult {
        val input = try {
            resolver.openInputStream(uri)
        } catch (_: FileNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return CopyResult.UNREADABLE
        input.use { stream ->
            target.outputStream().use { out ->
                val buffer = ByteArray(BUFFER_BYTES)
                var total = 0L
                while (true) {
                    val read = try {
                        stream.read(buffer)
                    } catch (_: IOException) {
                        // Lỗi đọc từ nguồn chỉ làm hỏng ảnh này, không chặn cả đợt nhập; lỗi ghi xuống kho vẫn ném ra ngoài.
                        return CopyResult.UNREADABLE
                    }
                    if (read < 0) break
                    total += read
                    if (total > MAX_SOURCE_BYTES) return CopyResult.TOO_LARGE
                    out.write(buffer, 0, read)
                }
            }
        }
        return CopyResult.OK
    }

    private fun readHead(file: File): ByteArray = file.inputStream().use { stream ->
        val head = ByteArray(ImageSniffer.HEADER_BYTES)
        val read = stream.read(head).coerceAtLeast(0)
        head.copyOf(read)
    }

    /** Giải mã thu nhỏ về cạnh dài [MAX_STATIC_SIDE] và xoay theo EXIF (ảnh chụp dọc lưu xoay ngang). null nếu không đọc được. */
    private fun decodeStatic(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_STATIC_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > MAX_STATIC_SIDE) {
            val scale = MAX_STATIC_SIDE.toFloat() / longest
            // Chặn dưới 1px để ảnh tỉ lệ cực dài không làm createScaledBitmap ném lỗi kích thước 0.
            val targetWidth = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetHeight = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        val matrix = exifMatrix(file) ?: return scaled
        val rotated = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
        if (rotated !== scaled) scaled.recycle()
        return rotated
    }

    private fun exifMatrix(file: File): Matrix? = try {
        val orientation = ExifInterface(file.path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
                else -> return null
            }
        }
    } catch (_: IOException) {
        null
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    private fun extensionOf(mime: String) = if (mime == WEBP) "webp" else "gif"

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Zalo/Messenger hay từ chối GIF lớn hơn mức này (spec §3.3). */
        const val MAX_ANIMATED_BYTES = 8L * 1024 * 1024
        const val MAX_SOURCE_BYTES = 50L * 1024 * 1024
        const val MAX_STATIC_SIDE = 512
        private const val WEBP = "image/webp"
        private const val WEBP_QUALITY = 90
        private const val BUFFER_BYTES = 64 * 1024
    }
}
