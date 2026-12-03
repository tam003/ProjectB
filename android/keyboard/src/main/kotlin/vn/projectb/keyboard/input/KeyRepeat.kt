package vn.projectb.keyboard.input

/** Nhịp lặp phím giữ (xoá lùi) nhanh dần: chậm lúc đầu để xoá từng ký tự được, rồi tăng tốc khi giữ lâu. */
object KeyRepeat {
    private const val SLOW_MS = 100L
    private const val FAST_MS = 30L
    private const val RAMP_MS = 1_000L

    /** [heldMs] là thời gian đã lặp (tính từ lần lặp đầu, không gồm độ trễ nhấn giữ). */
    fun intervalMs(heldMs: Long): Long {
        val t = heldMs.coerceIn(0L, RAMP_MS)
        return SLOW_MS - (SLOW_MS - FAST_MS) * t / RAMP_MS
    }
}
