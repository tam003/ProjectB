package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

sealed interface EmojiTab {
    val icon: String
    val description: String

    data object Recent : EmojiTab {
        override val icon = "🕘"
        override val description = "Dùng gần đây"
    }

    data class Group(val group: EmojiGroup) : EmojiTab {
        override val icon get() = group.icon
        override val description get() = group.label
    }

    data object Faces : EmojiTab {
        override val icon = ":-)"
        override val description = "Mặt chữ"
    }

    companion object {
        val ALL: List<EmojiTab> = listOf(Recent) + EmojiGroup.entries.map(::Group) + Faces
    }
}

/** Hàng biểu tượng nhóm phía trên lưới emoji; nhóm đang mở có gạch dưới. */
class EmojiTabsView(context: Context) : View(context) {
    fun interface Listener {
        fun onTabSelected(tab: EmojiTab)
    }

    var listener: Listener? = null

    var selected: EmojiTab = EmojiTab.Recent
        set(value) {
            field = value
            invalidate()
        }

    private val tabs = EmojiTab.ALL
    private val density = resources.displayMetrics.density
    private val barHeight = (TAB_HEIGHT_DP * density).toInt()
    private var theme = ResolvedKeyboardTheme.default(context)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
    }
    private val fill = Paint()

    private val accessibility = CellAccessibility(this, ::cells) { listener?.onTabSelected(tabs[it]) }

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

    private fun cellWidth(): Float = width / tabs.size.toFloat()

    override fun onDraw(canvas: Canvas) {
        // Không tô nền riêng để lớp phủ panelScrim của EmojiPanelView xuyên qua liền mạch.
        val cell = cellWidth()
        for ((i, tab) in tabs.withIndex()) {
            val center = i * cell + cell / 2
            iconPaint.color = theme.text
            iconPaint.alpha = if (tab == selected) 255 else 150
            val baseline = height / 2f - (iconPaint.descent() + iconPaint.ascent()) / 2
            canvas.drawText(tab.icon, center, baseline, iconPaint)
            if (tab == selected) {
                fill.color = theme.accent
                canvas.drawRect(i * cell, height - 2 * density, (i + 1) * cell, height.toFloat(), fill)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP && width > 0 &&
            event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()
        ) {
            val index = (event.x / cellWidth()).toInt().coerceIn(0, tabs.lastIndex)
            listener?.onTabSelected(tabs[index])
        }
        return true
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val cell = cellWidth()
        return tabs.mapIndexed { i, tab ->
            CellAccessibility.Cell(i, Rect((i * cell).toInt(), 0, ((i + 1) * cell).toInt(), height), tab.description)
        }
    }

    private companion object {
        const val TAB_HEIGHT_DP = 40f
    }
}
