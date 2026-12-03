package vn.projectb.dictbuilder

import kotlin.test.Test
import kotlin.test.assertEquals

class CorpusCounterTest {
    @Test
    fun countsAndPrunes() {
        val counter = CorpusCounter()
        repeat(5) { counter.add(listOf("xin", "chào", "bạn")) }
        repeat(2) { counter.add(listOf("chào", "em")) }
        counter.add(listOf("hiếm"))
        val counts = counter.prune(Limits(maxWords = 3, minCount = 2, maxBigrams = 10, minBigramCount = 2))
        assertEquals(mapOf("chào" to 7L, "xin" to 5L, "bạn" to 5L), counts.unigrams)
        assertEquals(mapOf(("xin" to "chào") to 5L, ("chào" to "bạn") to 5L), counts.bigrams)
    }

    @Test
    fun bigramLimitKeepsMostFrequent() {
        val counter = CorpusCounter()
        repeat(3) { counter.add(listOf("a", "b")) }
        repeat(2) { counter.add(listOf("b", "a")) }
        val counts = counter.prune(Limits(maxWords = 10, minCount = 1, maxBigrams = 1, minBigramCount = 1))
        assertEquals(mapOf(("a" to "b") to 3L), counts.bigrams)
    }
}
