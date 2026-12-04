package vn.projectb.keyboard.input

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals

class WordBoundaryTest {
    @Test
    fun wordWithTrailingSpace() {
        assertEquals(5, WordBoundary.lastWordLength("xin chào "))
        assertEquals(4, WordBoundary.lastWordLength("xin chào"))
        assertEquals(6, WordBoundary.lastWordLength("xin chào\u00A0\u00A0"))
    }

    @Test
    fun apostropheAndDigitsStayInTheWord() {
        assertEquals(5, WordBoundary.lastWordLength("I don't"))
        assertEquals(4, WordBoundary.lastWordLength("số 2024"))
    }

    @Test
    fun decomposedAccentsStayInTheWord() {
        val nfd = Normalizer.normalize("tiếng", Normalizer.Form.NFD)
        assertEquals(nfd.length, WordBoundary.lastWordLength("nói $nfd"))
    }

    @Test
    fun punctuationRunIsOneWord() {
        assertEquals(4, WordBoundary.lastWordLength("thật?!. "))
        assertEquals(2, WordBoundary.lastWordLength("a, "))
    }

    @Test
    fun emojiIsDeletedWhole() {
        assertEquals(3, WordBoundary.lastWordLength("vui 😀 "))
        assertEquals("👍🏽".length, WordBoundary.lastWordLength("ok 👍🏽"))
        assertEquals(3, WordBoundary.lastWordLength("vui \u2764\uFE0F "))
        assertEquals(2, WordBoundary.lastWordLength("\u2764\uFE0F"))
    }

    @Test
    fun stopsAtLineBreak() {
        assertEquals(1, WordBoundary.lastWordLength("dòng một\n"))
        assertEquals(2, WordBoundary.lastWordLength("dòng một\n  "))
    }

    @Test
    fun emptyAndSpacesOnly() {
        assertEquals(0, WordBoundary.lastWordLength(""))
        assertEquals(3, WordBoundary.lastWordLength("   "))
    }
}
