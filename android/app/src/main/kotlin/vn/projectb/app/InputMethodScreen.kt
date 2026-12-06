package vn.projectb.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyboardSettings
import vn.projectb.vietnamese.InputMethod

@Composable
fun InputMethodScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Kiểu gõ", onBack) {
        SectionHeader("Kiểu gõ")
        SettingsGroup {
            InputMethod.entries.forEach { method ->
                val selected = settings.inputMethod == method
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { editor.update { it.copy(inputMethod = method) } },
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProjectBRadioDot(selected = selected)
                    Spacer(Modifier.width(14.dp))
                    Text(methodLabel(method), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        SectionHeader("Tuỳ chọn")
        SettingsGroup {
            SettingSwitch("Gõ tiếng Việt", settings.vietnameseEnabled) { v -> editor.update { it.copy(vietnameseEnabled = v) } }
            SettingSwitch("Đặt dấu kiểu mới (oà, uý)", settings.newToneStyle) { v -> editor.update { it.copy(newToneStyle = v) } }
            SettingSwitch("Tự khôi phục từ không phải tiếng Việt", settings.restoreInvalid) { v -> editor.update { it.copy(restoreInvalid = v) } }
            if (settings.inputMethod == InputMethod.TELEX) {
                SettingSwitch("Telex: w thành ư", settings.telexWAsU) { v -> editor.update { it.copy(telexWAsU = v) } }
                SettingSwitch("Telex: [ ] thành ơ ư", settings.telexBrackets) { v -> editor.update { it.copy(telexBrackets = v) } }
            }
        }
    }
}

private fun methodLabel(method: InputMethod): String = when (method) {
    InputMethod.TELEX -> "Telex (aa → â, s → sắc)"
    InputMethod.VNI -> "VNI (a6 → â, a1 → á)"
    InputMethod.VIQR -> "VIQR (a^ → â, a' → á)"
}
