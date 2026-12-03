package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals

class VniViqrTest {
    private fun type(keys: String, config: EngineConfig): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.composing
    }

    private fun assertTyping(cases: Map<String, String>, config: EngineConfig) {
        cases.forEach { (keys, expected) -> assertEquals(expected, type(keys, config), "keys=$keys") }
    }

    private val vni = EngineConfig(method = InputMethod.VNI)
    private val viqr = EngineConfig(method = InputMethod.VIQR)

    @Test
    fun vniWords() = assertTyping(
        mapOf(
            "tie61ng" to "tiếng", "vie65t" to "việt", "nguo72i" to "người", "d9u7o7c5" to "được",
            "hoa2" to "hòa", "toi6" to "tôi", "a8n" to "ăn", "d9i" to "đi", "thuo73" to "thưở", "cu7u1" to "cứu",
        ),
        vni,
    )

    @Test
    fun vniUndo() {
        assertTyping(mapOf("a11" to "a1", "a66" to "a6"), vni.copy(restoreInvalid = false))
        assertTyping(mapOf("a11" to "a1", "a66" to "a6"), vni)
    }

    private fun finish(keys: String, config: EngineConfig): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.finishWord()
    }

    @Test
    fun openUoCommitsAsUoOnlyAfterHThKh() {
        val cases = mapOf(
            "thuo73" to "thuở", "thuo37" to "thuở", "huo7" to "huơ", "quo73" to "quở", "tu7o7" to "tu7o7",
            "ngu7o7" to "ngu7o7", "nguo72i" to "người",
        )
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys, vni), "keys=$keys") }
        val viqrCases = mapOf(
            "thuo+?" to "thuở", "khu+o+" to "khuơ", "quo+?" to "quở", "tu+o+" to "tu+o+", "ngu+o+`i" to "người",
        )
        viqrCases.forEach { (keys, expected) -> assertEquals(expected, finish(keys, viqr), "keys=$keys") }
    }

    @Test
    fun viqrWords() = assertTyping(
        mapOf(
            "tie^'ng" to "tiếng", "vie^.t" to "việt", "ngu+o+`i" to "người", "ddu+o+.c" to "được",
            "a(n" to "ăn", "ddi" to "đi", "a." to "ạ", "hoa`" to "hòa",
        ),
        viqr,
    )
}
