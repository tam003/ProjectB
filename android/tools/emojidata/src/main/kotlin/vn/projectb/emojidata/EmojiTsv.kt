package vn.projectb.emojidata

object EmojiTsv {
    /** [source] ghi vào dòng chú thích đầu file: phiên bản dữ liệu đã dùng. */
    fun write(items: List<EmojiItem>, vi: Map<String, List<String>>, en: Map<String, List<String>>, source: String): String =
        buildString {
            append("# ProjectB emoji: nhóm<TAB>emoji<TAB>màu da<TAB>từ khoá vi (|)<TAB>từ khoá en (|)\n")
            append("# ").append(source).append('\n')
            for (item in items) {
                val key = item.emoji.replace("\uFE0F", "")
                append(item.group).append('\t')
                append(item.emoji).append('\t')
                append(item.tones.joinToString(" ")).append('\t')
                append(keywords(vi[key])).append('\t')
                append(keywords(en[key])).append('\n')
            }
        }

    // Tab và | là dấu phân cách của file: trong từ khoá thì thay bằng dấu cách.
    private fun keywords(words: List<String>?): String =
        words.orEmpty().joinToString("|") { it.replace('\t', ' ').replace('|', ' ') }
}
