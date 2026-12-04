package vn.projectb.keyboard.media

import vn.projectb.data.MediaKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaSendPlanTest {
    private fun plan(mime: String, kind: MediaKind, vararg accepted: String) = MediaSendPlan.choose(mime, kind, accepted.toList())

    @Test
    fun gifGoesAsGifWhenAccepted() {
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "image/gif", "image/png"))
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "image/*"))
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "*/*"))
    }

    @Test
    fun staticWebpGoesAsIsOrAsPng() {
        assertEquals(SendPlan.Commit("image/webp", convertToPng = false), plan("image/webp", MediaKind.STICKER, "image/webp"))
        assertEquals(SendPlan.Commit("image/png", convertToPng = true), plan("image/webp", MediaKind.STICKER, "image/png", "image/gif"))
    }

    @Test
    fun animatedWebpIsNeverConvertedToPng() {
        assertEquals(SendPlan.Commit("image/webp", convertToPng = false), plan("image/webp", MediaKind.GIF, "image/webp"))
        assertEquals(SendPlan.Share, plan("image/webp", MediaKind.GIF, "image/png", "image/gif"))
    }

    @Test
    fun nothingMatchingMeansShare() {
        assertEquals(SendPlan.Share, plan("image/gif", MediaKind.GIF))
        assertEquals(SendPlan.Share, plan("image/gif", MediaKind.GIF, "image/png", "video/*"))
        assertEquals(SendPlan.Share, plan("image/webp", MediaKind.STICKER, "text/plain"))
    }

    @Test
    fun mimeMatchingIgnoresCaseAndHandlesWildcards() {
        assertTrue(MediaSendPlan.matches("IMAGE/GIF", "image/gif"))
        assertTrue(MediaSendPlan.matches("image/*", "image/webp"))
        assertFalse(MediaSendPlan.matches("image/*", "video/mp4"))
        assertFalse(MediaSendPlan.matches("image/png", "image/gif"))
        assertFalse(MediaSendPlan.matches("image", "image/gif"))
    }
}
