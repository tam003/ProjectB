package vn.projectb.keyboard.layout

import kotlin.test.Test
import kotlin.test.assertEquals

// Mọi số tính theo dp với mật độ 1. Thanh trên cùng 40 khi dọc, 32 khi ngang.
class KeyboardSizingTest {
    private fun row(base: Float = 54f, percent: Int, rows: Int = 4, window: Float, top: Float = 40f, min: Float = 36f) =
        KeyboardSizing.rowHeight(base, percent, rows, window, top, min)

    @Test
    fun defaultIsUnchanged() {
        assertEquals(54f, row(percent = 100, window = 640f))
    }

    @Test
    fun tallPhoneGrowsFully() {
        assertEquals(70.2f, row(percent = 130, window = 914f), 0.01f)
    }

    // (640 / 2 - 40) / 4 = 70.
    @Test
    fun smallPhoneStopsAtHalfWindow() {
        assertEquals(70f, row(percent = 130, window = 640f), 0.01f)
    }

    // (640 / 2 - 40) / 5 = 56: cùng phần trăm nhưng có hàng số (VNI) thì mỗi hàng thấp hơn.
    @Test
    fun fiveRowsShareTheSameLimit() {
        assertEquals(56f, row(percent = 130, rows = 5, window = 640f), 0.01f)
    }

    @Test
    fun shrinkingIsNeverLimited() {
        assertEquals(43.2f, row(percent = 80, window = 640f), 0.01f)
    }

    // Nằm ngang: (360 / 2 - 32) / 4 = 37 < 40. Mặc định giữ 40 như M2b, phóng to thì không cao thêm.
    @Test
    fun lowLandscapeKeepsDefaultButDoesNotGrow() {
        assertEquals(40f, row(base = 40f, percent = 100, window = 360f, top = 32f, min = 30f))
        assertEquals(40f, row(base = 40f, percent = 130, window = 360f, top = 32f, min = 30f))
        assertEquals(32f, row(base = 40f, percent = 80, window = 360f, top = 32f, min = 30f), 0.01f)
    }

    @Test
    fun minimumWins() {
        assertEquals(36f, row(base = 40f, percent = 80, window = 640f))
    }
}
