package vn.projectb.keyboard.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.PriorityQueue
import kotlin.math.roundToInt

/**
 * Chuyển đổi WebP động (`RIFF...WEBP` có `VP8X` + `ANIM` + `ANMF`) sang `GIF89a` lặp vô hạn ngay trên thiết bị.
 * Giải quyết việc Messenger hạ WebP động thành JPEG tĩnh và Telegram nhận WebP động thành sticker tĩnh qua `commitContent`.
 */
internal object AnimatedWebpToGifConverter {
    private const val MAX_INPUT_BYTES = 12L * 1024 * 1024
    private const val MAX_CANVAS_SIDE = 2048
    private const val MAX_GIF_DIMENSION = 320
    private const val MAX_FRAMES = 60
    private const val ALPHA_CUTOFF = 128
    private const val DEFAULT_DELAY_MS = 100
    private const val HIST_SIZE = 32_768 // 5-5-5 bit RGB
    private const val LZW_MIN_CODE_SIZE = 8
    private const val LZW_CLEAR = 256
    private const val LZW_EOI = 257
    private const val LZW_MAX_TABLE = 4096
    private const val LZW_HASH_SIZE = 8192
    private const val LZW_HASH_MASK = LZW_HASH_SIZE - 1

    private const val VP8X_ANIM_FLAG = 0x02
    private const val VP8X_ALPHA_FLAG = 0x10

    internal data class WebpFrameChunk(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val durationMs: Int,
        val doNotBlend: Boolean,
        val disposeToBackground: Boolean,
        val singleFrameWebp: ByteArray,
    )

    internal data class ParsedAnimatedWebp(
        val canvasWidth: Int,
        val canvasHeight: Int,
        val hasAlpha: Boolean,
        val backgroundArgb: Int,
        val loopCount: Int,
        val frames: List<WebpFrameChunk>,
    )

    private class ComposedFrame(val argb: IntArray, val durationMs: Int)

    /** Đọc [webpFile], ghép các khung `ANMF` theo đúng alpha/disposal/duration và ghi `GIF89a` ra [targetGif]. */
    fun convert(webpFile: File, targetGif: File, maxDimension: Int = MAX_GIF_DIMENSION): Boolean {
        if (!webpFile.isFile) return false
        val len = webpFile.length()
        if (len < 32L || len > MAX_INPUT_BYTES) return false
        val bytes = try {
            webpFile.readBytes()
        } catch (_: IOException) {
            return false
        }
        val parsed = parseAnimatedWebp(bytes) ?: return false
        if (parsed.frames.size < 2) return false

        val srcW = parsed.canvasWidth
        val srcH = parsed.canvasHeight
        val longest = maxOf(srcW, srcH)
        val scale = if (longest > maxDimension) maxDimension.toFloat() / longest else 1f
        val outW = (srcW * scale).roundToInt().coerceIn(1, maxDimension)
        val outH = (srcH * scale).roundToInt().coerceIn(1, maxDimension)

        val composed = composeFrames(parsed, outW, outH) ?: return false
        if (composed.size < 2) return false

        val anyTransparent = parsed.hasAlpha && composed.any { frame ->
            frame.argb.any { px -> (px ushr 24) < ALPHA_CUTOFF }
        }
        val palette = buildMedianCutPalette(composed, reserveTransparent = anyTransparent)
        return try {
            BufferedOutputStream(targetGif.outputStream(), 16 * 1024).use { out ->
                encodeGif89a(
                    out = out,
                    width = outW,
                    height = outH,
                    loopCount = parsed.loopCount,
                    palette = palette,
                    hasTransparency = anyTransparent,
                    frames = composed,
                )
            }
            targetGif.isFile && targetGif.length() > 14L
        } catch (_: IOException) {
            false
        }
    }

