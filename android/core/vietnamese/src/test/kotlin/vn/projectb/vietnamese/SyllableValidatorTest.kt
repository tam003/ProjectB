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
        )
        words.forEach { assertTrue(valid(it), "word=$it") }
    }

    @Test
    fun rejectsNonVietnamese() {
        val words = listOf("cl", "clá", "tian", "as", "tàc", "ơnh", "test", "w", "qa", "tanao", "ưo")
        words.forEach { assertFalse(valid(it), "word=$it") }
    }
}
