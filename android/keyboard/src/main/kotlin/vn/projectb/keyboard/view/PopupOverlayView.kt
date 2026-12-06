package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import vn.projectb.keyboard.layout.PopupLayout
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/**
 * Lớp phủ trên cả thanh trên cùng và bàn phím, vẽ bảng ô nổi (bảng nhấn giữ, chọn màu da, thao tác mục bộ nhớ tạm).
 * Bảng nhấn giữ do [KeyboardView] điều khiển (ngón vẫn thuộc về bàn phím) nên lớp phủ không nhận chạm; bảng
 * [showModal] thì tự nhận chạm: chạm một ô để chọn, chạm ngoài để đóng.
 */
class PopupOverlayView(context: Context) : View(context) {
    private var layout: PopupLayout? = null
    private var offsetX = 0f
    private var offsetY = 0f
    private var selected = -1
    private var onPick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val bigText = 22f * density
    private val smallText = 15f * density
    private val gap = 2f * density
    private var radius = theme.cornerRadiusDp * density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val here = IntArray(2)
    private val there = IntArray(2)

    val isShowing: Boolean get() = layout != null

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        radius = newTheme.cornerRadiusDp * density
        textPaint.typeface = FontCatalog.typeface(context, newTheme.fontId)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Cha (FrameLayout gốc của IME) là WRAP_CONTENT nên đo lượt đầu bằng AT_MOST: dùng getDefaultSize sẽ nở hết
        // màn hình và kéo cả cửa sổ IME theo. Chỉ nhận kích thước khi cha đã chốt EXACTLY ở lượt đo MATCH_PARENT.
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        setMeasuredDimension(w, h)
    }

    @VisibleForTesting
    internal val labels: List<String>? get() = layout?.labels

    /** Như chạm vào ô [index] của bảng [showModal]. */
    @VisibleForTesting
    internal fun pick(index: Int) {
        val pick = onPick ?: return
        hide()
        pick(index)
    }

    /** Gốc toạ độ của [view] trong hệ toạ độ của lớp phủ. */
    fun offsetOf(view: View): PointF {
        getLocationInWindow(here)
        view.getLocationInWindow(there)
        return PointF((there[0] - here[0]).toFloat(), (there[1] - here[1]).toFloat())
    }

    /** [layout] tính theo hệ toạ độ có gốc ở ([offsetX], [offsetY]) của lớp phủ. */
    fun show(layout: PopupLayout, offsetX: Float, offsetY: Float, selected: Int) {
        this.layout = layout
        this.offsetX = offsetX
        this.offsetY = offsetY
        this.selected = selected
        onPick = null
        invalidate()
    }

    fun select(index: Int) {
        if (selected == index) return
        selected = index
        invalidate()
    }

    fun showModal(layout: PopupLayout, offsetX: Float, offsetY: Float, onPick: (Int) -> Unit) {
        show(layout, offsetX, offsetY, selected = -1)
        this.onPick = onPick
    }

    fun hide() {
        if (layout == null) return
        layout = null
        onPick = null
        selected = -1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        rect.set(offsetX + l.left - gap, offsetY + l.top - gap, offsetX + l.left + l.width + gap, offsetY + l.top + l.height + gap)
        fill.color = theme.divider
        canvas.drawRoundRect(rect, radius, radius, fill)
        for (i in l.labels.indices) {
            val cell = l.cell(i)
            rect.set(offsetX + cell.left + gap, offsetY + cell.top + gap, offsetX + cell.right - gap, offsetY + cell.bottom - gap)
            fill.color = if (i == selected) theme.popupAccent else theme.popupBg
            canvas.drawRoundRect(rect, radius, radius, fill)
            val label = l.labels[i]
            textPaint.color = if (i == selected) VectorIcons.contrastOn(theme.popupAccent) else theme.popupText
            // Nhãn chữ (Ghim, Xoá) dài hơn một ký tự nên nhỏ hơn để vừa ô.
            textPaint.textSize = if (label.codePointCount(0, label.length) > 2) smallText else bigText
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pick = onPick ?: return false
        val l = layout ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val x = event.x - offsetX
                val y = event.y - offsetY
                val inside = x >= l.left && x < l.left + l.width && y >= l.top && y < l.top + l.height
                val index = if (inside) l.indexAt(x, y) else -1
                hide()
                if (index >= 0) pick(index)
            }
            MotionEvent.ACTION_CANCEL -> hide()
        }
        return true
    }
}
