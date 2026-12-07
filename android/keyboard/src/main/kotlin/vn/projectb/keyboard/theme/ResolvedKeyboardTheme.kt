package vn.projectb.keyboard.theme

import android.content.Context
import android.content.res.Configuration
import java.io.File
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyShape
import vn.projectb.data.OrnamentPlacement
import vn.projectb.data.SoundPack
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeColor
import vn.projectb.data.ThemeSpec

data class ResolvedBackground(
    val type: ThemeBackgroundType,
    val color: Int,
    val gradientEnd: Int,
    val gradientAngle: Int,
    val imageFile: File?,
    /** Đường dẫn ảnh nền tích hợp sẵn trong APK (`assets/themes/...`), dùng được cả lúc Direct Boot. */
    val assetPath: String? = null,
    val blurRadius: Int,
    val dimAlpha: Int,
    val updatedAt: Long,
    val animatedImage: Boolean = false,
)

/** Bảng màu và kiểu phím đã giải sẵn thành giá trị vẽ trực tiếp cho toàn bộ view của bàn phím. */
data class ResolvedKeyboardTheme(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val background: ResolvedBackground,
    val keyFill: Int,
    val functionKeyFill: Int,
    val pressed: Int,
    val accent: Int,
    val keyOpacity: Int,
    val cornerRadiusDp: Int,
    val keyShape: KeyShape = KeyShape.ROUNDED,
    val borderEnabled: Boolean,
    val borderColor: Int,
    val borderWidthDp: Float,
    val shadowEnabled: Boolean,
    val keyHeightPercent: Int = 100,
    val keyTextPercent: Int = 100,
    val keyGapHorizontalDp: Int? = null,
    val keyGapVerticalDp: Int? = null,
    val keyGradientEnd: Int? = null,
    val functionKeyGradientEnd: Int? = null,
    val spaceKeyFill: Int? = null,
    val innerBorderColor: Int? = null,
    val ornamentFile: File? = null,
    val ornamentPlacement: OrnamentPlacement = OrnamentPlacement.BOTTOM_CORNERS,
    val ornamentScale: Float = 0.46f,
    val ornamentOverflowDp: Float = 2.0f,
    val ornamentAlpha: Int = 95,
    val spaceLabel: String? = null,
    val textItalic: Boolean = false,
    val textStrokeColor: Int? = null,
    val textStrokeWidthDp: Float = 0f,
    val textShadowColor: Int? = null,
    val text: Int,
    val functionText: Int,
    val hint: Int,
    val divider: Int,
    val popupBg: Int,
    val popupText: Int,
    val popupAccent: Int,
    val topBarBg: Int,
    val topBarText: Int,
    /** Lớp phủ bán trong suốt lên các bảng phụ (Emoji, Clipboard, Sticker, Theme) khi dùng nền ảnh/gradient. */
    val panelScrim: Int,
    val fontId: String,
    val effect: KeyEffectType = KeyEffectType.NONE,
    val soundPack: String = SoundPack.SYSTEM.id,
) {
    /** Màu nền phím chữ sau khi áp độ mờ đục `keyOpacity`. */
    val effectiveKeyFill: Int get() = ThemeColor.withOpacityPercent(keyFill, keyOpacity)

    /** Màu nền phím chức năng sau khi áp độ mờ đục `keyOpacity`. */
    val effectiveFunctionKeyFill: Int get() = ThemeColor.withOpacityPercent(functionKeyFill, keyOpacity)

    /** Màu nền phím Spacebar riêng (nếu có) sau khi áp độ mờ đục `keyOpacity`. */
    val effectiveSpaceKeyFill: Int get() = spaceKeyFill?.let { ThemeColor.withOpacityPercent(it, keyOpacity) } ?: effectiveKeyFill

    /** Màu cuối dải chuyển sắc dọc của phím chữ sau khi áp `keyOpacity`. */
    val effectiveKeyGradientEnd: Int? get() = keyGradientEnd?.let { ThemeColor.withOpacityPercent(it, keyOpacity) }

    /** Màu cuối dải chuyển sắc dọc của phím chức năng sau khi áp `keyOpacity`. */
    val effectiveFunctionKeyGradientEnd: Int? get() = functionKeyGradientEnd?.let { ThemeColor.withOpacityPercent(it, keyOpacity) }

    companion object {
        fun fromSpec(
            id: String,
            spec: ThemeSpec,
            imageFile: File? = null,
            updatedAt: Long = 0L,
            hasPreviewBitmap: Boolean = false,
            assetPath: String? = null,
            ornamentFile: File? = null,
        ): ResolvedKeyboardTheme {
            // Lưu ý: spec.sanitized() sẽ hạ IMAGE về SOLID nếu imageFile == null, nên giữ lại ý định IMAGE khi có ảnh xem trước trong RAM hoặc asset built-in.
            val requestedImage = spec.background.type == ThemeBackgroundType.IMAGE
            val s = spec.sanitized()
            val fallback = if (s.isDark) BuiltInThemes.DARK_SPEC else BuiltInThemes.LIGHT_SPEC
            val bgColor = ThemeColor.parseOrDefault(s.background.color, ThemeColor.parse(fallback.background.color)!!)
            val gradEnd = ThemeColor.parseOrDefault(s.background.gradientEnd, bgColor)
            val usableFile = imageFile?.takeIf { s.background.type == ThemeBackgroundType.IMAGE && it.isFile }
            val usableAsset = assetPath?.takeIf { requestedImage && usableFile == null && it.isNotBlank() }
            // Cho phép giữ type = IMAGE khi Trình tạo theme truyền ảnh cắt trong bộ nhớ hoặc khi dùng ảnh built-in trong assets.
            val bgType = when {
                requestedImage && (hasPreviewBitmap || usableAsset != null) -> ThemeBackgroundType.IMAGE
                s.background.type == ThemeBackgroundType.IMAGE && usableFile == null -> ThemeBackgroundType.SOLID
                else -> s.background.type
            }
            val panelScrim = when (bgType) {
                ThemeBackgroundType.SOLID -> bgColor
                ThemeBackgroundType.GRADIENT, ThemeBackgroundType.IMAGE ->
                    if (s.isDark) 0xB8000000.toInt() else 0xC8FFFFFF.toInt()
            }
            return ResolvedKeyboardTheme(
                id = id,
                name = s.name,
                isDark = s.isDark,
                background = ResolvedBackground(
                    type = bgType,
                    color = bgColor,
                    gradientEnd = gradEnd,
                    gradientAngle = s.background.gradientAngle,
                    imageFile = usableFile,
                    assetPath = usableAsset,
                    blurRadius = s.background.blurRadius,
                    dimAlpha = s.background.dimAlpha,
                    updatedAt = updatedAt,
                    animatedImage = bgType == ThemeBackgroundType.IMAGE && usableFile != null && s.background.animatedImage,
                ),
                keyFill = ThemeColor.parseOrDefault(s.key.fillColor, ThemeColor.parse(fallback.key.fillColor)!!),
                functionKeyFill = ThemeColor.parseOrDefault(s.key.functionFillColor, ThemeColor.parse(fallback.key.functionFillColor)!!),
                pressed = ThemeColor.parseOrDefault(s.key.pressedColor, ThemeColor.parse(fallback.key.pressedColor)!!),
                accent = ThemeColor.parseOrDefault(s.key.accentColor, ThemeColor.parse(fallback.key.accentColor)!!),
                keyOpacity = s.key.opacity,
                cornerRadiusDp = s.key.cornerRadiusDp,
                keyShape = s.key.shape,
                borderEnabled = s.key.borderEnabled,
                borderColor = ThemeColor.parseOrDefault(s.key.borderColor, ThemeColor.parse(fallback.key.borderColor)!!),
                borderWidthDp = s.key.borderWidthDp,
                shadowEnabled = s.key.shadowEnabled,
                keyHeightPercent = s.key.heightPercent,
                keyTextPercent = s.key.textSizePercent,
                keyGapHorizontalDp = s.key.gapHorizontalDp,
                keyGapVerticalDp = s.key.gapVerticalDp,
                keyGradientEnd = s.key.gradientEndColor?.let(ThemeColor::parse),
                functionKeyGradientEnd = s.key.functionGradientEndColor?.let(ThemeColor::parse),
                spaceKeyFill = s.key.spaceFillColor?.let(ThemeColor::parse),
                innerBorderColor = s.key.innerBorderColor?.let(ThemeColor::parse),
                ornamentFile = ornamentFile?.takeIf { s.key.ornamentFile != null && it.isFile },
                ornamentPlacement = s.key.ornamentPlacement,
                ornamentScale = s.key.ornamentScale,
                ornamentOverflowDp = s.key.ornamentOverflowDp,
                ornamentAlpha = s.key.ornamentAlpha,
                spaceLabel = s.key.spaceLabel,
                textItalic = s.key.textItalic,
                textStrokeColor = s.key.textStrokeColor?.let(ThemeColor::parse),
                textStrokeWidthDp = s.key.textStrokeWidthDp,
                textShadowColor = s.key.textShadowColor?.let(ThemeColor::parse),
                text = ThemeColor.parseOrDefault(s.colors.text, ThemeColor.parse(fallback.colors.text)!!),
                functionText = ThemeColor.parseOrDefault(s.colors.functionText, ThemeColor.parse(fallback.colors.functionText)!!),
                hint = ThemeColor.parseOrDefault(s.colors.hint, ThemeColor.parse(fallback.colors.hint)!!),
                divider = ThemeColor.parseOrDefault(s.colors.divider, ThemeColor.parse(fallback.colors.divider)!!),
                popupBg = ThemeColor.parseOrDefault(s.colors.popupBg, ThemeColor.parse(fallback.colors.popupBg)!!),
                popupText = ThemeColor.parseOrDefault(s.colors.popupText, ThemeColor.parse(fallback.colors.popupText)!!),
                popupAccent = ThemeColor.parseOrDefault(s.colors.popupAccent, ThemeColor.parse(fallback.colors.popupAccent)!!),
                topBarBg = ThemeColor.parseOrDefault(s.colors.topBarBg, bgColor),
                topBarText = ThemeColor.parseOrDefault(s.colors.topBarText, ThemeColor.parse(fallback.colors.topBarText)!!),
                panelScrim = panelScrim,
                fontId = s.font,
                effect = s.effect,
                soundPack = s.soundPack,
            )
        }

        fun default(context: Context): ResolvedKeyboardTheme {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val dark = night == Configuration.UI_MODE_NIGHT_YES
            return fromSpec(BuiltInThemes.ID_SYSTEM, BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, dark))
        }
    }
}
