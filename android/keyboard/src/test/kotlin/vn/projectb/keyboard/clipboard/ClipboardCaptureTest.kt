package vn.projectb.keyboard.clipboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClipboardCaptureTest {
    private val text = InputType.TYPE_CLASS_TEXT

    private fun allowed(
        inputType: Int = text,
        imeOptions: Int = 0,
        enabled: Boolean = true,
        unlocked: Boolean = true,
        sensitive: Boolean = false,
    ) = ClipboardCapture.allowed(enabled, unlocked, inputType, imeOptions, sensitive)

    @Test
    fun ordinaryFieldIsSaved() {
        assertTrue(allowed())
        assertTrue(allowed(inputType = InputType.TYPE_NULL))
        assertTrue(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
    }

    @Test
    fun passwordFieldsAreSkipped() {
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertFalse(allowed(inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun incognitoSensitiveDisabledAndLockedAreSkipped() {
        assertFalse(allowed(imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(allowed(sensitive = true))
        assertFalse(allowed(enabled = false))
        assertFalse(allowed(unlocked = false))
    }
}
