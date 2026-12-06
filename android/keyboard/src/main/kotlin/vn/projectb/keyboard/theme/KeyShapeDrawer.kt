package vn.projectb.keyboard.theme

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.min
import kotlin.math.roundToInt
import vn.projectb.data.KeyShape

/**
 * Bộ vẽ hình khối phím dùng chung giữa `KeyboardView`, `ThemeCardDrawable` và ô xem trước mẫu phím.
 * Tái sử dụng toàn bộ `Path`, `RectF`, `FloatArray` và `Paint` để không cấp phát bộ nhớ trong `onDraw`.
 */
class KeyShapeDrawer {
    private val path = Path()
    private val faceRect = RectF()
    private val auxRect = RectF()
    private val borderRect = RectF()
    private val radii = FloatArray(8)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /**
     * Vẽ một phím trong [bounds] và trả về độ lệch trục Y (px) để căn nhãn/icon khớp với mặt phím
     * (khác `0f` ở kiểu `KEYCAP_3D` có gờ đáy nổi).
     */
    fun drawKey(
        canvas: Canvas,
        bounds: RectF,
        shape: KeyShape,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        borderWidthPx: Float,
        shadowEnabled: Boolean,
        keyOpacity: Int,
        isPressed: Boolean,
        isAccentFill: Boolean,
        isDarkTheme: Boolean,
        fallbackStrokeColor: Int,
        density: Float,
        alphaScale: Int = 255,
    ): Float {
        if (bounds.width() <= 0f || bounds.height() <= 0f) return 0f
        val safeAlpha = alphaScale.coerceIn(0, 255)
        val shadowOffset = 1f * density
        val maxShadow = (keyOpacity.coerceIn(0, 100) * 0x28 / 100).coerceIn(0, 0x28)
        val scaledShadow = (maxShadow * safeAlpha) / 255
        val drawShadow = shadowEnabled && keyOpacity > 0 && !isPressed && scaledShadow > 0
        val effectiveBorder = borderWidthPx.coerceAtLeast(0.5f * density)

        return when (shape) {
            KeyShape.ROUNDED -> {
                val r = clampedRadius(bounds, cornerRadiusPx)
                drawRoundShape(canvas, bounds, r, fillColor, borderEnabled && !isAccentFill, borderColor, effectiveBorder, drawShadow, shadowOffset, scaledShadow, safeAlpha)
                0f
            }

            KeyShape.PILL -> {
                val r = min(bounds.width(), bounds.height()) * 0.5f
                drawRoundShape(canvas, bounds, r, fillColor, borderEnabled && !isAccentFill, borderColor, effectiveBorder, drawShadow, shadowOffset, scaledShadow, safeAlpha)
                0f
            }

            KeyShape.CIRCLE -> {
                resolveCircleBounds(bounds, faceRect)
                val r = min(faceRect.width(), faceRect.height()) * 0.5f
                drawRoundShape(canvas, faceRect, r, fillColor, borderEnabled && !isAccentFill, borderColor, effectiveBorder, drawShadow, shadowOffset, scaledShadow, safeAlpha)
                0f
            }

            KeyShape.KEYCAP_3D -> drawKeycap3d(
                canvas = canvas,
                bounds = bounds,
                cornerRadiusPx = cornerRadiusPx,
                fillColor = fillColor,
                borderEnabled = borderEnabled && !isAccentFill,
                borderColor = borderColor,
                borderWidthPx = effectiveBorder,
                shadowEnabled = shadowEnabled && keyOpacity > 0,
                isPressed = isPressed,
                isDarkTheme = isDarkTheme,
                density = density,
                alphaScale = safeAlpha,
            )

            KeyShape.GLASS -> {
                drawGlassKey(
                    canvas = canvas,
                    bounds = bounds,
                    cornerRadiusPx = cornerRadiusPx,
                    fillColor = fillColor,
                    borderEnabled = borderEnabled,
                    borderColor = borderColor,
                    borderWidthPx = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    isAccentFill = isAccentFill,
                    isDarkTheme = isDarkTheme,
                    density = density,
                    alphaScale = safeAlpha,
                )
                0f
            }

            KeyShape.CHAMFER -> {
                val cut = chamferCut(bounds, cornerRadiusPx, density)
                if (drawShadow) {
                    auxRect.set(bounds.left, bounds.top + shadowOffset, bounds.right, bounds.bottom + shadowOffset)
                    buildChamferPath(auxRect, cut, path)
                    shadowPaint.color = scaledShadow shl 24
                    canvas.drawPath(path, shadowPaint)
                }
                buildChamferPath(bounds, cut, path)
                fillPaint.color = scaleAlpha(fillColor, safeAlpha)
                canvas.drawPath(path, fillPaint)
                if (borderEnabled && !isAccentFill) {
                    val inset = effectiveBorder * 0.5f
                    borderRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
                    buildChamferPath(borderRect, (cut - inset * 0.5f).coerceAtLeast(0f), path)
                    borderPaint.color = scaleAlpha(borderColor, safeAlpha)
                    borderPaint.strokeWidth = effectiveBorder
                    canvas.drawPath(path, borderPaint)
                }
                0f
            }

            KeyShape.LEAF -> {
                val big = min(bounds.width(), bounds.height()) * 0.44f
                val small = (2.5f * density).coerceAtMost(big * 0.25f)
                if (drawShadow) {
                    auxRect.set(bounds.left, bounds.top + shadowOffset, bounds.right, bounds.bottom + shadowOffset)
                    buildLeafPath(auxRect, big, small, path)
                    shadowPaint.color = scaledShadow shl 24
                    canvas.drawPath(path, shadowPaint)
                }
                buildLeafPath(bounds, big, small, path)
                fillPaint.color = scaleAlpha(fillColor, safeAlpha)
                canvas.drawPath(path, fillPaint)
                if (borderEnabled && !isAccentFill) {
                    val inset = effectiveBorder * 0.5f
                    borderRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
                    buildLeafPath(borderRect, (big - inset).coerceAtLeast(0f), (small - inset).coerceAtLeast(0f), path)
                    borderPaint.color = scaleAlpha(borderColor, safeAlpha)
                    borderPaint.strokeWidth = effectiveBorder
                    canvas.drawPath(path, borderPaint)
                }
                0f
            }

            KeyShape.OUTLINE -> {
                val r = clampedRadius(bounds, cornerRadiusPx)
                if (isPressed || isAccentFill) {
                    fillPaint.color = scaleAlpha(fillColor, safeAlpha)
                    canvas.drawRoundRect(bounds, r, r, fillPaint)
                } else {
                    val strokeW = effectiveBorder.coerceAtLeast(1f * density)
                    val inset = strokeW * 0.5f
                    borderRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
                    borderPaint.color = scaleAlpha(if (borderEnabled) borderColor else fallbackStrokeColor, safeAlpha)
                    borderPaint.strokeWidth = strokeW
                    canvas.drawRoundRect(borderRect, (r - inset).coerceAtLeast(0f), (r - inset).coerceAtLeast(0f), borderPaint)
                }
                0f
            }

            KeyShape.UNDERLINE -> {
                val r = clampedRadius(bounds, cornerRadiusPx.coerceAtLeast(4f * density))
                if (isPressed || isAccentFill) {
                    fillPaint.color = scaleAlpha(fillColor, safeAlpha)
                    canvas.drawRoundRect(bounds, r, r, fillPaint)
                } else {
                    val barH = (effectiveBorder * 1.35f).coerceIn(1.5f * density, 3.2f * density)
                    val ratio = if (bounds.width() > bounds.height() * 2.2f) 0.80f else 0.66f
                    val barW = bounds.width() * ratio
                    val barLeft = bounds.centerX() - barW * 0.5f
                    val barBottom = bounds.bottom - (1.5f * density).coerceAtMost(bounds.height() * 0.12f)
                    auxRect.set(barLeft, barBottom - barH, barLeft + barW, barBottom)
                    fillPaint.color = scaleAlpha(if (borderEnabled) borderColor else fallbackStrokeColor, safeAlpha)
                    canvas.drawRoundRect(auxRect, barH * 0.5f, barH * 0.5f, fillPaint)
                }
                0f
            }

            KeyShape.GHOST -> {
                if (isPressed || isAccentFill) {
                    val r = clampedRadius(bounds, cornerRadiusPx.coerceAtLeast(6f * density))
                    fillPaint.color = scaleAlpha(fillColor, safeAlpha)
                    canvas.drawRoundRect(bounds, r, r, fillPaint)
                }
                0f
            }
        }
    }

