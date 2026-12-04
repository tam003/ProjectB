package vn.projectb.keyboard.ime

import android.content.Context
import android.util.Log
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import vn.projectb.suggest.Dictionary

/**
 * Từ điển nạp một lần cho cả tiến trình: service bị huỷ rồi tạo lại (đổi bàn phím, hệ thống thu hồi) dùng lại bản đã
 * nạp thay vì đọc lại vài MB từ assets. Mỗi file nạp riêng nên lỗi của file này (kể cả `OutOfMemoryError`) không chặn
 * file kia. File thiếu hay hỏng thì không có từ điển đó, và chỉ thử lại thêm một lần.
 */
internal class DictionaryCache(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val open: (String) -> InputStream,
    private val onError: (String, Throwable) -> Unit,
    private val onLoaded: (String, Long) -> Unit = { _, _ -> },
) {
    private class Entry(val load: Deferred<Dictionary?>, val attempts: Int)

    private val entries = HashMap<String, Entry>()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun get(path: String): Deferred<Dictionary?> {
        val entry = entries[path]
        if (entry != null) {
            val failed = entry.load.isCompleted && entry.load.getCompleted() == null
            if (!failed || entry.attempts >= MAX_ATTEMPTS) return entry.load
        }
        val load = scope.async(dispatcher) { load(path) }
        entries[path] = Entry(load, (entry?.attempts ?: 0) + 1)
        return load
    }

    private fun load(path: String): Dictionary? = try {
        val started = System.nanoTime()
        open(path).use { Dictionary.load(it) }.also { onLoaded(path, (System.nanoTime() - started) / NANOS_PER_MS) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        onError(path, e)
        null
    }

    companion object {
        // Cùng tag với service để một lệnh logcat thấy cả việc nạp.
        private const val TAG = "ProjectBIme"
        private const val MAX_ATTEMPTS = 2
        private const val NANOS_PER_MS = 1_000_000L

        @Volatile
        private var shared: DictionaryCache? = null

        fun shared(context: Context): DictionaryCache = shared ?: synchronized(this) {
            // Chỉ giữ AssetManager của Application: cache sống suốt tiến trình, giữ service là giữ luôn view của nó.
            val assets = context.applicationContext.assets
            shared ?: DictionaryCache(
                CoroutineScope(SupervisorJob()),
                Dispatchers.IO,
                { path -> assets.open(path) },
                { path, e -> Log.w(TAG, "Không nạp được từ điển $path", e) },
                { path, ms -> Log.i(TAG, "nạp từ điển ${path.substringAfterLast('/').substringBefore('.')} xong trong $ms ms") },
            ).also { shared = it }
        }
    }
}
