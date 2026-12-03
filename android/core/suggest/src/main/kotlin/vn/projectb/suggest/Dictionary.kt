package vn.projectb.suggest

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

    /** Điểm 1..255 của cặp ([prevId], [nextId]); 0 nếu không có. */
    fun bigramScore(prevId: Int, nextId: Int): Int {
        val i = bigramNext.binarySearch(nextId, bigramStart[prevId], bigramStart[prevId + 1])
        return if (i >= 0) bigramScores[i].toInt() and 0xFF else 0
    }

    /** (id từ sau, điểm) của những từ hay đi sau [prevId] nhất. */
    fun nextWords(prevId: Int, limit: Int): List<Pair<Int, Int>> {
        val top = TopK(limit)
        for (i in bigramStart[prevId] until bigramStart[prevId + 1]) top.offer(bigramNext[i], bigramScores[i].toInt() and 0xFF)
        return top.entries()
    }

    companion object {
        fun load(bytes: ByteArray): Dictionary = load(bytes.inputStream())

        /** Không đóng [input]. Ném [IOException] nếu không phải file `.dict` hoặc file bị cắt. */
        fun load(input: InputStream): Dictionary {
            val data = DataInputStream(input.buffered())
            if (data.readInt() != DictionaryWriter.MAGIC) throw IOException("Không phải file từ điển ProjectB")
            val version = data.readShort().toInt()
            if (version != DictionaryWriter.VERSION) throw IOException("Không hỗ trợ từ điển phiên bản $version")
            val lnMax = data.readFloat().toDouble()
            val n = data.readInt()
            val words = Array(n) { "" }
            val freqs = ByteArray(n)
            for (i in 0 until n) {
                words[i] = data.readUTF()
                freqs[i] = data.readByte()
            }
            val k = data.readInt()
            val keys = Array(k) { "" }
            val keyIds = IntArray(k)
            for (i in 0 until k) {
                keys[i] = data.readUTF()
                keyIds[i] = data.readInt()
            }
            val m = data.readInt()
            val start = IntArray(n + 1) { data.readInt() }
            val next = IntArray(m)
            val scores = ByteArray(m)
            for (i in 0 until m) {
                next[i] = data.readInt()
                scores[i] = data.readByte()
            }
            return Dictionary(words, freqs, keys, keyIds, start, next, scores, lnMax)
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
