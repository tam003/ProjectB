package vn.projectb.data

import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyboardSettingsTest {
    @Test
    fun vniAlwaysShowsNumberRow() {
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VNI, numberRow = false).numberRowShown)
        assertFalse(KeyboardSettings(inputMethod = InputMethod.TELEX, numberRow = false).numberRowShown)
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VIQR, numberRow = true).numberRowShown)
    }

    @Test
    fun toggleRemembersLastSide() {
        val left = KeyboardSettings().withOneHanded(OneHanded.LEFT)
        assertEquals(HandSide.LEFT, left.oneHandedSide)
        val off = left.toggledOneHanded()
        assertEquals(OneHanded.OFF, off.oneHanded)
        assertEquals(HandSide.LEFT, off.oneHandedSide)
        assertEquals(OneHanded.LEFT, off.toggledOneHanded().oneHanded)
    }

    @Test
    fun toggleDefaultsToRight() {
        assertEquals(OneHanded.RIGHT, KeyboardSettings().toggledOneHanded().oneHanded)
    }

    @Test
    fun switchSideOnlyWhileOneHanded() {
        val right = KeyboardSettings().withOneHanded(OneHanded.RIGHT)
        assertEquals(OneHanded.LEFT, right.switchedOneHandedSide().oneHanded)
        assertEquals(HandSide.LEFT, right.switchedOneHandedSide().oneHandedSide)
        assertEquals(OneHanded.OFF, KeyboardSettings().switchedOneHandedSide().oneHanded)
    }
}
