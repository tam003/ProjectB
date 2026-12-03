package vn.projectb.keyboard.input

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Mô phỏng ô nhập: `commit` thay vùng đang soạn như `InputConnection.commitText` thật. */
private class FakeEditor : EditorPort {
    val committed = StringBuilder()
    // @JvmField tránh trùng chữ ký JVM giữa setter của `composing` và `setComposing`
    @JvmField var composing = ""
    var enterCount = 0
    val text: String get() = committed.toString() + composing

    override fun setComposing(text: String) {
        composing = text
    }

    override fun finishComposing() {
        committed.append(composing)
        composing = ""
    }

    override fun commit(text: String) {
        composing = ""
        committed.append(text)
    }

    override fun deleteBackward() {
        if (committed.isNotEmpty()) committed.setLength(committed.length - 1)
    }

    override fun performEnter() {
        enterCount++
    }
}

class InputControllerTest {
    private fun setup(config: EngineConfig = EngineConfig()): Pair<FakeEditor, InputController> {
        val editor = FakeEditor()
        return editor to InputController(VietnameseEngine(config), editor)
    }

    private fun InputController.typeAll(text: String) = text.forEach { onCharacter(it.toString()) }

    @Test
    fun composesAndCommitsOnSpace() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj ")
        assertEquals("việt ", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun backspaceEditsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("tieengs")
        controller.onBackspace()
        assertEquals("tiến", editor.composing)
    }

    @Test
    fun backspaceDeletesCommittedTextWhenNotComposing() {
        val (editor, controller) = setup()
        controller.typeAll("ab ")
        controller.onBackspace()
        assertEquals("ab", editor.text)
    }

    @Test
    fun backspaceToEmptyEndsComposition() {
        val (editor, controller) = setup()
        controller.typeAll("a")
        controller.onBackspace()
        assertEquals("", editor.text)
        assertFalse(controller.isComposing)
    }

    @Test
    fun vietnameseOffOrDisallowedFieldTypesRaw() {
        val (editor, controller) = setup()
        controller.vietnameseEnabled = false
        controller.typeAll("vieetj")
        assertEquals("vieetj", editor.text)

        val (editor2, controller2) = setup()
        controller2.fieldAllowsVietnamese = false
        controller2.typeAll("vieetj")
        assertEquals("vieetj", editor2.text)
    }

    @Test
    fun vniDigitOutsideWordIsCommitted() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VNI))
        controller.typeAll("1")
        assertEquals("1", editor.committed.toString())
        assertFalse(controller.isComposing)
    }

    @Test
    fun disablingVietnameseCommitsPendingWord() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj")
        controller.vietnameseEnabled = false
        assertEquals("việt", editor.committed.toString())
    }

    @Test
    fun enterCommitsWordThenPerformsEnter() {
        val (editor, controller) = setup()
        controller.typeAll("ddi")
        controller.onEnter()
        assertEquals("đi", editor.committed.toString())
        assertEquals(1, editor.enterCount)
    }

    @Test
    fun configChangeCommitsCurrentWordAsIs() {
        val (editor, controller) = setup()
        controller.typeAll("hoaf")
        controller.updateConfig(EngineConfig(method = InputMethod.VNI))
        // Từ cũ được chốt nguyên trạng, không dựng lại bằng kiểu gõ mới.
        assertEquals("hòa", editor.committed.toString())
        assertEquals("", editor.composing)
        assertFalse(controller.isComposing)
    }

    @Test
    fun sameConfigKeepsComposing() {
        val (editor, controller) = setup()
        controller.typeAll("hoaf")
        controller.updateConfig(EngineConfig())
        assertEquals("hòa", editor.composing)
        assertTrue(controller.isComposing)
    }

    @Test
    fun resetForNewFieldDropsEngineStateWithoutTouchingEditor() {
        val (editor, controller) = setup()
        controller.typeAll("vieetj")
        controller.resetForNewField()
        assertFalse(controller.isComposing)
        assertEquals("việt", editor.composing)
        assertEquals("", editor.committed.toString())
        // Ký tự kế tiếp bắt đầu từ mới, không dính từ cũ.
        controller.typeAll("a")
        assertEquals("a", editor.composing)
    }

    @Test
    fun commitChecksWordAsComplete() {
        val (editor, controller) = setup()
        controller.typeAll("two ")
        assertEquals("two ", editor.text)
        controller.typeAll("thuowr ")
        assertEquals("two thuở ", editor.text)
        controller.typeAll("wow")
        controller.onEnter()
        assertEquals("two thuở wow", editor.committed.toString())
    }

    @Test
    fun commitAsShownKeepsVisibleWord() {
        val (editor, controller) = setup()
        controller.typeAll("two")
        controller.commitAsShown()
        assertEquals("tuơ", editor.committed.toString())
        assertFalse(controller.isComposing)
    }

    @Test
    fun uppercaseInputComposesUppercase() {
        val (editor, controller) = setup()
        controller.typeAll("VIEETJ ")
        assertEquals("VIỆT ", editor.text)
    }
}
