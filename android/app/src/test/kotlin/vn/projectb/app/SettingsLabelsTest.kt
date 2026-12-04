package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsLabelsTest {
    @Test
    fun expiryLabels() {
        assertEquals(
            listOf("15 phút", "1 giờ", "1 ngày", "Không tự xoá"),
            KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.map(::expiryLabel),
        )
        assertEquals("90 phút", expiryLabel(90))
    }

    @Test
    fun longPressLabelInSeconds() {
        assertEquals("0,4 giây", longPressLabel(400))
        assertEquals("0,25 giây", longPressLabel(250))
    }

    @Test
    fun sliderSnapsToFiftyMilliseconds() {
        assertEquals(450, snapLongPress(437f))
        assertEquals(KeyboardSettings.MIN_LONG_PRESS_MS, snapLongPress(10f))
        assertEquals(KeyboardSettings.MAX_LONG_PRESS_MS, snapLongPress(5_000f))
    }
}
