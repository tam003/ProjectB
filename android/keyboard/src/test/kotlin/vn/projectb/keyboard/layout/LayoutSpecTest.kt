package vn.projectb.keyboard.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LayoutSpecTest {
    @Test
    fun parsesKeysWithDefaults() {
        val layout = LayoutParser.parse(
            """{"rows":[{"indent":0.5,"keys":[{"label":"a"},{"code":"backspace","width":1.5}]}]}""",
        )
        val row = layout.rows.single()
        assertEquals(0.5f, row.indent)
        assertEquals(KeySpec(label = "a"), row.keys[0])
        assertEquals(KeySpec(code = KeyCode.BACKSPACE, width = 1.5f), row.keys[1])
        assertEquals(3.5f, row.units)
    }

    @Test
    fun everyBundledLayoutHasExpectedWidth() {
        val tenWide = setOf("qwerty", "qwerty_number_row", "symbols", "symbols_shift", "edit")
        val fourWide = setOf("number", "phone", "datetime")
        val files = File("src/main/assets/layouts").listFiles { f -> f.extension == "json" }.orEmpty()
        assertEquals(tenWide + fourWide, files.map { it.nameWithoutExtension }.toSet())
        for (file in files) {
            val layout = LayoutParser.parse(file.readText())
            assertTrue(layout.rows.isNotEmpty(), file.name)
            val expectedWidth = if (file.nameWithoutExtension in fourWide) 4f else 10f
            layout.rows.forEachIndexed { i, row -> assertEquals(expectedWidth, row.units, "${file.name} row $i") }
        }
    }

    @Test
    fun parsesPopupAndDerivesHint() {
        val layout = LayoutParser.parse(
            """{"rows":[{"keys":[{"label":"q","popup":["1"]},{"label":"d","popup":["đ"]},{"label":"w"}]}]}""",
        )
        val (q, d, w) = layout.rows.single().keys
        assertEquals(listOf("1"), q.popup)
        assertEquals("1", q.hint)
        assertEquals(listOf("đ"), d.popup)
        assertEquals(null, d.hint)
        assertEquals(emptyList(), w.popup)
        assertEquals(null, w.hint)
    }

    @Test
    fun vowelsOfferEveryVietnameseLetter() {
        val expected = mapOf(
            "a" to "àáảãạăằắẳẵặâầấẩẫậ",
            "e" to "èéẻẽẹêềếểễệ",
            "i" to "ìíỉĩị",
            "o" to "òóỏõọôồốổỗộơờớởỡợ",
            "u" to "ùúủũụưừứửữự",
            "y" to "ỳýỷỹỵ",
            "d" to "đ",
        )
        for (name in listOf("qwerty", "qwerty_number_row")) {
            val keys = load(name).rows.flatMap { it.keys }.associateBy { it.label }
            for ((label, letters) in expected) {
                val popup = keys.getValue(label).popup
                assertEquals(letters.map { it.toString() }, popup.filter { it.first().isLetter() }, "$name/$label")
            }
        }
    }

    @Test
    fun alphabetPopupsStartWithSymbolAtSamePositionOnSymbolsPage() {
        val qwerty = load("qwerty").rows
        val symbols = load("symbols").rows
        assertEquals(symbols[0].keys.map { it.label }, qwerty[0].keys.map { it.popup.first() })
        assertEquals(symbols[1].keys.take(9).map { it.label }, qwerty[1].keys.map { it.popup.first() })
        // Hàng z–m: bỏ phím shift/xoá ở hai đầu, so với hàng ký hiệu cùng chỗ (bỏ symbols_shift/xoá).
        assertEquals(symbols[2].keys.drop(1).dropLast(1).map { it.label }, qwerty[2].keys.drop(1).dropLast(1).map { it.popup.first() })
    }

    @Test
    fun popupsHaveNoBlankOrDuplicateEntries() {
        val files = File("src/main/assets/layouts").listFiles { f -> f.extension == "json" }.orEmpty()
        for (file in files) {
            for (key in LayoutParser.parse(file.readText()).rows.flatMap { it.keys }) {
                assertTrue(key.popup.none { it.isBlank() }, "${file.name}/${key.label}")
                assertEquals(key.popup.size, key.popup.toSet().size, "${file.name}/${key.label}")
            }
        }
    }

    @Test
    fun onlyBackspaceAndArrowsRepeat() {
        val repeating = KeyCode.entries.filter { it.repeats }.toSet()
        assertEquals(setOf(KeyCode.BACKSPACE, KeyCode.LEFT, KeyCode.RIGHT, KeyCode.UP, KeyCode.DOWN), repeating)
    }

    private fun load(name: String) = LayoutParser.parse(File("src/main/assets/layouts/$name.json").readText())
}
