package vn.projectb.data

import kotlin.math.abs

/** Chế độ hỗ trợ viền phím của từng [KeyShape] khớp trực tiếp với logic vẽ của `KeyShapeDrawer`. */
enum class KeyBorderMode {
    /** Có thể bật/tắt viền tự do. */
    OPTIONAL,
    /** Viền/nét gạch là thành phần bắt buộc của hình dạng (luôn vẽ, chỉ chỉnh màu và độ dày). */
    REQUIRED,
    /** Không vẽ viền ở trạng thái thường. */
    NONE,
}

/** Khai báo các tham số có tác dụng thị giác thực tế trên từng [KeyShape] để trình sửa chủ đề khoá/ẩn đúng mục. */
data class KeyShapeCapabilities(
    val opacity: Boolean = true,
    val cornerRadius: Boolean = true,
    val cornerRadiusLabel: String = "Bo góc phím",
    val cornerRadiusRange: IntRange = 0..ThemeKeySpec.MAX_CORNER_RADIUS_DP,
    /** Bo góc chỉ thấy khi có nền phím (`opacity > 0`), ví dụ `CORNER_BRACKET`. */
    val cornerRadiusRequiresOpacity: Boolean = false,
    val shadow: Boolean = true,
    /** Bóng đáy chỉ vẽ khi `opacity > 0` (trừ `BEVEL_RIM` luôn vẽ bóng dưới khung viền nổi). */
    val shadowRequiresOpacity: Boolean = true,
    val border: KeyBorderMode = KeyBorderMode.OPTIONAL,
    val borderColorLabel: String = "Màu viền phím",
    val borderWidthLabel: String = "Độ dày viền",
    /** Có sử dụng `fillColor` / `functionFillColor` cho nền phím thường hay không (false với phím không nền hoặc nền khói tối cố định). */
    val keyFillColors: Boolean = true,
)

/** Trả về bộ tham số chỉnh sửa khả dụng cho hình dạng phím này. */
fun KeyShape.capabilities(): KeyShapeCapabilities = when (this) {
    KeyShape.ROUNDED,
    KeyShape.KEYCAP_3D,
    KeyShape.GRADIENT_DEPTH,
    KeyShape.SQUIRCLE -> KeyShapeCapabilities()

    KeyShape.CHAMFER -> KeyShapeCapabilities(
        cornerRadiusLabel = "Độ vát góc",
        cornerRadiusRange = 4..ThemeKeySpec.MAX_CORNER_RADIUS_DP,
    )

    KeyShape.GLASS -> KeyShapeCapabilities(
        border = KeyBorderMode.REQUIRED,
    )

    KeyShape.SMOKE -> KeyShapeCapabilities(
        keyFillColors = false,
    )

    KeyShape.GLOSSY_GLASS -> KeyShapeCapabilities(
        border = KeyBorderMode.REQUIRED,
        keyFillColors = false,
    )

    KeyShape.BEVEL_RIM -> KeyShapeCapabilities(
        shadowRequiresOpacity = false,
        border = KeyBorderMode.REQUIRED,
        keyFillColors = false,
    )

    KeyShape.DOUBLE_BORDER -> KeyShapeCapabilities(
        border = KeyBorderMode.REQUIRED,
    )

    KeyShape.NEON -> KeyShapeCapabilities(
        shadow = false,
        border = KeyBorderMode.REQUIRED,
    )

    KeyShape.CORNER_BRACKET -> KeyShapeCapabilities(
        cornerRadiusRange = 0..6,
        cornerRadiusRequiresOpacity = true,
        shadow = false,
        border = KeyBorderMode.REQUIRED,
    )

    KeyShape.PILL,
    KeyShape.CIRCLE,
    KeyShape.LEAF,
    KeyShape.ARCH,
    KeyShape.CLOUD,
    KeyShape.CAT_EAR,
    KeyShape.HEART -> KeyShapeCapabilities(
        cornerRadius = false,
    )

    KeyShape.TYPEWRITER -> KeyShapeCapabilities(
        cornerRadius = false,
        border = KeyBorderMode.REQUIRED,
    )

    KeyShape.OUTLINE -> KeyShapeCapabilities(
        opacity = false,
        shadow = false,
        border = KeyBorderMode.REQUIRED,
        keyFillColors = false,
    )

    KeyShape.UNDERLINE -> KeyShapeCapabilities(
        opacity = false,
        cornerRadius = false,
        shadow = false,
        border = KeyBorderMode.REQUIRED,
        borderColorLabel = "Màu gạch chân",
        borderWidthLabel = "Độ dày gạch chân",
        keyFillColors = false,
    )

    KeyShape.GHOST -> KeyShapeCapabilities(
        opacity = false,
        cornerRadius = false,
        shadow = false,
        border = KeyBorderMode.NONE,
        keyFillColors = false,
    )
}

