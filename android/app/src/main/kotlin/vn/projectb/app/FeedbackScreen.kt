package vn.projectb.app

import androidx.compose.runtime.Composable
import vn.projectb.data.KeyboardSettings

@Composable
fun FeedbackScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Âm thanh và rung", onBack) {
        SettingSwitch(
            label = "Rung khi gõ",
            checked = settings.hapticsEnabled,
            note = "Dùng kiểu rung của hệ thống. Nếu tắt rung khi chạm trong Cài đặt của máy thì bàn phím cũng không rung.",
        ) { v -> editor.update { it.copy(hapticsEnabled = v) } }
        Note("Âm thanh khi gõ sẽ có ở bản sau.")
    }
}
