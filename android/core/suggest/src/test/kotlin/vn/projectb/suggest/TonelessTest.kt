package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals

class TonelessTest {
    @Test
    fun stripsTonesMarksAndStroke() {
        assertEquals("khong", Toneless.key("không"))
        assertEquals("duoc", Toneless.key("được"))
        assertEquals("duoc", Toneless.key("ĐƯỢC"))
        assertEquals("nguyen", Toneless.key("Nguyễn"))
        assertEquals("don't", Toneless.key("Don't"))
    }

    @Test
    fun acceptsDecomposedInput() {
        assertEquals("viet", Toneless.key("việt"))
    }
}