/**
 * Mẫu phím dựng sẵn trong trình chỉnh sửa chủ đề, mặc định nền mờ bán trong suốt `30%`.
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
    /** Dùng viền sáng kiểu kính mờ (tự chuyển đậm nhẹ trên nền đơn sáng để không chìm). */
    val frostedBorder: Boolean = false,
    /** Dùng màu nhấn chủ đề làm màu viền phát sáng (cho mẫu `NEON`). */
    val useAccentBorder: Boolean = false,
    /** Thuộc nhóm mẫu phổ biến hiển thị mặc định (các mẫu còn lại mở qua nút "Xem thêm"). */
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
        if (shape == KeyShape.BEVEL_RIM) {
            if (parsed != null && spec.key.borderEnabled && alpha >= 140 &&
                currentHex.uppercase() !in setOf("#FFD8DCE3", "#FF262B35", "#B3B9C2D0", "#8CFFFFFF", "#AAFFFFFF")
            ) {
                return currentHex
            }
            return when {
                spec.background.type == ThemeBackgroundType.SOLID && !spec.isDark -> "#C4A88B4A"
                else -> "#C4D6B25E"
            }
        }
        if (frostedBorder || shape == KeyShape.GLASS || shape == KeyShape.GRADIENT_DEPTH || shape == KeyShape.GLOSSY_GLASS) {
            if (spec.background.type == ThemeBackgroundType.SOLID && !spec.isDark) {
                return "#B3B9C2D0"
            }
            return if (shape == KeyShape.GRADIENT_DEPTH) "#AAFFFFFF" else "#80FFFFFF"
        }
        if (needsVisibleBorder) {
            val readable = parsed != null && alpha >= 64 &&
                ThemeColor.contrastRatio(ThemeColor.blendOver(parsed, bg), bg) >= 1.8
            if (readable) return currentHex
            return if (spec.isDark) "#99FFFFFF" else "#73111318"
        }
        if (!spec.key.borderEnabled || parsed == null || alpha < 28) {
            return if (spec.isDark) "#73FFFFFF" else "#99B8C0CE"
        }
        return currentHex
    }
}

object KeyTemplates {
    /** Độ mờ đục mặc định 30% khi chọn mẫu phím, tạo chủ đề mới hoặc gắn ảnh nền. */
    const val DEFAULT_FROSTED_OPACITY = 30

    /**
     * 12 mẫu phím phổ biến (lưới 4×3): gồm đủ 9 mẫu mờ/kính/viền nổi quen thuộc
     * (bỏ mẫu oval bo tròn dọc viền trắng thứ 3) + 3 mẫu cơ bản (Phím cơ 3D, Viền rỗng, Phẳng đặc).
     */
    val POPULAR: List<KeyTemplate> = listOf(
        // Hàng 1: Nền mờ viền mảnh, Chuyển sắc dọc, Không khung, Mờ phẳng không viền.
        KeyTemplate(
            id = "frosted",
            name = "Nền mờ",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 4,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            frostedBorder = true,
            popular = true,
        ),
        KeyTemplate(
            id = "gradient_depth",
            name = "Chuyển sắc",
            shape = KeyShape.GRADIENT_DEPTH,
            cornerRadiusDp = 4,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            frostedBorder = true,
            popular = true,
        ),
        KeyTemplate(
            id = "ghost",
            name = "Không khung",
            shape = KeyShape.GHOST,
            cornerRadiusDp = 4,
            opacity = 0,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "frosted_flat",
            name = "Mờ phẳng",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 4,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            popular = true,
        ),
        // Hàng 2: Khói mờ tối, Sương mờ kính nhẹ, Kính bóng chéo 45°, Mờ có bóng đáy.
        KeyTemplate(
            id = "smoke",
            name = "Khói mờ",
            shape = KeyShape.SMOKE,
            cornerRadiusDp = 4,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
            popular = true,
        ),
        KeyTemplate(
            id = "satin_glass",
            name = "Sương mờ",
            shape = KeyShape.GLASS,
            cornerRadiusDp = 6,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
            popular = true,
        ),
        KeyTemplate(
            id = "glossy_glass",
            name = "Kính chéo",
            shape = KeyShape.GLOSSY_GLASS,
            cornerRadiusDp = 6,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = true,
            frostedBorder = true,
            popular = true,
        ),
        KeyTemplate(
            id = "soft_shadow",
            name = "Bóng nhẹ",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 4,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = true,
            popular = true,
        ),
        // Hàng 3: Viền vát nổi 3D (khung pha lê/kim loại) + 3 kiểu phổ biến hay dùng.
        KeyTemplate(
            id = "bevel_rim",
            name = "Viền nổi 3D",
            shape = KeyShape.BEVEL_RIM,
            cornerRadiusDp = 10,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = true,
            popular = true,
        ),
        KeyTemplate(
            id = "keycap_3d",
            name = "Phím cơ 3D",
            shape = KeyShape.KEYCAP_3D,
            cornerRadiusDp = 6,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = true,
            popular = true,
        ),
        KeyTemplate(
            id = "outline",
            name = "Viền rỗng",
            shape = KeyShape.OUTLINE,
            cornerRadiusDp = 7,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = false,
            needsVisibleBorder = true,
            popular = true,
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
            popular = true,
        ),
    )

