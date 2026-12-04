package vn.projectb.app

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.PackStorageUsage
import vn.projectb.data.StorageSummary
import vn.projectb.data.UserData

private const val TAG = "StorageScreen"

/** Màn hình quản lý dung lượng sticker/GIF, chủ đề tự tạo, bộ nhớ đệm và tuỳ chọn chỉ tải qua Wi-Fi. */
@Composable
fun StorageScreen(
    settings: KeyboardSettings,
    editor: SettingsEditor,
    userData: UserData,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var summary by remember { mutableStateOf<StorageSummary?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userData, refreshTick) {
        loadError = null
        try {
            summary = userData.storage.computeSummary()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tính được dung lượng bộ nhớ", e)
            val msg = "Không tính được dung lượng bộ nhớ"
            loadError = msg
            statusMessage = msg
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    fun runCleanup(action: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            // Mở khoá nút ngay sau khi dọn tệp xong thay vì giữ khoá suốt thời gian hiển thị snackbar.
            val msg = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Dọn dung lượng thất bại", e)
                "Không thể dọn dữ liệu: lỗi bộ nhớ"
            } finally {
                busy = false
            }
            statusMessage = msg
            refreshTick++
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    // Đọc summary ngoài lambda của Scaffold/SubScreen để trạng thái luôn kích hoạt recomposition ngay khi IO hoàn tất.
    val current = summary
    val currentLoadError = loadError
    SubScreen("Dung lượng", onBack, snackbarHost = snackbar) {
        if (current == null) {
            Text(
                currentLoadError ?: "Đang tính dung lượng…",
                Modifier.padding(16.dp),
                color = if (currentLoadError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            StorageSummaryCard(current)
        }

        SectionHeader("Dọn dẹp")
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    runCleanup {
                        userData.storage.clearCaches()
                        "Đã xoá bộ nhớ đệm"
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Xoá bộ nhớ đệm") }

            OutlinedButton(
                onClick = {
                    runCleanup {
                        val removed = userData.storage.removeAllDownloadedServerFiles()
                        if (removed > 0) {
                            "Đã xoá $removed tệp tải từ server (giữ đánh dấu)"
                        } else {
                            "Không có tệp tải từ server nào cần xoá"
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Xoá tệp tải từ server (giữ đánh dấu)") }
        }

        statusMessage?.let { Note(it) }

        SectionHeader("Tải về")
        SettingSwitch(
            label = "Chỉ tải khi có Wi-Fi",
            checked = settings.wifiOnlyDownload,
            note = "Áp dụng khi tải chủ đề và bộ sticker/GIF từ cửa hàng.",
        ) { checked ->
            editor.update { it.copy(wifiOnlyDownload = checked) }
        }

        if (current != null) {
            SectionHeader("Theo từng bộ")
            if (current.packs.isEmpty()) {
                Note("Chưa có bộ sticker hoặc GIF nào.")
            } else {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    current.packs.forEach { pack ->
                        PackStorageRow(
                            pack = pack,
                            enabled = !busy,
                            onRemoveFiles = {
                                runCleanup {
                                    val removed = userData.storage.removeDownloadedServerFilesInPack(pack.packId)
                                    if (removed > 0) {
                                        "Đã xoá $removed tệp của bộ «${pack.packName}» (giữ đánh dấu)"
                                    } else {
                                        "Bộ «${pack.packName}» không còn tệp offline nào"
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StorageSummaryCard(summary: StorageSummary) {
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tổng dung lượng đang dùng", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(SettingsSummaries.formatBytes(summary.totalBytes), style = MaterialTheme.typography.headlineMedium)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            StorageLine("Sticker & GIF đã tải", summary.mediaBytes)
            StorageLine("Chủ đề tự tạo", summary.themesBytes)
            StorageLine("Bộ nhớ đệm (xem trước & gửi)", summary.cacheBytes)
        }
    }
}

@Composable
private fun StorageLine(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(SettingsSummaries.formatBytes(bytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PackStorageRow(
    pack: PackStorageUsage,
    enabled: Boolean,
    onRemoveFiles: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(pack.packName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${pack.downloadedItems} / ${pack.totalItems} mục đã tải · ${SettingsSummaries.formatBytes(pack.bytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (pack.downloadedServerItems > 0) {
                TextButton(onClick = onRemoveFiles, enabled = enabled) {
                    Text("Xoá file")
                }
            }
        }
    }
}
