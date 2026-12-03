package vn.projectb.vietnamese

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineRestoreTest {
    @Test
    fun restoreReentersComposingForVisibleWord() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("việt"))
        assertEquals("việt", engine.composing)
        assertEquals("vieetj", engine.rawKeys)
        assertEquals("viết", engine.type('s'))
    }

    @Test
    fun restoreKeepsCase() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("Việt"))
        assertEquals("Việt", engine.composing)
    }

    @Test
    fun restoreWithVni() {
        val engine = VietnameseEngine(EngineConfig(method = InputMethod.VNI))
        assertTrue(engine.restore("được"))
        assertEquals("d9u7o7c5", engine.rawKeys)
        assertEquals("đước", engine.type('1'))
    }

    @Test
    fun restoreRefusesWordThatDoesNotRecompose() {
        val engine = VietnameseEngine()
        // Mã hoá lại "thuở" ra phím thuowr, gõ lại hiện thưở: không phải cùng chữ.
        assertFalse(engine.restore("thuở"))
        assertEquals("", engine.composing)
        assertFalse(engine.restore("a1"))
        assertFalse(engine.restore(""))
    }

    @Test
    fun restoredWordIsNeverRawRestoredOnFinish() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("tươ"))
        // Gõ thật thì "tươ" chốt thành phím thô; từ mở lại thì giữ nguyên chữ người dùng đã thấy.
        assertEquals("tươ", engine.finishWord())
    }

    @Test
    fun restoredForeignWordStaysAsIs() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("windows"))
        assertEquals("windows", engine.composing)
        assertEquals("windowss", engine.type('s'))
    }

    @Test
    fun looksForeignTracksInvalidWords() {
        val engine = VietnameseEngine()
        "vieet".forEach { engine.type(it) }
        assertFalse(engine.looksForeign)
        engine.reset()
        "teh".forEach { engine.type(it) }
        assertTrue(engine.looksForeign)
        engine.reset()
        "win".forEach { engine.type(it) }
        assertEquals("win", engine.composing)
        assertTrue(engine.looksForeign)
        engine.reset()
        assertFalse(engine.looksForeign)
    }

    @Test
    fun restoreRefusesWordThatFinishWouldRewrite() {
        val engine = VietnameseEngine()
        // Chốt sẽ viết lại ươ cuối từ sau h/th/kh thành uơ: không nhận để từ mở lại không bị đổi mà không ai sửa.
        assertFalse(engine.restore("hươ"))
        assertFalse(engine.restore("thươ"))
        assertEquals("", engine.composing)
        assertTrue(engine.restore("tươ"))
        assertEquals("tươ", engine.finishWord())
    }

    @Test
    fun restoredPlainLetterWordKeepsRawKeyFallback() {
        val engine = VietnameseEngine()
        assertTrue(engine.restore("t"))
        engine.type('w')
        engine.type('o')
        // Phím mã hoá lại của "t" chưa biến đổi gì, nên "two" vẫn khôi phục được về phím thô.
        assertEquals("two", engine.finishWord())
    }
}
