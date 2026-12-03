package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CursorTrackerTest {
    @Test
    fun ownComposingUpdateIsNotExternal() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
    }

    @Test
    fun staleUpdateFromEarlierCommitDoesNotSplitNextWord() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("a")
        tracker.onFinishComposing()
        tracker.onCommit(" ")
        tracker.onSetComposing("d")
        // Ô nhập chậm: các cập nhật của "a" và dấu cách tới sau khi đã bắt đầu soạn "d".
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, -1, -1))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
    }

    @Test
    fun tapElsewhereIsExternal() {
        val tracker = CursorTracker()
        tracker.reset(5, 5)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(7, 7, 5, 7))
        assertTrue(tracker.isExternalMove(2, 2, 5, 7))
    }

    @Test
    fun selectionIsExternal() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(0, 2, 0, 2))
    }

    @Test
    fun appClearingFieldIsExternal() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        tracker.onSetComposing("ch")
        assertFalse(tracker.isExternalMove(6, 6, 4, 6))
        assertTrue(tracker.isExternalMove(0, 0, -1, -1))
    }

    @Test
    fun appFinishingOurComposingIsExternal() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(2, 2, -1, -1))
    }

    @Test
    fun textInsertedByAppIsExternal() {
        val tracker = CursorTracker()
        tracker.reset(3, 3)
        tracker.onSetComposing("a")
        assertTrue(tracker.isExternalMove(9, 9, 3, 4))
    }

    @Test
    fun oldPositionIsExternalOnceEditorHasCaughtUp() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onCommit("ab ")
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(4, 4, 3, 4))
        // Ô nhập đã báo vị trí mới nhất nên vị trí 3 lúc này là người dùng chạm vào.
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun externalMoveBecomesTheNewReference() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(10, 10, -1, -1))
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(11, 11, 10, 11))
    }

    @Test
    fun reverseSelectionReportIsNormalised() {
        val tracker = CursorTracker()
        tracker.reset(5, 2)
        tracker.onCommit("x")
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun unknownStartFallsBackToCursorAtEndOfComposing() {
        val tracker = CursorTracker()
        tracker.reset(-1, -1)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(12, 12, 10, 12))
        tracker.onSetComposing("abc")
        assertFalse(tracker.isExternalMove(13, 13, 10, 13))
        assertTrue(tracker.isExternalMove(4, 4, 10, 13))
    }

    @Test
    fun unknownStartStillDetectsCursorOutsideComposing() {
        val tracker = CursorTracker()
        tracker.reset(-1, -1)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(3, 3, 10, 12))
    }

    @Test
    fun lateDeleteUpdateDoesNotSplitNextWord() {
        val tracker = CursorTracker()
        tracker.reset(3, 3)
        // Xoá lùi có thể bỏ 1 hay nhiều đơn vị (emoji) nên không đoán trước được vị trí.
        tracker.onUnknownEdit()
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, 1, 2))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(2, 2, 1, 2))
        assertTrue(tracker.isExternalMove(0, 0, 1, 2))
    }

    @Test
    fun unknownEditStillDetectsSelection() {
        val tracker = CursorTracker()
        tracker.reset(3, 3)
        tracker.onUnknownEdit()
        tracker.onSetComposing("d")
        assertTrue(tracker.isExternalMove(0, 3, -1, -1))
    }

    @Test
    fun resetDropsPendingPositions() {
        val tracker = CursorTracker()
        tracker.reset(0, 0)
        tracker.onCommit("abc")
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun emptyComposingRemovesComposingSpan() {
        val tracker = CursorTracker()
        tracker.reset(4, 4)
        tracker.onSetComposing("a")
        tracker.onSetComposing("")
        tracker.onFinishComposing()
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
    }
}
