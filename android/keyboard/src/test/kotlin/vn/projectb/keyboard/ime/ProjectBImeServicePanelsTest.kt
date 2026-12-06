package vn.projectb.keyboard.ime

import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.view.ClipboardPanelView
import vn.projectb.keyboard.view.EmojiPanelView
import vn.projectb.keyboard.view.EmojiSearchBar
import vn.projectb.keyboard.view.EmojiTab
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.SuggestionStripView
import vn.projectb.keyboard.view.ThemePanelView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarToggleView
import vn.projectb.keyboard.view.ToolbarView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServicePanelsTest {
    private lateinit var serviceController: ServiceController<ProjectBImeService>
    private lateinit var service: ProjectBImeService
    private lateinit var root: View

    @Before
    fun setUp() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        UserData::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        serviceController = Robolectric.buildService(ProjectBImeService::class.java).create()
        service = serviceController.get()
        root = service.onCreateInputView()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        serviceController.destroy()
    }

    // Hàm inline không gọi đệ quy được: phần tìm theo Class, phần reified chỉ bọc lại.
    private fun <T : View> find(type: Class<T>, view: View): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    private inline fun <reified T : View> find(): T? = find(T::class.java, root)

    private inline fun <reified T : View> visibility(): Int? = find<T>()?.visibility

    @Test
    fun nothingToSuggestShowsToolbarWithoutToggle() {
        assertEquals(View.VISIBLE, visibility<ToolbarView>())
        assertEquals(View.GONE, visibility<SuggestionStripView>())
        assertEquals(View.GONE, visibility<ToolbarToggleView>())
        assertNull(find<EmojiPanelView>(), "bảng emoji chỉ tạo khi mở lần đầu")
    }

    @Test
    fun emojiPanelReplacesKeysAndAbcReturns() {
        service.onToolbarButton(ToolbarButton.EMOJI)
        assertEquals(View.VISIBLE, visibility<EmojiPanelView>())
        assertEquals(View.INVISIBLE, visibility<KeyboardView>())
        service.onAlphabet()
        assertEquals(View.GONE, visibility<EmojiPanelView>())
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
    }

    @Test
    fun abcFromPanelReturnsToAlphabetEvenIfOpenedFromEditPage() {
        service.onToolbarButton(ToolbarButton.EDIT)
        assertEquals(5, find<KeyboardView>()?.let { v ->
            val field = KeyboardView::class.java.getDeclaredField("state").apply { isAccessible = true }
            (field.get(v) as KeyboardView.State).layout.rows.last().keys.size
        })
        service.onToolbarButton(ToolbarButton.EMOJI)
        service.onAlphabet()
        // Quay về bàn phím chữ (hàng cuối có 6 phím: ?123, 🌐, ',', space, '.', Enter), không kẹt ở trang sửa (5 phím).
        val lastRowKeys = KeyboardView::class.java.getDeclaredField("state").apply { isAccessible = true }.let {
            (it.get(find<KeyboardView>()) as KeyboardView.State).layout.rows.last().keys.size
        }
        assertEquals(6, lastRowKeys)
    }

    @Test
    fun toggleSwitchesBetweenSuggestionsAndToolbarWhileKeepingToggleVisible() {
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
        service.onKey(KeySpec(label = "a"))
        val toggle = assertNotNull(find<ToolbarToggleView>())
        assertEquals(View.VISIBLE, visibility<SuggestionStripView>())
        assertEquals(View.VISIBLE, toggle.visibility)
        assertEquals(vn.projectb.keyboard.R.drawable.ic_kb_grid, toggle.currentIconRes)
        assertEquals("Mở thanh công cụ", toggle.contentDescription)

        toggle.performClick()
        assertEquals(View.VISIBLE, visibility<ToolbarView>())
        assertEquals(View.GONE, visibility<SuggestionStripView>())
        assertEquals(View.VISIBLE, toggle.visibility)
        assertEquals(vn.projectb.keyboard.R.drawable.ic_kb_chevron_left, toggle.currentIconRes)
        assertEquals("Quay lại gợi ý", toggle.contentDescription)

        toggle.performClick()
        assertEquals(View.VISIBLE, visibility<SuggestionStripView>())
        assertEquals(vn.projectb.keyboard.R.drawable.ic_kb_grid, toggle.currentIconRes)
    }

    @Test
    fun clipboardPanelShowsMessageUntilDataIsOpen() {
        service.onToolbarButton(ToolbarButton.CLIPBOARD)
        val panel = assertNotNull(find<ClipboardPanelView>())
        assertEquals(View.VISIBLE, panel.visibility)
        assertEquals(View.VISIBLE, panel.message.visibility)
    }

    @Test
    fun searchTakesLettersAndClosesBackToEmoji() {
        service.onToolbarButton(ToolbarButton.EMOJI)
        service.onSearch()
        val bar = assertNotNull(find<EmojiSearchBar>())
        assertEquals(View.VISIBLE, bar.visibility)
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
        assertEquals(View.GONE, visibility<ToolbarView>())
        service.onKey(KeySpec(label = "c"))
        service.onKey(KeySpec(label = "u"))
        assertEquals("cu", bar.query)
        service.onSearchClosed()
        assertEquals(View.GONE, bar.visibility)
        assertEquals(View.VISIBLE, visibility<EmojiPanelView>())
    }

    @Test
    fun themePanelReplacesKeysAndAbcReturns() {
        service.onToolbarButton(ToolbarButton.THEME)
        assertEquals(View.VISIBLE, visibility<ThemePanelView>())
        assertEquals(View.INVISIBLE, visibility<KeyboardView>())
        service.onAlphabet()
        assertEquals(View.GONE, visibility<ThemePanelView>())
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
    }

    @Test
    fun recentEmojiAndTonesUpdateAfterUserDataLoads() {
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
        val userDataField = ProjectBImeService::class.java.getDeclaredField("userData").apply { isAccessible = true }
        val recentField = ProjectBImeService::class.java.getDeclaredField("recentEmoji").apply { isAccessible = true }
        val tonesField = ProjectBImeService::class.java.getDeclaredField("emojiTones").apply { isAccessible = true }

        val deadline = System.currentTimeMillis() + 3_000
        while (userDataField.get(service) == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertNotNull(userDataField.get(service), "userData phải nạp xong sau onStartInputView")

        service.onToolbarButton(ToolbarButton.EMOJI)
        service.onEmoji("😀")
        service.onToneChosen("👍", "👍🏽")

        val updateDeadline = System.currentTimeMillis() + 3_000
        while (
            ("😀" !in (recentField.get(service) as List<*>) || (tonesField.get(service) as Map<*, *>)["👍"] != "👍🏽") &&
            System.currentTimeMillis() < updateDeadline
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        service.onAlphabet()
        service.onToolbarButton(ToolbarButton.EMOJI)
        val panel = assertNotNull(find<EmojiPanelView>())
        assertEquals(EmojiTab.Recent, panel.currentTab)
        assertTrue("😀" in panel.shown, "Expected 😀 in recent panel but was ${panel.shown}")
        assertEquals("👍🏽", (tonesField.get(service) as Map<*, *>)["👍"])
    }
}
