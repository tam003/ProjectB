package vn.projectb.data

import kotlin.math.abs

/**
 * Mẫu phím dựng sẵn trong trình chỉnh sửa chủ đề (theo phong cách nền mờ bán trong suốt quen thuộc trên bàn phím di động).
 * Chỉ thay đổi hình khối, bo góc, độ mờ đục, viền và bóng — giữ nguyên bảng màu nền/chữ/phím người dùng đã chọn.
 */
data class KeyTemplate(
    val id: String,
    val name: String,
    val shape: KeyShape,
    val cornerRadiusDp: Int,
    val opacity: Int,
    val borderEnabled: Boolean,
    val borderWidthDp: Float,
    val shadowEnabled: Boolean,
    /** Yêu cầu đường viền đủ nổi trên màu nền (cho mẫu `OUTLINE`, `UNDERLINE`, `CORNER_BRACKET`, `DOUBLE_BORDER`, `TYPEWRITER`). */
    val needsVisibleBorder: Boolean = false,
    /** Dùng màu nhấn chủ đề làm màu viền phát sáng (cho mẫu `NEON`). */
    val useAccentBorder: Boolean = false,
    /** Thuộc nhóm mẫu phổ biến hiển thị sẵn (các mẫu còn lại mở qua nút "Xem thêm"). */
    val popular: Boolean = false,
) {
    fun matches(key: ThemeKeySpec): Boolean =
        key.shape == shape &&
            key.cornerRadiusDp == cornerRadiusDp &&
            key.opacity == opacity &&
            key.borderEnabled == borderEnabled &&
            key.shadowEnabled == shadowEnabled &&
            (!borderEnabled || abs(key.borderWidthDp - borderWidthDp) < 0.05f)

    fun applyTo(spec: ThemeSpec): ThemeSpec {
        val current = spec.key
        val nextBorderColor = resolveBorderColor(spec)
        return spec.copy(
            key = current.copy(
                shape = shape,
                cornerRadiusDp = cornerRadiusDp,
                opacity = opacity,
                borderEnabled = borderEnabled,
                borderWidthDp = borderWidthDp,
                borderColor = nextBorderColor,
                shadowEnabled = shadowEnabled,
            ),
        )
    }

    private fun resolveBorderColor(spec: ThemeSpec): String {
        val currentHex = spec.key.borderColor
        if (!borderEnabled) return currentHex
        val parsed = ThemeColor.parse(currentHex)
        val alpha = parsed?.let(ThemeColor::alpha) ?: 0
        val bg = ThemeColor.parse(spec.background.color)
            ?: if (spec.isDark) 0xFF0C0D10.toInt() else 0xFFF1F2F5.toInt()

        if (useAccentBorder) {
            val accent = ThemeColor.parse(spec.key.accentColor)
            if (accent != null) {
                return ThemeColor.formatArgb((0xE6 shl 24) or (accent and 0x00FFFFFF))
            }
            return if (spec.isDark) "#E64D94FF" else "#E60F62FE"
        }
        if (shape == KeyShape.GLASS) {
            if (spec.isDark) {
                return if (parsed != null && spec.key.borderEnabled && alpha in 48..160) currentHex else "#59FFFFFF"
            }
            return if (spec.background.type == ThemeBackgroundType.SOLID) "#B3CFD5DF" else "#A6FFFFFF"
        }
        if (needsVisibleBorder) {
            val readable = parsed != null && alpha >= 64 &&
                ThemeColor.contrastRatio(ThemeColor.blendOver(parsed, bg), bg) >= 1.8
            if (readable) return currentHex
            return if (spec.isDark) "#99FFFFFF" else "#73111318"
        }
        if (!spec.key.borderEnabled || parsed == null || alpha < 28) {
            return if (spec.isDark) "#59FFFFFF" else "#99C9CFD9"
        }
        return currentHex
    }
}

object KeyTemplates {
    /** Độ mờ đục mặc định kiểu nền mờ bán trong suốt khi tạo chủ đề mới hoặc chọn ảnh nền. */
    const val DEFAULT_FROSTED_OPACITY = 55

    /** 8 mẫu phím phổ biến nhất hiển thị mặc định (lưới 4×2 gọn gàng, ưu tiên nền mờ). */
    val POPULAR: List<KeyTemplate> = listOf(
        KeyTemplate(
            id = "frosted",
            name = "Nền mờ",
            shape = KeyShape.GLASS,
            cornerRadiusDp = 6,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "rounded",
            name = "Bo góc",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 6,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "soft_shadow",
            name = "Bóng nhẹ",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 8,
            opacity = 68,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = true,
            popular = true,
        ),
        KeyTemplate(
            id = "keycap_3d",
            name = "Phím cơ 3D",
            shape = KeyShape.KEYCAP_3D,
            cornerRadiusDp = 6,
            opacity = 72,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = true,
            popular = true,
        ),
        KeyTemplate(
            id = "pill",
            name = "Viên thuốc",
            shape = KeyShape.PILL,
            cornerRadiusDp = 16,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "circle",
            name = "Tròn mềm",
            shape = KeyShape.CIRCLE,
            cornerRadiusDp = 16,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "outline",
            name = "Viền rỗng",
            shape = KeyShape.OUTLINE,
            cornerRadiusDp = 8,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = false,
            needsVisibleBorder = true,
            popular = true,
        ),
        KeyTemplate(
            id = "ghost",
            name = "Không khung",
            shape = KeyShape.GHOST,
            cornerRadiusDp = 8,
            opacity = 0,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            popular = true,
        ),
    )

