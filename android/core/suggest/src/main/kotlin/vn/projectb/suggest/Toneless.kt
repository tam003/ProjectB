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
                c in '̀'..'ͯ' -> Unit
                c == 'đ' -> out.append('d')
                else -> out.append(c)
            }
        }
        return out.toString()
    }
}
