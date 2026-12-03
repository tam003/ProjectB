package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals

class GraphemesTest {
    @Test
    fun emptyTextHasNothingToDelete() {
        assertEquals(0, Graphemes.lastLength(""))
    }

    @Test
    fun plainLetterIsOneUnit() {
        assertEquals(1, Graphemes.lastLength("xin"))
        assertEquals(1, Graphemes.lastLength("chào"))
    }

    @Test
    fun surrogatePairIsDeletedWhole() {
        assertEquals(2, Graphemes.lastLength("a😀"))
    }

    @Test
    fun zwjFamilyIsDeletedWhole() {
        val family = "👨‍👩‍👧"
        assertEquals(family.length, Graphemes.lastLength("hi $family"))
    }

    @Test
    fun flagIsDeletedWhole() {
        assertEquals(4, Graphemes.lastLength("a🇻🇳"))
    }

    @Test
    fun decomposedVowelIsDeletedWithItsMark() {
        assertEquals(2, Graphemes.lastLength("cá"))
    }

    @Test
    fun crlfIsOneCluster() {
        assertEquals(2, Graphemes.lastLength("a\r\n"))
    }
}
