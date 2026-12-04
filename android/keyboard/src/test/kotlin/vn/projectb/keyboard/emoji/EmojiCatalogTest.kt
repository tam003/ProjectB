package vn.projectb.keyboard.emoji

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmojiCatalogTest {
    private val sample = listOf(
        "# chú thích",
        "Smileys & Emotion\t😀\t\tmặt cười toe toét|cười|mặt\tgrinning face|face|grin",
        "Smileys & Emotion\t😂\t\tmặt cười ra nước mắt|cười|nước mắt\tface with tears of joy|joy|laugh",
        "People & Body\t👍\t👍🏻 👍🏿\tthích|ngón cái\tthumbs up|+1",
        "Animals & Nature\t🐱\t\tmèo|mặt mèo\tcat face|cat",
        "Flags\t🇻🇳\t\tcờ: việt nam\tflag: vietnam",
        "Nhóm lạ\t🧪\t\tthử\ttest",
    ).joinToString("\n")

    private val catalog = EmojiCatalog.parse(sample)

    @Test
    fun parsesGroupsInFileOrderAndSkipsUnknownGroups() {
        assertEquals(listOf("😀", "😂"), catalog.groups.getValue(EmojiGroup.SMILEYS).map { it.base })
        assertEquals(listOf("👍🏻", "👍🏿"), catalog.groups.getValue(EmojiGroup.PEOPLE).single().tones)
        assertEquals(5, catalog.size)
        assertEquals(emptyList(), catalog.groups[EmojiGroup.SYMBOLS].orEmpty())
    }

    @Test
    fun hidesEmojiDeviceCannotDraw() {
        val limited = EmojiCatalog.parse(sample) { it != "🐱" && it != "👍🏿" }
        assertEquals(emptyList(), limited.groups[EmojiGroup.ANIMALS].orEmpty())
        assertEquals(listOf("👍🏻"), limited.groups.getValue(EmojiGroup.PEOPLE).single().tones)
    }

    @Test
    fun searchIgnoresVietnameseDiacritics() {
        assertEquals(listOf("😀", "😂"), catalog.search("cuoi").map { it.base })
        assertEquals(listOf("😀", "😂"), catalog.search("CƯỜI").map { it.base })
        assertEquals(listOf("🐱"), catalog.search("meo").map { it.base })
    }

    @Test
    fun closerMatchRanksFirst() {
        assertEquals("😂", catalog.search("nuoc mat").first().base)
        assertEquals("😀", catalog.search("mat cuoi toe").first().base)
    }

    @Test
    fun everyWordOfTheQueryMustMatch() {
        assertEquals(emptyList(), catalog.search("cuoi meo"))
        assertEquals(listOf("🇻🇳"), catalog.search("viet nam").map { it.base })
    }

    @Test
    fun searchesEnglishKeywordsToo() {
        assertEquals(listOf("👍"), catalog.search("thumbs").map { it.base })
        assertEquals(emptyList(), catalog.search("   "))
    }

    @Test
    fun findsEmojiByTonedVariant() {
        assertEquals("👍", catalog.find("👍🏻")?.base)
        assertEquals("😀", catalog.find("😀")?.base)
        assertEquals(null, catalog.find("🧪"))
    }

    @Test
    fun kaomojiAreDistinctAndNotBlank() {
        assertTrue(Kaomoji.ALL.size >= 20)
        assertEquals(Kaomoji.ALL.size, Kaomoji.ALL.toSet().size)
        assertTrue(Kaomoji.ALL.none { it.isBlank() })
    }

    @Test
    fun bundledDataHasEveryGroupAndSearchesInBothLanguages() {
        val real = EmojiCatalog.parse(File("src/main/assets/emoji/emoji.tsv").readText())
        assertTrue(real.size > 1_500, "chỉ có ${real.size} emoji")
        for (group in EmojiGroup.entries) assertTrue(real.groups[group].orEmpty().isNotEmpty(), group.name)
        assertTrue(real.search("heart").any { it.base == "\u2764\uFE0F" })
        assertTrue(real.search("cuoi").isNotEmpty())
        assertTrue(real.groups.getValue(EmojiGroup.PEOPLE).any { it.tones.size == 5 })
    }
}
