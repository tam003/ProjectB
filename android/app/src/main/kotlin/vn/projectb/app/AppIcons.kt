package vn.projectb.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource

/** Biểu tượng của app cài đặt: Material Symbols trong res/drawable, cộng vài cái có sẵn trong material-icons-core. */
object AppIcons {
    val keyboard: Painter @Composable get() = painterResource(R.drawable.ic_keyboard)
    val keys: Painter @Composable get() = painterResource(R.drawable.ic_text_fields)
    val vibration: Painter @Composable get() = painterResource(R.drawable.ic_vibration)
    val inputMethod: Painter @Composable get() = painterResource(R.drawable.ic_translate)
    val suggestions: Painter @Composable get() = painterResource(R.drawable.ic_spellcheck)
    val shortcuts: Painter @Composable get() = painterResource(R.drawable.ic_short_text)
    val clipboard: Painter @Composable get() = painterResource(R.drawable.ic_content_paste)
    // Biểu tượng có sẵn trong material-icons-core: không phải tải thêm Material Symbols.
    val stickers: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Face)
    val store: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.ShoppingCart)
    val storage: Painter @Composable get() = painterResource(R.drawable.ic_storage)
    val privacy: Painter @Composable get() = painterResource(R.drawable.ic_shield)
    val themes: Painter @Composable get() = painterResource(R.drawable.ic_palette)
    val about: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Info)
    val settings: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Settings)
}
