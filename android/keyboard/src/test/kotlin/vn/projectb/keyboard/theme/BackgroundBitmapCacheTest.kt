package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackgroundBitmapCacheTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun decodesBlursCachesAndClearsSafely() {
        val file = createPngFile("bg.png", 400, 200, 0xFF335577.toInt())

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        var loaded: Bitmap? = null
        cache.request(file, updatedAt = 1L, width = 200, height = 100, blurRadius = 8) { loaded = it }
        assertNotNull(loaded)
        assertTrue(loaded!!.width > 0 && loaded!!.height > 0)

        val key = BackgroundBitmapCache.CacheKey(file.path, 1L, 200, 100, 8)
        assertEquals(loaded, cache.get(key))

        cache.clear()
        assertNull(cache.get(key))
        scope.cancel()
    }

    @Test
    fun missingOrCorruptImageReturnsNullWithoutCrashAndRecoversAfterClear() {
        val bad = File(tmp.root, "bad.webp").apply { writeText("not an image") }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        var calls = 0
        var loaded: Bitmap? = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        cache.request(bad, updatedAt = 1L, width = 100, height = 50, blurRadius = 0) {
            calls++
            loaded = it
        }
        assertEquals(1, calls)
        assertNull(loaded)

        // Lần hai trúng cache lỗi (failed): trả null ngay không giải mã lại.
        cache.request(bad, updatedAt = 1L, width = 100, height = 50, blurRadius = 0) {
            calls++
            loaded = it
        }
        assertEquals(2, calls)
        assertNull(loaded)

        // Sau clear(), nếu tệp hợp lệ xuất hiện thì phải nạp lại thành công.
        createPngFile(bad.name, 200, 100, Color.GREEN)
        cache.clear()
        cache.request(bad, updatedAt = 1L, width = 100, height = 50, blurRadius = 0) {
            calls++
            loaded = it
        }
        assertEquals(3, calls)
        assertNotNull(loaded)
        scope.cancel()
    }

    @Test
    fun invalidDimensionsReturnNullWithoutInvokingCallback() {
        val file = createPngFile("valid.png", 100, 100, Color.RED)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        var called = false

        assertNull(cache.request(file, updatedAt = 1L, width = 0, height = 100, blurRadius = 0) { called = true })
        assertNull(cache.request(file, updatedAt = 1L, width = 100, height = -5, blurRadius = 0) { called = true })
        assertFalse(called)
        scope.cancel()
    }

    @Test
    fun decodesAndBlursOffCallingThread() = runBlocking {
        val file = createPngFile("bg_async.png", 400, 200, 0xFF224466.toInt())
        val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "bg-cache-worker") }
        val ioDispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
        try {
            val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = ioDispatcher, main = Dispatchers.Unconfined)
            var loaded: Bitmap? = null
            var callbackThreadName: String? = null
            val job = cache.request(file, updatedAt = 1L, width = 200, height = 100, blurRadius = 6) { bmp ->
                callbackThreadName = Thread.currentThread().name
                loaded = bmp
            }
            assertNotNull(job)
            job.join()
            assertNotNull(loaded)
            assertFalse(loaded!!.isRecycled)
            assertTrue(
                callbackThreadName?.startsWith("bg-cache-worker") == true,
                "Phải giải mã trên luồng nền, thực tế=$callbackThreadName",
            )
        } finally {
            scope.cancel()
            ioDispatcher.close()
            executor.shutdownNow()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun clearBeforeIoRunsPreventsPopulationAndCallback() {
        val file = createPngFile("pending_io.png", 200, 100, Color.BLUE)
        val io = StandardTestDispatcher()
        val main = StandardTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + io)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = io, main = main)
        val key = BackgroundBitmapCache.CacheKey(file.path, 1L, 200, 100, 4)

        var callbacks = 0
        cache.request(file, updatedAt = 1L, width = 200, height = 100, blurRadius = 4) { callbacks++ }
        cache.clear()
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        assertNull(cache.get(key))
        assertEquals(0, callbacks)
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun clearBeforeMainDispatchEvictsAndSuppressesStaleCallback() {
        val file = createPngFile("pending_main.png", 200, 100, Color.CYAN)
        val main = StandardTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Unconfined, main = main)
        val key = BackgroundBitmapCache.CacheKey(file.path, 1L, 200, 100, 4)

        var callbacks = 0
        cache.request(file, updatedAt = 1L, width = 200, height = 100, blurRadius = 4) { callbacks++ }
        // clear() xảy ra sau khi io giải mã xong nhưng trước khi luồng chính nhận callback.
        cache.clear()
        main.scheduler.advanceUntilIdle()

        assertNull(cache.get(key))
        assertEquals(0, callbacks)
        scope.cancel()
    }

    @Test
    fun concurrentClearWithBackgroundDecodeNeverLeavesStaleEntry() = runBlocking {
        val file = createPngFile("concurrent.png", 400, 200, Color.MAGENTA)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Default, main = Dispatchers.Unconfined)
        val key = BackgroundBitmapCache.CacheKey(file.path, 9L, 200, 100, 12)

        val job = cache.request(file, updatedAt = 9L, width = 200, height = 100, blurRadius = 12) {}
        cache.clear()
        job?.join()

        assertNull(cache.get(key))
        scope.cancel()
    }

    @Test
    fun lruEvictsOldEntriesAndSmallSourceCropDoesNotRecycleResult() {
        val f1 = createPngFile("s1.png", 40, 40, Color.YELLOW)
        val f2 = createPngFile("s2.png", 400, 200, Color.GRAY)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 1, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)

        var b1: Bitmap? = null
        cache.request(f1, updatedAt = 1L, width = 200, height = 100, blurRadius = 0) { b1 = it }
        assertNotNull(b1)
        assertFalse(b1!!.isRecycled)
        val k1 = BackgroundBitmapCache.CacheKey(f1.path, 1L, 200, 100, 0)
        assertEquals(b1, cache.get(k1))

        var b2: Bitmap? = null
        cache.request(f2, updatedAt = 1L, width = 200, height = 100, blurRadius = 0) { b2 = it }
        assertNotNull(b2)
        assertEquals(200, b2!!.width)
        assertEquals(100, b2!!.height)
        assertNull(cache.get(k1))
        scope.cancel()
    }

    @Test
    fun keyboardBackgroundDrawableDrawsSolidGradientImageAndPreviewWithoutCrash() {
        val file = createPngFile("drawable_bg.png", 200, 100, Color.RED)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val drawable = KeyboardBackgroundDrawable(cache)

        var invalidations = 0
        drawable.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                invalidations++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = Unit
            override fun unscheduleDrawable(who: Drawable, what: Runnable) = Unit
        }
        drawable.setBounds(0, 0, 120, 60)

        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)

        // 1. Màu đơn
        val solidTheme = ResolvedKeyboardTheme.fromSpec(
            BuiltInThemes.ID_LIGHT,
            BuiltInThemes.LIGHT_SPEC.copy(
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF123456"),
            ),
        )
        drawable.setTheme(solidTheme)
        drawable.draw(canvas)
        assertEquals(0xFF123456.toInt(), canvasBitmap.getPixel(10, 10))

        // 2. Gradient: vẽ hai lần với bounds không đổi, không cấp phát lại kết quả khác.
        val gradientTheme = ResolvedKeyboardTheme.fromSpec(
            BuiltInThemes.ID_OCEAN,
            BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, true),
        )
        drawable.setTheme(gradientTheme)
        drawable.draw(canvas)
        val firstLeft = canvasBitmap.getPixel(0, 30)
        val firstRight = canvasBitmap.getPixel(119, 30)
        assertNotEquals(firstLeft, firstRight)
        drawable.draw(canvas)
        assertEquals(firstLeft, canvasBitmap.getPixel(0, 30))

        // 3. Ảnh nền từ file + lớp phủ tối dimAlpha
        val imageSpec = BuiltInThemes.DARK_SPEC.copy(
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF000000",
                imageFile = file.name,
                blurRadius = 0,
                dimAlpha = 50,
            ),
        )
        val imageTheme = ResolvedKeyboardTheme.fromSpec("custom:test", imageSpec, imageFile = file, updatedAt = 1L)
        val beforeInv = invalidations
        drawable.setTheme(imageTheme)
        assertTrue(invalidations > beforeInv)
        drawable.draw(canvas)
        // Ảnh đỏ phủ đen ~50% -> kênh đỏ giảm rõ rệt so với 255 nhưng vẫn > 0.
        val pixel = canvasBitmap.getPixel(60, 30)
        assertTrue(Color.red(pixel) in 100..150, "Kênh đỏ sau phủ tối 50% phải nằm quanh ~128, thực tế=${Color.red(pixel)}")

        // 4. Preview bitmap trực tiếp trong bộ nhớ (không file)
        val previewBmp = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val previewTheme = ResolvedKeyboardTheme.fromSpec(
            "draft",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, color = "#FF000000", dimAlpha = 0),
            ),
            imageFile = null,
            hasPreviewBitmap = true,
        )
        drawable.setTheme(previewTheme)
        drawable.setPreviewBitmap(previewBmp)
        drawable.draw(canvas)
        assertEquals(Color.GREEN, canvasBitmap.getPixel(60, 30))

        // 5. Đổi về SOLID và chỉnh alpha không gây lỗi hay giữ ảnh cũ.
        drawable.setTheme(solidTheme)
        drawable.setAlpha(128)
        drawable.draw(canvas)

        // 6. Drawable không cache vẫn vẽ được SOLID/GRADIENT bình thường.
        val noCacheDrawable = KeyboardBackgroundDrawable()
        noCacheDrawable.setBounds(0, 0, 120, 60)
        noCacheDrawable.setTheme(gradientTheme)
        noCacheDrawable.draw(canvas)

        canvasBitmap.recycle()
        previewBmp.recycle()
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun switchingToPreviewThemeAndClearingPreviewCancelsInFlightLoadAndDropsOldFileBitmap() {
        val file = createPngFile("old_theme.png", 200, 100, Color.RED)
        val io = StandardTestDispatcher()
        val main = StandardTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + io)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = io, main = main)
        val drawable = KeyboardBackgroundDrawable(cache)
        drawable.setBounds(0, 0, 120, 60)

        val fileTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:old",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = file.name,
                    blurRadius = 0,
                    dimAlpha = 0,
                ),
            ),
            imageFile = file,
            updatedAt = 1L,
        )
        val previewTheme = ResolvedKeyboardTheme.fromSpec(
            "draft",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF112233",
                    dimAlpha = 0,
                ),
            ),
            imageFile = null,
            hasPreviewBitmap = true,
        )

        // Bắt đầu nạp ảnh nền bất đồng bộ (chưa chạy io/main), rồi đổi sang theme preview và đặt preview = null.
        drawable.setTheme(fileTheme)
        drawable.setTheme(previewTheme)
        drawable.setPreviewBitmap(null)

        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        drawable.draw(canvas)
        assertEquals(0xFF112233.toInt(), canvasBitmap.getPixel(60, 30))

        // Nếu theme cũ đã nạp xong bitmap vào cache, khi chuyển sang previewTheme (imageFile == null)
        // cũng phải xoá bitmap cũ của file để vẽ màu dự phòng thay vì ảnh của theme cũ.
        drawable.setTheme(fileTheme)
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()
        drawable.draw(canvas)
        assertEquals(Color.RED, canvasBitmap.getPixel(60, 30))

        drawable.setTheme(previewTheme)
        drawable.draw(canvas)
        assertEquals(0xFF112233.toInt(), canvasBitmap.getPixel(60, 30))

        canvasBitmap.recycle()
        scope.cancel()
    }

    @Test
    fun keyboardBackgroundDrawableDecodesAnimatedGifControlsPlaybackAndForwardsCallback() {
        val gifFile = File(tmp.root, "anim.gif").apply { writeBytes(sampleTwoFrameGifBytes()) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val drawable = KeyboardBackgroundDrawable(cache)

        var invalidations = 0
        var scheduled = 0
        var unscheduled = 0
        drawable.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                if (who === drawable) invalidations++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                if (who === drawable) scheduled++
            }

            override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                if (who === drawable) unscheduled++
            }
        }
        drawable.setBounds(0, 0, 120, 60)

        val animTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:gif",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = gifFile.name,
                    blurRadius = 0,
                    dimAlpha = 50,
                    animatedImage = true,
                ),
            ),
            imageFile = gifFile,
            updatedAt = 1L,
        )
        drawable.setTheme(animTheme)

        // Trên API 28+, tệp GIF 2 khung phải được giải mã thành AnimatedImageDrawable thật và giữ ở trạng thái dừng cho tới khi setAnimatedRunning(true).
        val animField = KeyboardBackgroundDrawable::class.java.getDeclaredField("animatedDrawable").apply { isAccessible = true }
        val decodedAnim = animField.get(drawable)
        assertTrue(decodedAnim is AnimatedImageDrawable, "Phải giải mã GIF thành AnimatedImageDrawable, thực tế=$decodedAnim")
        assertFalse((decodedAnim as AnimatedImageDrawable).isRunning)

        drawable.setAnimatedRunning(true)
        assertTrue(decodedAnim.isRunning)

        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        drawable.draw(canvas)
        // Khung đầu màu đỏ (255) qua lớp phủ tối dimAlpha=50% -> kênh đỏ giảm rõ rệt quanh ~128.
        val centerPixel = canvasBitmap.getPixel(60, 30)
        assertTrue(Color.red(centerPixel) in 100..150, "Kênh đỏ sau phủ tối 50% trên nền động phải nằm quanh ~128, thực tế=${Color.red(centerPixel)}")

        drawable.setAnimatedRunning(false)
        assertFalse(decodedAnim.isRunning)

        // Kiểm tra setAnimatedRunning điều khiển Animatable ngay lập tức và chuyển tiếp Drawable.Callback.
        val previewTheme = ResolvedKeyboardTheme.fromSpec(
            "draft:anim",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, color = "#FF000000", dimAlpha = 0),
            ),
            imageFile = null,
            hasPreviewBitmap = true,
        )
        drawable.setTheme(previewTheme)
        val fakeAnim = FakeAnimatableDrawable(Color.CYAN)
        drawable.setPreviewAnimatedDrawable(fakeAnim)
        assertFalse(decodedAnim.isRunning)
        assertFalse(fakeAnim.isRunning)

        drawable.setAnimatedRunning(true)
        assertTrue(fakeAnim.isRunning)
        val beforeInv = invalidations
        val beforeSched = scheduled
        val beforeUnsched = unscheduled
        val dummyTask = Runnable {}
        fakeAnim.triggerInvalidate()
        fakeAnim.triggerSchedule(dummyTask, 100L)
        fakeAnim.triggerUnschedule(dummyTask)
        assertEquals(beforeInv + 1, invalidations)
        assertEquals(beforeSched + 1, scheduled)
        assertEquals(beforeUnsched + 1, unscheduled)

        drawable.draw(canvas)
        assertEquals(Color.CYAN, canvasBitmap.getPixel(60, 30))

        drawable.setAnimatedRunning(false)
        assertFalse(fakeAnim.isRunning)

        // Khi chuyển sang SOLID, Animatable cũ phải dừng ngay lập tức.
        drawable.setAnimatedRunning(true)
        assertTrue(fakeAnim.isRunning)
        val solidTheme = ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_LIGHT, BuiltInThemes.LIGHT_SPEC)
        drawable.setTheme(solidTheme)
        assertFalse(fakeAnim.isRunning)

        canvasBitmap.recycle()
        scope.cancel()
    }

    @Test
    @Config(sdk = [27])
    fun animatedBackgroundFallsBackToFirstFrameOnApi27() {
        val gifFile = File(tmp.root, "anim27.gif").apply { writeBytes(sampleTwoFrameGifBytes()) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val drawable = KeyboardBackgroundDrawable(cache)
        drawable.setBounds(0, 0, 120, 60)

        val animTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:gif27",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = gifFile.name,
                    blurRadius = 0,
                    dimAlpha = 0,
                    animatedImage = true,
                ),
            ),
            imageFile = gifFile,
            updatedAt = 2L,
        )
        drawable.setTheme(animTheme)
        drawable.setAnimatedRunning(true)

        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        drawable.draw(Canvas(canvasBitmap))
        val pixel = canvasBitmap.getPixel(60, 30)
        assertTrue(Color.red(pixel) > 200, "API 27 phải lùi về khung đầu tĩnh màu đỏ, thực tế=${Integer.toHexString(pixel)}")

        drawable.setAnimatedRunning(false)
        shadowOf(Looper.getMainLooper()).idle()
        canvasBitmap.recycle()
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun corruptAnimatedFileFallsBackSafelyAndClearCancelsPendingAnimatedDecode() {
        val corruptGif = File(tmp.root, "corrupt.gif").apply { writeText("not a gif") }
        val validGif = File(tmp.root, "valid_async.gif").apply { writeBytes(sampleTwoFrameGifBytes()) }
        val io = StandardTestDispatcher()
        val main = StandardTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + io)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = io, main = main)
        val drawable = KeyboardBackgroundDrawable(cache)
        drawable.setBounds(0, 0, 120, 60)

        // Tệp GIF hỏng: không sập, vẽ màu nền dự phòng.
        val corruptTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:corrupt",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF334455",
                    imageFile = corruptGif.name,
                    animatedImage = true,
                ),
            ),
            imageFile = corruptGif,
            updatedAt = 1L,
        )
        drawable.setTheme(corruptTheme)
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        drawable.draw(canvas)
        assertEquals(0xFF334455.toInt(), canvasBitmap.getPixel(60, 30))

        // cache.clear() giữa lúc đang giải mã nền động phải huỷ job đang chờ, không gán kết quả cũ.
        val validTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:valid_async",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = validGif.name,
                    animatedImage = true,
                ),
            ),
            imageFile = validGif,
            updatedAt = 2L,
        )
        drawable.setTheme(validTheme)
        cache.clear()
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val animField = KeyboardBackgroundDrawable::class.java.getDeclaredField("animatedDrawable").apply { isAccessible = true }
        assertNull(animField.get(drawable))

        canvasBitmap.recycle()
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cacheClearDuringInFlightLoadRetriesAndLoadsOnSetAnimatedRunningTrue() {
        val gifFile = File(tmp.root, "retry_anim.gif").apply { writeBytes(sampleTwoFrameGifBytes()) }
        val pngFile = createPngFile("retry_static.png", 200, 100, Color.GREEN)
        val io = StandardTestDispatcher()
        val main = StandardTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + io)
        val cache = BackgroundBitmapCache(scope, maxEntries = 2, io = io, main = main)
        val drawable = KeyboardBackgroundDrawable(cache)
        drawable.setBounds(0, 0, 120, 60)

        val animTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:retry_anim",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = gifFile.name,
                    dimAlpha = 0,
                    animatedImage = true,
                ),
            ),
            imageFile = gifFile,
            updatedAt = 1L,
        )
        drawable.setTheme(animTheme)
        // TRIM_MEMORY_UI_HIDDEN gọi cache.clear() khi tác vụ giải mã nền động vẫn đang chờ.
        cache.clear()
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val animField = KeyboardBackgroundDrawable::class.java.getDeclaredField("animatedDrawable").apply { isAccessible = true }
        assertNull(animField.get(drawable))

        // Khi bàn phím mở lại, setAnimatedRunning(true) phải tự nạp lại nền động.
        drawable.setAnimatedRunning(true)
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val decodedAnim = animField.get(drawable)
        assertTrue(decodedAnim is AnimatedImageDrawable, "Phải nạp lại AnimatedImageDrawable sau khi clear(), thực tế=$decodedAnim")
        assertTrue((decodedAnim as AnimatedImageDrawable).isRunning)

        // Kiểm tra tương tự với ảnh tĩnh khi cache.clear() huỷ job giải mã đang bay.
        drawable.setAnimatedRunning(false)
        val staticTheme = ResolvedKeyboardTheme.fromSpec(
            "custom:retry_static",
            BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    color = "#FF000000",
                    imageFile = pngFile.name,
                    blurRadius = 0,
                    dimAlpha = 0,
                    animatedImage = false,
                ),
            ),
            imageFile = pngFile,
            updatedAt = 2L,
        )
        drawable.setTheme(staticTheme)
        cache.clear()
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val bmpField = KeyboardBackgroundDrawable::class.java.getDeclaredField("loadedBitmap").apply { isAccessible = true }
        assertNull(bmpField.get(drawable))

        drawable.setAnimatedRunning(true)
        io.scheduler.advanceUntilIdle()
        main.scheduler.advanceUntilIdle()

        val loadedBmp = bmpField.get(drawable) as? Bitmap
        assertNotNull(loadedBmp, "Phải nạp lại bitmap tĩnh sau khi clear()")
        val canvasBitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        drawable.draw(Canvas(canvasBitmap))
        assertEquals(Color.GREEN, canvasBitmap.getPixel(60, 30))

        canvasBitmap.recycle()
        scope.cancel()
    }

    private fun sampleTwoFrameGifBytes(): ByteArray =
        "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(
            0x02, 0x00, 0x02, 0x00, 0x80.toByte(), 0x00, 0x00,
            0xFF.toByte(), 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(),
            0x21, 0xFF.toByte(), 0x0B,
        ) + "NETSCAPE2.0".toByteArray(Charsets.US_ASCII) + byteArrayOf(
            0x03, 0x01, 0x00, 0x00, 0x00,
            0x21, 0xF9.toByte(), 0x04, 0x00, 0x05, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, 0x00,
            0x02, 0x02, 0x84.toByte(), 0x51, 0x00,
            0x21, 0xF9.toByte(), 0x04, 0x00, 0x05, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, 0x00,
            0x02, 0x02, 0x8C.toByte(), 0x53, 0x00,
            0x3B,
        )

    private class FakeAnimatableDrawable(private val fillColor: Int) : Drawable(), Animatable {
        private var running = false
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun isRunning(): Boolean = running
        override fun getIntrinsicWidth(): Int = 20
        override fun getIntrinsicHeight(): Int = 20
        override fun draw(canvas: Canvas) {
            val paint = android.graphics.Paint().apply { color = fillColor }
            canvas.drawRect(bounds, paint)
        }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Android API")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
        fun triggerInvalidate() = invalidateSelf()
        fun triggerSchedule(what: Runnable, `when`: Long) = scheduleSelf(what, `when`)
        fun triggerUnschedule(what: Runnable) = unscheduleSelf(what)
    }

    private fun createPngFile(name: String, width: Int, height: Int, color: Int): File {
        val file = File(tmp.root, name)
        val src = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        try {
            file.outputStream().use { src.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            src.recycle()
        }
        return file
    }
}
