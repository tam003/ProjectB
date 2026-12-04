package vn.projectb.keyboard.ime

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.text.InputType
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.data.SoundPack
import vn.projectb.data.UserData
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.media.MediaLinks
import vn.projectb.keyboard.sound.KeySoundPlayer
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.KeyboardBackgroundDrawable
import vn.projectb.keyboard.view.EffectOverlayView
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.SuggestionStripView
import vn.projectb.keyboard.view.ThemePanelView
import vn.projectb.keyboard.view.ToolbarButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServiceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // Singleton của cả tiến trình: test khác trong cùng sandbox có thể đã tạo nó, khi đó test rò rỉ không kiểm gì.
    @Before
    fun clearSettingsSingleton() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        UserData::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    // Service bị huỷ (đổi bàn phím, hệ thống thu hồi) phải được giải phóng cùng view và bộ gợi ý của nó.
    @Test
    fun destroyedServiceIsNotKeptAlive() {
        val service = createAndDestroy()
        repeat(GC_ROUNDS) {
            if (service.get() == null) return@repeat
            shadowOf(Looper.getMainLooper()).idle()
            System.gc()
            Thread.sleep(10)
        }
        assertNull(service.get(), "service đã huỷ vẫn còn bị giữ")
    }

    @Test
    fun destroyedServiceWithEffectsAndSoundIsNotKeptAlive() {
        val service = createAndDestroyWithEffectsAndSound()
        repeat(GC_ROUNDS) {
            if (service.get() == null) return@repeat
            shadowOf(Looper.getMainLooper()).idle()
            System.gc()
            Thread.sleep(10)
        }
        assertNull(service.get(), "service đã bật hiệu ứng và âm thanh sau khi huỷ vẫn còn bị giữ")
    }

    private fun createAndDestroy(): WeakReference<ProjectBImeService> {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()
        shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return WeakReference(service)
    }

    private fun createAndDestroyWithEffectsAndSound(): WeakReference<ProjectBImeService> {
        runBlocking {
            SettingsRepository.get(context).update {
                it.copy(
                    keyEffect = KeyEffectType.RIPPLE.name,
                    soundEnabled = true,
                    soundPack = SoundPack.MECHANICAL.id,
                    soundVolume = 75,
                )
            }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        val root = service.onCreateInputView() as ViewGroup
        val keyboard = findKeyboard(root)
        keyboard.currentNavInset = { 0 }
        waitUntil {
            val s = currentSettings(service)
            s.soundEnabled && s.keyEffect == KeyEffectType.RIPPLE.name
        }
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
        service.onWindowShown()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2_000, View.MeasureSpec.AT_MOST),
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)

        val effectOverlay = assertNotNull(findView(EffectOverlayView::class.java, root))
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, 250f, 27f, 0)
        val up = MotionEvent.obtain(downTime, downTime + 20L, MotionEvent.ACTION_UP, 250f, 27f, 0)
        keyboard.onTouchEvent(down)
        keyboard.onTouchEvent(up)
        down.recycle()
        up.recycle()
        assertTrue(effectOverlay.engine.hasActiveEffects)

        service.onWindowHidden()
        service.onFinishInputView(true)
        shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return WeakReference(service)
    }

    // Khoảng đệm thanh điều hướng chỉ thêm một lần, dưới hàng phím; thanh gợi ý không nhận.
    @Test
    fun navigationInsetReachesKeysOnceThroughInputView() {
        val service = Robolectric.buildService(ProjectBImeService::class.java).create().get()
        val root = service.onCreateInputView()
        // Robolectric không có WindowMetrics của cửa sổ IME: kiểm đường insets gửi qua view.
        findKeyboard(root).currentNavInset = { null }
        val plain = measuredHeight(root)
        ViewCompat.dispatchApplyWindowInsets(
            root,
            WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 63)).build(),
        )
        assertEquals(plain + 63, measuredHeight(root))
    }

    @Test
    fun portraitHeights() {
        assertEquals(dp(4 * 54), measuredHeight(KeyboardView(context)))
        assertEquals(dp(40), measuredHeight(SuggestionStripView(context)))
    }

    // Điện thoại xoay ngang chỉ cao khoảng 360dp: bàn phím cao như lúc dọc sẽ che gần hết ô nhập.
    @Test
    @Config(qualifiers = "w800dp-h360dp-land")
    fun landscapeIsShorter() {
        assertEquals(dp(4 * 40), measuredHeight(KeyboardView(context)))
        assertEquals(dp(32), measuredHeight(SuggestionStripView(context)))
    }

    // Máy tính bảng, máy gập mở ra khi xoay ngang vẫn đủ cao cho phím cỡ thường.
    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun tallLandscapeKeepsPortraitHeights() {
        assertEquals(dp(4 * 54), measuredHeight(KeyboardView(context)))
        assertEquals(dp(40), measuredHeight(SuggestionStripView(context)))
    }

    // Cửa sổ IME đo view gốc bằng AT_MOST (chiều cao màn hình): PopupOverlayView (MATCH_PARENT) không được nở hết
    // chiều cao đó qua View.getDefaultSize, kéo theo cả bàn phím lên đỉnh màn hình.
    @Test
    fun inputViewDoesNotExpandToAtMostWindowHeight() {
        val service = Robolectric.buildService(ProjectBImeService::class.java).create().get()
        val root = service.onCreateInputView() as ViewGroup
        findKeyboard(root).currentNavInset = { 0 }
        val wSpec = View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(2_000, View.MeasureSpec.AT_MOST)
        root.measure(wSpec, hSpec)
        val expected = dp(40 + 4 * 54)
        assertEquals(expected, root.measuredHeight)
        val effectOverlay = assertNotNull(findView(EffectOverlayView::class.java, root))
        assertEquals(expected, effectOverlay.measuredHeight)
        val overlay = root.getChildAt(root.childCount - 1)
        assertEquals(expected, overlay.measuredHeight)
        assertTrue(root.indexOfChild(effectOverlay) < root.indexOfChild(overlay))

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.EMOJI)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.CLIPBOARD)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.STICKER)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.THEME)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)
    }

    @Test
    fun darkModeConfigChangeUpdatesThemeImmediately() {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            service.onCreateInputView()
            val darkConfig = Configuration(service.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            }
            service.onConfigurationChanged(darkConfig)
            assertEquals(true, service.currentThemeForTest.isDark)

            val lightConfig = Configuration(darkConfig).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            }
            service.onConfigurationChanged(lightConfig)
            assertEquals(false, service.currentThemeForTest.isDark)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun themeButtonOpensThemePanelSelectsThemeAndLaunchesThemesApp() {
        assertTrue(ToolbarButton.THEME.ready)
        assertEquals("themes", MediaLinks.THEMES_ROUTE)
        assertEquals("themes", MediaLinks.allowedRoute("themes"))

        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            val keyboard = findKeyboard(root)
            assertFalse(keyboard.drawOwnBackground)
            assertIs<KeyboardBackgroundDrawable>(root.getChildAt(0).background)

            service.onToolbarButton(ToolbarButton.THEME)
            idle()

            val panel = assertNotNull(findView(ThemePanelView::class.java, root))
            assertEquals(View.VISIBLE, panel.visibility)
            assertEquals(View.INVISIBLE, keyboard.visibility)

            panel.clickEntry(BuiltInThemes.ID_OCEAN)
            waitUntil { service.currentThemeForTest.id == BuiltInThemes.ID_OCEAN }

            val component = ComponentName(service.packageName, "vn.projectb.app.MainActivity")
            val shadowPm = shadowOf(service.packageManager)
            shadowPm.addActivityIfNotPresent(component)
            shadowPm.addIntentFilterForActivity(
                component,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
            )

            service.onOpenThemesApp()
            val app = ApplicationProvider.getApplicationContext<Application>()
            val intent = assertNotNull(shadowOf(app).nextStartedActivity)
            assertEquals(MediaLinks.THEMES_ROUTE, MediaLinks.allowedRoute(intent.getStringExtra(MediaLinks.EXTRA_ROUTE)))
            assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
            assertTrue((intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
            assertTrue((intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun directBootFallsBackCustomThemeAndShowsLockedNotice() {
        val userManager = context.getSystemService(UserManager::class.java)!!
        shadowOf(userManager).setUserUnlocked(false)
        runBlocking {
            SettingsRepository.get(context).update { it.copy(themeId = "custom:missing") }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            waitUntil { service.currentThemeForTest.id == BuiltInThemes.ID_SYSTEM }

            service.onToolbarButton(ToolbarButton.THEME)
            idle()

            val panel = assertNotNull(findView(ThemePanelView::class.java, root))
            assertEquals(View.VISIBLE, panel.lockedNotice.visibility)

            panel.clickEntry(BuiltInThemes.ID_FOREST)
            waitUntil { service.currentThemeForTest.id == BuiltInThemes.ID_FOREST }
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun pairedModeRefreshPreservesChosenSlotAndResetsOnReopen() {
        val repo = SettingsRepository.get(context)
        runBlocking {
            repo.update { it.copy(themePairEnabled = true) }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            // Đảm bảo bắt đầu ở chế độ sáng để resetSlot chọn Ban ngày.
            val lightConfig = Configuration(service.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            }
            service.onConfigurationChanged(lightConfig)

            service.onToolbarButton(ToolbarButton.THEME)
            idle()
            val panel = assertNotNull(findView(ThemePanelView::class.java, root))
            waitUntil { panel.slotBar.visibility == View.VISIBLE }

            // Chuyển sang khe Ban đêm rồi chọn hai lần liên tiếp: lần làm mới đầu tiên không được reset khe về Ban ngày.
            panel.darkSlotButton.performClick()
            panel.clickEntry(BuiltInThemes.ID_FOREST)
            waitUntil { runBlocking { repo.settings.first() }.darkThemeId == BuiltInThemes.ID_FOREST }

            panel.clickEntry(BuiltInThemes.ID_OCEAN)
            waitUntil { runBlocking { repo.settings.first() }.darkThemeId == BuiltInThemes.ID_OCEAN }

            // Đóng rồi mở lại bảng 🎨: phải reset về khe mặc định (Ban ngày).
            service.onAlphabet()
            service.onToolbarButton(ToolbarButton.THEME)
            idle()
            panel.clickEntry(BuiltInThemes.ID_SAKURA)
            waitUntil { runBlocking { repo.settings.first() }.lightThemeId == BuiltInThemes.ID_SAKURA }
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun userDataThemesFlowAppliesSelectedCustomTheme() {
        val data = UserData.get(context)
        val saved = runBlocking {
            data.themes.saveNew(BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, true).copy(name = "Riêng tư"))
        }
        runBlocking {
            SettingsRepository.get(context).update { it.copy(themeId = saved.id) }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            service.onCreateInputView()
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            waitUntil { service.currentThemeForTest.id == saved.id }
            assertEquals("Riêng tư", service.currentThemeForTest.name)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun trimMemoryUiHiddenClearsBackgroundBitmapCache() {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        val temp = File.createTempFile("ime_bg_", ".png")
        try {
            temp.outputStream().use { out ->
                Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            service.onCreateInputView()
            val cacheField = ProjectBImeService::class.java.getDeclaredField("backgroundCache").apply { isAccessible = true }
            val cache = assertNotNull(cacheField.get(service) as? BackgroundBitmapCache)
            val lruField = BackgroundBitmapCache::class.java.getDeclaredField("lru").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val lru = lruField.get(cache) as LruCache<*, *>
            var loaded: Bitmap? = null
            cache.request(temp, 1L, 16, 16, 0) { loaded = it }
            waitUntil { loaded != null }
            assertEquals(1, lru.size())

            service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN - 1)
            assertEquals(1, lru.size())

            service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            assertEquals(0, lru.size())
        } finally {
            temp.delete()
            controller.destroy()
        }
    }

    @Test
    fun pairedModeRefreshUpdatesThemePanelSelectionWhenCurrentThemeUnchanged() {
        val repo = SettingsRepository.get(context)
        runBlocking {
            repo.update { it.copy(themePairEnabled = true) }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            val lightConfig = Configuration(service.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            }
            service.onConfigurationChanged(lightConfig)
            service.onToolbarButton(ToolbarButton.THEME)
            idle()

            val panel = assertNotNull(findView(ThemePanelView::class.java, root))
            waitUntil { panel.slotBar.visibility == View.VISIBLE }
            panel.darkSlotButton.performClick()
            panel.clickEntry(BuiltInThemes.ID_FOREST)

            // Ở chế độ sáng, đổi darkThemeId không đổi currentTheme (vẫn là ID_LIGHT), nhưng bảng 🎨 vẫn phải cập nhật dấu chọn.
            waitUntil {
                panel.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY))
                panel.layout(0, 0, 900, 1200)
                (0 until panel.grid.childCount).any { panel.grid.getChildAt(it).contentDescription == "Rừng chiều (đang chọn)" }
            }
            assertEquals(BuiltInThemes.ID_LIGHT, service.currentThemeForTest.id)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun switchingFromCustomToBuiltInAppliesSynchronouslyAndIgnoresStaleCustomIo() {
        val data = UserData.get(context)
        val saved = runBlocking {
            data.themes.saveNew(BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, false).copy(name = "Riêng tư"))
        }
        runBlocking {
            SettingsRepository.get(context).update {
                it.copy(
                    themePairEnabled = true,
                    lightThemeId = saved.id,
                    darkThemeId = BuiltInThemes.ID_AMOLED,
                )
            }
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val lightConfig = Configuration(service.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            }
            val darkConfig = Configuration(lightConfig).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            }
            service.onConfigurationChanged(lightConfig)
            service.onCreateInputView()
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            waitUntil { service.currentThemeForTest.id == saved.id }

            // Chuyển sang builtin:* phải có hiệu lực đồng bộ ngay lập tức và huỷ job custom:* đang chạy dở.
            service.onConfigurationChanged(darkConfig)
            assertEquals(BuiltInThemes.ID_AMOLED, service.currentThemeForTest.id)

            service.onConfigurationChanged(lightConfig)
            service.onConfigurationChanged(darkConfig)
            assertEquals(BuiltInThemes.ID_AMOLED, service.currentThemeForTest.id)
            repeat(20) {
                idle()
                Thread.sleep(15)
            }
            assertEquals(BuiltInThemes.ID_AMOLED, service.currentThemeForTest.id)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun themePanelLoadsCustomThemesWhenUserDataUnlocked() {
        val data = UserData.get(context)
        val saved = runBlocking {
            data.themes.saveNew(BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, false).copy(name = "Mẫu riêng"))
        }
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            // Đợi userData nạp xong và customThemes được đồng bộ từ Room.
            waitUntil {
                val field = ProjectBImeService::class.java.getDeclaredField("customThemes").apply { isAccessible = true }
                (field.get(service) as List<*>).any { (it as? vn.projectb.data.CustomThemeEntity)?.id == saved.id }
            }

            service.onToolbarButton(ToolbarButton.THEME)
            val panel = assertNotNull(findView(ThemePanelView::class.java, root))
            waitUntil {
                panel.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY))
                panel.layout(0, 0, 900, 1200)
                (0 until panel.grid.childCount).any { panel.grid.getChildAt(it).contentDescription == "Mẫu riêng" }
            }
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun keyPreviewShowsOnNormalFieldAndIsSuppressedOnPasswordField() {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            val keyboard = findKeyboard(root)
            keyboard.currentNavInset = { 0 }
            val effectOverlay = assertNotNull(findView(EffectOverlayView::class.java, root))

            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            idle()
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2_000, View.MeasureSpec.AT_MOST),
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)

            // Ô nhập thường: chạm phím chữ hiện bong bóng phóng to, nhấc tay thì ẩn.
            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            assertTrue(effectOverlay.isPreviewShowing)
            tapKey(keyboard, MotionEvent.ACTION_UP, 250f, 27f)
            assertFalse(effectOverlay.isPreviewShowing)

            // Ô mật khẩu: luôn ẩn bong bóng phím kể cả khi đeo tai nghe (maskCharacters = false).
            service.onStartInputView(
                EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD },
                restarting = false,
            )
            idle()
            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            assertFalse(effectOverlay.isPreviewShowing)
            tapKey(keyboard, MotionEvent.ACTION_UP, 250f, 27f)

            shadowOf(service.getSystemService(AudioManager::class.java)).addOutputDevice(
                AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build(),
                /* notifyAudioDeviceCallbacks = */ true,
            )
            idle()
            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            assertFalse(effectOverlay.isPreviewShowing, "Ô mật khẩu phải ẩn bong bóng ngay cả khi đeo tai nghe")
            tapKey(keyboard, MotionEvent.ACTION_UP, 250f, 27f)

            // Tắt cài đặt phóng to phím trên ô thường cũng không hiện bong bóng.
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            runBlocking { SettingsRepository.get(context).update { it.copy(keyPopupEnabled = false) } }
            waitUntil { !currentSettings(service).keyPopupEnabled }
            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            assertFalse(effectOverlay.isPreviewShowing)
            tapKey(keyboard, MotionEvent.ACTION_UP, 250f, 27f)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun keyPressPlaysSoundWhenEnabledAndStaysSilentWhenDisabled() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            service.onCreateInputView()
            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            idle()

            val playerField = ProjectBImeService::class.java.getDeclaredField("soundPlayer").apply { isAccessible = true }
            val player = assertNotNull(playerField.get(service) as? KeySoundPlayer)
            val played = mutableListOf<Pair<Int, Float>>()
            player.systemEffectPlayer = { fx, vol ->
                played += fx to vol
                audioManager.playSoundEffect(fx, vol)
            }

            // Mặc định soundEnabled = false: gõ phím không phát âm.
            service.onKey(KeySpec(label = "a"))
            service.onKey(KeySpec(code = KeyCode.SPACE))
            service.onBackspace()
            assertTrue(played.isEmpty())

            runBlocking {
                SettingsRepository.get(context).update {
                    it.copy(soundEnabled = true, soundPack = SoundPack.SYSTEM.id, soundVolume = 80)
                }
            }
            waitUntil { currentSettings(service).soundEnabled }

            service.onKey(KeySpec(label = "a"))
            service.onKey(KeySpec(code = KeyCode.SPACE))
            service.onKey(KeySpec(code = KeyCode.BACKSPACE))
            service.onKey(KeySpec(code = KeyCode.ENTER))
            service.onBackspace()
            service.onPopupCharacter(KeySpec(label = "a"), "á")

            assertEquals(
                listOf(
                    AudioManager.FX_KEYPRESS_STANDARD to 0.8f,
                    AudioManager.FX_KEYPRESS_SPACEBAR to 0.8f,
                    AudioManager.FX_KEYPRESS_DELETE to 0.8f,
                    AudioManager.FX_KEYPRESS_RETURN to 0.8f,
                    AudioManager.FX_KEYPRESS_DELETE to 0.8f,
                    AudioManager.FX_KEYPRESS_STANDARD to 0.8f,
                ),
                played,
            )

            // Đổi sang gói âm đóng gói phải nạp sẵn SoundPool khi soundEnabled = true.
            runBlocking {
                SettingsRepository.get(context).update { it.copy(soundPack = SoundPack.MECHANICAL.id) }
            }
            waitUntil { currentSettings(service).soundPack == SoundPack.MECHANICAL.id && player.currentSoundPool != null }

            played.clear()
            runBlocking {
                SettingsRepository.get(context).update { it.copy(soundEnabled = false, soundPack = SoundPack.SYSTEM.id) }
            }
            waitUntil { !currentSettings(service).soundEnabled }
            service.onKey(KeySpec(label = "b"))
            assertTrue(played.isEmpty())
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun animatedBackgroundAndEffectsFollowImeLifecycle() {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        try {
            runBlocking {
                SettingsRepository.get(context).update { it.copy(keyEffect = KeyEffectType.STAR.name) }
            }
            val root = service.onCreateInputView() as ViewGroup
            val keyboard = findKeyboard(root)
            keyboard.currentNavInset = { 0 }
            waitUntil { currentSettings(service).keyEffect == KeyEffectType.STAR.name }

            val bgField = ProjectBImeService::class.java.getDeclaredField("themeBackground").apply { isAccessible = true }
            val firstBg = assertNotNull(bgField.get(service) as? KeyboardBackgroundDrawable)
            val anim = FakeAnimatableDrawable()
            firstBg.setPreviewAnimatedDrawable(anim)
            assertFalse(anim.isRunning)

            service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, restarting = false)
            assertTrue(anim.isRunning)

            val effectOverlay = assertNotNull(findView(EffectOverlayView::class.java, root))
            assertFalse(effectOverlay.isPausedForTest)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2_000, View.MeasureSpec.AT_MOST),
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            assertTrue(effectOverlay.engine.hasActiveEffects)
            assertTrue(effectOverlay.isPreviewShowing)

            service.onFinishInputView(true)
            assertFalse(anim.isRunning)
            assertTrue(effectOverlay.isPausedForTest)
            assertFalse(effectOverlay.engine.hasActiveEffects)
            assertFalse(effectOverlay.isPreviewShowing)

            service.onWindowShown()
            assertTrue(anim.isRunning)
            assertFalse(effectOverlay.isPausedForTest)

            tapKey(keyboard, MotionEvent.ACTION_DOWN, 250f, 27f)
            service.onWindowHidden()
            assertFalse(anim.isRunning)
            assertTrue(effectOverlay.isPausedForTest)
            assertFalse(effectOverlay.engine.hasActiveEffects)
            assertFalse(effectOverlay.isPreviewShowing)

            // Tạo lại input view phải dừng nền động cũ trước khi thay thế.
            service.onWindowShown()
            assertTrue(anim.isRunning)
            assertFalse(effectOverlay.isPausedForTest)
            val nextRoot = service.onCreateInputView() as ViewGroup
            assertFalse(anim.isRunning)
            assertTrue(effectOverlay.isPausedForTest)

            val nextOverlay = assertNotNull(findView(EffectOverlayView::class.java, nextRoot))
            assertFalse(nextOverlay.isPausedForTest)
        } finally {
            controller.destroy()
        }
        val overlayAfterDestroy = ProjectBImeService::class.java.getDeclaredField("effectOverlay").apply { isAccessible = true }.get(service) as? EffectOverlayView
        assertTrue(overlayAfterDestroy?.isPausedForTest == true)
    }

    private fun tapKey(keyboard: KeyboardView, action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val ev = MotionEvent.obtain(now, now, action, x, y, 0)
        keyboard.onTouchEvent(ev)
        ev.recycle()
    }

    private fun currentSettings(service: ProjectBImeService): KeyboardSettings {
        val field = ProjectBImeService::class.java.getDeclaredField("settings").apply { isAccessible = true }
        return field.get(service) as KeyboardSettings
    }

    private class FakeAnimatableDrawable : Drawable(), Animatable {
        private var running = false
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun isRunning(): Boolean = running
        override fun draw(canvas: Canvas) = Unit
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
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

    private fun <T : View> findView(type: Class<T>, view: View): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findView(type, view.getChildAt(it)) }
        else -> null
    }

    private fun findKeyboard(view: View): KeyboardView = when (view) {
        is KeyboardView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOf { runCatching { findKeyboard(view.getChildAt(it)) }.getOrNull() }
        else -> error("không có KeyboardView")
    }

    private fun measuredHeight(view: View): Int {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return view.measuredHeight
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val GC_ROUNDS = 20
    }
}
