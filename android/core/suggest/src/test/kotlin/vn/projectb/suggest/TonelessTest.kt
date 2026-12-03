package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
    fun stripsOnlyToneMarks() {
        assertEquals("đươc", Toneless.stripTones("được"))
        assertEquals("ngươi", Toneless.stripTones("người"))
        assertEquals("viêt", Toneless.stripTones("việt"))
        assertEquals("ĐƯƠC", Toneless.stripTones("ĐƯỢC"))
        assertEquals("the", Toneless.stripTones("the"))
    }

    @Test
    fun findsToneMark() {
        assertEquals(null, Toneless.toneOf("đươc"))
        assertEquals(null, Toneless.toneOf("khong"))
        assertEquals(Toneless.toneOf("cái"), Toneless.toneOf("kái"))
        assertTrue(Toneless.toneOf("cái") != Toneless.toneOf("cài"))
        assertTrue(Toneless.toneOf("được") != null)
    }

    @Test
    fun acceptsDecomposedInput() {
        assertEquals("viet", Toneless.key("việt"))
    }
}
