package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VietnameseTextTest {
    @Test
    fun completeSyllables() {
        val words = listOf(
            "a", "ăn", "không", "được", "người", "nghiêng", "quốc", "gì", "giữ", "gìn", "khuỷu", "thuở", "huơ",
            "xoong", "ếch", "sách", "tuấn", "Việt", "ĐƯỢC", "y", "yêu", "khuya", "kỳ", "ghế", "cũng", "ngày",
        )
        words.forEach { assertTrue(VietnameseText.isSyllable(it), "word=$it") }
    }

    @Test
    fun rejectsPrefixesForeignWordsAndMisspellings() {
        val words = listOf(
            "", "ng", "ngh", "qu", "tiê", "tien", "nguoi", "ech", "đc", "sdt", "ko", "ge", "nghe1", "windows",
            "test", "tuơ", "ýe", "tác1", "việt nam", "ngườii", "fan", "wow", "zo", "ci",
        )
        words.forEach { assertFalse(VietnameseText.isSyllable(it), "word=$it") }
    }

    @Test
    fun stopFinalsOnlyTakeSacOrNang() {
        assertTrue(VietnameseText.isSyllable("tốt"))
        assertTrue(VietnameseText.isSyllable("học"))
        assertFalse(VietnameseText.isSyllable("tồt"))
        listOf("hoc", "mot", "cac", "nhat", "lap", "sach", "hot", "top", "chat").forEach {
            assertFalse(VietnameseText.isSyllable(it), "word=$it")
        }
    }

    @Test
    fun normalizesDecomposedInput() {
        assertTrue(VietnameseText.isSyllable("Việt"))
        assertTrue(VietnameseText.isSyllable("học"))
    }

    @Test
    fun encodesKeysPerMethod() {
        assertEquals("ddc", VietnameseText.encodeKeys("đc", InputMethod.TELEX))
        assertEquals("d9c", VietnameseText.encodeKeys("đc", InputMethod.VNI))
        assertEquals("khoong", VietnameseText.encodeKeys("không", InputMethod.TELEX))
        assertEquals("sddt", VietnameseText.encodeKeys("sđt", InputMethod.TELEX))
    }
}
