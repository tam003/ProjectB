package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsSummariesTest {
    private val defaults = KeyboardSettings()

    @Test
    fun layout() {
        assertEquals("Chiều cao 100%, một tay: tắt", SettingsSummaries.layout(defaults))
        assertEquals(
            "Chiều cao 120%, một tay: phải",
            SettingsSummaries.layout(defaults.copy(keyboardHeightPercent = 120).withOneHanded(OneHanded.RIGHT)),
        )
    }

    @Test
    fun keys() {
        assertEquals("Ký tự ở góc phím, nhấn giữ 0,4 giây", SettingsSummaries.keys(defaults))
        assertEquals("Hàng số, ký tự ở góc phím, nhấn giữ 0,4 giây", SettingsSummaries.keys(defaults.copy(inputMethod = InputMethod.VNI)))
        assertEquals("Nhấn giữ 0,3 giây", SettingsSummaries.keys(defaults.copy(showKeyHints = false, longPressMs = 300)))
    }

    @Test
    fun feedbackAndInputMethod() {
        assertEquals("Rung khi gõ: bật", SettingsSummaries.feedback(defaults))
        assertEquals("Rung khi gõ: tắt", SettingsSummaries.feedback(defaults.copy(hapticsEnabled = false)))
        assertEquals("Telex · tiếng Việt bật", SettingsSummaries.inputMethod(defaults))
        assertEquals("VNI · tiếng Việt tắt", SettingsSummaries.inputMethod(defaults.copy(inputMethod = InputMethod.VNI, vietnameseEnabled = false)))
    }

    @Test
    fun suggestions() {
        assertEquals("Gợi ý, tự sửa, học từ", SettingsSummaries.suggestions(defaults))
        assertEquals("Học từ", SettingsSummaries.suggestions(defaults.copy(suggestionsEnabled = false, autocorrectEnabled = false)))
        assertEquals(
            "Tắt",
            SettingsSummaries.suggestions(defaults.copy(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false)),
        )
    }

    @Test
    fun shortcutsAndClipboard() {
        assertEquals("12 mục", SettingsSummaries.shortcuts(enabled = true, count = 12))
        assertEquals("Tắt", SettingsSummaries.shortcuts(enabled = false, count = 12))
        assertEquals("50 mục, tự xoá sau 1 giờ", SettingsSummaries.clipboard(defaults))
        assertEquals("50 mục, không tự xoá", SettingsSummaries.clipboard(defaults.copy(clipboardExpiryMinutes = 0)))
        assertEquals("Tắt", SettingsSummaries.clipboard(defaults.copy(clipboardEnabled = false)))
    }
}
