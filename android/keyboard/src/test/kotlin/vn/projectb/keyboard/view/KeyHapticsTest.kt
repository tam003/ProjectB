package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyHapticsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun tap(view: View, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, y, 0)
            view.onTouchEvent(event)
            event.recycle()
        }
    }

    private fun <T : View> laidOut(view: T, width: Int): T = view.apply {
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, width, measuredHeight)
    }

    @Test
    fun keyboardVibratesOnlyWhenEnabled() {
        val keyboard = laidOut(
            KeyboardView(context).apply {
                currentNavInset = { 0 }
                setState(
                    KeyboardView.State(
                        layout = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText()),
                        uppercase = false,
                        shiftMode = ShiftState.Mode.OFF,
                        spaceLabel = "space",
                        enterLabel = "enter",
                    ),
                )
            },
            1000,
        )
        val felt = mutableListOf<Int>()
        keyboard.haptics.perform = { felt += it }
        tap(keyboard, 50f, 20f)
        assertEquals(listOf(HapticFeedbackConstants.KEYBOARD_TAP), felt)

        keyboard.haptics.enabled = false
        tap(keyboard, 50f, 20f)
        assertEquals(1, felt.size)
    }

    @Test
    fun toolbarRespectsSwitch() {
        val toolbar = laidOut(ToolbarView(context), 700)
        val felt = mutableListOf<Int>()
        toolbar.haptics.perform = { felt += it }
        toolbar.haptics.enabled = false
        tap(toolbar, 50f, 10f)
        assertTrue(felt.isEmpty())
        toolbar.haptics.enabled = true
        tap(toolbar, 50f, 10f)
        assertEquals(listOf(HapticFeedbackConstants.KEYBOARD_TAP), felt)
    }
}
