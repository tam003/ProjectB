package vn.projectb.keyboard.view

import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyDescriptionsTest {
    private fun describe(
        code: KeyCode,
        label: String = "",
        shift: ShiftState.Mode = ShiftState.Mode.OFF,
        oneHanded: OneHanded = OneHanded.OFF,
        masked: Boolean = false,
    ) = KeyDescriptions.describe(code, label, shift, oneHanded, masked)

    @Test
    fun charactersReadAsShownOrMasked() {
        assertEquals("a", describe(KeyCode.CHAR, "a"))
        assertEquals("A", describe(KeyCode.CHAR, "A"))
        assertEquals("dấu phẩy", describe(KeyCode.CHAR, ","))
        assertEquals("dấu chấm", describe(KeyCode.CHAR, "a", masked = true))
        assertEquals("dấu chấm", describe(KeyCode.CHAR, "5", masked = true))
    }

    @Test
    fun functionKeysAreNamedEvenWhenMasked() {
        assertEquals("Xoá", describe(KeyCode.BACKSPACE, "⌫", masked = true))
        assertEquals("Dấu cách", describe(KeyCode.SPACE, "Tiếng Việt · Telex", masked = true))
        assertEquals("Ký hiệu", describe(KeyCode.SYMBOLS, "?123"))
        assertEquals("Bàn phím chữ", describe(KeyCode.ALPHABET, "ABC"))
        assertEquals("Đổi ngôn ngữ", describe(KeyCode.LANGUAGE, "🌐"))
    }

    @Test
    fun shiftReadsItsState() {
        assertEquals("Viết hoa", describe(KeyCode.SHIFT, "⇧"))
        assertEquals("Viết hoa, đang bật", describe(KeyCode.SHIFT, "⇧", shift = ShiftState.Mode.ONCE))
        assertEquals("Viết hoa, đã khoá", describe(KeyCode.SHIFT, "⇪", shift = ShiftState.Mode.LOCKED))
    }

    @Test
    fun enterReadsItsAction() {
        assertEquals("Xuống dòng", describe(KeyCode.ENTER, "↵"))
        assertEquals("Gửi", describe(KeyCode.ENTER, "Gửi"))
    }

    @Test
    fun oneHandedButtonsSayWhereKeysGo() {
        assertEquals("Chuyển bàn phím sang trái", describe(KeyCode.ONE_HANDED_SWITCH, "⇆", oneHanded = OneHanded.RIGHT))
        assertEquals("Chuyển bàn phím sang phải", describe(KeyCode.ONE_HANDED_SWITCH, "⇆", oneHanded = OneHanded.LEFT))
        assertEquals("Thoát chế độ một tay", describe(KeyCode.ONE_HANDED_EXIT, "⤢"))
    }
}
