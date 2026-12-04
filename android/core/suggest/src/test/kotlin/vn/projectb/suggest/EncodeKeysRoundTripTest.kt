package vn.projectb.suggest

import java.io.File
import org.junit.Assume.assumeTrue
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import vn.projectb.vietnamese.VietnameseText
import kotlin.test.Test
import kotlin.test.assertEquals

/** Gõ tắt so phím thô bằng `encodeKeys`: phím đó gõ lại qua bộ gõ phải ra đúng từ, với mọi từ trong vi.dict. */
class EncodeKeysRoundTripTest {
    private val viFile = File("../../keyboard/src/main/assets/dict/vi.dict")

    @Test
    fun everyDictionaryWordRoundTripsThroughTheEngine() {
        assumeTrue(viFile.exists())
        val dict = viFile.inputStream().use { Dictionary.load(it) }
        for (method in InputMethod.entries) {
            for (newStyle in listOf(false, true)) {
                val engine = VietnameseEngine(EngineConfig(method = method, newToneStyle = newStyle))
                val failures = (0 until dict.size).map(dict::word).mapNotNull { stored ->
                    val word = VietnameseText.withToneStyle(stored, newStyle)
                    val keys = VietnameseText.encodeKeys(word, method)
                    engine.reset()
                    keys.forEach { engine.type(it) }
                    val typed = engine.finishWord()
                    if (typed == word) null else "$word ($keys → $typed)"
                }
                assertEquals(emptyList(), failures.take(20), "$method kiểu mới=$newStyle: ${failures.size} từ sai")
            }
        }
    }
}
