package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyShape
import vn.projectb.keyboard.effect.KeyEffectEngine
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/**
 * Lớp phủ vẽ hiệu ứng gõ phím (gợn sóng, sao, tim, tuyết, phím sáng, viền RGB) và bong bóng phóng to ký tự.
 * Không nhận sự kiện chạm và không tự phóng kích thước khi đo bằng `AT_MOST` để không làm nở cửa sổ IME.
 */
class EffectOverlayView(context: Context) : View(context) {
    /** Nguồn thời gian trả `Long` nguyên thủy để `onDraw` không tạo boxing `java.lang.Long` mỗi khung hình. */
    fun interface Clock {
        fun uptimeMillis(): Long
    }

    @VisibleForTesting
    internal val engine = KeyEffectEngine()

    @VisibleForTesting
    internal var clock: Clock = Clock(SystemClock::uptimeMillis)

    @VisibleForTesting
    internal val isPreviewShowing: Boolean get() = previewLabel != null

    @VisibleForTesting
    internal val previewTypefaceForTest get() = previewTextPaint.typeface

    @VisibleForTesting
    internal val isPausedForTest: Boolean get() = paused

    @VisibleForTesting
    internal var scheduledAnimationFrameCountForTest: Int = 0
        private set

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private var effect = KeyEffectType.NONE
    private var cornerRadius = theme.cornerRadiusDp * density
    private val rippleStrokePx = 2f * density
    private val glowStrokePx = 2.5f * density
    private val rgbStrokePx = 3f * density
    private val previewGapPx = 4f * density
    private val previewMinWidthPx = 44f * density
    private val previewMinHeightPx = 48f * density
    private val previewBoundPadPx = 2f * density
    private val previewBorderPx = 1f * density

