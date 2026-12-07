package vn.projectb.keyboard.media

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.network.DownloadResult
import vn.projectb.network.FileVerifier
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteGifItem

/** Gửi sticker/GIF vào ô nhập (spec §4.2 & M6 §1.3): commitContent qua FileProvider, không được thì mở bảng chia sẻ. */
class MediaSender(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {
    sealed interface Prepared {
        data class Commit(
            val uri: Uri,
            val mime: String,
            val fallbackShare: Share = Share(uri, mime),
        ) : Prepared

        data class Share(val uri: Uri, val mime: String) : Prepared

        data object Missing : Prepared
    }

    // applicationContext: lớp này sống cùng service nhưng không được giữ service lại sau onDestroy.
    private val app = context.applicationContext
    private val authority = "${app.packageName}.media"
    private val sendDir = File(app.cacheDir, "send")
    // Khoá theo 64 dải cố định để nhiều lần chạm cùng một mục online không tải trùng vào cùng tệp đích.
    private val downloadLocks = Array(DOWNLOAD_LOCK_STRIPES) { Mutex() }

    private fun lockFor(cacheKey: String): Mutex =
        downloadLocks[(cacheKey.hashCode() and Int.MAX_VALUE) % downloadLocks.size]

    /** Đọc/đổi file ngoài luồng chính. */
    suspend fun prepare(item: MediaItem, file: File, accepted: List<String>): Prepared = withContext(io) {
        if (!file.isFile) return@withContext Prepared.Missing
        try {
            val key = safeCacheKey(item.sha256 ?: item.id.toString())
            when (val plan = MediaSendPlan.choose(item.mime, item.kind, accepted)) {
                SendPlan.Share -> {
                    if (item.kind == MediaKind.GIF && item.mime.equals("image/webp", ignoreCase = true)) {
                        val gifFile = toAnimatedGif(file, key)
                        if (gifFile != null) return@withContext Prepared.Share(uriOf(gifFile), MediaSendPlan.GIF)
                    }
                    shareOf(item, file)
                }
                is SendPlan.Commit -> {
                    val fallback = shareOf(item, file)
                    when {
                        plan.convertToGif -> {
                            val gifFile = toAnimatedGif(file, key)
                            if (gifFile != null) {
                                val gifUri = uriOf(gifFile)
                                Prepared.Commit(gifUri, MediaSendPlan.GIF, fallbackShare = Prepared.Share(gifUri, MediaSendPlan.GIF))
                            } else if (accepted.any { MediaSendPlan.matches(it, item.mime) }) {
                                Prepared.Commit(uriOf(file), item.mime, fallbackShare = fallback)
                            } else {
                                fallback
                            }
                        }
                        plan.fitSquare512 -> {
                            val sendFile = toSquare512Webp(file, key) ?: return@withContext Prepared.Missing
                            Prepared.Commit(uriOf(sendFile), plan.mime, fallbackShare = fallback)
                        }
                        plan.convertToPng -> {
                            val sendFile = toPng(file, key) ?: return@withContext Prepared.Missing
                            Prepared.Commit(uriOf(sendFile), plan.mime, fallbackShare = fallback)
                        }
                        else -> Prepared.Commit(uriOf(file), plan.mime, fallbackShare = fallback)
                    }
                }
            }
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "File nằm ngoài thư mục FileProvider: ${file.name}", e)
            Prepared.Missing
        } catch (e: IOException) {
            Log.w(TAG, "Không đọc được file khi chuẩn bị gửi: ${file.name}", e)
            Prepared.Missing
        }
    }

    /** Tải mục online (chưa lưu offline) về `cache/send/` rồi chuẩn bị gửi ngoài luồng chính. */
    suspend fun prepareOnline(
        item: MediaItem,
        baseUrl: String,
        client: KeyboardApiClient,
        accepted: List<String>,
    ): Prepared = withContext(io) {
        val fullUrl = item.fullUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext Prepared.Missing
        val key = safeCacheKey(
            item.sha256?.takeIf { it.isNotBlank() } ?: FileVerifier.sha256Hex("${item.id}:$fullUrl".toByteArray()),
        )
        val ext = extensionForMime(item.mime, fullUrl)
        val cacheKey = "online_${key}.$ext"
        val cachedFile = File(sendDir, cacheKey)
        val ready = lockFor(cacheKey).withLock {
            if (!cachedFile.isFile || cachedFile.length() <= 0L) {
                if (!ensureSendDir()) return@withLock false
                val result = client.downloadVerifiedFile(
                    baseUrl = baseUrl,
                    rawUrl = fullUrl,
                    target = cachedFile,
                    expectedSha256 = item.sha256?.takeIf { it.isNotBlank() },
                )
                if (result !is DownloadResult.Success) {
                    Log.w(TAG, "Không tải được mục online id=${item.id}: $result")
                    return@withLock false
                }
            } else {
                cachedFile.setLastModified(System.currentTimeMillis())
            }
            true
        }
        if (!ready) return@withContext Prepared.Missing
        prepare(item, cachedFile, accepted)
    }

    /** Tải tạm GIF trực tuyến (GIPHY/KLIPY) vào `cache/send/` rồi chuẩn bị gửi hoặc chia sẻ. */
    suspend fun prepareRemoteGif(
        gif: RemoteGifItem,
        baseUrl: String,
        client: KeyboardApiClient,
        accepted: List<String>,
    ): Prepared = withContext(io) {
        val fullUrl = gif.fullUrl.trim()
        val resolved = KeyboardApiClient.resolveUrl(baseUrl, fullUrl) ?: return@withContext Prepared.Missing
        val sha = FileVerifier.sha256Hex(resolved.toByteArray())
        val mime = gif.mime.ifBlank { "image/gif" }
        val ext = extensionForMime(mime, resolved)
        val cacheKey = "gif_${sha}.$ext"
        val cachedFile = File(sendDir, cacheKey)
        val ready = lockFor(cacheKey).withLock {
            if (!cachedFile.isFile || cachedFile.length() <= 0L) {
                if (!ensureSendDir()) return@withLock false
                val result = client.downloadVerifiedFile(
                    baseUrl = baseUrl,
                    rawUrl = fullUrl,
                    target = cachedFile,
                    expectedSha256 = null,
                )
                if (result !is DownloadResult.Success) {
                    Log.w(TAG, "Không tải được GIF trực tuyến remoteId=${gif.remoteId}: $result")
                    return@withLock false
                }
            } else {
                cachedFile.setLastModified(System.currentTimeMillis())
            }
            true
        }
        if (!ready) return@withContext Prepared.Missing
        val transientItem = MediaItem(
            id = 0L,
            kind = MediaKind.GIF,
            source = MediaSource.GIPHY,
            localPath = null,
            mime = mime,
            width = gif.width,
            height = gif.height,
            sizeBytes = cachedFile.length(),
            sha256 = sha,
            addedAt = 0L,
            name = gif.title,
            remoteId = gif.remoteId,
            previewUrl = gif.previewUrl,
            fullUrl = gif.fullUrl,
        )
        prepare(transientItem, cachedFile, accepted)
    }

    fun shareOf(item: MediaItem, file: File): Prepared.Share = Prepared.Share(uriOf(file), item.mime)

    /** false: ô nhập từ chối (hoặc đã đóng); người gọi chuyển sang [share]. Gọi trên luồng chính. */
    fun commit(prepared: Prepared.Commit, connection: InputConnection?, info: EditorInfo): Boolean {
        connection ?: return false
        val content = InputContentInfoCompat(prepared.uri, ClipDescription(CLIP_LABEL, arrayOf(prepared.mime)), null)
        return InputConnectionCompat.commitContent(
            connection,
            info,
            content,
            InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
            null,
        )
    }

    /**
     * Mở thẳng app đang gõ [targetPackage] nếu nó nhận chia sẻ ảnh, không thì bảng chọn app của hệ thống.
     * [launcher] là context của service: mở activity từ đó cần FLAG_ACTIVITY_NEW_TASK.
     */
    fun share(prepared: Prepared.Share, targetPackage: String?, launcher: Context) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = prepared.mime
            putExtra(Intent.EXTRA_STREAM, prepared.uri)
            // Quyền đọc tạm đi theo ClipData chứ không theo EXTRA_STREAM khi intent được bọc trong chooser.
            clipData = ClipData.newRawUri(CLIP_LABEL, prepared.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!targetPackage.isNullOrEmpty() && targetPackage != app.packageName) {
            try {
                launcher.startActivity(Intent(send).setPackage(targetPackage))
                return
            } catch (_: ActivityNotFoundException) {
                // App đang gõ không nhận chia sẻ ảnh: để người dùng chọn app khác.
            } catch (_: SecurityException) {
                // App đang gõ không cho phép mở trực tiếp từ ngoài: để người dùng chọn qua chooser.
            }
        }
        launcher.startActivity(
            Intent.createChooser(send, null)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    /** Xoá file tạm cũ hơn một ngày; gọi khi mở bảng (spec §4.2). */
    fun cleanSendCache(now: Long = System.currentTimeMillis()) {
        sendDir.listFiles()?.filter { now - it.lastModified() > DAY_MS }?.forEach { it.delete() }
    }

    private fun uriOf(file: File): Uri = FileProvider.getUriForFile(app, authority, file)

    private fun ensureSendDir(): Boolean = sendDir.isDirectory || sendDir.mkdirs() || sendDir.isDirectory

    // WhatsApp yêu cầu sticker tĩnh đúng kích thước 512×512 WebP nền trong suốt.
    internal fun toSquare512Webp(file: File, key: String): File? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        if (bounds.outWidth == WA_STICKER_SIZE && bounds.outHeight == WA_STICKER_SIZE) return file

        val out = File(sendDir, "${key}_wa512.webp")
        if (out.isFile && out.length() > 0L) return out
        if (!ensureSendDir()) return null

        // Giảm mẫu theo luỹ thừa 2 trước khi giải mã để ảnh máy chủ kích thước lớn không gây OOM trong tiến trình IME.
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / 2 / sample >= WA_STICKER_SIZE) {
            sample *= 2
        }
        val source = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        var canvasBitmap: Bitmap? = null
        var temp: File? = null
        return try {
            val srcW = source.width
            val srcH = source.height
            if (srcW <= 0 || srcH <= 0) return null
            val scale = minOf(WA_STICKER_SIZE.toFloat() / srcW, WA_STICKER_SIZE.toFloat() / srcH)
            val dstW = (srcW * scale).roundToInt().coerceIn(1, WA_STICKER_SIZE)
            val dstH = (srcH * scale).roundToInt().coerceIn(1, WA_STICKER_SIZE)
            val left = (WA_STICKER_SIZE - dstW) / 2f
            val top = (WA_STICKER_SIZE - dstH) / 2f

            canvasBitmap = Bitmap.createBitmap(WA_STICKER_SIZE, WA_STICKER_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, null, RectF(left, top, left + dstW, top + dstH), paint)

            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            // Tiền tố luôn dài hơn 3 ký tự kể cả khi key chỉ có 1 chữ số (sha256 == null, id < 10).
            temp = File.createTempFile("wa512_${key}-", ".tmp", sendDir)
            val compressed = temp.outputStream().use { canvasBitmap.compress(format, WEBP_QUALITY, it) }
            if (!compressed) return null
            if (temp.renameTo(out) || out.isFile) out else null
        } catch (e: IOException) {
            Log.w(TAG, "Không căn khung 512×512 WebP cho sticker WhatsApp", e)
            null
        } finally {
            source.recycle()
            canvasBitmap?.recycle()
            if (temp != null && temp.exists()) {
                temp.delete()
            }
        }
    }

    // Chuyển WebP động sang GIF89a một lần và cache theo khoá băm để gửi Messenger/Telegram giữ nguyên chuyển động.
    internal suspend fun toAnimatedGif(file: File, key: String): File? {
        val out = File(sendDir, "$key.gif")
        if (out.isFile && out.length() > 14L) return out
        return lockFor("gif_$key").withLock {
            if (out.isFile && out.length() > 14L) return@withLock out
            if (!ensureSendDir()) return@withLock null
            var temp: File? = null
            try {
                temp = File.createTempFile("gif_${key}-", ".tmp", sendDir)
                val ok = AnimatedWebpToGifConverter.convert(file, temp)
                if (!ok) return@withLock null
                if (temp.renameTo(out) || (out.isFile && out.length() > 14L)) out else null
            } catch (e: IOException) {
                Log.w(TAG, "Không chuyển được WebP động sang GIF", e)
                null
            } finally {
                if (temp != null && temp.exists()) {
                    temp.delete()
                }
            }
        }
    }

    // Đặt tên theo khoá băm để lần gửi sau dùng lại, không đổi lại.
    private fun toPng(file: File, key: String): File? {
        val out = File(sendDir, "$key.png")
        if (out.isFile) return out
        if (!ensureSendDir()) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        var temp: File? = null
        return try {
            // Dùng file tạm riêng có tiền tố đủ dài để nhiều lần chạm cùng sticker không ghi đè nhau hay lỗi tiền tố ngắn.
            temp = File.createTempFile("png_${key}-", ".tmp", sendDir)
            val compressed = temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            if (!compressed) return null
            if (temp.renameTo(out) || out.isFile) out else null
        } catch (e: IOException) {
            Log.w(TAG, "Không chuyển được ảnh sang PNG", e)
            null
        } finally {
            bitmap.recycle()
            if (temp != null && temp.exists()) {
                temp.delete()
            }
        }
    }

    private fun safeCacheKey(raw: String): String {
        val clean = raw.replace(SAFE_KEY_DISALLOWED, "_").trim('_')
        return clean.ifEmpty { FileVerifier.sha256Hex(raw.toByteArray()).take(16) }
    }

    private fun extensionForMime(mime: String, url: String): String = when (mime.substringBefore(';').trim().lowercase(Locale.ROOT)) {
        "image/gif" -> "gif"
        "image/webp", MediaSendPlan.WA_STICKER -> "webp"
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        else -> {
            val path = url.substringBefore('?').substringBefore('#')
            val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext in KNOWN_EXTENSIONS) ext else "bin"
        }
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val WA_STICKER_SIZE = 512
        private const val TAG = "MediaSender"
        private const val CLIP_LABEL = "Sticker"
        private const val PNG_QUALITY = 100
        private const val WEBP_QUALITY = 90
        private const val DOWNLOAD_LOCK_STRIPES = 64
        // Không cho phép dấu chấm để khoá cache không bao giờ tạo thành "." hoặc "..".
        private val SAFE_KEY_DISALLOWED = Regex("[^A-Za-z0-9_-]")
        private val KNOWN_EXTENSIONS = setOf("gif", "webp", "png", "jpg", "jpeg")
    }
}
