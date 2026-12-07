package vn.projectb.keyboard.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.io.File
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.CustomThemeEntity
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSpec

/** Giải `KeyboardSettings` thành `ResolvedKeyboardTheme`; an toàn tuyệt đối khi Direct Boot hoặc file hỏng. */
object ThemeResolver {
    fun isSystemDark(context: Context): Boolean {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return night == Configuration.UI_MODE_NIGHT_YES
    }

    fun resolve(
        context: Context,
        settings: KeyboardSettings,
        isSystemDark: Boolean,
        repository: ThemeRepository?,
        customEntities: List<CustomThemeEntity>? = null,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): ResolvedKeyboardTheme = resolveById(
        context = context,
        id = settings.activeThemeId(isSystemDark),
        isSystemDark = isSystemDark,
        repository = repository,
        customEntities = customEntities,
        sdkInt = sdkInt,
    )

    fun resolveById(
        context: Context,
        id: String,
        isSystemDark: Boolean,
        repository: ThemeRepository?,
        customEntities: List<CustomThemeEntity>? = null,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): ResolvedKeyboardTheme {
        if (id == BuiltInThemes.ID_MATERIAL_YOU) {
            return if (sdkInt >= Build.VERSION_CODES.S) {
                ResolvedKeyboardTheme.fromSpec(id, MaterialYouColors.resolveSpec(context, isSystemDark, sdkInt))
            } else {
                systemFallback(isSystemDark)
            }
        }
        if (BuiltInThemes.isBuiltIn(id)) {
            val entry = BuiltInThemes.find(id) ?: return systemFallback(isSystemDark)
            return ResolvedKeyboardTheme.fromSpec(
                id = entry.id,
                spec = BuiltInThemes.specFor(entry.id, isSystemDark),
                assetPath = entry.assetPath,
            )
        }
        // Khi Direct Boot chưa mở khoá (repository == null), chủ đề tự tạo lùi về builtin:system thay vì truy cập CSDL/tệp.
        if (repository == null || !id.startsWith(ThemeRepository.CUSTOM_PREFIX)) {
            return systemFallback(isSystemDark)
        }
        val entity = customEntities?.firstOrNull { it.id == id }
        val dirName = entity?.dirName ?: id.removePrefix(ThemeRepository.CUSTOM_PREFIX)
        val spec = repository.loadSpecFromDir(dirName) ?: return systemFallback(isSystemDark)
        val bgFile = repository.backgroundFileFor(dirName, spec.background.imageFile)
        val ornFile = repository.ornamentFileFor(dirName, spec.key.ornamentFile)
        return ResolvedKeyboardTheme.fromSpec(id, spec, bgFile, entity?.updatedAt ?: 0L, ornamentFile = ornFile)
    }

    /** Trả `(ThemeSpec, backgroundFile?)` để mở vào Trình tạo/sửa theme (kể cả khi nhân bản Material You). */
    fun editableSpecFor(
        context: Context,
        id: String,
        isSystemDark: Boolean,
        repository: ThemeRepository?,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Pair<ThemeSpec, File?> {
        if (id == BuiltInThemes.ID_MATERIAL_YOU) {
            return MaterialYouColors.resolveSpec(context, isSystemDark, sdkInt) to null
        }
        if (BuiltInThemes.isBuiltIn(id)) {
            val entry = BuiltInThemes.find(id)
            val spec = BuiltInThemes.specFor(id, isSystemDark)
            val assetPath = entry?.assetPath
            if (assetPath != null) {
                val cachedFile = materializeBuiltInAsset(context, entry.id, assetPath)
                if (cachedFile != null) {
                    return spec to cachedFile
                }
            }
            return spec to null
        }
        if (repository != null && id.startsWith(ThemeRepository.CUSTOM_PREFIX)) {
            val dirName = id.removePrefix(ThemeRepository.CUSTOM_PREFIX)
            val spec = repository.loadSpecFromDir(dirName)
            if (spec != null) {
                return spec to repository.backgroundFileFor(dirName, spec.background.imageFile)
            }
        }
        return BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark) to null
    }

    private fun materializeBuiltInAsset(context: Context, id: String, assetPath: String): File? {
        val safeName = id.removePrefix(BuiltInThemes.PREFIX).replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".webp"
        val dir = File(context.cacheDir, "builtin_theme_assets").apply { mkdirs() }
        val target = File(dir, safeName)
        if (target.isFile && target.length() > 0L) return target
        return try {
            context.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.takeIf { it.isFile && it.length() > 0L }
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    private fun systemFallback(isSystemDark: Boolean): ResolvedKeyboardTheme =
        ResolvedKeyboardTheme.fromSpec(BuiltInThemes.ID_SYSTEM, BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark))
}
