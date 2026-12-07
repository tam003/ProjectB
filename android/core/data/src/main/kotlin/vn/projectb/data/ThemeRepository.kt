package vn.projectb.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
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

    fun ornamentFileFor(dirName: String, ornamentFile: String?): File? {
        if (!isSafeSingleSegmentName(dirName) || ornamentFile == null || !isSafeSingleSegmentName(ornamentFile)) return null
        val file = File(File(rootDir, dirName), ornamentFile)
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
        ornamentBytes: ByteArray? = null,
    ): CustomThemeEntity = saveIntoDir(
        dirName = UUID.randomUUID().toString(),
        spec = spec,
        backgroundWebp = backgroundWebp,
        source = source,
        ornamentBytes = ornamentBytes,
    )

    private suspend fun saveIntoDir(
        dirName: String,
        spec: ThemeSpec,
        backgroundWebp: ByteArray?,
        source: String,
        ornamentBytes: ByteArray? = null,
    ): CustomThemeEntity = withContext(io) {
        writeMutex.withLock {
            val id = "$CUSTOM_PREFIX$dirName"
            val existing = dao.findById(id)
            val themeDir = File(rootDir, dirName)
            val existedDir = themeDir.exists()
            // Chỉ xoá thư mục khi là lượt tạo mới để lỗi ghi tạm thời không làm mất chủ đề đã cài trước đó.
            try {
                if (!themeDir.isDirectory && !themeDir.mkdirs()) throw IOException("Không tạo được thư mục chủ đề")
                val payload = if (spec.background.type == ThemeBackgroundType.IMAGE && backgroundWebp != null) {
                    resolveImagePayload(backgroundWebp)
                } else {
                    null
                }
                val ornamentFileName = resolveOrnamentFileName(ornamentBytes)
                val finalSpec = prepareSpec(spec, payload?.meta, ornamentFileName)
                if (payload != null) {
                    writeAtomic(File(themeDir, payload.meta.imageFile), payload.bytes)
                    deleteBackgroundFiles(themeDir, keepFileName = payload.meta.imageFile)
                } else {
                    deleteBackgroundFiles(themeDir)
                }
                if (ornamentBytes != null && ornamentFileName != null) {
                    writeAtomic(File(themeDir, ornamentFileName), ornamentBytes)
                    deleteOrnamentFiles(themeDir, keepFileName = ornamentFileName)
                } else {
                    deleteOrnamentFiles(themeDir)
                }
                writeAtomic(File(themeDir, KbThemeArchive.THEME_JSON), finalSpec.encode().toByteArray(Charsets.UTF_8))
                val now = clock()
                val entity = if (existing != null) {
                    existing.copy(
                        name = finalSpec.name,
                        source = source,
                        isDark = finalSpec.isDark,
                        updatedAt = now,
                    )
                } else {
                    CustomThemeEntity(
                        id = id,
                        name = finalSpec.name,
                        source = source,
                        isDark = finalSpec.isDark,
                        dirName = dirName,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
                dao.upsert(entity)
                entity
            } catch (t: Throwable) {
                if (existing == null && !existedDir) {
                    withContext(NonCancellable) {
                        themeDir.deleteRecursively()
                    }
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
            val existingSpec = loadSpecFromDir(existing.dirName)
            val wantsImage = spec.background.type == ThemeBackgroundType.IMAGE
                val existingOrnament = findExistingOrnamentFile(themeDir, spec, existingSpec)?.name
                val finalSpec = prepareSpec(
                    spec = when (background) {
                        BackgroundChange.Clear -> {
                            deleteBackgroundFiles(themeDir)
                            spec
                        }
                        is BackgroundChange.Replace -> {
                            if (wantsImage) {
                                val payload = resolveImagePayload(background.webpBytes)
                                writeAtomic(File(themeDir, payload.meta.imageFile), payload.bytes)
                                // Ghi file mới xong mới dọn file định dạng còn lại để tránh mất ảnh nền nếu thao tác ghi gặp lỗi.
                                deleteBackgroundFiles(themeDir, keepFileName = payload.meta.imageFile)
                                spec.copy(
                                    background = spec.background.copy(
                                        imageFile = payload.meta.imageFile,
                                        animatedImage = payload.meta.animatedImage,
                                    ),
                                )
                            } else {
                                deleteBackgroundFiles(themeDir)
                                spec
                            }
                        }
                        BackgroundChange.Keep -> {
                            if (!wantsImage) {
                                deleteBackgroundFiles(themeDir)
                                spec
                            } else {
                                val keptFile = findExistingBackgroundFile(themeDir, spec, existingSpec)
                                if (keptFile != null) {
                                    deleteBackgroundFiles(themeDir, keepFileName = keptFile.name)
                                    val animated = keptFile.length() <= KbThemeArchive.MAX_IMAGE_BYTES &&
                                        ImageSniffer.sniff(readHead(keptFile))?.animated == true
                                    spec.copy(
                                        background = spec.background.copy(
                                            imageFile = keptFile.name,
                                            animatedImage = animated,
                                        ),
                                    )
                                } else {
                                    deleteBackgroundFiles(themeDir)
                                    spec.copy(background = spec.background.copy(imageFile = null, animatedImage = false))
                                }
                            }
                        }
                    },
                    image = if (wantsImage && background != BackgroundChange.Clear) {
                        findExistingBackgroundFile(themeDir, spec, existingSpec)?.let { kept ->
                            val animated = kept.length() <= KbThemeArchive.MAX_IMAGE_BYTES &&
                                ImageSniffer.sniff(readHead(kept))?.animated == true
                            ResolvedImageMeta(kept.name, animated)
                        }
                    } else {
                        null
                    },
                    ornamentFileName = if (spec.key.ornamentFile != null) existingOrnament else null,
                )
                if (finalSpec.key.ornamentFile == null) {
                    deleteOrnamentFiles(themeDir)
                }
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

    suspend fun importKbTheme(
        input: InputStream,
        source: String = ThemeSource.IMPORTED,
        remoteSlug: String? = null,
    ): ImportThemeResult = withContext(io) {
        when (val read = KbThemeArchive.read(input)) {
            is KbThemeReadResult.Error -> ImportThemeResult.Error(read.reason)
            is KbThemeReadResult.Success -> {
                val imageBytes = if (read.spec.background.type == ThemeBackgroundType.IMAGE) {
                    val raw = read.imageBytes
                        ?: return@withContext ImportThemeResult.Error("Gói .kbtheme thiếu ảnh nền")
                    val sniffed = ImageSniffer.sniff(raw)
                    // Ảnh động <= 4 MB giữ nguyên byte gốc để bảo toàn toàn bộ khung hình GIF/WebP.
                    if (sniffed?.animated == true && raw.size <= KbThemeArchive.MAX_IMAGE_BYTES) {
                        raw
                    } else {
                        ThemeImageCodec.encodeBackgroundWebp(raw)
                            ?: return@withContext ImportThemeResult.Error("Ảnh nền trong gói .kbtheme không đọc được")
                    }
                } else {
                    null
                }
                try {
                    val fixedDir = remoteSlug?.let(::serverThemeDirName)
                    val saved = if (fixedDir != null) {
                        saveIntoDir(fixedDir, read.spec, imageBytes, source, read.ornamentBytes)
                    } else {
                        saveNew(read.spec, imageBytes, source, read.ornamentBytes)
                    }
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
        val ornBytes = ornamentFileFor(entity.dirName, spec.key.ornamentFile)?.let { file ->
            try {
                file.readBytes()
            } catch (_: IOException) {
                null
            }
        }
        try {
            KbThemeArchive.write(spec, bgBytes, output, ornBytes)
            true
        } catch (_: IOException) {
            false
        }
    }

    private data class ResolvedImageMeta(val imageFile: String, val animatedImage: Boolean)

    private class ResolvedImagePayload(val meta: ResolvedImageMeta, val bytes: ByteArray)

    private fun resolveImagePayload(bytes: ByteArray): ResolvedImagePayload {
        val sniffed = ImageSniffer.sniff(bytes)
        if (sniffed?.animated == true) {
            if (bytes.size <= KbThemeArchive.MAX_IMAGE_BYTES) {
                val fileName = if (sniffed.mime == "image/gif") {
                    KbThemeArchive.BACKGROUND_GIF
                } else {
                    KbThemeArchive.BACKGROUND_WEBP
                }
                return ResolvedImagePayload(ResolvedImageMeta(fileName, animatedImage = true), bytes)
            }
            // Ảnh động vượt giới hạn 4 MB: thử hạ về khung đầu WebP tĩnh để vẫn nhập được khi ảnh giải mã hợp lệ.
            val fallbackStatic = ThemeImageCodec.encodeBackgroundWebp(bytes)
                ?.takeIf { it.size <= KbThemeArchive.MAX_IMAGE_BYTES }
                ?: throw IOException("Ảnh nền vượt quá giới hạn dung lượng")
            return ResolvedImagePayload(ResolvedImageMeta(KbThemeArchive.BACKGROUND_WEBP, animatedImage = false), fallbackStatic)
        }
        return ResolvedImagePayload(ResolvedImageMeta(KbThemeArchive.BACKGROUND_WEBP, animatedImage = false), bytes)
    }

    private fun findExistingBackgroundFile(themeDir: File, newSpec: ThemeSpec, existingSpec: ThemeSpec?): File? {
        val candidates = listOfNotNull(
            newSpec.background.imageFile?.takeIf(::isSafeSingleSegmentName),
            existingSpec?.background?.imageFile?.takeIf(::isSafeSingleSegmentName),
            KbThemeArchive.BACKGROUND_WEBP,
            KbThemeArchive.BACKGROUND_GIF,
        ).distinct()
        return candidates.map { File(themeDir, it) }.firstOrNull { it.isFile }
    }

    private fun deleteBackgroundFiles(themeDir: File, keepFileName: String? = null) {
        if (keepFileName != KbThemeArchive.BACKGROUND_WEBP) {
            File(themeDir, KbThemeArchive.BACKGROUND_WEBP).delete()
        }
        if (keepFileName != KbThemeArchive.BACKGROUND_GIF) {
            File(themeDir, KbThemeArchive.BACKGROUND_GIF).delete()
        }
    }

    private fun readHead(file: File): ByteArray = try {
        file.inputStream().use { stream ->
            val head = ByteArray(ImageSniffer.HEADER_BYTES)
            val read = stream.read(head).coerceAtLeast(0)
            head.copyOf(read)
        }
    } catch (_: IOException) {
        ByteArray(0)
    }

    private fun deleteOrnamentFiles(themeDir: File, keepFileName: String? = null) {
        if (keepFileName != KbThemeArchive.KEY_ORNAMENT_WEBP) {
            File(themeDir, KbThemeArchive.KEY_ORNAMENT_WEBP).delete()
        }
        if (keepFileName != KbThemeArchive.KEY_ORNAMENT_PNG) {
            File(themeDir, KbThemeArchive.KEY_ORNAMENT_PNG).delete()
        }
    }

    private fun findExistingOrnamentFile(themeDir: File, newSpec: ThemeSpec, existingSpec: ThemeSpec?): File? {
        val candidates = listOfNotNull(
            newSpec.key.ornamentFile?.takeIf(::isSafeSingleSegmentName),
            existingSpec?.key?.ornamentFile?.takeIf(::isSafeSingleSegmentName),
            KbThemeArchive.KEY_ORNAMENT_WEBP,
            KbThemeArchive.KEY_ORNAMENT_PNG,
        ).distinct()
        return candidates.map { File(themeDir, it) }.firstOrNull { it.isFile }
    }

    private fun resolveOrnamentFileName(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty() || bytes.size > KbThemeArchive.MAX_ORNAMENT_BYTES) return null
        return when (KbThemeArchive.sniffOrnamentMime(bytes)) {
            "image/png" -> KbThemeArchive.KEY_ORNAMENT_PNG
            "image/webp" -> KbThemeArchive.KEY_ORNAMENT_WEBP
            else -> null
        }
    }

    private fun prepareSpec(spec: ThemeSpec, image: ResolvedImageMeta?, ornamentFileName: String? = null): ThemeSpec {
        val withOrn = spec.copy(key = spec.key.copy(ornamentFile = ornamentFileName))
        return if (image != null) {
            withOrn.copy(
                background = withOrn.background.copy(
                    type = ThemeBackgroundType.IMAGE,
                    imageFile = image.imageFile,
                    animatedImage = image.animatedImage,
                    blurRadius = if (image.animatedImage) 0 else withOrn.background.blurRadius,
                ),
            ).sanitized()
        } else {
            val type = if (withOrn.background.type == ThemeBackgroundType.IMAGE) ThemeBackgroundType.SOLID else withOrn.background.type
            withOrn.copy(
                background = withOrn.background.copy(
                    type = type,
                    imageFile = null,
                    animatedImage = false,
                ),
            ).sanitized()
        }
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
        private const val SERVER_DIR_PREFIX = "srv-"
        private val SIMPLE_SLUG_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{0,79}$")

        fun serverThemeDirName(slug: String): String? {
            val clean = slug.trim().lowercase(Locale.ROOT)
            if (clean.isEmpty()) return null
            val candidate = if (SIMPLE_SLUG_PATTERN.matches(clean)) {
                "$SERVER_DIR_PREFIX$clean"
            } else {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(clean.toByteArray(Charsets.UTF_8))
                    .take(12)
                    .joinToString("") { "%02x".format(Locale.ROOT, it) }
                "$SERVER_DIR_PREFIX$digest"
            }
            return candidate.takeIf(::isSafeSingleSegmentName)
        }

        fun serverThemeId(slug: String): String? = serverThemeDirName(slug)?.let { "$CUSTOM_PREFIX$it" }
    }
}
