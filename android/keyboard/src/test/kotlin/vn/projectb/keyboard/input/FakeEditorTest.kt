package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Các test của InputController dựa vào FakeEditor cư xử như InputConnection thật ở những chỗ dễ sai này. */
class FakeEditorTest {
    @Test
    fun refusedComposingRegionLeavesNothingComposing() {
        val editor = FakeEditor("viêt").apply { acceptsComposingRegion = false }
        assertFalse(editor.setComposingRegion(0, 4))
        assertEquals("", editor.composing)
        // Ô nhập không nhận vùng soạn nên setComposing chèn ở con trỏ chứ không thay từ cũ.
        editor.setComposing("việt")
        assertEquals("viêtviệt", editor.text)
    }

    @Test
    fun acceptedComposingRegionIsReplacedBySetComposing() {
        val editor = FakeEditor("viêt")
        assertTrue(editor.setComposingRegion(0, 4))
        editor.setComposing("việt")
        assertEquals("việt", editor.text)
    }

    @Test
    fun composingRegionIsNormalisedLikeBaseInputConnection() {
        val editor = FakeEditor("xin chao")
        editor.setComposingRegion(8, 4)
        assertEquals("chao", editor.composing)
        editor.setComposingRegion(-3, 99)
        assertEquals("xin chao", editor.composing)
        editor.setComposingRegion(2, 2)
        assertEquals("", editor.composing)
    }

    @Test
    fun unreadableTextIsNullNotEmpty() {
        val editor = FakeEditor("ab").apply { moveCursor(1) }
        assertEquals("a", editor.textBeforeCursor(5))
        assertEquals("b", editor.textAfterCursor(5))
        editor.textBeforeReadable = false
        editor.textAfterReadable = false
        assertNull(editor.textBeforeCursor(5))
        assertNull(editor.textAfterCursor(5))
    }

    @Test
    fun replaceBeforeCursorRequiresNoComposing() {
        val editor = FakeEditor("the ")
        editor.setComposing("x")
        assertFailsWith<IllegalStateException> { editor.replaceBeforeCursor(1, "y") }
        editor.finishComposing()
        editor.replaceBeforeCursor(1, "")
        assertEquals("the ", editor.text)
    }
}
