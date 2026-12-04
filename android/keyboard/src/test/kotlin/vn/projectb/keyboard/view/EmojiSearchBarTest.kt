package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiSearchBarTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val events = mutableListOf<String>()
    private val bar = EmojiSearchBar(context).apply {
        listener = object : EmojiSearchBar.Listener {
            override fun onSearchResultPicked(text: String) {
                events += "pick $text"
            }

            override fun onSearchClosed() {
                events += "close"
            }
        }
    }

    @Test
    fun typesAndDeletesWholeCharacters() {
        bar.type("c")
        bar.type("ư")
        bar.type("😀")
        assertEquals("cư😀", bar.query)
        assertTrue(bar.backspace())
        assertEquals("cư", bar.query)
        bar.clear()
        assertEquals("", bar.query)
        assertFalse(bar.backspace())
    }

    @Test
    fun pickingResultAndClosing() {
        bar.setResults(listOf("😀", "😂"))
        bar.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        bar.layout(0, 0, 600, bar.measuredHeight)
        bar.results.findViewHolderForAdapterPosition(1)!!.itemView.performClick()
        bar.closeButton.performClick()
        assertEquals(listOf("pick 😂", "close"), events)
    }
}
