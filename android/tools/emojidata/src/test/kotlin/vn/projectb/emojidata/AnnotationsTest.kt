package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationsTest {
    @Test
    fun readsTtsThenDefaultLowercasedWithoutDuplicates() {
        val json = """
            {"annotations":{"identity":{"language":"vi"},"annotations":{
              "☺":{"default":["Mặt","cười","mặt cười"],"tts":["mặt cười"]},
              "😀":{"default":["cười"],"tts":["mặt cười toe toét"]}
            }}}
        """.trimIndent()
        assertEquals(
            mapOf("☺" to listOf("mặt cười", "mặt", "cười"), "😀" to listOf("mặt cười toe toét", "cười")),
            Annotations.parse(json),
        )
    }

    @Test
    fun readsDerivedFileAndDropsVariationSelectorFromKeys() {
        // Khoá là U+2764 U+FE0F U+200D U+1F525; JSON tự giải mã các mã thoát.
        val json = """{"annotationsDerived":{"annotations":{"\u2764\uFE0F\u200D\uD83D\uDD25":{"default":["tim"],"tts":["trái tim bốc lửa"]}}}}"""
        assertEquals(mapOf("\u2764\u200D\uD83D\uDD25" to listOf("trái tim bốc lửa", "tim")), Annotations.parse(json))
    }

    @Test
    fun mergeKeepsOrderAndDropsDuplicates() {
        val merged = Annotations.merge(mapOf("😀" to listOf("cười")), mapOf("😀" to listOf("cười", "vui"), "👋" to listOf("chào")))
        assertEquals(mapOf("😀" to listOf("cười", "vui"), "👋" to listOf("chào")), merged)
    }
}
