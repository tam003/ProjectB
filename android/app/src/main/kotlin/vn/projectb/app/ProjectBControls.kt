package vn.projectb.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Khối nhóm nền nhẹ bo `6dp`, không có đường kẻ divider giữa các mục bên trong. */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg = LocalProjectBColors.current.groupSurface
    Surface(
        color = bg,
        shape = ProjectBCornerShape,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        CompositionLocalProvider(LocalSurfaceColor provides bg) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                content = content,
            )
        }
    }
}

/**
 * Công tắc gạt kiểu Fluent 2:
 * - Tắt: nền trong suốt, viền mảnh `1.5dp`, chấm tròn nhỏ `11dp`.
 * - Bật: nền đặc `primary`, chấm tròn `14dp` màu `onPrimary`.
 * Khi [onCheckedChange] là `null`, component chỉ vẽ giao diện để hàng cha giữ `toggleable(role = Role.Switch)`.
 */
@Composable
fun ProjectBSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalProjectBColors.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 160),
        label = "switchTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.primary else ext.switchOffBorder,
        animationSpec = tween(durationMillis = 160),
        label = "switchBorder",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.onPrimary else ext.switchOffThumb,
        animationSpec = tween(durationMillis = 160),
        label = "switchThumb",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 14.dp else 11.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "switchThumbSize",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.5.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "switchThumbOffset",
    )

    val interactive = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(width = 42.dp, height = 22.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .background(trackColor)
            .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
            .then(interactive),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

/**
 * Thanh trượt kiểu Ultra-Slim: đường ray `2.5dp` mảnh bo tròn + chấm tròn `12dp` màu `primary`
 * có vòng tách nền `3dp` đồng màu mặt chứa (`LocalSurfaceColor`).
 * Bọc `Slider` gốc của Material 3 để giữ nguyên kéo mượt, `steps`, `onValueChangeFinished` và TalkBack.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectBSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    haloColor: Color = LocalSurfaceColor.current,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = LocalProjectBColors.current.sliderTrackOff
    val alpha = if (enabled) 1f else 0.38f

    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        modifier = modifier.height(30.dp).alpha(alpha),
        thumb = {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(haloColor),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(activeColor),
                )
            }
        },
        track = { sliderState ->
            val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1e-6f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                val strokePx = 2.5.dp.toPx()
                val cy = size.height / 2f
                val startX = strokePx / 2f
                val endX = (size.width - strokePx / 2f).coerceAtLeast(startX)
                drawLine(
                    color = inactiveColor,
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                val activeEnd = startX + (endX - startX) * fraction
                if (activeEnd > startX) {
                    drawLine(
                        color = activeColor,
                        start = Offset(startX, cy),
                        end = Offset(activeEnd, cy),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
    )
}

/**
 * Thanh tab tối giản **không có đường kẻ gạch chân**: tab đang chọn chỉ đổi sang màu `primary` và đậm nhẹ.
 */
@Composable
fun CleanTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .let { if (scrollable) it.horizontalScroll(rememberScrollState()) else it }
        .padding(horizontal = 16.dp, vertical = 10.dp)

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, label ->
            val active = index == selectedIndex
            val textColor by animateColorAsState(
                targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(durationMillis = 120),
                label = "tabColor",
            )
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(ProjectBCornerShape)
                    .selectable(
                        selected = active,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = 4.dp, horizontal = 2.dp),
            )
        }
    }
}

/** Chip lọc bo `6dp` thay cho Material `FilterChip` mặc định (không viền gắt, không dấu tích thừa). */
@Composable
fun CleanChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalProjectBColors.current
    val bg = if (selected) colors.primaryContainer else ext.chipSurface
    val fg = if (selected) colors.primary else colors.onSurfaceVariant
    val border = if (selected) BorderStroke(1.dp, colors.primary.copy(alpha = 0.32f)) else null

    Surface(
        color = bg,
        contentColor = fg,
        shape = ProjectBCornerShape,
        border = border,
        modifier = modifier
            .heightIn(min = 34.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(ProjectBCornerShape)
            .semantics { this.selected = selected }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Nút radio tối giản đồng bộ với `ProjectBSwitch` Fluent 2. */
@Composable
fun ProjectBRadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalProjectBColors.current
    val ring = if (selected) colors.primary else ext.switchOffBorder
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .border(width = if (selected) 1.75.dp else 1.5.dp, color = ring, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }
    }
}
