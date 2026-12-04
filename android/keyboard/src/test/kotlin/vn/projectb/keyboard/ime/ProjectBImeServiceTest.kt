package vn.projectb.keyboard.ime

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.SuggestionStripView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServiceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // Singleton của cả tiến trình: test khác trong cùng sandbox có thể đã tạo nó, khi đó test rò rỉ không kiểm gì.
    @Before
    fun clearSettingsSingleton() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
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

    private fun createAndDestroy(): WeakReference<ProjectBImeService> {
        val controller = Robolectric.buildService(ProjectBImeService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()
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
        val overlay = root.getChildAt(root.childCount - 1)
        assertEquals(expected, overlay.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.EMOJI)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.CLIPBOARD)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)

        service.onToolbarButton(vn.projectb.keyboard.view.ToolbarButton.STICKER)
        root.measure(wSpec, hSpec)
        assertEquals(expected, root.measuredHeight)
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
