package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.R
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.suggest.Suggestion

/** Thanh gợi ý 3 ô phía trên bàn phím. Không có gợi ý thì service cho thanh công cụ thay chỗ (xem [TopBarMode]). */
class SuggestionStripView(context: Context) : View(context) {
    fun interface Listener {
        fun onSuggestionPicked(suggestion: Suggestion)
    }

    var listener: Listener? = null

    val haptics = KeyHaptics(this)

    private var slots: List<Suggestion?> = SuggestionSlots.arrange(emptyList())
    private var labels: List<String?> = List(SuggestionSlots.COUNT) { null }
    private var pressedSlot = -1

    private val density = resources.displayMetrics.density
    private val stripHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private val padding = 8f * density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val labelSize = 16f * density

    // Không viết 16f * density trong apply: TextPaint có trường density riêng (mặc định 1) nên chữ chỉ còn 16px.
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = labelSize
        color = theme.topBarText
    }
    private val boldPaint = TextPaint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD }

    @get:VisibleForTesting
    internal val labelTextSize: Float get() = textPaint.textSize
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressRect = RectF()
    private val pressRadius = 6f * density
    private val pressInset = 4f * density

    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::cells) { slot -> slots.getOrNull(slot)?.let { listener?.onSuggestionPicked(it) } }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val slotWidth = width / SuggestionSlots.COUNT.toFloat()
        return slots.mapIndexedNotNull { i, suggestion ->
            suggestion?.let {
                CellAccessibility.Cell(i, Rect((i * slotWidth).toInt(), 0, ((i + 1) * slotWidth).toInt(), height), it.text)
            }
        }
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        val tf = FontCatalog.typeface(context, newTheme.fontId)
        textPaint.color = newTheme.topBarText
        textPaint.typeface = tf
        boldPaint.color = newTheme.accent
        boldPaint.typeface = Typeface.create(tf, Typeface.BOLD)
        updateLabels()
        invalidate()
    }

    fun setSuggestions(suggestions: List<Suggestion>) {
        val arranged = SuggestionSlots.arrange(suggestions)
        if (arranged == slots) return
        slots = arranged
        pressedSlot = -1
        updateLabels()
        invalidate()
        accessibility.invalidateRoot()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(stripHeight, heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateLabels()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.topBarBg)
        if (slots.all { it == null }) return
        val slotWidth = width / SuggestionSlots.COUNT.toFloat()
        val baseline = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2
        for (i in slots.indices) {
            val left = i * slotWidth
            if (i == pressedSlot) {
                fillPaint.color = theme.pressed
                pressRect.set(left + pressInset, pressInset, left + slotWidth - pressInset, height - pressInset)
                canvas.drawRoundRect(pressRect, pressRadius, pressRadius, fillPaint)
            }
            val label = labels[i] ?: continue
            canvas.drawText(label, left + slotWidth / 2, baseline, paintFor(i))
        }
    }

    // Chọn khi thả tay trong cùng ô đã chạm, để lướt ngón qua thanh không chọn nhầm.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val slot = SuggestionSlots.slotAt(event.x, width)
                if (slots.getOrNull(slot) != null) {
                    pressedSlot = slot
                    haptics.tap()
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedSlot >= 0 && !isInPressedSlot(event)) clearPressed()
            }
            MotionEvent.ACTION_UP -> {
                // ACTION_UP có thể tới mà không có ACTION_MOVE ở vị trí thả tay, nên phải xét lại ở đây.
                val picked = if (isInPressedSlot(event)) slots.getOrNull(pressedSlot) else null
                clearPressed()
                picked?.let { listener?.onSuggestionPicked(it) }
            }
            MotionEvent.ACTION_CANCEL -> clearPressed()
        }
        return true
    }

    private fun isInPressedSlot(event: MotionEvent): Boolean =
        SuggestionSlots.isInside(event.x, event.y, pressedSlot, width, height)

    private fun paintFor(slot: Int): TextPaint = if (slot == MIDDLE) boldPaint else textPaint

    // Cắt chữ sẵn khi gợi ý hoặc kích thước đổi, vì onDraw chạy lại mỗi lần nhấn/thả ô và không nên cấp phát.
    private fun updateLabels() {
        val available = width / SuggestionSlots.COUNT.toFloat() - 2 * padding
        labels = slots.mapIndexed { i, suggestion ->
            val text = suggestion?.text
            if (text == null || available <= 0f) {
                null
            } else {
                TextUtils.ellipsize(text, paintFor(i), available, TextUtils.TruncateAt.END).toString()
            }
        }
    }

    private fun clearPressed() {
        if (pressedSlot < 0) return
        pressedSlot = -1
        invalidate()
    }

    private companion object {
        const val MIDDLE = 1
    }
}
