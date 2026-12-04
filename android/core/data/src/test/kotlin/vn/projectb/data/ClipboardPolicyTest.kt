package vn.projectb.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClipboardPolicyTest {
    private fun item(id: Long, createdAt: Long, pinned: Boolean = false) = ClipboardItem(id, "t$id", pinned, createdAt)

    @Test
    fun pinnedFirstThenNewestUnexpiredUpToLimit() {
        val policy = ClipboardPolicy(maxItems = 2, expiryMinutes = 60)
        val now = 10 * HOUR
        val items = listOf(
            item(1, now - 2 * HOUR),
            item(2, now - 1_000),
            item(3, now - 2_000),
            item(4, now - 3_000),
            item(5, now - 5 * HOUR, pinned = true),
        )
        assertEquals(listOf(5L, 2L, 3L), policy.visible(items, now).map { it.id })
    }

    @Test
    fun zeroExpiryKeepsItemsForever() {
        val policy = ClipboardPolicy(maxItems = 50, expiryMinutes = 0)
        assertNull(policy.expiryMs)
        assertFalse(policy.isExpired(item(1, 0), 1_000 * HOUR))
    }

    @Test
    fun itemExpiresExactlyAtItsLifetime() {
        val policy = ClipboardPolicy(maxItems = 50, expiryMinutes = 60)
        assertFalse(policy.isExpired(item(1, 0), HOUR - 1))
        assertTrue(policy.isExpired(item(1, 0), HOUR))
        assertFalse(policy.isExpired(item(1, 0, pinned = true), 100 * HOUR))
    }

    @Test
    fun fromSettings() {
        val settings = KeyboardSettings(clipboardMaxItems = 20, clipboardExpiryMinutes = 15)
        assertEquals(ClipboardPolicy(20, 15), ClipboardPolicy.from(settings))
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