    /** 16 mẫu mở rộng (4×4) đầy đủ các kiểu viền, cổ điển, hình khối và dễ thương. */
    val EXTRA: List<KeyTemplate> = listOf(
        // Cơ bản & tối giản.
        KeyTemplate(
            id = "sharp",
            name = "Vuông sắc",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 2,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "squircle",
            name = "Siêu bo",
            shape = KeyShape.SQUIRCLE,
            cornerRadiusDp = 10,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "underline",
            name = "Gạch chân",
            shape = KeyShape.UNDERLINE,
            cornerRadiusDp = 4,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.5f,
            shadowEnabled = false,
            needsVisibleBorder = true,
        ),
        KeyTemplate(
            id = "corner_bracket",
            name = "Khung góc",
            shape = KeyShape.CORNER_BRACKET,
            cornerRadiusDp = 4,
            opacity = 30,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = false,
            needsVisibleBorder = true,
        ),
        // Viền & phong cách.
        KeyTemplate(
            id = "double_border",
            name = "Viền đôi",
            shape = KeyShape.DOUBLE_BORDER,
            cornerRadiusDp = 6,
            opacity = 55,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            needsVisibleBorder = true,
        ),
        KeyTemplate(
            id = "neon",
            name = "Viền Neon",
            shape = KeyShape.NEON,
            cornerRadiusDp = 8,
            opacity = 38,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = false,
            useAccentBorder = true,
        ),
        KeyTemplate(
            id = "typewriter",
            name = "Đánh chữ",
            shape = KeyShape.TYPEWRITER,
            cornerRadiusDp = 16,
            opacity = 70,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = true,
            needsVisibleBorder = true,
        ),
        KeyTemplate(
            id = "solid",
            name = "Phẳng đặc",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 6,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        // Hình khối.
        KeyTemplate(
            id = "chamfer",
            name = "Vát góc",
            shape = KeyShape.CHAMFER,
            cornerRadiusDp = 7,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "hexagon",
            name = "Lục giác",
            shape = KeyShape.HEXAGON,
            cornerRadiusDp = 6,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "diamond",
            name = "Kim cương",
            shape = KeyShape.DIAMOND,
            cornerRadiusDp = 6,
            opacity = 58,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "arch",
            name = "Vòm cửa",
            shape = KeyShape.ARCH,
            cornerRadiusDp = 14,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        // Dễ thương & tự nhiên.
        KeyTemplate(
            id = "leaf",
            name = "Chiếc lá",
            shape = KeyShape.LEAF,
            cornerRadiusDp = 12,
            opacity = 60,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "cloud",
            name = "Đám mây",
            shape = KeyShape.CLOUD,
            cornerRadiusDp = 12,
            opacity = 62,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "cat_ear",
            name = "Tai mèo",
            shape = KeyShape.CAT_EAR,
            cornerRadiusDp = 10,
            opacity = 62,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "heart",
            name = "Trái tim",
            shape = KeyShape.HEART,
            cornerRadiusDp = 12,
            opacity = 62,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
    )

    val DEFAULT: KeyTemplate = POPULAR.first()

    val ALL: List<KeyTemplate> = POPULAR + EXTRA

    fun matching(key: ThemeKeySpec): KeyTemplate? = ALL.firstOrNull { it.matches(key) }

    fun isInExtra(key: ThemeKeySpec): Boolean {
        val exact = matching(key)
        if (exact != null) return !exact.popular
        return EXTRA.any { it.shape != KeyShape.ROUNDED && it.shape == key.shape }
    }

    /** Bản nháp mặc định khi bấm tạo chủ đề mới: dùng kiểu phím nền mờ thay vì nền đặc 100%. */
    fun newThemeDraft(base: ThemeSpec = BuiltInThemes.LIGHT_SPEC): ThemeSpec =
        DEFAULT.applyTo(base.copy(name = ThemeSpec.DEFAULT_NAME))

    /**
     * Khi người dùng gắn ảnh nền mới vào chủ đề đang để phím đặc (`opacity >= 95%`),
     * tự động chuyển sang nền mờ để ảnh nền hiển thị hài hoà mà vẫn giữ hình dạng đặc biệt đã chọn.
     */
    fun applyFrostedDefaultForImage(spec: ThemeSpec): ThemeSpec {
        val k = spec.key
        if (k.opacity < 95 || k.shape == KeyShape.OUTLINE || k.shape == KeyShape.UNDERLINE || k.shape == KeyShape.GHOST) {
            return spec
        }
        if (k.shape == KeyShape.ROUNDED || k.shape == KeyShape.GLASS) {
            return DEFAULT.applyTo(spec)
        }
        val frostedBorder = if (spec.isDark) "#59FFFFFF" else "#A6FFFFFF"
        return spec.copy(
            key = k.copy(
                opacity = DEFAULT_FROSTED_OPACITY,
                borderEnabled = true,
                borderColor = if (k.borderEnabled) k.borderColor else frostedBorder,
            ),
        )
    }
}
