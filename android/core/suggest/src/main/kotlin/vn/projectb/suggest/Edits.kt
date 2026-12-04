package vn.projectb.suggest

import kotlin.math.abs

internal data class Edit(
    val text: String,
    val adjacentSubstitution: Boolean,
    val transposition: Boolean = false,
    val apostropheInsertion: Boolean = false,
    /** Thay bằng chữ cùng âm, chỉ khác chính tả tiếng Việt: k ↔ c, i ↔ y (kái → cái, kí → ký). */
    val sameSound: Boolean = false,
    /** Chữ của từ gốc bị xoá hoặc bị thay; null với chèn và đổi chỗ. */
    val removed: Char? = null,
    /** Chữ được chèn hoặc thay vào; null với xoá và đổi chỗ. */
    val added: Char? = null,
)

internal object Edits {
    /** Mọi chuỗi cách [word] đúng một thao tác Damerau: xoá, đổi chỗ hai chữ liền nhau, thay, chèn. */
    fun distanceOne(word: String, alphabet: CharArray): List<Edit> {
        val out = ArrayList<Edit>(word.length * alphabet.size * 2 + word.length * 2)
        for (i in word.indices) out += Edit(word.removeRange(i, i + 1), false, removed = word[i])
        for (i in 0 until word.length - 1) {
            if (word[i] != word[i + 1]) out += Edit(swap(word, i), false, transposition = true)
        }
        for (i in word.indices) {
            for (c in alphabet) {
                if (c != word[i]) {
                    out += Edit(
                        word.replaceRange(i, i + 1, c.toString()),
                        KeyboardAdjacency.isAdjacent(word[i], c),
                        sameSound = SameSound.isPair(word[i], c),
                        removed = word[i],
                        added = c,
                    )
                }
            }
        }
        for (i in 0..word.length) {
            for (c in alphabet) out += Edit(word.substring(0, i) + c + word.substring(i), false, apostropheInsertion = c == Apostrophes.STRAIGHT, added = c)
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

internal object SameSound {
    private val PAIRS = setOf("kc", "ck", "iy", "yi")

    // Chữ → (chữ gốc, dấu thanh), chỉ cho k, c, i, y và i, y có dấu: hàm này chạy với mọi phép thay nên tra bảng.
    private val SOUNDS: Map<Char, Pair<Char, Char?>> = "kciyíìỉĩịýỳỷỹỵ".associateWith { Toneless.key(it.toString())[0] to Toneless.toneOf(it.toString()) }

    /** Cùng âm và cùng dấu thanh: kí → ký là cùng âm, kí → kỳ thì không. */
    fun isPair(a: Char, b: Char): Boolean {
        val sa = SOUNDS[a] ?: return false
        val sb = SOUNDS[b] ?: return false
        return sa.second == sb.second && "${sa.first}${sb.first}" in PAIRS
    }
}
