package vn.projectb.keyboard.view

import kotlin.test.Test
import kotlin.test.assertEquals

class TopBarModeTest {
    private fun mode(searching: Boolean = false, suggestions: Boolean = false, requested: Boolean = false) =
        TopBarMode.of(searching, suggestions, requested)

    @Test
    fun searchWinsOverEverything() {
        assertEquals(TopBarMode.SEARCH, mode(searching = true, suggestions = true))
    }

    @Test
    fun suggestionsShowUntilToolbarIsRequested() {
        assertEquals(TopBarMode.SUGGESTIONS, mode(suggestions = true))
        assertEquals(TopBarMode.TOOLBAR, mode(suggestions = true, requested = true))
    }

    @Test
    fun nothingToSuggestShowsToolbar() {
        assertEquals(TopBarMode.TOOLBAR, mode())
    }
}
