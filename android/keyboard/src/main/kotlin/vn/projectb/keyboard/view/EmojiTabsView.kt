package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.R
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

sealed interface EmojiTab {
    val icon: String
    @get:DrawableRes
    val iconRes: Int
    val description: String

    data object Recent : EmojiTab {
        override val icon = "🕘"
        override val iconRes = R.drawable.ic_kb_clock
        override val description = "Dùng gần đây"
    }

    data class Group(val group: EmojiGroup) : EmojiTab {
        override val icon get() = group.icon
        override val iconRes get() = when (group) {
            EmojiGroup.SMILEYS -> R.drawable.ic_kb_smile
            EmojiGroup.PEOPLE -> R.drawable.ic_kb_hand
            EmojiGroup.ANIMALS -> R.drawable.ic_kb_leaf
            EmojiGroup.FOOD -> R.drawable.ic_kb_coffee
            EmojiGroup.TRAVEL -> R.drawable.ic_kb_car
            EmojiGroup.ACTIVITIES -> R.drawable.ic_kb_trophy
            EmojiGroup.OBJECTS -> R.drawable.ic_kb_bulb
            EmojiGroup.SYMBOLS -> R.drawable.ic_kb_hash
            EmojiGroup.FLAGS -> R.drawable.ic_kb_flag
        }
        override val description get() = group.label
    }

    data object Faces : EmojiTab {
        override val icon = ":-)"
        override val iconRes = R.drawable.ic_kb_kaomoji
        override val description = "Mặt chữ"
    }

    companion object {
        val ALL: List<EmojiTab> = listOf(Recent) + EmojiGroup.entries.map(::Group) + Faces
    }
}

/** Hàng biểu tượng vector SVG các nhóm phía trên lưới emoji; nhóm đang mở chỉ đổi sang màu nhấn (không kẻ gạch chân). */
class EmojiTabsView(context: Context) : View(context) {
    fun interface Listener {
        fun onTabSelected(tab: EmojiTab)
    }

    var listener: Listener? = null

    var selected: EmojiTab = EmojiTab.Recent
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val tabs = EmojiTab.ALL
    private val density = resources.displayMetrics.density
    private val barHeight = (TAB_HEIGHT_DP * density).toInt()
    private val iconSize = 18f * density
    private var theme = ResolvedKeyboardTheme.default(context)
    private var normalIcons: List<Drawable?> = emptyList()
    private var selectedIcons: List<Drawable?> = emptyList()

    private val accessibility = CellAccessibility(this, ::cells) { listener?.onTabSelected(tabs[it]) }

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
        normalIcons = tabs.map { VectorIcons.loadTinted(context, it.iconRes, theme.text, alpha = 140) }
        selectedIcons = tabs.map { VectorIcons.loadTinted(context, it.iconRes, theme.accent, alpha = 255) }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(barHeight, heightMeasureSpec))
    }

    private fun cellWidth(): Float = width / tabs.size.toFloat()

    override fun onDraw(canvas: Canvas) {
        // Không tô nền riêng để lớp phủ panelScrim của EmojiPanelView xuyên qua liền mạch; tab active chỉ đổi màu.
        val cell = cellWidth()
        val cy = height / 2f
        for ((i, tab) in tabs.withIndex()) {
            val drawable = if (tab == selected) selectedIcons.getOrNull(i) else normalIcons.getOrNull(i)
            drawable?.let { VectorIcons.drawCentered(canvas, it, i * cell + cell / 2f, cy, iconSize) }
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
