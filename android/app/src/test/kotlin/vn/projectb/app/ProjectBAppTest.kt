package vn.projectb.app

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import vn.projectb.data.AppThemeMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KbThemeArchive
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyShape
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaDao
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaRepository
import vn.projectb.data.MediaSearchRow
import vn.projectb.data.MediaSource
import vn.projectb.data.SettingsRepository
import vn.projectb.data.SoundPack
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeSlot
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.keyboard.theme.ThemeResolver
import vn.projectb.network.KeyboardApiClient
import vn.projectb.vietnamese.InputMethod

// Màn hình cao để danh sách trang chủ (LazyColumn) dựng đủ các mục cần kiểm.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ProjectBAppTest {
    // ui-test-manifest chỉ gắn vào bản debug để không lọt vào APK release; đăng ký ComponentActivity ở đây để testReleaseUnitTest cũng chạy được.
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
    private var latestSettings = KeyboardSettings()

    // Singleton của cả tiến trình: tạo lại để không dùng DataStore/CSDL của test trước.
    @Before
    fun resetSingletons() {
        latestSettings = KeyboardSettings()
        for (type in listOf(SettingsRepository::class.java, UserData::class.java)) {
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }

    private fun show(step: SetupStep = SetupStep.DONE, startRoute: String? = null) {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        compose.setContent {
            val collected by repository.settings.collectAsState(initial = KeyboardSettings())
            latestSettings = collected
            MaterialTheme {
                ProjectBApp(step, repository, userData, AppActions(openImeSettings = {}, showImePicker = {}), startRoute = startRoute)
            }
        }
        if (startRoute == null) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun homeOpensLayoutScreenAndComesBack() {
        show()
        compose.onNodeWithText("Chiều cao 100%, một tay: tắt").assertExists()
        compose.onNodeWithText("Bộ nhớ tạm").assertExists()
        compose.onNodeWithText("Bố cục bàn phím").performClick()
        compose.onNodeWithText("Chiều cao bàn phím").assertExists()
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithText("Bộ nhớ tạm").assertExists()
    }

    @Test
    fun setupBannerShowsCurrentStep() {
        show(SetupStep.SELECT)
        compose.onNodeWithText("Chọn bàn phím").assertExists()
    }

    @Test
    fun keyboardButtonOpensTryScreen() {
        show()
        compose.onNodeWithContentDescription("Gõ thử").performClick()
        compose.onNodeWithText("Ô số điện thoại").assertExists()
        compose.onNodeWithText("Nhận ảnh: bấm GIF trên bàn phím rồi chạm một ảnh").assertExists()
    }

    @Test
    fun numberRowSwitchIsLockedForVni() {
        runBlocking { SettingsRepository.get(context).update { it.copy(inputMethod = InputMethod.VNI) } }
        show()
        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Kiểu gõ VNI dùng số để bỏ dấu nên luôn có hàng số").assertExists()
        compose.onNodeWithText("Hàng số trên bàn phím chữ").assertIsNotEnabled()
    }

    @Test
    fun homeShowsStickerRowAndOpensItsScreen() {
        show()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Sticker và GIF"))
        compose.onNodeWithText("Chưa có mục nào").assertExists()
        compose.onNodeWithText("Sticker và GIF").performClick()
        compose.onNodeWithText("Nhập từ máy").assertExists()
        compose.onNodeWithText("Chưa có mục nào.").assertExists()
    }

    @Test
    fun keyboardLinkOpensStickerScreenDirectly() {
        show(startRoute = Routes.STICKERS)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nhập từ máy").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun keyboardLinkDoesNotReopenAfterBackAndRestore() {
        val restoration = StateRestorationTester(compose)
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        restoration.setContent {
            MaterialTheme {
                ProjectBApp(SetupStep.DONE, repository, userData, AppActions(openImeSettings = {}, showImePicker = {}), startRoute = Routes.STICKERS)
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nhập từ máy").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText("Bố cục bàn phím").assertExists()
        compose.onNodeWithText("Nhập từ máy").assertDoesNotExist()
    }

    @Test
    fun stickerScreenShowsMissingIconAndDeletesOnLongPress() {
        runBlocking {
            UserData.get(context).media.add(
                MediaItem(
                    kind = MediaKind.STICKER,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = "missing.webp",
                    mime = "image/webp",
                    width = 100,
                    height = 100,
                    sizeBytes = 100,
                    sha256 = "abc123",
                    addedAt = 1L,
                ),
            )
        }
        show(startRoute = Routes.STICKERS)
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Không tải được ảnh").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Sticker").performTouchInput { longClick() }
        compose.onNodeWithText("Xoá ảnh này khỏi kho?").assertExists()
        compose.onNodeWithText("Xoá").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Chưa có mục nào.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun stickerScreenReenablesImportButtonWhenImportIsCancelled() {
        val dir = File(context.cacheDir, "sticker-screen-cancel-test").apply { deleteRecursively(); mkdirs() }
        val sources = File(context.cacheDir, "sticker-screen-cancel-src").apply { deleteRecursively(); mkdirs() }
        val cancellingDao = object : MediaDao {
            override fun observeAll() = flowOf(emptyList<MediaItem>())
            override fun observeFavorites() = flowOf(emptyList<MediaItem>())
            override fun observeCount() = flowOf(0)
            override suspend fun listAll() = emptyList<MediaItem>()
            override suspend fun findById(id: Long): MediaItem? = null
            override suspend fun findByIds(ids: List<Long>) = emptyList<MediaItem>()
            override suspend fun findBySha(sha256: String): MediaItem? = throw CancellationException("huỷ thử")
            override suspend fun findByRemoteId(source: MediaSource, remoteId: String): MediaItem? = null
            override suspend fun insert(item: MediaItem) = -1L
            override suspend fun markUsed(id: Long, now: Long) = Unit
            override suspend fun setFavorite(id: Long, favorite: Boolean) = Unit
            override suspend fun setFavoriteMany(ids: List<Long>, favorite: Boolean) = Unit
            override suspend fun rename(id: Long, name: String) = Unit
            override suspend fun markDownloaded(id: Long, localPath: String, sha256: String, sizeBytes: Long, mime: String) = 0
            override suspend fun clearLocalPath(id: Long) = Unit
            override suspend fun delete(id: Long) = Unit
            override suspend fun deleteMany(ids: List<Long>) = Unit
            override fun observeSearchRows() = flowOf(emptyList<MediaSearchRow>())
        }
        val media = MediaRepository(cancellingDao, dir)
        val userData = UserData.get(context)
        val client = KeyboardApiClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        val previewCache = OnlinePreviewCache(context, client)
        val downloadScheduler = DownloadScheduler(context)
        val gifFile = File(sources, "sample.gif").apply {
            writeBytes("GIF89a".toByteArray() + byteArrayOf(10, 0, 10, 0) + ByteArray(20))
        }
        val uri = Uri.fromFile(gifFile)
        val importer = MediaImporter(context.contentResolver, media, io = Dispatchers.Unconfined)
        val registryOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    @Suppress("UNCHECKED_CAST")
                    dispatchResult(requestCode, listOf(uri) as O)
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
                            previewCache = previewCache,
                            downloadScheduler = downloadScheduler,
                            onOpenStorage = {},
                            onBack = {},
                        )
                    }
                }
            }
            compose.onNodeWithText("Nhập từ máy").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Nhập từ máy").assertIsEnabled()
        } finally {
            client.close()
        }
    }

    @Test
    fun bottomTabsSwitchToThemesAndHideOnSubscreens() {
        show()
        compose.onNodeWithText("Chủ đề").assertExists()
        compose.onNodeWithText("Chủ đề").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Tạo chủ đề mới").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Tạo chủ đề").fetchSemanticsNodes().isNotEmpty() }
        // Thanh tab dưới phải ẩn khi đang trong màn hình con (Trình tạo chủ đề).
        compose.onNodeWithText("Cài đặt").assertDoesNotExist()
    }

    @Test
    fun keyboardLinkOpensThemesTabDirectly() {
        show(startRoute = Routes.THEMES)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun themeEditorCreatesSavesAndSelectsCustomTheme() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        show(startRoute = Routes.THEMES)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithContentDescription("Tạo chủ đề mới").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Tạo chủ đề").fetchSemanticsNodes().isNotEmpty() }

        // Kiểm tra khung xem trước tương tác trực tiếp (không còn hàng nút Chữ / Ký hiệu / Popup) và 4 tab chỉnh sửa.
        assertTrue(compose.onAllNodesWithText("Chữ").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Ký hiệu").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Popup").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Chạm phím bên dưới để thử…").assertExists()
        compose.onNodeWithContentDescription("Xem trước chủ đề bàn phím").performTouchInput {
            click(Offset(width * 0.15f, height * 0.15f))
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("Xoá chữ thử").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Xoá chữ thử").performClick()
        compose.onNodeWithText("Chạm phím bên dưới để thử…").assertExists()

        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Mẫu phím phổ biến").assertExists()
        // Chủ đề mới mặc định chọn Nền mờ (30%); hiện đủ nhóm phổ biến gồm Viền nổi 3D, Chuyển sắc, Khói mờ, Kính chéo.
        compose.onNodeWithText("Nền mờ").assertIsSelected()
        compose.onNodeWithText("Chuyển sắc").assertExists()
        compose.onNodeWithText("Khói mờ").assertExists()
        compose.onNodeWithText("Kính chéo").assertExists()
        compose.onNodeWithText("Viền nổi 3D").performScrollTo().assertExists()
        assertTrue(compose.onAllNodesWithText("Tai mèo").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Xem thêm (15)").performScrollTo().performClick()
        assertTrue(compose.onAllNodesWithText("Kim cương").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Lục giác").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Tai mèo").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Thu gọn").performScrollTo().performClick()
        compose.onNodeWithText("Phím cơ 3D").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Độ mờ đục phím").performScrollTo().assertExists()
        compose.onNodeWithText("Chữ & Font").performClick()
        compose.onNodeWithText("Font chữ").assertExists()
        compose.onNodeWithText("Chung").performClick()

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Xanh ngọc")
        compose.onNodeWithText("Lưu").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() &&
                runBlocking {
                    val saved = userData.themes.themes.first().firstOrNull { it.name == "Xanh ngọc" }
                    saved != null && latestSettings.themeId == saved.id
                }
        }
        val savedList = runBlocking { userData.themes.themes.first() }
        assertTrue(savedList.any { it.name == "Xanh ngọc" })
        val activeId = runBlocking { repository.settings.first().themeId }
        assertEquals(savedList.first { it.name == "Xanh ngọc" }.id, activeId)
        val savedSpec = ThemeResolver.editableSpecFor(context, activeId, isSystemDark = false, userData.themes).first
        assertEquals(KeyShape.KEYCAP_3D, savedSpec.key.shape)
    }

    @Test
    fun themeEditorEditsCustomThemeResetsAndPromptsDiscard() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val created = runBlocking {
            userData.themes.saveNew(BuiltInThemes.LIGHT_SPEC.copy(name = "Bản gốc"))
        }
        var closed = false
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = created.id,
                    fromId = null,
                    slot = ThemeSlot.LIGHT,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = { closed = true },
                )
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Chung").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Chung").performClick()
        compose.onNodeWithText("Bản gốc").assertExists()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Đang sửa")

        // Khôi phục về bản gốc phải trả tên về giá trị đã lưu và đóng thẳng không hỏi bỏ thay đổi.
        compose.onNodeWithText("Khôi phục về bản gốc").performClick()
        compose.onNodeWithText("Bản gốc").assertExists()

        // Sửa lại lần nữa rồi bấm Đóng: phải hiện hộp thoại xác nhận bỏ thay đổi.
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Chưa lưu")
        compose.onNodeWithContentDescription("Đóng").performClick()
        compose.onNodeWithText("Bỏ thay đổi?").assertExists()
        compose.onNodeWithText("Bỏ thay đổi").performClick()
        assertTrue(closed)
    }

    @Test
    fun themeEditorPhotoPickerHandlesActivityNotFound() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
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
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val editor = rememberSettingsEditor(repository)
                    ThemeEditorScreen(
                        editId = null,
                        fromId = null,
                        slot = null,
                        settings = KeyboardSettings(),
                        themeRepo = userData.themes,
                        editor = editor,
                        onDone = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Ảnh").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Chọn ảnh nền").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Thiết bị không có trình chọn ảnh").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun routeRequestIdReopensThemesAfterNavigatingBack() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var startRoute by mutableStateOf<String?>(Routes.THEMES)
        var requestId by mutableIntStateOf(0)
        compose.setContent {
            MaterialTheme {
                ProjectBApp(
                    setupStep = SetupStep.DONE,
                    repository = repository,
                    userData = userData,
                    actions = AppActions(openImeSettings = {}, showImePicker = {}),
                    startRoute = startRoute,
                    routeRequestId = requestId,
                )
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cài đặt").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }

        // Giả lập onNewIntent gửi lại cùng route THEMES với requestId tăng lên.
        startRoute = Routes.THEMES
        requestId++
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ghép cặp Sáng / Tối riêng").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aboutScreenDisplaysFontOflNotices() {
        show()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Giới thiệu và giấy phép"))
        compose.onNodeWithText("Giới thiệu và giấy phép").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Font chữ mở (SIL OFL 1.1)").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Giấy phép SIL Open Font License 1.1").assertExists()
    }

    @Test
    fun themeEditorPreservesNameTabAndTypedPreviewAcrossStateRestoration() {
        val restoration = StateRestorationTester(compose)
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        restoration.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = null,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = {},
                )
            }
        }

        // Gõ một phím chữ rồi phím cách để chốt văn bản vào committedPreview (được lưu qua khôi phục trạng thái).
        compose.onNodeWithContentDescription("Xem trước chủ đề bàn phím").performTouchInput {
            click(Offset(width * 0.15f, height * 0.15f))
            click(Offset(width * 0.50f, height * 0.88f))
        }
        compose.onNodeWithText("Chung").performClick()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Chủ đề đã xoay")

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithText("Chung").assertIsSelected()
        compose.onNodeWithContentDescription("Xoá chữ thử").assertExists()
        compose.onNodeWithText("Chủ đề đã xoay").assertExists()
        compose.onNodeWithContentDescription("Đóng").performClick()
        compose.onNodeWithText("Bỏ thay đổi?").assertExists()
    }

    @Test
    fun homeAppThemeModeDialogPersistsSelection() {
        show()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Giao diện ứng dụng"))
        compose.onNodeWithText("Theo hệ thống").assertExists()
        compose.onNodeWithText("Giao diện ứng dụng").performClick()
        compose.onNodeWithText("Tối").performClick()
        compose.waitUntil(5_000) {
            latestSettings.appThemeMode == AppThemeMode.DARK &&
                compose.onAllNodesWithText("Tối").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Giao diện ứng dụng").performClick()
        compose.onNodeWithText("Sáng").performClick()
        compose.waitUntil(5_000) {
            latestSettings.appThemeMode == AppThemeMode.LIGHT &&
                compose.onAllNodesWithText("Sáng").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun themeEditorDuplicatingImageThemeShowsErrorWhenOriginalImageReadFails() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val source = runBlocking {
            userData.themes.saveNew(
                BuiltInThemes.DARK_SPEC.copy(
                    name = "Nguồn ảnh",
                    background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = "background.webp"),
                ),
                backgroundWebp = byteArrayOf(1, 2, 3, 4),
            )
        }
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = source.id,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = {},
                )
            }
        }

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Chung").fetchSemanticsNodes().isNotEmpty() }
        // Xoá file ảnh nền gốc sau khi màn hình đã mở (chờ LaunchedEffect giải mã xong trên Windows) để kích hoạt lỗi IO khi đọc lúc Lưu nhân bản.
        val bgFile = File(File(userData.themes.rootDir, source.dirName), "background.webp")
        compose.waitUntil(5_000) { bgFile.delete() }

        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Không lưu được chủ đề vào bộ nhớ").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, runBlocking { userData.themes.themes.first() }.size)
    }

    @Test
    fun feedbackScreenShowsSoundEffectsAndPersistsChanges() {
        val repository = SettingsRepository.get(context)
        show()

        compose.onNodeWithText("Rung: bật · Âm: tắt").assertExists()
        compose.onNodeWithText("Âm thanh và rung").performClick()

        // Không còn chữ giữ chỗ "sắp có" / "bản sau" nữa.
        compose.onNodeWithText("sắp có", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("bản sau", substring = true, ignoreCase = true).assertDoesNotExist()

        // Đủ 3 phần: Âm thanh, Hiệu ứng, Rung.
        compose.onNodeWithText("Âm thanh").assertExists()
        compose.onNodeWithText("Âm thanh khi gõ").assertExists()
        compose.onNodeWithText("Không phát âm thanh khi máy ở chế độ Im lặng hoặc Rung.").assertExists()
        compose.onNodeWithText("Bộ âm thanh").assertExists()
        SoundPack.entries.forEach { pack ->
            compose.onNodeWithText(pack.displayName).performScrollTo().assertExists()
        }
        compose.onNodeWithText("Âm lượng âm gõ phím").performScrollTo().assertExists()
        compose.onNodeWithText("70%").performScrollTo().assertExists()

        compose.onNodeWithText("Hiệu ứng").performScrollTo().assertExists()
        compose.onNodeWithText("Phóng to phím khi chạm").performScrollTo().assertExists()
        compose.onNodeWithText("Hiệu ứng khi gõ").performScrollTo().assertExists()
        KeyEffectType.entries.forEach { effect ->
            compose.onNodeWithText(effect.displayName).performScrollTo().assertExists()
        }
        assertEquals(2, compose.onAllNodesWithText("Theo chủ đề").fetchSemanticsNodes().size)

        compose.onNodeWithText("Rung").performScrollTo().assertExists()
        compose.onNodeWithText("Rung khi gõ").performScrollTo().assertExists()

        // Bật âm thanh, chọn Phím cơ, chỉnh âm lượng, tắt phóng to phím và chọn hiệu ứng Gợn sóng.
        compose.onNodeWithText("Âm thanh khi gõ").performScrollTo().performClick()
        compose.onNodeWithText("Phím cơ").performScrollTo().performClick()
        compose.onNode(hasStateDescription("70%")).performScrollTo().performTouchInput {
            click(percentOffset(0.2f, 0.5f))
        }
        compose.onNodeWithText("Phóng to phím khi chạm").performScrollTo().performClick()
        compose.onNodeWithText("Gợn sóng").performScrollTo().performClick()

        // Quan sát qua flow đã collect thay vì gọi repository.settings.first() dồn dập khi DataStore đang ghi trên Windows.
        compose.waitUntil(5_000) {
            val s = latestSettings
            s.soundEnabled &&
                s.soundPack == SoundPack.MECHANICAL.id &&
                s.soundVolume != KeyboardSettings.DEFAULT_SOUND_VOLUME &&
                !s.keyPopupEnabled &&
                s.keyEffect == KeyEffectType.RIPPLE.name
        }
        val updated = runBlocking { repository.settings.first() }
        assertTrue(updated.soundEnabled)
        assertEquals(SoundPack.MECHANICAL.id, updated.soundPack)
        assertTrue(updated.soundVolume in 0..100 && updated.soundVolume != KeyboardSettings.DEFAULT_SOUND_VOLUME)
        assertFalse(updated.keyPopupEnabled)
        assertEquals(KeyEffectType.RIPPLE.name, updated.keyEffect)

        // Quay lại trang chủ: dòng tóm tắt phải phản ánh ngay bộ âm mới.
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Rung: bật · Âm: Phím cơ").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun themeEditorGeneralTabSelectsAndSavesEffectAndSoundPack() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var done = false
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = null,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = { done = true },
                )
            }
        }

        compose.onNodeWithText("Chung").performClick()
        compose.onNodeWithText("Hiệu ứng mặc định của chủ đề").assertExists()
        compose.onNodeWithText("Bộ âm mặc định của chủ đề").assertExists()

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Chủ đề hiệu ứng")
        compose.onNodeWithText("Gợn sóng").performScrollTo().performClick()
        compose.onNodeWithText("Phím cơ").performScrollTo().performClick()
        compose.onNodeWithText("Lưu").performClick()

        compose.waitUntil(5_000) {
            compose.waitForIdle()
            done && runBlocking { userData.themes.themes.first().any { it.name == "Chủ đề hiệu ứng" } }
        }
        val saved = runBlocking { userData.themes.themes.first().first { it.name == "Chủ đề hiệu ứng" } }
        val savedSpec = runBlocking { userData.themes.loadSpec(saved.id) }
        assertNotNull(savedSpec)
        assertEquals(KeyEffectType.RIPPLE, savedSpec.effect)
        assertEquals(SoundPack.MECHANICAL.id, savedSpec.soundPack)
    }

    @Test
    fun themeEditorAnimatedGifShowsBatteryWarningHidesCropBlurAndPreservesBytes() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val gifBytes = sampleTwoFrameGifBytes()
        val gifFile = File(context.cacheDir, "pick-anim.gif").apply { writeBytes(gifBytes) }
        val registryOwner = pickerResultOwner(Uri.fromFile(gifFile))
        var done = false

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val editor = rememberSettingsEditor(repository)
                    ThemeEditorScreen(
                        editId = null,
                        fromId = null,
                        slot = null,
                        settings = KeyboardSettings(),
                        themeRepo = userData.themes,
                        editor = editor,
                        onDone = { done = true },
                    )
                }
            }
        }

        compose.onNodeWithText("Ảnh").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Chọn ảnh nền").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dùng nền động?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Nền động (GIF/WebP) có thể tốn pin hơn nền tĩnh. Bạn có muốn sử dụng làm nền bàn phím không?").assertExists()
        compose.onNodeWithText("Tiếp tục").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Đang dùng nền động (GIF/WebP). Chỉnh độ phủ tối bên dưới để chữ dễ đọc hơn.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cắt lại").assertDoesNotExist()
        compose.onNodeWithText("Độ mờ ảnh nền").assertDoesNotExist()
        compose.onNodeWithText("Đổi ảnh nền").assertExists()
        compose.onNodeWithText("Độ phủ tối").assertExists()

        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            done && runBlocking { userData.themes.themes.first().isNotEmpty() }
        }
        val saved = runBlocking { userData.themes.themes.first().first() }
        val savedSpec = runBlocking { userData.themes.loadSpec(saved.id) }
        assertNotNull(savedSpec)
        assertEquals(ThemeBackgroundType.IMAGE, savedSpec.background.type)
        assertTrue(savedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_GIF, savedSpec.background.imageFile)
        assertEquals(0, savedSpec.background.blurRadius)
        val storedBytes = runBlocking { userData.themes.backgroundFile(saved.id)?.readBytes() }
        assertNotNull(storedBytes)
        assertContentEquals(gifBytes, storedBytes)
    }

    @Test
    fun themeEditorAnimatedWebpSavesBackgroundWebpAndCancelKeepsSolid() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val webpBytes = sampleAnimatedWebpHeaderBytes()
        val webpFile = File(context.cacheDir, "pick-anim.webp").apply { writeBytes(webpBytes) }
        val registryOwner = pickerResultOwner(Uri.fromFile(webpFile))
        var done = false

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val editor = rememberSettingsEditor(repository)
                    ThemeEditorScreen(
                        editId = null,
                        fromId = null,
                        slot = null,
                        settings = KeyboardSettings(),
                        themeRepo = userData.themes,
                        editor = editor,
                        onDone = { done = true },
                    )
                }
            }
        }

        compose.onNodeWithText("Ảnh").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Chọn ảnh nền").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dùng nền động?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Huỷ").performClick()
        compose.onNodeWithText("Dùng nền động?").assertDoesNotExist()
        compose.onNodeWithText("Chọn ảnh nền").assertExists()

        compose.onNodeWithText("Chọn ảnh nền").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dùng nền động?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Tiếp tục").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Đổi ảnh nền").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Lưu").performClick()

        compose.waitUntil(5_000) {
            compose.waitForIdle()
            done && runBlocking { userData.themes.themes.first().isNotEmpty() }
        }
        val saved = runBlocking { userData.themes.themes.first().first() }
        val savedSpec = runBlocking { userData.themes.loadSpec(saved.id) }
        assertNotNull(savedSpec)
        assertTrue(savedSpec.background.animatedImage)
        assertEquals(KbThemeArchive.BACKGROUND_WEBP, savedSpec.background.imageFile)
        val storedBytes = runBlocking { userData.themes.backgroundFile(saved.id)?.readBytes() }
        assertNotNull(storedBytes)
        assertContentEquals(webpBytes, storedBytes)
    }

    @Test
    fun themeEditorOversizedAnimatedGifShowsErrorSnackbar() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val oversized = ByteArray(KbThemeArchive.MAX_IMAGE_BYTES + 16).also { buf ->
            "GIF89a".toByteArray(Charsets.US_ASCII).copyInto(buf)
            buf[6] = 10
            buf[8] = 10
        }
        val gifFile = File(context.cacheDir, "pick-oversized.gif").apply { writeBytes(oversized) }
        val registryOwner = pickerResultOwner(Uri.fromFile(gifFile))

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val editor = rememberSettingsEditor(repository)
                    ThemeEditorScreen(
                        editId = null,
                        fromId = null,
                        slot = null,
                        settings = KeyboardSettings(),
                        themeRepo = userData.themes,
                        editor = editor,
                        onDone = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Ảnh").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Chọn ảnh nền").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ảnh động vượt quá giới hạn 4 MB").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Dùng nền động?").assertDoesNotExist()
    }

    @Test
    fun themeEditorLocksUnsupportedParametersPerKeyShape() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = null,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = {},
                )
            }
        }

        // Tab Nền -> Ảnh khi chưa chọn ảnh thì khoá Độ mờ ảnh nền và Độ phủ tối.
        compose.onNodeWithText("Ảnh").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(hasStateDescription("0")).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasStateDescription("25%")).performScrollTo().assertIsNotEnabled()

        compose.onNodeWithText("Phím").performClick()

        // Không khung (GHOST): khoá độ mờ, bo góc, bóng, viền, màu nền phím; ẩn màu/độ dày viền; giữ màu bấm & nhấn.
        compose.onNodeWithText("Không khung").performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasStateDescription("—")).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasStateDescription("Cố định")).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Bóng phím").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Viền phím").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Màu viền phím").assertDoesNotExist()
        compose.onNodeWithText("Độ dày viền").assertDoesNotExist()
        compose.onNodeWithText("Màu phím chữ").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Màu phím chức năng").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Màu khi bấm phím").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Màu nhấn (Shift / chọn)").performScrollTo().assertIsEnabled()

        // Viền nổi 3D (BEVEL_RIM): viền luôn bật (khoá công tắc) nhưng vẫn chỉnh được màu viền; khoá màu nền phím khói tối.
        compose.onNodeWithText("Viền nổi 3D").performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasStateDescription("30%")).performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Bóng phím").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Viền phím").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Màu viền phím").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Màu phím chữ").performScrollTo().assertIsNotEnabled()

        // Viền rỗng (OUTLINE): khoá độ mờ, bóng, công tắc viền, màu phím; vẫn chỉnh được bo góc & màu viền.
        compose.onNodeWithText("Viền rỗng").performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasStateDescription("—")).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasStateDescription("7 dp")).performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Bóng phím").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Viền phím").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Màu viền phím").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Màu phím chữ").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun themeEditorApplyAllColorUpdatesEntireColorGroup() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var done = false
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = null,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = { done = true },
                )
            }
        }

        // Áp dụng toàn bộ màu nền.
        compose.onNodeWithText("Màu nền").performScrollTo().performClick()
        compose.onNodeWithText("Màu mẫu").assertIsSelected()
        compose.onNodeWithContentDescription("Màu gợi ý #191C23").performClick()
        compose.onNodeWithText("Áp dụng toàn bộ màu nền").performScrollTo().performClick()
        compose.onNodeWithText("Áp dụng tất cả").performClick()

        // Áp dụng toàn bộ màu phím (mặc định Nền mờ hỗ trợ đủ 4 ô màu phím).
        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Màu phím chữ").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Màu gợi ý #E53935").performClick()
        compose.onNodeWithText("Áp dụng toàn bộ màu phím").performScrollTo().performClick()
        compose.onNodeWithText("Áp dụng tất cả").performClick()

        // Áp dụng toàn bộ màu chữ (5 ô chữ).
        compose.onNodeWithText("Chữ & Font").performClick()
        compose.onNodeWithText("Chữ phím chính").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Màu gợi ý #0F62FE").performClick()
        compose.onNodeWithText("Áp dụng toàn bộ màu chữ").performScrollTo().performClick()
        compose.onNodeWithText("Áp dụng tất cả").performClick()

        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            done && runBlocking { userData.themes.themes.first().isNotEmpty() }
        }
        val saved = runBlocking { userData.themes.themes.first().first() }
        val savedSpec = runBlocking { userData.themes.loadSpec(saved.id) }
        assertNotNull(savedSpec)
        assertTrue(savedSpec.isDark)
        assertEquals("#FF191C23", savedSpec.background.color)
        assertEquals("#FF191C23", savedSpec.background.gradientEnd)
        assertEquals("#FF191C23", savedSpec.colors.topBarBg)
        assertEquals("#FF191C23", savedSpec.colors.popupBg)
        assertEquals("#FFE53935", savedSpec.key.fillColor)
        assertEquals("#FFE53935", savedSpec.key.functionFillColor)
        assertEquals("#FFE53935", savedSpec.key.pressedColor)
        assertEquals("#FFE53935", savedSpec.key.accentColor)
        assertEquals("#FFE53935", savedSpec.colors.popupAccent)
        assertEquals("#FF0F62FE", savedSpec.colors.text)
        assertEquals("#FF0F62FE", savedSpec.colors.functionText)
        assertEquals("#FF0F62FE", savedSpec.colors.hint)
        assertEquals("#FF0F62FE", savedSpec.colors.topBarText)
        assertEquals("#FF0F62FE", savedSpec.colors.popupText)
    }

    @Test
    fun themeEditorKeySizingSlidersResetAndFontGridPersist() {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var done = false
        compose.setContent {
            MaterialTheme {
                val editor = rememberSettingsEditor(repository)
                ThemeEditorScreen(
                    editId = null,
                    fromId = null,
                    slot = null,
                    settings = KeyboardSettings(),
                    themeRepo = userData.themes,
                    editor = editor,
                    onDone = { done = true },
                )
            }
        }

        // Tab Phím -> Kích thước phím: chỉnh chiều cao & khe ngang, kiểm tra nút Mặc định xuất hiện rồi đặt lại.
        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Kích thước phím").performScrollTo().assertExists()
        compose.onNode(hasStateDescription("100% (mặc định)")).performScrollTo().performTouchInput {
            click(percentOffset(0.85f, 0.5f))
        }
        compose.onNodeWithText("Mặc định").performScrollTo().performClick()
        compose.onNode(hasStateDescription("100% (mặc định)")).performScrollTo().assertExists()

        // Chỉnh lại chiều cao phím > 100%, khe ngang & khe dọc để lưu vào theme.json.
        compose.onNode(hasStateDescription("100% (mặc định)")).performScrollTo().performTouchInput {
            click(percentOffset(0.78f, 0.5f))
        }
        compose.onAllNodes(hasStateDescription("Theo bố cục (3 dp)"))[0].performScrollTo().performTouchInput {
            click(percentOffset(0.25f, 0.5f))
        }
        compose.onNode(hasStateDescription("Theo bố cục (3 dp)")).performScrollTo().performTouchInput {
            click(percentOffset(0.65f, 0.5f))
        }

        // Tab Chữ & Font -> lưới font 3x3 kiểu Laban Key + cỡ chữ trên phím.
        compose.onNodeWithText("Chữ & Font").performClick()
        compose.onNodeWithContentDescription("Mặc định hệ thống").assertIsSelected()
        compose.onNodeWithContentDescription("Playfair Display").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Quicksand").assertExists()
        compose.onNodeWithContentDescription("Space Grotesk").assertExists()
        compose.onNodeWithContentDescription("Mali").assertExists()
        compose.onNode(hasStateDescription("100% (mặc định)")).performScrollTo().performTouchInput {
            click(percentOffset(0.70f, 0.5f))
        }

        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            done && runBlocking { userData.themes.themes.first().isNotEmpty() }
        }
        val saved = runBlocking { userData.themes.themes.first().first() }
        val savedSpec = runBlocking { userData.themes.loadSpec(saved.id) }
        assertNotNull(savedSpec)
        assertEquals("playfair", savedSpec.font)
        assertTrue(savedSpec.key.heightPercent > 100, "heightPercent phải > 100, nhận ${savedSpec.key.heightPercent}")
        assertTrue(savedSpec.key.textSizePercent > 100, "textSizePercent phải > 100, nhận ${savedSpec.key.textSizePercent}")
        assertNotNull(savedSpec.key.gapHorizontalDp)
        assertNotNull(savedSpec.key.gapVerticalDp)
    }

    private fun sampleTwoFrameGifBytes(): ByteArray =
        "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(
            0x02, 0x00, 0x02, 0x00, 0x80.toByte(), 0x00, 0x00,
            0xFF.toByte(), 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(),
            0x21, 0xFF.toByte(), 0x0B,
        ) + "NETSCAPE2.0".toByteArray(Charsets.US_ASCII) + byteArrayOf(
            0x03, 0x01, 0x00, 0x00, 0x00,
            0x21, 0xF9.toByte(), 0x04, 0x00, 0x05, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, 0x00,
            0x02, 0x02, 0x84.toByte(), 0x51, 0x00,
            0x21, 0xF9.toByte(), 0x04, 0x00, 0x05, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, 0x00,
            0x02, 0x02, 0x8C.toByte(), 0x53, 0x00,
            0x3B,
        )

    private fun sampleAnimatedWebpHeaderBytes(): ByteArray =
        "RIFF".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(32, 0, 0, 0) +
            "WEBPVP8X".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(10, 0, 0, 0, 0x02, 0, 0, 0, 9, 0, 0, 9, 0, 0, 0, 0, 0, 0)

    private fun pickerResultOwner(uri: Uri) = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, uri as O)
            }
        }
    }
}
