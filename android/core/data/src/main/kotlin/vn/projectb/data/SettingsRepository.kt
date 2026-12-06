package vn.projectb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import vn.projectb.network.KeyboardApiClient

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<KeyboardSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    companion object {
        @Volatile
        private var instance: SettingsRepository? = null

        /**
         * Một instance cho cả tiến trình: DataStore cấm hai đối tượng cùng mở một file, mà IME và app cài đặt chạy chung tiến trình.
         * File đặt ở vùng device-protected để bàn phím đọc được cả khi máy vừa khởi động và chưa mở khoá (Direct Boot).
         */
        fun get(context: Context): SettingsRepository = instance ?: synchronized(this) {
            // Lấy ngoài lambda: DataStore giữ produceFile suốt đời tiến trình, bắt `context` vào đó là giữ luôn service
            // (cùng view, từ điển) hay Activity gọi get đầu tiên sau khi chúng đã bị huỷ.
            val app = context.applicationContext
            instance ?: SettingsRepository(
                PreferenceDataStoreFactory.create(
                    // File hỏng thì quay về mặc định, không để ngoại lệ làm sập bàn phím.
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                ) {
                    app.createDeviceProtectedStorageContext().preferencesDataStoreFile("keyboard_settings")
                },
            ).also { instance = it }
        }
    }
}

private object Keys {
    val VIETNAMESE = booleanPreferencesKey("vietnamese_enabled")
    val METHOD = stringPreferencesKey("input_method")
    val NEW_TONE_STYLE = booleanPreferencesKey("new_tone_style")
    val RESTORE_INVALID = booleanPreferencesKey("restore_invalid")
    val TELEX_W_AS_U = booleanPreferencesKey("telex_w_as_u")
    val TELEX_BRACKETS = booleanPreferencesKey("telex_brackets")
    val SUGGESTIONS = booleanPreferencesKey("suggestions_enabled")
    val AUTOCORRECT = booleanPreferencesKey("autocorrect_enabled")
    val LEARNING = booleanPreferencesKey("learning_enabled")
    val SHORTCUTS = booleanPreferencesKey("shortcuts_enabled")
    val LONG_PRESS_MS = intPreferencesKey("long_press_ms")
    val KEY_HINTS = booleanPreferencesKey("show_key_hints")
    val CLIPBOARD = booleanPreferencesKey("clipboard_enabled")
    val CLIPBOARD_MAX = intPreferencesKey("clipboard_max_items")
    val CLIPBOARD_EXPIRY = intPreferencesKey("clipboard_expiry_minutes")
    val HEIGHT_PERCENT = intPreferencesKey("keyboard_height_percent")
    val TEXT_PERCENT = intPreferencesKey("key_text_percent")
    val KEY_GAP = intPreferencesKey("key_gap_dp")
    val ONE_HANDED = stringPreferencesKey("one_handed")
    val ONE_HANDED_SIDE = stringPreferencesKey("one_handed_side")
    val NUMBER_ROW = booleanPreferencesKey("number_row")
    val HAPTICS = booleanPreferencesKey("haptics_enabled")
    val THEME_ID = stringPreferencesKey("theme_id")
    val THEME_PAIR = booleanPreferencesKey("theme_pair_enabled")
    val LIGHT_THEME_ID = stringPreferencesKey("light_theme_id")
    val DARK_THEME_ID = stringPreferencesKey("dark_theme_id")
    val KEY_POPUP_ENABLED = booleanPreferencesKey("key_popup_enabled")
    val KEY_EFFECT = stringPreferencesKey("key_effect")
    val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
    val SOUND_PACK = stringPreferencesKey("sound_pack")
    val SOUND_VOLUME = intPreferencesKey("sound_volume")
    val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
    val WIFI_ONLY_DOWNLOAD = booleanPreferencesKey("wifi_only_download")
    val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
}

