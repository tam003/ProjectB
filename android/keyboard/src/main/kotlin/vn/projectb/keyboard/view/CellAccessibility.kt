package vn.projectb.keyboard.view

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper

/**
 * Cho TalkBack đọc và bấm từng ô của một view tự vẽ (thanh gợi ý, thanh công cụ): mỗi ô là một nút ảo có mô tả.
 * [cells] được hỏi lại mỗi lần vì nội dung thanh đổi theo từng phím gõ.
 */
internal class CellAccessibility(
    host: View,
    private val cells: () -> List<Cell>,
    private val onClick: (Int) -> Unit,
) : ExploreByTouchHelper(host) {
    data class Cell(val id: Int, val bounds: Rect, val description: String)

    override fun getVirtualViewAt(x: Float, y: Float): Int =
        cells().firstOrNull { it.bounds.contains(x.toInt(), y.toInt()) }?.id ?: INVALID_ID

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        cells().forEach { virtualViewIds += it.id }
    }

    @Suppress("DEPRECATION") // ExploreByTouchHelper vẫn bắt buộc đặt boundsInParent.
    override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        val cell = cells().firstOrNull { it.id == virtualViewId }
        if (cell == null) {
            // Ô vừa biến mất (gợi ý đổi) giữa lúc TalkBack hỏi: vẫn phải trả nút hợp lệ.
            node.contentDescription = ""
            node.setBoundsInParent(Rect())
            return
        }
        node.contentDescription = cell.description
        node.setBoundsInParent(cell.bounds)
        node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        node.isClickable = true
    }

    override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false
        if (cells().none { it.id == virtualViewId }) return false
        onClick(virtualViewId)
        sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
        return true
    }
}
