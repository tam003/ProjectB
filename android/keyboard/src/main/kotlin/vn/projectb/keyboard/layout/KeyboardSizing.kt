package vn.projectb.keyboard.layout

/** Chiều cao một hàng phím theo cài đặt; bàn phím thật và khung xem trước trong app dùng chung. Đơn vị: pixel. */
object KeyboardSizing {
    /** Thanh trên cùng cộng các hàng phím không chiếm quá phần này của chiều cao cửa sổ khi người dùng phóng to. */
    const val MAX_WINDOW_SHARE = 0.5f
    const val MIN_ROW_DP_PORTRAIT = 36f
    const val MIN_ROW_DP_LANDSCAPE = 30f

    fun rowHeight(baseRow: Float, heightPercent: Int, rows: Int, windowHeight: Float, topBar: Float, minRow: Float): Float {
        val desired = baseRow * heightPercent / 100f
        val fit = (windowHeight * MAX_WINDOW_SHARE - topBar) / rows.coerceAtLeast(1)
        // Chỉ chặn phần phóng to: ở mức mặc định, điện thoại nằm ngang thấp đã hơi quá 50% từ M2b và giữ nguyên.
        val limit = maxOf(baseRow, fit)
        return desired.coerceAtMost(limit).coerceAtLeast(minRow)
    }
}
