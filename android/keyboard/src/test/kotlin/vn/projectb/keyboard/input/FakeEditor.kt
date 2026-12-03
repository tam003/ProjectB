package vn.projectb.keyboard.input

import kotlin.math.max
import kotlin.math.min

/**
 * Mô phỏng ô nhập có con trỏ và vùng soạn như `InputConnection` thật: `commit`/`setComposing` thay vùng soạn nếu có,
 * không thì chèn ở con trỏ. [positionKnown] = false giống lúc CursorTracker chưa biết vị trí con trỏ.
 */
internal class FakeEditor(initial: String = "", var positionKnown: Boolean = false) : EditorPort {
    private val buffer = StringBuilder(initial)
    private var cursor = initial.length
    private var composeStart = -1
    private var composeEnd = -1

    var enterCount = 0
        private set

    /** False giống ô nhập từ chối `setComposingRegion` (mất kết nối, InputConnection tự viết trả false). */
    var acceptsComposingRegion = true

    /** False giống `getTextBeforeCursor`/`getTextAfterCursor` trả null (ô nhập trả lời không kịp). */
    var textBeforeReadable = true
    var textAfterReadable = true

    val text: String get() = buffer.toString()

    val composing: String get() = if (composeStart < 0) "" else buffer.substring(composeStart, composeEnd)

    /** Phần chữ nằm ngoài vùng soạn. */
    val committed: String get() = if (composeStart < 0) text else buffer.removeRange(composeStart, composeEnd).toString()

    /** Người dùng chạm vào chỗ khác trong ô nhập. */
    fun moveCursor(position: Int) {
        cursor = position
        composeStart = -1
        composeEnd = -1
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
    }

    override fun finishComposing() {
        composeStart = -1
        composeEnd = -1
    }

    override fun commit(text: String) {
        replaceComposing(text)
        composeStart = -1
        composeEnd = -1
    }

    override fun deleteBackward() {
        if (cursor == 0) return
        buffer.deleteCharAt(cursor - 1)
        cursor--
    }

    override fun performEnter() {
        enterCount++
    }

    override fun textBeforeCursor(n: Int): String? =
        if (textBeforeReadable) buffer.substring(maxOf(0, cursor - n), cursor) else null

    override fun textAfterCursor(n: Int): String? =
        if (textAfterReadable) buffer.substring(cursor, minOf(buffer.length, cursor + n)) else null

    override fun cursorPosition(): Int? = if (positionKnown) cursor else null

    // Chuẩn hoá như BaseInputConnection: đảo đầu cuối bị ngược, kẹp trong chữ, vùng rỗng là bỏ vùng soạn.
    override fun setComposingRegion(start: Int, end: Int): Boolean {
        if (!acceptsComposingRegion) return false
        val from = min(start, end).coerceIn(0, buffer.length)
        val to = max(start, end).coerceIn(0, buffer.length)
        composeStart = if (from == to) -1 else from
        composeEnd = if (from == to) -1 else to
        return true
    }

    // Ô nhập thật commit vào chỗ vùng soạn, còn ở đây chèn ở con trỏ: không chặn thì test sẽ che lỗi quên finishComposing.
    override fun replaceBeforeCursor(length: Int, text: String) {
        check(composeStart < 0) { "replaceBeforeCursor khi còn vùng soạn '$composing'" }
        buffer.replace(cursor - length, cursor, text)
        cursor = cursor - length + text.length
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
