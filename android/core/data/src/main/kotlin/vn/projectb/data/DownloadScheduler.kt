package vn.projectb.data

import android.content.Context
import android.os.UserManager
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Lập lịch tải sticker/GIF và gói chủ đề qua WorkManager, tôn trọng tuỳ chọn chỉ tải Wi-Fi và Direct Boot. */
class DownloadScheduler(context: Context) {
    // Chỉ giữ applicationContext để không rò rỉ Activity hoặc InputMethodService.
    private val appContext: Context = context.applicationContext

    fun enqueueMediaItem(itemId: Long, baseUrl: String, wifiOnly: Boolean): UUID? {
        val workManager = workManagerOrNull() ?: return null
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setConstraints(networkConstraints(wifiOnly))
            .setInputData(
                workDataOf(
                    MediaDownloadWorker.KEY_ITEM_ID to itemId,
                    MediaDownloadWorker.KEY_BASE_URL to baseUrl,
                ),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .addTag(TAG_MEDIA_DOWNLOAD)
            .build()
        // Dùng REPLACE để thay đổi Wi-Fi-only hoặc serverBaseUrl có hiệu lực ngay với yêu cầu đang chờ.
        workManager.enqueueUniqueWork(
            uniqueMediaWorkName(itemId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
        return request.id
    }

    fun enqueuePackItems(itemIds: List<Long>, baseUrl: String, wifiOnly: Boolean): List<UUID> {
        if (!isUserUnlocked(appContext)) return emptyList()
        return itemIds.distinct().mapNotNull { itemId -> enqueueMediaItem(itemId, baseUrl, wifiOnly) }
    }

    fun enqueueTheme(
        slug: String,
        packageUrl: String,
        sha256: String,
        baseUrl: String,
        wifiOnly: Boolean,
    ): UUID? {
        val workManager = workManagerOrNull() ?: return null
        val request = OneTimeWorkRequestBuilder<ThemeDownloadWorker>()
            .setConstraints(networkConstraints(wifiOnly))
            .setInputData(
                workDataOf(
                    ThemeDownloadWorker.KEY_SLUG to slug,
                    ThemeDownloadWorker.KEY_PACKAGE_URL to packageUrl,
                    ThemeDownloadWorker.KEY_SHA256 to sha256,
                    ThemeDownloadWorker.KEY_BASE_URL to baseUrl,
                ),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .addTag(TAG_THEME_DOWNLOAD)
            .build()
        workManager.enqueueUniqueWork(
            uniqueThemeWorkName(slug),
            ExistingWorkPolicy.REPLACE,
            request,
        )
        return request.id
    }

    private fun workManagerOrNull(): WorkManager? {
        // Direct Boot: WorkManager mở CSDL ở vùng credential-protected nên chỉ khởi tạo sau khi người dùng mở khoá máy.
        if (!isUserUnlocked(appContext)) return null
        synchronized(WorkInitLock) {
            if (!WorkManager.isInitialized()) {
                try {
                    WorkManager.initialize(appContext, Configuration.Builder().build())
                } catch (_: IllegalStateException) {
                    // Một luồng khác đã kịp khởi tạo WorkManager song song.
                }
            }
        }
        return WorkManager.getInstance(appContext)
    }

    private fun isUserUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    private fun networkConstraints(wifiOnly: Boolean): Constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .build()

    companion object {
        private val WorkInitLock = Any()
        const val TAG_MEDIA_DOWNLOAD = "media_download"
        const val TAG_THEME_DOWNLOAD = "theme_download"

        fun uniqueMediaWorkName(itemId: Long): String = "media_download_$itemId"

        fun uniqueThemeWorkName(slug: String): String = "theme_download_${slug.trim()}"
    }
}
