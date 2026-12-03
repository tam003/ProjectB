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
        val text = Normalizer.normalize(sentence, Normalizer.Form.NFC).lowercase(Locale.ROOT).replace('’', '\'')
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
                    val token = text.substring(i, j)
                    if (keep(token)) current += token else breakRun()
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

    private fun isInnerApostrophe(text: String, j: Int): Boolean =
        language == Language.EN && text[j] == '\'' && j + 1 < text.length && text[j + 1].isLetter()

    private fun keep(token: String): Boolean = when (language) {
        Language.VI -> VietnameseText.isSyllable(token)
        Language.EN -> token.length <= MAX_EN_LENGTH && token.all { it in 'a'..'z' || it == '\'' }
    }

    private companion object {
        const val MAX_EN_LENGTH = 24
    }
}
