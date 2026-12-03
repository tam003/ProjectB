package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals

class ShiftStateTest {
    @Test
    fun singleTapIsOneShotAndDoubleTapLocks() {
        val shift = ShiftState()
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.onShiftTap(now = 1_100)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onShiftTap(now = 2_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun slowSecondTapTurnsOff() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun typingClearsOneShotButNotLock() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onCharacterTyped()
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 1_000)
        shift.onShiftTap(now = 1_100)
        shift.onCharacterTyped()
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun autoCapsNeverOverridesLock() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 100)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }
}
