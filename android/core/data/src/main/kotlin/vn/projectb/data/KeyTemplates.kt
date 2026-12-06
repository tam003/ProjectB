package vn.projectb.data

import kotlin.math.abs

/**
 * Mẫu phím dựng sẵn trong trình chỉnh sửa chủ đề (lấy cảm hứng từ bố cục chọn nhanh kiểu phím phổ biến trên mobile).
 * Chỉ thay đổi hình khối, bo góc, độ mờ đục, viền và bóng — giữ nguyên bảng màu nền/chữ/phím mà người dùng đã chọn.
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
    /** Yêu cầu đường viền đủ nổi trên màu nền (cho mẫu `OUTLINE` / `UNDERLINE` không có nền phím đặc). */
    val needsVisibleBorder: Boolean = false,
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

        if (shape == KeyShape.GLASS) {
            return if (parsed != null && spec.key.borderEnabled && alpha >= 48) {
                currentHex
            } else if (spec.isDark) {
                "#66FFFFFF"
            } else {
                "#8CFFFFFF"
            }
        }
        if (needsVisibleBorder) {
            val readable = parsed != null && alpha >= 64 &&
                ThemeColor.contrastRatio(ThemeColor.blendOver(parsed, bg), bg) >= 1.8
            if (readable) return currentHex
            return if (spec.isDark) "#99FFFFFF" else "#73111318"
        }
        if (!spec.key.borderEnabled || parsed == null || alpha < 28) {
            return if (spec.isDark) "#FF262B35" else "#FFD8DCE3"
        }
        return currentHex
    }
}

object KeyTemplates {
    val ALL: List<KeyTemplate> = listOf(
        // Hàng 1: cơ bản & nổi 3D.
        KeyTemplate(
            id = "standard",
            name = "Tiêu chuẩn",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 6,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "soft_shadow",
            name = "Bóng nhẹ",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 7,
            opacity = 100,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = true,
        ),
        KeyTemplate(
            id = "sharp",
            name = "Vuông sắc",
            shape = KeyShape.ROUNDED,
            cornerRadiusDp = 2,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "keycap_3d",
            name = "Phím cơ 3D",
            shape = KeyShape.KEYCAP_3D,
            cornerRadiusDp = 6,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = true,
        ),
        // Hàng 2: bo tròn & hình khối.
        KeyTemplate(
            id = "pill",
            name = "Viên thuốc",
            shape = KeyShape.PILL,
            cornerRadiusDp = 16,
            opacity = 100,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = true,
        ),
        KeyTemplate(
            id = "circle",
            name = "Tròn mềm",
            shape = KeyShape.CIRCLE,
            cornerRadiusDp = 16,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "chamfer",
            name = "Vát góc",
            shape = KeyShape.CHAMFER,
            cornerRadiusDp = 7,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        KeyTemplate(
            id = "leaf",
            name = "Chiếc lá",
            shape = KeyShape.LEAF,
            cornerRadiusDp = 12,
            opacity = 100,
            borderEnabled = true,
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        // Hàng 3: trong suốt & tối giản (rất hợp khi dùng ảnh nền).
        KeyTemplate(
            id = "glass",
            name = "Kính mờ",
            shape = KeyShape.GLASS,
            cornerRadiusDp = 8,
            opacity = 45,
            borderEnabled = true,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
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
            id = "ghost",
            name = "Không khung",
            shape = KeyShape.GHOST,
            cornerRadiusDp = 8,
            opacity = 0,
            borderEnabled = false,
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
    )

    fun matching(key: ThemeKeySpec): KeyTemplate? = ALL.firstOrNull { it.matches(key) }
}
