package vn.projectb.keyboard.view

import android.content.Context
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowMetrics
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Chiều cao thanh điều hướng mà bàn phím phải chừa dưới hàng phím. */
internal object NavigationBarInset {
    /**
     * Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ IME (context của service là WindowContext): sau khi đổi kiểu
     * điều hướng lúc bàn phím ẩn, insets mà cửa sổ IME gửi tới view (và rootWindowInsets) vẫn là của kiểu cũ qua nhiều
     * lần hiện bàn phím, còn WindowMetrics thì đúng. Dưới API 30, hoặc không đọc được, dùng insets của view.
     */
    fun current(view: View): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fromWindowMetrics(view.context)?.let { return it }
        return ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun bottomOf(metrics: WindowMetrics): Int =
        metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom

    // Context không gắn với cửa sổ nào có thể bị từ chối (UnsupportedOperationException...): khi đó dùng insets của view.
    @RequiresApi(Build.VERSION_CODES.R)
    private fun fromWindowMetrics(context: Context): Int? = try {
        context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.let(::bottomOf)
    } catch (e: RuntimeException) {
        null
    }
}
