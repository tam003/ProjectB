package vn.projectb.keyboard.media

/** Bàn phím mở thẳng màn hình con của app cài đặt (cùng APK) qua extra này. */
object MediaLinks {
    const val EXTRA_ROUTE = "vn.projectb.extra.ROUTE"
    const val STICKERS_ROUTE = "settings/stickers"
    const val THEMES_ROUTE = "themes"
    const val STORE_ROUTE = "store"
    const val STORAGE_ROUTE = "settings/storage"

    private val ALLOWED = setOf(STICKERS_ROUTE, THEMES_ROUTE, STORE_ROUTE, STORAGE_ROUTE)

    /** MainActivity được export: chỉ nhận route trong danh sách, không điều hướng tới route lạ do app khác gửi. */
    fun allowedRoute(route: String?): String? = route?.takeIf { it in ALLOWED }
}
