package vn.projectb.vietnamese

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VietCharsTest {
    private val all = "aáàảãạăắằẳẵặâấầẩẫậeéèẻẽẹêếềểễệiíìỉĩịoóòỏõọôốồổỗộơớờởỡợuúùủũụưứừửữựyýỳỷỹỵđ"

    @Test
    fun rendersMarkAndTone() {
        assertEquals('á', VietChars.render(Letter('a'), Tone.SAC))
        assertEquals('ợ', VietChars.render(Letter('o', Mark.HORN), Tone.NANG))
        assertEquals('Đ', VietChars.render(Letter('d', Mark.STROKE, upper = true), Tone.NONE))
        assertEquals('Ừ', VietChars.render(Letter('u', Mark.HORN, upper = true), Tone.HUYEN))
        assertEquals('b', VietChars.render(Letter('b'), Tone.SAC))
    }

    @Test
    fun decomposesCharacters() {
        assertEquals(Letter('o', Mark.HORN, upper = true) to Tone.NANG, VietChars.decompose('Ợ'))
        assertEquals(Letter('b') to Tone.NONE, VietChars.decompose('b'))
        assertEquals(Letter('d', Mark.STROKE) to Tone.NONE, VietChars.decompose('đ'))
    }

    @Test
    fun roundTripsEveryVietnameseLetter() {
        for (c in all + all.uppercase()) {
            val (letter, tone) = VietChars.decompose(c)
            assertEquals(c, VietChars.render(letter, tone), "char=$c")
        }
    }

    @Test
    fun tableIsPrecomposedUnicode() {
        assertTrue(Normalizer.isNormalized(all, Normalizer.Form.NFC))
        assertEquals(all.length, all.codePointCount(0, all.length))
    }
}