// Giá trị ngoài khoảng (file sửa tay, phiên bản cũ) được kéo về khoảng hợp lệ khi đọc, không làm hỏng bàn phím.
private fun Preferences.toSettings(): KeyboardSettings {
    val defaults = KeyboardSettings()
    return KeyboardSettings(
        vietnameseEnabled = this[Keys.VIETNAMESE] ?: defaults.vietnameseEnabled,
        inputMethod = enumOrDefault(this[Keys.METHOD], defaults.inputMethod),
        newToneStyle = this[Keys.NEW_TONE_STYLE] ?: defaults.newToneStyle,
        restoreInvalid = this[Keys.RESTORE_INVALID] ?: defaults.restoreInvalid,
        telexWAsU = this[Keys.TELEX_W_AS_U] ?: defaults.telexWAsU,
        telexBrackets = this[Keys.TELEX_BRACKETS] ?: defaults.telexBrackets,
        suggestionsEnabled = this[Keys.SUGGESTIONS] ?: defaults.suggestionsEnabled,
        autocorrectEnabled = this[Keys.AUTOCORRECT] ?: defaults.autocorrectEnabled,
        learningEnabled = this[Keys.LEARNING] ?: defaults.learningEnabled,
        shortcutsEnabled = this[Keys.SHORTCUTS] ?: defaults.shortcutsEnabled,
        longPressMs = (this[Keys.LONG_PRESS_MS] ?: defaults.longPressMs)
            .coerceIn(KeyboardSettings.MIN_LONG_PRESS_MS, KeyboardSettings.MAX_LONG_PRESS_MS),
        showKeyHints = this[Keys.KEY_HINTS] ?: defaults.showKeyHints,
        clipboardEnabled = this[Keys.CLIPBOARD] ?: defaults.clipboardEnabled,
        clipboardMaxItems = (this[Keys.CLIPBOARD_MAX] ?: defaults.clipboardMaxItems).coerceIn(1, MAX_CLIPBOARD_ITEMS),
        clipboardExpiryMinutes = (this[Keys.CLIPBOARD_EXPIRY] ?: defaults.clipboardExpiryMinutes).coerceAtLeast(0),
        keyboardHeightPercent = (this[Keys.HEIGHT_PERCENT] ?: defaults.keyboardHeightPercent)
            .coerceIn(KeyboardSettings.MIN_SIZE_PERCENT, KeyboardSettings.MAX_SIZE_PERCENT),
        keyTextPercent = (this[Keys.TEXT_PERCENT] ?: defaults.keyTextPercent)
            .coerceIn(KeyboardSettings.MIN_SIZE_PERCENT, KeyboardSettings.MAX_SIZE_PERCENT),
        keyGapDp = (this[Keys.KEY_GAP] ?: defaults.keyGapDp)
            .coerceIn(KeyboardSettings.MIN_KEY_GAP_DP, KeyboardSettings.MAX_KEY_GAP_DP),
        oneHanded = enumOrDefault(this[Keys.ONE_HANDED], defaults.oneHanded),
        oneHandedSide = enumOrDefault(this[Keys.ONE_HANDED_SIDE], defaults.oneHandedSide),
        numberRow = this[Keys.NUMBER_ROW] ?: defaults.numberRow,
        hapticsEnabled = this[Keys.HAPTICS] ?: defaults.hapticsEnabled,
        themeId = nonBlankOrDefault(Keys.THEME_ID, defaults.themeId),
        themePairEnabled = this[Keys.THEME_PAIR] ?: defaults.themePairEnabled,
        lightThemeId = nonBlankOrDefault(Keys.LIGHT_THEME_ID, defaults.lightThemeId),
        darkThemeId = nonBlankOrDefault(Keys.DARK_THEME_ID, defaults.darkThemeId),
        keyPopupEnabled = this[Keys.KEY_POPUP_ENABLED] ?: defaults.keyPopupEnabled,
        keyEffect = keyEffectOrDefault(this[Keys.KEY_EFFECT], defaults.keyEffect),
        soundEnabled = this[Keys.SOUND_ENABLED] ?: defaults.soundEnabled,
        soundPack = soundPackOrDefault(this[Keys.SOUND_PACK], defaults.soundPack),
        soundVolume = (this[Keys.SOUND_VOLUME] ?: defaults.soundVolume)
            .coerceIn(KeyboardSettings.MIN_SOUND_VOLUME, KeyboardSettings.MAX_SOUND_VOLUME),
        serverBaseUrl = this[Keys.SERVER_BASE_URL]?.let { KeyboardApiClient.normalizeBaseUrl(it) }
            ?: defaults.serverBaseUrl,
        wifiOnlyDownload = this[Keys.WIFI_ONLY_DOWNLOAD] ?: defaults.wifiOnlyDownload,
        appThemeMode = enumOrDefault(this[Keys.APP_THEME_MODE], defaults.appThemeMode),
    )
}

