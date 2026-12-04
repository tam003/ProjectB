package vn.projectb.keyboard.emoji

import java.util.EnumMap
import vn.projectb.suggest.Toneless

/** Chín nhóm của Unicode, theo thứ tự trên thanh nhóm. [source] là tên nhóm trong emoji.tsv. */
enum class EmojiGroup(val source: String, val icon: String, val label: String) {
    SMILEYS("Smileys & Emotion", "😀", "Mặt cười và cảm xúc"),
    PEOPLE("People & Body", "👋", "Người và cơ thể"),
    ANIMALS("Animals & Nature", "🐻", "Động vật và thiên nhiên"),
    FOOD("Food & Drink", "🍔", "Đồ ăn thức uống"),
    TRAVEL("Travel & Places", "🚗", "Đi lại và địa điểm"),
    ACTIVITIES("Activities", "⚽", "Hoạt động"),
    OBJECTS("Objects", "💡", "Đồ vật"),
    SYMBOLS("Symbols", "🔣", "Ký hiệu"),
    FLAGS("Flags", "🏁", "Cờ"),
}

/** [tones]: các bản một màu da (sáng đến tối), chỉ những bản máy vẽ được. */
data class Emoji(val base: String, val tones: List<String>, val keywords: List<String>)

class EmojiCatalog private constructor(val groups: Map<EmojiGroup, List<Emoji>>) {
    private val all: List<Emoji> = groups.values.flatten()

    // Dựng sẵn khoá không dấu: tìm chạy lại ở mỗi phím gõ, trên khoảng hai nghìn emoji.
    private val keys: List<List<String>> = all.map { emoji -> emoji.keywords.map(Toneless::key) }
    private val words: List<List<List<String>>> = keys.map { list -> list.map { it.split(' ') } }
    private val byText: Map<String, Emoji> = buildMap {
        for (emoji in all) {
            put(emoji.base, emoji)
            emoji.tones.forEach { put(it, emoji) }
        }
    }

    val size: Int get() = all.size

    /** Emoji gốc của [text] (kể cả bản màu da), để emoji gần đây vẫn mở được bảng màu da. */
    fun find(text: String): Emoji? = byText[text]

    fun search(query: String, limit: Int = MAX_RESULTS): List<Emoji> {
        val whole = Toneless.key(query).trim()
        val tokens = whole.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Emoji, Int>>()
        for (i in all.indices) {
            val score = score(whole, tokens, keys[i], words[i])
            if (score > 0) scored += all[i] to score
        }
        // sortedByDescending giữ thứ tự cũ khi bằng điểm: thứ tự CLDR đặt emoji thông dụng trước.
        return scored.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private fun score(whole: String, tokens: List<String>, keys: List<String>, words: List<List<String>>): Int {
        var total = if (whole in keys) WHOLE_BONUS else 0
        for (token in tokens) {
            var best = 0
            for (k in keys.indices) {
                val s = when {
                    keys[k] == token -> 3
                    keys[k].startsWith(token) -> 2
                    words[k].any { it.startsWith(token) } -> 1
                    else -> 0
                }
                if (s > best) best = s
            }
            if (best == 0) return 0
            total += best
        }
        return total
    }

    companion object {
        const val MAX_RESULTS = 40
        private const val WHOLE_BONUS = 3

        /**
         * Đọc emoji.tsv (xem công cụ `:tools:emojidata`). [canShow]: font của máy vẽ được emoji đó không (bàn phím
         * truyền `Paint.hasGlyph`); emoji gốc không vẽ được thì bỏ hẳn, bản màu da không vẽ được thì bỏ bản đó.
         */
        fun parse(text: String, canShow: (String) -> Boolean = { true }): EmojiCatalog {
            val groups = EnumMap<EmojiGroup, MutableList<Emoji>>(EmojiGroup::class.java)
            for (line in text.lineSequence()) {
                if (line.isBlank() || line.startsWith("#")) continue
                val fields = line.split('\t')
                if (fields.size < 5) continue
                val group = EmojiGroup.entries.firstOrNull { it.source == fields[0] } ?: continue
                val base = fields[1]
                if (!canShow(base)) continue
                val tones = fields[2].split(' ').filter { it.isNotEmpty() && canShow(it) }
                val keywords = (fields[3].split('|') + fields[4].split('|')).filter { it.isNotEmpty() }.distinct()
                groups.getOrPut(group) { ArrayList() } += Emoji(base, tones, keywords)
            }
            return EmojiCatalog(groups)
        }
    }
}
