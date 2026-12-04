package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.MediaStorage
import vn.projectb.data.SettingsRepository
import vn.projectb.data.StorageStatsRepository
import vn.projectb.data.ThemeStorage
import vn.projectb.data.UserData

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class StorageScreenTest {
    @get:Rule(order = 0)
    val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // Đóng DB cũ trong @Before (sau khi Compose rule của test trước đã huỷ hoàn toàn) để tránh đóng khi Flow/LaunchedEffect còn đang chạy.
        resetTestSingletons()
        context.deleteDatabase("keyboard_user.db")
        MediaStorage.dir(context).deleteRecursively()
        ThemeStorage.dir(context).deleteRecursively()
        File(context.cacheDir, StorageStatsRepository.CACHE_PREVIEW).deleteRecursively()
        File(context.cacheDir, StorageStatsRepository.CACHE_SEND).deleteRecursively()
        File(context.cacheDir, StorageStatsRepository.CACHE_CATALOG).deleteRecursively()
    }

    private fun resetTestSingletons() {
        val userDataField = UserData::class.java.getDeclaredField("instance").apply { isAccessible = true }
        val existing = userDataField.get(null)
        if (existing != null) {
            val dbField = UserData::class.java.getDeclaredField("db").apply { isAccessible = true }
            dbField.get(existing)?.let { db -> db.javaClass.getMethod("close").invoke(db) }
        }
        userDataField.set(null, null)
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    // Xả cả MainLooper (GlobalSnapshotManager) và TestCoroutineScheduler (LaunchedEffect) để recomposition chạy ngay sau IO.
    private fun waitUntilReady(condition: () -> Boolean) {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeByFrame()
            condition()
        }
    }

    @Test
    fun displaysBreakdownClearsCachesRemovesServerFilesKeepingBookmarksAndTogglesWifiOnly() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)

        // Chuẩn bị tệp cache xem trước (2 KB), tệp sticker tải từ server (4 KB) và sticker cục bộ (1 KB).
        val previewCacheFile = File(File(context.cacheDir, StorageStatsRepository.CACHE_PREVIEW).apply { mkdirs() }, "p1.bin")
        previewCacheFile.writeBytes(ByteArray(2048) { 1 })

        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val serverFile = File(mediaDir, "srv1.webp").apply { writeBytes(ByteArray(4096) { 2 }) }
        val localFile = File(mediaDir, "loc1.webp").apply { writeBytes(ByteArray(1024) { 3 }) }

        var serverItemId = 0L
        var localItemId = 0L
        runBlocking {
            serverItemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = serverFile.name,
                    mime = "image/webp",
                    width = 256,
                    height = 256,
                    sizeBytes = serverFile.length(),
                    sha256 = "1".repeat(64),
                    addedAt = 10L,
                    name = "Mèo server",
                    remoteId = "srv-1",
                    previewUrl = "/files/srv1.webp",
                    fullUrl = "/files/srv1.webp",
                ),
            )
            val onlineOnlyId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = null,
                    mime = "image/webp",
                    width = 256,
                    height = 256,
                    sizeBytes = 0L,
                    sha256 = "2".repeat(64),
                    addedAt = 11L,
                    name = "Mèo online",
                    remoteId = "srv-2",
                    previewUrl = "/files/srv2.webp",
                    fullUrl = "/files/srv2.webp",
                ),
            )
            localItemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 256,
                    height = 256,
                    sizeBytes = localFile.length(),
                    sha256 = "3".repeat(64),
                    addedAt = 12L,
                    name = "Ảnh máy",
                ),
            )
            val serverPackId = userData.packs.upsertServerPack(slug = "bo-meo", name = "Bộ mèo server", version = 1)
            userData.packs.addItemsToPack(serverPackId, listOf(serverItemId, onlineOnlyId))
        }

        var latestSettings = KeyboardSettings()
        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            latestSettings = settings
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                StorageScreen(
                    settings = settings,
                    editor = editor,
                    userData = userData,
                    onBack = {},
                )
            }
        }

        // Tổng = 5 KB media + 0 B theme + 2 KB cache = 7 KB.
        waitUntilReady { compose.onAllNodesWithText("7 KB").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("5 KB").assertExists()
        compose.onNodeWithText("2 KB").assertExists()
        compose.onNodeWithText("Bộ mèo server").performScrollTo().assertExists()
        compose.onNodeWithText("1 / 2 mục đã tải · 4 KB").performScrollTo().assertExists()

        // Xoá bộ nhớ đệm -> tệp preview biến mất và tổng giảm còn 5 KB.
        compose.onNodeWithText("Xoá bộ nhớ đệm").performScrollTo().performClick()
        waitUntilReady { !previewCacheFile.exists() }
        waitUntilReady { compose.onAllNodesWithText("Đã xoá bộ nhớ đệm").fetchSemanticsNodes().isNotEmpty() }
        assertFalse(previewCacheFile.exists())

        // Xoá tệp tải từ server (giữ đánh dấu) -> xoá file srv1.webp nhưng giữ dòng đánh dấu & không đụng ảnh nhập cục bộ.
        compose.onNodeWithText("Xoá tệp tải từ server (giữ đánh dấu)").performScrollTo().performClick()
        waitUntilReady { !serverFile.exists() }
        val keptBookmark = runBlocking { userData.media.findById(serverItemId) }
        assertNotNull(keptBookmark)
        assertNull(keptBookmark.localPath)
        assertEquals(MediaSource.SERVER, keptBookmark.source)
        val keptLocal = runBlocking { userData.media.findById(localItemId) }
        assertNotNull(keptLocal)
        assertTrue(localFile.exists())
        waitUntilReady {
            compose.onAllNodesWithText("0 / 2 mục đã tải · 0 B").fetchSemanticsNodes().isNotEmpty()
        }

        // Bật công tắc Chỉ tải khi có Wi-Fi và xác nhận lưu vào SettingsRepository.
        compose.onNodeWithText("Chỉ tải khi có Wi-Fi").performScrollTo().performClick()
        waitUntilReady { latestSettings.wifiOnlyDownload }
        assertTrue(runBlocking { repo.settings.first().wifiOnlyDownload })
    }

    @Test
    fun perPackDeleteFileRemovesOnlyThatPackServerFilesKeepingBookmarks() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val packFile = File(mediaDir, "pack-srv.webp").apply { writeBytes(ByteArray(3072) { 7 }) }
        val otherFile = File(mediaDir, "other-srv.webp").apply { writeBytes(ByteArray(2048) { 8 }) }

        var packItemId = 0L
        runBlocking {
            packItemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = packFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = packFile.length(),
                    sha256 = "4".repeat(64),
                    addedAt = 20L,
                    name = "Mục trong bộ",
                    remoteId = "p-1",
                    fullUrl = "/files/p1.webp",
                ),
            )
            userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = otherFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = otherFile.length(),
                    sha256 = "5".repeat(64),
                    addedAt = 21L,
                    name = "Mục ngoài bộ",
                    remoteId = "p-2",
                    fullUrl = "/files/p2.webp",
                ),
            )
            val packId = userData.packs.upsertServerPack(slug = "bo-rieng", name = "Bộ riêng", version = 1)
            userData.packs.addItemsToPack(packId, listOf(packItemId))
        }

        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                StorageScreen(
                    settings = settings,
                    editor = editor,
                    userData = userData,
                    onBack = {},
                )
            }
        }

        waitUntilReady { compose.onAllNodesWithText("Xoá file").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Xoá file").performScrollTo().performClick()
        waitUntilReady {
            !packFile.exists() && compose.onAllNodesWithText("0 / 1 mục đã tải · 0 B").fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(packFile.exists())
        assertTrue(otherFile.exists())
        val bookmark = runBlocking { userData.media.findById(packItemId) }
        assertNotNull(bookmark)
        assertNull(bookmark.localPath)
    }

    @Test
    fun perPackDeleteButtonDependsOnDownloadedServerItemsAcrossUserAndServerPacks() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val srvFile = File(mediaDir, "user-pack-srv.webp").apply { writeBytes(ByteArray(2048) { 4 }) }
        val localFile = File(mediaDir, "srv-pack-local.webp").apply { writeBytes(ByteArray(1024) { 5 }) }

        runBlocking {
            val srvItemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = srvFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = srvFile.length(),
                    sha256 = "6".repeat(64),
                    addedAt = 30L,
                    name = "Server trong bộ người dùng",
                    remoteId = "u-srv-1",
                    fullUrl = "/files/u-srv-1.webp",
                ),
            )
            val localItemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = localFile.length(),
                    sha256 = "7".repeat(64),
                    addedAt = 31L,
                    name = "Local trong bộ server",
                ),
            )
            // Bộ USER chứa mục tải từ server -> phải hiện nút "Xoá file".
            val userPackId = userData.packs.createUserPack("Bộ tự tạo")
            userData.packs.addItemsToPack(userPackId, listOf(srvItemId))

            // Bộ SERVER chỉ chứa ảnh nhập cục bộ (downloadedServerItems == 0) -> KHÔNG hiện nút "Xoá file".
            val serverPackId = userData.packs.upsertServerPack(slug = "bo-chi-local", name = "Bộ server chỉ local", version = 1)
            userData.packs.addItemsToPack(serverPackId, listOf(localItemId))
        }

        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                StorageScreen(
                    settings = settings,
                    editor = editor,
                    userData = userData,
                    onBack = {},
                )
            }
        }

        waitUntilReady {
            compose.onAllNodesWithText("Bộ tự tạo").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Bộ server chỉ local").fetchSemanticsNodes().isNotEmpty()
        }
        // Chỉ đúng 1 nút "Xoá file" cho "Bộ tự tạo".
        assertEquals(1, compose.onAllNodesWithText("Xoá file").fetchSemanticsNodes().size)

        compose.onNodeWithText("Xoá file").performScrollTo().performClick()
        waitUntilReady {
            !srvFile.exists() && compose.onAllNodesWithText("Xoá file").fetchSemanticsNodes().isEmpty()
        }
        assertFalse(srvFile.exists())
        assertTrue(localFile.exists())
    }
}
