package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutocorrectTest {
    private val en = dictOf(
        mapOf(
            "the" to 90_000L, "tea" to 2_000L, "ten" to 3_000L, "then" to 20_000L, "eh" to 500L,
            "cat" to 3_000L, "car" to 2_800L, "zebra" to 100L,
        ),
    )
    private val vi = dictOf(mapOf("không" to 50_000L, "khô" to 800L, "được" to 40_000L))

    private fun suggester(user: UserStore = InMemoryUserStore()) = Suggester(user).apply {
        english = en
        vietnamese = vi
    }

    @Test
    fun correctsClearTypo() {
        assertEquals("the", suggester().autocorrect(null, "teh", Language.EN))
        assertEquals("The", suggester().autocorrect(null, "Teh", Language.EN))
        assertEquals("không", suggester().autocorrect(null, "khôg", Language.VI))
    }

    @Test
    fun knownWordsAreNeverCorrected() {
        assertNull(suggester().autocorrect(null, "then", Language.EN))
        val user = InMemoryUserStore()
        user.addPersonal("teh")
        assertNull(suggester(user).autocorrect(null, "teh", Language.EN))
    }

    @Test
    fun ambiguousTypoIsLeftAlone() {
        // "cat" và "car" gần ngang nhau: không ứng viên nào gấp 4 lần ứng viên kia.
        assertNull(suggester().autocorrect(null, "cax", Language.EN))
    }

    @Test
    fun rareCandidateIsNotEnough() {
        assertNull(suggester().autocorrect(null, "zebrz", Language.EN))
    }

    @Test
    fun accentOnlyDifferenceIsNeverAutocorrected() {
        assertNull(suggester().autocorrect(null, "đuợc", Language.VI))
        assertNull(suggester().autocorrect(null, "khong", Language.VI))
    }

    @Test
    fun accentFreeFormOfKnownWordIsOnlySuggested() {
        // "hoa" cách "hoc" một lỗi gõ và đủ phổ biến, nhưng người gõ "hoc" gần như chắc muốn "học".
        val dict = dictOf(mapOf("học" to 30_000L, "hoa" to 5_000L, "một" to 60_000L, "mét" to 4_000L))
        val s = Suggester().apply { vietnamese = dict }
        assertNull(s.autocorrect(null, "hoc", Language.VI))
        assertNull(s.autocorrect(null, "mot", Language.VI))
        assertTrue(s.suggest(null, "hoc", Language.VI).any { it.text == "học" })
    }

    @Test
    fun vietnameseModeDoesNotUseEnglish() {
        assertNull(suggester().autocorrect(null, "teh", Language.VI))
    }

    @Test
    fun shortWordsAreLeftAlone() {
        assertNull(suggester().autocorrect(null, "th", Language.EN))
    }

    @Test
    fun correctionsAppearInStrip() {
        val result = suggester().suggest(null, "teh", Language.EN)
        assertEquals("the", result.first().text)
        assertEquals(SuggestionKind.CORRECTION, result.first().kind)
        assertTrue(result.any { it.kind == SuggestionKind.TYPED && it.text == "teh" })
    }
}
