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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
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
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaDao
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaRepository
import vn.projectb.data.MediaSource
import vn.projectb.data.SettingsRepository
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeSlot
import vn.projectb.data.UserData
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

    // Singleton của cả tiến trình: tạo lại để không dùng DataStore/CSDL của test trước.
    @Before
    fun resetSingletons() {
        for (type in listOf(SettingsRepository::class.java, UserData::class.java)) {
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }

    private fun show(step: SetupStep = SetupStep.DONE, startRoute: String? = null) {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        compose.setContent {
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
        compose.waitUntil(5_000) { compose.onAllNodesWithText("⚠").fetchSemanticsNodes().isNotEmpty() }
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
            override fun observeCount() = flowOf(0)
            override suspend fun findBySha(sha256: String): MediaItem? = throw CancellationException("huỷ thử")
            override suspend fun insert(item: MediaItem) = -1L
            override suspend fun markUsed(id: Long, now: Long) = Unit
            override suspend fun delete(id: Long) = Unit
        }
        val media = MediaRepository(cancellingDao, dir)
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
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    StickerScreen(media, importer, onBack = {})
                }
            }
        }
        compose.onNodeWithText("Nhập từ máy").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Nhập từ máy").assertIsEnabled()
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

        // Kiểm tra chuyển đổi các chế độ xem trước và 4 tab chỉnh sửa.
        compose.onNodeWithText("Ký hiệu").performClick()
        compose.onNodeWithText("Popup").performClick()
        compose.onNodeWithText("Chữ").performClick()
        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Độ mờ đục phím").assertExists()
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
                    saved != null && repository.settings.first().themeId == saved.id
                }
        }
        val savedList = runBlocking { userData.themes.themes.first() }
        assertTrue(savedList.any { it.name == "Xanh ngọc" })
        val activeId = runBlocking { repository.settings.first().themeId }
        assertEquals(savedList.first { it.name == "Xanh ngọc" }.id, activeId)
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
    fun themeEditorPreservesNameTabAndPreviewModeAcrossStateRestoration() {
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

        compose.onNodeWithText("Ký hiệu").performClick()
        compose.onNodeWithText("Chung").performClick()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Chủ đề đã xoay")

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithText("Ký hiệu").assertIsSelected()
        compose.onNodeWithText("Chủ đề đã xoay").assertExists()
        compose.onNodeWithContentDescription("Đóng").performClick()
        compose.onNodeWithText("Bỏ thay đổi?").assertExists()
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
}
