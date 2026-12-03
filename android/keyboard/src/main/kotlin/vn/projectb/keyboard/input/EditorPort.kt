package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)

    fun finishComposing()

    fun commit(text: String)

    fun deleteBackward()

    fun performEnter()

    /** Tối đa [n] ký tự ngay trước con trỏ; rỗng nếu ô nhập không cho đọc. */
    fun textBeforeCursor(n: Int): String

    /** Tối đa [n] ký tự ngay sau con trỏ; rỗng nếu ô nhập không cho đọc. */
    fun textAfterCursor(n: Int): String

    /** Vị trí con trỏ nếu bàn phím biết chắc (không có vùng chọn); null nếu chưa biết. */
    fun cursorPosition(): Int?

    /** Biến đoạn [start, end) đã có trong ô nhập thành vùng soạn, không đổi chữ. */
    fun setComposingRegion(start: Int, end: Int)

    /** Thay [length] ký tự ngay trước con trỏ bằng [text] (hoàn tác tự sửa, gõ tắt). */
    fun replaceBeforeCursor(length: Int, text: String)
}
