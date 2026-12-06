package vn.projectb.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyboardSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipboardScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Bộ nhớ tạm", onBack) {
        Spacer(Modifier.height(8.dp))
        SettingsGroup {
            SettingSwitch("Lưu chữ đã chép", settings.clipboardEnabled) { v -> editor.update { it.copy(clipboardEnabled = v) } }
        }
        if (settings.clipboardEnabled) {
            SectionHeader("Giữ tối đa")
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyboardSettings.CLIPBOARD_SIZES.forEach { size ->
                    CleanChip(
                        label = "$size mục",
                        selected = settings.clipboardMaxItems == size,
                        onClick = { editor.update { it.copy(clipboardMaxItems = size) } },
                    )
                }
            }
            SectionHeader("Tự xoá mục chưa ghim sau")
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.forEach { minutes ->
                    CleanChip(
                        label = expiryLabel(minutes),
                        selected = settings.clipboardExpiryMinutes == minutes,
                        onClick = { editor.update { it.copy(clipboardExpiryMinutes = minutes) } },
                    )
                }
            }
        }
        Note("Không lưu chữ chép từ ô mật khẩu, ô ẩn danh và chữ app đánh dấu nhạy cảm (mã OTP, mật khẩu). Xoá bộ nhớ tạm ở mục Dữ liệu và quyền riêng tư.")
    }
}
