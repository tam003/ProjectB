package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InMemoryUserStoreTest {
    @Test
    fun recordCountsWordsAndPairsCaseInsensitively() {
        val store = InMemoryUserStore()
        store.record(null, "Xin")
        store.record("xin", "chào")
        store.record("Xin", "Chào")
        assertEquals(1, store.unigramCount("xin"))
        assertEquals(2, store.unigramCount("CHÀO"))
        assertEquals(2, store.bigramCount("xin", "chào"))
        assertEquals(listOf("chào"), store.nextWords("xin", 3))
    }

    @Test
    fun pairIsPredictedOnlyAfterTwoUses() {
        val store = InMemoryUserStore()
        store.record("xin", "chàoo")
        assertEquals(emptyList(), store.nextWords("xin", 3))
        store.record("xin", "chàoo")
        assertEquals(listOf("chàoo"), store.nextWords("xin", 3))
    }

    @Test
    fun decomposedInputIsTheSameWord() {
        val store = InMemoryUserStore()
        store.record("việt", "Nam")
        store.record("việt", "nam")
        assertEquals(2, store.unigramCount("Nam"))
        assertEquals(2, store.bigramCount("Việt", "nam"))
        store.addPersonal("Phở")
        assertTrue(store.isKnown("phở"))
    }

    @Test
    fun wordBecomesKnownAfterTwoUses() {
        val store = InMemoryUserStore()
        store.record(null, "zalo")
        assertFalse(store.isKnown("zalo"))
        assertEquals(emptyList(), store.completions("za", 3))
        store.record(null, "zalo")
        assertTrue(store.isKnown("zalo"))
        assertEquals(listOf("zalo"), store.completions("za", 3))
    }

    @Test
    fun personalWordsAreKnownImmediately() {
        val store = InMemoryUserStore()
        store.addPersonal("ProjectB")
        assertTrue(store.isKnown("projectb"))
        assertEquals(listOf("projectb"), store.completions("proj", 3))
    }

    @Test
    fun removedWordIsBlockedEverywhere() {
        val store = InMemoryUserStore()
        repeat(3) { store.record("ăn", "cơm") }
        store.removeWord("cơm")
        assertEquals(0, store.unigramCount("cơm"))
        assertTrue(store.isBlocked("cơm"))
        assertEquals(emptyList(), store.nextWords("ăn", 3))
        store.addPersonal("cơm")
        assertFalse(store.isBlocked("cơm"))
    }

    @Test
    fun loadAndClear() {
        val store = InMemoryUserStore()
        store.load(
            UserSnapshot(
                unigrams = mapOf("phở" to 5),
                bigrams = mapOf(("ăn" to "phở") to 4),
                personal = setOf("Grab"),
                blocked = setOf("xyz"),
            ),
        )
        assertEquals(5, store.unigramCount("phở"))
        assertEquals(4, store.bigramCount("ăn", "phở"))
        assertTrue(store.isKnown("grab"))
        assertTrue(store.isBlocked("xyz"))
        store.clearLearned()
        assertEquals(0, store.unigramCount("phở"))
        assertFalse(store.isKnown("grab"))
        assertFalse(store.isBlocked("xyz"))
    }

    @Test
    fun learnedWordsUseTheDictionaryToneStyle() {
        val store = InMemoryUserStore()
        store.record(null, "hoà")
        store.record(null, "hòa")
        assertEquals(2, store.unigramCount("hòa"))
        assertEquals(2, store.unigramCount("hoà"))
        assertEquals(listOf("hòa"), store.completions("hò", 5))
        repeat(2) { store.record(null, "hoàn") }
        // Tiền tố kiểu mới "hoà" vẫn là phần đầu của "hoàn".
        assertTrue("hoàn" in store.completions("hoà", 5))
    }

    @Test
    fun snapshotMergesBothToneStyles() {
        val store = InMemoryUserStore()
        store.load(UserSnapshot(unigrams = mapOf("hoà" to 2, "hòa" to 3), bigrams = mapOf(("hoà" to "bình") to 1, ("hòa" to "bình") to 2)))
        assertEquals(5, store.unigramCount("hòa"))
        assertEquals(3, store.bigramCount("hoà", "bình"))
    }

    @Test
    fun curlyApostropheIsStoredAsStraight() {
        val store = InMemoryUserStore()
        store.record(null, "don\u2019t")
        store.record("don't", "know")
        assertEquals(1, store.unigramCount("don't"))
        assertEquals(1, store.bigramCount("don\u02BCt", "know"))
    }

    @Test
    fun trimKeepsMostUsedWordsAndPersonalWords() {
        val store = InMemoryUserStore()
        repeat(3) { store.record(null, "một") }
        repeat(2) { store.record(null, "hai") }
        store.record(null, "ba")
        store.addPersonal("zalo")
        store.record(null, "zalo")
        assertTrue(store.trim(maxUnigrams = 2, maxBigrams = 10))
        assertEquals(3, store.unigramCount("một"))
        assertEquals(2, store.unigramCount("hai"))
        assertEquals(0, store.unigramCount("ba"))
        assertEquals(1, store.unigramCount("zalo"))
    }

    @Test
    fun trimKeepsMostUsedPairs() {
        val store = InMemoryUserStore()
        repeat(3) { store.record("xin", "chào") }
        repeat(2) { store.record("cảm", "ơn") }
        store.record("tạm", "biệt")
        assertTrue(store.trim(maxUnigrams = 100, maxBigrams = 2))
        assertEquals(3, store.bigramCount("xin", "chào"))
        assertEquals(2, store.bigramCount("cảm", "ơn"))
        assertEquals(0, store.bigramCount("tạm", "biệt"))
    }

    @Test
    fun trimUnderLimitChangesNothing() {
        val store = InMemoryUserStore()
        store.record("xin", "chào")
        val revision = store.revision
        assertFalse(store.trim(maxUnigrams = 10, maxBigrams = 10))
        assertEquals(revision, store.revision)
    }

    @Test
    fun trimAllPersonalBigramsChangesNothing() {
        val store = InMemoryUserStore()
        store.addPersonal("zalo")
        store.record("zalo", "một")
        store.record("zalo", "hai")
        val revision = store.revision
        assertFalse(store.trim(maxUnigrams = 10, maxBigrams = 1))
        assertEquals(revision, store.revision)
        assertEquals(1, store.bigramCount("zalo", "một"))
        assertEquals(1, store.bigramCount("zalo", "hai"))
    }
}
