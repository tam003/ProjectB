package vn.projectb.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyboardSettings
import vn.projectb.vietnamese.InputMethod

@Composable
fun KeysScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Phím", onBack) {
        Spacer(Modifier.height(8.dp))
        SettingsGroup {
            // VNI dùng số để bỏ dấu: công tắc hiện bật và khoá thay vì ẩn đi, để người dùng biết vì sao hàng số không tắt được.
            val vni = settings.inputMethod == InputMethod.VNI
            SettingSwitch(
                label = "Hàng số trên bàn phím chữ",
                checked = settings.numberRowShown,
                enabled = !vni,
                note = if (vni) "Kiểu gõ VNI dùng số để bỏ dấu nên luôn có hàng số" else null,
            ) { v -> editor.update { it.copy(numberRow = v) } }
            SettingSwitch("Hiện số và ký hiệu ở góc phím", settings.showKeyHints) { v -> editor.update { it.copy(showKeyHints = v) } }

            var longPressDraft by remember(settings.longPressMs) { mutableFloatStateOf(settings.longPressMs.toFloat()) }
            SliderRow(
                label = "Thời gian nhấn giữ",
                valueText = longPressLabel(snapLongPress(longPressDraft)),
                value = longPressDraft,
                range = KeyboardSettings.MIN_LONG_PRESS_MS.toFloat()..KeyboardSettings.MAX_LONG_PRESS_MS.toFloat(),
                // 200..800 bước 50 là 12 khoảng, tức 11 nấc ở giữa.
                steps = (KeyboardSettings.MAX_LONG_PRESS_MS - KeyboardSettings.MIN_LONG_PRESS_MS) / LONG_PRESS_STEP_MS - 1,
                onChange = { longPressDraft = it },
                onDone = {
                    editor.update(onFailure = { longPressDraft = settings.longPressMs.toFloat() }) {
                        it.copy(longPressMs = snapLongPress(longPressDraft))
                    }
                },
            )
        }
        Note("Vuốt trên phím cách để dời con trỏ, vuốt sang trái từ phím xoá để xoá từng từ, giữ phím cách để đổi bàn phím.")
    }
}
