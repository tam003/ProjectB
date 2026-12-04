package vn.projectb.keyboard.input

import kotlin.math.abs
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.PlacedKey

/**
 * Quyết định một ngón đang giữ phím làm gì: gõ, lặp, nhấn giữ, mở bảng ký tự, vuốt dời con trỏ, vuốt xoá từ.
 * Không biết thời gian hay Android: view báo sự kiện chạm và lúc hết giờ nhấn giữ, rồi làm theo các [Action] trả về.
 */
class KeyTouchHandler(
    private val touchSlop: Float,
    private val cursorStep: Float,
    private val deleteStep: Float,
) {
    enum class LongPress { NONE, CONSUMED, POPUP }

    sealed interface Action {
        data class Fire(val key: PlacedKey) : Action

        /** Ngón trượt sang phím khác: view vẽ lại và hẹn giờ nhấn giữ từ đầu. */
        data class Slide(val key: PlacedKey) : Action

        data class StartRepeat(val key: PlacedKey) : Action

        data object StopRepeat : Action

        /** Số bước dời con trỏ kể từ lần báo trước; âm là sang trái. */
        data class MoveCursor(val steps: Int) : Action

        data object DeleteWord : Action

        data class OpenPopup(val key: PlacedKey) : Action

        data class PopupMove(val x: Float, val y: Float) : Action

        data object PopupCommit : Action

        data object PopupDismiss : Action
    }

    private enum class State { IDLE, PRESSED, CURSOR, DELETING, REPEATING, POPUP, CONSUMED }

    private var state = State.IDLE
    private var downX = 0f
    private var anchorX = 0f
    private var steps = 0
    private var longPressTimedOut = false

    var pressed: PlacedKey? = null
        private set

    val isActive: Boolean get() = state != State.IDLE

    /** View cần đang hẹn giờ nhấn giữ khi true, và huỷ hẹn khi false. */
    val awaitingLongPress: Boolean get() = state == State.PRESSED && !longPressTimedOut

    fun down(key: PlacedKey, x: Float): List<Action> {
        reset()
        state = State.PRESSED
        pressed = key
        downX = x
        return emptyList()
    }

    fun move(x: Float, y: Float, inside: Boolean, keyAt: (Float, Float) -> PlacedKey?): List<Action> {
        val key = pressed ?: return emptyList()
        return when (state) {
            State.PRESSED -> movePressed(key, x, y, inside, keyAt)
            State.CURSOR -> cursorSteps(x)
            State.DELETING -> deleteSteps(x)
            State.POPUP -> listOf(Action.PopupMove(x, y))
            else -> emptyList()
        }
    }

    private fun movePressed(key: PlacedKey, x: Float, y: Float, inside: Boolean, keyAt: (Float, Float) -> PlacedKey?): List<Action> {
        val dx = x - downX
        when (key.spec.code) {
            KeyCode.SPACE -> {
                if (abs(dx) <= touchSlop) return emptyList()
                state = State.CURSOR
                // Tính bước từ mép vùng chạm lệch chứ không từ chỗ chạm, để bước đầu không nhảy ngay khi vừa vượt ngưỡng.
                anchorX = if (dx > 0) downX + touchSlop else downX - touchSlop
                return cursorSteps(x)
            }
            KeyCode.BACKSPACE -> {
                if (dx >= -touchSlop) return emptyList()
                state = State.DELETING
                anchorX = downX - touchSlop
                return deleteSteps(x)
            }
            else -> Unit
        }
        if (!inside) {
            reset()
            return emptyList()
        }
        val under = keyAt(x, y) ?: return emptyList()
        if (under == key) return emptyList()
        pressed = under
        // Đặt lại gốc vuốt khi trượt sang phím mới, tránh vào nhầm vuốt dấu cách / xoá từ theo chỗ chạm cũ.
        downX = x
        longPressTimedOut = false
        return listOf(Action.Slide(under))
    }

    private fun cursorSteps(x: Float): List<Action> {
        val total = ((x - anchorX) / cursorStep).toInt()
        val delta = total - steps
        steps = total
        return if (delta == 0) emptyList() else listOf(Action.MoveCursor(delta))
    }

    // Xoá không hoàn tác được nên chỉ tính quãng xa nhất đã vuốt: kéo ngược lại rồi vuốt tiếp không xoá lặp.
    private fun deleteSteps(x: Float): List<Action> {
        val total = 1 + ((anchorX - x) / deleteStep).toInt().coerceAtLeast(0)
        val delta = total - steps
        if (delta <= 0) return emptyList()
        steps = total
        return List(delta) { Action.DeleteWord }
    }

    fun longPressTimeout(resolve: (PlacedKey) -> LongPress): List<Action> {
        if (!awaitingLongPress) return emptyList()
        val key = pressed ?: return emptyList()
        longPressTimedOut = true
        if (key.spec.code.repeats) {
            state = State.REPEATING
            return listOf(Action.Fire(key), Action.StartRepeat(key))
        }
        return when (resolve(key)) {
            LongPress.POPUP -> {
                state = State.POPUP
                listOf(Action.OpenPopup(key))
            }
            LongPress.CONSUMED -> {
                state = State.CONSUMED
                emptyList()
            }
            LongPress.NONE -> emptyList()
        }
    }

    fun up(): List<Action> {
        val key = pressed
        val actions = when (state) {
            State.PRESSED -> listOfNotNull(key?.let { Action.Fire(it) })
            State.REPEATING -> listOf(Action.StopRepeat)
            State.POPUP -> listOf(Action.PopupCommit)
            else -> emptyList()
        }
        reset()
        return actions
    }

    fun cancel(): List<Action> {
        val actions = when (state) {
            State.REPEATING -> listOf(Action.StopRepeat)
            State.POPUP -> listOf(Action.PopupDismiss)
            else -> emptyList()
        }
        reset()
        return actions
    }

    private fun reset() {
        state = State.IDLE
        pressed = null
        steps = 0
        longPressTimedOut = false
    }
}
