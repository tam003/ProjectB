package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InputControllerReplaceTest {
    private val user = InMemoryUserStore()
    private val suggester = Suggester(user).apply {
        vietnamese = dict(mapOf("không" to 5000L, "có" to 4000L, "được" to 2000L))
        english = dict(mapOf("the" to 90_000L, "they" to 5_000L, "hello" to 3_000L))
    }
    // Hoàn tác chỉ chạy khi biết chắc vị trí con trỏ.
    private val editor = FakeEditor(positionKnown = true)
    private val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
        flags = SuggestionFlags(autocorrect = true, shortcuts = true, learning = true)
    }

    private fun typeAll(text: String) = text.forEach { controller.onCharacter(it.toString()) }

    @Test
    fun shortcutExpandsOnSpace() {
        typeAll("ko ")
        assertEquals("không ", editor.text)
    }

    @Test
    fun backspaceRightAfterShortcutRestoresAbbreviation() {
        typeAll("ko ")
        controller.onBackspace()
        assertEquals("ko", editor.text)
        assertEquals("", editor.composing)
        assertFalse(user.isKnown("ko"))
        // Chỉ hoàn tác một lần: xoá lùi tiếp là xoá bình thường.
        controller.onBackspace()
        assertEquals("k", editor.text)
    }

    @Test
    fun punctuationAlsoExpandsAndReverts() {
        typeAll("ko,")
        assertEquals("không,", editor.text)
        controller.onBackspace()
        assertEquals("ko", editor.text)
    }

    @Test
    fun shortcutKeepsCase() {
        typeAll("Ko ")
        assertEquals("Không ", editor.text)
    }

    @Test
    fun strokeAbbreviationTypedInTelex() {
        typeAll("ddc ")
        assertEquals("được ", editor.text)
    }

    @Test
    fun noShortcutInEnglishMode() {
        // Chữ tắt mặc định là tiếng Việt: dc, vs trong câu tiếng Anh không được bung ra.
        controller.vietnameseEnabled = false
        typeAll("dc vs ntn ")
        assertEquals("dc vs ntn ", editor.text)
    }

    @Test
    fun noShortcutWhenFlagOff() {
        controller.flags = SuggestionFlags(autocorrect = true)
        typeAll("ko ")
        assertEquals("ko ", editor.text)
    }

    @Test
    fun englishTypoIsAutocorrected() {
        controller.vietnameseEnabled = false
        typeAll("teh ")
        assertEquals("the ", editor.text)
    }

    @Test
    fun backspaceRevertsAutocorrectAndRemembersWord() {
        controller.vietnameseEnabled = false
        typeAll("teh ")
        controller.onBackspace()
        assertEquals("teh", editor.text)
        assertTrue(user.isKnown("teh"))
        typeAll(" teh ")
        assertEquals("teh teh ", editor.text)
    }

    @Test
    fun noAutocorrectWhenFlagOff() {
        controller.vietnameseEnabled = false
        controller.flags = SuggestionFlags(shortcuts = true)
        typeAll("teh ")
        assertEquals("teh ", editor.text)
    }

    @Test
    fun revertSkippedWhenTextChangedUnderneath() {
        typeAll("ko ")
        // App tự chèn chữ vào ô nhập (vd. gắn tên người được nhắc tới).
        editor.commit("x")
        controller.onBackspace()
        assertEquals("không ", editor.text)
    }

    @Test
    fun settingChangesDropRevert() {
        val changes = listOf<(InputController) -> Unit>(
            { it.vietnameseEnabled = false },
            { it.flags = it.flags.copy(suggestions = true) },
            { it.updateConfig(EngineConfig(method = InputMethod.VNI)) },
        )
        for (change in changes) {
            val editor = FakeEditor(positionKnown = true)
            val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
                flags = SuggestionFlags(shortcuts = true)
            }
            "ko ".forEach { controller.onCharacter(it.toString()) }
            change(controller)
            controller.onBackspace()
            assertEquals("không", editor.text)
        }
    }

    @Test
    fun revertSkippedWhenCursorMovedToSameText() {
        val editor = FakeEditor(positionKnown = true)
        val controller = InputController(VietnameseEngine(), editor, suggester, ShortcutExpander()).apply {
            flags = SuggestionFlags(shortcuts = true)
        }
        "ko ko ".forEach { controller.onCharacter(it.toString()) }
        assertEquals("không không ", editor.text)
        // Chữ trước chỗ mới cũng là "không " nhưng không phải chỗ vừa bung gõ tắt.
        editor.moveCursor(6)
        controller.onBackspace()
        assertEquals("khôngkhông ", editor.text)
    }

    @Test
    fun revertSkippedWhenPositionUnknownOrSelectionActive() {
        typeAll("ko ")
        // Tracker trả null khi có vùng chọn (chạm đúp chọn chữ phía sau) hoặc chưa có mốc.
        editor.positionKnown = false
        controller.onBackspace()
        assertEquals("không", editor.text)
    }

    @Test
    fun revertSkippedWhenTextBeforeCursorUnknown() {
        typeAll("ko ")
        editor.textBeforeReadable = false
        controller.onBackspace()
        assertEquals("không", editor.text)
    }

    @Test
    fun vietnameseTypoIsCorrectedWhenWordIsNotRawRestored() {
        controller.updateConfig(EngineConfig(restoreInvalid = false))
        typeAll("khoog ")
        assertEquals("không ", editor.text)
        controller.onBackspace()
        assertEquals("khôg", editor.text)
    }

    @Test
    fun revertReplacesOnlyAfterComposingIsFinished() {
        val checked = ComposeCheckingEditor(editor)
        val controller = InputController(VietnameseEngine(), checked, suggester, ShortcutExpander()).apply {
            flags = SuggestionFlags(shortcuts = true)
        }
        "ko ".forEach { controller.onCharacter(it.toString()) }
        controller.onBackspace()
        assertEquals("ko", editor.text)
        assertEquals(1, checked.replaceCount)
    }

    /** replaceBeforeCursor của IME ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn. */
    private class ComposeCheckingEditor(private val inner: FakeEditor) : EditorPort by inner {
        var replaceCount = 0
            private set

        override fun replaceBeforeCursor(length: Int, text: String) {
            check(inner.composing.isEmpty()) { "replaceBeforeCursor khi còn vùng soạn '${inner.composing}'" }
            replaceCount++
            inner.replaceBeforeCursor(length, text)
        }
    }
}
