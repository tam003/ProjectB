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
    fun bigramSuccessorBeyondTheFrequencyCutIsKept() {
        // "tôi" hiếm hơn 8 từ bắt đầu bằng t khác, nhưng là từ hay đi sau "chúng" nhất.
        val common = listOf("trong", "thì", "theo", "tại", "từ", "thành", "tới", "trên").associateWith { 5000L }
        val dict = dictOf(common + mapOf("chúng" to 900L, "tôi" to 300L), mapOf(("chúng" to "tôi") to 200L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals("tôi", s.suggest("chúng", "t", Language.VI).first().text)
    }

    @Test
    fun vowelMarksWithoutToneStillMatch() {
        val dict = dictOf(mapOf("được" to 9000L, "đường" to 4000L, "đưa" to 3000L, "dương" to 2000L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals(listOf("được", "đường", "đươ"), s.suggest(null, "đươ", Language.VI).map { it.text })
        assertEquals("được", s.suggest(null, "đươc", Language.VI).first().text)
    }

    @Test
    fun suggestionsFollowTheUserToneStyle() {
        val dict = dictOf(mapOf("hòa" to 900L, "hoàn" to 800L, "khỏe" to 700L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals("hòa", s.suggest(null, "hoa", Language.VI).first().text)
        s.newToneStyle = true
        assertEquals(listOf("hoà", "hoàn", "hoa"), s.suggest(null, "hoa", Language.VI).map { it.text })
        // Gõ kiểu mới "hoà" vẫn khớp cả "hòa" (từ trọn vẹn) lẫn "hoàn" (đang gõ dở).
        assertEquals(listOf("hoà", "hoàn"), s.suggest(null, "hoà", Language.VI).map { it.text })
        assertEquals("khoẻ", s.suggest(null, "khoe", Language.VI).first().text)
    }

    @Test
    fun exactMatchBonusYieldsToFarMoreCommonAccentedWord() {
        val dict = dictOf(mapOf("cam" to 1500L, "cảm" to 6500L, "ban" to 7000L, "bạn" to 10000L))
        val s = Suggester().apply { vietnamese = dict }
        assertEquals(listOf("cảm", "cam"), s.suggest(null, "cam", Language.VI).map { it.text })
        assertEquals(listOf("ban", "bạn"), s.suggest(null, "ban", Language.VI).map { it.text })
    }

    @Test
    fun correctionsRankBelowRealCompletions() {
        val dict = dictOf(mapOf("for" to 60_000L, "work" to 4_700L, "world" to 4_000L, "or" to 30_000L))
        val s = Suggester().apply { english = dict }
        assertEquals(listOf("work", "world", "wor"), s.suggest(null, "wor", Language.EN).map { it.text })
    }

    @Test
    fun learnedWordsFollowTheToneStyleSetting() {
        val dict = dictOf(mapOf("hóa" to 900L, "học" to 800L, "hòa" to 10L))
        val user = InMemoryUserStore()
        repeat(30) { user.record(null, "hoà") }
        val s = Suggester(user).apply { vietnamese = dict }
        assertEquals("hòa", s.suggest(null, "ho", Language.VI).first().text)
        s.newToneStyle = true
        assertEquals("hoà", s.suggest(null, "ho", Language.VI).first().text)
    }

    @Test
    fun noDictionaryStillOffersTypedWord() {
        assertEquals(listOf(Suggestion("abc", SuggestionKind.TYPED, 0.0)), Suggester().suggest(null, "abc", Language.VI))
    }

    /** Đếm các lần tra phải chuẩn hoá chữ (chậm) và các lần tra từ đã học theo tiền tố. */
    private class CountingStore(private val inner: InMemoryUserStore = InMemoryUserStore()) : UserStore by inner {
        var normalizingLookups = 0
        var completionCalls = 0

        override fun unigramCount(word: String): Int = inner.unigramCount(word).also { normalizingLookups++ }

        override fun bigramCount(prev: String, word: String): Int = inner.bigramCount(prev, word).also { normalizingLookups++ }

        override fun isBlocked(word: String): Boolean = inner.isBlocked(word).also { normalizingLookups++ }

        override fun completions(prefix: String, limit: Int): List<String> = inner.completions(prefix, limit).also { completionCalls++ }
    }

    @Test
    fun dictionaryCandidatesSkipNormalizingLookups() {
        val store = CountingStore().apply { repeat(3) { record("xin", "chào") } }
        val s = suggester(store)
        assertEquals("chào", s.suggest("xin", "ch", Language.VI).first().text)
        s.suggest("không", "", Language.VI)
        s.suggest(null, "khôg", Language.VI)
        assertEquals(0, store.normalizingLookups)
    }

    @Test
    fun autocorrectReusesTheStripJustShown() {
        val store = CountingStore()
        val s = suggester(store)
        s.suggest("xin", "khôg", Language.VI)
        val calls = store.completionCalls
        assertEquals("không", s.autocorrect("xin", "khôg", Language.VI))
        assertEquals(calls, store.completionCalls)
        // Từ trước khác thì thanh gợi ý có thể khác: phải tính lại.
        assertEquals("không", s.autocorrect(null, "khôg", Language.VI))
        assertTrue(store.completionCalls > calls)
    }

    @Test
    fun blockingAWordAfterTheStripStopsItsAutocorrect() {
        val store = InMemoryUserStore()
        val s = suggester(store)
        s.suggest(null, "khôg", Language.VI)
        assertEquals("không", s.autocorrect(null, "khôg", Language.VI))
        s.suggest(null, "khôg", Language.VI)
        // Người dùng xoá "không" khỏi gợi ý sau khi thanh gợi ý đã tính, không tính lại trước dấu cách.
        store.removeWord("không")
        assertEquals(null, s.autocorrect(null, "khôg", Language.VI))
    }

    @Test
    fun stripShownWithEnglishIsNotReusedForAutocorrect() {
        val store = CountingStore()
        val s = suggester(store)
        s.suggest("xin", "khôg", Language.VI, includeEnglish = true)
        val calls = store.completionCalls
        assertEquals("không", s.autocorrect("xin", "khôg", Language.VI))
        // Tự sửa tính trên thanh gợi ý không có tiếng Anh, như khi thanh gợi ý bị ẩn.
        assertTrue(store.completionCalls > calls)
    }

    // Dấu nháy cong (bàn phím iOS, chữ dán vào) là cùng dấu nháy trong từ: cùng gợi ý, cùng tự sửa như dấu nháy thẳng.
    @Test
    fun curlyApostropheBehavesLikeStraight() {
        val s = Suggester().apply { english = dictOf(mapOf("don't" to 5000L, "done" to 3000L, "can't" to 90_000L)) }
        val straight = s.suggest(null, "don'", Language.EN).map { it.text }
        assertEquals("can't", s.autocorrect(null, "cann't", Language.EN))
        for (a in listOf("\u2019", "\u02BC", "\u2018", "\u201B", "\u00B4", "`")) {
            val typed = "don$a"
            assertEquals(straight.map { if (it == "don'") typed else it }, s.suggest(null, typed, Language.EN).map { it.text }, a)
            assertEquals("can't", s.autocorrect(null, "cann${a}t", Language.EN), a)
        }
    }
}
