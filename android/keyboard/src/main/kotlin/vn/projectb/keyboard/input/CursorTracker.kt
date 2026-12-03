package vn.projectb.keyboard.input

import kotlin.math.max
import kotlin.math.min

/**
 * Đoán vùng chọn và vùng soạn mà ô nhập sẽ báo qua `onUpdateSelection` sau mỗi thao tác của bàn phím.
 * Các bản báo tới không đồng bộ: ở app chậm, bản báo của thao tác cũ có thể tới khi bàn phím đã soạn từ mới,
 * nên chỉ coi là người dùng/app dời con trỏ khi bản báo không khớp vị trí nào bàn phím đã tạo ra mà ô nhập chưa báo.
 */
class CursorTracker {
    // Chưa biết vị trí thật thì toạ độ tính từ một mốc chưa biết, chung cho cả nhóm [group]; group KNOWN là toạ độ thật.
    private data class Snapshot(val selStart: Int, val selEnd: Int, val composeStart: Int, val composeEnd: Int, val group: Int) {
        val composing: Boolean get() = composeStart >= 0
    }

    // Cũ trước mới sau; phần tử cuối là trạng thái sau thao tác mới nhất.
    private val pending = ArrayDeque<Snapshot>()
    private var nextGroup = 0

    init {
        reset(-1, -1)
    }

    /** Ô nhập mới hoặc khởi động lại; vị trí âm (ô nhập không cho biết) thì chỉ so được hình dạng như luật cũ. */
    fun reset(selStart: Int, selEnd: Int) {
        pending.clear()
        if (selStart < 0 || selEnd < 0) {
            pending.addLast(Snapshot(0, 0, NONE, NONE, nextGroup++))
        } else {
            pending.addLast(Snapshot(min(selStart, selEnd), max(selStart, selEnd), NONE, NONE, KNOWN))
        }
    }

    fun onSetComposing(text: String) {
        val now = pending.last()
        val start = if (now.composing) now.composeStart else now.selStart
        val end = start + text.length
        // Vùng soạn rỗng thì ô nhập không còn vùng soạn.
        push(Snapshot(end, end, if (text.isEmpty()) NONE else start, if (text.isEmpty()) NONE else end, now.group))
    }

    fun onCommit(text: String) {
        val now = pending.last()
        val end = (if (now.composing) now.composeStart else now.selStart) + text.length
        push(Snapshot(end, end, NONE, NONE, now.group))
    }

    fun onFinishComposing() {
        val now = pending.last()
        if (now.composing) push(now.copy(composeStart = NONE, composeEnd = NONE))
    }

    /** Thao tác mà ô nhập tự quyết kết quả (phím xoá lùi có thể bỏ cả cụm emoji, phím Enter, lệnh của ô nhập). */
    fun onUnknownEdit() {
        push(Snapshot(0, 0, NONE, NONE, nextGroup++))
    }

    fun isExternalMove(newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int): Boolean {
        val noCandidates = candidatesStart < 0 || candidatesEnd < 0
        val actual = Snapshot(
            min(newSelStart, newSelEnd),
            max(newSelStart, newSelEnd),
            if (noCandidates) NONE else candidatesStart,
            if (noCandidates) NONE else candidatesEnd,
            KNOWN,
        )
        val index = pending.indexOfFirst { offsetTo(it, actual) != null }
        if (index < 0) {
            pending.clear()
            pending.addLast(actual)
            return true
        }
        // Bản báo tới theo thứ tự nên các trạng thái cũ hơn sẽ không còn được báo nữa.
        repeat(index) { pending.removeFirst() }
        val matched = pending.first()
        if (matched.group != KNOWN) {
            val offset = offsetTo(matched, actual)!!
            for (i in pending.indices) {
                val s = pending[i]
                if (s.group == matched.group) pending[i] = s.shift(offset)
            }
        }
        return false
    }

    /** Độ dời để [expected] trùng [actual], hoặc null nếu không khớp. */
    private fun offsetTo(expected: Snapshot, actual: Snapshot): Int? {
        val offset = if (expected.group == KNOWN) 0 else actual.selStart - expected.selStart
        val shifted = expected.shift(offset)
        return if (shifted.copy(group = KNOWN) == actual) offset else null
    }

    private fun Snapshot.shift(offset: Int) = Snapshot(
        selStart + offset,
        selEnd + offset,
        if (composing) composeStart + offset else NONE,
        if (composing) composeEnd + offset else NONE,
        KNOWN,
    )

    private fun push(snapshot: Snapshot) {
        pending.addLast(snapshot)
        // Ô nhập không báo lại bao giờ thì không giữ mãi.
        while (pending.size > MAX_PENDING) pending.removeFirst()
    }

    private companion object {
        const val NONE = -1
        const val KNOWN = -1
        const val MAX_PENDING = 64
    }
}
