package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Ô chữ dùng chung cho lưới emoji và dòng kết quả tìm. [cellWidth] là MATCH_PARENT khi lưới chia đều cột. */
internal class EmojiCellAdapter(
    private val cellWidth: Int,
    private val cellHeight: Int,
    private var textColor: Int,
    private val onClick: (String) -> Unit,
    private val onLongClick: (View, String) -> Boolean = { _, _ -> false },
) : RecyclerView.Adapter<EmojiCellAdapter.Holder>() {
    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

    @SuppressLint("NotifyDataSetChanged")
    fun setTextColor(color: Int) {
        if (textColor == color) return
        textColor = color
        notifyDataSetChanged()
    }

    var items: List<String> = emptyList()
        // Danh sách thay cả loạt khi đổi nhóm, tính khác biệt không có lợi gì.
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    /** Cỡ chữ (sp): emoji to, mặt chữ nhỏ để vừa ô rộng. */
    var textSizeSp: Float = 26f

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(cellWidth, cellHeight)
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(textColor)
            isClickable = true
            isLongClickable = true
        }
        val holder = Holder(view)
        view.setOnClickListener { holder.current()?.let(onClick) }
        view.setOnLongClickListener { v -> holder.current()?.let { onLongClick(v, it) } ?: false }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.text.text = items[position]
        holder.text.contentDescription = items[position]
        holder.text.setTextColor(textColor)
        holder.text.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
    }

    private fun Holder.current(): String? = items.getOrNull(bindingAdapterPosition)
}
