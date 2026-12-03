package vn.projectb.keyboard.layout

import kotlin.math.abs

data class KeyBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2
}

data class PlacedKey(val spec: KeySpec, val bounds: KeyBounds)

/** Vị trí từng phím theo pixel. Bề rộng một đơn vị phím lấy theo hàng rộng nhất; hàng hẹp hơn được căn giữa. */
class KeyboardGeometry(layout: LayoutSpec, width: Float, private val rowHeight: Float) {
    private val rows: List<List<PlacedKey>>
    val keys: List<PlacedKey>
    val height: Float = rowHeight * layout.rows.size

    init {
        val unit = width / (layout.rows.maxOfOrNull { it.units } ?: 1f)
        rows = layout.rows.mapIndexed { r, row ->
            val top = r * rowHeight
            var x = (width - row.units * unit) / 2 + row.indent * unit
            row.keys.map { key ->
                val right = x + key.width * unit
                PlacedKey(key, KeyBounds(x, top, right, top + rowHeight)).also { x = right }
            }
        }
        keys = rows.flatten()
    }

    /** Chạm ngoài mọi phím (phần thụt đầu hàng, mép trên/dưới) vẫn chọn phím gần nhất trong hàng đó. */
    fun keyAt(x: Float, y: Float): PlacedKey? {
        if (rows.isEmpty()) return null
        val row = rows[(y / rowHeight).toInt().coerceIn(0, rows.lastIndex)]
        return row.firstOrNull { x >= it.bounds.left && x < it.bounds.right }
            ?: row.minByOrNull { abs(it.bounds.centerX - x) }
    }
}
