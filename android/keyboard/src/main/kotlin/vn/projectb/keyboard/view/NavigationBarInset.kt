package vn.projectb.keyboard.view

import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowMetrics
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

/** Chiều cao thanh điều hướng mà bàn phím phải chừa dưới hàng phím. */
internal object NavigationBarInset {
    /**
     * Ngưỡng đệm đáy tối thiểu (`42dp`) khi máy đang HIỂN THỊ thanh điều hướng cử chỉ ở khung cao (`>= 480dp`):
     * nhiều ROM Android 10–15 (HyperOS/MIUI, OneUI, ColorOS, AOSP) trả `navigationBars().bottom` chỉ bằng chiều cao
     * vạch ngang `───` (~16–24dp) trong khi vẫn vẽ cặp nút hệ thống `⌄` (ẩn bàn phím) và `🌐` (đổi bộ gõ) ở cao độ
     * ~14–34dp từ đáy. Khi người dùng ẩn chỉ báo toàn màn hình (`navigationBars == 0` và không có `NavigationBarFrame`
     * đang hiện), khoảng đệm giữ nguyên `0` để hàng phím sát đáy.
     */
    @VisibleForTesting
    internal const val MIN_GESTURE_IME_BAR_DP = 42f
    private const val MIN_TALL_WINDOW_DP = 480f
    private const val MAX_NAV_FRAME_DP = 96f

