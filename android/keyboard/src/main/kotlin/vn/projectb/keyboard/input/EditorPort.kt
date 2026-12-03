package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)

    fun finishComposing()

    fun commit(text: String)

    fun deleteBackward()

    fun performEnter()

    /** Tối đa [n] ký tự ngay trước con trỏ; null khi không đọc được (mất kết nối, ô nhập trả lời không kịp). */
    fun textBeforeCursor(n: Int): String?

    /** Tối đa [n] ký tự ngay sau con trỏ; null khi không đọc được. Null là không biết, khác với rỗng là hết chữ. */
    fun textAfterCursor(n: Int): String?

    /** Vị trí con trỏ nếu bàn phím biết chắc (không có vùng chọn); null nếu chưa biết. */
    fun cursorPosition(): Int?

    /** Biến đoạn [start, end) đã có trong ô nhập thành vùng soạn, không đổi chữ. False khi ô nhập từ chối. */
    fun setComposingRegion(start: Int, end: Int): Boolean

    /**
     * Thay [length] ký tự ngay trước con trỏ bằng [text] (hoàn tác tự sửa, gõ tắt).
     * Chỉ gọi khi không có vùng soạn (gọi [finishComposing] trước): ô nhập thật commit vào chỗ vùng soạn
     * chứ không phải ở con trỏ, và `CursorTracker` cũng tính phần xoá như không còn vùng soạn.
     */
    fun replaceBeforeCursor(length: Int, text: String)
}
