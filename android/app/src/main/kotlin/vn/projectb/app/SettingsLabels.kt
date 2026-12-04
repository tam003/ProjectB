package vn.projectb.app

import kotlin.math.roundToInt
import vn.projectb.data.KeyboardSettings

internal const val LONG_PRESS_STEP_MS = 50

internal fun expiryLabel(minutes: Int): String = when {
    minutes == 0 -> "Không tự xoá"
    minutes % 1_440 == 0 -> "${minutes / 1_440} ngày"
    minutes % 60 == 0 -> "${minutes / 60} giờ"
    else -> "$minutes phút"
}

// Dấu phẩy thập phân như cách viết số của người Việt.
internal fun longPressLabel(ms: Int): String =
    "${(ms / 1000.0).toString().trimEnd('0').trimEnd('.').replace('.', ',')} giây"

internal fun snapLongPress(value: Float): Int =
    ((value / LONG_PRESS_STEP_MS).roundToInt() * LONG_PRESS_STEP_MS)
        .coerceIn(KeyboardSettings.MIN_LONG_PRESS_MS, KeyboardSettings.MAX_LONG_PRESS_MS)
