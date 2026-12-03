package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineEditingTest {
    private fun engineWith(keys: String, config: EngineConfig = EngineConfig()) =
        VietnameseEngine(config).also { engine -> keys.forEach { engine.type(it) } }

    /** Gõ [sequence], trong đó `<` là phím xoá lùi. */
    private fun edit(sequence: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        sequence.forEach { if (it == '<') engine.backspace() else engine.type(it) }
        return engine.composing
    }

    private fun assertEditing(cases: Map<String, String>, config: EngineConfig = EngineConfig()) {
        cases.forEach { (sequence, expected) -> assertEquals(expected, edit(sequence, config), "sequence=$sequence") }
    }

    @Test
    fun finalWordPeeksWithoutFinishing() {
        val two = engineWith("two")
        assertEquals("two", two.finalWord)
        assertEquals("tươ", two.composing)
        assertEquals("two", two.rawKeys)
        assertEquals("two", two.finishWord())
        val thuo = engineWith("thuow")
        assertEquals("thuơ", thuo.finalWord)
        assertEquals("thươ", thuo.composing)
        val frozen = engineWith("thuowr").apply { backspace(); backspace() }
        assertEquals(frozen.composing, frozen.finalWord)
        assertEquals("", VietnameseEngine().finalWord)
    }

    @Test
    fun backspaceIntoTrailingUoKeepsComposing() {
        assertEditing(
            mapOf(
                "duwowng<<" to "dươ", "duwowng<<cj" to "dược", "nguwowif<<r" to "ngử",
                "Tuwowngj<<" to "Tượ", "Tuwowngj<<ng" to "Tượng", "thuowng<<ngj" to "thượng",
            ),
        )
        assertEditing(mapOf("duo7ng<<c5" to "dược"), EngineConfig(method = InputMethod.VNI))
    }

    @Test
    fun backspaceMovesToneToConfiguredPosition() {
        assertEditing(mapOf("toans<" to "tóa", "toans<f" to "tòa", "hoafn<" to "hòa", "hoafn<r" to "hỏa"))
        assertEditing(mapOf("hoafn<" to "hoà", "hoafn<r" to "hoả"), EngineConfig(newToneStyle = true))
    }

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
    fun finishAfterBackspaceKeepsVisibleWord() {
        // Phím sau khi xoá lùi là phím mã hoá lại, không phải phím người dùng gõ: chốt đúng chữ đang hiện.
        val engine = VietnameseEngine()
        "duwowng<<".forEach { if (it == '<') engine.backspace() else engine.type(it) }
        assertEquals("dươ", engine.finishWord())
    }

    @Test
    fun finishAfterBackspaceStillWritesOpenUoAsUo() {
        val engine = VietnameseEngine()
        "thuowng<<".forEach { if (it == '<') engine.backspace() else engine.type(it) }
        assertEquals("thươ", engine.composing)
        assertEquals("thuơ", engine.finishWord())
    }

    @Test
    fun backspaceFreezesWhenWordCannotBeReencoded() {
        val engine = engineWith("aaan")
        assertEquals("aan", engine.composing)
        assertEquals("aa", engine.backspace())
        assertEquals("aaa", engine.type('a'))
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
