package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
class MediaRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private lateinit var dir: File
    private var now = 1_000L

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        dir = File(context.cacheDir, "media-repo-test").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun close() = db.close()

    private fun repository() = MediaRepository(db.media(), dir) { now }

    private fun item(sha: String, addedAt: Long) = MediaItem(
        kind = MediaKind.GIF,
        source = MediaSource.LOCAL_IMPORT,
        localPath = "$sha.gif",
        mime = "image/gif",
        width = 10,
        height = 10,
        sizeBytes = 100,
        sha256 = sha,
        addedAt = addedAt,
    )

    @Test
    fun usedFirstThenNewestAdded() = runTest {
        val repository = repository()
        repository.add(item("a", addedAt = 1))
        repository.add(item("b", addedAt = 2))
        repository.add(item("c", addedAt = 3))
        assertEquals(listOf("c", "b", "a"), repository.items.first().map { it.sha256 })
        now = 50
        repository.markUsed(repository.items.first().first { it.sha256 == "a" }.id)
        assertEquals(listOf("a", "c", "b"), repository.items.first().map { it.sha256 })
        val used = repository.items.first().first()
        assertEquals(1, used.useCount)
        assertEquals(50L, used.lastUsedAt)
    }

    @Test
    fun sameShaIsNotAddedTwice() = runTest {
        val repository = repository()
        assertTrue(repository.add(item("a", addedAt = 1)))
        assertFalse(repository.add(item("a", addedAt = 2)))
        assertEquals(1, repository.count.first())
        assertEquals("a", repository.findBySha("a")?.sha256)
    }

    @Test
    fun deleteRemovesRowAndFile() = runTest {
        val repository = repository()
        repository.add(item("a", addedAt = 1))
        val stored = repository.items.first().single()
        val file = repository.fileOf(stored).apply { writeText("x") }
        repository.delete(stored)
        assertEquals(0, repository.count.first())
        assertFalse(file.exists())
    }

    @Test
    fun deleteStillRemovesFileWhenCoroutineCancelledAfterDbDelete() = runTest {
        val realDao = db.media()
        lateinit var job: Job
        val cancellingDao = object : MediaDao by realDao {
            override suspend fun delete(id: Long) {
                realDao.delete(id)
                job.cancel()
            }
        }
        val repository = MediaRepository(cancellingDao, dir) { now }
        repository.add(item("a", addedAt = 1))
        val stored = repository.items.first().single()
        val file = repository.fileOf(stored).apply { writeText("x") }

        job = launch { repository.delete(stored) }
        job.join()

        assertEquals(0, repository.count.first())
        assertFalse(file.exists())
    }
}
