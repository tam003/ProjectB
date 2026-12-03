package vn.projectb.app

import kotlin.test.Test
import kotlin.test.assertEquals

class SetupStatusTest {
    private val ours = "vn.projectb.keyboard/vn.projectb.keyboard.ime.ProjectBImeService"
    private val other = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME"

    @Test
    fun walksThroughSteps() {
        assertEquals(SetupStep.ENABLE, SetupStatus.step(listOf(other), other, ours))
        assertEquals(SetupStep.SELECT, SetupStatus.step(listOf(other, ours), other, ours))
        assertEquals(SetupStep.DONE, SetupStatus.step(listOf(other, ours), ours, ours))
        assertEquals(SetupStep.SELECT, SetupStatus.step(listOf(ours), null, ours))
    }
}
