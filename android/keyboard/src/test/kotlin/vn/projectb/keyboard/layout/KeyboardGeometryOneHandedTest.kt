package vn.projectb.keyboard.layout

import vn.projectb.data.OneHanded
import kotlin.test.Test
import kotlin.test.assertEquals

// Hai hàng 10 phím, rộng 1000, hàng cao 50: cao cả thảy 100.
class KeyboardGeometryOneHandedTest {
    private val layout = LayoutSpec(
        listOf(
            RowSpec((0 until 10).map { KeySpec(label = "$it") }),
            RowSpec((0 until 10).map { KeySpec(label = "${'a' + it}") }),
        ),
    )

    @Test
    fun offUsesFullWidthAndHasNoSideButtons() {
        val g = KeyboardGeometry(layout, 1000f, 50f)
        assertEquals(0f, g.keys.first().bounds.left)
        assertEquals(1000f, g.keys[9].bounds.right)
        assertEquals(20, g.keys.size)
    }

    @Test
    fun rightSqueezesKeysRightAndPutsButtonsLeft() {
        val g = KeyboardGeometry(layout, 1000f, 50f, OneHanded.RIGHT)
        assertEquals(200f, g.keys.first().bounds.left, 0.01f)
        assertEquals(1000f, g.keys[9].bounds.right, 0.01f)
        assertEquals(22, g.keys.size)
        assertEquals(KeyCode.ONE_HANDED_SWITCH, g.keyAt(100f, 10f)?.spec?.code)
        assertEquals(KeyCode.ONE_HANDED_EXIT, g.keyAt(100f, 90f)?.spec?.code)
        assertEquals("0", g.keyAt(210f, 10f)?.spec?.label)
    }

    @Test
    fun leftMirrors() {
        val g = KeyboardGeometry(layout, 1000f, 50f, OneHanded.LEFT)
        assertEquals(0f, g.keys.first().bounds.left, 0.01f)
        assertEquals(800f, g.keys[9].bounds.right, 0.01f)
        assertEquals(KeyCode.ONE_HANDED_SWITCH, g.keyAt(900f, 10f)?.spec?.code)
        assertEquals(KeyCode.ONE_HANDED_EXIT, g.keyAt(900f, 60f)?.spec?.code)
        assertEquals("9", g.keyAt(790f, 10f)?.spec?.label)
    }
}
