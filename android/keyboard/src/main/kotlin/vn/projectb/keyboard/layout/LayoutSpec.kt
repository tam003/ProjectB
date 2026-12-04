package vn.projectb.keyboard.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class KeyCode {
    @SerialName("char") CHAR,
    @SerialName("shift") SHIFT,
    @SerialName("backspace") BACKSPACE,
    @SerialName("enter") ENTER,
    @SerialName("space") SPACE,
    @SerialName("symbols") SYMBOLS,
    @SerialName("symbols_shift") SYMBOLS_SHIFT,
    @SerialName("alphabet") ALPHABET,
    @SerialName("language") LANGUAGE,

    // Trang sửa văn bản.
    @SerialName("left") LEFT,
    @SerialName("right") RIGHT,
    @SerialName("up") UP,
    @SerialName("down") DOWN,
    @SerialName("home") HOME,
    @SerialName("end") END,
    @SerialName("select") SELECT,
    @SerialName("select_all") SELECT_ALL,
    @SerialName("copy") COPY,
    @SerialName("cut") CUT,
    @SerialName("paste") PASTE,

    // Hai nút ở phần trống khi gõ một tay; không nằm trong file bố cục nào, KeyboardGeometry tự thêm.
    @SerialName("one_handed_switch") ONE_HANDED_SWITCH,
    @SerialName("one_handed_exit") ONE_HANDED_EXIT,
    ;

    /** Giữ phím thì lặp lại thay vì nhấn giữ. */
    val repeats: Boolean get() = this == BACKSPACE || this == LEFT || this == RIGHT || this == UP || this == DOWN
}

@Serializable
data class KeySpec(
    val label: String? = null,
    val code: KeyCode = KeyCode.CHAR,
    val width: Float = 1f,
    /** Ký tự trong bảng nhấn giữ; ô đầu tiên nằm ngay trên phím nên nhấn giữ rồi thả là ra nó. */
    val popup: List<String> = emptyList(),
) {
    /** Chữ phụ vẽ ở góc phím: ô đầu của bảng nhấn giữ khi nó là số hay ký hiệu (chữ có dấu thì quá rối mắt). */
    val hint: String? get() = popup.firstOrNull()?.takeUnless { it.isEmpty() || it.first().isLetter() }
}

@Serializable
data class RowSpec(
    val keys: List<KeySpec>,
    val indent: Float = 0f,
) {
    /** Bề rộng của hàng tính theo đơn vị phím, gồm cả phần thụt hai bên. */
    val units: Float get() = indent * 2 + keys.fold(0f) { sum, key -> sum + key.width }
}

@Serializable
data class LayoutSpec(val rows: List<RowSpec>)

object LayoutParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): LayoutSpec = json.decodeFromString(LayoutSpec.serializer(), text)
}
