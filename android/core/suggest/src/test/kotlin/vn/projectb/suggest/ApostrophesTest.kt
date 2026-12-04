package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApostrophesTest {
    // ’ ʼ ‘ ‛ ´ ` : bàn phím, app và chữ dán vào dùng đủ kiểu cho cùng một dấu nháy trong từ.
    private val variants = listOf("\u2019", "\u02BC", "\u2018", "\u201B", "\u00B4", "`")

    @Test
    fun everyVariantBecomesStraightApostrophe() {
        for (a in variants) {
            assertTrue(Apostrophes.isApostrophe(a[0]), a)
            assertEquals("don't", Apostrophes.normalize("don${a}t"), a)
        }
        assertTrue(Apostrophes.isApostrophe(Apostrophes.STRAIGHT))
        assertFalse(Apostrophes.isApostrophe('"'))
        assertEquals("không", Apostrophes.normalize("không"))
    }
}
