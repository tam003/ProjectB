package vn.projectb.data

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.network.FileVerifier
import vn.projectb.network.KeyboardApiClient
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadWorkerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        UserData.resetForTest()
        DownloadWorkerConfig.reset()
        context.deleteDatabase("keyboard_user.db")
        MediaStorage.dir(context).deleteRecursively()
        ThemeStorage.dir(context).deleteRecursively()
        File(context.cacheDir, "theme-downloads").deleteRecursively()
    }

    @After
    fun tearDown() {
        DownloadWorkerConfig.reset()
        UserData.resetForTest()
    }

    @Test
    fun mediaDownloadWorkerVerifiesSha256AndMarksDownloaded() = runTest {
        val payload = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(12, 0, 14, 0, 0, 0, 0, 0x3B)
        val sha = FileVerifier.sha256Hex(payload)
        val mediaRepo = UserData.get(context).media
        val itemId = mediaRepo.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.SERVER,
                localPath = null,
                mime = "image/gif",
                width = 12,
                height = 14,
                sizeBytes = payload.size.toLong(),
                sha256 = sha,
                addedAt = 100L,
                name = "Mèo nhún nhảy",
                remoteId = "srv-gif-1",
                fullUrl = "/files/meo.gif",
            ),
        )

        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine { request ->
                    assertEquals("https://store.example.vn/files/meo.gif", request.url.toString())
                    respond(
                        content = payload,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "image/gif"),
                    )
                },
            )
        }

        val worker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    MediaDownloadWorker.KEY_ITEM_ID to itemId,
                    MediaDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
                ),
            )
            .build()

        val result = worker.doWork()
        assertIs<ListenableWorker.Result.Success>(result)

        val updated = assertNotNull(mediaRepo.findById(itemId))
        assertTrue(updated.isDownloaded)
        assertEquals("$sha.gif", updated.localPath)
        assertEquals(payload.size.toLong(), updated.sizeBytes)
        assertEquals("image/gif", updated.mime)
        val file = assertNotNull(mediaRepo.fileOrNull(updated))
        assertTrue(file.isFile)
        assertContentEquals(payload, file.readBytes())
    }

    @Test
    fun mediaDownloadWorkerDeletesFileAndFailsOnSha256Mismatch() = runTest {
        val expectedSha = FileVerifier.sha256Hex("good-bytes".toByteArray())
        val badBytes = "corrupted-bytes".toByteArray()
        val mediaRepo = UserData.get(context).media
        val itemId = mediaRepo.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 10,
                sha256 = expectedSha,
                addedAt = 100L,
                remoteId = "srv-bad-1",
                fullUrl = "https://store.example.vn/files/bad.webp",
            ),
        )

        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    respond(content = badBytes, status = HttpStatusCode.OK)
                },
            )
        }

        val worker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    MediaDownloadWorker.KEY_ITEM_ID to itemId,
                    MediaDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
                ),
            )
            .build()

        val result = worker.doWork()
        val failure = assertIs<ListenableWorker.Result.Failure>(result)
        assertTrue(failure.outputData.getString(MediaDownloadWorker.KEY_ERROR)?.isNotBlank() == true)

        val unchanged = assertNotNull(mediaRepo.findById(itemId))
        assertFalse(unchanged.isDownloaded)
        assertTrue(mediaRepo.dir.listFiles().orEmpty().isEmpty(), "Không được để sót tệp sai SHA-256 trên đĩa")
    }

    @Test
    fun mediaDownloadWorkerRetriesOn503AndFailsAfterMaxAttempts() = runTest {
        val mediaRepo = UserData.get(context).media
        val itemId = mediaRepo.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.STICKER,
                source = MediaSource.SERVER,
                mime = "image/webp",
                width = 512,
                height = 512,
                sizeBytes = 10,
                sha256 = FileVerifier.sha256Hex("abc".toByteArray()),
                addedAt = 100L,
                remoteId = "srv-503",
                fullUrl = "https://store.example.vn/files/retry.webp",
            ),
        )

        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    respond(content = "unavailable", status = HttpStatusCode.ServiceUnavailable)
                },
            )
        }

        val input = workDataOf(
            MediaDownloadWorker.KEY_ITEM_ID to itemId,
            MediaDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
        )
        val firstTry = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(input)
            .setRunAttemptCount(1)
            .build()
        assertIs<ListenableWorker.Result.Retry>(firstTry.doWork())

        val exhausted = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(input)
            .setRunAttemptCount(MediaDownloadWorker.MAX_RETRY_ATTEMPTS)
            .build()
        assertIs<ListenableWorker.Result.Failure>(exhausted.doWork())
    }

    @Test
    fun mediaDownloadWorkerRejectsGiphyOnlineOnlyBookmark() = runTest {
        val mediaRepo = UserData.get(context).media
        val itemId = mediaRepo.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.GIPHY,
                mime = "image/gif",
                width = 200,
                height = 200,
                sizeBytes = 0,
                addedAt = 100L,
                remoteId = "giphy-1",
                fullUrl = "https://media.giphy.com/media/1/giphy.gif",
            ),
        )
        var networkCalled = false
        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    networkCalled = true
                    respond(content = byteArrayOf(1), status = HttpStatusCode.OK)
                },
            )
        }

        val worker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(workDataOf(MediaDownloadWorker.KEY_ITEM_ID to itemId))
            .build()

        assertIs<ListenableWorker.Result.Failure>(worker.doWork())
        assertFalse(networkCalled)
    }

    @Test
    fun themeDownloadWorkerImportsValidKbThemeAndCleansTempFile() = runTest {
        val zipOut = ByteArrayOutputStream()
        KbThemeArchive.write(BuiltInThemes.DARK_SPEC.copy(name = "Đêm Sao Cửa Hàng"), null, zipOut)
        val zipBytes = zipOut.toByteArray()
        val sha = FileVerifier.sha256Hex(zipBytes)

        var downloadCountRecorded = false
        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine { request ->
                    when {
                        request.method == HttpMethod.Get && request.url.encodedPath == "/files/night.kbtheme" ->
                            respond(content = zipBytes, status = HttpStatusCode.OK)
                        request.method == HttpMethod.Post && request.url.encodedPath == "/api/keyboard/v1/themes/night-sky/download" -> {
                            downloadCountRecorded = true
                            respond(
                                content = """{"data":{"slug":"night-sky","downloadCount":12,"counted":true}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
                    }
                },
            )
        }

        val worker = TestListenableWorkerBuilder<ThemeDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    ThemeDownloadWorker.KEY_SLUG to "night-sky",
                    ThemeDownloadWorker.KEY_PACKAGE_URL to "/files/night.kbtheme",
                    ThemeDownloadWorker.KEY_SHA256 to sha,
                    ThemeDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
                ),
            )
            .build()

        val result = assertIs<ListenableWorker.Result.Success>(worker.doWork())
        val themeId = result.outputData.getString(ThemeDownloadWorker.KEY_THEME_ID)
        assertNotNull(themeId)
        val themes = UserData.get(context).themes.themes.first()
        val imported = themes.single { it.id == themeId }
        assertEquals("Đêm Sao Cửa Hàng", imported.name)
        assertEquals(ThemeSource.SERVER, imported.source)
        assertTrue(downloadCountRecorded)
        assertTrue(File(context.cacheDir, "theme-downloads").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun themeDownloadWorkerFailsAndDeletesTempFileOnHashMismatch() = runTest {
        val expectedSha = FileVerifier.sha256Hex("valid".toByteArray())
        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    respond(content = "tampered".toByteArray(), status = HttpStatusCode.OK)
                },
            )
        }

        val worker = TestListenableWorkerBuilder<ThemeDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    ThemeDownloadWorker.KEY_SLUG to "bad-theme",
                    ThemeDownloadWorker.KEY_PACKAGE_URL to "/files/bad.kbtheme",
                    ThemeDownloadWorker.KEY_SHA256 to expectedSha,
                    ThemeDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
                ),
            )
            .build()

        val failure = assertIs<ListenableWorker.Result.Failure>(worker.doWork())
        assertTrue(failure.outputData.getString(ThemeDownloadWorker.KEY_ERROR)?.isNotBlank() == true)
        assertTrue(UserData.get(context).themes.themes.first().isEmpty())
        assertTrue(File(context.cacheDir, "theme-downloads").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun themeDownloadWorkerRetriesOn503AndFailsAfterMaxAttempts() = runTest {
        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    respond(content = "unavailable", status = HttpStatusCode.ServiceUnavailable)
                },
            )
        }
        val input = workDataOf(
            ThemeDownloadWorker.KEY_SLUG to "retry-theme",
            ThemeDownloadWorker.KEY_PACKAGE_URL to "/files/retry.kbtheme",
            ThemeDownloadWorker.KEY_SHA256 to FileVerifier.sha256Hex("abc".toByteArray()),
            ThemeDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
        )
        val retryAttempt = TestListenableWorkerBuilder<ThemeDownloadWorker>(context)
            .setInputData(input)
            .setRunAttemptCount(1)
            .build()
        assertIs<ListenableWorker.Result.Retry>(retryAttempt.doWork())

        val finalAttempt = TestListenableWorkerBuilder<ThemeDownloadWorker>(context)
            .setInputData(input)
            .setRunAttemptCount(ThemeDownloadWorker.MAX_RETRY_ATTEMPTS)
            .build()
        assertIs<ListenableWorker.Result.Failure>(finalAttempt.doWork())
        assertTrue(File(context.cacheDir, "theme-downloads").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun mediaDownloadWorkerDeletesFileAndFailsWhenTooLarge() = runTest {
        val payload = ByteArray(1024) { 9 }
        val mediaRepo = UserData.get(context).media
        val itemId = mediaRepo.upsertOnlineBookmark(
            MediaItem(
                kind = MediaKind.GIF,
                source = MediaSource.SERVER,
                mime = "image/gif",
                width = 100,
                height = 100,
                sizeBytes = 1024,
                sha256 = FileVerifier.sha256Hex(payload),
                addedAt = 100L,
                remoteId = "srv-big",
                fullUrl = "https://store.example.vn/files/big.gif",
            ),
        )
        DownloadWorkerConfig.clientFactory = {
            KeyboardApiClient(
                engine = MockEngine {
                    respond(content = payload, status = HttpStatusCode.OK)
                },
            )
        }

        val worker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    MediaDownloadWorker.KEY_ITEM_ID to itemId,
                    MediaDownloadWorker.KEY_BASE_URL to "https://store.example.vn",
                    MediaDownloadWorker.KEY_MAX_BYTES to 128L,
                ),
            )
            .build()

        val failure = assertIs<ListenableWorker.Result.Failure>(worker.doWork())
        assertTrue(failure.outputData.getString(MediaDownloadWorker.KEY_ERROR)?.isNotBlank() == true)
        assertFalse(assertNotNull(mediaRepo.findById(itemId)).isDownloaded)
        assertTrue(mediaRepo.dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun downloadSchedulerAppliesWifiOnlyConstraintAndUniquePolicy() {
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)

        val scheduler = DownloadScheduler(context)
        val wm = WorkManager.getInstance(context)

        val wifiId = scheduler.enqueueMediaItem(itemId = 7L, baseUrl = "https://store.example.vn", wifiOnly = true)
        val wifiInfo = wm.getWorkInfoById(wifiId).get()
        assertNotNull(wifiInfo)
        assertEquals(NetworkType.UNMETERED, wifiInfo.constraints.requiredNetworkType)

        // Gọi lại với cùng itemId: chính sách KEEP không tạo công việc thứ hai song song.
        scheduler.enqueueMediaItem(itemId = 7L, baseUrl = "https://store.example.vn", wifiOnly = true)
        val uniqueMedia = wm.getWorkInfosForUniqueWork(DownloadScheduler.uniqueMediaWorkName(7L)).get()
        assertEquals(1, uniqueMedia.size)

        val packIds = scheduler.enqueuePackItems(listOf(8L, 8L, 9L), "https://store.example.vn", wifiOnly = false)
        assertEquals(2, packIds.size)
        val anyNetInfo = wm.getWorkInfoById(packIds.first()).get()
        assertNotNull(anyNetInfo)
        assertEquals(NetworkType.CONNECTED, anyNetInfo.constraints.requiredNetworkType)

        val themeId = scheduler.enqueueTheme(
            slug = "sakura",
            packageUrl = "/files/sakura.kbtheme",
            sha256 = FileVerifier.sha256Hex("x".toByteArray()),
            baseUrl = "https://store.example.vn",
            wifiOnly = true,
        )
        val themeInfo = wm.getWorkInfoById(themeId).get()
        assertNotNull(themeInfo)
        assertEquals(NetworkType.UNMETERED, themeInfo.constraints.requiredNetworkType)
    }
}
