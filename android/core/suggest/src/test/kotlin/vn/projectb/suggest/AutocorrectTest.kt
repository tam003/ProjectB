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
        assertNull(suggester().autocorrect(null, "khong", Language.VI))
        assertNull(suggester().autocorrect(null, "đuoc", Language.VI))
    }

    @Test
    fun misplacedMarkWithTheSameToneIsFixed() {
        // Cùng dấu thanh, giữ dấu phụ đã gõ, chỉ thêm dấu còn thiếu: đuợc → được.
        assertEquals("được", suggester().autocorrect(null, "đuợc", Language.VI))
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
    fun rawAsciiKeysAreLeftAloneInVietnameseMode() {
        val dict = dictOf(mapOf("linh" to 5_000L, "tham" to 4_000L, "cái" to 40_000L, "khi" to 60_000L, "gái" to 3_000L))
        val s = Suggester().apply {
            vietnamese = dict
            english = dictOf(mapOf("link" to 100L))
        }
        assertNull(s.autocorrect(null, "link", Language.VI))
        assertNull(s.autocorrect(null, "team", Language.VI))
        // Dấu sắc người dùng đã gõ phải còn: kái → cái, không thành khi.
        assertEquals("cái", s.autocorrect(null, "kái", Language.VI))
    }

    @Test
    fun englishModeLeavesVietnameseNamesAlone() {
        val s = Suggester().apply {
            english = dictOf(mapOf("and" to 150_000L, "line" to 1_600L))
            vietnamese = dictOf(mapOf("anh" to 20_000L, "linh" to 2_000L))
        }
        assertNull(s.autocorrect(null, "Anh", Language.EN))
        assertNull(s.autocorrect(null, "linh", Language.EN))
    }

    @Test
    fun missingApostropheAndSwappedLettersBeatCommonerWords() {
        val s = Suggester().apply {
            english = dictOf(mapOf("your" to 8_100L, "you're" to 1_800L, "what" to 9_000L, "want" to 3_600L))
        }
        assertEquals("you're", s.autocorrect(null, "youre", Language.EN))
        assertEquals("want", s.suggest(null, "wnat", Language.EN).first().text)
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
