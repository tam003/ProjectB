package vn.projectb.keyboard.view

import android.content.Context
import android.content.res.Configuration

internal data class KeyboardPalette(
    val background: Int,
    val key: Int,
    val functionKey: Int,
    val divider: Int,
    val pressed: Int,
    val text: Int,
    val accent: Int,
    val hint: Int,
) {
    companion object {
        val LIGHT = KeyboardPalette(
            background = 0xFFE8EAED.toInt(),
            key = 0xFFFFFFFF.toInt(),
            functionKey = 0xFFC7CBD1.toInt(),
            divider = 0xFFC7CBD1.toInt(),
            pressed = 0xFFB0B5BC.toInt(),
            text = 0xFF202124.toInt(),
            accent = 0xFF8AB4F8.toInt(),
            hint = 0xFF5F6368.toInt(),
        )

        val DARK = KeyboardPalette(
            background = 0xFF202124.toInt(),
            key = 0xFF3C4043.toInt(),
            functionKey = 0xFF2D2F31.toInt(),
            // Màu phím chức năng gần như trùng nền tối nên vạch ngăn cần màu riêng.
            divider = 0xFF4A4D51.toInt(),
            pressed = 0xFF5F6368.toInt(),
            text = 0xFFE8EAED.toInt(),
            accent = 0xFF1A73E8.toInt(),
            hint = 0xFF9AA0A6.toInt(),
        )

        fun of(context: Context): KeyboardPalette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (night == Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
        }
    }
}
