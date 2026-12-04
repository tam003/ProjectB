package vn.projectb.app

import android.net.Uri
import java.util.Locale
import vn.projectb.data.ThemeSlot
import vn.projectb.keyboard.media.MediaLinks

object Routes {
    const val SETTINGS = "settings"
    const val STORE = MediaLinks.STORE_ROUTE
    const val THEMES = MediaLinks.THEMES_ROUTE
    const val THEME_EDITOR = "themes/editor?id={id}&from={from}&slot={slot}"
    const val LAYOUT = "settings/layout"
    const val KEYS = "settings/keys"
    const val FEEDBACK = "settings/feedback"
    const val INPUT_METHOD = "settings/input"
    const val SUGGESTIONS = "settings/suggestions"
    const val SHORTCUTS = "settings/shortcuts"
    const val CLIPBOARD = "settings/clipboard"
    const val STICKERS = MediaLinks.STICKERS_ROUTE
    const val STORAGE = MediaLinks.STORAGE_ROUTE
    const val PRIVACY = "settings/privacy"
    const val ABOUT = "settings/about"
    const val TRY = "try"

    fun themeEditor(id: String? = null, from: String? = null, slot: ThemeSlot? = null): String {
        val parts = buildList {
            if (id != null) add("id=${Uri.encode(id)}")
            if (from != null) add("from=${Uri.encode(from)}")
            if (slot != null) add("slot=${slot.name.lowercase(Locale.ROOT)}")
        }
        return if (parts.isEmpty()) "themes/editor" else "themes/editor?${parts.joinToString("&")}"
    }
}

/** Bật thanh tab Chủ đề / Cài đặt từ M4a (chỉ hiện trên hai màn hình gốc). */
const val SHOW_THEME_TAB = true
