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
    fun englishHasNoLetterOrUrlJunk() {
        assumeTrue(enFile.exists())
        val en = load(enFile)
        val singles = (0 until en.size).map(en::word).filter { it.length == 1 }
        assertEquals(listOf("a", "i"), singles)
        for (junk in listOf("th", "st", "nd", "rd", "s", "m", "www", "https")) {
            assertEquals(-1, en.idOf(junk), junk)
        }
    }

    @Test
    fun vietnameseKeepsOneTonePlacement() {
        assumeTrue(viFile.exists())
        val vi = load(viFile)
        for (word in listOf("hòa", "khỏe", "thủy", "quý")) assertTrue(vi.idOf(word) >= 0, word)
        for (word in listOf("hoà", "khoẻ", "thuỷ", "qúy", "ã", "ĩ", "ỡ")) assertEquals(-1, vi.idOf(word), word)
    }

    @Test
    fun conversationalSeedPairsRankWell() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        fun next(prev: String) = suggester.suggest(prev, "", Language.VI).map { it.text }
        assertEquals("ơn", next("cảm").first())
        assertTrue("chào" in next("xin"), next("xin").toString())
        assertTrue("vâng" in next("dạ"), next("dạ").toString())
        assertTrue("ơi" in next("anh"), next("anh").toString())
        assertTrue("ơi" in next("em"), next("em").toString())
        assertEquals("chào", suggester.suggest("xin", "ch", Language.VI).first().text)
    }

    @Test
    fun longVietnameseWordStaysFast() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        // Từ dài nhất (7 chữ cái) sinh nhiều ứng viên sửa nhất: cả gợi ý lẫn tự sửa đều phải duyệt hết.
        val inputs = listOf("nghiêng", "nguyễnn", "khuyếch", "ngườii", "trường", "nghieng")
        val (meanMs, _) = time("Từ tiếng Việt dài, gợi ý + tự sửa", suggester, "của", inputs, includeEnglish = false)
        assertTrue(meanMs < 10.0, "trung bình $meanMs ms")
    }

    @Test
    fun suggestionTakesUnderFiveMilliseconds() {
        assumeTrue(viFile.exists() && enFile.exists())
        val suggester = Suggester().apply {
            vietnamese = load(viFile)
            english = load(enFile)
        }
        val (meanMs, p99Ms) = time("Gợi ý + tự sửa", suggester, "tôi", INPUTS)
        // Ngưỡng rộng: spec đòi dưới 5ms trên điện thoại tầm trung; máy tính chạy JVM nhanh hơn nhiều.
        assertTrue(meanMs < 5.0, "trung bình $meanMs ms")
        assertTrue(p99Ms < 20.0, "p99 $p99Ms ms")
    }

    @Test
    fun learnedDataKeepsTypingFast() {
        assumeTrue(viFile.exists() && enFile.exists())
        val vi = load(viFile)
        val en = load(enFile)
        val words = ((0 until vi.size).map(vi::word) + (0 until en.size).map(en::word)).take(LEARNED_WORDS)
        val learned = InMemoryUserStore().apply {
            load(UserSnapshot(unigrams = words.associateWith { 3 }, bigrams = words.zipWithNext().associateWith { 2 }))
        }
        fun suggester(store: UserStore) = Suggester(store).apply {
            vietnamese = vi
            english = en
        }
        // Chữ đầu tiên sau "của" có nhiều ứng viên nhất: mỗi ứng viên tra dữ liệu học một lần.
        time("t sau của, kho rỗng", suggester(InMemoryUserStore()), "của", listOf("t"))
        time("t sau của, $LEARNED_WORDS từ học", suggester(learned), "của", listOf("t"))
        val (meanMs, p99Ms) = time("Gợi ý + tự sửa, $LEARNED_WORDS từ học", suggester(learned), "tôi", INPUTS)
        assertTrue(meanMs < 5.0, "trung bình $meanMs ms")
        assertTrue(p99Ms < 20.0, "p99 $p99Ms ms")
    }

    /** Mỗi lần: gợi ý rồi tự sửa như khi chốt từ. Trả (trung bình, p99) theo ms và in ra. */
    private fun time(label: String, suggester: Suggester, prev: String, inputs: List<String>, includeEnglish: Boolean = true): Pair<Double, Double> {
        fun once(input: String) {
            suggester.suggest(prev, input, Language.VI, includeEnglish)
            suggester.autocorrect(prev, input, Language.VI)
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
        println("$label: trung bình %.3f ms, p99 %.3f ms".format(meanMs, p99Ms))
        return meanMs to p99Ms
    }

    private companion object {
        val INPUTS = listOf("k", "kh", "kho", "khong", "khôn", "ng", "nguoi", "đư", "được", "tôi", "viet", "khôg", "thanh", "win", "a")
        const val LEARNED_WORDS = 20_000
        const val MAX_ASSET_BYTES = 4L * 1024 * 1024
        const val WARMUP_ROUNDS = 200
        const val ROUNDS = 200
    }
}
