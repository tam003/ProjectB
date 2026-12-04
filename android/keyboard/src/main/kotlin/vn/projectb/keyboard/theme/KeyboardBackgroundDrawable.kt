package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Job
import vn.projectb.data.ThemeBackgroundType

/** Vẽ nền bàn phím liền mạch (màu đặc, gradient theo góc, hoặc ảnh nền đã phủ tối); không cấp phát trong `draw`. */
class KeyboardBackgroundDrawable(
    private val cache: BackgroundBitmapCache? = null,
) : Drawable() {
    private var currentTheme: ResolvedKeyboardTheme? = null
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint()
    private val dstRect = Rect()
    private var drawableAlpha = 255
    private var shader: LinearGradient? = null
    private var loadedBitmap: Bitmap? = null
    private var loadedKey: BackgroundBitmapCache.CacheKey? = null
    private var pendingJob: Job? = null

    fun setTheme(theme: ResolvedKeyboardTheme) {
        if (currentTheme == theme) return
        currentTheme = theme
        shader = null
        updateShaderAndBitmap()
        invalidateSelf()
    }

    /** Đặt ảnh xem trước trực tiếp (dùng trong Trình tạo theme khi ảnh chưa lưu xuống đĩa). */
    fun setPreviewBitmap(bitmap: Bitmap?) {
        if (loadedBitmap === bitmap && pendingJob == null && loadedKey == null) return
        val changed = loadedBitmap !== bitmap
        pendingJob?.cancel()
        pendingJob = null
        loadedBitmap = bitmap
        loadedKey = null
        if (changed) invalidateSelf()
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
                val bmp = loadedBitmap
                if (bmp != null && !bmp.isRecycled) {
                    canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
                    val dim = bg.dimAlpha.coerceIn(0, 100)
                    if (dim > 0) {
                        dimPaint.color = ((dim * drawableAlpha / 100) shl 24)
                        canvas.drawRect(b, dimPaint)
                    }
                } else {
                    drawSolid(canvas, b, bg.color)
                }
            }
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
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        bitmapPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android API")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    private fun updateShaderAndBitmap() {
        val theme = currentTheme ?: return
        val bg = theme.background
        val b = bounds
        if (bg.type != ThemeBackgroundType.IMAGE) {
            pendingJob?.cancel()
            pendingJob = null
            loadedKey = null
            loadedBitmap = null
        }
        if (b.isEmpty) return
        if (bg.type == ThemeBackgroundType.GRADIENT) {
            shader = createGradient(b, bg.color, bg.gradientEnd, bg.gradientAngle)
            return
        }
        if (bg.type != ThemeBackgroundType.IMAGE) return

        val file = bg.imageFile
        val c = cache
        if (file == null || c == null) {
            pendingJob?.cancel()
            pendingJob = null
            if (loadedKey != null) {
                loadedKey = null
                loadedBitmap = null
            }
            return
        }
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
