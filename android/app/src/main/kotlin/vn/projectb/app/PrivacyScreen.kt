package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import vn.projectb.data.UserData

private const val TAG = "PrivacyScreen"

@Composable
fun PrivacyScreen(userData: UserData, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    SubScreen("Dữ liệu và quyền riêng tư", onBack, snackbarHost = snackbar) {
        Note(
            "Mọi dữ liệu chỉ nằm trên máy này; bàn phím không gửi gì lên mạng. Bàn phím lưu: từ và cặp từ bạn hay gõ " +
                "(khi bật Học từ), danh sách gõ tắt, emoji dùng gần đây và bộ nhớ tạm (khi bật).",
        )
        SettingsRow(icon = null, title = "Xoá dữ liệu đã học", summary = "Quên mọi từ và cặp từ đã học") { confirmClear = true }
        SettingsRow(icon = null, title = "Xoá bộ nhớ tạm", summary = "Giữ lại các mục đã ghim") {
            scope.launch {
                try {
                    userData.clipboard.clearUnpinned()
                    snackbar.showSnackbar("Đã xoá bộ nhớ tạm (giữ mục đã ghim)")
                } catch (e: SQLiteException) {
                    Log.w(TAG, "Không xoá được bộ nhớ tạm", e)
                    snackbar.showSnackbar("Không xoá được, thử lại sau")
                }
            }
        }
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
                    scope.launch { snackbar.showSnackbar("Đã xoá") }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Huỷ") } },
        )
    }
}
