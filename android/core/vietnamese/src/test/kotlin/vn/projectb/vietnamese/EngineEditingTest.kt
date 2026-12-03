package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineEditingTest {
    private fun engineWith(keys: String, config: EngineConfig = EngineConfig()) =
        VietnameseEngine(config).also { engine -> keys.forEach { engine.type(it) } }

    @Test
    fun encodesCanonicalKeys() {
        assertEquals("nguwowif".toList(), Encoder.encode("người", InputMethod.TELEX))
        assertEquals("ngu7o7i2".toList(), Encoder.encode("người", InputMethod.VNI))
        assertEquals("ddi".toList(), Encoder.encode("đi", InputMethod.VIQR))
        assertEquals("Vieetj".toList(), Encoder.encode("Việt", InputMethod.TELEX))
    }

    @Test
    fun backspaceRemovesLastVisibleCharacter() {
        val engine = engineWith("tieengs")
        assertEquals("tiến", engine.backspace())
        assertEquals("tiếng", engine.type('g'))
    }

    @Test
    fun backspaceOnRestoredWord() {
        val engine = engineWith("class")
        assertEquals("clas", engine.backspace())
        assertEquals("class", engine.type('s'))
    }

    @Test
    fun backspaceFreezesWhenWordCannotBeReencoded() {
        val engine = engineWith("ass")
        assertEquals("as", engine.backspace())
        assertEquals("ass", engine.type('s'))
    }

    @Test
    fun backspaceInsideUoKeepsVisibleText() {
        val engine = engineWith("nguwowif")
        assertEquals("ngườ", engine.backspace())
        assertEquals("người", engine.type('i'))
    }

    @Test
    fun backspaceToEmpty() {
        val engine = engineWith("as")
        assertEquals("", engine.backspace())
        assertEquals("", engine.backspace())
        engine.type('d')
        assertEquals("đ", engine.type('d'))
    }

    @Test
    fun acceptsLettersAndMethodMarks() {
        val telex = VietnameseEngine()
        assertTrue(telex.accepts('a'))
        assertFalse(telex.accepts('1'))
        assertFalse(telex.accepts('['))
        assertTrue(VietnameseEngine(EngineConfig(telexBrackets = true)).accepts('['))

        val vni = VietnameseEngine(EngineConfig(method = InputMethod.VNI))
        assertFalse(vni.accepts('1'))
        vni.type('a')
        assertTrue(vni.accepts('1'))

        val viqr = VietnameseEngine(EngineConfig(method = InputMethod.VIQR))
        assertFalse(viqr.accepts('\''))
        viqr.type('a')
        assertTrue(viqr.accepts('\''))
    }
}
