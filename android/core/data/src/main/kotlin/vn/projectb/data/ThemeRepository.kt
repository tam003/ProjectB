package vn.projectb.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Kho chủ đề tự tạo và nhập từ `.kbtheme`: metadata nằm trong Room, file giải nén nằm ở `filesDir/themes/<dirName>/`. */
class ThemeRepository(
    private val dao: ThemeDao,
    val rootDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    sealed interface BackgroundChange {
        data object Keep : BackgroundChange
        data object Clear : BackgroundChange
        data class Replace(val webpBytes: ByteArray) : BackgroundChange
    }

    sealed interface ImportThemeResult {
        data class Success(val theme: CustomThemeEntity) : ImportThemeResult
        data class Error(val reason: String) : ImportThemeResult
    }

    private val writeMutex = Mutex()

    val themes: Flow<List<CustomThemeEntity>> = dao.observeAll()

    suspend fun findById(id: String): CustomThemeEntity? = dao.findById(id)

    fun loadSpecFromDir(dirName: String): ThemeSpec? {
        if (!isSafeSingleSegmentName(dirName)) return null
        val file = File(File(rootDir, dirName), KbThemeArchive.THEME_JSON)
        if (!file.isFile) return null
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (_: IOException) {
            return null
        }
        return (ThemeSpec.parse(text) as? ThemeSpecParseResult.Success)?.spec
    }

    suspend fun loadSpec(id: String): ThemeSpec? = withContext(io) {
        val entity = dao.findById(id) ?: return@withContext null
        loadSpecFromDir(entity.dirName)
    }

    fun backgroundFileFor(dirName: String, imageFile: String?): File? {
        if (!isSafeSingleSegmentName(dirName) || imageFile == null || !isSafeSingleSegmentName(imageFile)) return null
        val file = File(File(rootDir, dirName), imageFile)
        return file.takeIf { it.isFile }
    }

    suspend fun backgroundFile(id: String): File? = withContext(io) {
        val entity = dao.findById(id) ?: return@withContext null
        val spec = loadSpecFromDir(entity.dirName) ?: return@withContext null
        backgroundFileFor(entity.dirName, spec.background.imageFile)
    }

    suspend fun saveNew(
        spec: ThemeSpec,
        backgroundWebp: ByteArray? = null,
        source: String = ThemeSource.USER,
    ): CustomThemeEntity = withContext(io) {
        writeMutex.withLock {
            val dirName = UUID.randomUUID().toString()
            val id = "$CUSTOM_PREFIX$dirName"
            val themeDir = File(rootDir, dirName)
            // Nếu ghi file hoặc ghi CSDL thất bại/bị huỷ thì dọn sạch thư mục vừa tạo để tránh thư mục mồ côi.
            try {
                if (!themeDir.isDirectory && !themeDir.mkdirs()) throw IOException("Không tạo được thư mục chủ đề")
                val hasImage = spec.background.type == ThemeBackgroundType.IMAGE && backgroundWebp != null
                val finalSpec = prepareSpec(spec, hasImage)
                if (hasImage) {
                    writeAtomic(File(themeDir, KbThemeArchive.BACKGROUND_WEBP), backgroundWebp)
                }
                writeAtomic(File(themeDir, KbThemeArchive.THEME_JSON), finalSpec.encode().toByteArray(Charsets.UTF_8))
                val now = clock()
                val entity = CustomThemeEntity(
                    id = id,
                    name = finalSpec.name,
                    source = source,
                    isDark = finalSpec.isDark,
                    dirName = dirName,
                    createdAt = now,
                    updatedAt = now,
                )
                dao.upsert(entity)
                entity
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    themeDir.deleteRecursively()
                }
                throw t
            }
        }
    }

    suspend fun update(
        id: String,
        spec: ThemeSpec,
        background: BackgroundChange = BackgroundChange.Keep,
    ): CustomThemeEntity? = withContext(io) {
        writeMutex.withLock {
            val existing = dao.findById(id) ?: return@withLock null
            if (!isSafeSingleSegmentName(existing.dirName)) return@withLock null
            val themeDir = File(rootDir, existing.dirName)
            if (!themeDir.isDirectory && !themeDir.mkdirs()) throw IOException("Không tạo được thư mục chủ đề")
            val bgFile = File(themeDir, KbThemeArchive.BACKGROUND_WEBP)
            when (background) {
                BackgroundChange.Keep -> Unit
                BackgroundChange.Clear -> bgFile.delete()
                is BackgroundChange.Replace -> writeAtomic(bgFile, background.webpBytes)
            }
            val hasImage = spec.background.type == ThemeBackgroundType.IMAGE && bgFile.isFile
            if (!hasImage && bgFile.exists()) bgFile.delete()
            val finalSpec = prepareSpec(spec, hasImage)
            writeAtomic(File(themeDir, KbThemeArchive.THEME_JSON), finalSpec.encode().toByteArray(Charsets.UTF_8))
            val updated = existing.copy(
                name = finalSpec.name,
                isDark = finalSpec.isDark,
                updatedAt = clock(),
            )
            dao.upsert(updated)
            updated
        }
    }

    suspend fun duplicate(
        sourceSpec: ThemeSpec,
        sourceBgFile: File?,
        newName: String,
    ): CustomThemeEntity = withContext(io) {
        val bgBytes = if (sourceSpec.background.type == ThemeBackgroundType.IMAGE && sourceBgFile?.isFile == true) {
            try {
                sourceBgFile.readBytes()
            } catch (_: IOException) {
                null
            }
        } else {
            null
        }
        saveNew(sourceSpec.copy(name = newName), bgBytes, ThemeSource.USER)
    }

    // Khoá mutex và gói cả xoá DB lẫn dọn thư mục vào NonCancellable để tránh bỏ dở thư mục mồ côi hoặc hồi sinh từ update song song.
    suspend fun delete(id: String) = withContext(io) {
        writeMutex.withLock {
            val existing = dao.findById(id)
            withContext(NonCancellable) {
                dao.deleteById(id)
                if (existing != null && isSafeSingleSegmentName(existing.dirName)) {
                    File(rootDir, existing.dirName).deleteRecursively()
                }
            }
        }
    }

    suspend fun importKbTheme(input: InputStream): ImportThemeResult = withContext(io) {
        when (val read = KbThemeArchive.read(input)) {
            is KbThemeReadResult.Error -> ImportThemeResult.Error(read.reason)
            is KbThemeReadResult.Success -> {
                val webp = if (read.spec.background.type == ThemeBackgroundType.IMAGE) {
                    val raw = read.imageBytes
                        ?: return@withContext ImportThemeResult.Error("Gói .kbtheme thiếu ảnh nền")
                    ThemeImageCodec.encodeBackgroundWebp(raw)
                        ?: return@withContext ImportThemeResult.Error("Ảnh nền trong gói .kbtheme không đọc được")
                } else {
                    null
                }
                try {
                    val saved = saveNew(read.spec, webp, ThemeSource.IMPORTED)
                    ImportThemeResult.Success(saved)
                } catch (_: IOException) {
                    ImportThemeResult.Error("Không lưu được chủ đề vào bộ nhớ")
                }
            }
        }
    }

    suspend fun exportKbTheme(id: String, output: OutputStream): Boolean = withContext(io) {
        val entity = dao.findById(id) ?: return@withContext false
        val spec = loadSpecFromDir(entity.dirName) ?: return@withContext false
        val bgBytes = backgroundFileFor(entity.dirName, spec.background.imageFile)?.let { file ->
            try {
                file.readBytes()
            } catch (_: IOException) {
                null
            }
        }
        try {
            KbThemeArchive.write(spec, bgBytes, output)
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun prepareSpec(spec: ThemeSpec, hasImage: Boolean): ThemeSpec =
        if (hasImage) {
            spec.copy(background = spec.background.copy(type = ThemeBackgroundType.IMAGE, imageFile = KbThemeArchive.BACKGROUND_WEBP)).sanitized()
        } else {
            val type = if (spec.background.type == ThemeBackgroundType.IMAGE) ThemeBackgroundType.SOLID else spec.background.type
            spec.copy(background = spec.background.copy(type = type, imageFile = null)).sanitized()
        }

    // Ghi qua file tạm duy nhất + fsync rồi đổi tên nguyên tử để tránh dở dang làm hỏng file đích khi ứng dụng bị tắt đột ngột.
    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File.createTempFile("${target.name}-", ".tmp", target.parentFile)
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    companion object {
        const val CUSTOM_PREFIX = "custom:"
    }
}
