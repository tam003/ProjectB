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
    fun refusedRecomposeLeavesTextAndNothingComposing() {
        val editor = FakeEditor("viêt").apply { acceptsRecompose = false }
        assertFalse(editor.recomposeBeforeCursor(4, "viêt"))
        assertEquals("", editor.composing)
        // Không có vùng soạn nên setComposing chèn ở con trỏ chứ không thay từ cũ.
        editor.setComposing("việt")
        assertEquals("viêtviệt", editor.text)
    }

    @Test
    fun recomposeWorksAtRealCursorEvenWhenPositionIsStale() {
        val editor = FakeEditor("viet nam ", positionKnown = true)
        editor.moveCursorUnreported(4)
        assertEquals(9, editor.cursorPosition())
        assertTrue(editor.recomposeBeforeCursor(4, "viet"))
        assertEquals("viet", editor.composing)
        editor.setComposing("việt")
        assertEquals("việt nam ", editor.text)
    }

    @Test
    fun recomposeCanDropTrailingSpace() {
        val editor = FakeEditor("xin chao ")
        assertTrue(editor.recomposeBeforeCursor(5, "chao"))
        assertEquals("xin chao", editor.text)
        assertEquals("chao", editor.composing)
        assertFailsWith<IllegalStateException> { editor.recomposeBeforeCursor(4, "chao") }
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
