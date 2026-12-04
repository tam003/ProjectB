package vn.projectb.keyboard.view

import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode

/** Lời TalkBack đọc cho từng phím. */
object KeyDescriptions {
    /** Lời đọc thay cho mọi phím ký tự ở ô mật khẩu khi không đeo tai nghe, như bàn phím của hệ thống. */
    const val MASKED = "dấu chấm"

    // TalkBack đọc ký hiệu trơ trọi rất khó nghe (hoặc bỏ qua), nên dấu câu hay gặp có tên tiếng Việt.
    private val PUNCTUATION = mapOf(
        "." to "dấu chấm", "," to "dấu phẩy", "?" to "dấu hỏi", "!" to "dấu chấm than",
        ":" to "dấu hai chấm", ";" to "dấu chấm phẩy", "-" to "gạch ngang", "_" to "gạch dưới",
        "/" to "gạch chéo", "@" to "a còng", "#" to "dấu thăng", "*" to "dấu sao", "+" to "dấu cộng",
        "&" to "và", "(" to "mở ngoặc", ")" to "đóng ngoặc", "\"" to "ngoặc kép", "'" to "nháy đơn",
    )

    /** [label] là chữ đang vẽ trên phím (đã viết hoa, nhãn Enter theo ô nhập, "Đang chọn"...). */
    fun describe(code: KeyCode, label: String, shiftMode: ShiftState.Mode, oneHanded: OneHanded, masked: Boolean): String =
        when (code) {
            KeyCode.CHAR -> if (masked) MASKED else PUNCTUATION[label] ?: label
            KeyCode.SHIFT -> when (shiftMode) {
                ShiftState.Mode.OFF -> "Viết hoa"
                ShiftState.Mode.ONCE -> "Viết hoa, đang bật"
                ShiftState.Mode.LOCKED -> "Viết hoa, đã khoá"
            }
            KeyCode.BACKSPACE -> "Xoá"
            KeyCode.ENTER -> if (label == "↵") "Xuống dòng" else label
            KeyCode.SPACE -> "Dấu cách"
            KeyCode.SYMBOLS -> "Ký hiệu"
            KeyCode.SYMBOLS_SHIFT -> "Ký hiệu khác"
            KeyCode.ALPHABET -> "Bàn phím chữ"
            KeyCode.LANGUAGE -> "Đổi ngôn ngữ"
            KeyCode.LEFT -> "Sang trái"
            KeyCode.RIGHT -> "Sang phải"
            KeyCode.UP -> "Lên"
            KeyCode.DOWN -> "Xuống"
            KeyCode.HOME -> "Về đầu dòng"
            KeyCode.END -> "Về cuối dòng"
            KeyCode.SELECT, KeyCode.SELECT_ALL, KeyCode.COPY, KeyCode.CUT, KeyCode.PASTE -> label
            KeyCode.ONE_HANDED_SWITCH ->
                if (oneHanded == OneHanded.LEFT) "Chuyển bàn phím sang phải" else "Chuyển bàn phím sang trái"
            KeyCode.ONE_HANDED_EXIT -> "Thoát chế độ một tay"
        }
}
