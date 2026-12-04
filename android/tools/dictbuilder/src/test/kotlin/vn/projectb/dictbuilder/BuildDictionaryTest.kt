package vn.projectb.dictbuilder

import java.io.File
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import vn.projectb.suggest.Dictionary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuildDictionaryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun buildsLoadableDictionaryFromLeipzigSentences() {
        val input = tmp.newFile("vie-sentences.txt")
        input.writeText((1..3).joinToString("\n") { "$it\tXin chào bạn, chào em." }, Charsets.UTF_8)
        val output = File(tmp.root, "out/vi.dict")
        main(arrayOf("vi", input.path, output.path))
        val dict = output.inputStream().use { Dictionary.load(it) }
        assertEquals(listOf("bạn", "chào", "em", "xin"), (0 until dict.size).map(dict::word))
        val chao = dict.idOf("chào")
        assertEquals(listOf("bạn", "em"), dict.nextWords(chao, 5).map { dict.word(it.first) })
    }

    @Test
    fun seedPairsAreMergedWithABoost() {
        val input = tmp.newFile("vie-sentences.txt")
        val lines = (1..5).map { "Xin lỗi bạn." } + (1..2).map { "Cảm giác lạ." } + listOf("Cảm ơn.", "Chào bạn.")
        input.writeText(lines.mapIndexed { i, line -> "${i + 1}\t$line" }.joinToString("\n"), Charsets.UTF_8)
        val seed = tmp.newFile("seed.tsv")
        seed.writeText("# cặp từ hội thoại\nxin\tchào\nxin\tphép\ncảm\tơn\ndạ\tvâng\n", Charsets.UTF_8)
        val output = File(tmp.root, "out/vi.dict")
        main(arrayOf("vi", input.path, output.path, seed.path))
        val dict = output.inputStream().use { Dictionary.load(it) }
        fun next(word: String) = dict.nextWords(dict.idOf(word), 5).map { dict.word(it.first) }
        // Cặp tự soạn đầu tiên đứng trên cặp mạnh nhất của từ trước trong kho văn bản, cặp thứ hai đứng dưới nó.
        assertEquals(listOf("chào", "lỗi", "phép"), next("xin"))
        assertEquals("ơn", next("cảm").first())
        // Từ chỉ có trong cặp tự soạn vẫn vào từ điển.
        assertEquals(listOf("vâng"), next("dạ"))
    }

    @Test
    fun seedFileRejectsNonSyllables() {
        val seed = tmp.newFile("bad.tsv")
        seed.writeText("xin\thello\n", Charsets.UTF_8)
        val error = runCatching { SeedBigrams.read(seed) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException, error.toString())
        assertTrue("dòng 1" in error.message.orEmpty(), error.message)
    }

    @Test
    fun seedFileRejectsMoreThanTwoPairsPerWord() {
        val seed = tmp.newFile("many.tsv")
        seed.writeText("có\tthể\ncó\tgì\ncó\tkhỏe\n", Charsets.UTF_8)
        val error = runCatching { SeedBigrams.read(seed) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException, error.toString())
        assertTrue("dòng 3" in error.message.orEmpty(), error.message)
    }

    @Test
    fun seedBoostDoesNotStackOnCorpusCounts() {
        val counts = Counts(
            unigrams = mapOf("có" to 100L, "thể" to 90L, "gì" to 50L, "khi" to 40L),
            bigrams = mapOf(("có" to "thể") to 400L, ("có" to "gì") to 300L, ("có" to "khi") to 200L),
        )
        val merged = SeedBigrams.merge(counts, listOf("có" to "gì", "có" to "khi"), Limits.VI)
        // Cặp đầu lên gấp bốn cặp mạnh nhất nhưng không vượt cặp mạnh nhất của cả kho; cặp thứ hai đã đủ cao thì giữ.
        assertEquals(400L, merged.bigrams["có" to "gì"])
        assertEquals(200L, merged.bigrams["có" to "khi"])
        assertEquals(400L, merged.bigrams["có" to "thể"])
    }

    @Test
    fun englishDropsBareFormsOfApostropheWords() {
        val counts = Counts(
            unigrams = mapOf(
                "dont" to 10L, "don't" to 30L, "its" to 100L, "it's" to 250L, "cant" to 5L, "can't" to 14L, "go" to 50L,
                "thats" to 2L, "that's" to 40L, "fridays" to 5L, "friday's" to 40L, "id" to 5L, "i'd" to 40L,
                "lets" to 5L, "let's" to 40L,
            ),
            bigrams = mapOf(("dont" to "go") to 3L, ("don't" to "go") to 9L, ("its" to "go") to 4L),
        )
        val kept = ApostropheForms.dropBareForms(counts)
        // Đúng 3 lần thì bỏ; dưới 3 lần (its 2,5 lần, cant 2,8 lần) thì giữ. Sở hữu (friday's), 'd và let's không
        // tính: lets là động từ (it lets you).
        assertEquals(
            setOf("don't", "its", "it's", "cant", "can't", "go", "that's", "fridays", "friday's", "id", "i'd", "lets", "let's"),
            kept.unigrams.keys,
        )
        assertEquals(setOf("don't" to "go", "its" to "go"), kept.bigrams.keys)
    }

    @Test
    fun theBundledSeedFileIsValid() {
        // Thư mục làm việc của test là android/tools/dictbuilder.
        val pairs = SeedBigrams.read(File("seed/vi-bigrams.tsv"))
        assertTrue(pairs.size in 50..150, "${pairs.size} cặp")
        assertEquals(pairs.size, pairs.toSet().size)
    }
}
