package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Chế độ tìm kiếm trong bảng sticker/GIF: tìm cục bộ trong kho (không gửi mạng) hoặc tìm GIF trực tuyến. */
enum class MediaSearchMode { VAULT, GIF }

/**
 * Thanh tìm sticker/tag (cục bộ) và GIF (trực tuyến) nằm ở thanh trên cùng của bàn phím.
 * Mọi chữ gõ vào đây chỉ giữ trong thanh này, không gửi qua ô nhập của ứng dụng đang mở.
 */
class MediaSearchBar(context: Context) : LinearLayout(context) {
    interface Listener {
        fun onMediaSearchModeChanged(mode: MediaSearchMode) {}

        fun onMediaSearchSubmitted(query: String, mode: MediaSearchMode) {}

        fun onMediaSearchFocusRequested() {}

        fun onMediaSearchClosed()
    }

    var listener: Listener? = null

    var query: String = ""
        private set

    var mode: MediaSearchMode = MediaSearchMode.VAULT
        private set

    private var statusText: String = ""
    private var theme = ResolvedKeyboardTheme.default(context)
    private val density = resources.displayMetrics.density
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)

    @VisibleForTesting
    internal val modeChip = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        val hPad = (10 * density).toInt()
        setPadding(hPad, 0, hPad, 0)
        setOnClickListener {
            val next = if (mode == MediaSearchMode.VAULT) MediaSearchMode.GIF else MediaSearchMode.VAULT
            setMode(next)
            listener?.onMediaSearchModeChanged(next)
        }
    }

    @VisibleForTesting
    internal val queryView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        val hPad = (8 * density).toInt()
        setPadding(hPad, 0, hPad, 0)
        setOnClickListener { listener?.onMediaSearchFocusRequested() }
    }

    @VisibleForTesting
    internal val statusView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        val hPad = (4 * density).toInt()
        setPadding(hPad, 0, hPad, 0)
        visibility = GONE
    }

    @VisibleForTesting
    internal val submitButton = TextView(context).apply {
        text = "Xong"
        contentDescription = "Áp dụng tìm kiếm"
        gravity = Gravity.CENTER
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        val hPad = (10 * density).toInt()
        setPadding(hPad, 0, hPad, 0)
        setOnClickListener { listener?.onMediaSearchSubmitted(query, mode) }
    }

    @VisibleForTesting
    internal val closeButton = android.widget.ImageView(context).apply {
        contentDescription = "Đóng tìm sticker và GIF"
        scaleType = android.widget.ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        setOnClickListener { listener?.onMediaSearchClosed() }
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val chipMargin = (6 * density).toInt()
        val chipHeight = (barHeight * 0.72f).toInt().coerceAtLeast((26 * density).toInt())
        addView(
            modeChip,
            LayoutParams(LayoutParams.WRAP_CONTENT, chipHeight).apply {
                marginStart = chipMargin
            },
        )
        addView(queryView, LayoutParams(0, barHeight, 1f))
        addView(statusView, LayoutParams(LayoutParams.WRAP_CONTENT, barHeight))
        addView(
            submitButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, chipHeight).apply {
                marginStart = (4 * density).toInt()
            },
        )
        addView(closeButton, LayoutParams(barHeight, barHeight))
        setTheme(theme)
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        setBackgroundColor(newTheme.topBarBg)
        statusView.setTextColor(newTheme.hint)
        VectorIcons.applyTo(closeButton, R.drawable.ic_kb_close, newTheme.topBarText)
        updateModeChip()
        updateSubmitButton()
        showQuery()
    }

    fun setMode(newMode: MediaSearchMode) {
        mode = newMode
        updateModeChip()
        showQuery()
    }

    fun setStatus(text: String?) {
        statusText = text?.trim().orEmpty()
        statusView.text = statusText
        statusView.visibility = if (statusText.isEmpty()) GONE else VISIBLE
    }

    fun type(text: String) {
        query += text
        showQuery()
    }

    /** Xoá một ký tự (kể cả cụm emoji); trả false nếu ô tìm đã trống. */
    fun backspace(): Boolean {
        if (query.isEmpty()) return false
        query = query.dropLast(Graphemes.lastLength(query))
        showQuery()
        return true
    }

    fun clear() {
        query = ""
        showQuery()
    }

    private fun updateModeChip() {
        val isGif = mode == MediaSearchMode.GIF
        modeChip.text = if (isGif) "GIF" else "Kho"
        modeChip.contentDescription = if (isGif) "Chế độ tìm GIF trực tuyến, chạm để chuyển sang kho" else "Chế độ tìm trong kho, chạm để chuyển sang GIF"
        modeChip.setTextColor(if (isGif) VectorIcons.contrastOn(theme.accent) else theme.functionText)
        modeChip.background = pillDrawable(if (isGif) theme.accent else theme.effectiveFunctionKeyFill)
    }

    private fun updateSubmitButton() {
        submitButton.setTextColor(theme.accent)
        submitButton.background = pillDrawable(theme.effectiveFunctionKeyFill)
    }

    private fun pillDrawable(fillColor: Int): GradientDrawable =
        VectorIcons.roundedBg(fillColor, VectorIcons.CORNER_DP * density)

    private fun showQuery() {
        val placeholder = if (mode == MediaSearchMode.GIF) "Tìm GIF" else "Tìm sticker/tag"
        val iconPx = (15 * density).toInt()
        val gapPx = (6 * density).toInt()
        if (query.isEmpty()) {
            queryView.text = placeholder
            queryView.setTextColor(theme.hint)
            VectorIcons.setStartIcon(queryView, R.drawable.ic_kb_search, iconPx, theme.hint, gapPx)
        } else {
            queryView.text = query
            queryView.setTextColor(theme.topBarText)
            VectorIcons.setStartIcon(queryView, R.drawable.ic_kb_search, iconPx, theme.topBarText, gapPx)
        }
    }
}
