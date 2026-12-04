package vn.projectb.keyboard.layout

import android.text.InputType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LayoutChooserTest {
    @Test
    fun initialPageFollowsFieldClass() {
        assertEquals(Page.NUMBER, LayoutChooser.initialPage(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        assertEquals(Page.NUMBER, LayoutChooser.initialPage(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(Page.PHONE, LayoutChooser.initialPage(InputType.TYPE_CLASS_PHONE))
        assertEquals(Page.DATETIME, LayoutChooser.initialPage(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE))
        assertEquals(Page.ALPHABET, LayoutChooser.initialPage(InputType.TYPE_CLASS_TEXT))
        assertEquals(Page.ALPHABET, LayoutChooser.initialPage(InputType.TYPE_NULL))
    }

    @Test
    fun alphabetUsesNumberRowOnlyWhenShown() {
        assertEquals("qwerty_number_row", LayoutChooser.layoutName(Page.ALPHABET, numberRowShown = true))
        assertEquals("qwerty", LayoutChooser.layoutName(Page.ALPHABET, numberRowShown = false))
        assertEquals("symbols", LayoutChooser.layoutName(Page.SYMBOLS, numberRowShown = true))
    }

    @Test
    fun everyPageHasAValidLayoutFile() {
        for (page in Page.entries) {
            for (numberRow in listOf(true, false)) {
                val file = File("src/main/assets/layouts/${LayoutChooser.layoutName(page, numberRow)}.json")
                assertTrue(file.exists(), file.path)
                LayoutParser.parse(file.readText())
            }
        }
    }

    @Test
    fun numberPadsAreFourEvenRows() {
        for (name in listOf("number", "phone", "datetime")) {
            val layout = LayoutParser.parse(File("src/main/assets/layouts/$name.json").readText())
            assertEquals(4, layout.rows.size, name)
            layout.rows.forEach { assertEquals(4f, it.units, name) }
        }
    }
}
