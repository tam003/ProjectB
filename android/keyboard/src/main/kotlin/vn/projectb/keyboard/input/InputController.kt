package vn.projectb.keyboard.input

import vn.projectb.suggest.Apostrophes
import vn.projectb.suggest.Language
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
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
        /** Vị trí con trỏ ngay sau lần thay, null nếu không biết. */
        val position: Int?,
    ) {
        val written: String get() = replacement + separator
    }

    /** Phần đầu đã ghi của một từ có dấu nháy (`don'` trong don't) và từ đứng trước nó. */
    private data class Joined(val prefix: String, val previous: String?)

    private enum class Reopen {
        DONE,

        /** Không mở lại được và chưa sửa gì trong ô nhập. */
        NOT_RESTORABLE,

        /** Ô nhập không soạn lại được; có thể đã xoá một phần nên phải đọc lại trước khi sửa tiếp. */
        EDITOR_FAILED,
    }

    var vietnameseEnabled: Boolean = true
        set(value) {
            if (field == value) return
            commitPending()
            field = value
            // Giữ dấu cách tự thêm: đổi ngôn ngữ ngay sau khi chọn gợi ý rồi gõ dấu cách không được ra hai dấu cách.
            dropPendingEdits()
            refreshSuggestions()
        }

    var fieldAllowsVietnamese: Boolean = true

    var flags: SuggestionFlags = SuggestionFlags()
        set(value) {
            if (field == value) return
            field = value
            dropPendingEdits()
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

    /** Từ đã chốt đang được soạn lại (mở lại), đúng như lúc mở. Null khi từ đang soạn là từ mới. */
    private var reopenedWord: String? = null

    private var joined: Joined? = null

    /** Từ đang soạn dính liền chữ trước con trỏ mà không mở lại được: chỉ là mảnh của một từ dài hơn, chốt nguyên văn. */
    private var fragment = false

    /** Dấu cách vừa tự thêm sau khi chọn gợi ý: dấu cách hay dấu câu gõ ngay sau đó phải tính tới nó. */
    private var phantomSpace = false

    /**
     * Từ đang soạn có chữ chọn từ bảng nhấn giữ: bộ gõ không soạn tiếp được chữ đã có dấu, nên cả từ nằm trong [plain]
     * và chữ gõ sau nối nguyên văn. Chốt thì không gõ tắt, không tự sửa (người dùng đã chọn đúng từng chữ).
     */
    private var literal = false

    private val composingText: String get() = if (plain.isNotEmpty()) plain.toString() else engine.composing

    private val language: Language get() = if (isVietnameseActive) Language.VI else Language.EN

    fun onCharacter(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        when {
            c != null && literal && (c.isLetter() || Apostrophes.isApostrophe(c)) -> appendLiteral(c)
            c != null && !literal && isVietnameseActive && engine.accepts(c) -> {
                if (!isComposing) startWord(allowReopen = c.isLetter())
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                if (plain.isEmpty()) startWord(allowReopen = false)
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            else -> typeOutsideEngine(text, afterPick)
        }
    }

    /**
     * Ký tự chọn từ bảng nhấn giữ. Không qua bộ gõ: với VNI số là phím dấu, với VIQR dấu câu là phím dấu, mà người
     * dùng chọn từ bảng là muốn đúng ký tự đó.
     */
    fun onLiteral(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        if (c == null || !c.isLetter()) return typeOutsideEngine(text, afterPick)
        if (!literal) {
            // Giữ đúng chữ đang hiện của từ đang soạn (tiê), không phải chữ chốt, vì người dùng đang nối vào chữ họ thấy.
            val shown = if (isComposing) composingText else ""
            if (shown.isEmpty()) startWord(allowReopen = false)
            engine.reset()
            plain.setLength(0)
            plain.append(shown)
            literal = true
        }
        appendLiteral(c)
    }

    private fun appendLiteral(c: Char) {
        plain.append(c)
        editor.setComposing(plain.toString())
        refreshSuggestions()
    }

    /** Dấu cách, dấu câu và ký tự bộ gõ không nhận: chốt từ đang soạn rồi ghi ký tự. */
    private fun typeOutsideEngine(text: String, afterPick: Boolean) {
        val c = text.singleOrNull()
        when {
            // Gợi ý đã kèm dấu cách: dấu cách thứ hai là thừa, và giữ nguyên đoán từ tiếp theo.
            c == ' ' && afterPick -> Unit
            c != null && (c in SEPARATORS || c in CLOSERS) && afterPick -> punctuateAfterPick(text)
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                val prefix = joined?.prefix.orEmpty()
                val prev = joined?.previous ?: previousWord
                val word = commitPendingWord()
                editor.commit(text)
                // Bộ gõ tiếng Việt không nhận dấu nháy nên don't bị cắt làm hai: nhớ phần trước để học cả từ, không học mẩu "t".
                joined = if (word != null && c != null && Apostrophes.isApostrophe(c)) Joined(prefix + word + text, prev) else null
                previousWord = null
                refreshSuggestions()
            }
        }
    }

    fun onBackspace() {
        phantomSpace = false
        if (isComposing) {
            val rest = if (plain.isNotEmpty()) {
                plain.setLength(plain.length - 1)
                plain.toString()
            } else {
                engine.backspace()
            }
            editor.setComposing(rest)
            if (rest.isEmpty()) {
                editor.finishComposing()
                endWord()
            }
            refreshSuggestions()
            return
        }
        joined = null
        val revert = pendingRevert
        pendingRevert = null
        // Đọc một lần cho cả hoàn tác, mở lại và xoá thường: mỗi lần đọc là một lần IPC sang app.
        val before = editor.textBeforeCursor(maxOf(EditorPort.DELETE_LOOKBACK, revert?.written?.length ?: 0))
        if (revert != null && revertReplacement(revert, before)) {
            refreshSuggestions()
            return
        }
        if (reopenAfterSpace(before)) {
            refreshSuggestions()
            return
        }
        editor.deleteBackward(before)
        previousWord = null
        refreshSuggestions()
    }

    fun onEnter() {
        pendingRevert = null
        // Dấu cách tự thêm sau gợi ý thành dấu cách thừa ở cuối dòng (hoặc cuối tin nhắn vừa gửi).
        if (phantomSpace && isSpace(editor.textBeforeCursor(1)?.lastOrNull())) editor.replaceBeforeCursor(1, "")
        phantomSpace = false
        commitLiterally()
        editor.performEnter()
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Chọn gợi ý: thay từ đang soạn (nếu có) bằng gợi ý, thêm dấu cách rồi đoán từ tiếp theo. */
    fun onSuggestionPicked(suggestion: Suggestion) {
        pendingRevert = null
        val prefix = joined?.prefix.orEmpty()
        val prev = joined?.previous ?: previousWord
        val reopened = reopenedWord
        // Mẩu sau dấu nháy hay dính chữ trước: thanh gợi ý chỉ có chính mẩu đó, chọn nó không học gì.
        val glued = fragment || joined != null
        // Đọc trước khi sửa: thay từ đang soạn không đổi chữ sau con trỏ, còn đọc giữa batchEdit thì có ô nhập trả chữ cũ.
        val next = editor.textAfterCursor(1)?.firstOrNull()
        // Ngay sau là dấu câu, dấu đóng ngoặc/nháy: dấu cách sẽ tách từ khỏi dấu câu của nó (chào , bạn). Nháy thẳng (")
        // có thể là nháy mở nên vẫn thêm dấu cách. Xuống dòng coi như cuối ô nhập: vẫn thêm dấu cách tự thêm, vì không có
        // nó thì chữ gõ tiếp sẽ mở lại từ vừa chọn và dính vào đó; Enter ngay sau đó đã tự bỏ dấu cách này.
        val spaced = next == null || (next !in SEPARATORS && next !in CLOSERS)
        editor.batchEdit {
            if (isComposing) {
                editor.setComposing(suggestion.text)
                editor.finishComposing()
            } else {
                editor.commit(suggestion.text)
            }
            // Từ ở giữa câu đã có dấu cách ngay sau: đi qua dấu cách đó thay vì chèn thêm. Xoá nó rồi ghi dấu cách mới
            // để con trỏ nằm sau dấu cách mà không cần vị trí tuyệt đối (vị trí của tracker có thể cũ).
            if (spaced && isSpace(next)) editor.deleteAfterCursor(1)
            if (spaced) editor.commit(" ")
        }
        endWord()
        phantomSpace = spaced
        val word = prefix + suggestion.text
        if (!glued && suggestion.text != reopened) learn(prev, word)
        // Chọn chip chữ đang gõ là muốn giữ đúng chữ đó: thêm vào từ cá nhân để lần sau không bị tự sửa.
        if (suggestion.kind == SuggestionKind.TYPED && flags.learning && !glued) {
            learnable(word)?.let { guarded(Unit) { suggester.user.addPersonal(it) } }
        }
        // Dấu câu ngay sau ngắt ngữ cảnh như khi chốt bằng dấu câu.
        previousWord = if (spaced) learnable(word) ?: word else null
        refreshSuggestions()
    }

    /** Chốt từ đang soạn. Chữ chốt có thể khác chữ đang hiện (two hiện tươ, chốt thành two). */
    fun commitPending() {
        commitPendingWord()
    }

    /** Chèn nguyên văn (emoji, mục bộ nhớ tạm): chốt từ đang soạn như Enter (giữ đúng chữ, vẫn học) rồi ghi [text]. */
    fun insertText(text: String) {
        if (text.isEmpty()) return
        pendingRevert = null
        phantomSpace = false
        editor.batchEdit {
            commitLiterally()
            editor.commit(text)
        }
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Vuốt trái từ phím xoá: bỏ từ đang soạn, hoặc xoá từ (kèm dấu cách sau nó) ngay trước con trỏ. */
    fun deleteWordBefore() {
        pendingRevert = null
        phantomSpace = false
        if (isComposing) {
            // Từ trước đó vẫn nằm nguyên trước con trỏ nên giữ previousWord để còn đoán từ tiếp theo.
            editor.setComposing("")
            editor.finishComposing()
            endWord()
            refreshSuggestions()
            return
        }
        joined = null
        previousWord = null
        // Không biết vị trí con trỏ là có thể đang có vùng chọn: chỉ xoá vùng chọn như phím xoá.
        if (editor.cursorPosition() == null) {
            editor.deleteBackward()
            refreshSuggestions()
            return
        }
        val before = editor.textBeforeCursor(EditorPort.DELETE_LOOKBACK) ?: return
        val length = WordBoundary.lastWordLength(before)
        if (length > 0) editor.replaceBeforeCursor(length, "")
        refreshSuggestions()
    }

    /** Dời con trỏ bằng phím di chuyển (vuốt dấu cách, trang sửa văn bản). */
    fun moveCursor(key: CursorKey, select: Boolean = false, times: Int = 1) {
        if (times <= 0) return
        leaveWord()
        repeat(times) { editor.pressCursorKey(key, select) }
        refreshSuggestions()
    }

    fun performEdit(action: EditAction) {
        leaveWord()
        editor.performEdit(action)
        refreshSuggestions()
    }

    // Từ đang soạn chốt như Enter: con trỏ sắp rời khỏi nó, setComposing sau đó sẽ kéo con trỏ về chỗ cũ.
    private fun leaveWord() {
        commitLiterally()
        forgetWordState()
    }

    /**
     * Chốt từ đang soạn bằng Enter: giữ đúng chữ (không gõ tắt, không tự sửa) nhưng vẫn học như chốt bằng dấu cách, để
     * từ cuối của mỗi tin nhắn không bị bỏ qua.
     */
    private fun commitLiterally() {
        if (!isComposing) return
        val join = joined
        val prev = join?.previous ?: previousWord
        val reopened = reopenedWord
        val glued = fragment
        val final = commitPendingWord() ?: return
        if (final != reopened && !glued) learn(prev, join?.prefix.orEmpty() + final)
    }

    /**
     * Chốt từ đang soạn nguyên chữ đang hiện, không sửa ô nhập. Dùng khi người dùng/app đã dời con trỏ:
     * lúc đó setComposing sẽ kéo con trỏ về từ cũ, hoặc chèn lại chữ vào ô nhập app vừa xoá.
     */
    fun commitAsShown() {
        if (isComposing) editor.finishComposing()
        forgetWordState()
        refreshSuggestions()
    }

    /** Sang ô nhập mới: bỏ trạng thái của từ cũ mà không đụng tới ô nhập. */
    fun resetForNewField() {
        forgetWordState()
        refreshSuggestions()
    }

    fun updateConfig(config: EngineConfig) {
        if (engine.config == config) return
        // Chốt từ cũ nguyên trạng: dựng lại từ đang soạn bằng kiểu gõ khác sẽ ra chữ sai (phím Telex thành VNI).
        commitPending()
        engine.config = config
        forgetWordState()
        refreshSuggestions()
    }

    /** Tính lại gợi ý cho trạng thái hiện tại và báo cho thanh gợi ý (cả khi từ điển vừa nạp xong). */
    fun refreshSuggestions() {
        val listener = suggestionListener ?: return
        val suggestions = if (!flags.suggestions) {
            emptyList()
        } else if (isComposing && (joined != null || fragment)) {
            // Mẩu sau dấu nháy (t của don't) hay dính chữ trước (x của a1x): gợi ý cho riêng mẩu đó sẽ ra từ rác (don'tôi).
            listOf(Suggestion(committedText(), SuggestionKind.TYPED, 0.0))
        } else {
            guarded(emptyList()) {
                val includeEnglish = isVietnameseActive && engine.looksForeign
                val composing = if (isComposing) composingText else ""
                withTypedAsCommitted(suggester.suggest(previousWord, composing, language, includeEnglish))
            }
        }
        listener.onSuggestions(suggestions)
    }

    // Chip chữ đang gõ phải là chữ dấu cách sẽ chốt (two hiện tươ nhưng chốt two), không phải chữ đang hiện.
    private fun withTypedAsCommitted(suggestions: List<Suggestion>): List<Suggestion> {
        if (!isComposing) return suggestions
        val committed = committedText()
        if (committed == composingText) return suggestions
        return suggestions.map { if (it.kind == SuggestionKind.TYPED) it.copy(text = committed) else it }.distinctBy { it.text }
    }

    private fun committedText(): String = if (plain.isNotEmpty()) plain.toString() else engine.finalWord

    /** Chốt từ bằng dấu cách hoặc dấu câu: chỗ duy nhất áp gõ tắt, tự sửa và học từ. */
    private fun commitWord(separator: String) {
        if (!isComposing) {
            editor.commit(separator)
            previousWord = null
            joined = null
            refreshSuggestions()
            return
        }
        val join = joined
        val prev = join?.previous ?: previousWord
        val reopened = reopenedWord
        val glued = fragment
        val shown = composingText
        // Đọc phím thô và kiểu gõ trước khi chốt: chốt xong bộ gõ đã reset.
        val method = if (plain.isEmpty()) engine.config.method else null
        val raw = if (plain.isNotEmpty()) plain.toString() else engine.rawKeys
        val wasLiteral = literal
        val final = takeFinalWord()
        // Từ mở lại chốt y nguyên là chữ người dùng đã thấy và giữ (kể cả vừa hoàn tác gõ tắt, tự sửa), đã học từ lần chốt trước.
        val unchanged = final == reopened
        // Mẩu sau dấu nháy (t trong don't) hay mảnh dính chữ trước (un + teh) không phải một từ đứng riêng.
        val transform = !unchanged && join == null && !glued && !wasLiteral
        // Chữ tắt là tiếng Việt: bung ra khi đang gõ tiếng Anh sẽ biến dc, vs trong câu tiếng Anh thành được, với.
        val expansion = if (transform && flags.shortcuts && isVietnameseActive) {
            guarded(null) { shortcuts.expand(final, raw, method) }
        } else {
            null
        }
        val correction = if (transform && expansion == null && flags.autocorrect) {
            guarded(null) { suggester.autocorrect(prev, final, language) }
        } else {
            null
        }
        val word = expansion ?: correction ?: final
        // Một lần sửa: app không thấy bước giữa (từ đã thay mà chưa có dấu cách).
        editor.batchEdit {
            if (word != shown) editor.setComposing(word)
            editor.finishComposing()
            editor.commit(separator)
        }
        if (word != final) {
            pendingRevert = Revert(final, word, separator, learnOriginal = correction != null, position = editor.cursorPosition())
        }
        val whole = join?.prefix.orEmpty() + word
        if (!unchanged && !glued) learn(prev, whole)
        previousWord = if (separator == " " && !glued) learnable(whole.substringAfterLast(' ')) else null
        refreshSuggestions()
    }

    /** Dấu câu ngay sau khi chọn gợi ý: đặt dấu câu vào trước dấu cách tự thêm (không. chứ không phải không .). */
    private fun punctuateAfterPick(punctuation: String) {
        // App có thể đã sửa ô nhập từ lúc chọn gợi ý: chỉ dời khi ngay trước con trỏ đúng là dấu cách đó.
        if (!isSpace(editor.textBeforeCursor(1)?.lastOrNull())) {
            commitWord(punctuation)
            return
        }
        editor.replaceBeforeCursor(1, "$punctuation ")
        // Dấu cách mới cũng tự thêm: gõ tiếp dấu câu (?!) hay dấu cách vẫn không tách rời.
        phantomSpace = true
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Xoá lùi ngay sau lần thay chữ: trả lại chữ gốc, bỏ cả dấu cách/dấu câu. Trả về true nếu đã hoàn tác. */
    private fun revertReplacement(revert: Revert, before: String?): Boolean {
        // App có thể đã sửa ô nhập từ lúc đó: chỉ hoàn tác khi chữ trước con trỏ đúng là chữ đã ghi (đọc không được cũng thôi).
        if (before == null || !before.endsWith(revert.written)) return false
        // Chỉ hoàn tác ở đúng chỗ vừa thay: chữ giống hệt ở chỗ khác (chạm sang một "không " khác) không phải chữ vừa thay,
        // còn không biết vị trí thì có thể đang có vùng chọn (xoá lùi phải xoá vùng chọn chứ không hoàn tác).
        // Lần chạm ô nhập chưa kịp báo về thì vẫn lọt qua được: chấp nhận, vì chữ trước con trỏ vẫn phải khớp.
        val now = editor.cursorPosition() ?: return false
        if (now != revert.position) return false
        // replaceBeforeCursor ghi phần xoá qua CursorTracker.onDeleteBackward, vốn coi như không còn vùng soạn.
        editor.finishComposing()
        editor.replaceBeforeCursor(revert.written.length, revert.original)
        if (revert.learnOriginal && flags.learning) guarded(Unit) { suggester.user.addPersonal(revert.original) }
        previousWord = null
        return true
    }

    /**
     * Bắt đầu từ mới. Ngay trước con trỏ là chữ (chạm về cuối từ, vừa hoàn tác, xoá lùi dấu cách ở chế độ tiếng Anh):
     * mở lại từ đó nếu được, không thì từ mới chỉ là mảnh dính vào từ trước nên chốt nguyên văn, không học, không sửa.
     */
    private fun startWord(allowReopen: Boolean) {
        fragment = false
        // Mảnh sau dấu nháy đã có joined lo.
        if (joined != null) return
        val before = editor.textBeforeCursor(REOPEN_LOOKBACK) ?: return
        if (!joinsWordBefore(before, before.length)) return
        if (allowReopen && reopenWordBefore(before)) return
        fragment = true
        previousWord = null
    }

    /** Gõ chữ cái ngay sau một từ: soạn tiếp từ đó thay vì từ mới. */
    private fun reopenWordBefore(before: String): Boolean {
        if (!isVietnameseActive) return false
        // Không biết vị trí là có thể đang có vùng chọn: chữ gõ vào phải thay vùng chọn chứ không mở lại từ.
        if (editor.cursorPosition() == null) return false
        val word = wordAtEnd(before) ?: return false
        if (mayBeInsideWord()) return false
        val result = reopen(word, before, extra = 0)
        if (result == Reopen.EDITOR_FAILED) restoreWordAfterFailedReopen(word, before)
        return result == Reopen.DONE
    }

    /**
     * Ô nhập soạn lại không chắc thành công: có thể đã xoá [word] mà chưa đặt vùng soạn, hoặc đã đặt vùng soạn mà báo
     * lỗi. Không xử lý thì chữ gõ tiếp sẽ thay mất từ (xin chao + f thành xin f).
     */
    private fun restoreWordAfterFailedReopen(word: String, before: String) {
        // Còn vùng soạn trên từ thì chốt lại, để chữ mới chèn sau từ chứ không ghi đè lên nó.
        editor.finishComposing()
        val now = editor.textBeforeCursor(before.length) ?: return
        if (now == before) return
        val rest = before.dropLast(word.length)
        // Đọc đủ REOPEN_LOOKBACK thì phía trước còn chữ cũ lọt vào khung đọc; ít hơn là đã tới đầu ô nhập.
        val gone = if (before.length < REOPEN_LOOKBACK) now == rest else now.endsWith(rest)
        if (gone) editor.commit(word)
    }

    /** Xoá lùi dấu cách ngay sau một từ: xoá dấu cách rồi soạn tiếp từ đó. Trả về true nếu đã xoá dấu cách. */
    private fun reopenAfterSpace(before: String?): Boolean {
        if (!isVietnameseActive || before == null || !isSpace(before.lastOrNull())) return false
        val text = before.dropLast(1)
        val word = wordAtEnd(text) ?: return false
        if (editor.cursorPosition() == null || mayBeInsideWord()) return false
        val result = reopen(word, text, extra = 1)
        if (result == Reopen.DONE) return true
        // Từ không gõ lại được (thuở) thì vẫn chỉ là một lần xoá lùi bình thường, kể cả bỏ ngữ cảnh từ trước.
        // Ô nhập soạn lại hỏng giữa chừng có thể đã xoá cả từ: chỉ xoá dấu cách khi chữ trước con trỏ còn nguyên.
        val original = before.takeLast(word.length + 1)
        if (result == Reopen.NOT_RESTORABLE || editor.textBeforeCursor(original.length) == original) {
            editor.replaceBeforeCursor(1, "")
        }
        previousWord = null
        return true
    }

    /** Biến [word] ở cuối [before] cùng [extra] ký tự sau nó (dấu cách) thành vùng soạn chỉ chứa [word]. */
    private fun reopen(word: String, before: String, extra: Int): Reopen {
        if (!engine.restore(word)) return Reopen.NOT_RESTORABLE
        // Tính theo con trỏ thật như chữ vừa đọc; ô nhập không nhận thì soạn tiếp sẽ chèn chữ mới cạnh từ cũ (viêtviệt).
        if (!editor.recomposeBeforeCursor(word.length + extra, word)) {
            engine.reset()
            return Reopen.EDITOR_FAILED
        }
        reopenedWord = word
        joined = null
        previousWord = previousWordBefore(before.dropLast(word.length))
        return Reopen.DONE
    }

    /** Từ ở cuối [text] nếu mở lại được: toàn chữ cái, không quá [MAX_REOPEN_LENGTH], biết chắc chỗ bắt đầu. */
    private fun wordAtEnd(text: String): String? {
        var start = text.length
        while (start > 0) {
            val cp = text.codePointBefore(start)
            if (!Character.isLetter(cp) || isApostrophe(cp)) break
            start -= Character.charCount(cp)
        }
        val word = text.substring(start)
        if (word.isEmpty() || word.length > MAX_REOPEN_LENGTH) return null
        // Dính liền số, dấu nháy hay dấu rời (chữ NFD): phần chữ cái chỉ là mẩu cuối của một từ dài hơn.
        if (joinsWordBefore(text, start)) return null
        return word
    }

    private fun previousWordBefore(text: String): String? =
        if (isSpace(text.lastOrNull())) wordAtEnd(text.dropLast(1)) else null

    // Không đọc được chữ sau con trỏ thì không biết có đang ở giữa từ không, nên coi như có.
    // Đọc hai ký tự để có trọn một cặp surrogate.
    private fun mayBeInsideWord(): Boolean {
        val after = editor.textAfterCursor(2) ?: return true
        return after.isNotEmpty() && joinsWord(after.codePointAt(0))
    }

    /** Ký tự ngay trước vị trí [end] của [text] có dính liền với chữ gõ tiếp thành một từ không. */
    private fun joinsWordBefore(text: String, end: Int): Boolean {
        var i = end
        while (i > 0) {
            val cp = text.codePointBefore(i)
            // Bộ chọn biến thể và dấu bao thuộc về ký tự đứng trước: sau chữ cái thì là một phần của từ, còn ❤️ ✌️ 1️⃣
            // là emoji, chữ gõ sau chúng là từ mới.
            // Dấu nháy đứng sau chữ cái là dấu nháy trong từ (don't); đứng đầu là dấu mở ngoặc kép, chữ sau nó là từ mới.
            if (i == end && isApostrophe(cp)) return i > 1 && Character.isLetter(text.codePointBefore(i - 1))
            if (!isEmojiMark(cp)) return if (i == end) joinsWord(cp) else Character.isLetter(cp)
            i -= Character.charCount(cp)
        }
        return false
    }

    private fun isEmojiMark(cp: Int): Boolean =
        cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF || Character.getType(cp) == Character.ENCLOSING_MARK.toInt()

    /** Ký tự dính liền với chữ cái thành một từ: dấu cách, dấu câu thì không. */
    private fun joinsWord(cp: Int): Boolean {
        val type = Character.getType(cp)
        return Character.isLetterOrDigit(cp) || isApostrophe(cp) ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    // App web (Chrome) hay đổi dấu cách cuối thành NBSP để nó không bị gộp.
    private fun isSpace(c: Char?): Boolean = c == ' ' || c == '\u00A0'

    private fun isApostrophe(cp: Int): Boolean =
        cp < Character.MIN_SUPPLEMENTARY_CODE_POINT && Apostrophes.isApostrophe(cp.toChar())

    private fun commitPendingWord(): String? {
        if (!isComposing) return null
        val shown = composingText
        val final = takeFinalWord()
        // Thay qua vùng soạn chứ không commit thẳng để CursorTracker ghi nhận đúng thao tác ô nhập sẽ báo lại.
        if (final != shown) editor.setComposing(final)
        editor.finishComposing()
        return final
    }

    /** Lấy chữ chốt của từ đang soạn và bỏ trạng thái soạn, chưa ghi gì vào ô nhập. */
    private fun takeFinalWord(): String {
        val final = if (plain.isNotEmpty()) plain.toString() else engine.finishWord()
        endWord()
        return final
    }

    private fun endWord() {
        engine.reset()
        plain.clear()
        reopenedWord = null
        joined = null
        fragment = false
        literal = false
    }

    /** Những thao tác chỉ còn ý nghĩa ngay sau lần gõ vừa rồi: hoàn tác, phần đầu của từ có dấu nháy. */
    private fun dropPendingEdits() {
        pendingRevert = null
        joined = null
    }

    private fun forgetWordState() {
        endWord()
        dropPendingEdits()
        phantomSpace = false
        previousWord = null
    }

    private fun composesPlain(c: Char): Boolean =
        !isVietnameseActive && flags.any && (c.isLetter() || (Apostrophes.isApostrophe(c) && plain.isNotEmpty()))

    private fun learn(prev: String?, word: String) {
        if (!flags.learning) return
        val learned = learnable(word) ?: return
        guarded(Unit) { suggester.user.record(prev, learned) }
    }

    /**
     * Dạng để học của [word], hoặc null nếu không học được. Cụm từ của gõ tắt (như thế nào) có dấu cách nên tự bị bỏ
     * qua: chỉ học từ đơn. Dấu nháy đầu, cuối (students') là dấu câu chứ không thuộc từ.
     */
    private fun learnable(word: String): String? {
        val trimmed = word.trim(Apostrophes::isApostrophe)
        return trimmed.takeIf { it.isNotEmpty() && it.all { c -> c.isLetter() || Apostrophes.isApostrophe(c) } }
    }

    private fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        onSuggestionError(e)
        fallback
    }

    private companion object {
        const val SEPARATORS = ".,!?;:\u2026"

        // Dấu đóng ngoặc, đóng nháy: gõ ngay sau gợi ý thì dính vào từ như dấu câu. Dấu mở thì giữ dấu cách trước nó.
        const val CLOSERS = ")]}\u201D\u2019\u00BB"

        // Đủ cho từ dài nhất được mở lại cộng dấu cách và từ đứng trước nó.
        const val REOPEN_LOOKBACK = 48
        const val MAX_REOPEN_LENGTH = 20
    }
}
