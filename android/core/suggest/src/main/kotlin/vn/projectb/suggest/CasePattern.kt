package vn.projectb.suggest

import java.util.Locale

internal object CasePattern {
    /** Viết [word] theo hoa/thường của [source]: từ 2 chữ cái trở lên mà viết hoa hết thì viết hoa hết, chữ đầu hoa thì viết hoa chữ đầu. */
    fun apply(source: String, word: String): String {
        val letters = source.filter { it.isLetter() }
        return when {
            letters.length >= 2 && letters.all { it.isUpperCase() } -> word.uppercase(Locale.ROOT)
            source.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}
