package vn.projectb.suggest

/**
 * Dấu nháy nằm trong từ (don't, rock'n'roll). Bàn phím, app và chữ dán vào dùng nhiều ký tự cho cùng một dấu nháy:
 * ' ’ ʼ ‘ ‛ ´ `. Từ điển và dữ liệu học chỉ dùng dấu nháy thẳng, nên mọi chỗ so khớp, tra cứu, học từ đều đưa về nó.
 * Chữ người dùng đã gõ thì giữ nguyên.
 */
object Apostrophes {
    const val STRAIGHT = '\''

    private const val ALL = "'\u2019\u02BC\u2018\u201B\u00B4`"

    fun isApostrophe(c: Char): Boolean = c in ALL

    fun normalize(text: String): String {
        if (text.none(::isApostrophe)) return text
        return buildString(text.length) { for (c in text) append(if (isApostrophe(c)) STRAIGHT else c) }
    }
}
