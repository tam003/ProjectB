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

    @Test
    fun effectAndSoundDefaultsAndResolution() {
        val defaults = KeyboardSettings()
        assertEquals("theme", KeyboardSettings.THEME_FOLLOW)
        assertEquals(0, KeyboardSettings.MIN_SOUND_VOLUME)
        assertEquals(100, KeyboardSettings.MAX_SOUND_VOLUME)
        assertEquals(70, KeyboardSettings.DEFAULT_SOUND_VOLUME)
        assertTrue(defaults.keyPopupEnabled)
        assertEquals(KeyboardSettings.THEME_FOLLOW, defaults.keyEffect)
        assertFalse(defaults.soundEnabled)
        assertEquals(SoundPack.SYSTEM.id, defaults.soundPack)
        assertEquals(70, defaults.soundVolume)

        // Theo chủ đề: nhận hiệu ứng từ theme.
        assertEquals(KeyEffectType.STAR, defaults.effectiveKeyEffect(KeyEffectType.STAR))
        assertEquals(KeyEffectType.NONE, defaults.effectiveKeyEffect(KeyEffectType.NONE))
        // Ghi đè tường minh, kể cả NONE trên theme có hiệu ứng.
        assertEquals(
            KeyEffectType.NONE,
            defaults.copy(keyEffect = KeyEffectType.NONE.name).effectiveKeyEffect(KeyEffectType.RIPPLE),
        )
        assertEquals(
            KeyEffectType.RGB_BORDER,
            defaults.copy(keyEffect = KeyEffectType.RGB_BORDER.name).effectiveKeyEffect(KeyEffectType.NONE),
        )
        // Chuỗi lạ lùi an toàn về hiệu ứng của theme mà không ném ngoại lệ.
        assertEquals(
            KeyEffectType.HEART,
            defaults.copy(keyEffect = "UNKNOWN_EFFECT").effectiveKeyEffect(KeyEffectType.HEART),
        )

        // Bộ âm: mặc định SYSTEM, "theme" theo theme, mã cụ thể ghi đè.
        assertEquals(SoundPack.SYSTEM, defaults.effectiveSoundPack(SoundPack.MECHANICAL.id))
        assertEquals(
            SoundPack.MECHANICAL,
            defaults.copy(soundPack = KeyboardSettings.THEME_FOLLOW).effectiveSoundPack(SoundPack.MECHANICAL.id),
        )
        assertEquals(
            SoundPack.SYSTEM,
            defaults.copy(soundPack = KeyboardSettings.THEME_FOLLOW).effectiveSoundPack("unknown"),
        )
        assertEquals(
            SoundPack.WATER_DROP,
            defaults.copy(soundPack = SoundPack.WATER_DROP.id).effectiveSoundPack(SoundPack.TYPEWRITER.id),
        )
        assertEquals(
            SoundPack.SYSTEM,
            defaults.copy(soundPack = "unknown").effectiveSoundPack(SoundPack.TYPEWRITER.id),
        )
    }
}
