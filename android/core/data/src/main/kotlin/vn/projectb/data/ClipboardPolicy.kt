package vn.projectb.data

/**
 * Giới hạn của bộ nhớ tạm. [maxItems] chỉ tính mục chưa ghim; mục đã ghim không tính vào giới hạn và không bao giờ
 * hết hạn. [expiryMinutes] = 0: không tự xoá.
 */
data class ClipboardPolicy(val maxItems: Int, val expiryMinutes: Int) {
    val expiryMs: Long? get() = if (expiryMinutes <= 0) null else expiryMinutes * 60_000L

    fun isExpired(item: ClipboardItem, now: Long): Boolean {
        val lifetime = expiryMs ?: return false
        return !item.pinned && now - item.createdAt >= lifetime
    }

    /**
     * Những mục hiện cho người dùng: mục đã ghim trước, rồi mục chưa ghim còn hạn, mới nhất trước. Lọc cả ở đây vì
     * CSDL chỉ xoá mục hết hạn khi có mục mới: bảng mở sau một giờ không được hiện chữ đã hết hạn.
     */
    fun visible(items: List<ClipboardItem>, now: Long): List<ClipboardItem> {
        val pinned = items.filter { it.pinned }.sortedByDescending { it.createdAt }
        val recent = items.filter { !it.pinned && !isExpired(it, now) }.sortedByDescending { it.createdAt }.take(maxItems)
        return pinned + recent
    }

    companion object {
        fun from(settings: KeyboardSettings) = ClipboardPolicy(settings.clipboardMaxItems, settings.clipboardExpiryMinutes)
    }
}
