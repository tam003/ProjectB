package vn.projectb.keyboard.view

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

class KeyboardPaletteTest {
    @Test
    fun dividerIsVisibleOnBackground() {
        for ((name, palette) in listOf("LIGHT" to KeyboardPalette.LIGHT, "DARK" to KeyboardPalette.DARK)) {
            val ratio = contrast(palette.divider, palette.background)
            assertTrue(ratio >= 1.3, "$name: tỉ lệ tương phản $ratio")
        }
    }

    // Tỉ lệ tương phản theo WCAG.
    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((color shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
