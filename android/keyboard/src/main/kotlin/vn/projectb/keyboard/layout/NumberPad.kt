package vn.projectb.keyboard.layout

import android.text.InputType

/**
 * Bàn phím số chỉ hiện dấu thập phân, dấu trừ khi ô nhập nhận chúng: ô không nhận thì bấm vào chẳng ra gì,
 * người dùng tưởng bàn phím hỏng. Phím 0 rộng ra lấp chỗ trống để hàng không bị hụt.
 */
object NumberPad {
    private const val DECIMAL = "."
    private const val MINUS = "-"

    fun adapt(layout: LayoutSpec, inputType: Int): LayoutSpec {
        val hidden = buildSet {
            if ((inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL) == 0) add(DECIMAL)
            if ((inputType and InputType.TYPE_NUMBER_FLAG_SIGNED) == 0) add(MINUS)
        }
        if (hidden.isEmpty()) return layout
        return LayoutSpec(layout.rows.map { widenZero(it, hidden) })
    }

    private fun widenZero(row: RowSpec, hidden: Set<String>): RowSpec {
        val removed = row.keys.filter { it.code == KeyCode.CHAR && it.label in hidden }
        if (removed.isEmpty()) return row
        val extra = removed.fold(0f) { sum, key -> sum + key.width }
        val keys = row.keys.filterNot { it in removed }.map { if (it.label == "0") it.copy(width = it.width + extra) else it }
        return row.copy(keys = keys)
    }
}
