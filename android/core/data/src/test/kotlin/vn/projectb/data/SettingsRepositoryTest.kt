package vn.projectb.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.store(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tmp.root, "settings.preferences_pb") }

    @Test
    fun defaultsWhenEmpty() = runTest {
        assertEquals(KeyboardSettings(), SettingsRepository(store()).settings.first())
    }

    @Test
    fun updatePersists() = runTest {
        val repository = SettingsRepository(store())
        repository.update { it.copy(inputMethod = InputMethod.VNI, newToneStyle = true, vietnameseEnabled = false) }
        val saved = repository.settings.first()
        assertEquals(InputMethod.VNI, saved.inputMethod)
        assertEquals(true, saved.newToneStyle)
        assertEquals(false, saved.vietnameseEnabled)
    }

    @Test
    fun unknownMethodFallsBackToTelex() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("input_method")] = "XYZ" }
        assertEquals(InputMethod.TELEX, SettingsRepository(store).settings.first().inputMethod)
    }

    @Test
    fun suggestionSwitchesDefaultOnAndPersist() = runTest {
        val repository = SettingsRepository(store())
        val defaults = repository.settings.first()
        assertEquals(
            listOf(true, true, true, true),
            listOf(defaults.suggestionsEnabled, defaults.autocorrectEnabled, defaults.learningEnabled, defaults.shortcutsEnabled),
        )
        repository.update {
            it.copy(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false, shortcutsEnabled = false)
        }
        assertEquals(
            KeyboardSettings(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false, shortcutsEnabled = false),
            repository.settings.first(),
        )
    }

    @Test
    fun keyAndClipboardSettingsDefaultAndPersist() = runTest {
        val repository = SettingsRepository(store())
        val defaults = repository.settings.first()
        assertEquals(400, defaults.longPressMs)
        assertTrue(defaults.showKeyHints)
        assertTrue(defaults.clipboardEnabled)
        assertEquals(50, defaults.clipboardMaxItems)
        assertEquals(60, defaults.clipboardExpiryMinutes)
        repository.update {
            it.copy(longPressMs = 300, showKeyHints = false, clipboardEnabled = false, clipboardMaxItems = 20, clipboardExpiryMinutes = 0)
        }
        assertEquals(
            KeyboardSettings(longPressMs = 300, showKeyHints = false, clipboardEnabled = false, clipboardMaxItems = 20, clipboardExpiryMinutes = 0),
            repository.settings.first(),
        )
    }

    @Test
    fun outOfRangeValuesAreClampedOnRead() = runTest {
        val repository = SettingsRepository(store())
        repository.update { it.copy(longPressMs = 5_000, clipboardMaxItems = 0, clipboardExpiryMinutes = -5) }
        val settings = repository.settings.first()
        assertEquals(KeyboardSettings.MAX_LONG_PRESS_MS, settings.longPressMs)
        assertEquals(1, settings.clipboardMaxItems)
        assertEquals(0, settings.clipboardExpiryMinutes)
        repository.update { it.copy(longPressMs = 10) }
        assertEquals(KeyboardSettings.MIN_LONG_PRESS_MS, repository.settings.first().longPressMs)
    }

    @Test
    fun layoutSettingsPersist() = runTest {
        val repository = SettingsRepository(store())
        repository.update {
            it.copy(keyboardHeightPercent = 120, keyTextPercent = 90, keyGapDp = 5, numberRow = true, hapticsEnabled = false)
                .withOneHanded(OneHanded.LEFT)
        }
        val saved = repository.settings.first()
        assertEquals(120, saved.keyboardHeightPercent)
        assertEquals(90, saved.keyTextPercent)
        assertEquals(5, saved.keyGapDp)
        assertEquals(true, saved.numberRow)
        assertEquals(false, saved.hapticsEnabled)
        assertEquals(OneHanded.LEFT, saved.oneHanded)
        assertEquals(HandSide.LEFT, saved.oneHandedSide)
    }

    @Test
    fun outOfRangeLayoutValuesAreClamped() = runTest {
        val store = store()
        store.edit {
            it[intPreferencesKey("keyboard_height_percent")] = 500
            it[intPreferencesKey("key_text_percent")] = 10
            it[intPreferencesKey("key_gap_dp")] = -4
            it[stringPreferencesKey("one_handed")] = "MIDDLE"
            it[stringPreferencesKey("one_handed_side")] = "UP"
        }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(130, settings.keyboardHeightPercent)
        assertEquals(80, settings.keyTextPercent)
        assertEquals(0, settings.keyGapDp)
        assertEquals(OneHanded.OFF, settings.oneHanded)
        assertEquals(HandSide.RIGHT, settings.oneHandedSide)
    }

    // File cài đặt của bản M2b không có khoá mới: giữ giá trị cũ, phần mới lấy mặc định.
    @Test
    fun oldFileKeepsValuesAndGetsNewDefaults() = runTest {
        val store = store()
        store.edit {
            it[stringPreferencesKey("input_method")] = "VNI"
            it[intPreferencesKey("long_press_ms")] = 300
        }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(InputMethod.VNI, settings.inputMethod)
        assertEquals(300, settings.longPressMs)
        assertEquals(100, settings.keyboardHeightPercent)
        assertEquals(3, settings.keyGapDp)
        assertEquals(true, settings.hapticsEnabled)
        assertEquals(false, settings.numberRow)
    }

    @Test
    fun themeSettingsDefaultPersistAndRejectBlank() = runTest {
        val store = store()
        val repository = SettingsRepository(store)
        val defaults = repository.settings.first()
        assertEquals(BuiltInThemes.ID_SYSTEM, defaults.themeId)
        assertEquals(false, defaults.themePairEnabled)
        assertEquals(BuiltInThemes.ID_LIGHT, defaults.lightThemeId)
        assertEquals(BuiltInThemes.ID_DARK, defaults.darkThemeId)

        repository.update {
            it.copy(
                themeId = "custom:abc",
                themePairEnabled = true,
                lightThemeId = BuiltInThemes.ID_SAKURA,
                darkThemeId = BuiltInThemes.ID_AMOLED,
            )
        }
        val saved = repository.settings.first()
        assertEquals("custom:abc", saved.themeId)
        assertEquals(true, saved.themePairEnabled)
        assertEquals(BuiltInThemes.ID_SAKURA, saved.lightThemeId)
        assertEquals(BuiltInThemes.ID_AMOLED, saved.darkThemeId)

        store.edit {
            it[stringPreferencesKey("theme_id")] = "   "
            it[stringPreferencesKey("light_theme_id")] = ""
            it[stringPreferencesKey("dark_theme_id")] = ""
        }
        val sanitized = repository.settings.first()
        assertEquals(BuiltInThemes.ID_SYSTEM, sanitized.themeId)
        assertEquals(BuiltInThemes.ID_LIGHT, sanitized.lightThemeId)
        assertEquals(BuiltInThemes.ID_DARK, sanitized.darkThemeId)
    }
}
