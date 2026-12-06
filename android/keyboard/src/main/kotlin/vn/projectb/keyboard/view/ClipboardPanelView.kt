package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.projectb.data.ClipboardItem
import vn.projectb.keyboard.R
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Bảng bộ nhớ tạm thay chỗ vùng phím: chạm để dán, nhấn giữ để ghim/xoá. */
class ClipboardPanelView(context: Context, private val overlay: PopupOverlayView) : LinearLayout(context) {
    interface Listener {
        fun onPaste(text: String)

        fun onPin(id: Long, pinned: Boolean)

        fun onDelete(id: Long)

        fun onClearUnpinned()

        fun onAlphabet()

        fun onBackspace()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private val adapter = RowAdapter()

    private val titleView = TextView(context).apply {
        text = "Bộ nhớ tạm"
        gravity = Gravity.CENTER_VERTICAL
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding((HEADER_DP * density).toInt() / 3, 0, 0, 0)
    }

    @VisibleForTesting
    internal val list = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = this@ClipboardPanelView.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        val pad = (24 * density).toInt()
        setPadding(pad, 0, pad, 0)
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val clearButton = button("Xoá hết", "Xoá các mục chưa ghim", 14f) { listener?.onClearUnpinned() }

    @VisibleForTesting
    internal val alphabetButton = button("ABC", "Về bàn phím chữ", 15f) { listener?.onAlphabet() }

    @VisibleForTesting
    internal val backspaceButton = ImageView(context).apply {
        contentDescription = "Xoá"
        scaleType = ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        setOnClickListener { listener?.onBackspace() }
    }

    init {
        orientation = VERTICAL
        val pad = (6 * density).toInt()
        val headerHeight = (HEADER_DP * density).toInt()
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, 0, pad, 0)
            addView(titleView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(clearButton, LayoutParams(LayoutParams.WRAP_CONTENT, (28 * density).toInt()))
        }
        clearButton.setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, headerHeight))
        list.setPadding(pad, pad / 2, pad, pad / 2)
        list.clipToPadding = false
        val middle = FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(message, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(pad, pad / 2, pad, pad)
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
        applyThemeVisuals(theme)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        if (newTheme == theme) return
        theme = newTheme
        applyThemeVisuals(newTheme)
        adapter.notifyDataSetChanged()
    }

    // Tách khỏi setTheme để init tô màu ban đầu còn setTheme bỏ qua được lần gán trùng, tránh rebind danh sách vô ích.
    private fun applyThemeVisuals(t: ResolvedKeyboardTheme) {
        setBackgroundColor(t.panelScrim)
        titleView.setTextColor(t.text)
        message.setTextColor(t.text)
        val r = VectorIcons.CORNER_DP * density
        clearButton.setTextColor(t.accent)
        clearButton.background = null
        alphabetButton.setTextColor(t.functionText)
        alphabetButton.background = VectorIcons.roundedBg(t.effectiveFunctionKeyFill, r)
        backspaceButton.background = VectorIcons.roundedBg(t.effectiveFunctionKeyFill, r)
        VectorIcons.applyTo(backspaceButton, R.drawable.ic_kb_backspace, t.functionText)
    }

    fun setItems(items: List<ClipboardItem>) {
        adapter.items = items
    }

    /** Hiện [text] thay cho danh sách (bộ nhớ tạm tắt, máy chưa mở khoá, chưa có gì); null để hiện lại danh sách. */
    fun showMessage(text: String?) {
        message.text = text.orEmpty()
        message.visibility = if (text == null) View.GONE else View.VISIBLE
        list.visibility = if (text == null) View.VISIBLE else View.GONE
    }

    private fun showActions(row: View, item: ClipboardItem): Boolean {
        val labels = listOf(if (item.pinned) "Bỏ ghim" else "Ghim", "Xoá")
        val origin = overlay.offsetOf(this)
        val at = overlay.offsetOf(row)
        val left = at.x - origin.x
        val top = at.y - origin.y
        // Bảng hiện giữa hàng, ngay trên hàng được giữ.
        val center = left + row.width / 2f
        val popup = PopupLayout(
            labels,
            KeyBounds(center - 1f, top, center + 1f, top + row.height),
            cellWidth = ACTION_DP * density,
            cellHeight = popupCellHeight,
            areaWidth = width.toFloat(),
            minTop = -origin.y,
            maxColumns = labels.size,
        )
        overlay.showModal(popup, origin.x, origin.y) { index ->
            if (index == 0) listener?.onPin(item.id, !item.pinned) else listener?.onDelete(item.id)
        }
        return true
    }

    private fun button(label: String, description: String, sizeSp: Float, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setOnClickListener { onClick() }
    }

    private inner class RowAdapter : RecyclerView.Adapter<RowAdapter.Holder>() {
        inner class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

        var items: List<ClipboardItem> = emptyList()
            // Danh sách đổi theo từng lần chép, ngắn (tối đa vài trăm mục): vẽ lại cả danh sách là đủ.
            @SuppressLint("NotifyDataSetChanged")
            set(value) {
                field = value
                notifyDataSetChanged()
            }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val pad = (12 * density).toInt()
            val vGap = (3 * density).toInt()
            val view = TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = vGap
                    bottomMargin = vGap
                }
                minHeight = (ROW_DP * density).toInt()
                gravity = Gravity.CENTER_VERTICAL
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(pad, pad / 2, pad, pad / 2)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }
            val holder = Holder(view)
            view.setOnClickListener { holder.item()?.let { listener?.onPaste(it.text) } }
            view.setOnLongClickListener { v -> holder.item()?.let { showActions(v, it) } ?: false }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.text.text = item.text
            holder.text.contentDescription = if (item.pinned) "Đã ghim: ${item.text}" else item.text
            VectorIcons.setStartIcon(
                view = holder.text,
                resId = if (item.pinned) R.drawable.ic_kb_pin else null,
                sizePx = (15 * density).toInt(),
                color = theme.accent,
                paddingPx = (8 * density).toInt(),
            )
            holder.text.setTextColor(theme.text)
            holder.text.background = VectorIcons.roundedBg(theme.effectiveKeyFill, VectorIcons.CORNER_DP * density)
        }

        private fun Holder.item(): ClipboardItem? = items.getOrNull(bindingAdapterPosition)
    }

    private companion object {
        const val HEADER_DP = 36f
        const val BAR_DP = 44f
        const val ROW_DP = 48f
        const val ACTION_DP = 96f
    }
}
