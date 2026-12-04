package vn.projectb.keyboard.media

import vn.projectb.data.MediaKind

sealed interface SendPlan {
    /** Gửi bằng commitContent với [mime]; [convertToPng]: phải đổi WebP tĩnh sang PNG trước. */
    data class Commit(val mime: String, val convertToPng: Boolean) : SendPlan

    /** Ô nhập không nhận loại ảnh này: mở bảng chia sẻ. */
    data object Share : SendPlan
}

/** Chọn cách gửi theo danh sách MIME ô nhập nhận (`EditorInfo.contentMimeTypes`, spec §4.2). */
object MediaSendPlan {
    const val PNG = "image/png"
    private const val WEBP = "image/webp"

    fun choose(mime: String, kind: MediaKind, accepted: List<String>): SendPlan = when {
        accepts(accepted, mime) -> SendPlan.Commit(mime, convertToPng = false)
        // WebP động đổi sang PNG sẽ mất chuyển động: thà mở chia sẻ để gửi đúng ảnh.
        mime.equals(WEBP, ignoreCase = true) && kind == MediaKind.STICKER && accepts(accepted, PNG) ->
            SendPlan.Commit(PNG, convertToPng = true)
        else -> SendPlan.Share
    }

    private fun accepts(accepted: List<String>, mime: String) = accepted.any { matches(it, mime) }

    // Tự so khớp thay vì ClipDescription.compareMimeTypes để hàm này chạy được trong test JVM thuần.
    internal fun matches(pattern: String, mime: String): Boolean {
        val (patternType, patternSub) = split(pattern) ?: return false
        val (type, sub) = split(mime) ?: return false
        return (patternType == "*" || patternType == type) && (patternSub == "*" || patternSub == sub)
    }

    private fun split(mime: String): Pair<String, String>? {
        // Bỏ tham số sau ';' (nếu có) và khoảng trắng thừa để so khớp type/subtype sạch.
        val parts = mime.substringBefore(';').trim().lowercase().split('/')
        return if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) parts[0] to parts[1] else null
    }
}
