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
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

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
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, inset, out ->
                    buildChamferPath(rect, (cut - inset * 0.5f).coerceAtLeast(0f), out)
                }
                0f
            }

            KeyShape.LEAF -> {
                val big = min(bounds.width(), bounds.height()) * 0.44f
                val small = (2.5f * density).coerceAtMost(big * 0.25f)
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, inset, out ->
                    buildLeafPath(rect, (big - inset).coerceAtLeast(0f), (small - inset).coerceAtLeast(0f), out)
                }
                0f
            }

            KeyShape.SQUIRCLE -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildSquirclePath(rect, cornerRadiusPx, out)
                }
                0f
            }

            KeyShape.CORNER_BRACKET -> {
                drawCornerBracketKey(
                    canvas = canvas,
                    bounds = bounds,
                    cornerRadiusPx = cornerRadiusPx,
                    fillColor = fillColor,
                    borderEnabled = borderEnabled,
                    borderColor = borderColor,
                    fallbackStrokeColor = fallbackStrokeColor,
                    borderWidthPx = effectiveBorder,
                    isPressed = isPressed,
                    isAccentFill = isAccentFill,
                    density = density,
                    alphaScale = safeAlpha,
                )
                0f
            }

            KeyShape.DOUBLE_BORDER -> {
                drawDoubleBorderKey(
                    canvas = canvas,
                    bounds = bounds,
                    cornerRadiusPx = cornerRadiusPx,
                    fillColor = fillColor,
                    borderEnabled = borderEnabled,
                    borderColor = borderColor,
                    fallbackStrokeColor = fallbackStrokeColor,
                    borderWidthPx = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    isAccentFill = isAccentFill,
                    density = density,
                    alphaScale = safeAlpha,
                )
                0f
            }

            KeyShape.NEON -> {
                drawNeonKey(
                    canvas = canvas,
                    bounds = bounds,
                    cornerRadiusPx = cornerRadiusPx,
                    fillColor = fillColor,
                    borderEnabled = borderEnabled,
                    borderColor = borderColor,
                    fallbackStrokeColor = fallbackStrokeColor,
                    borderWidthPx = effectiveBorder,
                    isPressed = isPressed,
                    isAccentFill = isAccentFill,
                    density = density,
                    alphaScale = safeAlpha,
                )
                0f
            }

            KeyShape.TYPEWRITER -> {
                drawTypewriterKey(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    borderEnabled = borderEnabled,
                    borderColor = borderColor,
                    fallbackStrokeColor = fallbackStrokeColor,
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

            KeyShape.HEXAGON -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildHexagonPath(rect, out)
                }
                0f
            }

            KeyShape.DIAMOND -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildDiamondPath(rect, out)
                }
                0f
            }

            KeyShape.ARCH -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, inset, out ->
                    val topR = (min(rect.width() * 0.5f, rect.height() * 0.54f) - inset * 0.4f).coerceAtLeast(0f)
                    val botR = ((3.5f * density).coerceAtMost(min(rect.width(), rect.height()) * 0.18f) - inset * 0.4f).coerceAtLeast(0f)
                    buildArchPath(rect, topR, botR, out)
                }
                0f
            }

            KeyShape.CLOUD -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildCloudPath(rect, out)
                }
                0f
            }

            KeyShape.CAT_EAR -> {
                val earH = min(bounds.height() * 0.21f, 8.5f * density)
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildCatEarPath(rect, density, out)
                }
                earH * 0.30f
            }

            KeyShape.HEART -> {
                drawPathShape(
                    canvas = canvas,
                    bounds = bounds,
                    fillColor = fillColor,
                    drawBorder = borderEnabled && !isAccentFill,
                    borderColor = borderColor,
                    borderWidth = effectiveBorder,
                    drawShadow = drawShadow,
                    shadowOffset = shadowOffset,
                    scaledShadow = scaledShadow,
                    alphaScale = safeAlpha,
                ) { rect, _, out ->
                    buildHeartPath(rect, out)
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

    private inline fun drawPathShape(
        canvas: Canvas,
        bounds: RectF,
        fillColor: Int,
        drawBorder: Boolean,
        borderColor: Int,
        borderWidth: Float,
        drawShadow: Boolean,
        shadowOffset: Float,
        scaledShadow: Int,
        alphaScale: Int,
        build: (rect: RectF, inset: Float, out: Path) -> Unit,
    ) {
        if (drawShadow) {
            auxRect.set(bounds.left, bounds.top + shadowOffset, bounds.right, bounds.bottom + shadowOffset)
            build(auxRect, 0f, path)
            shadowPaint.color = scaledShadow shl 24
            canvas.drawPath(path, shadowPaint)
        }
        build(bounds, 0f, path)
        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        canvas.drawPath(path, fillPaint)
        if (drawBorder) {
            val inset = borderWidth * 0.5f
            if (bounds.width() > inset * 2f && bounds.height() > inset * 2f) {
                borderRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
                build(borderRect, inset, path)
                borderPaint.color = scaleAlpha(borderColor, alphaScale)
                borderPaint.strokeWidth = borderWidth
                canvas.drawPath(path, borderPaint)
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

        // Dải phản sáng mờ ở nửa trên tạo hiệu ứng nền kính mờ, cắt theo đúng bo góc của phím.
        path.reset()
        path.addRoundRect(bounds, r, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        val sheenAlpha = ((if (isDarkTheme) 0x16 else 0x2E) * alphaScale / 255).coerceIn(0, 255)
        sheenPaint.color = (sheenAlpha shl 24) or 0x00FFFFFF
        auxRect.set(bounds.left, bounds.top, bounds.right, bounds.top + bounds.height() * 0.44f)
        canvas.drawRect(auxRect, sheenPaint)
        val rimAlpha = ((if (isDarkTheme) 0x42 else 0x80) * alphaScale / 255).coerceIn(0, 255)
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

    private fun drawCornerBracketKey(
        canvas: Canvas,
        bounds: RectF,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        fallbackStrokeColor: Int,
        borderWidthPx: Float,
        isPressed: Boolean,
        isAccentFill: Boolean,
        density: Float,
        alphaScale: Int,
    ) {
        val r = clampedRadius(bounds, cornerRadiusPx.coerceAtMost(6f * density))
        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        if (((fillPaint.color ushr 24) and 0xFF) > 0) {
            canvas.drawRoundRect(bounds, r, r, fillPaint)
        }
        if (isPressed || isAccentFill) return

        val strokeW = borderWidthPx.coerceAtLeast(1.1f * density)
        val inset = strokeW * 0.6f
        val l = bounds.left + inset
        val t = bounds.top + inset
        val ri = bounds.right - inset
        val b = bounds.bottom - inset
        if (ri <= l || b <= t) return

        val leg = min(min(ri - l, b - t) * 0.30f, 8.5f * density)
        path.reset()
        // Góc trên-trái.
        path.moveTo(l, t + leg); path.lineTo(l, t); path.lineTo(l + leg, t)
        // Góc trên-phải.
        path.moveTo(ri - leg, t); path.lineTo(ri, t); path.lineTo(ri, t + leg)
        // Góc dưới-phải.
        path.moveTo(ri, b - leg); path.lineTo(ri, b); path.lineTo(ri - leg, b)
        // Góc dưới-trái.
        path.moveTo(l + leg, b); path.lineTo(l, b); path.lineTo(l, b - leg)

        borderPaint.color = scaleAlpha(if (borderEnabled) borderColor else fallbackStrokeColor, alphaScale)
        borderPaint.strokeWidth = strokeW
        canvas.drawPath(path, borderPaint)
    }

    private fun drawDoubleBorderKey(
        canvas: Canvas,
        bounds: RectF,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        fallbackStrokeColor: Int,
        borderWidthPx: Float,
        drawShadow: Boolean,
        shadowOffset: Float,
        scaledShadow: Int,
        isAccentFill: Boolean,
        density: Float,
        alphaScale: Int,
    ) {
        val r = clampedRadius(bounds, cornerRadiusPx)
        val strokeColor = if (borderEnabled) borderColor else fallbackStrokeColor
        drawRoundShape(canvas, bounds, r, fillColor, !isAccentFill, strokeColor, borderWidthPx, drawShadow, shadowOffset, scaledShadow, alphaScale)
        if (isAccentFill) return

        val minSide = min(bounds.width(), bounds.height())
        if (minSide < 12f * density) return
        val innerW = (borderWidthPx * 0.7f).coerceAtLeast(0.65f * density)
        val gap = (borderWidthPx + 2.1f * density).coerceAtMost(minSide * 0.20f)
        borderRect.set(bounds.left + gap, bounds.top + gap, bounds.right - gap, bounds.bottom - gap)
        if (borderRect.width() <= 2f || borderRect.height() <= 2f) return
        borderPaint.color = scaleAlpha(scaleAlpha(strokeColor, 185), alphaScale)
        borderPaint.strokeWidth = innerW
        canvas.drawRoundRect(borderRect, (r - gap * 0.7f).coerceAtLeast(0f), (r - gap * 0.7f).coerceAtLeast(0f), borderPaint)
    }

    private fun drawNeonKey(
        canvas: Canvas,
        bounds: RectF,
        cornerRadiusPx: Float,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        fallbackStrokeColor: Int,
        borderWidthPx: Float,
        isPressed: Boolean,
        isAccentFill: Boolean,
        density: Float,
        alphaScale: Int,
    ) {
        val strokeW = borderWidthPx.coerceAtLeast(1.0f * density)
        val glowInset = (strokeW * 1.15f).coerceAtMost(min(bounds.width(), bounds.height()) * 0.14f)
        borderRect.set(
            bounds.left + glowInset,
            bounds.top + glowInset,
            bounds.right - glowInset,
            bounds.bottom - glowInset,
        )
        val r = clampedRadius(borderRect, cornerRadiusPx)
        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        canvas.drawRoundRect(borderRect, r, r, fillPaint)
        if (isAccentFill) return

        val coreColor = if (borderEnabled) borderColor else fallbackStrokeColor
        val rgb = coreColor and 0x00FFFFFF
        val baseA = (((coreColor ushr 24) and 0xFF) * alphaScale) / 255
        if (baseA <= 0) return

        // Vẽ hào quang 3 lớp không cần BlurMaskFilter để giữ hiệu năng 60fps trên mọi GPU.
        val outerMult = if (isPressed) 0.28f else 0.17f
        val midMult = if (isPressed) 0.52f else 0.36f
        borderPaint.color = ((baseA * outerMult).roundToInt().coerceIn(0, 255) shl 24) or rgb
        borderPaint.strokeWidth = strokeW * 3.1f
        canvas.drawRoundRect(borderRect, r, r, borderPaint)

        borderPaint.color = ((baseA * midMult).roundToInt().coerceIn(0, 255) shl 24) or rgb
        borderPaint.strokeWidth = strokeW * 1.9f
        canvas.drawRoundRect(borderRect, r, r, borderPaint)

        borderPaint.color = (baseA shl 24) or rgb
        borderPaint.strokeWidth = strokeW
        canvas.drawRoundRect(borderRect, r, r, borderPaint)

        val coreSpecA = (baseA * 0.45f).roundToInt().coerceIn(0, 255)
        borderPaint.color = (coreSpecA shl 24) or 0x00FFFFFF
        borderPaint.strokeWidth = (strokeW * 0.42f).coerceAtLeast(0.5f * density)
        canvas.drawRoundRect(borderRect, r, r, borderPaint)
    }

    private fun drawTypewriterKey(
        canvas: Canvas,
        bounds: RectF,
        fillColor: Int,
        borderEnabled: Boolean,
        borderColor: Int,
        fallbackStrokeColor: Int,
        borderWidthPx: Float,
        drawShadow: Boolean,
        shadowOffset: Float,
        scaledShadow: Int,
        isAccentFill: Boolean,
        isDarkTheme: Boolean,
        density: Float,
        alphaScale: Int,
    ) {
        resolveCircleBounds(bounds, faceRect)
        val r = min(faceRect.width(), faceRect.height()) * 0.5f
        if (drawShadow) {
            auxRect.set(faceRect.left, faceRect.top + shadowOffset * 1.3f, faceRect.right, faceRect.bottom + shadowOffset * 1.3f)
            shadowPaint.color = scaledShadow shl 24
            canvas.drawRoundRect(auxRect, r, r, shadowPaint)
        }
        fillPaint.color = scaleAlpha(fillColor, alphaScale)
        canvas.drawRoundRect(faceRect, r, r, fillPaint)
        if (isAccentFill) return

        val rimColor = if (borderEnabled) borderColor else fallbackStrokeColor
        val outerW = borderWidthPx.coerceAtLeast(1.35f * density)
        val inset = outerW * 0.5f
        borderRect.set(faceRect.left + inset, faceRect.top + inset, faceRect.right - inset, faceRect.bottom - inset)
        val outerR = (r - inset).coerceAtLeast(0f)
        borderPaint.color = scaleAlpha(rimColor, alphaScale)
        borderPaint.strokeWidth = outerW
        canvas.drawRoundRect(borderRect, outerR, outerR, borderPaint)

        val minSide = min(faceRect.width(), faceRect.height())
        if (minSide >= 16f * density) {
            val innerGap = (outerW + 1.5f * density).coerceAtMost(minSide * 0.22f)
            borderRect.set(faceRect.left + innerGap, faceRect.top + innerGap, faceRect.right - innerGap, faceRect.bottom - innerGap)
            val innerR = (r - innerGap).coerceAtLeast(0f)
            val specColor = if (isDarkTheme) 0x48FFFFFF else 0x55111318
            borderPaint.color = scaleAlpha(specColor, alphaScale)
            borderPaint.strokeWidth = (0.7f * density).coerceAtLeast(0.8f)
            canvas.drawRoundRect(borderRect, innerR, innerR, borderPaint)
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

    private fun buildArchPath(rect: RectF, topR: Float, botR: Float, out: Path) {
        radii[0] = topR; radii[1] = topR
        radii[2] = topR; radii[3] = topR
        radii[4] = botR; radii[5] = botR
        radii[6] = botR; radii[7] = botR
        out.reset()
        out.addRoundRect(rect, radii, Path.Direction.CW)
    }

    private fun buildSquirclePath(rect: RectF, cornerRadiusPx: Float, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val minSide = min(r - l, b - t)
        val span = (cornerRadiusPx * 1.45f).coerceIn(minSide * 0.24f, minSide * 0.48f)
        // Tay cầm ngắn hơn cung tròn chuẩn giúp vai góc chuyển tiếp mượt kiểu super-ellipse.
        val handle = span * 0.20f
        out.reset()
        out.moveTo(l + span, t)
        out.lineTo(r - span, t)
        out.cubicTo(r - handle, t, r, t + handle, r, t + span)
        out.lineTo(r, b - span)
        out.cubicTo(r, b - handle, r - handle, b, r - span, b)
        out.lineTo(l + span, b)
        out.cubicTo(l + handle, b, l, b - handle, l, b - span)
        out.lineTo(l, t + span)
        out.cubicTo(l, t + handle, l + handle, t, l + span, t)
        out.close()
    }

    private fun buildHexagonPath(rect: RectF, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = r - l
        val h = b - t
        val cy = (t + b) * 0.5f
        val cutX = min(w * 0.22f, h * 0.26f)
        val sm = min(cutX, h * 0.25f) * 0.16f
        out.reset()
        out.moveTo(l + cutX + sm, t)
        out.lineTo(r - cutX - sm, t)
        out.quadTo(r - cutX, t, r - cutX + sm * 0.7f, t + sm)
        out.lineTo(r - sm * 0.5f, cy - sm)
        out.quadTo(r, cy, r - sm * 0.5f, cy + sm)
        out.lineTo(r - cutX + sm * 0.7f, b - sm)
        out.quadTo(r - cutX, b, r - cutX - sm, b)
        out.lineTo(l + cutX + sm, b)
        out.quadTo(l + cutX, b, l + cutX - sm * 0.7f, b - sm)
        out.lineTo(l + sm * 0.5f, cy + sm)
        out.quadTo(l, cy, l + sm * 0.5f, cy - sm)
        out.lineTo(l + cutX - sm * 0.7f, t + sm)
        out.quadTo(l + cutX, t, l + cutX + sm, t)
        out.close()
    }

    private fun buildDiamondPath(rect: RectF, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = r - l
        val h = b - t
        val cx = (l + r) * 0.5f
        val cy = (t + b) * 0.5f
        out.reset()
        if (w > h * 1.35f) {
            // Phím rộng (Space/Shift/Enter) giữ thân ngang với 2 đầu nhọn cân đối để dễ đọc nhãn.
            val tip = min(h * 0.36f, w * 0.16f)
            out.moveTo(l + tip, t)
            out.lineTo(r - tip, t)
            out.lineTo(r, cy)
            out.lineTo(r - tip, b)
            out.lineTo(l + tip, b)
            out.lineTo(l, cy)
            out.close()
        } else {
            // Phình nhẹ 4 cạnh để chữ rộng như W/M/Ă vẫn nằm gọn trong hình thoi.
            val bx = w * 0.16f
            val by = h * 0.16f
            out.moveTo(cx, t)
            out.quadTo(r - bx, t + by, r, cy)
            out.quadTo(r - bx, b - by, cx, b)
            out.quadTo(l + bx, b - by, l, cy)
            out.quadTo(l + bx, t + by, cx, t)
            out.close()
        }
    }

    private fun buildCloudPath(rect: RectF, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = r - l
        val h = b - t
        out.reset()
        val padY = h * 0.13f
        val padX = min(w * 0.10f, h * 0.14f)
        val il = l + padX
        val ir = r - padX
        val it = t + padY
        val ib = b - padY * 0.78f
        val topLobes = if (w > h * 1.45f) (w / h).roundToInt().coerceIn(3, 6) else 2
        val botLobes = if (w > h * 1.45f) topLobes else 2
        val topStep = (ir - il) / topLobes
        val botStep = (ir - il) / botLobes
        val topLift = padY * 1.35f
        val botDrop = padY * 0.95f

        out.moveTo(il, it)
        for (i in 0 until topLobes) {
            val sx = il + i * topStep
            val ex = sx + topStep
            val peak = if (topLobes == 2 && i == 0) topLift * 1.05f else topLift
            out.cubicTo(sx + topStep * 0.18f, it - peak, ex - topStep * 0.18f, it - peak, ex, it)
        }
        // Phồng cạnh phải.
        out.cubicTo(r + padX * 0.15f, it + (ib - it) * 0.15f, r + padX * 0.15f, ib - (ib - it) * 0.15f, ir, ib)
        for (i in botLobes - 1 downTo 0) {
            val ex = il + i * botStep
            val sx = ex + botStep
            out.cubicTo(sx - botStep * 0.18f, ib + botDrop, ex + botStep * 0.18f, ib + botDrop, ex, ib)
        }
        // Phồng cạnh trái.
        out.cubicTo(l - padX * 0.15f, ib - (ib - it) * 0.15f, l - padX * 0.15f, it + (ib - it) * 0.15f, il, it)
        out.close()
    }

    private fun buildCatEarPath(rect: RectF, density: Float, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = r - l
        val h = b - t
        val earH = min(h * 0.21f, 8.5f * density)
        val bodyTop = t + earH
        val bodyH = (b - bodyTop).coerceAtLeast(1f)
        val br = min(w * 0.30f, bodyH * 0.34f)
        val earBasePad = (w * 0.05f).coerceAtMost(3f * density)
        val earW = min(w * 0.31f, h * 0.38f)
        val lEarStart = l + earBasePad
        val lEarEnd = lEarStart + earW
        val lEarPeakX = lEarStart + earW * 0.32f
        val rEarEnd = r - earBasePad
        val rEarStart = rEarEnd - earW
        val rEarPeakX = rEarEnd - earW * 0.32f

        out.reset()
        out.moveTo(l, bodyTop + br * 0.7f)
        out.quadTo(l, bodyTop + earH * 0.15f, lEarStart, bodyTop)
        // Tai trái bo mềm ở đỉnh.
        out.lineTo(lEarPeakX - earW * 0.08f, t + earH * 0.18f)
        out.quadTo(lEarPeakX, t - earH * 0.06f, lEarPeakX + earW * 0.14f, t + earH * 0.18f)
        out.lineTo(lEarEnd, bodyTop)
        // Trán giữa 2 tai.
        out.lineTo(rEarStart, bodyTop)
        // Tai phải đối xứng.
        out.lineTo(rEarPeakX - earW * 0.14f, t + earH * 0.18f)
        out.quadTo(rEarPeakX, t - earH * 0.06f, rEarPeakX + earW * 0.08f, t + earH * 0.18f)
        out.lineTo(rEarEnd, bodyTop)
        out.quadTo(r, bodyTop + earH * 0.15f, r, bodyTop + br * 0.7f)
        // Thân bo tròn.
        out.lineTo(r, b - br)
        out.quadTo(r, b, r - br, b)
        out.lineTo(l + br, b)
        out.quadTo(l, b, l, b - br)
        out.close()
    }

    private fun buildHeartPath(rect: RectF, out: Path) {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = r - l
        val h = b - t
        val cx = (l + r) * 0.5f
        out.reset()
        if (w > h * 1.45f) {
            // Phím rộng giữ thân viên thuốc kèm lõm tim nhỏ ở giữa để không bị méo khi kéo dài.
            val capR = min(w * 0.25f, h * 0.48f)
            val dip = h * 0.16f
            val dipSpan = min(h * 0.55f, w * 0.22f)
            out.moveTo(l + capR, t)
            out.lineTo(cx - dipSpan, t)
            out.cubicTo(cx - dipSpan * 0.35f, t, cx - dipSpan * 0.15f, t + dip, cx, t + dip)
            out.cubicTo(cx + dipSpan * 0.15f, t + dip, cx + dipSpan * 0.35f, t, cx + dipSpan, t)
            out.lineTo(r - capR, t)
            out.cubicTo(r, t, r, b, r - capR, b)
            out.lineTo(l + capR, b)
            out.cubicTo(l, b, l, t, l + capR, t)
            out.close()
        } else {
            val cleftY = t + h * 0.21f
            out.moveTo(cx, cleftY)
            // Thùy phải rộng để giữ trọn chữ cái tiếng Việt có dấu ở tâm phím.
            out.cubicTo(cx + w * 0.10f, t - h * 0.04f, r + w * 0.02f, t + h * 0.02f, r, t + h * 0.35f)
            out.cubicTo(r, t + h * 0.68f, cx + w * 0.22f, b - h * 0.08f, cx, b)
            // Thùy trái đối xứng.
            out.cubicTo(cx - w * 0.22f, b - h * 0.08f, l, t + h * 0.68f, l, t + h * 0.35f)
            out.cubicTo(l - w * 0.02f, t + h * 0.02f, cx - w * 0.10f, t - h * 0.04f, cx, cleftY)
            out.close()
        }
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
