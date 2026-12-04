package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.vietnamese.InputMethod

private const val TAG = "SetupScreen"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    step: SetupStep,
    repository: SettingsRepository,
    userData: UserData,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenShortcuts: () -> Unit,
) {
    // null cho tới khi đọc xong, để các công tắc không hiện "bật" một khung hình theo giá trị mặc định.
    val loaded by repository.settings.collectAsState(initial = null)
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var testText by rememberSaveable { mutableStateOf("") }
    var passwordText by rememberSaveable { mutableStateOf("") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    fun update(onFailure: () -> Unit = {}, transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được cài đặt", e)
                onFailure()
            }
        }
    }

    val settings = loaded
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("ProjectB Keyboard", style = MaterialTheme.typography.headlineSmall)

            SetupCard(
                title = "Bước 1: Bật bàn phím",
                body = "Bật ProjectB Keyboard trong danh sách bàn phím của hệ thống.",
                done = step != SetupStep.ENABLE,
                enabled = true,
                action = "Mở cài đặt bàn phím",
                onAction = onOpenImeSettings,
            )
            SetupCard(
                title = "Bước 2: Chọn làm bàn phím đang dùng",
                body = "Chọn ProjectB Keyboard trong hộp chọn bàn phím.",
                done = step == SetupStep.DONE,
                enabled = step != SetupStep.ENABLE,
                action = "Chọn bàn phím",
                onAction = onShowImePicker,
            )

            if (settings != null) {
                Text("Kiểu gõ", style = MaterialTheme.typography.titleMedium)
                InputMethod.entries.forEach { method ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = settings.inputMethod == method, onClick = { update { it.copy(inputMethod = method) } }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.inputMethod == method, onClick = null)
                        Text(methodLabel(method), Modifier.padding(start = 8.dp))
                    }
                }

                SwitchRow("Gõ tiếng Việt", settings.vietnameseEnabled) { v -> update { it.copy(vietnameseEnabled = v) } }
                SwitchRow("Đặt dấu kiểu mới (oà, uý)", settings.newToneStyle) { v -> update { it.copy(newToneStyle = v) } }
                SwitchRow("Tự khôi phục từ không phải tiếng Việt", settings.restoreInvalid) { v -> update { it.copy(restoreInvalid = v) } }
                if (settings.inputMethod == InputMethod.TELEX) {
                    SwitchRow("Telex: w thành ư", settings.telexWAsU) { v -> update { it.copy(telexWAsU = v) } }
                    SwitchRow("Telex: [ ] thành ơ ư", settings.telexBrackets) { v -> update { it.copy(telexBrackets = v) } }
                }

                Text("Gợi ý và tự sửa", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Hiện gợi ý từ", settings.suggestionsEnabled) { v -> update { it.copy(suggestionsEnabled = v) } }
                SwitchRow("Tự sửa lỗi gõ khi bấm dấu cách", settings.autocorrectEnabled) { v -> update { it.copy(autocorrectEnabled = v) } }
                SwitchRow("Học từ bạn hay gõ", settings.learningEnabled) { v -> update { it.copy(learningEnabled = v) } }
                SwitchRow("Gõ tắt (ko → không), chỉ khi gõ tiếng Việt", settings.shortcutsEnabled) { v -> update { it.copy(shortcutsEnabled = v) } }
                OutlinedButton(onClick = onOpenShortcuts, modifier = Modifier.fillMaxWidth()) { Text("Sửa danh sách gõ tắt") }
                OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) { Text("Xoá dữ liệu đã học") }

                // Thanh trượt đổi giá trị liên tục khi kéo: chỉ lưu khi thả tay, khỏi ghi DataStore hàng chục lần.
                var longPressDraft by remember(settings.longPressMs) { mutableFloatStateOf(settings.longPressMs.toFloat()) }
                Text("Phím và cử chỉ", style = MaterialTheme.typography.titleMedium)
                Text("Thời gian nhấn giữ: ${longPressLabel(snapLongPress(longPressDraft))}")
                Slider(
                    value = longPressDraft,
                    onValueChange = { longPressDraft = it },
                    onValueChangeFinished = {
                        update(onFailure = { longPressDraft = settings.longPressMs.toFloat() }) {
                            it.copy(longPressMs = snapLongPress(longPressDraft))
                        }
                    },
                    valueRange = KeyboardSettings.MIN_LONG_PRESS_MS.toFloat()..KeyboardSettings.MAX_LONG_PRESS_MS.toFloat(),
                    // 200..800 bước 50 là 12 khoảng, tức 11 nấc ở giữa.
                    steps = (KeyboardSettings.MAX_LONG_PRESS_MS - KeyboardSettings.MIN_LONG_PRESS_MS) / LONG_PRESS_STEP_MS - 1,
                )
                SwitchRow("Hiện số và ký hiệu ở góc phím", settings.showKeyHints) { v -> update { it.copy(showKeyHints = v) } }
                Text(
                    "Vuốt trên phím cách để dời con trỏ, vuốt sang trái từ phím xoá để xoá từng từ, giữ phím cách để đổi bàn phím.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Text("Bộ nhớ tạm", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Lưu chữ đã chép", settings.clipboardEnabled) { v -> update { it.copy(clipboardEnabled = v) } }
                if (settings.clipboardEnabled) {
                    Text("Giữ tối đa")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardSettings.CLIPBOARD_SIZES.forEach { size ->
                            FilterChip(
                                selected = settings.clipboardMaxItems == size,
                                onClick = { update { it.copy(clipboardMaxItems = size) } },
                                label = { Text("$size mục") },
                            )
                        }
                    }
                    Text("Tự xoá mục chưa ghim sau")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.forEach { minutes ->
                            FilterChip(
                                selected = settings.clipboardExpiryMinutes == minutes,
                                onClick = { update { it.copy(clipboardExpiryMinutes = minutes) } },
                                label = { Text(expiryLabel(minutes)) },
                            )
                        }
                    }
                    Text(
                        "Không lưu chữ chép từ ô mật khẩu, ô ẩn danh và chữ app đánh dấu nhạy cảm (mã OTP, mật khẩu).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                userData.clipboard.clearUnpinned()
                                snackbarHost.showSnackbar("Đã xoá bộ nhớ tạm (giữ mục đã ghim)")
                            } catch (e: SQLiteException) {
                                Log.w(TAG, "Không xoá được bộ nhớ tạm", e)
                                snackbarHost.showSnackbar("Không xoá được, thử lại sau")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Xoá bộ nhớ tạm") }
            }

            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                label = { Text("Gõ thử ở đây") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = passwordText,
                onValueChange = { passwordText = it },
                label = { Text("Gõ thử ô mật khẩu (không gợi ý, không học)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }
        SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Xoá dữ liệu đã học?") },
            text = { Text("Bàn phím sẽ quên mọi từ và cặp từ đã học, cả những từ bạn đã giữ lại khi hoàn tác tự sửa. Danh sách gõ tắt không bị xoá. Không khôi phục lại được.") },
            confirmButton = {
                TextButton(onClick = {
                    userData.userStore.clearLearned()
                    confirmClear = false
                    scope.launch { snackbarHost.showSnackbar("Đã xoá") }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Huỷ") } },
        )
    }
}

@Composable
private fun SetupCard(title: String, body: String, done: Boolean, enabled: Boolean, action: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (done) "✓ $title" else title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (!done) Button(onClick = onAction, enabled = enabled) { Text(action) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // toggleable ở cả hàng: TalkBack đọc nhãn cùng công tắc và chạm vào nhãn cũng bật/tắt được.
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun methodLabel(method: InputMethod): String = when (method) {
    InputMethod.TELEX -> "Telex (aa → â, s → sắc)"
    InputMethod.VNI -> "VNI (a6 → â, a1 → á)"
    InputMethod.VIQR -> "VIQR (a^ → â, a' → á)"
}
