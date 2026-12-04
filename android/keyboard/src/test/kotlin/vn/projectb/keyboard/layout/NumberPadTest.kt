package vn.projectb.keyboard.layout

import android.text.InputType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class NumberPadTest {
    private val pad = LayoutParser.parse(File("src/main/assets/layouts/number.json").readText())

    private fun lastRow(layout: LayoutSpec) = layout.rows.last().keys.map { it.label ?: it.code.name }

    @Test
    fun plainNumberHidesDecimalAndMinus() {
        val adapted = NumberPad.adapt(pad, InputType.TYPE_CLASS_NUMBER)
        assertEquals(listOf("0", "ENTER"), lastRow(adapted))
        assertEquals(3f, adapted.rows.last().keys.first().width)
        adapted.rows.forEach { assertEquals(4f, it.units) }
    }

    @Test
    fun decimalKeepsDot() {
        val adapted = NumberPad.adapt(pad, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        assertEquals(listOf("0", ".", "ENTER"), lastRow(adapted))
        assertEquals(2f, adapted.rows.last().keys.first().width)
    }

    @Test
    fun signedDecimalKeepsEverything() {
        val flags = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        assertEquals(pad, NumberPad.adapt(pad, flags))
    }
}
