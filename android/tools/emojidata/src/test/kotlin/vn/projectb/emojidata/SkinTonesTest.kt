package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class SkinTonesTest {
    private fun cp(vararg codes: Int) = codes.joinToString("") { String(Character.toChars(it)) }

    private val people = "People & Body"
    private val wave = cp(0x1F44B)
    private val point = cp(0x261D, 0xFE0F)
    private val holding = cp(0x1F9D1, 0x200D, 0x1F91D, 0x200D, 0x1F9D1)

    @Test
    fun groupsSingleToneVariantsUnderTheirBase() {
        val entries = listOf(
            EmojiEntry(people, wave),
            EmojiEntry(people, cp(0x1F44B, 0x1F3FB)),
            EmojiEntry(people, cp(0x1F44B, 0x1F3FD)),
            EmojiEntry(people, point),
            // Bản màu da của ☝️ không có FE0F.
            EmojiEntry(people, cp(0x261D, 0x1F3FB)),
            EmojiEntry(people, holding),
            EmojiEntry(people, cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FB)),
            // Hai người khác màu da: bỏ.
            EmojiEntry(people, cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FC)),
        )
        assertEquals(
            listOf(
                EmojiItem(people, wave, listOf(cp(0x1F44B, 0x1F3FB), cp(0x1F44B, 0x1F3FD))),
                EmojiItem(people, point, listOf(cp(0x261D, 0x1F3FB))),
                EmojiItem(people, holding, listOf(cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FB))),
            ),
            SkinTones.group(entries),
        )
    }

    @Test
    fun dropsComponentGroupAndOrphanTones() {
        val entries = listOf(
            EmojiEntry("Component", cp(0x1F3FB)),
            EmojiEntry(people, cp(0x1F44D, 0x1F3FB)),
        )
        assertEquals(emptyList(), SkinTones.group(entries))
    }
}
