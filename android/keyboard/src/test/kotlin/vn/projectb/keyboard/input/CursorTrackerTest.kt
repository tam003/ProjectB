package vn.projectb.keyboard.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CursorTrackerTest {
    private var now = 0L
    private fun tracker() = CursorTracker(clock = { now })

    @Test
    fun ownComposingUpdateIsNotExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
    }

    @Test
    fun staleUpdateFromEarlierCommitDoesNotSplitNextWord() {
        val tracker = tracker()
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
        val tracker = tracker()
        tracker.reset(5, 5)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(7, 7, 5, 7))
        assertTrue(tracker.isExternalMove(2, 2, 5, 7))
    }

    @Test
    fun selectionIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(0, 2, 0, 2))
    }

    @Test
    fun appClearingFieldIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        tracker.onSetComposing("ch")
        assertFalse(tracker.isExternalMove(6, 6, 4, 6))
        assertTrue(tracker.isExternalMove(0, 0, -1, -1))
    }

    @Test
    fun appFinishingOurComposingIsExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(2, 2, -1, -1))
    }

    @Test
    fun textInsertedByAppIsExternal() {
        val tracker = tracker()
        tracker.reset(3, 3)
        tracker.onSetComposing("a")
        assertTrue(tracker.isExternalMove(9, 9, 3, 4))
    }

    @Test
    fun oldPositionIsExternalOnceEditorHasCaughtUp() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("ab ")
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(4, 4, 3, 4))
        // Ô nhập đã báo vị trí mới nhất nên vị trí 3 lúc này là người dùng chạm vào.
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun externalMoveBecomesTheNewReference() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("ab")
        assertTrue(tracker.isExternalMove(10, 10, -1, -1))
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(11, 11, 10, 11))
    }

    @Test
    fun reverseSelectionReportIsNormalised() {
        val tracker = tracker()
        tracker.reset(5, 2)
        tracker.onCommit("x")
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun emptyComposingRemovesComposingSpan() {
        val tracker = tracker()
        tracker.reset(4, 4)
        tracker.onSetComposing("a")
        tracker.onSetComposing("")
        tracker.onFinishComposing()
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
    }

    @Test
    fun resetDropsPendingPositions() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("abc")
        tracker.reset(0, 0)
        tracker.onSetComposing("d")
        assertTrue(tracker.isExternalMove(3, 3, -1, -1))
    }

    @Test
    fun deleteBackwardIsPredictedExactly() {
        val tracker = tracker()
        tracker.reset(5, 5)
        tracker.onDeleteBackward(2)
        tracker.onSetComposing("d")
        // Bản báo của lần xoá tới trễ, sau khi đã soạn "d".
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertFalse(tracker.isExternalMove(4, 4, 3, 4))
        assertTrue(tracker.isExternalMove(5, 5, 3, 4))
    }

    @Test
    fun deleteOnEmptyFieldLeavesNothingThatAbsorbsLaterMoves() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onDeleteBackward(0)
        tracker.onCommit("2")
        tracker.onCommit(" ")
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        tracker.onSetComposing("đ")
        tracker.onSetComposing("đi")
        assertFalse(tracker.isExternalMove(3, 3, 2, 3))
        assertFalse(tracker.isExternalMove(4, 4, 2, 4))
        assertTrue(tracker.isExternalMove(1, 1, 2, 4))
    }

    @Test
    fun unknownStartTakesFirstUpdateAsReference() {
        val tracker = tracker()
        tracker.reset(-1, -1)
        tracker.onSetComposing("ab")
        assertFalse(tracker.isExternalMove(12, 12, 10, 12))
        tracker.onSetComposing("abc")
        assertFalse(tracker.isExternalMove(13, 13, 10, 13))
        assertTrue(tracker.isExternalMove(4, 4, 10, 13))
    }

    @Test
    fun unknownEditTakesNextUpdateAsReference() {
        val tracker = tracker()
        tracker.reset(3, 3)
        // Enter / lệnh của ô nhập: ô nhập tự quyết kết quả (xuống dòng, xoá ô nhập sau khi Gửi...).
        tracker.onUnknownEdit()
        assertFalse(tracker.isExternalMove(0, 0, -1, -1))
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        assertTrue(tracker.isExternalMove(3, 3, 0, 1))
    }

    @Test
    fun hiddenKeyboardKeepsTrackingWithoutReset() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
        // Ẩn rồi hiện lại bàn phím ở cùng ô nhập: không reset về initialSelStart cũ (0) mà đoán tiếp từ vị trí 4.
        tracker.onSetComposing("d")
        tracker.onSetComposing("đ")
        assertFalse(tracker.isExternalMove(5, 5, 4, 5))
        assertFalse(tracker.isExternalMove(5, 5, 4, 5))
    }

    @Test
    fun staleEntriesExpireSoTheyCannotAbsorbATap() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onSetComposing("a")
        tracker.onSetComposing("ab")
        tracker.onSetComposing("a")
        tracker.onSetComposing("")
        // Ô nhập gộp các bản báo nên vị trí (0, không soạn) không bao giờ được báo.
        now = 1_500
        tracker.onSetComposing("c")
        assertFalse(tracker.isExternalMove(1, 1, 0, 1))
        now = 1_600
        assertTrue(tracker.isExternalMove(0, 0, -1, -1))
    }

    @Test
    fun recentStaleEntriesStillMatch() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit(" ")
        now = 900
        tracker.onSetComposing("d")
        assertFalse(tracker.isExternalMove(1, 1, -1, -1))
        assertFalse(tracker.isExternalMove(2, 2, 1, 2))
    }

    @Test
    fun positionIsKnownOnlyAfterReference() {
        val tracker = tracker()
        tracker.reset(-1, -1)
        assertNull(tracker.position())
        tracker.isExternalMove(4, 4, -1, -1)
        assertEquals(4, tracker.position())
        tracker.onCommit("ab")
        assertEquals(6, tracker.position())
        tracker.isExternalMove(1, 3, -1, -1)
        assertNull(tracker.position())
    }

    @Test
    fun reopeningWordIsNotExternal() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("xin ")
        tracker.onDeleteBackward(1)
        tracker.onSetComposingRegion(0, 3)
        tracker.onSetComposing("xinh")
        assertFalse(tracker.isExternalMove(4, 4, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
        assertFalse(tracker.isExternalMove(4, 4, 0, 4))
    }

    @Test
    fun replaceBeforeCursorIsNotExternalEvenWhenBatched() {
        val tracker = tracker()
        tracker.reset(0, 0)
        tracker.onCommit("the ")
        tracker.onDeleteBackward(4)
        tracker.onCommit("teh")
        // Ô nhập gộp batch edit nên chỉ báo vị trí cuối.
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        assertEquals(3, tracker.position())
    }

    @Test
    fun composingRegionIsNormalisedLikeTheEditor() {
        val tracker = tracker()
        tracker.reset(3, 3)
        // Ô nhập đảo đầu cuối bị ngược.
        tracker.onSetComposingRegion(3, 0)
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
        // Vùng rỗng là bỏ vùng soạn.
        tracker.onSetComposingRegion(2, 2)
        assertFalse(tracker.isExternalMove(3, 3, -1, -1))
        // Đầu âm bị kẹp về 0.
        tracker.onSetComposingRegion(-2, 3)
        assertFalse(tracker.isExternalMove(3, 3, 0, 3))
    }
}
