package vn.projectb.keyboard.layout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardGeometryTest {
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val geometry = KeyboardGeometry(qwerty, width = 1000f, rowHeight = 100f)

    @Test
    fun placesKeysByUnitWidth() {
        assertEquals(400f, geometry.height)
        val q = geometry.keys.first { it.spec.label == "q" }
        assertEquals(KeyBounds(0f, 0f, 100f, 100f), q.bounds)
        val a = geometry.keys.first { it.spec.label == "a" }
        assertEquals(KeyBounds(50f, 100f, 150f, 200f), a.bounds)
        val space = geometry.keys.first { it.spec.code == KeyCode.SPACE }
        assertEquals(KeyBounds(350f, 300f, 750f, 400f), space.bounds)
    }

    @Test
    fun hitTestingPicksContainingOrNearestKey() {
        assertEquals("q", geometry.keyAt(10f, 10f)?.spec?.label)
        assertEquals("a", geometry.keyAt(10f, 150f)?.spec?.label)
        assertEquals(KeyCode.ENTER, geometry.keyAt(999f, 399f)?.spec?.code)
        assertEquals("p", geometry.keyAt(995f, -20f)?.spec?.label)
        assertEquals(KeyCode.SPACE, geometry.keyAt(500f, 900f)?.spec?.code)
    }
}
