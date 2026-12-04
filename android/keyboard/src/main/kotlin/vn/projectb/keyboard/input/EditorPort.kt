package vn.projectb.keyboard.input

/** Phím di chuyển con trỏ gửi tới ô nhập như phím thật (DPAD, Home, End). */
enum class CursorKey { LEFT, RIGHT, UP, DOWN, HOME, END }

/** Lệnh sửa văn bản của ô nhập (menu ngữ cảnh). */
enum class EditAction { SELECT_ALL, COPY, CUT, PASTE }

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)

    fun finishComposing()

    fun commit(text: String)

    /**
     * Xoá một cụm chữ (grapheme) trước con trỏ, hoặc vùng chọn nếu có.
     * [before]: chữ trước con trỏ người gọi vừa đọc (tối thiểu [DELETE_LOOKBACK] ký tự, ít hơn là đã tới đầu ô nhập),
     * để khỏi đọc lại qua IPC; null thì tự đọc.
     */
    fun deleteBackward(before: String? = null)

    /** Xoá [length] ký tự ngay sau con trỏ; con trỏ không đổi. Chỉ gọi khi không có vùng soạn. */
    fun deleteAfterCursor(length: Int)

    fun performEnter()

    /** Tối đa [n] ký tự ngay trước con trỏ; null khi không đọc được (mất kết nối, ô nhập trả lời không kịp). */
    fun textBeforeCursor(n: Int): String?

    /** Tối đa [n] ký tự ngay sau con trỏ; null khi không đọc được. Null là không biết, khác với rỗng là hết chữ. */
    fun textAfterCursor(n: Int): String?

    /** Vị trí con trỏ nếu bàn phím biết chắc (không có vùng chọn); null nếu chưa biết. */
    fun cursorPosition(): Int?

    /**
     * Thay [length] ký tự ngay trước con trỏ *thật* bằng vùng soạn [text], trong một lần sửa (mở lại từ đã chốt).
     * Tính theo con trỏ thật chứ không theo vị trí bàn phím đoán: lần chạm chưa kịp báo về sẽ làm vị trí đoán sai chỗ,
     * còn chữ người gọi vừa đọc thì luôn ở con trỏ thật. Chỉ gọi khi không có vùng soạn.
     * False khi không chắc đã soạn lại được; có thể ô nhập đã xoá mà chưa đặt vùng soạn, nên người gọi phải đọc lại
     * trước khi sửa tiếp.
     */
    fun recomposeBeforeCursor(length: Int, text: String): Boolean

    /**
     * Thay [length] ký tự ngay trước con trỏ bằng [text] (hoàn tác tự sửa, gõ tắt).
     * Chỉ gọi khi không có vùng soạn (gọi [finishComposing] trước): ô nhập thật commit vào chỗ vùng soạn
     * chứ không phải ở con trỏ, và `CursorTracker` cũng tính phần xoá như không còn vùng soạn.
     */
    fun replaceBeforeCursor(length: Int, text: String)

    /**
     * Chạy [block] như một lần sửa: ô nhập chỉ báo (và app chỉ thấy) trạng thái cuối, không thấy bước giữa.
     * Không đọc chữ quanh con trỏ trong [block]: có ô nhập (Chromium) trả chữ cũ khi đang gộp lệnh.
     */
    fun batchEdit(block: () -> Unit)

    /**
     * Gửi phím di chuyển như bàn phím thật: ô nhập tự đi theo cụm chữ (không cắt đôi emoji), theo dòng, và [select]
     * (giữ Shift) thì mở rộng vùng chọn. Chỉ gọi khi không có vùng soạn.
     */
    fun pressCursorKey(key: CursorKey, select: Boolean)

    fun performEdit(action: EditAction)

    companion object {
        // Đủ cho cụm emoji dài nhất hay gặp (gia đình nhiều người kèm màu da).
        const val DELETE_LOOKBACK = 64
    }
}
