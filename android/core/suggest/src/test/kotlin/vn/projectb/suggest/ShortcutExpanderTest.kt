package vn.projectb.suggest

import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortcutExpanderTest {
    private val expander = ShortcutExpander()

    @Test
    fun expandsDefaults() {
        assertEquals("không", expander.expand("ko", "ko", InputMethod.TELEX))
        assertEquals("như thế nào", expander.expand("ntn", "ntn", InputMethod.TELEX))
        assertNull(expander.expand("không", "khoong", InputMethod.TELEX))
    }

    @Test
    fun followsCapitalization() {
        assertEquals("Không", expander.expand("Ko", "Ko", InputMethod.TELEX))
        assertEquals("KHÔNG", expander.expand("KO", "KO", InputMethod.TELEX))
        assertEquals("Số điện thoại", expander.expand("Sdt", "Sdt", InputMethod.TELEX))
    }

    @Test
    fun matchesStrokeAbbreviationsHoweverTheyWereTyped() {
        assertEquals("được", expander.expand("ddc", "ddc", InputMethod.TELEX))
        assertEquals("được", expander.expand("đc", "ddc", InputMethod.TELEX))
        assertEquals("được", expander.expand("d9c", "d9c", InputMethod.VNI))
        assertEquals("số điện thoại", expander.expand("sdt", "sdt", InputMethod.TELEX))
        assertEquals("số điện thoại", expander.expand("sddt", "sddt", InputMethod.TELEX))
        assertEquals("số điện thoại", expander.expand("sđt", "sđt", null))
    }

    @Test
    fun accentedWordDoesNotMatchTonelessForm() {
        assertNull(expander.expand("kó", "kos", InputMethod.TELEX))
    }

    @Test
    fun unaccentedWordOnlyMatchesShortcutsDifferingByStroke() {
        val custom = ShortcutExpander(mapOf("cà" to "cà phê", "đt" to "điện thoại"))
        assertEquals("cà phê", custom.expand("cà", "caf", InputMethod.TELEX))
        assertNull(custom.expand("ca", "ca", InputMethod.TELEX))
        assertEquals("điện thoại", custom.expand("dt", "dt", InputMethod.TELEX))
    }

    @Test
    fun userShortcutsReplaceDefaults() {
        val custom = ShortcutExpander(mapOf("hn" to "Hà Nội"))
        assertEquals("Hà Nội", custom.expand("hn", "hn", InputMethod.TELEX))
        assertNull(custom.expand("ko", "ko", InputMethod.TELEX))
        custom.update(mapOf("ko" to "không"))
        assertNull(custom.expand("hn", "hn", InputMethod.TELEX))
        assertEquals("không", custom.expand("ko", "ko", InputMethod.TELEX))
    }

    // Kiểu dấu đổi sau khi đặt chữ tắt (hoà ↔ hòa, thuỷ ↔ thủy): chữ tắt vẫn bung.
    @Test
    fun keysMatchAcrossToneStyles() {
        assertEquals("hoà bình", ShortcutExpander(mapOf("hoà" to "hoà bình")).expand("hòa", "hoaf", null))
        assertEquals("hoà bình", ShortcutExpander(mapOf("hòa" to "hoà bình")).expand("hoà", "hoaf", null))
        assertEquals("thuỷ thủ", ShortcutExpander(mapOf("thủy" to "thuỷ thủ")).expand("Thuỷ", "thuyr", null)?.lowercase())
    }
}
