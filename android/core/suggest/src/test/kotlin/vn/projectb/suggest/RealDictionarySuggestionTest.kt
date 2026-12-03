package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Các ca lấy từ lần soát trên từ điển thật; bỏ qua khi máy chưa dựng từ điển. */
class RealDictionarySuggestionTest {
    // Thư mục làm việc của test là android/core/suggest.
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")
    private val enFile = File("../../keyboard/src/main/assets/dict/en.dict")
    private lateinit var suggester: Suggester

    @Before
    fun load() {
        assumeTrue(viFile.exists() && enFile.exists())
        suggester = Suggester().apply {
            vietnamese = viFile.inputStream().use { Dictionary.load(it) }
            english = enFile.inputStream().use { Dictionary.load(it) }
        }
    }

    private fun top(prev: String?, typed: String, language: Language = Language.VI) =
        suggester.suggest(prev, typed, language).map { it.text }

    @Test
    fun bigramSuccessorsSurviveTheFrequencyCut() {
        assertEquals("tôi", top("chúng", "t").first())
        assertEquals("đá", top("bóng", "d").first())
    }

    @Test
    fun toneLastTypingStillFindsTheWord() {
        assertEquals("được", top(null, "đươ").first())
        assertEquals("người", top(null, "ngươ").first())
        assertTrue("việt" in top(null, "viê"))
        assertEquals("trường", top(null, "trươ").first())
        assertEquals("đường", top(null, "đươn").first())
        assertEquals("được", top(null, "đươc").first())
    }

    @Test
    fun asciiWordsAreNotRewrittenInVietnameseMode() {
        for (word in listOf("link", "team", "mail", "win", "baby", "hok", "thik", "lol", "omg", "nma", "adn", "ntn")) {
            assertNull(suggester.autocorrect(null, word, Language.VI), word)
        }
        assertEquals("cái", suggester.autocorrect(null, "kái", Language.VI))
        assertEquals("không", suggester.autocorrect(null, "khôg", Language.VI))
        assertEquals("tôi", suggester.autocorrect(null, "tôii", Language.VI))
        assertEquals("cảm", suggester.autocorrect(null, "cảmm", Language.VI))
        assertEquals("việt", suggester.autocorrect(null, "việtt", Language.VI))
        assertEquals("vậy", suggester.autocorrect(null, "zậy", Language.VI))
    }

    @Test
    fun completionsOutrankOneTypoCorrections() {
        assertNotEquals("for", top(null, "wor", Language.EN).first())
        assertNotEquals("he", top(null, "hel", Language.EN).first())
        assertNotEquals("the", top(null, "whe", Language.EN).first())
        assertNotEquals("cho", top(null, "cuo").first())
        assertNotEquals("đưa", top(null, "đươ").first())
        assertTrue("hoa" !in top(null, "hoc"))
        assertTrue("mặt" !in top(null, "mot"))
        assertEquals("the", top(null, "teh", Language.EN).first())
    }

    @Test
    fun englishModeLeavesVietnameseNamesAlone() {
        for (name in listOf("Anh", "Linh", "Duc", "Tuan", "Phong", "Thu")) {
            assertNull(suggester.autocorrect(null, name, Language.EN), name)
        }
        assertTrue(suggester.autocorrect(null, "youre", Language.EN) in setOf(null, "you're"))
        assertEquals("want", top(null, "wnat", Language.EN).first())
        assertNotEquals("what", suggester.autocorrect(null, "wnat", Language.EN))
        assertEquals("the", suggester.autocorrect(null, "teh", Language.EN))
    }

    @Test
    fun exactMatchLosesItsBonusToAFarMoreCommonAccentedWord() {
        // cảm gấp hơn 4 lần cam; năm chỉ gấp 1,4 lần nam nên nam vẫn đứng đầu.
        assertEquals("cảm", top(null, "cam").first())
        assertEquals("nam", top(null, "nam").first())
        assertTrue("cam" in top(null, "cam"))
    }

    @Test
    fun rendersInTheUserToneStyle() {
        assertEquals("khỏe", top(null, "khoe").first())
        suggester.newToneStyle = true
        val styled = top(null, "khoe")
        assertEquals("khoẻ", styled.first())
        assertTrue("khỏe" !in styled, styled.toString())
        assertEquals("hoà", top(null, "hoà").first())
        assertNull(suggester.autocorrect(null, "hoà", Language.VI))
    }
}
