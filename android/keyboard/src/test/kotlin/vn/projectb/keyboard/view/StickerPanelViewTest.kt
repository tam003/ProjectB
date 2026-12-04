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
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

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
        panel = StickerPanelView(context, ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)) { File(dir, it.localPath) }
        panel.listener = object : StickerPanelView.Listener {
            override fun onSendMedia(item: MediaItem) { events += "send ${item.id}" }
            override fun onMissingMedia(item: MediaItem) { events += "missing ${item.id}" }
            override fun onOpenStickerSettings() { events += "open" }
            override fun onAlphabet() { events += "abc" }
            override fun onBackspace() { events += "del" }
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
        val errorView = firstCell.getChildAt(1) as TextView
        assertEquals(View.VISIBLE, errorView.visibility)
        assertEquals("⚠", errorView.text.toString())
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
}
