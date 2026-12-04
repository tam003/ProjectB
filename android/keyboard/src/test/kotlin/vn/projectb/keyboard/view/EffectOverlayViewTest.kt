package vn.projectb.keyboard.view

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.KeyEffectType
import vn.projectb.data.ThemeFont
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EffectOverlayViewTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun onMeasureAcceptsOnlyExactlyAndReturnsZeroForAtMostOrUnspecified() {
        val overlay = EffectOverlayView(context)

        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1_600, View.MeasureSpec.AT_MOST),
        )
        assertEquals(0, overlay.measuredWidth)
        assertEquals(0, overlay.measuredHeight)

        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        assertEquals(0, overlay.measuredWidth)
        assertEquals(0, overlay.measuredHeight)

        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(420, View.MeasureSpec.EXACTLY),
        )
        assertEquals(800, overlay.measuredWidth)
        assertEquals(420, overlay.measuredHeight)
    }

    @Test
    fun onTouchEventNeverInterceptsTouches() {
        val overlay = EffectOverlayView(context)
        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
        )
        overlay.layout(0, 0, 400, 300)
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
            val ev = MotionEvent.obtain(now, now, action, 200f, 150f, 0)
            assertFalse(overlay.onTouchEvent(ev))
            ev.recycle()
        }
    }

    @Test
    fun drawsAllSixEffectsAndPreviewBubbleWithoutCrash() {
        var fakeClock = 1_000L
        val overlay = EffectOverlayView(context).apply {
            clock = EffectOverlayView.Clock { fakeClock }
            setTheme(ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_OCEAN, BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, true)))
            measure(
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 800, 400)
        }

        val bmp = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        try {
            for (effect in KeyEffectType.entries) {
                overlay.clearEffects()
                bmp.eraseColor(Color.TRANSPARENT)
                overlay.setEffect(effect)
                overlay.triggerKeyEffect(cx = 400f, cy = 220f, left = 360f, top = 190f, right = 440f, bottom = 250f)
                fakeClock += 32L
                overlay.draw(canvas)

                if (effect != KeyEffectType.NONE) {
                    assertTrue(hasNonTransparentPixel(bmp), "$effect phải vẽ được pixel hiển thị trên canvas")
                } else {
                    assertFalse(hasNonTransparentPixel(bmp), "NONE không được vẽ hiệu ứng")
                }
            }

            // Bong bóng phóng to phím ở sát mép trên-trái và mép trên-phải vẫn kẹp gọn trong khung view.
            overlay.clearEffects()
            overlay.setEffect(KeyEffectType.NONE)
            bmp.eraseColor(Color.TRANSPARENT)
            overlay.showKeyPreview("Q", left = 2f, top = 4f, right = 62f, bottom = 58f)
            overlay.draw(canvas)
            assertTrue(hasNonTransparentPixel(bmp), "Bong bóng phím hàng trên sát mép trái phải vẽ được trong khung")

            bmp.eraseColor(Color.TRANSPARENT)
            overlay.showKeyPreview("P", left = 738f, top = 4f, right = 798f, bottom = 58f)
            overlay.draw(canvas)
            assertTrue(hasNonTransparentPixel(bmp), "Bong bóng phím hàng trên sát mép phải phải vẽ được trong khung")

            overlay.hideKeyPreview()
            bmp.eraseColor(Color.TRANSPARENT)
            overlay.draw(canvas)
            assertFalse(hasNonTransparentPixel(bmp), "Sau hideKeyPreview không được vẽ bong bóng nữa")
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun visibilityAggregatedFalseAndDetachedClearEffectsAndPreview() {
        var fakeClock = 5_000L
        val activityController = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = activityController.get()
        val overlay = EffectOverlayView(activity).apply {
            clock = EffectOverlayView.Clock { fakeClock }
        }
        val container = FrameLayout(activity).apply {
            addView(overlay, FrameLayout.LayoutParams(600, 300))
        }
        activity.setContentView(container)
        shadowOf(Looper.getMainLooper()).idle()

        overlay.setEffect(KeyEffectType.STAR)
        overlay.triggerKeyEffect(300f, 150f, 260f, 120f, 340f, 180f)
        overlay.showKeyPreview("A", 260f, 120f, 340f, 180f)
        assertTrue(overlay.engine.hasActiveEffects)
        assertTrue(overlay.isPreviewShowing)

        overlay.onVisibilityAggregated(false)
        assertFalse(overlay.engine.hasActiveEffects)
        assertFalse(overlay.isPreviewShowing)

        // Kích hoạt lại rồi gỡ khỏi cửa sổ: cũng phải dọn sạch hiệu ứng và bong bóng.
        overlay.onVisibilityAggregated(true)
        overlay.setEffect(KeyEffectType.RGB_BORDER)
        overlay.triggerKeyEffect(300f, 150f, 260f, 120f, 340f, 180f)
        overlay.showKeyPreview("Z", 260f, 120f, 340f, 180f)
        fakeClock += 16L
        val bmp = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        overlay.draw(Canvas(bmp))
        bmp.recycle()
        assertTrue(overlay.engine.rgbPhase >= 0f)
        assertTrue(overlay.isPreviewShowing)

        container.removeView(overlay)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(overlay.engine.hasActiveEffects)
        assertFalse(overlay.isPreviewShowing)
        assertEquals(0f, overlay.engine.rgbPhase)
    }

    @Test
    fun setThemeAppliesFontAndSetEffectNoneClearsActiveEffects() {
        val overlay = EffectOverlayView(context).apply {
            measure(
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 800, 400)
        }
        val retro = ResolvedKeyboardTheme.fromSpec(
            BuiltInThemes.ID_RETRO_MONO,
            BuiltInThemes.specFor(BuiltInThemes.ID_RETRO_MONO, isSystemDark = false),
        )
        overlay.setTheme(retro)
        assertEquals(FontCatalog.typeface(context, ThemeFont.JETBRAINS_MONO.id), overlay.previewTypefaceForTest)

        overlay.setEffect(KeyEffectType.KEY_GLOW)
        overlay.triggerKeyEffect(200f, 200f, 160f, 170f, 240f, 230f)
        assertTrue(overlay.engine.hasActiveEffects)

        overlay.setEffect(KeyEffectType.NONE)
        assertFalse(overlay.engine.hasActiveEffects)
    }

    @Test
    fun visibilityAggregatedFalseAndPausedStopRgbBorderFromReschedulingFrames() {
        var fakeClock = 2_000L
        val activityController = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = activityController.get()
        val overlay = EffectOverlayView(activity).apply {
            clock = EffectOverlayView.Clock { fakeClock }
        }
        val container = FrameLayout(activity).apply {
            addView(overlay, FrameLayout.LayoutParams(600, 300))
        }
        activity.setContentView(container)
        shadowOf(Looper.getMainLooper()).idle()

        overlay.setEffect(KeyEffectType.RGB_BORDER)
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        try {
            // Khi gắn cửa sổ, đang hiển thị và không tạm dừng, onDraw phải hẹn khung hình kế tiếp cho RGB_BORDER.
            val initialScheduled = overlay.scheduledAnimationFrameCountForTest
            fakeClock += 16L
            overlay.draw(canvas)
            assertEquals(initialScheduled + 1, overlay.scheduledAnimationFrameCountForTest)

            // Khi onVisibilityAggregated(false), onDraw không được hẹn lại khung hình.
            overlay.onVisibilityAggregated(false)
            shadowOf(Looper.getMainLooper()).idle()
            val afterHidden = overlay.scheduledAnimationFrameCountForTest
            fakeClock += 16L
            overlay.draw(canvas)
            assertEquals(afterHidden, overlay.scheduledAnimationFrameCountForTest)

            // Khi hiển thị tổng hợp trở lại nhưng setPaused(true), onDraw cũng không được hẹn lại khung hình.
            overlay.onVisibilityAggregated(true)
            overlay.setPaused(true)
            shadowOf(Looper.getMainLooper()).idle()
            val afterPaused = overlay.scheduledAnimationFrameCountForTest
            fakeClock += 16L
            overlay.draw(canvas)
            assertEquals(afterPaused, overlay.scheduledAnimationFrameCountForTest)

            // Khi setPaused(false), onDraw phải tiếp tục hẹn khung hình cho RGB_BORDER.
            overlay.setPaused(false)
            shadowOf(Looper.getMainLooper()).idle()
            val afterResumed = overlay.scheduledAnimationFrameCountForTest
            fakeClock += 16L
            overlay.draw(canvas)
            assertEquals(afterResumed + 1, overlay.scheduledAnimationFrameCountForTest)

            // Khi tách khỏi cửa sổ, onDraw không được hẹn lại khung hình.
            container.removeView(overlay)
            shadowOf(Looper.getMainLooper()).idle()
            val afterDetached = overlay.scheduledAnimationFrameCountForTest
            fakeClock += 16L
            overlay.draw(canvas)
            assertEquals(afterDetached, overlay.scheduledAnimationFrameCountForTest)
        } finally {
            bmp.recycle()
            shadowOf(Looper.getMainLooper()).idle()
            activityController.destroy()
        }
    }

    private fun hasNonTransparentPixel(bmp: Bitmap): Boolean {
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return pixels.any { Color.alpha(it) != 0 }
    }
}
