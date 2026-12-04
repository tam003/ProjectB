package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Insets
import android.graphics.Rect
import android.view.WindowInsets
import android.view.WindowMetrics
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationBarInsetTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun readsNavigationBarFromWindowMetrics() {
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 126))
            .build()
        assertEquals(126, NavigationBarInset.bottomOf(WindowMetrics(Rect(0, 0, 1080, 2400), insets, 3f)))
    }

    // Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ, không từ insets đã gửi tới view (có thể là của lần trước).
    @Test
    fun defaultReadDoesNotDependOnViewInsets() {
        val keyboard = KeyboardView(context)
        assertNotNull(keyboard.currentNavInset(), "view chưa gắn vào cửa sổ vẫn phải đọc được từ WindowMetrics")
    }
}