    private val effectPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = rgbStrokePx
    }
    private val previewBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val previewBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = previewBorderPx
    }
    private val previewTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = FontCatalog.typeface(context, theme.fontId)
    }
    private val rect = RectF()
    private val starPath = buildStarPath()
    private val heartPath = buildHeartPath()
    private val sakuraPath = buildSakuraPetalPath()
    private val maplePath = buildMapleLeafPath()
    private val sparklePath = buildSparklePath()
    private val shaderMatrix = Matrix()
    private val auroraShader = LinearGradient(
        0f, 0f, 1f, 0f,
        intArrayOf(
            0x005EEAD4,
            0xAA5EEAD4.toInt(),
            0xCC38BDF8.toInt(),
            0xAAA78BFA.toInt(),
            0x00A78BFA,
        ),
        floatArrayOf(0f, 0.25f, 0.50f, 0.78f, 1f),
        Shader.TileMode.CLAMP,
    )
    private var rgbShader: SweepGradient? = null
    private val here = IntArray(2)
    private val there = IntArray(2)

    private val starPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val heartPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val snowPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val sakuraPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val maplePalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val fireflyPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val sparklePalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val bubblePalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val rainPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val goldDustPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val auroraPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)
    private val meteorPalette = IntArray(KeyEffectEngine.PALETTE_SIZE)

    private var previewLabel: String? = null
    private var previewKeyLeft = 0f
    private var previewKeyTop = 0f
    private var previewKeyRight = 0f
    private var previewKeyBottom = 0f
    private var aggregatedVisible = true
    private var paused = false

    init {
        refreshPalettes(theme)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Cha (FrameLayout gốc của IME) đo lượt đầu bằng AT_MOST: chỉ nhận kích thước khi cha đã chốt EXACTLY.
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        setMeasuredDimension(w, h)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false

    /** Gốc toạ độ của [view] trong hệ toạ độ của lớp phủ này. */
    fun offsetOf(view: View): PointF {
        getLocationInWindow(here)
        view.getLocationInWindow(there)
        return PointF((there[0] - here[0]).toFloat(), (there[1] - here[1]).toFloat())
    }

    fun setTheme(theme: ResolvedKeyboardTheme) {
        this.theme = theme
        cornerRadius = theme.cornerRadiusDp * density
        previewTextPaint.typeface = FontCatalog.typeface(context, theme.fontId)
        refreshPalettes(theme)
        invalidate()
    }

    fun setEffect(effect: KeyEffectType) {
        if (this.effect == effect) return
        this.effect = effect
        if (effect == KeyEffectType.NONE) {
            clearEffects()
        } else {
            invalidate()
        }
    }

    fun triggerKeyEffect(
        cx: Float,
        cy: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        if (effect == KeyEffectType.NONE) return
        engine.onKeyPress(effect, cx, cy, left, top, right, bottom, clock.uptimeMillis())
        invalidate()
    }

    fun showKeyPreview(
        label: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        if (label.isEmpty()) {
            hideKeyPreview()
            return
        }
        previewLabel = label
        previewKeyLeft = left
        previewKeyTop = top
        previewKeyRight = right
        previewKeyBottom = bottom
        invalidate()
    }

    fun hideKeyPreview() {
        if (previewLabel == null) return
        previewLabel = null
        invalidate()
    }

    fun clearEffects() {
        engine.clear()
        invalidate()
    }

    /** Tạm dừng/tiếp tục vòng lặp khung hình theo vòng đời cửa sổ IME để tránh vẽ ngầm khi ẩn. */
    fun setPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        if (value) {
            clearEffects()
            hideKeyPreview()
        } else if (effect == KeyEffectType.RGB_BORDER) {
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Tạo sẵn SweepGradient tại đây khi đổi kích thước để onDraw chỉ xoay Matrix, không cấp phát Shader.
        rgbShader = if (w > 0 && h > 0) {
            SweepGradient(w * 0.5f, h * 0.5f, RGB_BORDER_COLORS, null)
        } else {
            null
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        aggregatedVisible = isVisible
        if (!isVisible) {
            clearEffects()
            hideKeyPreview()
        } else if (!paused && effect == KeyEffectType.RGB_BORDER) {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        clearEffects()
        hideKeyPreview()
        super.onDetachedFromWindow()
    }

    override fun postInvalidateOnAnimation() {
        scheduledAnimationFrameCountForTest++
        super.postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val nowMs = clock.uptimeMillis()
        val keepAnimating = engine.step(effect, nowMs)

        drawGlows(canvas)
        drawRipples(canvas)
        drawParticles(canvas)
        if (effect == KeyEffectType.RGB_BORDER) {
            drawRgbBorder(canvas)
        }
        drawKeyPreview(canvas)

        // Chỉ hẹn khung hình kế tiếp khi view gắn cửa sổ, hiển thị toàn phần, không tạm dừng và còn hoạt ảnh để tránh hao pin ngầm.
        if (!paused && isAttachedToWindow && isShown && aggregatedVisible && windowVisibility == View.VISIBLE && keepAnimating) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawGlows(canvas: Canvas) {
        for (i in engine.glows.indices) {
            val g = engine.glows[i]
            if (!g.active) continue
            val t = (g.ageMs / g.lifeMs).coerceIn(0f, 1f)
            val fade = 1f - t
            rect.set(g.left, g.top, g.right, g.bottom)
            val glowRadius = when (theme.keyShape) {
                KeyShape.PILL, KeyShape.CIRCLE, KeyShape.TYPEWRITER -> minOf(rect.width(), rect.height()) * 0.5f
                else -> cornerRadius
            }

            if (g.kind == KeyEffectType.AURORA_SILK) {
                val w = rect.width().coerceAtLeast(1f)
                val bandW = w * 1.45f
                val sweepX = rect.left - bandW * 0.65f + (w + bandW * 0.90f) * t
                val softFade = sin(t * PI).toFloat().coerceIn(0f, 1f)
                shaderMatrix.setScale(bandW, 1f)
                shaderMatrix.postTranslate(sweepX, rect.top)
                auroraShader.setLocalMatrix(shaderMatrix)
                effectPaint.shader = auroraShader
                effectPaint.style = Paint.Style.FILL
                effectPaint.alpha = (softFade * 76f).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(rect, glowRadius, glowRadius, effectPaint)

                effectPaint.style = Paint.Style.STROKE
                effectPaint.strokeWidth = 1.6f * density
                effectPaint.alpha = (softFade * 155f).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(rect, glowRadius, glowRadius, effectPaint)
                effectPaint.shader = null
                effectPaint.alpha = 255
                continue
            }

            effectPaint.style = Paint.Style.FILL
            effectPaint.color = theme.accent
            effectPaint.alpha = (fade * 80f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, glowRadius, glowRadius, effectPaint)

            effectPaint.style = Paint.Style.STROKE
            effectPaint.strokeWidth = glowStrokePx
            effectPaint.alpha = (fade * 220f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, glowRadius, glowRadius, effectPaint)
        }
    }

    private fun drawRipples(canvas: Canvas) {
        for (i in engine.ripples.indices) {
            val r = engine.ripples[i]
            if (!r.active) continue
            val t = (r.ageMs / r.lifeMs).coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t) * (if (r.kind == KeyEffectType.INK_BLOOM) (1f - t) else 1f)
            val radius = r.maxRadius * eased
            val fade = 1f - t

            if (r.kind == KeyEffectType.INK_BLOOM) {
                effectPaint.color = theme.accent
                if (!r.secondary) {
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.alpha = (fade * fade * 34f).toInt().coerceIn(0, 255)
                    canvas.drawCircle(r.cx, r.cy, radius * 0.92f, effectPaint)
                }
                effectPaint.style = Paint.Style.STROKE
                effectPaint.strokeWidth = ((if (r.secondary) 1.0f else 1.55f) * density * (1f - 0.45f * t)).coerceAtLeast(0.75f)
                effectPaint.alpha = (fade * (if (r.secondary) 92f else 128f)).toInt().coerceIn(0, 255)
                canvas.drawCircle(r.cx, r.cy, radius, effectPaint)
                continue
            }

            effectPaint.color = theme.accent
            effectPaint.style = Paint.Style.FILL
            effectPaint.alpha = (fade * 64f).toInt().coerceIn(0, 255)
            canvas.drawCircle(r.cx, r.cy, radius, effectPaint)

            effectPaint.style = Paint.Style.STROKE
            effectPaint.strokeWidth = rippleStrokePx
            effectPaint.alpha = (fade * 170f).toInt().coerceIn(0, 255)
            canvas.drawCircle(r.cx, r.cy, radius, effectPaint)
        }
    }

    private fun drawParticles(canvas: Canvas) {
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active) continue
            val t = (p.ageMs / p.lifeMs).coerceIn(0f, 1f)
            val alpha = ((1f - t) * 235f).toInt().coerceIn(0, 255)
            if (alpha <= 0) continue

            val colorIdx = p.colorIndex.coerceIn(0, KeyEffectEngine.PALETTE_SIZE - 1)
            when (p.kind) {
                KeyEffectType.STAR -> {
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = starPalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size, p.size)
                    canvas.drawPath(starPath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.HEART -> {
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = heartPalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size, p.size)
                    canvas.drawPath(heartPath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.SNOW -> {
                    effectPaint.style = Paint.Style.STROKE
                    effectPaint.strokeCap = Paint.Cap.ROUND
                    effectPaint.strokeWidth = (p.size * 0.25f).coerceAtLeast(1.5f * density)
                    effectPaint.color = snowPalette[colorIdx]
                    effectPaint.alpha = alpha
                    val r = p.size
                    val halfR = r * 0.5f
                    val sin60R = r * SIN_60
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.drawLine(-r, 0f, r, 0f, effectPaint)
                    canvas.drawLine(-halfR, -sin60R, halfR, sin60R, effectPaint)
                    canvas.drawLine(-halfR, sin60R, halfR, -sin60R, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.SAKURA -> {
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = sakuraPalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size, p.size)
                    canvas.drawPath(sakuraPath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.MAPLE_LEAF -> {
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = maplePalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size, p.size)
                    canvas.drawPath(maplePath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.FIREFLY -> {
                    val pulse = (0.55f + 0.45f * sin(t * PI * 3.0).toFloat()).coerceIn(0.25f, 1f)
                    val baseColor = fireflyPalette[colorIdx]
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = baseColor
                    effectPaint.alpha = (alpha * 0.34f * pulse).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size * 1.45f, effectPaint)
                    effectPaint.color = 0xFFFFFFE0.toInt()
                    effectPaint.alpha = (alpha * pulse).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size * 0.48f, effectPaint)
                }
                KeyEffectType.SPARKLE -> {
                    val twinkle = (0.35f + 0.85f * sin(t * PI).toFloat()).coerceIn(0.2f, 1.2f)
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = sparklePalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size * twinkle, p.size * twinkle)
                    canvas.drawPath(sparklePath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.BUBBLE -> {
                    val r = p.size * (0.85f + 0.35f * t)
                    effectPaint.color = bubblePalette[colorIdx]
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.alpha = (alpha * 0.22f).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, r, effectPaint)
                    effectPaint.style = Paint.Style.STROKE
                    effectPaint.strokeWidth = (1.3f * density).coerceAtLeast(1f)
                    effectPaint.alpha = (alpha * 0.88f).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, r, effectPaint)
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = 0xFFFFFFFF.toInt()
                    effectPaint.alpha = (alpha * 0.85f).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x - r * 0.32f, p.y - r * 0.32f, (r * 0.24f).coerceAtLeast(1f), effectPaint)
                }
                KeyEffectType.RAIN -> {
                    effectPaint.style = Paint.Style.STROKE
                    effectPaint.strokeCap = Paint.Cap.ROUND
                    effectPaint.strokeWidth = (1.6f * density).coerceAtLeast(1.2f)
                    effectPaint.color = rainPalette[colorIdx]
                    effectPaint.alpha = alpha
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.drawLine(0f, -p.size * 0.6f, 0f, p.size * 0.6f, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.GOLD_DUST -> {
                    val twinkle = (0.42f + 0.58f * sin(t * PI * 2.5).toFloat()).coerceIn(0.22f, 1f)
                    val col = goldDustPalette[colorIdx]
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = col
                    effectPaint.alpha = (alpha * 0.22f * twinkle).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size * 1.85f, effectPaint)
                    effectPaint.alpha = (alpha * 0.84f * twinkle).toInt().coerceIn(0, 255)
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    canvas.scale(p.size * 0.95f, p.size * 0.95f)
                    canvas.drawPath(sparklePath, effectPaint)
                    canvas.restoreToCount(save)
                }
                KeyEffectType.AURORA_SILK -> {
                    val pulse = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = auroraPalette[colorIdx]
                    effectPaint.alpha = (alpha * 0.30f * pulse).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size * 1.9f, effectPaint)
                    effectPaint.color = 0xFFE6FFFA.toInt()
                    effectPaint.alpha = (alpha * 0.78f * pulse).toInt().coerceIn(0, 255)
                    canvas.drawCircle(p.x, p.y, p.size * 0.55f, effectPaint)
                }
                KeyEffectType.METEOR -> {
                    val tailLen = p.size * (0.65f + 0.55f * (1f - t))
                    val col = meteorPalette[colorIdx]
                    val save = canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.rotation)
                    effectPaint.style = Paint.Style.STROKE
                    effectPaint.strokeCap = Paint.Cap.ROUND
                    effectPaint.color = col
                    effectPaint.strokeWidth = (1.1f * density).coerceAtLeast(1f)
                    effectPaint.alpha = (alpha * 0.30f).toInt().coerceIn(0, 255)
                    canvas.drawLine(0f, 0f, tailLen, 0f, effectPaint)
                    effectPaint.strokeWidth = (1.6f * density).coerceAtLeast(1.2f)
                    effectPaint.alpha = (alpha * 0.74f).toInt().coerceIn(0, 255)
                    canvas.drawLine(0f, 0f, tailLen * 0.45f, 0f, effectPaint)
                    effectPaint.style = Paint.Style.FILL
                    effectPaint.color = 0xFFFFFFFF.toInt()
                    effectPaint.alpha = (alpha * 0.92f).toInt().coerceIn(0, 255)
                    canvas.drawCircle(0f, 0f, (1.45f * density).coerceAtLeast(1.2f), effectPaint)
                    canvas.restoreToCount(save)
                }
                else -> Unit
            }
        }
    }

    private fun drawRgbBorder(canvas: Canvas) {
        val shader = rgbShader ?: return
        if (width <= 0 || height <= 0) return
        shaderMatrix.setRotate(engine.rgbPhase, width * 0.5f, height * 0.5f)
        shader.setLocalMatrix(shaderMatrix)
        borderPaint.shader = shader
        val half = rgbStrokePx * 0.5f
        rect.set(half, half, width - half, height - half)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
    }

    private fun drawKeyPreview(canvas: Canvas) {
        val label = previewLabel ?: return
        if (width <= 0 || height <= 0) return
        val kw = (previewKeyRight - previewKeyLeft).coerceAtLeast(1f)
        val kh = (previewKeyBottom - previewKeyTop).coerceAtLeast(1f)
        val bubbleW = max(kw * 1.25f, previewMinWidthPx).coerceAtMost(width.toFloat())
        val bubbleH = max(kh * 1.15f, previewMinHeightPx).coerceAtMost(height.toFloat())

        val rawL = (previewKeyLeft + previewKeyRight) * 0.5f - bubbleW * 0.5f
        val rawT = previewKeyTop - previewGapPx - bubbleH
        val maxL = (width - previewBoundPadPx - bubbleW).coerceAtLeast(previewBoundPadPx)
        val maxT = (height - previewBoundPadPx - bubbleH).coerceAtLeast(previewBoundPadPx)
        // Kẹp gọn trong biên view để phím hàng trên cùng hoặc hai mép bên không bị cắt ra ngoài cửa sổ IME.
        val bubbleL = rawL.coerceIn(previewBoundPadPx, maxL)
        val bubbleT = rawT.coerceIn(previewBoundPadPx, maxT)

        rect.set(bubbleL, bubbleT, bubbleL + bubbleW, bubbleT + bubbleH)
        previewBgPaint.color = theme.popupBg
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, previewBgPaint)

        previewBorderPaint.color = theme.divider
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, previewBorderPaint)

        previewTextPaint.color = theme.popupText
        previewTextPaint.textSize = (bubbleH * 0.5f).coerceIn(22f * density, 32f * density)
        val baseline = rect.centerY() - (previewTextPaint.descent() + previewTextPaint.ascent()) * 0.5f
        canvas.drawText(label, rect.centerX(), baseline, previewTextPaint)
    }

    private fun refreshPalettes(t: ResolvedKeyboardTheme) {
        starPalette[0] = 0xFFFFD54F.toInt()
        starPalette[1] = 0xFFFFB300.toInt()
        starPalette[2] = t.accent
        starPalette[3] = 0xFFFFF176.toInt()
        starPalette[4] = t.popupAccent
        starPalette[5] = 0xFFFFCA28.toInt()

        heartPalette[0] = 0xFFFF5252.toInt()
        heartPalette[1] = 0xFFFF4081.toInt()
        heartPalette[2] = 0xFFE91E63.toInt()
        heartPalette[3] = 0xFFFF80AB.toInt()
        heartPalette[4] = t.accent
        heartPalette[5] = 0xFFFF6E40.toInt()

        snowPalette[0] = 0xFFE1F5FE.toInt()
        snowPalette[1] = 0xFFB3E5FC.toInt()
        snowPalette[2] = 0xFF81D4FA.toInt()
        snowPalette[3] = 0xFF4FC3F7.toInt()
        snowPalette[4] = 0xFFFFFFFF.toInt()
        snowPalette[5] = t.accent

        sakuraPalette[0] = 0xFFFFB7C5.toInt()
        sakuraPalette[1] = 0xFFFFD1DC.toInt()
        sakuraPalette[2] = 0xFFF48FB1.toInt()
        sakuraPalette[3] = 0xFFFFE4EC.toInt()
        sakuraPalette[4] = 0xFFEC407A.toInt()
        sakuraPalette[5] = 0xFFFFFFFF.toInt()

        maplePalette[0] = 0xFFDC2626.toInt()
        maplePalette[1] = 0xFFEA580C.toInt()
        maplePalette[2] = 0xFFF59E0B.toInt()
        maplePalette[3] = 0xFFB91C1C.toInt()
        maplePalette[4] = 0xFFFB923C.toInt()
        maplePalette[5] = 0xFFFBBF24.toInt()

        fireflyPalette[0] = 0xFFBEF264.toInt()
        fireflyPalette[1] = 0xFFFDE047.toInt()
        fireflyPalette[2] = 0xFFA3E635.toInt()
        fireflyPalette[3] = 0xFFFACC15.toInt()
        fireflyPalette[4] = 0xFF86EFAC.toInt()
        fireflyPalette[5] = 0xFFFDBA74.toInt()

        sparklePalette[0] = 0xFFFFFFFF.toInt()
        sparklePalette[1] = 0xFF7DD3FC.toInt()
        sparklePalette[2] = 0xFFC4B5FD.toInt()
        sparklePalette[3] = 0xFF67E8F9.toInt()
        sparklePalette[4] = t.accent
        sparklePalette[5] = 0xFFE0F2FE.toInt()

        bubblePalette[0] = 0xFF7DD3FC.toInt()
        bubblePalette[1] = 0xFF67E8F9.toInt()
        bubblePalette[2] = 0xFFE0F2FE.toInt()
        bubblePalette[3] = 0xFFA5F3FC.toInt()
        bubblePalette[4] = 0xFFC7D2FE.toInt()
        bubblePalette[5] = t.accent

        rainPalette[0] = 0xFF93C5FD.toInt()
        rainPalette[1] = 0xFFBAE6FD.toInt()
        rainPalette[2] = 0xFF60A5FA.toInt()
        rainPalette[3] = 0xFFE0F2FE.toInt()
        rainPalette[4] = 0xFFCBD5E1.toInt()
        rainPalette[5] = t.accent

        goldDustPalette[0] = 0xFFF7E3A3.toInt()
        goldDustPalette[1] = 0xFFE6C267.toInt()
        goldDustPalette[2] = 0xFFD6B25E.toInt()
        goldDustPalette[3] = 0xFFFFF6D6.toInt()
        goldDustPalette[4] = 0xFFC99D3D.toInt()
        goldDustPalette[5] = t.accent

        auroraPalette[0] = 0xFF5EEAD4.toInt()
        auroraPalette[1] = 0xFF38BDF8.toInt()
        auroraPalette[2] = 0xFFA78BFA.toInt()
        auroraPalette[3] = 0xFF99F6E4.toInt()
        auroraPalette[4] = 0xFFBAE6FD.toInt()
        auroraPalette[5] = t.accent

        meteorPalette[0] = 0xFFFFFFFF.toInt()
        meteorPalette[1] = 0xFFE0F2FE.toInt()
        meteorPalette[2] = 0xFFBAE6FD.toInt()
        meteorPalette[3] = 0xFFFDE68A.toInt()
        meteorPalette[4] = 0xFFC4B5FD.toInt()
        meteorPalette[5] = t.accent
    }

    private companion object {
        const val SIN_60 = 0.8660254f

        val RGB_BORDER_COLORS = intArrayOf(
            0xFFFF1744.toInt(),
            0xFFFF9100.toInt(),
            0xFFFFEA00.toInt(),
            0xFF00E676.toInt(),
            0xFF00B0FF.toInt(),
            0xFFD500F9.toInt(),
            0xFFFF1744.toInt(),
        )

        fun buildStarPath(): Path = Path().apply {
            val points = 5
            val total = points * 2
            val startAngle = -PI / 2.0
            for (i in 0 until total) {
                val r = if (i % 2 == 0) 1f else 0.42f
                val angle = startAngle + i * (PI / points)
                val x = (cos(angle) * r).toFloat()
                val y = (sin(angle) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        fun buildHeartPath(): Path = Path().apply {
            moveTo(0f, -0.35f)
            cubicTo(0.25f, -0.95f, 1.05f, -0.65f, 0.95f, -0.05f)
            cubicTo(0.88f, 0.40f, 0.35f, 0.72f, 0f, 0.98f)
            cubicTo(-0.35f, 0.72f, -0.88f, 0.40f, -0.95f, -0.05f)
            cubicTo(-1.05f, -0.65f, -0.25f, -0.95f, 0f, -0.35f)
            close()
        }

        /** Cánh hoa đào có khía chữ V nhỏ ở đầu cánh. */
        fun buildSakuraPetalPath(): Path = Path().apply {
            moveTo(0f, 0.92f)
            cubicTo(0.62f, 0.45f, 0.78f, -0.42f, 0.34f, -0.90f)
            lineTo(0f, -0.58f)
            lineTo(-0.34f, -0.90f)
            cubicTo(-0.78f, -0.42f, -0.62f, 0.45f, 0f, 0.92f)
            close()
        }

        /** Lá phong cách điệu 5 thuỳ cân xứng, vẽ sắc nét ở kích thước hạt nhỏ. */
        fun buildMapleLeafPath(): Path = Path().apply {
            moveTo(0f, -1.0f)
            lineTo(0.22f, -0.44f)
            lineTo(0.86f, -0.56f)
            lineTo(0.52f, -0.06f)
            lineTo(0.94f, 0.24f)
            lineTo(0.32f, 0.36f)
            lineTo(0.42f, 0.68f)
            lineTo(0.08f, 0.56f)
            lineTo(0.06f, 0.96f)
            lineTo(-0.06f, 0.96f)
            lineTo(-0.08f, 0.56f)
            lineTo(-0.42f, 0.68f)
            lineTo(-0.32f, 0.36f)
            lineTo(-0.94f, 0.24f)
            lineTo(-0.52f, -0.06f)
            lineTo(-0.86f, -0.56f)
            lineTo(-0.22f, -0.44f)
            close()
        }

        /** Tia sao lấp lánh 4 cánh lõm sắc nét. */
        fun buildSparklePath(): Path = Path().apply {
            moveTo(0f, -1.0f)
            quadTo(0.14f, -0.14f, 1.0f, 0f)
            quadTo(0.14f, 0.14f, 0f, 1.0f)
            quadTo(-0.14f, 0.14f, -1.0f, 0f)
            quadTo(-0.14f, -0.14f, 0f, -1.0f)
            close()
        }
    }
}
