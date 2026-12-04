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
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val downW = max(2, (source.width * DOWNSCALE).roundToInt())
        val downH = max(2, (source.height * DOWNSCALE).roundToInt())
        val small = Bitmap.createScaledBitmap(source, downW, downH, true)
        val argb = if (small.config == Bitmap.Config.ARGB_8888) small else {
            small.copy(Bitmap.Config.ARGB_8888, true).also { small.recycle() }
        }
        val pixels = IntArray(argb.width * argb.height)
        argb.getPixels(pixels, 0, argb.width, 0, 0, argb.width, argb.height)
        val scaledRadius = max(1, (r * DOWNSCALE * 1.4f).roundToInt())
        blurPixels(pixels, argb.width, argb.height, scaledRadius)
        val out = Bitmap.createBitmap(argb.width, argb.height, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, argb.width, 0, 0, argb.width, argb.height)
        if (argb !== source) argb.recycle()
        return out
    }

    /** Làm mờ tại chỗ trên mảng ARGB [pixels] kích thước [width]×[height]. */
    fun blurPixels(pixels: IntArray, width: Int, height: Int, radius: Int) {
        if (radius < 1 || width < 2 || height < 2 || pixels.size < width * height) return
        val wm = width - 1
        val hm = height - 1
        val wh = width * height
        val div = radius + radius + 1
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(width, height))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum) { it / divsum }

        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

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
            for (i in -radius..radius) {
                val p = pixels[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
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
            var stackpointer = radius
            for (x in 0 until width) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
                var sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) vmin[x] = min(x + radius + 1, wm)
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
            var yp = -radius * width
            for (i in -radius..radius) {
                yi = max(0, yp) + x
                val sir = stack[i + radius]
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
            var stackpointer = radius
            for (y in 0 until height) {
                pixels[yi] = (0xFF000000.toInt() and pixels[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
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
