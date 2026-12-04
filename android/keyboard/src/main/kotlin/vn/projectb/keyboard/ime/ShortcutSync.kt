package vn.projectb.keyboard.ime

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import vn.projectb.suggest.ShortcutExpander

/**
 * Áp danh sách gõ tắt từ [source] mỗi khi nó đổi. Áp lỗi một bản thì dùng danh sách mặc định và theo dõi tiếp.
 * Đọc lỗi thì luồng dừng: dùng danh sách mặc định, chờ [retryDelayMs] rồi theo dõi lại đúng một lần (lỗi thoáng qua
 * như CSDL bận); lỗi nữa thì giữ danh sách mặc định tới khi service được tạo lại.
 */
internal suspend fun syncShortcuts(
    source: Flow<Map<String, String>>,
    apply: (Map<String, String>) -> Unit,
    retryDelayMs: Long = SHORTCUT_RETRY_MS,
    onError: (String, Throwable) -> Unit,
) {
    repeat(READ_ATTEMPTS) { attempt ->
        var failed = false
        source
            .catch { e ->
                failed = true
                onError("Không đọc được danh sách gõ tắt, dùng mặc định", e)
                emit(ShortcutExpander.DEFAULTS)
            }
            .collect { shortcuts ->
                try {
                    apply(shortcuts)
                } catch (e: RuntimeException) {
                    onError("Không áp được danh sách gõ tắt, dùng mặc định", e)
                    apply(ShortcutExpander.DEFAULTS)
                }
            }
        if (!failed) return
        if (attempt < READ_ATTEMPTS - 1) delay(retryDelayMs)
    }
}

private const val READ_ATTEMPTS = 2
private const val SHORTCUT_RETRY_MS = 5_000L
