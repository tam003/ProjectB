package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.projectb.data.ShortcutRepository

private const val TAG = "ShortcutScreen"

@Composable
fun ShortcutScreen(repository: ShortcutRepository, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val shortcuts by repository.shortcuts.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var abbreviation by rememberSaveable { mutableStateOf("") }
    var expansion by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun save() {
        error = ShortcutInput.validate(abbreviation, expansion)
        if (error != null) return
        val newAbbreviation = abbreviation
        val newExpansion = expansion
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Quay lại") }
            Text("Gõ tắt", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Gõ chữ tắt rồi dấu cách hoặc dấu câu để bung ra. Xoá lùi ngay sau đó để lấy lại chữ tắt.")
        OutlinedTextField(
            value = abbreviation,
            onValueChange = { abbreviation = it },
            label = { Text("Chữ tắt (vd. hn)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = expansion,
            onValueChange = { expansion = it },
            label = { Text("Thay bằng (vd. Hà Nội)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = ::save) { Text("Thêm hoặc sửa") }
        LazyColumn(Modifier.weight(1f)) {
            items(shortcuts.entries.sortedBy { it.key }, key = { it.key }) { (short, full) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(short, Modifier.width(96.dp), fontWeight = FontWeight.Bold)
                    Text(full, Modifier.weight(1f))
                    TextButton(onClick = { delete(short) }) { Text("Xoá") }
                }
            }
        }
    }
}