    /**
     * Từ API 30 đọc từ WindowMetrics hiện tại của cửa sổ IME (context của service là WindowContext): sau khi đổi kiểu
     * điều hướng lúc bàn phím ẩn, insets mà cửa sổ IME gửi tới view (và rootWindowInsets) vẫn là của kiểu cũ qua nhiều
     * lần hiện bàn phím, còn WindowMetrics thì đúng. Dưới API 30, hoặc không đọc được, dùng insets của view.
     */
    fun current(view: View): Int? {
        val dm = view.resources.displayMetrics
        val density = dm.density
        val frameBottom = findImeNavBarFrameBottom(view, density)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fromWindowMetrics(view.context, density, frameBottom)?.let { return it }
        }
        val rootInsets = ViewCompat.getRootWindowInsets(view) ?: return frameBottom.takeIf { it > 0 }
        val nav = rootInsets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        val tappable = rootInsets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom
        val mandatory = rootInsets.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures()).bottom
        val cutout = rootInsets.getInsets(WindowInsetsCompat.Type.displayCutout()).bottom
        val windowHeight = view.rootView?.height?.takeIf { it > 0 } ?: dm.heightPixels
        return resolveBottom(
            navBottom = nav,
            tappableBottom = tappable,
            mandatoryGestureBottom = mandatory,
            cutoutBottom = cutout,
            imeFrameBottom = frameBottom,
            windowHeightPx = windowHeight,
            density = density,
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun bottomOf(metrics: WindowMetrics, density: Float = densityOf(metrics), imeFrameBottom: Int = 0): Int {
        val insets = metrics.windowInsets
        val nav = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        val tappable = insets.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()).bottom
        val mandatory = insets.getInsetsIgnoringVisibility(WindowInsets.Type.mandatorySystemGestures()).bottom
        val cutout = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout()).bottom
        return resolveBottom(
            navBottom = nav,
            tappableBottom = tappable,
            mandatoryGestureBottom = mandatory,
            cutoutBottom = cutout,
            imeFrameBottom = imeFrameBottom,
            windowHeightPx = metrics.bounds.height(),
            density = density,
        )
    }

    @VisibleForTesting
    internal fun resolveBottom(
        navBottom: Int,
        tappableBottom: Int,
        mandatoryGestureBottom: Int,
        cutoutBottom: Int,
        imeFrameBottom: Int,
        windowHeightPx: Int,
        density: Float,
    ): Int {
        val safeNav = navBottom.coerceAtLeast(0)
        val safeTappable = tappableBottom.coerceAtLeast(0)
        val safeMandatory = mandatoryGestureBottom.coerceAtLeast(0)
        val safeCutout = cutoutBottom.coerceAtLeast(0)
        val safeFrame = imeFrameBottom.coerceAtLeast(0)
        val visibleBar = maxOf(safeNav, safeTappable)

        // Khi người dùng bật "Ẩn chỉ báo toàn màn hình", navigationBars == 0 dù mandatorySystemGestures có thể vẫn > 0:
        // tuyệt đối không cộng mandatorySystemGestures để tránh tạo khoảng trống thừa dưới đáy.
        if (visibleBar == 0) {
            return maxOf(safeCutout, safeFrame)
        }

        val isTallWindow = density > 0f && (windowHeightPx / density) >= MIN_TALL_WINDOW_DP
        val gestureImeFloor = if (isTallWindow) (MIN_GESTURE_IME_BAR_DP * density).roundToInt() else 0
        return maxOf(visibleBar, safeMandatory, safeCutout, safeFrame, gestureImeFloor)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun densityOf(metrics: WindowMetrics): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) metrics.density else 0f

    // Context không gắn với cửa sổ nào có thể bị từ chối (UnsupportedOperationException...): khi đó dùng insets của view.
    @RequiresApi(Build.VERSION_CODES.R)
    private fun fromWindowMetrics(context: Context, density: Float, imeFrameBottom: Int): Int? = try {
        context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.let { metrics ->
            bottomOf(metrics, density = density, imeFrameBottom = imeFrameBottom)
        }
    } catch (_: RuntimeException) {
        null
    }

    /**
     * Đọc chiều cao thực của `NavigationBarFrame` (Android 13+ `config_imeDrawsImeNavBar`) nếu khung đó đang hiển thị
     * ngay trong `decorView` của cửa sổ IME và thực sự chứa nút/chỉ báo con đang hiện.
     */
    @VisibleForTesting
    internal fun findImeNavBarFrameBottom(view: View, density: Float): Int {
        val root = view.rootView as? ViewGroup ?: return 0
        val rootHeight = root.height
        if (root === view || rootHeight <= 0 || density <= 0f) return 0
        val maxFramePx = (MAX_NAV_FRAME_DP * density).roundToInt()
        return scanNavFrame(root, targetView = view, rootHeight = rootHeight, maxFramePx = maxFramePx, depth = 0)
    }

    private fun scanNavFrame(
        parent: ViewGroup,
        targetView: View,
        rootHeight: Int,
        maxFramePx: Int,
        depth: Int,
    ): Int {
        if (depth > 2) return 0
        var best = 0
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i) ?: continue
            if (child === targetView || child.visibility != View.VISIBLE || child.alpha <= 0f) continue
            if (isAncestorOf(child, targetView)) {
                if (child is ViewGroup) {
                    best = maxOf(best, scanNavFrame(child, targetView, rootHeight, maxFramePx, depth + 1))
                }
                continue
            }
            val className = child.javaClass.name
            val h = child.height
            val anchoredBottom = child.bottom >= rootHeight - 2
            if (isSystemImeNavBarClass(className) && anchoredBottom && h in 1..maxFramePx && hasVisibleContent(child)) {
                best = maxOf(best, h)
            } else if (child is ViewGroup && depth < 2) {
                best = maxOf(best, scanNavFrame(child, targetView, rootHeight, maxFramePx, depth + 1))
            }
        }
        return best
    }

    private fun isSystemImeNavBarClass(className: String): Boolean {
        val simple = className.substringAfterLast('.').substringAfterLast('$')
        if (simple == "NavigationBarFrame" || simple == "NavigationBarView") return true
        return simple.contains("NavigationBar", ignoreCase = true) &&
            (className.startsWith("android.inputmethodservice.") || className.contains("miui", ignoreCase = true))
    }

    private fun isAncestorOf(candidate: View, target: View): Boolean {
        var current = target.parent
        while (current is View) {
            if (current === candidate) return true
            current = current.parent
        }
        return false
    }

    private fun hasVisibleContent(view: View): Boolean {
        if (view.visibility != View.VISIBLE || view.alpha <= 0f || view.width <= 0 || view.height <= 0) return false
        if (view !is ViewGroup) return true
        if (view.childCount == 0) return false
        for (i in 0 until view.childCount) {
            val child = view.getChildAt(i) ?: continue
            if (hasVisibleContent(child)) return true
        }
        return false
    }
}
