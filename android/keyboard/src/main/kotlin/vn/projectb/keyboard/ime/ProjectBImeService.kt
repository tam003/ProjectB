package vn.projectb.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.input.CursorTracker
import vn.projectb.keyboard.input.EditorPort
import vn.projectb.keyboard.input.FieldPolicy
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.input.InputController
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine

class ProjectBImeService : InputMethodService(), KeyboardView.Listener {
    private enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT }

    // Lỗi lọt khỏi coroutine (đọc/ghi cài đặt) chỉ được ghi log: để nó lên luồng chính là sập cả bàn phím.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Lỗi trong coroutine của bàn phím", e) },
    )
    private val cursor = CursorTracker(SystemClock::uptimeMillis)
    private val editor = ImeEditor()
    private val controller = InputController(VietnameseEngine(), editor)
    private val shift = ShiftState()
    private lateinit var repository: SettingsRepository
    private lateinit var layouts: LayoutRepository
    private var settings = KeyboardSettings()
    private var page = Page.ALPHABET
    private var keyboardView: KeyboardView? = null

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository.get(this)
        layouts = LayoutRepository(assets)
        scope.launch {
            repository.settings
                .catch { e ->
                    Log.w(TAG, "Không đọc được cài đặt, dùng mặc định", e)
                    emit(KeyboardSettings())
                }
                .collect { newSettings ->
                    // Bắt từng lần: lỗi khi áp một bản cài đặt không được làm dừng hẳn việc theo dõi cài đặt.
                    try {
                        applySettings(newSettings)
                    } catch (e: RuntimeException) {
                        Log.e(TAG, "Không áp dụng được cài đặt", e)
                    }
                }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View = KeyboardView(this).also {
        it.listener = this
        keyboardView = it
        render()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        // Chỉ ở đây EditorInfo mới: khi ẩn rồi hiện lại bàn phím, onStartInputView nhận lại EditorInfo cũ với
        // initialSelStart từ lần chạm đầu, còn tracker thì vẫn nhận bản báo trong lúc ẩn nên đã đúng vị trí.
        cursor.reset(attribute.initialSelStart, attribute.initialSelEnd)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Khởi động lại giữa chừng (xoay màn hình ở Chrome...) thì từ đang soạn vẫn là vùng soạn trong ô nhập:
        // không chốt lại thì lần setComposingText kế tiếp sẽ ghi đè mất từ đó.
        if (controller.isComposing) editor.finishComposing()
        controller.resetForNewField()
        controller.fieldAllowsVietnamese = FieldPolicy.allowsVietnamese(info.inputType)
        if (!restarting) {
            shift.reset()
            page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET
        }
        updateAutoCaps()
        render()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        // Không sửa chữ: ô nhập có thể đã bỏ vùng soạn, setComposing lúc này sẽ chèn lại chữ.
        controller.commitAsShown()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Người dùng/app dời con trỏ (chạm chỗ khác, chọn chữ, app xoá ô nhập sau khi Gửi): chốt từ đang soạn tại chỗ cũ.
        // Phải hỏi tracker cả khi không soạn để nó bỏ các vị trí đã được báo.
        val external = cursor.isExternalMove(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (external && controller.isComposing) controller.commitAsShown()
        if (!controller.isComposing && updateAutoCaps()) render()
    }

    override fun onKey(key: KeySpec) {
        try {
            handleKey(key)
        } catch (e: RuntimeException) {
            // Bàn phím không được sập giữa chừng: bỏ từ đang soạn và gõ thẳng ký tự của phím vừa bấm.
            Log.e(TAG, "Lỗi khi xử lý phím $key", e)
            controller.resetForNewField()
            editor.finishComposing()
            if (key.code == KeyCode.CHAR) {
                key.label?.let {
                    editor.commit(withShift(it))
                    shift.onCharacterTyped()
                }
            }
        }
        render()
    }

    override fun onKeyLongPress(key: KeySpec): Boolean {
        return when (key.code) {
            KeyCode.SHIFT -> {
                shift.lock()
                render()
                true
            }
            KeyCode.LANGUAGE -> {
                getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                true
            }
            else -> false
        }
    }

    private fun handleKey(key: KeySpec) {
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return
                controller.onCharacter(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> controller.onCharacter(" ")
            KeyCode.BACKSPACE -> controller.onBackspace()
            KeyCode.ENTER -> controller.onEnter()
            KeyCode.SHIFT -> shift.onShiftTap(SystemClock.uptimeMillis())
            KeyCode.SYMBOLS -> page = Page.SYMBOLS
            KeyCode.SYMBOLS_SHIFT -> page = Page.SYMBOLS_SHIFT
            KeyCode.ALPHABET -> page = Page.ALPHABET
            KeyCode.LANGUAGE -> scope.launch {
                try {
                    repository.update { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
                } catch (e: IOException) {
                    Log.w(TAG, "Không lưu được chế độ tiếng Việt", e)
                }
            }
        }
        if (key.code != KeyCode.SHIFT && (!controller.isComposing || capsAllCharacters())) updateAutoCaps()
    }

    private fun capsAllCharacters(): Boolean =
        ((currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0

    // Locale.ROOT: tránh lỗi 'i' thành 'İ' khi máy đặt ngôn ngữ Thổ Nhĩ Kỳ
    private fun withShift(label: String): String =
        if (page == Page.ALPHABET && shift.isUpper) label.uppercase(Locale.ROOT) else label

    private fun applySettings(newSettings: KeyboardSettings) {
        settings = newSettings
        controller.vietnameseEnabled = newSettings.vietnameseEnabled
        controller.updateConfig(newSettings.toEngineConfig())
        render()
    }

    /** Trả về true nếu trạng thái shift đổi. */
    private fun updateAutoCaps(): Boolean {
        val before = shift.mode
        val info = currentInputEditorInfo
        // Ô viết hoa toàn bộ thì luôn viết hoa, kể cả giữa từ đang soạn; còn lại getCursorCapsMode xét đầu từ/đầu câu.
        val wantsCaps = info != null && (
            capsAllCharacters() ||
                (info.inputType and CAP_FLAGS) != 0 &&
                (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
            )
        shift.setAutoCaps(wantsCaps)
        return shift.mode != before
    }

    private fun render() {
        val view = keyboardView ?: return
        try {
            val layout = when (page) {
                Page.ALPHABET -> if (settings.inputMethod == InputMethod.VNI) layouts.qwertyNumberRow else layouts.qwerty
                Page.SYMBOLS -> layouts.symbols
                Page.SYMBOLS_SHIFT -> layouts.symbolsShift
            }
            val info = currentInputEditorInfo
            view.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = page == Page.ALPHABET && shift.isUpper,
                    shiftMode = shift.mode,
                    spaceLabel = if (controller.isVietnameseActive) "Tiếng Việt · ${methodName()}" else "English",
                    enterLabel = FieldPolicy.enterLabel(info?.imeOptions ?: 0, info?.inputType ?: 0),
                ),
            )
        } catch (e: IOException) {
            Log.e(TAG, "Không đọc được bố cục phím", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Không dựng được bàn phím", e)
        }
    }

    private fun methodName(): String = when (settings.inputMethod) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    private inner class ImeEditor : EditorPort {
        override fun setComposing(text: String) {
            val ic = currentInputConnection ?: return
            ic.setComposingText(text, 1)
            cursor.onSetComposing(text)
        }

        override fun finishComposing() {
            val ic = currentInputConnection ?: return
            ic.finishComposingText()
            cursor.onFinishComposing()
        }

        override fun commit(text: String) {
            val ic = currentInputConnection ?: return
            ic.commitText(text, 1)
            cursor.onCommit(text)
        }

        // Tự xoá thay vì gửi phím DEL để biết trước con trỏ về đâu: DEL có thể bỏ cả cụm emoji. Riêng khi trước
        // con trỏ không còn gì thì vẫn gửi DEL, vì nhiều app dựa vào đó (ô OTP lùi về ô trước, chip bị xoá).
        override fun deleteBackward(before: String?) {
            val ic = currentInputConnection ?: return
            // Ô TYPE_NULL (vd. terminal) chỉ hiểu phím thật.
            if ((currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL) return deleteByKey()
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                cursor.onCommit("")
                return
            }
            val text = before ?: ic.getTextBeforeCursor(EditorPort.DELETE_LOOKBACK, 0)?.toString() ?: return deleteByKey()
            val length = Graphemes.lastLength(text)
            if (length == 0) return deleteByKey()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
        }

        private fun deleteByKey() {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            cursor.onUnknownEdit()
        }

        override fun performEnter() {
            val info = currentInputEditorInfo
            if (info != null && FieldPolicy.enterPerformsAction(info.imeOptions, info.inputType)) {
                currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            cursor.onUnknownEdit()
        }

        override fun textBeforeCursor(n: Int): String? =
            currentInputConnection?.getTextBeforeCursor(n, 0)?.toString()

        override fun textAfterCursor(n: Int): String? =
            currentInputConnection?.getTextAfterCursor(n, 0)?.toString()

        override fun cursorPosition(): Int? = cursor.position()

        // Con trỏ và vùng soạn không đổi nên ô nhập không báo gì, tracker cũng không cần ghi.
        override fun deleteAfterCursor(length: Int) {
            currentInputConnection?.deleteSurroundingText(0, length)
        }

        // Xoá rồi soạn lại đúng chữ đó, tính từ con trỏ thật, thay cho setComposingRegion theo vị trí tracker đoán.
        // Tracker vẫn ghi vị trí dự đoán: thường là đúng, còn nếu có lần chạm chưa báo thì bản báo của lần chạm sẽ
        // bị coi là dời con trỏ từ bên ngoài và từ được chốt nguyên trạng, chữ trong ô nhập vẫn đúng.
        // Chữ được ghi lại nên mất định dạng app gắn trên từ đó (link, nhắc tên, gạch chân chính tả): chấp nhận được.
        override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
            val ic = currentInputConnection ?: return false
            ic.beginBatchEdit()
            try {
                if (!ic.deleteSurroundingText(length, 0)) return false
                cursor.onDeleteBackward(length)
                if (!ic.setComposingText(text, 1)) return false
                cursor.onSetComposing(text)
                return true
            } finally {
                ic.endBatchEdit()
            }
        }

        // Gộp thành một lần sửa để ô nhập chỉ báo vị trí cuối; tracker vẫn ghi cả bước giữa phòng khi ô nhập không gộp.
        // Người gọi phải finishComposing trước (xem EditorPort): còn vùng soạn thì commitText thay vùng soạn.
        override fun replaceBeforeCursor(length: Int, text: String) {
            val ic = currentInputConnection ?: return
            ic.beginBatchEdit()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
            if (text.isNotEmpty()) {
                ic.commitText(text, 1)
                cursor.onCommit(text)
            }
            ic.endBatchEdit()
        }

        override fun batchEdit(block: () -> Unit) {
            val ic = currentInputConnection ?: return block()
            ic.beginBatchEdit()
            try {
                block()
            } finally {
                ic.endBatchEdit()
            }
        }
    }

    private companion object {
        const val TAG = "ProjectBIme"

        const val CAP_FLAGS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}
