package vn.projectb.data

import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyboardSettingsTest {
    @Test
    fun vniAlwaysShowsNumberRow() {
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VNI, numberRow = false).numberRowShown)
        assertFalse(KeyboardSettings(inputMethod = InputMethod.TELEX, numberRow = false).numberRowShown)
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VIQR, numberRow = true).numberRowShown)
    }

    @Test
    fun toggleRemembersLastSide() {
        val left = KeyboardSettings().withOneHanded(OneHanded.LEFT)
        assertEquals(HandSide.LEFT, left.oneHandedSide)
        val off = left.toggledOneHanded()
        assertEquals(OneHanded.OFF, off.oneHanded)
        assertEquals(HandSide.LEFT, off.oneHandedSide)
        assertEquals(OneHanded.LEFT, off.toggledOneHanded().oneHanded)
    }

    @Test
    fun toggleDefaultsToRight() {
        assertEquals(OneHanded.RIGHT, KeyboardSettings().toggledOneHanded().oneHanded)
    }

    @Test
    fun switchSideOnlyWhileOneHanded() {
        val right = KeyboardSettings().withOneHanded(OneHanded.RIGHT)
        assertEquals(OneHanded.LEFT, right.switchedOneHandedSide().oneHanded)
        assertEquals(HandSide.LEFT, right.switchedOneHandedSide().oneHandedSide)
        assertEquals(OneHanded.OFF, KeyboardSettings().switchedOneHandedSide().oneHanded)
    }

    @Test
    fun activeThemeIdFollowsSingleOrPairedMode() {
        val single = KeyboardSettings(themeId = BuiltInThemes.ID_OCEAN, themePairEnabled = false)
        assertEquals(BuiltInThemes.ID_OCEAN, single.activeThemeId(isSystemDark = false))
        assertEquals(BuiltInThemes.ID_OCEAN, single.activeThemeId(isSystemDark = true))

        val paired = KeyboardSettings(
            themePairEnabled = true,
            lightThemeId = BuiltInThemes.ID_SAKURA,
            darkThemeId = BuiltInThemes.ID_AMOLED,
        )
        assertEquals(BuiltInThemes.ID_SAKURA, paired.activeThemeId(isSystemDark = false))
        assertEquals(BuiltInThemes.ID_AMOLED, paired.activeThemeId(isSystemDark = true))
    }

    @Test
    fun withThemeSelectionAndClearDeletedTheme() {
        val base = KeyboardSettings(themePairEnabled = true)
        val day = base.withThemeSelection("custom:1", ThemeSlot.LIGHT)
        val both = day.withThemeSelection("custom:1", ThemeSlot.DARK)
        assertEquals("custom:1", both.lightThemeId)
        assertEquals("custom:1", both.darkThemeId)

        val cleaned = both.copy(themeId = "custom:1").clearDeletedTheme("custom:1")
        assertEquals(BuiltInThemes.ID_SYSTEM, cleaned.themeId)
        assertEquals(BuiltInThemes.ID_LIGHT, cleaned.lightThemeId)
        assertEquals(BuiltInThemes.ID_DARK, cleaned.darkThemeId)
    }
}
