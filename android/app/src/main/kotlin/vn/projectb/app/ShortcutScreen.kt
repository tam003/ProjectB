package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.ShortcutRepository

private const val TAG = "ShortcutScreen"

@Composable
fun ShortcutScreen(settings: KeyboardSettings, editor: SettingsEditor, repository: ShortcutRepository, onBack: () -> Unit) {
    val shortcuts by repository.shortcuts.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var abbreviation by rememberSaveable { mutableStateOf("") }
    var expansion by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun save() {
        error = ShortcutInput.validate(abbreviation, expansion)
        if (error != null) return
        val newAbbreviation = ShortcutInput.normalizeAbbreviation(abbreviation)
        val newExpansion = ShortcutInput.normalizeExpansion(expansion)
        scope.launch {
            try {
                repository.put(newAbbreviation, newExpansion)
                abbreviation = ""
                expansion = ""
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không lưu được gõ tắt", e)
                error = "Không lưu được, thử lại sau"
            }
        }
    }

    fun delete(abbreviation: String) {
        scope.launch {
            try {
                repository.delete(abbreviation)
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không xoá được gõ tắt", e)
            }
        }
    }

    // Không cuộn cả màn hình: danh sách gõ tắt là LazyColumn tự cuộn, lồng vào verticalScroll sẽ lỗi.
    SubScreen("Gõ tắt", onBack, scrollable = false) {
        Spacer(Modifier.height(8.dp))
        SettingsGroup {
            SettingSwitch("Bật gõ tắt (ko → không)", settings.shortcutsEnabled, note = "Chỉ hoạt động khi đang gõ tiếng Việt.") { v ->
                editor.update { it.copy(shortcutsEnabled = v) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Gõ chữ tắt rồi dấu cách hoặc dấu câu để bung ra. Xoá lùi ngay sau đó để lấy lại chữ tắt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = abbreviation,
                onValueChange = {
                    abbreviation = it
                    error = null
                },
                label = { Text("Chữ tắt (vd. hn)") },
                singleLine = true,
                shape = ProjectBCornerShape,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = expansion,
                onValueChange = {
                    expansion = it
                    error = null
                },
                label = { Text("Thay bằng (vd. Hà Nội)") },
                singleLine = true,
                shape = ProjectBCornerShape,
                modifier = Modifier.fillMaxWidth(),
            )
            if (error == null && ShortcutInput.replacesExisting(abbreviation, shortcuts.keys)) {
                Text("Sẽ thay gõ tắt đã có", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = ::save, shape = ProjectBCornerShape) { Text("Thêm hoặc sửa") }
            val ext = LocalProjectBColors.current
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(shortcuts.entries.sortedBy { it.key }, key = { it.key }) { (short, full) ->
                    Surface(color = ext.groupSurface, shape = ProjectBCornerShape, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(short, Modifier.width(88.dp), style = monoValueStyle(13.5f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Text(full, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(
                                onClick = { delete(short) },
                                shape = ProjectBCornerShape,
                                modifier = Modifier.semantics { contentDescription = "Xoá gõ tắt $short" },
                            ) { Text("Xoá") }
                        }
                    }
                }
            }
        }
    }
}
