package vn.projectb.app

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bán kính bo góc nhẹ `6dp` dùng đồng bộ cho nhóm, thẻ, nút, ô nhập, chip và hộp thoại. */
val ProjectBCornerRadius = 6.dp
val ProjectBCornerShape = RoundedCornerShape(ProjectBCornerRadius)

@Immutable
data class ProjectBExtendedColors(
    val groupSurface: Color,
    val chipSurface: Color,
    val faintIcon: Color,
    val switchOffBorder: Color,
    val switchOffThumb: Color,
    val sliderTrackOff: Color,
)

private val LightExtendedColors = ProjectBExtendedColors(
    groupSurface = Color(0xFFF6F7F9),
    chipSurface = Color(0xFFF1F3F6),
    faintIcon = Color(0xFFA8B0BC),
    switchOffBorder = Color(0xFF7C8494),
    switchOffThumb = Color(0xFF5B6372),
    sliderTrackOff = Color(0xFFE2E5EB),
)

private val DarkExtendedColors = ProjectBExtendedColors(
    groupSurface = Color(0xFF13151A),
    chipSurface = Color(0xFF191C23),
    faintIcon = Color(0xFF535A67),
    switchOffBorder = Color(0xFF6D7482),
    switchOffThumb = Color(0xFFAEB5C2),
    sliderTrackOff = Color(0xFF272B35),
)

// Nền sáng trắng thuần (#FFFFFF), không ánh xám nâu; màu nhấn xanh dương #0F62FE đạt tương phản ~5.00:1.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0F62FE),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8F0FE),
    onPrimaryContainer = Color(0xFF073387),
    secondary = Color(0xFF3E4756),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1F3F6),
    onSecondaryContainer = Color(0xFF1D222B),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111318),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111318),
    surfaceVariant = Color(0xFFF6F7F9),
    onSurfaceVariant = Color(0xFF68707E),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color(0xFFF6F7F9),
    surfaceContainerHigh = Color(0xFFF1F3F6),
    surfaceContainerHighest = Color(0xFFE9ECF0),
    outline = Color(0xFF7C8494),
    outlineVariant = Color(0xFFE2E6EC),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEC),
    onErrorContainer = Color(0xFF7F1D1D),
)

// Nền tối carbon trung tính (#0B0C0E); màu nhấn xanh dương #4D94FF đạt tương phản ~6.56:1.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF4D94FF),
    onPrimary = Color(0xFF04142B),
    primaryContainer = Color(0xFF102542),
    onPrimaryContainer = Color(0xFFB8D4FF),
    secondary = Color(0xFFA8B0BD),
    onSecondary = Color(0xFF111318),
    secondaryContainer = Color(0xFF191C23),
    onSecondaryContainer = Color(0xFFE5E7EB),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF041A24),
    background = Color(0xFF0B0C0E),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF0B0C0E),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF13151A),
    onSurfaceVariant = Color(0xFF8B92A0),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF08090B),
    surfaceContainerLow = Color(0xFF101216),
    surfaceContainer = Color(0xFF13151A),
    surfaceContainerHigh = Color(0xFF191C23),
    surfaceContainerHighest = Color(0xFF21252E),
    outline = Color(0xFF6D7482),
    outlineVariant = Color(0xFF252A34),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0A0A),
    errorContainer = Color(0xFF3B1518),
    onErrorContainer = Color(0xFFFECACA),
)

private val ProjectBShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = ProjectBCornerShape,
    medium = ProjectBCornerShape,
    large = ProjectBCornerShape,
    extraLarge = ProjectBCornerShape,
)

val LocalProjectBColors = staticCompositionLocalOf { LightExtendedColors }

/** Màu nền của khối chứa hiện tại, để vòng tách nền (halo) của `ProjectBSlider` hoà vào đúng bề mặt. */
val LocalSurfaceColor = staticCompositionLocalOf { Color(0xFFFFFFFF) }

val LocalMonoFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
fun ProjectBTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val (sans, mono) = remember(context) { loadBundledFonts(context) }
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val typography = remember(sans) { buildTypography(sans) }

    CompositionLocalProvider(
        LocalProjectBColors provides extended,
        LocalSurfaceColor provides colorScheme.background,
        LocalMonoFontFamily provides mono,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = ProjectBShapes,
            content = content,
        )
    }
}

/** Kiểu chữ monospace tabular cho số liệu (`100%`, `14 ms`, `18.4 MB`, mã màu HEX). */
@Composable
fun monoValueStyle(sizeSp: Float = 13f): TextStyle = TextStyle(
    fontFamily = LocalMonoFontFamily.current,
    fontWeight = FontWeight.Medium,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp + 4f).sp,
    fontFeatureSettings = "tnum",
)

private fun loadBundledFonts(context: Context): Pair<FontFamily, FontFamily> {
    val assets = context.assets
    val sans = runCatching {
        // Kiểm tra nạp Typeface trước để rơi về SansSerif sạch sẽ nếu chạy trong môi trường không có asset.
        Typeface.createFromAsset(assets, "fonts/BeVietnamPro-Medium.ttf")
        FontFamily(Font("fonts/BeVietnamPro-Medium.ttf", assets, FontWeight.Medium))
    }.getOrDefault(FontFamily.SansSerif)
    val mono = runCatching {
        Typeface.createFromAsset(assets, "fonts/JetBrainsMono-Medium.ttf")
        FontFamily(Font("fonts/JetBrainsMono-Medium.ttf", assets, FontWeight.Medium))
    }.getOrDefault(FontFamily.Monospace)
    return sans to mono
}

private fun buildTypography(displayFamily: FontFamily): Typography = Typography(
    headlineMedium = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
    ),
)
