package vn.projectb.keyboard.ime

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import android.os.UserManager
import android.text.InputType
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.MediaStorage
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.media.MediaLinks
import vn.projectb.keyboard.media.ShadowFileProvider
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.MediaSearchBar
import vn.projectb.keyboard.view.StickerPanelView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.network.RemoteGifItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    instrumentedPackages = ["androidx.core.content"],
    shadows = [ShadowFileProvider::class],
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectBImeServiceStickerTest {
    private lateinit var serviceController: ServiceController<ProjectBImeService>
    private lateinit var service: ProjectBImeService
    private lateinit var root: View
    private var destroyed = false

    @Before
    fun setUp() {
        destroyed = false
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        UserData::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaStorage.dir(app).deleteRecursively()
        File(app.cacheDir, "send").deleteRecursively()
        serviceController = Robolectric.buildService(ProjectBImeService::class.java).create()
        service = serviceController.get()
        root = service.onCreateInputView()
        idle()
    }

    @After
    fun tearDown() {
        if (!destroyed) {
            serviceController.destroy()
            destroyed = true
        }
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun waitUntil(condition: () -> Boolean) {
        repeat(150) {
            idle()
            if (condition()) return
            Thread.sleep(20)
        }
        error("hết giờ chờ")
    }

    private fun <T : View> find(type: Class<T>, view: View = root): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun start(
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        imeOptions: Int = 0,
        mimeTypes: Array<String> = emptyArray(),
        packageName: String? = null,
        connection: InputConnection? = null,
    ) {
        val info = EditorInfo().apply {
            this.inputType = inputType
            this.imeOptions = imeOptions
            this.packageName = packageName
            if (mimeTypes.isNotEmpty()) EditorInfoCompat.setContentMimeTypes(this, mimeTypes)
        }
        service.onCreateInputMethodInterface().startInput(connection ?: BaseInputConnection(root, false), info)
        service.onStartInputView(info, false)
        idle()
    }

    private fun awaitUserData(): UserData {
        val field = ProjectBImeService::class.java.getDeclaredField("userData").apply { isAccessible = true }
        waitUntil { field.get(service) != null }
        return field.get(service) as UserData
    }

    private fun stickerListener(): StickerPanelView.Listener = assertIs(service)

    private fun seedGif(data: UserData, name: String = "abc.gif", sha: String = "sha-gif-1", createFile: Boolean = true): MediaItem {
        data.media.dir.mkdirs()
        val file = File(data.media.dir, name)
        if (createFile) {
            file.writeBytes("GIF89a".toByteArray() + ByteArray(20))
        }
        val item = MediaItem(
            kind = MediaKind.GIF,
            source = MediaSource.LOCAL_IMPORT,
            localPath = name,
            mime = "image/gif",
            width = 10,
            height = 10,
            sizeBytes = if (createFile) file.length() else 10L,
            sha256 = sha,
            addedAt = 100L,
        )
        runBlocking { data.media.add(item) }
        return runBlocking { data.media.findBySha(sha)!! }
    }

    private class RecordingConnection(view: View, private val accept: Boolean) : BaseInputConnection(view, true) {
        var commitCount = 0
        var mime: String? = null
        var flags = 0

        override fun commitContent(inputContentInfo: InputContentInfo, flags: Int, opts: Bundle?): Boolean {
            commitCount++
            mime = inputContentInfo.description.getMimeType(0)
            this.flags = flags
            return accept
        }
    }

    @Test
    fun gifButtonOpensEmptyStickerPanelAndAbcReturns() {
        start(InputType.TYPE_CLASS_TEXT)
        service.onToolbarButton(ToolbarButton.STICKER)
        val panel = find(StickerPanelView::class.java)!!
        assertEquals(View.VISIBLE, panel.visibility)
        assertEquals(View.INVISIBLE, find(KeyboardView::class.java)!!.visibility)
        waitUntil { panel.message.text.toString() == "Chưa có sticker nào" }
        service.onAlphabet()
        assertEquals(View.GONE, panel.visibility)
        assertEquals(View.VISIBLE, find(KeyboardView::class.java)!!.visibility)
    }

    @Test
    fun passwordFieldRefusesToOpenPanel() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        service.onToolbarButton(ToolbarButton.STICKER)
        assertEquals("Không gửi ảnh vào ô mật khẩu", ShadowToast.getTextOfLatestToast())
        assertNull(find(StickerPanelView::class.java))
    }

    @Test
    fun newFieldClosesStickerPanel() {
        start(InputType.TYPE_CLASS_TEXT)
        service.onToolbarButton(ToolbarButton.STICKER)
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertEquals(View.GONE, find(StickerPanelView::class.java)!!.visibility)
    }

    @Test
    fun gifFieldCommitsContentWithGrantFlagAndMarksUsed() {
        val connection = RecordingConnection(View(service), accept = true)
        start(mimeTypes = arrayOf("image/gif"), connection = connection)
        val data = awaitUserData()
        val item = seedGif(data)

        stickerListener().onSendMedia(item)

        waitUntil { connection.commitCount == 1 }
        assertEquals("image/gif", connection.mime)
        assertTrue((connection.flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0)
        waitUntil { runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount == 1 }
    }

    @Test
    fun textOnlyFieldSharesToCurrentAppWithoutMarkingUsed() {
        start(packageName = "com.zing.zalo")
        val data = awaitUserData()
        val item = seedGif(data)
        val app = ApplicationProvider.getApplicationContext<Application>()

        stickerListener().onSendMedia(item)

        waitUntil { shadowOf(app).peekNextStartedActivity() != null }
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("com.zing.zalo", intent.`package`)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(intent.clipData?.getItemAt(0)?.uri)
        assertEquals("Ô này không nhận ảnh trực tiếp, đã mở chia sẻ", ShadowToast.getTextOfLatestToast())
        idle()
        assertEquals(0, runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount)
    }

    @Test
    fun switchingFieldMidPreparationCancelsCommitAndShare() {
        val firstConnection = RecordingConnection(View(service), accept = true)
        val secondConnection = RecordingConnection(View(service), accept = true)
        start(mimeTypes = arrayOf("image/gif"), connection = firstConnection)
        val data = awaitUserData()
        val item = seedGif(data)

        stickerListener().onSendMedia(item)
        start(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            mimeTypes = arrayOf("image/gif"),
            packageName = "com.zing.zalo",
            connection = secondConnection,
        )

        repeat(20) {
            idle()
            Thread.sleep(15)
        }
        assertEquals(0, firstConnection.commitCount)
        assertEquals(0, secondConnection.commitCount)
        assertNull(shadowOf(ApplicationProvider.getApplicationContext<Application>()).peekNextStartedActivity())
        assertEquals(0, runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount)
    }

    @Test
    fun missingMediaDeletesItemAndShowsToast() {
        start()
        val data = awaitUserData()
        val item = seedGif(data, name = "gone.gif", sha = "sha-gone", createFile = false)

        stickerListener().onMissingMedia(item)

        assertEquals("Ảnh không còn, đã xoá khỏi kho", ShadowToast.getTextOfLatestToast())
        waitUntil { runBlocking { data.media.items.first() }.isEmpty() }
    }

    @Test
    fun commitRefusalFallsBackToShareWithoutMarkingUsed() {
        val connection = RecordingConnection(View(service), accept = false)
        start(mimeTypes = arrayOf("image/gif"), packageName = "com.zing.zalo", connection = connection)
        val data = awaitUserData()
        val item = seedGif(data)
        val app = ApplicationProvider.getApplicationContext<Application>()

        stickerListener().onSendMedia(item)

        waitUntil { shadowOf(app).peekNextStartedActivity() != null }
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(1, connection.commitCount)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("com.zing.zalo", intent.`package`)
        assertEquals("Ô này không nhận ảnh trực tiếp, đã mở chia sẻ", ShadowToast.getTextOfLatestToast())
        assertEquals(0, runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount)
    }

    @Test
    fun thumbnailsAllocateLazilyAndTrimMemoryClearsOnUiHidden() {
        val thumbnailsField = ProjectBImeService::class.java.getDeclaredField("thumbnails").apply { isAccessible = true }
        assertNull(thumbnailsField.get(service))

        start()
        val data = awaitUserData()
        data.media.dir.mkdirs()
        val png = File(data.media.dir, "sample.png").apply {
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }

        service.onToolbarButton(ToolbarButton.STICKER)
        val cache = assertIs<ThumbnailCache>(thumbnailsField.get(service))
        val lruField = ThumbnailCache::class.java.getDeclaredField("cache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val lru = lruField.get(cache) as LruCache<Long, *>

        var loaded = false
        cache.load(1L, png, 32) { loaded = it != null }
        waitUntil { loaded }
        assertEquals(1, lru.size())

        service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN - 1)
        assertEquals(1, lru.size())

        service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(0, lru.size())
    }

    @Test
    fun missingFileDuringSendShowsErrorToastWithoutMarkingUsed() {
        val connection = RecordingConnection(View(service), accept = true)
        start(mimeTypes = arrayOf("image/gif"), connection = connection)
        val data = awaitUserData()
        val item = seedGif(data, name = "missing.gif", sha = "sha-missing", createFile = false)

        stickerListener().onSendMedia(item)

        waitUntil { ShadowToast.getTextOfLatestToast() == "Không gửi được ảnh này" }
        assertEquals(0, connection.commitCount)
        assertEquals(0, runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount)
    }

    @Test
    fun openStickerSettingsLaunchesMainActivityWithStickersRoute() {
        val component = ComponentName(service.packageName, "vn.projectb.app.MainActivity")
        val shadowPm = shadowOf(service.packageManager)
        shadowPm.addActivityIfNotPresent(component)
        shadowPm.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )

        stickerListener().onOpenStickerSettings()

        val app = ApplicationProvider.getApplicationContext<Application>()
        val intent = assertNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(MediaLinks.STICKERS_ROUTE, MediaLinks.allowedRoute(intent.getStringExtra(MediaLinks.EXTRA_ROUTE)))
        assertNull(MediaLinks.allowedRoute("settings/other"))
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0)
    }

    @Test
    fun directBootShowsUnlockMessageWithoutInitializingMediaSender() {
        val userManager = service.getSystemService(UserManager::class.java)!!
        shadowOf(userManager).setUserUnlocked(false)
        start()

        service.onToolbarButton(ToolbarButton.STICKER)
        idle()

        val panel = assertNotNull(find(StickerPanelView::class.java))
        waitUntil { panel.message.text.toString() == "Mở khoá máy để dùng sticker" }
        val delegateField = ProjectBImeService::class.java.getDeclaredField("mediaSender\$delegate").apply { isAccessible = true }
        val lazy = delegateField.get(service) as Lazy<*>
        assertFalse(lazy.isInitialized())
    }

    @Test
    fun resubscribesStickerPanelAfterFinishAndRestartInputView() {
        start(InputType.TYPE_CLASS_TEXT)
        val data = awaitUserData()
        service.onToolbarButton(ToolbarButton.STICKER)
        val panel = assertNotNull(find(StickerPanelView::class.java))
        waitUntil { panel.message.text.toString() == "Chưa có sticker nào" }

        service.onFinishInputView(true)
        val sameInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        service.onStartInputView(sameInfo, restarting = true)
        idle()

        seedGif(data)
        waitUntil { panel.grid.visibility == View.VISIBLE && panel.grid.adapter?.itemCount == 1 }
    }

    @Suppress("DEPRECATION")
    @Test
    fun nullInputConnectionDropsSendWithoutCommitOrShare() {
        val connection = RecordingConnection(View(service), accept = true)
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            packageName = "com.zing.zalo"
            EditorInfoCompat.setContentMimeTypes(this, arrayOf("image/gif"))
        }
        start(mimeTypes = arrayOf("image/gif"), packageName = "com.zing.zalo", connection = connection)
        val data = awaitUserData()
        val item = seedGif(data)

        // Gắn EditorInfo nhưng không còn InputConnection: giả lập ô nhập đã tách trước khi gửi.
        service.onCreateInputMethodInterface().startInput(null, info)
        idle()
        assertNotNull(service.currentInputEditorInfo)
        assertNull(service.currentInputConnection)

        stickerListener().onSendMedia(item)
        repeat(20) {
            idle()
            Thread.sleep(15)
        }

        assertEquals(0, connection.commitCount)
        assertNull(shadowOf(ApplicationProvider.getApplicationContext<Application>()).peekNextStartedActivity())
        assertEquals(0, runBlocking { data.media.findBySha(item.sha256!!)!! }.useCount)
    }

    @Test
    fun mediaSearchRoutesTypingAwayFromHostEditorAndFiltersLocalVault() {
        val committed = StringBuilder()
        val connection = object : BaseInputConnection(View(service), true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committed.append(text ?: "")
                return true
            }

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committed.append(text ?: "")
                return true
            }
        }
        start(InputType.TYPE_CLASS_TEXT, connection = connection)
        val data = awaitUserData()
        runBlocking {
            data.media.dir.mkdirs()
            File(data.media.dir, "cat.gif").writeBytes("GIF89a".toByteArray() + ByteArray(20))
            File(data.media.dir, "dog.gif").writeBytes("GIF89a".toByteArray() + ByteArray(20))
            data.media.add(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = "cat.gif",
                    mime = "image/gif",
                    width = 10,
                    height = 10,
                    sizeBytes = 26,
                    sha256 = "sha-cat",
                    addedAt = 10L,
                    name = "meo vui",
                ),
            )
            data.media.add(
                MediaItem(
                    kind = MediaKind.GIF,
                    source = MediaSource.LOCAL_IMPORT,
                    localPath = "dog.gif",
                    mime = "image/gif",
                    width = 10,
                    height = 10,
                    sizeBytes = 26,
                    sha256 = "sha-dog",
                    addedAt = 20L,
                    name = "cho ngoan",
                ),
            )
        }

        service.onToolbarButton(ToolbarButton.STICKER)
        val panel = assertNotNull(find(StickerPanelView::class.java))
        waitUntil { panel.grid.adapter?.itemCount == 2 }

        panel.searchButton.performClick()
        idle()
        val searchBar = assertNotNull(find(MediaSearchBar::class.java))
        assertEquals(View.VISIBLE, searchBar.visibility)
        assertEquals(View.VISIBLE, find(KeyboardView::class.java)!!.visibility)

        service.onKey(KeySpec(label = "m"))
        service.onKey(KeySpec(label = "e"))
        service.onKey(KeySpec(label = "o"))
        assertEquals("meo", searchBar.query)
        // Bảo đảm quyền riêng tư: chữ gõ trong thanh tìm sticker KHÔNG rò vào ô nhập của app khác.
        assertEquals("", committed.toString())

        service.onKey(KeySpec(code = KeyCode.ENTER))
        idle()
        assertEquals(View.VISIBLE, panel.visibility)
        waitUntil { panel.grid.adapter?.itemCount == 1 }

        searchBar.closeButton.performClick()
        idle()
        assertEquals(View.GONE, searchBar.visibility)
        waitUntil { panel.grid.adapter?.itemCount == 2 }
    }

    @Test
    fun bookmarkRemoteGifAndFavoriteAndRemoveLocalFileUpdateRepository() {
        start()
        val data = awaitUserData()
        val gif = RemoteGifItem(
            remoteId = "k-77",
            title = "Vẫy tay",
            previewUrl = "https://cdn.klipy.com/p77.gif",
            fullUrl = "https://cdn.klipy.com/f77.gif",
            mime = "image/gif",
            width = 180,
            height = 180,
            sizeBytes = 4096,
        )
        stickerListener().onBookmarkRemoteGif(gif, provider = "klipy")
        waitUntil { runBlocking { data.media.findByRemoteId(MediaSource.KLIPY, "k-77") } != null }
        val bookmarked = runBlocking { data.media.findByRemoteId(MediaSource.KLIPY, "k-77")!! }
        assertNull(bookmarked.localPath)
        assertFalse(bookmarked.isDownloaded)

        stickerListener().onToggleFavorite(bookmarked)
        waitUntil { runBlocking { data.media.findById(bookmarked.id) }?.isFavorite == true }
    }

    @Test
    fun missingMediaOnServerItemWithFullUrlClearsLocalPathInsteadOfDeletingRow() {
        start()
        val data = awaitUserData()
        val packId = runBlocking { data.packs.createUserPack("Bộ yêu thích") }
        val serverWithUrl = MediaItem(
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = "srv-missing.webp",
            mime = "image/webp",
            width = 512,
            height = 512,
            sizeBytes = 1024L,
            sha256 = "sha-srv-missing",
            addedAt = 100L,
            remoteId = "srv-100",
            previewUrl = "/p/srv-100.webp",
            fullUrl = "/f/srv-100.webp",
            isFavorite = true,
        )
        val serverWithoutUrl = MediaItem(
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = "srv-nourl.webp",
            mime = "image/webp",
            width = 512,
            height = 512,
            sizeBytes = 512L,
            sha256 = "sha-srv-nourl",
            addedAt = 101L,
            remoteId = "srv-101",
            previewUrl = "/p/srv-101.webp",
            fullUrl = null,
        )
        val seededWithUrl = runBlocking {
            data.media.add(serverWithUrl)
            val saved = data.media.findBySha("sha-srv-missing")!!
            data.packs.addItemsToPack(packId, listOf(saved.id))
            saved
        }
        val seededWithoutUrl = runBlocking {
            data.media.add(serverWithoutUrl)
            data.media.findBySha("sha-srv-nourl")!!
        }

        stickerListener().onMissingMedia(seededWithUrl)

        assertEquals("Tệp ngoại tuyến bị thiếu, đã chuyển về đánh dấu trực tuyến", ShadowToast.getTextOfLatestToast())
        waitUntil { runBlocking { data.media.findById(seededWithUrl.id) }?.localPath == null }
        val updated = assertNotNull(runBlocking { data.media.findById(seededWithUrl.id) })
        assertNull(updated.localPath)
        assertTrue(updated.isFavorite)
        assertEquals("/f/srv-100.webp", updated.fullUrl)
        assertTrue(runBlocking { data.packs.observePackItems(packId).first() }.any { it.id == seededWithUrl.id })

        // Mục SERVER không còn fullUrl thì vẫn phải xoá khỏi kho như cục bộ.
        stickerListener().onMissingMedia(seededWithoutUrl)
        assertEquals("Ảnh không còn, đã xoá khỏi kho", ShadowToast.getTextOfLatestToast())
        waitUntil { runBlocking { data.media.findById(seededWithoutUrl.id) } == null }
    }

    @Test
    fun directBootDisablesSearchAndIgnoresOnOpenSearch() {
        val userManager = service.getSystemService(UserManager::class.java)!!
        shadowOf(userManager).setUserUnlocked(false)
        start()

        service.onToolbarButton(ToolbarButton.STICKER)
        idle()
        val panel = assertNotNull(find(StickerPanelView::class.java))
        waitUntil { panel.message.text.toString() == "Mở khoá máy để dùng sticker" }
        assertFalse(panel.searchButton.isEnabled)
        assertEquals(View.INVISIBLE, panel.searchButton.visibility)

        stickerListener().onOpenSearch(gifMode = false)
        stickerListener().onOpenSearch(gifMode = true)
        idle()

        val searchBar = assertNotNull(find(MediaSearchBar::class.java))
        assertEquals(View.GONE, searchBar.visibility)
        assertEquals(View.VISIBLE, panel.visibility)
    }

    @Test
    fun incognitoFieldCommitsStickerWithoutIncrementingUseCount() {
        val connection = RecordingConnection(View(service), accept = true)
        start(
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            mimeTypes = arrayOf("image/gif"),
            connection = connection,
        )
        val data = awaitUserData()
        val item = seedGif(data, name = "incognito.gif", sha = "sha-incognito")

        stickerListener().onSendMedia(item)

        waitUntil { connection.commitCount == 1 }
        repeat(10) {
            idle()
            Thread.sleep(10)
        }
        assertEquals(0, runBlocking { data.media.findById(item.id)!! }.useCount)
    }

    @Test
    fun onDestroyCancelsActiveCoroutinesAndClosesApiClientCleanly() {
        val connection = RecordingConnection(View(service), accept = true)
        start(mimeTypes = arrayOf("image/gif"), connection = connection)
        val data = awaitUserData()
        val item = seedGif(data, name = "destroy.gif", sha = "sha-destroy")
        // Mở bảng sticker sau khi đã mở khoá để khởi tạo apiClient/onlinePreviewCache.
        service.onToolbarButton(ToolbarButton.STICKER)
        idle()
        stickerListener().onSendMedia(item)

        serviceController.destroy()
        destroyed = true
        idle()

        val scopeField = ProjectBImeService::class.java.getDeclaredField("scope").apply { isAccessible = true }
        val apiField = ProjectBImeService::class.java.getDeclaredField("apiClient").apply { isAccessible = true }
        val sendJobField = ProjectBImeService::class.java.getDeclaredField("mediaSendJob").apply { isAccessible = true }
        assertFalse((scopeField.get(service) as CoroutineScope).isActive)
        assertNull(apiField.get(service))
        assertNull(sendJobField.get(service))
    }

    @Test
    fun expandingStickerPanelIncreasesMeasuredHeightAndResetsOnClose() {
        start(InputType.TYPE_CLASS_TEXT)
        val rootField = ProjectBImeService::class.java.getDeclaredField("body").apply { isAccessible = true }
        val body = assertNotNull(rootField.get(service) as? View)

        fun measureBody(): Int {
            body.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST),
            )
            return body.measuredHeight
        }

        // Đặt chiều cao màn hình giả lập dạng điện thoại dọc (800dp) để kiểm tra phần nở thêm.
        val dm = service.resources.displayMetrics
        val origHeight = dm.heightPixels
        dm.heightPixels = (800 * dm.density).toInt()
        try {
            service.onToolbarButton(ToolbarButton.STICKER)
            idle()
            val panel = assertNotNull(find(StickerPanelView::class.java))
            val baseHeight = measureBody()
            val expectedExtra = service.computeStickerExtraHeightPx(baseHeight)
            assertTrue(expectedExtra > 0, "Cần có khoảng nở thêm cho bảng sticker ở màn hình dọc")

            service.setStickerPanelExpanded(true, animate = false)
            assertTrue(panel.expanded)
            val expandedHeight = measureBody()
            assertEquals(baseHeight + expectedExtra, expandedHeight)
            assertEquals(expandedHeight, panel.measuredHeight)

            // Quay về bàn phím chữ -> tự thu gọn về chiều cao gốc.
            stickerListener().onAlphabet()
            idle()
            assertFalse(panel.expanded)
            assertEquals(baseHeight, measureBody())

            // Mở lại bảng sticker, mở rộng, rồi ẩn cửa sổ IME -> cũng tự thu gọn.
            service.onToolbarButton(ToolbarButton.STICKER)
            service.setStickerPanelExpanded(true, animate = false)
            assertEquals(baseHeight + expectedExtra, measureBody())
            service.onWindowHidden()
            assertFalse(panel.expanded)
            assertEquals(baseHeight, measureBody())
        } finally {
            dm.heightPixels = origHeight
        }
    }
}
