package vn.projectb.keyboard.view

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.VisibleForTesting

/**
 * Rung khi chạm của các view bàn phím. Tắt trong cài đặt thì không gọi gì cả; bật thì theo kiểu rung của hệ thống
 * (không xin quyền VIBRATE; hệ thống tắt rung khi chạm thì cũng không rung, app không vượt được từ Android 13).
 */
class KeyHaptics(private val view: View) {
    var enabled: Boolean = true

    @VisibleForTesting
    internal var perform: (Int) -> Unit = { view.performHapticFeedback(it) }

    fun tap() = emit(HapticFeedbackConstants.KEYBOARD_TAP)

    fun tick() = emit(HapticFeedbackConstants.CLOCK_TICK)

    private fun emit(constant: Int) {
        if (enabled) perform(constant)
    }
}
