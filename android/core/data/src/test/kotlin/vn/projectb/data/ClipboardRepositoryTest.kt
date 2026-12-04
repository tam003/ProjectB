package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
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
class ClipboardRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private var now = 1_000_000L
    private val policy = ClipboardPolicy(maxItems = 2, expiryMinutes = 60)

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

    private fun repository() = ClipboardRepository(db.clipboard()) { now }

    private suspend fun ClipboardRepository.texts() = items(policy).first().map { it.text }

    @Test
    fun newestFirstAndCopyingAgainMovesToTop() = runTest {
        val repository = repository()
        repository.add("một", policy)
        now += 1
        repository.add("hai", policy)
        now += 1
        repository.add("một", policy)
        assertEquals(listOf("một", "hai"), repository.texts())
    }

    @Test
    fun trimsUnpinnedButKeepsPinned() = runTest {
        val repository = repository()
        repository.add("a", policy)
        repository.setPinned(repository.items(policy).first().single().id, true)
        for (text in listOf("b", "c", "d")) {
            now += 1
            repository.add(text, policy)
        }
        assertEquals(listOf("a", "d", "c"), repository.texts())
        assertEquals(3, db.clipboard().observeAll().first().size)
    }

    @Test
    fun expiredItemsHideAndAreDeletedOnNextAdd() = runTest {
        val repository = repository()
        repository.add("cũ", policy)
        now += 61 * MINUTE
        assertEquals(emptyList(), repository.texts())
        repository.add("mới", policy)
        assertEquals(listOf("mới"), db.clipboard().observeAll().first().map { it.text })
    }

    @Test
    fun rejectsBlankAndOverlongText() = runTest {
        val repository = repository()
        assertFalse(repository.add("  \n ", policy))
        assertFalse(repository.add("x".repeat(ClipboardRepository.MAX_TEXT_LENGTH + 1), policy))
        assertTrue(repository.add("x".repeat(ClipboardRepository.MAX_TEXT_LENGTH), policy))
        assertEquals(1, repository.texts().size)
    }

    @Test
    fun deleteAndClearUnpinned() = runTest {
        val repository = repository()
        repository.add("giữ", policy)
        val kept = repository.items(policy).first().single().id
        repository.setPinned(kept, true)
        now += 1
        repository.add("bỏ", policy)
        now += 1
        repository.add("xoá", policy)
        repository.delete(repository.items(policy).first().first { it.text == "xoá" }.id)
        assertEquals(listOf("giữ", "bỏ"), repository.texts())
        repository.clearUnpinned()
        assertEquals(listOf("giữ"), repository.texts())
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
