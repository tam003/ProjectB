package vn.projectb.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaImporterTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: KeyboardDatabase
    private lateinit var repository: MediaRepository
    private lateinit var importer: MediaImporter
    private lateinit var sources: File

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val dir = File(context.cacheDir, "media-import-test").apply { deleteRecursively() }
        repository = MediaRepository(db.media(), dir) { 42L }
        // Dispatchers.Unconfined: chạy ngay trên luồng test, Room in-memory ở trên cũng chạy đồng bộ.
        importer = MediaImporter(context.contentResolver, repository, clock = { 42L }, io = Dispatchers.Unconfined)
        sources = File(context.cacheDir, "import-sources").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun close() = db.close()

    private fun png(name: String, width: Int, height: Int): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val file = File(sources, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    private fun raw(name: String, bytes: ByteArray): Uri = Uri.fromFile(File(sources, name).apply { writeBytes(bytes) })

    private fun gifBytes(extra: Int = 0): ByteArray =
        "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(10, 0, 20, 0) + ByteArray(40 + extra) { 7 }

    private fun animatedWebpBytes(width: Int = 32, height: Int = 48): ByteArray {
        val w = width - 1
        val h = height - 1
        val vp8x = byteArrayOf(
            0x02, 0, 0, 0, // ANIMATION_FLAG + reserved
            (w and 0xFF).toByte(), ((w shr 8) and 0xFF).toByte(), ((w shr 16) and 0xFF).toByte(),
            (h and 0xFF).toByte(), ((h shr 8) and 0xFF).toByte(), ((h shr 16) and 0xFF).toByte(),
        )
        val body = "WEBP".toByteArray(Charsets.US_ASCII) +
            "VP8X".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(vp8x.size.toByte(), 0, 0, 0) +
            vp8x +
            ByteArray(16) { 3 }
        val size = body.size
        return "RIFF".toByteArray(Charsets.US_ASCII) +
            byteArrayOf((size and 0xFF).toByte(), ((size shr 8) and 0xFF).toByte(), ((size shr 16) and 0xFF).toByte(), ((size shr 24) and 0xFF).toByte()) +
            body
    }

    @Test
    fun largeStaticImageBecomesWebpWithLongestSide512() = runTest {
        val result = importer.import(listOf(png("big.png", 1024, 768)))
        assertEquals(MediaImporter.Result(added = 1), result)
        val item = repository.items.first().single()
        assertEquals(MediaKind.STICKER, item.kind)
        assertEquals("image/webp", item.mime)
        assertEquals(512 to 384, item.width to item.height)
        val file = repository.fileOf(item)
        assertEquals("${item.sha256}.webp", file.name)
        val head = file.readBytes().copyOf(12)
        assertEquals("RIFF", String(head, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(head, 8, 4, Charsets.US_ASCII))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals(512, bounds.outWidth)
    }

    @Test
    fun smallStaticImageKeepsItsSize() = runTest {
        importer.import(listOf(png("small.png", 200, 100)))
        val item = repository.items.first().single()
        assertEquals(200 to 100, item.width to item.height)
    }

    @Test
    fun gifIsStoredByteForByte() = runTest {
        val bytes = gifBytes()
        importer.import(listOf(raw("a.gif", bytes)))
        val item = repository.items.first().single()
        assertEquals(MediaKind.GIF, item.kind)
        assertEquals("image/gif", item.mime)
        assertEquals(10 to 20, item.width to item.height)
        assertEquals(bytes.size.toLong(), item.sizeBytes)
        assertContentEquals(bytes, repository.fileOf(item).readBytes())
    }

    @Test
    fun gifOver8MbIsSkipped() = runTest {
        val result = importer.import(listOf(raw("huge.gif", gifBytes(extra = MediaImporter.MAX_ANIMATED_BYTES.toInt()))))
        assertEquals(MediaImporter.Result(tooLarge = 1), result)
        assertEquals(0, repository.count.first())
    }

    @Test
    fun importingTheSameImageTwiceCountsAsAlreadyThere() = runTest {
        val uri = raw("a.gif", gifBytes())
        importer.import(listOf(uri))
        assertEquals(MediaImporter.Result(duplicates = 1), importer.import(listOf(uri)))
        assertEquals(1, repository.count.first())
    }

    @Test
    fun unreadableInputIsSkippedAndNoTempFileStays() = runTest {
        val result = importer.import(
            listOf(raw("junk.png", "không phải ảnh".toByteArray()), Uri.fromFile(File(sources, "missing.gif")), raw("ok.gif", gifBytes())),
        )
        assertEquals(MediaImporter.Result(added = 1, unreadable = 2), result)
        val names = repository.dir.listFiles().orEmpty().map { it.name }
        assertTrue(names.all { it.endsWith(".gif") || it.endsWith(".webp") }, names.toString())
    }

    @Test
    fun extremeAspectRatioClampsScaledDimensionToAtLeastOne() = runTest {
        val result = importer.import(listOf(png("banner.png", 1025, 1)))
        assertEquals(MediaImporter.Result(added = 1), result)
        val item = repository.items.first().single()
        assertEquals(512 to 1, item.width to item.height)
    }

    @Test
    fun exifOrientationRotatesAndFlipsStaticImage() = runTest {
        val bitmap = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val file = File(sources, "rotated.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_TRANSPOSE.toString())
            saveAttributes()
        }

        val result = importer.import(listOf(Uri.fromFile(file)))
        assertEquals(MediaImporter.Result(added = 1), result)
        val item = repository.items.first().single()
        assertEquals(10 to 20, item.width to item.height)
    }

    @Test
    fun illegalArgumentFromResolverCountsAsUnreadable() = runTest {
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, p: Array<out String>?, s: String?, sa: Array<out String>?, so: String?): Cursor? = null
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = throw IllegalArgumentException("bad uri")
        }
        ShadowContentResolver.registerProviderInternal("bad.illegal", provider)
        val result = importer.import(listOf(Uri.parse("content://bad.illegal/item")))
        assertEquals(MediaImporter.Result(unreadable = 1), result)
        assertEquals(0, repository.count.first())
    }

    @Test
    fun animatedWebpIsStoredByteForByte() = runTest {
        val bytes = animatedWebpBytes(width = 32, height = 48)
        val result = importer.import(listOf(raw("anim.webp", bytes)))
        assertEquals(MediaImporter.Result(added = 1), result)
        val item = repository.items.first().single()
        assertEquals(MediaKind.GIF, item.kind)
        assertEquals("image/webp", item.mime)
        assertEquals(32 to 48, item.width to item.height)
        val file = repository.fileOf(item)
        assertEquals("${item.sha256}.webp", file.name)
        assertContentEquals(bytes, file.readBytes())
    }

    @Test
    fun concurrentDuplicateDoesNotDeleteWinnerFile() = runTest {
        val bytes = gifBytes()
        val realDao = db.media()
        // Giả lập luồng khác vừa kịp ghi dòng vào DB ngay sau khi findBySha trả null.
        val racingDao = object : MediaDao by realDao {
            override suspend fun findBySha(sha256: String): MediaItem? = null
            override suspend fun insert(item: MediaItem): Long {
                realDao.insert(item)
                return -1L
            }
        }
        val racingRepo = MediaRepository(racingDao, repository.dir) { 42L }
        val racingImporter = MediaImporter(context.contentResolver, racingRepo, clock = { 42L }, io = Dispatchers.Unconfined)

        val result = racingImporter.import(listOf(raw("race.gif", bytes)))
        assertEquals(MediaImporter.Result(duplicates = 1), result)
        val winner = realDao.observeAll().first().single()
        val winnerFile = racingRepo.fileOf(winner)
        assertTrue(winnerFile.isFile, "File của luồng thắng cuộc không được bị xoá")
        assertContentEquals(bytes, winnerFile.readBytes())
    }

    @Test
    fun midStreamReadIoExceptionCountsAsUnreadableAndContinuesBatch() = runTest {
        val failingUri = Uri.parse("content://failing.stream/item")
        val failingStream = object : InputStream() {
            private var calls = 0
            override fun read(): Int = throw IOException("lỗi đọc giữa chừng")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (calls++ == 0) {
                    b[off] = 'G'.code.toByte()
                    return 1
                }
                throw IOException("lỗi đọc giữa chừng")
            }
        }
        shadowOf(context.contentResolver).registerInputStream(failingUri, failingStream)

        val result = importer.import(listOf(failingUri, raw("ok.gif", gifBytes())))
        assertEquals(MediaImporter.Result(added = 1, unreadable = 1), result)
        assertEquals(1, repository.count.first())
        val names = repository.dir.listFiles().orEmpty().map { it.name }
        assertTrue(names.all { it.endsWith(".gif") || it.endsWith(".webp") }, names.toString())
    }

    @Test
    fun importFileAndZipArchiveImportValidImagesDedupAndRejectZipSlip() = runTest {
        // importFile lưu tên gợi ý và chống trùng theo sha256.
        val singleGif = File(sources, "one.gif").apply { writeBytes(gifBytes(3)) }
        val first = importer.importFile(singleGif, suggestedName = "Yabo 66 😺")
        assertTrue(first is MediaImporter.SingleImportResult.Added)
        val firstId = (first as MediaImporter.SingleImportResult.Added).id
        assertEquals("Yabo 66 😺", repository.findById(firstId)?.name)

        val dup = importer.importFile(singleGif, suggestedName = "Tên khác")
        assertTrue(dup is MediaImporter.SingleImportResult.Duplicate)
        assertEquals(firstId, (dup as MediaImporter.SingleImportResult.Duplicate).existingId)

        // Tạo gói ZIP gồm: 1 PNG hợp lệ, 1 GIF trùng, 1 mục traversal ../evil.png, 1 __MACOSX và 1 title.txt.
        val pngFile = File(sources, "cat.png").also { f ->
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val zipFile = File(sources, "Bo_Yabo_Test.wastickers")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            fun add(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            add("cat_smile.png", pngFile.readBytes())
            add("nested/dup.gif", singleGif.readBytes())
            add("../evil.png", pngFile.readBytes())
            add("__MACOSX/._cat_smile.png", byteArrayOf(1, 2, 3))
            add("title.txt", "Yabo".toByteArray())
        }

        val zipResult = importer.importZipArchive(Uri.fromFile(zipFile))
        assertEquals("Bo Yabo Test", zipResult.packName)
        assertEquals(1, zipResult.added)
        assertEquals(1, zipResult.duplicates)
        assertEquals(1, zipResult.skipped) // ../evil.png bị chặn và tính vào skipped
        assertEquals(2, zipResult.itemIds.size)
        assertEquals(false, zipResult.truncated)
        assertTrue(repository.listAll().any { it.name == "cat smile" })
    }
}
