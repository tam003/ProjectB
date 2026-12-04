package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeColor
import vn.projectb.data.ThemeFont
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.KeyboardBackgroundDrawable
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardViewThemeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun keyboardViewAppliesThemeFontRadiusBorderAndDrawsWithoutCrash() {
        val view = KeyboardView(context)
        val layout = LayoutRepository(context.assets).get("qwerty")
        view.setState(KeyboardView.State(layout, uppercase = false, ShiftState.Mode.OFF, "Tiếng Việt", "↵", showHints = true))
        val retro = ResolvedKeyboardTheme.fromSpec(
            BuiltInThemes.ID_RETRO_MONO,
            BuiltInThemes.specFor(BuiltInThemes.ID_RETRO_MONO, isSystemDark = false),
        )
        view.setTheme(retro)
        assertEquals(FontCatalog.typeface(context, ThemeFont.JETBRAINS_MONO.id), view.currentTypeface)

        view.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, 800, view.measuredHeight)
        val bmp = Bitmap.createBitmap(800, view.measuredHeight, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))

        // Kiểm tra thêm vẽ khi ẩn nền riêng (chế độ ghép liền mạch trong IME) và khi dùng previewBitmap.
        view.drawOwnBackground = false
        view.draw(Canvas(bmp))
        val preview = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        val draftSpec = BuiltInThemes.DARK_SPEC.copy(
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = null),
        )
        view.drawOwnBackground = true
        view.setTheme(ResolvedKeyboardTheme.fromSpec("draft", draftSpec, hasPreviewBitmap = true), previewBitmap = preview)
        view.draw(Canvas(bmp))
        preview.recycle()
        bmp.recycle()
    }

    @Test
    fun allAuxViewsAcceptDynamicSetThemeAndDraw() {
        val theme = ResolvedKeyboardTheme.fromSpec(
            BuiltInThemes.ID_OCEAN,
            BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, isSystemDark = true),
        )
        val overlay = PopupOverlayView(context).apply { setTheme(theme) }
        val strip = SuggestionStripView(context).apply { setTheme(theme) }
        val toolbar = ToolbarView(context).apply { setTheme(theme) }
        val toggle = ToolbarToggleView(context).apply { setTheme(theme) }
        val search = EmojiSearchBar(context).apply { setTheme(theme) }
        val mediaSearch = MediaSearchBar(context).apply { setTheme(theme) }
        val tabs = EmojiTabsView(context).apply { setTheme(theme) }
        val emoji = EmojiPanelView(context, overlay).apply { setTheme(theme) }
        val clipboard = ClipboardPanelView(context, overlay).apply { setTheme(theme) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val sticker = StickerPanelView(context, ThumbnailCache(context.resources, scope)) { it.localPath?.let(::File) }.apply { setTheme(theme) }
        try {
            for (v in listOf(overlay, strip, toolbar, toggle, search, mediaSearch, tabs, emoji, clipboard, sticker)) {
                v.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, 800, 400)
                val bmp = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
                v.draw(Canvas(bmp))
                bmp.recycle()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun dividerIsVisibleOnBackground() {
        val themes = listOf(
            "LIGHT" to ResolvedKeyboardTheme.fromSpec(
                BuiltInThemes.ID_LIGHT,
                BuiltInThemes.specFor(BuiltInThemes.ID_LIGHT, isSystemDark = false),
            ),
            "DARK" to ResolvedKeyboardTheme.fromSpec(
                BuiltInThemes.ID_DARK,
                BuiltInThemes.specFor(BuiltInThemes.ID_DARK, isSystemDark = true),
            ),
        )
        for ((name, theme) in themes) {
            assertNotEquals(theme.background.color, theme.divider, "$name: divider trùng background")
            assertNotEquals(theme.topBarBg, theme.divider, "$name: divider trùng topBarBg")
            val bgRatio = ThemeColor.contrastRatio(theme.divider, theme.background.color)
            assertTrue(bgRatio >= 1.3, "$name: tỉ lệ tương phản với nền $bgRatio")
            val topBarRatio = ThemeColor.contrastRatio(theme.divider, theme.topBarBg)
            assertTrue(topBarRatio >= 1.3, "$name: tỉ lệ tương phản với topBarBg $topBarRatio")
        }
    }

    @Test
    fun setThemeDetachesPreviousBackgroundCallbackAndClearsPreviewOnNonImage() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val cache = BackgroundBitmapCache(scope, io = Dispatchers.Unconfined, main = Dispatchers.Unconfined)
        val view = KeyboardView(context)
        val layout = LayoutRepository(context.assets).get("qwerty")
        view.setState(KeyboardView.State(layout, uppercase = false, ShiftState.Mode.OFF, "Tiếng Việt", "↵"))
        view.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, 800, view.measuredHeight)

        val ownBgField = KeyboardView::class.java.getDeclaredField("ownBackground").apply { isAccessible = true }
        val loadedBmpField = KeyboardBackgroundDrawable::class.java.getDeclaredField("loadedBitmap").apply { isAccessible = true }
        val initialBg = ownBgField.get(view) as KeyboardBackgroundDrawable
        assertSame(view, initialBg.callback)

        val preview = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        try {
            val imageSpec = BuiltInThemes.DARK_SPEC.copy(
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = null),
            )
            val imageTheme = ResolvedKeyboardTheme.fromSpec("draft", imageSpec, hasPreviewBitmap = true)
            view.setTheme(imageTheme, backgroundCache = cache, previewBitmap = preview)

            val replacedBg = ownBgField.get(view) as KeyboardBackgroundDrawable
            assertNull(initialBg.callback)
            assertSame(view, replacedBg.callback)
            assertSame(preview, loadedBmpField.get(replacedBg))

            // Đổi sang nền đặc nhưng vẫn truyền previewBitmap cũ: phải xoá bitmap xem trước thay vì giữ lại.
            val solidTheme = ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_LIGHT, BuiltInThemes.LIGHT_SPEC)
            view.setTheme(solidTheme, previewBitmap = preview)
            assertNull(loadedBmpField.get(replacedBg))
        } finally {
            preview.recycle()
            scope.cancel()
        }
    }
}
