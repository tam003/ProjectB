package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import vn.projectb.suggest.UserStore
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InputControllerSuggestionTest {
    private val user = InMemoryUserStore()
    private val suggester = Suggester(user).apply {
        vietnamese = dict(
            mapOf("không" to 5000L, "khống" to 40L, "có" to 4000L, "là" to 3000L, "chào" to 800L, "bạn" to 1500L, "xin" to 900L),
            mapOf(("không" to "có") to 900L, ("không" to "là") to 300L, ("xin" to "chào") to 500L, ("chào" to "bạn") to 400L),
        )
        english = dict(mapOf("the" to 90_000L, "they" to 5_000L, "window" to 400L, "windows" to 300L, "hello" to 3_000L))
    }
    private val editor = FakeEditor()
    private val shown = mutableListOf<List<Suggestion>>()
    private val controller = InputController(VietnameseEngine(), editor, suggester).apply {
        flags = SuggestionFlags(suggestions = true, learning = true)
        suggestionListener = SuggestionListener { shown += it }
    }

    private fun typeAll(text: String) = text.forEach { controller.onCharacter(it.toString()) }

    private val latest: List<String> get() = shown.last().map { it.text }

    @Test
    fun suggestsWhileComposing() {
        typeAll("khong")
        assertEquals(listOf("không", "khống", "khong"), latest)
    }

    @Test
    fun spaceCommitsAndPredictsNextWord() {
        typeAll("khoong ")
        assertEquals("không ", editor.text)
        assertEquals(listOf("có", "là"), latest)
        assertTrue(shown.last().all { it.kind == SuggestionKind.NEXT })
    }

    @Test
    fun pickingSuggestionReplacesWordAddsSpaceAndPredicts() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không ", editor.text)
        assertEquals("", editor.composing)
        assertEquals(listOf("có", "là"), latest)
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không có ", editor.text)
    }

    @Test
    fun learningRecordsCommittedWordsWithPreviousWord() {
        typeAll("xin chaof ")
        assertEquals(1, user.unigramCount("chào"))
        assertEquals(1, user.bigramCount("xin", "chào"))
    }

    @Test
    fun noLearningWhenFlagOff() {
        controller.flags = SuggestionFlags(suggestions = true, learning = false)
        typeAll("xin chaof ")
        assertEquals(0, user.unigramCount("chào"))
    }

    @Test
    fun englishModeComposesPlainWordsForSuggestions() {
        controller.vietnameseEnabled = false
        typeAll("win")
        assertEquals("win", editor.composing)
        assertEquals(listOf("window", "windows", "win"), latest)
        controller.onBackspace()
        assertEquals("wi", editor.composing)
        typeAll("n ")
        assertEquals("win ", editor.text)
    }

    @Test
    fun foreignWordInVietnameseModeAlsoGetsEnglish() {
        typeAll("win")
        assertEquals("win", editor.composing)
        assertTrue("window" in latest)
    }

    @Test
    fun noSuggestionsWhenDisabled() {
        controller.flags = SuggestionFlags()
        typeAll("khong")
        assertEquals(emptyList(), shown.last())
    }

    @Test
    fun enterClearsPrediction() {
        typeAll("khoong ")
        controller.onEnter()
        assertEquals(emptyList(), shown.last())
    }

    @Test
    fun spaceRightAfterPickIsSwallowed() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        typeAll(" ")
        assertEquals("không ", editor.text)
        // Vẫn đoán từ sau "không".
        assertEquals(listOf("có", "là"), latest)
        controller.onSuggestionPicked(shown.last().first())
        assertEquals("không có ", editor.text)
        assertEquals(1, user.bigramCount("không", "có"))
        // Chỉ nuốt một dấu cách.
        typeAll("  ")
        assertEquals("không có  ", editor.text)
    }

    @Test
    fun punctuationRightAfterPickGoesBeforeTheSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        typeAll(".")
        assertEquals("không. ", editor.text)
        typeAll("xin")
        assertEquals("không. xin", editor.text)

        val other = FakeEditor()
        val controller2 = InputController(VietnameseEngine(), other, suggester).apply {
            flags = SuggestionFlags(suggestions = true)
        }
        "khong".forEach { controller2.onCharacter(it.toString()) }
        controller2.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
        "?! ".forEach { controller2.onCharacter(it.toString()) }
        assertEquals("không?! ", other.text)
    }

    @Test
    fun phantomSpaceTurnedIntoNoBreakSpaceStillMoves() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        // Chrome đổi dấu cách cuối thành NBSP.
        editor.replaceBeforeCursor(1, " ")
        typeAll(",")
        assertEquals("không, ", editor.text)
        typeAll(" ")
        assertEquals("không, ", editor.text)
    }

    @Test
    fun closingPunctuationGoesBeforePhantomSpaceButOpeningDoesNot() {
        for ((typed, expected) in listOf(")" to "không) ", ":)" to "không:) ", "”" to "không” ", "»" to "không» ", "’" to "không’ ", "(" to "không (")) {
            val editor = FakeEditor()
            val controller = InputController(VietnameseEngine(), editor, suggester).apply {
                flags = SuggestionFlags(suggestions = true)
            }
            controller.onSuggestionPicked(Suggestion("không", SuggestionKind.COMPLETION, 1.0))
            typed.forEach { controller.onCharacter(it.toString()) }
            assertEquals(expected, editor.text, "gõ '$typed'")
        }
    }

    @Test
    fun enterAfterPickDropsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.onEnter()
        assertEquals("không", editor.text)
        assertEquals(1, editor.enterCount)
    }

    @Test
    fun switchingLanguageAfterPickKeepsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.vietnameseEnabled = false
        typeAll(" ")
        assertEquals("không ", editor.text)
    }

    @Test
    fun otherInputAfterPickEndsPhantomSpace() {
        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.onBackspace()
        typeAll(".")
        assertEquals("không.", editor.text)

        controller.onSuggestionPicked(Suggestion("có", SuggestionKind.NEXT, 1.0))
        controller.commitAsShown()
        typeAll(" ")
        assertEquals("không.có  ", editor.text)

        controller.onSuggestionPicked(Suggestion("là", SuggestionKind.NEXT, 1.0))
        typeAll("1 ")
        assertEquals("không.có  là 1 ", editor.text)
    }

    @Test
    fun configChangeRefreshesStripAndForgetsContext() {
        typeAll("khoong ")
        assertEquals(listOf("có", "là"), latest)
        controller.updateConfig(EngineConfig(method = InputMethod.VNI))
        assertEquals(emptyList(), latest)

        typeAll("khong")
        controller.onSuggestionPicked(shown.last().first())
        controller.updateConfig(EngineConfig())
        typeAll(" ")
        assertEquals("không không  ", editor.text)
    }

    @Test
    fun typedChipShowsWhatSpaceWouldCommit() {
        typeAll("two")
        assertEquals("tươ", editor.composing)
        val typed = shown.last().filter { it.kind == SuggestionKind.TYPED }
        assertEquals(listOf("two"), typed.map { it.text })
        controller.onSuggestionPicked(typed.single())
        assertEquals("two ", editor.text)
    }

    @Test
    fun pickingTypedChipProtectsWordFromAutocorrect() {
        controller.flags = SuggestionFlags(suggestions = true, autocorrect = true, learning = true)
        controller.vietnameseEnabled = false
        typeAll("teh")
        controller.onSuggestionPicked(shown.last().single { it.kind == SuggestionKind.TYPED })
        assertEquals("teh ", editor.text)
        assertTrue(user.isKnown("teh"))
        typeAll("teh ")
        assertEquals("teh teh ", editor.text)
    }

    @Test
    fun learningKeepsApostrophesInsideWords() {
        typeAll("don't it's ")
        assertEquals("don't it's ", editor.text)
        assertEquals(0, user.unigramCount("t"))
        assertEquals(0, user.unigramCount("s"))
        assertEquals(1, user.unigramCount("don't"))
        assertEquals(1, user.bigramCount("don't", "it's"))

        controller.vietnameseEnabled = false
        typeAll("students' ")
        assertEquals(1, user.unigramCount("students"))
        assertEquals(0, user.unigramCount("students'"))
    }

    @Test
    fun suggestionErrorsAreSwallowed() {
        // Gợi ý cho chữ đang soạn luôn tra từ đã học theo tiền tố: kho hỏng ở đó thì mỗi phím đều ném lỗi.
        suggester.user = object : UserStore by InMemoryUserStore() {
            override fun completions(prefix: String, limit: Int): List<String> = throw IllegalStateException("hỏng")
        }
        val errors = mutableListOf<RuntimeException>()
        controller.onSuggestionError = { errors += it }
        typeAll("kh")
        assertEquals("kh", editor.composing)
        assertEquals(emptyList(), shown.last())
        assertEquals(2, errors.size)
    }

    // Mẩu sau dấu nháy (t của don't) hay sau số (x của a1x) không phải từ đứng riêng: chỉ hiện chính chữ đó, không học.
    @Test
    fun fragmentShowsOnlyTypedChipAndIsNotLearnedOnPick() {
        typeAll("don't")
        assertEquals(listOf("t"), latest)
        controller.onSuggestionPicked(shown.last().single())
        assertEquals("don't ", editor.text)
        assertEquals(0, user.unigramCount("t"))
        assertEquals(0, user.unigramCount("don't"))

        val digits = FakeEditor()
        val other = InputController(VietnameseEngine(), digits, suggester).apply {
            flags = SuggestionFlags(suggestions = true, learning = true)
            suggestionListener = SuggestionListener { shown += it }
        }
        "a1x".forEach { other.onCharacter(it.toString()) }
        assertEquals(listOf("x"), latest)
    }

    // Enter gửi tin: từ cuối vẫn được học (kèm từ đứng trước), nhưng không tự sửa, không bung gõ tắt.
    @Test
    fun enterLearnsLastWordWithoutChangingIt() {
        typeAll("xin chaof")
        controller.onEnter()
        assertEquals("xin chào", editor.text)
        assertEquals(1, user.unigramCount("chào"))
        assertEquals(1, user.bigramCount("xin", "chào"))

        val plain = FakeEditor()
        val literal = InputController(VietnameseEngine(), plain, suggester).apply {
            flags = SuggestionFlags(autocorrect = true, shortcuts = true, learning = true)
        }
        "ko".forEach { literal.onCharacter(it.toString()) }
        literal.onEnter()
        assertEquals("ko", plain.text)
        assertEquals(1, plain.enterCount)
    }

    @Test
    fun enterDoesNotLearnWhenLearningOffOrFragment() {
        controller.flags = SuggestionFlags(suggestions = true)
        typeAll("chaof")
        controller.onEnter()
        assertEquals(0, user.unigramCount("chào"))

        controller.flags = SuggestionFlags(suggestions = true, learning = true)
        typeAll("a1x")
        controller.onEnter()
        assertEquals(0, user.unigramCount("x"))
    }
}
