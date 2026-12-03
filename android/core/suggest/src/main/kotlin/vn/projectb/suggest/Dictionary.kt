package vn.projectb.suggest

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.ln

/** Từ điển chỉ đọc, nạp hết vào mảng. Đọc từ nhiều luồng được vì không đổi sau khi nạp. */
class Dictionary private constructor(
    private val words: Array<String>,
    private val freqs: ByteArray,
    private val keys: Array<String>,
    private val keyIds: IntArray,
    private val bigramStart: IntArray,
    private val bigramNext: IntArray,
    private val bigramScores: ByteArray,
    private val lnMaxCount: Double,
) {
    val size: Int get() = words.size

    private val keyById: Array<String> = Array(words.size) { "" }.also { byId -> keys.forEachIndexed { i, key -> byId[keyIds[i]] = key } }

    /** Mọi ký tự có trong từ điển: bảng chữ để sinh ứng viên sửa lỗi gõ (tiếng Việt cần cả chữ có dấu). */
    val alphabet: CharArray by lazy { words.flatMapTo(sortedSetOf()) { it.asIterable() }.toCharArray() }

    fun word(id: Int): String = words[id]

    /** 1..255 theo log của số lần xuất hiện. */
    fun frequency(id: Int): Int = freqs[id].toInt() and 0xFF

    /** Số lần xuất hiện gần đúng trong kho văn bản, dựng lại từ byte tần suất. */
    fun approxCount(id: Int): Double = LogScale.toCount(frequency(id), lnMaxCount)

    /** [count] (có thể đã nhân hệ số) đổi về thang 0..1 của [frequency]/255, để so với điểm của từ khác. */
    fun scaledFrequency(count: Double): Double {
        if (count <= 1.0 || lnMaxCount <= 0.0) return 1.0 / 255
        return ((1 + 254 * ln(count) / lnMaxCount) / 255).coerceIn(1.0 / 255, 1.0)
    }

    fun idOf(word: String): Int {
        val i = words.binarySearch(word)
        return if (i >= 0) i else -1
    }

    /**
     * Id các từ bắt đầu đúng bằng [prefix] (có dấu), tần suất giảm dần. [keepTies]: giữ thêm mọi từ cùng tần suất với
     * từ cuối cùng lọt vào [limit], để chỗ cắt không chọn theo thứ tự chữ cái trước khi bigram và dữ liệu học được cộng.
     */
    fun completions(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val from = lowerBound(words, prefix)
        var to = from
        while (to < words.size && words[to].startsWith(prefix)) to++
        return top(limit, keepTies, from, to, { it }, null)
    }

    /** Id các từ có khoá không dấu bắt đầu bằng [prefix] (khong → không, khống), tần suất giảm dần. */
    fun tonelessMatches(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val (from, to) = keyRange(prefix)
        return top(limit, keepTies, from, to, { keyIds[it] }, null)
    }

    /**
     * Id các từ mà bỏ dấu thanh (giữ ơ, ư, â, ê, ô, ă, đ) thì bắt đầu bằng [prefix] (đươ → được, đường), tần suất giảm
     * dần. [prefix] không được có dấu thanh.
     */
    fun strippedMatches(prefix: String, limit: Int, keepTies: Boolean = false): List<Int> {
        val (from, to) = keyRange(Toneless.key(prefix))
        return top(limit, keepTies, from, to, { keyIds[it] }) { Toneless.stripTones(words[it]).startsWith(prefix) }
    }

    /** Khoá không dấu của từ [id]. */
    fun keyOf(id: Int): String = keyById[id]

    /** Mọi id có khoá không dấu đúng bằng [key] (khong → không, khống). */
    fun idsWithKey(key: String): List<Int> {
        val out = ArrayList<Int>(4)
        var i = lowerBound(keys, key)
        while (i < keys.size && keys[i] == key) out += keyIds[i++]
        return out
    }

    /** Gọi [action] với (id từ sau, điểm) của mọi bigram bắt đầu bằng [prevId]; không gọi gì nếu [prevId] không hợp lệ. */
    fun forEachNext(prevId: Int, action: (nextId: Int, score: Int) -> Unit) {
        if (prevId !in words.indices) return
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) action(bigramNext[i], bigramScores[i].toInt() and 0xFF)
    }

    private fun keyRange(prefix: String): Pair<Int, Int> {
        val from = lowerBound(keys, prefix)
        var to = from
        while (to < keys.size && keys[to].startsWith(prefix)) to++
        return from to to
    }

    /** [limit] id tần suất cao nhất trong vị trí [from, to) (đổi ra id bằng [idAt], lọc bằng [accept]). */
    private fun top(limit: Int, keepTies: Boolean, from: Int, to: Int, idAt: (Int) -> Int, accept: ((Int) -> Boolean)?): List<Int> {
        val top = TopK(limit)
        for (i in from until to) {
            val id = idAt(i)
            if (accept == null || accept(id)) top.offer(id, frequency(id))
        }
        val ids = top.ids()
        if (!keepTies || ids.size < limit || ids.isEmpty()) return ids
        val cutoff = frequency(ids.last())
        val out = ArrayList(ids)
        for (i in from until to) {
            if (out.size >= limit * MAX_TIE_FACTOR) break
            val id = idAt(i)
            if (frequency(id) == cutoff && id !in ids && (accept == null || accept(id))) out += id
        }
        return out
    }

    /** Đúng nếu có từ mà khoá không dấu đúng bằng [key] (hoc → học). */
    fun hasTonelessKey(key: String): Boolean {
        val i = lowerBound(keys, key)
        return i < keys.size && keys[i] == key
    }

    /** Điểm 1..255 của cặp ([prevId], [nextId]); 0 nếu không có hoặc [prevId] không phải id trong từ điển. */
    fun bigramScore(prevId: Int, nextId: Int): Int {
        if (prevId !in words.indices) return 0
        val i = bigramNext.binarySearch(nextId, bigramStart[prevId], bigramStart[prevId + 1])
        return if (i >= 0) bigramScores[i].toInt() and 0xFF else 0
    }

    /** (id từ sau, điểm) của những từ hay đi sau [prevId] nhất; rỗng nếu [prevId] không phải id trong từ điển. */
    fun nextWords(prevId: Int, limit: Int): List<Pair<Int, Int>> {
        if (prevId !in words.indices) return emptyList()
        val top = TopK(limit)
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) top.offer(bigramNext[i], bigramScores[i].toInt() and 0xFF)
        return top.entries()
    }

    companion object {
        /** Không đóng [input]. Đọc hết vào bộ nhớ để biết độ dài file trước khi tin các con số trong đó. */
        fun load(input: InputStream): Dictionary = load(input.readBytes())

        /**
         * Ném [IOException] nếu không phải file `.dict`, file bị cắt, hoặc số liệu trong file sai. Mọi số đếm, vị trí
         * và id đều được kiểm trước khi cấp mảng: IME chỉ bắt [IOException], file hỏng không được làm sập bàn phím
         * (cấp mảng âm, hết bộ nhớ) hay để lại id sai gây lỗi lúc tra.
         */
        fun load(bytes: ByteArray): Dictionary {
            val stream = ByteArrayInputStream(bytes)
            val data = DataInputStream(stream)
            if (data.readInt() != DictionaryWriter.MAGIC) throw IOException("Không phải file từ điển ProjectB")
            val version = data.readShort().toInt()
            if (version != DictionaryWriter.VERSION) throw IOException("Không hỗ trợ từ điển phiên bản $version")
            val lnMax = data.readFloat().toDouble()
            val n = data.readInt()
            checkCount("n", n, stream.available(), WORD_MIN_BYTES)
            val words = Array(n) { "" }
            val freqs = ByteArray(n)
            for (i in 0 until n) {
                words[i] = data.readUTF()
                freqs[i] = data.readByte()
            }
            val k = data.readInt()
            if (k != n) throw IOException("Số khoá không dấu ($k) khác số từ ($n)")
            checkCount("k", k, stream.available(), KEY_MIN_BYTES)
            val keys = Array(k) { "" }
            val keyIds = IntArray(k)
            for (i in 0 until k) {
                keys[i] = data.readUTF()
                keyIds[i] = checkId(data.readInt(), n)
            }
            val m = data.readInt()
            if (m < 0) throw IOException("Số bigram âm: $m")
            // Còn (n + 1) vị trí bắt đầu, mỗi cái 4 byte, rồi m bigram.
            val afterStarts = stream.available() - 4L * (n + 1L)
            if (afterStarts < 0 || m > afterStarts / BIGRAM_BYTES) throw IOException("Số bigram $m vượt quá độ dài file")
            val start = IntArray(n + 1) { data.readInt() }
            if (start[0] != 0 || start[n] != m) throw IOException("Vị trí bigram phải bắt đầu ở 0 và kết thúc ở $m")
            for (i in 1..n) if (start[i] < start[i - 1]) throw IOException("Vị trí bigram giảm ở id $i")
            val next = IntArray(m)
            val scores = ByteArray(m)
            for (i in 0 until m) {
                next[i] = checkId(data.readInt(), n)
                scores[i] = data.readByte()
            }
            return Dictionary(words, freqs, keys, keyIds, start, next, scores, lnMax)
        }

        // Mỗi mục ít nhất: từ = 2 byte độ dài UTF + 1 byte tần suất; khoá = 2 byte độ dài + 4 byte id; bigram = 4 + 1.
        private const val WORD_MIN_BYTES = 3
        private const val KEY_MIN_BYTES = 6
        private const val BIGRAM_BYTES = 5

        // Trần cho số từ đồng hạng giữ thêm: tiền tố ngắn có thể có hàng trăm từ hiếm cùng tần suất.
        private const val MAX_TIE_FACTOR = 4

        private fun checkCount(name: String, count: Int, remaining: Int, minBytes: Int) {
            if (count < 0 || count > remaining / minBytes) throw IOException("Số mục $name = $count không khớp độ dài file")
        }

        private fun checkId(id: Int, n: Int): Int {
            if (id !in 0 until n) throw IOException("Id $id nằm ngoài [0, $n)")
            return id
        }

        private fun lowerBound(sorted: Array<String>, key: String): Int {
            var low = 0
            var high = sorted.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (sorted[mid] < key) low = mid + 1 else high = mid
            }
            return low
        }
    }
}
