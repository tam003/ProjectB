package vn.projectb.keyboard.media

/** Bàn phím mở thẳng màn hình Sticker và GIF của app cài đặt (cùng APK) qua extra này. */
object MediaLinks {
    const val EXTRA_ROUTE = "vn.projectb.extra.ROUTE"
    const val STICKERS_ROUTE = "settings/stickers"

    /** MainActivity được export: chỉ nhận route trong danh sách, không điều hướng tới route lạ do app khác gửi. */
    fun allowedRoute(route: String?): String? = route?.takeIf { it == STICKERS_ROUTE }
}
