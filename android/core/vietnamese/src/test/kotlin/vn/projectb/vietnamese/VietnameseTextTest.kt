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
    fun rejectsMisplacedTone() {
        // Dấu phải nằm ở chỗ kiểu cũ hoặc kiểu mới đặt: qúy, hóan, muà là viết sai.
        listOf("qúy", "hóan", "muà", "gía", "tóan").forEach { assertFalse(VietnameseText.isSyllable(it), "word=$it") }
        listOf("hòa", "hoà", "khỏe", "khoẻ", "thủy", "thuỷ", "quý", "hoán", "của", "giá").forEach {
            assertTrue(VietnameseText.isSyllable(it), "word=$it")
        }
    }

    @Test
    fun movesToneToRequestedStyle() {
        assertEquals("hoà", VietnameseText.withToneStyle("hòa", newStyle = true))
        assertEquals("hòa", VietnameseText.withToneStyle("hoà", newStyle = false))
        assertEquals("khoẻ", VietnameseText.withToneStyle("khỏe", newStyle = true))
        assertEquals("thủy", VietnameseText.withToneStyle("thuỷ", newStyle = false))
        assertEquals("Hoà", VietnameseText.withToneStyle("Hòa", newStyle = true))
        assertEquals("hoàn", VietnameseText.withToneStyle("hoàn", newStyle = true))
        assertEquals("không", VietnameseText.withToneStyle("không", newStyle = true))
        // Không phải âm tiết thì để nguyên, không dời dấu của chữ nước ngoài.
        listOf("café", "qúy", "the", "", "hoa").forEach { assertEquals(it, VietnameseText.withToneStyle(it, newStyle = true)) }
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
        // oo gõ thẳng thành ô nên chữ o thứ hai phải gõ lặp để huỷ dấu mũ.
        assertEquals("booong", VietnameseText.encodeKeys("boong", InputMethod.TELEX))
        assertEquals("ngoeoof", VietnameseText.encodeKeys("ngoèo", InputMethod.TELEX))
        assertEquals("boong", VietnameseText.encodeKeys("boong", InputMethod.VNI))
        for (word in listOf("boong", "ngoèo", "moóc", "xoong")) {
            val engine = VietnameseEngine()
            VietnameseText.encodeKeys(word, InputMethod.TELEX).forEach { engine.type(it) }
            assertEquals(word, engine.finishWord())
        }
    }
}
