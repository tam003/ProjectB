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
    fun readFailureFallsBackToDefaultsThenRetriesOnce() = runBlocking<Unit> {
        var collections = 0
        val source = flow {
            collections++
            if (collections == 1) {
                emit(mapOf("xyz" to "xin chào"))
                throw IOException("CSDL bận")
            }
            emit(mapOf("abc" to "anh biết chưa"))
        }
        syncShortcuts(source, { applied += it }, retryDelayMs = 0) { _, _ -> errors++ }
        assertEquals(listOf(mapOf("xyz" to "xin chào"), ShortcutExpander.DEFAULTS, mapOf("abc" to "anh biết chưa")), applied)
        assertEquals(1, errors)
    }

    @Test
    fun repeatedReadFailureStopsOnDefaults() = runBlocking<Unit> {
        syncShortcuts(flow<Map<String, String>> { throw IOException("CSDL hỏng") }, { applied += it }, retryDelayMs = 0) { _, _ -> errors++ }
        assertEquals(listOf(ShortcutExpander.DEFAULTS, ShortcutExpander.DEFAULTS), applied)
        assertEquals(2, errors)
    }

    @Test
    fun applyFailureFallsBackToDefaultsAndKeepsListening() = runBlocking<Unit> {
        val bad = mapOf("bad" to "x")
        syncShortcuts(flowOf(mapOf("a" to "b"), bad, mapOf("c" to "d")), {
            if (it == bad) throw IllegalStateException("hỏng")
            applied += it
        }, retryDelayMs = 0) { _, _ -> errors++ }
        assertEquals(listOf(mapOf("a" to "b"), ShortcutExpander.DEFAULTS, mapOf("c" to "d")), applied)
        assertEquals(1, errors)
    }
}
