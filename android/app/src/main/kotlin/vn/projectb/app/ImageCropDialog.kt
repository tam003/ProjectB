package vn.projectb.app

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.CropMath
import vn.projectb.data.CropState
import vn.projectb.data.ThemeImageCodec

/** Hộp cắt ảnh nền theo tỉ lệ bàn phím: kéo 1 ngón để dịch, chụm 2 ngón để phóng/thu. */
@Composable
fun ImageCropDialog(
    bitmap: Bitmap,
    aspectRatio: Float = 1.65f,
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var cropState by remember { mutableStateOf(CropState()) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        // Khoá đóng hộp thoại khi đang cắt và nén WebP ngoài luồng chính để tránh trả kết quả dở dang.
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Cắt ảnh nền") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "Kéo để di chuyển, chụm hai ngón để phóng to hoặc thu nhỏ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .clipToBounds()
                        .background(Color.Black)
                        .border(2.dp, MaterialTheme.colorScheme.primary)
                        .onSizeChanged { viewport = it }
                        .pointerInput(bitmap, viewport) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = CropState(
                                    scale = cropState.scale * zoom,
                                    offsetX = cropState.offsetX + pan.x,
                                    offsetY = cropState.offsetY + pan.y,
                                )
                                // Kẹp ngay ở mỗi thao tác để ảnh luôn phủ kín khung nhìn, không bao giờ lộ viền đen.
                                cropState = CropMath.clamp(
                                    next,
                                    bitmap.width.toFloat(),
                                    bitmap.height.toFloat(),
                                    viewport.width.toFloat(),
                                    viewport.height.toFloat(),
                                )
                            }
                        },
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Ảnh nền bàn phím",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = cropState.scale,
                                scaleY = cropState.scale,
                                translationX = cropState.offsetX,
                                translationY = cropState.offsetY,
                            ),
                    )
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(
                enabled = !busy && viewport.width > 0 && viewport.height > 0,
                onClick = {
                    busy = true
                    val rect = CropMath.toNormalizedRect(
                        cropState,
                        bitmap.width.toFloat(),
                        bitmap.height.toFloat(),
                        viewport.width.toFloat(),
                        viewport.height.toFloat(),
                    )
                    scope.launch {
                        // Cắt bitmap và nén WebP tốn CPU nên chạy trên Dispatchers.Default để không làm khựng giao diện.
                        val bytes = try {
                            withContext(Dispatchers.Default) {
                                ThemeImageCodec.cropAndEncodeWebp(bitmap, rect)
                            }
                        } finally {
                            busy = false
                        }
                        if (bytes != null) onConfirm(bytes) else onDismiss()
                    }
                },
            ) { Text(if (busy) "Đang cắt…" else "Dùng ảnh này") }
        },
    )
}
