package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals

class TelexTest {
    private fun type(keys: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.composing
    }

    private fun assertTyping(cases: Map<String, String>, config: EngineConfig = EngineConfig()) {
        cases.forEach { (keys, expected) -> assertEquals(expected, type(keys, config), "keys=$keys") }
    }

    @Test
    fun commonWords() = assertTyping(
        mapOf(
            "vieetj" to "việt", "tieengs" to "tiếng", "tieesng" to "tiếng", "nguwowif" to "người",
            "dduwowcj" to "được", "hoaf" to "hòa", "thuys" to "thúy", "khoer" to "khỏe", "hoanf" to "hoàn",
            "toans" to "toán", "quas" to "quá", "quoocs" to "quốc", "gif" to "gì", "giuwx" to "giữ",
            "khuyeens" to "khuyến", "nguyeenx" to "nguyễn", "muaf" to "mùa", "cuwus" to "cứu",
            "tuaans" to "tuấn", "chaof" to "chào", "ddaay" to "đây", "khoong" to "không",
            "thuowng" to "thương", "ruwowuj" to "rượu", "ddi" to "đi",
        ),
    )

    @Test
    fun wAfterUaHornsTheU() = assertTyping(
        mapOf(
            "muaw" to "mưa", "chuaw" to "chưa", "cuawr" to "cửa", "cuarw" to "cửa", "giuawx" to "giữa",
            "dduaw" to "đưa", "vuawf" to "vừa", "quawng" to "quăng", "muwa" to "mưa", "hoawcj" to "hoặc",
        ),
    )

    @Test
    fun openUoWithHornShowsAsUo() = assertTyping(mapOf("thuowr" to "thuở", "huow" to "huơ"))

    @Test
    fun keepsLetterCase() = assertTyping(mapOf("Vieetj" to "Việt", "VIEETJ" to "VIỆT", "Ddi" to "Đi"))

    @Test
    fun wAloneBecomesU() = assertTyping(mapOf("tw" to "tư", "w" to "ư"))

    @Test
    fun zRemovesToneAndTripleVowelUndoes() = assertTyping(mapOf("asz" to "a", "xooong" to "xoong"))

    @Test
    fun restoresEnglishWords() = assertTyping(
        listOf("class", "windows", "text", "facebook", "mother", "ass").associateWith { it },
    )

    @Test
    fun undoWithoutRestore() = assertTyping(
        mapOf("ass" to "as", "aaa" to "aa", "ww" to "w", "ddd" to "dd"),
        EngineConfig(restoreInvalid = false),
    )

    @Test
    fun newToneStyle() = assertTyping(
        mapOf("hoaf" to "hoà", "thuys" to "thuý", "khoer" to "khoẻ", "hoanf" to "hoàn"),
        EngineConfig(newToneStyle = true),
    )

    @Test
    fun optionalTelexKeys() {
        assertTyping(mapOf("w" to "w", "tw" to "tw"), EngineConfig(telexWAsU = false))
        assertTyping(mapOf("[" to "ơ", "t]" to "tư"), EngineConfig(telexBrackets = true))
    }

    @Test
    fun resetStartsNewWord() {
        val engine = VietnameseEngine()
        "vieetj".forEach { engine.type(it) }
        engine.reset()
        assertEquals("", engine.composing)
        "ddi".forEach { engine.type(it) }
        assertEquals("đi", engine.composing)
    }
}
