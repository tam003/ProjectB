package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals

// Máy cao 914dp: nửa màn hình đủ cho 130%, không bị giới hạn. Mật độ 1.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class KeyboardViewAppearanceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val typed = mutableListOf<KeySpec>()

    private fun view(appearance: KeyboardView.Appearance, navInset: Int = 0, reserve: Boolean = true) = KeyboardView(context).apply {
        currentNavInset = { navInset }
        reserveNavigationInset = reserve
        listener = object : KeyboardView.Listener {
            override fun onKey(key: KeySpec) {
                typed += key
            }

            override fun onKeyLongPress(key: KeySpec): Boolean = false

            override fun onPopupCharacter(key: KeySpec, text: String) = Unit

            override fun onCursorSwipe(steps: Int) = Unit

            override fun onDeleteWordSwipe() = Unit
        }
        setState(KeyboardView.State(qwerty, uppercase = false, shiftMode = ShiftState.Mode.OFF, spaceLabel = "space", enterLabel = "enter"))
        setAppearance(appearance)
        measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 1000, measuredHeight)
    }

    @Test
    fun heightFollowsPercent() {
        assertEquals(4 * 54, view(KeyboardView.Appearance()).measuredHeight)
        assertEquals(173, view(KeyboardView.Appearance(heightPercent = 80)).measuredHeight) // 4 × 43,2
        assertEquals(281, view(KeyboardView.Appearance(heightPercent = 130)).measuredHeight) // 4 × 70,2
    }

    @Test
    fun oneHandedPutsSideButtonsInTheEmptyStrip() {
        val keyboard = view(KeyboardView.Appearance(oneHanded = OneHanded.RIGHT))
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, 100f, 20f, 0)
            keyboard.onTouchEvent(event)
            event.recycle()
        }
        assertEquals(listOf(KeyCode.ONE_HANDED_SWITCH), typed.map { it.code })
    }

    // Khung xem trước trong app nằm giữa màn hình: không chừa chỗ cho thanh điều hướng.
    @Test
    fun previewDoesNotReserveNavigationBar() {
        assertEquals(4 * 54 + 63, view(KeyboardView.Appearance(), navInset = 63).measuredHeight)
        assertEquals(4 * 54, view(KeyboardView.Appearance(), navInset = 63, reserve = false).measuredHeight)
    }
}
