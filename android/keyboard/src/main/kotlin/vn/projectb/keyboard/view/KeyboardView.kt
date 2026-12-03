package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.KeyboardGeometry
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.PlacedKey

class KeyboardView(context: Context) : View(context) {
    interface Listener {
        fun onKey(key: KeySpec)

        /** Trả về true nếu đã xử lý nhấn giữ; khi đó thả tay sẽ không gõ phím nữa. */
        fun onKeyLongPress(key: KeySpec): Boolean
    }

    data class State(
        val layout: LayoutSpec,
        val uppercase: Boolean,
        val shiftMode: ShiftState.Mode,
        val spaceLabel: String,
        val enterLabel: String,
    )

    private data class Palette(
        val background: Int,
        val key: Int,
        val functionKey: Int,
        val pressed: Int,
        val text: Int,
        val accent: Int,
    )

    var listener: Listener? = null

    private var state: State? = null
    private var geometry: KeyboardGeometry? = null
    private var pressedKey: PlacedKey? = null
    private var pressedPointerId = -1
    private var longPressConsumed = false

    private val density = resources.displayMetrics.density
    private val rowHeight = 54f * density
    private val gap = 3f * density
    private val radius = 6f * density
    private val palette = if (isNightMode()) DARK else LIGHT
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    private val longPress = Runnable { onLongPressTimeout() }
    private val repeat = object : Runnable {
        override fun run() {
            val key = pressedKey ?: return
            listener?.onKey(key.spec)
            postDelayed(this, REPEAT_INTERVAL_MS)
        }
    }

    fun setState(newState: State) {
        val layoutChanged = state?.layout != newState.layout
        state = newState
        if (layoutChanged) {
            geometry = null
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        val height = (rows * rowHeight).roundToInt() + paddingTop + paddingBottom
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        geometry = null
    }

    private fun currentGeometry(): KeyboardGeometry? {
        val layout = state?.layout ?: return null
        if (width == 0) return null
        return geometry ?: KeyboardGeometry(layout, width.toFloat(), rowHeight).also { geometry = it }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val s = state ?: return
        val g = currentGeometry() ?: return
        for (key in g.keys) {
            val b = key.bounds
            rect.set(b.left + gap, b.top + gap, b.right - gap, b.bottom - gap)
            keyPaint.color = fillFor(key, s)
            canvas.drawRoundRect(rect, radius, radius, keyPaint)
            drawLabel(canvas, labelFor(key.spec, s), key.spec)
        }
    }

    private fun fillFor(key: PlacedKey, s: State): Int = when {
        key === pressedKey -> palette.pressed
        key.spec.code == KeyCode.SHIFT && s.shiftMode != ShiftState.Mode.OFF -> palette.accent
        key.spec.code == KeyCode.CHAR || key.spec.code == KeyCode.SPACE -> palette.key
        else -> palette.functionKey
    }

    private fun drawLabel(canvas: Canvas, label: String, spec: KeySpec) {
        textPaint.color = palette.text
        val big = spec.code == KeyCode.CHAR && label.length == 1
        textPaint.textSize = (if (big) 22f else 15f) * density
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }

    private fun labelFor(spec: KeySpec, s: State): String = when (spec.code) {
        KeyCode.CHAR -> spec.label.orEmpty().let { if (s.uppercase) it.uppercase() else it }
        KeyCode.SHIFT -> if (s.shiftMode == ShiftState.Mode.LOCKED) "⇪" else "⇧"
        KeyCode.BACKSPACE -> "⌫"
        KeyCode.ENTER -> s.enterLabel
        KeyCode.SPACE -> s.spaceLabel
        KeyCode.SYMBOLS -> "?123"
        KeyCode.SYMBOLS_SHIFT -> "=\\<"
        KeyCode.ALPHABET -> "ABC"
        KeyCode.LANGUAGE -> "🌐"
    }

    // Gõ khi thả tay (để còn huỷ được), riêng phím xoá chạy ngay khi chạm và lặp lại khi giữ.
    // Ngón thứ hai chạm xuống thì phím của ngón trước được gõ luôn, để gõ nhanh hai ngón không mất chữ.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                releasePressed(fire = true)
                val index = event.actionIndex
                currentGeometry()?.keyAt(event.getX(index), event.getY(index))?.let { press(it, event.getPointerId(index)) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == pressedPointerId) releasePressed(fire = true)
            }
            MotionEvent.ACTION_CANCEL -> releasePressed(fire = false)
        }
        return true
    }

    private fun press(key: PlacedKey, pointerId: Int) {
        pressedKey = key
        pressedPointerId = pointerId
        longPressConsumed = false
        if (key.spec.code == KeyCode.BACKSPACE) {
            listener?.onKey(key.spec)
            postDelayed(repeat, LONG_PRESS_MS)
        } else {
            postDelayed(longPress, LONG_PRESS_MS)
        }
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        invalidate()
    }

    private fun releasePressed(fire: Boolean) {
        val key = pressedKey ?: return
        removeCallbacks(longPress)
        removeCallbacks(repeat)
        pressedKey = null
        pressedPointerId = -1
        if (fire && !longPressConsumed && key.spec.code != KeyCode.BACKSPACE) listener?.onKey(key.spec)
        invalidate()
    }

    private fun onLongPressTimeout() {
        val key = pressedKey ?: return
        longPressConsumed = listener?.onKeyLongPress(key.spec) == true
    }

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private companion object {
        const val LONG_PRESS_MS = 400L
        const val REPEAT_INTERVAL_MS = 50L

        val LIGHT = Palette(
            background = 0xFFE8EAED.toInt(),
            key = 0xFFFFFFFF.toInt(),
            functionKey = 0xFFC7CBD1.toInt(),
            pressed = 0xFFB0B5BC.toInt(),
            text = 0xFF202124.toInt(),
            accent = 0xFF8AB4F8.toInt(),
        )

        val DARK = Palette(
            background = 0xFF202124.toInt(),
            key = 0xFF3C4043.toInt(),
            functionKey = 0xFF2D2F31.toInt(),
            pressed = 0xFF5F6368.toInt(),
            text = 0xFFE8EAED.toInt(),
            accent = 0xFF1A73E8.toInt(),
        )
    }
}
