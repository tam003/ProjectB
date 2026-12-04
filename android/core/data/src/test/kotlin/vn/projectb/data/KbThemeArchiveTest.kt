package vn.projectb.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KbThemeArchiveTest {
    @Test
    fun writeAndReadRoundTripWithImage() {
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "Ảnh mẫu",
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF112233",
                imageFile = "background.webp",
                blurRadius = 8,
                dimAlpha = 35,
            ),
        )
        val fakeImg = byteArrayOf(1, 2, 3, 4, 5)
        val out = ByteArrayOutputStream()
        KbThemeArchive.write(spec, fakeImg, out)

        val result = assertIs<KbThemeReadResult.Success>(KbThemeArchive.read(ByteArrayInputStream(out.toByteArray())))
        assertEquals("Ảnh mẫu", result.spec.name)
        assertEquals(ThemeBackgroundType.IMAGE, result.spec.background.type)
        assertContentEquals(fakeImg, result.imageBytes)
    }

    @Test
    fun writeSolidThemeWithoutImageProducesNullImageBytes() {
        val out = ByteArrayOutputStream()
        KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Đơn sắc"), null, out)

        val result = assertIs<KbThemeReadResult.Success>(KbThemeArchive.read(ByteArrayInputStream(out.toByteArray())))
        assertEquals("Đơn sắc", result.spec.name)
        assertEquals(ThemeBackgroundType.SOLID, result.spec.background.type)
        assertNull(result.imageBytes)
    }

    @Test
    fun rejectsZipSlipAbsolutePathsAndDirectories() {
        for (badName in listOf("../evil.txt", "/etc/passwd", "sub\\file.png", "sub/nested.webp", "dir/")) {
            val data = if (badName.endsWith("/")) byteArrayOf() else "x".toByteArray()
            val bytes = buildZip(badName to data, "theme.json" to ThemeSpec().encode().toByteArray())
            val result = assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(bytes)))
            assertTrue(result.reason.isNotBlank())
        }
    }

    @Test
    fun rejectsTooManyEntriesAndOversizedJson() {
        val many = (1..12).map { "f$it.txt" to byteArrayOf(1) }.toTypedArray()
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(buildZip(*many))))

        val hugeJson = ByteArray(KbThemeArchive.MAX_JSON_BYTES + 16) { ' '.code.toByte() }
        val bytes = buildZip("theme.json" to hugeJson)
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(bytes)))
    }

    @Test
    fun rejectsOversizedImageAndTotalBudget() {
        val validJson = ThemeSpec().encode().toByteArray()
        val oversizedImage = ByteArray(KbThemeArchive.MAX_IMAGE_BYTES + 1)
        val overImageZip = buildZip("theme.json" to validJson, "background.webp" to oversizedImage)
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(overImageZip)))

        // Mỗi ảnh nhỏ hơn 4 MB nhưng tổng 3 ảnh vượt quá giới hạn 8 MB toàn gói.
        val chunk = ByteArray(3 * 1024 * 1024)
        val overTotalZip = buildZip(
            "theme.json" to validJson,
            "a.bin" to chunk,
            "b.bin" to chunk,
            "c.bin" to chunk,
        )
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(overTotalZip)))
    }

    @Test
    fun rejectsUnsupportedVersionInvalidJsonAndMissingFiles() {
        val badVer = buildZip("theme.json" to """{"formatVersion": 99}""".toByteArray())
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(badVer)))

        val badJson = buildZip("theme.json" to "{not-json".toByteArray())
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(badJson)))

        val missingJson = buildZip("other.txt" to "hi".toByteArray())
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(missingJson)))

        val missingImgSpec = ThemeSpec(
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = "bg.webp"),
        ).encode()
        val missingImgZip = buildZip("theme.json" to missingImgSpec.toByteArray())
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(missingImgZip)))
    }

    private fun buildZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                if (data.isNotEmpty()) zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
