package vn.projectb.keyboard.layout

import kotlin.test.Test
import kotlin.test.assertEquals

class PopupLayoutTest {
    // Phím rộng 40, cao 50, hàng thứ hai (top = 50).
    private val key = KeyBounds(left = 100f, top = 50f, right = 140f, bottom = 100f)

    private fun layout(count: Int, key: KeyBounds = this.key, minTop: Float = -1_000f) =
        PopupLayout(List(count) { "$it" }, key, cellWidth = 40f, cellHeight = 50f, areaWidth = 400f, minTop = minTop, maxColumns = 4)

    @Test
    fun firstCellSitsRightAboveTheKey() {
        val popup = layout(3)
        assertEquals(KeyBounds(100f, 0f, 140f, 50f), popup.cell(0))
        assertEquals(KeyBounds(140f, 0f, 180f, 50f), popup.cell(1))
        assertEquals(0, popup.indexAt(120f, 25f))
    }

    @Test
    fun clampedPopupKeepsFirstCellAboveTheKey() {
        // Phím sát mép phải: bảng dời sang trái, nhưng ô 0 vẫn ở cột ngay trên phím, các ô sau lấp cột còn lại.
        val popup = layout(3, key = KeyBounds(360f, 50f, 400f, 100f))
        assertEquals(280f, popup.left)
        assertEquals(KeyBounds(360f, 0f, 400f, 50f), popup.cell(0))
        assertEquals(KeyBounds(280f, 0f, 320f, 50f), popup.cell(1))
        assertEquals(KeyBounds(320f, 0f, 360f, 50f), popup.cell(2))
        assertEquals(0, popup.indexAt(380f, 25f))
        assertEquals(1, popup.indexAt(290f, 25f))
    }

    @Test
    fun anchorColumnOnWrappedPopup() {
        // 6 ô, 4 cột, phím sát mép phải: ô 0 ở cột 3 hàng dưới; ô 1..3 lấp cột 0..2; hàng trên là ô 4, 5.
        val popup = layout(6, key = KeyBounds(360f, 50f, 400f, 100f))
        assertEquals(240f, popup.left)
        assertEquals(KeyBounds(360f, 0f, 400f, 50f), popup.cell(0))
        assertEquals(KeyBounds(240f, 0f, 280f, 50f), popup.cell(1))
        assertEquals(KeyBounds(240f, -50f, 280f, 0f), popup.cell(4))
        assertEquals(0, popup.indexAt(1_000f, 25f))
        // Hàng trên chỉ có cột 0, 1: chỉ quá sang phải vẫn là ô cuối.
        assertEquals(5, popup.indexAt(1_000f, -25f))
    }

    @Test
    fun wrapsUpwardWithFirstRowNearestTheKey() {
        val popup = layout(6)
        assertEquals(4, popup.columns)
        assertEquals(2, popup.rows)
        assertEquals(-50f, popup.top)
        assertEquals(KeyBounds(100f, 0f, 140f, 50f), popup.cell(0))
        assertEquals(KeyBounds(100f, -50f, 140f, 0f), popup.cell(4))
    }

    @Test
    fun indexAtClampsOutsideAndToLastItem() {
        val popup = layout(6)
        assertEquals(0, popup.indexAt(-500f, 500f))
        assertEquals(3, popup.indexAt(1_000f, 25f))
        // Hàng trên chỉ có ô 4 và 5: chỉ sang phải quá ô 5 vẫn là ô 5.
        assertEquals(5, popup.indexAt(1_000f, -25f))
        assertEquals(4, popup.indexAt(110f, -1_000f))
    }

    @Test
    fun doesNotRiseAboveMinTop() {
        val popup = layout(6, minTop = -20f)
        assertEquals(-20f, popup.top)
        assertEquals(KeyBounds(100f, 30f, 140f, 80f), popup.cell(0))
    }
}
