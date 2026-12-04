package vn.projectb.keyboard.media

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.projectb.data.MediaItem

/** Gửi sticker/GIF vào ô nhập (spec §4.2): commitContent qua FileProvider, không được thì mở bảng chia sẻ. */
class MediaSender(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {
    sealed interface Prepared {
        data class Commit(val uri: Uri, val mime: String) : Prepared

        data class Share(val uri: Uri, val mime: String) : Prepared

        data object Missing : Prepared
    }

    // applicationContext: lớp này sống cùng service nhưng không được giữ service lại sau onDestroy.
    private val app = context.applicationContext
    private val authority = "${app.packageName}.media"
    private val sendDir = File(app.cacheDir, "send")

    /** Đọc/đổi file ngoài luồng chính. */
    suspend fun prepare(item: MediaItem, file: File, accepted: List<String>): Prepared = withContext(io) {
        if (!file.isFile) return@withContext Prepared.Missing
        try {
            when (val plan = MediaSendPlan.choose(item.mime, item.kind, accepted)) {
                SendPlan.Share -> shareOf(item, file)
                is SendPlan.Commit -> {
                    val sendFile = if (plan.convertToPng) toPng(file, item.sha256) ?: return@withContext Prepared.Missing else file
                    Prepared.Commit(uriOf(sendFile), plan.mime)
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

    /** Xoá file PNG tạm cũ hơn một ngày; gọi khi mở bảng (spec §4.2). */
    fun cleanSendCache(now: Long = System.currentTimeMillis()) {
        sendDir.listFiles()?.filter { now - it.lastModified() > DAY_MS }?.forEach { it.delete() }
    }

    private fun uriOf(file: File): Uri = FileProvider.getUriForFile(app, authority, file)

    // Đặt tên theo sha256 để lần gửi sau dùng lại, không đổi lại.
    private fun toPng(file: File, sha256: String): File? {
        val out = File(sendDir, "$sha256.png")
        if (out.isFile) return out
        if (!sendDir.isDirectory && !sendDir.mkdirs() && !sendDir.isDirectory) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        var temp: File? = null
        return try {
            // Dùng file tạm riêng mỗi lần gọi để nhiều lần chạm cùng sticker không ghi đè lẫn nhau.
            temp = File.createTempFile("$sha256-", ".tmp", sendDir)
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

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        private const val TAG = "MediaSender"
        private const val CLIP_LABEL = "Sticker"
        private const val PNG_QUALITY = 100
    }
}
