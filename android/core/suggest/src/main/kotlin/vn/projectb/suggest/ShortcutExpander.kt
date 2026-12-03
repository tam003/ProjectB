package vn.projectb.suggest

import java.util.Locale
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseText

/**
 * Gõ tắt: bung từ vừa chốt thành cụm từ đầy đủ. Bộ gõ hiện chữ tắt có `đ` theo nhiều cách (ddc là phím thô vì đc
 * không phải âm tiết; sđt không gõ ra được vì dd chỉ thành đ ở đầu từ), nên so cả phím thô, chữ tắt mã hoá theo
 * kiểu gõ, và dạng không dấu. Chỉ gọi từ luồng chính.
 */
class ShortcutExpander(shortcuts: Map<String, String> = DEFAULTS) {
    private var exact: Map<String, String> = emptyMap()
    private var toneless: Map<String, String> = emptyMap()
    private val encoded = HashMap<InputMethod, Map<String, String>>()

    init {
        update(shortcuts)
    }

    fun update(shortcuts: Map<String, String>) {
        exact = shortcuts.mapKeys { it.key.lowercase(Locale.ROOT) }
        // Hai chữ tắt trùng dạng không dấu (dc, đc) thì chữ tắt vốn không dấu được ưu tiên.
        toneless = buildMap {
            exact.entries.sortedBy { Toneless.key(it.key) != it.key }.forEach { putIfAbsent(Toneless.key(it.key), it.value) }
        }
        encoded.clear()
    }

    /** Cụm từ thay cho từ vừa chốt [visible] (gõ bằng phím [rawKeys] theo [method]; null khi không gõ tiếng Việt), hoặc null. */
    fun expand(visible: String, rawKeys: String, method: InputMethod?): String? {
        if (visible.isEmpty()) return null
        val shown = visible.lowercase(Locale.ROOT)
        val raw = rawKeys.lowercase(Locale.ROOT)
        val expansion = exact[shown]
            ?: exact[raw]
            ?: method?.let { encodedFor(it)[raw] }
            // "kó" là người dùng chủ ý gõ dấu, không phải "ko": chỉ so dạng không dấu khi chữ chốt chưa có dấu nào.
            ?: toneless[shown]?.takeIf { Toneless.key(shown) == shown }
            ?: return null
        return CasePattern.apply(visible, expansion)
    }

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
