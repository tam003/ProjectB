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
        seed.writeText("# cặp từ hội thoại\nxin\tchào\ncảm\tơn\ndạ\tvâng\n", Charsets.UTF_8)
        val output = File(tmp.root, "out/vi.dict")
        main(arrayOf("vi", input.path, output.path, seed.path))
        val dict = output.inputStream().use { Dictionary.load(it) }
        fun next(word: String) = dict.nextWords(dict.idOf(word), 5).map { dict.word(it.first) }
        // Cặp tự soạn đứng ngang hoặc trên cặp mạnh nhất của từ trước trong kho văn bản.
        assertEquals("chào", next("xin").first())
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
    fun theBundledSeedFileIsValid() {
        // Thư mục làm việc của test là android/tools/dictbuilder.
        val pairs = SeedBigrams.read(File("seed/vi-bigrams.tsv"))
        assertTrue(pairs.size in 50..150, "${pairs.size} cặp")
        assertEquals(pairs.size, pairs.toSet().size)
    }
}
