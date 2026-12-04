package vn.projectb.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Chuẩn hoá ảnh nền cho theme: xoay EXIF, cắt theo khung bàn phím, thu ngang tối đa 1280px, nén WebP 85. */
object ThemeImageCodec {
    const val MAX_WIDTH_PX = 1280
    private const val WEBP_QUALITY = 85
    private const val MAX_SOURCE_BYTES = 25 * 1024 * 1024

    /** Giải mã ảnh từ URI (Photo Picker) thành bitmap đã xoay EXIF để hiển thị trong hộp cắt ảnh. */
    fun decodePreviewBitmap(resolver: ContentResolver, uri: Uri, maxSide: Int = MAX_WIDTH_PX): Bitmap? {
        val bytes = readBounded(resolver, uri) ?: return null
        return decodeScaled(bytes, maxSide)
    }

    /** Cắt [bitmap] theo [crop] chuẩn hoá, thu bề ngang tối đa [MAX_WIDTH_PX] và nén thành WebP. */
    fun cropAndEncodeWebp(bitmap: Bitmap, crop: NormalizedRect): ByteArray? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        if (!crop.left.isFinite() || !crop.top.isFinite() || !crop.right.isFinite() || !crop.bottom.isFinite()) {
            return null
        }
        val x = (crop.left * bitmap.width).roundToInt().coerceIn(0, max(0, bitmap.width - 1))
        val y = (crop.top * bitmap.height).roundToInt().coerceIn(0, max(0, bitmap.height - 1))
        val w = ((crop.right - crop.left) * bitmap.width).roundToInt().coerceIn(1, bitmap.width - x)
        val h = ((crop.bottom - crop.top) * bitmap.height).roundToInt().coerceIn(1, bitmap.height - y)
        val cropped = Bitmap.createBitmap(bitmap, x, y, w, h)
        try {
            val scaled = scaleToMaxWidth(cropped, MAX_WIDTH_PX)
            try {
                return compressWebp(scaled)
            } finally {
                if (scaled !== cropped) scaled.recycle()
            }
        } finally {
            if (cropped !== bitmap) cropped.recycle()
        }
    }

    /** Giải mã byte ảnh từ `.kbtheme` (kể cả khung hình đầu của GIF/WebP động), chuẩn hoá về WebP 1280px. */
    fun encodeBackgroundWebp(bytes: ByteArray, crop: NormalizedRect? = null): ByteArray? {
        val decoded = decodeScaled(bytes, MAX_WIDTH_PX * 2) ?: return null
        try {
            return if (crop != null) {
                cropAndEncodeWebp(decoded, crop)
            } else {
                val scaled = scaleToMaxWidth(decoded, MAX_WIDTH_PX)
                try {
                    compressWebp(scaled)
                } finally {
                    if (scaled !== decoded) scaled.recycle()
                }
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun readBounded(resolver: ContentResolver, uri: Uri): ByteArray? {
        val input = try {
            resolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: return null
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = try {
                    stream.read(buf)
                } catch (_: IOException) {
                    return null
                }
                if (n < 0) break
                total += n
                if (total > MAX_SOURCE_BYTES) return null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    private fun decodeScaled(bytes: ByteArray, maxSide: Int): Bitmap? {
        if (maxSide <= 0) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val matrix = exifMatrix(bytes) ?: return decoded
        val rotated = try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        } catch (t: Throwable) {
            decoded.recycle()
            throw t
        }
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun scaleToMaxWidth(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val scale = maxWidth.toFloat() / bitmap.width
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, targetH, true)
    }

    private fun compressWebp(bitmap: Bitmap): ByteArray? {
        val out = ByteArrayOutputStream()
        val ok = bitmap.compress(webpFormat(), WEBP_QUALITY, out)
        return if (ok && out.size() > 0) out.toByteArray() else null
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    private fun exifMatrix(bytes: ByteArray): Matrix? = try {
        val orientation = ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
                else -> return null
            }
        }
    // ExifInterface có thể ném RuntimeException/IllegalArgumentException với dữ liệu EXIF lỗi từ ảnh ngoài.
    } catch (_: Exception) {
        null
    }
}
