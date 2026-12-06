package vn.projectb.keyboard.theme

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Build
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.ThemeBackgroundType

/**
 * Vẽ nền bàn phím liền mạch (màu đặc, gradient theo góc, ảnh tĩnh đã phủ tối, hoặc ảnh động GIF/WebP trên API 28+);
 * không cấp phát trong `draw` và dừng phát ảnh động ngay khi ẩn hoặc đổi chủ đề.
 */
class KeyboardBackgroundDrawable(
    private val cache: BackgroundBitmapCache? = null,
    private val scope: CoroutineScope? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val assets: AssetManager? = null,
) : Drawable(), Drawable.Callback {
    private data class AnimatedKey(val path: String, val updatedAt: Long)

    private var currentTheme: ResolvedKeyboardTheme? = null
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint()
    private val dstRect = Rect()
    private var drawableAlpha = 255
    private var currentColorFilter: ColorFilter? = null
    private var shader: LinearGradient? = null
    private var loadedBitmap: Bitmap? = null
    private var loadedKey: BackgroundBitmapCache.CacheKey? = null
    private var pendingJob: Job? = null

    private var animatedDrawable: Drawable? = null
    private var loadedAnimatedKey: AnimatedKey? = null
    private var failedAnimatedKey: AnimatedKey? = null
    private var pendingAnimatedJob: Job? = null
    private var animatedRunning = false

    fun setTheme(theme: ResolvedKeyboardTheme) {
        if (currentTheme == theme) return
        currentTheme = theme
        shader = null
        updateShaderAndBitmap()
        invalidateSelf()
    }

    /** Đặt ảnh xem trước trực tiếp (dùng trong Trình tạo theme khi ảnh chưa lưu xuống đĩa). */
    fun setPreviewBitmap(bitmap: Bitmap?) {
        val hasAnimated = animatedDrawable != null || loadedAnimatedKey != null || pendingAnimatedJob != null
        if (!hasAnimated && loadedBitmap === bitmap && pendingJob == null && loadedKey == null) return
        val changed = loadedBitmap !== bitmap || animatedDrawable != null
        pendingJob?.cancel()
        pendingJob = null
        pendingAnimatedJob?.cancel()
        pendingAnimatedJob = null
        clearAnimatedDrawable()
        failedAnimatedKey = null
        loadedBitmap = bitmap
        loadedKey = null
        if (changed) invalidateSelf()
    }

    /** Đặt ảnh động xem trước trực tiếp (dùng trong Trình tạo theme cho GIF/WebP động). */
    fun setPreviewAnimatedDrawable(drawable: Drawable?) {
        if (
            animatedDrawable === drawable &&
            pendingJob == null &&
            pendingAnimatedJob == null &&
            loadedKey == null &&
            loadedAnimatedKey == null &&
            loadedBitmap == null
        ) {
            return
        }
        pendingJob?.cancel()
        pendingJob = null
        pendingAnimatedJob?.cancel()
        pendingAnimatedJob = null
        loadedKey = null
        loadedBitmap = null
        failedAnimatedKey = null
        clearAnimatedDrawable()
        if (drawable != null) {
            attachAnimatedDrawable(drawable)
        }
        invalidateSelf()
    }

    /** Bật/tắt chạy khung hình nền động theo vòng đời hiển thị của bàn phím để tránh hao pin khi ẩn. */
    fun setAnimatedRunning(running: Boolean) {
        val changed = animatedRunning != running
        animatedRunning = running
        if (
            running &&
            currentTheme?.background?.type == ThemeBackgroundType.IMAGE &&
            animatedDrawable == null &&
            loadedBitmap == null &&
            pendingAnimatedJob?.isActive != true &&
            pendingJob?.isActive != true
        ) {
            // Khôi phục lại yêu cầu giải mã nếu onTrimMemory(TRIM_MEMORY_UI_HIDDEN) đã huỷ tác vụ đang bay trước đó.
            loadedAnimatedKey = null
            loadedKey = null
            updateShaderAndBitmap()
        }
        if (changed) {
            syncAnimatedPlayback()
        }
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        syncAnimatedPlayback()
        return changed
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        dstRect.set(bounds)
        shader = null
        updateShaderAndBitmap()
    }

    override fun draw(canvas: Canvas) {
        val theme = currentTheme ?: return
        val bg = theme.background
        val b = bounds
        if (b.isEmpty) return

        when (bg.type) {
            ThemeBackgroundType.SOLID -> drawSolid(canvas, b, bg.color)
            ThemeBackgroundType.GRADIENT -> {
                fillPaint.shader = shader
                fillPaint.alpha = drawableAlpha
                canvas.drawRect(b, fillPaint)
            }
            ThemeBackgroundType.IMAGE -> {
                val anim = animatedDrawable
                val bmp = loadedBitmap
                when {
                    anim != null -> {
                        // Cắt theo bounds vì centerCrop có thể để mép drawable nhô ra ngoài khung bàn phím.
                        val save = canvas.save()
                        canvas.clipRect(b)
                        anim.draw(canvas)
                        canvas.restoreToCount(save)
                        drawDimScrim(canvas, b, bg.dimAlpha)
                    }
                    bmp != null && !bmp.isRecycled -> {
                        canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
                        drawDimScrim(canvas, b, bg.dimAlpha)
                    }
                    else -> drawSolid(canvas, b, bg.color)
                }
            }
        }
    }

    private fun drawDimScrim(canvas: Canvas, b: Rect, dimAlpha: Int) {
        val dim = dimAlpha.coerceIn(0, 100)
        if (dim > 0) {
            dimPaint.color = ((dim * drawableAlpha / 100) shl 24)
            canvas.drawRect(b, dimPaint)
        }
    }

    private fun drawSolid(canvas: Canvas, b: Rect, color: Int) {
        fillPaint.shader = null
        fillPaint.color = color
        if (drawableAlpha < 255) {
            fillPaint.alpha = (Color.alpha(color) * drawableAlpha) / 255
        }
        canvas.drawRect(b, fillPaint)
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha.coerceIn(0, 255)
        fillPaint.alpha = drawableAlpha
        bitmapPaint.alpha = drawableAlpha
        animatedDrawable?.alpha = drawableAlpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        currentColorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
        bitmapPaint.colorFilter = colorFilter
        animatedDrawable?.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android API")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    // Chuyển tiếp qua invalidateSelf/scheduleSelf/unscheduleSelf với who = this để View.verifyDrawable(this) luôn khớp.
    override fun invalidateDrawable(who: Drawable) {
        if (who === animatedDrawable) invalidateSelf()
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        if (who === animatedDrawable) scheduleSelf(what, `when`)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
        if (who === animatedDrawable) unscheduleSelf(what)
    }

    private fun updateShaderAndBitmap() {
        val theme = currentTheme ?: return
        val bg = theme.background
        val b = bounds
        if (bg.type != ThemeBackgroundType.IMAGE) {
            pendingJob?.cancel()
            pendingJob = null
            pendingAnimatedJob?.cancel()
            pendingAnimatedJob = null
            loadedKey = null
            loadedBitmap = null
            failedAnimatedKey = null
            clearAnimatedDrawable()
        }
        if (b.isEmpty) return
        if (bg.type == ThemeBackgroundType.GRADIENT) {
            shader = createGradient(b, bg.color, bg.gradientEnd, bg.gradientAngle)
            return
        }
        if (bg.type != ThemeBackgroundType.IMAGE) return

        val file = bg.imageFile
        if (file == null) {
            val assetPath = bg.assetPath
            if (assetPath != null && assets != null) {
                pendingAnimatedJob?.cancel()
                pendingAnimatedJob = null
                failedAnimatedKey = null
                clearAnimatedDrawable()
                loadAssetBitmap(bg, assetPath, assets, b)
                return
            }
            pendingJob?.cancel()
            pendingJob = null
            pendingAnimatedJob?.cancel()
            pendingAnimatedJob = null
            if (loadedKey != null) {
                loadedKey = null
                loadedBitmap = null
            }
            if (loadedAnimatedKey != null) {
                clearAnimatedDrawable()
            }
            failedAnimatedKey = null
            updateAnimatedDrawableBounds()
            return
        }

        if (bg.animatedImage && sdkInt >= Build.VERSION_CODES.P) {
            val animKey = AnimatedKey(file.path, bg.updatedAt)
            if (animKey != failedAnimatedKey) {
                if (animKey == loadedAnimatedKey && animatedDrawable != null) {
                    updateAnimatedDrawableBounds()
                    syncAnimatedPlayback()
                    return
                }
                loadAnimatedDrawable(bg, file, animKey, b)
                return
            }
        } else {
            pendingAnimatedJob?.cancel()
            pendingAnimatedJob = null
            failedAnimatedKey = null
            clearAnimatedDrawable()
        }

        loadStaticBitmap(bg, file, b)
    }

    private fun loadAnimatedDrawable(
        bg: ResolvedBackground,
        file: File,
        animKey: AnimatedKey,
        b: Rect,
    ) {
        pendingJob?.cancel()
        pendingJob = null
        if (loadedKey != null && (loadedKey?.path != file.path || loadedKey?.updatedAt != bg.updatedAt)) {
            loadedBitmap = null
            loadedKey = null
        }
        if (loadedAnimatedKey != null && loadedAnimatedKey != animKey) {
            clearAnimatedDrawable()
        }
        if (pendingAnimatedJob?.isActive == true && loadedAnimatedKey == animKey) return

        pendingAnimatedJob?.cancel()
        loadedAnimatedKey = animKey

        val onDecoded: (Drawable?) -> Unit = { decoded ->
            if (loadedAnimatedKey == animKey) {
                pendingAnimatedJob = null
                if (decoded is Animatable) {
                    attachAnimatedDrawable(decoded, animKey)
                    loadedBitmap = null
                    loadedKey = null
                    invalidateSelf()
                } else {
                    // File không động (vd. GIF 1 khung) hoặc giải mã lỗi trên API 28+: rơi về bitmap tĩnh khung đầu.
                    failedAnimatedKey = animKey
                    clearAnimatedDrawable()
                    loadStaticBitmap(bg, file, bounds)
                }
            }
        }

        val c = cache

        val startedJob = when {
            c != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> c.requestAnimated(file, onDecoded)
            scope != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> scope.launch(io) {
                val decoded = if (isActive) BackgroundBitmapCache.decodeAnimatedDrawable(file) else null
                withContext(main) {
                    if (isActive) onDecoded(decoded)
                }
            }
            else -> null
        }
        if (startedJob?.isActive == true) {
            pendingAnimatedJob = startedJob
        } else if (animatedDrawable == null && failedAnimatedKey != animKey && loadedBitmap == null && b.width() > 0 && b.height() > 0) {
            loadStaticBitmap(bg, file, b)
        }
    }

    private fun loadStaticBitmap(bg: ResolvedBackground, file: File, b: Rect) {
        val c = cache ?: return
        if (b.isEmpty) return
        val key = BackgroundBitmapCache.CacheKey(file.path, bg.updatedAt, b.width(), b.height(), bg.blurRadius)
        if (key == loadedKey && loadedBitmap?.isRecycled == false) return
        // Khi đổi sang ảnh khác thì xoá ảnh cũ ngay; nếu chỉ đổi kích thước cùng tệp thì giữ tạm để đỡ chớp.
        if (loadedKey != null && (loadedKey?.path != file.path || loadedKey?.updatedAt != bg.updatedAt)) {
            loadedBitmap = null
        }
        val cached = c.get(key)
        if (cached != null && !cached.isRecycled) {
            pendingJob?.cancel()
            pendingJob = null
            loadedKey = key
            loadedBitmap = cached
            return
        }
        pendingJob?.cancel()
        loadedKey = key
        pendingJob = c.request(file, bg.updatedAt, b.width(), b.height(), bg.blurRadius) { bmp ->
            if (loadedKey == key) {
                pendingJob = null
                loadedBitmap = bmp
                invalidateSelf()
            }
        }
    }

    private fun loadAssetBitmap(bg: ResolvedBackground, assetPath: String, assetManager: AssetManager, b: Rect) {
        val c = cache ?: return
        if (b.isEmpty) return
        val cachePath = "asset:$assetPath"
        val key = BackgroundBitmapCache.CacheKey(cachePath, 0L, b.width(), b.height(), bg.blurRadius)
        if (key == loadedKey && loadedBitmap?.isRecycled == false) return
        if (loadedKey != null && loadedKey?.path != cachePath) {
            loadedBitmap = null
        }
        val cached = c.get(key)
        if (cached != null && !cached.isRecycled) {
            pendingJob?.cancel()
            pendingJob = null
            loadedKey = key
            loadedBitmap = cached
            return
        }
        pendingJob?.cancel()
        loadedKey = key
        pendingJob = c.requestAsset(assetManager, assetPath, b.width(), b.height(), bg.blurRadius) { bmp ->
            if (loadedKey == key) {
                pendingJob = null
                loadedBitmap = bmp
                invalidateSelf()
            }
        }
    }

    private fun attachAnimatedDrawable(drawable: Drawable, key: AnimatedKey? = null) {
        clearAnimatedDrawable()
        animatedDrawable = drawable
        loadedAnimatedKey = key
        drawable.callback = this
        drawable.alpha = drawableAlpha
        drawable.colorFilter = currentColorFilter
        updateAnimatedDrawableBounds()
        syncAnimatedPlayback()
    }

    private fun clearAnimatedDrawable() {
        val old = animatedDrawable ?: return
        (old as? Animatable)?.stop()
        old.callback = null
        animatedDrawable = null
        loadedAnimatedKey = null
    }

    private fun updateAnimatedDrawableBounds() {
        val drawable = animatedDrawable ?: return
        val b = bounds
        if (b.isEmpty) return
        val iw = drawable.intrinsicWidth
        val ih = drawable.intrinsicHeight
        if (iw <= 0 || ih <= 0) {
            drawable.bounds = b
            return
        }
        val bw = b.width()
        val bh = b.height()
        val scale = max(bw.toFloat() / iw, bh.toFloat() / ih)
        val drawW = (iw * scale).roundToInt().coerceAtLeast(bw)
        val drawH = (ih * scale).roundToInt().coerceAtLeast(bh)
        val left = b.left + (bw - drawW) / 2
        val top = b.top + (bh - drawH) / 2
        drawable.setBounds(left, top, left + drawW, top + drawH)
    }

    private fun syncAnimatedPlayback() {
        val anim = animatedDrawable as? Animatable ?: return
        val shouldRun = animatedRunning && isVisible
        if (shouldRun) {
            if (!anim.isRunning) anim.start()
        } else {
            if (anim.isRunning) anim.stop()
        }
    }

    companion object {
        internal fun createGradient(bounds: Rect, start: Int, end: Int, angleDeg: Int): LinearGradient {
            val rad = Math.toRadians(angleDeg.toDouble())
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val hw = bounds.width() / 2f
            val hh = bounds.height() / 2f
            val dx = (cos(rad) * hw).toFloat()
            val dy = (sin(rad) * hh).toFloat()
            return LinearGradient(cx - dx, cy - dy, cx + dx, cy + dy, start, end, Shader.TileMode.CLAMP)
        }
    }
}
