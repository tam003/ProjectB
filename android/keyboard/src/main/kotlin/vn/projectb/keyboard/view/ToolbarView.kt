package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.R
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** [ready] = false: tính năng của mốc sau, bấm chỉ báo "sắp có". */
enum class ToolbarButton(val icon: String, val description: String, val ready: Boolean) {
    EMOJI("😊", "Biểu tượng cảm xúc", true),
    CLIPBOARD("📋", "Bộ nhớ tạm", true),
    STICKER("GIF", "Sticker và GIF", true),
    THEME("🎨", "Giao diện", false),
    EDIT("⌶", "Sửa văn bản", true),
    ONE_HANDED("🤏", "Bàn phím một tay", true),
    SETTINGS("⚙", "Cài đặt", true),
}

/** Thanh công cụ thay chỗ thanh gợi ý khi không có gì để gợi ý. */
class ToolbarView(context: Context) : View(context) {
    fun interface Listener {
        fun onToolbarButton(button: ToolbarButton)
    }

    var listener: Listener? = null

    val haptics = KeyHaptics(this)

    private val buttons = ToolbarButton.entries
    private var pressed = -1

    private val density = resources.displayMetrics.density
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private var theme = ResolvedKeyboardTheme.default(context)
    private val iconSize = 20f * density
    private val wordSize = 13f * density
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint()

    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::cells) { index -> listener?.onToolbarButton(buttons[index]) }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(barHeight, heightMeasureSpec))
    }

    private fun cellWidth(): Float = width / buttons.size.toFloat()

    private fun indexAt(x: Float): Int = if (width <= 0) -1 else (x / cellWidth()).toInt().coerceIn(0, buttons.lastIndex)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.topBarBg)
        val cell = cellWidth()
        for ((i, button) in buttons.withIndex()) {
            val left = i * cell
            if (i == pressed) {
                fill.color = theme.pressed
                canvas.drawRect(left, 0f, left + cell, height.toFloat(), fill)
            }
            // "GIF" là chữ, không phải emoji: nhỏ hơn và đậm để cân với các biểu tượng.
            val word = button.icon.length > 2
            iconPaint.textSize = if (word) wordSize else iconSize
            iconPaint.typeface = if (word) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            iconPaint.color = theme.topBarText
            iconPaint.alpha = if (button.ready) 255 else 110
            val baseline = height / 2f - (iconPaint.descent() + iconPaint.ascent()) / 2
            canvas.drawText(button.icon, left + cell / 2, baseline, iconPaint)
        }
    }

    // Chọn khi thả tay trong cùng ô đã chạm, như thanh gợi ý.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = indexAt(event.x)
                if (pressed >= 0) haptics.tap()
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (pressed >= 0 && !inPressed(event)) clearPressed()
            MotionEvent.ACTION_UP -> {
                val picked = if (pressed >= 0 && inPressed(event)) buttons[pressed] else null
                clearPressed()
                picked?.let { listener?.onToolbarButton(it) }
            }
            MotionEvent.ACTION_CANCEL -> clearPressed()
        }
        return true
    }

    private fun inPressed(event: MotionEvent): Boolean =
        event.y >= 0f && event.y < height && event.x >= 0f && event.x < width && indexAt(event.x) == pressed

    private fun clearPressed() {
        if (pressed < 0) return
        pressed = -1
        invalidate()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val cell = cellWidth()
        return buttons.mapIndexed { i, button ->
            val bounds = Rect((i * cell).toInt(), 0, ((i + 1) * cell).toInt(), height)
            val description = if (button.ready) button.description else "${button.description} (sắp có)"
            CellAccessibility.Cell(i, bounds, description)
        }
    }
}
