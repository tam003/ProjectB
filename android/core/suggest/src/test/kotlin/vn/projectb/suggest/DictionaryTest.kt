package vn.projectb.suggest

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DictionaryTest {
    private fun build(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long>): Dictionary {
        val out = ByteArrayOutputStream()
        DictionaryWriter.write(unigrams, bigrams, out)
        return Dictionary.load(out.toByteArray())
    }

    private fun sample(): Dictionary = build(
        mapOf("không" to 1000L, "khống" to 20L, "khóc" to 50L, "là" to 900L, "có" to 800L, "người" to 700L, "ta" to 10L),
        mapOf(("không" to "có") to 300L, ("không" to "là") to 30L, ("là" to "người") to 100L, ("x" to "có") to 5L),
    )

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
    fun strippedPrefixKeepsVowelMarks() {
        val dict = build(mapOf("được" to 900L, "đường" to 500L, "đuổi" to 300L, "dương" to 200L, "đưa" to 100L), emptyMap())
        assertEquals(listOf("được", "đường"), dict.strippedMatches("đươ", 5).map(dict::word))
        assertEquals(listOf("được"), dict.strippedMatches("đươc", 5).map(dict::word))
        assertEquals(listOf("dương"), dict.strippedMatches("dươ", 5).map(dict::word))
    }

    @Test
    fun keepTiesKeepsEveryCandidateAtTheCutoff() {
        val dict = build(mapOf("ta" to 50L, "tb" to 50L, "tc" to 50L, "td" to 100L), emptyMap())
        assertEquals(listOf("td", "ta"), dict.completions("t", 2).map(dict::word))
        assertEquals(listOf("td", "ta", "tb", "tc"), dict.completions("t", 2, keepTies = true).map(dict::word))
        assertEquals(4, dict.tonelessMatches("t", 2, keepTies = true).size)
    }

    @Test
    fun exposesKeysAndBigramRows() {
        val dict = sample()
        assertEquals("khong", dict.keyOf(dict.idOf("không")))
        val row = ArrayList<String>()
        dict.forEachNext(dict.idOf("không")) { id, _ -> row += dict.word(id) }
        assertEquals(setOf("có", "là"), row.toSet())
        dict.forEachNext(-1) { _, _ -> error("không được gọi") }
        assertEquals(setOf("không", "khống"), dict.idsWithKey("khong").map(dict::word).toSet())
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

    @Test
    fun exactTonelessKey() {
        val dict = sample()
        assertTrue(dict.hasTonelessKey("khong"))
        assertTrue(dict.hasTonelessKey("nguoi"))
        assertFalse(dict.hasTonelessKey("kho"))
        assertFalse(dict.hasTonelessKey("zz"))
    }

    @Test
    fun bigramScaleUsesKeptPairsOnly() {
        // Cặp bị bỏ (từ "x" không có trong từ điển) không được kéo điểm của các cặp còn lại xuống.
        val dict = build(mapOf("a" to 10L, "b" to 10L), mapOf(("a" to "b") to 50L, ("x" to "b") to 1_000_000L))
        assertEquals(255, dict.bigramScore(dict.idOf("a"), dict.idOf("b")))
    }

    @Test
    fun missingWordIdsAndNegativeLimitsAreHarmless() {
        val dict = sample()
        assertEquals(0, dict.bigramScore(-1, 0))
        assertEquals(0, dict.bigramScore(dict.size, 0))
        assertEquals(emptyList(), dict.nextWords(-1, 5))
        assertEquals(emptyList(), dict.completions("kh", -1))
        assertEquals(emptyList(), dict.tonelessMatches("kh", -1))
        assertEquals(emptyList(), TopK(-1).ids())
    }

    /** File `.dict` hai từ "a", "b" với cặp a → b, mỗi phần thay được để giả file hỏng. */
    private fun raw(
        n: Int = 2,
        words: List<String> = listOf("a", "b"),
        k: Int = 2,
        keyIds: List<Int> = listOf(0, 1),
        m: Int = 1,
        start: List<Int> = listOf(0, 1, 1),
        next: List<Int> = listOf(1),
    ): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(DictionaryWriter.MAGIC)
            writeShort(DictionaryWriter.VERSION)
            writeFloat(1f)
            writeInt(n)
            words.forEach {
                writeUTF(it)
                writeByte(1)
            }
            writeInt(k)
            keyIds.forEachIndexed { i, id ->
                writeUTF(words.getOrElse(i) { "a" })
                writeInt(id)
            }
            writeInt(m)
            start.forEach(::writeInt)
            next.forEach {
                writeInt(it)
                writeByte(1)
            }
            flush()
        }
        return out.toByteArray()
    }

    @Test
    fun handBuiltFileLoads() {
        val dict = Dictionary.load(raw())
        assertEquals(listOf(1 to 1), dict.nextWords(0, 5))
        assertEquals(listOf(0), dict.tonelessMatches("a", 5))
    }

    @Test
    fun rejectsImpossibleCounts() {
        assertFailsWith<IOException> { Dictionary.load(raw(n = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(n = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(n = 50_000_000)) }
        assertFailsWith<IOException> { Dictionary.load(raw(k = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(k = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = -1)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = Int.MAX_VALUE)) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = 50_000_000)) }
    }

    @Test
    fun rejectsKeyCountDifferentFromWordCount() {
        assertFailsWith<IOException> { Dictionary.load(raw(k = 1, keyIds = listOf(0))) }
    }

    @Test
    fun rejectsBadBigramOffsets() {
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(1, 1, 1))) }
        assertFailsWith<IOException> { Dictionary.load(raw(m = 2, start = listOf(0, 3, 2), next = listOf(1, 0))) }
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(0, 1, 0))) }
        assertFailsWith<IOException> { Dictionary.load(raw(start = listOf(0, 0, 0))) }
    }

    @Test
    fun rejectsIdsOutOfRange() {
        assertFailsWith<IOException> { Dictionary.load(raw(keyIds = listOf(0, 2))) }
        assertFailsWith<IOException> { Dictionary.load(raw(keyIds = listOf(-1, 1))) }
        assertFailsWith<IOException> { Dictionary.load(raw(next = listOf(2))) }
        assertFailsWith<IOException> { Dictionary.load(raw(next = listOf(-1))) }
    }
}
