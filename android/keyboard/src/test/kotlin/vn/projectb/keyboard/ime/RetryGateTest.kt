package vn.projectb.keyboard.ime

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RetryGateTest {
    private var now = 1_000L
    private val gate = RetryGate({ now }, intervalMs = 30_000L)

    @Test
    fun allowsUntilAFailure() {
        assertTrue(gate.allows())
        gate.onFailure()
        assertFalse(gate.allows())
        now += 29_999L
        assertFalse(gate.allows())
        now += 1L
        assertTrue(gate.allows())
    }

    @Test
    fun openAllowsImmediately() {
        gate.onFailure()
        gate.open()
        assertTrue(gate.allows())
    }
}
