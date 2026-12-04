package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Thuật toán làm mờ Stack Blur thuần Kotlin (Mario Klingemann): chạy đồng nhất từ Android 8 đến Android 15,
 * không dùng RenderScript (đã bị bỏ) và không thêm thư viện ngoài.
 */
object StackBlur {
    /**
     * Thu nhỏ ảnh tỉ lệ 1/4 khi [radius] > 0 rồi làm mờ trên mảng pixel: tốc độ ~2–5ms trên máy tầm trung
     * và vẫn mịn như Gaussian blur khi vẽ phóng lại với FILTER_BITMAP_FLAG.
     */
    fun blurBitmap(source: Bitmap, radius: Int): Bitmap {
        val r = radius.coerceIn(0, 25)
        if (r == 0 || source.width < 2 || source.height < 2) {
            // Luôn trả về bản sao ARGB_8888 tách biệt để không làm hỏng/recycle bitmap nguồn của caller.
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        var swSource: Bitmap? = null
        var small: Bitmap? = null
        var argb: Bitmap? = null
        try {
            // Trên Android 8+, Bitmap.Config.HARDWARE không truyền được vào createScaledBitmap (ném IllegalArgumentException).
            val workable = if (source.config == Bitmap.Config.HARDWARE || source.config == null) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { swSource = it }
            } else {
                source
            }
            val downW = max(2, (workable.width * DOWNSCALE).roundToInt())
            val downH = max(2, (workable.height * DOWNSCALE).roundToInt())
            val scaled = Bitmap.createScaledBitmap(workable, downW, downH, true).also { small = it }
            val target = if (scaled.config == Bitmap.Config.ARGB_8888) {
                scaled
            } else {
                scaled.copy(Bitmap.Config.ARGB_8888, true).also { argb = it }
            }
            val pixels = IntArray(target.width * target.height)
            target.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
            val scaledRadius = max(1, (r * DOWNSCALE * 1.4f).roundToInt())
            blurPixels(pixels, target.width, target.height, scaledRadius)
            val out = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
            out.setPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
            return out
        } finally {
            // Tuyệt đối không recycle source; createScaledBitmap có thể trả về chính bitmap đầu vào khi kích thước giữ nguyên.
            argb?.let { if (it !== source && it !== swSource && !it.isRecycled) it.recycle() }
            small?.let { if (it !== source && it !== swSource && !it.isRecycled) it.recycle() }
            swSource?.let { if (it !== source && !it.isRecycled) it.recycle() }
        }
    }

    /** Làm mờ tại chỗ trên mảng ARGB [pixels] kích thước [width]×[height]. */
    fun blurPixels(pixels: IntArray, width: Int, height: Int, radius: Int) {
        if (radius < 1 || width < 2 || height < 2 || pixels.size < width * height) return
        // Giới hạn bán kính tối đa 254 để tránh tràn số nguyên khi tính divsum và cấp phát mảng dv.
        val safeRadius = radius.coerceAtMost(254)
        val wm = width - 1
        val hm = height - 1
        val wh = width * height
        val div = safeRadius + safeRadius + 1
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(width, height))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum) { it / divsum }

        val stack = Array(div) { IntArray(3) }
        val r1 = safeRadius + 1

        var yw = 0
        var yi = 0
        for (y in 0 until height) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            for (i in -safeRadius..safeRadius) {
                val p = pixels[yi + min(wm, max(i, 0))]
                val sir = stack[i + safeRadius]
                sir[0] = (p and 0xFF0000) shr 16
                sir[1] = (p and 0x00FF00) shr 8
                sir[2] = p and 0x0000FF
                val rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
            }
            var stackpointer = safeRadius
            for (x in 0 until width) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - safeRadius + div
                var sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) vmin[x] = min(x + safeRadius + 1, wm)
                val p = pixels[yw + vmin[x]]
                sir[0] = (p and 0xFF0000) shr 16
                sir[1] = (p and 0x00FF00) shr 8
                sir[2] = p and 0x0000FF
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi++
            }
            yw += width
        }

        for (x in 0 until width) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            var yp = -safeRadius * width
            for (i in -safeRadius..safeRadius) {
                yi = max(0, yp) + x
                val sir = stack[i + safeRadius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                val rbs = r1 - abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) yp += width
            }
            yi = x
            var stackpointer = safeRadius
            for (y in 0 until height) {
                pixels[yi] = (0xFF000000.toInt() and pixels[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - safeRadius + div
                var sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (x == 0) vmin[y] = min(y + r1, hm) * width
                val p = x + vmin[y]
                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi += width
            }
        }
    }

    private const val DOWNSCALE = 0.25f
}
