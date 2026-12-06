package vn.projectb.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import vn.projectb.data.ThemeColor

private val QUICK_SWATCHES = listOf(
    0xFFFFFFFF.toInt(),
    0xFFE8EAED.toInt(),
    0xFF68707E.toInt(),
    0xFF111318.toInt(),
    0xFF0F62FE.toInt(),
    0xFF4D94FF.toInt(),
    0xFFE53935.toInt(),
    0xFF0D9488.toInt(),
)

private val SWATCHES = listOf(
    // Trung tính.
    0xFFFFFFFF.toInt(), 0xFFF1F2F5.toInt(), 0xFFC7CBD1.toInt(), 0xFF68707E.toInt(), 0xFF191C23.toInt(), 0xFF000000.toInt(),
    // Hồng & Đỏ.
    0xFFFCE4EC.toInt(), 0xFFF48FB1.toInt(), 0xFFEC407A.toInt(), 0xFFE53935.toInt(), 0xFFB91C1C.toInt(), 0xFF7F1D1D.toInt(),
    // Cam & Vàng.
    0xFFFFF7ED.toInt(), 0xFFFDE68A.toInt(), 0xFFF59E0B.toInt(), 0xFFEA580C.toInt(), 0xFF9A3412.toInt(), 0xFFF3EBD8.toInt(),
    // Xanh lá & Ngọc.
    0xFFECFDF5.toInt(), 0xFF84CC16.toInt(), 0xFF22C55E.toInt(), 0xFF15803D.toInt(), 0xFF0D9488.toInt(), 0xFF14261C.toInt(),
    // Xanh dương & Lam.
    0xFFE0F2FE.toInt(), 0xFF38BDF8.toInt(), 0xFF4D94FF.toInt(), 0xFF0F62FE.toInt(), 0xFF1D4ED8.toInt(), 0xFF0B3C5D.toInt(),
    // Tím & Chàm.
    0xFFF3E8FF.toInt(), 0xFFC084FC.toInt(), 0xFF8B5CF6.toInt(), 0xFF6366F1.toInt(), 0xFF4C1D95.toInt(), 0xFF1E1B4B.toInt(),
)

private val HUE_STOPS = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000),
)

private val PICKER_TABS = listOf("Màu mẫu", "Bảng chọn", "HSV")

