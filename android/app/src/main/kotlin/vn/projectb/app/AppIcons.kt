package vn.projectb.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import vn.projectb.keyboard.R as KeyboardR

/** Bộ icon SVG Vector Drawable (`24×24dp`, nét `1.65dp`) dùng đồng nhất cho toàn bộ ứng dụng, không dùng `Icons.*` mặc định. */
object AppIcons {
    // Mục cài đặt & điều hướng chính
    val keyboard: Painter @Composable get() = painterResource(R.drawable.ic_keyboard)
    val layout: Painter @Composable get() = painterResource(R.drawable.ic_layout)
    val keys: Painter @Composable get() = painterResource(R.drawable.ic_keys)
    val vibration: Painter @Composable get() = painterResource(R.drawable.ic_sound)
    val inputMethod: Painter @Composable get() = painterResource(R.drawable.ic_translate)
    val suggestions: Painter @Composable get() = painterResource(R.drawable.ic_sparkles)
    val shortcuts: Painter @Composable get() = painterResource(R.drawable.ic_zap)
    val clipboard: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_clipboard)
    val stickers: Painter @Composable get() = painterResource(R.drawable.ic_sticker)
    val store: Painter @Composable get() = painterResource(R.drawable.ic_store)
    val storage: Painter @Composable get() = painterResource(R.drawable.ic_storage)
    val privacy: Painter @Composable get() = painterResource(R.drawable.ic_shield)
    val themes: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_palette)
    val about: Painter @Composable get() = painterResource(R.drawable.ic_info)
    val settings: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_settings)

    // Điều hướng, thao tác & huy hiệu
    val arrowBack: Painter @Composable get() = painterResource(R.drawable.ic_arrow_back)
    val chevronRight: Painter @Composable get() = painterResource(R.drawable.ic_chevron_right)
    val add: Painter @Composable get() = painterResource(R.drawable.ic_add)
    val close: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_close)
    val check: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_check)
    val circleOutline: Painter @Composable get() = painterResource(R.drawable.ic_circle_outline)
    val moreVert: Painter @Composable get() = painterResource(R.drawable.ic_more_vert)
    val search: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_search)
    val cloud: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_cloud)
    val starFilled: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_star_filled)
    val starOutline: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_star_outline)
    val warning: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_warning)
    val arrowUp: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_arrow_up)
    val arrowDown: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_arrow_down)
    val arrowLeft: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_arrow_left)
    val arrowRight: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_arrow_right)
    val trash: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_trash)
    val pin: Painter @Composable get() = painterResource(KeyboardR.drawable.ic_kb_pin)
    val users: Painter @Composable get() = painterResource(R.drawable.ic_users)
    val verified: Painter @Composable get() = painterResource(R.drawable.ic_verified)
    val ranking: Painter @Composable get() = painterResource(R.drawable.ic_ranking)
    val link: Painter @Composable get() = painterResource(R.drawable.ic_link)
    val sort: Painter @Composable get() = painterResource(R.drawable.ic_sort)
    val grid: Painter @Composable get() = painterResource(R.drawable.ic_grid)
}
