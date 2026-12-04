package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ToolbarViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val picked = mutableListOf<ToolbarButton>()

    // 7 nút trên bề rộng 700: mỗi nút 100.
    private val toolbar = ToolbarView(context).apply {
        listener = ToolbarView.Listener { picked += it }
        measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 700, measuredHeight)
    }

    private fun tap(x: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, 10f, 0)
            toolbar.onTouchEvent(event)
            event.recycle()
        }
    }

    @Test
    fun tapPicksButtonUnderFinger() {
        tap(50f)
        tap(150f)
        tap(650f)
        assertEquals(listOf(ToolbarButton.EMOJI, ToolbarButton.CLIPBOARD, ToolbarButton.SETTINGS), picked)
    }

    @Test
    fun talkBackReadsAndClicksButtons() {
        val provider = toolbar.accessibility.getAccessibilityNodeProvider(toolbar)!!
        assertEquals("Biểu tượng cảm xúc", provider.createAccessibilityNodeInfo(0)!!.contentDescription)
        assertEquals("Sticker và GIF", provider.createAccessibilityNodeInfo(2)!!.contentDescription)
        assertEquals("Giao diện (sắp có)", provider.createAccessibilityNodeInfo(3)!!.contentDescription)
        assertTrue(provider.performAction(1, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf(ToolbarButton.CLIPBOARD), picked)
    }
}
