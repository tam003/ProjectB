package vn.projectb.keyboard.layout

import kotlin.math.abs
import vn.projectb.data.OneHanded

data class KeyBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2
}

data class PlacedKey(val spec: KeySpec, val bounds: KeyBounds)

/**
 * Vị trí từng phím theo pixel. Bề rộng một đơn vị phím lấy theo hàng rộng nhất; hàng hẹp hơn được căn giữa.
 * Gõ một tay: phím dồn về một bên, dải trống bên kia có nút đổi bên (nửa trên) và nút thoát (nửa dưới).
 */
class KeyboardGeometry(
    layout: LayoutSpec,
    width: Float,
    private val rowHeight: Float,
    oneHanded: OneHanded = OneHanded.OFF,
) {
    private val rows: List<List<PlacedKey>>
    private val sideKeys: List<PlacedKey>
    private val sideLeft: Float
    private val sideRight: Float
    val height: Float = rowHeight * layout.rows.size
    val keys: List<PlacedKey>

    init {
        val keysWidth = if (oneHanded == OneHanded.OFF) width else width * ONE_HANDED_WIDTH
        val keysLeft = if (oneHanded == OneHanded.RIGHT) width - keysWidth else 0f
        val unit = keysWidth / (layout.rows.maxOfOrNull { it.units } ?: 1f)
        rows = layout.rows.mapIndexed { r, row ->
            val top = r * rowHeight
            var x = keysLeft + (keysWidth - row.units * unit) / 2 + row.indent * unit
            row.keys.map { key ->
                val right = x + key.width * unit
                PlacedKey(key, KeyBounds(x, top, right, top + rowHeight)).also { x = right }
            }
        }
        if (oneHanded == OneHanded.OFF) {
            sideLeft = 0f
            sideRight = 0f
            sideKeys = emptyList()
        } else {
            sideLeft = if (oneHanded == OneHanded.RIGHT) 0f else keysWidth
            sideRight = if (oneHanded == OneHanded.RIGHT) keysLeft else width
            val middle = height / 2
            sideKeys = listOf(
                PlacedKey(SWITCH_KEY, KeyBounds(sideLeft, 0f, sideRight, middle)),
                PlacedKey(EXIT_KEY, KeyBounds(sideLeft, middle, sideRight, height)),
            )
        }
        keys = rows.flatten() + sideKeys
    }

    /** Chạm ngoài mọi phím (phần thụt đầu hàng, mép trên/dưới) vẫn chọn phím gần nhất trong hàng đó. */
    fun keyAt(x: Float, y: Float): PlacedKey? {
        if (sideKeys.isNotEmpty() && x >= sideLeft && x < sideRight) return if (y < height / 2) sideKeys[0] else sideKeys[1]
        if (rows.isEmpty()) return null
        val row = rows[(y / rowHeight).toInt().coerceIn(0, rows.lastIndex)]
        return row.firstOrNull { x >= it.bounds.left && x < it.bounds.right }
            ?: row.minByOrNull { abs(it.bounds.centerX - x) }
    }

    companion object {
        /** Phần bề ngang dành cho phím khi gõ một tay; chỉnh sau khi thử trên máy thật. */
        const val ONE_HANDED_WIDTH = 0.8f
        val SWITCH_KEY = KeySpec(code = KeyCode.ONE_HANDED_SWITCH)
        val EXIT_KEY = KeySpec(code = KeyCode.ONE_HANDED_EXIT)
    }
}
