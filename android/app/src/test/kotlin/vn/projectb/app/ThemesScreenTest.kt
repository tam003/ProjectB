package vn.projectb.app

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.KbThemeArchive
import vn.projectb.data.KbThemeReadResult
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.data.ThemeSpec
import vn.projectb.data.UserData
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    qualifiers = "w411dp-h914dp",
    instrumentedPackages = ["androidx.core.content"],
    shadows = [ThemesScreenTest.TestFileProviderShadow::class],
)
class ThemesScreenTest {
    // Đăng ký ComponentActivity thủ công để chạy Compose rule trên mọi biến thể build không gắn ui-test-manifest.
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

    // Đặt lại singleton và xoá cache chia sẻ trước mỗi test để không dính trạng thái DataStore/Room cũ.
    @Before
    fun resetSingletons() {
        for (type in listOf(SettingsRepository::class.java, UserData::class.java)) {
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
        File(context.cacheDir, "themes").deleteRecursively()
    }

    @Test
    fun tapThemeAppliesImmediatelyAndPairSwitchAssignsSlots() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var latestSettings = KeyboardSettings()
        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            latestSettings = settings
            val customs by userData.themes.themes.collectAsState(initial = emptyList())
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                ThemesScreen(
                    settings = settings,
                    customThemes = customs,
                    themeRepo = userData.themes,
                    editor = editor,
                    onOpenTry = {},
                    onOpenEditor = { _, _, _ -> },
                )
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Biển xanh"))
        compose.onNodeWithText("Biển xanh").performClick()
        // Quan sát qua flow đã collect thay vì gọi repo.settings.first() dồn dập khi DataStore đang ghi tệp trên Windows.
        compose.waitUntil(5_000) { latestSettings.themeId == BuiltInThemes.ID_OCEAN }
        assertEquals(BuiltInThemes.ID_OCEAN, runBlocking { repo.settings.first().themeId })

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ghép cặp Sáng / Tối riêng"))
        compose.onNodeWithText("Ghép cặp Sáng / Tối riêng").performClick()
        compose.waitUntil(5_000) { latestSettings.themePairEnabled }
        compose.onNodeWithText("Ban đêm").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Đen tuyền"))
        compose.onNodeWithText("Đen tuyền").performClick()
        compose.waitUntil(5_000) { latestSettings.darkThemeId == BuiltInThemes.ID_AMOLED }
        val updated = runBlocking { repo.settings.first() }
        assertEquals(true, updated.themePairEnabled)
        assertEquals(BuiltInThemes.ID_AMOLED, updated.darkThemeId)
        compose.onNodeWithText("Đêm").assertExists()
    }

