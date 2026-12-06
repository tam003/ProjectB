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
    fun keyEffectTypeAndSoundPackCatalogAndFallback() {
        assertEquals(
            listOf(
                "Không",
                "Gợn sóng",
                "Sao bay",
                "Tim bay",
                "Tuyết rơi",
                "Hoa đào bay",
                "Lá phong rơi",
                "Đom đóm",
                "Lấp lánh",
                "Bong bóng",
                "Mưa rơi",
                "Phím sáng",
                "Viền RGB",
            ),
            KeyEffectType.entries.map { it.displayName },
        )
        assertEquals(SoundPack.SYSTEM, SoundPack.fromId(null))
        assertEquals(SoundPack.SYSTEM, SoundPack.fromId("unknown"))
        for (pack in SoundPack.entries) {
            assertEquals(pack, SoundPack.fromId(pack.id))
        }
        assertEquals(
            listOf("system", "mechanical", "typewriter", "soft_pop", "water_drop"),
            SoundPack.entries.map { it.id },
        )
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
            effect = KeyEffectType.STAR,
            soundPack = SoundPack.MECHANICAL.id,
        )
        val encoded = spec.encode()
        val parsed = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(encoded))
        assertEquals(1, parsed.spec.formatVersion)
        assertEquals(spec, parsed.spec)

        val animatedSpec = spec.copy(
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF0D1B2A",
                imageFile = "background.gif",
                blurRadius = 0,
                dimAlpha = 20,
                animatedImage = true,
            ),
        )
        val parsedAnim = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(animatedSpec.encode()))
        assertEquals(animatedSpec, parsedAnim.spec)
    }

    @Test
    fun missingFieldsUseDefaultsAndUnknownFutureFieldsAreIgnored() {
        val m4aJson = """
            {
              "formatVersion": 1,
              "name": "  Chủ đề M4a  "
            }
        """.trimIndent()
        val parsedM4a = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(m4aJson))
        assertEquals("Chủ đề M4a", parsedM4a.spec.name)
        assertEquals(ThemeBackgroundType.SOLID, parsedM4a.spec.background.type)
        assertFalse(parsedM4a.spec.background.animatedImage)
        assertEquals(100, parsedM4a.spec.key.opacity)
        assertEquals(ThemeFont.SYSTEM.id, parsedM4a.spec.font)
        assertEquals(KeyEffectType.NONE, parsedM4a.spec.effect)
        assertEquals(SoundPack.SYSTEM.id, parsedM4a.spec.soundPack)

        val futureJson = """
            {
              "formatVersion": 1,
              "name": "Chủ đề tương lai",
              "effect": "RIPPLE",
              "soundPack": "mechanical",
              "futureField": "ignored"
            }
        """.trimIndent()
        val parsedFuture = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(futureJson))
        assertEquals(KeyEffectType.RIPPLE, parsedFuture.spec.effect)
        assertEquals(SoundPack.MECHANICAL.id, parsedFuture.spec.soundPack)

        val unknownEffectJson = """
            {
              "formatVersion": 1,
              "effect": "SUPER_LASER",
              "soundPack": "future_pack"
            }
        """.trimIndent()
        val parsedUnknown = assertIs<ThemeSpecParseResult.Success>(ThemeSpec.parse(unknownEffectJson))
        assertEquals(KeyEffectType.NONE, parsedUnknown.spec.effect)
        assertEquals(SoundPack.SYSTEM.id, parsedUnknown.spec.soundPack)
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
                animatedImage = true,
            ),
            key = ThemeKeySpec(
                opacity = 150,
                cornerRadiusDp = -2,
                borderWidthDp = 5.0f,
            ),
            font = "unknown_font",
            soundPack = "unknown_pack",
        ).sanitized()
        assertEquals(40, dirty.name.length)
        assertEquals(ThemeBackgroundType.SOLID, dirty.background.type)
        assertNull(dirty.background.imageFile)
        assertFalse(dirty.background.animatedImage)
        assertEquals(135, dirty.background.gradientAngle)
        assertEquals(25, dirty.background.blurRadius)
        assertEquals(0, dirty.background.dimAlpha)
        assertEquals(100, dirty.key.opacity)
        assertEquals(0, dirty.key.cornerRadiusDp)
        assertEquals(2.0f, dirty.key.borderWidthDp)
        assertEquals(ThemeFont.SYSTEM.id, dirty.font)
        assertEquals(SoundPack.SYSTEM.id, dirty.soundPack)

        val animatedBlurReset = ThemeSpec(
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                imageFile = "background.gif",
                blurRadius = 15,
                animatedImage = true,
            ),
        ).sanitized()
        assertTrue(animatedBlurReset.background.animatedImage)
        assertEquals(0, animatedBlurReset.background.blurRadius)

        val solidAnimatedReset = ThemeSpec(
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.SOLID,
                animatedImage = true,
            ),
        ).sanitized()
        assertFalse(solidAnimatedReset.background.animatedImage)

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

    @Test
    fun keyShapeDefaultsOnMissingOrUnknownAndTemplatesPreservePalette() {
        val missingShape = ThemeSpec.parse("""{"formatVersion":1,"name":"Cũ","key":{"fillColor":"#FFFFFFFF"}}""")
        assertTrue(missingShape is ThemeSpecParseResult.Success)
        assertEquals(KeyShape.ROUNDED, missingShape.spec.key.shape)

        val unknownShape = ThemeSpec.parse("""{"formatVersion":1,"name":"Mới","key":{"shape":"HEXAGON_99"}}""")
        assertTrue(unknownShape is ThemeSpecParseResult.Success)
        assertEquals(KeyShape.ROUNDED, unknownShape.spec.key.shape)

        val custom = BuiltInThemes.LIGHT_SPEC.copy(
            key = BuiltInThemes.LIGHT_SPEC.key.copy(fillColor = "#FF123456", accentColor = "#FF654321"),
            colors = BuiltInThemes.LIGHT_SPEC.colors.copy(text = "#FFFAFAFA"),
        )
        for (template in KeyTemplates.ALL) {
            val applied = template.applyTo(custom)
            assertEquals(template.shape, applied.key.shape, template.id)
            assertEquals("#FF123456", applied.key.fillColor, template.id)
            assertEquals("#FF654321", applied.key.accentColor, template.id)
            assertEquals("#FFFAFAFA", applied.colors.text, template.id)
            assertTrue(template.matches(applied.key), template.id)
            val roundTrip = ThemeSpec.parse(applied.encode())
            assertTrue(roundTrip is ThemeSpecParseResult.Success, template.id)
            assertEquals(template.shape, roundTrip.spec.key.shape, template.id)
        }

        // Mẫu OUTLINE / UNDERLINE tự nâng độ tương phản viền khi viền cũ quá nhạt trên nền sáng.
        val outline = KeyTemplates.ALL.first { it.id == "outline" }.applyTo(BuiltInThemes.LIGHT_SPEC)
        val bg = ThemeColor.parse(outline.background.color)!!
        val border = ThemeColor.blendOver(ThemeColor.parse(outline.key.borderColor)!!, bg)
        assertTrue(ThemeColor.contrastRatio(border, bg) >= 1.8)

        // Mọi hình dạng KeyShape đều có ít nhất 1 mẫu; nhóm phổ biến gọn 8 mẫu, mặc định nền mờ.
        assertEquals(21, KeyShape.entries.size)
        assertEquals(8, KeyTemplates.POPULAR.size)
        assertEquals(16, KeyTemplates.EXTRA.size)
        assertEquals(24, KeyTemplates.ALL.size)
        assertEquals(KeyShape.entries.toSet(), KeyTemplates.ALL.map { it.shape }.toSet())
        assertEquals("frosted", KeyTemplates.DEFAULT.id)
        assertEquals(KeyShape.GLASS, KeyTemplates.DEFAULT.shape)
        assertEquals(KeyTemplates.DEFAULT_FROSTED_OPACITY, KeyTemplates.DEFAULT.opacity)

        // Chủ đề mới mặc định dùng phím nền mờ; mọi mẫu có nền (trừ solid/outline/underline) đều bán trong suốt (< 100%).
        val newDraft = KeyTemplates.newThemeDraft(BuiltInThemes.LIGHT_SPEC)
        assertEquals(KeyShape.GLASS, newDraft.key.shape)
        assertEquals(KeyTemplates.DEFAULT_FROSTED_OPACITY, newDraft.key.opacity)
        for (tpl in KeyTemplates.ALL) {
            if (tpl.id != "solid" && tpl.shape != KeyShape.OUTLINE && tpl.shape != KeyShape.UNDERLINE) {
                assertTrue(tpl.opacity < 100, "${tpl.id} cần mặc định nền mờ (<100%), nhận ${tpl.opacity}")
            }
        }

        // Gắn ảnh nền tự động hạ phím đặc về nền mờ nhưng giữ nguyên hình dạng đặc biệt (vd: CAT_EAR).
        val opaqueRounded = BuiltInThemes.LIGHT_SPEC.copy(key = BuiltInThemes.LIGHT_SPEC.key.copy(opacity = 100, shape = KeyShape.ROUNDED))
        val frostedFromImage = KeyTemplates.applyFrostedDefaultForImage(opaqueRounded)
        assertEquals(KeyShape.GLASS, frostedFromImage.key.shape)
        assertEquals(KeyTemplates.DEFAULT_FROSTED_OPACITY, frostedFromImage.key.opacity)

        val opaqueCat = BuiltInThemes.LIGHT_SPEC.copy(key = BuiltInThemes.LIGHT_SPEC.key.copy(opacity = 100, shape = KeyShape.CAT_EAR))
        val frostedCat = KeyTemplates.applyFrostedDefaultForImage(opaqueCat)
        assertEquals(KeyShape.CAT_EAR, frostedCat.key.shape)
        assertEquals(KeyTemplates.DEFAULT_FROSTED_OPACITY, frostedCat.key.opacity)

        // Mẫu NEON lấy màu nhấn chủ đề làm màu viền phát sáng.
        val neon = KeyTemplates.ALL.first { it.id == "neon" }.applyTo(custom)
        assertEquals("#E6654321", neon.key.borderColor)
        assertTrue(KeyTemplates.isInExtra(neon.key))
        assertFalse(KeyTemplates.isInExtra(newDraft.key))
    }
}
