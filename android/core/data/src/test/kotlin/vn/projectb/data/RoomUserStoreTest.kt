package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext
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

    // Bộ điều phối tay: việc chỉ chạy khi test gọi, để dựng đúng thứ tự "đọc Room / ghi / xoá / nạp xong".
    private class ManualDispatcher : CoroutineDispatcher() {
        val queue = ArrayDeque<Runnable>()
        var dispatched = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
            dispatched++
        }

        fun runNext() = queue.removeFirst().run()

        fun runAll() {
            while (queue.isNotEmpty()) runNext()
        }
    }

    private fun manualStore(manual: ManualDispatcher) =
        RoomUserStore(db.learning(), CoroutineScope(Dispatchers.Unconfined), manual)

    @Test
    fun wordsRecordedDuringLoadSurviveTheSnapshot() = runTest {
        db.learning().record(null, "cũ")
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        runCurrent()
        manual.runNext() // đọc xong snapshot (chỉ có "cũ")
        store.record(null, "mới")
        store.record(null, "mới")
        runCurrent() // load nhận snapshot và nạp vào bộ nhớ
        manual.runAll()
        assertTrue(store.isLoaded)
        assertEquals(1, store.unigramCount("cũ"))
        assertEquals(2, store.unigramCount("mới"))
        assertEquals(2, db.learning().unigrams().first { it.word == "mới" }.uses)
    }

    @Test
    fun clearDuringLoadIsNotUndoneBySnapshot() = runTest {
        db.learning().record("a", "b")
        db.learning().putPersonal(PersonalWord("x", blocked = false))
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        runCurrent()
        manual.runNext() // snapshot còn dữ liệu cũ
        store.clearLearned()
        store.record(null, "sau")
        runCurrent()
        manual.runAll()
        assertEquals(0, store.unigramCount("b"))
        assertFalse(store.isKnown("x"))
        assertEquals(1, store.unigramCount("sau"))
        assertEquals(listOf("sau"), db.learning().unigrams().map { it.word })
        assertEquals(emptyList(), db.learning().bigrams())
        assertEquals(emptyList(), db.learning().personalWords())
    }

    @Test
    fun concurrentLoadsReadRoomOnce() = runTest {
        val manual = ManualDispatcher()
        val store = manualStore(manual)
        launch { store.load() }
        launch { store.load() }
        runCurrent()
        manual.runAll()
        runCurrent()
        manual.runAll()
        assertTrue(store.isLoaded)
        assertEquals(1, manual.dispatched)
    }

    @Test
    fun loadPrunesRareRowsButKeepsPersonalWords() = runTest {
        val dao = db.learning()
        repeat(3) { dao.record("a", "hay") }
        repeat(2) { dao.record("a", "vừa") }
        dao.record("a", "typo")
        dao.record("b", "riêng")
        dao.putPersonal(PersonalWord("riêng", blocked = false))
        dao.putPersonal(PersonalWord("cấm", blocked = true))
        val store = RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, maxUnigrams = 2, maxBigrams = 2)
        assertTrue(store.load())
        assertEquals(setOf("hay", "vừa", "riêng"), dao.unigrams().map { it.word }.toSet())
        assertEquals(setOf("a" to "hay", "a" to "vừa", "b" to "riêng"), dao.bigrams().map { it.prev to it.word }.toSet())
        assertEquals(0, store.unigramCount("typo"))
        assertTrue(store.isKnown("riêng"))
        assertTrue(store.isBlocked("cấm"))
    }

    @Test
    fun loadReturnsFalseWhenRoomFailsAndCanRetry() = runTest {
        val real = db.learning()
        var broken = true
        val dao = object : LearningDao() {
            override fun unigrams() = if (broken) throw android.database.sqlite.SQLiteException("khoá") else real.unigrams()
            override fun bigrams() = real.bigrams()
            override fun personalWords() = real.personalWords()
            override fun insertUnigram(row: LearnedUnigram) = real.insertUnigram(row)
            override fun bumpUnigram(word: String) = real.bumpUnigram(word)
            override fun insertBigram(row: LearnedBigram) = real.insertBigram(row)
            override fun bumpBigram(prev: String, word: String) = real.bumpBigram(prev, word)
            override fun putPersonal(row: PersonalWord) = real.putPersonal(row)
            override fun deleteUnigram(word: String) = real.deleteUnigram(word)
            override fun deleteBigramsWith(word: String) = real.deleteBigramsWith(word)
            override fun deleteAllUnigrams() = real.deleteAllUnigrams()
            override fun deleteAllBigrams() = real.deleteAllBigrams()
            override fun deleteAllPersonal() = real.deleteAllPersonal()
            override fun pruneUnigrams(keep: Int) = real.pruneUnigrams(keep)
            override fun pruneBigrams(keep: Int) = real.pruneBigrams(keep)
        }
        real.record(null, "cũ")
        val store = RoomUserStore(dao, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
        assertFalse(store.load())
        assertFalse(store.isLoaded)
        broken = false
        assertTrue(store.load())
        assertEquals(1, store.unigramCount("cũ"))
    }
}
