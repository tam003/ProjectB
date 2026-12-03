package vn.projectb.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.UserSnapshot
import vn.projectb.suggest.UserStore

/**
 * [UserStore] đọc từ bộ nhớ (mỗi phím, trên luồng chính) và ghi xuống Room ở [dispatcher]. [dispatcher] phải chạy tuần
 * tự (vd. `Dispatchers.IO.limitedParallelism(1)`), để "xoá dữ liệu đã học" rồi "ghi từ mới" không bị đảo thứ tự.
 */
class RoomUserStore(
    private val dao: LearningDao,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val cache: InMemoryUserStore = InMemoryUserStore(),
) : UserStore by cache {
    var isLoaded: Boolean = false
        private set

    /** Nạp dữ liệu học vào bộ nhớ một lần. Gọi từ luồng chính. */
    suspend fun load() {
        if (isLoaded) return
        val snapshot = withContext(dispatcher) {
            val personal = dao.personalWords()
            UserSnapshot(
                unigrams = dao.unigrams().associate { it.word to it.uses },
                bigrams = dao.bigrams().associate { (it.prev to it.word) to it.uses },
                personal = personal.filterNot { it.blocked }.mapTo(HashSet()) { it.word },
                blocked = personal.filter { it.blocked }.mapTo(HashSet()) { it.word },
            )
        }
        cache.load(snapshot)
        isLoaded = true
    }

    override fun record(prev: String?, word: String) {
        cache.record(prev, word)
        write { dao.record(prev?.let(::norm), norm(word)) }
    }

    override fun addPersonal(word: String) {
        cache.addPersonal(word)
        write { dao.putPersonal(PersonalWord(norm(word), blocked = false)) }
    }

    override fun removeWord(word: String) {
        cache.removeWord(word)
        write { dao.removeWord(norm(word)) }
    }

    override fun clearLearned() {
        cache.clearLearned()
        write { dao.clearLearned() }
    }

    private fun write(block: () -> Unit) {
        scope.launch(dispatcher) { block() }
    }

    // Cùng cách chuẩn hoá với bộ nhớ đệm, để dữ liệu nạp lại từ Room khớp đúng từ đã ghi.
    private fun norm(word: String) = UserStore.normalize(word)
}
