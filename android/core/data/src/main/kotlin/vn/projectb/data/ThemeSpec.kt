package vn.projectb.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeBackgroundType { SOLID, GRADIENT, IMAGE }

/** Hình dạng vẽ phím; mở rộng tương thích ngược trong `theme.json` v1 (mặc định `ROUNDED`). */
@Serializable
enum class KeyShape(val displayName: String) {
    ROUNDED("Bo góc"),
    KEYCAP_3D("Phím nổi 3D"),
    PILL("Viên thuốc"),
    CIRCLE("Tròn mềm"),
    CHAMFER("Vát góc"),
    LEAF("Chiếc lá"),
    GLASS("Sương mờ"),
    GRADIENT_DEPTH("Chuyển sắc"),
    SMOKE("Khói mờ"),
    GLOSSY_GLASS("Kính chéo"),
    BEVEL_RIM("Viền nổi 3D"),
    OUTLINE("Viền rỗng"),
    UNDERLINE("Gạch chân"),
    GHOST("Không khung"),
    SQUIRCLE("Siêu bo"),
    CORNER_BRACKET("Khung góc"),
    DOUBLE_BORDER("Viền đôi"),
    NEON("Viền Neon"),
    TYPEWRITER("Đánh chữ"),
    ARCH("Vòm cửa"),
    CLOUD("Đám mây"),
    CAT_EAR("Tai mèo"),
    HEART("Trái tim"),
}

@Serializable
enum class KeyEffectType(val displayName: String) {
    NONE("Không"),
    RIPPLE("Gợn sóng"),
    STAR("Sao bay"),
    HEART("Tim bay"),
    SNOW("Tuyết rơi"),
    SAKURA("Hoa đào bay"),
    MAPLE_LEAF("Lá phong rơi"),
    FIREFLY("Đom đóm"),
    SPARKLE("Lấp lánh"),
    BUBBLE("Bong bóng"),
    RAIN("Mưa rơi"),
    KEY_GLOW("Phím sáng"),
    RGB_BORDER("Viền RGB"),
    GOLD_DUST("Bụi vàng"),
    INK_BLOOM("Loang mực"),
    AURORA_SILK("Dải cực quang"),
    METEOR("Sao băng"),
}

enum class SoundPack(val id: String, val displayName: String) {
    SYSTEM("system", "Âm hệ thống"),
    MECHANICAL("mechanical", "Phím cơ"),
    TYPEWRITER("typewriter", "Máy đánh chữ"),
    SOFT_POP("soft_pop", "Nhẹ nhàng"),
    WATER_DROP("water_drop", "Giọt nước"),
    ;

