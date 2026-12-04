package vn.projectb.keyboard.clipboard

import vn.projectb.keyboard.input.FieldPolicy

/** Có lưu chữ vừa chép vào bộ nhớ tạm không. Ô đang mở lúc chép là ô của app người dùng chép từ đó. */
object ClipboardCapture {
    fun allowed(enabled: Boolean, unlocked: Boolean, inputType: Int, imeOptions: Int, sensitive: Boolean): Boolean =
        enabled && unlocked && !sensitive && !FieldPolicy.isPrivate(inputType, imeOptions)
}