/**
 * Hộp chọn màu đầy đủ: bảng 36 màu gợi ý (mặc định lên trước), bảng chọn trực quan 2D (Bão hoà × Độ sáng) + thanh sắc độ cầu vồng,
 * thanh kéo HSV chính xác, thanh alpha ca-rô (tuỳ chọn), ô nhập mã HEX, chỉ số tương phản WCAG và tuỳ chọn áp dụng toàn bộ nhóm màu.
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initialHex: String,
    allowAlpha: Boolean = false,
    contrastAgainstHex: String? = null,
    applyAllLabel: String? = null,
    applyAllNote: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onConfirmAll: ((String) -> Unit)? = null,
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
    var modeTab by remember { mutableIntStateOf(0) }
    var applyAll by remember(title, initialHex, applyAllLabel) { mutableStateOf(false) }

    val currentRgb = ThemeColor.hsvToArgb(hue, sat, value, 255)
    val currentArgb = ThemeColor.hsvToArgb(hue, sat, value, if (allowAlpha) alpha else 255)
    val contrastBg = remember(contrastAgainstHex) { contrastAgainstHex?.let(ThemeColor::parse) }
    val contrastRatio = contrastBg?.let { bg ->
        // Pha màu bán trong suốt lên nền đối chiếu để tính tương phản đúng với màu hiển thị thực tế.
        val effectiveFg = if (allowAlpha) ThemeColor.blendOver(currentArgb, bg) else currentArgb
        ThemeColor.contrastRatio(effectiveFg, bg)
    }
    val lowContrast = contrastRatio != null && contrastRatio < 3.0

    fun applyArgb(argb: Int) {
        val hsv = ThemeColor.rgbToHsv(argb)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        alpha = if (allowAlpha) ThemeColor.alpha(argb) else 255
        hexInput = if (allowAlpha) ThemeColor.formatArgb(argb) else ThemeColor.formatRgb(argb)
        hexError = false
    }

    // Chỉ đồng bộ ngược sang chuỗi HEX khi kéo bảng/thanh HSV để tránh làm tròn RGB làm nhảy mất sắc độ khi S=0 hoặc V=0.
    fun syncHexFromHsv(nextH: Float = hue, nextS: Float = sat, nextV: Float = value, nextA: Int = alpha) {
        val next = ThemeColor.hsvToArgb(nextH, nextS, nextV, if (allowAlpha) nextA else 255)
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
        title = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (contrastRatio != null) {
                    val badgeBg = if (lowContrast) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val badgeFg = if (lowContrast) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Surface(color = badgeBg, shape = ProjectBCornerShape) {
                        Text(
                            text = String.format(Locale.ROOT, "%.1f:1", contrastRatio),
                            style = monoValueStyle(11.5f),
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        },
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
                    PreviewColorTile(argb = startArgb, showChecker = allowAlpha, modifier = Modifier.weight(1f))
                    Icon(
                        painter = AppIcons.arrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    PreviewColorTile(argb = currentArgb, showChecker = allowAlpha, modifier = Modifier.weight(1f))
                }

                // Thanh chuyển chế độ chọn màu: Màu mẫu (mặc định lên trước) / Bảng chọn 2D / HSV chi tiết.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PICKER_TABS.forEachIndexed { idx, label ->
                        CleanChip(
                            label = label,
                            selected = modeTab == idx,
                            onClick = { modeTab = idx },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                AnimatedContent(
                    targetState = modeTab,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        val slideSpec = tween<IntOffset>(180, easing = FastOutSlowInEasing)
                        (slideInHorizontally(slideSpec) { if (forward) it else -it } + fadeIn(tween(140)))
                            .togetherWith(slideOutHorizontally(slideSpec) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(100)))
                            .using(SizeTransform(clip = true))
                    },
                    label = "colorPickerTabSlide",
                ) { activeTab ->
                    when (activeTab) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SWATCHES.chunked(6).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { swatch ->
                                        val target = if (allowAlpha) ThemeColor.withAlpha(swatch, alpha) else swatch
                                        val selected = (currentArgb and 0x00FFFFFF) == (swatch and 0x00FFFFFF)
                                        SwatchTile(
                                            swatch = swatch,
                                            selected = selected,
                                            onClick = { applyArgb(target) },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                        )
                                    }
                                }
                            }
                        }

                        1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Hàng chọn nhanh 8 màu cơ bản đặt trước bảng chọn 2D.
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                QUICK_SWATCHES.forEach { swatch ->
                                    val target = if (allowAlpha) ThemeColor.withAlpha(swatch, alpha) else swatch
                                    val selected = (currentArgb and 0x00FFFFFF) == (swatch and 0x00FFFFFF)
                                    SwatchTile(
                                        swatch = swatch,
                                        selected = selected,
                                        onClick = { applyArgb(target) },
                                        modifier = Modifier.weight(1f).aspectRatio(1f),
                                    )
                                }
                            }
                            ColorPickerSvBox(
                                hue = hue,
                                sat = sat,
                                value = value,
                                onChange = { nextS, nextV ->
                                    sat = nextS
                                    value = nextV
                                    syncHexFromHsv(nextS = nextS, nextV = nextV)
                                },
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Sắc độ", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${hue.roundToInt()}°",
                                        style = monoValueStyle(12f),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                HueGradientBar(
                                    hue = hue,
                                    onChange = { nextH ->
                                        hue = nextH
                                        syncHexFromHsv(nextH = nextH)
                                    },
                                )
                            }
                        }

                        else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HsvSlider("Sắc độ (H)", "${hue.roundToInt()}°", hue, 0f..360f) {
                                hue = it
                                syncHexFromHsv(nextH = it)
                            }
                            HsvSlider("Độ bão hoà (S)", "${(sat * 100).roundToInt()}%", sat, 0f..1f) {
                                sat = it
                                syncHexFromHsv(nextS = it)
                            }
                            HsvSlider("Độ sáng (V)", "${(value * 100).roundToInt()}%", value, 0f..1f) {
                                value = it
                                syncHexFromHsv(nextV = it)
                            }
                        }
                    }
                }

                if (allowAlpha) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Độ mờ đục", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${(alpha * 100 / 255f).roundToInt()}%",
                                style = monoValueStyle(12f),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        AlphaGradientBar(
                            rgb = currentRgb,
                            alpha = alpha,
                            onChange = { nextA ->
                                alpha = nextA
                                syncHexFromHsv(nextA = nextA)
                            },
                        )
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
                    textStyle = monoValueStyle(14f).copy(color = MaterialTheme.colorScheme.onSurface),
                    label = { Text(if (allowAlpha) "Mã màu (#AARRGGBB)" else "Mã màu (#RRGGBB)") },
                    supportingText = { if (hexError) Text("Mã màu không hợp lệ") },
                    singleLine = true,
                    isError = hexError,
                    shape = ProjectBCornerShape,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (lowContrast) {
                    Text(
                        "Độ tương phản chữ và phím hơi thấp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (applyAllLabel != null && onConfirmAll != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ProjectBCornerShape)
                            .background(LocalProjectBColors.current.groupSurface)
                            .toggleable(
                                value = applyAll,
                                role = Role.Switch,
                                onValueChange = { applyAll = it },
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = applyAllLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (applyAllNote != null) {
                                Text(
                                    text = applyAllNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        ProjectBSwitch(checked = applyAll, onCheckedChange = null)
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, shape = ProjectBCornerShape) { Text("Huỷ") } },
        confirmButton = {
            val confirmAllActive = applyAll && applyAllLabel != null && onConfirmAll != null
            TextButton(
                enabled = !hexError,
                shape = ProjectBCornerShape,
                onClick = {
                    val formatted = ThemeColor.formatArgb(currentArgb)
                    if (applyAll && applyAllLabel != null && onConfirmAll != null) {
                        onConfirmAll(formatted)
                    } else {
                        onConfirm(formatted)
                    }
                },
            ) { Text(if (confirmAllActive) "Áp dụng tất cả" else "Chọn") }
        },
    )
}

@Composable
private fun PreviewColorTile(argb: Int, showChecker: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(34.dp)
            .clip(ProjectBCornerShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ProjectBCornerShape),
    ) {
        if (showChecker) {
            Canvas(Modifier.fillMaxSize()) { drawCheckerboard(cellPx = 6.dp.toPx()) }
        }
        Box(Modifier.fillMaxSize().background(Color(argb)))
    }
}

@Composable
private fun SwatchTile(
    swatch: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(ProjectBCornerShape)
            .background(Color(swatch))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = ProjectBCornerShape,
            )
            .semantics { contentDescription = "Màu gợi ý ${ThemeColor.formatRgb(swatch)}" }
            .clickable(role = Role.Button, onClick = onClick),
    )
}

/** Bảng chọn màu 2D (trục ngang = Độ bão hoà S, trục dọc = Độ sáng V) hỗ trợ chạm & kéo mượt. */
@Composable
private fun ColorPickerSvBox(
    hue: Float,
    sat: Float,
    value: Float,
    onChange: (sat: Float, value: Float) -> Unit,
) {
    val latestOnChange by rememberUpdatedState(onChange)
    val pureHue = Color(ThemeColor.hsvToArgb(hue, 1f, 1f, 255))
    val selectedColor = Color(ThemeColor.hsvToArgb(hue, sat, value, 255))
    val outline = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(ProjectBCornerShape)
            .border(1.dp, outline, ProjectBCornerShape)
            .semantics { contentDescription = "Bảng chọn màu" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun emit(pos: Offset) {
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val nextS = (pos.x / w).coerceIn(0f, 1f)
                        val nextV = 1f - (pos.y / h).coerceIn(0f, 1f)
                        latestOnChange(nextS, nextV)
                    }
                    down.consume()
                    emit(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        emit(change.position)
                    }
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

        val cx = (sat.coerceIn(0f, 1f) * size.width)
        val cy = ((1f - value.coerceIn(0f, 1f)) * size.height)
        val r = 9.dp.toPx()
        // Hai vòng đồng tâm tối/sáng giúp con trỏ luôn rõ trên cả vùng trắng lẫn đen.
        drawCircle(color = Color(0x80000000), radius = r + 2.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
        drawCircle(color = selectedColor, radius = r, center = Offset(cx, cy))
        drawCircle(color = Color.White, radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
    }
}

/** Thanh dải sắc độ cầu vồng 0°–360° hỗ trợ chạm & kéo trực tiếp. */
@Composable
private fun HueGradientBar(
    hue: Float,
    onChange: (Float) -> Unit,
) {
    val latestOnChange by rememberUpdatedState(onChange)
    val thumbColor = Color(ThemeColor.hsvToArgb(hue, 1f, 1f, 255))
    val outline = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(ProjectBCornerShape)
            .border(1.dp, outline, ProjectBCornerShape)
            .semantics { contentDescription = "Thanh chọn sắc độ" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun emit(x: Float) {
                        val w = size.width.coerceAtLeast(1).toFloat()
                        latestOnChange(((x / w).coerceIn(0f, 1f)) * 360f)
                    }
                    down.consume()
                    emit(down.position.x)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        emit(change.position.x)
                    }
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(HUE_STOPS))
        drawBarThumb(fraction = (hue / 360f).coerceIn(0f, 1f), fill = thumbColor)
    }
}

