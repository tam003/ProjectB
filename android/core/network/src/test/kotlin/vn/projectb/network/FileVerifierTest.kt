package vn.projectb.network

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class FileVerifierTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun writeVerifiedSavesMatchingSha256() {
        val bytes = "noi-dung-kbtheme-hop-le".toByteArray()
        val expected = FileVerifier.sha256Hex(bytes)
        val target = File(temp.root, "ok.kbtheme")

        val result = FileVerifier.writeVerified(ByteArrayInputStream(bytes), target, expected, 1024L)
        val ok = assertIs<DownloadResult.Success>(result)
        assertEquals(expected, ok.sha256)
        assertEquals(bytes.size.toLong(), ok.sizeBytes)
        assertTrue(target.isFile)
        assertEquals(expected, FileVerifier.sha256Hex(target))
    }

    @Test
    fun writeVerifiedDeletesTempAndTargetRemainsAbsentOnHashMismatch() {
        val bytes = "file-bi-hong".toByteArray()
        val target = File(temp.root, "bad.kbtheme")
        val wrongHash = "a".repeat(64)

        val result = FileVerifier.writeVerified(ByteArrayInputStream(bytes), target, wrongHash, 1024L)
        assertIs<DownloadResult.HashMismatch>(result)
        assertFalse(target.exists())
        assertTrue(temp.root.listFiles().orEmpty().isEmpty(), "Phải xoá sạch tệp tạm khi lệch SHA-256")
    }

    @Test
    fun writeVerifiedRejectsOversizedStreamAndCleansUp() {
        val bytes = ByteArray(2048) { 7 }
        val target = File(temp.root, "big.gif")

        val result = FileVerifier.writeVerified(ByteArrayInputStream(bytes), target, null, 512L)
        assertIs<DownloadResult.TooLarge>(result)
        assertFalse(target.exists())
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun writeVerifiedPreservesExistingTargetOnFailureAndReplacesAtomicallyOnSuccess() {
        val original = "du-lieu-cu-hop-le".toByteArray()
        val target = File(temp.root, "theme.kbtheme").apply { writeBytes(original) }

        val badResult = FileVerifier.writeVerified(
            ByteArrayInputStream("du-lieu-moi-sai-hash".toByteArray()),
            target,
            "b".repeat(64),
            1024L,
        )
        assertIs<DownloadResult.HashMismatch>(badResult)
        assertContentEquals(original, target.readBytes())
        assertEquals(listOf("theme.kbtheme"), temp.root.listFiles().orEmpty().map { it.name })

        val updated = "du-lieu-moi-hop-le".toByteArray()
        val okResult = FileVerifier.writeVerified(
            ByteArrayInputStream(updated),
            target,
            FileVerifier.sha256Hex(updated),
            1024L,
        )
        assertIs<DownloadResult.Success>(okResult)
        assertContentEquals(updated, target.readBytes())
        assertEquals(listOf("theme.kbtheme"), temp.root.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun writeVerifiedDeletesTempFileOnRuntimeException() {
        val target = File(temp.root, "crash.webp")
        val crashingStream = object : InputStream() {
            override fun read(): Int = throw IllegalStateException("luồng đọc bị sập")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IllegalStateException("luồng đọc bị sập")
        }

        assertFailsWith<IllegalStateException> {
            FileVerifier.writeVerified(crashingStream, target, null, 1024L)
        }
        assertFalse(target.exists())
        assertTrue(temp.root.listFiles().orEmpty().isEmpty(), "Phải xoá sạch tệp .part ngay cả khi có RuntimeException")
    }

    @Test
    fun catalogDiskCacheEvictsOldestFilesWhenExceedingLimit() {
        val cacheDir = File(temp.root, "catalog-cache")
        val cache = CatalogDiskCache(cacheDir, maxBytes = 260L)
        val payload = "x".repeat(70)

        cache.write("key-1", "\"e1\"", payload, now = 10_000L)
        cache.write("key-2", "\"e2\"", payload, now = 20_000L)
        cache.write("key-3", "\"e3\"", payload, now = 30_000L)

        assertTrue(cache.totalBytes() <= 260L, "Dung lượng cache phải nằm trong giới hạn")
        assertNull(cache.read("key-1"), "Tệp cũ nhất phải bị đẩy ra trước")
        assertNotNull(cache.read("key-3"), "Tệp mới nhất phải được giữ lại")
        assertTrue(
            cacheDir.listFiles().orEmpty().none { it.name.endsWith(".tmp") },
            "Không được để sót tệp .tmp sau khi ghi cache",
        )
    }
}
