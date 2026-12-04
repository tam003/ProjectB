package vn.projectb.app

import vn.projectb.keyboard.media.MediaLinks

object Routes {
    const val SETTINGS = "settings"
    const val THEMES = "themes"
    const val LAYOUT = "settings/layout"
    const val KEYS = "settings/keys"
    const val FEEDBACK = "settings/feedback"
    const val INPUT_METHOD = "settings/input"
    const val SUGGESTIONS = "settings/suggestions"
    const val SHORTCUTS = "settings/shortcuts"
    const val CLIPBOARD = "settings/clipboard"
    const val STICKERS = MediaLinks.STICKERS_ROUTE
    const val PRIVACY = "settings/privacy"
    const val ABOUT = "settings/about"
    const val TRY = "try"
}

/** Tab Chủ đề có nội dung từ M4; ở M3 thanh tab dưới ẩn hẳn, chỉ còn trang Cài đặt. */
const val SHOW_THEME_TAB = false
