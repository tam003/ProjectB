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
class MediaSearchBarTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val events = mutableListOf<String>()
    private val bar = MediaSearchBar(context).apply {
        listener = object : MediaSearchBar.Listener {
            override fun onMediaSearchModeChanged(mode: MediaSearchMode) {
                events += "mode:$mode"
            }

            override fun onMediaSearchSubmitted(query: String, mode: MediaSearchMode) {
                events += "submit:$mode:$query"
            }

            override fun onMediaSearchFocusRequested() {
                events += "focus"
            }

            override fun onMediaSearchClosed() {
                events += "close"
            }
        }
    }

    @Test
    fun typesDeletesGraphemesAndSwitchesPlaceholdersByMode() {
        assertEquals("Kho", bar.modeChip.text.toString())
        assertEquals("🔍 Tìm sticker/tag", bar.queryView.text.toString())

        bar.type("m")
        bar.type("è")
        bar.type("o")
        bar.type("🐱")
        assertEquals("mèo🐱", bar.query)
        assertEquals("🔍 mèo🐱", bar.queryView.text.toString())

        assertTrue(bar.backspace())
        assertEquals("mèo", bar.query)
        bar.clear()
        assertEquals("", bar.query)
        assertFalse(bar.backspace())

        bar.setMode(MediaSearchMode.GIF)
        assertEquals("GIF", bar.modeChip.text.toString())
        assertEquals("🔍 Tìm GIF", bar.queryView.text.toString())
    }

    @Test
    fun clickingControlsFiresListenerEvents() {
        bar.setStatus("3 kết quả")
        assertEquals(View.VISIBLE, bar.statusView.visibility)
        assertEquals("3 kết quả", bar.statusView.text.toString())

        bar.modeChip.performClick()
        bar.type("cuoi")
        bar.submitButton.performClick()
        bar.queryView.performClick()
        bar.closeButton.performClick()

        assertEquals(
            listOf("mode:GIF", "submit:GIF:cuoi", "focus", "close"),
            events,
        )
    }
}
