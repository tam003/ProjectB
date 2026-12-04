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

    private fun topWords(dict: Dictionary, n: Int) =
        (0 until dict.size).sortedByDescending(dict::frequency).take(n).map(dict::word)

    @Test
    fun autocorrectOnlyCommitsWhatTheStripShowsFirst() {
        val en = suggester.english!!
        val failures = ArrayList<String>()
        for (word in topWords(en, 3000)) {
            for (end in 3 until word.length) {
                val prefix = word.substring(0, end)
                val fixed = suggester.autocorrect(null, prefix, Language.EN) ?: continue
                val first = top(null, prefix, Language.EN).first()
                if (first != fixed) failures += "$prefix→$fixed (thanh gợi ý: $first)"
            }
        }
        assertEquals(emptyList(), failures.distinct().take(20), "${failures.distinct().size} tiền tố")
        for (prefix in listOf("wor", "whe", "onl", "wel", "beca", "sto")) {
            assertNull(suggester.autocorrect(null, prefix, Language.EN), prefix)
        }
    }

    @Test
    fun goodCorrectionsStillFire() {
        val en = mapOf("teh" to "the", "recieve" to "receive", "adn" to "and", "wiht" to "with", "thier" to "their")
        for ((typed, fixed) in en) assertEquals(fixed, suggester.autocorrect(null, typed, Language.EN), typed)
        val vi = mapOf(
            "khôg" to "không", "tôii" to "tôi", "cảmm" to "cảm", "việtt" to "việt", "zậy" to "vậy", "kái" to "cái",
            "đag" to "đang", "cũg" to "cũng",
        )
        for ((typed, fixed) in vi) assertEquals(fixed, suggester.autocorrect(null, typed, Language.VI), typed)
    }

    @Test
    fun halfTypedWordsAreNotAutocorrected() {
        val half = listOf("đươ", "ngươ", "trươ", "lươ", "điê", "cuô", "quyê", "khiê", "chươ", "nhươ", "biê", "nhiê")
        for (prefix in half) assertNull(suggester.autocorrect(null, prefix, Language.VI), prefix)
    }

    @Test
    fun autocorrectNeverDropsATypedVowelMark() {
        val vi = suggester.vietnamese!!
        val marked = "âăêôơưđ"
        val siblings = mapOf('ô' to "ôơ", 'ơ' to "ôơ", 'â' to "âă", 'ă' to "âă")
        val failures = ArrayList<String>()
        for (word in topWords(vi, 3000)) {
            val bare = Toneless.stripTones(word)
            for (end in 1..bare.length) {
                val prefix = bare.substring(0, end)
                if (prefix.none { it in marked }) continue
                val fixed = suggester.autocorrect(null, prefix, Language.VI) ?: continue
                val fixedBare = Toneless.stripTones(fixed.lowercase())
                val lost = prefix.filter { it in marked }.filter { m -> (siblings[m] ?: m.toString()).none { it in fixedBare } }
                if (lost.isNotEmpty()) failures += "$prefix→$fixed"
            }
        }
        assertEquals(emptyList(), failures.distinct().take(20), "${failures.distinct().size} tiền tố")
    }

    @Test
    fun newToneStyleCorrectsLikeTheOldStyle() {
        assertEquals("hòa", suggester.autocorrect(null, "hòaa", Language.VI))
        suggester.newToneStyle = true
        val cases = mapOf("hoàa" to "hoà", "toàa" to "toà", "khoẻe" to "khoẻ", "thuỷy" to "thuỷ", "tuỳy" to "tuỳ")
        for ((typed, fixed) in cases) assertEquals(fixed, suggester.autocorrect(null, typed, Language.VI), typed)
    }

    @Test
    fun wrongToneOrMarkGetsAlternatives() {
        val cases = mapOf("ngưới" to "người", "nguời" to "người", "đuợc" to "được", "cuả" to "của", "tòan" to "toàn")
        for ((typed, word) in cases) assertTrue(word in top(null, typed), "$typed: ${top(null, typed)}")
        assertEquals("được", suggester.autocorrect(null, "đuợc", Language.VI))
        assertEquals("của", suggester.autocorrect(null, "cuả", Language.VI))
        assertEquals("toàn", suggester.autocorrect(null, "tòan", Language.VI))
    }

    @Test
    fun missingApostropheIsRestored() {
        for (word in listOf("dont", "doesnt", "cant", "thats", "wont")) {
            assertTrue(suggester.english!!.idOf(word) < 0, word)
            assertTrue(top(null, word, Language.EN).first().contains('\''), "$word: ${top(null, word, Language.EN)}")
        }
        assertEquals("don't", suggester.autocorrect(null, "dont", Language.EN))
        assertEquals("can't", suggester.autocorrect(null, "cant", Language.EN))
        assertEquals("its", top(null, "its", Language.EN).first())
        // lets là động từ (it lets you), không phải let's viết thiếu.
        assertTrue(suggester.english!!.idOf("lets") >= 0)
        assertNull(suggester.autocorrect("it", "lets", Language.EN))
    }

    @Test
    fun englishSlangAndVietnameseNamesStayAsTyped() {
        for (slang in listOf("pls", "hehe", "hows")) assertNull(suggester.autocorrect(null, slang, Language.EN), slang)
        assertEquals("Anh", top(null, "Anh", Language.EN).first())
        assertEquals("Minh", top(null, "Minh", Language.EN).first())
    }

    @Test
    fun englishNameRuleNeedsACapital() {
        for (prefix in listOf("goi", "hom", "num", "mem", "lat", "phon", "phot", "tra", "thu")) {
            assertNotEquals(prefix, top(null, prefix, Language.EN).first(), prefix)
        }
        assertEquals("Thu", top(null, "Thu", Language.EN).first())
    }

    @Test
    fun capitalisedPluralsDoNotBecomePossessives() {
        // Tên riêng số nhiều (Bostons, Kennedys) cũng không bị sửa thành số ít.
        assertNull(suggester.autocorrect(null, "Bostons", Language.EN))
        assertNull(suggester.autocorrect(null, "Kennedys", Language.EN))
        assertTrue("Boston's" !in top(null, "Bostons", Language.EN), top(null, "Bostons", Language.EN).toString())
    }

    /** Dấu phụ đã gõ giữ nguyên (chỉ cho uơ → ươ): chữ bỏ dấu thanh của chữ sửa trùng với chữ gõ. */
    private fun sameMarks(typed: String, fixed: String): Boolean {
        val bare = Toneless.stripTones(typed.lowercase())
        val fixedBare = Toneless.stripTones(fixed.lowercase())
        return fixedBare == bare || fixedBare == bare.replace("uơ", "ươ")
    }

    @Test
    fun wrongToneFixKeepsTheTypedMarksExactly() {
        val wrong = mapOf(
            "dâù" to "đầu", "lôị" to "lợi", "đoí" to "đối", "gìo" to "giờ", "thoì" to "thời", "dựơc" to "được", "daọ" to "đạo",
        )
        for ((typed, notMeant) in wrong) {
            val fixed = suggester.autocorrect(null, typed, Language.VI)
            assertNotEquals(notMeant, fixed, typed)
            assertTrue(fixed == null || sameMarks(typed, fixed), "$typed → $fixed")
        }
        assertEquals("được", suggester.autocorrect(null, "đuợc", Language.VI))
    }

    @Test
    fun misplacedToneRanksTheSameToneFirst() {
        assertEquals("giá", top(null, "gía").first())
        assertEquals("quý", top(null, "qúy").first())
        assertEquals("mười", top(null, "mưòi").first())
        assertEquals("giá", suggester.autocorrect(null, "gía", Language.VI))
        assertEquals("quý", suggester.autocorrect(null, "qúy", Language.VI))
    }

    @Test
    fun misplacedToneSweepNeverPicksAnotherWord() {
        val (fixed, none, wrong) = misplacedToneSweep()
        assertEquals(emptyList(), wrong.take(20), "${wrong.size} sai từ, $fixed sửa đúng, $none không sửa")
        // Còn lại chỉ là chữ hai chữ cái (aó, uỉ): ngắn hơn MIN_CORRECT_LENGTH nên không bao giờ tự sửa.
        assertTrue(fixed * 100 >= (fixed + none) * 95, "$fixed sửa đúng, $none không sửa")
    }

    /** Từ trong 3000 từ đầu có dấu thanh, dời dấu sang nguyên âm khác (không thành âm tiết hợp lệ): (sửa đúng, không sửa, sai từ). */
    private fun misplacedToneSweep(): Triple<Int, Int, List<String>> {
        val vi = suggester.vietnamese!!
        var fixed = 0
        var none = 0
        val wrong = ArrayList<String>()
        for (word in topWords(vi, 3000)) {
            val tone = Toneless.toneOf(word) ?: continue
            val bare = Toneless.stripTones(word)
            for (i in bare.indices) {
                if (bare[i] !in "aăâeêioôơuưy") continue
                val variant = java.text.Normalizer.normalize(bare.substring(0, i + 1) + tone + bare.substring(i + 1), java.text.Normalizer.Form.NFC)
                if (variant == word || vi.idOf(variant) >= 0 || vn.projectb.vietnamese.VietnameseText.isSyllable(variant)) continue
                when (suggester.autocorrect(null, variant, Language.VI)) {
                    null -> none++
                    word -> fixed++
                    else -> wrong += "$variant → ${suggester.autocorrect(null, variant, Language.VI)} (đúng: $word)"
                }
            }
        }
        return Triple(fixed, none, wrong)
    }

    @Test
    fun toneLessUoIsReadAsUo() {
        val cases = mapOf("huơng" to "hương", "xuơng" to "xương", "tuơi" to "tươi", "luơn" to "lươn", "buơn" to "bươn", "nguơi" to "ngươi")
        for ((typed, word) in cases) {
            if (suggester.vietnamese!!.idOf(word) < 0) continue
            assertEquals(word, top(null, typed).first(), typed)
            assertEquals(word, suggester.autocorrect(null, typed, Language.VI), typed)
        }
        // Mọi từ không dấu thanh có ươ trong 3000 từ đầu: gõ thiếu móc của u (uơ) vẫn sửa đúng.
        val vi = suggester.vietnamese!!
        val failures = topWords(vi, 3000).filter { "ươ" in it && Toneless.toneOf(it) == null }.mapNotNull { word ->
            val typed = word.replace("ươ", "uơ")
            val fixed = suggester.autocorrect(null, typed, Language.VI)
            if (fixed == word) null else "$typed → $fixed"
        }
        assertEquals(emptyList(), failures)
    }

    @Test
    fun oldStylePrefixStillCompletesClosedSyllables() {
        for (style in listOf(false, true)) {
            suggester.newToneStyle = style
            val hoa = if (style) "hoà" else "hòa"
            val strip = top(null, hoa)
            assertTrue(hoa in strip && ("hoàn" in strip || "hoàng" in strip), "$hoa: $strip")
            val hoaSac = if (style) "hoá" else "hóa"
            val sac = top(null, hoaSac)
            assertTrue(hoaSac in sac && sac.any { it.startsWith("hoán") }, "$hoaSac: $sac")
        }
    }
}
