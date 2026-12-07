package vn.projectb.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

sealed interface KbThemeReadResult {
    data class Success(
        val spec: ThemeSpec,
        val imageBytes: ByteArray?,
        val ornamentBytes: ByteArray? = null,
    ) : KbThemeReadResult
    data class Error(val reason: String) : KbThemeReadResult
}

/** Đọc/ghi gói `.kbtheme` (zip) kèm các lớp chặn an toàn chống Zip Slip và zip bomb. */
object KbThemeArchive {
    const val THEME_JSON = "theme.json"
    const val BACKGROUND_WEBP = "background.webp"
    const val BACKGROUND_GIF = "background.gif"
    const val KEY_ORNAMENT_WEBP = "key_ornament.webp"
    const val KEY_ORNAMENT_PNG = "key_ornament.png"
    const val MAX_ENTRIES = 10
    const val MAX_JSON_BYTES = 64 * 1024
    const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    const val MAX_ORNAMENT_BYTES = 512 * 1024
    const val MAX_TOTAL_BYTES = 8 * 1024 * 1024

    fun write(
        spec: ThemeSpec,
        imageBytes: ByteArray?,
        output: OutputStream,
        ornamentBytes: ByteArray? = null,
    ) {
        val withBg = if (spec.background.type == ThemeBackgroundType.IMAGE && imageBytes != null) {
            // Nền động giữ đúng tên background.gif / background.webp để không làm mất định dạng gốc khi xuất gói.
            val imageFile = if (spec.background.animatedImage) {
                when (spec.background.imageFile) {
                    BACKGROUND_GIF, BACKGROUND_WEBP -> spec.background.imageFile
                    else -> if (ImageSniffer.sniff(imageBytes)?.mime == "image/gif") BACKGROUND_GIF else BACKGROUND_WEBP
                }
            } else {
                BACKGROUND_WEBP
            }
            spec.copy(background = spec.background.copy(imageFile = imageFile))
        } else {
            val type = if (spec.background.type == ThemeBackgroundType.IMAGE) ThemeBackgroundType.SOLID else spec.background.type
            spec.copy(background = spec.background.copy(type = type, imageFile = null, animatedImage = false))
        }
        val cleanSpec = if (ornamentBytes != null) {
            val ornName = when (withBg.key.ornamentFile) {
                KEY_ORNAMENT_PNG, KEY_ORNAMENT_WEBP -> withBg.key.ornamentFile
                else -> if (sniffOrnamentMime(ornamentBytes) == "image/png") KEY_ORNAMENT_PNG else KEY_ORNAMENT_WEBP
            }
            withBg.copy(key = withBg.key.copy(ornamentFile = ornName)).sanitized()
        } else {
            withBg.copy(key = withBg.key.copy(ornamentFile = null)).sanitized()
        }
        ZipOutputStream(output).use { zos ->
            zos.putNextEntry(ZipEntry(THEME_JSON))
            zos.write(cleanSpec.encode().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            val imgFile = cleanSpec.background.imageFile
            if (cleanSpec.background.type == ThemeBackgroundType.IMAGE && imageBytes != null && imgFile != null) {
                zos.putNextEntry(ZipEntry(imgFile))
                zos.write(imageBytes)
                zos.closeEntry()
            }
            val ornFile = cleanSpec.key.ornamentFile
            if (ornamentBytes != null && ornFile != null && ornFile != imgFile) {
                zos.putNextEntry(ZipEntry(ornFile))
                zos.write(ornamentBytes)
                zos.closeEntry()
            }
        }
    }

    fun read(input: InputStream): KbThemeReadResult {
        val files = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0
        var count = 0
        try {
            ZipInputStream(input).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    count++
                    if (count > MAX_ENTRIES) {
                        return KbThemeReadResult.Error("Gói .kbtheme chứa quá nhiều tệp")
                    }
                    val name = entry.name
                    if (entry.isDirectory || !isSafeSingleSegmentName(name)) {
                        return KbThemeReadResult.Error("Đường dẫn tệp bên trong gói không hợp lệ")
                    }
                    if (name in files) {
                        return KbThemeReadResult.Error("Gói .kbtheme có tệp trùng tên")
                    }
                    val entryLimit = if (name == THEME_JSON) MAX_JSON_BYTES else MAX_IMAGE_BYTES
                    // Đếm byte thực tế khi đọc: không tin entry.size vì zip ác ý có thể giả mạo kích thước nhỏ.
                    val bytes = readBounded(zis, entryLimit, MAX_TOTAL_BYTES - totalBytes)
                        ?: return KbThemeReadResult.Error("Gói .kbtheme vượt quá giới hạn dung lượng")
                    totalBytes += bytes.size
                    files[name] = bytes
                    zis.closeEntry()
                }
            }
        } catch (_: ZipException) {
            return KbThemeReadResult.Error("File không phải gói .kbtheme hợp lệ")
        } catch (_: IllegalArgumentException) {
            // ZipInputStream ném IllegalArgumentException("MALFORMED") khi tên tệp trong header zip không phải UTF-8 hợp lệ.
            return KbThemeReadResult.Error("File không phải gói .kbtheme hợp lệ")
        } catch (_: IOException) {
            return KbThemeReadResult.Error("Không đọc được file .kbtheme")
        }

