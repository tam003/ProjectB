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
        assertTrue(edits.any { it.text == "help" && it.adjacentSubstitution && it.removed == 'o' && it.added == 'p' })
        assertTrue(edits.any { it.text == "held" && !it.adjacentSubstitution })
        assertTrue(edits.any { it.text == "hel" && it.removed == 'o' && it.added == null })
    }

    @Test
    fun marksTranspositionsAndApostropheInsertions() {
        val edits = Edits.distanceOne("youre", "abcdefghijklmnopqrstuvwxyz'".toCharArray())
        assertTrue(edits.any { it.text == "you're" && it.apostropheInsertion })
        assertTrue(edits.any { it.text == "your" && !it.apostropheInsertion && !it.transposition })
        assertTrue(Edits.distanceOne("wnat", alphabet).any { it.text == "want" && it.transposition })
    }

    @Test
    fun marksSameSoundSubstitutions() {
        val edits = Edits.distanceOne("kái", "abcghiklmyá".toCharArray())
        assertTrue(edits.any { it.text == "cái" && it.sameSound })
        assertTrue(edits.any { it.text == "gái" && !it.sameSound })
        assertTrue(Edits.distanceOne("kí", "kyý".toCharArray()).any { it.text == "ký" && it.sameSound })
    }

    @Test
    fun adjacencyIgnoresAccents() {
        assertTrue(KeyboardAdjacency.isAdjacent('ơ', 'p'))
        assertTrue(KeyboardAdjacency.isAdjacent('s', 'đ'))
        assertFalse(KeyboardAdjacency.isAdjacent('o', 'ô'))
        assertFalse(KeyboardAdjacency.isAdjacent('q', 'p'))
    }
}
