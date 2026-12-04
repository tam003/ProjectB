package vn.projectb.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuiltInThemesTest {
    @Test
    fun materialYouOnlyShownOnApi31Plus() {
        val onApi30 = BuiltInThemes.all(sdkInt = 30).map { it.id }
        val onApi31 = BuiltInThemes.all(sdkInt = 31).map { it.id }
        assertFalse(BuiltInThemes.ID_MATERIAL_YOU in onApi30)
        assertTrue(BuiltInThemes.ID_MATERIAL_YOU in onApi31)
        assertEquals(9, onApi30.size)
        assertEquals(10, onApi31.size)
    }

    @Test
    fun systemThemeAdaptsToLightAndDark() {
        val light = BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark = false)
        val dark = BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark = true)
        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals("#FFE8EAED", light.background.color)
        assertEquals("#FF202124", dark.background.color)
    }

    @Test
    fun allBuiltInThemesHaveReadableKeyTextContrast() {
        for (entry in BuiltInThemes.all(sdkInt = 34)) {
            for (dark in listOf(false, true)) {
                val spec = BuiltInThemes.specFor(entry.id, isSystemDark = dark)
                val text = ThemeColor.parse(spec.colors.text)!!
                val keyFill = ThemeColor.parse(spec.key.fillColor)!!
                val bgColors = buildList {
                    add(ThemeColor.parse(spec.background.color)!!)
                    if (spec.background.type == ThemeBackgroundType.GRADIENT) {
                        add(ThemeColor.parse(spec.background.gradientEnd)!!)
                    }
                }
                for (bg in bgColors) {
                    val blendedKey = ThemeColor.blendOver(ThemeColor.withOpacityPercent(keyFill, spec.key.opacity), bg)
                    val ratio = ThemeColor.contrastRatio(text, blendedKey)
                    assertTrue(ratio >= 4.5, "${entry.id} (dark=$dark) có độ tương phản quá thấp: $ratio")
                }
            }
        }
    }
}
