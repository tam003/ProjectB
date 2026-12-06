package vn.projectb.keyboard.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.CustomThemeEntity
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SoundPack
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeColor
import vn.projectb.data.ThemeDao
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeResolverTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun directBootNullRepositoryFallsBackFromCustomToSystem() {
        val settings = KeyboardSettings(themeId = "custom:missing")
        val light = ThemeResolver.resolve(context, settings, isSystemDark = false, repository = null)
        val dark = ThemeResolver.resolve(context, settings, isSystemDark = true, repository = null)
        assertEquals(BuiltInThemes.ID_SYSTEM, light.id)
        assertFalse(light.isDark)
        assertEquals(BuiltInThemes.ID_SYSTEM, dark.id)
        assertTrue(dark.isDark)
    }

    @Test
    fun materialYouFallsBackBelowApi31AndResolvesOnApi31Plus() {
        val settings = KeyboardSettings(themeId = BuiltInThemes.ID_MATERIAL_YOU)
        val legacy = ThemeResolver.resolve(context, settings, isSystemDark = false, repository = null, sdkInt = 30)
        assertEquals(BuiltInThemes.ID_SYSTEM, legacy.id)

        val modernDark = ThemeResolver.resolve(context, settings, isSystemDark = true, repository = null, sdkInt = 34)
        assertEquals(BuiltInThemes.ID_MATERIAL_YOU, modernDark.id)
        assertEquals("Material You", modernDark.name)
        assertTrue(modernDark.isDark)

        val modernLight = ThemeResolver.resolve(context, settings, isSystemDark = false, repository = null, sdkInt = 34)
        assertEquals(BuiltInThemes.ID_MATERIAL_YOU, modernLight.id)
        assertEquals("Material You", modernLight.name)
        assertFalse(modernLight.isDark)
    }

    @Test
    fun materialYouFallsBackToSystemSpecWhenSystemColorResourceMissing() {
        val base = context
        @Suppress("DEPRECATION")
        val brokenResources = object : Resources(base.resources.assets, base.resources.displayMetrics, base.resources.configuration) {
            override fun getColor(id: Int): Int = throw NotFoundException("missing $id")
            override fun getColor(id: Int, theme: Theme?): Int = throw NotFoundException("missing $id")
        }
        val brokenContext = object : ContextWrapper(base) {
            override fun getResources(): Resources = brokenResources
        }

        val lightFallback = MaterialYouColors.resolveSpec(brokenContext, isSystemDark = false, sdkInt = 34)
        val darkFallback = MaterialYouColors.resolveSpec(brokenContext, isSystemDark = true, sdkInt = 34)

        assertEquals(BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, false), lightFallback)
        assertEquals(BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, true), darkFallback)
    }

    @Test
    fun resolvesCustomThemeAndFallsBackWhenJsonCorruptOrPathUnsafe() = runBlocking {
        val root = File(tmp.root, "themes")
        val repo = ThemeRepository(FakeThemeDao(), root)
        val spec = BuiltInThemes.specFor(BuiltInThemes.ID_AMOLED, isSystemDark = true).copy(name = "Test AMOLED")
        val saved = repo.saveNew(spec)

        val resolved = ThemeResolver.resolve(context, KeyboardSettings(themeId = saved.id), isSystemDark = false, repository = repo)
        assertEquals(saved.id, resolved.id)
        assertEquals("Test AMOLED", resolved.name)

        // Làm hỏng theme.json: không sập, lùi về builtin:system.
        File(File(root, saved.dirName), "theme.json").writeText("{corrupt")
        val fallback = ThemeResolver.resolve(context, KeyboardSettings(themeId = saved.id), isSystemDark = false, repository = repo)
        assertEquals(BuiltInThemes.ID_SYSTEM, fallback.id)

        // Đường dẫn thoát thư mục (path traversal) cũng phải bị chặn và lùi về builtin:system.
        val unsafe = ThemeResolver.resolveById(context, "custom:../escape", isSystemDark = true, repository = repo)
        assertEquals(BuiltInThemes.ID_SYSTEM, unsafe.id)
        assertTrue(unsafe.isDark)
    }

    @Test
    fun resolvesCustomThemeWithEntitiesAndImageBackground() = runBlocking {
        val root = File(tmp.root, "themes")
        var now = 12_345L
        val dao = FakeThemeDao()
        val repo = ThemeRepository(dao, root, clock = { now })
        val webp = sampleWebpBytes()
        val spec = BuiltInThemes.specFor(BuiltInThemes.ID_DARK, true).copy(
            name = "Ảnh nền",
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                color = "#FF112233",
                imageFile = "background.webp",
                blurRadius = 10,
                dimAlpha = 35,
            ),
        )
        val saved = repo.saveNew(spec, backgroundWebp = webp)
        val resolved = ThemeResolver.resolve(
            context = context,
            settings = KeyboardSettings(themeId = saved.id),
            isSystemDark = false,
            repository = repo,
            customEntities = listOf(saved),
        )

        assertEquals(saved.id, resolved.id)
        assertEquals(ThemeBackgroundType.IMAGE, resolved.background.type)
        assertNotNull(resolved.background.imageFile)
        assertTrue(resolved.background.imageFile!!.isFile)
        assertEquals(12_345L, resolved.background.updatedAt)
        assertEquals(10, resolved.background.blurRadius)
        assertEquals(35, resolved.background.dimAlpha)
    }

    @Test
    fun themePairSwitchesBetweenLightAndDarkBySystemMode() {
        val settings = KeyboardSettings(
            themePairEnabled = true,
            lightThemeId = BuiltInThemes.ID_SAKURA,
            darkThemeId = BuiltInThemes.ID_AMOLED,
        )
        val light = ThemeResolver.resolve(context, settings, isSystemDark = false, repository = null)
        val dark = ThemeResolver.resolve(context, settings, isSystemDark = true, repository = null)

        assertEquals(BuiltInThemes.ID_SAKURA, light.id)
        assertFalse(light.isDark)
        assertEquals(BuiltInThemes.ID_AMOLED, dark.id)
        assertTrue(dark.isDark)
    }

    @Test
    fun editableSpecForResolvesBuiltInMaterialYouCustomAndFallback() = runBlocking {
        val root = File(tmp.root, "themes")
        val repo = ThemeRepository(FakeThemeDao(), root)
        val ocean = ThemeResolver.editableSpecFor(context, BuiltInThemes.ID_OCEAN, isSystemDark = false, repository = null)
        assertEquals(BuiltInThemes.specFor(BuiltInThemes.ID_OCEAN, false), ocean.first)
        assertNull(ocean.second)

        val myLegacy = ThemeResolver.editableSpecFor(context, BuiltInThemes.ID_MATERIAL_YOU, isSystemDark = true, repository = null, sdkInt = 30)
        assertEquals(BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, true), myLegacy.first)

        val saved = repo.saveNew(
            BuiltInThemes.specFor(BuiltInThemes.ID_DARK, true).copy(
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, imageFile = "background.webp"),
            ),
            backgroundWebp = sampleWebpBytes(),
        )
        val (customSpec, customBg) = ThemeResolver.editableSpecFor(context, saved.id, isSystemDark = false, repository = repo)
        assertEquals(ThemeBackgroundType.IMAGE, customSpec.background.type)
        assertNotNull(customBg)
        assertTrue(customBg.isFile)

        val (missingSpec, missingBg) = ThemeResolver.editableSpecFor(context, "custom:missing", isSystemDark = true, repository = null)
        assertEquals(BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, true), missingSpec)
        assertNull(missingBg)

        // Chủ đề ảnh built-in vẫn giữ loại IMAGE cùng assetPath cả khi Direct Boot (repository == null).
        val springResolved = ThemeResolver.resolveById(context, BuiltInThemes.ID_SPRING_SAKURA, isSystemDark = false, repository = null)
        assertEquals(ThemeBackgroundType.IMAGE, springResolved.background.type)
        assertEquals("themes/spring_sakura.webp", springResolved.background.assetPath)
        assertNull(springResolved.background.imageFile)

        // Nhân bản chủ đề ảnh built-in chép asset WebP ra file tạm hợp lệ để chỉnh sửa/xuất gói.
        val (mapleSpec, mapleFile) = ThemeResolver.editableSpecFor(context, BuiltInThemes.ID_AUTUMN_MAPLE, isSystemDark = true, repository = null)
        assertEquals(ThemeBackgroundType.IMAGE, mapleSpec.background.type)
        assertNotNull(mapleFile)
        assertTrue(mapleFile.isFile && mapleFile.length() > 1024L)
    }

    @Test
    fun resolvedKeyboardThemeFromSpecHandlesPreviewBitmapOpacityAndScrim() {
        val imageSpecNoFileName = BuiltInThemes.DARK_SPEC.copy(
            background = ThemeBackgroundSpec(type = ThemeBackgroundType.IMAGE, color = "#FF102030", imageFile = null),
            key = BuiltInThemes.DARK_SPEC.key.copy(opacity = 50),
        )
        val fallbackSolid = ResolvedKeyboardTheme.fromSpec("draft", imageSpecNoFileName, imageFile = null, hasPreviewBitmap = false)
        assertEquals(ThemeBackgroundType.SOLID, fallbackSolid.background.type)
        assertEquals(fallbackSolid.background.color, fallbackSolid.panelScrim)

        val previewImage = ResolvedKeyboardTheme.fromSpec("draft", imageSpecNoFileName, imageFile = null, hasPreviewBitmap = true)
        assertEquals(ThemeBackgroundType.IMAGE, previewImage.background.type)
        assertEquals(0xB8000000.toInt(), previewImage.panelScrim)
        assertEquals(ThemeColor.withOpacityPercent(previewImage.keyFill, 50), previewImage.effectiveKeyFill)
        assertEquals(ThemeColor.withOpacityPercent(previewImage.functionKeyFill, 50), previewImage.effectiveFunctionKeyFill)

        val defaultTheme = ResolvedKeyboardTheme.default(context)
        assertEquals(BuiltInThemes.ID_SYSTEM, defaultTheme.id)
    }

    @Test
    fun resolvedKeyboardThemePropagatesAnimatedImageEffectAndSoundPack() {
        val gifFile = File(tmp.root, "bg.gif").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val spec = BuiltInThemes.DARK_SPEC.copy(
            background = ThemeBackgroundSpec(
                type = ThemeBackgroundType.IMAGE,
                imageFile = gifFile.name,
                blurRadius = 12,
                animatedImage = true,
            ),
            effect = KeyEffectType.STAR,
            soundPack = SoundPack.MECHANICAL.id,
        )

        val resolved = ResolvedKeyboardTheme.fromSpec("custom:anim", spec, imageFile = gifFile, updatedAt = 99L)
        assertTrue(resolved.background.animatedImage)
        assertEquals(0, resolved.background.blurRadius)
        assertEquals(KeyEffectType.STAR, resolved.effect)
        assertEquals(SoundPack.MECHANICAL.id, resolved.soundPack)

        // Thiếu file ảnh khi không có preview thì lùi về SOLID và tắt animatedImage.
        val missingResolved = ResolvedKeyboardTheme.fromSpec("custom:missing", spec, imageFile = null)
        assertEquals(ThemeBackgroundType.SOLID, missingResolved.background.type)
        assertFalse(missingResolved.background.animatedImage)
    }

    @Test
    fun materialYouDarkUsesHighContrastAccentBehindFunctionText() {
        val spec = MaterialYouColors.resolveSpec(context, isSystemDark = true, sdkInt = 34)
        assertEquals(
            ThemeColor.formatArgb(context.getColor(android.R.color.system_accent1_600)),
            spec.key.accentColor,
        )
        val textArgb = ThemeColor.parse(spec.colors.functionText)!!
        val accentArgb = ThemeColor.parse(spec.key.accentColor)!!
        assertTrue(ThemeColor.contrastRatio(textArgb, accentArgb) >= 3.0)
    }

    private fun sampleWebpBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF224466.toInt()) }
        return try {
            ByteArrayOutputStream().use { out ->
                @Suppress("DEPRECATION")
                bmp.compress(Bitmap.CompressFormat.WEBP, 80, out)
                out.toByteArray()
            }
        } finally {
            bmp.recycle()
        }
    }

    private class FakeThemeDao : ThemeDao {
        private val items = MutableStateFlow<List<CustomThemeEntity>>(emptyList())

        override fun observeAll(): Flow<List<CustomThemeEntity>> =
            items.map { list -> list.sortedByDescending { it.updatedAt } }

        override suspend fun findById(id: String): CustomThemeEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun upsert(entity: CustomThemeEntity) {
            items.value = items.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun deleteById(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }
    }
}
