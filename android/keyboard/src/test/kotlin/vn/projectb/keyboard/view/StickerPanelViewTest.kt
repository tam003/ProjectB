package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.PackEntity
import vn.projectb.data.PackSource
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.network.RemoteGifItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StickerPanelViewTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var dir: File
    private lateinit var panel: StickerPanelView
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "sticker-panel-test").apply { deleteRecursively(); mkdirs() }
        panel = StickerPanelView(context, ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)) {
            it.localPath?.let { path -> File(dir, path) }
        }
        panel.listener = object : StickerPanelView.Listener {
            override fun onSendMedia(item: MediaItem) { events += "send ${item.id}" }
            override fun onMissingMedia(item: MediaItem) { events += "missing ${item.id}" }
            override fun onOpenStickerSettings() { events += "open" }
            override fun onAlphabet() { events += "abc" }
            override fun onBackspace() { events += "del" }
            override fun onSelectTab(tab: StickerTab) { events += "tab $tab" }
            override fun onOpenSearch(gifMode: Boolean) { events += "search $gifMode" }
            override fun onToggleFavorite(item: MediaItem) { events += "fav ${item.id}" }
            override fun onDownloadMedia(item: MediaItem) { events += "download ${item.id}" }
            override fun onRemoveLocalFile(item: MediaItem) { events += "removeFile ${item.id}" }
            override fun onDeleteMedia(item: MediaItem) { events += "delete ${item.id}" }
            override fun onAddItemToPack(item: MediaItem, packId: Long) { events += "addPack ${item.id}:$packId" }
            override fun onEditTagsInApp(item: MediaItem) { events += "tags ${item.id}" }
            override fun onSendRemoteGif(gif: RemoteGifItem) { events += "sendGif ${gif.remoteId}" }
            override fun onBookmarkRemoteGif(gif: RemoteGifItem, provider: String) { events += "bookmarkGif $provider:${gif.remoteId}" }
            override fun onExpandedChanged(expanded: Boolean) { events += "expanded $expanded" }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun layout(widthPx: Int = 400, heightPx: Int = 300) {
        panel.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, widthPx, heightPx)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun item(
        id: Long,
        localPath: String = "none-$id.gif",
        kind: MediaKind = MediaKind.GIF,
        mime: String = "image/gif",
        useCount: Int = 0,
        lastUsedAt: Long? = null,
    ) = MediaItem(
        id = id, kind = kind, source = MediaSource.LOCAL_IMPORT, localPath = localPath, mime = mime,
        width = 10, height = 10, sizeBytes = 10, sha256 = "s$id", useCount = useCount, lastUsedAt = lastUsedAt, addedAt = id,
    )

    private fun png(name: String, width: Int = 24, height: Int = 24): File = File(dir, name).apply {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test
    fun emptyStoreOffersToOpenTheApp() {
        panel.showItems(emptyList())
        layout()
        assertEquals(View.VISIBLE, panel.message.visibility)
        assertEquals("Chưa có sticker nào", panel.message.text.toString())
        assertEquals(View.VISIBLE, panel.openAppButton.visibility)
        assertEquals(View.GONE, panel.grid.visibility)
        panel.openAppButton.performClick()
        assertEquals(listOf("open"), events)
    }

    @Test
    fun itemsFillTheGridAndMissingFileIsReportedOnTap() {
        panel.showItems(listOf(item(1), item(2), item(3)))
        layout()
        assertEquals(View.VISIBLE, panel.grid.visibility)
        assertEquals(3, panel.grid.childCount)
        val firstCell = panel.grid.getChildAt(0) as ViewGroup
        val errorView = firstCell.getChildAt(1) as ImageView
        assertEquals(View.VISIBLE, errorView.visibility)
        assertNotNull(errorView.drawable)
        assertEquals("Không tải được ảnh", errorView.contentDescription)
        // File không có: ô hiện dấu lỗi, chạm vào báo để xoá khỏi kho chứ không gửi.
        firstCell.performClick()
        assertEquals(listOf("missing 1"), events)
    }

    @Test
    fun existingImageDecodesAndSendsOnTap() {
        png("ok-1.png")
        panel.showItems(listOf(item(1, localPath = "ok-1.png", kind = MediaKind.STICKER, mime = "image/png")))
        layout()
        assertEquals(View.VISIBLE, panel.grid.visibility)
        assertEquals(1, panel.grid.childCount)
        val cell = panel.grid.getChildAt(0) as ViewGroup
        val image = cell.getChildAt(0) as ImageView
        assertNotNull(image.drawable)
        cell.performClick()
        assertEquals(listOf("send 1"), events)
    }

    @Test
    fun reorderingItemsUpdatesGridCleanly() {
        png("a.png")
        png("b.png")
        val first = item(1, localPath = "a.png", kind = MediaKind.STICKER, mime = "image/png")
        val second = item(2, localPath = "b.png", kind = MediaKind.STICKER, mime = "image/png")
        panel.showItems(listOf(first, second))
        layout()

        val secondDrawable = ((panel.grid.findViewHolderForAdapterPosition(1)!!.itemView as ViewGroup).getChildAt(0) as ImageView).drawable
        assertNotNull(secondDrawable)

        // Chạm mục 2 làm tăng useCount/lastUsedAt và đưa lên đầu: DiffUtil chỉ di chuyển vị trí, giữ nguyên drawable.
        panel.showItems(listOf(second.copy(useCount = 1, lastUsedAt = 100L), first))
        layout()

        val movedCell = panel.grid.findViewHolderForAdapterPosition(0)!!.itemView as ViewGroup
        val movedDrawable = (movedCell.getChildAt(0) as ImageView).drawable
        assertSame(secondDrawable, movedDrawable)

        panel.grid.findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        panel.grid.findViewHolderForAdapterPosition(1)!!.itemView.performClick()
        assertEquals(listOf("send 2", "send 1"), events)
    }

    @Test
    fun messageHidesGridAndButton() {
        panel.showMessage("Mở khoá máy để dùng sticker")
        layout()
        assertEquals("Mở khoá máy để dùng sticker", panel.message.text.toString())
        assertEquals(View.GONE, panel.openAppButton.visibility)
        assertEquals(View.GONE, panel.grid.visibility)
    }

    @Test
    fun bottomBarButtons() {
        panel.alphabetButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("abc", "del"), events)
    }

    @Test
    fun columnsGrowWithWidth() {
        assertEquals(4, StickerPanelView.columnsFor(widthPx = 411f, density = 1f))
        assertEquals(9, StickerPanelView.columnsFor(widthPx = 891f, density = 1f))
        assertEquals(4, StickerPanelView.columnsFor(widthPx = 300f, density = 1f))
    }

    @Test
    fun setThemeWithIdenticalThemeDoesNotNotifyAdapterOrRebindImages() {
        png("ok-1.png")
        panel.showItems(listOf(item(1, localPath = "ok-1.png", kind = MediaKind.STICKER, mime = "image/png")))
        layout()
        val cell = panel.grid.findViewHolderForAdapterPosition(0)!!.itemView as ViewGroup
        val initialDrawable = (cell.getChildAt(0) as ImageView).drawable
        assertNotNull(initialDrawable)

        var changedCount = 0
        panel.grid.adapter!!.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() {
                changedCount++
            }
        })

        panel.setTheme(ResolvedKeyboardTheme.default(context))
        layout()
        assertEquals(0, changedCount)
        assertSame(initialDrawable, (cell.getChildAt(0) as ImageView).drawable)

        val darkTheme = ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_DARK, BuiltInThemes.DARK_SPEC)
        panel.setTheme(darkTheme)
        assertEquals(1, changedCount)
    }

    private fun tabViews(): List<TextView> =
        (0 until panel.tabStrip.childCount).map { panel.tabStrip.getChildAt(it) as TextView }

    private fun menuLabels(): List<String> =
        (0 until panel.contextMenuList.childCount).map { (panel.contextMenuList.getChildAt(it) as TextView).text.toString() }

    private fun clickMenuRow(label: String) {
        val row = (0 until panel.contextMenuList.childCount)
            .map { panel.contextMenuList.getChildAt(it) as TextView }
            .first { it.text.toString() == label }
        row.performClick()
    }

    @Test
    fun tabsIncludeRecentFavoritesPacksAndSearchGifAndFireCallbacks() {
        val pack = PackEntity(id = 7L, name = "Mèo cute", source = PackSource.USER, sortOrder = 0)
        panel.setPacks(listOf(pack))
        layout()

        val labels = tabViews().map { it.text.toString() }
        assertEquals(listOf("Gần đây", "Yêu thích", "Mèo cute", "Tìm GIF"), labels)

        tabViews()[1].performClick()
        assertEquals(StickerTab.Favorites, panel.currentTab)
        tabViews()[2].performClick()
        assertEquals(StickerTab.Pack(7L, "Mèo cute"), panel.currentTab)
        tabViews()[3].performClick()
        assertEquals(StickerTab.SearchGif, panel.currentTab)

        panel.searchButton.performClick()
        tabViews()[0].performClick()
        panel.searchButton.performClick()

        assertEquals(
            listOf(
                "tab ${StickerTab.Favorites}",
                "tab ${StickerTab.Pack(7L, "Mèo cute")}",
                "tab ${StickerTab.SearchGif}",
                "search true",
                "tab ${StickerTab.Recent}",
                "search false",
            ),
            events,
        )
    }

    @Test
    fun attributionBannerShowsOnlyOnSearchGifTabAndRemoteGifLongPressBookmarksOnly() {
        val gif = RemoteGifItem(
            remoteId = "gp-1",
            title = "Vỗ tay",
            previewUrl = "https://cdn.example.com/gp1-small.gif",
            fullUrl = "https://cdn.example.com/gp1.gif",
        )
        panel.selectTab(StickerTab.SearchGif)
        panel.showRemoteGifs(listOf(gif), provider = "giphy", attributionText = "Powered by GIPHY")
        layout()

        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by GIPHY", panel.attributionView.text.toString())

        val cell = panel.grid.getChildAt(0) as ViewGroup
        cell.performClick()
        cell.performLongClick()
        assertEquals(View.VISIBLE, panel.contextMenuOverlay.visibility)
        val labels = menuLabels()
        assertEquals(listOf("Lưu đánh dấu vào kho"), labels)
        assertFalse("Tải về máy" in labels)

        clickMenuRow("Lưu đánh dấu vào kho")
        assertEquals(View.GONE, panel.contextMenuOverlay.visibility)
        assertEquals(listOf("sendGif gp-1", "bookmarkGif giphy:gp-1"), events)

        // Chuyển về tab kho thì ẩn dòng ghi nguồn.
        panel.selectTab(StickerTab.Recent)
        assertEquals(View.GONE, panel.attributionView.visibility)
    }

    @Test
    fun contextMenuRespectsServerVsGiphyAndDownloadedVsOnlineRules() {
        val userPack = PackEntity(id = 10L, name = "Vui vẻ", source = PackSource.USER)
        panel.setPacks(listOf(userPack))

        val serverOnline = MediaItem(
            id = 1L,
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = null,
            mime = "image/webp",
            width = 512,
            height = 512,
            sizeBytes = 1024,
            sha256 = "a".repeat(64),
            addedAt = 1L,
            remoteId = "s1",
            previewUrl = "/p/s1.webp",
            fullUrl = "/f/s1.webp",
            isFavorite = false,
        )
        val giphyOnline = MediaItem(
            id = 2L,
            kind = MediaKind.GIF,
            source = MediaSource.GIPHY,
            localPath = null,
            mime = "image/gif",
            width = 200,
            height = 200,
            sizeBytes = 2048,
            sha256 = null,
            addedAt = 2L,
            remoteId = "g2",
            previewUrl = "https://cdn.giphy.com/p2.gif",
            fullUrl = "https://cdn.giphy.com/f2.gif",
            isFavorite = true,
        )
        png("server-downloaded.png")
        val serverDownloaded = MediaItem(
            id = 3L,
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = "server-downloaded.png",
            mime = "image/png",
            width = 24,
            height = 24,
            sizeBytes = 100,
            sha256 = "b".repeat(64),
            addedAt = 3L,
            remoteId = "s3",
            previewUrl = "/p/s3.png",
            fullUrl = "/f/s3.png",
            isFavorite = false,
        )

        panel.showItems(listOf(serverOnline, giphyOnline, serverDownloaded))
        layout()

        // Mục SERVER online: hiện huy hiệu ☁, có nút "Tải về máy", KHÔNG có "Xoá file (giữ đánh dấu)".
        val cell0 = panel.grid.getChildAt(0) as ViewGroup
        assertEquals(View.VISIBLE, cell0.getChildAt(2).visibility) // cloudBadge
        assertEquals(View.GONE, cell0.getChildAt(3).visibility) // favoriteBadge
        // Chạm mục online chưa có previewCache vẫn gọi onSendMedia chứ không gọi onMissingMedia.
        cell0.performClick()
        cell0.performLongClick()
        val serverOnlineMenu = menuLabels()
        assertTrue("Yêu thích" in serverOnlineMenu)
        assertTrue("Thêm vào bộ: Vui vẻ" in serverOnlineMenu)
        assertTrue("Quản lý tag trong app" in serverOnlineMenu)
        assertTrue("Tải về máy" in serverOnlineMenu)
        assertFalse("Xoá file (giữ đánh dấu)" in serverOnlineMenu)
        assertTrue("Xoá khỏi kho" in serverOnlineMenu)
        clickMenuRow("Tải về máy")

        // Mục GIPHY online: hiện ★ và ☁, KHÔNG được phép có "Tải về máy".
        val cell1 = panel.grid.getChildAt(1) as ViewGroup
        assertEquals(View.VISIBLE, cell1.getChildAt(2).visibility)
        assertEquals(View.VISIBLE, cell1.getChildAt(3).visibility)
        cell1.performLongClick()
        val giphyMenu = menuLabels()
        assertTrue("Bỏ yêu thích" in giphyMenu)
        assertFalse("Tải về máy" in giphyMenu)
        assertFalse("Xoá file (giữ đánh dấu)" in giphyMenu)
        clickMenuRow("Bỏ yêu thích")

        // Mục SERVER đã tải: ẩn ☁, hiện "Xoá file (giữ đánh dấu)", KHÔNG có "Tải về máy".
        val cell2 = panel.grid.getChildAt(2) as ViewGroup
        assertEquals(View.GONE, cell2.getChildAt(2).visibility)
        cell2.performLongClick()
        val serverDownloadedMenu = menuLabels()
        assertFalse("Tải về máy" in serverDownloadedMenu)
        assertTrue("Xoá file (giữ đánh dấu)" in serverDownloadedMenu)
        clickMenuRow("Xoá file (giữ đánh dấu)")

        assertEquals(
            listOf("send 1", "download 1", "fav 2", "removeFile 3"),
            events,
        )
    }

    @Test
    fun vaultTabsShowAttributionForGiphyAndKlipyAndHideForLocalOrServer() {
        val local = item(1L, localPath = "local.gif")
        val server = MediaItem(
            id = 2L,
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = null,
            mime = "image/webp",
            width = 128,
            height = 128,
            sizeBytes = 512,
            sha256 = "s".repeat(64),
            addedAt = 2L,
            remoteId = "s2",
            previewUrl = "/p/s2.webp",
            fullUrl = "/f/s2.webp",
        )
        val giphy = MediaItem(
            id = 3L,
            kind = MediaKind.GIF,
            source = MediaSource.GIPHY,
            localPath = null,
            mime = "image/gif",
            width = 200,
            height = 200,
            sizeBytes = 1024,
            sha256 = null,
            addedAt = 3L,
            remoteId = "g3",
            previewUrl = "https://cdn.giphy.com/p3.gif",
            fullUrl = "https://cdn.giphy.com/f3.gif",
        )
        val klipy = MediaItem(
            id = 4L,
            kind = MediaKind.GIF,
            source = MediaSource.KLIPY,
            localPath = null,
            mime = "image/gif",
            width = 200,
            height = 200,
            sizeBytes = 1024,
            sha256 = null,
            addedAt = 4L,
            remoteId = "k4",
            previewUrl = "https://cdn.klipy.com/p4.gif",
            fullUrl = "https://cdn.klipy.com/f4.gif",
        )

        panel.selectTab(StickerTab.Recent)
        panel.showItems(listOf(local, giphy))
        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by GIPHY", panel.attributionView.text.toString())

        panel.showItems(listOf(klipy))
        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by KLIPY", panel.attributionView.text.toString())

        panel.showItems(listOf(giphy, klipy))
        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by GIPHY · KLIPY", panel.attributionView.text.toString())

        panel.showItems(listOf(local, server))
        assertEquals(View.GONE, panel.attributionView.visibility)

        panel.selectTab(StickerTab.Favorites)
        panel.showItems(listOf(giphy))
        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by GIPHY", panel.attributionView.text.toString())

        panel.selectTab(StickerTab.Pack(9L, "Mix"))
        panel.showItems(listOf(klipy))
        assertEquals(View.VISIBLE, panel.attributionView.visibility)
        assertEquals("Powered by KLIPY", panel.attributionView.text.toString())
    }

    @Test
    fun contextMenuHidesRemoveLocalFileWhenServerItemHasNoFullUrl() {
        png("server-no-url.png")
        png("server-empty-url.png")
        val noFullUrl = MediaItem(
            id = 11L,
            kind = MediaKind.STICKER,
            source = MediaSource.SERVER,
            localPath = "server-no-url.png",
            mime = "image/png",
            width = 24,
            height = 24,
            sizeBytes = 100,
            sha256 = "c".repeat(64),
            addedAt = 11L,
            remoteId = "s11",
            previewUrl = "/p/s11.png",
            fullUrl = null,
        )
        val emptyFullUrl = noFullUrl.copy(
            id = 12L,
            localPath = "server-empty-url.png",
            sha256 = "d".repeat(64),
            remoteId = "s12",
            fullUrl = "",
        )

        panel.showItems(listOf(noFullUrl, emptyFullUrl))
        layout()

        (panel.grid.getChildAt(0) as ViewGroup).performLongClick()
        assertFalse("Xoá file (giữ đánh dấu)" in menuLabels())
        assertTrue("Xoá khỏi kho" in menuLabels())
        panel.dismissContextMenu()

        (panel.grid.getChildAt(1) as ViewGroup).performLongClick()
        assertFalse("Xoá file (giữ đánh dấu)" in menuLabels())
        assertTrue("Xoá khỏi kho" in menuLabels())
    }

    @Test
    fun showMessageHidesAndDisablesSearchButtonAndRestoresWhenCleared() {
        assertTrue(panel.searchButton.isEnabled)
        assertEquals(View.VISIBLE, panel.searchButton.visibility)

        panel.showMessage("Mở khoá máy để dùng sticker")
        layout()
        assertFalse(panel.searchButton.isEnabled)
        assertEquals(View.INVISIBLE, panel.searchButton.visibility)
        panel.searchButton.performClick()
        assertTrue(events.isEmpty())

        panel.showMessage(null)
        assertTrue(panel.searchButton.isEnabled)
        assertEquals(View.VISIBLE, panel.searchButton.visibility)

        panel.showMessage("Đang mở kho sticker…")
        assertFalse(panel.searchButton.isEnabled)
        panel.showItems(emptyList())
        assertTrue(panel.searchButton.isEnabled)
        assertEquals(View.VISIBLE, panel.searchButton.visibility)
    }

    @Test
    fun scrollDownExpandsStickerPanelAndScrollBackToTopOrButtonCollapses() {
        assertFalse(panel.expanded)
        assertEquals("Mở rộng bảng sticker", panel.expandButton.contentDescription)

        // Cuộn nhẹ dưới ngưỡng chưa mở rộng (tránh nhảy chiều cao khi chạm nhầm).
        panel.handleGridScroll(dy = 8, canScrollUp = false, canScrollDown = true, scrollOffset = 8, nowMs = 1_000L)
        assertFalse(panel.expanded)

        // Không còn nội dung để cuộn thì không tự mở rộng.
        panel.handleGridScroll(dy = 60, canScrollUp = false, canScrollDown = false, scrollOffset = 0, nowMs = 1_100L)
        assertFalse(panel.expanded)

        // Cuộn xuống vượt ngưỡng khi lưới có thể cuộn -> mở rộng bảng.
        panel.handleGridScroll(dy = 40, canScrollUp = true, canScrollDown = true, scrollOffset = 48, nowMs = 1_200L)
        assertTrue(panel.expanded)
        assertEquals("Thu gọn bảng sticker", panel.expandButton.contentDescription)
        assertEquals(listOf("expanded true"), events)

        // Trong thời gian cooldown ngắn (260ms) không được giật thu gọn lại.
        panel.handleGridScroll(dy = -80, canScrollUp = false, canScrollDown = true, scrollOffset = 0, nowMs = 1_300L)
        assertTrue(panel.expanded)

        // Cuộn lên nhưng vẫn đang ở giữa lưới -> giữ nguyên trạng thái mở rộng.
        panel.handleGridScroll(dy = -80, canScrollUp = true, canScrollDown = true, scrollOffset = 120, nowMs = 1_600L)
        assertTrue(panel.expanded)

        // Cuộn lên chạm đỉnh đầu (offset == 0, !canScrollUp) -> thu gọn về chiều cao chuẩn.
        panel.handleGridScroll(dy = -40, canScrollUp = false, canScrollDown = true, scrollOffset = 0, nowMs = 1_700L)
        assertFalse(panel.expanded)
        assertEquals(listOf("expanded true", "expanded false"), events)

        // Nút mũi tên trên thanh tab cho phép mở rộng / thu gọn thủ công bất kỳ lúc nào.
        panel.expandButton.performClick()
        assertTrue(panel.expanded)
        panel.expandButton.performClick()
        assertFalse(panel.expanded)
        assertEquals(listOf("expanded true", "expanded false", "expanded true", "expanded false"), events)
    }
}
