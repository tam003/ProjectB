package vn.projectb.data

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThemeSpecTest {
    @Test
    fun colorParseAcceptsRgbAndArgbAndFormatsArgb() {
        assertEquals(0xFF1A73E8.toInt(), ThemeColor.parse("#1A73E8"))
        assertEquals(0x801A73E8.toInt(), ThemeColor.parse("#801a73e8"))
        assertEquals("#801A73E8", ThemeColor.formatArgb(0x801A73E8.toInt()))
        assertNull(ThemeColor.parse("1A73E8"))
        assertNull(ThemeColor.parse("#12345"))
        assertNull(ThemeColor.parse("#GGGGGG"))
        assertNull(ThemeColor.parse("#+12345"))
        assertNull(ThemeColor.parse("#-12345"))
        assertNull(ThemeColor.parse("#+123456"))
    }

    @Test
    fun hsvRoundTripAndContrastAndDarkDetection() {
        val original = 0xFF3366CC.toInt()
        val hsv = ThemeColor.rgbToHsv(original)
        val restored = ThemeColor.hsvToArgb(hsv[0], hsv[1], hsv[2], alpha = 0xFF)
        assertTrue(abs(((original shr 16) and 0xFF) - ((restored shr 16) and 0xFF)) <= 1)
        assertTrue(abs(((original shr 8) and 0xFF) - ((restored shr 8) and 0xFF)) <= 1)
        assertTrue(abs((original and 0xFF) - (restored and 0xFF)) <= 1)

        assertTrue(ThemeColor.contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()) > 20.0)
        assertTrue(ThemeColor.contrastRatio(0xFF777777.toInt(), 0xFF808080.toInt()) < 1.5)
        assertTrue(ThemeColor.isDark(0xFF202124.toInt()))
        assertFalse(ThemeColor.isDark(0xFFE8EAED.toInt()))
    }

    @Test
    fun jsonRoundTripPreservesAllFields() {
        val spec = ThemeSpec(
            name = "Biển đêm",
            isDark = true,
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.GRADIENT,
                color = "#FF0D1B2A",
                gradientEnd = "#FF1B263B",
                gradientAngle = 45,
                blurRadius = 12,
                dimAlpha = 40,
            ),
            key = ThemeKeySpec(
                fillColor = "#FF415A77",
                functionFillColor = "#FF1B263B",
                pressedColor = "#FF778DA9",
                accentColor = "#FFE0FBFC",
                opacity = 70,
                cornerRadiusDp = 10,
                borderEnabled = true,
                borderColor = "#66FFFFFF",
                borderWidthDp = 1.5f,
                shadowEnabled = false,
            ),
            colors = ThemeColorsSpec(
                text = "#FFFFFFFF",
                functionText = "#FFE0E1DD",
                hint = "#FFB0BEC5",
                divider = "#FF415A77",
                popupBg = "#FF1B263B",
                popupText = "#FFFFFFFF",
                popupAccent = "#FF778DA9",
                topBarBg = "#CC0D1B2A",
                topBarText = "#FFFFFFFF",
            ),
            font = ThemeFont.BE_VIETNAM.id,
        )
        val encoded = spec.encode()
        val parsed = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(encoded))
        assertEquals(spec, parsed.spec)
    }

    @Test
    fun missingFieldsUseDefaultsAndUnknownFutureFieldsAreIgnored() {
        val json = """
            {
              "formatVersion": 1,
              "name": "  Chủ đề tương lai  ",
              "effect": "RIPPLE",
              "soundPack": "mechanical"
            }
        """.trimIndent()
        val parsed = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(json))
        assertEquals("Chủ đề tương lai", parsed.spec.name)
        assertEquals(ThemeBackgroundType.SOLID, parsed.spec.background.type)
        assertEquals(100, parsed.spec.key.opacity)
        assertEquals(ThemeFont.SYSTEM.id, parsed.spec.font)
    }

    @Test
    fun rejectsUnsupportedFormatVersion() {
        assertIs<ThemeSpecParseResult.UnsupportedVersion>(ThemeSpec.parse("""{"formatVersion": 2}"""))
        assertIs<ThemeSpecParseResult.UnsupportedVersion>(ThemeSpec.parse("""{"formatVersion": 0}"""))
        assertIs<ThemeSpecParseResult.InvalidJson>(ThemeSpec.parse("not json"))
    }

    @Test
    fun sanitizedClampsRangesAndFixesInvalidImageOrFont() {
        val dirty = ThemeSpec(
            name = "a".repeat(60),
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "bad",
                gradientAngle = 33,
                imageFile = "../evil.png",
                blurRadius = 99,
                dimAlpha = -5,
            ),
            key = ThemeKeySpec(
                opacity = 150,
                cornerRadiusDp = -2,
                borderWidthDp = 5.0f,
            ),
            font = "unknown_font",
        ).sanitized()
        assertEquals(40, dirty.name.length)
        assertEquals(ThemeBackgroundType.SOLID, dirty.background.type)
        assertNull(dirty.background.imageFile)
        assertEquals(135, dirty.background.gradientAngle)
        assertEquals(25, dirty.background.blurRadius)
        assertEquals(0, dirty.background.dimAlpha)
        assertEquals(100, dirty.key.opacity)
        assertEquals(0, dirty.key.cornerRadiusDp)
        assertEquals(2.0f, dirty.key.borderWidthDp)
        assertEquals(ThemeFont.SYSTEM.id, dirty.font)

        val nanBorder = ThemeSpec(
            key = ThemeKeySpec(borderWidthDp = Float.NaN),
        ).sanitized()
        assertEquals(ThemeKeySpec.DEFAULT_BORDER_WIDTH_DP, nanBorder.key.borderWidthDp)
    }

    @Test
    fun encodeRawAndDecodeRawPreserveUnsanitizedDraftState() {
        val draft = ThemeSpec(
            name = "",
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = null),
        )
        val decoded = ThemeSpec.decodeRaw(draft.encodeRaw())
        assertEquals(draft, decoded)
        assertNull(ThemeSpec.decodeRaw("{invalid"))
    }
}
