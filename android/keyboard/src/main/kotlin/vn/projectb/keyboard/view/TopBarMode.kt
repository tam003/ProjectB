package vn.projectb.keyboard.view

/** Thanh trên cùng đang hiện gì. */
enum class TopBarMode {
    SUGGESTIONS,
    TOOLBAR,
    SEARCH,
    ;

    companion object {
        /**
         * Đang tìm thì luôn hiện thanh tìm; có gợi ý thì hiện gợi ý trừ khi người dùng bấm nút mở thanh công cụ.
         * Không có gợi ý (kể cả khi tắt gợi ý hay ô nhập không cho gợi ý) thì hiện thanh công cụ.
         */
        fun of(searching: Boolean, hasSuggestions: Boolean, toolbarRequested: Boolean): TopBarMode = when {
            searching -> SEARCH
            hasSuggestions && !toolbarRequested -> SUGGESTIONS
            else -> TOOLBAR
        }
    }
}
