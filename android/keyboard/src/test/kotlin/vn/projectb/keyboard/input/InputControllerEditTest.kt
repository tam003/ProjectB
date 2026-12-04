package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals

class InputControllerEditTest {
    private val user = InMemoryUserStore()

    private fun setup(
        config: EngineConfig = EngineConfig(),
        editor: FakeEditor = FakeEditor(),
        shortcuts: Map<String, String> = emptyMap(),
    ): Pair<FakeEditor, InputController> {
        val controller = InputController(VietnameseEngine(config), editor, Suggester(user), ShortcutExpander(shortcuts)).apply {
            flags = SuggestionFlags(learning = true, shortcuts = true)
        }
        return editor to controller
    }

    private fun InputController.typeAll(text: String) = text.forEach { onCharacter(it.toString()) }

    @Test
    fun popupDigitBypassesVniEngine() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VNI))
        controller.typeAll("a")
        controller.onLiteral("1")
        assertEquals("a1", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun popupQuestionMarkBypassesViqrEngine() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VIQR))
        controller.typeAll("a")
        controller.onLiteral("?")
        assertEquals("a?", editor.text)
    }

    @Test
    fun accentedLetterJoinsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("vi")
        controller.onLiteral("ệ")
        assertEquals("việ", editor.composing)
        controller.typeAll("t ")
        assertEquals("việt ", editor.text)
        assertEquals(1, user.unigramCount("việt"))
    }

    @Test
    fun accentedLetterStartsWordAndToneKeysStayLetters() {
        val (editor, controller) = setup()
        controller.onLiteral("á")
        controller.typeAll("os ")
        assertEquals("áos ", editor.text)
    }

    @Test
    fun telexBracketsDoNotOverwriteLiteralWord() {
        val (editor, controller) = setup(EngineConfig(telexBrackets = true))
        controller.onLiteral("á")
        controller.onCharacter("[")
        assertEquals("á[", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun literalWordSkipsShortcut() {
        val (editor, controller) = setup(shortcuts = mapOf("ko" to "không"))
        controller.typeAll("ko ")
        assertEquals("không ", editor.text)
        controller.onLiteral("k")
        controller.typeAll("o ")
        assertEquals("không ko ", editor.text)
    }

    @Test
    fun backspaceToEmptyEndsLiteralWord() {
        val (editor, controller) = setup()
        controller.onLiteral("đ")
        controller.onBackspace()
        controller.typeAll("dd")
        assertEquals("đ", editor.composing)
    }

    @Test
    fun insertTextCommitsWordThenInserts() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.insertText("😀")
        assertEquals("xin😀", editor.text)
        assertEquals("", editor.composing)
        assertEquals(1, user.unigramCount("xin"))
    }

    @Test
    fun deleteWordDropsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("xin chao")
        controller.deleteWordBefore()
        assertEquals("xin ", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun deleteWordRemovesLastWordWithItsSpace() {
        val (editor, controller) = setup(editor = FakeEditor("xin chào ", positionKnown = true))
        controller.deleteWordBefore()
        assertEquals("xin ", editor.text)
        controller.deleteWordBefore()
        assertEquals("", editor.text)
    }

    @Test
    fun deleteWordWithUnknownCursorDeletesLikeBackspace() {
        val (editor, controller) = setup(editor = FakeEditor("xin chào", positionKnown = false))
        controller.deleteWordBefore()
        assertEquals("xin chà", editor.text)
    }

    @Test
    fun moveCursorCommitsWordFirst() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.moveCursor(CursorKey.LEFT, times = 2)
        assertEquals("xin", editor.text)
        assertEquals("", editor.composing)
        assertEquals(listOf(CursorKey.LEFT to false, CursorKey.LEFT to false), editor.cursorKeys)
        assertEquals(1, user.unigramCount("xin"))
    }

    @Test
    fun moveCursorWithSelection() {
        val (editor, controller) = setup()
        controller.moveCursor(CursorKey.RIGHT, select = true)
        assertEquals(listOf(CursorKey.RIGHT to true), editor.cursorKeys)
    }

    @Test
    fun performEditCommitsWordFirst() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.performEdit(EditAction.COPY)
        assertEquals("", editor.composing)
        assertEquals(listOf(EditAction.COPY), editor.edits)
    }
}
