package vn.projectb.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.UserSnapshot
import vn.projectb.suggest.UserStore
import vn.projectb.vietnamese.VietnameseText

/**
 * [UserStore] đọc từ bộ nhớ (mỗi phím, trên luồng chính) và ghi xuống Room ở [dispatcher]. [dispatcher] phải chạy tuần
 * tự (vd. `Dispatchers.IO.limitedParallelism(1)`), để "xoá dữ liệu đã học" rồi "ghi từ mới" không bị đảo thứ tự.
 * Mọi hàm của [UserStore] và [load] chỉ gọi từ một luồng (luồng chính).
 */
class RoomUserStore(
    private val dao: LearningDao,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val cache: InMemoryUserStore = InMemoryUserStore(),
    private val maxUnigrams: Int = MAX_UNIGRAMS,
    private val maxBigrams: Int = MAX_BIGRAMS,
    /** Cắt bộ nhớ đệm và CSDL sau mỗi chừng này lần học từ, để cả hai không lớn mãi khi tiến trình sống lâu. */
    private val trimEvery: Int = TRIM_EVERY,
    /**
     * Gọi ngay khi [load] quay lại sau lúc đọc Room, trước khi chạm bộ nhớ đệm; vd. kiểm tra đang ở luồng chính. Ném lỗi
     * thì [load] trả `false` và không nạp gì.
     */
    private val checkThread: () -> Unit = {},
) : UserStore by cache {
    var isLoaded: Boolean = false
        private set

    private val loadLock = Mutex()

    // Các thao tác xảy ra sau lúc xếp lệnh đọc Room: ảnh chụp không có chúng (cùng luồng tuần tự nên lệnh ghi của chúng
    // nằm sau lệnh đọc). Nạp ảnh chụp xong thì phát lại theo thứ tự, nên không mất từ mới và lệnh xoá không bị hoàn tác.
    private var replay: MutableList<(InMemoryUserStore) -> Unit>? = null
    private var recordsSinceTrim = 0

    /**
     * Nạp dữ liệu học vào bộ nhớ, tối đa một lần (gọi lại hoặc gọi đồng thời thì chờ lần đầu rồi trả về). Gọi từ luồng
     * chính. Trước khi đọc, cắt bớt dữ liệu học vượt [maxUnigrams]/[maxBigrams] (giữ dòng đếm nhiều nhất).
     *
     * Không ném lỗi Room (CSDL chưa mở được lúc Direct Boot chưa mở khoá, lỗi I/O...): trả `false`, [isLoaded] vẫn
     * `false` và gọi lại [load] sau (vd. khi người dùng mở khoá) được. Trong lúc chưa nạp, bộ nhớ chỉ có các từ gõ từ
     * lúc đó nên gợi ý từ dữ liệu học còn trống. Trả `true` khi đã nạp xong.
     *
     * Coroutine gọi [load] phải chạy trên luồng chính (vd. `Dispatchers.Main`): phần sau lúc đọc Room ghi vào bộ nhớ
     * đệm, vốn không khoá vì mọi lần đọc/ghi khác cũng ở luồng chính. Truyền [checkThread] để bắt lỗi gọi sai luồng.
     */
    suspend fun load(): Boolean = loadLock.withLock {
        if (isLoaded) return true
        val pending = ArrayList<(InMemoryUserStore) -> Unit>()
        replay = pending
        try {
            val snapshot = withContext(dispatcher) {
                dao.prune(maxUnigrams, maxBigrams)
                val personal = dao.personalWords()
                UserSnapshot(
                    unigrams = dao.unigrams().associate { it.word to it.uses },
                    bigrams = dao.bigrams().associate { (it.prev to it.word) to it.uses },
                    personal = personal.filterNot { it.blocked }.mapTo(HashSet()) { it.word },
                    blocked = personal.filter { it.blocked }.mapTo(HashSet()) { it.word },
                )
            }
            checkThread()
            cache.load(snapshot)
            pending.forEach { it(cache) }
            isLoaded = true
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        } finally {
            replay = null
        }
    }

    override fun record(prev: String?, word: String) {
        cache.record(prev, word)
        replay?.add { it.record(prev, word) }
        write { dao.record(prev?.let(::norm), norm(word)) }
        if (++recordsSinceTrim >= trimEvery) {
            recordsSinceTrim = 0
            trim()
        }
    }

    private fun trim() {
        cache.trim(maxUnigrams, maxBigrams)
        replay?.add { it.trim(maxUnigrams, maxBigrams) }
        // prune đếm trước rồi mới xoá, nên lần gọi khi chưa vượt trần gần như không tốn gì.
        write { dao.prune(maxUnigrams, maxBigrams) }
    }

    override fun addPersonal(word: String) {
        cache.addPersonal(word)
        replay?.add { it.addPersonal(word) }
        write { dao.putPersonal(PersonalWord(norm(word), blocked = false)) }
    }

    override fun removeWord(word: String) {
        cache.removeWord(word)
        replay?.add { it.removeWord(word) }
        write {
            val w = norm(word)
            dao.removeWord(w)
            // Dữ liệu ghi trước khi chuẩn hoá kiểu dấu có thể còn dòng kiểu mới (hoà): xoá luôn để không sống lại khi nạp.
            val legacy = VietnameseText.withToneStyle(w, newStyle = true)
            if (legacy != w) {
                dao.deleteUnigram(legacy)
                dao.deleteBigramsWith(legacy)
            }
        }
    }

    override fun clearLearned() {
        cache.clearLearned()
        replay?.add { it.clearLearned() }
        write { dao.clearLearned() }
    }

    private fun write(block: () -> Unit) {
        scope.launch(dispatcher) { block() }
    }

    companion object {
        const val MAX_UNIGRAMS = 20_000
        const val MAX_BIGRAMS = 50_000
        const val TRIM_EVERY = 200
    }

    // Cùng cách chuẩn hoá với bộ nhớ đệm, để dữ liệu nạp lại từ Room khớp đúng từ đã ghi.
    private fun norm(word: String) = UserStore.normalize(word)
}
