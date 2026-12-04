package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.emoji.Kaomoji
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiPanelViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val catalog = EmojiCatalog.parse(
        listOf(
            "Smileys & Emotion\t😀\t\tmặt cười\tgrinning face",
            "Smileys & Emotion\t😂\t\tcười ra nước mắt\tjoy",
            "People & Body\t👍\t👍🏻 👍🏿\tthích\tthumbs up",
        ).joinToString("\n"),
    )
    private val overlay = PopupOverlayView(context)
    private val events = mutableListOf<String>()
    private val panel = EmojiPanelView(context, overlay).apply {
        listener = object : EmojiPanelView.Listener {
            override fun onEmoji(text: String) {
                events += "emoji $text"
            }

            override fun onAlphabet() {
                events += "abc"
            }

            override fun onSearch() {
                events += "search"
            }

            override fun onBackspace() {
                events += "del"
            }

            override fun onToneChosen(base: String, toned: String) {
                events += "tone $base $toned"
            }
        }
        setCatalog(catalog)
    }

    private fun layOut() {
        panel.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 400, 300)
    }

    private fun cell(position: Int): View {
        layOut()
        return panel.grid.findViewHolderForAdapterPosition(position)!!.itemView
    }

    @Test
    fun opensOnRecentOnlyWhenThereIsSomething() {
        panel.showInitialTab()
        assertEquals(EmojiTab.Group(EmojiGroup.SMILEYS), panel.currentTab)
        panel.setRecent(listOf("😂"))
        panel.showInitialTab()
        assertEquals(EmojiTab.Recent, panel.currentTab)
        assertEquals(listOf("😂"), panel.shown)
    }

    @Test
    fun groupShowsChosenToneAndKaomojiTabShowsFaces() {
        panel.setTones(mapOf("👍" to "👍🏿"))
        panel.selectTab(EmojiTab.Group(EmojiGroup.PEOPLE))
        assertEquals(listOf("👍🏿"), panel.shown)
        panel.selectTab(EmojiTab.Faces)
        assertEquals(Kaomoji.ALL, panel.shown)
    }

    @Test
    fun tapInsertsEmoji() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.SMILEYS))
        cell(1).performClick()
        assertEquals(listOf("emoji 😂"), events)
    }

    @Test
    fun longPressPicksSkinTone() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.PEOPLE))
        cell(0).performLongClick()
        assertEquals(listOf("👍", "👍🏻", "👍🏿"), overlay.labels)
        overlay.pick(2)
        assertEquals(listOf("tone 👍 👍🏿", "emoji 👍🏿"), events)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun longPressWithoutTonesDoesNothing() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.SMILEYS))
        cell(0).performLongClick()
        assertNull(overlay.labels)
    }

    @Test
    fun bottomBarButtons() {
        layOut()
        panel.alphabetButton.performClick()
        panel.searchButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("abc", "search", "del"), events)
    }
}
