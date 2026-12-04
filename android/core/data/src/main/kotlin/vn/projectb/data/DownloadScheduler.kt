package vn.projectb.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Lập lịch tải sticker/GIF và gói chủ đề qua WorkManager, tôn trọng tuỳ chọn chỉ tải Wi-Fi và tránh tải trùng. */
class DownloadScheduler(context: Context) {
    // Chỉ giữ applicationContext để không rò rỉ Activity hoặc InputMethodService.
    private val appContext: Context = context.applicationContext

    fun enqueueMediaItem(itemId: Long, baseUrl: String, wifiOnly: Boolean): UUID {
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
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            uniqueMediaWorkName(itemId),
            ExistingWorkPolicy.KEEP,
            request,
        )
        return request.id
    }

    fun enqueuePackItems(itemIds: List<Long>, baseUrl: String, wifiOnly: Boolean): List<UUID> =
        itemIds.distinct().map { itemId -> enqueueMediaItem(itemId, baseUrl, wifiOnly) }

    fun enqueueTheme(
        slug: String,
        packageUrl: String,
        sha256: String,
        baseUrl: String,
        wifiOnly: Boolean,
    ): UUID {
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
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            uniqueThemeWorkName(slug),
            ExistingWorkPolicy.KEEP,
            request,
        )
        return request.id
    }

    private fun networkConstraints(wifiOnly: Boolean): Constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .build()

    companion object {
        const val TAG_MEDIA_DOWNLOAD = "media_download"
        const val TAG_THEME_DOWNLOAD = "theme_download"

        fun uniqueMediaWorkName(itemId: Long): String = "media_download_$itemId"

        fun uniqueThemeWorkName(slug: String): String = "theme_download_${slug.trim()}"
    }
}
