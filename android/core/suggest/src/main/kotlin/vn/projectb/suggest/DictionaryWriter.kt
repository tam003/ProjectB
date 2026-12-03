package vn.projectb.suggest

import java.io.DataOutputStream
import java.io.OutputStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Ghi từ điển `.dict` (định dạng mô tả ở kế hoạch M2a, Task 4). Không đóng [out]. */
object DictionaryWriter {
    internal const val MAGIC = 0x50424443
    internal const val VERSION = 1

    /** Bigram có từ không nằm trong [unigrams] bị bỏ. */
    fun write(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long>, out: OutputStream) {
        val words = unigrams.keys.sorted()
        val ids = HashMap<String, Int>(words.size * 2)
        words.forEachIndexed { i, w -> ids[w] = i }
        val maxCount = unigrams.values.maxOrNull() ?: 1L
        val freqs = IntArray(words.size) { LogScale.toByte(unigrams.getValue(words[it]), maxCount) }
        val keys = Array(words.size) { Toneless.key(words[it]) }
        val byKey = words.indices.sortedWith(compareBy<Int> { keys[it] }.thenByDescending { freqs[it] })
        val grouped = Array(words.size) { mutableListOf<Pair<Int, Long>>() }
        for ((pair, count) in bigrams) {
            val prev = ids[pair.first] ?: continue
            val next = ids[pair.second] ?: continue
            grouped[prev] += next to count
        }
        // Thang điểm tính trên các cặp được giữ: cặp bị bỏ không được kéo điểm của cặp còn lại xuống.
        val maxBigram = grouped.maxOfOrNull { list -> list.maxOfOrNull { it.second } ?: 1L } ?: 1L

        val data = DataOutputStream(out.buffered())
        data.writeInt(MAGIC)
        data.writeShort(VERSION)
        data.writeFloat(ln(maxCount.toDouble()).toFloat())
        data.writeInt(words.size)
        words.forEachIndexed { i, w ->
            data.writeUTF(w)
            data.writeByte(freqs[i])
        }
        data.writeInt(byKey.size)
        for (id in byKey) {
            data.writeUTF(keys[id])
            data.writeInt(id)
        }
        data.writeInt(grouped.sumOf { it.size })
        var offset = 0
        for (list in grouped) {
            data.writeInt(offset)
            offset += list.size
        }
        data.writeInt(offset)
        for (list in grouped) {
            for ((next, count) in list.sortedBy { it.first }) {
                data.writeInt(next)
                data.writeByte(LogScale.toByte(count, maxBigram))
            }
        }
        data.flush()
    }
}

/** Đếm theo log nén vào 1..255: một byte vẫn giữ được thứ bậc của cả từ hiếm lẫn từ rất phổ biến. */
internal object LogScale {
    fun toByte(count: Long, max: Long): Int {
        if (count <= 1 || max <= 1) return 1
        return (1 + 254 * ln(count.toDouble()) / ln(max.toDouble())).roundToInt().coerceIn(1, 255)
    }

    fun toCount(byte: Int, lnMax: Double): Double = exp((byte - 1) / 254.0 * lnMax)
}
