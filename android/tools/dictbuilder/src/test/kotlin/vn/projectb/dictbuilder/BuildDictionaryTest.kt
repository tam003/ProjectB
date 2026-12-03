package vn.projectb.dictbuilder

import java.io.File
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import vn.projectb.suggest.Dictionary
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
