package vn.projectb.keyboard.input

/**
 * Mô phỏng ô nhập có con trỏ và vùng soạn như `InputConnection` thật: `commit`/`setComposing` thay vùng soạn nếu có,
 * không thì chèn ở con trỏ. [positionKnown] = false giống lúc CursorTracker chưa biết vị trí con trỏ.
 */
internal class FakeEditor(initial: String = "", var positionKnown: Boolean = false) : EditorPort {
    private val buffer = StringBuilder(initial)
    private var cursor = initial.length
    private var composeStart = -1
    private var composeEnd = -1

    // Độ lệch giữa vị trí bàn phím tin là con trỏ và con trỏ thật: lần chạm chưa kịp báo qua onUpdateSelection.
    private var unreportedShift = 0

    var enterCount = 0
        private set

    /** Các phím di chuyển đã gửi, kèm cờ chọn. */
    val cursorKeys = mutableListOf<Pair<CursorKey, Boolean>>()

    val edits = mutableListOf<EditAction>()

    /** Số lần đọc qua IPC mà `ImeEditor` thật sẽ làm (đọc chữ quanh con trỏ, đọc vùng chọn khi xoá lùi). */
    var reads = 0

    /** False giống ô nhập không nhận `recomposeBeforeCursor` (mất kết nối trước khi sửa gì). */
    var acceptsRecompose = true

    /** True giống ô nhập đã xoá chữ nhưng không đặt được vùng soạn (mất kết nối giữa chừng). */
    var recomposeStopsAfterDelete = false

    /** False giống `getTextBeforeCursor`/`getTextAfterCursor` trả null (ô nhập trả lời không kịp). */
    var textBeforeReadable = true
    var textAfterReadable = true

    /** Các trạng thái app thấy được: sau mỗi thao tác sửa nằm ngoài [batchEdit], và một lần khi [batchEdit] kết thúc. */
    val visible = mutableListOf<String>()

    private var batchDepth = 0

    val text: String get() = buffer.toString()

    val composing: String get() = if (composeStart < 0) "" else buffer.substring(composeStart, composeEnd)

    /** Phần chữ nằm ngoài vùng soạn. */
    val committed: String get() = if (composeStart < 0) text else buffer.removeRange(composeStart, composeEnd).toString()

    /** Người dùng chạm vào chỗ khác trong ô nhập. */
    fun moveCursor(position: Int) {
        cursor = position
        composeStart = -1
        composeEnd = -1
        unreportedShift = 0
    }

    /** Như [moveCursor] nhưng ô nhập chưa kịp báo về: bàn phím vẫn tin con trỏ ở chỗ cũ. */
    fun moveCursorUnreported(position: Int) {
        val believed = cursor + unreportedShift
        moveCursor(position)
        unreportedShift = believed - position
    }

    override fun setComposing(text: String) {
        val start = replaceComposing(text)
        if (text.isEmpty()) {
            composeStart = -1
            composeEnd = -1
        } else {
            composeStart = start
            composeEnd = start + text.length
        }
        publish()
    }

    override fun finishComposing() {
        composeStart = -1
        composeEnd = -1
    }

    override fun commit(text: String) {
        replaceComposing(text)
        composeStart = -1
        composeEnd = -1
        publish()
    }

    // Như ImeEditor: luôn hỏi vùng chọn, còn chữ trước con trỏ thì chỉ đọc khi người gọi không đưa sẵn.
    override fun deleteBackward(before: String?) {
        reads += if (before == null) 2 else 1
        if (cursor == 0) return
        buffer.deleteCharAt(cursor - 1)
        cursor--
        publish()
    }

    override fun deleteAfterCursor(length: Int) {
        check(composeStart < 0) { "deleteAfterCursor khi còn vùng soạn '$composing'" }
        buffer.delete(cursor, minOf(buffer.length, cursor + length))
        publish()
    }

    override fun performEnter() {
        enterCount++
    }

    // Ô nhập giả không có vùng chọn: phím kèm chọn chỉ được ghi lại, không dời con trỏ.
    override fun pressCursorKey(key: CursorKey, select: Boolean) {
        check(composeStart < 0) { "pressCursorKey khi còn vùng soạn '$composing'" }
        cursorKeys += key to select
        if (select) return
        when (key) {
            CursorKey.LEFT -> moveCursor(maxOf(0, cursor - 1))
            CursorKey.RIGHT -> moveCursor(minOf(buffer.length, cursor + 1))
            CursorKey.HOME -> moveCursor(0)
            CursorKey.END -> moveCursor(buffer.length)
            CursorKey.UP, CursorKey.DOWN -> Unit
        }
    }

    override fun performEdit(action: EditAction) {
        edits += action
    }

    override fun textBeforeCursor(n: Int): String? {
        reads++
        return if (textBeforeReadable) buffer.substring(maxOf(0, cursor - n), cursor) else null
    }

    override fun textAfterCursor(n: Int): String? {
        reads++
        return if (textAfterReadable) buffer.substring(cursor, minOf(buffer.length, cursor + n)) else null
    }

    override fun cursorPosition(): Int? = if (positionKnown) cursor + unreportedShift else null

    override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
        check(composeStart < 0) { "recomposeBeforeCursor khi còn vùng soạn '$composing'" }
        if (!acceptsRecompose) return false
        val start = cursor - length
        if (recomposeStopsAfterDelete) {
            buffer.delete(start, cursor)
            cursor = start
            publish()
            return false
        }
        buffer.replace(start, cursor, text)
        composeStart = start
        composeEnd = start + text.length
        cursor = composeEnd
        publish()
        return true
    }

    // Ô nhập thật commit vào chỗ vùng soạn, còn ở đây chèn ở con trỏ: không chặn thì test sẽ che lỗi quên finishComposing.
    override fun replaceBeforeCursor(length: Int, text: String) {
        check(composeStart < 0) { "replaceBeforeCursor khi còn vùng soạn '$composing'" }
        buffer.replace(cursor - length, cursor, text)
        cursor = cursor - length + text.length
        publish()
    }

    override fun batchEdit(block: () -> Unit) {
        batchDepth++
        try {
            block()
        } finally {
            batchDepth--
            publish()
        }
    }

    private fun publish() {
        if (batchDepth == 0) visible += text
    }

    /** Thay vùng soạn (hoặc chèn ở con trỏ), đưa con trỏ về cuối chữ mới; trả về vị trí đầu chữ mới. */
    private fun replaceComposing(text: String): Int {
        val start = if (composeStart >= 0) composeStart else cursor
        val end = if (composeStart >= 0) composeEnd else cursor
        buffer.replace(start, end, text)
        cursor = start + text.length
        return start
    }
}