    companion object {
        fun fromId(id: String?): SoundPack = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ThemeFont(
    val id: String,
    val displayName: String,
    val assetPath: String?,
    val shortName: String = displayName,
    val variableWeight: Int? = null,
) {
    SYSTEM("system", "Mặc định hệ thống", null, shortName = "Mặc định"),
    BE_VIETNAM("be_vietnam", "Be Vietnam Pro", "fonts/BeVietnamPro-Medium.ttf", shortName = "Be Vietnam"),
    NUNITO("nunito", "Nunito", "fonts/Nunito-Medium.ttf", variableWeight = 500),
    QUICKSAND("quicksand", "Quicksand", "fonts/Quicksand-Variable.ttf", variableWeight = 500),
    SPACE_GROTESK("space_grotesk", "Space Grotesk", "fonts/SpaceGrotesk-Variable.ttf", shortName = "Space", variableWeight = 500),
    LORA("lora", "Lora", "fonts/Lora-Medium.ttf"),
    PLAYFAIR("playfair", "Playfair Display", "fonts/PlayfairDisplay-Variable.ttf", shortName = "Playfair", variableWeight = 500),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "fonts/JetBrainsMono-Medium.ttf", shortName = "Mono"),
    MALI("mali", "Mali", "fonts/Mali-Medium.ttf"),
    ;

    companion object {
        fun fromId(id: String?): ThemeFont = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

@Serializable
data class ThemeBackgroundSpec(
    val type: ThemeBackgroundType = ThemeBackgroundType.SOLID,
    val color: String = "#FFE8EAED",
    val gradientEnd: String = "#FFD2D6DC",
    val gradientAngle: Int = DEFAULT_GRADIENT_ANGLE,
    val imageFile: String? = null,
    val blurRadius: Int = 0,
    val dimAlpha: Int = DEFAULT_DIM_ALPHA,
    val animatedImage: Boolean = false,
) {
    fun sanitized(fallbackBg: String): ThemeBackgroundSpec {
        val safeColor = normalizeHex(color, fallbackBg)
        val safeEnd = normalizeHex(gradientEnd, safeColor)
        val safeAngle = if (gradientAngle in VALID_ANGLES) gradientAngle else DEFAULT_GRADIENT_ANGLE
        val safeImage = imageFile?.takeIf(::isSafeSingleSegmentName)
        val safeType = if (type == ThemeBackgroundType.IMAGE && safeImage == null) ThemeBackgroundType.SOLID else type
        // Nền động chỉ hợp lệ với kiểu IMAGE và không đi kèm làm mờ để tránh giải mã/làm mờ lại từng khung hình.
        val safeAnimated = safeType == ThemeBackgroundType.IMAGE && animatedImage
        val safeBlur = if (safeAnimated) 0 else blurRadius.coerceIn(0, MAX_BLUR_RADIUS)
        return copy(
            type = safeType,
            color = safeColor,
            gradientEnd = safeEnd,
            gradientAngle = safeAngle,
            imageFile = if (safeType == ThemeBackgroundType.IMAGE) safeImage else null,
            blurRadius = safeBlur,
            dimAlpha = dimAlpha.coerceIn(0, MAX_DIM_ALPHA),
            animatedImage = safeAnimated,
        )
    }

    companion object {
        const val DEFAULT_GRADIENT_ANGLE = 135
        const val DEFAULT_DIM_ALPHA = 25
        const val MAX_BLUR_RADIUS = 25
        const val MAX_DIM_ALPHA = 80
        val VALID_ANGLES = listOf(0, 45, 90, 135, 180, 270)
    }
}

@Serializable
enum class OrnamentPlacement {
    BOTTOM_CORNERS,
    BOTTOM_LEFT,
    TOP_CORNERS,
    DIAGONAL,
    ALL_CORNERS,
}

@Serializable
data class ThemeKeySpec(
    val fillColor: String = "#FFFFFFFF",
    val functionFillColor: String = "#FFC7CBD1",
    val pressedColor: String = "#FFB0B5BC",
    val accentColor: String = "#FF8AB4F8",
    val opacity: Int = 100,
    val cornerRadiusDp: Int = DEFAULT_CORNER_RADIUS_DP,
    val borderEnabled: Boolean = false,
    val borderColor: String = "#40000000",
    val borderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    val shadowEnabled: Boolean = true,
    val shape: KeyShape = KeyShape.ROUNDED,
    /** Hệ số chiều cao hàng phím riêng của chủ đề (`100` = giữ nguyên theo cài đặt Bố cục). */
    val heightPercent: Int = DEFAULT_SIZE_PERCENT,
    /** Hệ số cỡ chữ/icon trên phím riêng của chủ đề (`100` = giữ nguyên theo cài đặt Bố cục). */
    val textSizePercent: Int = DEFAULT_SIZE_PERCENT,
    /** Khe ngang lùi mỗi cạnh khi vẽ phím (`null` = theo cài đặt Bố cục). */
    val gapHorizontalDp: Int? = null,
    /** Khe dọc lùi mỗi cạnh khi vẽ phím (`null` = theo cài đặt Bố cục). */
    val gapVerticalDp: Int? = null,
    /** Màu cuối dải chuyển sắc dọc cho mặt phím chữ (tuỳ chọn, pha theo `opacity`). */
    val gradientEndColor: String? = null,
    /** Màu cuối dải chuyển sắc dọc cho mặt phím chức năng (tuỳ chọn). */
    val functionGradientEndColor: String? = null,
    /** Màu nền riêng cho phím Spacebar (tuỳ chọn). */
    val spaceFillColor: String? = null,
    /** Viền mảnh thứ hai lùi vào trong mặt phím để tạo khung kim loại/nghệ thuật (tuỳ chọn). */
    val innerBorderColor: String? = null,
    /** Tên tệp ảnh PNG/WebP nền trong suốt (`key_ornament.webp`) trang trí góc phím trong gói `.kbtheme`. */
    val ornamentFile: String? = null,
    /** Vị trí gắn hoạ tiết trên mỗi phím. */
    val ornamentPlacement: OrnamentPlacement = OrnamentPlacement.BOTTOM_CORNERS,
    /** Tỉ lệ kích thước hoạ tiết so với chiều cao phím (`0.20..0.90`). */
    val ornamentScale: Float = DEFAULT_ORNAMENT_SCALE,
    /** Độ tràn nhẹ ra ngoài mép phím (dp, `-4..6`) để hoa/lá ôm tự nhiên viền phím. */
    val ornamentOverflowDp: Float = DEFAULT_ORNAMENT_OVERFLOW_DP,
    /** Độ đậm hoạ tiết (`10..100`%). */
    val ornamentAlpha: Int = DEFAULT_ORNAMENT_ALPHA,
    /** Nhãn trang trí riêng trên phím Spacebar (tối đa 24 ký tự; `null` = mặc định). */
    val spaceLabel: String? = null,
    /** Bật chữ nghiêng kiểu thư pháp cho nhãn phím. */
    val textItalic: Boolean = false,
    /** Màu viền sáng/halo quanh chữ phím để nổi bật trên nền ảnh nghệ thuật. */
    val textStrokeColor: String? = null,
    /** Độ dày viền halo quanh chữ phím (dp, `0..2.5`). */
    val textStrokeWidthDp: Float = 0f,
    /** Màu bóng đổ mảnh sau chữ phím (tuỳ chọn). */
    val textShadowColor: String? = null,
) {
    fun sanitized(defaults: ThemeKeySpec): ThemeKeySpec = copy(
        fillColor = normalizeHex(fillColor, defaults.fillColor),
        functionFillColor = normalizeHex(functionFillColor, defaults.functionFillColor),
        pressedColor = normalizeHex(pressedColor, defaults.pressedColor),
        accentColor = normalizeHex(accentColor, defaults.accentColor),
        opacity = opacity.coerceIn(0, 100),
        cornerRadiusDp = cornerRadiusDp.coerceIn(0, MAX_CORNER_RADIUS_DP),
        borderColor = normalizeHex(borderColor, defaults.borderColor),
        // coerceIn không tự loại Float.NaN nên phải kiểm tra riêng để tránh lọt NaN xuống lớp vẽ.
        borderWidthDp = if (borderWidthDp.isNaN()) {
            defaults.borderWidthDp
        } else {
            borderWidthDp.coerceIn(MIN_BORDER_WIDTH_DP, MAX_BORDER_WIDTH_DP)
        },
        heightPercent = heightPercent.coerceIn(MIN_HEIGHT_PERCENT, MAX_HEIGHT_PERCENT),
        textSizePercent = textSizePercent.coerceIn(MIN_TEXT_SIZE_PERCENT, MAX_TEXT_SIZE_PERCENT),
        gapHorizontalDp = gapHorizontalDp?.coerceIn(MIN_GAP_DP, MAX_GAP_DP),
        gapVerticalDp = gapVerticalDp?.coerceIn(MIN_GAP_DP, MAX_GAP_DP),
        gradientEndColor = normalizeOptionalHex(gradientEndColor),
        functionGradientEndColor = normalizeOptionalHex(functionGradientEndColor),
        spaceFillColor = normalizeOptionalHex(spaceFillColor),
        innerBorderColor = normalizeOptionalHex(innerBorderColor),
        ornamentFile = ornamentFile?.trim()?.takeIf { it.isNotEmpty() && isSafeSingleSegmentName(it) && it != KbThemeArchive.THEME_JSON },
        ornamentScale = if (ornamentScale.isNaN()) DEFAULT_ORNAMENT_SCALE else ornamentScale.coerceIn(MIN_ORNAMENT_SCALE, MAX_ORNAMENT_SCALE),
        ornamentOverflowDp = if (ornamentOverflowDp.isNaN()) DEFAULT_ORNAMENT_OVERFLOW_DP else ornamentOverflowDp.coerceIn(MIN_ORNAMENT_OVERFLOW_DP, MAX_ORNAMENT_OVERFLOW_DP),
        ornamentAlpha = ornamentAlpha.coerceIn(MIN_ORNAMENT_ALPHA, MAX_ORNAMENT_ALPHA),
        spaceLabel = spaceLabel?.trim()?.take(MAX_SPACE_LABEL_LENGTH)?.ifEmpty { null },
        textStrokeColor = normalizeOptionalHex(textStrokeColor),
        textStrokeWidthDp = if (textStrokeWidthDp.isNaN()) 0f else textStrokeWidthDp.coerceIn(0f, MAX_TEXT_STROKE_DP),
        textShadowColor = normalizeOptionalHex(textShadowColor),
    )

    companion object {
        const val DEFAULT_CORNER_RADIUS_DP = 6
        const val MAX_CORNER_RADIUS_DP = 16
        const val MIN_BORDER_WIDTH_DP = 0.5f
        const val MAX_BORDER_WIDTH_DP = 2.0f
        const val DEFAULT_BORDER_WIDTH_DP = 1.0f
        const val DEFAULT_SIZE_PERCENT = 100
        const val MIN_HEIGHT_PERCENT = 80
        const val MAX_HEIGHT_PERCENT = 125
        const val MIN_TEXT_SIZE_PERCENT = 75
        const val MAX_TEXT_SIZE_PERCENT = 130
        const val SIZE_PERCENT_STEP = 5
        const val MIN_GAP_DP = 0
        const val MAX_GAP_DP = 8
        const val DEFAULT_ORNAMENT_SCALE = 0.46f
        const val MIN_ORNAMENT_SCALE = 0.20f
        const val MAX_ORNAMENT_SCALE = 0.90f
        const val DEFAULT_ORNAMENT_OVERFLOW_DP = 2.0f
        const val MIN_ORNAMENT_OVERFLOW_DP = -4.0f
        const val MAX_ORNAMENT_OVERFLOW_DP = 6.0f
        const val DEFAULT_ORNAMENT_ALPHA = 95
        const val MIN_ORNAMENT_ALPHA = 10
        const val MAX_ORNAMENT_ALPHA = 100
        const val MAX_SPACE_LABEL_LENGTH = 24
        const val MAX_TEXT_STROKE_DP = 2.5f
    }
}

@Serializable
data class ThemeColorsSpec(
    val text: String = "#FF202124",
    val functionText: String = "#FF202124",
    val hint: String = "#FF5F6368",
    val divider: String = "#FFC7CBD1",
    val popupBg: String = "#FFFFFFFF",
    val popupText: String = "#FF202124",
    val popupAccent: String = "#FF8AB4F8",
    val topBarBg: String = "#FFE8EAED",
    val topBarText: String = "#FF202124",
) {
    fun sanitized(defaults: ThemeColorsSpec): ThemeColorsSpec = copy(
        text = normalizeHex(text, defaults.text),
        functionText = normalizeHex(functionText, defaults.functionText),
        hint = normalizeHex(hint, defaults.hint),
        divider = normalizeHex(divider, defaults.divider),
        popupBg = normalizeHex(popupBg, defaults.popupBg),
        popupText = normalizeHex(popupText, defaults.popupText),
        popupAccent = normalizeHex(popupAccent, defaults.popupAccent),
        topBarBg = normalizeHex(topBarBg, defaults.topBarBg),
        topBarText = normalizeHex(topBarText, defaults.topBarText),
    )
}

sealed interface ThemeSpecParseResult {
    data class Success(val spec: ThemeSpec) : ThemeSpecParseResult
    data class UnsupportedVersion(val version: Int) : ThemeSpecParseResult
    data class InvalidJson(val reason: String) : ThemeSpecParseResult
}

/** Khớp 1-1 với file `theme.json` bên trong gói `.kbtheme` (formatVersion = 1). */
@Serializable
data class ThemeSpec(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val name: String = DEFAULT_NAME,
    val isDark: Boolean = false,
    val background: ThemeBackgroundSpec = ThemeBackgroundSpec(),
    val key: ThemeKeySpec = ThemeKeySpec(),
    val colors: ThemeColorsSpec = ThemeColorsSpec(),
    val font: String = ThemeFont.SYSTEM.id,
    val effect: KeyEffectType = KeyEffectType.NONE,
    val soundPack: String = SoundPack.SYSTEM.id,
) {
    fun sanitized(): ThemeSpec {
        val fallback = if (isDark) BuiltInThemes.DARK_SPEC else BuiltInThemes.LIGHT_SPEC
        val cleanName = name.trim().take(MAX_NAME_LENGTH).ifEmpty { DEFAULT_NAME }
        return copy(
            formatVersion = CURRENT_FORMAT_VERSION,
            name = cleanName,
            background = background.sanitized(fallback.background.color),
            key = key.sanitized(fallback.key),
            colors = colors.sanitized(fallback.colors),
            font = ThemeFont.fromId(font).id,
            effect = effect,
            soundPack = SoundPack.fromId(soundPack).id,
        )
    }

    fun encode(): String = json.encodeToString(sanitized())

    /** Mã hoá nguyên bản bản nháp đang sửa (không sanitize để giữ nguyên chuỗi đang gõ/chế độ chưa chọn ảnh). */
    fun encodeRaw(): String = json.encodeToString(this)

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
        const val DEFAULT_NAME = "Chủ đề mới"
        const val MAX_NAME_LENGTH = 40

        // ignoreUnknownKeys: để M4b thêm trường effect/soundPack vào theme.json v1 mà bản cũ không sập.
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
            prettyPrint = true
        }

        fun decodeRaw(raw: String): ThemeSpec? = try {
            json.decodeFromString<ThemeSpec>(raw)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        fun parse(raw: String): ThemeSpecParseResult {
            val decoded = try {
                json.decodeFromString<ThemeSpec>(raw)
            } catch (e: SerializationException) {
                return ThemeSpecParseResult.InvalidJson(e.message ?: "JSON không hợp lệ")
            } catch (e: IllegalArgumentException) {
                return ThemeSpecParseResult.InvalidJson(e.message ?: "Dữ liệu không hợp lệ")
            }
            if (decoded.formatVersion != CURRENT_FORMAT_VERSION) {
                return ThemeSpecParseResult.UnsupportedVersion(decoded.formatVersion)
            }
            return ThemeSpecParseResult.Success(decoded.sanitized())
        }
    }
}

private fun normalizeHex(value: String, fallback: String): String {
    val parsed = ThemeColor.parse(value) ?: ThemeColor.parse(fallback) ?: 0xFF000000.toInt()
    return ThemeColor.formatArgb(parsed)
}

private fun normalizeOptionalHex(value: String?): String? {
    val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val parsed = ThemeColor.parse(clean) ?: return null
    return ThemeColor.formatArgb(parsed)
}

internal fun isSafeSingleSegmentName(name: String): Boolean {
    // Tên tệp media theo SHA-256 dài tối đa ~69 ký tự (<64 hex>.webp), giới hạn 128 đủ an toàn dưới NAME_MAX.
    if (name.isBlank() || name.length > 128) return false
    if (name == "." || name == "..") return false
    if ('/' in name || '\\' in name || '\u0000' in name) return false
    return true
}
