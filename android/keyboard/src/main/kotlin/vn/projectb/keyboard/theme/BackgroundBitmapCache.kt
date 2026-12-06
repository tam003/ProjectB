package vn.projectb.keyboard.theme

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Giải mã và làm mờ ảnh nền ngoài luồng chính, giữ bộ đệm nhỏ gắn vòng đời view/service để không rò bộ nhớ. */
class BackgroundBitmapCache(
    internal val scope: CoroutineScope,
    maxEntries: Int = 2,
    internal val io: CoroutineDispatcher = Dispatchers.Default,
    internal val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    data class CacheKey(
        val path: String,
        val updatedAt: Long,
        val width: Int,
        val height: Int,
        val blurRadius: Int,
    )

    private val lru = object : LruCache<CacheKey, Bitmap>(maxEntries.coerceAtLeast(1)) {}
    private val failed = HashSet<CacheKey>()
    private val activeJobs = HashSet<Job>()

    // Bộ đếm thế hệ tăng mỗi lần clear() để chặn tuyệt đối job đang chạy dở ghi ngược ảnh cũ vào cache.
    private var generation = 0L

    fun get(key: CacheKey): Bitmap? = synchronized(lru) {
        lru.get(key)?.takeUnless { it.isRecycled }
    }

    fun request(
        file: File,
        updatedAt: Long,
        width: Int,
        height: Int,
        blurRadius: Int,
        onReady: (Bitmap?) -> Unit,
    ): Job? {
        if (width <= 0 || height <= 0) return null
        val key = CacheKey(file.path, updatedAt, width, height, blurRadius)
        return startDecodeJob(key, width, height, blurRadius, onReady) {
            decodeAndPrepare(file, width, height, blurRadius)
        }
    }

    /**
     * Giải mã ảnh nền tích hợp sẵn trong APK (`assets/themes/...`) qua cùng bộ đệm LRU và cơ chế thế hệ;
     * hoạt động cả trong Direct Boot khi chưa mở khoá bộ nhớ người dùng.
     */
    fun requestAsset(
        assets: AssetManager,
        assetPath: String,
        width: Int,
        height: Int,
        blurRadius: Int,
        onReady: (Bitmap?) -> Unit,
    ): Job? {
        if (width <= 0 || height <= 0 || assetPath.isBlank()) return null
        val key = CacheKey("asset:$assetPath", 0L, width, height, blurRadius)
        return startDecodeJob(key, width, height, blurRadius, onReady) {
            decodeAndPrepareAsset(assets, assetPath, width, height, blurRadius)
        }
    }

    private fun startDecodeJob(
        key: CacheKey,
        width: Int,
        height: Int,
        blurRadius: Int,
        onReady: (Bitmap?) -> Unit,
        decoder: () -> Bitmap?,
    ): Job? {
        if (width <= 0 || height <= 0) return null
        var immediateHit: Bitmap? = null
        var immediateMiss = false
        var requestGen = 0L
        synchronized(lru) {
            val cached = lru.get(key)
            when {
                cached != null && !cached.isRecycled -> immediateHit = cached
                cached != null -> lru.remove(key)
            }
            if (immediateHit == null) {
                if (key in failed) {
                    immediateMiss = true
                } else {
                    requestGen = generation
                }
            }
        }
        // Gọi callback ngoài synchronized(lru) để tránh giữ khoá nếu caller gọi lại get()/clear().
        if (immediateHit != null) {
            onReady(immediateHit)
            return null
        }
        if (immediateMiss) {
            onReady(null)
            return null
        }

        val job = scope.launch(io, start = CoroutineStart.LAZY) {
            val bitmap = decoder()
            val accepted = synchronized(lru) {
                if (isActive && generation == requestGen) {
                    if (bitmap != null) {
                        lru.put(key, bitmap)
                    } else {
                        failed += key
                    }
                    true
                } else {
                    false
                }
            }
            if (!accepted) {
                if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
                return@launch
            }
            withContext(main) {
                val stillValid = isActive && synchronized(lru) { generation == requestGen }
                if (stillValid) {
                    onReady(bitmap)
                }
            }
        }
        val started = synchronized(lru) {
            if (generation == requestGen) {
                activeJobs += job
                true
            } else {
                false
            }
        }
        if (!started) {
            job.cancel()
            return null
        }
        job.invokeOnCompletion {
            synchronized(lru) { activeJobs -= job }
        }
        job.start()
        return job
    }

    /**
     * Giải mã ảnh nền động (`AnimatedImageDrawable`) trên API 28+ ngoài luồng chính, không lưu vào LRU bitmap
     * vì mỗi `Drawable` giữ trạng thái `bounds`/`callback`/chạy dừng riêng theo từng view.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    internal fun requestAnimated(
        file: File,
        onReady: (Drawable?) -> Unit,
    ): Job? {
        if (!file.isFile) {
            onReady(null)
            return null
        }
        val requestGen = synchronized(lru) { generation }
        val job = scope.launch(io, start = CoroutineStart.LAZY) {
            val drawable = decodeAnimatedDrawable(file)
            val accepted = isActive && synchronized(lru) { generation == requestGen }
            if (!accepted) return@launch
            withContext(main) {
                val stillValid = isActive && synchronized(lru) { generation == requestGen }
                if (stillValid) {
                    onReady(drawable)
                }
            }
        }
        val started = synchronized(lru) {
            if (generation == requestGen) {
                activeJobs += job
                true
            } else {
                false
            }
        }
        if (!started) {
            job.cancel()
            return null
        }
        job.invokeOnCompletion {
            synchronized(lru) { activeJobs -= job }
        }
        job.start()
        return job
    }

    fun clear() {
        val toCancel: List<Job>
        synchronized(lru) {
            generation++
            lru.evictAll()
            failed.clear()
            toCancel = activeJobs.toList()
            activeJobs.clear()
        }
        // Huỷ job ngoài khoá để invokeOnCompletion không tranh chấp với clear().
        toCancel.forEach { it.cancel() }
    }

    private fun decodeAndPrepare(file: File, targetW: Int, targetH: Int, blurRadius: Int): Bitmap? {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return finishDecodedBitmap(decoded, targetW, targetH, blurRadius)
    }

    private fun decodeAndPrepareAsset(assets: AssetManager, assetPath: String, targetW: Int, targetH: Int, blurRadius: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val ok = openAssetOrNull(assets, assetPath)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
        if (!ok || bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = openAssetOrNull(assets, assetPath)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return finishDecodedBitmap(decoded, targetW, targetH, blurRadius)
    }

    private fun openAssetOrNull(assets: AssetManager, path: String): InputStream? = try {
        assets.open(path)
    } catch (_: IOException) {
        null
    }

    private fun finishDecodedBitmap(decoded: Bitmap, targetW: Int, targetH: Int, blurRadius: Int): Bitmap {
        val cropped = try {
            centerCrop(decoded, targetW, targetH)
        } catch (t: Throwable) {
            if (!decoded.isRecycled) decoded.recycle()
            throw t
        }
        if (cropped !== decoded && !decoded.isRecycled) decoded.recycle()
        if (blurRadius <= 0) return cropped
        val blurred = try {
            StackBlur.blurBitmap(cropped, blurRadius)
        } finally {
            // StackBlur luôn tạo bitmap mới khi blurRadius > 0 nên có thể giải phóng bản trung gian ngay.
            if (!cropped.isRecycled) cropped.recycle()
        }
        return blurred
    }

    private fun centerCrop(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val scale = max(targetW.toFloat() / source.width, targetH.toFloat() / source.height)
        val cropW = (targetW / scale).roundToInt().coerceIn(1, source.width)
        val cropH = (targetH / scale).roundToInt().coerceIn(1, source.height)
        val x = ((source.width - cropW) / 2).coerceAtLeast(0)
        val y = ((source.height - cropH) / 2).coerceAtLeast(0)
        val cut = if (x == 0 && y == 0 && cropW == source.width && cropH == source.height) {
            source
        } else {
            Bitmap.createBitmap(source, x, y, cropW, cropH)
        }
        if (cut.width <= targetW && cut.height <= targetH) return cut
        val scaled = try {
            Bitmap.createScaledBitmap(cut, targetW, targetH, true)
        } catch (t: Throwable) {
            if (cut !== source && !cut.isRecycled) cut.recycle()
            throw t
        }
        // Không recycle source trong centerCrop để decodeAndPrepare quản lý vòng đời decoded thống nhất.
        if (cut !== source && scaled !== cut && !cut.isRecycled) cut.recycle()
        return scaled
    }

    internal companion object {
        private const val MAX_ANIMATED_DIMENSION_PX = 1280

        @RequiresApi(Build.VERSION_CODES.P)
        internal fun decodeAnimatedDrawable(file: File): Drawable? {
            if (!file.isFile) return null
            return try {
                Api28Decoder.decode(file)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private object Api28Decoder {
        fun decode(file: File): Drawable =
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_ANIMATED_DIMENSION_PX) {
                    val scale = MAX_ANIMATED_DIMENSION_PX.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
    }
}
