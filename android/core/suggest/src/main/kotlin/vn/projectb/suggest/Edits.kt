package vn.projectb.suggest

import kotlin.math.abs

internal data class Edit(val text: String, val adjacentSubstitution: Boolean)

internal object Edits {
    /** Mọi chuỗi cách [word] đúng một thao tác Damerau: xoá, đổi chỗ hai chữ liền nhau, thay, chèn. */
    fun distanceOne(word: String, alphabet: CharArray): List<Edit> {
        val out = ArrayList<Edit>(word.length * alphabet.size * 2 + word.length * 2)
        for (i in word.indices) out += Edit(word.removeRange(i, i + 1), false)
        for (i in 0 until word.length - 1) {
            if (word[i] != word[i + 1]) out += Edit(swap(word, i), false)
        }
        for (i in word.indices) {
            for (c in alphabet) {
                if (c != word[i]) out += Edit(word.replaceRange(i, i + 1, c.toString()), KeyboardAdjacency.isAdjacent(word[i], c))
            }
        }
        for (i in 0..word.length) {
            for (c in alphabet) out += Edit(word.substring(0, i) + c + word.substring(i), false)
        }
        return out
    }

    private fun swap(word: String, i: Int): String = buildString {
        append(word, 0, i)
        append(word[i + 1])
        append(word[i])
        append(word, i + 2, word.length)
    }
}

/** Phím kề nhau trên QWERTY. Gõ trượt sang phím bên cạnh là lỗi gõ hay gặp nhất nên được ưu tiên khi sửa. */
internal object KeyboardAdjacency {
    private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val OFFSETS = doubleArrayOf(0.0, 0.5, 1.5)

    /** So chữ gốc đã bỏ dấu: `ơ` nằm trên phím `o`. Cùng một phím (o và ô) không tính là kề. */
    fun isAdjacent(a: Char, b: Char): Boolean {
        val pa = position(a) ?: return false
        val pb = position(b) ?: return false
        if (pa == pb) return false
        val rows = abs(pa.first - pb.first)
        val dx = abs(pa.second - pb.second)
        return rows <= 1 && dx <= 1.0
    }

    private fun position(c: Char): Pair<Int, Double>? {
        val base = Toneless.key(c.toString()).firstOrNull() ?: return null
        ROWS.forEachIndexed { row, keys ->
            val col = keys.indexOf(base)
            if (col >= 0) return row to col + OFFSETS[row]
        }
        return null
    }
}
