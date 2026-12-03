package vn.projectb.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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
}
