package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyRepeatTest {
    @Test
    fun startsSlow() = assertEquals(100L, KeyRepeat.intervalMs(0))

    @Test
    fun endsFastAndStaysThere() {
        assertEquals(30L, KeyRepeat.intervalMs(1_000))
        assertEquals(30L, KeyRepeat.intervalMs(60_000))
    }

    @Test
    fun neverSlowsDown() {
        var previous = Long.MAX_VALUE
        for (held in 0L..1_500L step 50) {
            val interval = KeyRepeat.intervalMs(held)
            assertTrue(interval <= previous)
            previous = interval
        }
    }
}
