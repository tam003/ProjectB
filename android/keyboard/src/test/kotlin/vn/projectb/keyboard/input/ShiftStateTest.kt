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

    @Test
    fun autoCapsOffKeepsManualOneShot() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun autoCapsOffBetweenTapsStillAllowsDoubleTapLock() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.setAutoCaps(false)
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun userCancelOfAutoCapsSticksUntilNextCharacter() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onCharacterTyped()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun staleTapDoesNotLockAfterAutoCaps() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onShiftTap(now = 100)
        shift.onShiftTap(now = 1_000)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 1_200)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun staleTapDoesNotLockAfterCharacter() {
        val shift = ShiftState()
        shift.onShiftTap(now = 0)
        shift.onCharacterTyped()
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }

    @Test
    fun autoOneShotThenTwoQuickTapsFromOffLocks() {
        val shift = ShiftState()
        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
        shift.onShiftTap(now = 100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
        shift.onShiftTap(now = 200)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
    }

    @Test
    fun lockSetsLockedAndTapUnlocks() {
        val shift = ShiftState()
        shift.lock()
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onCharacterTyped()
        shift.setAutoCaps(false)
        assertEquals(ShiftState.Mode.LOCKED, shift.mode)
        shift.onShiftTap(now = 0)
        assertEquals(ShiftState.Mode.OFF, shift.mode)
    }

    @Test
    fun resetClearsModeCancelAndPendingTap() {
        val shift = ShiftState()
        shift.lock()
        shift.reset()
        assertEquals(ShiftState.Mode.OFF, shift.mode)

        shift.setAutoCaps(true)
        shift.onShiftTap(now = 0)
        shift.reset()
        shift.setAutoCaps(true)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)

        shift.reset()
        shift.onShiftTap(now = 1_000)
        shift.reset()
        shift.onShiftTap(now = 1_100)
        assertEquals(ShiftState.Mode.ONCE, shift.mode)
    }
}