    /** 15 mẫu mở rộng (đã lược bỏ Kim cương và Lục giác), giữ độ mờ mặc định 30%. */
    val EXTRA: List<KeyTemplate> = listOf(
        KeyTemplate(
            id = "sharp",
            name = "Vuông sắc",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 2,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "squircle",
            name = "Siêu bo",
            shape = KeyShape.SQUIRCLE,
            cornerRadiusDp = 10,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "circle",
            name = "Tròn mềm",
            shape = KeyShape.CIRCLE,
            cornerRadiusDp = 16,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "pill",
            name = "Viên thuốc",
            shape = KeyShape.PILL,
            cornerRadiusDp = 16,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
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
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = false,
            needsVisibleBorder = true,
        ),
        KeyTemplate(
            id = "double_border",
            name = "Viền đôi",
            shape = KeyShape.DOUBLE_BORDER,
            cornerRadiusDp = 6,
            opacity = DEFAULT_FROSTED_OPACITY,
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
            opacity = DEFAULT_FROSTED_OPACITY,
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
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 1.25f,
            shadowEnabled = true,
            needsVisibleBorder = true,
        ),
        KeyTemplate(
            id = "chamfer",
            name = "Vát góc",
            shape = KeyShape.CHAMFER,
            cornerRadiusDp = 7,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "arch",
            name = "Vòm cửa",
            shape = KeyShape.ARCH,
            cornerRadiusDp = 14,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "leaf",
            name = "Chiếc lá",
            shape = KeyShape.LEAF,
            cornerRadiusDp = 12,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "cloud",
            name = "Đám mây",
            shape = KeyShape.CLOUD,
            cornerRadiusDp = 12,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "cat_ear",
            name = "Tai mèo",
            shape = KeyShape.CAT_EAR,
            cornerRadiusDp = 10,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
        ),
        KeyTemplate(
            id = "heart",
            name = "Trái tim",
            shape = KeyShape.HEART,
            cornerRadiusDp = 12,
            opacity = DEFAULT_FROSTED_OPACITY,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            frostedBorder = true,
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

    /** Bản nháp mặc định khi tạo chủ đề mới: dùng mẫu `Nền mờ` (`opacity = 30%`). */
    fun newThemeDraft(base: ThemeSpec = BuiltInThemes.LIGHT_SPEC): ThemeSpec =
        DEFAULT.applyTo(base.copy(name = ThemeSpec.DEFAULT_NAME))

    /**
     * Khi người dùng gắn ảnh nền mới vào chủ đề đang để phím đặc (`opacity >= 95%`),
     * tự động chuyển về nền mờ `30%` mà vẫn giữ nguyên hình dạng đặc biệt đã chọn.
     */
    fun applyFrostedDefaultForImage(spec: ThemeSpec): ThemeSpec {
        val k = spec.key
        if (k.opacity < 95 || k.shape == KeyShape.OUTLINE || k.shape == KeyShape.UNDERLINE || k.shape == KeyShape.GHOST) {
            return spec
        }
        if (k.shape == KeyShape.ROUNDED) {
            return DEFAULT.applyTo(spec)
        }
        val frostedBorder = "#8CFFFFFF"
        return spec.copy(
            key = k.copy(
                opacity = DEFAULT_FROSTED_OPACITY,
                borderEnabled = true,
                borderColor = if (k.borderEnabled) k.borderColor else frostedBorder,
            ),
        )
    }
}
