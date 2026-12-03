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
        assertEquals(listOf(listOf("don't", "stop"), listOf("it's"), listOf("s", "best")), runs)
    }
}
