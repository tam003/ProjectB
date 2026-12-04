package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaImporter
import vn.projectb.data.OneHanded
import vn.projectb.data.SoundPack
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
        assertEquals("Rung: bật · Âm: tắt", SettingsSummaries.feedback(defaults))
        assertEquals("Rung: tắt · Âm: tắt", SettingsSummaries.feedback(defaults.copy(hapticsEnabled = false)))
        assertEquals(
            "Rung: bật · Âm: theo chủ đề",
            SettingsSummaries.feedback(defaults.copy(soundEnabled = true, soundPack = KeyboardSettings.THEME_FOLLOW)),
        )
        assertEquals(
            "Rung: bật · Âm: Phím cơ",
            SettingsSummaries.feedback(defaults.copy(soundEnabled = true, soundPack = SoundPack.MECHANICAL.id)),
        )
        assertEquals(
            "Rung: tắt · Âm: Giọt nước",
            SettingsSummaries.feedback(
                defaults.copy(hapticsEnabled = false, soundEnabled = true, soundPack = SoundPack.WATER_DROP.id),
            ),
        )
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

    @Test
    fun mediaCount() {
        assertEquals("Chưa có mục nào", SettingsSummaries.media(0))
        assertEquals("12 mục", SettingsSummaries.media(12))
    }

    @Test
    fun formatBytesUsesVietnameseDecimalFormat() {
        assertEquals("0 B", SettingsSummaries.formatBytes(0L))
        assertEquals("0 B", SettingsSummaries.formatBytes(-50L))
        assertEquals("512 B", SettingsSummaries.formatBytes(512L))
        assertEquals("1 KB", SettingsSummaries.formatBytes(1024L))
        assertEquals("1,5 KB", SettingsSummaries.formatBytes(1536L))
        assertEquals("12 KB", SettingsSummaries.formatBytes(12L * 1024L))
        assertEquals("2,4 MB", SettingsSummaries.formatBytes((2.4 * 1024 * 1024).toLong()))
        assertEquals("1,5 GB", SettingsSummaries.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun importResultLine() {
        assertEquals("Đã thêm 3", SettingsSummaries.importResult(MediaImporter.Result(added = 3)))
        assertEquals(
            "Đã thêm 5, bỏ qua 2 (quá lớn)",
            SettingsSummaries.importResult(MediaImporter.Result(added = 5, tooLarge = 2)),
        )
        assertEquals(
            "Đã thêm 0, 1 ảnh đã có trong kho, bỏ qua 2 (quá lớn, không đọc được)",
            SettingsSummaries.importResult(MediaImporter.Result(duplicates = 1, tooLarge = 1, unreadable = 1)),
        )
    }
}
