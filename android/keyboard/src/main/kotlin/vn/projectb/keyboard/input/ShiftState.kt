package vn.projectb.keyboard.input

class ShiftState(private val doubleTapMs: Long = 300) {
    enum class Mode { OFF, ONCE, LOCKED }

    var mode: Mode = Mode.OFF
        private set

    val isUpper: Boolean get() = mode != Mode.OFF

    private var lastTapAt: Long? = null

    fun onShiftTap(now: Long) {
        val quick = lastTapAt?.let { now - it <= doubleTapMs } == true
        mode = when (mode) {
            Mode.OFF -> Mode.ONCE
            Mode.ONCE -> if (quick) Mode.LOCKED else Mode.OFF
            Mode.LOCKED -> Mode.OFF
        }
        lastTapAt = now
    }

    fun onCharacterTyped() {
        if (mode == Mode.ONCE) mode = Mode.OFF
    }

    fun setAutoCaps(enabled: Boolean) {
        if (mode != Mode.LOCKED) mode = if (enabled) Mode.ONCE else Mode.OFF
    }
}
