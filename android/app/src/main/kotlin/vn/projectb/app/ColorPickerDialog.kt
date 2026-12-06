package vn.projectb.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import vn.projectb.data.ThemeColor

private val SWATCHES = listOf(
    0xFFFFFFFF.toInt(), 0xFFE8EAED.toInt(), 0xFFC7CBD1.toInt(), 0xFF5F6368.toInt(), 0xFF202124.toInt(), 0xFF000000.toInt(),
    0xFFFCE4EC.toInt(), 0xFFF48FB1.toInt(), 0xFFEC407A.toInt(), 0xFFE53935.toInt(), 0xFFEA580C.toInt(), 0xFFF59E0B.toInt(),
    0xFFFFF7ED.toInt(), 0xFFF3EBD8.toInt(), 0xFF84CC16.toInt(), 0xFF2E7D32.toInt(), 0xFF14261C.toInt(), 0xFF0D9488.toInt(),
    0xFFE0F2FE.toInt(), 0xFF38BDF8.toInt(), 0xFF1A73E8.toInt(), 0xFF0B3C5D.toInt(), 0xFF7C3AED.toInt(), 0xFF4C1D95.toInt(),
)

/** Hộp chọn màu gồm 24 ô gợi ý, thanh kéo HSV (+ Alpha tuỳ chọn), ô nhập mã HEX và cảnh báo tương phản WCAG. */
@Composable
fun ColorPickerDialog(
    title: String,
    initialHex: String,
    allowAlpha: Boolean = false,
    contrastAgainstHex: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val startArgb = remember(initialHex) { ThemeColor.parseOrDefault(initialHex, 0xFF202124.toInt()) }
    val initHsv = remember(startArgb) { ThemeColor.rgbToHsv(startArgb) }
    var hue by remember(startArgb) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(startArgb) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(startArgb) { mutableFloatStateOf(initHsv[2]) }
    var alpha by remember(startArgb, allowAlpha) { mutableIntStateOf(if (allowAlpha) ThemeColor.alpha(startArgb) else 255) }
    var hexInput by remember(startArgb, allowAlpha) {
        mutableStateOf(if (allowAlpha) ThemeColor.formatArgb(startArgb) else ThemeColor.formatRgb(startArgb))
    }
    var hexError by remember(startArgb, allowAlpha) { mutableStateOf(false) }

    val currentArgb = ThemeColor.hsvToArgb(hue, sat, value, if (allowAlpha) alpha else 255)
    val contrastBg = remember(contrastAgainstHex) { contrastAgainstHex?.let(ThemeColor::parse) }
    val lowContrast = contrastBg != null && run {
        // Pha màu bán trong suốt lên nền đối chiếu để tính tương phản đúng với màu hiển thị thực tế.
        val effectiveFg = if (allowAlpha) ThemeColor.blendOver(currentArgb, contrastBg) else currentArgb
        ThemeColor.contrastRatio(effectiveFg, contrastBg) < 3.0
    }

    fun applyArgb(argb: Int) {
        val hsv = ThemeColor.rgbToHsv(argb)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        alpha = if (allowAlpha) ThemeColor.alpha(argb) else 255
        hexInput = if (allowAlpha) ThemeColor.formatArgb(argb) else ThemeColor.formatRgb(argb)
        hexError = false
    }

    // Chỉ đồng bộ ngược sang chuỗi HEX khi kéo thanh HSV để tránh làm tròn RGB làm nhảy mất sắc độ khi S=0 hoặc V=0.
    fun syncHexFromHsv() {
        val next = ThemeColor.hsvToArgb(hue, sat, value, if (allowAlpha) alpha else 255)
        hexInput = if (allowAlpha) ThemeColor.formatArgb(next) else ThemeColor.formatRgb(next)
        hexError = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ProjectBCornerShape,
        containerColor = MaterialTheme.colorScheme.surface,
        // Tắt bề rộng mặc định của nền tảng để tránh vòng lặp đo kích thước giữa DialogLayout và OutlinedTextField trong Compose.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(ProjectBCornerShape)
                            .background(Color(startArgb))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ProjectBCornerShape),
                    )
                    Icon(
                        painter = AppIcons.arrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(ProjectBCornerShape)
                            .background(Color(currentArgb))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ProjectBCornerShape),
                    )
                }

                // 24 ô màu gợi ý (4 hàng × 6 cột).
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SWATCHES.chunked(6).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            row.forEach { swatch ->
                                val target = if (allowAlpha) ThemeColor.withAlpha(swatch, alpha) else swatch
                                val selected = (currentArgb and 0x00FFFFFF) == (swatch and 0x00FFFFFF)
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(ProjectBCornerShape)
                                        .background(Color(swatch))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = ProjectBCornerShape,
                                        )
                                        .semantics { contentDescription = "Màu gợi ý ${ThemeColor.formatRgb(swatch)}" }
                                        .clickable(role = Role.Button) { applyArgb(target) },
                                )
                            }
                        }
                    }
                }

                HsvSlider("Sắc độ (H)", "${hue.roundToInt()}°", hue, 0f..360f) {
                    hue = it
                    syncHexFromHsv()
                }
                HsvSlider("Độ bão hoà (S)", "${(sat * 100).roundToInt()}%", sat, 0f..1f) {
                    sat = it
                    syncHexFromHsv()
                }
                HsvSlider("Độ sáng (V)", "${(value * 100).roundToInt()}%", value, 0f..1f) {
                    value = it
                    syncHexFromHsv()
                }
                if (allowAlpha) {
                    HsvSlider("Độ mờ đục", "${(alpha * 100 / 255f).roundToInt()}%", alpha.toFloat(), 0f..255f) {
                        alpha = it.roundToInt()
                        syncHexFromHsv()
                    }
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        // Khi không cho phép alpha, từ chối mã 8 ký tự (#AARRGGBB) để không âm thầm bỏ qua kênh alpha.
                        val parsed = ThemeColor.parse(raw)?.takeIf { allowAlpha || raw.trim().length == 7 }
                        if (parsed != null) {
                            val hsv = ThemeColor.rgbToHsv(parsed)
                            hue = hsv[0]
                            sat = hsv[1]
                            value = hsv[2]
                            if (allowAlpha) alpha = ThemeColor.alpha(parsed)
                            hexError = false
                        } else {
                            hexError = true
                        }
                    },
                    label = { Text(if (allowAlpha) "Mã màu (#AARRGGBB)" else "Mã màu (#RRGGBB)") },
                    supportingText = { if (hexError) Text("Mã màu không hợp lệ") },
                    singleLine = true,
                    isError = hexError,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (lowContrast) {
                    Text(
                        "Độ tương phản chữ và phím hơi thấp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(
                enabled = !hexError,
                onClick = { onConfirm(ThemeColor.formatArgb(currentArgb)) },
            ) { Text("Chọn") }
        },
    )
}

@Composable
private fun HsvSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(valueText, style = monoValueStyle(12f), color = MaterialTheme.colorScheme.primary)
        }
        ProjectBSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            haloColor = MaterialTheme.colorScheme.surface,
        )
    }
}
