package vn.projectb.suggest

import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DictionaryTest {
    private fun sample(): Dictionary {
        val unigrams = mapOf(
            "không" to 1000L, "khống" to 20L, "khóc" to 50L, "là" to 900L, "có" to 800L, "người" to 700L, "ta" to 10L,
        )
        val bigrams = mapOf(
            ("không" to "có") to 300L, ("không" to "là") to 30L, ("là" to "người") to 100L, ("x" to "có") to 5L,
        )
        val out = ByteArrayOutputStream()
        DictionaryWriter.write(unigrams, bigrams, out)
        return Dictionary.load(out.toByteArray())
    }

    @Test
    fun roundTripsWordsAndFrequencies() {
        val dict = sample()
        assertEquals(7, dict.size)
        val id = dict.idOf("không")
        assertEquals("không", dict.word(id))
        assertEquals(255, dict.frequency(id))
        assertTrue(dict.frequency(dict.idOf("ta")) < dict.frequency(dict.idOf("khóc")))
        assertEquals(-1, dict.idOf("khongg"))
        assertEquals(1000.0, dict.approxCount(id), 1.0)
    }

    @Test
    fun exactPrefixOrderedByFrequency() {
        val dict = sample()
        assertEquals(listOf("không", "khóc", "khống"), dict.completions("kh", 5).map(dict::word))
        assertEquals(listOf("không"), dict.completions("kh", 1).map(dict::word))
        assertEquals(emptyList(), dict.completions("z", 5))
    }

    @Test
    fun tonelessPrefixRestoresAccents() {
        val dict = sample()
        assertEquals(listOf("không", "khống"), dict.tonelessMatches("khong", 5).map(dict::word))
        assertEquals(listOf("không", "khóc", "khống"), dict.tonelessMatches("kho", 5).map(dict::word))
        assertEquals(listOf("người"), dict.tonelessMatches("nguoi", 5).map(dict::word))
    }

    @Test
    fun bigramsDropUnknownWordsAndRankByScore() {
        val dict = sample()
        val khong = dict.idOf("không")
        assertEquals(listOf("có", "là"), dict.nextWords(khong, 5).map { dict.word(it.first) })
        assertTrue(dict.bigramScore(khong, dict.idOf("có")) > dict.bigramScore(khong, dict.idOf("là")))
        assertEquals(0, dict.bigramScore(khong, dict.idOf("ta")))
        assertEquals(emptyList(), dict.nextWords(dict.idOf("ta"), 5))
    }

    @Test
    fun alphabetCoversAllLetters() {
        val dict = sample()
        assertTrue('ố' in dict.alphabet)
        assertTrue('g' in dict.alphabet)
    }

    @Test
    fun rejectsForeignFiles() {
        assertFailsWith<IOException> { Dictionary.load(byteArrayOf(1, 2, 3, 4, 0, 1)) }
        assertFailsWith<IOException> { Dictionary.load(ByteArray(0)) }
    }
}
