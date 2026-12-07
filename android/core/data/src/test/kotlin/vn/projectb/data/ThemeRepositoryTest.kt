package vn.projectb.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: KeyboardDatabase
    private lateinit var repo: ThemeRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java).allowMainThreadQueries().build()
        repo = ThemeRepository(db.themes(), File(tmp.root, "themes"), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun saveUpdateDuplicateAndDeleteCleanDirectory() = runTest {
        val png = samplePngBytes(1600, 800)
        val webp = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(png))
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "Đêm mưa",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, color = "#FF111111", imageFile = "background.webp"),
        )
        val created = repo.saveNew(spec, webp)
        assertTrue(created.id.startsWith(ThemeRepository.CUSTOM_PREFIX))
        assertEquals(listOf(created), repo.themes.first())
        assertEquals("Đêm mưa", repo.loadSpec(created.id)?.name)
        assertTrue(repo.backgroundFile(created.id)?.isFile == true)
        assertEquals(created, repo.findById(created.id))

        now = 2_000L
        val updated = assertNotNull(repo.update(created.id, spec.copy(name = "Đêm sao"), ThemeRepository.BackgroundChange.Keep))
        assertEquals("Đêm sao", updated.name)
        assertEquals(2_000L, updated.updatedAt)
        assertTrue(repo.backgroundFile(created.id)?.isFile == true)

        now = 3_000L
        val copy = repo.duplicate(repo.loadSpec(created.id)!!, repo.backgroundFile(created.id), "Bản sao")
        assertEquals("Bản sao", copy.name)
        assertTrue(repo.backgroundFile(copy.id)?.isFile == true)
        assertEquals(listOf(copy.id, created.id), repo.themes.first().map { it.id })

        val dirBefore = File(File(tmp.root, "themes"), created.dirName)
        assertTrue(dirBefore.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        repo.delete(created.id)
        assertFalse(dirBefore.exists())
        assertNull(repo.findById(created.id))
        assertEquals(listOf(copy.id), repo.themes.first().map { it.id })
    }

    @Test
    fun updateClearAndReplaceBackground() = runTest {
        val webp1 = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(samplePngBytes(800, 400)))
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "Đổi nền",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, color = "#FF111111", imageFile = "background.webp"),
        )
        val saved = repo.saveNew(spec, webp1)
        val bgFile = assertNotNull(repo.backgroundFile(saved.id))
        assertTrue(bgFile.isFile)

        val webp2 = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(samplePngBytes(600, 300), NormalizedRect(0f, 0f, 0.5f, 0.5f)))
        assertNotNull(repo.update(saved.id, spec, ThemeRepository.BackgroundChange.Replace(webp2)))
        assertTrue(repo.backgroundFile(saved.id)?.isFile == true)

        val cleared = assertNotNull(repo.update(saved.id, spec, ThemeRepository.BackgroundChange.Clear))
        assertNull(repo.backgroundFile(cleared.id))
        assertFalse(bgFile.exists())
        assertEquals(ThemeBackgroundType.SOLID, repo.loadSpec(cleared.id)?.background?.type)

        // Chuyển IMAGE -> SOLID với BackgroundChange.Keep cũng phải xoá background.webp cũ.
        val reAdded = assertNotNull(repo.update(saved.id, spec, ThemeRepository.BackgroundChange.Replace(webp2)))
        val reAddedBg = assertNotNull(repo.backgroundFile(reAdded.id))
        assertTrue(reAddedBg.isFile)
        val switchedToSolid = assertNotNull(
            repo.update(
                saved.id,
                spec.copy(background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF000000")),
                ThemeRepository.BackgroundChange.Keep,
            ),
        )
        assertNull(repo.backgroundFile(switchedToSolid.id))
        assertFalse(reAddedBg.exists())
    }

    @Test
    fun saveNewFailureCleansUpCreatedDirectory() = runTest {
        val orphanRoot = File(tmp.root, "orphan-themes")
        val failingDao = object : ThemeDao by db.themes() {
            override suspend fun upsert(entity: CustomThemeEntity) {
                throw IOException("Lỗi ghi CSDL giả lập")
            }
        }
        val failingRepo = ThemeRepository(failingDao, orphanRoot, clock = { now })
        val webp = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(samplePngBytes(400, 200)))
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "Thất bại",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = "background.webp"),
        )
        assertFailsWith<IOException> {
            failingRepo.saveNew(spec, webp)
        }
        assertTrue(orphanRoot.listFiles().orEmpty().isEmpty())

        val validZip = ByteArrayOutputStream().also { KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC, null, it) }
        val importErr = assertIs<ThemeRepository.ImportThemeResult.Error>(
            failingRepo.importKbTheme(ByteArrayInputStream(validZip.toByteArray())),
        )
        assertEquals("Không lưu được chủ đề vào bộ nhớ", importErr.reason)
        assertTrue(orphanRoot.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun exportAndImportKbThemeRoundTripPreservesSpecAndImage() = runTest {
        val webp = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(samplePngBytes(600, 300)))
        val spec = BuiltInThemes.LIGHT_SPEC.copy(
            name = "Xuất thử",
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF223344",
                imageFile = "background.webp",
                blurRadius = 10,
                dimAlpha = 30,
            ),
            font = ThemeFont.BE_VIETNAM.id,
        )
        val saved = repo.saveNew(spec, webp)
        val exported = ByteArrayOutputStream()
        assertTrue(repo.exportKbTheme(saved.id, exported))

        repo.delete(saved.id)
        assertTrue(repo.themes.first().isEmpty())

        val imported = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(exported.toByteArray())),
        )
        assertEquals(ThemeSource.IMPORTED, imported.theme.source)
        val loaded = assertNotNull(repo.loadSpec(imported.theme.id))
        assertEquals("Xuất thử", loaded.name)
        assertEquals(10, loaded.background.blurRadius)
        assertEquals(30, loaded.background.dimAlpha)
        assertEquals(ThemeFont.BE_VIETNAM.id, loaded.font)
        assertTrue(repo.backgroundFile(imported.theme.id)?.isFile == true)
    }

    @Test
    fun importKbThemeWithRemoteSlugUsesDeterministicIdAndUpdatesInPlace() = runTest {
        val v1Out = ByteArrayOutputStream()
        KbThemeArchive.write(BuiltInThemes.DARK_SPEC.copy(name = "Đêm Sao v1"), null, v1Out)
        val first = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(v1Out.toByteArray()), source = ThemeSource.SERVER, remoteSlug = "night-sky"),
        )
        assertEquals(ThemeRepository.serverThemeId("night-sky"), first.theme.id)
        assertEquals("Đêm Sao v1", first.theme.name)

        val v2Out = ByteArrayOutputStream()
        KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Đêm Sao v2"), null, v2Out)
        val second = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(v2Out.toByteArray()), source = ThemeSource.SERVER, remoteSlug = "night-sky"),
        )
        assertEquals(first.theme.id, second.theme.id)
        assertEquals(first.theme.createdAt, second.theme.createdAt)
        val all = repo.themes.first()
        assertEquals(1, all.size)
        assertEquals("Đêm Sao v2", all.single().name)
    }

    @Test
    fun importAndExportPreservesKeyOrnamentAndArtisanKeyFields() = runTest {
        val tinyPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val artisanSpec = BuiltInThemes.LIGHT_SPEC.copy(
            name = "Hoa Xuân",
            key = BuiltInThemes.LIGHT_SPEC.key.copy(
                gradientEndColor = "#FFA8D7AE",
                functionGradientEndColor = "#FFEDE1AD",
                spaceFillColor = "#FFFFF7D4",
                innerBorderColor = "#90FFFBE0",
                ornamentFile = KbThemeArchive.KEY_ORNAMENT_PNG,
                ornamentPlacement = OrnamentPlacement.BOTTOM_CORNERS,
                ornamentScale = 0.35f,
                ornamentOverflowDp = 1.4f,
                ornamentAlpha = 96,
                spaceLabel = "Hoa Xuân",
                textItalic = true,
                textStrokeColor = "#E8FFFDF2",
                textStrokeWidthDp = 1.8f,
                textShadowColor = "#30213A26",
            ),
        )
        val zipOut = ByteArrayOutputStream()
        KbThemeArchive.write(artisanSpec, null, zipOut, ornamentBytes = tinyPng)
        val imported = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(zipOut.toByteArray()), source = ThemeSource.SERVER, remoteSlug = "hoa-xuan"),
        )
        val loaded = assertNotNull(repo.loadSpec(imported.theme.id))
        assertEquals(KbThemeArchive.KEY_ORNAMENT_PNG, loaded.key.ornamentFile)
        assertEquals("Hoa Xuân", loaded.key.spaceLabel)
        assertTrue(loaded.key.textItalic)
        assertEquals("#FFA8D7AE", loaded.key.gradientEndColor)
        assertTrue(repo.ornamentFileFor(imported.theme.dirName, loaded.key.ornamentFile)?.isFile == true)

        val reExport = ByteArrayOutputStream()
        assertTrue(repo.exportKbTheme(imported.theme.id, reExport))
        val reread = assertIs<KbThemeReadResult.Success>(KbThemeArchive.read(ByteArrayInputStream(reExport.toByteArray())))
        assertEquals(tinyPng.size, reread.ornamentBytes?.size)
        assertEquals("Hoa Xuân", reread.spec.key.spaceLabel)
    }

    @Test
    fun importKbThemeRejectsCorruptImageAndBadArchive() = runTest {
        assertIs<ThemeRepository.ImportThemeResult.Error>(
            repo.importKbTheme(ByteArrayInputStream("not-a-zip".toByteArray())),
        )

        val badImgZip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zos ->
                val specJson = ThemeSpec(
                    background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = "background.webp"),
                ).encode().toByteArray()
                zos.putNextEntry(ZipEntry(KbThemeArchive.THEME_JSON))
                zos.write(specJson)
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("background.webp"))
                zos.write("not-an-image".toByteArray())
                zos.closeEntry()
            }
        }
        assertIs<ThemeRepository.ImportThemeResult.Error>(
            repo.importKbTheme(ByteArrayInputStream(badImgZip.toByteArray())),
        )
    }

    @Test
    fun themeImageCodecScalesCropsAndDecodesFromUri() {
        val bigPng = samplePngBytes(2560, 1280)
        val encoded = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(bigPng))
        assertEquals("RIFF", String(encoded, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(encoded, 8, 4, Charsets.US_ASCII))
        val decoded = assertNotNull(BitmapFactory.decodeByteArray(encoded, 0, encoded.size))
        assertEquals(ThemeImageCodec.MAX_WIDTH_PX, decoded.width)
        assertEquals(640, decoded.height)
        decoded.recycle()

        val tempImg = File(tmp.root, "sample.png").apply { writeBytes(samplePngBytes(800, 400)) }
        val preview = assertNotNull(ThemeImageCodec.decodePreviewBitmap(context.contentResolver, android.net.Uri.fromFile(tempImg)))
        val croppedWebp = assertNotNull(ThemeImageCodec.cropAndEncodeWebp(preview, NormalizedRect(0.25f, 0.25f, 0.75f, 0.75f)))
        val croppedBmp = assertNotNull(BitmapFactory.decodeByteArray(croppedWebp, 0, croppedWebp.size))
        assertEquals(400, croppedBmp.width)
        assertEquals(200, croppedBmp.height)
        croppedBmp.recycle()
        preview.recycle()

        val rotatedJpg = File(tmp.root, "rotated.jpg")
        val rawBmp = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF112233.toInt()) }
        rotatedJpg.outputStream().use { rawBmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        rawBmp.recycle()
        ExifInterface(rotatedJpg.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val rotatedPreview = assertNotNull(ThemeImageCodec.decodePreviewBitmap(context.contentResolver, android.net.Uri.fromFile(rotatedJpg)))
        assertEquals(20, rotatedPreview.width)
        assertEquals(40, rotatedPreview.height)
        rotatedPreview.recycle()
    }

    @Test
    fun rejectsUnsafePathsAndUnknownIds() = runTest {
        assertNull(repo.loadSpecFromDir("../escape"))
        assertNull(repo.backgroundFileFor("../escape", "background.webp"))
        assertNull(repo.backgroundFileFor("valid", "../escape.webp"))
        assertNull(repo.loadSpec("custom:missing"))
        assertNull(repo.update("custom:missing", BuiltInThemes.LIGHT_SPEC))
        assertFalse(repo.exportKbTheme("custom:missing", ByteArrayOutputStream()))
        assertNotNull(UserData.get(context).themes)
    }

    @Test
    fun animatedGifRoundTripPreservesExactBytesAcrossSaveDuplicateExportImport() = runTest {
        val gifBytes = sampleAnimatedGifBytes()
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "GIF động",
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF112233",
                blurRadius = 15,
                dimAlpha = 25,
            ),
            effect = KeyEffectType.STAR,
            soundPack = SoundPack.TYPEWRITER.id,
        )
        val saved = repo.saveNew(spec, gifBytes)
        val savedSpec = assertNotNull(repo.loadSpec(saved.id))
        assertTrue(savedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_GIF, savedSpec.background.imageFile)
        assertEquals(0, savedSpec.background.blurRadius)
        assertEquals(KeyEffectType.STAR, savedSpec.effect)
        assertEquals(SoundPack.TYPEWRITER.id, savedSpec.soundPack)
        val savedBg = assertNotNull(repo.backgroundFile(saved.id))
        assertEquals(KbThemeArchive.BACKGROUND_GIF, savedBg.name)
        assertContentEquals(gifBytes, savedBg.readBytes())
        assertFalse(File(savedBg.parentFile, KbThemeArchive.BACKGROUND_WEBP).exists())

        val duplicated = repo.duplicate(savedSpec, savedBg, "GIF bản sao")
        val dupSpec = assertNotNull(repo.loadSpec(duplicated.id))
        assertTrue(dupSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_GIF, dupSpec.background.imageFile)
        val dupBg = assertNotNull(repo.backgroundFile(duplicated.id))
        assertContentEquals(gifBytes, dupBg.readBytes())

        val exported = ByteArrayOutputStream()
        assertTrue(repo.exportKbTheme(saved.id, exported))
        repo.delete(saved.id)

        val imported = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(exported.toByteArray())),
        )
        val importedSpec = assertNotNull(repo.loadSpec(imported.theme.id))
        assertTrue(importedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_GIF, importedSpec.background.imageFile)
        assertEquals(0, importedSpec.background.blurRadius)
        assertEquals(KeyEffectType.STAR, importedSpec.effect)
        assertEquals(SoundPack.TYPEWRITER.id, importedSpec.soundPack)
        val importedBg = assertNotNull(repo.backgroundFile(imported.theme.id))
        assertEquals(KbThemeArchive.BACKGROUND_GIF, importedBg.name)
        assertContentEquals(gifBytes, importedBg.readBytes())
    }

    @Test
    fun animatedWebpRoundTripPreservesExactBytes() = runTest {
        val animWebp = sampleAnimatedWebpBytes()
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "WebP động",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, blurRadius = 10),
        )
        val saved = repo.saveNew(spec, animWebp)
        val savedSpec = assertNotNull(repo.loadSpec(saved.id))
        assertTrue(savedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_WEBP, savedSpec.background.imageFile)
        assertEquals(0, savedSpec.background.blurRadius)
        assertContentEquals(animWebp, assertNotNull(repo.backgroundFile(saved.id)).readBytes())

        val exported = ByteArrayOutputStream()
        assertTrue(repo.exportKbTheme(saved.id, exported))
        repo.delete(saved.id)

        val imported = assertIs<ThemeRepository.ImportThemeResult.Success>(
            repo.importKbTheme(ByteArrayInputStream(exported.toByteArray())),
        )
        val importedSpec = assertNotNull(repo.loadSpec(imported.theme.id))
        assertTrue(importedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_WEBP, importedSpec.background.imageFile)
        assertContentEquals(animWebp, assertNotNull(repo.backgroundFile(imported.theme.id)).readBytes())
    }

    @Test
    fun updateSwitchingBetweenStaticAndAnimatedCleansStaleFiles() = runTest {
        val staticWebp = assertNotNull(ThemeImageCodec.encodeBackgroundWebp(samplePngBytes(600, 300)))
        val gifBytes = sampleAnimatedGifBytes()
        val baseSpec = BuiltInThemes.DARK_SPEC.copy(
            name = "Chuyển đổi nền",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, blurRadius = 8),
        )
        val created = repo.saveNew(baseSpec, staticWebp)
        val themeDir = File(File(tmp.root, "themes"), created.dirName)
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_WEBP).isFile)
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_GIF).exists())

        // Đổi từ WebP tĩnh sang GIF động: phải xoá background.webp cũ.
        repo.update(created.id, baseSpec, ThemeRepository.BackgroundChange.Replace(gifBytes))
        val afterGifSpec = assertNotNull(repo.loadSpec(created.id))
        assertTrue(afterGifSpec.background.animatedImage)
        assertEquals(0, afterGifSpec.background.blurRadius)
        assertEquals(KbThemeArchive.BACKGROUND_GIF, afterGifSpec.background.imageFile)
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_GIF).isFile)
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_WEBP).exists())

        // Giữ nền động khi chỉ đổi tên.
        repo.update(created.id, afterGifSpec.copy(name = "Đổi tên giữ GIF"), ThemeRepository.BackgroundChange.Keep)
        val keptSpec = assertNotNull(repo.loadSpec(created.id))
        assertEquals("Đổi tên giữ GIF", keptSpec.name)
        assertTrue(keptSpec.background.animatedImage)
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_GIF).isFile)

        // Đổi ngược từ GIF động sang WebP tĩnh: phải xoá background.gif cũ.
        repo.update(created.id, baseSpec.copy(background = baseSpec.background.copy(blurRadius = 12)), ThemeRepository.BackgroundChange.Replace(staticWebp))
        val afterWebpSpec = assertNotNull(repo.loadSpec(created.id))
        assertFalse(afterWebpSpec.background.animatedImage)
        assertEquals(12, afterWebpSpec.background.blurRadius)
        assertEquals(KbThemeArchive.BACKGROUND_WEBP, afterWebpSpec.background.imageFile)
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_WEBP).isFile)
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_GIF).exists())

        // Clear khi đang là GIF động: cả hai tệp đều phải biến mất.
        repo.update(created.id, baseSpec, ThemeRepository.BackgroundChange.Replace(gifBytes))
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_GIF).isFile)
        repo.update(created.id, baseSpec, ThemeRepository.BackgroundChange.Clear)
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_GIF).exists())
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_WEBP).exists())

        // Chuyển IMAGE -> SOLID với Keep khi đang là GIF động: cũng phải dọn background.gif.
        repo.update(created.id, baseSpec, ThemeRepository.BackgroundChange.Replace(gifBytes))
        assertTrue(File(themeDir, KbThemeArchive.BACKGROUND_GIF).isFile)
        repo.update(
            created.id,
            baseSpec.copy(background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF000000")),
            ThemeRepository.BackgroundChange.Keep,
        )
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_GIF).exists())
        assertFalse(File(themeDir, KbThemeArchive.BACKGROUND_WEBP).exists())
    }

    @Test
    fun oversizedAnimatedImageIsNotPreservedAsAnimated() = runTest {
        // GIF hợp lệ nhưng > 4 MB: saveNew hạ về WebP tĩnh (animatedImage = false), còn importKbTheme từ chối gói vượt 4 MB.
        val decodableOversizedGif = sampleAnimatedGifBytes() + ByteArray(KbThemeArchive.MAX_IMAGE_BYTES + 1)
        val spec = BuiltInThemes.DARK_SPEC.copy(
            name = "Quá lớn",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = KbThemeArchive.BACKGROUND_GIF, animatedImage = true),
        )
        val downgraded = repo.saveNew(spec, decodableOversizedGif)
        val downgradedSpec = assertNotNull(repo.loadSpec(downgraded.id))
        assertFalse(downgradedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_WEBP, downgradedSpec.background.imageFile)

        // Dữ liệu GIF hỏng > 4 MB không giải mã được khung đầu: phải ném IOException và dọn thư mục tạm.
        val corruptOversizedGif = "GIF89a".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(2, 0, 2, 0) +
            ByteArray(KbThemeArchive.MAX_IMAGE_BYTES + 1)
        assertFailsWith<IOException> {
            repo.saveNew(spec, corruptOversizedGif)
        }
        assertEquals(1, File(tmp.root, "themes").listFiles().orEmpty().size)

        val oversizedZip = ByteArrayOutputStream().also { KbThemeArchive.write(spec, decodableOversizedGif, it) }
        assertIs<ThemeRepository.ImportThemeResult.Error>(
            repo.importKbTheme(ByteArrayInputStream(oversizedZip.toByteArray())),
        )
    }

    private fun sampleAnimatedGifBytes(): ByteArray =
        "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(
            0x02, 0x00, 0x02, 0x00, 0x80.toByte(), 0x00, 0x00,
            0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x21, 0xF9.toByte(), 0x04, 0x00, 0x05, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, 0x00,
            0x02, 0x02, 0x84.toByte(), 0x51, 0x00,
            0x3B,
        )

    private fun sampleAnimatedWebpBytes(): ByteArray =
        "RIFF".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x16, 0x00, 0x00, 0x00) +
            "WEBPVP8X".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x0A, 0x00, 0x00, 0x00, 0x12, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00)

    private fun samplePngBytes(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF336699.toInt())
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
