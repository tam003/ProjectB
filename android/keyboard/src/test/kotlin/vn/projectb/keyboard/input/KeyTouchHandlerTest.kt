package vn.projectb.keyboard.input

import vn.projectb.keyboard.input.KeyTouchHandler.Action
import vn.projectb.keyboard.input.KeyTouchHandler.LongPress
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.PlacedKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyTouchHandlerTest {
    private val a = PlacedKey(KeySpec(label = "a"), KeyBounds(0f, 0f, 40f, 50f))
    private val b = PlacedKey(KeySpec(label = "b"), KeyBounds(40f, 0f, 80f, 50f))
    private val e = PlacedKey(KeySpec(label = "e", popup = listOf("3", "é")), KeyBounds(80f, 0f, 120f, 50f))
    private val shift = PlacedKey(KeySpec(code = KeyCode.SHIFT), KeyBounds(0f, 50f, 60f, 100f))
    private val backspace = PlacedKey(KeySpec(code = KeyCode.BACKSPACE), KeyBounds(280f, 50f, 340f, 100f))
    private val enter = PlacedKey(KeySpec(code = KeyCode.ENTER), KeyBounds(340f, 50f, 400f, 100f))
    private val space = PlacedKey(KeySpec(code = KeyCode.SPACE, width = 4f), KeyBounds(100f, 100f, 260f, 150f))
    private val handler = KeyTouchHandler(touchSlop = 10f, cursorStep = 12f, deleteStep = 40f)

    private fun move(x: Float, y: Float = 25f, inside: Boolean = true, under: PlacedKey? = null) =
        handler.move(x, y, inside) { _, _ -> under }

    @Test
    fun tapFiresOnRelease() {
        assertEquals(emptyList(), handler.down(a, 20f))
        assertTrue(handler.awaitingLongPress)
        assertEquals(listOf(Action.Fire(a)), handler.up())
        assertNull(handler.pressed)
    }

    @Test
    fun slidingToAnotherKeyFiresThatKey() {
        handler.down(a, 20f)
        assertEquals(listOf(Action.Slide(b)), move(60f, under = b))
        assertEquals(emptyList(), move(62f, under = b))
        assertEquals(listOf(Action.Fire(b)), handler.up())
    }

    @Test
    fun slidingOntoSpaceOrBackspaceResetsSwipeOrigin() {
        handler.down(a, 20f)
        assertEquals(listOf(Action.Slide(space)), move(180f, y = 125f, under = space))
        // Di chuyển 1px trên space không được nhảy con trỏ theo downX cũ ở phím a.
        assertEquals(emptyList(), move(181f, y = 125f, under = space))
        assertEquals(listOf(Action.Fire(space)), handler.up())

        handler.down(enter, 370f)
        assertEquals(listOf(Action.Slide(backspace)), move(310f, y = 75f, under = backspace))
        // Di chuyển 1px sang trái trên backspace không được xoá từ theo downX cũ ở phím enter.
        assertEquals(emptyList(), move(309f, y = 75f, under = backspace))
        assertEquals(listOf(Action.Fire(backspace)), handler.up())
    }

    @Test
    fun leavingTheViewCancels() {
        handler.down(a, 20f)
        assertEquals(emptyList(), move(-5f, inside = false))
        assertNull(handler.pressed)
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun backspaceFiresOnRelease() {
        repeat(3) {
            handler.down(backspace, 300f)
            assertEquals(listOf(Action.Fire(backspace)), handler.up())
        }
    }

    @Test
    fun holdingBackspaceRepeats() {
        handler.down(backspace, 300f)
        assertEquals(listOf(Action.Fire(backspace), Action.StartRepeat(backspace)), handler.longPressTimeout { LongPress.NONE })
        assertEquals(emptyList(), move(250f))
        assertEquals(listOf(Action.StopRepeat), handler.up())
    }

    @Test
    fun swipeLeftFromBackspaceDeletesWordByWord() {
        handler.down(backspace, 300f)
        assertEquals(listOf(Action.DeleteWord), move(285f))
        assertFalse(handler.awaitingLongPress)
        assertEquals(emptyList(), move(270f))
        assertEquals(listOf(Action.DeleteWord), move(250f))
        assertEquals(emptyList(), move(280f))
        assertEquals(listOf(Action.DeleteWord), move(200f))
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun swipeRightFromBackspaceDoesNothing() {
        handler.down(backspace, 300f)
        assertEquals(emptyList(), move(330f))
        assertEquals(listOf(Action.Fire(backspace)), handler.up())
    }

    @Test
    fun spaceSwipeMovesCursorBothWays() {
        handler.down(space, 150f)
        assertEquals(emptyList(), move(171f))
        assertEquals(listOf(Action.MoveCursor(2)), move(185f))
        assertEquals(listOf(Action.MoveCursor(-3)), move(140f))
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun smallJitterOnSpaceStillTypesSpace() {
        handler.down(space, 150f)
        assertEquals(emptyList(), move(155f))
        assertEquals(listOf(Action.Fire(space)), handler.up())
    }

    @Test
    fun cursorSwipeCancelsLongPress() {
        handler.down(space, 150f)
        move(185f)
        assertFalse(handler.awaitingLongPress)
        assertEquals(emptyList(), handler.longPressTimeout { error("không được hỏi nhấn giữ khi đang vuốt") })
    }

    @Test
    fun longPressOpensPopupAndReleaseCommits() {
        handler.down(e, 100f)
        assertEquals(listOf(Action.OpenPopup(e)), handler.longPressTimeout { LongPress.POPUP })
        assertEquals(listOf(Action.PopupMove(130f, -20f)), move(130f, -20f, inside = false))
        assertEquals(listOf(Action.PopupCommit), handler.up())
    }

    @Test
    fun cancelDuringPopupDismisses() {
        handler.down(e, 100f)
        handler.longPressTimeout { LongPress.POPUP }
        assertEquals(listOf(Action.PopupDismiss), handler.cancel())
    }

    @Test
    fun consumedLongPressSkipsRelease() {
        handler.down(shift, 30f)
        assertEquals(emptyList(), handler.longPressTimeout { LongPress.CONSUMED })
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun unhandledLongPressStillFiresOnRelease() {
        handler.down(a, 20f)
        assertEquals(emptyList(), handler.longPressTimeout { LongPress.NONE })
        assertFalse(handler.awaitingLongPress)
        assertEquals(listOf(Action.Fire(a)), handler.up())
    }

    @Test
    fun slidingRestartsLongPressWait() {
        handler.down(a, 20f)
        handler.longPressTimeout { LongPress.NONE }
        move(60f, under = b)
        assertTrue(handler.awaitingLongPress)
    }
}