/** Thanh chỉnh độ mờ đục (Alpha 0–255) trên nền ca-rô hỗ trợ chạm & kéo trực tiếp. */
@Composable
private fun AlphaGradientBar(
    rgb: Int,
    alpha: Int,
    onChange: (Int) -> Unit,
) {
    val latestOnChange by rememberUpdatedState(onChange)
    val start = Color(ThemeColor.withAlpha(rgb, 0))
    val end = Color(ThemeColor.withAlpha(rgb, 255))
    val current = Color(ThemeColor.withAlpha(rgb, alpha))
    val outline = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(ProjectBCornerShape)
            .border(1.dp, outline, ProjectBCornerShape)
            .semantics { contentDescription = "Thanh chọn độ mờ đục" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun emit(x: Float) {
                        val w = size.width.coerceAtLeast(1).toFloat()
                        latestOnChange(((x / w).coerceIn(0f, 1f) * 255f).roundToInt())
                    }
                    down.consume()
                    emit(down.position.x)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        emit(change.position.x)
                    }
                }
            },
    ) {
        drawCheckerboard(cellPx = 6.dp.toPx())
        drawRect(Brush.horizontalGradient(listOf(start, end)))
        drawBarThumb(fraction = (alpha / 255f).coerceIn(0f, 1f), fill = current)
    }
}