    @Test
    fun showsSectionsAndInvokesCallbacksForTryFabAndBuiltInMenu() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        var tryOpened = false
        val editorCalls = mutableListOf<Triple<String?, String?, ThemeSlot?>>()
        var latestSettings = KeyboardSettings()
        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            latestSettings = settings
            val customs by userData.themes.themes.collectAsState(initial = emptyList())
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                ThemesScreen(
                    settings = settings,
                    customThemes = customs,
                    themeRepo = userData.themes,
                    editor = editor,
                    onOpenTry = { tryOpened = true },
                    onOpenEditor = { id, from, slot -> editorCalls += Triple(id, from, slot) },
                )
            }
        }

        compose.onNodeWithText("Của tôi").assertDoesNotExist()
        compose.onNodeWithText("Tự thích nghi").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Có sẵn"))
        compose.onNodeWithText("Có sẵn").assertExists()

        compose.onNodeWithContentDescription("Gõ thử").performClick()
        assertTrue(tryOpened)

        compose.onNodeWithContentDescription("Tạo chủ đề mới").performClick()
        assertEquals(Triple(null, null, null), editorCalls.last())

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Biển xanh"))
        compose.onNodeWithContentDescription("Tuỳ chọn cho Biển xanh").performClick()
        compose.onNodeWithText("Nhân bản để tuỳ biến").performClick()
        assertEquals(Triple(null, BuiltInThemes.ID_OCEAN, null), editorCalls.last())
    }

    @Test
    fun customThemeMenuActionsAndDeleteClearsSettings() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val custom = runBlocking {
            val entity = userData.themes.saveNew(BuiltInThemes.LIGHT_SPEC.copy(name = "Chủ đề riêng"))
            repo.update {
                it.copy(
                    themeId = entity.id,
                    themePairEnabled = true,
                    lightThemeId = entity.id,
                    darkThemeId = entity.id,
                )
            }
            entity
        }
        val editorCalls = mutableListOf<Triple<String?, String?, ThemeSlot?>>()
        var latestSettings = KeyboardSettings()
        compose.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings())
            latestSettings = settings
            val customs by userData.themes.themes.collectAsState(initial = emptyList())
            val editor = rememberSettingsEditor(repo)
            MaterialTheme {
                ThemesScreen(
                    settings = settings,
                    customThemes = customs,
                    themeRepo = userData.themes,
                    editor = editor,
                    onOpenTry = {},
                    onOpenEditor = { id, from, slot -> editorCalls += Triple(id, from, slot) },
                )
            }
        }

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Của tôi").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ngày/Đêm").assertExists()
        compose.onNodeWithContentDescription("Tuỳ chọn cho Chủ đề riêng").performClick()
        compose.onNodeWithText("Sửa").performClick()
        assertEquals(custom.id, editorCalls.last().first)
        assertEquals(null, editorCalls.last().second)
        assertNotNull(editorCalls.last().third)

        compose.onNodeWithContentDescription("Tuỳ chọn cho Chủ đề riêng").performClick()
        compose.onNodeWithText("Nhân bản").performClick()
        assertEquals(null, editorCalls.last().first)
        assertEquals(custom.id, editorCalls.last().second)
        assertNotNull(editorCalls.last().third)

        compose.onNodeWithContentDescription("Tuỳ chọn cho Chủ đề riêng").performClick()
        compose.onNodeWithText("Xoá").performClick()
        compose.onNodeWithText("Xoá chủ đề «Chủ đề riêng»?").assertExists()
        compose.onNodeWithText("Xoá").performClick()

        compose.waitUntil(5_000) {
            latestSettings.themeId == BuiltInThemes.ID_SYSTEM &&
                latestSettings.lightThemeId == BuiltInThemes.ID_LIGHT &&
                latestSettings.darkThemeId == BuiltInThemes.ID_DARK &&
                runBlocking { userData.themes.findById(custom.id) == null }
        }
        val cleared = runBlocking { repo.settings.first() }
        assertEquals(BuiltInThemes.ID_SYSTEM, cleared.themeId)
        assertEquals(BuiltInThemes.ID_LIGHT, cleared.lightThemeId)
        assertEquals(BuiltInThemes.ID_DARK, cleared.darkThemeId)
    }

    @Test
    fun safImportAndExportSaveToDeviceWorkOffMainThread() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        val testDir = File(context.cacheDir, "saf-test").apply { deleteRecursively(); mkdirs() }
        val validKbTheme = File(testDir, "valid.kbtheme").apply {
            outputStream().use { KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Gói nhập"), null, it) }
        }
        val invalidKbTheme = File(testDir, "broken.kbtheme").apply { writeText("không phải zip") }
        val savedKbTheme = File(testDir, "exported.kbtheme")

        val results = ArrayDeque<Uri?>(listOf(Uri.fromFile(validKbTheme), Uri.fromFile(invalidKbTheme), Uri.fromFile(savedKbTheme)))
        var lastMimeInput: Any? = null
        val registryOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    lastMimeInput = input
                    @Suppress("UNCHECKED_CAST")
                    dispatchResult(requestCode, results.removeFirstOrNull() as O)
                }
            }
        }

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                    val customs by userData.themes.themes.collectAsState(initial = emptyList())
                    val editor = rememberSettingsEditor(repo)
                    ThemesScreen(
                        settings = settings,
                        customThemes = customs,
                        themeRepo = userData.themes,
                        editor = editor,
                        onOpenTry = {},
                        onOpenEditor = { _, _, _ -> },
                    )
                }
            }
        }

        fun waitOnMain(condition: () -> Boolean) {
            compose.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeByFrame()
                if (condition()) {
                    true
                } else {
                    Thread.sleep(10)
                    false
                }
            }
        }

        compose.onNodeWithText("Nhập").performClick()
        assertEquals(listOf("*/*"), (lastMimeInput as? Array<*>)?.toList())
        waitOnMain { compose.onAllNodesWithText("Đã nhập chủ đề «Gói nhập»").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("Nhập").performClick()
        waitOnMain { compose.onAllNodesWithText("File không phải gói .kbtheme hợp lệ").fetchSemanticsNodes().isNotEmpty() }

        waitOnMain {
            compose.onAllNodesWithContentDescription("Tuỳ chọn cho Gói nhập").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Tuỳ chọn cho Gói nhập").performClick()
        compose.onNodeWithText("Xuất .kbtheme").performClick()
        compose.onNodeWithText("Lưu vào máy").performClick()
        assertEquals("goi-nhap.kbtheme", lastMimeInput)
        waitOnMain { compose.onAllNodesWithText("Đã lưu tệp .kbtheme").fetchSemanticsNodes().isNotEmpty() }

        val readBack = savedKbTheme.inputStream().use { KbThemeArchive.read(it) }
        assertIs<KbThemeReadResult.Success>(readBack)
        assertEquals("Gói nhập", readBack.spec.name)

        // Kiểm tra thêm luồng nhấn "Chia sẻ" trong hộp thoại xuất .kbtheme.
        waitOnMain {
            compose.onAllNodesWithContentDescription("Tuỳ chọn cho Gói nhập").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Tuỳ chọn cho Gói nhập").performClick()
        compose.onNodeWithText("Xuất .kbtheme").performClick()
        compose.onNodeWithText("Chia sẻ").performClick()
        waitOnMain { shadowOf(context as Application).peekNextStartedActivity() != null }
        val shareChooser = shadowOf(context as Application).nextStartedActivity
        assertNotNull(shareChooser)
        assertEquals(Intent.ACTION_CHOOSER, shareChooser.action)
    }

    @Test
    fun themeShareHelperNamingCleanupAndSharing() {
        runBlocking {
            assertEquals("bien-xanh.kbtheme", ThemeShareHelper.suggestedFileName("Biển xanh"))
            assertEquals("den-tuyen.kbtheme", ThemeShareHelper.suggestedFileName("Đen tuyền"))
            assertEquals("chu-de.kbtheme", ThemeShareHelper.suggestedFileName("!!!"))
            val truncated = ThemeShareHelper.suggestedFileName("Chủ đề bàn phím rất dài vượt quá ba mươi hai ký tự")
            assertTrue(truncated.endsWith(".kbtheme"))
            assertFalse(truncated.removeSuffix(".kbtheme").endsWith("-"))
            assertTrue(truncated.removeSuffix(".kbtheme").length <= 32)

            val cacheDir = File(context.cacheDir, "themes").apply { mkdirs() }
            val stale = File(cacheDir, "old.kbtheme").apply { writeText("old"); setLastModified(1_000L) }
            val fresh = File(cacheDir, "new.kbtheme").apply { writeText("new"); setLastModified(100_000_000L) }
            ThemeShareHelper.cleanShareCache(context, nowMs = 100_000_000L)
            assertFalse(stale.exists())
            assertTrue(fresh.exists())

            // Khi export thất bại phải trả false và xoá tệp tạm vừa tạo.
            val failShare = ThemeShareHelper.shareKbTheme(context, "Thất bại") { false }
            assertFalse(failShare)
            assertFalse(File(cacheDir, "that-bai.kbtheme").exists())

            var exportedOffMain = false
            val okShare = ThemeShareHelper.shareKbTheme(context, "Biển xanh") { out ->
                exportedOffMain = Looper.myLooper() != Looper.getMainLooper()
                KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Biển xanh"), null, out)
                true
            }
            assertTrue(okShare)
            assertTrue(exportedOffMain)
            assertTrue(File(cacheDir, "bien-xanh.kbtheme").isFile)

            val launched = shadowOf(context as Application).nextStartedActivity
            assertNotNull(launched)
            assertEquals(Intent.ACTION_CHOOSER, launched.action)
            @Suppress("DEPRECATION")
            val inner = launched.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            assertNotNull(inner)
            assertEquals(Intent.ACTION_SEND, inner.action)
            assertEquals("application/octet-stream", inner.type)
            assertEquals("Biển xanh", inner.getStringExtra(Intent.EXTRA_SUBJECT))
            @Suppress("DEPRECATION")
            val streamUri = inner.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            assertNotNull(streamUri)
            assertEquals("${context.packageName}.media", streamUri.authority)
            assertTrue((inner.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            assertNotNull(inner.clipData)
            assertFalse(TestFileProviderShadow.lastUriOnMainThread)

            // ContextWrapper bọc Activity phải nhận ra Activity gốc và không gắn FLAG_ACTIVITY_NEW_TASK.
            val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            val wrappedActivity = ContextWrapper(activity)
            assertTrue(
                ThemeShareHelper.shareKbTheme(wrappedActivity, "Gói bọc") { out ->
                    KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Gói bọc"), null, out)
                    true
                },
            )
            val fromActivity = shadowOf(context as Application).nextStartedActivity
            assertNotNull(fromActivity)
            assertEquals(0, fromActivity.flags and Intent.FLAG_ACTIVITY_NEW_TASK)

            // ContextWrapper bọc Application không phải Activity nên vẫn gắn FLAG_ACTIVITY_NEW_TASK.
            val wrappedApp = ContextWrapper(context)
            assertTrue(
                ThemeShareHelper.shareKbTheme(wrappedApp, "Gói app") { out ->
                    KbThemeArchive.write(BuiltInThemes.LIGHT_SPEC.copy(name = "Gói app"), null, out)
                    true
                },
            )
            val fromApp = shadowOf(context as Application).nextStartedActivity
            assertNotNull(fromApp)
            assertTrue((fromApp.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        }
    }

    @Test
    fun importAndSaveLaunchersHandleActivityNotFound() {
        val repo = SettingsRepository.get(context)
        val userData = UserData.get(context)
        runBlocking { userData.themes.saveNew(BuiltInThemes.LIGHT_SPEC.copy(name = "Chủ đề mẫu")) }

        val registryOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    throw ActivityNotFoundException("Không có trình chọn tệp")
                }
            }
        }

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                    val settings by repo.settings.collectAsState(initial = KeyboardSettings())
                    val customs by userData.themes.themes.collectAsState(initial = emptyList())
                    val editor = rememberSettingsEditor(repo)
                    ThemesScreen(
                        settings = settings,
                        customThemes = customs,
                        themeRepo = userData.themes,
                        editor = editor,
                        onOpenTry = {},
                        onOpenEditor = { _, _, _ -> },
                    )
                }
            }
        }

        compose.onNodeWithText("Nhập").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Thiết bị không có trình chọn tệp").fetchSemanticsNodes().isNotEmpty() }

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Của tôi").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Tuỳ chọn cho Chủ đề mẫu").performClick()
        compose.onNodeWithText("Xuất .kbtheme").performClick()
        compose.onNodeWithText("Lưu vào máy").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Thiết bị không có trình lưu tệp").fetchSemanticsNodes().isNotEmpty() }
    }

    // Shadow giống :keyboard để tránh lỗi belongsToRoot dấu '/' của FileProvider 1.15.0 khi chạy Robolectric trên Windows.
    @Implements(FileProvider::class)
    class TestFileProviderShadow {
        companion object {
            @Volatile
            var lastUriOnMainThread: Boolean = true

            @JvmStatic
            @Implementation
            fun getUriForFile(context: Context, authority: String, file: File): Uri {
                lastUriOnMainThread = Looper.myLooper() == Looper.getMainLooper()
                val info = context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)
                    ?: throw IllegalArgumentException("Couldn't find meta-data for provider with authority $authority")
                val parser = info.loadXmlMetaData(context.packageManager, "android.support.FILE_PROVIDER_PATHS")
                    ?: throw IllegalArgumentException("Missing android.support.FILE_PROVIDER_PATHS meta-data")

                val roots = mutableListOf<Pair<String, File>>()
                parser.use { xml ->
                    while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                        if (xml.eventType != XmlResourceParser.START_TAG) continue
                        val name = xml.getAttributeValue(null, "name") ?: continue
                        val path = xml.getAttributeValue(null, "path") ?: ""
                        val base = when (xml.name) {
                            "files-path" -> context.filesDir
                            "cache-path" -> context.cacheDir
                            else -> null
                        } ?: continue
                        roots += name to File(base, path).canonicalFile
                    }
                }

                val target = file.canonicalFile
                val targetPath = target.toPath()
                val match = roots
                    .filter { targetPath.startsWith(it.second.toPath()) }
                    .maxByOrNull { it.second.path.length }
                    ?: throw IllegalArgumentException("Failed to find configured root that contains $target")

                val relative = match.second.toPath().relativize(targetPath).toString().replace(File.separatorChar, '/')
                val encodedPath = "${Uri.encode(match.first)}/${Uri.encode(relative, "/")}"
                return Uri.Builder().scheme("content").authority(authority).encodedPath(encodedPath).build()
            }
        }
    }
}
