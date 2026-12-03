package vn.projectb.keyboard.view

import vn.projectb.suggest.Suggestion

object SuggestionSlots {
    const val COUNT = 3

    /** Gợi ý tốt nhất ở giữa (dễ chạm nhất bằng ngón cái nào cũng được), thứ hai bên trái, thứ ba bên phải. */
    fun arrange(ranked: List<Suggestion>): List<Suggestion?> =
        listOf(ranked.getOrNull(1), ranked.getOrNull(0), ranked.getOrNull(2))

    /** Ô dưới toạ độ [x] của thanh rộng [width]; -1 khi thanh chưa có kích thước. */
    fun slotAt(x: Float, width: Int): Int =
        if (width <= 0) -1 else (x / width * COUNT).toInt().coerceIn(0, COUNT - 1)

    /** Điểm ([x], [y]) có nằm trong ô [slot] của thanh [width] x [height] không. */
    fun isInside(x: Float, y: Float, slot: Int, width: Int, height: Int): Boolean =
        slot >= 0 && x >= 0f && x < width && y >= 0f && y < height && slotAt(x, width) == slot
}
