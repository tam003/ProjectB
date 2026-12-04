package vn.projectb.keyboard.ime

import android.content.ClipboardManager
import android.content.Context
import android.util.Log

/**
 * Báo chữ vừa được chép. Từ Android 10 chỉ bàn phím đang dùng và app đang mở được đọc clipboard, nên chỉ bắt được
 * khi bàn phím của mình là bàn phím mặc định: đúng là lúc cần.
 */
class ClipboardWatcher(context: Context, private val onClip: (text: String, sensitive: Boolean) -> Unit) {
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private var listening = false
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { read() }

    fun start() {
        if (listening || manager == null) return
        manager.addPrimaryClipChangedListener(listener)
        listening = true
    }

    fun stop() {
        if (!listening) return
        manager?.removePrimaryClipChangedListener(listener)
        listening = false
    }

    private fun read() {
        val clip = try {
            manager?.primaryClip
        } catch (e: SecurityException) {
            // Hệ thống từ chối khi mình không còn là bàn phím mặc định.
            Log.w(TAG, "Không đọc được clipboard", e)
            null
        } ?: return
        if (clip.itemCount == 0) return
        // Chỉ lấy chữ có sẵn; coerceToText sẽ mở cả URI nội dung của app khác.
        val text = clip.getItemAt(0).text?.toString() ?: return
        val sensitive = clip.description?.extras?.getBoolean(EXTRA_IS_SENSITIVE) == true
        onClip(text, sensitive)
    }

    companion object {
        private const val TAG = "ClipboardWatcher"

        // ClipDescription.EXTRA_IS_SENSITIVE chỉ có từ API 33, nhưng app cũ hơn cũng đặt đúng khoá này.
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
