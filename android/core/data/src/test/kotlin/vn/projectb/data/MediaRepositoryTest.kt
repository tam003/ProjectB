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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @Test
    fun unsafeLocalPathIsRejectedAndValidSha256FilenameIsAccepted() = runTest {
        val repository = repository()
        val unsafePaths = listOf("../evil", "..", ".", "sub/a.webp", "sub\\a.webp", "bad\u0000.webp", "   ")
        for (unsafe in unsafePaths) {
            val dirty = item("sha", addedAt = 1).copy(id = 42L, localPath = unsafe)
            assertNull(repository.fileOrNull(dirty), "Phải từ chối localPath không an toàn: $unsafe")
            assertEquals(File(dir, ".online-42"), repository.fileOf(dirty))
            assertFalse(repository.add(dirty))
            assertFailsWith<IllegalArgumentException> {
                repository.markDownloaded(1L, unsafe, "a".repeat(64), 10L, "image/webp")
            }
        }

        val bookmarkId = repository.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = "../evil",
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 100,
                sha256 = "a".repeat(64),
                addedAt = 10L,
                remoteId = "srv-unsafe",
                fullUrl = "https://store.example.vn/a.webp",
            ),
        )
        val storedBookmark = assertNotNull(repository.findById(bookmarkId))
        assertNull(storedBookmark.localPath)

        // Tên tệp theo SHA-256 đầy đủ (69 ký tự) phải được chấp nhận bình thường.
        val validShaName = "${"a".repeat(64)}.webp"
        assertEquals(1, repository.markDownloaded(bookmarkId, validShaName, "a".repeat(64), 100L, "image/webp"))
        val downloaded = assertNotNull(repository.findById(bookmarkId))
        assertEquals(File(dir, validShaName), repository.fileOrNull(downloaded))
    }

    @Test
    fun deleteReadsFreshLocalPathFromDbAndCleansOrphanTags() = runTest {
        val repository = MediaRepository(db.media(), dir, tagDao = db.tags()) { now }
        val tags = TagRepository(db.tags())

        val id1 = repository.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 100,
                sha256 = "1".repeat(64),
                addedAt = 1L,
                remoteId = "srv-stale-1",
                fullUrl = "https://store.example.vn/1.webp",
            ),
        )
        val stale1 = assertNotNull(repository.findById(id1))
        assertNull(stale1.localPath)
        tags.setTagsForItem(id1, listOf("tag riêng 1"))

        val file1 = File(dir, "${"1".repeat(64)}.webp").apply { writeText("img1") }
        assertEquals(1, repository.markDownloaded(id1, file1.name, "1".repeat(64), 4L, "image/webp"))

        // Gọi delete với bản chụp cũ (localPath == null) vẫn phải đọc đường dẫn mới nhất từ DB và xoá file1 + tag mồ côi.
        repository.delete(stale1)
        assertNull(repository.findById(id1))
        assertFalse(file1.exists())
        assertTrue(tags.observeAllTags().first().isEmpty())

        // Tương tự cho deleteItems(listOf(stale2)).
        val id2 = repository.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/gif",
                width = 100,
                height = 100,
                sizeBytes = 200,
                sha256 = "2".repeat(64),
                addedAt = 2L,
                remoteId = "srv-stale-2",
                fullUrl = "https://store.example.vn/2.gif",
            ),
        )
        val stale2 = assertNotNull(repository.findById(id2))
        tags.setTagsForItem(id2, listOf("tag riêng 2"))
        val file2 = File(dir, "${"2".repeat(64)}.gif").apply { writeText("img2") }
        assertEquals(1, repository.markDownloaded(id2, file2.name, "2".repeat(64), 4L, "image/gif"))

        repository.deleteItems(listOf(stale2))
        assertNull(repository.findById(id2))
        assertFalse(file2.exists())
        assertTrue(tags.observeAllTags().first().isEmpty())
    }
}
