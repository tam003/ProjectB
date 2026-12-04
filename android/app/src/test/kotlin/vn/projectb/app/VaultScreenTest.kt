package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
import kotlin.test.assertTrue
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
            waitUntilReady { compose.onAllNodesWithText("Chi tiết mục").fetchSemanticsNodes().isNotEmpty() }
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
}
