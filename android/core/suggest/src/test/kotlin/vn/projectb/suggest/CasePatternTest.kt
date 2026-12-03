package vn.projectb.suggest

import kotlin.test.Test
import kotlin.test.assertEquals

class CasePatternTest {
    @Test
    fun followsSourceCapitalization() {
        assertEquals("không", CasePattern.apply("ko", "không"))
        assertEquals("Không", CasePattern.apply("Ko", "không"))
        assertEquals("KHÔNG", CasePattern.apply("KO", "không"))
        assertEquals("Như thế nào", CasePattern.apply("Ntn", "như thế nào"))
        assertEquals("NHƯ THẾ NÀO", CasePattern.apply("NTN", "như thế nào"))
        // Một chữ hoa đứng một mình là viết hoa chữ đầu, không phải viết hoa cả từ.
        assertEquals("Được", CasePattern.apply("Đ", "được"))
    }
}
