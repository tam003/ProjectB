package vn.projectb.keyboard.layout

import android.text.InputType

enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT, EDIT, NUMBER, PHONE, DATETIME }

object LayoutChooser {
    /** Trang mở ra khi vào một ô nhập mới. */
    fun initialPage(inputType: Int): Page = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER -> Page.NUMBER
        InputType.TYPE_CLASS_PHONE -> Page.PHONE
        InputType.TYPE_CLASS_DATETIME -> Page.DATETIME
        else -> Page.ALPHABET
    }

    /** Tên file trong `assets/layouts`, không có đuôi. */
    fun layoutName(page: Page, numberRowShown: Boolean): String = when (page) {
        Page.ALPHABET -> if (numberRowShown) "qwerty_number_row" else "qwerty"
        Page.SYMBOLS -> "symbols"
        Page.SYMBOLS_SHIFT -> "symbols_shift"
        Page.EDIT -> "edit"
        Page.NUMBER -> "number"
        Page.PHONE -> "phone"
        Page.DATETIME -> "datetime"
    }
}
