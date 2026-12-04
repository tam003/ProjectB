package vn.projectb.network

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Tiện ích băm SHA-256 và ghi tệp có giới hạn dung lượng, xoá ngay tệp tạm nếu lệch hash hoặc vượt ngưỡng. */
object FileVerifier {
    private val SHA_HEX = Regex("^[a-fA-F0-9]{64}$")

    fun isValidSha256(value: String?): Boolean = value != null && SHA_HEX.matches(value.trim())

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun writeVerified(
        input: InputStream,
        target: File,
        expectedSha256: String?,
        maxBytes: Long,
    ): DownloadResult {
        val normalizedExpected = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (normalizedExpected != null && !isValidSha256(normalizedExpected)) {
            return DownloadResult.Error("Mã kiểm tra SHA-256 không hợp lệ", retryable = false)
        }
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            return DownloadResult.Error("Không tạo được thư mục lưu tệp", retryable = false)
        }

        val tmp = File(parent ?: File("."), "${target.name}.${System.nanoTime()}.part")
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val buf = ByteArray(16 * 1024)
            tmp.outputStream().use { out ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        out.close()
                        tmp.delete()
                        return DownloadResult.TooLarge(maxBytes)
                    }
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
                out.fd.sync()
            }
            if (total <= 0L) {
                tmp.delete()
                return DownloadResult.Error("Tệp tải về bị rỗng", retryable = true)
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (normalizedExpected != null && actual != normalizedExpected) {
                // Sai SHA-256: xoá ngay tệp hỏng thay vì giữ lại trong kho (spec §9).
                tmp.delete()
                return DownloadResult.HashMismatch(expected = normalizedExpected, actual = actual)
            }
            if (target.exists() && !target.delete()) {
                tmp.delete()
                return DownloadResult.Error("Không thể thay thế tệp đích", retryable = false)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            DownloadResult.Success(sha256 = actual, sizeBytes = total)
        } catch (e: IOException) {
            tmp.delete()
            DownloadResult.Error(e.message ?: "Lỗi ghi tệp tải về", retryable = true)
        }
    }
}
