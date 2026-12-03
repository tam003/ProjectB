package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TonePlacementTest {
    private fun letters(word: String) = word.map { VietChars.decompose(it).first }

    /** Đặt dấu [tone] vào từ không dấu thanh [word] rồi dựng lại thành chuỗi. */
    private fun place(word: String, tone: Tone = Tone.SAC, newStyle: Boolean = false): String {
        val letters = letters(word)
        val nucleus = assertNotNull(Nucleus.find(letters), "word=$word")
        val position = TonePlacement.position(letters, nucleus, newStyle)
        return letters.mapIndexed { i, l -> VietChars.render(l, if (i == position) tone else Tone.NONE) }.joinToString("")
    }

    @Test
    fun findsNucleus() {
        assertEquals(2..2, Nucleus.find(letters("qua")))
        assertEquals(2..2, Nucleus.find(letters("gia")))
        assertEquals(1..1, Nucleus.find(letters("gi")))
        assertEquals(2..4, Nucleus.find(letters("người")))
        assertEquals(1..2, Nucleus.find(letters("hoàn")))
        assertEquals(2..2, Nucleus.find(letters("giữ")))
        assertEquals(2..2, Nucleus.find(letters("quốc")))
        assertNull(Nucleus.find(letters("tr")))
        assertNull(Nucleus.find(letters("qu")))
    }

    @Test
    fun placesToneOnMarkedVowel() {
        assertEquals("người", place("ngươi", Tone.HUYEN))
        assertEquals("tuyến", place("tuyên"))
        assertEquals("mứa", place("mưa"))
        assertEquals("ướu", place("ươu"))
        assertEquals("thuở", place("thuơ", Tone.HOI))
        assertEquals("cứu", place("cưu"))
    }

    @Test
    fun placesToneByClusterShape() {
        assertEquals("múa", place("mua"))
        assertEquals("cháo", place("chao"))
        assertEquals("toán", place("toan"))
        assertEquals("oái", place("oai"))
        assertEquals("khuýu", place("khuyu"))
        assertEquals("quá", place("qua"))
        assertEquals("giá", place("gia"))
        assertEquals("gí", place("gi"))
    }

    @Test
    fun oldAndNewStyleOnlyDifferForOpenOaOeUy() {
        assertEquals("hóa", place("hoa"))
        assertEquals("hoá", place("hoa", newStyle = true))
        assertEquals("khỏe", place("khoe", Tone.HOI))
        assertEquals("khoẻ", place("khoe", Tone.HOI, newStyle = true))
        assertEquals("thúy", place("thuy"))
        assertEquals("thuý", place("thuy", newStyle = true))
        assertEquals("hoán", place("hoan"))
        assertEquals("hoán", place("hoan", newStyle = true))
    }
}
