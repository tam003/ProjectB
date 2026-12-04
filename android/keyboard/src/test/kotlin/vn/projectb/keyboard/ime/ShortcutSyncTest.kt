package vn.projectb.keyboard.ime

import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import vn.projectb.suggest.ShortcutExpander
import kotlin.test.Test
import kotlin.test.assertEquals

class ShortcutSyncTest {
    private val applied = mutableListOf<Map<String, String>>()
    private var errors = 0

    @Test
    fun readFailureFallsBackToDefaults() = runBlocking<Unit> {
        syncShortcuts(flow {
            emit(mapOf("xyz" to "xin chào"))
            throw IOException("CSDL hỏng")
        }, { applied += it }) { _, _ -> errors++ }
        assertEquals(listOf(mapOf("xyz" to "xin chào"), ShortcutExpander.DEFAULTS), applied)
        assertEquals(1, errors)
    }

    @Test
    fun applyFailureFallsBackToDefaultsAndKeepsListening() = runBlocking<Unit> {
        val bad = mapOf("bad" to "x")
        syncShortcuts(flowOf(mapOf("a" to "b"), bad, mapOf("c" to "d")), {
            if (it == bad) throw IllegalStateException("hỏng")
            applied += it
        }) { _, _ -> errors++ }
        assertEquals(listOf(mapOf("a" to "b"), ShortcutExpander.DEFAULTS, mapOf("c" to "d")), applied)
        assertEquals(1, errors)
    }
}
