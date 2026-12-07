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
    fun animatedWebpIsNeverConvertedToPngAndPrefersGif() {
        assertEquals(SendPlan.Commit("image/webp", convertToPng = false), plan("image/webp", MediaKind.GIF, "image/webp"))
        assertEquals(SendPlan.Share, plan("image/webp", MediaKind.GIF, "image/png"))
        assertEquals(
            SendPlan.Commit("image/gif", convertToPng = false, convertToGif = true),
            plan("image/webp", MediaKind.GIF, "image/png", "image/gif"),
        )
    }

    @Test
    fun animatedWebpPrefersGifForMessengerTelegramAndWildcardEditors() {
        val expected = SendPlan.Commit("image/gif", convertToPng = false, fitSquare512 = false, convertToGif = true)
        // Messenger: khai báo cả gif, jpeg, png, webp -> phải gửi image/gif để không bị nén thành JPEG tĩnh.
        assertEquals(expected, plan("image/webp", MediaKind.GIF, "image/gif", "image/jpeg", "image/png", "image/webp"))
        // Telegram: khai báo webp, gif, png -> phải gửi image/gif để không bị đóng băng thành sticker WebP tĩnh.
        assertEquals(expected, plan("image/webp", MediaKind.GIF, "image/webp", "image/gif", "image/png"))
        assertEquals(expected, plan("image/webp", MediaKind.GIF, "image/*"))
        assertEquals(expected, plan("image/webp", MediaKind.GIF, "*/*"))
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

    @Test
    fun whatsappExplicitWastickerSelectsWaStickerAndSquare512ForStaticWebp() {
        assertEquals(
            SendPlan.Commit(MediaSendPlan.WA_STICKER, convertToPng = false, fitSquare512 = true),
            plan("image/webp", MediaKind.STICKER, "image/webp.wasticker", "image/webp", "image/png"),
        )
        assertEquals(
            SendPlan.Commit(MediaSendPlan.WA_STICKER, convertToPng = false, fitSquare512 = true),
            plan("image/webp", MediaKind.STICKER, "IMAGE/WEBP.WASTICKER; version=1"),
        )
    }

    @Test
    fun animatedWebpDoesNotUseWhatsappStaticWasticker() {
        assertEquals(
            SendPlan.Commit("image/webp", convertToPng = false, fitSquare512 = false),
            plan("image/webp", MediaKind.GIF, "image/webp.wasticker", "image/webp"),
        )
        assertEquals(
            SendPlan.Share,
            plan("image/webp", MediaKind.GIF, "image/webp.wasticker"),
        )
    }

    @Test
    fun wildcardEditorReceivesStandardWebpInsteadOfWasticker() {
        assertEquals(
            SendPlan.Commit("image/webp", convertToPng = false, fitSquare512 = false),
            plan("image/webp", MediaKind.STICKER, "image/*"),
        )
        assertEquals(
            SendPlan.Commit("image/webp", convertToPng = false, fitSquare512 = false),
            plan("image/webp", MediaKind.STICKER, "*/*"),
        )
    }

    @Test
    fun telegramTransparentWebpSendsOriginalWebpWithoutPngConversion() {
        assertEquals(
            SendPlan.Commit("image/webp", convertToPng = false, fitSquare512 = false),
            plan("image/webp", MediaKind.STICKER, "image/webp", "image/png", "image/gif"),
        )
    }

    @Test
    fun mediaLinksAllowsStoreAndStorageRoutes() {
        assertEquals(MediaLinks.STORE_ROUTE, MediaLinks.allowedRoute(MediaLinks.STORE_ROUTE))
        assertEquals(MediaLinks.STORAGE_ROUTE, MediaLinks.allowedRoute(MediaLinks.STORAGE_ROUTE))
        assertEquals(MediaLinks.STICKERS_ROUTE, MediaLinks.allowedRoute(MediaLinks.STICKERS_ROUTE))
        assertEquals(MediaLinks.THEMES_ROUTE, MediaLinks.allowedRoute(MediaLinks.THEMES_ROUTE))
        assertEquals(null, MediaLinks.allowedRoute("unknown/route"))
    }
}
