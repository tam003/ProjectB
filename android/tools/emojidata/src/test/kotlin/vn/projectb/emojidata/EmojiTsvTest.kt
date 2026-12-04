package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class EmojiTsvTest {
    @Test
    fun writesOneLinePerEmojiLookingUpKeywordsWithoutVariationSelector() {
        val items = listOf(
            EmojiItem("Smileys & Emotion", "☺️", emptyList()),
            EmojiItem("People & Body", "👋", listOf("👋🏻", "👋🏽")),
        )
        val vi = mapOf("☺" to listOf("mặt cười", "vui|vẻ"), "👋" to listOf("vẫy tay"))
        val en = mapOf("👋" to listOf("waving\thand"))
        val lines = EmojiTsv.write(items, vi, en, source = "thử").lines().filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals(
            listOf(
                "Smileys & Emotion\t☺️\t\tmặt cười|vui vẻ\t",
                "People & Body\t👋\t👋🏻 👋🏽\tvẫy tay\twaving hand",
            ),
            lines,
        )
    }
}
