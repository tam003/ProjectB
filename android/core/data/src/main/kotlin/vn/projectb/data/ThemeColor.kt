package vn.projectb.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Hàm thuần xử lý màu ARGB/HEX/HSV và độ tương phản; chạy trên JVM không cần android.graphics.Color. */
object ThemeColor {
    fun parse(hex: String): Int? {
        val trimmed = hex.trim()
        if (!trimmed.startsWith("#")) return null
        val digits = trimmed.substring(1)
        if (digits.length != 6 && digits.length != 8) return null
        // Kiểm tra từng ký tự hex ASCII trước vì toLongOrNull(16) chấp nhận dấu '+'/'-' ở đầu chuỗi.
        if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val value = digits.toLongOrNull(16) ?: return null
        return when (digits.length) {
            6 -> (0xFF000000L or value).toInt()
            8 -> value.toInt()
            else -> null
        }
    }

    fun parseOrDefault(hex: String, fallback: Int): Int = parse(hex) ?: fallback

    fun formatArgb(color: Int): String = "#%08X".format(color)

    fun formatRgb(color: Int): String = "#%06X".format(color and 0x00FFFFFF)

    fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    fun withAlpha(color: Int, alpha: Int): Int =
        ((alpha.coerceIn(0, 255)) shl 24) or (color and 0x00FFFFFF)

    fun withOpacityPercent(color: Int, opacityPercent: Int): Int {
        val a = (opacityPercent.coerceIn(0, 100) * 255f / 100f).roundToInt()
        return withAlpha(color, a)
    }

    /** Pha màu [fg] có alpha lên trên nền đặc [bg] để tính độ tương phản thực tế của phím bán trong suốt. */
    fun blendOver(fg: Int, bg: Int): Int {
        val a = alpha(fg) / 255.0
        val inv = 1.0 - a
        val r = (((fg shr 16) and 0xFF) * a + ((bg shr 16) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val g = (((fg shr 8) and 0xFF) * a + ((bg shr 8) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val b = ((fg and 0xFF) * a + (bg and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun rgbToHsv(color: Int): FloatArray {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        val h = when {
            delta == 0f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val s = if (cMax == 0f) 0f else delta / cMax
        return floatArrayOf(h, s, cMax)
    }

    fun hsvToArgb(h: Float, s: Float, v: Float, alpha: Int = 255): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val value = v.coerceIn(0f, 1f)
        val c = value * sat
        val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
        val m = value - c
        val (r1, g1, b1) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (alpha.coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Tỉ lệ tương phản WCAG 2.1 trong khoảng [1.0, 21.0]. */
    fun contrastRatio(fg: Int, bg: Int): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val light = max(l1, l2)
        val dark = min(l1, l2)
        return (light + 0.05) / (dark + 0.05)
    }

    fun isDark(color: Int): Boolean = relativeLuminance(color) < 0.22

    private fun relativeLuminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((color shr 16) and 0xFF)
        val g = channel((color shr 8) and 0xFF)
        val b = channel(color and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
