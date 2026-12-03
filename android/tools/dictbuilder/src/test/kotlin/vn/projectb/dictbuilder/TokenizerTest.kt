package vn.projectb.dictbuilder

import vn.projectb.suggest.Language
import kotlin.test.Test
import kotlin.test.assertEquals

class TokenizerTest {
    @Test
    fun vietnameseKeepsSyllablesAndBreaksOnPunctuationAndDigits() {
        val runs = Tokenizer(Language.VI).runs("Hôm nay, tôi đi học ở Hà Nội lúc 7 giờ.")
        assertEquals(
            listOf(listOf("hôm", "nay"), listOf("tôi", "đi", "học", "ở", "hà", "nội", "lúc"), listOf("giờ")),
            runs,
        )
    }

    @Test
    fun vietnameseDropsForeignWordsAndSplitsAroundThem() {
        val runs = Tokenizer(Language.VI).runs("Tôi dùng Facebook mỗi ngày")
        assertEquals(listOf(listOf("tôi", "dùng"), listOf("mỗi", "ngày")), runs)
    }

    @Test
    fun vietnameseDropsUnaccentedStopSyllables() {
        // hot, top, chat: chữ tiếng Anh hoặc tiếng Việt bỏ dấu, âm tắc không dấu thanh nên không vào vi.dict.
        val runs = Tokenizer(Language.VI).runs("Tôi chat với bạn về tin hot top đầu")
        assertEquals(listOf(listOf("tôi"), listOf("với", "bạn", "về", "tin"), listOf("đầu")), runs)
    }

    @Test
    fun normalizesDecomposedText() {
        assertEquals(listOf(listOf("việt")), Tokenizer(Language.VI).runs("Việt"))
    }

    @Test
    fun englishKeepsInnerApostrophes() {
        val runs = Tokenizer(Language.EN).runs("Don’t stop: it's 2024's best.")
        assertEquals(listOf(listOf("don't", "stop"), listOf("it's"), listOf("best")), runs)
    }

    @Test
    fun englishNormalizesApostropheLookalikes() {
        val runs = Tokenizer(Language.EN).runs("I`m sure we‘re fine, it‛s ok, you´ll see, theyʼve gone")
        assertEquals(
            listOf(listOf("i'm", "sure", "we're", "fine"), listOf("it's", "ok"), listOf("you'll", "see"), listOf("they've", "gone")),
            runs,
        )
    }

    @Test
    fun dropsTokensGluedToDigits() {
        val runs = Tokenizer(Language.EN).runs("the 4th race in the 1990s used mp3 and covid19 data")
        assertEquals(listOf(listOf("the"), listOf("race", "in", "the"), listOf("used"), listOf("and"), listOf("data")), runs)
    }

    @Test
    fun dropsUrlsAndEmailChunks() {
        val runs = Tokenizer(Language.EN).runs("see https://example.com/page.html or www.site.org and mail me@site.org now")
        assertEquals(listOf(listOf("see"), listOf("or"), listOf("and", "mail"), listOf("now")), runs)
        val vi = Tokenizer(Language.VI).runs("xem tại https://vnexpress.net/tin hoặc gửi về ban@toà.vn nhé")
        assertEquals(listOf(listOf("xem", "tại"), listOf("hoặc", "gửi", "về"), listOf("nhé")), vi)
    }

    @Test
    fun dropsBareDomainsAndOrdinalSuffixes() {
        val runs = Tokenizer(Language.EN).runs("read it on DailyMail.com or index.html near Valley Rd and the 5 th st")
        assertEquals(listOf(listOf("read", "it", "on"), listOf("or"), listOf("near", "valley"), listOf("and", "the")), runs)
    }

    @Test
    fun englishSingleLettersOnlyAAndI() {
        val runs = Tokenizer(Language.EN).runs("a b c and i x went to the u s")
        assertEquals(listOf(listOf("a"), listOf("and", "i"), listOf("went", "to", "the")), runs)
    }

    @Test
    fun vietnameseSingleLettersOnlyRealWords() {
        // ạ, ở, ừ, ý là từ thật; ã, ĩ, ỡ chỉ là mảnh chữ hỏng hay ký hiệu.
        val runs = Tokenizer(Language.VI).runs("dạ ạ ừ ở đây có ý ã ĩ ỡ vậy")
        assertEquals(listOf(listOf("dạ", "ạ", "ừ", "ở", "đây", "có", "ý"), listOf("vậy")), runs)
    }

    @Test
    fun vietnameseMergesToneStylesAndDropsMisplacedTones() {
        val runs = Tokenizer(Language.VI).runs("hoà bình khoẻ mạnh thuỷ lợi qúy vị")
        assertEquals(listOf(listOf("hòa", "bình", "khỏe", "mạnh", "thủy", "lợi"), listOf("vị")), runs)
    }
}
