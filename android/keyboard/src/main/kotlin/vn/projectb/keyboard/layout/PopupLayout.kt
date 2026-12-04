package vn.projectb.keyboard.layout

/**
 * Vị trí các ô của bảng nhấn giữ. Ô 0 luôn nằm ngay trên phím (nhấn giữ rồi thả là chọn nó), kể cả khi bảng phải dời
 * vào trong vì phím sát mép màn hình. Các ô sau lấp các vị trí còn lại theo thứ tự trái sang phải, hàng gần phím trước:
 * ngón đang ở dưới nên hàng gần phím nhất phải chứa các ô đầu.
 */
class PopupLayout(
    val labels: List<String>,
    key: KeyBounds,
    val cellWidth: Float,
    val cellHeight: Float,
    areaWidth: Float,
    minTop: Float,
    maxColumns: Int = MAX_COLUMNS,
) {
    init {
        require(labels.isNotEmpty()) { "Bảng nhấn giữ phải có ít nhất một ô" }
    }

    val columns: Int = minOf(labels.size, maxColumns)
    val rows: Int = (labels.size + columns - 1) / columns
    val width: Float = columns * cellWidth
    val height: Float = rows * cellHeight
    val left: Float = (key.centerX - cellWidth / 2).coerceAtMost(areaWidth - width).coerceAtLeast(0f)
    val top: Float = maxOf(key.top - height, minTop)

    /** Cột (ở hàng dưới cùng) chứa ô 0: cột nằm trên tâm phím. */
    val anchorColumn: Int = ((key.centerX - left) / cellWidth).toInt().coerceIn(0, columns - 1)

    fun cell(index: Int): KeyBounds {
        val position = positionOf(index)
        val row = position / columns
        val col = position % columns
        val cellTop = top + height - (row + 1) * cellHeight
        val cellLeft = left + col * cellWidth
        return KeyBounds(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight)
    }

    /** Ô dưới ngón; ngón ra ngoài bảng thì lấy ô gần nhất, để trượt quá tay vẫn chọn được ô ở mép. */
    fun indexAt(x: Float, y: Float): Int {
        val col = ((x - left) / cellWidth).toInt().coerceIn(0, columns - 1)
        val row = ((top + height - y) / cellHeight).toInt().coerceIn(0, rows - 1)
        return indexOfPosition((row * columns + col).coerceAtMost(labels.lastIndex))
    }

    // Vị trí đánh số từ trái sang phải, hàng dưới trước. Ô 0 nhảy lên vị trí anchorColumn; ô 1..anchorColumn lùi
    // về vị trí 0..anchorColumn-1; các ô sau giữ nguyên. Hàng dưới luôn đầy (columns ô) nên anchorColumn < số ô.
    private fun positionOf(index: Int): Int = when {
        index == 0 -> anchorColumn
        index <= anchorColumn -> index - 1
        else -> index
    }

    private fun indexOfPosition(position: Int): Int = when {
        position == anchorColumn -> 0
        position < anchorColumn -> position + 1
        else -> position
    }

    companion object {
        // 18 chữ của a/o vừa hai hàng; 9 ô vẫn vừa màn hình hẹp nhất (ô bằng bề rộng một phím).
        const val MAX_COLUMNS = 9
    }
}
