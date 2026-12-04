package vn.projectb.data

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CropMathTest {
    @Test
    fun centerCropCoversViewportWithNoWhitespace() {
        val rect = CropMath.toNormalizedRect(CropState(), imageW = 1000f, imageH = 1000f, viewportW = 400f, viewportH = 200f)
        assertEquals(0f, rect.left, 1e-4f)
        assertEquals(1f, rect.right, 1e-4f)
        assertEquals(0.25f, rect.top, 1e-4f)
        assertEquals(0.75f, rect.bottom, 1e-4f)
    }

    @Test
    fun clampPreventsPanningOutsideImageBoundsAndCapsScale() {
        val clamped = CropMath.clamp(
            CropState(scale = 0.2f, offsetX = 5_000f, offsetY = -5_000f),
            imageW = 1000f,
            imageH = 1000f,
            viewportW = 400f,
            viewportH = 200f,
        )
        assertEquals(1f, clamped.scale, 1e-4f)
        assertEquals(0f, clamped.offsetX, 1e-4f)
        // Ảnh vuông phủ viewport 400x200 => ảnh vẽ cao 400, dư 100px mỗi trên/dưới.
        assertEquals(-100f, clamped.offsetY, 1e-4f)

        val rect = CropMath.toNormalizedRect(clamped, 1000f, 1000f, 400f, 200f)
        assertTrue(rect.left >= 0f && rect.top >= 0f && rect.right <= 1f && rect.bottom <= 1f)
        assertTrue(abs(rect.bottom - 1f) < 1e-4f)

        val zoomedMax = CropMath.clamp(CropState(scale = 99f), 1000f, 500f, 400f, 200f)
        assertEquals(CropMath.MAX_SCALE, zoomedMax.scale, 1e-4f)
    }

    @Test
    fun zoomInHalvesVisibleNormalizedArea() {
        val r1 = CropMath.toNormalizedRect(CropState(scale = 1f), 800f, 400f, 400f, 200f)
        val r2 = CropMath.toNormalizedRect(CropState(scale = 2f), 800f, 400f, 400f, 200f)
        assertEquals(1f, r1.right - r1.left, 1e-4f)
        assertEquals(0.5f, r2.right - r2.left, 1e-4f)
        assertEquals(0.5f, r2.bottom - r2.top, 1e-4f)
    }

    @Test
    fun nonFiniteInputsFallbackSafelyWithoutNaN() {
        val clamped = CropMath.clamp(
            CropState(scale = Float.NaN, offsetX = Float.POSITIVE_INFINITY, offsetY = Float.NEGATIVE_INFINITY),
            imageW = 1000f,
            imageH = 500f,
            viewportW = 400f,
            viewportH = 200f,
        )
        assertTrue(clamped.scale.isFinite() && clamped.offsetX.isFinite() && clamped.offsetY.isFinite())
        assertEquals(1f, clamped.scale, 1e-4f)
        assertEquals(0f, clamped.offsetX, 1e-4f)
        assertEquals(0f, clamped.offsetY, 1e-4f)

        val badDimsClamp = CropMath.clamp(CropState(scale = 2f), Float.NaN, 500f, 400f, Float.POSITIVE_INFINITY)
        assertEquals(CropState(), badDimsClamp)

        val rect = CropMath.toNormalizedRect(
            CropState(scale = Float.NaN, offsetX = Float.NaN, offsetY = Float.POSITIVE_INFINITY),
            imageW = 1000f,
            imageH = 500f,
            viewportW = 400f,
            viewportH = 200f,
        )
        assertEquals(NormalizedRect(0f, 0f, 1f, 1f), rect)

        val badDimsRect = CropMath.toNormalizedRect(CropState(), Float.NaN, 500f, 400f, 200f)
        assertEquals(NormalizedRect(0f, 0f, 1f, 1f), badDimsRect)
    }
}
