package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.R
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** [ready] = false: tính năng của mốc sau, bấm chỉ báo "sắp có". */
enum class ToolbarButton(@DrawableRes val iconRes: Int, val description: String, val ready: Boolean) {
    EMOJI(R.drawable.ic_kb_smile, "Biểu tượng cảm xúc", true),
    CLIPBOARD(R.drawable.ic_kb_clipboard, "Bộ nhớ tạm", true),
    STICKER(R.drawable.ic_kb_gif, "Sticker và GIF", true),
    THEME(R.drawable.ic_kb_palette, "Giao diện", true),
    EDIT(R.drawable.ic_kb_cursor_edit, "Sửa văn bản", true),
    ONE_HANDED(R.drawable.ic_kb_one_handed, "Bàn phím một tay", true),
    SETTINGS(R.drawable.ic_kb_settings, "Cài đặt", true),
}

/** Thanh công cụ thay chỗ thanh gợi ý khi không có gì để gợi ý. */
class ToolbarView(context: Context) : View(context) {
    fun interface Listener {
        fun onToolbarButton(button: ToolbarButton)
    }

    var listener: Listener? = null

    /** Nút đang mở panel (nếu có): chỉ đổi màu sang `theme.accent`, không vẽ đường kẻ gạch chân. */
    var activeButton: ToolbarButton? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    val haptics = KeyHaptics(this)

    private val buttons = ToolbarButton.entries
    private var pressed = -1

    private val density = resources.displayMetrics.density
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private var theme = ResolvedKeyboardTheme.default(context)
    private val iconSize = 20f * density
    private val pressRadius = 6f * density
    private val pressInsetX = 4f * density
    private val pressInsetY = 4f * density
    private val pressRect = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var normalIcons: List<Drawable?> = emptyList()
    private var activeIcons: List<Drawable?> = emptyList()

    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::cells) { index -> listener?.onToolbarButton(buttons[index]) }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
        rebuildIcons()
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        rebuildIcons()
        invalidate()
    }

    private fun rebuildIcons() {
        // Nạp và tint sẵn khi đổi chủ đề để onDraw() không cấp phát Drawable mỗi khung hình.
        normalIcons = buttons.map { btn ->
            VectorIcons.loadTinted(context, btn.iconRes, theme.topBarText, if (btn.ready) 230 else 100)
        }
        activeIcons = buttons.map { btn ->
            VectorIcons.loadTinted(context, btn.iconRes, theme.accent, if (btn.ready) 255 else 110)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(barHeight, heightMeasureSpec))
    }

    private fun cellWidth(): Float = width / buttons.size.toFloat()

    private fun indexAt(x: Float): Int = if (width <= 0) -1 else (x / cellWidth()).toInt().coerceIn(0, buttons.lastIndex)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.topBarBg)
        val cell = cellWidth()
        val cy = height / 2f
        for ((i, button) in buttons.withIndex()) {
            val left = i * cell
            if (i == pressed) {
                fill.color = theme.pressed
                pressRect.set(left + pressInsetX, pressInsetY, left + cell - pressInsetX, height - pressInsetY)
                canvas.drawRoundRect(pressRect, pressRadius, pressRadius, fill)
            }
            val drawable = if (button == activeButton) activeIcons.getOrNull(i) else normalIcons.getOrNull(i)
            drawable?.let { VectorIcons.drawCentered(canvas, it, left + cell / 2f, cy, iconSize) }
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
