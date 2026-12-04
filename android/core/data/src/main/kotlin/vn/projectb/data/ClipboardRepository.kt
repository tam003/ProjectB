package vn.projectb.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Bộ nhớ tạm của bàn phím. Chỉ dùng sau khi máy đã mở khoá (CSDL nằm ở vùng credential-protected, xem [UserData]). */
class ClipboardRepository(private val dao: ClipboardDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun items(policy: ClipboardPolicy): Flow<List<ClipboardItem>> = dao.observeAll().map { policy.visible(it, clock()) }

    /**
     * Lưu chữ vừa chép; chép lại chữ đã có thì đưa nó lên đầu. Chữ trắng hoặc dài quá [MAX_TEXT_LENGTH] bị bỏ qua (trả
     * `false`): chữ dài thường là cả tài liệu, giữ lại vừa tốn chỗ vừa dễ lộ.
     */
    suspend fun add(text: String, policy: ClipboardPolicy): Boolean {
        if (text.isBlank() || text.length > MAX_TEXT_LENGTH) return false
        val now = clock()
        // Chỉ một nơi ghi (luồng của bàn phím) nên không cần transaction giữa touch và insert.
        if (dao.touch(text, now) == 0) dao.insert(ClipboardItem(text = text, pinned = false, createdAt = now))
        prune(policy)
        return true
    }

    suspend fun prune(policy: ClipboardPolicy) {
        policy.expiryMs?.let { dao.deleteOlderThan(clock() - it) }
        dao.trimUnpinned(policy.maxItems)
    }

    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun clearUnpinned() = dao.clearUnpinned()

    companion object {
        const val MAX_TEXT_LENGTH = 5_000
    }
}