private fun DrawScope.drawBarThumb(fraction: Float, fill: Color) {
    val thumbW = 10.dp.toPx()
    val halfW = thumbW * 0.5f
    val cx = (fraction * size.width).coerceIn(halfW + 1.dp.toPx(), (size.width - halfW - 1.dp.toPx()).coerceAtLeast(halfW))
    val insetY = 2.dp.toPx()
    val rectH = (size.height - insetY * 2f).coerceAtLeast(4f)
    val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    val topLeft = Offset(cx - halfW, insetY)
    val thumbSize = Size(thumbW, rectH)
    drawRoundRect(color = fill, topLeft = topLeft, size = thumbSize, cornerRadius = corner)
    drawRoundRect(color = Color(0x80000000), topLeft = topLeft, size = thumbSize, cornerRadius = corner, style = Stroke(3.dp.toPx()))
    drawRoundRect(color = Color.White, topLeft = topLeft, size = thumbSize, cornerRadius = corner, style = Stroke(1.75.dp.toPx()))
}

private fun DrawScope.drawCheckerboard(cellPx: Float) {
    val step = cellPx.coerceAtLeast(4f)
    val cols = ceil(size.width / step).toInt()
    val rows = ceil(size.height / step).toInt()
    val light = Color(0xFFF1F3F6)
    val dark = Color(0xFFD0D5DD)
    drawRect(light)
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            if ((r + c) % 2 == 1) {
                drawRect(
                    color = dark,
                    topLeft = Offset(c * step, r * step),
                    size = Size(step, step),
                )
            }
        }
    }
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
