package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyllableValidatorTest {
    private fun valid(word: String): Boolean {
        val decomposed = word.map { VietChars.decompose(it) }
        val tone = decomposed.map { it.second }.firstOrNull { it != Tone.NONE } ?: Tone.NONE
        return SyllableValidator.isValidPrefix(decomposed.map { it.first }, tone)
    }

    @Test
    fun acceptsCompleteSyllablesAndPrefixes() {
        val words = listOf(
            "", "ng", "ngh", "qu", "tiê", "tiên", "tiếng", "người", "khuya", "giữ", "ă", "tă",
            "xoong", "quốc", "thuở", "anh", "gì", "được", "khuỷu", "tuấn",
            "quýt", "quỵt", "quỳn", "quỳnh",
            // Chưa có dấu thanh thì cụm chưa đủ dấu phụ vẫn có thể đang gõ dở.
            "đuo", "đuon", "tien", "yen", "nguoi", "khuyen", "ech",
            "huơ", "khuơ", "quở",
        )
        words.forEach { assertTrue(valid(it), "word=$it") }
    }

    @Test
    fun rejectsNonVietnamese() {
        val words = listOf(
            "cl", "clá", "tian", "as", "tàc", "ơnh", "test", "w", "qa", "tanao", "ưo",
            // Uơ mở chỉ đứng sau h, th, kh; đã có dấu thanh mà cụm vẫn thiếu dấu phụ thì không phải đang gõ dở.
            "tuơ", "uơ", "nguờ", "ýe", "ủe", "tíen",
        )
        words.forEach { assertFalse(valid(it), "word=$it") }
    }
}