    private fun drawRoundShape(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        fillColor: Int,
        drawBorder: Boolean,
        borderColor: Int,
        borderWidth: Float,
        drawShadow: Boolean,
        shadowOffset: Float,
        scaledShadow: Int,
        alphaScale: Int,
    ) {
        if (drawShadow) {
            auxRect.set(rect.left, rect.top + shadowOffset, rect.right, rect.bottom + shadowOffset)
            shadowPaint.color = scaledShadow shl 24
            canvas.drawRoundRect(auxRect, radius, radius, shadowPaint)
        }
        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        if (drawBorder) {
            val inset = borderWidth * 0.5f
            borderRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            borderPaint.color = scaleAlpha(borderColor, alphaScale)
            borderPaint.strokeWidth = borderWidth
            canvas.drawRoundRect(borderRect, (radius - inset).coerceAtLeast(0f), (radius - inset).coerceAtLeast(0f), borderPaint)
        }
    }

    private fun drawKeycap3d(
        canvas: Canvas,
        bounds: RectF,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        borderWidthPx: Float,
        shadowEnabled: Boolean,
        isPressed: Boolean,
        isDarkTheme: Boolean,
        density: Float,
        alphaScale: Int,
    ): Float {
        val fullLip = (3.2f * density).coerceAtMost(bounds.height() * 0.22f)
        val pressedLip = (1.0f * density).coerceAtMost(fullLip * 0.35f)
        val activeLip = if (isPressed) pressedLip else fullLip
        val sink = if (isPressed) fullLip - pressedLip else 0f
        val r = clampedRadius(bounds, cornerRadiusPx)

        val baseFill = scaleAlpha(fillColor, alphaScale)
        val fillAlpha = (baseFill ushr 24) and 0xFF
        if (fillAlpha > 0) {
            if (shadowEnabled && !isPressed) {
                val shadowA = (fillAlpha * 0x26 / 255).coerceIn(0, 0x26)
                auxRect.set(bounds.left, bounds.top + fullLip + 0.8f * density, bounds.right, bounds.bottom + 0.8f * density)
                shadowPaint.color = shadowA shl 24
                canvas.drawRoundRect(auxRect, r, r, shadowPaint)
            }
            // Gờ đáy phím nổi tạo chiều sâu cơ học mà không dùng setShadowLayer.
            val lipColor = shadeKeycapBase(baseFill, isDarkTheme)
            auxRect.set(bounds.left, bounds.top + sink + activeLip * 0.35f, bounds.right, bounds.bottom)
            fillPaint.color = lipColor
            canvas.drawRoundRect(auxRect, r, r, fillPaint)
        }

        faceRect.set(bounds.left, bounds.top + sink, bounds.right, bounds.bottom - activeLip)
        val faceR = clampedRadius(faceRect, cornerRadiusPx)
        fillPaint.color = baseFill
        canvas.drawRoundRect(faceRect, faceR, faceR, fillPaint)

        // Dải sáng mảnh ở cạnh trên mặt phím giúp nhận diện bề mặt keycap rõ ở cả nền sáng lẫn tối.
        if (fillAlpha > 20) {
            val topAlpha = ((if (isDarkTheme) 0x28 else 0x7A) * fillAlpha / 255).coerceIn(0, 255)
            highlightPaint.color = (topAlpha shl 24) or 0x00FFFFFF
            highlightPaint.strokeWidth = (1f * density).coerceAtLeast(1f)
            val pad = (faceR * 0.65f).coerceAtLeast(2f * density)
            val y = faceRect.top + highlightPaint.strokeWidth * 0.8f
            if (faceRect.right - pad > faceRect.left + pad) {
                canvas.drawLine(faceRect.left + pad, y, faceRect.right - pad, y, highlightPaint)
            }
        }

        if (borderEnabled) {
            val inset = borderWidthPx * 0.5f
            borderRect.set(faceRect.left + inset, faceRect.top + inset, faceRect.right - inset, faceRect.bottom - inset)
            borderPaint.color = scaleAlpha(borderColor, alphaScale)
            borderPaint.strokeWidth = borderWidthPx
            canvas.drawRoundRect(borderRect, (faceR - inset).coerceAtLeast(0f), (faceR - inset).coerceAtLeast(0f), borderPaint)
        }

        return faceRect.centerY() - bounds.centerY()
    }

