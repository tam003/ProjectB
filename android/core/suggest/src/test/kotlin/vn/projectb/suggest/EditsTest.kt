package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditsTest {
    private val alphabet = "abcdefghijklmnopqrstuvwxyz".toCharArray()

    @Test
    fun generatesAllDamerauNeighbours() {
        val edits = Edits.distanceOne("teh", alphabet).map { it.text }.toSet()
        assertTrue("the" in edits)
        assertTrue("te" in edits)
        assertTrue("tech" in edits)
        assertTrue("ten" in edits)
        assertFalse("teh" in edits)
    }

    @Test
    fun marksAdjacentKeySubstitutions() {
        val edits = Edits.distanceOne("helo", alphabet)
        assertTrue(Edit("help", true) in edits)
        assertTrue(Edit("held", false) in edits)
    }

    @Test
    fun adjacencyIgnoresAccents() {
        assertTrue(KeyboardAdjacency.isAdjacent('ơ', 'p'))
        assertTrue(KeyboardAdjacency.isAdjacent('s', 'đ'))
        assertFalse(KeyboardAdjacency.isAdjacent('o', 'ô'))
        assertFalse(KeyboardAdjacency.isAdjacent('q', 'p'))
    }
}
