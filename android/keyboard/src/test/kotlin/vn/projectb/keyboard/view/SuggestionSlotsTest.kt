package vn.projectb.keyboard.view

import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
