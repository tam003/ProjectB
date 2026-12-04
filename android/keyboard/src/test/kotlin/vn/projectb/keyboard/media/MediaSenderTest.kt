package vn.projectb.keyboard.media

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputContentInfo
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.network.FileVerifier
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteGifItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    instrumentedPackages = ["androidx.core.content"],
    shadows = [ShadowFileProvider::class],
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaSenderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var sender: MediaSender
    private lateinit var mediaDir: File

    @Before
    fun setUp() {
        sender = MediaSender(context, io = Dispatchers.Unconfined)
        mediaDir = File(context.filesDir, "media").apply { deleteRecursively(); mkdirs() }
        File(context.cacheDir, "send").deleteRecursively()
    }

    private fun item(kind: MediaKind, mime: String, name: String) = MediaItem(
        id = 1, kind = kind, source = MediaSource.LOCAL_IMPORT, localPath = name, mime = mime,
        width = 10, height = 10, sizeBytes = 10, sha256 = name.substringBefore('.'), addedAt = 0,
    )

    private fun gifFile(): File = File(mediaDir, "abc.gif").apply { writeBytes("GIF89a".toByteArray() + ByteArray(20)) }

    @Suppress("DEPRECATION")
    private fun webpFile(): File = File(mediaDir, "def.webp").apply {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        bitmap.recycle()
    }

    @Test
    fun gifForGifFieldCommitsThroughOurProvider() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif"))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals("image/gif", prepared.mime)
        assertEquals("${context.packageName}.media", prepared.uri.authority)
    }

    @Test
    fun staticStickerForPngOnlyFieldIsConvertedOnceAndReused() = runTest {
        val sticker = item(MediaKind.STICKER, "image/webp", "def.webp")
        val file = webpFile()
        val first = sender.prepare(sticker, file, listOf("image/png"))
        assertIs<MediaSender.Prepared.Commit>(first)
        assertEquals("image/png", first.mime)
        val png = File(File(context.cacheDir, "send"), "def.png")
        assertTrue(png.isFile)
        assertEquals(0x89.toByte(), png.readBytes()[0])
        val stamp = png.lastModified()
        val second = sender.prepare(sticker, file, listOf("image/png"))
        assertEquals(first, second)
        assertEquals(stamp, png.lastModified())
    }

    @Test
    fun textOnlyFieldMeansShare() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), emptyList())
        assertIs<MediaSender.Prepared.Share>(prepared)
        assertEquals("image/gif", prepared.mime)
    }

    @Test
    fun missingFileIsReported() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "gone.gif"), File(mediaDir, "gone.gif"), listOf("image/gif"))
        assertEquals(MediaSender.Prepared.Missing, prepared)
    }

    @Test
    fun outsideProviderPathsIsReportedAsMissing() = runTest {
        val outside = File(context.filesDir, "outside.gif").apply { writeBytes("GIF89a".toByteArray()) }
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "outside.gif"), outside, listOf("image/gif"))
        assertEquals(MediaSender.Prepared.Missing, prepared)
    }

    @Test
    fun undecodableStickerForPngOnlyFieldReturnsMissing() = runTest {
        val corrupt = File(mediaDir, "bad.webp").apply { writeText("not-an-image") }
        val prepared = sender.prepare(item(MediaKind.STICKER, "image/webp", "bad.webp"), corrupt, listOf("image/png"))
        assertEquals(MediaSender.Prepared.Missing, prepared)
    }

    private class RecordingConnection(view: View, private val accept: Boolean) : BaseInputConnection(view, true) {
        var mime: String? = null
        var flags = 0

        override fun commitContent(inputContentInfo: InputContentInfo, flags: Int, opts: Bundle?): Boolean {
            mime = inputContentInfo.description.getMimeType(0)
            this.flags = flags
            return accept
        }
    }

    private fun gifField() = EditorInfo().also { EditorInfoCompat.setContentMimeTypes(it, arrayOf("image/gif", "image/png")) }

    @Test
    fun commitGrantsReadPermission() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif"))
        val connection = RecordingConnection(View(context), accept = true)
        assertTrue(sender.commit(prepared as MediaSender.Prepared.Commit, connection, gifField()))
        assertEquals("image/gif", connection.mime)
        assertTrue(connection.flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun commitReportsRefusalAndMissingConnection() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif")) as MediaSender.Prepared.Commit
        assertFalse(sender.commit(prepared, RecordingConnection(View(context), accept = false), gifField()))
        assertFalse(sender.commit(prepared, null, gifField()))
    }

    @Test
    fun shareOpensTheAppBeingTypedIn() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        sender.share(share, "com.zing.zalo", context)
        val intent = shadowOf(context as Application).nextStartedActivity
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("com.zing.zalo", intent.`package`)
        assertEquals("image/gif", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(share.uri, intent.clipData?.getItemAt(0)?.uri)
    }

    @Test
    fun shareWithoutKnownAppOrOwnPackageOpensChooser() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        sender.share(share, null, context)
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(context as Application).nextStartedActivity.action)

        sender.share(share, "", context)
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(context as Application).nextStartedActivity.action)

        sender.share(share, context.packageName, context)
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(context as Application).nextStartedActivity.action)
    }

    @Test
    fun shareFallsBackToChooserWhenDirectLaunchThrowsSecurityException() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        val launcher = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) {
                if (intent.`package` != null) throw SecurityException("blocked")
                super.startActivity(intent)
            }
        }
        sender.share(share, "com.example.restricted", launcher)
        val launched = shadowOf(context as Application).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, launched.action)
        assertTrue(launched.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun shareFallsBackToChooserWhenDirectLaunchThrowsActivityNotFound() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        val launcher = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) {
                if (intent.`package` != null) throw ActivityNotFoundException("missing")
                super.startActivity(intent)
            }
        }
        sender.share(share, "com.example.missing", launcher)
        val launched = shadowOf(context as Application).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, launched.action)
        assertTrue(launched.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun cleaningRemovesOnlyFilesOlderThanADay() {
        val dir = File(context.cacheDir, "send").apply { mkdirs() }
        val old = File(dir, "old.png").apply { writeText("x"); setLastModified(1_000L) }
        val fresh = File(dir, "fresh.png").apply { writeText("x"); setLastModified(MediaSender.DAY_MS + 500L) }
        sender.cleanSendCache(now = MediaSender.DAY_MS + 1_000L + 1)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }

    @Test
    fun whatsappStickerPadsNonSquareWebpToTransparent512SquareAndReusesCache() = runTest {
        val wide = File(mediaDir, "wide.webp").apply {
            val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
            bmp.recycle()
        }
        val sticker = item(MediaKind.STICKER, "image/webp", "wide.webp")

        val prepared = sender.prepare(sticker, wide, listOf(MediaSendPlan.WA_STICKER, "image/webp"))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals(MediaSendPlan.WA_STICKER, prepared.mime)

        val paddedFile = File(File(context.cacheDir, "send"), "wide_wa512.webp")
        assertTrue(paddedFile.isFile)
        val decoded = BitmapFactory.decodeFile(paddedFile.path)
        try {
            assertEquals(512, decoded.width)
            assertEquals(512, decoded.height)
            assertTrue(decoded.hasAlpha())
            // Vùng đệm trên và dưới của ảnh 200x100 (co thành 512x256 giữa khung 512x512) phải trong suốt hoàn toàn.
            assertEquals(0, Color.alpha(decoded.getPixel(256, 16)))
            assertEquals(0, Color.alpha(decoded.getPixel(256, 496)))
            // Giữa khung phải giữ nội dung màu đỏ đục.
            assertEquals(255, Color.alpha(decoded.getPixel(256, 256)))
            assertTrue(Color.red(decoded.getPixel(256, 256)) > 200)
        } finally {
            decoded.recycle()
        }

        val stamp = paddedFile.lastModified()
        val second = sender.prepare(sticker, wide, listOf(MediaSendPlan.WA_STICKER))
        assertEquals(prepared, second)
        assertEquals(stamp, paddedFile.lastModified())
    }

    @Test
    fun whatsappStickerAlready512ReusesOriginalFileDirectly() = runTest {
        val exact = File(mediaDir, "exact512.webp").apply {
            val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
            bmp.recycle()
        }
        val sticker = item(MediaKind.STICKER, "image/webp", "exact512.webp")

        val prepared = sender.prepare(sticker, exact, listOf(MediaSendPlan.WA_STICKER))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals(MediaSendPlan.WA_STICKER, prepared.mime)
        assertFalse(File(File(context.cacheDir, "send"), "exact512_wa512.webp").exists())
    }

    @Test
    fun prepareOnlineDownloadsVerifiesSha256AndCachesInSendDir() = runTest {
        val payload = webpFile().readBytes()
        val sha = FileVerifier.sha256Hex(payload)
        var calls = 0
        val engine = MockEngine {
            calls++
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/webp"),
            )
        }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Unconfined)
        try {
            val onlineItem = MediaItem(
                id = 42,
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/webp",
                width = 8,
                height = 8,
                sizeBytes = payload.size.toLong(),
                sha256 = sha,
                addedAt = 1L,
                remoteId = "srv-42",
                previewUrl = "/media/42_preview.webp",
                fullUrl = "/media/42.webp",
            )

            val first = sender.prepareOnline(onlineItem, "https://keyboard.tam003.cloud", client, listOf("image/webp"))
            assertIs<MediaSender.Prepared.Commit>(first)
            assertEquals("image/webp", first.mime)
            assertEquals(1, calls)
            val cached = File(File(context.cacheDir, "send"), "online_$sha.webp")
            assertTrue(cached.isFile)
            assertEquals(sha, FileVerifier.sha256Hex(cached))

            val second = sender.prepareOnline(onlineItem, "https://keyboard.tam003.cloud", client, listOf("image/webp"))
            assertEquals(first, second)
            assertEquals(1, calls)

            // Sai sha256 phải trả Missing và không lưu tệp hỏng.
            val badSha = "0".repeat(64)
            val tampered = onlineItem.copy(id = 43, sha256 = badSha)
            val failed = sender.prepareOnline(tampered, "https://keyboard.tam003.cloud", client, listOf("image/webp"))
            assertEquals(MediaSender.Prepared.Missing, failed)
            assertFalse(File(File(context.cacheDir, "send"), "online_$badSha.webp").exists())
        } finally {
            client.close()
        }
    }

    @Test
    fun prepareRemoteGifDownloadsAndCommitsOrShares() = runTest {
        val gifBytes = "GIF89a".toByteArray() + ByteArray(24)
        val engine = MockEngine {
            respond(
                content = gifBytes,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/gif"),
            )
        }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Unconfined)
        try {
            val gif = RemoteGifItem(
                remoteId = "g-1",
                title = "Mèo cười",
                previewUrl = "https://cdn.example.com/preview.gif",
                fullUrl = "https://cdn.example.com/full.gif",
                mime = "image/gif",
                width = 200,
                height = 200,
                sizeBytes = gifBytes.size.toLong(),
            )
            val commit = sender.prepareRemoteGif(gif, "https://keyboard.tam003.cloud", client, listOf("image/gif"))
            assertIs<MediaSender.Prepared.Commit>(commit)
            assertEquals("image/gif", commit.mime)

            val share = sender.prepareRemoteGif(gif, "https://keyboard.tam003.cloud", client, emptyList())
            assertIs<MediaSender.Prepared.Share>(share)
            assertEquals("image/gif", share.mime)
        } finally {
            client.close()
        }
    }

    @Test
    fun pngConversionHandlesNullSha256WithShortIdAndDotKeys() = runTest {
        val file = webpFile()
        val shortIdItem = MediaItem(
            id = 1L,
            kind = MediaKind.STICKER,
            source = MediaSource.LOCAL_IMPORT,
            localPath = file.name,
            mime = "image/webp",
            width = 8,
            height = 8,
            sizeBytes = file.length(),
            sha256 = null,
            addedAt = 0L,
        )

        val prepared = sender.prepare(shortIdItem, file, listOf("image/png"))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals("image/png", prepared.mime)
        val png = File(File(context.cacheDir, "send"), "1.png")
        assertTrue(png.isFile)
        assertEquals(0x89.toByte(), png.readBytes()[0])

        // Khoá chứa dấu chấm ("..") không được phép lọt vào tên tệp cache.
        val dotKeyItem = shortIdItem.copy(id = 2L, sha256 = "..")
        val dotPrepared = sender.prepare(dotKeyItem, file, listOf("image/png"))
        assertIs<MediaSender.Prepared.Commit>(dotPrepared)
        val sendDir = File(context.cacheDir, "send")
        assertFalse(File(sendDir, "..png").exists())
        assertTrue(sendDir.listFiles()?.any { it.name.endsWith(".png") && it.name != "1.png" } == true)
    }

    @Test
    fun whatsappStickerDownsamplesLarge1200x600ImageTo512Square() = runTest {
        val large = File(mediaDir, "large1200.webp").apply {
            val bmp = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
            outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
            bmp.recycle()
        }
        val sticker = MediaItem(
            id = 1L,
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = large.name,
            mime = "image/webp",
            width = 1200,
            height = 600,
            sizeBytes = large.length(),
            sha256 = null,
            addedAt = 0L,
        )

        val prepared = sender.prepare(sticker, large, listOf(MediaSendPlan.WA_STICKER))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals(MediaSendPlan.WA_STICKER, prepared.mime)

        val outFile = File(File(context.cacheDir, "send"), "1_wa512.webp")
        assertTrue(outFile.isFile)
        val decoded = BitmapFactory.decodeFile(outFile.path)
        try {
            assertEquals(512, decoded.width)
            assertEquals(512, decoded.height)
            assertTrue(decoded.hasAlpha())
            // Ảnh 1200x600 co theo tỉ lệ 2:1 thành 512x256 ở giữa khung 512x512 nên dải trên/dưới phải trong suốt.
            assertEquals(0, Color.alpha(decoded.getPixel(256, 16)))
            assertEquals(0, Color.alpha(decoded.getPixel(256, 496)))
            assertEquals(255, Color.alpha(decoded.getPixel(256, 256)))
            assertTrue(Color.blue(decoded.getPixel(256, 256)) > 200)
        } finally {
            decoded.recycle()
        }
    }

    @Test
    fun concurrentPrepareOnlineDeduplicatesDownloadForSameItem() = runBlocking {
        val payload = webpFile().readBytes()
        val sha = FileVerifier.sha256Hex(payload)
        val calls = AtomicInteger(0)
        val engine = MockEngine {
            calls.incrementAndGet()
            delay(50)
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/webp"),
            )
        }
        val concurrentSender = MediaSender(context, io = Dispatchers.Default)
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Default)
        try {
            val onlineItem = MediaItem(
                id = 55,
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/webp",
                width = 8,
                height = 8,
                sizeBytes = payload.size.toLong(),
                sha256 = sha,
                addedAt = 1L,
                remoteId = "srv-55",
                previewUrl = "/media/55_p.webp",
                fullUrl = "/media/55.webp",
            )
            val (first, second) = coroutineScope {
                val a = async { concurrentSender.prepareOnline(onlineItem, "https://keyboard.tam003.cloud", client, listOf("image/webp")) }
                val b = async { concurrentSender.prepareOnline(onlineItem, "https://keyboard.tam003.cloud", client, listOf("image/webp")) }
                a.await() to b.await()
            }
            assertIs<MediaSender.Prepared.Commit>(first)
            assertIs<MediaSender.Prepared.Commit>(second)
            assertEquals(1, calls.get())
        } finally {
            client.close()
        }
    }
}
