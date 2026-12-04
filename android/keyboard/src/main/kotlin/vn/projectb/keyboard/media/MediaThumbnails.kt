package vn.projectb.keyboard.media

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Giải mã sticker/GIF vừa một ô lưới. Dùng chung cho bảng trên bàn phím và màn hình trong app. */
object MediaThumbnails {
    /**
     * Ảnh động trên Android 9+ là `AnimatedImageDrawable` chưa chạy (người gọi start/stop theo lúc hiện).
     * Android 8 chỉ có khung hình đầu. Trả `null` nếu file mất, hỏng hoặc cỡ ô không hợp lệ. Gọi ngoài luồng chính.
     */
    fun decode(resources: Resources, file: File, sizePx: Int): Drawable? {
        if (sizePx <= 0 || !file.isFile) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodeWithImageDecoder(file, sizePx)
            } else {
                decodeFirstFrame(resources, file, sizePx)
            }
        } catch (_: IOException) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(file: File, sizePx: Int): Drawable =
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > sizePx) {
                val scale = sizePx.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }

    private fun decodeFirstFrame(resources: Resources, file: File, sizePx: Int): Drawable? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val longest = max(decoded.width, decoded.height)
        val bitmap = if (longest > sizePx) {
            // inSampleSize chỉ giảm theo lũy thừa của 2 nên cần co thêm nếu cạnh dài vẫn vượt cỡ ô.
            val scale = sizePx.toFloat() / longest
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt().coerceAtLeast(1),
                (decoded.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
            // Giải phóng bitmap gốc ngay khi tạo bản thu nhỏ mới để tránh giữ hai bản trong bộ nhớ.
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
        return BitmapDrawable(resources, bitmap)
    }
}

/**
 * Bộ đệm ảnh theo id cho lưới trên bàn phím: cuộn qua lại không giải mã lại. Không giữ kết quả null, để file
 * được chép lại (nhập lại ảnh trùng) hiện ra ở lần sau.
 */
class ThumbnailCache(
    private val resources: Resources,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cache = LruCache<Long, Drawable>(MAX_ENTRIES)
    private val remoteCache = LruCache<String, Drawable>(MAX_ENTRIES)
    private var generation = 0

    /** [onResult] chạy trên luồng của [scope] (luồng chính của bàn phím). */
    fun load(id: Long, file: File, sizePx: Int, onResult: (Drawable?) -> Unit): Job? {
        cache.get(id)?.let {
            onResult(it)
            return null
        }
        val gen = generation
        return scope.launch {
            val drawable = withContext(io) { MediaThumbnails.decode(resources, file, sizePx) }
            if (drawable != null && gen == generation) cache.put(id, drawable)
            onResult(drawable)
        }
    }

    /** Tải ảnh xem trước từ URL qua [previewCache] rồi giải mã ngoài luồng chính; [onResult] chạy trên luồng của [scope]. */
    fun loadRemote(
        cacheKey: String,
        baseUrl: String,
        rawUrl: String,
        previewCache: OnlinePreviewCache,
        sizePx: Int,
        onResult: (Drawable?) -> Unit,
    ): Job? {
        remoteCache.get(cacheKey)?.let {
            onResult(it)
            return null
        }
        val gen = generation
        return scope.launch {
            val file = previewCache.getOrFetch(baseUrl, rawUrl)
            val drawable = if (file != null) {
                withContext(io) { MediaThumbnails.decode(resources, file, sizePx) }
            } else {
                null
            }
            if (drawable != null && gen == generation) remoteCache.put(cacheKey, drawable)
            onResult(drawable)
        }
    }

    fun clear() {
        // Tăng thế hệ để tác vụ giải mã đang chạy dở không ghi ngược lại vào bộ đệm đã xoá.
        generation++
        cache.evictAll()
        remoteCache.evictAll()
    }

    private companion object {
        // Vài màn lưới 4 cột; ảnh đã thu theo cỡ ô nên mỗi mục chỉ vài chục KB.
        const val MAX_ENTRIES = 60
    }
}
