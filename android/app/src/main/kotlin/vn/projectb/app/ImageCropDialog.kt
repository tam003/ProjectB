package vn.projectb.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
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
        shape = ProjectBCornerShape,
        containerColor = MaterialTheme.colorScheme.surface,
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
                        .onSizeChanged { newSize ->
                            viewport = newSize
                            // Kẹp lại khi khung nhìn đổi kích thước (xoay màn hình/đổi bố cục) để không hở viền đen.
                            cropState = CropMath.clamp(
                                cropState,
                                bitmap.width.toFloat(),
                                bitmap.height.toFloat(),
                                newSize.width.toFloat(),
                                newSize.height.toFloat(),
                            )
                        }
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
                    // Vẽ trực tiếp trên Canvas theo đúng công thức của CropMath để bản xem trước khớp từng điểm ảnh với kết quả cắt.
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = "Ảnh nền bàn phím" },
                    ) {
                        if (bitmap.width > 0 && bitmap.height > 0 && size.width > 0f && size.height > 0f) {
                            val baseScale = max(size.width / bitmap.width, size.height / bitmap.height)
                            val drawnW = bitmap.width * baseScale * cropState.scale
                            val drawnH = bitmap.height * baseScale * cropState.scale
                            val left = ((size.width - drawnW) / 2f + cropState.offsetX).roundToInt()
                            val top = ((size.height - drawnH) / 2f + cropState.offsetY).roundToInt()
                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset(left, top),
                                dstSize = IntSize(
                                    drawnW.roundToInt().coerceAtLeast(1),
                                    drawnH.roundToInt().coerceAtLeast(1),
                                ),
                            )
                        }
                    }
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
