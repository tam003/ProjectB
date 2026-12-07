package vn.projectb.keyboard.media

import vn.projectb.data.MediaKind

sealed interface SendPlan {
    /**
     * Gửi bằng commitContent với [mime].
     * [convertToPng]: đổi WebP tĩnh sang PNG; [fitSquare512]: căn khung vuông 512×512 WebP nền trong suốt cho WhatsApp;
     * [convertToGif]: đổi WebP động sang `GIF89a` để giữ chuyển động trên Messenger/Telegram.
     */
    data class Commit(
        val mime: String,
        val convertToPng: Boolean,
        val fitSquare512: Boolean = false,
        val convertToGif: Boolean = false,
    ) : SendPlan

    /** Ô nhập không nhận loại ảnh này: mở bảng chia sẻ. */
    data object Share : SendPlan
}

/** Chọn cách gửi theo danh sách MIME ô nhập nhận (`EditorInfo.contentMimeTypes`, spec §4.2 & M6 §1.3). */
object MediaSendPlan {
    const val GIF = "image/gif"
    const val PNG = "image/png"
    const val WA_STICKER = "image/webp.wasticker"
    private const val WEBP = "image/webp"

    fun choose(mime: String, kind: MediaKind, accepted: List<String>): SendPlan = when {
        // WhatsApp chỉ nhận sticker tĩnh thật khi ô nhập khai báo đích danh image/webp.wasticker (không ăn theo wildcard image/*).
        kind == MediaKind.STICKER && mime.equals(WEBP, ignoreCase = true) && acceptsExact(accepted, WA_STICKER) ->
            SendPlan.Commit(WA_STICKER, convertToPng = false, fitSquare512 = true)
        // Messenger hạ WebP động thành JPEG tĩnh còn Telegram biến thành sticker WebP tĩnh: luôn ưu tiên đổi sang GIF khi ô nhập hỗ trợ.
        kind == MediaKind.GIF && mime.equals(WEBP, ignoreCase = true) && accepts(accepted, GIF) ->
            SendPlan.Commit(GIF, convertToPng = false, fitSquare512 = false, convertToGif = true)
        accepts(accepted, mime) -> SendPlan.Commit(mime, convertToPng = false, fitSquare512 = false)
        // WebP động đổi sang PNG sẽ mất chuyển động: thà mở chia sẻ để gửi đúng ảnh.
        mime.equals(WEBP, ignoreCase = true) && kind == MediaKind.STICKER && accepts(accepted, PNG) ->
            SendPlan.Commit(PNG, convertToPng = true, fitSquare512 = false)
        else -> SendPlan.Share
    }

    private fun accepts(accepted: List<String>, mime: String) = accepted.any { matches(it, mime) }

    private fun acceptsExact(accepted: List<String>, mime: String) = accepted.any { matchesExact(it, mime) }

    // Tự so khớp thay vì ClipDescription.compareMimeTypes để hàm này chạy được trong test JVM thuần.
    internal fun matches(pattern: String, mime: String): Boolean {
        val (patternType, patternSub) = split(pattern) ?: return false
        val (type, sub) = split(mime) ?: return false
        return (patternType == "*" || patternType == type) && (patternSub == "*" || patternSub == sub)
    }

    // So khớp đúng loại/phân loại không chấp nhận wildcard để tránh gửi image/webp.wasticker cho app chỉ khai báo image/* hoặc */*.
    internal fun matchesExact(pattern: String, mime: String): Boolean {
        val (patternType, patternSub) = split(pattern) ?: return false
        val (type, sub) = split(mime) ?: return false
        return patternType == type && patternSub == sub
    }

    private fun split(mime: String): Pair<String, String>? {
        // Bỏ tham số sau ';' (nếu có) và khoảng trắng thừa để so khớp type/subtype sạch.
        val parts = mime.substringBefore(';').trim().lowercase().split('/')
        return if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) parts[0] to parts[1] else null
    }
}
