package vn.projectb.keyboard.input

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldPolicyTest {
    private val text = InputType.TYPE_CLASS_TEXT

    @Test
    fun vietnameseOnlyInPlainTextFields() {
        assertTrue(FieldPolicy.allowsVietnamese(text))
        assertTrue(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(FieldPolicy.allowsVietnamese(text or InputType.TYPE_TEXT_VARIATION_URI))
        assertFalse(FieldPolicy.allowsVietnamese(InputType.TYPE_CLASS_NUMBER))
    }

    @Test
    fun numericFieldsOpenOnSymbols() {
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_NUMBER))
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_PHONE))
        assertTrue(FieldPolicy.prefersSymbols(InputType.TYPE_CLASS_DATETIME))
        assertFalse(FieldPolicy.prefersSymbols(text))
    }

    @Test
    fun enterLabelFollowsImeAction() {
        assertEquals("Tìm", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEARCH, text))
        assertEquals("Gửi", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEND, text))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_ENTER_ACTION, text))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_SEND, text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertEquals("↵", FieldPolicy.enterLabel(EditorInfo.IME_ACTION_UNSPECIFIED, text))
    }

    @Test
    fun enterPerformsActionOnlyForSingleLineActions() {
        assertTrue(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_SEARCH, text))
        assertFalse(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_SEARCH, text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertFalse(FieldPolicy.enterPerformsAction(EditorInfo.IME_ACTION_NONE, text))
    }
}
