package vn.projectb.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.input.EditorPort
import vn.projectb.keyboard.input.FieldPolicy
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller = InputController(VietnameseEngine(), ImeEditor())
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
        scope.launch { repository.settings.collect(::applySettings) }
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

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        controller.resetForNewField()
        controller.fieldAllowsVietnamese = FieldPolicy.allowsVietnamese(info.inputType)
        page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET
        updateAutoCaps()
        render()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        controller.commitPending()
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
        // Người dùng chạm sang chỗ khác trong ô nhập: chốt từ đang soạn tại chỗ cũ, không soạn tiếp ở vị trí mới.
        // Cũng bắt được trường hợp app tự xoá ô nhập (vd. app chat sau khi bấm Gửi): candidatesEnd thành -1 nên từ cũ bị bỏ.
        if (controller.isComposing && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            controller.commitPending()
        }
        if (!controller.isComposing && updateAutoCaps()) render()
    }

    override fun onKey(key: KeySpec) {
        try {
            handleKey(key)
        } catch (e: RuntimeException) {
            // Bàn phím không được sập giữa chừng: bỏ từ đang soạn và gõ thẳng ký tự của phím vừa bấm.
            Log.e(TAG, "Lỗi khi xử lý phím $key", e)
            controller.resetForNewField()
            currentInputConnection?.finishComposingText()
            if (key.code == KeyCode.CHAR) key.label?.let { currentInputConnection?.commitText(it, 1) }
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
                // Locale.ROOT: tránh lỗi 'i' thành 'İ' khi máy đặt ngôn ngữ Thổ Nhĩ Kỳ
                controller.onCharacter(if (page == Page.ALPHABET && shift.isUpper) label.uppercase(Locale.ROOT) else label)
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
                repository.update { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
            }
        }
        if (key.code != KeyCode.SHIFT && !controller.isComposing) updateAutoCaps()
    }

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
        val wantsCaps = info != null &&
            (info.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0 &&
            (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
        shift.setAutoCaps(wantsCaps)
        return shift.mode != before
    }

    private fun render() {
        val view = keyboardView ?: return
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
    }

    private fun methodName(): String = when (settings.inputMethod) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    private inner class ImeEditor : EditorPort {
        override fun setComposing(text: String) {
            currentInputConnection?.setComposingText(text, 1)
        }

        override fun finishComposing() {
            currentInputConnection?.finishComposingText()
        }

        override fun commit(text: String) {
            currentInputConnection?.commitText(text, 1)
        }

        // Gửi phím DEL thay vì deleteSurroundingText(1, 0) để xoá đúng cả emoji (cặp surrogate) và vùng đang chọn.
        override fun deleteBackward() {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }

        override fun performEnter() {
            val info = currentInputEditorInfo
            if (info != null && FieldPolicy.enterPerformsAction(info.imeOptions, info.inputType)) {
                currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
        }
    }

    private companion object {
        const val TAG = "ProjectBIme"
    }
}
