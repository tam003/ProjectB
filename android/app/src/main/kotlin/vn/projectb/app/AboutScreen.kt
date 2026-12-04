package vn.projectb.app

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "AboutScreen"

/** Tệp ghi nguồn đi kèm dữ liệu. Assets của module bàn phím được gộp vào APK nên app đọc được. */
private val NOTICES = listOf(
    "Từ điển gợi ý" to "dict/NOTICE.txt",
    "Dữ liệu emoji" to "emoji/NOTICE.txt",
    "Giấy phép Unicode" to "emoji/LICENSE-UNICODE.txt",
    "Biểu tượng Material Symbols (Apache 2.0)" to "licenses/material-symbols-LICENSE.txt",
    "Font chữ mở (SIL OFL 1.1)" to "fonts/NOTICE.txt",
    "Giấy phép SIL Open Font License 1.1" to "fonts/OFL.txt",
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    val notices by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            NOTICES.mapNotNull { (title, path) -> readAsset(context, path)?.let { title to it } }
        }
    }
    SubScreen("Giới thiệu và giấy phép", onBack) {
        Text("ProjectB Keyboard", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Text("Phiên bản $version", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp))
        SectionHeader("Nguồn dữ liệu và giấy phép")
        notices.forEach { (title, text) ->
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}

@Suppress("DEPRECATION") // Bản nhận PackageInfoFlags chỉ có từ API 33, minSdk là 26.
private fun appVersion(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

// Thiếu tệp nào (vd. không tải biểu tượng nên không có giấy phép của chúng) thì bỏ mục đó, không làm hỏng màn hình.
private fun readAsset(context: Context, path: String): String? = try {
    context.assets.open(path).bufferedReader().use { it.readText() }
} catch (e: IOException) {
    Log.w(TAG, "Không có $path", e)
    null
}
