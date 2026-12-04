package vn.projectb.keyboard.media

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputContentInfo
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    instrumentedPackages = ["androidx.core.content"],
    shadows = [MediaSenderTest.ShadowFileProvider::class],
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

    /**
     * androidx.core.content.FileProvider 1.15.0 kiểm tra tiền tố bằng dấu '/' cứng trong belongsToRoot
     * và cache đường dẫn theo authority trong sCache, nên chạy Robolectric trên Windows luôn trượt
     * hoặc lệch temp dir giữa các test. Shadow này vẫn đọc provider + media_paths.xml thật từ manifest.
     */
    @Implements(FileProvider::class)
    class ShadowFileProvider {
        companion object {
            @JvmStatic
            @Implementation
            fun getUriForFile(context: Context, authority: String, file: File): Uri {
                val info = context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)
                    ?: throw IllegalArgumentException("Couldn't find meta-data for provider with authority $authority")
                val parser = info.loadXmlMetaData(context.packageManager, "android.support.FILE_PROVIDER_PATHS")
                    ?: throw IllegalArgumentException("Missing android.support.FILE_PROVIDER_PATHS meta-data")

                val roots = mutableListOf<Pair<String, File>>()
                parser.use { xml ->
                    while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                        if (xml.eventType != XmlResourceParser.START_TAG) continue
                        val name = xml.getAttributeValue(null, "name") ?: continue
                        val path = xml.getAttributeValue(null, "path") ?: ""
                        val base = when (xml.name) {
                            "files-path" -> context.filesDir
                            "cache-path" -> context.cacheDir
                            else -> null
                        } ?: continue
                        roots += name to File(base, path).canonicalFile
                    }
                }

                val target = file.canonicalFile
                val targetPath = target.toPath()
                val match = roots
                    .filter { targetPath.startsWith(it.second.toPath()) }
                    .maxByOrNull { it.second.path.length }
                    ?: throw IllegalArgumentException("Failed to find configured root that contains $target")

                val relative = match.second.toPath().relativize(targetPath).toString().replace(File.separatorChar, '/')
                val encodedPath = "${Uri.encode(match.first)}/${Uri.encode(relative, "/")}"
                return Uri.Builder().scheme("content").authority(authority).encodedPath(encodedPath).build()
            }
        }
    }
}
