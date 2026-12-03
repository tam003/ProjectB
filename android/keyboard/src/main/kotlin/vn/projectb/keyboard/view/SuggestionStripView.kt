package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt
import vn.projectb.suggest.Suggestion

/** Thanh gợi ý 3 ô phía trên bàn phím. Không có gợi ý thì để trống (thanh công cụ thuộc M2b). */
class SuggestionStripView(context: Context) : View(context) {
    fun interface Listener {
        fun onSuggestionPicked(suggestion: Suggestion)
    }

    var listener: Listener? = null

    private var slots: List<Suggestion?> = SuggestionSlots.arrange(emptyList())
    private var pressedSlot = -1

    private val density = resources.displayMetrics.density
    private val stripHeight = (40f * density).roundToInt()
    private val padding = 8f * density
    private val palette = KeyboardPalette.of(context)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 16f * density
    }
    private val boldPaint = TextPaint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD }
    private val fillPaint = Paint()

    fun setSuggestions(suggestions: List<Suggestion>) {
        val arranged = SuggestionSlots.arrange(suggestions)
        if (arranged == slots) return
        slots = arranged
        pressedSlot = -1
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), stripHeight)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val slotWidth = width / SuggestionSlots.COUNT.toFloat()
        for (i in slots.indices) {
            val left = i * slotWidth
            if (i == pressedSlot) {
                fillPaint.color = palette.pressed
                canvas.drawRect(left, 0f, left + slotWidth, height.toFloat(), fillPaint)
            }
            if (i > 0) {
                fillPaint.color = palette.functionKey
                canvas.drawRect(left - density / 2, height * 0.25f, left + density / 2, height * 0.75f, fillPaint)
            }
            val text = slots[i]?.text ?: continue
            val paint = if (i == MIDDLE) boldPaint else textPaint
            paint.color = palette.text
            val label = TextUtils.ellipsize(text, paint, slotWidth - 2 * padding, TextUtils.TruncateAt.END).toString()
            val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2
            canvas.drawText(label, left + slotWidth / 2, baseline, paint)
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
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val outside = event.y < 0f || event.y >= height || SuggestionSlots.slotAt(event.x, width) != pressedSlot
                if (pressedSlot >= 0 && outside) clearPressed()
            }
            MotionEvent.ACTION_UP -> {
                val picked = slots.getOrNull(pressedSlot)
                clearPressed()
                picked?.let { listener?.onSuggestionPicked(it) }
            }
            MotionEvent.ACTION_CANCEL -> clearPressed()
        }
        return true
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