        if (count == 0) {
            return KbThemeReadResult.Error("File không phải gói .kbtheme hợp lệ")
        }
        val jsonBytes = files[THEME_JSON]
            ?: return KbThemeReadResult.Error("Gói .kbtheme thiếu theme.json")
        val spec = when (val parsed = ThemeSpec.parse(jsonBytes.toString(Charsets.UTF_8))) {
            is ThemeSpecParseResult.Success -> parsed.spec
            is ThemeSpecParseResult.UnsupportedVersion ->
                return KbThemeReadResult.Error("Phiên bản chủ đề (${parsed.version}) không được hỗ trợ")
            is ThemeSpecParseResult.InvalidJson ->
                return KbThemeReadResult.Error("Tệp theme.json trong gói bị lỗi")
        }

        val imageBytes = if (spec.background.type == ThemeBackgroundType.IMAGE) {
            val imgName = spec.background.imageFile
                ?: return KbThemeReadResult.Error("Gói .kbtheme thiếu ảnh nền đã khai báo")
            if (imgName == THEME_JSON) {
                return KbThemeReadResult.Error("Tên tệp ảnh nền không hợp lệ")
            }
            files[imgName]
                ?: return KbThemeReadResult.Error("Gói .kbtheme thiếu ảnh nền đã khai báo")
        } else {
            null
        }
        val ornamentBytes = spec.key.ornamentFile?.let { ornName ->
            if (ornName == THEME_JSON || ornName == spec.background.imageFile) {
                return KbThemeReadResult.Error("Tên tệp hoạ tiết phím không hợp lệ")
            }
            val rawOrn = files[ornName]
                ?: return KbThemeReadResult.Error("Gói .kbtheme thiếu tệp hoạ tiết phím đã khai báo")
            if (rawOrn.size > MAX_ORNAMENT_BYTES) {
                return KbThemeReadResult.Error("Tệp hoạ tiết phím vượt quá giới hạn 512 KB")
            }
            val mime = sniffOrnamentMime(rawOrn)
            if (mime != "image/webp" && mime != "image/png") {
                return KbThemeReadResult.Error("Hoạ tiết phím chỉ hỗ trợ PNG hoặc WebP trong suốt")
            }
            rawOrn
        }
        return KbThemeReadResult.Success(spec, imageBytes, ornamentBytes)
    }

    internal fun sniffOrnamentMime(bytes: ByteArray): String? {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        val sniffed = ImageSniffer.sniff(bytes)?.mime
        return if (sniffed == "image/webp") "image/webp" else null
    }

    private fun readBounded(stream: InputStream, entryLimit: Int, remainingBudget: Int): ByteArray? {
        val limit = minOf(entryLimit, remainingBudget)
        if (limit < 0) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var readTotal = 0
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            readTotal += n
            if (readTotal > limit) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
