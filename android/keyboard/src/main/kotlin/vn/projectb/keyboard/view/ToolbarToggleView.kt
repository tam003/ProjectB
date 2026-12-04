package vn.projectb.keyboard.view

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

/** Nút vuông bên trái thanh trên cùng: mở thanh công cụ khi đang hiện gợi ý, quay lại gợi ý khi đang hiện thanh công cụ. */
class ToolbarToggleView(context: Context) : TextView(context) {
    init {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20f)
        isClickable = true
        setTheme(ResolvedKeyboardTheme.default(context))
    }

    fun setTheme(theme: ResolvedKeyboardTheme) {
        setTextColor(theme.topBarText)
        setBackgroundColor(theme.topBarBg)
    }

    fun showFor(mode: TopBarMode, hasSuggestions: Boolean) {
        when {
            mode == TopBarMode.SUGGESTIONS -> show("▦", "Mở thanh công cụ")
            mode == TopBarMode.TOOLBAR && hasSuggestions -> show("‹", "Quay lại gợi ý")
            else -> visibility = View.GONE
        }
    }

    private fun show(symbol: String, description: String) {
        text = symbol
        contentDescription = description
        visibility = View.VISIBLE
    }
}
