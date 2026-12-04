package vn.projectb.app

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository

/** Mọi màn hình ghi cài đặt qua đây, để lỗi ghi file được xử lý một chỗ. */
class SettingsEditor(private val repository: SettingsRepository, private val scope: CoroutineScope) {
    /** [onFailure]: ghi không được thì màn hình trả thanh trượt về giá trị đã lưu. */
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

    private companion object {
        const val TAG = "SettingsEditor"
    }
}

@Composable
fun rememberSettingsEditor(repository: SettingsRepository): SettingsEditor {
    val scope = rememberCoroutineScope()
    return remember(repository, scope) { SettingsEditor(repository, scope) }
}
