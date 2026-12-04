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
    fun passwordFieldsOnly() {
        assertTrue(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(FieldPolicy.isPassword(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(FieldPolicy.isPassword(text))
        assertFalse(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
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

    @Test
    fun suggestionsAndAutocorrectFollowFieldFlags() {
        assertTrue(FieldPolicy.allowsSuggestions(text))
        assertTrue(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE))
        assertFalse(FieldPolicy.allowsSuggestions(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        assertFalse(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        ).forEach { variation ->
            assertFalse(FieldPolicy.allowsSuggestions(text or variation), "variation=$variation")
            assertFalse(FieldPolicy.allowsAutocorrect(text or variation), "variation=$variation")
        }
        // Tên người chỉ gợi ý, không tự sửa.
        assertTrue(FieldPolicy.allowsSuggestions(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME))
        assertFalse(FieldPolicy.allowsAutocorrect(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME))
        assertFalse(FieldPolicy.allowsSuggestions(InputType.TYPE_CLASS_NUMBER))
    }

    @Test
    fun learningOffForPasswordsAndIncognito() {
        assertTrue(FieldPolicy.allowsLearning(text, EditorInfo.IME_ACTION_SEND))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, 0))
        assertFalse(FieldPolicy.allowsLearning(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
    }

    @Test
    fun webPageWithoutAutocorrectFlagOptedOut() {
        val web = text or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
        // Chrome bỏ cờ AUTO_CORRECT khi trang đặt autocorrect="off".
        assertFalse(FieldPolicy.allowsAutocorrect(web))
        assertTrue(FieldPolicy.allowsSuggestions(web))
        assertTrue(FieldPolicy.allowsAutocorrect(web or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT))
        // Ô thường (không phải trang web) thì thiếu cờ không có nghĩa là từ chối.
        assertTrue(FieldPolicy.allowsAutocorrect(text))
    }
}
