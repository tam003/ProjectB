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

    @Test
    fun rejectsNonZipDuplicateEntriesAndThemeJsonAsImage() {
        val nonZip = assertIs<KbThemeReadResult.Error>(
            KbThemeArchive.read(ByteArrayInputStream("not-a-zip".toByteArray())),
        )
        assertEquals("File không phải gói .kbtheme hợp lệ", nonZip.reason)

        val validJson = ThemeSpec().encode().toByteArray()
        val duplicateZip = buildDuplicateNameZip(KbThemeArchive.THEME_JSON, validJson)
        val duplicateResult = assertIs<KbThemeReadResult.Error>(
            KbThemeArchive.read(ByteArrayInputStream(duplicateZip)),
        )
        assertEquals("Gói .kbtheme có tệp trùng tên", duplicateResult.reason)

        val selfImgSpec = ThemeSpec(
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = KbThemeArchive.THEME_JSON),
        ).encode()
        val selfImgZip = buildZip(KbThemeArchive.THEME_JSON to selfImgSpec.toByteArray())
        assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(selfImgZip)))
    }

    @Test
    fun rejectsZipWithInvalidUtf8EntryName() {
        val placeholder = "z9q7"
        val raw = buildZip(
            placeholder to "x".toByteArray(),
            KbThemeArchive.THEME_JSON to ThemeSpec().encode().toByteArray(),
        )
        val rawText = raw.toString(Charsets.ISO_8859_1)
        val idx = rawText.indexOf(placeholder)
        assertTrue(idx >= 0)
        // Byte UTF-8 không hợp lệ ở tên tệp trong header cục bộ khiến ZipInputStream ném IllegalArgumentException.
        byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0xFD.toByte(), 0xFC.toByte()).copyInto(raw, idx)

        val result = assertIs<KbThemeReadResult.Error>(KbThemeArchive.read(ByteArrayInputStream(raw)))
        assertEquals("File không phải gói .kbtheme hợp lệ", result.reason)
    }

    private fun buildDuplicateNameZip(name: String, data: ByteArray): ByteArray {
        val placeholder = "X" + name.drop(1)
        val raw = buildZip(name to data, placeholder to data)
        val replacement = name.toByteArray(Charsets.US_ASCII)
        val rawText = raw.toString(Charsets.ISO_8859_1)
        var idx = rawText.indexOf(placeholder)
        while (idx >= 0) {
            replacement.copyInto(raw, idx)
            idx = rawText.indexOf(placeholder, idx + 1)
        }
        return raw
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
