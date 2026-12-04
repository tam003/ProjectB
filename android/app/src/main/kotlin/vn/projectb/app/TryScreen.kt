package vn.projectb.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Năm loại ô để thử: chữ, mật khẩu, số, số điện thoại, và ô nhận ảnh từ bảng sticker. */
@Composable
fun TryScreen(onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    SubScreen("Gõ thử", onBack) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Gõ thử ở đây") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Ô mật khẩu (không gợi ý, không học)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text("Ô số") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Ô số điện thoại") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            ImageReceiverField()
        }
    }
}

// contentReceiver trong foundation 1.7 chỉ chạy với BasicTextField(TextFieldState), không chạy với OutlinedTextField(value, ...).
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageReceiverField() {
    val context = LocalContext.current
    val state = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    var received by remember { mutableStateOf<ImageBitmap?>(null) }
    var receivedMime by remember { mutableStateOf<String?>(null) }
    var decodeJob by remember { mutableStateOf<Job?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Nhận ảnh: bấm GIF trên bàn phím rồi chạm một ảnh", style = MaterialTheme.typography.labelLarge)
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .contentReceiver { content ->
                    if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
                    val desc = content.clipMetadata.clipDescription
                    content.consume { item ->
                        val uri = item.uri ?: return@consume false
                        receivedMime = if (desc.mimeTypeCount > 0) desc.getMimeType(0) else null
                        // Huỷ lần giải mã trước khi người dùng gửi ảnh mới liên tiếp, tránh ảnh cũ ghi đè ảnh mới.
                        decodeJob?.cancel()
                        decodeJob = scope.launch {
                            // Ảnh từ FileProvider của chính APK này nên đọc được không cần cấp quyền thêm.
                            received = withContext(Dispatchers.IO) {
                                try {
                                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // URI hỏng hoặc bị thu hồi quyền (IOException / SecurityException) không được làm sập màn hình thử.
                                    null
                                }
                            }
                        }
                        true
                    }
                },
            decorator = TextFieldDecorator { innerTextField ->
                // Đặt viền và padding trong decorator để chạm vào vùng đệm vẫn focus được ô nhập.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        .padding(16.dp),
                ) {
                    innerTextField()
                }
            },
        )
        receivedMime?.let { Text("Đã nhận: $it", style = MaterialTheme.typography.bodySmall) }
        received?.let { Image(it, contentDescription = "Ảnh vừa nhận", modifier = Modifier.size(120.dp)) }
    }
}
