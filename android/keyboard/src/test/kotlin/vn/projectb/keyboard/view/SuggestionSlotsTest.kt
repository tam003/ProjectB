package vn.projectb.keyboard.view

import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SuggestionSlotsTest {
    private fun s(text: String) = Suggestion(text, SuggestionKind.COMPLETION, 1.0)

    @Test
    fun bestSuggestionGoesInTheMiddle() {
        assertEquals(listOf("b", "a", "c"), SuggestionSlots.arrange(listOf(s("a"), s("b"), s("c"))).map { it?.text })
        assertEquals(listOf("b", "a", null), SuggestionSlots.arrange(listOf(s("a"), s("b"))).map { it?.text })
        assertEquals(listOf(null, "a", null), SuggestionSlots.arrange(listOf(s("a"))).map { it?.text })
        assertEquals(listOf(null, null, null), SuggestionSlots.arrange(emptyList()).map { it?.text })
    }

    @Test
    fun slotFollowsTouchX() {
        assertEquals(0, SuggestionSlots.slotAt(0f, 300))
        assertEquals(1, SuggestionSlots.slotAt(150f, 300))
        assertEquals(2, SuggestionSlots.slotAt(299f, 300))
        assertEquals(2, SuggestionSlots.slotAt(400f, 300))
        assertEquals(0, SuggestionSlots.slotAt(-5f, 300))
        assertEquals(-1, SuggestionSlots.slotAt(10f, 0))
    }

    @Test
    fun releaseCountsOnlyInsideThePressedSlot() {
        assertTrue(SuggestionSlots.isInside(150f, 20f, slot = 1, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(250f, 20f, slot = 1, width = 300, height = 40))
        // slotAt kẹp toạ độ ngoài thanh về ô ở mép, nhưng thả tay ngoài thanh thì không chọn.
        assertFalse(SuggestionSlots.isInside(400f, 20f, slot = 2, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(-5f, 20f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, -1f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, 40f, slot = 0, width = 300, height = 40))
        assertFalse(SuggestionSlots.isInside(50f, 20f, slot = -1, width = 300, height = 40))
    }
}
