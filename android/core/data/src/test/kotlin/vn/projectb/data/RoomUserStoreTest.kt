package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomUserStoreTest {
    private lateinit var db: KeyboardDatabase

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    // Unconfined: lệnh ghi chạy ngay trong luồng test nên đọc lại thấy liền.
    private fun store() = RoomUserStore(db.learning(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test
    fun recordPersistsAcrossReload() = runTest {
        val first = store()
        first.load()
        first.record(null, "Xin")
        first.record("xin", "chào")
        first.record("xin", "chào")
        val second = store()
        second.load()
        assertEquals(1, second.unigramCount("xin"))
        assertEquals(2, second.unigramCount("chào"))
        assertEquals(2, second.bigramCount("xin", "chào"))
    }

    @Test
    fun storesDecomposedInputComposed() = runTest {
        val first = store()
        first.load()
        first.record(null, "Việt")
        first.record("Việt", "Nam")
        first.addPersonal("phở")
        assertEquals(setOf("việt", "nam"), db.learning().unigrams().map { it.word }.toSet())
        assertEquals(listOf("việt" to "nam"), db.learning().bigrams().map { it.prev to it.word })
        assertEquals(listOf("phở"), db.learning().personalWords().map { it.word })
    }

    @Test
    fun personalAndRemovedWordsPersist() = runTest {
        val first = store()
        first.load()
        first.addPersonal("Grab")
        repeat(2) { first.record(null, "cơm") }
        first.removeWord("cơm")
        val second = store()
        second.load()
        assertTrue(second.isKnown("grab"))
        assertTrue(second.isBlocked("cơm"))
        assertEquals(0, second.unigramCount("cơm"))
    }

    @Test
    fun clearLearnedWipesEverything() = runTest {
        val first = store()
        first.load()
        first.record("a", "b")
        first.addPersonal("x")
        first.clearLearned()
        assertEquals(0, first.unigramCount("b"))
        val second = store()
        second.load()
        assertEquals(0, second.unigramCount("b"))
        assertEquals(0, second.bigramCount("a", "b"))
        assertFalse(second.isKnown("x"))
    }
}
