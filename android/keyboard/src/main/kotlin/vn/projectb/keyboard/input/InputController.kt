package vn.projectb.keyboard.input

import vn.projectb.suggest.Language
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.VietnameseEngine

/** Những gì được bật ở ô nhập hiện tại: đã gộp cài đặt, chính sách ô nhập và trạng thái khoá máy. */
data class SuggestionFlags(
    val suggestions: Boolean = false,
    val autocorrect: Boolean = false,
    val shortcuts: Boolean = false,
    val learning: Boolean = false,
) {
    val any: Boolean get() = suggestions || autocorrect || shortcuts || learning
}

fun interface SuggestionListener {
    fun onSuggestions(suggestions: List<Suggestion>)
}

class InputController(
    private val engine: VietnameseEngine,
    private val editor: EditorPort,
    private val suggester: Suggester = Suggester(),
    private val shortcuts: ShortcutExpander = ShortcutExpander(emptyMap()),
) {
    /** Lần thay chữ khi chốt (gõ tắt, tự sửa) còn hoàn tác được bằng một lần xoá lùi. */
    private data class Revert(
        val original: String,
        val replacement: String,
        val separator: String,
        val learnOriginal: Boolean,
    )

    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
            refreshSuggestions()
        }

    var fieldAllowsVietnamese: Boolean = true

    var flags: SuggestionFlags = SuggestionFlags()
        set(value) {
            if (field == value) return
            field = value
            refreshSuggestions()
        }

    var suggestionListener: SuggestionListener? = null

    /** Lỗi khi tính gợi ý chỉ làm mất gợi ý của lần đó, không được làm hỏng chữ đang gõ. */
    var onSuggestionError: (RuntimeException) -> Unit = {}

    val isVietnameseActive: Boolean get() = vietnameseEnabled && fieldAllowsVietnamese

    val isComposing: Boolean get() = engine.composing.isNotEmpty() || plain.isNotEmpty()

    // Từ đang soạn khi không gõ tiếng Việt: chữ giữ nguyên như phím bấm, soạn chỉ để có gợi ý và tự sửa.
    private val plain = StringBuilder()

    /** Từ vừa chốt bằng dấu cách: ngữ cảnh để gợi ý và đoán từ tiếp theo. Null khi không chắc từ trước là gì. */
    private var previousWord: String? = null

    private var pendingRevert: Revert? = null

    private val composingText: String get() = if (plain.isNotEmpty()) plain.toString() else engine.composing

    private val language: Language get() = if (isVietnameseActive) Language.VI else Language.EN

    fun onCharacter(text: String) {
        pendingRevert = null
        val c = text.singleOrNull()
        when {
            c != null && isVietnameseActive && engine.accepts(c) -> {
                if (!isComposing && c.isLetter()) reopenWordBeforeCursor()
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                commitPending()
                editor.commit(text)
                previousWord = null
                refreshSuggestions()
            }
        }
    }

    fun onBackspace() {
        if (revertReplacement()) {
            refreshSuggestions()
            return
        }
        if (reopenAfterSpace()) {
            refreshSuggestions()
            return
        }
        if (!isComposing) {
            editor.deleteBackward()
            previousWord = null
            refreshSuggestions()
            return
        }
        val rest = if (plain.isNotEmpty()) {
            plain.setLength(plain.length - 1)
            plain.toString()
        } else {
            engine.backspace()
        }
        editor.setComposing(rest)
        if (rest.isEmpty()) editor.finishComposing()
        refreshSuggestions()
    }

    fun onEnter() {
        pendingRevert = null
        commitPending()
        editor.performEnter()
        previousWord = null
        refreshSuggestions()
    }

    /** Chọn gợi ý: thay từ đang soạn (nếu có) bằng gợi ý, thêm dấu cách rồi đoán từ tiếp theo. */
    fun onSuggestionPicked(suggestion: Suggestion) {
        pendingRevert = null
        val prev = previousWord
        if (isComposing) {
            editor.setComposing(suggestion.text)
            editor.finishComposing()
            engine.reset()
            plain.clear()
        } else {
            editor.commit(suggestion.text)
        }
        editor.commit(" ")
        learn(prev, suggestion.text)
        previousWord = suggestion.text
        refreshSuggestions()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        if (!isComposing) return
        val shown = composingText
        val final = takeFinalWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        pendingRevert = null
        if (isComposing) {
            editor.finishComposing()
            engine.reset()
            plain.clear()
        }
        previousWord = null
        refreshSuggestions()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        pendingRevert = null
        engine.reset()
        plain.clear()
        previousWord = null
        refreshSuggestions()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
    }

    /** Tính lại gợi ý cho trạng thái hiện tại và báo cho thanh gợi ý (cả khi từ điển vừa nạp xong). */
    fun refreshSuggestions() {
        val listener = suggestionListener ?: return
        val suggestions = if (!flags.suggestions) {
            emptyList()
        } else {
            guarded(emptyList()) {
                val includeEnglish = isVietnameseActive && engine.looksForeign
                suggester.suggest(previousWord, if (isComposing) composingText else "", language, includeEnglish)
            }
        }
        listener.onSuggestions(suggestions)
    }

    /** Chốt từ bằng dấu cách hoặc dấu câu: chỗ duy nhất áp gõ tắt, tự sửa và học từ. */
    private fun commitWord(separator: String) {
        val prev = previousWord
        if (!isComposing) {
            editor.commit(separator)
            previousWord = null
            refreshSuggestions()
            return
        }
        val shown = composingText
        // Đọc phím thô và kiểu gõ trước khi chốt: chốt xong bộ gõ đã reset.
        val method = if (plain.isEmpty()) engine.config.method else null
        val raw = if (plain.isNotEmpty()) plain.toString() else engine.rawKeys
        val final = takeFinalWord()
        // Chữ tắt là tiếng Việt: bung ra khi đang gõ tiếng Anh sẽ biến dc, vs trong câu tiếng Anh thành được, với.
        val expansion = if (flags.shortcuts && isVietnameseActive) {
            guarded(null) { shortcuts.expand(final, raw, method) }
        } else {
            null
        }
        val correction = if (expansion == null && flags.autocorrect) {
            guarded(null) { suggester.autocorrect(prev, final, language) }
        } else {
            null
        }
        val word = expansion ?: correction ?: final
        if (word != shown) editor.setComposing(word)
        editor.finishComposing()
        editor.commit(separator)
        if (word != final) pendingRevert = Revert(final, word, separator, learnOriginal = correction != null)
        learn(prev, word)
        previousWord = if (separator == " ") word.substringAfterLast(' ') else null
        refreshSuggestions()
    }

    /** Xoá lùi ngay sau lần thay chữ: trả lại chữ gốc, bỏ cả dấu cách/dấu câu. Trả về true nếu đã hoàn tác. */
    private fun revertReplacement(): Boolean {
        val revert = pendingRevert ?: return false
        pendingRevert = null
        val written = revert.replacement + revert.separator
        // App có thể đã sửa ô nhập từ lúc đó: chỉ hoàn tác khi chữ trước con trỏ đúng là chữ đã ghi (đọc không được cũng thôi).
        if (editor.textBeforeCursor(written.length) != written) return false
        // replaceBeforeCursor ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn.
        editor.finishComposing()
        editor.replaceBeforeCursor(written.length, revert.original)
        if (revert.learnOriginal && flags.learning) guarded(Unit) { suggester.user.addPersonal(revert.original) }
        previousWord = null
        return true
    }

    /** Gõ chữ cái ngay sau một từ (chạm con trỏ về cuối từ, hoặc vừa hoàn tác): soạn tiếp từ đó thay vì từ mới. */
    private fun reopenWordBeforeCursor(): Boolean {
        val position = editor.cursorPosition() ?: return false
        if (mayBeInsideWord()) return false
        val before = editor.textBeforeCursor(REOPEN_LOOKBACK) ?: return false
        return reopen(before, position)
    }

    /** Xoá lùi dấu cách ngay sau một từ: xoá dấu cách rồi soạn tiếp từ đó. Trả về true nếu đã xoá dấu cách. */
    private fun reopenAfterSpace(): Boolean {
        if (!isVietnameseActive || isComposing) return false
        val position = editor.cursorPosition() ?: return false
        if (mayBeInsideWord()) return false
        val before = editor.textBeforeCursor(REOPEN_LOOKBACK) ?: return false
        if (!before.endsWith(' ') || wordAtEnd(before.dropLast(1)) == null) return false
        editor.deleteBackward()
        // Từ không gõ lại được (thuở) thì vẫn chỉ là một lần xoá lùi bình thường, kể cả bỏ ngữ cảnh từ trước.
        if (!reopen(before.dropLast(1), position - 1)) previousWord = null
        return true
    }

    /** Đưa từ ở cuối [before] (kết thúc tại vị trí [end] trong ô nhập) vào bộ gõ và biến nó thành vùng soạn. */
    private fun reopen(before: String, end: Int): Boolean {
        val word = wordAtEnd(before) ?: return false
        if (!engine.restore(word)) return false
        // Ô nhập từ chối thì không có vùng soạn: soạn tiếp sẽ chèn chữ mới cạnh từ cũ (viêtviệt).
        if (!editor.setComposingRegion(end - word.length, end)) {
            engine.reset()
            return false
        }
        previousWord = previousWordBefore(before.dropLast(word.length))
        return true
    }

    /** Từ ở cuối [text] nếu mở lại được: toàn chữ cái, không quá [MAX_REOPEN_LENGTH], biết chắc chỗ bắt đầu. */
    private fun wordAtEnd(text: String): String? {
        val word = text.takeLastWhile { it.isLetter() }
        if (word.isEmpty() || word.length > MAX_REOPEN_LENGTH) return null
        val boundary = text.getOrNull(text.length - word.length - 1) ?: return word
        // Dính liền số, dấu nháy hay dấu rời (chữ NFD): phần chữ cái chỉ là mẩu cuối của một từ dài hơn.
        if (boundary.isDigit() || boundary == '\'' || boundary.category == CharCategory.NON_SPACING_MARK) return null
        return word
    }

    private fun previousWordBefore(text: String): String? =
        if (text.endsWith(' ')) text.dropLast(1).takeLastWhile { it.isLetter() }.ifEmpty { null } else null

    // Không đọc được chữ sau con trỏ thì không biết có đang ở giữa từ không, nên coi như có.
    private fun mayBeInsideWord(): Boolean {
        val after = editor.textAfterCursor(1) ?: return true
        return after.firstOrNull()?.isLetter() == true
    }

    /** Lấy chữ chốt của từ đang soạn và bỏ trạng thái soạn, chưa ghi gì vào ô nhập. */
    private fun takeFinalWord(): String =
        if (plain.isNotEmpty()) plain.toString().also { plain.clear() } else engine.finishWord()

    private fun composesPlain(c: Char): Boolean =
        !isVietnameseActive && flags.any && (c.isLetter() || (c == '\'' && plain.isNotEmpty()))

    // Cụm từ của gõ tắt (như thế nào) có dấu cách nên tự bị bỏ qua: chỉ học từ đơn.
    private fun learn(prev: String?, word: String) {
        if (!flags.learning || word.isEmpty() || !word.all { it.isLetter() || it == '\'' }) return
        guarded(Unit) { suggester.user.record(prev, word) }
    }

    private fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        onSuggestionError(e)
        fallback
    }

    private companion object {
        const val SEPARATORS = ".,!?;:"

        // Đủ cho từ dài nhất được mở lại cộng dấu cách và từ đứng trước nó.
        const val REOPEN_LOOKBACK = 48
        const val MAX_REOPEN_LENGTH = 20
    }
}
