package vn.projectb.suggest

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream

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

    /** Mọi ký tự có trong từ điển: bảng chữ để sinh ứng viên sửa lỗi gõ (tiếng Việt cần cả chữ có dấu). */
    val alphabet: CharArray by lazy { words.flatMapTo(sortedSetOf()) { it.asIterable() }.toCharArray() }

    fun word(id: Int): String = words[id]

    /** 1..255 theo log của số lần xuất hiện. */
    fun frequency(id: Int): Int = freqs[id].toInt() and 0xFF

    /** Số lần xuất hiện gần đúng trong kho văn bản, dựng lại từ byte tần suất. */
    fun approxCount(id: Int): Double = LogScale.toCount(frequency(id), lnMaxCount)

    fun idOf(word: String): Int {
        val i = words.binarySearch(word)
        return if (i >= 0) i else -1
    }

    /** Id các từ bắt đầu đúng bằng [prefix] (có dấu), tần suất giảm dần. */
    fun completions(prefix: String, limit: Int): List<Int> {
        val top = TopK(limit)
        var i = lowerBound(words, prefix)
        while (i < words.size && words[i].startsWith(prefix)) {
            top.offer(i, frequency(i))
            i++
        }
        return top.ids()
    }

    /** Id các từ có khoá không dấu bắt đầu bằng [prefix] (khong → không, khống), tần suất giảm dần. */
    fun tonelessMatches(prefix: String, limit: Int): List<Int> {
        val top = TopK(limit)
        var i = lowerBound(keys, prefix)
        while (i < keys.size && keys[i].startsWith(prefix)) {
            val id = keyIds[i]
            top.offer(id, frequency(id))
            i++
        }
        return top.ids()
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
