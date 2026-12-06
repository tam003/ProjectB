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

enum class ThemeFont(val id: String, val displayName: String, val assetPath: String?) {
    SYSTEM("system", "Mặc định hệ thống", null),
    BE_VIETNAM("be_vietnam", "Be Vietnam Pro", "fonts/BeVietnamPro-Medium.ttf"),
    NUNITO("nunito", "Nunito", "fonts/Nunito-Medium.ttf"),
    LORA("lora", "Lora", "fonts/Lora-Medium.ttf"),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "fonts/JetBrainsMono-Medium.ttf"),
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
    )

    companion object {
        const val DEFAULT_CORNER_RADIUS_DP = 6
        const val MAX_CORNER_RADIUS_DP = 16
        const val MIN_BORDER_WIDTH_DP = 0.5f
        const val MAX_BORDER_WIDTH_DP = 2.0f
        const val DEFAULT_BORDER_WIDTH_DP = 1.0f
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

internal fun isSafeSingleSegmentName(name: String): Boolean {
    // Tên tệp media theo SHA-256 dài tối đa ~69 ký tự (<64 hex>.webp), giới hạn 128 đủ an toàn dưới NAME_MAX.
    if (name.isBlank() || name.length > 128) return false
    if (name == "." || name == "..") return false
    if ('/' in name || '\\' in name || '\u0000' in name) return false
    return true
}
