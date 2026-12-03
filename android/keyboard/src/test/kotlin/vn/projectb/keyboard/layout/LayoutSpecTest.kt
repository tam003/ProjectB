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
    fun everyBundledLayoutIsTenUnitsWide() {
        val files = File("src/main/assets/layouts").listFiles { f -> f.extension == "json" }.orEmpty()
        assertEquals(
            setOf("qwerty", "qwerty_number_row", "symbols", "symbols_shift"),
            files.map { it.nameWithoutExtension }.toSet(),
        )
        for (file in files) {
            val layout = LayoutParser.parse(file.readText())
            assertTrue(layout.rows.isNotEmpty(), file.name)
            layout.rows.forEachIndexed { i, row -> assertEquals(10f, row.units, "${file.name} row $i") }
        }
    }
}
