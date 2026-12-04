package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeSlot
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.ThemeCardDrawable
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemePanelViewTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun entry(id: String, name: String, custom: Boolean = false) = ThemePanelEntry(
        id = id,
        name = name,
        theme = ResolvedKeyboardTheme.fromSpec(id, BuiltInThemes.specFor(id, isSystemDark = false)),
        isCustom = custom,
    )

    @Test
    fun rendersEntriesAndNotifiesOnSelectAndButtons() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val panel = ThemePanelView(context, cache)
        var picked: Pair<String, ThemeSlot?>? = null
        var openedApp = false
        var backToAlpha = false
        panel.listener = object : ThemePanelView.Listener {
            override fun onSelectTheme(themeId: String, targetSlot: ThemeSlot?) { picked = themeId to targetSlot }
            override fun onOpenThemesApp() { openedApp = true }
            override fun onAlphabet() { backToAlpha = true }
        }
        panel.resetSlot(ThemeSlot.LIGHT)
        panel.setData(
            entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng"), entry(BuiltInThemes.ID_DARK, "Tối")),
            singleSelectedId = BuiltInThemes.ID_LIGHT,
            lightSelectedId = BuiltInThemes.ID_LIGHT,
            darkSelectedId = BuiltInThemes.ID_DARK,
            pairEnabled = false,
            unlocked = true,
        )
        panel.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 900, 600)

        // Hàng đầu là tiêu đề "Có sẵn", hai ô tiếp theo là Sáng và Tối.
        assertEquals(View.GONE, panel.slotBar.visibility)
        assertEquals(View.GONE, panel.lockedNotice.visibility)
        panel.clickEntry(BuiltInThemes.ID_DARK)
        assertEquals(BuiltInThemes.ID_DARK to null, picked)

        panel.customizeButton.performClick()
        panel.alphabetButton.performClick()
        assertTrue(openedApp)
        assertTrue(backToAlpha)
        scope.cancel()
    }

    @Test
    fun pairedModeShowsSlotToggleAndDirectBootShowsLockedNotice() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val panel = ThemePanelView(context, cache)
        var pickedSlot: ThemeSlot? = null
        panel.listener = object : ThemePanelView.Listener {
            override fun onSelectTheme(themeId: String, targetSlot: ThemeSlot?) { pickedSlot = targetSlot }
            override fun onOpenThemesApp() = Unit
            override fun onAlphabet() = Unit
        }
        panel.resetSlot(ThemeSlot.LIGHT)
        panel.setData(
            entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng")),
            singleSelectedId = BuiltInThemes.ID_LIGHT,
            lightSelectedId = BuiltInThemes.ID_LIGHT,
            darkSelectedId = BuiltInThemes.ID_DARK,
            pairEnabled = true,
            unlocked = false,
        )
        assertEquals(View.VISIBLE, panel.slotBar.visibility)
        assertEquals(View.VISIBLE, panel.lockedNotice.visibility)
        assertEquals("Mở khoá máy để dùng chủ đề tự tạo", panel.lockedNotice.text.toString())

        panel.darkSlotButton.performClick()
        panel.clickEntry(BuiltInThemes.ID_LIGHT)
        assertEquals(ThemeSlot.DARK, pickedSlot)
        scope.cancel()
    }

    @Test
    fun preservesActiveSlotAcrossSetDataAndResetsOnlyOnResetSlot() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val panel = ThemePanelView(context, cache)
        var pickedSlot: ThemeSlot? = null
        panel.listener = object : ThemePanelView.Listener {
            override fun onSelectTheme(themeId: String, targetSlot: ThemeSlot?) { pickedSlot = targetSlot }
            override fun onOpenThemesApp() = Unit
            override fun onAlphabet() = Unit
        }

        // Đặt khe ban đầu rồi chuyển sang Ban đêm; khi setData cập nhật lại danh sách phải giữ nguyên khe Ban đêm.
        panel.resetSlot(ThemeSlot.LIGHT)
        panel.setData(
            entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng"), entry(BuiltInThemes.ID_DARK, "Tối")),
            singleSelectedId = BuiltInThemes.ID_LIGHT,
            lightSelectedId = BuiltInThemes.ID_LIGHT,
            darkSelectedId = BuiltInThemes.ID_DARK,
            pairEnabled = true,
            unlocked = true,
        )
        panel.darkSlotButton.performClick()
        panel.setData(
            entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng"), entry(BuiltInThemes.ID_DARK, "Tối")),
            singleSelectedId = BuiltInThemes.ID_LIGHT,
            lightSelectedId = BuiltInThemes.ID_DARK,
            darkSelectedId = BuiltInThemes.ID_DARK,
            pairEnabled = true,
            unlocked = true,
        )
        panel.clickEntry(BuiltInThemes.ID_LIGHT)
        assertEquals(ThemeSlot.DARK, pickedSlot)

        // Chỉ resetSlot mới đưa khe đang chọn về mặc định.
        panel.resetSlot(ThemeSlot.LIGHT)
        panel.clickEntry(BuiltInThemes.ID_DARK)
        assertEquals(ThemeSlot.LIGHT, pickedSlot)
        scope.cancel()
    }

    @Test
    fun groupsCustomBeforeBuiltInAndCancelsStaleThumbnailJobsOnRebind() {
        // Dùng dispatcher trì hoãn để job giải mã ảnh chưa chạy xong trước khi rebind/recycle.
        val pendingQueue = ArrayDeque<Runnable>()
        val manualIo = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                pendingQueue.addLast(block)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = manualIo, main = Dispatchers.Unconfined)
        val panel = ThemePanelView(context, cache)

        val tempImg = File.createTempFile("theme_panel_test_", ".png").apply {
            outputStream().use { out ->
                Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        try {
            val customSpec = BuiltInThemes.DARK_SPEC.copy(
                name = "Ảnh riêng",
                background = ThemeBackgroundSpec(
                    type = ThemeBackgroundType.IMAGE,
                    imageFile = tempImg.name,
                    dimAlpha = 20,
                ),
            )
            val customEntry = ThemePanelEntry(
                id = "custom_1",
                name = "Ảnh riêng",
                theme = ResolvedKeyboardTheme.fromSpec("custom_1", customSpec, imageFile = tempImg, updatedAt = 1L),
                isCustom = true,
            )
            panel.setData(
                entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng"), customEntry),
                singleSelectedId = "custom_1",
                lightSelectedId = BuiltInThemes.ID_LIGHT,
                darkSelectedId = BuiltInThemes.ID_DARK,
                pairEnabled = false,
                unlocked = true,
            )
            panel.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
            panel.layout(0, 0, 900, 600)

            // Kiểm tra thứ tự tiêu đề nhóm: "Của tôi" đứng trước "Có sẵn" và job giải mã ảnh đã vào hàng đợi.
            val texts = (0 until panel.grid.childCount).mapNotNull { (panel.grid.getChildAt(it) as? TextView)?.text?.toString() }
            assertEquals(listOf("Của tôi", "Có sẵn"), texts)
            assertEquals(1, pendingQueue.size)

            // Rebind sang bộ built-in không có ảnh -> job cũ phải bị huỷ, chạy hàng đợi không được ghi vào cache.
            panel.setData(
                entries = listOf(entry(BuiltInThemes.ID_LIGHT, "Sáng")),
                singleSelectedId = BuiltInThemes.ID_LIGHT,
                lightSelectedId = BuiltInThemes.ID_LIGHT,
                darkSelectedId = BuiltInThemes.ID_DARK,
                pairEnabled = false,
                unlocked = true,
            )
            panel.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
            panel.layout(0, 0, 900, 600)
            while (pendingQueue.isNotEmpty()) {
                pendingQueue.removeFirst().run()
            }
            assertEquals(2, panel.grid.adapter?.itemCount)
            val key = BackgroundBitmapCache.CacheKey(tempImg.path, 1L, 120, 64, 0)
            assertEquals(null, cache.get(key))

            // Kiểm tra cập nhật theme lên bảng chọn không lỗi và recycle toàn bộ holder.
            panel.setTheme(ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_DARK, BuiltInThemes.DARK_SPEC))
            panel.grid.adapter = null
        } finally {
            tempImg.delete()
            scope.cancel()
        }
    }

    @Test
    fun themeCardDrawableDrawsSolidGradientAndImageSafely() {
        val bitmap = Bitmap.createBitmap(120, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val thumb = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)

        val solid = ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_LIGHT, BuiltInThemes.LIGHT_SPEC)
        val gradient = ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_OCEAN, BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, false))
        val imageSpec = BuiltInThemes.DARK_SPEC.copy(
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, dimAlpha = 35),
        )
        val image = ResolvedKeyboardTheme.fromSpec("img", imageSpec, hasPreviewBitmap = true)

        for (drawable in listOf(
            ThemeCardDrawable(solid, 2f),
            ThemeCardDrawable(gradient, 2f),
            ThemeCardDrawable(image, 2f, thumbnail = null),
            ThemeCardDrawable(image, 2f, thumbnail = thumb),
        )) {
            drawable.bounds = Rect(0, 0, 120, 64)
            drawable.alpha = 220
            drawable.draw(canvas)
        }
    }

    @Test
    fun setThemeWithIdenticalThemeDoesNotNotifyAdapter() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val panel = ThemePanelView(context, cache)
        var changedCount = 0
        panel.grid.adapter!!.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() {
                changedCount++
            }
        })

        panel.setTheme(ResolvedKeyboardTheme.default(context))
        assertEquals(0, changedCount)

        panel.setTheme(ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_DARK, BuiltInThemes.DARK_SPEC))
        assertEquals(1, changedCount)
        scope.cancel()
    }
}