    /** Phân tích container WebP động thành danh sách khung đơn hợp lệ có thể giải mã trực tiếp bằng `BitmapFactory`. */
    internal fun parseAnimatedWebp(bytes: ByteArray): ParsedAnimatedWebp? {
        if (bytes.size < 32) return null
        if (!matchFourCc(bytes, 0, 'R', 'I', 'F', 'F')) return null
        if (!matchFourCc(bytes, 8, 'W', 'E', 'B', 'P')) return null
        val riffLimit = minOf(bytes.size.toLong(), 8L + u32le(bytes, 4)).toInt()
        if (riffLimit < 20) return null

        var canvasWidth = 0
        var canvasHeight = 0
        var hasAnimFlag = false
        var hasAlpha = false
        var backgroundArgb = Color.TRANSPARENT
        var loopCount = 0
        val frames = ArrayList<WebpFrameChunk>()

        var offset = 12
        while (offset + 8 <= riffLimit) {
            val chunkSizeLong = u32le(bytes, offset + 4)
            val dataStart = offset + 8
            if (chunkSizeLong > (riffLimit - dataStart).toLong()) break
            val chunkSize = chunkSizeLong.toInt()
            val nextOffset = dataStart + chunkSize + (chunkSize and 1)

            when {
                matchFourCc(bytes, offset, 'V', 'P', '8', 'X') && chunkSize >= 10 -> {
                    val flags = u32le(bytes, dataStart).toInt()
                    hasAnimFlag = (flags and VP8X_ANIM_FLAG) != 0
                    hasAlpha = (flags and VP8X_ALPHA_FLAG) != 0
                    canvasWidth = u24le(bytes, dataStart + 4) + 1
                    canvasHeight = u24le(bytes, dataStart + 7) + 1
                }
                matchFourCc(bytes, offset, 'A', 'N', 'I', 'M') && chunkSize >= 6 -> {
                    // Theo đặc tả WebP, màu nền ANIM lưu theo thứ tự byte [B, G, R, A].
                    val b = bytes[dataStart].toInt() and 0xFF
                    val g = bytes[dataStart + 1].toInt() and 0xFF
                    val r = bytes[dataStart + 2].toInt() and 0xFF
                    val a = bytes[dataStart + 3].toInt() and 0xFF
                    backgroundArgb = (a shl 24) or (r shl 16) or (g shl 8) or b
                    loopCount = u16le(bytes, dataStart + 4)
                }
                matchFourCc(bytes, offset, 'A', 'N', 'M', 'F') && chunkSize > 16 -> {
                    val frameX = u24le(bytes, dataStart) * 2
                    val frameY = u24le(bytes, dataStart + 3) * 2
                    val frameW = u24le(bytes, dataStart + 6) + 1
                    val frameH = u24le(bytes, dataStart + 9) + 1
                    val durationMs = u24le(bytes, dataStart + 12)
                    val flags = bytes[dataStart + 15].toInt() and 0xFF
                    val dispose = (flags and 0x01) != 0
                    val doNotBlend = (flags and 0x02) != 0
                    if (frameW in 1..MAX_CANVAS_SIDE && frameH in 1..MAX_CANVAS_SIDE) {
                        val wrapped = extractSingleFrameWebp(
                            bytes = bytes,
                            subStart = dataStart + 16,
                            subEnd = dataStart + chunkSize,
                            frameW = frameW,
                            frameH = frameH,
                        )
                        if (wrapped != null) {
                            frames.add(
                                WebpFrameChunk(
                                    x = frameX,
                                    y = frameY,
                                    width = frameW,
                                    height = frameH,
                                    durationMs = if (durationMs > 0) durationMs else DEFAULT_DELAY_MS,
                                    doNotBlend = doNotBlend,
                                    disposeToBackground = dispose,
                                    singleFrameWebp = wrapped,
                                ),
                            )
                        }
                    }
                }
            }

            if (nextOffset <= offset) break
            offset = nextOffset
        }

        if (!hasAnimFlag || canvasWidth !in 1..MAX_CANVAS_SIDE || canvasHeight !in 1..MAX_CANVAS_SIDE) {
            return null
        }
        if (frames.size < 2) return null

        // Giới hạn tối đa MAX_FRAMES để tránh chiếm RAM quá lớn trong tiến trình IME.
        val limited = if (frames.size <= MAX_FRAMES) {
            frames
        } else {
            val step = frames.size.toDouble() / MAX_FRAMES
            List(MAX_FRAMES) { i ->
                val srcIdx = (i * step).toInt().coerceIn(0, frames.lastIndex)
                val nextIdx = ((i + 1) * step).toInt().coerceIn(srcIdx + 1, frames.size)
                var mergedDelay = 0
                for (k in srcIdx until nextIdx) mergedDelay += frames[k].durationMs
                frames[srcIdx].copy(durationMs = mergedDelay.coerceAtLeast(20))
            }
        }

        return ParsedAnimatedWebp(
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            hasAlpha = hasAlpha,
            backgroundArgb = backgroundArgb,
            loopCount = loopCount,
            frames = limited,
        )
    }

