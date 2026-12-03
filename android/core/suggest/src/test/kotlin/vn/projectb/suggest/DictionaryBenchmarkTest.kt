package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DictionaryBenchmarkTest {
    // Thư mục làm việc của test là android/core/suggest.
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")
    private val enFile = File("../../keyboard/src/main/assets/dict/en.dict")

    private fun load(file: File) = file.inputStream().use { Dictionary.load(it) }

    @Test
    fun assetsStayUnderSizeBudget() {
        assumeTrue(viFile.exists() && enFile.exists())
        assertTrue(viFile.length() < MAX_ASSET_BYTES, "vi.dict ${viFile.length()} byte")
        assertTrue(enFile.length() < MAX_ASSET_BYTES, "en.dict ${enFile.length()} byte")
    }

    @Test
    fun realDictionariesGiveSensibleSuggestions() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        assertEquals("không", suggester.suggest(null, "khong", Language.VI).first().text)
        assertEquals("nam", suggester.suggest("việt", "", Language.VI).first().text)
        assertEquals("the", suggester.autocorrect(null, "teh", Language.EN))
        assertEquals(null, suggester.autocorrect(null, "khong", Language.VI))
    }

    @Test
    fun suggestionTakesUnderFiveMilliseconds() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        val inputs = listOf("k", "kh", "kho", "khong", "khôn", "ng", "nguoi", "đư", "được", "tôi", "viet", "khôg", "thanh", "win", "a")
        fun once(input: String) {
            suggester.suggest("tôi", input, Language.VI, includeEnglish = true)
            suggester.autocorrect("tôi", input, Language.VI)
        }
        repeat(WARMUP_ROUNDS) { inputs.forEach(::once) }
        val times = LongArray(ROUNDS * inputs.size)
        var n = 0
        repeat(ROUNDS) {
            inputs.forEach { input ->
                val start = System.nanoTime()
                once(input)
                times[n++] = System.nanoTime() - start
            }
        }
        times.sort()
        val meanMs = times.average() / 1e6
        val p99Ms = times[times.size * 99 / 100] / 1e6
        println("Gợi ý + tự sửa: trung bình %.3f ms, p99 %.3f ms".format(meanMs, p99Ms))
        // Ngưỡng rộng: spec đòi dưới 5ms trên điện thoại tầm trung; máy tính chạy JVM nhanh hơn nhiều.
        assertTrue(meanMs < 5.0, "trung bình $meanMs ms")
        assertTrue(p99Ms < 20.0, "p99 $p99Ms ms")
    }

    private companion object {
        const val MAX_ASSET_BYTES = 4L * 1024 * 1024
        const val WARMUP_ROUNDS = 200
        const val ROUNDS = 200
    }
}
