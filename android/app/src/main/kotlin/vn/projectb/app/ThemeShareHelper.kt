package vn.projectb.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hỗ trợ đặt tên và chia sẻ file `.kbtheme` qua FileProvider (thư mục `cache/themes/`). */
object ThemeShareHelper {
    private const val ONE_DAY_MS = 24L * 60 * 60 * 1000

    fun suggestedFileName(themeName: String): String {
        val stripped = Normalizer.normalize(themeName, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(32)
            // Cắt 32 ký tự có thể dừng ngay sau dấu '-', nên cắt lại hai đầu cho tên tệp gọn.
            .trim('-')
            .ifEmpty { "chu-de" }
        return "$stripped.kbtheme"
    }

    suspend fun shareKbTheme(
        context: Context,
        themeName: String,
        export: suspend (OutputStream) -> Boolean,
    ): Boolean {
        // Tạo thư mục và ghi tệp tạm ngoài luồng chính để không làm khựng giao diện.
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "themes")
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return@withContext null
            val target = File(dir, suggestedFileName(themeName))
            var ok = false
            try {
                ok = target.outputStream().use { export(it) }
            } catch (_: IOException) {
                ok = false
            } finally {
                // Dọn tệp dở dang cả khi export trả false lẫn khi coroutine bị huỷ giữa chừng.
                if (!ok) target.delete()
            }
            if (ok) target else null
        } ?: return false

        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.media", file)
        } catch (_: IllegalArgumentException) {
            withContext(Dispatchers.IO) { file.delete() }
            return false
        }

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, themeName)
            // Một số app đích đọc quyền URI tạm qua ClipData thay vì EXTRA_STREAM khi bọc trong chooser.
            clipData = ClipData.newRawUri(themeName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Chia sẻ chủ đề").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Cho phép gọi từ non-Activity Context (như test) mà không văng AndroidRuntimeException.
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            withContext(Dispatchers.IO) { file.delete() }
            false
        }
    }

    fun cleanShareCache(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val dir = File(context.cacheDir, "themes")
        if (!dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && nowMs - file.lastModified() > ONE_DAY_MS) file.delete()
        }
    }
}
