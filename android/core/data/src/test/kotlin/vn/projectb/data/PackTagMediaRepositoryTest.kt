package vn.projectb.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackTagMediaRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private lateinit var dir: File
    private lateinit var media: MediaRepository
    private lateinit var packs: PackRepository
    private lateinit var tags: TagRepository
    private var now = 10_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        dir = File(context.cacheDir, "pack-tag-media-test").apply {
            deleteRecursively()
            mkdirs()
        }
        media = MediaRepository(db.media(), dir) { ++now }
        packs = PackRepository(db.packs()) { ++now }
        tags = TagRepository(db.tags())
    }

    @After
    fun tearDown() {
        db.close()
        dir.deleteRecursively()
    }

    @Test
    fun onlineBookmarkLifecycleDownloadAndRemoveLocalFileKeepBookmark() = runTest {
        val bookmark = MediaItem(
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = null,
            mime = "image/webp",
            width = 512,
            height = 512,
            sizeBytes = 2048,
            sha256 = "sha-server-1",
            addedAt = 100L,
            name = "Mèo vẫy tay",
            remoteId = "srv-1",
            previewUrl = "https://keyboard.tam003.cloud/p/1.webp",
            fullUrl = "https://keyboard.tam003.cloud/f/1.webp",
        )
        val id = media.upsertOnlineBookmark(bookmark)
        assertTrue(id > 0)
        // Trùng (source, remoteId) và trùng sha256 đều trả về đúng id cũ, không tạo bản ghi thứ hai.
        assertEquals(id, media.upsertOnlineBookmark(bookmark.copy(sha256 = null)))
        assertEquals(id, media.upsertOnlineBookmark(bookmark.copy(remoteId = "other-remote")))
        assertEquals(1, media.count.first())

        val storedOnline = assertNotNull(media.findById(id))
        assertFalse(storedOnline.isDownloaded)
        assertTrue(storedOnline.canDownloadOffline)
        assertNull(media.fileOrNull(storedOnline))

        // Tải về máy: ghi file và cập nhật DB.
        val localFile = File(dir, "sha-server-1.webp").apply { writeBytes(ByteArray(333) { 1 }) }
        media.markDownloaded(id, localFile.name, "sha-server-1", 333L, "image/webp")
        val downloaded = assertNotNull(media.findById(id))
        assertTrue(downloaded.isDownloaded)
        assertEquals(localFile, media.fileOrNull(downloaded))

        // Gắn vào bộ và đánh dấu yêu thích để xác nhận xoá file vẫn giữ nguyên metadata/liên kết.
        val packId = packs.upsertServerPack(slug = "meo-pack", name = "Bộ Mèo", version = 1, coverItemId = id)
        packs.addItemsToPack(packId, listOf(id))
        media.setFavorite(id, true)
        tags.setTagsForItem(id, listOf("Mèo", "Vui"))

        assertTrue(media.removeLocalFileKeepBookmark(downloaded))
        assertFalse(localFile.exists())
        val afterRemove = assertNotNull(media.findById(id))
        assertFalse(afterRemove.isDownloaded)
        assertNull(afterRemove.localPath)
        assertTrue(afterRemove.isFavorite)
        assertEquals(listOf(id), packs.observePackItems(packId).first().map { it.id })
        assertEquals(listOf("mèo", "vui"), tags.observeTagsForItem(id).first().map { it.name })

        // Mục nhập cục bộ không bao giờ bị xoá file giữ đánh dấu vì không có nguồn tải lại.
        val localItem = MediaItem(
            kind = MediaKind.GIF,
            source = MediaSource.LOCAL_IMPORT,
            localPath = "local.gif",
            mime = "image/gif",
            width = 100,
            height = 100,
            sizeBytes = 50,
            sha256 = "sha-local-1",
            addedAt = 200L,
            fullUrl = "https://ignored.example/x.gif",
        )
        assertTrue(media.add(localItem))
        val savedLocal = assertNotNull(media.findBySha("sha-local-1"))
        val localAsset = File(dir, "local.gif").apply { writeBytes(ByteArray(50) { 2 }) }
        assertFalse(media.removeLocalFileKeepBookmark(savedLocal))
        assertTrue(localAsset.exists())
        assertTrue(assertNotNull(media.findById(savedLocal.id)).isDownloaded)
    }

    @Test
    fun giphyAndKlipyBookmarksCannotDownloadOfflineAndDeduplicateByRemoteId() = runTest {
        val giphy = MediaItem(
            kind = MediaKind.GIF,
            source = MediaSource.GIPHY,
            mime = "image/gif",
            width = 200,
            height = 150,
            sizeBytes = 0,
            addedAt = 10L,
            name = "Dancing cat",
            remoteId = "g-123",
            previewUrl = "https://giphy.example/p.gif",
            fullUrl = "https://giphy.example/f.gif",
        )
        val klipy = giphy.copy(source = MediaSource.KLIPY)
        val gId = media.upsertOnlineBookmark(giphy)
        val kId = media.upsertOnlineBookmark(klipy)
        assertTrue(gId != kId)
        assertEquals(gId, media.upsertOnlineBookmark(giphy))
        assertEquals(gId, media.findByRemoteId(MediaSource.GIPHY, "g-123")?.id)
        assertFalse(assertNotNull(media.findById(gId)).canDownloadOffline)
        assertFalse(assertNotNull(media.findById(kId)).canDownloadOffline)
    }

    @Test
    fun multiPackMembershipReorderingServerPackUpsertAndCascadeDelete() = runTest {
        val id1 = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "s1",
                addedAt = 1L,
                remoteId = "r1",
            ),
        )
        val id2 = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "s2",
                addedAt = 2L,
                remoteId = "r2",
            ),
        )
        val id3 = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "s3",
                addedAt = 3L,
                remoteId = "r3",
            ),
        )

        val pA = packs.createUserPack("  Bộ A  ")
        val pB = packs.createUserPack("Bộ B")
        val pServer = packs.upsertServerPack("cute-pack", "Dễ thương", version = 1, coverItemId = id1)
        assertEquals(pServer, packs.upsertServerPack("cute-pack", "Dễ thương v2", version = 2, coverItemId = null))
        val updatedServer = assertNotNull(packs.findByServerSlug("cute-pack"))
        assertEquals("Dễ thương v2", updatedServer.name)
        assertEquals(2, updatedServer.serverVersion)
        assertEquals(id1, updatedServer.coverItemId)

        // Sắp xếp lại thứ tự bộ.
        packs.reorderPacks(listOf(pServer, pB, pA))
        assertEquals(listOf(pServer, pB, pA), packs.observePacks().first().map { it.id })

        // Đổi tên bộ và đặt ảnh bìa.
        packs.renamePack(pA, "Bộ A mới")
        packs.setCoverItem(pA, id2)
        val loadedA = packs.observePacks().first().first { it.id == pA }
        assertEquals("Bộ A mới", loadedA.name)
        assertEquals(id2, loadedA.coverItemId)

        // Cùng một mục thuộc cả pA và pB; sắp xếp lại mục trong pA.
        packs.addItemsToPack(pA, listOf(id1, id2, id3))
        packs.addItemsToPack(pB, listOf(id1, id3))
        assertEquals(listOf(id1, id2, id3), packs.observePackItems(pA).first().map { it.id })
        packs.reorderPackItems(pA, listOf(id3, id1, id2))
        assertEquals(listOf(id3, id1, id2), packs.observePackItems(pA).first().map { it.id })
        assertEquals(5, packs.observeAllMemberships().first().size)

        // Gỡ id2 khỏi pA.
        packs.removeItemsFromPack(pA, listOf(id2))
        assertEquals(listOf(id3, id1), packs.observePackItems(pA).first().map { it.id })

        // Xoá pA chỉ xoá liên kết của pA, không xoá MediaItem hay liên kết ở pB.
        packs.deletePack(pA)
        assertEquals(listOf(id1, id3), packs.observePackItems(pB).first().map { it.id })
        assertEquals(3, media.count.first())

        // Xoá MediaItem id1 tự động dọn liên kết pack_item nhờ ON DELETE CASCADE.
        media.delete(assertNotNull(media.findById(id1)))
        assertEquals(listOf(id3), packs.observePackItems(pB).first().map { it.id })
    }

    @Test
    fun tagNormalizationCleanupAndCaseInsensitiveVietnameseSearch() = runTest {
        val catId = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "cat-sha",
                addedAt = 1L,
                name = "Ốc Sên Đáng Yêu",
            ),
        )
        val dogId = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.GIPHY,
                mime = "image/gif",
                width = 100,
                height = 100,
                sizeBytes = 0,
                addedAt = 2L,
                name = "Chó Cười",
                remoteId = "dog-1",
            ),
        )

        tags.setTagsForItem(catId, listOf("  Dễ   Thương ", "ĐÁNG YÊU", "", "dễ thương"))
        assertEquals(listOf("dễ thương", "đáng yêu"), tags.observeTagsForItem(catId).first().map { it.name })

        tags.addTagsToItems(listOf(catId, dogId), listOf("  Hài Hước ", "VUI"))
        assertEquals(4, tags.observeAllTags().first().size)
        assertEquals(6, tags.observeAllItemTags().first().size)

        // Tìm theo tên tiếng Việt không phân biệt hoa thường.
        assertEquals(listOf(catId), media.search("ốc sên").first().map { it.id })
        assertEquals(listOf(catId), media.search("ĐÁNG").first().map { it.id })
        // Tìm theo tag khớp cả hai mục, không bị trùng bản ghi.
        assertEquals(listOf(dogId, catId), media.search("HÀI HƯỚC").first().map { it.id })
        // Đổi tên rồi tìm theo tên mới.
        media.rename(dogId, "  Cún Con  ")
        assertEquals(listOf(dogId), media.search("cún").first().map { it.id })
        // Truy vấn rỗng trả về toàn bộ danh sách.
        assertEquals(2, media.search("   ").first().size)

        // Ghi đè tag cho catId phải tự dọn tag mồ côi ("dễ thương", "đáng yêu") không còn mục nào dùng.
        tags.setTagsForItem(catId, listOf("vui"))
        assertEquals(listOf("hài hước", "vui"), tags.observeAllTags().first().map { it.name })

        // Kiểm tra lọc yêu thích.
        media.setFavorite(dogId, true)
        assertEquals(listOf(dogId), media.observeFavorites().first().map { it.id })
    }

    @Test
    fun vietnameseAccentFoldedSearchMatchesUnaccentedAndPreservesAccentedPrecision() = runTest {
        val catId = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "cat-fold-sha",
                addedAt = 1L,
                name = "Mèo đáng yêu",
            ),
        )
        val leopardId = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 100,
                height = 100,
                sizeBytes = 10,
                sha256 = "leopard-fold-sha",
                addedAt = 2L,
                name = "Báo Đốm",
            ),
        )
        tags.setTagsForItem(catId, listOf("dễ thương", "mèo con"))
        tags.setTagsForItem(leopardId, listOf("động vật"))

        // Gõ không dấu khớp cả tên và tag tiếng Việt có dấu (kể cả đ/Đ -> d).
        assertEquals(listOf(catId), media.search("meo").first().map { it.id })
        assertEquals(listOf(catId), media.search("de thuong").first().map { it.id })
        assertEquals(listOf(catId), media.search("DANG YEU").first().map { it.id })
        assertEquals(listOf(leopardId), media.search("bao dom").first().map { it.id })
        assertEquals(listOf(leopardId), media.search("dong vat").first().map { it.id })

        // Khi gõ có dấu rõ ràng thì giữ đối sánh chính xác theo dấu (không phân biệt hoa thường).
        assertEquals(listOf(catId), media.search("Mèo").first().map { it.id })
        assertTrue(media.search("méo").first().isEmpty())
        assertEquals(listOf(leopardId), media.search("đốm").first().map { it.id })
        assertEquals(listOf(leopardId, catId), media.search("đ").first().map { it.id })
    }

    @Test
    fun bulkDeleteRemovesRowsAndLocalFilesWithoutDeletingMediaDir() = runTest {
        val f1 = File(dir, "f1.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val f2 = File(dir, "f2.gif").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val f3 = File(dir, "f3.webp").apply { writeBytes(byteArrayOf(7, 8, 9)) }

        media.add(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.LOCAL_IMPORT,
                localPath = f1.name,
                mime = "image/webp",
                width = 10,
                height = 10,
                sizeBytes = 3,
                sha256 = "sha1",
                addedAt = 1L,
            ),
        )
        media.add(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.LOCAL_IMPORT,
                localPath = f2.name,
                mime = "image/gif",
                width = 10,
                height = 10,
                sizeBytes = 3,
                sha256 = "sha2",
                addedAt = 2L,
            ),
        )
        media.add(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.LOCAL_IMPORT,
                localPath = f3.name,
                mime = "image/webp",
                width = 10,
                height = 10,
                sizeBytes = 3,
                sha256 = "sha3",
                addedAt = 3L,
            ),
        )
        val onlineId = media.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.GIPHY,
                mime = "image/gif",
                width = 10,
                height = 10,
                sizeBytes = 0,
                addedAt = 4L,
                remoteId = "g-del",
            ),
        )

        val item1 = assertNotNull(media.findBySha("sha1"))
        val itemOnline = assertNotNull(media.findById(onlineId))
        media.deleteItems(listOf(item1, itemOnline))
        assertFalse(f1.exists())
        assertTrue(f2.exists())
        assertTrue(dir.isDirectory)
        assertEquals(2, media.count.first())

        val item2 = assertNotNull(media.findBySha("sha2"))
        media.deleteMany(listOf(item2.id))
        assertFalse(f2.exists())
        assertTrue(f3.exists())
        assertEquals(1, media.count.first())
    }
}