    private fun drawGlassKey(
        canvas: Canvas,
        bounds: RectF,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        borderWidthPx: Float,
        drawShadow: Boolean,
        shadowOffset: Float,
        scaledShadow: Int,
        isAccentFill: Boolean,
        isDarkTheme: Boolean,
        density: Float,
        alphaScale: Int,
    ) {
        val r = clampedRadius(bounds, cornerRadiusPx)
        if (drawShadow) {
            auxRect.set(bounds.left, bounds.top + shadowOffset, bounds.right, bounds.bottom + shadowOffset)
            shadowPaint.color = scaledShadow shl 24
            canvas.drawRoundRect(auxRect, r, r, shadowPaint)
        }

        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        canvas.drawRoundRect(bounds, r, r, fillPaint)

        // Dải phản sáng mờ ở nửa trên tạo hiệu ứng kính nổi, cắt theo đúng bo góc của phím.
        path.reset()
        path.addRoundRect(bounds, r, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        val sheenAlpha = ((if (isDarkTheme) 0x1A else 0x36) * alphaScale / 255).coerceIn(0, 255)
        sheenPaint.color = (sheenAlpha shl 24) or 0x00FFFFFF
        auxRect.set(bounds.left, bounds.top, bounds.right, bounds.top + bounds.height() * 0.44f)
        canvas.drawRect(auxRect, sheenPaint)
        val rimAlpha = ((if (isDarkTheme) 0x48 else 0x8C) * alphaScale / 255).coerceIn(0, 255)
        highlightPaint.color = (rimAlpha shl 24) or 0x00FFFFFF
        highlightPaint.strokeWidth = (1f * density).coerceAtLeast(1f)
        val rimY = bounds.top + highlightPaint.strokeWidth * 0.6f
        canvas.drawLine(bounds.left, rimY, bounds.right, rimY, highlightPaint)
        canvas.restoreToCount(save)

        if (!isAccentFill) {
            val inset = borderWidthPx * 0.5f
            borderRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
            val glassBorder = if (borderEnabled) {
                borderColor
            } else if (isDarkTheme) {
                0x4DFFFFFF
            } else {
                0x40111318
            }
            borderPaint.color = scaleAlpha(glassBorder, alphaScale)
            borderPaint.strokeWidth = borderWidthPx
            canvas.drawRoundRect(borderRect, (r - inset).coerceAtLeast(0f), (r - inset).coerceAtLeast(0f), borderPaint)
        }
    }

    private fun resolveCircleBounds(source: RectF, out: RectF) {
        val w = source.width()
        val h = source.height()
        // Phím đơn gần vuông/dọc thì gom thành hình tròn cân tâm; phím rộng (Space/Shift/Enter) giữ dạng viên thuốc.
        if (w <= h * 1.18f) {
            val d = min(w, h)
            val dx = (w - d) * 0.5f
            val dy = (h - d) * 0.5f
            out.set(source.left + dx, source.top + dy, source.right - dx, source.bottom - dy)
        } else {
            out.set(source)
        }
    }

    private fun buildChamferPath(rect: RectF, cut: Float, out: Path) {
        val c = cut.coerceIn(0f, min(rect.width(), rect.height()) * 0.45f)
        out.reset()
        out.moveTo(rect.left + c, rect.top)
        out.lineTo(rect.right - c, rect.top)
        out.lineTo(rect.right, rect.top + c)
        out.lineTo(rect.right, rect.bottom - c)
        out.lineTo(rect.right - c, rect.bottom)
        out.lineTo(rect.left + c, rect.bottom)
        out.lineTo(rect.left, rect.bottom - c)
        out.lineTo(rect.left, rect.top + c)
        out.close()
    }

    private fun buildLeafPath(rect: RectF, big: Float, small: Float, out: Path) {
        radii[0] = big; radii[1] = big
        radii[2] = small; radii[3] = small
        radii[4] = big; radii[5] = big
        radii[6] = small; radii[7] = small
        out.reset()
        out.addRoundRect(rect, radii, Path.Direction.CW)
    }

    private fun chamferCut(rect: RectF, cornerRadiusPx: Float, density: Float): Float =
        cornerRadiusPx.coerceAtLeast(3.5f * density).coerceAtMost(min(rect.width(), rect.height()) * 0.30f)

    private fun clampedRadius(rect: RectF, cornerRadiusPx: Float): Float =
        cornerRadiusPx.coerceIn(0f, min(rect.width(), rect.height()) * 0.5f)

    private fun scaleAlpha(argb: Int, alphaScale: Int): Int {
        if (alphaScale >= 255) return argb
        val a = (((argb ushr 24) and 0xFF) * alphaScale) / 255
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private fun shadeKeycapBase(argb: Int, isDarkTheme: Boolean): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val factor = if (isDarkTheme) 0.48f else 0.74f
        val nr = (r * factor).roundToInt().coerceIn(0, 255)
        val ng = (g * factor).roundToInt().coerceIn(0, 255)
        val nb = (b * factor).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (nr shl 16) or (ng shl 8) or nb
    }
}
