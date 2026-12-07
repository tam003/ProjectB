package vn.projectb.app

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.MediaStorage
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.network.KeyboardApiClient

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class VaultScreenTest {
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
        // Đóng DB cũ trong @Before (sau khi Compose rule của test trước đã huỷ hoàn toàn) để tránh cắt ngang Flow collector.
        resetTestSingletons()
        context.deleteDatabase("keyboard_user.db")
        MediaStorage.dir(context).deleteRecursively()
        val wmConfig = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, wmConfig)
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
    fun filtersItemsCreatesPackAssignsTagsSearchesAndBulkDeletes() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val localFile = File(mediaDir, "local-cat.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        var onlineServerId = 0L
        runBlocking {
            userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 4L,
                    sha256 = "a".repeat(64),
                    addedAt = 100L,
                    name = "Mèo máy",
                    isFavorite = true,
                ),
            )
            onlineServerId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.SERVER,
                    localPath = null,
                    mime = "image/gif",
                    width = 200,
                    height = 200,
                    sizeBytes = 10_000L,
                    sha256 = "b".repeat(64),
                    addedAt = 200L,
                    name = "Cún online",
                    remoteId = "srv-dog",
                    previewUrl = "/files/dog.gif",
                    fullUrl = "/files/dog.gif",
                    isFavorite = false,
                ),
            )
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        var storageOpened = false

        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = { storageOpened = true },
                        onBack = {},
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mèo máy").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Cún online").assertExists()

            // Lọc Yêu thích: chỉ hiện Mèo máy.
            compose.onNodeWithText("Yêu thích").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Mèo máy").assertExists()
            compose.onNodeWithContentDescription("Cún online").assertDoesNotExist()

            // Lọc Online: chỉ hiện Cún online.
            compose.onNodeWithText("Online").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Cún online").assertExists()
            compose.onNodeWithContentDescription("Mèo máy").assertDoesNotExist()

            // Lọc Đã tải: chỉ hiện Mèo máy.
            compose.onNodeWithText("Đã tải").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Mèo máy").assertExists()
            compose.onNodeWithContentDescription("Cún online").assertDoesNotExist()

            // Quay lại Tất cả và tạo bộ mới.
            compose.onNodeWithText("Tất cả").performClick()
            compose.onNodeWithText("+ Tạo bộ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Tạo bộ mới").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tên bộ").performTextInput("Bộ thú cưng")
            compose.onNodeWithText("Tạo").performClick()
            waitUntilReady { runBlocking { userData.packs.listPacks().any { it.name == "Bộ thú cưng" } } }

            // Mở chi tiết mục Cún online: gắn vào bộ, gắn tag "vui, hai", và xếp hàng tải về máy.
            compose.onNodeWithText("Tất cả").performClick()
            compose.onNodeWithContentDescription("Cún online").performClick()
            waitUntilReady {
                compose.onAllNodes(hasText("Tag (ngăn cách bằng dấu phẩy)") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Tag (ngăn cách bằng dấu phẩy)").performTextInput("vui, hai")
            compose.onNodeWithText("Lưu").performClick()
            waitUntilReady { compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isEmpty() }

            // Tìm theo tag "hai": chỉ hiện Cún online.
            compose.onNode(hasSetTextAction()).performTextInput("hai")
            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mèo máy").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodesWithContentDescription("Cún online").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasSetTextAction()).performTextClearance()
            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mèo máy").fetchSemanticsNodes().isNotEmpty()
            }

            // Mở chi tiết Cún online và bấm Tải về máy -> WorkManager xếp hàng.
            compose.onNodeWithContentDescription("Cún online").performClick()
            waitUntilReady { compose.onAllNodesWithText("Tải về máy").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải về máy").performClick()
            val queued = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(DownloadScheduler.uniqueMediaWorkName(onlineServerId))
                .get()
            assertEquals(1, queued.size)

            // Nút Dung lượng trên thanh trên cùng.
            compose.onNodeWithText("Dung lượng").performClick()
            assertTrue(storageOpened)

            // Chế độ Chọn nhiều: chọn cả 2 mục và xoá hàng loạt.
            compose.onNodeWithText("Chọn nhiều").performClick()
            compose.onNodeWithContentDescription("Mèo máy").performClick()
            compose.onNodeWithContentDescription("Cún online").performClick()
            compose.onNodeWithText("Xoá (2)").performClick()
            waitUntilReady { compose.onAllNodesWithText("Xoá 2 mục đã chọn?").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Xoá").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Chưa có mục nào.").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(runBlocking { userData.media.listAll().isEmpty() })
        } finally {
            client.close()
        }
    }

    @Test
    fun appNavigatesToStoreTabAndStorageScreenFromHome() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val client = KeyboardApiClient(
            MockEngine {
                respond("""{"data":{"items":[],"total":0,"page":1,"perPage":50},"error":null}""", HttpStatusCode.OK, jsonHeaders)
            },
        )
        try {
            compose.setContent {
                MaterialTheme {
                    ProjectBApp(
                        setupStep = SetupStep.DONE,
                        repository = repo,
                        userData = userData,
                        actions = AppActions(openImeSettings = {}, showImePicker = {}),
                        apiClient = client,
                    )
                }
            }
            waitUntilReady { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }

            // Thanh điều hướng dưới có 3 tab và chuyển sang Cửa hàng.
            compose.onNodeWithText("Cửa hàng").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Bộ sticker & GIF").fetchSemanticsNodes().isNotEmpty()
            }

            // Quay về Cài đặt và mở mục Dung lượng.
            compose.onNodeWithText("Cài đặt").performClick()
            waitUntilReady { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Dung lượng"))
            compose.onNodeWithText("Dung lượng").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Tổng dung lượng đang dùng").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun packManagementReordersPacksAndItemsAndKeepsBookmarkWhenRemovingServerFile() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val srvFile = File(mediaDir, "srv-keep.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        var pack1Id = 0L
        var item1Id = 0L
        var item2Id = 0L
        runBlocking {
            item1Id = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = srvFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 4L,
                    sha256 = "c".repeat(64),
                    addedAt = 1L,
                    name = "Mục A",
                    remoteId = "r-a",
                    previewUrl = "/files/a.webp",
                    fullUrl = "/files/a.webp",
                ),
            )
            item2Id = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.SERVER,
                    localPath = null,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 0L,
                    sha256 = "d".repeat(64),
                    addedAt = 2L,
                    name = "Mục B",
                    remoteId = "r-b",
                    previewUrl = "/files/b.webp",
                    fullUrl = "/files/b.webp",
                ),
            )
            pack1Id = userData.packs.createUserPack("Bộ 1")
            userData.packs.createUserPack("Bộ 2")
            userData.packs.addItemsToPack(pack1Id, listOf(item1Id, item2Id))
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                    )
                }
            }

            waitUntilReady { compose.onAllNodesWithText("Bộ 1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Bộ 1").performClick()

            // Đưa Bộ 1 xuống sau Bộ 2.
            compose.onNodeWithContentDescription("Đưa bộ Bộ 1 xuống").performClick()
            waitUntilReady {
                runBlocking { userData.packs.listPacks().map { it.name } == listOf("Bộ 2", "Bộ 1") }
            }

            // Sắp xếp mục trong Bộ 1: chuyển Mục A sang phải -> thứ tự thành [item2Id, item1Id].
            compose.onNodeWithText("Sắp xếp mục").performClick()
            compose.onNodeWithContentDescription("Mục A").performClick()
            compose.onNodeWithContentDescription("Di chuyển sang phải").performClick()
            waitUntilReady {
                runBlocking { userData.packs.listPackItems(pack1Id).map { it.id } == listOf(item2Id, item1Id) }
            }
            compose.onNodeWithText("Sắp xếp mục").performClick()

            // Mở chi tiết Mục A (đã tải từ server) -> bấm "Xoá file (giữ đánh dấu)".
            compose.onNodeWithContentDescription("Mục A").performClick()
            waitUntilReady { compose.onAllNodesWithText("Xoá file (giữ đánh dấu)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Xoá file (giữ đánh dấu)").performClick()
            waitUntilReady { !srvFile.exists() }
            val updated = runBlocking { userData.media.findById(item1Id) }
            assertEquals(null, updated?.localPath)
        } finally {
            client.close()
        }
    }

    @Test
    fun detailDialogImmediateRenameDoesNotWipeExistingTags() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val localFile = File(mediaDir, "keep-tags.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        var itemId = 0L
        runBlocking {
            itemId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 4L,
                    sha256 = "e".repeat(64),
                    addedAt = 10L,
                    name = "Mèo gốc",
                ),
            )
            userData.tags.setTagsForItem(itemId, listOf("de thuong", "meo"))
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mèo gốc").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Mèo gốc").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isNotEmpty()
            }

            // Đổi tên và bấm Lưu ngay mà không đụng tới ô tag -> các tag có sẵn phải được giữ nguyên.
            compose.onNodeWithText("Mèo gốc").performTextClearance()
            compose.onNodeWithText("Tên mục").performTextInput("Mèo mới")
            compose.onNodeWithText("Lưu").performClick()

            waitUntilReady {
                compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isEmpty() &&
                    runBlocking { userData.media.findById(itemId)?.name == "Mèo mới" }
            }
            val savedTags = runBlocking { userData.tags.observeTagsForItem(itemId).first().map { it.name } }
            assertEquals(listOf("de thuong", "meo"), savedTags)
        } finally {
            client.close()
        }
    }

    @Test
    fun showsGiphyAttributionInVaultAndDetailDialogWhenGiphyBookmarkVisible() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val localFile = File(mediaDir, "local-one.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        runBlocking {
            userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.GIPHY,
                    localPath = null,
                    mime = "image/gif",
                    width = 320,
                    height = 240,
                    sizeBytes = 32_000L,
                    sha256 = null,
                    addedAt = 50L,
                    name = "Mèo GIPHY",
                    remoteId = "giphy:cat-99",
                    previewUrl = "https://cdn.example/cat-sm.gif",
                    fullUrl = "https://cdn.example/cat-full.gif",
                ),
            )
            userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 4L,
                    sha256 = "f".repeat(64),
                    addedAt = 40L,
                    name = "Sticker máy",
                ),
            )
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithText("Powered by GIPHY").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Powered by GIPHY").assertExists()

            // Mở chi tiết mục GIPHY: phải hiển thị dòng nguồn Powered by GIPHY.
            compose.onNodeWithContentDescription("Mèo GIPHY").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Nguồn: Powered by GIPHY").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Nguồn: Powered by GIPHY").assertExists()
            compose.onNodeWithText("Đóng").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isEmpty()
            }

            // Chuyển sang lọc Đã tải (ẩn mục GIPHY): dòng ghi nguồn GIPHY phải ẩn theo danh sách đang hiển thị.
            compose.onNodeWithText("Đã tải").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Powered by GIPHY").fetchSemanticsNodes().isEmpty()
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun multiSelectBulkAddTagsAddToPackAndPrunesHiddenSelection() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val localFile = File(mediaDir, "bulk-local.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        var item1Id = 0L
        var item2Id = 0L
        var packId = 0L
        runBlocking {
            item1Id = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = localFile.name,
                    mime = "image/webp",
                    width = 128,
                    height = 128,
                    sizeBytes = 4L,
                    sha256 = "1".repeat(64),
                    addedAt = 100L,
                    name = "Mục một",
                ),
            )
            item2Id = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.SERVER,
                    localPath = null,
                    mime = "image/gif",
                    width = 200,
                    height = 200,
                    sizeBytes = 8_000L,
                    sha256 = "2".repeat(64),
                    addedAt = 90L,
                    name = "Mục hai",
                    remoteId = "srv-two",
                    previewUrl = "/files/two.gif",
                    fullUrl = "/files/two.gif",
                ),
            )
            packId = userData.packs.createUserPack("Bộ gom")
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mục một").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithContentDescription("Mục hai").fetchSemanticsNodes().isNotEmpty()
            }

            // Chọn 2 mục rồi đổi sang lọc Đã tải: mục ẩn phải tự bị bỏ khỏi selectedIds.
            compose.onNodeWithText("Chọn nhiều").performClick()
            compose.onNodeWithContentDescription("Mục một").performClick()
            compose.onNodeWithContentDescription("Mục hai").performClick()
            compose.onNodeWithText("Xoá (2)").assertExists()

            compose.onNodeWithText("Đã tải").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Xoá (1)").fetchSemanticsNodes().isNotEmpty()
            }

            // Quay lại Tất cả, chọn lại Mục hai và gắn tag hàng loạt.
            compose.onNodeWithText("Tất cả").performClick()
            waitUntilReady {
                compose.onAllNodesWithContentDescription("Mục hai").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Mục hai").performClick()
            compose.onNodeWithText("Xoá (2)").assertExists()

            compose.onNodeWithText("Gắn tag").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Gắn tag cho các mục đã chọn").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Tag (ngăn cách bằng dấu phẩy)").performTextInput("vui, nhom")
            compose.onNode(hasText("Gắn tag") and hasAnyAncestor(isDialog())).performClick()
            waitUntilReady {
                runBlocking {
                    userData.tags.observeTagsForItem(item1Id).first().map { it.name } == listOf("nhom", "vui") &&
                        userData.tags.observeTagsForItem(item2Id).first().map { it.name } == listOf("nhom", "vui")
                }
            }

            // Chọn nhiều lại và dùng nút "Thêm vào bộ".
            compose.onNodeWithText("Chọn nhiều").performClick()
            compose.onNodeWithContentDescription("Mục một").performClick()
            compose.onNodeWithContentDescription("Mục hai").performClick()
            compose.onNodeWithText("Thêm vào bộ").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Chọn bộ để thêm").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText("Bộ gom") and hasAnyAncestor(isDialog())).performClick()
            waitUntilReady {
                runBlocking {
                    userData.packs.listPackItems(packId).map { it.id }.toSet() == setOf(item1Id, item2Id)
                }
            }
            val packItems = runBlocking { userData.packs.listPackItems(packId) }
            assertEquals(setOf(item1Id, item2Id), packItems.map { it.id }.toSet())
        } finally {
            client.close()
        }
    }

    @Test
    fun pickerHandlesActivityNotFoundGracefully() {
        val userData = UserData.get(context)
        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        val registryOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    throw ActivityNotFoundException("Không có trình chọn ảnh")
                }
            }
        }

        try {
            compose.setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                        StickerScreen(
                            userData = userData,
                            importer = importer,
                            settings = KeyboardSettings(),
                            previewCache = OnlinePreviewCache(context, client),
                            downloadScheduler = DownloadScheduler(context),
                            onOpenStorage = {},
                            onBack = {},
                        )
                    }
                }
            }
            compose.onNodeWithText("Nhập từ máy").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Không tìm thấy trình chọn ảnh trên thiết bị")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun mediaDrawableImagePausesAndResumesAnimatableOnVisibilityAggregated() {
        var hostView: View? = null
        val anim = object : Drawable(), Animatable {
            private var running = false
            override fun start() { running = true }
            override fun stop() { running = false }
            override fun isRunning(): Boolean = running
            override fun draw(canvas: Canvas) = Unit
            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(colorFilter: ColorFilter?) = Unit
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSPARENT
        }

        compose.setContent {
            hostView = LocalView.current
            MediaDrawableImage(drawable = anim, modifier = Modifier.size(48.dp))
        }
        compose.waitForIdle()

        fun findImageView(view: View): ImageView? {
            if (view is ImageView) return view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    findImageView(view.getChildAt(i))?.let { return it }
                }
            }
            return null
        }

        val imageView = findImageView(assertNotNull(hostView))
        assertNotNull(imageView)
        assertTrue(anim.isRunning)

        imageView.onVisibilityAggregated(false)
        assertFalse(anim.isRunning)

        imageView.onVisibilityAggregated(true)
        assertTrue(anim.isRunning)
    }

    @Test
    fun vaultFiltersByKindUnassignedBulkFavoriteAndPacksManagerTab() {
        val userData = UserData.get(context)
        val mediaDir = MediaStorage.dir(context).apply { mkdirs() }
        val f1 = File(mediaDir, "st1.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val f2 = File(mediaDir, "gf1.gif").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        var packId = 0L
        var stId = 0L
        var gfId = 0L
        runBlocking {
            stId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = f1.name,
                    mime = "image/webp",
                    width = 256,
                    height = 256,
                    sizeBytes = 1024L,
                    sha256 = "7".repeat(64),
                    addedAt = 100L,
                    name = "Sticker Mèo",
                    isFavorite = false,
                ),
            )
            gfId = userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = f2.name,
                    mime = "image/gif",
                    width = 300,
                    height = 200,
                    sizeBytes = 4096L,
                    sha256 = "8".repeat(64),
                    addedAt = 200L,
                    name = "GIF Chạy",
                    isFavorite = false,
                ),
            )
            packId = userData.packs.upsertImportedPack("tg:meo_set", "Bộ Mèo TG", coverItemId = stId)
            userData.packs.addItemsToPack(packId, listOf(stId))
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                        apiClient = client,
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithContentDescription("Sticker Mèo").fetchSemanticsNodes().isNotEmpty()
            }

            // Lọc loại GIF: chỉ còn GIF Chạy.
            compose.onNode(hasText("GIF") and hasClickAction()).performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("GIF Chạy").assertExists()
            compose.onNodeWithContentDescription("Sticker Mèo").assertDoesNotExist()
            compose.onNode(hasText("GIF") and hasClickAction()).performClick()

            // Lọc Chưa vào bộ: chờ flow memberships từ Room phát xong, chỉ còn GIF Chạy (Sticker Mèo đã thuộc Bộ Mèo TG).
            compose.onNodeWithText("Chưa vào bộ").performClick()
            waitUntilReady {
                compose.onAllNodesWithContentDescription("Sticker Mèo").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodesWithContentDescription("GIF Chạy").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Chưa vào bộ").performClick()
            waitUntilReady {
                compose.onAllNodesWithContentDescription("Sticker Mèo").fetchSemanticsNodes().isNotEmpty()
            }

            // Chọn nhiều -> Thích hàng loạt cho cả 2 mục.
            compose.onNodeWithText("Chọn nhiều").performClick()
            compose.onNodeWithText("Chọn hết").performClick()
            compose.onNodeWithText("Thích").performClick()
            waitUntilReady {
                runBlocking {
                    userData.media.findById(stId)?.isFavorite == true &&
                        userData.media.findById(gfId)?.isFavorite == true
                }
            }
            compose.onNodeWithText("Xong").performClick()

            // Chuyển sang tab Bộ (1): thấy thẻ nguồn Telegram và xoá bộ kèm xoá luôn mục riêng.
            compose.onNodeWithText("Bộ (1)").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Telegram").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Xoá bộ").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Xoá luôn 1 mục chỉ thuộc bộ này").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Xoá luôn 1 mục chỉ thuộc bộ này").performClick()
            compose.onNode(hasText("Xoá bộ") and hasAnyAncestor(isDialog())).performClick()
            waitUntilReady {
                runBlocking { userData.packs.listPacks().isEmpty() && userData.media.findById(stId) == null }
            }
            // Mục không nằm trong bộ vẫn giữ nguyên.
            assertNotNull(runBlocking { userData.media.findById(gfId) })
        } finally {
            client.close()
        }
    }

    @Test
    fun externalImportDialogImportsTelegramYabo66AndDisplaysZaloError() {
        assertEquals("https://t.me/addstickers/yabo66", normalizeExternalStickerInput("yabo66", 0))
        assertEquals("zalo:10523", normalizeExternalStickerInput("10523", 1))

        val userData = UserData.get(context)
        val gif1 = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 1 }
        val gif2 = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 2 }
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val gifHeaders = headersOf(HttpHeaders.ContentType to listOf("image/gif"))
        var resolveCalls = 0

        val client = KeyboardApiClient(
            MockEngine { request ->
                when {
                    request.url.encodedPath == "/api/keyboard/v1/stickers/resolve" -> {
                        resolveCalls++
                        if (resolveCalls == 1) {
                            respond(
                                """{"data":null,"error":{"code":"ZALO_PACK_UNAVAILABLE","message":"Không đọc được bộ sticker từ Zalo Store."}}""",
                                HttpStatusCode.BadGateway,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                """
                                {
                                  "data": {
                                    "provider": "telegram",
                                    "sourceId": "yabo66",
                                    "slug": "tg-yabo66",
                                    "canonicalUrl": "https://t.me/addstickers/yabo66",
                                    "title": "Yabo 66 Cute",
                                    "totalCount": 2,
                                    "supportedCount": 2,
                                    "truncated": false,
                                    "counts": { "staticWebp": 0, "videoWebm": 2, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 0 },
                                    "warnings": [],
                                    "items": [
                                      { "id": "y1", "assetUrl": "/api/keyboard/v1/stickers/asset?token=k1.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "😺", "label": "Yabo 1", "width": 512, "height": 512 },
                                      { "id": "y2", "assetUrl": "/api/keyboard/v1/stickers/asset?token=k2.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "🔥", "label": "Yabo 2", "width": 512, "height": 512 }
                                    ]
                                  },
                                  "error": null
                                }
                                """.trimIndent(),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }
                    }
                    request.url.parameters["token"] == "k1.sig" -> respond(gif1, HttpStatusCode.OK, gifHeaders)
                    request.url.parameters["token"] == "k2.sig" -> respond(gif2, HttpStatusCode.OK, gifHeaders)
                    else -> respond(ByteArray(0), HttpStatusCode.NotFound)
                }
            },
        )
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                        apiClient = client,
                    )
                }
            }

            compose.onNodeWithText("Nhập link / ZIP").performClick()
            waitUntilReady { compose.onAllNodesWithText("Nhập bộ sticker").fetchSemanticsNodes().isNotEmpty() }

            // 1. Tab Zalo Store hiện thông báo lỗi rõ ràng khi server trả 502.
            compose.onNodeWithText("Zalo Store").performClick()
            compose.onNodeWithText("Tìm tên, link Zalo hoặc mã cid").performTextInput("10523")
            compose.onNodeWithText("Kiểm tra bộ").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Không đọc được bộ sticker từ Zalo Store.").fetchSemanticsNodes().isNotEmpty()
            }

            // 2. Chuyển tab Telegram, nhập link https://t.me/addstickers/yabo66 và tải cả 2 mục vào bộ mới.
            compose.onNodeWithText("Telegram").performClick()
            compose.onNodeWithText("Link Telegram hoặc tên bộ").performTextClearance()
            compose.onNodeWithText("Link Telegram hoặc tên bộ").performTextInput("https://t.me/addstickers/yabo66")
            compose.onNodeWithText("Kiểm tra bộ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Nhập (2)").fetchSemanticsNodes().isNotEmpty() }

            compose.onNodeWithText("Nhập (2)").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Nhập bộ sticker").fetchSemanticsNodes().isEmpty() &&
                    runBlocking { userData.packs.findByServerSlug("tg:yabo66") != null }
            }

            val importedPack = assertNotNull(runBlocking { userData.packs.findByServerSlug("tg:yabo66") })
            assertEquals("Yabo 66 Cute", importedPack.name)
            val importedItems = runBlocking { userData.packs.listPackItems(importedPack.id) }
            assertEquals(2, importedItems.size)
            assertEquals(setOf("Yabo 1", "Yabo 2"), importedItems.map { it.name }.toSet())
            val firstTags = runBlocking { userData.tags.observeTagsForItem(importedItems.first().id).first().map { it.name } }
            assertEquals(listOf("telegram"), firstTags)
        } finally {
            client.close()
        }
    }

    @Test
    fun externalImportDialogKeepsFooterButtonsVisibleForLargePacksAndExtractsSharedUrls() {
        assertEquals(
            "https://stickers.zaloapp.com/oa/detail?cid=451a23c11f84f6daaf95",
            normalizeExternalStickerInput(
                "Zapy Vui Vẻ https://stickers.zaloapp.com/oa/detail?cid=451a23c11f84f6daaf95.",
                1,
            ),
        )
        assertEquals(
            "https://stickers.zaloapp.com/detail?cid=632477e34ba6a2f8fbb7",
            normalizeExternalStickerInput("stickers.zaloapp.com/detail?cid=632477e34ba6a2f8fbb7", 1),
        )
        assertEquals(
            "https://t.me/addstickers/yabo66",
            normalizeExternalStickerInput("Bộ hay: https://t.me/addstickers/yabo66!", 0),
        )

        val userData = UserData.get(context)
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val itemsJson = (1..60).joinToString(",") { idx ->
            """{ "id": "s$idx", "assetUrl": "/api/keyboard/v1/stickers/asset?token=k$idx.sig", "format": "webp", "kind": "sticker", "animated": false, "emoji": "", "label": "Item $idx", "width": 256, "height": 256 }"""
        }
        val client = KeyboardApiClient(
            MockEngine { request ->
                if (request.url.encodedPath == "/api/keyboard/v1/stickers/resolve") {
                    respond(
                        """
                        {
                          "data": {
                            "provider": "telegram",
                            "sourceId": "bigpack",
                            "slug": "tg-bigpack",
                            "canonicalUrl": "https://t.me/addstickers/bigpack",
                            "title": "Big Pack 60",
                            "totalCount": 60,
                            "supportedCount": 60,
                            "truncated": false,
                            "counts": { "staticWebp": 60, "videoWebm": 0, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 0 },
                            "warnings": [],
                            "items": [$itemsJson]
                          },
                          "error": null
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                } else {
                    respond(ByteArray(0), HttpStatusCode.NotFound)
                }
            },
        )
        val importer = MediaImporter(context.contentResolver, userData.media)
        val displayHeightDp = context.resources.displayMetrics.run { heightPixels / density }.dp
        var dismissed = false
        try {
            compose.setContent {
                MaterialTheme {
                    ExternalStickerImportDialog(
                        baseUrl = "https://example.test",
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        importer = importer,
                        userData = userData,
                        onPickZip = {},
                        onImported = { _, _ -> },
                        onDismiss = { dismissed = true },
                    )
                }
            }

            compose.onNodeWithText("Link Telegram hoặc tên bộ").performTextInput("https://t.me/addstickers/bigpack")
            compose.onNodeWithText("Kiểm tra bộ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Nhập (60)").fetchSemanticsNodes().isNotEmpty() }

            // Footer ghim cố định phải hiển thị trọn vẹn trong giới hạn chiều cao màn hình dù có 60 sticker.
            val importNode = compose.onNodeWithText("Nhập (60)").assertIsDisplayed()
            val closeNode = compose.onNodeWithText("Đóng").assertIsDisplayed()
            val importBounds = importNode.getUnclippedBoundsInRoot()
            val closeBounds = closeNode.getUnclippedBoundsInRoot()
            assertTrue(
                importBounds.bottom <= displayHeightDp,
                "Nút Nhập (60) bị tràn đáy màn hình: bottom=${importBounds.bottom} > screen=$displayHeightDp",
            )
            assertTrue(
                closeBounds.bottom <= displayHeightDp,
                "Nút Đóng bị tràn đáy màn hình: bottom=${closeBounds.bottom} > screen=$displayHeightDp",
            )
            closeNode.performClick()
            assertTrue(dismissed)
        } finally {
            client.close()
        }
    }

    @Test
    fun zaloStoreTabSearchesByTextAndDownloadsFullAnimatedAssetWithoutPreviewFlag() {
        assertFalse(isDirectZaloPackInput("gau dut"))
        assertFalse(isDirectZaloPackInput("zapy"))
        assertTrue(isDirectZaloPackInput("10523"))
        assertTrue(isDirectZaloPackInput("451a23c11f84f6daaf95"))
        assertTrue(isDirectZaloPackInput("https://stickers.zaloapp.com/oa/detail?cid=451a23c11f84f6daaf95"))
        assertEquals(
            "/api/keyboard/v1/stickers/asset?token=k1.sig&preview=1",
            previewAssetUrl("/api/keyboard/v1/stickers/asset?token=k1.sig"),
        )
        assertEquals(
            "/api/keyboard/v1/stickers/asset?token=k1.sig&preview=1",
            previewAssetUrl("/api/keyboard/v1/stickers/asset?token=k1.sig&preview=1"),
        )

        val userData = UserData.get(context)
        val gifBytes = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 7 }
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val gifHeaders = headersOf(HttpHeaders.ContentType to listOf("image/gif"))
        val requestedAssets = mutableListOf<String>()
        var importedPackSlug: String? = null

        val client = KeyboardApiClient(
            MockEngine { request ->
                when (request.url.encodedPath) {
                    "/api/keyboard/v1/stickers/zalo/search" -> {
                        val q = request.url.parameters["q"].orEmpty()
                        val items = if (q.equals("gau", ignoreCase = true)) {
                            """[{"id":"gau_01","name":"Gấu Đụt & Cánh Cụt","author":"Artist VN","price":"Miễn phí","totalLabel":"12 sticker","totalCount":12,"thumbUrl":"","canonicalUrl":"https://stickers.zaloapp.com/oa/detail?cid=gau_01"}]"""
                        } else {
                            """[{"id":"hot_01","name":"Shama Hí Hí","author":"","price":"Miễn phí","totalLabel":"20 sticker","totalCount":20,"thumbUrl":"","canonicalUrl":"https://stickers.zaloapp.com/oa/detail?cid=hot_01"}]"""
                        }
                        respond(
                            """{"data":{"section":"all","query":"$q","total":1,"items":$items},"error":null}""",
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }
                    "/api/keyboard/v1/stickers/resolve" -> respond(
                        """
                        {
                          "data": {
                            "provider": "zalo",
                            "sourceId": "gau_01",
                            "slug": "zalo-gau-01",
                            "canonicalUrl": "https://stickers.zaloapp.com/oa/detail?cid=gau_01",
                            "title": "Gấu Đụt & Cánh Cụt",
                            "totalCount": 1,
                            "supportedCount": 1,
                            "truncated": false,
                            "counts": { "staticWebp": 0, "videoWebm": 0, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 1 },
                            "warnings": [],
                            "items": [
                              { "id": "g1", "assetUrl": "/api/keyboard/v1/stickers/asset?token=zg1.sig", "format": "zalo_webp", "kind": "gif", "animated": true, "emoji": "", "label": "Sticker 1", "width": 256, "height": 256 }
                            ]
                          },
                          "error": null
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                    "/api/keyboard/v1/stickers/asset" -> {
                        requestedAssets.add(request.url.toString())
                        respond(gifBytes, HttpStatusCode.OK, gifHeaders)
                    }
                    else -> respond(ByteArray(0), HttpStatusCode.NotFound)
                }
            },
        )
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    ExternalStickerImportDialog(
                        baseUrl = "https://example.test",
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        importer = importer,
                        userData = userData,
                        onPickZip = {},
                        onImported = { id, _ ->
                            importedPackSlug = runBlocking { userData.packs.listPacks().firstOrNull { it.id == id }?.serverSlug }
                        },
                        onDismiss = {},
                    )
                }
            }

            compose.onNodeWithText("Zalo Store").performClick()
            // Mở tab Zalo Store tự tải danh sách Nổi bật.
            waitUntilReady { compose.onAllNodesWithText("Shama Hí Hí").fetchSemanticsNodes().isNotEmpty() }

            // Gõ từ khoá tiếng Việt không dấu -> nút đổi sang "Tìm bộ" và hiện kết quả khớp.
            compose.onNodeWithText("Tìm tên, link Zalo hoặc mã cid").performTextInput("gau")
            compose.onNodeWithText("Tìm bộ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Gấu Đụt & Cánh Cụt").fetchSemanticsNodes().isNotEmpty() }

            // Nhấn chọn bộ -> tự phân giải và hiện nhãn 1 WebP động + nút Nhập (1).
            compose.onNodeWithText("Gấu Đụt & Cánh Cụt").performClick()
            waitUntilReady { compose.onAllNodesWithText("Nhập (1)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("1 WebP động").assertIsDisplayed()

            compose.onNodeWithText("Nhập (1)").performClick()
            waitUntilReady { importedPackSlug == "zalo:gau_01" }

            // Lượt tải về kho phải gọi asset gốc KHÔNG gắn preview=1.
            assertTrue(requestedAssets.any { it.contains("token=zg1.sig") && !it.contains("preview=1") })
        } finally {
            client.close()
        }
    }

    @Test
    fun itemDetailDialogAlignsDeleteOnLeftOfPinnedFooterRowWithCloseAndSave() {
        val userData = UserData.get(context)
        val mediaFile = File(userData.media.dir, "zameo_1.webp").apply {
            parentFile?.mkdirs()
            writeBytes("RIFF\u0010\u0000\u0000\u0000WEBPVP8X".toByteArray(Charsets.ISO_8859_1))
        }
        runBlocking {
            userData.media.upsertOnlineBookmark(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = mediaFile.name,
                    mime = "image/webp",
                    width = 240,
                    height = 240,
                    sizeBytes = 63_488L,
                    sha256 = "9".repeat(64),
                    addedAt = 100L,
                    name = "Zameo 1",
                ),
            )
        }

        val client = KeyboardApiClient(MockEngine { respond(ByteArray(0), HttpStatusCode.NotFound) })
        val importer = MediaImporter(context.contentResolver, userData.media)
        val displayHeightDp = context.resources.displayMetrics.run { heightPixels / density }.dp
        try {
            compose.setContent {
                MaterialTheme {
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = KeyboardSettings(),
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onOpenStorage = {},
                        onBack = {},
                        apiClient = client,
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithContentDescription("Zameo 1").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Zameo 1").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isNotEmpty()
            }

            val deleteBounds = compose.onNode(hasText("Xoá") and hasAnyAncestor(isDialog())).assertIsDisplayed().getUnclippedBoundsInRoot()
            val closeBounds = compose.onNode(hasText("Đóng") and hasAnyAncestor(isDialog())).assertIsDisplayed().getUnclippedBoundsInRoot()
            val saveBounds = compose.onNode(hasText("Lưu") and hasAnyAncestor(isDialog())).assertIsDisplayed().getUnclippedBoundsInRoot()

            // Nút Xoá nằm cùng hàng đáy với Đóng & Lưu (không trôi lơ lửng giữa hộp thoại) và nằm hẳn bên trái Đóng.
            val rowDelta = kotlin.math.abs((deleteBounds.top - closeBounds.top).value)
            assertTrue(rowDelta < 12f, "Xoá không cùng hàng đáy với Đóng: delete=$deleteBounds close=$closeBounds")
            assertTrue(deleteBounds.right <= closeBounds.left, "Xoá phải nằm bên trái Đóng: delete=$deleteBounds close=$closeBounds")
            assertTrue(saveBounds.bottom <= displayHeightDp, "Nút Lưu bị tràn đáy: save=$saveBounds screen=$displayHeightDp")
        } finally {
            client.close()
        }
    }

    @Test
    fun externalImportDialogAutoAdvancesAndMergesMultiBatchPack() {
        val userData = UserData.get(context)
        val gif1 = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 11 }
        val gif2 = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 22 }
        val gif3 = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(32, 0, 32, 0) + ByteArray(24) { 33 }
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val gifHeaders = headersOf(HttpHeaders.ContentType to listOf("image/gif"))
        var resolveCount = 0
        var finalPackId: Long? = null
        var finalSummary = ""

        val client = KeyboardApiClient(
            MockEngine { request ->
                when (request.url.encodedPath) {
                    "/api/keyboard/v1/stickers/resolve" -> {
                        resolveCount++
                        if (resolveCount == 1) {
                            respond(
                                """
                                {
                                  "data": {
                                    "provider": "telegram",
                                    "sourceId": "big_paged",
                                    "slug": "tg-big-paged",
                                    "canonicalUrl": "https://t.me/addstickers/big_paged",
                                    "title": "Big Paged Set",
                                    "totalCount": 3,
                                    "supportedCount": 3,
                                    "offset": 0,
                                    "limit": 2,
                                    "hasMore": true,
                                    "nextOffset": 2,
                                    "truncated": true,
                                    "counts": { "staticWebp": 0, "videoWebm": 3, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 0 },
                                    "warnings": [],
                                    "items": [
                                      { "id": "b1", "assetUrl": "/api/keyboard/v1/stickers/asset?token=b1.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "", "label": "Big 1", "width": 256, "height": 256 },
                                      { "id": "b2", "assetUrl": "/api/keyboard/v1/stickers/asset?token=b2.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "", "label": "Big 2", "width": 256, "height": 256 }
                                    ]
                                  },
                                  "error": null
                                }
                                """.trimIndent(),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                """
                                {
                                  "data": {
                                    "provider": "telegram",
                                    "sourceId": "big_paged",
                                    "slug": "tg-big-paged",
                                    "canonicalUrl": "https://t.me/addstickers/big_paged",
                                    "title": "Big Paged Set",
                                    "totalCount": 3,
                                    "supportedCount": 3,
                                    "offset": 2,
                                    "limit": 2,
                                    "hasMore": false,
                                    "nextOffset": null,
                                    "truncated": true,
                                    "counts": { "staticWebp": 0, "videoWebm": 3, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 0 },
                                    "warnings": [],
                                    "items": [
                                      { "id": "b3", "assetUrl": "/api/keyboard/v1/stickers/asset?token=b3.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "", "label": "Big 3", "width": 256, "height": 256 }
                                    ]
                                  },
                                  "error": null
                                }
                                """.trimIndent(),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }
                    }
                    "/api/keyboard/v1/stickers/asset" -> when (request.url.parameters["token"]) {
                        "b1.sig" -> respond(gif1, HttpStatusCode.OK, gifHeaders)
                        "b2.sig" -> respond(gif2, HttpStatusCode.OK, gifHeaders)
                        "b3.sig" -> respond(gif3, HttpStatusCode.OK, gifHeaders)
                        else -> respond(ByteArray(0), HttpStatusCode.NotFound)
                    }
                    else -> respond(ByteArray(0), HttpStatusCode.NotFound)
                }
            },
        )
        val importer = MediaImporter(context.contentResolver, userData.media)
        try {
            compose.setContent {
                MaterialTheme {
                    ExternalStickerImportDialog(
                        baseUrl = "https://example.test",
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        importer = importer,
                        userData = userData,
                        onPickZip = {},
                        onImported = { id, summary ->
                            finalPackId = id
                            finalSummary = summary
                        },
                        onDismiss = {},
                    )
                }
            }

            compose.onNodeWithText("Link Telegram hoặc tên bộ").performTextInput("https://t.me/addstickers/big_paged")
            compose.onNodeWithText("Kiểm tra bộ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Mục 1–2 / 3").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Đợt tiếp →").assertExists()

            // Đổi tên bộ trước khi nhập đợt 1; đợt 2 phải giữ nguyên tên đã đặt và gộp chung 1 bộ.
            compose.onNodeWithText("Tên bộ khi lưu").performTextClearance()
            compose.onNodeWithText("Tên bộ khi lưu").performTextInput("Bộ Dài")
            compose.onNodeWithText("Nhập (2)").performClick()

            // Hộp thoại giữ mở và tự nạp đợt 2 (mục 3–3 / 3) kèm nút Xong.
            waitUntilReady {
                compose.onAllNodesWithText("Mục 3–3 / 3").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText("Nhập (1)").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(null, finalPackId)
            compose.onNodeWithText("Xong").assertIsDisplayed()

            compose.onNodeWithText("Nhập (1)").performClick()
            waitUntilReady { finalPackId != null }

            val mergedPack = assertNotNull(runBlocking { userData.packs.findByServerSlug("tg:big_paged") })
            assertEquals("Bộ Dài", mergedPack.name)
            val mergedItems = runBlocking { userData.packs.listPackItems(mergedPack.id) }
            assertEquals(3, mergedItems.size)
            assertTrue(finalSummary.contains("thêm mới 3"), "Tóm tắt phải cộng dồn cả 2 đợt: $finalSummary")
        } finally {
            client.close()
        }
    }
}
