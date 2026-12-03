package vn.projectb.keyboard.input

import java.text.BreakIterator

object Graphemes {
    /** Số đơn vị UTF-16 của cụm ký tự cuối [text] (emoji ghép, cờ, chữ kèm dấu tách rời); 0 nếu rỗng. */
    fun lastLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text.toString())
        val end = iterator.last()
        return end - iterator.previous()
    }
}
