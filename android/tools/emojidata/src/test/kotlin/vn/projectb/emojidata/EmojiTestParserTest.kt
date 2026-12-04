package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class EmojiTestParserTest {
    @Test
    fun keepsOnlyFullyQualifiedWithTheirGroup() {
        val sample = """
            # group: Smileys & Emotion

            # subgroup: face-smiling
            1F600                                                  ; fully-qualified     # 😀 E1.0 grinning face
            263A FE0F                                              ; fully-qualified     # ☺️ E0.6 smiling face
            263A                                                   ; unqualified         # ☺ E0.6 smiling face

            # group: Component
            1F3FB                                                  ; component           # 🏻 E1.0 light skin tone
        """.trimIndent()
        assertEquals(
            listOf(EmojiEntry("Smileys & Emotion", "😀"), EmojiEntry("Smileys & Emotion", "☺️")),
            EmojiTestParser.parse(sample.lineSequence()),
        )
    }
}
