package vn.projectb.keyboard.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaThumbnailsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var dir: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "thumbs").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun png(width: Int, height: Int, name: String = "p.png"): File = File(dir, name).apply {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test
    fun missingBrokenOrInvalidSizeGivesNull() {
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "none.gif"), 96))
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "junk.gif").apply { writeText("x") }, 96))
        val valid = png(50, 50)
        assertNull(MediaThumbnails.decode(context.resources, valid, 0))
        assertNull(MediaThumbnails.decode(context.resources, valid, -10))
    }

    @Test
    fun decodesNoLargerThanTheCell() {
        val drawable = assertNotNull(MediaThumbnails.decode(context.resources, png(400, 200), 96))
        assertTrue(drawable.intrinsicWidth <= 96, "rộng ${drawable.intrinsicWidth}")
        assertTrue(drawable.intrinsicHeight <= 96, "cao ${drawable.intrinsicHeight}")
    }

    @Test
    @Config(sdk = [27])
    fun decodesAndScalesDownOnApi27FirstFrameFallback() {
        // 300x150 với ô 96px: inSampleSize=2 cho 150x75, vẫn vượt 96 nên phải thu nhỏ tiếp về 96x48.
        val drawable = assertNotNull(MediaThumbnails.decode(context.resources, png(300, 150, "p27.png"), 96))
        val bitmapDrawable = assertIs<BitmapDrawable>(drawable)
        assertEquals(96, bitmapDrawable.bitmap.width)
        assertEquals(48, bitmapDrawable.bitmap.height)
    }

    @Test
    @Config(sdk = [27])
    fun missingOrBrokenFileGivesNullOnApi27() {
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "none.gif"), 96))
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "junk.gif").apply { writeText("x") }, 96))
    }

    @Test
    fun cacheReturnsTheSameDrawableWithoutDecodingAgain() {
        val cache = ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)
        val file = png(50, 50)
        var first: Drawable? = null
        cache.load(7L, file, 96) { first = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(first)
        file.delete()
        var second: Drawable? = null
        cache.load(7L, file, 96) { second = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(first, second)
        assertEquals(true, second != null)
    }

    @Test
    fun cacheDoesNotRetainNullAndClearEvictsEntries() {
        val cache = ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)
        val file = File(dir, "later.png")
        var first: Drawable? = null
        cache.load(9L, file, 96) { first = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(first)

        // Sau khi file xuất hiện trở lại, lần load kế tiếp phải giải mã được.
        png(40, 40, "later.png")
        var second: Drawable? = null
        cache.load(9L, file, 96) { second = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(second)

        cache.clear()
        file.delete()
        var afterClear: Drawable? = second
        cache.load(9L, file, 96) { afterClear = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(afterClear)
    }

    @Test
    fun clearPreventsInFlightDecodeFromRepopulatingCache() {
        val pendingIo = mutableListOf<Runnable>()
        val deferredIo = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                pendingIo += block
            }
        }
        val cache = ThumbnailCache(context.resources, scope, io = deferredIo)
        val file = png(50, 50, "inflight.png")
        var loaded: Drawable? = null
        cache.load(11L, file, 96) { loaded = it }
        assertEquals(1, pendingIo.size)

        // clear() xảy ra khi tác vụ giải mã vẫn đang chờ trên IO.
        cache.clear()
        pendingIo.removeAt(0).run()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull(loaded)
        file.delete()
        var reloaded: Drawable? = loaded
        cache.load(11L, file, 96) { reloaded = it }
        assertEquals(1, pendingIo.size)
        pendingIo.removeAt(0).run()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(reloaded)
    }
}
