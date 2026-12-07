package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KbThemeArchive
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaSource
import vn.projectb.data.MediaStorage
import vn.projectb.data.SettingsRepository
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSource
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.network.CatalogDiskCache
import vn.projectb.network.KeyboardApiClient

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class StoreScreenTest {
    // Đăng ký ComponentActivity thủ công để chạy Compose rule trên cả biến thể release không có ui-test-manifest.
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
        // Đóng DB cũ trong @Before (sau khi Compose rule của test trước đã huỷ hoàn toàn) để tránh cắt ngang coroutine đang chạy.
        resetTestSingletons()
        context.deleteDatabase("keyboard_user.db")
        MediaStorage.dir(context).deleteRecursively()
        File(context.cacheDir, "store-test-cache").deleteRecursively()
        File(context.cacheDir, "preview").deleteRecursively()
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
    fun displaysThemesEnqueuesDownloadAndShowsOfflineBannerWhenCached() {
        var offline = false
        val jsonHeaders = headersOf(
            HttpHeaders.ContentType to listOf("application/json"),
            HttpHeaders.ETag to listOf("\"t-v1\""),
        )
        val themesJson = """
            {
              "data": {
                "items": [{
                  "id": "th-1", "slug": "anh-dao", "name": "Anh đào",
                  "description": "Tông hồng nhẹ dịu mắt",
                  "previewUrl": "/files/sakura.webp",
                  "packageUrl": "/files/sakura.kbtheme",
                  "packageSha256": "${"a".repeat(64)}",
                  "packageSizeBytes": 204800,
                  "version": 1, "minAppVersion": 1, "downloadCount": 42, "tags": ["pastel", "sang"]
                }],
                "total": 1, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath == "/api/keyboard/v1/themes" -> {
                    if (offline) throw IOException("Mất mạng")
                    respond(themesJson, HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond(ByteArray(0), HttpStatusCode.NotFound)
            }
        }
        val cache = CatalogDiskCache(File(context.cacheDir, "store-test-cache"))
        val client = KeyboardApiClient(engine, cache)
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        runBlocking { repo.update { it.copy(wifiOnlyDownload = true) } }

        try {
            compose.setContent {
                val settings by repo.settings.collectAsState(initial = KeyboardSettings(wifiOnlyDownload = true))
                val editor = rememberSettingsEditor(repo)
                MaterialTheme {
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                    )
                }
            }

            waitUntilReady { compose.onAllNodesWithText("Anh đào").fetchSemanticsNodes().isNotEmpty() }
            // Lưới 2 cột chỉ hiển thị tên + tag gọn, không hiển thị mô tả dài hay nút Tải về trực tiếp trên thẻ.
            compose.onNodeWithText("#pastel").assertExists()
            compose.onNodeWithText("#sang").assertExists()
            compose.onNodeWithText("Tông hồng nhẹ dịu mắt").assertDoesNotExist()
            compose.onNodeWithText("Tải về").assertDoesNotExist()

            // Chạm thẻ để mở hộp thoại chi tiết rồi tải về: kiểm tra WorkManager xếp hàng kèm ràng buộc chỉ Wi-Fi.
            compose.onNodeWithTag("theme_grid_card_anh-dao").performClick()
            waitUntilReady { compose.onAllNodesWithText("Tải về").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tông hồng nhẹ dịu mắt").assertExists()
            compose.onNodeWithText("200 KB · 42 lượt tải").assertExists()
            compose.onNodeWithText("Chính thức · Hệ thống").assertExists()
            compose.onNodeWithText("Tải về").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Đã xếp hàng tải chủ đề «Anh đào»").fetchSemanticsNodes().isNotEmpty()
            }
            val works = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(DownloadScheduler.uniqueThemeWorkName("anh-dao"))
                .get()
            assertEquals(1, works.size)
            assertEquals(NetworkType.UNMETERED, works.single().constraints.requiredNetworkType)

            // Mô phỏng mất mạng sau khi đã có cache đĩa: đổi URL tạm hay mở lại -> thử bằng mở tab khác rồi quay lại.
            offline = true
            compose.onNodeWithText("Bộ sticker & GIF").performClick()
            compose.onNodeWithText("Chủ đề").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Đang ngoại tuyến — hiển thị danh mục đã lưu").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Anh đào").assertExists()
            compose.onNodeWithText("Thử lại").assertExists()
        } finally {
            client.close()
        }
    }

    @Test
    fun labanStoreShowsPromoSliderFiltersSourceCategorySearchAndHidesDownloadWhenInstalled() {
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val sha = "a".repeat(64)
        val themesJson = """
            {
              "data": {
                "items": [
                  {
                    "id": "th-1", "slug": "aurora-live", "name": "Cực quang Bắc",
                    "description": "Mô tả cực quang chi tiết", "category": "space",
                    "isFeatured": true, "animatedImage": true, "hasOrnament": true, "effect": "AURORA_SILK",
                    "keyShape": "GLOSSY_GLASS", "font": "space_grotesk", "soundPack": "water_drop",
                    "source": "system", "authorName": "Hệ thống",
                    "previewUrl": "/files/aurora.webp", "packageUrl": "/files/aurora.kbtheme",
                    "packageSha256": "$sha", "packageSizeBytes": 307200,
                    "downloadCount": 120, "tags": ["cực quang", "nền động", "tối"]
                  },
                  {
                    "id": "th-2", "slug": "gold-classic", "name": "Vàng cổ điển",
                    "description": "Mô tả vàng cổ điển", "category": "classic",
                    "isFeatured": true, "source": "system", "authorName": "Hệ thống",
                    "previewUrl": "/files/gold.webp", "packageUrl": "/files/gold.kbtheme",
                    "packageSha256": "$sha", "packageSizeBytes": 204800,
                    "downloadCount": 80, "tags": ["sang trọng", "3d"]
                  },
                  {
                    "id": "th-3", "slug": "community-sakura", "name": "Hoa đào cộng đồng",
                    "description": "Mô tả hoa đào cộng đồng", "category": "pastel",
                    "isFeatured": false, "source": "community", "authorName": "Minh Anh",
                    "previewUrl": "/files/sakura.webp", "packageUrl": "/files/sakura.kbtheme",
                    "packageSha256": "$sha", "packageSizeBytes": 184320,
                    "downloadCount": 300, "tags": ["pastel", "nhẹ nhàng"]
                  },
                  {
                    "id": "th-4", "slug": "legacy-mint", "name": "Bạc hà mát",
                    "description": "Mô tả bạc hà cũ", "category": "pastel",
                    "isFeatured": false, "source": "system", "authorName": "Hệ thống",
                    "previewUrl": "/files/mint.webp", "packageUrl": "/files/mint.kbtheme",
                    "packageSha256": "$sha", "packageSizeBytes": 153600,
                    "downloadCount": 15, "tags": ["mát"]
                  }
                ],
                "total": 4, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            if (request.url.encodedPath == "/api/keyboard/v1/themes") {
                respond(themesJson, HttpStatusCode.OK, jsonHeaders)
            } else {
                respond(ByteArray(0), HttpStatusCode.NotFound)
            }
        }
        val client = KeyboardApiClient(engine)
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        // Cài sẵn 1 chủ đề theo slug xác định và 1 chủ đề kiểu cũ (trùng tên, nguồn SERVER) để kiểm tra ẩn nút Tải về.
        runBlocking {
            val zipOut = ByteArrayOutputStream()
            KbThemeArchive.write(BuiltInThemes.DARK_SPEC.copy(name = "Cực quang Bắc"), null, zipOut)
            userData.themes.importKbTheme(
                ByteArrayInputStream(zipOut.toByteArray()),
                source = ThemeSource.SERVER,
                remoteSlug = "aurora-live",
            )
            userData.themes.saveNew(
                BuiltInThemes.LIGHT_SPEC.copy(name = "Bạc hà mát"),
                source = ThemeSource.SERVER,
            )
        }
        var latestSettings = KeyboardSettings()
        var createClicked = false

        try {
            compose.setContent {
                val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                latestSettings = settings
                val editor = rememberSettingsEditor(repo)
                MaterialTheme {
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                        onCreateTheme = { createClicked = true },
                    )
                }
            }

            waitUntilReady {
                compose.onAllNodesWithText("Không gian").fetchSemanticsNodes().isNotEmpty()
            }
            // Slider quảng bá + danh mục + tag rút gọn, không hiện mô tả dài trên lưới.
            compose.onNodeWithTag("promo_banner_pager").assertExists()
            compose.onNodeWithTag("promo_banner_card_aurora-live").assertExists()
            compose.onNodeWithText("Cổ điển").assertExists()
            compose.onNodeWithText("+1").assertExists()
            compose.onNodeWithText("Mô tả cực quang chi tiết").assertDoesNotExist()
            compose.onNodeWithText("Mô tả hoa đào cộng đồng").assertDoesNotExist()

            // Chủ đề đã cài theo slug: mở chi tiết KHÔNG hiện nút "Tải về", hiện "Đã có trên máy", huy hiệu tuỳ chỉnh & nút "Áp dụng".
            compose.onNodeWithTag("theme_grid_card_aurora-live").performClick()
            waitUntilReady { compose.onAllNodesWithText("Đã có trên máy").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Hoạ tiết phím").assertExists()
            compose.onNodeWithText("Font: Space Grotesk").assertExists()
            compose.onNodeWithText("Âm: Giọt nước").assertExists()
            compose.onNodeWithText("ĐANG PHÁT").assertExists()
            compose.onNodeWithText("ĐANG PHÁT").performClick()
            waitUntilReady { compose.onAllNodesWithText("TẠM DỪNG").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải về").assertDoesNotExist()
            compose.onNodeWithText("Áp dụng").performClick()
            val expectedAuroraId = ThemeRepository.serverThemeId("aurora-live")
            waitUntilReady { latestSettings.themeId == expectedAuroraId }

            // Mở lại sau khi áp dụng: hiện "Đang dùng", không hiện "Tải về" lẫn "Áp dụng".
            compose.onNodeWithTag("theme_grid_card_aurora-live").performClick()
            waitUntilReady { compose.onAllNodesWithText("Đang dùng").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải về").assertDoesNotExist()
            compose.onNodeWithText("Áp dụng").assertDoesNotExist()
            compose.onNodeWithText("Đóng").performClick()

            // Lọc "Cộng đồng": chỉ giữ chủ đề cộng đồng, mở chi tiết thấy tên tác giả và nút "Tải về" (chưa cài).
            compose.onNodeWithTag("shortcut_community").performClick()
            waitUntilReady { compose.onAllNodesWithText("Cộng đồng (1)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("theme_grid_card_community-sakura").assertExists()
            compose.onNodeWithTag("theme_grid_card_gold-classic").assertDoesNotExist()
            compose.onNodeWithTag("theme_grid_card_community-sakura").performClick()
            waitUntilReady { compose.onAllNodesWithText("Cộng đồng · Minh Anh").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải về").assertExists()
            compose.onNodeWithText("Đóng").performClick()

            // Lọc "Hệ thống": ẩn chủ đề cộng đồng, kiểm tra chủ đề cũ "Bạc hà mát" cũng ẩn nút "Tải về".
            compose.onNodeWithTag("shortcut_system").performClick()
            waitUntilReady { compose.onAllNodesWithText("Hệ thống (3)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("theme_grid_card_community-sakura").assertDoesNotExist()
            compose.onNodeWithTag("theme_grid_card_legacy-mint").performScrollTo().performClick()
            waitUntilReady { compose.onAllNodesWithText("Đã có trên máy").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải về").assertDoesNotExist()
            compose.onNodeWithText("Đóng").performClick()

            // Lọc "Xếp hạng": gắn huy hiệu #1.
            compose.onNodeWithTag("shortcut_ranking").performClick()
            waitUntilReady { compose.onAllNodesWithText("#1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tất cả").performClick()
            waitUntilReady { compose.onAllNodesWithText("Không gian").fetchSemanticsNodes().isNotEmpty() }

            // Nhấn tiêu đề danh mục để mở toàn bộ danh mục đó.
            compose.onNodeWithText("Cổ điển").performClick()
            waitUntilReady { compose.onAllNodesWithText("Cổ điển (1)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("theme_grid_card_gold-classic").assertExists()
            compose.onNodeWithText("Tất cả").performClick()

            // Tìm kiếm theo tên tác giả cộng đồng.
            compose.onNodeWithContentDescription("Tìm kiếm chủ đề").performClick()
            waitUntilReady { compose.onAllNodesWithText("Tất cả").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("theme_search_field").performTextInput("Minh Anh")
            waitUntilReady { compose.onAllNodesWithText("Tìm kiếm «Minh Anh» (1)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("theme_grid_card_community-sakura").assertExists()
            compose.onNodeWithTag("theme_grid_card_gold-classic").assertDoesNotExist()

            // Nút CTA tự tạo bàn phím (không bị snackbar che do nằm ở Scaffold.floatingActionButton).
            compose.onNodeWithTag("store_create_theme_cta").performClick()
            waitUntilReady { createClicked }
            assertTrue(createClicked)
        } finally {
            client.close()
        }
    }

    @Test
    fun packDetailBookmarksOnlineAndDownloadsOfflineWithRecord() {
        var packDownloadRecorded = false
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val packsJson = """
            {
              "data": {
                "items": [{
                  "id": "p-1", "slug": "meo-vui", "name": "Mèo vui vẻ",
                  "description": "Bộ mèo dễ thương", "kind": "sticker",
                  "coverUrl": "/files/meo1.webp", "version": 2,
                  "downloadCount": 15, "itemCount": 2, "tags": ["meo", "vui"]
                }],
                "total": 1, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()
        val packDetailJson = """
            {
              "data": {
                "id": "p-1", "slug": "meo-vui", "name": "Mèo vui vẻ",
                "description": "Bộ mèo dễ thương", "kind": "sticker",
                "coverUrl": "/files/meo1.webp", "version": 2,
                "downloadCount": 15, "itemCount": 2, "tags": ["meo"],
                "items": [
                  {
                    "id": "i-1", "url": "/files/meo1.webp", "mime": "image/webp",
                    "width": 512, "height": 512, "sizeBytes": 12000, "sha256": "${"b".repeat(64)}", "sortOrder": 0
                  },
                  {
                    "id": "i-2", "url": "/files/meo2.webp", "mime": "image/webp",
                    "width": 512, "height": 512, "sizeBytes": 14000, "sha256": "${"c".repeat(64)}", "sortOrder": 1
                  }
                ]
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath == "/api/keyboard/v1/themes" ->
                    respond("""{"data":{"items":[],"total":0,"page":1,"perPage":50},"error":null}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath == "/api/keyboard/v1/packs" ->
                    respond(packsJson, HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath == "/api/keyboard/v1/packs/meo-vui" ->
                    respond(packDetailJson, HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath == "/api/keyboard/v1/packs/meo-vui/download" && request.method == HttpMethod.Post -> {
                    packDownloadRecorded = true
                    respond("""{"data":{"slug":"meo-vui","downloadCount":16,"counted":true},"error":null}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond(ByteArray(0), HttpStatusCode.NotFound)
            }
        }
        val client = KeyboardApiClient(engine)
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)

        try {
            compose.setContent {
                val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                val editor = rememberSettingsEditor(repo)
                MaterialTheme {
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                    )
                }
            }

            compose.onNodeWithText("Bộ sticker & GIF").performClick()
            waitUntilReady { compose.onAllNodesWithText("Mèo vui vẻ").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("2 mục · 15 lượt tải").assertExists()

            // Đánh dấu online: không tải tệp về đĩa, localPath == null.
            compose.onNodeWithText("Mèo vui vẻ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Đánh dấu (online)").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Đánh dấu (online)").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Đánh dấu (online)").fetchSemanticsNodes().isEmpty() &&
                    runBlocking { userData.media.listAll().size == 2 && userData.packs.listPacks().size == 1 }
            }
            val bookmarkedItems = runBlocking { userData.media.listAll() }
            assertEquals(2, bookmarkedItems.size)
            assertTrue(bookmarkedItems.all { it.source == MediaSource.SERVER && it.localPath == null })
            assertTrue(MediaStorage.dir(context).listFiles().orEmpty().isEmpty())

            // Mở lại và bấm "Tải toàn bộ về máy": xếp hàng tải từng mục và ghi nhận lượt tải.
            compose.onNodeWithText("Mèo vui vẻ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Tải toàn bộ về máy").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Tải toàn bộ về máy").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Tải toàn bộ về máy").fetchSemanticsNodes().isEmpty() && packDownloadRecorded
            }
            assertTrue(packDownloadRecorded)
            val wm = WorkManager.getInstance(context)
            bookmarkedItems.forEach { item ->
                val queued = wm.getWorkInfosForUniqueWork(DownloadScheduler.uniqueMediaWorkName(item.id)).get()
                assertEquals(1, queued.size)
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun gifTabShowsGiphyAttributionBookmarksOnlineWithoutOfflineDownloadAndEditsServerSettings() {
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        var lastGifSearch: String? = null
        val gifJson = """
            {
              "data": {
                "provider": "giphy",
                "attribution": { "name": "GIPHY", "text": "Powered by GIPHY", "url": "https://giphy.com" },
                "allowOfflineDownload": false,
                "nextCursor": "24",
                "items": [{
                  "remoteId": "giphy:cat-1", "title": "Mèo nhảy",
                  "previewUrl": "https://cdn.example/cat-sm.gif",
                  "fullUrl": "https://cdn.example/cat-full.gif",
                  "mime": "image/gif", "width": 320, "height": 240, "sizeBytes": 42000
                }]
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/keyboard/v1/themes" ->
                    respond("""{"data":{"items":[],"total":0,"page":1,"perPage":50},"error":null}""", HttpStatusCode.OK, jsonHeaders)
                "/api/keyboard/v1/gifs/trending" ->
                    respond(gifJson, HttpStatusCode.OK, jsonHeaders)
                "/api/keyboard/v1/gifs/search" -> {
                    lastGifSearch = request.url.parameters["q"]
                    respond(gifJson, HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond(ByteArray(0), HttpStatusCode.NotFound)
            }
        }
        val client = KeyboardApiClient(engine)
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var latestSettings = KeyboardSettings()

        try {
            compose.setContent {
                val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                latestSettings = settings
                val editor = rememberSettingsEditor(repo)
                MaterialTheme {
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                    )
                }
            }

            compose.onNodeWithText("Tìm GIF").performClick()
            waitUntilReady { compose.onAllNodesWithText("Powered by GIPHY").fetchSemanticsNodes().isNotEmpty() }
            // Không bao giờ hiện nút tải offline khi allowOfflineDownload == false.
            compose.onNodeWithText("Tải về").assertDoesNotExist()
            compose.onNodeWithText("Tải toàn bộ về máy").assertDoesNotExist()

            // Tìm kiếm theo từ khoá và chạm GIF để đánh dấu online.
            compose.onNode(hasSetTextAction()).performTextInput("meo")
            compose.onNodeWithText("Tìm").performClick()
            waitUntilReady { lastGifSearch == "meo" }

            compose.onNodeWithContentDescription("Mèo nhảy").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Đã đánh dấu GIF vào kho").fetchSemanticsNodes().isNotEmpty()
            }
            val saved = runBlocking { userData.media.listAll().single() }
            assertEquals(MediaSource.GIPHY, saved.source)
            assertNull(saved.localPath)
            assertEquals("Mèo nhảy", saved.name)
            assertEquals("giphy:cat-1", saved.remoteId)

            // Mở cài đặt máy chủ, kiểm tra từ chối URL sai rồi lưu URL hợp lệ + bật chỉ tải Wi-Fi.
            compose.onNodeWithContentDescription("Cài đặt máy chủ").performClick()
            waitUntilReady { compose.onAllNodesWithText("Địa chỉ máy chủ").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(KeyboardApiClient.DEFAULT_BASE_URL).performTextClearance()
            compose.onNodeWithText("Địa chỉ máy chủ").performTextInput("ftp://bad-host")
            compose.onNodeWithText("Lưu").assertIsNotEnabled()

            compose.onNodeWithText("ftp://bad-host").performTextClearance()
            compose.onNodeWithText("Địa chỉ máy chủ").performTextInput("https://selfhost.example.vn/")
            compose.onNodeWithText("Chỉ tải khi có Wi-Fi").performClick()
            compose.onNodeWithText("Lưu").assertIsEnabled().performClick()

            // Quan sát qua flow đã collect thay vì gọi repo.settings.first() dồn dập khi DataStore đang ghi tệp trên Windows.
            waitUntilReady {
                latestSettings.serverBaseUrl == "https://selfhost.example.vn" && latestSettings.wifiOnlyDownload
            }
            val updated = runBlocking { repo.settings.first() }
            assertEquals("https://selfhost.example.vn", updated.serverBaseUrl)
            assertTrue(updated.wifiOnlyDownload)
            assertFalse(saved.isDownloaded)
        } finally {
            client.close()
        }
    }

    @Test
    fun gifTabFallsBackToProviderAttributionWhenTextIsBlank() {
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val gifJson = """
            {
              "data": {
                "provider": "klipy",
                "attribution": { "name": "KLIPY", "text": "", "url": "https://klipy.com" },
                "allowOfflineDownload": false,
                "items": [{
                  "remoteId": "klipy:dog-1", "title": "Cún chạy",
                  "previewUrl": "https://cdn.example/dog-sm.gif",
                  "fullUrl": "https://cdn.example/dog-full.gif",
                  "mime": "image/gif", "width": 320, "height": 240, "sizeBytes": 12000
                }]
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/keyboard/v1/themes" ->
                    respond("""{"data":{"items":[],"total":0,"page":1,"perPage":50},"error":null}""", HttpStatusCode.OK, jsonHeaders)
                "/api/keyboard/v1/gifs/trending" ->
                    respond(gifJson, HttpStatusCode.OK, jsonHeaders)
                else -> respond(ByteArray(0), HttpStatusCode.NotFound)
            }
        }
        val client = KeyboardApiClient(engine)
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)

        try {
            compose.setContent {
                val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                val editor = rememberSettingsEditor(repo)
                MaterialTheme {
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = OnlinePreviewCache(context, client),
                        downloadScheduler = DownloadScheduler(context),
                    )
                }
            }

            compose.onNodeWithText("Tìm GIF").performClick()
            waitUntilReady {
                compose.onAllNodesWithText("Powered by KLIPY").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Powered by KLIPY").assertExists()
        } finally {
            client.close()
        }
    }
}
