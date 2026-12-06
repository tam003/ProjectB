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
        assertEquals(15, onApi30.size)
        assertEquals(16, onApi31.size)
    }

    @Test
    fun builtInImageThemesDeclareAssetPathsAndSeasonalEffects() {
        val imageEntries = BuiltInThemes.all(sdkInt = 34).filter { it.assetPath != null }
        assertEquals(6, imageEntries.size)
        assertEquals(KeyEffectType.SAKURA, BuiltInThemes.specFor(BuiltInThemes.ID_SPRING_SAKURA, false).effect)
        assertEquals(KeyEffectType.BUBBLE, BuiltInThemes.specFor(BuiltInThemes.ID_SUMMER_COAST, false).effect)
        assertEquals(KeyEffectType.MAPLE_LEAF, BuiltInThemes.specFor(BuiltInThemes.ID_AUTUMN_MAPLE, true).effect)
        assertEquals(KeyEffectType.SNOW, BuiltInThemes.specFor(BuiltInThemes.ID_WINTER_SNOW, true).effect)
        assertEquals(KeyEffectType.SPARKLE, BuiltInThemes.specFor(BuiltInThemes.ID_SPACE_NEBULA, true).effect)
        assertEquals(KeyEffectType.FIREFLY, BuiltInThemes.specFor(BuiltInThemes.ID_NATURE_MIST, true).effect)
    }

    @Test
    fun systemThemeAdaptsToLightAndDark() {
        val light = BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark = false)
        val dark = BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark = true)
        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals("#FFF1F2F5", light.background.color)
        assertEquals("#FF0C0D10", dark.background.color)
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
