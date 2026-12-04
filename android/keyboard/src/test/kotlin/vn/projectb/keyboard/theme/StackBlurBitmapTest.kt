package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StackBlurBitmapTest {
    @Test
    fun zeroRadiusReturnsDistinctCopyWithoutRecyclingSource() {
        val source = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val out = StackBlur.blurBitmap(source, radius = 0)
        try {
            assertNotSame(source, out)
            assertFalse(source.isRecycled)
            assertFalse(out.isRecycled)
            assertEquals(Bitmap.Config.ARGB_8888, out.config)
            assertEquals(Color.BLUE, out.getPixel(8, 8))
        } finally {
            if (!out.isRecycled) out.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    @Test
    fun highContrastImageIsBlurredWithoutRecyclingSource() {
        val w = 40
        val h = 20
        val source = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                source.setPixel(x, y, if (x < w / 2) Color.BLACK else Color.WHITE)
            }
        }
        val out = StackBlur.blurBitmap(source, radius = 10)
        try {
            assertNotSame(source, out)
            assertFalse(source.isRecycled)
            assertFalse(out.isRecycled)
            assertEquals(Bitmap.Config.ARGB_8888, out.config)
            val leftMid = Color.red(out.getPixel(out.width / 2 - 1, out.height / 2))
            val rightMid = Color.red(out.getPixel(out.width / 2, out.height / 2))
            assertTrue(leftMid in 10..245, "Biên trái phải được làm mờ, thực tế=$leftMid")
            assertTrue(rightMid in 10..245, "Biên phải phải được làm mờ, thực tế=$rightMid")
        } finally {
            if (!out.isRecycled) out.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    @Test
    fun tiny2x2Rgb565BitmapDoesNotRecycleSourceAndReturnsArgb8888() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.GREEN)
        }
        val out = StackBlur.blurBitmap(source, radius = 8)
        try {
            assertNotSame(source, out)
            assertFalse(source.isRecycled, "Không bao giờ được recycle bitmap nguồn")
            assertFalse(out.isRecycled)
            assertEquals(Bitmap.Config.ARGB_8888, out.config)
            assertEquals(2, out.width)
            assertEquals(2, out.height)
        } finally {
            if (!out.isRecycled) out.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    @Test
    fun singlePixel1x1BitmapReturnsSafelyWithoutRecyclingSource() {
        val source = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.RED)
        }
        val out = StackBlur.blurBitmap(source, radius = 12)
        try {
            assertNotSame(source, out)
            assertFalse(source.isRecycled)
            assertFalse(out.isRecycled)
            assertEquals(Bitmap.Config.ARGB_8888, out.config)
            assertEquals(Color.RED, out.getPixel(0, 0))
        } finally {
            if (!out.isRecycled) out.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }
}
