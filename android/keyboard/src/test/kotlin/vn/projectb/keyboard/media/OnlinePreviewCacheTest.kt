package vn.projectb.keyboard.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.network.KeyboardApiClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnlinePreviewCacheTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        File(context.cacheDir, OnlinePreviewCache.DIR_NAME).deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.cacheDir, OnlinePreviewCache.DIR_NAME).deleteRecursively()
    }

    private fun samplePngBytes(color: Int = Color.MAGENTA): ByteArray {
        val out = ByteArrayOutputStream()
        val bmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    @Test
    fun getOrFetchCachesOnDiskAndReusesWithoutSecondRequest() = runTest {
        var calls = 0
        val payload = ByteArray(128) { it.toByte() }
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
            val cache = OnlinePreviewCache(context, client, io = Dispatchers.Unconfined)
            val first = assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/preview/a.webp"))
            assertTrue(first.isFile)
            assertEquals(1, calls)
            assertEquals(payload.size.toLong(), first.length())

            val second = assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/preview/a.webp"))
            assertEquals(first.path, second.path)
            assertEquals(1, calls)
        } finally {
            client.close()
        }
    }

    @Test
    fun evictsLeastRecentlyUsedFilesWhenExceedingDiskCapAndClearsCleanly() = runTest {
        var now = 10_000L
        val payload = ByteArray(100) { 7 }
        val engine = MockEngine {
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/webp"),
            )
        }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Unconfined)
        try {
            // Giới hạn 220 byte: chỉ giữ được tối đa 2 tệp 100 byte.
            val cache = OnlinePreviewCache(
                context = context,
                client = client,
                io = Dispatchers.Unconfined,
                maxBytes = 220L,
                clock = { now },
            )
            val fileA = assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/p/a.webp"))
            now += 5_000L
            val fileB = assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/p/b.webp"))
            now += 5_000L
            // Chạm lại A để A trở thành mới dùng hơn B.
            assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/p/a.webp"))
            now += 5_000L
            // Tải thêm C vượt ngưỡng -> phải xoá B (cũ nhất theo LRU), giữ lại A và C.
            val fileC = assertNotNull(cache.getOrFetch("https://keyboard.tam003.cloud", "/p/c.webp"))

            assertTrue(fileA.exists(), "Tệp A vừa được truy cập phải được giữ lại")
            assertFalse(fileB.exists(), "Tệp B cũ nhất phải bị đẩy khỏi cache")
            assertTrue(fileC.exists(), "Tệp C vừa tải phải được giữ lại")

            cache.clear()
            assertFalse(fileA.exists())
            assertFalse(fileC.exists())
        } finally {
            client.close()
        }
    }

    @Test
    fun rejectsUnsafeSchemes() = runTest {
        val engine = MockEngine { error("Không được gọi mạng với URL không hợp lệ") }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Unconfined)
        try {
            val cache = OnlinePreviewCache(context, client, io = Dispatchers.Unconfined)
            assertNull(cache.getOrFetch("https://keyboard.tam003.cloud", "file:///etc/passwd"))
            assertNull(cache.getOrFetch("https://keyboard.tam003.cloud", "javascript:alert(1)"))
        } finally {
            client.close()
        }
    }

    @Test
    fun thumbnailCacheLoadRemoteCachesInMemoryAndClearsTogether() = runTest {
        val pngBytes = samplePngBytes()
        var calls = 0
        val engine = MockEngine {
            calls++
            respond(
                content = pngBytes,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/png"),
            )
        }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Unconfined)
        try {
            val diskCache = OnlinePreviewCache(context, client, io = Dispatchers.Unconfined)
            val thumbs = ThumbnailCache(context.resources, this, io = Dispatchers.Unconfined)

            var first: Drawable? = null
            thumbs.loadRemote("k1", "https://keyboard.tam003.cloud", "/p/1.png", diskCache, 64) { first = it }?.join()
            assertNotNull(first)
            assertEquals(1, calls)

            // Xoá cache đĩa nhưng bộ đệm RAM remoteCache vẫn trả cùng Drawable.
            diskCache.clear()
            var second: Drawable? = null
            thumbs.loadRemote("k1", "https://keyboard.tam003.cloud", "/p/1.png", diskCache, 64) { second = it }?.join()
            assertSame(first, second)
            assertEquals(1, calls)

            // Sau clear() cả bộ đệm RAM remoteCache cũng bị xoá -> phải tải lại.
            thumbs.clear()
            var third: Drawable? = null
            thumbs.loadRemote("k1", "https://keyboard.tam003.cloud", "/p/1.png", diskCache, 64) { third = it }?.join()
            assertNotNull(third)
            assertEquals(2, calls)
        } finally {
            client.close()
        }
    }

    @Test
    fun concurrentGetOrFetchSameUrlDownloadsOnceWithStripedLocks() = runBlocking {
        val calls = AtomicInteger(0)
        val payload = ByteArray(128) { it.toByte() }
        val engine = MockEngine {
            calls.incrementAndGet()
            delay(50)
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/webp"),
            )
        }
        val client = KeyboardApiClient(engine = engine, io = Dispatchers.Default)
        try {
            val cache = OnlinePreviewCache(context, client, io = Dispatchers.Default)
            val (first, second) = coroutineScope {
                val a = async { cache.getOrFetch("https://keyboard.tam003.cloud", "/preview/shared.webp") }
                val b = async { cache.getOrFetch("https://keyboard.tam003.cloud", "/preview/shared.webp") }
                a.await() to b.await()
            }
            assertNotNull(first)
            assertNotNull(second)
            assertEquals(first.path, second.path)
            assertEquals(1, calls.get())
        } finally {
            client.close()
        }
    }
}