    private fun extractSingleFrameWebp(
        bytes: ByteArray,
        subStart: Int,
        subEnd: Int,
        frameW: Int,
        frameH: Int,
    ): ByteArray? {
        var alphStart = -1
        var alphTotal = 0
        var imgStart = -1
        var imgTotal = 0

        var p = subStart
        while (p + 8 <= subEnd) {
            val sizeLong = u32le(bytes, p + 4)
            if (sizeLong > (subEnd - (p + 8)).toLong()) break
            val size = sizeLong.toInt()
            val rawTotal = 8 + size
            val paddedTotal = rawTotal + (size and 1)
            when {
                matchFourCc(bytes, p, 'A', 'L', 'P', 'H') && alphStart < 0 -> {
                    alphStart = p
                    alphTotal = rawTotal
                }
                (matchFourCc(bytes, p, 'V', 'P', '8', ' ') || matchFourCc(bytes, p, 'V', 'P', '8', 'L')) && imgStart < 0 -> {
                    imgStart = p
                    imgTotal = rawTotal
                }
            }
            p += paddedTotal
        }
        if (imgStart < 0) return null

        val hasAlph = alphStart >= 0
        val alphPad = if (hasAlph && (alphTotal and 1) != 0) 1 else 0
        val imgPad = if ((imgTotal and 1) != 0) 1 else 0
        val vp8xLen = if (hasAlph) 18 else 0
        val riffPayload = 4 + vp8xLen + alphTotal + alphPad + imgTotal + imgPad

        val out = ByteArrayOutputStream(8 + riffPayload)
        out.write('R'.code); out.write('I'.code); out.write('F'.code); out.write('F'.code)
        writeU32le(out, riffPayload)
        out.write('W'.code); out.write('E'.code); out.write('B'.code); out.write('P'.code)
        if (hasAlph) {
            out.write('V'.code); out.write('P'.code); out.write('8'.code); out.write('X'.code)
            writeU32le(out, 10)
            writeU32le(out, VP8X_ALPHA_FLAG)
            writeU24le(out, frameW - 1)
            writeU24le(out, frameH - 1)
            out.write(bytes, alphStart, alphTotal)
            if (alphPad == 1) out.write(0)
        }
        out.write(bytes, imgStart, imgTotal)
        if (imgPad == 1) out.write(0)
        return out.toByteArray()
    }

