package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale

/** Khoá để khớp khi người dùng chưa gõ dấu: chữ thường, bỏ dấu thanh và dấu phụ, đ → d. */
object Toneless {
    fun key(word: String): String {
        val decomposed = Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (c in decomposed) {
            when {
                c in '\u0300'..'\u036F' -> Unit
                c == 'đ' -> out.append('d')
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    /** Bỏ dấu thanh, giữ dấu phụ (ơ, ư, â, ê, ô, ă, đ): người gõ Telex/VNI thường gõ dấu thanh sau cùng (đươ → được). */
    fun stripTones(word: String): String {
        var out: StringBuilder? = null
        for (i in word.indices) {
            val plain = TONED[word[i]]?.first ?: continue
            if (out == null) out = StringBuilder(word)
            out.setCharAt(i, plain)
        }
        return out?.toString() ?: word
    }

    /** Dấu thanh (dạng dấu kết hợp U+0300...) có trong [word], null nếu không có. Chữ phải ở dạng NFC. */
    fun toneOf(word: String): Char? {
        for (c in word) TONED[c]?.let { return it.second }
        return null
    }

    // Chỉ năm dấu thanh; dấu phụ (U+0302 mũ, U+0306 trăng, U+031B móc) là một phần của chữ cái.
    private val TONE_MARKS = charArrayOf('\u0300', '\u0301', '\u0303', '\u0309', '\u0323')

    /** Chữ có dấu thanh → (chữ đã bỏ dấu thanh, dấu thanh). Dựng một lần cho cả dải Latin mở rộng của tiếng Việt. */
    private val TONED: Map<Char, Pair<Char, Char>> = buildMap {
        for (code in 0x00C0..0x1EF9) {
            val c = code.toChar()
            val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            val tone = decomposed.firstOrNull { it in TONE_MARKS } ?: continue
            val rest = Normalizer.normalize(decomposed.filterNot { it in TONE_MARKS }, Normalizer.Form.NFC)
            if (rest.length == 1) put(c, rest[0] to tone)
        }
    }
}
