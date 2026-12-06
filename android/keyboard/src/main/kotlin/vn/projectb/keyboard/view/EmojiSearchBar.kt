package vn.projectb.keyboard.view

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Ô tìm emoji ở thanh trên cùng. Giữ chuỗi tìm ở đây: chữ gõ vào ô này không đi qua ô nhập của app. */
class EmojiSearchBar(context: Context) : LinearLayout(context) {
    interface Listener {
        fun onSearchResultPicked(text: String)

        fun onSearchClosed()
    }

    var listener: Listener? = null

    var query: String = ""
        private set

    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private val queryView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(barHeight / 4, 0, barHeight / 4, 0)
    }
    private val adapter = EmojiCellAdapter(
        cellWidth = barHeight,
        cellHeight = barHeight,
        textColor = theme.topBarText,
        onClick = { listener?.onSearchResultPicked(it) },
    ).apply { textSizeSp = 22f }

    @VisibleForTesting
    internal val results = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        adapter = this@EmojiSearchBar.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val closeButton = ImageView(context).apply {
        contentDescription = "Đóng tìm emoji"
        scaleType = ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        setOnClickListener { listener?.onSearchClosed() }
    }

    init {
        orientation = HORIZONTAL
        addView(queryView, LayoutParams(0, barHeight, 2f))
        addView(results, LayoutParams(0, barHeight, 5f))
        addView(closeButton, LayoutParams(barHeight, barHeight))
        setTheme(theme)
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        setBackgroundColor(newTheme.topBarBg)
        VectorIcons.applyTo(closeButton, R.drawable.ic_kb_close, newTheme.topBarText)
        adapter.setTextColor(newTheme.topBarText)
        showQuery()
    }

    fun type(text: String) {
        query += text
        showQuery()
    }

    /** Xoá một ký tự (cả cụm emoji); trả false nếu ô đã trống. */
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

    fun setResults(items: List<String>) {
        adapter.items = items
        results.scrollToPosition(0)
    }

    private fun showQuery() {
        val iconPx = (16 * density).toInt()
        val gapPx = (6 * density).toInt()
        if (query.isEmpty()) {
            queryView.text = "Tìm emoji"
            queryView.setTextColor(theme.hint)
            VectorIcons.setStartIcon(queryView, R.drawable.ic_kb_search, iconPx, theme.hint, gapPx)
        } else {
            queryView.text = query
            queryView.setTextColor(theme.topBarText)
            VectorIcons.setStartIcon(queryView, R.drawable.ic_kb_search, iconPx, theme.topBarText, gapPx)
        }
    }
}
