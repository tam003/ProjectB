package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PopupOverlayViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // Ô rộng 50 từ x 100: ô 0 ở 100..150, ô 1 ở 150..200, ô 2 ở 200..250; y 150..200.
    private val layout = PopupLayout(
        listOf("👍", "👍🏻", "👍🏼"),
        KeyBounds(100f, 200f, 150f, 250f),
        cellWidth = 50f,
        cellHeight = 50f,
        areaWidth = 1000f,
        minTop = 0f,
    )

    private fun tap(view: PopupOverlayView, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, y, 0)
            view.onTouchEvent(event)
            event.recycle()
        }
    }

    @Test
    fun modalPicksTappedCell() {
        val overlay = PopupOverlayView(context)
        var picked: Int? = null
        overlay.showModal(layout, 0f, 0f) { picked = it }
        tap(overlay, 175f, 175f)
        assertEquals(1, picked)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun modalTapOutsideDismisses() {
        val overlay = PopupOverlayView(context)
        var picked: Int? = null
        overlay.showModal(layout, 0f, 0f) { picked = it }
        tap(overlay, 900f, 900f)
        assertNull(picked)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun keyPopupDoesNotTakeTouches() {
        val overlay = PopupOverlayView(context)
        overlay.show(layout, 0f, 0f, selected = 0)
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 125f, 175f, 0)
        assertFalse(overlay.onTouchEvent(event))
        event.recycle()
    }
}
