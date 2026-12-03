package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggesterTest {
    private val vi = dictOf(
        mapOf(
            "không" to 5000L, "khống" to 40L, "khi" to 3000L, "khác" to 2000L, "có" to 4000L, "là" to 4500L,
            "lúc" to 4800L, "người" to 3500L, "ta" to 800L, "chào" to 600L, "bạn" to 1500L, "xin" to 700L,
        ),
        mapOf(
            ("không" to "có") to 900L, ("không" to "là") to 600L, ("xin" to "chào") to 500L,
            ("chào" to "bạn") to 300L, ("người" to "ta") to 400L,
        ),
    )
    private val en = dictOf(
        mapOf("the" to 9000L, "they" to 3000L, "then" to 2500L, "window" to 400L, "windows" to 300L, "win" to 200L, "winter" to 150L),
    )

    private fun suggester(user: UserStore = InMemoryUserStore()) = Suggester(user).apply {
        vietnamese = vi
        english = en
    }

    @Test
    fun accentFreeInputSuggestsAccentedWords() {
        val result = suggester().suggest(null, "khong", Language.VI)
        assertEquals(listOf("không", "khống", "khong"), result.map { it.text })
        assertEquals(SuggestionKind.TYPED, result.last().kind)
    }

    @Test
    fun completionsRankByFrequencyAndKeepTypedWord() {
        assertEquals(listOf("không", "khi", "kh"), suggester().suggest(null, "kh", Language.VI).map { it.text })
    }

    @Test
    fun bigramContextReordersCandidates() {
        val s = suggester()
        assertEquals("lúc", s.suggest(null, "l", Language.VI).first().text)
        // Sau "không", "là" (bigram mạnh) vượt "lúc" dù "lúc" phổ biến hơn.
        assertEquals("là", s.suggest("Không", "l", Language.VI).first().text)
    }

    @Test
    fun nextWordPredictionAfterSpace() {
        val result = suggester().suggest("không", "", Language.VI)
        assertEquals(listOf("có", "là"), result.map { it.text })
        assertTrue(result.all { it.kind == SuggestionKind.NEXT })
        assertEquals(emptyList(), suggester().suggest(null, "", Language.VI))
    }

    @Test
    fun userBigramsJoinPredictions() {
        val user = InMemoryUserStore()
        repeat(5) { user.record("không", "sao") }
        assertEquals("sao", suggester(user).suggest("không", "", Language.VI).first().text)
    }

    @Test
    fun learnedWordsBoostCompletions() {
        val user = InMemoryUserStore()
        repeat(20) { user.record(null, "khác") }
        assertEquals("khác", suggester(user).suggest(null, "kh", Language.VI).first().text)
    }

    @Test
    fun keepsCaseOfTypedWord() {
        assertEquals("Không", suggester().suggest(null, "Kh", Language.VI).first().text)
        assertEquals("KHÔNG", suggester().suggest(null, "KHONG", Language.VI).first().text)
    }

    @Test
    fun englishOnlyInEnglishModeOrForForeignWords() {
        val s = suggester()
        assertTrue(s.suggest(null, "win", Language.VI).none { it.text == "window" })
        val mixed = s.suggest(null, "win", Language.VI, includeEnglish = true).map { it.text }
        assertEquals(listOf("win", "window", "windows"), mixed)
        assertEquals(mixed, s.suggest(null, "win", Language.EN).map { it.text })
        assertTrue(s.suggest(null, "kh", Language.EN).none { it.text == "không" })
    }

    @Test
    fun blockedWordsAreNeverSuggested() {
        val user = InMemoryUserStore()
        user.removeWord("khi")
        assertTrue(suggester(user).suggest(null, "kh", Language.VI).none { it.text == "khi" })
    }

    @Test
    fun noDictionaryStillOffersTypedWord() {
        assertEquals(listOf(Suggestion("abc", SuggestionKind.TYPED, 0.0)), Suggester().suggest(null, "abc", Language.VI))
    }
}
