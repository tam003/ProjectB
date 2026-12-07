package vn.projectb.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Chép ảnh/gói ZIP/tệp sticker vào kho: GIF/WebP động giữ nguyên, ảnh tĩnh đổi sang WebP 512px. */
class MediaImporter(
    private val resolver: ContentResolver,
    private val repository: MediaRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Result(val added: Int = 0, val duplicates: Int = 0, val tooLarge: Int = 0, val unreadable: Int = 0)

    sealed interface SingleImportResult {
        data class Added(val id: Long) : SingleImportResult
        data class Duplicate(val existingId: Long) : SingleImportResult
        data object TooLarge : SingleImportResult
        data object Unreadable : SingleImportResult
    }

    data class ZipImportResult(
        val packName: String,
        val itemIds: List<Long> = emptyList(),
        val added: Int = 0,
        val duplicates: Int = 0,
        val tooLarge: Int = 0,
        val skipped: Int = 0,
        val truncated: Boolean = false,
    )

    /** Ném [IOException] khi không ghi được vào kho (đầy bộ nhớ): lỗi của cả đợt, không phải của một ảnh. */
    suspend fun import(uris: List<Uri>): Result = withContext(io) {
        val dir = ensureDir()
        var result = Result()
        for (uri in uris) {
            result = when (importOne(uri, dir)) {
                is SingleImportResult.Added -> result.copy(added = result.added + 1)
                is SingleImportResult.Duplicate -> result.copy(duplicates = result.duplicates + 1)
                SingleImportResult.TooLarge -> result.copy(tooLarge = result.tooLarge + 1)
                SingleImportResult.Unreadable -> result.copy(unreadable = result.unreadable + 1)
            }
        }
        result
    }

    /** Nhập một tệp ảnh/GIF/WebP cục bộ đã tải sẵn (vd từ link Telegram/Zalo) và trả về `id` mục trong kho. */
    suspend fun importFile(sourceFile: File, suggestedName: String = ""): SingleImportResult = withContext(io) {
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return@withContext SingleImportResult.Unreadable
        if (sourceFile.length() > MAX_SOURCE_BYTES) return@withContext SingleImportResult.TooLarge
        val dir = ensureDir()
        var tempCopy: File? = null
        try {
            tempCopy = File.createTempFile("import-file-", ".tmp", dir)
            sourceFile.inputStream().use { input ->
                tempCopy.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_SOURCE_BYTES) return@withContext SingleImportResult.TooLarge
                        out.write(buffer, 0, read)
                    }
                }
            }
            importPreparedSource(tempCopy, dir, suggestedName)
        } finally {
            tempCopy?.delete()
        }
    }

    /**
     * Nhập gói `.zip` / `.wastickers` chứa ảnh `.webp`, `.png`, `.jpg`, `.gif` trực tiếp offline.
     * Chặn Zip Slip (`..`, đường dẫn tuyệt đối) và Zip Bomb (tối đa [MAX_ZIP_ENTRIES] ảnh, tổng [MAX_ZIP_TOTAL_BYTES]).
     */
    suspend fun importZipArchive(
        uri: Uri,
        fallbackPackName: String = "Gói nhập từ ZIP",
    ): ZipImportResult = withContext(io) {
        val dir = ensureDir()
        val packName = resolveArchivePackName(uri, fallbackPackName)
        val rawStream = try {
            resolver.openInputStream(uri)
        } catch (_: FileNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: throw IOException("Không mở được tệp gói ZIP đã chọn")

        val itemIds = ArrayList<Long>()
        val seenIds = HashSet<Long>()
        var added = 0
        var duplicates = 0
        var tooLarge = 0
        var skipped = 0
        var truncated = false
        var totalExtracted = 0L
        var processedImages = 0
        val buffer = ByteArray(BUFFER_BYTES)

        rawStream.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = try {
                        zip.nextEntry
                    } catch (_: IOException) {
                        throw IOException("Tệp ZIP bị hỏng hoặc sai định dạng")
                    } catch (_: IllegalArgumentException) {
                        throw IOException("Tệp ZIP bị hỏng hoặc tên mục không hợp lệ")
                    } ?: break

                    try {
                        val rawName = entry.name ?: ""
                        if (entry.isDirectory) continue
                        val baseName = safeZipImageBaseName(rawName)
                        if (baseName == null) {
                            // Bỏ qua thư mục ẩn macOS, metadata JSON/TXT hoặc đường dẫn traversal nguy hiểm.
                            if (!isIgnorableArchiveMetadata(rawName)) skipped++
                            continue
                        }
                        if (processedImages >= MAX_ZIP_ENTRIES) {
                            truncated = true
                            break
                        }
                        processedImages++

                        var entryTemp: File? = null
                        try {
                            entryTemp = File.createTempFile("zip-item-", ".tmp", dir)
                            var entryBytes = 0L
                            var exceededEntry = false
                            var exceededArchive = false
                            entryTemp.outputStream().use { out ->
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read < 0) break
                                    entryBytes += read
                                    if (entryBytes > MAX_ZIP_ENTRY_BYTES) {
                                        exceededEntry = true
                                        break
                                    }
                                    totalExtracted += read
                                    if (totalExtracted > MAX_ZIP_TOTAL_BYTES) {
                                        exceededArchive = true
                                        break
                                    }
                                    out.write(buffer, 0, read)
                                }
                            }
                            if (exceededArchive) {
                                truncated = true
                                break
                            }
                            if (exceededEntry) {
                                tooLarge++
                                continue
                            }
                            val itemName = humanizeEntryLabel(baseName)
                            when (val outcome = importPreparedSource(entryTemp, dir, itemName)) {
                                is SingleImportResult.Added -> {
                                    added++
                                    if (seenIds.add(outcome.id)) itemIds.add(outcome.id)
                                }
                                is SingleImportResult.Duplicate -> {
                                    duplicates++
                                    if (outcome.existingId > 0L && seenIds.add(outcome.existingId)) {
                                        itemIds.add(outcome.existingId)
                                    }
                                }
                                SingleImportResult.TooLarge -> tooLarge++
                                SingleImportResult.Unreadable -> skipped++
                            }
                        } finally {
                            entryTemp?.delete()
                        }
                    } finally {
                        try {
                            zip.closeEntry()
                        } catch (_: IOException) {
                            // Bỏ qua lỗi closeEntry khi đã dừng sớm vì quá dung lượng.
                        }
                    }
                }
            }
        }

        ZipImportResult(
            packName = packName,
            itemIds = itemIds,
            added = added,
            duplicates = duplicates,
            tooLarge = tooLarge,
            skipped = skipped,
            truncated = truncated,
        )
    }

    private fun ensureDir(): File {
        val dir = repository.dir
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Không tạo được thư mục $dir")
        return dir
    }

    private suspend fun importOne(uri: Uri, dir: File): SingleImportResult {
        var source: File? = null
        try {
            source = File.createTempFile("import-", ".tmp", dir)
            when (copy(uri, source)) {
                CopyResult.UNREADABLE -> return SingleImportResult.Unreadable
                CopyResult.TOO_LARGE -> return SingleImportResult.TooLarge
                CopyResult.OK -> Unit
            }
            return importPreparedSource(source, dir, suggestedName = "")
        } finally {
            source?.delete()
        }
    }

    private suspend fun importPreparedSource(source: File, dir: File, suggestedName: String): SingleImportResult {
        var converted: File? = null
        try {
            val header = ImageSniffer.sniff(readHead(source))
            val stored = if (header?.animated == true) {
                if (source.length() > MAX_ANIMATED_BYTES) return SingleImportResult.TooLarge
                Stored(source, MediaKind.GIF, header.mime, header.width, header.height, extensionOf(header.mime))
            } else {
                val bitmap = decodeStatic(source) ?: return SingleImportResult.Unreadable
                try {
                    val out = File.createTempFile("convert-", ".tmp", dir).also { converted = it }
                    val compressed = out.outputStream().use { bitmap.compress(webpFormat(), WEBP_QUALITY, it) }
                    // Không lưu file rỗng/hỏng nếu bộ mã hoá WebP trả false.
                    if (!compressed) return SingleImportResult.Unreadable
                    Stored(out, MediaKind.STICKER, WEBP, bitmap.width, bitmap.height, "webp")
                } finally {
                    bitmap.recycle()
                }
            }
            val sha = sha256(stored.file)
            repository.findBySha(sha)?.let { existing ->
                return SingleImportResult.Duplicate(existing.id)
            }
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
                name = suggestedName.trim().take(MAX_NAME_LENGTH),
            )
            // Luồng khác vừa chèn cùng sha256: giữ nguyên target vì đó là file đang dùng của luồng thắng cuộc.
            val insertedId = repository.addReturningId(item)
            if (insertedId == -1L) {
                val winnerId = repository.findBySha(sha)?.id ?: -1L
                return SingleImportResult.Duplicate(winnerId)
            }
            return SingleImportResult.Added(insertedId)
        } finally {
            converted?.delete()
        }
    }

    private fun resolveArchivePackName(uri: Uri, fallback: String): String {
        val rawName = try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment
        val clean = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.substringAfterLast(':')
            ?.trim()
            ?.replace(Regex("\\.(zip|wastickers)$", RegexOption.IGNORE_CASE), "")
            ?.replace(Regex("[_]+"), " ")
            ?.trim()
            ?.take(80)
        return clean?.takeIf { it.isNotEmpty() } ?: fallback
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
        const val MAX_ZIP_ENTRIES = 150
        const val MAX_ZIP_ENTRY_BYTES = 12L * 1024 * 1024
        const val MAX_ZIP_TOTAL_BYTES = 64L * 1024 * 1024
        private const val MAX_NAME_LENGTH = 80
        private const val WEBP = "image/webp"
        private const val WEBP_QUALITY = 90
        private const val BUFFER_BYTES = 64 * 1024
        private val ALLOWED_ZIP_EXTENSIONS = setOf("webp", "png", "jpg", "jpeg", "gif")
        private val HEX_HASH_NAME = Regex("^[0-9a-fA-F]{32,64}$")

        /** Kiểm tra tên mục ZIP an toàn (chặn Zip Slip / ký tự điều khiển) và đúng đuôi ảnh cho phép. */
        internal fun safeZipImageBaseName(rawEntryName: String): String? {
            if (rawEntryName.isEmpty() || rawEntryName.startsWith("/") || rawEntryName.startsWith("\\")) return null
            if ('\\' in rawEntryName || rawEntryName.any { it.code < 0x20 }) return null
            val segments = rawEntryName.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
            if (segments.first().equals("__MACOSX", ignoreCase = true)) return null
            val base = segments.last()
            if (base.startsWith(".")) return null
            val ext = base.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in ALLOWED_ZIP_EXTENSIONS) return null
            return base
        }

        private fun isIgnorableArchiveMetadata(rawEntryName: String): Boolean {
            val lower = rawEntryName.lowercase(Locale.ROOT)
            val base = lower.substringAfterLast('/')
            return lower.startsWith("__macosx/") ||
                base.startsWith("._") ||
                base == "thumbs.db" ||
                base == ".ds_store" ||
                base == "title.txt" ||
                base == "author.txt" ||
                base == "contents.json"
        }

        private fun humanizeEntryLabel(baseName: String): String {
            val stem = baseName.substringBeforeLast('.').trim()
            if (stem.isEmpty() || HEX_HASH_NAME.matches(stem)) return ""
            return stem.replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ").trim().take(MAX_NAME_LENGTH)
        }
    }
}
