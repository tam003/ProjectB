package vn.projectb.vietnamese

enum class InputMethod { TELEX, VNI, VIQR }

data class EngineConfig(
    val method: InputMethod = InputMethod.TELEX,
    /** Kiểu mới: hoà, khoẻ, thuý. Kiểu cũ (mặc định): hòa, khỏe, thúy. */
    val newToneStyle: Boolean = false,
    val restoreInvalid: Boolean = true,
    val telexWAsU: Boolean = true,
    val telexBrackets: Boolean = false,
)

internal enum class Tone { NONE, SAC, HUYEN, HOI, NGA, NANG }

internal enum class Mark { NONE, CIRCUMFLEX, BREVE, HORN, STROKE }

/** Một chữ cái trong từ đang soạn. `base` luôn là chữ thường không dấu (a-z) hoặc ký tự gõ thẳng. */
internal data class Letter(val base: Char, val mark: Mark = Mark.NONE, val upper: Boolean = false) {
    val isVowel: Boolean get() = base in "aeiouy"
}
