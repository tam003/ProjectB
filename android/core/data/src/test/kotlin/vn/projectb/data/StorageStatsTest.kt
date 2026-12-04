package vn.projectb.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageStatsTest {
    private lateinit var db: KeyboardDatabase
    private lateinit var rootDir: File
    private lateinit var mediaDir: File
    private lateinit var themesDir: File
    private lateinit var cacheRootDir: File
    private lateinit var media: MediaRepository
    private lateinit var packs: PackRepository
    private lateinit var stats: StorageStatsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        rootDir = File(context.cacheDir, "storage-stats-test").apply {
            deleteRecursively()
            mkdirs()
        }
        mediaDir = File(rootDir, "media").apply { mkdirs() }
        themesDir = File(rootDir, "themes").apply { mkdirs() }
        cacheRootDir = File(rootDir, "cache").apply { mkdirs() }
        media = MediaRepository(db.media(), mediaDir)
        packs = PackRepository(db.packs())
        stats = StorageStatsRepository(
            context = context,
            media = media,
            packs = packs,
            themesDir = themesDir,
            cacheRootDir = cacheRootDir,
            io = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
        rootDir.deleteRecursively()
    }

    @Test
    fun computesTotalAndPerPackBytesClearsCachesAndRemovesServerFiles() = runTest {
        val fServer1 = File(mediaDir, "s1.webp").apply { writeBytes(ByteArray(1000) { 1 }) }
        val fServer2 = File(mediaDir, "s2.webp").apply { writeBytes(ByteArray(2500) { 2 }) }
        val fLocal = File(mediaDir, "local.gif").apply { writeBytes(ByteArray(500) { 3 }) }

        File(File(themesDir, "t1").apply { mkdirs() }, "theme.json").writeBytes(ByteArray(400) { 4 })
        File(File(cacheRootDir, StorageStatsRepository.CACHE_PREVIEW).apply { mkdirs() }, "p1").writeBytes(ByteArray(300))
        File(File(cacheRootDir, StorageStatsRepository.CACHE_SEND).apply { mkdirs() }, "s1").writeBytes(ByteArray(200))
        File(File(cacheRootDir, StorageStatsRepository.CACHE_CATALOG).apply { mkdirs() }, "c1").writeBytes(ByteArray(150))
        File(File(cacheRootDir, StorageStatsRepository.CACHE_THEME_DOWNLOADS).apply { mkdirs() }, "td1").writeBytes(ByteArray(250))
        val unrelatedCache = File(cacheRootDir, "other.tmp").apply { writeBytes(ByteArray(999)) }

        val idServer1 = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = fServer1.name,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 1000,
                sha256 = "sha-s1",
                addedAt = 1L,
                remoteId = "r-s1",
                fullUrl = "https://keyboard.tam003.cloud/s1.webp",
            ),
        )
        val idServerOnlineOnly = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 1200,
                sha256 = "sha-s-online",
                addedAt = 2L,
                remoteId = "r-s-online",
                fullUrl = "https://keyboard.tam003.cloud/s-online.webp",
            ),
        )
        val idServer2 = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                localPath = fServer2.name,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 2500,
                sha256 = "sha-s2",
                addedAt = 3L,
                remoteId = "r-s2",
                fullUrl = "https://keyboard.tam003.cloud/s2.webp",
            ),
        )
        assertTrue(
            media.add(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = fLocal.name,
                    mime = "image/gif",
                    width = 100,
                    height = 100,
                    sizeBytes = 500,
                    sha256 = "sha-local",
                    addedAt = 4L,
                ),
            ),
        )
        val idLocal = assertNotNull(media.findBySha("sha-local")).id

        val serverPackId = packs.upsertServerPack("pack-1", "Bộ Máy Chủ", version = 1)
        packs.addItemsToPack(serverPackId, listOf(idServer1, idServerOnlineOnly, idLocal))

        val userPackId = packs.createUserPack("Bộ Cá Nhân")
        packs.addItemsToPack(userPackId, listOf(idServer2))

        val summary = stats.computeSummary()
        assertEquals(4000L, summary.mediaBytes)
        assertEquals(400L, summary.themesBytes)
        assertEquals(900L, summary.cacheBytes)
        assertEquals(5300L, summary.totalBytes)
        assertEquals(2, summary.packs.size)

        val serverPackUsage = summary.packs.first { it.packId == serverPackId }
        assertEquals("Bộ Máy Chủ", serverPackUsage.packName)
        assertEquals(PackSource.SERVER, serverPackUsage.source)
        assertEquals(3, serverPackUsage.totalItems)
        assertEquals(2, serverPackUsage.downloadedItems)
        assertEquals(1, serverPackUsage.downloadedServerItems)
        assertEquals(1500L, serverPackUsage.bytes)

        val userPackUsage = summary.packs.first { it.packId == userPackId }
        assertEquals(PackSource.USER, userPackUsage.source)
        assertEquals(1, userPackUsage.totalItems)
        assertEquals(1, userPackUsage.downloadedItems)
        assertEquals(1, userPackUsage.downloadedServerItems)
        assertEquals(2500L, userPackUsage.bytes)

        // Dọn bộ nhớ đệm chỉ xoá preview/send/catalog/theme-downloads, không đụng tệp cache khác hay media/themes.
        stats.clearCaches()
        val afterClearCache = stats.computeSummary()
        assertEquals(0L, afterClearCache.cacheBytes)
        assertEquals(4000L, afterClearCache.mediaBytes)
        assertEquals(400L, afterClearCache.themesBytes)
        assertTrue(unrelatedCache.exists())
        assertFalse(File(cacheRootDir, StorageStatsRepository.CACHE_THEME_DOWNLOADS).exists())

        // Xoá file server trong serverPackId: chỉ xoá s1.webp (giữ đánh dấu), giữ nguyên local.gif và s2.webp.
        val removedInPack = stats.removeDownloadedServerFilesInPack(serverPackId)
        assertEquals(1, removedInPack)
        assertFalse(fServer1.exists())
        assertTrue(fLocal.exists())
        assertTrue(fServer2.exists())
        assertFalse(assertNotNull(media.findById(idServer1)).isDownloaded)
        assertEquals(3000L, stats.computeSummary().mediaBytes)

        // Xoá toàn bộ file server còn lại (s2.webp), vẫn giữ nguyên local.gif.
        val removedAll = stats.removeAllDownloadedServerFiles()
        assertEquals(1, removedAll)
        assertFalse(fServer2.exists())
        assertTrue(fLocal.exists())
        assertFalse(assertNotNull(media.findById(idServer2)).isDownloaded)
        assertEquals(500L, stats.computeSummary().mediaBytes)
    }
}
