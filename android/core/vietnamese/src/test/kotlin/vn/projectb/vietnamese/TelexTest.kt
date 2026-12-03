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
    fun openUoShowsHornedWhileTyping() = assertTyping(
        mapOf("nguwow" to "ngươ", "thuow" to "thươ", "tuwow" to "tươ", "thuowr" to "thưở", "huow" to "hươ"),
    )

    @Test
    fun keepsLetterCase() = assertTyping(mapOf("Vieetj" to "Việt", "VIEETJ" to "VIỆT", "Ddi" to "Đi"))

    @Test
    fun wAloneBecomesU() = assertTyping(mapOf("tw" to "tư", "w" to "ư"))

    @Test
    fun zRemovesToneAndTripleVowelUndoes() = assertTyping(mapOf("asz" to "a", "xooong" to "xoong"))

    @Test
    fun restoresEnglishWords() = assertTyping(
        listOf(
            "class", "windows", "text", "facebook", "mother", "office", "coffee", "password", "google", "write",
            "water", "staff", "between", "user", "yes",
        ).associateWith { it },
    )

    @Test
    fun undoGivesPlainLetters() {
        val cases = mapOf(
            "ww" to "w", "aaa" to "aa", "ddd" to "dd", "ass" to "as", "tieengss" to "tiêngs", "thuoww" to "thuow",
        )
        assertTyping(cases)
        assertTyping(cases, EngineConfig(restoreInvalid = false))
    }

    @Test
    fun noRestoreWhileMarksMayStillCome() {
        val engine = VietnameseEngine()
        val shown = "dduongwf".map { engine.type(it) }
        assertEquals(listOf("d", "đ", "đu", "đuo", "đuon", "đuong", "đương", "đường"), shown)
    }

    private fun finish(keys: String, config: EngineConfig = EngineConfig()): String {
        val engine = VietnameseEngine(config)
        keys.forEach { engine.type(it) }
        return engine.finishWord()
    }

    @Test
    fun openUoOnlyAfterHThKhQuWhenFinished() {
        val cases = mapOf(
            "huow" to "huơ", "khuow" to "khuơ", "thuowr" to "thuở", "quowr" to "quở", "two" to "two", "wow" to "wow",
            "huowf" to "huờ", "THUOWR" to "THUỞ", "Khuow" to "Khuơ", "nguwow" to "nguwow", "tuwowj" to "tuwowj",
        )
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys), "keys=$keys") }
        val noRestore = EngineConfig(restoreInvalid = false)
        assertEquals("tươ", finish("two", noRestore))
        assertEquals("thuở", finish("thuowr", noRestore))
    }

    @Test
    fun thuoShowsHornedUntilCommitted() {
        val engine = VietnameseEngine()
        assertEquals(listOf("t", "th", "thu", "thuo", "thươ", "thưở"), "thuowr".map { engine.type(it) })
        assertEquals("thuở", engine.finishWord())
    }

    @Test
    fun finishWordReturnsComposingOtherwise() {
        val cases = mapOf("nguwowif" to "người", "thuowng" to "thương", "class" to "class", "ass" to "as", "tuo" to "tuo")
        cases.forEach { (keys, expected) -> assertEquals(expected, finish(keys), "keys=$keys") }
    }

    @Test
    fun finishWordResetsEngine() {
        val engine = VietnameseEngine()
        "two".forEach { engine.type(it) }
        engine.finishWord()
        assertEquals("", engine.composing)
        assertEquals("", engine.finishWord())
        "ddi".forEach { engine.type(it) }
        assertEquals("đi", engine.composing)
    }

    @Test
    fun noRestoreWhileTypingWordsThatPassThroughOpenUo() {
        val engine = VietnameseEngine()
        val shown = "nguwowif".map { engine.type(it) }
        assertEquals(listOf("n", "ng", "ngu", "ngư", "ngươ", "ngươ", "ngươi", "người"), shown)
        val tuong = VietnameseEngine()
        assertEquals(listOf("t", "tu", "tư", "tươ", "tươ", "tươn", "tương"), "tuwowng".map { tuong.type(it) })
    }

    @Test
    fun newToneStyle() = assertTyping(
        mapOf("hoaf" to "hoà", "thuys" to "thuý", "khoer" to "khoẻ", "hoanf" to "hoàn"),
        EngineConfig(newToneStyle = true),
    )

    @Test
    fun optionalTelexKeys() {
        assertTyping(mapOf("w" to "w", "tw" to "tw"), EngineConfig(telexWAsU = false))
        assertTyping(
            mapOf("[" to "ơ", "t]" to "tư", "T]" to "Tư", "TR]" to "TRƯ", "TR[" to "TRƠ", "Tr]" to "Trư"),
            EngineConfig(telexBrackets = true),
        )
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
