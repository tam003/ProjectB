package vn.projectb.emojidata

data class EmojiEntry(val group: String, val emoji: String)

/** Đọc `emoji-test.txt` của Unicode: chỉ lấy emoji fully-qualified, theo đúng thứ tự trong file (thứ tự của CLDR). */
object EmojiTestParser {
    fun parse(lines: Sequence<String>): List<EmojiEntry> {
        var group = ""
        val out = ArrayList<EmojiEntry>()
        for (line in lines) {
            if (line.startsWith("# group:")) {
                group = line.substringAfter(':').trim()
                continue
            }
            if (line.isBlank() || line.startsWith("#")) continue
            val fields = line.substringBefore('#').split(';')
            if (fields.size < 2 || fields[1].trim() != "fully-qualified") continue
            val emoji = fields[0].trim().split(' ').filter { it.isNotEmpty() }
                .joinToString("") { String(Character.toChars(it.toInt(16))) }
            out += EmojiEntry(group, emoji)
        }
        return out
    }
}
