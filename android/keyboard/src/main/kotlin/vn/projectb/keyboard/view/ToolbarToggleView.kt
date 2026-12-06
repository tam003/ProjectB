package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import vn.projectb.keyboard.R
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Nút vuông bên trái thanh trên cùng: mở thanh công cụ khi đang hiện gợi ý, quay lại gợi ý khi đang hiện thanh công cụ. */
class ToolbarToggleView(context: Context) : ImageView(context) {
    private val density = resources.displayMetrics.density
    private var theme = ResolvedKeyboardTheme.default(context)

    @VisibleForTesting
    internal var currentIconRes: Int = 0
        private set

    init {
        scaleType = ScaleType.FIT_CENTER
        val pad = (11 * density).toInt()
        setPadding(pad, pad, pad, pad)
        isClickable = true
        isFocusable = true
        setTheme(theme)
    }

    fun setTheme(newTheme: ResolvedKeyboardTheme) {
        theme = newTheme
        setBackgroundColor(newTheme.topBarBg)
        if (currentIconRes != 0) {
            VectorIcons.applyTo(this, currentIconRes, newTheme.topBarText)
        }
    }

    fun showFor(mode: TopBarMode, hasSuggestions: Boolean) {
        when {
            mode == TopBarMode.SUGGESTIONS -> show(R.drawable.ic_kb_grid, "Mở thanh công cụ")
            mode == TopBarMode.TOOLBAR && hasSuggestions -> show(R.drawable.ic_kb_chevron_left, "Quay lại gợi ý")
            else -> visibility = View.GONE
        }
    }

    private fun show(@DrawableRes iconRes: Int, description: String) {
        if (currentIconRes != iconRes || drawable == null) {
            currentIconRes = iconRes
            VectorIcons.applyTo(this, iconRes, theme.topBarText)
        }
        contentDescription = description
        visibility = View.VISIBLE
    }
}
