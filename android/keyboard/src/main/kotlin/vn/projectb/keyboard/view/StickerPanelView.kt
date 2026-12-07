package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import kotlinx.coroutines.Job
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.PackEntity
import vn.projectb.data.PackSource
import vn.projectb.keyboard.R
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteGifItem

/** Các tab trên thanh đầu của bảng sticker/GIF. */
sealed interface StickerTab {
    data object Recent : StickerTab

    data object Favorites : StickerTab

    data class Pack(val id: Long, val name: String) : StickerTab

    data object SearchGif : StickerTab
}

/** Bảng sticker/GIF thay chỗ vùng phím: thanh tab (Gần đây, Yêu thích, Bộ, Tìm GIF), lưới ảnh và menu ngữ cảnh nhấn giữ. */
class StickerPanelView(
    context: Context,
    private val thumbnails: ThumbnailCache,
    private val fileOf: (MediaItem) -> File?,
    private var previewCache: OnlinePreviewCache? = null,
    private val baseUrlProvider: () -> String = { KeyboardApiClient.DEFAULT_BASE_URL },
) : LinearLayout(context) {
    // Giữ constructor 3 tham số để cú pháp trailing lambda `StickerPanelView(ctx, cache) { ... }` vẫn khớp `fileOf`.
    constructor(
        context: Context,
        thumbnails: ThumbnailCache,
        fileOf: (MediaItem) -> File?,
    ) : this(context, thumbnails, fileOf, previewCache = null, baseUrlProvider = { KeyboardApiClient.DEFAULT_BASE_URL })
    interface Listener {
        fun onSendMedia(item: MediaItem)

        fun onMissingMedia(item: MediaItem)

        fun onOpenStickerSettings()

        fun onAlphabet()

        fun onBackspace()

        fun onSelectTab(tab: StickerTab) {}

        fun onOpenSearch(gifMode: Boolean) {}

        fun onToggleFavorite(item: MediaItem) {}

        fun onDownloadMedia(item: MediaItem) {}

        fun onRemoveLocalFile(item: MediaItem) {}

        fun onDeleteMedia(item: MediaItem) {}

        fun onAddItemToPack(item: MediaItem, packId: Long) {}

        fun onEditTagsInApp(item: MediaItem) {}

        fun onSendRemoteGif(gif: RemoteGifItem) {}

        fun onBookmarkRemoteGif(gif: RemoteGifItem, provider: String) {}

        /** Thông báo khi người dùng cuộn xuống/lên đầu hoặc bấm nút để mở rộng/thu gọn chiều cao bảng sticker. */
        fun onExpandedChanged(expanded: Boolean) {}
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val adapter = CellAdapter()
    private val layoutManager = GridLayoutManager(context, MIN_COLUMNS)
    private var packs: List<PackEntity> = emptyList()
    private var gifSearchAttribution: String? = null
    private var vaultAttribution: String? = null
    private var currentGifProvider: String = ""

    @VisibleForTesting
    internal var currentTab: StickerTab = StickerTab.Recent
        private set

    @VisibleForTesting
    internal var expanded: Boolean = false
        private set

    private var downScrollAccum = 0
    private var upScrollAccum = 0
    private var ignoreScrollUntilMs = 0L

    @VisibleForTesting
    internal val expandButton = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        setOnClickListener {
            ignoreScrollUntilMs = SystemClock.uptimeMillis() + TOGGLE_COOLDOWN_MS
            setExpanded(!expanded, notify = true)
        }
    }

    private val headerRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    @VisibleForTesting
    internal val tabStrip = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val tabScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(tabStrip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    @VisibleForTesting
    internal val attributionView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL or Gravity.END
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        val hPad = (12 * density).toInt()
        val vPad = (2 * density).toInt()
        setPadding(hPad, vPad, hPad, vPad)
        visibility = View.GONE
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
    internal val searchButton = button("Tìm", "Tìm sticker và GIF", 14f) {
        listener?.onOpenSearch(currentTab == StickerTab.SearchGif)
    }

    @VisibleForTesting
    internal val backspaceButton = ImageView(context).apply {
        contentDescription = "Xoá"
        scaleType = ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        setOnClickListener { listener?.onBackspace() }
    }

    private val emptyBox = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val pad = (12 * density).toInt()
        addView(openAppButton, LayoutParams(LayoutParams.WRAP_CONTENT, (BAR_DP * density).toInt()).apply { topMargin = pad })
        openAppButton.setPadding(pad * 2, 0, pad * 2, 0)
    }

    @VisibleForTesting
    internal val contextMenuList = LinearLayout(context).apply {
        orientation = VERTICAL
        val pad = (8 * density).toInt()
        setPadding(0, pad, 0, pad)
    }

    private val contextMenuCard = ScrollView(context).apply {
        addView(contextMenuList, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    // Dùng lớp phủ ngay trong bảng thay vì AlertDialog để hoạt động an toàn bên trong cửa sổ IME (không cần Activity token).
    @VisibleForTesting
    internal val contextMenuOverlay = FrameLayout(context).apply {
        setBackgroundColor(MENU_SCRIM_COLOR)
        visibility = View.GONE
        isClickable = true
        setOnClickListener { dismissContextMenu() }
        val cardParams = FrameLayout.LayoutParams(
            (MENU_MAX_WIDTH_DP * density).toInt(),
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ).apply {
            val margin = (16 * density).toInt()
            setMargins(margin, margin, margin, margin)
        }
        addView(contextMenuCard, cardParams)
    }

    init {
        orientation = VERTICAL
        headerRow.addView(tabScroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        headerRow.addView(expandButton, LayoutParams((HEADER_DP * density).toInt(), LayoutParams.MATCH_PARENT))
        addView(headerRow, LayoutParams(LayoutParams.MATCH_PARENT, (HEADER_DP * density).toInt()))
        addView(attributionView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    downScrollAccum = 0
                    upScrollAccum = 0
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                handleGridScroll(
                    dy = dy,
                    canScrollUp = recyclerView.canScrollVertically(-1),
                    canScrollDown = recyclerView.canScrollVertically(1),
                    scrollOffset = recyclerView.computeVerticalScrollOffset(),
                )
            }
        })
        val middle = FrameLayout(context).apply {
            addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(emptyBox, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(contextMenuOverlay, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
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
        rebuildTabs()
        applyThemeVisuals(theme)
        showMessage(null)
    }

    fun setPreviewCache(cache: OnlinePreviewCache?) {
        previewCache = cache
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
        headerRow.setBackgroundColor(t.topBarBg)
        tabScroll.setBackgroundColor(Color.TRANSPARENT)
        updateExpandButtonVisual()
        attributionView.setTextColor(t.hint)
        message.setTextColor(t.text)
        val r = VectorIcons.CORNER_DP * density
        openAppButton.setTextColor(VectorIcons.contrastOn(t.accent))
        openAppButton.background = VectorIcons.roundedBg(t.accent, r)
        alphabetButton.setTextColor(t.functionText)
        alphabetButton.background = VectorIcons.roundedBg(t.effectiveFunctionKeyFill, r)
        searchButton.setTextColor(t.hint)
        searchButton.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        val hPad = (12 * density).toInt()
        searchButton.setPadding(hPad, 0, hPad, 0)
        searchButton.background = VectorIcons.roundedBg(t.effectiveKeyFill, r)
        VectorIcons.setStartIcon(searchButton, R.drawable.ic_kb_search, (16 * density).toInt(), t.hint, (8 * density).toInt())
        backspaceButton.background = VectorIcons.roundedBg(t.effectiveFunctionKeyFill, r)
        VectorIcons.applyTo(backspaceButton, R.drawable.ic_kb_backspace, t.functionText)
        contextMenuCard.background = VectorIcons.roundedBg(
            fillColor = t.popupBg,
            radiusPx = r,
            strokeColor = t.divider,
            strokeWidthPx = (1 * density).toInt().coerceAtLeast(1),
        )
        styleTabs()
        styleContextMenuRows()
    }

    /** Đặt trạng thái mở rộng chiều cao bảng sticker (dùng khi service thu gọn lại hoặc người dùng bấm nút). */
    fun setExpanded(value: Boolean, notify: Boolean = false) {
        if (expanded == value) {
            updateExpandButtonVisual()
            return
        }
        expanded = value
        downScrollAccum = 0
        upScrollAccum = 0
        updateExpandButtonVisual()
        if (notify) listener?.onExpandedChanged(value)
    }

    private fun updateExpandButtonVisual() {
        val iconRes = if (expanded) R.drawable.ic_kb_arrow_down else R.drawable.ic_kb_arrow_up
        expandButton.contentDescription = if (expanded) "Thu gọn bảng sticker" else "Mở rộng bảng sticker"
        VectorIcons.applyTo(expandButton, iconRes, theme.hint)
    }

    /**
     * Xử lý sự kiện cuộn lưới sticker có ngưỡng trễ (hysteresis) và cooldown ngắn để tránh rung giật:
     * - Cuộn xuống quá ngưỡng khi còn nội dung -> tự mở rộng bảng.
     * - Cuộn ngược về chạm đỉnh đầu lưới -> tự thu gọn về chiều cao bàn phím chuẩn.
     */
    @VisibleForTesting
    internal fun handleGridScroll(
        dy: Int,
        canScrollUp: Boolean,
        canScrollDown: Boolean,
        scrollOffset: Int,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        if (dy == 0 || nowMs < ignoreScrollUntilMs) return
        val expandThreshold = (EXPAND_SCROLL_SLOP_DP * density).toInt().coerceAtLeast(1)
        val collapseThreshold = (COLLAPSE_SCROLL_SLOP_DP * density).toInt().coerceAtLeast(1)
        if (dy > 0) {
            upScrollAccum = 0
            if (!expanded && (canScrollDown || scrollOffset > 0)) {
                downScrollAccum += dy
                if (downScrollAccum >= expandThreshold) {
                    ignoreScrollUntilMs = nowMs + TOGGLE_COOLDOWN_MS
                    setExpanded(true, notify = true)
                }
            }
        } else {
            downScrollAccum = 0
            if (expanded) {
                upScrollAccum += -dy
                if (!canScrollUp && scrollOffset <= 0 && upScrollAccum >= collapseThreshold) {
                    ignoreScrollUntilMs = nowMs + TOGGLE_COOLDOWN_MS
                    setExpanded(false, notify = true)
                }
            }
        }
    }

    /** Cập nhật danh sách bộ trên thanh tab mà vẫn giữ tab đang chọn nếu còn tồn tại. */
    fun setPacks(packs: List<PackEntity>) {
        this.packs = packs
        val active = currentTab
        if (active is StickerTab.Pack && packs.none { it.id == active.id }) {
            currentTab = StickerTab.Recent
        }
        rebuildTabs()
    }

    /** Chuyển tab hiển thị trên thanh tab (không tự bắn lại listener). */
    fun selectTab(tab: StickerTab) {
        currentTab = tab
        dismissContextMenu()
        styleTabs()
        updateAttributionVisibility()
    }

    /** Kho trống thì hiện lời mời mở app để nhập. */
    fun showItems(
        items: List<MediaItem>,
        emptyText: String? = null,
        offerImport: Boolean? = null,
    ) {
        dismissContextMenu()
        gifSearchAttribution = null
        vaultAttribution = vaultAttributionFor(items)
        updateAttributionVisibility()
        setSearchAvailable(true)
        adapter.entries = items.map { GridEntry.Vault(it) }
        if (items.isEmpty()) {
            val defaultEmpty = when (currentTab) {
                StickerTab.Recent -> "Chưa có sticker nào"
                StickerTab.Favorites -> "Chưa có mục yêu thích nào"
                is StickerTab.Pack -> "Bộ này chưa có sticker nào"
                StickerTab.SearchGif -> "Không tìm thấy GIF nào"
            }
            val defaultOffer = when (currentTab) {
                StickerTab.Recent, is StickerTab.Pack -> true
                StickerTab.Favorites, StickerTab.SearchGif -> false
            }
            show(text = emptyText ?: defaultEmpty, offerImport = offerImport ?: defaultOffer)
        } else {
            show(text = null, offerImport = false)
        }
    }

    /** Hiển thị danh sách kết quả GIF trực tuyến ở tab Tìm GIF kèm dòng ghi nguồn GIPHY/KLIPY. */
    fun showRemoteGifs(
        items: List<RemoteGifItem>,
        provider: String,
        attributionText: String?,
        emptyText: String? = null,
    ) {
        dismissContextMenu()
        currentGifProvider = provider
        vaultAttribution = null
        gifSearchAttribution = attributionText?.trim()?.takeIf { it.isNotEmpty() }
        updateAttributionVisibility()
        setSearchAvailable(true)
        adapter.entries = items.map { GridEntry.RemoteGif(it, provider) }
        if (items.isEmpty()) {
            show(text = emptyText ?: "Không tìm thấy GIF nào", offerImport = false)
        } else {
            show(text = null, offerImport = false)
        }
    }

    /** Hiện [text] thay cho lưới (máy chưa mở khoá, đang mở kho); null để hiện lại lưới. */
    fun showMessage(text: String?) {
        dismissContextMenu()
        if (text != null) {
            vaultAttribution = null
            gifSearchAttribution = null
            updateAttributionVisibility()
        }
        setSearchAvailable(text == null)
        show(text, offerImport = false)
    }

    private fun setSearchAvailable(available: Boolean) {
        searchButton.isEnabled = available
        // INVISIBLE để giữ nguyên bố cục 1:3:1 của thanh dưới (ABC ở trái, ⌫ ở phải).
        searchButton.visibility = if (available) View.VISIBLE else View.INVISIBLE
    }

    fun dismissContextMenu() {
        contextMenuOverlay.visibility = View.GONE
        contextMenuList.removeAllViews()
    }

    private fun show(text: String?, offerImport: Boolean) {
        message.text = text.orEmpty()
        emptyBox.visibility = if (text == null) View.GONE else View.VISIBLE
        openAppButton.visibility = if (offerImport) View.VISIBLE else View.GONE
        grid.visibility = if (text == null) View.VISIBLE else View.GONE
        // Khi lưới bị thay bằng thông báo (chưa mở khoá máy), dừng ảnh động để tránh chạy ngầm.
        animateGrid(text == null && isShown)
    }

    private fun rebuildTabs() {
        tabStrip.removeAllViews()
        val tabs = buildList<Pair<StickerTab, String>> {
            add(StickerTab.Recent to "Gần đây")
            add(StickerTab.Favorites to "Yêu thích")
            for (pack in packs) {
                add(StickerTab.Pack(pack.id, pack.name) to pack.name)
            }
            add(StickerTab.SearchGif to "Tìm GIF")
        }
        val hPad = (12 * density).toInt()
        for ((tab, label) in tabs) {
            val view = TextView(context).apply {
                tag = tab
                text = label
                contentDescription = label
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(hPad, 0, hPad, 0)
                setOnClickListener {
                    selectTab(tab)
                    listener?.onSelectTab(tab)
                }
            }
            tabStrip.addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
        styleTabs()
    }

    private fun styleTabs() {
        for (i in 0 until tabStrip.childCount) {
            val tabView = tabStrip.getChildAt(i) as? TextView ?: continue
            val selected = tabMatches(tabView.tag as? StickerTab, currentTab)
            // Không vẽ đường kẻ gạch chân: chỉ đổi màu sang màu nhấn và đậm chữ khi tab đang mở.
            tabView.setTextColor(if (selected) theme.accent else theme.hint)
            tabView.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            tabView.background = null
        }
    }

    private fun tabMatches(candidate: StickerTab?, active: StickerTab): Boolean = when {
        candidate == null -> false
        candidate is StickerTab.Pack && active is StickerTab.Pack -> candidate.id == active.id
        else -> candidate == active
    }

    private fun vaultAttributionFor(items: List<MediaItem>): String? {
        var hasGiphy = false
        var hasKlipy = false
        for (item in items) {
            when (item.source) {
                MediaSource.GIPHY -> hasGiphy = true
                MediaSource.KLIPY -> hasKlipy = true
                else -> Unit
            }
            if (hasGiphy && hasKlipy) break
        }
        return when {
            hasGiphy && hasKlipy -> "Powered by GIPHY · KLIPY"
            hasGiphy -> "Powered by GIPHY"
            hasKlipy -> "Powered by KLIPY"
            else -> null
        }
    }

    private fun updateAttributionVisibility() {
        val text = if (currentTab == StickerTab.SearchGif) gifSearchAttribution else vaultAttribution
        val shown = !text.isNullOrBlank()
        attributionView.text = text.orEmpty()
        attributionView.visibility = if (shown) View.VISIBLE else View.GONE
    }

    private fun openVaultContextMenu(item: MediaItem) {
        val actions = buildList<Pair<String, () -> Unit>> {
            val favLabel = if (item.isFavorite) "Bỏ yêu thích" else "Yêu thích"
            add(favLabel to { listener?.onToggleFavorite(item) })
            packs.filter { it.source == PackSource.USER }.take(MAX_INLINE_PACKS).forEach { pack ->
                add("Thêm vào bộ: ${pack.name}" to { listener?.onAddItemToPack(item, pack.id) })
            }
            add("Quản lý tag trong app" to { listener?.onEditTagsInApp(item) })
            if (!item.isDownloaded && item.canDownloadOffline) {
                add("Tải về máy" to { listener?.onDownloadMedia(item) })
            }
            if (item.isDownloaded && item.source == MediaSource.SERVER && !item.fullUrl.isNullOrEmpty()) {
                add("Xoá file (giữ đánh dấu)" to { listener?.onRemoveLocalFile(item) })
            }
            add("Xoá khỏi kho" to { listener?.onDeleteMedia(item) })
        }
        showContextMenu(actions)
    }

    private fun openRemoteGifContextMenu(gif: RemoteGifItem, provider: String) {
        // Nguồn GIPHY/KLIPY không cho tải offline theo điều khoản API: chỉ cung cấp lưu đánh dấu online.
        val actions = listOf<Pair<String, () -> Unit>>(
            "Lưu đánh dấu vào kho" to { listener?.onBookmarkRemoteGif(gif, provider) },
        )
        showContextMenu(actions)
    }

    private fun showContextMenu(actions: List<Pair<String, () -> Unit>>) {
        contextMenuList.removeAllViews()
        val rowHeight = (MENU_ROW_DP * density).toInt()
        val hPad = (16 * density).toInt()
        for ((label, action) in actions) {
            val row = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(hPad, 0, hPad, 0)
                setTextColor(theme.popupText)
                setOnClickListener {
                    dismissContextMenu()
                    action()
                }
            }
            contextMenuList.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, rowHeight))
        }
        contextMenuOverlay.visibility = View.VISIBLE
    }

    private fun styleContextMenuRows() {
        for (i in 0 until contextMenuList.childCount) {
            (contextMenuList.getChildAt(i) as? TextView)?.setTextColor(theme.popupText)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutManager.spanCount = columnsFor(w.toFloat(), density)
    }

    // Bảng bị ẩn (về bàn phím chữ) mà ảnh động vẫn chạy thì tốn pin vô ích.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) dismissContextMenu()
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
        setOnClickListener { if (isEnabled) onClick() }
    }

    private sealed interface GridEntry {
        val stableKey: String

        data class Vault(val item: MediaItem) : GridEntry {
            override val stableKey: String get() = "v:${item.id}"
        }

        data class RemoteGif(val gif: RemoteGifItem, val provider: String) : GridEntry {
            override val stableKey: String get() = "g:$provider:${gif.remoteId}"
        }
    }

    private inner class CellAdapter : RecyclerView.Adapter<CellAdapter.Holder>() {
        inner class Holder(
            val cell: FrameLayout,
            val image: ImageView,
            val error: ImageView,
            val cloudBadge: ImageView,
            val favoriteBadge: ImageView,
        ) : RecyclerView.ViewHolder(cell) {
            var job: Job? = null
            var missing = false

            // So theo khoá ổn định chứ không theo vị trí: ô được tái dùng cho ảnh khác trước khi ảnh cũ giải mã xong.
            var boundKey: String = ""

            fun animate(running: Boolean) {
                val drawable = image.drawable as? Animatable ?: return
                if (running) drawable.start() else drawable.stop()
            }
        }

        var entries: List<GridEntry> = emptyList()
            set(value) {
                val old = field
                field = value
                // So đồng bộ theo id và nội dung hiển thị (bỏ qua useCount/lastUsedAt) để khi chạm đẩy mục lên đầu
                // không nháy lại cả lưới hoặc làm gián đoạn ảnh động đang phát trên bộ đệm.
                val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                    override fun getOldListSize(): Int = old.size

                    override fun getNewListSize(): Int = value.size

                    override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                        old[oldItemPosition].stableKey == value[newItemPosition].stableKey

                    override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                        val oldEntry = old[oldItemPosition]
                        val newEntry = value[newItemPosition]
                        return when {
                            oldEntry is GridEntry.Vault && newEntry is GridEntry.Vault -> {
                                val a = oldEntry.item
                                val b = newEntry.item
                                a.localPath == b.localPath &&
                                    a.kind == b.kind &&
                                    a.previewUrl == b.previewUrl &&
                                    a.isFavorite == b.isFavorite &&
                                    a.name == b.name
                            }
                            oldEntry is GridEntry.RemoteGif && newEntry is GridEntry.RemoteGif ->
                                oldEntry.gif == newEntry.gif && oldEntry.provider == newEntry.provider
                            else -> false
                        }
                    }
                })
                diff.dispatchUpdatesTo(this)
            }

        override fun getItemCount(): Int = entries.size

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
            val error = ImageView(parent.context).apply {
                contentDescription = "Không tải được ảnh"
                scaleType = ImageView.ScaleType.CENTER
                visibility = View.GONE
            }
            val badgeSize = (15 * density).toInt()
            val badgeMargin = (3 * density).toInt()
            val badgePad = (2 * density).toInt()
            val cloudBadge = ImageView(parent.context).apply {
                contentDescription = "Lưu trực tuyến"
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(badgePad, badgePad, badgePad, badgePad)
                visibility = View.GONE
            }
            val favoriteBadge = ImageView(parent.context).apply {
                contentDescription = "Yêu thích"
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(badgePad, badgePad, badgePad, badgePad)
                visibility = View.GONE
            }
            // Giữ thứ tự con: [0] = image, [1] = error, [2] = cloudBadge, [3] = favoriteBadge để tương thích các test truy cập theo chỉ số.
            cell.addView(image, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            cell.addView(error, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            cell.addView(
                cloudBadge,
                FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.END).apply {
                    topMargin = badgeMargin
                    marginEnd = badgeMargin
                },
            )
            cell.addView(
                favoriteBadge,
                FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.START).apply {
                    topMargin = badgeMargin
                    marginStart = badgeMargin
                },
            )
            val holder = Holder(cell, image, error, cloudBadge, favoriteBadge)
            cell.setOnClickListener {
                when (val entry = entries.getOrNull(holder.bindingAdapterPosition) ?: return@setOnClickListener) {
                    is GridEntry.Vault -> {
                        if (holder.missing) listener?.onMissingMedia(entry.item) else listener?.onSendMedia(entry.item)
                    }
                    is GridEntry.RemoteGif -> listener?.onSendRemoteGif(entry.gif)
                }
            }
            cell.setOnLongClickListener {
                when (val entry = entries.getOrNull(holder.bindingAdapterPosition) ?: return@setOnLongClickListener false) {
                    is GridEntry.Vault -> {
                        openVaultContextMenu(entry.item)
                        true
                    }
                    is GridEntry.RemoteGif -> {
                        openRemoteGifContextMenu(entry.gif, entry.provider)
                        true
                    }
                }
            }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries[position]
            holder.job?.cancel()
            // Dừng ảnh động trước khi gỡ drawable phòng trường hợp gán lại tại chỗ (không qua recycle).
            holder.animate(false)
            holder.image.setImageDrawable(null)
            VectorIcons.applyTo(holder.error, R.drawable.ic_kb_warning, theme.hint)
            holder.error.visibility = View.GONE
            VectorIcons.applyTo(holder.cloudBadge, R.drawable.ic_kb_cloud, theme.hint)
            VectorIcons.applyTo(holder.favoriteBadge, R.drawable.ic_kb_star_filled, theme.accent)
            holder.missing = false
            holder.boundKey = entry.stableKey
            val size = (holder.cell.width.takeIf { it > 0 } ?: (CELL_DP * density).toInt())

            when (entry) {
                is GridEntry.Vault -> bindVaultItem(holder, entry.item, entry.stableKey, size)
                is GridEntry.RemoteGif -> bindRemoteGif(holder, entry.gif, entry.provider, entry.stableKey, size)
            }
        }

        private fun bindVaultItem(holder: Holder, item: MediaItem, key: String, size: Int) {
            holder.cloudBadge.visibility = if (!item.isDownloaded) View.VISIBLE else View.GONE
            holder.favoriteBadge.visibility = if (item.isFavorite) View.VISIBLE else View.GONE
            holder.cell.contentDescription = item.name.ifBlank { if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker" }

            if (item.isDownloaded) {
                val file = fileOf(item)
                if (file == null) {
                    holder.missing = true
                    holder.error.visibility = View.VISIBLE
                    return
                }
                holder.job = thumbnails.load(item.id, file, size) { drawable ->
                    if (holder.boundKey != key) return@load
                    if (drawable == null) {
                        holder.missing = true
                        holder.error.visibility = View.VISIBLE
                    } else {
                        holder.image.setImageDrawable(drawable)
                        holder.animate(holder.cell.isAttachedToWindow && grid.isShown)
                    }
                }
            } else {
                val url = item.previewUrl?.takeIf { it.isNotBlank() } ?: item.fullUrl?.takeIf { it.isNotBlank() }
                val cache = previewCache
                if (url == null || cache == null) {
                    // Mục online không tải được ảnh xem trước lúc mất mạng KHÔNG được đánh dấu missing để tránh xoá nhầm đánh dấu.
                    holder.error.visibility = View.VISIBLE
                    return
                }
                holder.job = thumbnails.loadRemote("vault:${item.id}:$url", baseUrlProvider(), url, cache, size) { drawable ->
                    if (holder.boundKey != key) return@loadRemote
                    if (drawable == null) {
                        holder.error.visibility = View.VISIBLE
                    } else {
                        holder.image.setImageDrawable(drawable)
                        holder.animate(holder.cell.isAttachedToWindow && grid.isShown)
                    }
                }
            }
        }

        private fun bindRemoteGif(holder: Holder, gif: RemoteGifItem, provider: String, key: String, size: Int) {
            holder.cloudBadge.visibility = View.GONE
            holder.favoriteBadge.visibility = View.GONE
            holder.cell.contentDescription = gif.title.ifBlank { "Ảnh GIF" }
            val url = gif.previewUrl.ifBlank { gif.fullUrl }
            val cache = previewCache
            if (url.isBlank() || cache == null) {
                holder.error.visibility = View.VISIBLE
                return
            }
            holder.job = thumbnails.loadRemote("gif:$provider:${gif.remoteId}:$url", baseUrlProvider(), url, cache, size) { drawable ->
                if (holder.boundKey != key) return@loadRemote
                if (drawable == null) {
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
            holder.boundKey = ""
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
        private const val MENU_ROW_DP = 42f
        private const val MENU_MAX_WIDTH_DP = 280f
        private const val MAX_INLINE_PACKS = 4
        private const val EXPAND_SCROLL_SLOP_DP = 20f
        private const val COLLAPSE_SCROLL_SLOP_DP = 16f
        private const val TOGGLE_COOLDOWN_MS = 260L
        private const val MENU_SCRIM_COLOR = 0x99000000.toInt()

        /** 4 cột khi dọc; ngang thì thêm cột để ô vẫn xấp xỉ [CELL_DP]. */
        fun columnsFor(widthPx: Float, density: Float): Int = maxOf(MIN_COLUMNS, (widthPx / density / CELL_DP).toInt())
    }
}
