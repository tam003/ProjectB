package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Insets
import android.graphics.Rect
import android.view.View
import android.view.WindowInsets
import android.view.WindowMetrics
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationBarInsetTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private class NavigationBarFrame(context: Context) : FrameLayout(context)

    @Test
    fun readsNavigationBarFromWindowMetrics() {
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 126))
            .build()
        assertEquals(126, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), insets, 3f)))
    }

    @Test
    fun keepsZeroPaddingWhenGestureIndicatorIsHiddenEvenIfMandatoryGestureExists() {
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 0))
            .setInsetsIgnoringVisibility(WindowInsets.Type.mandatorySystemGestures(), Insets.of(0, 0, 0, 72))
            .build()
        assertEquals(0, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), insets, 3f)))
    }

    @Test
    fun expandsThinPortraitGestureBarToClearImeDismissAndGlobeButtons() {
        // Thanh cử chỉ mảnh ~16dp (48px @3x) trên HyperOS/OneUI/Android 15 nhưng nút ⌄ và 🌐 chiếm tới ~34–42dp.
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .setInsetsIgnoringVisibility(WindowInsets.Type.mandatorySystemGestures(), Insets.of(0, 0, 0, 72))
            .build()
        assertEquals(126, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), insets, 3f)))

        // Thanh 3 nút hoặc khung IME cao hơn (48dp = 144px) vẫn giữ nguyên 144px.
        val threeButton = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 144))
            .build()
        assertEquals(144, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), threeButton, 3f)))
    }

    @Test
    fun shortLandscapeDoesNotForcePortraitImeBarFloor() {
        // Màn hình ngang thấp (360dp = 1080px @3x): chỉ giữ đúng inset báo về để không chiếm diện tích gõ.
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .build()
        assertEquals(48, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 2400, 1080), insets, 3f)))
    }

    @Test
    fun detectsVisibleImeNavBarFrameAndIgnoresEmptyOrHiddenFrames() {
        val decor = FrameLayout(context)
        val keyboard = KeyboardView(context)
        val navFrame = NavigationBarFrame(context)
        decor.addView(keyboard)
        decor.addView(navFrame)
        decor.layout(0, 0, 1080, 2400)
        keyboard.layout(0, 1600, 1080, 2400)
        navFrame.layout(0, 2256, 1080, 2400)

        // Khung rỗng không có nút con hiển thị -> không cộng khoảng trống thừa.
        assertEquals(0, NavigationBarInset.findImeNavBarFrameBottom(keyboard, density = 3f))

        // Có nút con đang hiện (vd nút ⌄ / 🌐) -> trả đúng 144px (48dp).
        val button = View(context)
        navFrame.addView(button)
        button.layout(24, 24, 96, 96)
        assertEquals(144, NavigationBarInset.findImeNavBarFrameBottom(keyboard, density = 3f))

        // Ẩn khung -> quay lại 0.
        navFrame.visibility = View.GONE
        assertEquals(0, NavigationBarInset.findImeNavBarFrameBottom(keyboard, density = 3f))
    }

    // Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ, không từ insets đã gửi tới view (có thể là của lần trước).
    @Test
    fun defaultReadDoesNotDependOnViewInsets() {
        val keyboard = KeyboardView(context)
        assertNotNull(keyboard.currentNavInset(), "view chưa gắn vào cửa sổ vẫn phải đọc được từ WindowMetrics")
    }
}
