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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.ime.ProjectBImeService
import vn.projectb.keyboard.media.MediaLinks

class MainActivity : ComponentActivity() {
    private var setupStep by mutableStateOf(SetupStep.ENABLE)
    private var startRoute by mutableStateOf<String?>(null)
    private var routeRequestId by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SettingsRepository.get(this)
        // Activity của app chỉ chạy sau khi máy đã mở khoá, nên mở CSDL học từ ở đây là an toàn.
        val userData = UserData.get(this)
        // Chỉ đọc route khởi đầu khi tạo Activity mới; lúc xoay màn hình giữ nguyên vị trí NavHost đang lưu.
        if (savedInstanceState == null) {
            startRoute = MediaLinks.allowedRoute(intent?.getStringExtra(MediaLinks.EXTRA_ROUTE))
        }
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    ProjectBApp(
                        setupStep = setupStep,
                        repository = repository,
                        userData = userData,
                        actions = AppActions(
                            openImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                            showImePicker = { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                        ),
                        startRoute = startRoute,
                        routeRequestId = routeRequestId,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Khi MainActivity đang mở sẵn (SINGLE_TOP), tăng routeRequestId để LaunchedEffect mở lại đúng route mới.
        MediaLinks.allowedRoute(intent.getStringExtra(MediaLinks.EXTRA_ROUTE))?.let { route ->
            startRoute = route
            routeRequestId++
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
