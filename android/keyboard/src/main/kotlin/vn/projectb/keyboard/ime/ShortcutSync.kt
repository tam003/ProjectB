package vn.projectb.keyboard.ime

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import vn.projectb.suggest.ShortcutExpander

/**
 * Áp danh sách gõ tắt từ [source] mỗi khi nó đổi. Đọc lỗi (dừng luồng) hay áp lỗi thì quay về danh sách mặc định chứ
 * không giữ mãi bản cũ, và lỗi áp một bản không làm dừng việc theo dõi.
 */
internal suspend fun syncShortcuts(
    source: Flow<Map<String, String>>,
    apply: (Map<String, String>) -> Unit,
    onError: (String, Throwable) -> Unit,
) {
    source
        .catch { e ->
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
}
