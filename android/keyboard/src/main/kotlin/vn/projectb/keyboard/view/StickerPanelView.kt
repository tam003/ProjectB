package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Animatable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import kotlinx.coroutines.Job
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Bảng sticker/GIF thay chỗ vùng phím: lưới ảnh, chạm để gửi (spec §4.1). */
class StickerPanelView(
    context: Context,
    private val thumbnails: ThumbnailCache,
    private val fileOf: (MediaItem) -> File,
) : LinearLayout(context) {
    interface Listener {
        fun onSendMedia(item: MediaItem)

        fun onMissingMedia(item: MediaItem)

        fun onOpenStickerSettings()

        fun onAlphabet()

        fun onBackspace()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val adapter = CellAdapter()
    private val layoutManager = GridLayoutManager(context, MIN_COLUMNS)

    private val titleView = TextView(context).apply {
        text = "Sticker và GIF"
        gravity = Gravity.CENTER_VERTICAL
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding((12 * density).toInt(), 0, 0, 0)
    }

    @VisibleForTesting
    internal val grid = RecyclerView(context).apply {
        layoutManager = this@StickerPanelView.layoutManager
        adapter = this@StickerPanelView.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        val pad = (24 * density).toInt()
        setPadding(pad, 0, pad, 0)
    }

    @VisibleForTesting
    internal val openAppButton = button("Mở app để nhập", "Mở app ProjectB để nhập sticker", 15f) { listener?.onOpenStickerSettings() }

    @VisibleForTesting
    internal val alphabetButton = button("ABC", "Về bàn phím chữ", 15f) { listener?.onAlphabet() }

    @VisibleForTesting
    internal val backspaceButton = button("⌫", "Xoá", 15f) { listener?.onBackspace() }

    private val emptyBox = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val pad = (12 * density).toInt()
        addView(openAppButton, LayoutParams(LayoutParams.WRAP_CONTENT, (BAR_DP * density).toInt()).apply { topMargin = pad })
        openAppButton.setPadding(pad * 2, 0, pad * 2, 0)
    }

    init {
        orientation = VERTICAL
        addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, (HEADER_DP * density).toInt()))
        val middle = FrameLayout(context).apply {
            addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(emptyBox, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
        applyThemeVisuals(theme)
        showMessage(null)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        if (newTheme == theme) return
        theme = newTheme
        applyThemeVisuals(newTheme)
        adapter.notifyDataSetChanged()
    }

    // Tách khỏi setTheme để init tô màu ban đầu còn setTheme có thể bỏ qua khi chủ đề không đổi, tránh nạp lại GIF đang chạy.
    private fun applyThemeVisuals(t: ResolvedKeyboardTheme) {
        setBackgroundColor(t.panelScrim)
        titleView.setTextColor(t.text)
        message.setTextColor(t.text)
        for (btn in listOf(openAppButton, alphabetButton, backspaceButton)) {
            btn.setTextColor(t.functionText)
            btn.setBackgroundColor(t.effectiveFunctionKeyFill)
        }
    }

    /** Kho trống thì hiện lời mời mở app để nhập. */
    fun showItems(items: List<MediaItem>) {
        adapter.items = items
        if (items.isEmpty()) {
            show(text = "Chưa có sticker nào", offerImport = true)
        } else {
            show(text = null, offerImport = false)
        }
    }

    /** Hiện [text] thay cho lưới (máy chưa mở khoá, đang mở kho); null để hiện lại lưới. */
    fun showMessage(text: String?) = show(text, offerImport = false)

    private fun show(text: String?, offerImport: Boolean) {
        message.text = text.orEmpty()
        emptyBox.visibility = if (text == null) View.GONE else View.VISIBLE
        openAppButton.visibility = if (offerImport) View.VISIBLE else View.GONE
        grid.visibility = if (text == null) View.VISIBLE else View.GONE
        // Khi lưới bị thay bằng thông báo (chưa mở khoá máy), dừng ảnh động để tránh chạy ngầm.
        animateGrid(text == null && isShown)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutManager.spanCount = columnsFor(w.toFloat(), density)
    }

    // Bảng bị ẩn (về bàn phím chữ) mà ảnh động vẫn chạy thì tốn pin vô ích.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        animateGrid(isVisible && grid.visibility == View.VISIBLE)
    }

    private fun animateGrid(running: Boolean) {
        for (i in 0 until grid.childCount) {
            (grid.getChildViewHolder(grid.getChildAt(i)) as? CellAdapter.Holder)?.animate(running)
        }
    }

    private fun button(label: String, description: String, sizeSp: Float, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setOnClickListener { onClick() }
    }

    private inner class CellAdapter : RecyclerView.Adapter<CellAdapter.Holder>() {
        inner class Holder(val cell: FrameLayout, val image: ImageView, val error: TextView) : RecyclerView.ViewHolder(cell) {
            var job: Job? = null
            var missing = false

            // So theo id chứ không theo vị trí: ô được tái dùng cho ảnh khác trước khi ảnh cũ giải mã xong.
            var boundId = -1L

            fun animate(running: Boolean) {
                val drawable = image.drawable as? Animatable ?: return
                if (running) drawable.start() else drawable.stop()
            }
        }

        var items: List<MediaItem> = emptyList()
            set(value) {
                val old = field
                field = value
                // So đồng bộ theo id và nội dung hiển thị (bỏ qua useCount/lastUsedAt) để khi chạm đẩy mục lên đầu
                // không nháy lại cả lưới hoặc làm gián đoạn ảnh động đang phát trên bộ đệm.
                val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                    override fun getOldListSize(): Int = old.size

                    override fun getNewListSize(): Int = value.size

                    override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                        old[oldItemPosition].id == value[newItemPosition].id

                    override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                        val oldItem = old[oldItemPosition]
                        val newItem = value[newItemPosition]
                        return oldItem.localPath == newItem.localPath && oldItem.kind == newItem.kind
                    }
                })
                diff.dispatchUpdatesTo(this)
            }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val pad = (CELL_PADDING_DP * density).toInt()
            // Ô vuông: cao bằng bề rộng cột.
            val cell = object : FrameLayout(parent.context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
            }
            cell.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val image = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(pad, pad, pad, pad)
            }
            val error = TextView(parent.context).apply {
                text = "⚠"
                gravity = Gravity.CENTER
                setTextColor(theme.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                visibility = View.GONE
            }
            cell.addView(image, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            cell.addView(error, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            val holder = Holder(cell, image, error)
            cell.setOnClickListener {
                val item = items.getOrNull(holder.bindingAdapterPosition) ?: return@setOnClickListener
                if (holder.missing) listener?.onMissingMedia(item) else listener?.onSendMedia(item)
            }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.job?.cancel()
            // Dừng ảnh động trước khi gỡ drawable phòng trường hợp gán lại tại chỗ (không qua recycle).
            holder.animate(false)
            holder.image.setImageDrawable(null)
            holder.error.setTextColor(theme.hint)
            holder.error.visibility = View.GONE
            holder.missing = false
            holder.boundId = item.id
            holder.cell.contentDescription = if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker"
            val size = (holder.cell.width.takeIf { it > 0 } ?: (CELL_DP * density).toInt())
            holder.job = thumbnails.load(item.id, fileOf(item), size) { drawable ->
                if (holder.boundId != item.id) return@load
                if (drawable == null) {
                    holder.missing = true
                    holder.error.visibility = View.VISIBLE
                } else {
                    holder.image.setImageDrawable(drawable)
                    holder.animate(holder.cell.isAttachedToWindow && grid.isShown)
                }
            }
        }

        override fun onViewRecycled(holder: Holder) {
            // Huỷ tác vụ giải mã còn dang dở và ngắt drawable để ô tái dùng không bị dính ảnh cũ.
            holder.job?.cancel()
            holder.job = null
            holder.boundId = -1L
            holder.animate(false)
            holder.image.setImageDrawable(null)
        }

        override fun onViewAttachedToWindow(holder: Holder) = holder.animate(grid.isShown)

        override fun onViewDetachedFromWindow(holder: Holder) = holder.animate(false)
    }

    companion object {
        const val MIN_COLUMNS = 4
        private const val CELL_DP = 96f
        private const val CELL_PADDING_DP = 6f
        private const val HEADER_DP = 36f
        private const val BAR_DP = 44f

        /** 4 cột khi dọc; ngang thì thêm cột để ô vẫn xấp xỉ [CELL_DP]. */
        fun columnsFor(widthPx: Float, density: Float): Int = maxOf(MIN_COLUMNS, (widthPx / density / CELL_DP).toInt())
    }
}
