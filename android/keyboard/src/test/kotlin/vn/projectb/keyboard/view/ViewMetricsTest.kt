package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import kotlin.math.roundToInt
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// xxhdpi: ở mdpi mật độ là 1 nên nhầm px với dp không lộ ra.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "xxhdpi")
class ViewMetricsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val density: Float get() = context.resources.displayMetrics.density

    @Test
    fun suggestionTextIs16dp() {
        assertEquals(16f * density, SuggestionStripView(context).labelTextSize)
    }

    // Không đọc được WindowMetrics (dưới API 30): dùng insets gửi tới view.
    @Test
    fun navigationBarInsetIsAddedBelowTheKeys() {
        val keyboard = KeyboardView(context).apply { currentNavInset = { null } }
        val keys = measuredHeight(keyboard)
        ViewCompat.dispatchApplyWindowInsets(keyboard, navInsets(63))
        assertEquals(keys + 63, measuredHeight(keyboard))
        // Đổi kiểu điều hướng (cử chỉ ↔ 3 nút) thì khoảng đệm đổi theo.
        ViewCompat.dispatchApplyWindowInsets(keyboard, navInsets(126))
        assertEquals(keys + 126, measuredHeight(keyboard))
        ViewCompat.dispatchApplyWindowInsets(keyboard, navInsets(0))
        assertEquals(keys, measuredHeight(keyboard))
    }

    // Bản dispatch insets bị lỡ (mở khoá máy, đổi kiểu điều hướng lúc bàn phím ẩn): lúc hiện bàn phím, service gọi
    // refreshInsets và bàn phím lấy theo insets hiện tại của cửa sổ.
    @Test
    fun refreshUsesCurrentWindowInsetsWhenADispatchWasMissed() {
        val keyboard = KeyboardView(context).apply { currentNavInset = { null } }
        val keys = measuredHeight(keyboard)
        ViewCompat.dispatchApplyWindowInsets(keyboard, navInsets(0))
        keyboard.currentNavInset = { 63 }
        keyboard.refreshInsets()
        assertEquals(keys + 63, measuredHeight(keyboard))
    }

    // Cửa sổ IME giữ insets cũ sau khi đổi kiểu điều hướng: số đọc từ WindowMetrics thắng bản insets cũ gửi tới view.
    @Test
    fun windowMetricsWinOverStaleDispatchedInsets() {
        val keyboard = KeyboardView(context).apply { currentNavInset = { 126 } }
        val keys = measuredHeight(KeyboardView(context).apply { currentNavInset = { 0 } })
        ViewCompat.dispatchApplyWindowInsets(keyboard, navInsets(63))
        assertEquals(keys + 126, measuredHeight(keyboard))
    }

    // Đo lại vì lý do khác (đổi bố cục phím) cũng lấy insets hiện tại chứ không giữ số cũ.
    @Test
    fun measureUsesCurrentWindowInsets() {
        val keyboard = KeyboardView(context).apply { currentNavInset = { 0 } }
        val keys = measuredHeight(keyboard)
        keyboard.currentNavInset = { 126 }
        keyboard.requestLayout()
        assertEquals(keys + 126, measuredHeight(keyboard))
    }

    @Test
    fun touchesInsideNavigationInsetDoNotFireBottomRowKeys() {
        val keyboard = KeyboardView(context).apply { currentNavInset = { 126 } }
        var fired = 0
        keyboard.listener = object : KeyboardView.Listener {
            override fun onKey(key: KeySpec) { fired++ }
            override fun onKeyLongPress(key: KeySpec) = false
            override fun onPopupCharacter(key: KeySpec, text: String) = Unit
            override fun onCursorSwipe(steps: Int) = Unit
            override fun onDeleteWordSwipe() = Unit
        }
        val layout = LayoutRepository(context.assets).get("qwerty")
        keyboard.setState(
            KeyboardView.State(
                layout = layout,
                uppercase = false,
                shiftMode = ShiftState.Mode.OFF,
                spaceLabel = "Tiếng Việt",
                enterLabel = "↵",
            ),
        )
        val widthPx = (400 * density).roundToInt()
        val totalHeight = measuredHeight(keyboard)
        keyboard.layout(0, 0, widthPx, totalHeight)

        val now = SystemClock.uptimeMillis()
        val downInNav = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, widthPx - 40f, totalHeight - 20f, 0)
        assertFalse(keyboard.onTouchEvent(downInNav))
        downInNav.recycle()
        assertEquals(0, fired)
    }

    private fun navInsets(bottom: Int): WindowInsetsCompat =
        WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom)).build()

    private fun measuredHeight(view: View): Int {
        view.measure(
            View.MeasureSpec.makeMeasureSpec((400 * density).roundToInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return view.measuredHeight
    }
}
