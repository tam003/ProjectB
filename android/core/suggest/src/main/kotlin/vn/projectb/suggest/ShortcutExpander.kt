package vn.projectb.suggest

import java.util.Locale
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseText

/**
 * Gõ tắt: bung từ vừa chốt thành cụm từ đầy đủ. Bộ gõ hiện chữ tắt có `đ` theo nhiều cách (ddc là phím thô vì đc
 * không phải âm tiết; sđt không gõ ra được vì dd chỉ thành đ ở đầu từ), nên so cả phím thô, chữ tắt mã hoá theo
 * kiểu gõ, và dạng coi đ như d. Chỉ gọi từ luồng chính.
 */
class ShortcutExpander(shortcuts: Map<String, String> = DEFAULTS) {
    private var exact: Map<String, String> = emptyMap()
    private var stroked: Map<String, String> = emptyMap()
    private val encoded = HashMap<InputMethod, Map<String, String>>()

    init {
        update(shortcuts)
    }

    fun update(shortcuts: Map<String, String>) {
        exact = shortcuts.mapKeys { canonical(it.key) }
        // Chỉ bỏ qua khác biệt đ/d, không bỏ dấu khác: chữ tắt "cà" mà bung cả "ca" thì người dùng không gõ "ca" được.
        // Hai chữ tắt chỉ khác đ/d (dc, đc) thì chữ tắt viết bằng d được ưu tiên.
        stroked = buildMap {
            exact.entries.sortedBy { 'đ' in it.key }.forEach { putIfAbsent(unstroke(it.key), it.value) }
        }
        encoded.clear()
    }

    /** Cụm từ thay cho từ vừa chốt [visible] (gõ bằng phím [rawKeys] theo [method]; null khi không gõ tiếng Việt), hoặc null. */
    fun expand(visible: String, rawKeys: String, method: InputMethod?): String? {
        if (visible.isEmpty()) return null
        val shown = canonical(visible)
        val raw = rawKeys.lowercase(Locale.ROOT)
        val expansion = exact[shown]
            ?: exact[raw]
            ?: method?.let { encodedFor(it)[raw] }
            ?: stroked[unstroke(shown)]
            ?: return null
        return CasePattern.apply(visible, expansion)
    }

    private fun unstroke(word: String) = word.replace('đ', 'd')

    // Đưa cả chữ tắt và chữ gõ về kiểu dấu cũ như từ điển: đổi kiểu dấu (hoà ↔ hòa) sau khi đặt chữ tắt vẫn khớp.
    private fun canonical(word: String) = VietnameseText.withToneStyle(word.lowercase(Locale.ROOT), newStyle = false)

    private fun encodedFor(method: InputMethod): Map<String, String> = encoded.getOrPut(method) {
        exact.mapKeys { VietnameseText.encodeKeys(it.key, method).lowercase(Locale.ROOT) }
    }

    companion object {
        val DEFAULTS: Map<String, String> = linkedMapOf(
            "ko" to "không",
            "dc" to "được",
            "đc" to "được",
            "vs" to "với",
            "ntn" to "như thế nào",
            "bn" to "bao nhiêu",
            "mn" to "mọi người",
            "cx" to "cũng",
            "trc" to "trước",
            "sđt" to "số điện thoại",
        )
    }
}
