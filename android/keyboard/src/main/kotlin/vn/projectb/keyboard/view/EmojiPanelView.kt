package vn.projectb.keyboard.view

import android.content.Context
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
import vn.projectb.keyboard.R
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.emoji.Kaomoji
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Bảng emoji thay chỗ vùng phím. Bảng chọn màu da vẽ trên [overlay] để nổi lên trên các ô bên cạnh. */
class EmojiPanelView(context: Context, private val overlay: PopupOverlayView) : LinearLayout(context) {
    interface Listener {
        fun onEmoji(text: String)

        fun onAlphabet()

        fun onSearch()

        fun onBackspace()

        /** Người dùng chọn màu da [toned] cho emoji [base]: nhớ để lần sau hiện luôn bản này. */
        fun onToneChosen(base: String, toned: String)
    }

    var listener: Listener? = null

    var currentTab: EmojiTab = EmojiTab.Recent
        private set

    @VisibleForTesting
    internal var shown: List<String> = emptyList()
        private set

    private var catalog: EmojiCatalog? = null
    private var recent: List<String> = emptyList()
    private var tones: Map<String, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val cellSize = (CELL_DP * density).toInt()
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private var columns = 1

    private val tabsView = EmojiTabsView(context).apply { listener = EmojiTabsView.Listener { selectTab(it) } }
    private val adapter = EmojiCellAdapter(
        cellWidth = ViewGroup.LayoutParams.MATCH_PARENT,
        cellHeight = cellSize,
        textColor = theme.text,
        onClick = { listener?.onEmoji(it) },
        onLongClick = ::showTones,
    )
    private val gridLayout = GridLayoutManager(context, columns)

    @VisibleForTesting
    internal val grid = RecyclerView(context).apply {
        layoutManager = gridLayout
        adapter = this@EmojiPanelView.adapter
        itemAnimator = null
    }
    private val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val alphabetButton = barButton("ABC", "Về bàn phím chữ") { listener?.onAlphabet() }

    @VisibleForTesting
    internal val searchButton = barButton("Tìm emoji", "Tìm emoji") { listener?.onSearch() }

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
        addView(tabsView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val middle = FrameLayout(context).apply {
            addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(message, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val pad = (6 * density).toInt()
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(pad, pad / 2, pad, pad)
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = pad })
            addView(searchButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 3f).apply { marginEnd = pad })
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
        setTheme(theme)
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        setBackgroundColor(newTheme.panelScrim)
        tabsView.setTheme(newTheme)
        adapter.setTextColor(newTheme.text)
        message.setTextColor(newTheme.text)
        val r = VectorIcons.CORNER_DP * density
        alphabetButton.setTextColor(newTheme.functionText)
        alphabetButton.background = VectorIcons.roundedBg(newTheme.effectiveFunctionKeyFill, r)
        searchButton.setTextColor(newTheme.hint)
        searchButton.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        val hPad = (12 * density).toInt()
        searchButton.setPadding(hPad, 0, hPad, 0)
        searchButton.background = VectorIcons.roundedBg(newTheme.effectiveKeyFill, r)
        VectorIcons.setStartIcon(searchButton, R.drawable.ic_kb_search, (16 * density).toInt(), newTheme.hint, (8 * density).toInt())
        backspaceButton.background = VectorIcons.roundedBg(newTheme.effectiveFunctionKeyFill, r)
        VectorIcons.applyTo(backspaceButton, R.drawable.ic_kb_backspace, newTheme.functionText)
    }

    fun setCatalog(catalog: EmojiCatalog) {
        this.catalog = catalog
        refresh()
    }

    fun setRecent(recent: List<String>) {
        this.recent = recent
        if (currentTab == EmojiTab.Recent) refresh()
    }

    fun setTones(tones: Map<String, String>) {
        this.tones = tones
        if (currentTab is EmojiTab.Group) refresh()
    }

    /** Mở bảng: chưa dùng emoji nào thì mở nhóm mặt cười, khỏi thấy một trang trống. */
    fun showInitialTab() {
        selectTab(if (recent.isEmpty()) EmojiTab.Group(EmojiGroup.SMILEYS) else EmojiTab.Recent)
    }

    fun selectTab(tab: EmojiTab) {
        currentTab = tab
        tabsView.selected = tab
        applyColumns()
        refresh()
        grid.scrollToPosition(0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        columns = maxOf(1, w / cellSize)
        applyColumns()
    }

    // Mặt chữ dài gấp mấy lần emoji: ba cột emoji thành một ô.
    private fun applyColumns() {
        gridLayout.spanCount = if (currentTab == EmojiTab.Faces) maxOf(1, columns / 3) else columns
        adapter.textSizeSp = if (currentTab == EmojiTab.Faces) 16f else 26f
    }

    private fun refresh() {
        val tab = currentTab
        shown = when (tab) {
            EmojiTab.Recent -> recent
            is EmojiTab.Group -> catalog?.groups?.get(tab.group).orEmpty().map { tones[it.base] ?: it.base }
            EmojiTab.Faces -> Kaomoji.ALL
        }
        adapter.items = shown
        message.text = when {
            tab is EmojiTab.Group && catalog == null -> "Đang nạp emoji…"
            tab == EmojiTab.Recent -> "Emoji bạn dùng sẽ hiện ở đây"
            else -> ""
        }
        message.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showTones(cell: View, text: String): Boolean {
        val emoji = catalog?.find(text) ?: return false
        if (emoji.tones.isEmpty()) return false
        val labels = listOf(emoji.base) + emoji.tones
        // PopupLayout tính theo hệ toạ độ của bảng emoji, lớp phủ dời đi theo gốc của bảng.
        val origin = overlay.offsetOf(this)
        val at = overlay.offsetOf(cell)
        val left = at.x - origin.x
        val top = at.y - origin.y
        val popup = PopupLayout(
            labels,
            KeyBounds(left, top, left + cell.width, top + cell.height),
            cellWidth = cell.width.toFloat(),
            cellHeight = popupCellHeight,
            areaWidth = width.toFloat(),
            // Được nhô lên đè thanh trên cùng, nhưng không ra khỏi lớp phủ.
            minTop = -origin.y,
            maxColumns = labels.size,
        )
        overlay.showModal(popup, origin.x, origin.y) { index ->
            val chosen = labels[index]
            listener?.onToneChosen(emoji.base, chosen)
            listener?.onEmoji(chosen)
        }
        return true
    }

    private fun barButton(label: String, description: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setOnClickListener { onClick() }
    }

    private companion object {
        const val CELL_DP = 44f
        const val BAR_DP = 44f
    }
}
