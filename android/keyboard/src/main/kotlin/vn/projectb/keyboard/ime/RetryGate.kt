package vn.projectb.keyboard.ime

/** Giãn các lần thử lại sau khi lỗi: tối đa một lần mỗi [intervalMs], trừ khi [open] (vd. vừa mở khoá máy). */
internal class RetryGate(private val clock: () -> Long, private val intervalMs: Long) {
    private var failedAt: Long? = null

    fun allows(): Boolean = failedAt.let { it == null || clock() - it >= intervalMs }

    fun onFailure() {
        failedAt = clock()
    }

    fun open() {
        failedAt = null
    }
}
