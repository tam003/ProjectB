package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.SettingsRepository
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
}
