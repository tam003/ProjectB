package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import vn.projectb.data.ThemeBackgroundType

/** Vẽ thẻ xem trước bàn phím mini (3 hàng phím + thanh cách) dùng chung cho bảng 🎨 trên bàn phím và tab Chủ đề trong app. */
class ThemeCardDrawable(
    private val theme: ResolvedKeyboardTheme,
    private val density: Float,
    private val thumbnail: Bitmap? = null,
) : Drawable() {
    private val clipPath = Path()
    private val clipRect = RectF()
    private val keyRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint()
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyDrawer = KeyShapeDrawer()
    private val miniDensity = density * 0.55f
    private val miniBorderWidth = (theme.borderWidthDp * density * 0.6f).coerceAtLeast(1f)
    private val fallbackStroke = (0x73 shl 24) or (theme.text and 0x00FFFFFF)
    private val cardRadius = 6f * density
    private val keyRadius = (theme.cornerRadiusDp * density * 0.38f).coerceAtLeast(1f)
    private var shaderBounds = Rect()
    private var drawableAlpha = 255

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        clipRect.set(b)
        clipPath.reset()
        clipPath.addRoundRect(clipRect, cardRadius, cardRadius, Path.Direction.CW)

        val save = canvas.save()
        canvas.clipPath(clipPath)
        drawBackground(canvas, b)
        drawMiniKeys(canvas, b)
        canvas.restoreToCount(save)
    }

    private fun drawBackground(canvas: Canvas, b: Rect) {
        val bg = theme.background
        when (bg.type) {
            ThemeBackgroundType.SOLID -> drawSolid(canvas, b, bg.color)
            ThemeBackgroundType.GRADIENT -> {
                // Chỉ tạo lại shader khi kích thước khung vẽ thay đổi để tránh cấp phát trong draw().
                if (shaderBounds != b || bgPaint.shader == null) {
                    shaderBounds.set(b)
                    bgPaint.shader = KeyboardBackgroundDrawable.createGradient(b, bg.color, bg.gradientEnd, bg.gradientAngle)
                }
                bgPaint.alpha = drawableAlpha
                canvas.drawRect(b, bgPaint)
            }
            ThemeBackgroundType.IMAGE -> {
                val bmp = thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    bmpPaint.alpha = drawableAlpha
                    canvas.drawBitmap(bmp, null, b, bmpPaint)
                    val dim = bg.dimAlpha.coerceIn(0, 100)
                    if (dim > 0) {
                        dimPaint.color = ((dim * drawableAlpha / 100) shl 24)
                        canvas.drawRect(b, dimPaint)
                    }
                } else {
                    // Khi ảnh chưa giải mã xong hoặc thiếu tệp thì rơi về màu nền dự phòng.
                    drawSolid(canvas, b, bg.color)
                }
            }
        }
    }

    private fun drawSolid(canvas: Canvas, b: Rect, color: Int) {
        bgPaint.shader = null
        bgPaint.color = color
        if (drawableAlpha < 255) {
            bgPaint.alpha = (Color.alpha(color) * drawableAlpha) / 255
        }
        canvas.drawRect(b, bgPaint)
    }

    private fun drawMiniKeys(canvas: Canvas, b: Rect) {
        val pad = 5f * density
        val gap = 2.5f * density
        val topBarH = b.height() * 0.16f
        // Thanh gợi ý thu nhỏ phía trên cùng.
        keyPaint.color = theme.topBarBg
        if (drawableAlpha < 255) {
            keyPaint.alpha = (Color.alpha(theme.topBarBg) * drawableAlpha) / 255
        }
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + topBarH, keyPaint)

        val areaTop = b.top + topBarH + pad
        val areaW = (b.width() - pad * 2).coerceAtLeast(1f)
        val areaH = (b.height() - topBarH - pad * 2).coerceAtLeast(1f)
        val rowH = (areaH - gap * 2) / 3f

        // Hàng 1 (7 phím chữ) và Hàng 2 (6 phím chữ).
        drawUniformRow(canvas, b.left + pad, areaTop, areaW, rowH, count = 7, gap = gap)
        drawUniformRow(canvas, b.left + pad + areaW * 0.05f, areaTop + rowH + gap, areaW * 0.90f, rowH, count = 6, gap = gap)

        // Hàng 3: phím chức năng trái + phím cách + phím nhấn phải (Enter).
        val y3 = areaTop + 2 * (rowH + gap)
        val sideW = areaW * 0.22f
        val spaceW = areaW - 2 * sideW - 2 * gap
        drawKey(canvas, b.left + pad, y3, b.left + pad + sideW, y3 + rowH, theme.effectiveFunctionKeyFill, isAccent = false)
        drawKey(canvas, b.left + pad + sideW + gap, y3, b.left + pad + sideW + gap + spaceW, y3 + rowH, theme.effectiveKeyFill, isAccent = false)
        drawKey(canvas, b.right - pad - sideW, y3, b.right - pad, y3 + rowH, theme.accent, isAccent = true)
    }

    private fun drawUniformRow(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, count: Int, gap: Float) {
        val w = (width - gap * (count - 1)) / count
        for (i in 0 until count) {
            val l = left + i * (w + gap)
            drawKey(canvas, l, top, l + w, top + height, theme.effectiveKeyFill, isAccent = false)
        }
    }

    private fun drawKey(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, fill: Int, isAccent: Boolean) {
        keyRect.set(left, top, right, bottom)
        keyDrawer.drawKey(
            canvas = canvas,
            bounds = keyRect,
            shape = theme.keyShape,
            cornerRadiusPx = keyRadius,
            fillColor = fill,
            borderEnabled = theme.borderEnabled,
            borderColor = theme.borderColor,
            borderWidthPx = miniBorderWidth,
            shadowEnabled = theme.shadowEnabled,
            keyOpacity = theme.keyOpacity,
            isPressed = false,
            isAccentFill = isAccent,
            isDarkTheme = theme.isDark,
            fallbackStrokeColor = fallbackStroke,
            density = miniDensity,
            alphaScale = drawableAlpha,
        )
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha.coerceIn(0, 255)
        bgPaint.alpha = drawableAlpha
        bmpPaint.alpha = drawableAlpha
        keyPaint.alpha = drawableAlpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
        bmpPaint.colorFilter = colorFilter
        keyPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android API")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
