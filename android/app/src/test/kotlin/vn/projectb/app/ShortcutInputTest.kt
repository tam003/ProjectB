package vn.projectb.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
}
