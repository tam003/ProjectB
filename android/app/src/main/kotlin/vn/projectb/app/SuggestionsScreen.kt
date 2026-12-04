package vn.projectb.app

import androidx.compose.runtime.Composable
import vn.projectb.data.KeyboardSettings

@Composable
fun SuggestionsScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Gợi ý và tự sửa", onBack) {
        SettingSwitch("Hiện gợi ý từ", settings.suggestionsEnabled) { v -> editor.update { it.copy(suggestionsEnabled = v) } }
        SettingSwitch("Tự sửa lỗi gõ khi bấm dấu cách", settings.autocorrectEnabled) { v -> editor.update { it.copy(autocorrectEnabled = v) } }
        SettingSwitch("Học từ bạn hay gõ", settings.learningEnabled) { v -> editor.update { it.copy(learningEnabled = v) } }
        Note("Xoá những gì bàn phím đã học ở mục Dữ liệu và quyền riêng tư.")
    }
}
