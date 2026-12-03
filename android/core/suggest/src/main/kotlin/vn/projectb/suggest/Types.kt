package vn.projectb.suggest

enum class Language { VI, EN }

enum class SuggestionKind {
    /** Chính chữ đang gõ, để người dùng giữ nguyên được. */
    TYPED,

    /** Từ bắt đầu bằng chữ đang gõ, hoặc chữ đang gõ thêm dấu (khong → không). */
    COMPLETION,

    /** Từ cách chữ đang gõ một lỗi gõ. */
    CORRECTION,

    /** Từ đoán tiếp sau dấu cách. */
    NEXT,
}

data class Suggestion(val text: String, val kind: SuggestionKind, val score: Double)
