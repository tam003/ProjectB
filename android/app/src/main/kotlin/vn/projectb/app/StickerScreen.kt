package vn.projectb.app

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaRepository
import vn.projectb.keyboard.media.MediaThumbnails

private const val TAG = "StickerScreen"
private const val MAX_PICK = 30
private val CELL = 96.dp

private sealed interface CellState {
    data object Loading : CellState
    data class Ready(val drawable: Drawable) : CellState
    data object Missing : CellState
}

@Composable
fun StickerScreen(media: MediaRepository, importer: MediaImporter, onBack: () -> Unit) {
    val items by media.items.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            try {
                result = SettingsSummaries.importResult(importer.import(uris))
            } catch (e: IOException) {
                Log.w(TAG, "Không nhập được sticker/GIF", e)
                result = "Không nhập được: bộ nhớ máy đầy hoặc lỗi ghi file"
            } finally {
                importing = false
            }
        }
    }

    SubScreen("Sticker và GIF", onBack, scrollable = false) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !importing,
            ) { Text("Nhập từ máy") }
            if (importing) CircularProgressIndicator(Modifier.size(24.dp))
        }
        result?.let { Text(it, Modifier.padding(horizontal = 16.dp)) }
        Note("Ảnh chỉ nằm trên máy này, gỡ app là mất. Ảnh động tối đa 8 MB. Nhấn giữ một ảnh để xoá. Trên bàn phím, bấm nút GIF để gửi.")
        if (items.isEmpty()) {
            Text("Chưa có mục nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(CELL),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(8.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    MediaCell(media.fileOf(item), item) { pendingDelete = item }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Xoá ảnh này khỏi kho?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { media.delete(item) }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Huỷ") } },
        )
    }
}

// ImageView thay vì Image của Compose: AnimatedImageDrawable chạy được ngay trong ImageView, không phải tự vẽ lại từng khung.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(file: File, item: MediaItem, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { CELL.roundToPx() }
    val state by produceState<CellState>(CellState.Loading, file, sizePx) {
        val decoded = withContext(Dispatchers.IO) { MediaThumbnails.decode(context.resources, file, sizePx) }
        value = if (decoded != null) CellState.Ready(decoded) else CellState.Missing
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .padding(4.dp)
            .combinedClickable(onClick = {}, onLongClick = onLongClick, onLongClickLabel = "Xoá")
            .semantics { contentDescription = if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker" },
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            CellState.Loading -> Unit
            CellState.Missing -> Text(
                "⚠",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is CellState.Ready -> AndroidView(
                factory = {
                    ImageView(it).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        // Không để ImageView nuốt chạm, nhường cử chỉ nhấn giữ cho Box bao ngoài mở hộp xoá.
                        isClickable = false
                        isLongClickable = false
                        isFocusable = false
                    }
                },
                update = { view ->
                    val previous = view.drawable
                    if (previous !== current.drawable) {
                        (previous as? Animatable)?.stop()
                        view.setImageDrawable(current.drawable)
                    }
                    val anim = current.drawable as? Animatable
                    if (anim != null && !anim.isRunning) anim.start()
                },
                onRelease = { view ->
                    (view.drawable as? Animatable)?.stop()
                    view.setImageDrawable(null)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
