package vn.projectb.network

import java.io.ByteArrayInputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
}
