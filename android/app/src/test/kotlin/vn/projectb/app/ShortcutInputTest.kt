package vn.projectb.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShortcutInputTest {
    @Test
    fun acceptsLetterAbbreviations() {
        assertNull(ShortcutInput.validate("hn", "Hà Nội"))
        assertNull(ShortcutInput.validate(" sđt ", "số điện thoại"))
        assertNull(ShortcutInput.validate("a".repeat(16), "x"))
    }

    @Test
    fun rejectsWithReason() {
        assertEquals("Chưa nhập chữ tắt", ShortcutInput.validate("  ", "Hà Nội"))
        assertEquals("Chữ tắt không được có dấu cách", ShortcutInput.validate("h n", "Hà Nội"))
        assertEquals("Chữ tắt chỉ gồm chữ cái", ShortcutInput.validate("hn1", "Hà Nội"))
        assertEquals("Chữ tắt dài tối đa 16 ký tự", ShortcutInput.validate("a".repeat(17), "x"))
        assertEquals("Chưa nhập nội dung thay thế", ShortcutInput.validate("hn", "   "))
    }

    @Test
    fun decomposedInputIsNormalizedBeforeValidating() {
        val nfd = java.text.Normalizer.normalize("hà", java.text.Normalizer.Form.NFD)
        assertNull(ShortcutInput.validate(nfd, "x"))
        assertEquals("hà", ShortcutInput.normalizeAbbreviation(" $nfd "))
        assertEquals("Hà Nội", ShortcutInput.normalizeExpansion(java.text.Normalizer.normalize("Hà Nội", java.text.Normalizer.Form.NFD)))
    }

    @Test
    fun limitsExpansionLength() {
        assertNull(ShortcutInput.validate("hn", "a".repeat(200)))
        assertEquals("Nội dung thay thế dài tối đa 200 ký tự", ShortcutInput.validate("hn", "a".repeat(201)))
    }

    @Test
    fun detectsExistingKeyTheWayRepositoryStoresIt() {
        val nfd = java.text.Normalizer.normalize("Hà", java.text.Normalizer.Form.NFD)
        assertTrue(ShortcutInput.replacesExisting(" $nfd ", setOf("hà")))
        assertFalse(ShortcutInput.replacesExisting("hn", setOf("ko")))
        assertFalse(ShortcutInput.replacesExisting("", setOf("")))
    }
}
