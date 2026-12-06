package vn.projectb.app

import kotlin.math.roundToLong
import vn.projectb.data.AppThemeMode
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaImporter
import vn.projectb.data.OneHanded
import vn.projectb.data.SoundPack
import vn.projectb.vietnamese.InputMethod

/** Dòng chữ xám dưới mỗi mục ở trang Cài đặt: cho biết đang chọn gì mà không phải mở mục ra. */
internal object SettingsSummaries {
    fun layout(s: KeyboardSettings): String =
        "Chiều cao ${s.keyboardHeightPercent}%, một tay: ${oneHandedLabel(s.oneHanded).lowercase()}"

    fun keys(s: KeyboardSettings): String = sentence(
        buildList {
            if (s.numberRowShown) add("hàng số")
            if (s.showKeyHints) add("ký tự ở góc phím")
            add("nhấn giữ ${longPressLabel(s.longPressMs)}")
        },
    )

    fun feedback(s: KeyboardSettings): String {
        val sound = when {
            !s.soundEnabled -> "tắt"
            s.soundPack == KeyboardSettings.THEME_FOLLOW -> "theo chủ đề"
            else -> SoundPack.fromId(s.soundPack).displayName
        }
        return "Rung: ${onOff(s.hapticsEnabled)} · Âm: $sound"
    }

    fun inputMethod(s: KeyboardSettings): String = "${methodName(s.inputMethod)} · tiếng Việt ${onOff(s.vietnameseEnabled)}"

    fun suggestions(s: KeyboardSettings): String {
        val on = buildList {
            if (s.suggestionsEnabled) add("gợi ý")
            if (s.autocorrectEnabled) add("tự sửa")
            if (s.learningEnabled) add("học từ")
        }
        return if (on.isEmpty()) "Tắt" else sentence(on)
    }

    fun shortcuts(enabled: Boolean, count: Int): String = if (enabled) "$count mục" else "Tắt"

    fun clipboard(s: KeyboardSettings): String {
        if (!s.clipboardEnabled) return "Tắt"
        val expiry = if (s.clipboardExpiryMinutes == 0) "không tự xoá" else "tự xoá sau ${expiryLabel(s.clipboardExpiryMinutes)}"
        return "${s.clipboardMaxItems} mục, $expiry"
    }

    fun media(count: Int): String = if (count == 0) "Chưa có mục nào" else "$count mục"

    /** Định dạng dung lượng theo thói quen dấu phẩy thập phân tiếng Việt (vd. "0 B", "12 KB", "2,4 MB"). */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe < 1024L) return "$safe B"
        val kb = safe / 1024.0
        if (kb < 1023.5) {
            return if (kb < 10.0) {
                val tenths = (kb * 10.0).roundToLong()
                if (tenths >= 100L) "10 KB" else "${formatTenths(tenths)} KB"
            } else {
                "${kb.roundToLong()} KB"
            }
        }
        val mb = kb / 1024.0
        if (mb < 1023.95) {
            return "${formatTenths((mb * 10.0).roundToLong())} MB"
        }
        val gb = mb / 1024.0
        return "${formatTenths((gb * 10.0).roundToLong())} GB"
    }

    private fun formatTenths(tenths: Long): String {
        val whole = tenths / 10L
        val frac = tenths % 10L
        return if (frac == 0L) "$whole" else "$whole,$frac"
    }

    fun importResult(r: MediaImporter.Result): String {
        val reasons = buildList {
            if (r.tooLarge > 0) add("quá lớn")
            if (r.unreadable > 0) add("không đọc được")
        }
        return buildList {
            add("Đã thêm ${r.added}")
            if (r.duplicates > 0) add("${r.duplicates} ảnh đã có trong kho")
            val skipped = r.tooLarge + r.unreadable
            if (skipped > 0) add("bỏ qua $skipped (${reasons.joinToString(", ")})")
        }.joinToString(", ")
    }

    fun oneHandedLabel(mode: OneHanded): String = when (mode) {
        OneHanded.OFF -> "Tắt"
        OneHanded.LEFT -> "Trái"
        OneHanded.RIGHT -> "Phải"
    }

    fun methodName(method: InputMethod): String = when (method) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    fun appThemeMode(mode: AppThemeMode): String = when (mode) {
        AppThemeMode.SYSTEM -> "Theo hệ thống"
        AppThemeMode.LIGHT -> "Sáng"
        AppThemeMode.DARK -> "Tối"
    }

    private fun onOff(on: Boolean) = if (on) "bật" else "tắt"

    private fun sentence(parts: List<String>) = parts.joinToString(", ").replaceFirstChar { it.uppercase() }
}
