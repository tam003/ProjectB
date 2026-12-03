package vn.projectb.keyboard.input

class ShiftState(private val doubleTapMs: Long = 300) {
    enum class Mode { OFF, ONCE, LOCKED }

    var mode: Mode = Mode.OFF
        private set

    val isUpper: Boolean get() = mode != Mode.OFF

    private var lastTapAt: Long? = null

    // ONCE do tự viết hoa đầu câu (không phải do người dùng nhấn Shift).
    private var onceFromAutoCaps = false

    // Người dùng đã huỷ viết hoa tự động; giữ đến ký tự kế tiếp để service gọi lại setAutoCaps(true) không bật lại.
    private var autoCapsCancelled = false

    /** [now] phải là đồng hồ đơn điệu (`SystemClock.uptimeMillis()`); đồng hồ lùi sẽ bị tính là nhấn nhanh. */
    fun onShiftTap(now: Long) {
        val quick = lastTapAt?.let { now - it <= doubleTapMs } == true
        when (mode) {
            Mode.OFF -> {
                mode = Mode.ONCE
                onceFromAutoCaps = false
            }
            Mode.ONCE -> {
                // ONCE tự động: một lần nhấn là huỷ, không xét nhấn đôi.
                if (quick && !onceFromAutoCaps) {
                    mode = Mode.LOCKED
                } else {
                    mode = Mode.OFF
                    autoCapsCancelled = true
                }
                onceFromAutoCaps = false
            }
            Mode.LOCKED -> mode = Mode.OFF
        }
        lastTapAt = now
    }

    /** Nhấn giữ Shift: khoá chữ hoa. */
    fun lock() {
        mode = Mode.LOCKED
        onceFromAutoCaps = false
        lastTapAt = null
    }

    /** Sang ô nhập mới: không mang Shift/Caps Lock của ô cũ sang. */
    fun reset() {
        mode = Mode.OFF
        onceFromAutoCaps = false
        autoCapsCancelled = false
        lastTapAt = null
    }

    fun onCharacterTyped() {
        if (mode == Mode.ONCE) mode = Mode.OFF
        onceFromAutoCaps = false
        autoCapsCancelled = false
        lastTapAt = null
    }

    fun setAutoCaps(enabled: Boolean) {
        if (mode == Mode.LOCKED) return
        if (enabled) {
            if (mode == Mode.OFF && !autoCapsCancelled) {
                mode = Mode.ONCE
                onceFromAutoCaps = true
                lastTapAt = null
            }
        } else if (mode == Mode.ONCE && onceFromAutoCaps) {
            // Chỉ gỡ ONCE do tự viết hoa; ONCE do người dùng nhấn Shift thì giữ nguyên.
            mode = Mode.OFF
            onceFromAutoCaps = false
            lastTapAt = null
        }
        // Không đổi gì thì không reset lastTapAt, để nhấn đôi vẫn tính được khi service gọi xen giữa hai lần nhấn.
    }
}
