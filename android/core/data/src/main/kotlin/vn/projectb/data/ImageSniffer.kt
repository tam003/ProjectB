package vn.projectb.data

/**
 * Loại ảnh đoán từ vài chục byte đầu. [width]/[height] chỉ có nghĩa khi [animated] (ảnh tĩnh sẽ được giải mã lại);
 * 0 là chưa biết.
 */
data class ImageHeader(val mime: String, val animated: Boolean, val width: Int, val height: Int)

object ImageSniffer {
    /** Đủ để đọc khối VP8X của WebP (byte 0..29). */
    const val HEADER_BYTES = 30

    // Chỉ cần nhận ra hai loại được giữ nguyên file. JPG, PNG, HEIC... đi đường giải mã rồi đổi sang WebP.
    fun sniff(head: ByteArray): ImageHeader? = gif(head) ?: webp(head)

    // Mọi GIF đều giữ nguyên, kể cả GIF một khung hình (spec §3.3): khỏi phải đếm khung hình.
    private fun gif(b: ByteArray): ImageHeader? {
        if (b.size < 10) return null
        val signature = ascii(b, 0, 6)
        if (signature != "GIF87a" && signature != "GIF89a") return null
        return ImageHeader("image/gif", animated = true, width = le16(b, 6), height = le16(b, 8))
    }

    private fun webp(b: ByteArray): ImageHeader? {
        if (b.size < 16 || ascii(b, 0, 4) != "RIFF" || ascii(b, 8, 4) != "WEBP") return null
        if (ascii(b, 12, 4) != "VP8X" || b.size < HEADER_BYTES) return ImageHeader("image/webp", animated = false, width = 0, height = 0)
        val animated = (b[20].toInt() and ANIMATION_FLAG) != 0
        if (!animated) return ImageHeader("image/webp", animated = false, width = 0, height = 0)
        return ImageHeader("image/webp", animated = true, width = le24(b, 24) + 1, height = le24(b, 27) + 1)
    }

    private fun ascii(b: ByteArray, from: Int, length: Int) = String(b, from, length, Charsets.US_ASCII)

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF

    private fun le16(b: ByteArray, i: Int) = u8(b, i) or (u8(b, i + 1) shl 8)

    private fun le24(b: ByteArray, i: Int) = le16(b, i) or (u8(b, i + 2) shl 16)

    private const val ANIMATION_FLAG = 0x02
}
