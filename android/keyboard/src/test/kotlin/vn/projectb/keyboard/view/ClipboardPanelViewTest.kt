package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ClipboardItem
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipboardPanelViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val overlay = PopupOverlayView(context)
    private val events = mutableListOf<String>()
    private val panel = ClipboardPanelView(context, overlay).apply {
        listener = object : ClipboardPanelView.Listener {
            override fun onPaste(text: String) {
                events += "paste $text"
            }

            override fun onPin(id: Long, pinned: Boolean) {
                events += "pin $id $pinned"
            }

            override fun onDelete(id: Long) {
                events += "delete $id"
            }

            override fun onClearUnpinned() {
                events += "clear"
            }

            override fun onAlphabet() {
                events += "abc"
            }

            override fun onBackspace() {
                events += "del"
            }
        }
        setItems(
            listOf(
                ClipboardItem(id = 7, text = "địa chỉ nhà", pinned = true, createdAt = 1),
                ClipboardItem(id = 9, text = "mã đơn 123", pinned = false, createdAt = 2),
            ),
        )
    }

    private fun row(position: Int): TextView {
        panel.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 400, 300)
        return panel.list.findViewHolderForAdapterPosition(position)!!.itemView as TextView
    }

    @Test
    fun pinnedItemsAreMarkedAndTapPastes() {
        val pinnedRow = row(0)
        assertEquals("địa chỉ nhà", pinnedRow.text.toString())
        assertEquals("Đã ghim: địa chỉ nhà", pinnedRow.contentDescription)
        kotlin.test.assertNotNull(pinnedRow.compoundDrawablesRelative[0])
        val plainRow = row(1)
        assertEquals("mã đơn 123", plainRow.text.toString())
        kotlin.test.assertNull(plainRow.compoundDrawablesRelative[0])
        plainRow.performClick()
        assertEquals(listOf("paste mã đơn 123"), events)
    }

    @Test
    fun longPressOffersPinAndDelete() {
        row(0).performLongClick()
        assertEquals(listOf("Bỏ ghim", "Xoá"), overlay.labels)
        overlay.pick(0)
        row(1).performLongClick()
        assertEquals(listOf("Ghim", "Xoá"), overlay.labels)
        overlay.pick(1)
        assertEquals(listOf("pin 7 false", "delete 9"), events)
    }

    @Test
    fun messageReplacesList() {
        panel.showMessage("Bộ nhớ tạm đang tắt")
        assertEquals(View.VISIBLE, panel.message.visibility)
        assertEquals(View.GONE, panel.list.visibility)
        panel.showMessage(null)
        assertEquals(View.GONE, panel.message.visibility)
        assertEquals(View.VISIBLE, panel.list.visibility)
    }

    @Test
    fun headerAndBottomBarButtons() {
        panel.clearButton.performClick()
        panel.alphabetButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("clear", "abc", "del"), events)
    }

    @Test
    fun setThemeWithIdenticalThemeDoesNotNotifyAdapter() {
        var changedCount = 0
        panel.list.adapter!!.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() {
                changedCount++
            }
        })

        panel.setTheme(ResolvedKeyboardTheme.default(context))
        assertEquals(0, changedCount)

        panel.setTheme(ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_DARK, BuiltInThemes.DARK_SPEC))
        assertEquals(1, changedCount)
    }
}