private fun keyEffectOrDefault(value: String?, default: String): String = when {
    value == KeyboardSettings.THEME_FOLLOW -> value
    value != null && KeyEffectType.entries.any { it.name == value } -> value
    else -> default
}

private fun soundPackOrDefault(value: String?, default: String): String = when {
    value == KeyboardSettings.THEME_FOLLOW -> value
    value != null && SoundPack.entries.any { it.id == value } -> value
    else -> default
}

// Chuỗi rỗng hoặc chỉ toàn khoảng trắng trong DataStore (file sửa tay/lỗi ghi) phải lùi về mặc định để bàn phím luôn có chủ đề hợp lệ.
private fun Preferences.nonBlankOrDefault(key: Preferences.Key<String>, default: String): String =
    this[key]?.trim()?.ifEmpty { null } ?: default

private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    name?.let { stored -> enumValues<E>().firstOrNull { it.name == stored } } ?: default

private const val MAX_CLIPBOARD_ITEMS = 500

private fun MutablePreferences.write(settings: KeyboardSettings) {
    this[Keys.VIETNAMESE] = settings.vietnameseEnabled
    this[Keys.METHOD] = settings.inputMethod.name
    this[Keys.NEW_TONE_STYLE] = settings.newToneStyle
    this[Keys.RESTORE_INVALID] = settings.restoreInvalid
    this[Keys.TELEX_W_AS_U] = settings.telexWAsU
    this[Keys.TELEX_BRACKETS] = settings.telexBrackets
    this[Keys.SUGGESTIONS] = settings.suggestionsEnabled
    this[Keys.AUTOCORRECT] = settings.autocorrectEnabled
    this[Keys.LEARNING] = settings.learningEnabled
    this[Keys.SHORTCUTS] = settings.shortcutsEnabled
    this[Keys.LONG_PRESS_MS] = settings.longPressMs
    this[Keys.KEY_HINTS] = settings.showKeyHints
    this[Keys.CLIPBOARD] = settings.clipboardEnabled
    this[Keys.CLIPBOARD_MAX] = settings.clipboardMaxItems
    this[Keys.CLIPBOARD_EXPIRY] = settings.clipboardExpiryMinutes
    this[Keys.HEIGHT_PERCENT] = settings.keyboardHeightPercent
    this[Keys.TEXT_PERCENT] = settings.keyTextPercent
    this[Keys.KEY_GAP] = settings.keyGapDp
    this[Keys.ONE_HANDED] = settings.oneHanded.name
    this[Keys.ONE_HANDED_SIDE] = settings.oneHandedSide.name
    this[Keys.NUMBER_ROW] = settings.numberRow
    this[Keys.HAPTICS] = settings.hapticsEnabled
    this[Keys.THEME_ID] = settings.themeId
    this[Keys.THEME_PAIR] = settings.themePairEnabled
    this[Keys.LIGHT_THEME_ID] = settings.lightThemeId
    this[Keys.DARK_THEME_ID] = settings.darkThemeId
    this[Keys.KEY_POPUP_ENABLED] = settings.keyPopupEnabled
    this[Keys.KEY_EFFECT] = settings.keyEffect
    this[Keys.SOUND_ENABLED] = settings.soundEnabled
    this[Keys.SOUND_PACK] = settings.soundPack
    this[Keys.SOUND_VOLUME] = settings.soundVolume
    this[Keys.SERVER_BASE_URL] = KeyboardApiClient.normalizeBaseUrl(settings.serverBaseUrl)
        ?: KeyboardApiClient.DEFAULT_BASE_URL
    this[Keys.WIFI_ONLY_DOWNLOAD] = settings.wifiOnlyDownload
    this[Keys.APP_THEME_MODE] = settings.appThemeMode.name
}
