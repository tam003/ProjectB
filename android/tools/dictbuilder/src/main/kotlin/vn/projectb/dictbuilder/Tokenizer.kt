package vn.projectb.dictbuilder

import java.text.Normalizer
import java.util.Locale
import vn.projectb.suggest.Language
import vn.projectb.vietnamese.VietnameseText

/**
 * Tách một câu thành các chuỗi từ liền nhau. Dấu câu, chữ số và từ bị loại đều cắt chuỗi để không đếm bigram vắt
 * qua dấu phẩy, con số, hay một từ nước ngoài đã bị bỏ.
 */
class Tokenizer(private val language: Language) {
    fun runs(sentence: String): List<List<String>> {
        val text = normalize(sentence)
        val runs = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        fun breakRun() {
            if (current.isNotEmpty()) {
                runs += current
                current = mutableListOf()
            }
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c.isLetter() -> {
                    var j = i
                    while (j < text.length && (text[j].isLetter() || isInnerApostrophe(text, j))) j++
                    val token = if (gluedToDigit(text, i, j)) null else keep(text.substring(i, j))
                    if (token != null) current += token else breakRun()
                    i = j
                }
                c.isWhitespace() -> i++
                else -> {
                    breakRun()
                    i++
                }
            }
        }
        breakRun()
        return runs
    }

    private fun normalize(sentence: String): String {
        var text = Normalizer.normalize(sentence, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        for (c in APOSTROPHES) text = text.replace(c, '\'')
        // Mảnh của địa chỉ web, tên miền và email (www, com, https, html) không phải từ; thay cả cụm bằng dấu cắt chuỗi.
        return URL_CHUNK.replace(text, " | ")
    }

    private fun isInnerApostrophe(text: String, j: Int): Boolean =
        language == Language.EN && text[j] == '\'' && j + 1 < text.length && text[j + 1].isLetter()

    // 4th, 1990s, 2024's, mp3: phần chữ dính vào số là hậu tố hay mã, không phải từ.
    private fun gluedToDigit(text: String, start: Int, end: Int): Boolean {
        fun digitAt(k: Int) = k in text.indices && text[k].isDigit()
        fun apostropheAt(k: Int) = k in text.indices && text[k] == '\''
        return digitAt(start - 1) || (apostropheAt(start - 1) && digitAt(start - 2)) ||
            digitAt(end) || (apostropheAt(end) && digitAt(end + 1))
    }

    /** Dạng ghi vào từ điển, hoặc null nếu bỏ. Tiếng Việt đưa về một kiểu đặt dấu (kiểu cũ) để hoà/hòa là một từ. */
    private fun keep(token: String): String? = when (language) {
        Language.VI -> when {
            !VietnameseText.isSyllable(token) -> null
            token.length == 1 && token !in VI_SINGLE_LETTERS -> null
            else -> VietnameseText.withToneStyle(token, newStyle = false)
        }
        Language.EN -> when {
            token.length > MAX_EN_LENGTH || !token.all { it in 'a'..'z' || it == '\'' } -> null
            // Chữ cái đơn lẻ (b, c, x) là ký hiệu hay mảnh của U.S., chỉ "a" và "i" là từ.
            token.length == 1 && token != "a" && token != "i" -> null
            // Đuôi số thứ tự (5 th) và viết tắt Rd., St.: không phải từ để gợi ý.
            token in EN_SUFFIXES -> null
            else -> token
        }
    }

    private companion object {
        const val MAX_EN_LENGTH = 24
        val APOSTROPHES = charArrayOf('`', '‘', '’', '‛', '´', 'ʼ')
        val URL_CHUNK = Regex("""\S*(?:://|www\.|@|[\p{L}\d]\.\p{L}{2,})\S*""")
        val EN_SUFFIXES = setOf("th", "st", "nd", "rd")

        // Âm tiết một chữ cái là từ thật (thán từ, đại từ, động từ); các chữ còn lại trong kho văn bản là ký hiệu
        // (phương án A, B), viết tắt hay mảnh chữ hỏng.
        val VI_SINGLE_LETTERS = setOf(
            "a", "à", "á", "ạ", "ả", "e", "ê", "ế", "o", "ô", "ồ", "ố", "ổ", "ơ", "ờ", "ở", "ợ",
            "u", "ủ", "ụ", "ừ", "ứ", "y", "ý", "ỷ",
        )
    }
}
