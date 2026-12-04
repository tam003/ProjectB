package vn.projectb.keyboard.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StackBlurTest {
    @Test
    fun solidColorRemainsUnchangedAfterBlur() {
        val color = 0xFF336699.toInt()
        val pixels = IntArray(16 * 12) { color }
        StackBlur.blurPixels(pixels, 16, 12, radius = 6)
        for (p in pixels) assertEquals(color, p)
    }

    @Test
    fun sharpEdgeIsSmoothedOut() {
        val w = 20
        val h = 10
        val pixels = IntArray(w * h) { idx ->
            if (idx % w < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        StackBlur.blurPixels(pixels, w, h, radius = 4)
        val midLeft = pixels[5 * w + (w / 2 - 1)] and 0xFF
        val midRight = pixels[5 * w + (w / 2)] and 0xFF
        assertTrue(midLeft in 20..235, "Biên trái phải được làm mờ, thực tế=$midLeft")
        assertTrue(midRight in 20..235, "Biên phải phải được làm mờ, thực tế=$midRight")
    }

    @Test
    fun handlesTinyImagesAndZeroRadiusSafely() {
        val single = intArrayOf(0xFF123456.toInt())
        StackBlur.blurPixels(single, 1, 1, radius = 10)
        assertEquals(0xFF123456.toInt(), single[0])

        val two = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        StackBlur.blurPixels(two, 2, 1, radius = 0)
        assertEquals(0xFF000000.toInt(), two[0])
        assertEquals(0xFFFFFFFF.toInt(), two[1])
    }

    @Test
    fun hugeRadiusIsBoundedWithoutIntegerOverflow() {
        val color = 0xFF224466.toInt()
        val pixels = IntArray(8 * 8) { color }
        StackBlur.blurPixels(pixels, 8, 8, radius = 10_000)
        for (p in pixels) assertEquals(color, p)
    }
}
