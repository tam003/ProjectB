package vn.projectb.keyboard.input

import kotlin.math.max
import kotlin.math.min

/**
 * Đoán vùng chọn và vùng soạn mà ô nhập sẽ báo qua `onUpdateSelection` sau mỗi thao tác của bàn phím.
 * Các bản báo tới không đồng bộ: ở app chậm, bản báo của thao tác cũ có thể tới khi bàn phím đã soạn từ mới,
 * nên chỉ coi là người dùng/app dời con trỏ khi bản báo không khớp vị trí nào bàn phím đã tạo ra mà ô nhập chưa báo.
 *
 * [clock] tính bằng mili giây, đơn điệu (`SystemClock.uptimeMillis()`).
 */
class CursorTracker(private val clock: () -> Long) {
    private data class Snapshot(val selStart: Int, val selEnd: Int, val composeStart: Int, val composeEnd: Int) {
        val composing: Boolean get() = composeStart >= 0
    }

    private class Entry(val snapshot: Snapshot, val at: Long)

    // Cũ trước mới sau; phần tử cuối là trạng thái sau thao tác mới nhất.
    private val pending = ArrayDeque<Entry>()

    // Không biết vị trí thật: lấy bản báo kế tiếp làm mốc, không đoán gì trước đó.
    private var awaitingReference = true

    /** Ô nhập mới; vị trí âm (ô nhập không cho biết) thì chờ bản báo đầu tiên. */
    fun reset(selStart: Int, selEnd: Int) {
        pending.clear()
        awaitingReference = selStart < 0 || selEnd < 0
        if (!awaitingReference) {
            pending.addLast(Entry(Snapshot(min(selStart, selEnd), max(selStart, selEnd), NONE, NONE), clock()))
        }
    }

    fun onSetComposing(text: String) {
        val now = current() ?: return
        val start = if (now.composing) now.composeStart else now.selStart
        val end = start + text.length
        // Vùng soạn rỗng thì ô nhập không còn vùng soạn.
        push(Snapshot(end, end, if (text.isEmpty()) NONE else start, if (text.isEmpty()) NONE else end))
    }

    fun onCommit(text: String) {
        val now = current() ?: return
        val end = (if (now.composing) now.composeStart else now.selStart) + text.length
        push(Snapshot(end, end, NONE, NONE))
    }

    fun onFinishComposing() {
        val now = current() ?: return
        if (now.composing) push(now.copy(composeStart = NONE, composeEnd = NONE))
    }

    /** Vị trí con trỏ theo thao tác gần nhất; null khi chưa biết (chưa có mốc) hoặc đang có vùng chọn. */
    fun position(): Int? = current()?.takeIf { it.selStart == it.selEnd }?.selStart

    /**
     * Đã biến đoạn [start, end) có sẵn thành vùng soạn: con trỏ không đổi, ô nhập báo vùng soạn mới.
     * Chuẩn hoá như `BaseInputConnection` để khớp bản báo: đảo đầu cuối bị ngược, kẹp về 0, vùng rỗng là bỏ vùng soạn.
     * Không kẹp đầu trên vì tracker không biết độ dài chữ trong ô nhập.
     */
    fun onSetComposingRegion(start: Int, end: Int) {
        val now = current() ?: return
        val from = max(0, min(start, end))
        val to = max(0, max(start, end))
        val empty = from == to
        push(now.copy(composeStart = if (empty) NONE else from, composeEnd = if (empty) NONE else to))
    }

    /** Đã xoá [length] đơn vị ngay trước con trỏ (không có vùng chọn). 0 là không xoá gì nên ô nhập cũng không báo. */
    fun onDeleteBackward(length: Int) {
        if (length == 0) return
        val now = current() ?: return
        val cursor = now.selStart - length
        push(Snapshot(cursor, cursor, NONE, NONE))
    }

    /** Thao tác mà ô nhập tự quyết kết quả (phím Enter, lệnh của ô nhập, phím DEL thật). */
    fun onUnknownEdit() {
        pending.clear()
        awaitingReference = true
    }

    fun isExternalMove(newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int): Boolean {
        val noCandidates = candidatesStart < 0 || candidatesEnd < 0
        val actual = Snapshot(
            min(newSelStart, newSelEnd),
            max(newSelStart, newSelEnd),
            if (noCandidates) NONE else candidatesStart,
            if (noCandidates) NONE else candidatesEnd,
        )
        if (awaitingReference) {
            awaitingReference = false
            pending.addLast(Entry(actual, clock()))
            return false
        }
        expire()
        val index = pending.indexOfFirst { it.snapshot == actual }
        if (index < 0) {
            pending.clear()
            pending.addLast(Entry(actual, clock()))
            return true
        }
        // Bản báo tới theo thứ tự nên các trạng thái cũ hơn sẽ không còn được báo nữa.
        repeat(index) { pending.removeFirst() }
        return false
    }

    private fun current(): Snapshot? = if (awaitingReference) null else pending.lastOrNull()?.snapshot

    private fun push(snapshot: Snapshot) {
        pending.addLast(Entry(snapshot, clock()))
        expire()
    }

    // Ô nhập gộp bản báo (Compose, Chromium) thì có vị trí không bao giờ được báo; để lâu nó sẽ nuốt nhầm một lần chạm.
    private fun expire() {
        val expiredBefore = clock() - MAX_AGE_MS
        while (pending.size > 1 && pending.first().at < expiredBefore) pending.removeFirst()
    }

    private companion object {
        const val NONE = -1
        const val MAX_AGE_MS = 1_000L
    }
}
