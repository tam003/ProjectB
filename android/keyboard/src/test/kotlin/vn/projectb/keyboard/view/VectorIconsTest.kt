package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import vn.projectb.keyboard.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
class VectorIconsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun allKeyboardVectorDrawablesLoadCleanly() {
        val ids = listOf(
            R.drawable.ic_kb_smile,
            R.drawable.ic_kb_clipboard,
            R.drawable.ic_kb_gif,
            R.drawable.ic_kb_palette,
            R.drawable.ic_kb_cursor_edit,
            R.drawable.ic_kb_one_handed,
            R.drawable.ic_kb_settings,
            R.drawable.ic_kb_grid,
            R.drawable.ic_kb_chevron_left,
            R.drawable.ic_kb_shift,
            R.drawable.ic_kb_shift_filled,
            R.drawable.ic_kb_caps_lock,
            R.drawable.ic_kb_backspace,
            R.drawable.ic_kb_enter,
            R.drawable.ic_kb_globe,
            R.drawable.ic_kb_arrow_left,
            R.drawable.ic_kb_arrow_right,
            R.drawable.ic_kb_arrow_up,
            R.drawable.ic_kb_arrow_down,
            R.drawable.ic_kb_line_start,
            R.drawable.ic_kb_line_end,
            R.drawable.ic_kb_swap_horiz,
            R.drawable.ic_kb_expand,
            R.drawable.ic_kb_clock,
            R.drawable.ic_kb_hand,
            R.drawable.ic_kb_leaf,
            R.drawable.ic_kb_coffee,
            R.drawable.ic_kb_car,
            R.drawable.ic_kb_trophy,
            R.drawable.ic_kb_bulb,
            R.drawable.ic_kb_hash,
            R.drawable.ic_kb_flag,
            R.drawable.ic_kb_kaomoji,
            R.drawable.ic_kb_search,
            R.drawable.ic_kb_close,
            R.drawable.ic_kb_check,
            R.drawable.ic_kb_cloud,
            R.drawable.ic_kb_star_filled,
            R.drawable.ic_kb_star_outline,
            R.drawable.ic_kb_warning,
            R.drawable.ic_kb_pin,
            R.drawable.ic_kb_trash,
        )
        for (id in ids) {
            val drawable = VectorIcons.loadTinted(context, id, Color.BLACK)
            assertNotNull(drawable, "Không nạp được vector drawable id=$id")
        }
    }

    @Test
    fun contrastOnPicksLightOrDarkInkForAccent() {
        assertEquals(Color.WHITE, VectorIcons.contrastOn(0xFF0B7A64.toInt()))
        assertEquals(0xFF0B0C0E.toInt(), VectorIcons.contrastOn(0xFF2DD4A8.toInt()))
    }
}
