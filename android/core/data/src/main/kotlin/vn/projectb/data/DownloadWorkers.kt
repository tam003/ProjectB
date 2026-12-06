package vn.projectb.data

import android.content.Context
import android.os.UserManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import vn.projectb.network.DownloadResult
import vn.projectb.network.FileVerifier
import vn.projectb.network.KeyboardApiClient

/** Cho phép kiểm thử tiêm [KeyboardApiClient] dùng `MockEngine` thay vì gọi mạng thật. */
object DownloadWorkerConfig {
    @Volatile
    var clientFactory: () -> KeyboardApiClient = { KeyboardApiClient() }

    fun reset() {
        clientFactory = { KeyboardApiClient() }
    }
}

/** Tải sticker/GIF thuộc nguồn [MediaSource.SERVER] về thư mục kho cục bộ, xác thực SHA-256 trước khi ghi nhận vào CSDL. */
class MediaDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // Direct Boot: vùng lưu trữ dữ liệu người dùng chỉ mở được sau khi người dùng mở khoá máy.
        if (!isUserUnlocked(applicationContext)) return@withContext Result.retry()

        val itemId = inputData.getLong(KEY_ITEM_ID, -1L)
        if (itemId <= 0L) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Thiếu mã mục cần tải"))
        }
        val baseUrl = inputData.getString(KEY_BASE_URL)?.trim()?.ifEmpty { null }
            ?: KeyboardApiClient.DEFAULT_BASE_URL
        val maxBytes = inputData.getLong(KEY_MAX_BYTES, KeyboardApiClient.DEFAULT_MAX_DOWNLOAD_BYTES)
            .coerceAtLeast(1L)

        val mediaRepo = UserData.get(applicationContext).media
        val item = mediaRepo.findById(itemId)
            ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "Không tìm thấy mục cần tải"))

        if (!item.canDownloadOffline) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Mục này chỉ hỗ trợ đánh dấu trực tuyến"))
        }

        // Mọi tệp tải từ máy chủ đều bắt buộc có mã kiểm tra SHA-256 hợp lệ trước khi tải.
        val expectedSha = item.sha256?.trim()?.takeIf { FileVerifier.isValidSha256(it) }
            ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "Thiếu mã kiểm tra SHA-256"))

        val existingFile = mediaRepo.fileOrNull(item)
        if (existingFile != null && existingFile.isFile && existingFile.length() > 0L) {
            return@withContext Result.success()
        }

        val dir = mediaRepo.dir
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Không tạo được thư mục lưu tệp"))
        }

        val tempFile = File(dir, "dl-${item.id}-${UUID.randomUUID()}.part")
        try {
            val download = DownloadWorkerConfig.clientFactory().use { client ->
                client.downloadVerifiedFile(
                    baseUrl = baseUrl,
                    rawUrl = item.fullUrl!!,
                    target = tempFile,
                    expectedSha256 = expectedSha,
                    maxBytes = maxBytes,
                )
            }
            when (download) {
                is DownloadResult.HashMismatch -> {
                    tempFile.delete()
                    Result.failure(workDataOf(KEY_ERROR to "Tệp tải về không khớp mã kiểm tra SHA-256"))
                }
                is DownloadResult.TooLarge -> {
                    tempFile.delete()
                    Result.failure(workDataOf(KEY_ERROR to "Tệp tải về vượt quá giới hạn dung lượng"))
                }
                is DownloadResult.Error -> {
                    tempFile.delete()
                    if (download.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        Result.retry()
                    } else {
                        Result.failure(workDataOf(KEY_ERROR to download.message))
                    }
                }
                is DownloadResult.Success -> {
                    val resolvedMime = detectMime(tempFile, item)
                    val ext = extensionForMime(resolvedMime, item.kind)
                    val finalFile = File(dir, "${download.sha256}.$ext")
                    val existedBefore = finalFile.isFile && finalFile.length() == download.sizeBytes
                    if (!existedBefore) {
                        moveReplacing(tempFile, finalFile)
                    } else {
                        tempFile.delete()
                    }
                    val updatedRows = try {
                        mediaRepo.markDownloaded(
                            id = item.id,
                            localPath = finalFile.name,
                            sha256 = download.sha256,
                            sizeBytes = download.sizeBytes,
                            mime = resolvedMime,
                        )
                    } catch (e: CancellationException) {
                        // Chỉ xoá tệp nếu chưa có bản ghi nào khác (ví dụ luồng nhập cục bộ song song) đang giữ cùng SHA-256.
                        withContext(NonCancellable) {
                            if (!existedBefore && !isShaReferenced(mediaRepo, download.sha256)) {
                                finalFile.delete()
                            }
                        }
                        throw e
                    } catch (e: Exception) {
                        if (!existedBefore && !isShaReferenced(mediaRepo, download.sha256)) {
                            finalFile.delete()
                        }
                        return@withContext Result.failure(
                            workDataOf(KEY_ERROR to (e.message ?: "Không lưu được thông tin tệp đã tải")),
                        )
                    }
                    if (updatedRows == 0 && !isShaReferenced(mediaRepo, download.sha256)) {
                        // Mục đã bị xoá trong lúc đang tải: dọn tệp mồ côi nếu không còn bản ghi nào dùng SHA-256 này.
                        finalFile.delete()
                    }
                    Result.success()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Lỗi lưu tệp tải về")))
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private suspend fun isShaReferenced(mediaRepo: MediaRepository, sha256: String): Boolean = try {
        mediaRepo.findBySha(sha256) != null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Nếu không đọc được DB lúc dọn dẹp thì giữ tệp để tránh xoá nhầm tệp đang được dùng.
        true
    }

    private fun detectMime(file: File, item: MediaItem): String {
        val head = try {
            file.inputStream().use { stream ->
                val buf = ByteArray(ImageSniffer.HEADER_BYTES)
                val read = stream.read(buf).coerceAtLeast(0)
                buf.copyOf(read)
            }
        } catch (_: IOException) {
            ByteArray(0)
        }
        return ImageSniffer.sniff(head)?.mime
            ?: item.mime.trim().ifEmpty { if (item.kind == MediaKind.GIF) "image/gif" else "image/webp" }
    }

    private fun extensionForMime(mime: String, kind: MediaKind): String = when (mime.lowercase()) {
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        else -> if (kind == MediaKind.GIF) "gif" else "webp"
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MAX_BYTES = "max_bytes"
        const val KEY_ERROR = "error"
        const val MAX_RETRY_ATTEMPTS = 3
    }
}

/** Tải gói chủ đề `.kbtheme`, kiểm tra SHA-256 trên tệp tạm rồi nhập vào [ThemeRepository]. */
class ThemeDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!isUserUnlocked(applicationContext)) return@withContext Result.retry()

        val slug = inputData.getString(KEY_SLUG)?.trim().orEmpty()
        val packageUrl = inputData.getString(KEY_PACKAGE_URL)?.trim().orEmpty()
        val sha256 = inputData.getString(KEY_SHA256)?.trim().orEmpty()
        val baseUrl = inputData.getString(KEY_BASE_URL)?.trim()?.ifEmpty { null }
            ?: KeyboardApiClient.DEFAULT_BASE_URL

        if (slug.isEmpty() || packageUrl.isEmpty() || sha256.isEmpty()) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Thiếu thông tin gói chủ đề cần tải"))
        }

        val tempDir = File(applicationContext.cacheDir, "theme-downloads")
        if (!tempDir.isDirectory && !tempDir.mkdirs() && !tempDir.isDirectory) {
            return@withContext Result.failure(workDataOf(KEY_ERROR to "Không tạo được thư mục tạm tải chủ đề"))
        }
        val tempFile = File(tempDir, "theme-${UUID.randomUUID()}.kbtheme")

        try {
            DownloadWorkerConfig.clientFactory().use { client ->
                val download = client.downloadVerifiedFile(
                    baseUrl = baseUrl,
                    rawUrl = packageUrl,
                    target = tempFile,
                    expectedSha256 = sha256,
                    maxBytes = MAX_THEME_PACKAGE_BYTES,
                )
                when (download) {
                    is DownloadResult.HashMismatch -> {
                        tempFile.delete()
                        Result.failure(workDataOf(KEY_ERROR to "Gói chủ đề không khớp mã kiểm tra SHA-256"))
                    }
                    is DownloadResult.TooLarge -> {
                        tempFile.delete()
                        Result.failure(workDataOf(KEY_ERROR to "Gói chủ đề vượt quá giới hạn dung lượng"))
                    }
                    is DownloadResult.Error -> {
                        tempFile.delete()
                        if (download.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                            Result.retry()
                        } else {
                            Result.failure(workDataOf(KEY_ERROR to download.message))
                        }
                    }
                    is DownloadResult.Success -> {
                        val importResult = tempFile.inputStream().use { input ->
                            UserData.get(applicationContext).themes.importKbTheme(
                                input = input,
                                source = ThemeSource.SERVER,
                                remoteSlug = slug,
                            )
                        }
                        when (importResult) {
                            is ThemeRepository.ImportThemeResult.Error ->
                                Result.failure(workDataOf(KEY_ERROR to importResult.reason))
                            is ThemeRepository.ImportThemeResult.Success -> {
                                // Đếm lượt tải là phụ: không để lỗi mạng sau khi cài xong làm báo tải chủ đề thất bại.
                                try {
                                    client.recordThemeDownload(baseUrl, slug)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // Bỏ qua lỗi ghi nhận lượt tải.
                                }
                                Result.success(workDataOf(KEY_THEME_ID to importResult.theme.id))
                            }
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Lỗi đọc/ghi khi tải gói chủ đề")))
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    companion object {
        const val KEY_SLUG = "slug"
        const val KEY_PACKAGE_URL = "package_url"
        const val KEY_SHA256 = "sha256"
        const val KEY_BASE_URL = "base_url"
        const val KEY_THEME_ID = "theme_id"
        const val KEY_ERROR = "error"
        const val MAX_RETRY_ATTEMPTS = 3
        private const val MAX_THEME_PACKAGE_BYTES = 16L * 1024L * 1024L
    }
}

private fun isUserUnlocked(context: Context): Boolean {
    val userManager = context.getSystemService(UserManager::class.java)
    return userManager?.isUserUnlocked ?: true
}

private fun moveReplacing(source: File, target: File) {
    try {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
        )
    }
}
