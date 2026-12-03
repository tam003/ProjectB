package vn.projectb.app

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.ime.ProjectBImeService

class MainActivity : ComponentActivity() {
    private var setupStep by mutableStateOf(SetupStep.ENABLE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SettingsRepository.get(this)
        // Activity của app chỉ chạy sau khi máy đã mở khoá, nên mở CSDL học từ ở đây là an toàn.
        val userData = UserData.get(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    var showShortcuts by rememberSaveable { mutableStateOf(false) }
                    if (showShortcuts) {
                        ShortcutScreen(repository = userData.shortcuts, onBack = { showShortcuts = false })
                    } else {
                        SetupScreen(
                            step = setupStep,
                            repository = repository,
                            userData = userData,
                            onOpenImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                            onShowImePicker = { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                            onOpenShortcuts = { showShortcuts = true },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSetupStep()
    }

    // Hộp chọn bàn phím là dialog nên không gọi onResume khi đóng; chỉ lấy lại focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSetupStep()
    }

    private fun refreshSetupStep() {
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        val ours = ComponentName(this, ProjectBImeService::class.java).flattenToString()
        val enabled = imm.enabledInputMethodList.map { it.component.flattenToString() }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let { ComponentName.unflattenFromString(it)?.flattenToString() }
        setupStep = SetupStatus.step(enabled, current, ours)
    }
}
