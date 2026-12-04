package vn.projectb.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageSnifferTest {
    private fun bytes(vararg parts: Any): ByteArray = parts.flatMap { part ->
        when (part) {
            is String -> part.toByteArray(Charsets.US_ASCII).toList()
            is Int -> listOf(part.toByte())
            is ByteArray -> part.toList()
            else -> error("kiểu lạ")
        }
    }.toByteArray()

    private fun webpVp8x(flags: Int, widthMinus1: Int, heightMinus1: Int) = bytes(
        "RIFF", 0, 0, 0, 0, "WEBP", "VP8X", 10, 0, 0, 0, flags, 0, 0, 0,
        widthMinus1 and 0xFF, (widthMinus1 shr 8) and 0xFF, (widthMinus1 shr 16) and 0xFF,
        heightMinus1 and 0xFF, (heightMinus1 shr 8) and 0xFF, (heightMinus1 shr 16) and 0xFF,
    )

    @Test
    fun gifIsAlwaysKeptAsAnimatedWithLogicalScreenSize() {
        val head = bytes("GIF89a", 0x2C, 0x01, 0xC8, 0x00, ByteArray(20))
        assertEquals(ImageHeader("image/gif", animated = true, width = 300, height = 200), ImageSniffer.sniff(head))
        assertEquals("image/gif", ImageSniffer.sniff(bytes("GIF87a", 1, 0, 1, 0, ByteArray(20)))?.mime)
    }

    @Test
    fun animatedWebpReadsCanvasSize() {
        assertEquals(ImageHeader("image/webp", animated = true, width = 512, height = 256), ImageSniffer.sniff(webpVp8x(0x12, 511, 255)))
    }

    @Test
    fun webpWithoutAnimationFlagIsStatic() {
        assertEquals(false, ImageSniffer.sniff(webpVp8x(0x10, 99, 99))?.animated)
        val simple = bytes("RIFF", 0, 0, 0, 0, "WEBP", "VP8 ", ByteArray(14))
        assertEquals(ImageHeader("image/webp", animated = false, width = 0, height = 0), ImageSniffer.sniff(simple))
    }

    @Test
    fun otherFormatsAndShortInputAreUnknown() {
        assertNull(ImageSniffer.sniff(bytes(0x89, "PNG", 0x0D, 0x0A, 0x1A, 0x0A, ByteArray(22))))
        assertNull(ImageSniffer.sniff(bytes("GIF8")))
        assertNull(ImageSniffer.sniff(ByteArray(0)))
    }
}