    private fun composeFrames(parsed: ParsedAnimatedWebp, outW: Int, outH: Int): List<ComposedFrame>? {
        val canvasBitmap = Bitmap.createBitmap(parsed.canvasWidth, parsed.canvasHeight, Bitmap.Config.ARGB_8888)
        val clearColor = if (parsed.hasAlpha) Color.TRANSPARENT else parsed.backgroundArgb
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(clearColor, PorterDuff.Mode.SRC)

        val blendPaint = Paint().apply { isFilterBitmap = false }
        val replacePaint = Paint().apply {
            isFilterBitmap = false
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        val clearPaint = Paint().apply {
            color = clearColor
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val needScale = outW != parsed.canvasWidth || outH != parsed.canvasHeight
        val results = ArrayList<ComposedFrame>(parsed.frames.size)

        try {
            for (frame in parsed.frames) {
                val decoded = BitmapFactory.decodeByteArray(
                    frame.singleFrameWebp,
                    0,
                    frame.singleFrameWebp.size,
                    decodeOpts,
                ) ?: return null
                try {
                    canvas.drawBitmap(
                        decoded,
                        frame.x.toFloat(),
                        frame.y.toFloat(),
                        if (frame.doNotBlend) replacePaint else blendPaint,
                    )
                } finally {
                    decoded.recycle()
                }

                val pixels = IntArray(outW * outH)
                if (needScale) {
                    val scaled = Bitmap.createScaledBitmap(canvasBitmap, outW, outH, true)
                    try {
                        scaled.getPixels(pixels, 0, outW, 0, 0, outW, outH)
                    } finally {
                        if (scaled !== canvasBitmap) scaled.recycle()
                    }
                } else {
                    canvasBitmap.getPixels(pixels, 0, outW, 0, 0, outW, outH)
                }
                results.add(ComposedFrame(pixels, frame.durationMs))

                if (frame.disposeToBackground) {
                    canvas.drawRect(
                        frame.x.toFloat(),
                        frame.y.toFloat(),
                        (frame.x + frame.width).toFloat(),
                        (frame.y + frame.height).toFloat(),
                        clearPaint,
                    )
                }
            }
            return results
        } finally {
            canvasBitmap.recycle()
        }
    }

    /**
     * Lượng tử hoá màu Median-Cut trên histogram 5-5-5 bit (`32,768` ô) cho toàn bộ chuỗi khung.
     * Khi [reserveTransparent] = true, ô `0` được dành làm chỉ số trong suốt (RGB trắng để bộ chuyển GIF→MP4 giữ nét viền đen).
     */
    private class Palette(
        val rgb: IntArray, // 256 phần tử dạng 0xRRGGBB
        val startIndex: Int,
        val activeCount: Int,
    ) {
        private val cache = IntArray(HIST_SIZE) { -1 }

        fun nearestOpaqueIndex(r: Int, g: Int, b: Int): Int {
            val key = ((r and 0xF8) shl 7) or ((g and 0xF8) shl 2) or (b ushr 3)
            val cached = cache[key]
            if (cached >= 0) return cached
            var bestIdx = startIndex
            var bestDist = Int.MAX_VALUE
            val end = startIndex + activeCount
            for (i in startIndex until end) {
                val c = rgb[i]
                val dr = r - ((c ushr 16) and 0xFF)
                val dg = g - ((c ushr 8) and 0xFF)
                val db = b - (c and 0xFF)
                val dist = dr * dr + dg * dg + db * db
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                    if (dist == 0) break
                }
            }
            cache[key] = bestIdx
            return bestIdx
        }
    }

    private class ColorBox(
        val keys: IntArray,
        val counts: IntArray,
        val from: Int,
        val to: Int,
    ) {
        val totalPixels: Long
        val longestChannel: Int
        val span: Int
        val priority: Long

        init {
            var minR = 31; var maxR = 0
            var minG = 31; var maxG = 0
            var minB = 31; var maxB = 0
            var sum = 0L
            for (i in from until to) {
                val k = keys[i]
                val r = (k ushr 10) and 31
                val g = (k ushr 5) and 31
                val b = k and 31
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (g < minG) minG = g
                if (g > maxG) maxG = g
                if (b < minB) minB = b
                if (b > maxB) maxB = b
                sum += counts[k]
            }
            totalPixels = sum
            val dr = maxR - minR
            val dg = maxG - minG
            val db = maxB - minB
            longestChannel = when {
                dg >= dr && dg >= db -> 1
                dr >= db -> 0
                else -> 2
            }
            span = maxOf(dr, dg, db)
            priority = if (to - from <= 1 || span == 0) 0L else sum * span.toLong()
        }

        fun split(): Pair<ColorBox, ColorBox>? {
            val count = to - from
            if (count <= 1 || span == 0) return null
            // Counting-sort 32 mức (5 bit) theo kênh rộng nhất: O(count), không cấp phát Comparator.
            val bucketSizes = IntArray(32)
            for (i in from until to) {
                bucketSizes[channelOf(keys[i], longestChannel)]++
            }
            val starts = IntArray(32)
            var acc = 0
            for (v in 0 until 32) {
                starts[v] = acc
                acc += bucketSizes[v]
            }
            val tmp = IntArray(count)
            for (i in from until to) {
                val k = keys[i]
                val c = channelOf(k, longestChannel)
                tmp[starts[c]++] = k
            }
            System.arraycopy(tmp, 0, keys, from, count)

            val half = totalPixels / 2L
            var running = 0L
            var splitAt = from + 1
            for (i in from until to - 1) {
                running += counts[keys[i]]
                splitAt = i + 1
                if (running >= half) break
            }
            return ColorBox(keys, counts, from, splitAt) to ColorBox(keys, counts, splitAt, to)
        }

        fun averageRgb(): Int {
            var sr = 0L; var sg = 0L; var sb = 0L; var w = 0L
            for (i in from until to) {
                val k = keys[i]
                val c = counts[k].toLong()
                val r5 = (k ushr 10) and 31
                val g5 = (k ushr 5) and 31
                val b5 = k and 31
                // Mở rộng 5 bit -> 8 bit chuẩn ((v << 3) | (v >> 2)) để giữ trắng thuần 255.
                sr += ((r5 shl 3) or (r5 ushr 2)) * c
                sg += ((g5 shl 3) or (g5 ushr 2)) * c
                sb += ((b5 shl 3) or (b5 ushr 2)) * c
                w += c
            }
            if (w == 0L) return 0
            val r = (sr / w).toInt().coerceIn(0, 255)
            val g = (sg / w).toInt().coerceIn(0, 255)
            val b = (sb / w).toInt().coerceIn(0, 255)
            return (r shl 16) or (g shl 8) or b
        }

        private fun channelOf(key: Int, ch: Int): Int = when (ch) {
            0 -> (key ushr 10) and 31
            1 -> (key ushr 5) and 31
            else -> key and 31
        }
    }

    private fun buildMedianCutPalette(frames: List<ComposedFrame>, reserveTransparent: Boolean): Palette {
        val counts = IntArray(HIST_SIZE)
        var nonEmpty = 0
        for (frame in frames) {
            val px = frame.argb
            for (i in px.indices) {
                val c = px[i]
                if ((c ushr 24) < ALPHA_CUTOFF && reserveTransparent) continue
                val key = ((c and 0x00F80000) ushr 9) or ((c and 0x0000F800) ushr 6) or ((c and 0x000000F8) ushr 3)
                if (counts[key] == 0) nonEmpty++
                counts[key]++
            }
        }
        val startIndex = if (reserveTransparent) 1 else 0
        val maxColors = 256 - startIndex
        val rgb = IntArray(256)
        if (reserveTransparent) {
            rgb[0] = 0xFFFFFF
        }
        if (nonEmpty == 0) {
            rgb[startIndex] = 0xFFFFFF
            return Palette(rgb, startIndex, 1)
        }

        val keys = IntArray(nonEmpty)
        var idx = 0
        for (k in 0 until HIST_SIZE) {
            if (counts[k] > 0) keys[idx++] = k
        }

        if (nonEmpty <= maxColors) {
            for (i in 0 until nonEmpty) {
                val k = keys[i]
                val r5 = (k ushr 10) and 31
                val g5 = (k ushr 5) and 31
                val b5 = k and 31
                val r = (r5 shl 3) or (r5 ushr 2)
                val g = (g5 shl 3) or (g5 ushr 2)
                val b = (b5 shl 3) or (b5 ushr 2)
                rgb[startIndex + i] = (r shl 16) or (g shl 8) or b
            }
            return Palette(rgb, startIndex, nonEmpty)
        }

        val queue = PriorityQueue<ColorBox>(maxColors, compareByDescending { it.priority })
        queue.add(ColorBox(keys, counts, 0, nonEmpty))
        while (queue.size < maxColors) {
            val top = queue.peek() ?: break
            if (top.priority <= 0L) break
            queue.poll()
            val pair = top.split()
            if (pair == null) {
                queue.add(top)
                break
            }
            queue.add(pair.first)
            queue.add(pair.second)
        }

        var written = 0
        for (box in queue) {
            if (written >= maxColors) break
            rgb[startIndex + written] = box.averageRgb()
            written++
        }
        return Palette(rgb, startIndex, written.coerceAtLeast(1))
    }

    private fun encodeGif89a(
        out: OutputStream,
        width: Int,
        height: Int,
        loopCount: Int,
        palette: Palette,
        hasTransparency: Boolean,
        frames: List<ComposedFrame>,
    ) {
        // Header GIF89a
        out.write('G'.code); out.write('I'.code); out.write('F'.code)
        out.write('8'.code); out.write('9'.code); out.write('a'.code)

        // Logical Screen Descriptor: Global Color Table 256 màu (0xF7).
        writeU16le(out, width)
        writeU16le(out, height)
        out.write(0xF7)
        out.write(0) // bgColorIndex
        out.write(0) // pixelAspectRatio

        // Global Color Table (256 × 3 byte)
        for (i in 0 until 256) {
            val c = palette.rgb[i]
            out.write((c ushr 16) and 0xFF)
            out.write((c ushr 8) and 0xFF)
            out.write(c and 0xFF)
        }

        // NETSCAPE2.0 Application Extension (lặp vô hạn khi loopCount == 0).
        out.write(0x21); out.write(0xFF); out.write(0x0B)
        out.write(byteArrayOf('N'.code.toByte(), 'E'.code.toByte(), 'T'.code.toByte(), 'S'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(), '2'.code.toByte(), '.'.code.toByte(), '0'.code.toByte()))
        out.write(0x03); out.write(0x01)
        writeU16le(out, loopCount.coerceIn(0, 65535))
        out.write(0x00)

        val indices = ByteArray(width * height)
        val lzw = GifLzwEncoder(out)
        val gcePacked = if (hasTransparency) 0x09 else 0x04

        for (frame in frames) {
            val argb = frame.argb
            for (i in argb.indices) {
                val c = argb[i]
                if (hasTransparency && (c ushr 24) < ALPHA_CUTOFF) {
                    indices[i] = 0
                } else {
                    val r = (c ushr 16) and 0xFF
                    val g = (c ushr 8) and 0xFF
                    val b = c and 0xFF
                    indices[i] = palette.nearestOpaqueIndex(r, g, b).toByte()
                }
            }

            // Graphic Control Extension (delay >= 2 cs = 20ms để Messenger/Telegram không tự ép về 100ms).
            val delayCs = (frame.durationMs / 10.0).roundToInt().coerceIn(2, 65535)
            out.write(0x21); out.write(0xF9); out.write(0x04)
            out.write(gcePacked)
            writeU16le(out, delayCs)
            out.write(0x00) // transparentColorIndex = 0
            out.write(0x00)

            // Image Descriptor
            out.write(0x2C)
            writeU16le(out, 0)
            writeU16le(out, 0)
            writeU16le(out, width)
            writeU16le(out, height)
            out.write(0x00)

            lzw.encode(indices)
        }

        // Trailer GIF
        out.write(0x3B)
    }

    /** Bộ nén LZW chuẩn GIF89a (8-bit minCodeSize, mở rộng 9→12 bit, bảng băm đánh dấu thế hệ reset O(1)). */
    private class GifLzwEncoder(private val out: OutputStream) {
        private val hashKeys = IntArray(LZW_HASH_SIZE)
        private val hashCodes = IntArray(LZW_HASH_SIZE)
        private val hashStamps = IntArray(LZW_HASH_SIZE)
        private val block = ByteArray(255)
        private var stamp = 0
        private var blockLen = 0
        private var bitBuf = 0
        private var bitCount = 0

        fun encode(pixels: ByteArray) {
            out.write(LZW_MIN_CODE_SIZE)
            blockLen = 0
            bitBuf = 0
            bitCount = 0
            resetTable()

            var codeSize = LZW_MIN_CODE_SIZE + 1
            var nextCode = LZW_EOI + 1
            emitCode(LZW_CLEAR, codeSize)

            if (pixels.isNotEmpty()) {
                var prefix = pixels[0].toInt() and 0xFF
                for (i in 1 until pixels.size) {
                    val k = pixels[i].toInt() and 0xFF
                    val combined = (prefix shl 8) or k
                    var slot = ((combined * 2654435761L).toInt() ushr 19) and LZW_HASH_MASK
                    var found = -1
                    while (hashStamps[slot] == stamp) {
                        if (hashKeys[slot] == combined) {
                            found = hashCodes[slot]
                            break
                        }
                        slot = (slot + 1) and LZW_HASH_MASK
                    }
                    if (found >= 0) {
                        prefix = found
                    } else {
                        emitCode(prefix, codeSize)
                        if (nextCode < LZW_MAX_TABLE) {
                            if (nextCode == (1 shl codeSize) && codeSize < 12) {
                                codeSize++
                            }
                            hashStamps[slot] = stamp
                            hashKeys[slot] = combined
                            hashCodes[slot] = nextCode++
                        } else {
                            emitCode(LZW_CLEAR, codeSize)
                            resetTable()
                            codeSize = LZW_MIN_CODE_SIZE + 1
                            nextCode = LZW_EOI + 1
                        }
                        prefix = k
                    }
                }
                emitCode(prefix, codeSize)
            }

            emitCode(LZW_EOI, codeSize)
            if (bitCount > 0) {
                writeBlockByte(bitBuf and 0xFF)
            }
            flushBlock()
            out.write(0x00)
        }

        private fun resetTable() {
            stamp++
            if (stamp == 0) {
                hashStamps.fill(0)
                stamp = 1
            }
        }

        private fun emitCode(code: Int, bits: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                writeBlockByte(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        private fun writeBlockByte(b: Int) {
            block[blockLen++] = b.toByte()
            if (blockLen == 255) flushBlock()
        }

        private fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(block, 0, blockLen)
                blockLen = 0
            }
        }
    }

    private fun matchFourCc(b: ByteArray, off: Int, c0: Char, c1: Char, c2: Char, c3: Char): Boolean =
        off + 4 <= b.size &&
            b[off] == c0.code.toByte() &&
            b[off + 1] == c1.code.toByte() &&
            b[off + 2] == c2.code.toByte() &&
            b[off + 3] == c3.code.toByte()

    private fun u16le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u24le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16)

    private fun u32le(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFFL) or
            ((b[off + 1].toLong() and 0xFFL) shl 8) or
            ((b[off + 2].toLong() and 0xFFL) shl 16) or
            ((b[off + 3].toLong() and 0xFFL) shl 24)

    private fun writeU16le(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private fun writeU24le(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
    }

    private fun writeU32le(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }
}
