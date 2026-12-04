package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SuggestionStripAccessibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun talkBackReadsAndPicksSuggestions() {
        val picked = mutableListOf<String>()
        val strip = SuggestionStripView(context).apply {
            listener = SuggestionStripView.Listener { picked += it.text }
            measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            layout(0, 0, 900, measuredHeight)
            // Gợi ý tốt nhất ở ô giữa (ô 1), thứ hai ở ô 0; ô 2 trống.
            setSuggestions(listOf(Suggestion("không", SuggestionKind.COMPLETION, 1.0), Suggestion("khong", SuggestionKind.TYPED, 0.5)))
        }
        val provider = strip.accessibility.getAccessibilityNodeProvider(strip)!!
        assertEquals("không", provider.createAccessibilityNodeInfo(1)!!.contentDescription)
        assertEquals("khong", provider.createAccessibilityNodeInfo(0)!!.contentDescription)
        assertFalse(provider.performAction(2, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertTrue(provider.performAction(1, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf("không"), picked)
    }
}
