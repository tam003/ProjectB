package vn.projectb.keyboard.ime

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import vn.projectb.suggest.DictionaryWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class DictionaryCacheTest {
    private val bytes = ByteArrayOutputStream().also { DictionaryWriter.write(mapOf("không" to 10L), emptyMap(), it) }.toByteArray()
    private val errors = mutableListOf<String>()
    private val loadedPaths = mutableListOf<String>()

    private fun cache(open: (String) -> InputStream) = DictionaryCache(
        CoroutineScope(SupervisorJob()),
        Dispatchers.Unconfined,
        open,
        { path, _ -> errors += path },
        { path, _ -> loadedPaths += path },
    )

    @Test
    fun loadsOnceAndSharesTheResult() = runBlocking<Unit> {
        var opens = 0
        val cache = cache {
            opens++
            ByteArrayInputStream(bytes)
        }
        val first = cache.get("vi").await()
        assertNotNull(first)
        assertSame(first, cache.get("vi").await())
        assertEquals(1, opens)
        assertEquals(listOf("vi"), loadedPaths)
    }

    @Test
    fun failedLoadIsRetriedOnlyOnce() = runBlocking<Unit> {
        var opens = 0
        val cache = cache {
            opens++
            throw IOException("thiếu file")
        }
        repeat(3) { assertNull(cache.get("vi").await()) }
        assertEquals(2, opens)
        assertEquals(listOf("vi", "vi"), errors)
    }

    @Test
    fun retryAfterTransientFailureKeepsTheDictionary() = runBlocking<Unit> {
        var opens = 0
        val cache = cache {
            opens++
            if (opens == 1) throw IOException("bận") else ByteArrayInputStream(bytes)
        }
        assertNull(cache.get("vi").await())
        val loaded = cache.get("vi").await()
        assertNotNull(loaded)
        assertSame(loaded, cache.get("vi").await())
        assertEquals(2, opens)
    }

    @Test
    fun errorInOneDictionaryDoesNotStopTheOther() = runBlocking<Unit> {
        val cache = cache { path -> if (path == "vi") throw OutOfMemoryError("hết bộ nhớ") else ByteArrayInputStream(bytes) }
        val vi = cache.get("vi")
        val en = cache.get("en")
        assertNull(vi.await())
        assertNotNull(en.await())
    }

    @Test
    fun corruptFileGivesNoDictionary() = runBlocking<Unit> {
        val cache = cache { ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)) }
        assertNull(cache.get("vi").await())
        assertEquals(listOf("vi"), errors)
        assertEquals(emptyList(), loadedPaths)
    }
}
