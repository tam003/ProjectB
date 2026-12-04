package vn.projectb.emojidata

data class EmojiItem(val group: String, val emoji: String, val tones: List<String>)

object SkinTones {
    private const val COMPONENT = "Component"
    private val MODIFIERS = 0x1F3FB..0x1F3FF

    /**
     * Gộp bản màu da vào emoji gốc. Chỉ nhận bản một màu: bản hai người khác màu da cần bảng chọn hai bước, chưa làm.
     * Bản màu da không có emoji gốc đứng trước (không xảy ra với dữ liệu thật) thì bỏ.
     */
    fun group(entries: List<EmojiEntry>): List<EmojiItem> {
        val items = LinkedHashMap<String, EmojiItem>()
        // Bản màu da của ☝️ là ☝🏻, không có FE0F: tra theo emoji đã bỏ FE0F.
        val byLooseBase = HashMap<String, String>()
        for (entry in entries) {
            if (entry.group == COMPONENT) continue
            val modifiers = entry.emoji.codePoints().filter { it in MODIFIERS }.toArray()
            if (modifiers.isEmpty()) {
                items[entry.emoji] = EmojiItem(entry.group, entry.emoji, emptyList())
                byLooseBase[loose(entry.emoji)] = entry.emoji
                continue
            }
            if (modifiers.distinct().size != 1) continue
            val base = byLooseBase[loose(withoutModifiers(entry.emoji))] ?: continue
            val item = items.getValue(base)
            items[base] = item.copy(tones = item.tones + entry.emoji)
        }
        return items.values.toList()
    }

    private fun withoutModifiers(emoji: String): String {
        val out = StringBuilder()
        emoji.codePoints().filter { it !in MODIFIERS }.forEach { out.appendCodePoint(it) }
        return out.toString()
    }

    private fun loose(emoji: String) = emoji.replace("\uFE0F", "")
}
