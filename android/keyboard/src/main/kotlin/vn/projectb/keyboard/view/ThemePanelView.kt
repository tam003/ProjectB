package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Job
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeSlot
import vn.projectb.keyboard.R
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.ThemeCardDrawable

data class ThemePanelEntry(
    val id: String,
    val name: String,
    val theme: ResolvedKeyboardTheme,
    val isCustom: Boolean,
)

/** Bảng chọn nhanh chủ đề ngay trên bàn phím (nút 🎨, `Panel.THEME`). */
class ThemePanelView(
    context: Context,
    private val cache: BackgroundBitmapCache,
) : LinearLayout(context) {
    interface Listener {
        fun onSelectTheme(themeId: String, targetSlot: ThemeSlot?)

        fun onOpenThemesApp()

        fun onAlphabet()
    }

    var listener: Listener? = null

    private sealed interface Row {
        data class Header(val title: String) : Row
        data class Card(val entry: ThemePanelEntry) : Row
    }

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private var pairEnabled = false
    private var activeSlot = ThemeSlot.LIGHT
    private var singleSelectedId = ""
    private var lightSelectedId = ""
    private var darkSelectedId = ""
    private val selectedId: String
        get() = when {
            !pairEnabled -> singleSelectedId
            activeSlot == ThemeSlot.DARK -> darkSelectedId
            else -> lightSelectedId
        }
    private var columns = MIN_COLUMNS
    private val adapter = GridAdapter()
    private val layoutManager = GridLayoutManager(context, MIN_COLUMNS).apply {
        spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (adapter.rows.getOrNull(position) is Row.Header) spanCount else 1
        }
    }

    private val titleView = TextView(context).apply {
        text = "Chủ đề"
        gravity = Gravity.CENTER_VERTICAL
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding((12 * density).toInt(), 0, 0, 0)
    }

    @VisibleForTesting
    internal val lightSlotButton = slotButton("Ban ngày") { selectSlot(ThemeSlot.LIGHT) }

    @VisibleForTesting
    internal val darkSlotButton = slotButton("Ban đêm") { selectSlot(ThemeSlot.DARK) }

    @VisibleForTesting
    internal val slotBar = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
        addView(lightSlotButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(darkSlotButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = (6 * density).toInt() })
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val lockedNotice = TextView(context).apply {
        text = "Mở khoá máy để dùng chủ đề tự tạo"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding((12 * density).toInt(), (4 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val grid = RecyclerView(context).apply {
        layoutManager = this@ThemePanelView.layoutManager
        adapter = this@ThemePanelView.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val alphabetButton = barButton("ABC", "Về bàn phím chữ") { listener?.onAlphabet() }

    @VisibleForTesting
    internal val customizeButton = barButton("Tuỳ chỉnh / Tạo mới", "Mở trang chủ đề trong ứng dụng") {
        listener?.onOpenThemesApp()
    }

    init {
        orientation = VERTICAL
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(titleView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(slotBar, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, (HEADER_DP * density).toInt()))
        addView(lockedNotice, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val pad = (6 * density).toInt()
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(pad, pad / 2, pad, pad)
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = pad })
            addView(customizeButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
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

    // Tách khỏi setTheme để init tô màu ban đầu còn setTheme bỏ qua khi chủ đề không đổi, tránh vẽ lại lưới thẻ vô ích.
    private fun applyThemeVisuals(t: ResolvedKeyboardTheme) {
        // Dùng panelScrim để chữ và thẻ xem trước vẫn rõ trên nền ảnh hoặc gradient.
        setBackgroundColor(t.panelScrim)
        titleView.setTextColor(t.text)
        lockedNotice.setTextColor(t.hint)
        val r = VectorIcons.CORNER_DP * density
        for (btn in listOf(alphabetButton, customizeButton)) {
            btn.setTextColor(t.functionText)
            btn.background = VectorIcons.roundedBg(t.effectiveFunctionKeyFill, r)
        }
        styleSlotButtons()
    }

    /** Đặt khe mặc định mỗi khi mở mới bảng 🎨; giữ nguyên khe người dùng đang chọn khi cài đặt tự cập nhật lại. */
    @SuppressLint("NotifyDataSetChanged")
    fun resetSlot(defaultSlot: ThemeSlot) {
        activeSlot = defaultSlot
        styleSlotButtons()
        adapter.notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setData(
        entries: List<ThemePanelEntry>,
        singleSelectedId: String,
        lightSelectedId: String,
        darkSelectedId: String,
        pairEnabled: Boolean,
        unlocked: Boolean,
    ) {
        this.singleSelectedId = singleSelectedId
        this.lightSelectedId = lightSelectedId
        this.darkSelectedId = darkSelectedId
        this.pairEnabled = pairEnabled
        slotBar.visibility = if (pairEnabled) View.VISIBLE else View.GONE
        lockedNotice.visibility = if (unlocked) View.GONE else View.VISIBLE
        styleSlotButtons()

        val custom = entries.filter { it.isCustom }
        val builtIn = entries.filter { !it.isCustom }
        val builtRows = mutableListOf<Row>()
        if (custom.isNotEmpty()) {
            builtRows += Row.Header("Của tôi")
            custom.forEach { builtRows += Row.Card(it) }
        }
        if (builtIn.isNotEmpty()) {
            builtRows += Row.Header("Có sẵn")
            builtIn.forEach { builtRows += Row.Card(it) }
        }
        adapter.rows = builtRows
        adapter.notifyDataSetChanged()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        columns = maxOf(MIN_COLUMNS, (w / density / CARD_MIN_WIDTH_DP).toInt())
        layoutManager.spanCount = columns
    }

    @VisibleForTesting
    internal fun clickEntry(id: String) {
        listener?.onSelectTheme(id, if (pairEnabled) activeSlot else null)
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun selectSlot(slot: ThemeSlot) {
        activeSlot = slot
        styleSlotButtons()
        adapter.notifyDataSetChanged()
    }

    private fun styleSlotButtons() {
        styleChip(lightSlotButton, activeSlot == ThemeSlot.LIGHT)
        styleChip(darkSlotButton, activeSlot == ThemeSlot.DARK)
    }

    private fun styleChip(view: TextView, selected: Boolean) {
        view.setTextColor(if (selected) VectorIcons.contrastOn(theme.accent) else theme.hint)
        view.background = VectorIcons.roundedBg(
            if (selected) theme.accent else theme.effectiveFunctionKeyFill,
            VectorIcons.CORNER_DP * density,
        )
    }

    private fun slotButton(label: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
        setOnClickListener { onClick() }
    }

    private fun barButton(label: String, description: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setOnClickListener { onClick() }
    }

    private inner class GridAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var rows: List<Row> = emptyList()

        inner class HeaderHolder(val text: TextView) : RecyclerView.ViewHolder(text)
        inner class CardHolder(
            val root: LinearLayout,
            val preview: ImageView,
            val check: ImageView,
            val name: TextView,
        ) : RecyclerView.ViewHolder(root) {
            var job: Job? = null
            var boundId: String = ""
        }

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = if (rows[position] is Row.Header) TYPE_HEADER else TYPE_CARD

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            if (viewType == TYPE_HEADER) {
                val tv = TextView(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
                }
                return HeaderHolder(tv)
            }
            val pad = (6 * density).toInt()
            val card = LinearLayout(parent.context).apply {
                orientation = VERTICAL
                setPadding(pad, pad, pad, pad)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val preview = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_XY
            }
            val checkPad = (4 * density).toInt()
            val check = ImageView(parent.context).apply {
                contentDescription = "Đang chọn"
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(checkPad, checkPad, checkPad, checkPad)
                visibility = View.GONE
            }
            val previewBox = FrameLayout(parent.context).apply {
                addView(preview, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, (CARD_PREVIEW_HEIGHT_DP * density).toInt()))
                val badge = (22 * density).toInt()
                addView(check, FrameLayout.LayoutParams(badge, badge, Gravity.TOP or Gravity.END).apply {
                    topMargin = (4 * density).toInt()
                    rightMargin = (4 * density).toInt()
                })
            }
            val name = TextView(parent.context).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, (4 * density).toInt(), 0, 0)
            }
            card.addView(previewBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            card.addView(name, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            val holder = CardHolder(card, preview, check, name)
            card.setOnClickListener {
                val item = (rows.getOrNull(holder.bindingAdapterPosition) as? Row.Card)?.entry ?: return@setOnClickListener
                listener?.onSelectTheme(item.id, if (pairEnabled) activeSlot else null)
            }
            return holder
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is Row.Header -> {
                    val h = holder as HeaderHolder
                    h.text.text = row.title
                    h.text.setTextColor(theme.hint)
                }
                is Row.Card -> {
                    val h = holder as CardHolder
                    val entry = row.entry
                    // Huỷ tác vụ giải mã ảnh cũ trước khi gán lại holder để tránh ảnh thẻ trước đè lên thẻ mới.
                    h.job?.cancel()
                    h.job = null
                    h.boundId = entry.id
                    h.name.text = entry.name
                    h.name.setTextColor(theme.text)
                    val selected = entry.id == selectedId
                    h.check.visibility = if (selected) View.VISIBLE else View.GONE
                    VectorIcons.applyTo(h.check, R.drawable.ic_kb_check, VectorIcons.contrastOn(theme.accent))
                    h.check.background = VectorIcons.roundedBg(theme.accent, 4f * density)
                    h.name.setTextColor(if (selected) theme.accent else theme.text)
                    h.root.contentDescription = if (selected) "${entry.name} (đang chọn)" else entry.name
                    bindPreview(h, entry)
                }
            }
        }

        override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
            if (holder is CardHolder) {
                holder.job?.cancel()
                holder.job = null
                holder.boundId = ""
            }
        }

        private fun bindPreview(h: CardHolder, entry: ThemePanelEntry) {
            h.preview.setImageDrawable(ThemeCardDrawable(entry.theme, density, thumbnail = null))
            val bg = entry.theme.background
            val file = bg.imageFile
            val assetPath = bg.assetPath
            if (bg.type == ThemeBackgroundType.IMAGE && (file != null || assetPath != null)) {
                val tw = (120 * density).toInt().coerceAtLeast(1)
                val th = (CARD_PREVIEW_HEIGHT_DP * density).toInt().coerceAtLeast(1)
                val onReady: (Bitmap?) -> Unit = { bmp ->
                    if (h.boundId == entry.id && bmp != null) {
                        h.preview.setImageDrawable(ThemeCardDrawable(entry.theme, density, thumbnail = bmp))
                    }
                }
                h.job = if (file != null) {
                    cache.request(file, bg.updatedAt, tw, th, blurRadius = (bg.blurRadius / 3), onReady = onReady)
                } else {
                    cache.requestAsset(context.assets, assetPath!!, tw, th, blurRadius = (bg.blurRadius / 3), onReady = onReady)
                }
            }
        }
    }

    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_CARD = 1
        const val MIN_COLUMNS = 3
        const val CARD_MIN_WIDTH_DP = 112f
        const val CARD_PREVIEW_HEIGHT_DP = 64f
        const val HEADER_DP = 36f
        const val BAR_DP = 44f
    }
}
