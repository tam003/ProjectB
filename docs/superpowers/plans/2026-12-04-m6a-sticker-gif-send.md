# M6a: Gửi GIF và sticker nhập từ máy — Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người dùng nhập GIF và ảnh từ máy vào app, mở bảng GIF trên bàn phím, chạm một ảnh là ảnh được gửi vào ô chat (Zalo, Messenger) bằng `commitContent`; ô không nhận ảnh thì mở bảng chia sẻ nhắm vào app đang gõ.

**Architecture:** `:core:data` có bảng Room `media_item` (CSDL lên v3), `MediaRepository` và `MediaImporter` (đoán loại ảnh từ header, giữ nguyên GIF/WebP động, đổi ảnh tĩnh sang WebP 512px). `:keyboard` có gói `media` gồm hàm thuần `MediaSendPlan` (chọn MIME), `MediaSender` (FileProvider, đổi PNG, `commitContent`, chia sẻ thay thế), `MediaThumbnails`/`ThumbnailCache` (giải mã ảnh bằng `ImageDecoder`), và `StickerPanelView` (bảng lưới thay chỗ vùng phím). Service nối bảng vào nút GIF trên thanh công cụ. App cài đặt có màn hình "Sticker và GIF" (Photo Picker, lưới, xoá) và ô "Nhận ảnh" trong màn hình Gõ thử.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, Room 2.6.1 (auto-migration), `androidx.core` (`FileProvider`, `InputConnectionCompat`, `EditorInfoCompat`), `ImageDecoder`/`BitmapFactory`, RecyclerView, Compose BOM 2025.01.01 (foundation 1.7, material3 1.3), activity-compose 1.10 (`PickMultipleVisualMedia`), Robolectric 4.14.1.

**Spec:** `docs/superpowers/specs/2026-12-04-m6a-sticker-gif-send-design.md` (đã duyệt).

---

## Quy ước chung

- Làm trên nhánh `feat/m6a-sticker-gif` tạo từ `main`. Không push: repo không có remote.
- Lệnh Gradle (gọi tắt `GW` trong các bước):
  `cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew`
  Java mặc định của máy (25) làm Gradle 8.12 hỏng, nên luôn đặt `JAVA_HOME` như trên. Không chạy `./gradlew --stop` khi có agent khác đang build.
- Mỗi task theo TDD: viết test → chạy thấy hỏng → viết mã → chạy thấy qua → commit. Màn hình Compose không có logic thì bước kiểm là build và test điều hướng.
- Chú thích trong mã viết tiếng Việt và chỉ giải thích *vì sao*. Chữ hiện cho người dùng bằng tiếng Việt.
- Commit theo đường dẫn (`git add <file>...`), không `git add -A`/`git add .`, không bao giờ stage file `Zz*`. Không dùng `git stash`, `git checkout -- <file>`, `git reset`.
- Mọi commit kết thúc bằng dòng:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`
- Test Robolectric dùng `@RunWith(RobolectricTestRunner::class)` và `@Config(sdk = [34])`. Test cần giải mã/mã hoá ảnh thật thêm `@GraphicsMode(GraphicsMode.Mode.NATIVE)` (`org.robolectric.annotation.GraphicsMode`).
- Không thêm thư viện mới (spec §7). Không tải gì; ảnh thử ở Task 11 tạo bằng Pillow có sẵn trên máy.
- Không lấy mã, tài nguyên của Laban Key. Không commit file `.apkm`.
- Số dòng trích trong kế hoạch theo mã ở commit `a389b98`; nếu lệch, tìm theo đoạn mã được trích.

## CỐ Ý chưa làm ở M6a

| Việc | Lý do / để khi nào |
|---|---|
| Bộ sticker, tag, yêu thích, tìm kiếm, nhấn giữ ảnh trên bàn phím | Phần sau của M6 (spec §2). |
| Giphy/Klipy, server, tải về, mục online | Cần M5 và đọc điều khoản nhà cung cấp. |
| Thanh tiến độ theo số ảnh khi nhập | Spec chỉ cần vòng tiến độ; kho nhỏ, nhập nhanh. |
| Giới hạn riêng cho ảnh tĩnh nguồn rất lớn | Ảnh tĩnh nguồn bị chặn ở 50 MB để không làm đầy đĩa lúc chép tạm; đếm chung vào "quá lớn". Spec không nêu, đây là chặn an toàn. |

## Thứ tự và các đợt (wave)

Task trong cùng một đợt sửa các file khác nhau, có thể giao song song. Đợt sau phụ thuộc đợt trước. Hai agent không chạy Gradle cùng lúc trên cùng thư mục: controller giao tuần tự nếu chỉ có một bản checkout.

| Đợt | Task | Phụ thuộc |
|---|---|---|
| 1 | 1. Bảng `media_item` và `MediaRepository` · 2. `ImageSniffer` · 4. `MediaSendPlan` · 10. Ô "Nhận ảnh" trong Gõ thử | — |
| 2 | 3. `MediaImporter` · 5. `MediaSender` và FileProvider · 6. `MediaThumbnails` và `ThumbnailCache` | 3 cần 1, 2; 5 cần 1, 4; 6 cần 1 |
| 3 | 7. `StickerPanelView` · 9. App: màn hình Sticker và GIF, trang chủ, mở từ bàn phím | 7 cần 1, 6; 9 cần 1, 3, 6, 8.Step 1 (`MediaLinks`, xem ghi chú Task 9) |
| 4 | 8. Nối bảng vào `ProjectBImeService` | 5, 6, 7 |
| 5 | 11. Kiểm trên emulator, APK cho máy thật, đồng bộ spec | tất cả |

Ghi chú: `MediaLinks` (hằng route dùng chung giữa bàn phím và app) được tạo ở Task 9 Step 1 nếu Task 8 chưa chạy; Task 8 dùng lại, không tạo lại.

File dùng chung cần để ý: `KeyboardDatabase.kt`, `UserData.kt` (chỉ Task 1), `ProjectBImeService.kt` (chỉ Task 8), `ToolbarView.kt` + `ToolbarViewTest.kt` (chỉ Task 8), `ProjectBApp.kt`, `HomeScreen.kt`, `MainActivity.kt` (chỉ Task 9), `TryScreen.kt` (chỉ Task 10).

## Điểm dễ hỏng

1. **Schema Room v3 phải được commit.** KSP xuất `core/data/schemas/vn.projectb.data.KeyboardDatabase/3.json` khi build; `MigrationTest` đọc schema từ thư mục này. Quên commit thì máy khác chạy test hỏng.
2. **`InputConnectionCompat.commitContent` tự kiểm MIME** với `EditorInfoCompat.getContentMimeTypes(editorInfo)` và trả `false` nếu không khớp, trước cả khi gọi `InputConnection`. Test phải đặt `EditorInfoCompat.setContentMimeTypes(info, arrayOf(...))`.
3. **Authority của FileProvider.** Manifest dùng `${applicationId}.media`, mã dùng `"${context.packageName}.media"`. Trong app thật hai giá trị là một (`vn.projectb.keyboard`). Trong test Robolectric của module thư viện, nếu `FileProvider.getUriForFile` báo không tìm thấy authority, in `context.packageName` ra so với manifest đã gộp (`keyboard/build/intermediates/merged_manifest/.../AndroidManifest.xml`) và ghi cách xử lý vào cuối kế hoạch; không được đổi mã chính để chiều test.
4. **Robolectric và ảnh.** Chế độ đồ hoạ mặc định (LEGACY) trả bitmap giả; test thu nhỏ/đổi định dạng phải dùng `@GraphicsMode(NATIVE)`. Nếu `ImageDecoder` không chạy được dưới Robolectric (Task 6), test đường đó bằng `@Config(sdk = [27])` (đường `BitmapFactory`) và ghi lại.
5. **Bàn phím mở activity phải có `FLAG_ACTIVITY_NEW_TASK`** (context là service). Chia sẻ qua chooser: cờ cấp quyền đọc chỉ đi theo `ClipData`, nên intent gửi phải có `clipData`.
6. **Ảnh động phải dừng khi khuất.** `AnimatedImageDrawable` không tự dừng khi view bị ẩn; `StickerPanelView` dừng/chạy trong `onViewDetachedFromWindow`/`onViewAttachedToWindow` của adapter và khi bảng đổi trạng thái hiện (`onVisibilityAggregated`).
7. **Hai interface cùng tên hàm.** `StickerPanelView.Listener` có `onAlphabet()`/`onBackspace()` giống `ClipboardPanelView.Listener`/`EmojiPanelView.Listener`; service chỉ có một cài đặt cho mỗi hàm, dùng chung cho cả ba bảng. Đừng thêm hàm thứ hai.
8. **CSDL nằm ở vùng credential-protected.** `userData` là null lúc Direct Boot; bảng sticker hiện "Mở khoá máy để dùng sticker", không mở `UserData` sớm.
9. **Ô nhập đổi giữa lúc chuẩn bị gửi.** Service tăng `fieldSession` ở `onStartInputView`/`onFinishInputView`; coroutine gửi so lại trước khi `commitContent`.
10. **`contentReceiver` của Compose (Task 10) là API thử nghiệm** (`@ExperimentalFoundationApi`) và trong foundation 1.7 chỉ chạy với `BasicTextField(state = TextFieldState)`, không chạy với `OutlinedTextField(value, onValueChange)`.
11. **Test `destroyedServiceIsNotKeptAlive`** (`ProjectBImeServiceTest`) hỏng nếu có thứ gì giữ service sau `onDestroy` (callback, singleton giữ context của service). `ThumbnailCache` dùng `scope` của service; `MediaSender` giữ `applicationContext` cho phần đọc file và `context` của service chỉ để mở activity, không lưu vào singleton.
12. **Test cũ nói "sắp có" cho nút GIF**: `ToolbarViewTest.talkBackReadsAndClicksButtons` kiểm `"Sticker và GIF (sắp có)"`. Task 8 sửa test này cùng commit với việc bật nút.

## Cấu trúc file

**`:core:data`** (`android/core/data/src/main/kotlin/vn/projectb/data/`)
- `MediaItem.kt` (mới): `enum MediaKind`, `enum MediaSource`, entity `MediaItem`.
- `MediaDao.kt` (mới): truy vấn kho.
- `MediaRepository.kt` (mới): kho + thư mục file, `fileOf`, `markUsed`, `delete`.
- `MediaStorage.kt` (mới): thư mục `filesDir/media`.
- `ImageSniffer.kt` (mới): đoán GIF/WebP, động/tĩnh, kích thước từ header.
- `MediaImporter.kt` (mới): nhập từ URI.
- `KeyboardDatabase.kt`: thêm entity, `media()`, v3, auto-migration 2→3.
- `UserData.kt`: thêm `media: MediaRepository`.
- `schemas/vn.projectb.data.KeyboardDatabase/3.json` (sinh ra, commit).

**`:keyboard`** (`android/keyboard/src/main/`)
- `kotlin/vn/projectb/keyboard/media/MediaSendPlan.kt` (mới): hàm thuần chọn MIME.
- `kotlin/vn/projectb/keyboard/media/MediaSender.kt` (mới): FileProvider, đổi PNG, `commitContent`, chia sẻ, dọn cache.
- `kotlin/vn/projectb/keyboard/media/MediaThumbnails.kt` (mới): giải mã ảnh vừa ô; `ThumbnailCache` (LRU + coroutine).
- `kotlin/vn/projectb/keyboard/media/MediaLinks.kt` (mới): route mở màn hình Sticker và GIF.
- `kotlin/vn/projectb/keyboard/view/StickerPanelView.kt` (mới): bảng lưới.
- `kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt`: `Panel.STICKER`, nút GIF, gửi.
- `kotlin/vn/projectb/keyboard/view/ToolbarView.kt`: `STICKER` sẵn sàng.
- `AndroidManifest.xml`: `<provider>` FileProvider.
- `res/xml/media_paths.xml` (mới).

**`:app`** (`android/app/src/main/kotlin/vn/projectb/app/`)
- `StickerScreen.kt` (mới): nhập, lưới, xoá.
- `Routes.kt`, `ProjectBApp.kt`, `HomeScreen.kt`, `MainActivity.kt`, `SettingsSummaries.kt`, `AppIcons.kt`: route mới, dòng trang chủ, mở từ bàn phím.
- `TryScreen.kt`: ô "Nhận ảnh".

---

### Task 1: Bảng `media_item` và `MediaRepository`

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/MediaItem.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/MediaDao.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/MediaRepository.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/MediaStorage.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt:43-58`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/UserData.kt`
- Create (sinh ra): `android/core/data/schemas/vn.projectb.data.KeyboardDatabase/3.json`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/MediaRepositoryTest.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/MigrationTest.kt`

- [ ] **Step 1: Viết test cho kho**

`android/core/data/src/test/kotlin/vn/projectb/data/MediaRepositoryTest.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private lateinit var dir: File
    private var now = 1_000L

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        dir = File(context.cacheDir, "media-repo-test").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun close() = db.close()

    private fun repository() = MediaRepository(db.media(), dir) { now }

    private fun item(sha: String, addedAt: Long) = MediaItem(
        kind = MediaKind.GIF,
        source = MediaSource.LOCAL_IMPORT,
        localPath = "$sha.gif",
        mime = "image/gif",
        width = 10,
        height = 10,
        sizeBytes = 100,
        sha256 = sha,
        addedAt = addedAt,
    )

    @Test
    fun usedFirstThenNewestAdded() = runTest {
        val repository = repository()
        repository.add(item("a", addedAt = 1))
        repository.add(item("b", addedAt = 2))
        repository.add(item("c", addedAt = 3))
        assertEquals(listOf("c", "b", "a"), repository.items.first().map { it.sha256 })
        now = 50
        repository.markUsed(repository.items.first().first { it.sha256 == "a" }.id)
        assertEquals(listOf("a", "c", "b"), repository.items.first().map { it.sha256 })
        val used = repository.items.first().first()
        assertEquals(1, used.useCount)
        assertEquals(50L, used.lastUsedAt)
    }

    @Test
    fun sameShaIsNotAddedTwice() = runTest {
        val repository = repository()
        assertTrue(repository.add(item("a", addedAt = 1)))
        assertFalse(repository.add(item("a", addedAt = 2)))
        assertEquals(1, repository.count.first())
        assertEquals("a", repository.findBySha("a")?.sha256)
    }

    @Test
    fun deleteRemovesRowAndFile() = runTest {
        val repository = repository()
        repository.add(item("a", addedAt = 1))
        val stored = repository.items.first().single()
        val file = repository.fileOf(stored).apply { writeText("x") }
        repository.delete(stored)
        assertEquals(0, repository.count.first())
        assertFalse(file.exists())
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng biên dịch**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.MediaRepositoryTest"`
Expected: FAIL — `Unresolved reference: MediaRepository`, `media`, `MediaItem`.

- [ ] **Step 3: Viết entity, DAO, kho, thư mục**

`MediaItem.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [GIF]: file GIF hoặc WebP động, gửi nguyên file. [STICKER]: ảnh tĩnh đã đổi sang WebP. */
enum class MediaKind { STICKER, GIF }

/** M6 thêm SERVER, GIPHY, KLIPY. */
enum class MediaSource { LOCAL_IMPORT }

// localPath chỉ là tên file: filesDir có thể đổi đường dẫn khi khôi phục sang máy khác.
// sha256 là duy nhất để nhập lại cùng ảnh không tạo bản trùng.
@Entity(tableName = "media_item", indices = [Index(value = ["sha256"], unique = true)])
data class MediaItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: MediaKind,
    val source: MediaSource,
    val localPath: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val sha256: String,
    val useCount: Int = 0,
    val lastUsedAt: Long? = null,
    val addedAt: Long,
)
```

`MediaDao.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    // "lastUsedAt IS NULL" là 0 với ảnh đã gửi: ảnh đã gửi lên trước, rồi tới ảnh mới nhập.
    @Query("SELECT * FROM media_item ORDER BY lastUsedAt IS NULL, lastUsedAt DESC, addedAt DESC, id DESC")
    fun observeAll(): Flow<List<MediaItem>>

    @Query("SELECT COUNT(*) FROM media_item")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM media_item WHERE sha256 = :sha256")
    suspend fun findBySha(sha256: String): MediaItem?

    /** -1 nếu đã có ảnh cùng sha256. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: MediaItem): Long

    @Query("UPDATE media_item SET useCount = useCount + 1, lastUsedAt = :now WHERE id = :id")
    suspend fun markUsed(id: Long, now: Long)

    @Query("DELETE FROM media_item WHERE id = :id")
    suspend fun delete(id: Long)
}
```

`MediaStorage.kt`:

```kotlin
package vn.projectb.data

import android.content.Context
import java.io.File

/** Nơi để file sticker/GIF; cùng vùng credential-protected với CSDL nên chỉ đọc được sau khi máy mở khoá. */
object MediaStorage {
    fun dir(context: Context): File = File(context.filesDir, "media")
}
```

`MediaRepository.kt`:

```kotlin
package vn.projectb.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Kho sticker/GIF trên máy. Chỉ dùng sau khi máy đã mở khoá (xem [UserData]). */
class MediaRepository(
    private val dao: MediaDao,
    val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val items: Flow<List<MediaItem>> = dao.observeAll()

    val count: Flow<Int> = dao.observeCount()

    fun fileOf(item: MediaItem): File = File(dir, item.localPath)

    suspend fun findBySha(sha256: String): MediaItem? = dao.findBySha(sha256)

    /** false: đã có ảnh cùng sha256 (hai đợt nhập chạy cùng lúc). */
    suspend fun add(item: MediaItem): Boolean = dao.insert(item) != -1L

    suspend fun markUsed(id: Long) = dao.markUsed(id, clock())

    // Xoá bản ghi trước: bàn phím không bao giờ thấy một ô có bản ghi mà file đã bị xoá dở.
    suspend fun delete(item: MediaItem) {
        dao.delete(item.id)
        withContext(Dispatchers.IO) { fileOf(item).delete() }
    }
}
```

`KeyboardDatabase.kt` — thêm `MediaItem::class` vào `entities`, nâng `version` lên 3, thêm auto-migration và DAO:

```kotlin
@Database(
    entities = [
        LearnedUnigram::class, LearnedBigram::class, PersonalWord::class, ShortcutEntity::class,
        RecentEmoji::class, EmojiTone::class, ClipboardItem::class, MediaItem::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learning(): LearningDao

    abstract fun shortcuts(): ShortcutDao

    abstract fun emoji(): EmojiDao

    abstract fun clipboard(): ClipboardDao

    abstract fun media(): MediaDao
    // ... companion giữ nguyên
```

`UserData.kt` — thêm trường `media` vào constructor (sau `emoji`), cập nhật KDoc dòng đầu ("... emoji gần đây, bộ nhớ tạm, sticker/GIF") và dòng `return` trong `create`:

```kotlin
class UserData private constructor(
    val userStore: RoomUserStore,
    val shortcuts: ShortcutRepository,
    val clipboard: ClipboardRepository,
    val emoji: EmojiRepository,
    val media: MediaRepository,
) {
```

```kotlin
            return UserData(
                store,
                ShortcutRepository(db.shortcuts()),
                ClipboardRepository(db.clipboard()),
                EmojiRepository(db.emoji()),
                MediaRepository(db.media(), MediaStorage.dir(context)),
            )
```

- [ ] **Step 4: Chạy test kho, thấy qua**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.MediaRepositoryTest"`
Expected: PASS (3 test). Build này sinh `core/data/schemas/vn.projectb.data.KeyboardDatabase/3.json`.

- [ ] **Step 5: Thêm test migration 2 → 3**

Thêm vào `MigrationTest.kt` (trong class, trước `private companion object`):

```kotlin
    @Test
    fun migrate2To3KeepsDataAndAddsEmptyMediaTable() {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL("INSERT INTO clipboard_item(text, pinned, createdAt) VALUES('chép', 1, 5)")
            db.execSQL("INSERT INTO recent_emoji(emoji, usedAt) VALUES('😀', 7)")
        }
        val db = helper.runMigrationsAndValidate(DB, 3, true)
        db.query("SELECT pinned FROM clipboard_item WHERE text = 'chép'").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
        db.query("SELECT usedAt FROM recent_emoji WHERE emoji = '😀'").use {
            assertTrue(it.moveToFirst())
            assertEquals(7L, it.getLong(0))
        }
        db.query("SELECT COUNT(*) FROM media_item").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        db.close()
    }
```

- [ ] **Step 6: Chạy toàn bộ test `:core:data`, thấy qua**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS, gồm `MigrationTest` (2 test) và các test cũ (`UserDataTest`, `ClipboardRepositoryTest`...).

- [ ] **Step 7: Commit**

```bash
git add android/core/data/src/main/kotlin/vn/projectb/data/MediaItem.kt android/core/data/src/main/kotlin/vn/projectb/data/MediaDao.kt android/core/data/src/main/kotlin/vn/projectb/data/MediaRepository.kt android/core/data/src/main/kotlin/vn/projectb/data/MediaStorage.kt android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt android/core/data/src/main/kotlin/vn/projectb/data/UserData.kt android/core/data/schemas/vn.projectb.data.KeyboardDatabase/3.json android/core/data/src/test/kotlin/vn/projectb/data/MediaRepositoryTest.kt android/core/data/src/test/kotlin/vn/projectb/data/MigrationTest.kt
git commit -m "feat(data): bảng media_item và kho sticker/GIF (CSDL v3)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 2: `ImageSniffer`

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ImageSniffer.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/ImageSnifferTest.kt`

- [ ] **Step 1: Viết test** (JUnit thuần, không cần Robolectric)

```kotlin
package vn.projectb.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageSnifferTest {
    private fun bytes(vararg parts: Any): ByteArray = parts.flatMap { part ->
        when (part) {
            is String -> part.toByteArray(Charsets.US_ASCII).toList()
            is Int -> listOf(part.toByte())
            is ByteArray -> part.toList()
            else -> error("kiểu lạ")
        }
    }.toByteArray()

    private fun webpVp8x(flags: Int, widthMinus1: Int, heightMinus1: Int) = bytes(
        "RIFF", 0, 0, 0, 0, "WEBP", "VP8X", 10, 0, 0, 0, flags, 0, 0, 0,
        widthMinus1 and 0xFF, (widthMinus1 shr 8) and 0xFF, (widthMinus1 shr 16) and 0xFF,
        heightMinus1 and 0xFF, (heightMinus1 shr 8) and 0xFF, (heightMinus1 shr 16) and 0xFF,
    )

    @Test
    fun gifIsAlwaysKeptAsAnimatedWithLogicalScreenSize() {
        val head = bytes("GIF89a", 0x2C, 0x01, 0xC8, 0x00, ByteArray(20))
        assertEquals(ImageHeader("image/gif", animated = true, width = 300, height = 200), ImageSniffer.sniff(head))
        assertEquals("image/gif", ImageSniffer.sniff(bytes("GIF87a", 1, 0, 1, 0, ByteArray(20)))?.mime)
    }

    @Test
    fun animatedWebpReadsCanvasSize() {
        assertEquals(ImageHeader("image/webp", animated = true, width = 512, height = 256), ImageSniffer.sniff(webpVp8x(0x12, 511, 255)))
    }

    @Test
    fun webpWithoutAnimationFlagIsStatic() {
        assertEquals(false, ImageSniffer.sniff(webpVp8x(0x10, 99, 99))?.animated)
        val simple = bytes("RIFF", 0, 0, 0, 0, "WEBP", "VP8 ", ByteArray(14))
        assertEquals(ImageHeader("image/webp", animated = false, width = 0, height = 0), ImageSniffer.sniff(simple))
    }

    @Test
    fun otherFormatsAndShortInputAreUnknown() {
        assertNull(ImageSniffer.sniff(bytes(0x89, "PNG", 0x0D, 0x0A, 0x1A, 0x0A, ByteArray(22))))
        assertNull(ImageSniffer.sniff(bytes("GIF8")))
        assertNull(ImageSniffer.sniff(ByteArray(0)))
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.ImageSnifferTest"`
Expected: FAIL — `Unresolved reference: ImageSniffer`.

- [ ] **Step 3: Viết `ImageSniffer.kt`**

```kotlin
package vn.projectb.data

/**
 * Loại ảnh đoán từ vài chục byte đầu. [width]/[height] chỉ có nghĩa khi [animated] (ảnh tĩnh sẽ được giải mã lại);
 * 0 là chưa biết.
 */
data class ImageHeader(val mime: String, val animated: Boolean, val width: Int, val height: Int)

object ImageSniffer {
    /** Đủ để đọc khối VP8X của WebP (byte 0..29). */
    const val HEADER_BYTES = 30

    // Chỉ cần nhận ra hai loại được giữ nguyên file. JPG, PNG, HEIC... đi đường giải mã rồi đổi sang WebP.
    fun sniff(head: ByteArray): ImageHeader? = gif(head) ?: webp(head)

    // Mọi GIF đều giữ nguyên, kể cả GIF một khung hình (spec §3.3): khỏi phải đếm khung hình.
    private fun gif(b: ByteArray): ImageHeader? {
        if (b.size < 10) return null
        val signature = ascii(b, 0, 6)
        if (signature != "GIF87a" && signature != "GIF89a") return null
        return ImageHeader("image/gif", animated = true, width = le16(b, 6), height = le16(b, 8))
    }

    private fun webp(b: ByteArray): ImageHeader? {
        if (b.size < 16 || ascii(b, 0, 4) != "RIFF" || ascii(b, 8, 4) != "WEBP") return null
        if (ascii(b, 12, 4) != "VP8X" || b.size < HEADER_BYTES) return ImageHeader("image/webp", animated = false, width = 0, height = 0)
        val animated = (b[20].toInt() and ANIMATION_FLAG) != 0
        if (!animated) return ImageHeader("image/webp", animated = false, width = 0, height = 0)
        return ImageHeader("image/webp", animated = true, width = le24(b, 24) + 1, height = le24(b, 27) + 1)
    }

    private fun ascii(b: ByteArray, from: Int, length: Int) = String(b, from, length, Charsets.US_ASCII)

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF

    private fun le16(b: ByteArray, i: Int) = u8(b, i) or (u8(b, i + 1) shl 8)

    private fun le24(b: ByteArray, i: Int) = le16(b, i) or (u8(b, i + 2) shl 16)

    private const val ANIMATION_FLAG = 0x02
}
```

- [ ] **Step 4: Chạy, thấy qua**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.ImageSnifferTest"`
Expected: PASS (4 test).

- [ ] **Step 5: Commit**

```bash
git add android/core/data/src/main/kotlin/vn/projectb/data/ImageSniffer.kt android/core/data/src/test/kotlin/vn/projectb/data/ImageSnifferTest.kt
git commit -m "feat(data): đoán loại GIF/WebP động từ header

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 3: `MediaImporter`

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/MediaImporter.kt`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/MediaImporterTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaImporterTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: KeyboardDatabase
    private lateinit var repository: MediaRepository
    private lateinit var importer: MediaImporter
    private lateinit var sources: File

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val dir = File(context.cacheDir, "media-import-test").apply { deleteRecursively() }
        repository = MediaRepository(db.media(), dir) { 42L }
        // Dispatchers.Unconfined: chạy ngay trên luồng test, Room in-memory ở trên cũng chạy đồng bộ.
        importer = MediaImporter(context.contentResolver, repository, clock = { 42L }, io = Dispatchers.Unconfined)
        sources = File(context.cacheDir, "import-sources").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun close() = db.close()

    private fun png(name: String, width: Int, height: Int): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val file = File(sources, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }

    private fun raw(name: String, bytes: ByteArray): Uri = Uri.fromFile(File(sources, name).apply { writeBytes(bytes) })

    private fun gifBytes(extra: Int = 0): ByteArray =
        "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(10, 0, 20, 0) + ByteArray(40 + extra) { 7 }

    @Test
    fun largeStaticImageBecomesWebpWithLongestSide512() = runTest {
        val result = importer.import(listOf(png("big.png", 1024, 768)))
        assertEquals(MediaImporter.Result(added = 1), result)
        val item = repository.items.first().single()
        assertEquals(MediaKind.STICKER, item.kind)
        assertEquals("image/webp", item.mime)
        assertEquals(512 to 384, item.width to item.height)
        val file = repository.fileOf(item)
        assertEquals("${item.sha256}.webp", file.name)
        val head = file.readBytes().copyOf(12)
        assertEquals("RIFF", String(head, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(head, 8, 4, Charsets.US_ASCII))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals(512, bounds.outWidth)
    }

    @Test
    fun smallStaticImageKeepsItsSize() = runTest {
        importer.import(listOf(png("small.png", 200, 100)))
        val item = repository.items.first().single()
        assertEquals(200 to 100, item.width to item.height)
    }

    @Test
    fun gifIsStoredByteForByte() = runTest {
        val bytes = gifBytes()
        importer.import(listOf(raw("a.gif", bytes)))
        val item = repository.items.first().single()
        assertEquals(MediaKind.GIF, item.kind)
        assertEquals("image/gif", item.mime)
        assertEquals(10 to 20, item.width to item.height)
        assertEquals(bytes.size.toLong(), item.sizeBytes)
        assertContentEquals(bytes, repository.fileOf(item).readBytes())
    }

    @Test
    fun gifOver8MbIsSkipped() = runTest {
        val result = importer.import(listOf(raw("huge.gif", gifBytes(extra = MediaImporter.MAX_ANIMATED_BYTES.toInt()))))
        assertEquals(MediaImporter.Result(tooLarge = 1), result)
        assertEquals(0, repository.count.first())
    }

    @Test
    fun importingTheSameImageTwiceCountsAsAlreadyThere() = runTest {
        val uri = raw("a.gif", gifBytes())
        importer.import(listOf(uri))
        assertEquals(MediaImporter.Result(duplicates = 1), importer.import(listOf(uri)))
        assertEquals(1, repository.count.first())
    }

    @Test
    fun unreadableInputIsSkippedAndNoTempFileStays() = runTest {
        val result = importer.import(
            listOf(raw("junk.png", "không phải ảnh".toByteArray()), Uri.fromFile(File(sources, "missing.gif")), raw("ok.gif", gifBytes())),
        )
        assertEquals(MediaImporter.Result(added = 1, unreadable = 2), result)
        val names = repository.dir.listFiles().orEmpty().map { it.name }
        assertTrue(names.all { it.endsWith(".gif") || it.endsWith(".webp") }, names.toString())
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.MediaImporterTest"`
Expected: FAIL — `Unresolved reference: MediaImporter`.

- [ ] **Step 3: Viết `MediaImporter.kt`**

```kotlin
package vn.projectb.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Chép ảnh người dùng chọn (Photo Picker) vào kho: GIF/WebP động giữ nguyên, ảnh tĩnh đổi sang WebP 512px. */
class MediaImporter(
    private val resolver: ContentResolver,
    private val repository: MediaRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Result(val added: Int = 0, val duplicates: Int = 0, val tooLarge: Int = 0, val unreadable: Int = 0)

    private enum class Outcome { ADDED, DUPLICATE, TOO_LARGE, UNREADABLE }

    /** Ném [IOException] khi không ghi được vào kho (đầy bộ nhớ): lỗi của cả đợt, không phải của một ảnh. */
    suspend fun import(uris: List<Uri>): Result = withContext(io) {
        val dir = repository.dir
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Không tạo được thư mục $dir")
        var result = Result()
        for (uri in uris) {
            result = when (importOne(uri, dir)) {
                Outcome.ADDED -> result.copy(added = result.added + 1)
                Outcome.DUPLICATE -> result.copy(duplicates = result.duplicates + 1)
                Outcome.TOO_LARGE -> result.copy(tooLarge = result.tooLarge + 1)
                Outcome.UNREADABLE -> result.copy(unreadable = result.unreadable + 1)
            }
        }
        result
    }

    private suspend fun importOne(uri: Uri, dir: File): Outcome {
        val source = File.createTempFile("import-", ".tmp", dir)
        val converted = File.createTempFile("convert-", ".tmp", dir)
        try {
            when (copy(uri, source)) {
                CopyResult.UNREADABLE -> return Outcome.UNREADABLE
                CopyResult.TOO_LARGE -> return Outcome.TOO_LARGE
                CopyResult.OK -> Unit
            }
            val header = ImageSniffer.sniff(readHead(source))
            val stored = if (header?.animated == true) {
                if (source.length() > MAX_ANIMATED_BYTES) return Outcome.TOO_LARGE
                Stored(source, MediaKind.GIF, header.mime, header.width, header.height, extensionOf(header.mime))
            } else {
                val bitmap = decodeStatic(source) ?: return Outcome.UNREADABLE
                converted.outputStream().use { bitmap.compress(webpFormat(), WEBP_QUALITY, it) }
                Stored(converted, MediaKind.STICKER, WEBP, bitmap.width, bitmap.height, "webp").also { bitmap.recycle() }
            }
            val sha = sha256(stored.file)
            if (repository.findBySha(sha) != null) return Outcome.DUPLICATE
            val target = File(dir, "$sha.${stored.extension}")
            // File mồ côi cùng tên (bản ghi đã xoá, file còn) bị ghi đè: nội dung giống hệt vì cùng sha256.
            if (target.exists()) target.delete()
            if (!stored.file.renameTo(target)) throw IOException("Không đổi tên được $target")
            val item = MediaItem(
                kind = stored.kind,
                source = MediaSource.LOCAL_IMPORT,
                localPath = target.name,
                mime = stored.mime,
                width = stored.width,
                height = stored.height,
                sizeBytes = target.length(),
                sha256 = sha,
                addedAt = clock(),
            )
            if (!repository.add(item)) {
                target.delete()
                return Outcome.DUPLICATE
            }
            return Outcome.ADDED
        } finally {
            source.delete()
            converted.delete()
        }
    }

    private class Stored(val file: File, val kind: MediaKind, val mime: String, val width: Int, val height: Int, val extension: String)

    private enum class CopyResult { OK, TOO_LARGE, UNREADABLE }

    // Chép có giới hạn: ảnh động quá 8 MB bị loại sau đó, còn giới hạn ở đây chỉ để một file khổng lồ không làm đầy đĩa.
    private fun copy(uri: Uri, target: File): CopyResult {
        val input = try {
            resolver.openInputStream(uri)
        } catch (e: FileNotFoundException) {
            null
        } catch (e: SecurityException) {
            null
        } ?: return CopyResult.UNREADABLE
        input.use { stream ->
            target.outputStream().use { out ->
                val buffer = ByteArray(BUFFER_BYTES)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_SOURCE_BYTES) return CopyResult.TOO_LARGE
                    out.write(buffer, 0, read)
                }
            }
        }
        return CopyResult.OK
    }

    private fun readHead(file: File): ByteArray = file.inputStream().use { stream ->
        val head = ByteArray(ImageSniffer.HEADER_BYTES)
        val read = stream.read(head).coerceAtLeast(0)
        head.copyOf(read)
    }

    /** Giải mã thu nhỏ về cạnh dài [MAX_STATIC_SIDE] và xoay theo EXIF (ảnh chụp dọc lưu xoay ngang). null nếu không đọc được. */
    private fun decodeStatic(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_STATIC_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > MAX_STATIC_SIDE) {
            val scale = MAX_STATIC_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).roundToInt(), (decoded.height * scale).roundToInt(), true)
                .also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        val degrees = exifRotation(file)
        if (degrees == 0) return scaled
        val rotated = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
        if (rotated !== scaled) scaled.recycle()
        return rotated
    }

    private fun exifRotation(file: File): Int = try {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: IOException) {
        0
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    private fun extensionOf(mime: String) = if (mime == WEBP) "webp" else "gif"

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Zalo/Messenger hay từ chối GIF lớn hơn mức này (spec §3.3). */
        const val MAX_ANIMATED_BYTES = 8L * 1024 * 1024
        const val MAX_SOURCE_BYTES = 50L * 1024 * 1024
        const val MAX_STATIC_SIDE = 512
        private const val WEBP = "image/webp"
        private const val WEBP_QUALITY = 90
        private const val BUFFER_BYTES = 64 * 1024
    }
}
```

- [ ] **Step 4: Chạy, thấy qua**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.MediaImporterTest"`
Expected: PASS (6 test). Nếu `largeStaticImageBecomesWebpWithLongestSide512` hỏng vì Robolectric không mã hoá được WebP (xem Điểm dễ hỏng 4), ghi lại đúng thông báo lỗi vào cuối kế hoạch và báo controller; không đổi định dạng lưu.

- [ ] **Step 5: Commit**

```bash
git add android/core/data/src/main/kotlin/vn/projectb/data/MediaImporter.kt android/core/data/src/test/kotlin/vn/projectb/data/MediaImporterTest.kt
git commit -m "feat(data): nhập GIF và ảnh từ máy vào kho sticker

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 4: `MediaSendPlan`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaSendPlan.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaSendPlanTest.kt`

- [ ] **Step 1: Viết test** (JUnit thuần)

```kotlin
package vn.projectb.keyboard.media

import vn.projectb.data.MediaKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaSendPlanTest {
    private fun plan(mime: String, kind: MediaKind, vararg accepted: String) = MediaSendPlan.choose(mime, kind, accepted.toList())

    @Test
    fun gifGoesAsGifWhenAccepted() {
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "image/gif", "image/png"))
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "image/*"))
        assertEquals(SendPlan.Commit("image/gif", convertToPng = false), plan("image/gif", MediaKind.GIF, "*/*"))
    }

    @Test
    fun staticWebpGoesAsIsOrAsPng() {
        assertEquals(SendPlan.Commit("image/webp", convertToPng = false), plan("image/webp", MediaKind.STICKER, "image/webp"))
        assertEquals(SendPlan.Commit("image/png", convertToPng = true), plan("image/webp", MediaKind.STICKER, "image/png", "image/gif"))
    }

    @Test
    fun animatedWebpIsNeverConvertedToPng() {
        assertEquals(SendPlan.Commit("image/webp", convertToPng = false), plan("image/webp", MediaKind.GIF, "image/webp"))
        assertEquals(SendPlan.Share, plan("image/webp", MediaKind.GIF, "image/png", "image/gif"))
    }

    @Test
    fun nothingMatchingMeansShare() {
        assertEquals(SendPlan.Share, plan("image/gif", MediaKind.GIF))
        assertEquals(SendPlan.Share, plan("image/gif", MediaKind.GIF, "image/png", "video/*"))
        assertEquals(SendPlan.Share, plan("image/webp", MediaKind.STICKER, "text/plain"))
    }

    @Test
    fun mimeMatchingIgnoresCaseAndHandlesWildcards() {
        assertTrue(MediaSendPlan.matches("IMAGE/GIF", "image/gif"))
        assertTrue(MediaSendPlan.matches("image/*", "image/webp"))
        assertFalse(MediaSendPlan.matches("image/*", "video/mp4"))
        assertFalse(MediaSendPlan.matches("image/png", "image/gif"))
        assertFalse(MediaSendPlan.matches("image", "image/gif"))
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaSendPlanTest"`
Expected: FAIL — `Unresolved reference: MediaSendPlan`.

- [ ] **Step 3: Viết `MediaSendPlan.kt`**

```kotlin
package vn.projectb.keyboard.media

import vn.projectb.data.MediaKind

sealed interface SendPlan {
    /** Gửi bằng commitContent với [mime]; [convertToPng]: phải đổi WebP tĩnh sang PNG trước. */
    data class Commit(val mime: String, val convertToPng: Boolean) : SendPlan

    /** Ô nhập không nhận loại ảnh này: mở bảng chia sẻ. */
    data object Share : SendPlan
}

/** Chọn cách gửi theo danh sách MIME ô nhập nhận (`EditorInfo.contentMimeTypes`, spec §4.2). */
object MediaSendPlan {
    const val PNG = "image/png"
    private const val WEBP = "image/webp"

    fun choose(mime: String, kind: MediaKind, accepted: List<String>): SendPlan = when {
        accepts(accepted, mime) -> SendPlan.Commit(mime, convertToPng = false)
        // WebP động đổi sang PNG sẽ mất chuyển động: thà mở chia sẻ để gửi đúng ảnh.
        mime == WEBP && kind == MediaKind.STICKER && accepts(accepted, PNG) -> SendPlan.Commit(PNG, convertToPng = true)
        else -> SendPlan.Share
    }

    private fun accepts(accepted: List<String>, mime: String) = accepted.any { matches(it, mime) }

    // Tự so khớp thay vì ClipDescription.compareMimeTypes để hàm này chạy được trong test JVM thuần.
    internal fun matches(pattern: String, mime: String): Boolean {
        val (patternType, patternSub) = split(pattern) ?: return false
        val (type, sub) = split(mime) ?: return false
        return (patternType == "*" || patternType == type) && (patternSub == "*" || patternSub == sub)
    }

    private fun split(mime: String): Pair<String, String>? {
        val parts = mime.lowercase().split('/')
        return if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) parts[0] to parts[1] else null
    }
}
```

- [ ] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaSendPlanTest"`
Expected: PASS (5 test).

- [ ] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaSendPlan.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaSendPlanTest.kt
git commit -m "feat(keyboard): chọn MIME gửi sticker/GIF theo ô nhập

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 5: `MediaSender` và FileProvider

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaSender.kt`
- Create: `android/keyboard/src/main/res/xml/media_paths.xml`
- Modify: `android/keyboard/src/main/AndroidManifest.xml`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaSenderTest.kt`

- [ ] **Step 1: Khai báo FileProvider**

`android/keyboard/src/main/res/xml/media_paths.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <files-path name="media" path="media/" />
    <cache-path name="send" path="send/" />
</paths>
```

`AndroidManifest.xml` — thêm vào trong `<application>`, sau `</service>`:

```xml
        <!-- App chat đọc ảnh sticker/GIF qua URI này; quyền đọc chỉ cấp tạm cho từng lần gửi. -->
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.media"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/media_paths" />
        </provider>
```

- [ ] **Step 2: Viết test**

```kotlin
package vn.projectb.keyboard.media

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputContentInfo
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaSenderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var sender: MediaSender
    private lateinit var mediaDir: File

    @Before
    fun setUp() {
        sender = MediaSender(context, io = Dispatchers.Unconfined)
        mediaDir = File(context.filesDir, "media").apply { deleteRecursively(); mkdirs() }
        File(context.cacheDir, "send").deleteRecursively()
    }

    private fun item(kind: MediaKind, mime: String, name: String) = MediaItem(
        id = 1, kind = kind, source = MediaSource.LOCAL_IMPORT, localPath = name, mime = mime,
        width = 10, height = 10, sizeBytes = 10, sha256 = name.substringBefore('.'), addedAt = 0,
    )

    private fun gifFile(): File = File(mediaDir, "abc.gif").apply { writeBytes("GIF89a".toByteArray() + ByteArray(20)) }

    @Suppress("DEPRECATION")
    private fun webpFile(): File = File(mediaDir, "def.webp").apply {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
    }

    @Test
    fun gifForGifFieldCommitsThroughOurProvider() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif"))
        assertIs<MediaSender.Prepared.Commit>(prepared)
        assertEquals("image/gif", prepared.mime)
        assertEquals("${context.packageName}.media", prepared.uri.authority)
    }

    @Test
    fun staticStickerForPngOnlyFieldIsConvertedOnceAndReused() = runTest {
        val sticker = item(MediaKind.STICKER, "image/webp", "def.webp")
        val file = webpFile()
        val first = sender.prepare(sticker, file, listOf("image/png"))
        assertIs<MediaSender.Prepared.Commit>(first)
        assertEquals("image/png", first.mime)
        val png = File(File(context.cacheDir, "send"), "def.png")
        assertTrue(png.isFile)
        assertEquals(0x89.toByte(), png.readBytes()[0])
        val stamp = png.lastModified()
        val second = sender.prepare(sticker, file, listOf("image/png"))
        assertEquals(first, second)
        assertEquals(stamp, png.lastModified())
    }

    @Test
    fun textOnlyFieldMeansShare() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), emptyList())
        assertIs<MediaSender.Prepared.Share>(prepared)
        assertEquals("image/gif", prepared.mime)
    }

    @Test
    fun missingFileIsReported() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "gone.gif"), File(mediaDir, "gone.gif"), listOf("image/gif"))
        assertEquals(MediaSender.Prepared.Missing, prepared)
    }

    private class RecordingConnection(view: View, private val accept: Boolean) : BaseInputConnection(view, true) {
        var mime: String? = null
        var flags = 0

        override fun commitContent(inputContentInfo: InputContentInfo, flags: Int, opts: Bundle?): Boolean {
            mime = inputContentInfo.description.getMimeType(0)
            this.flags = flags
            return accept
        }
    }

    private fun gifField() = EditorInfo().also { EditorInfoCompat.setContentMimeTypes(it, arrayOf("image/gif", "image/png")) }

    @Test
    fun commitGrantsReadPermission() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif"))
        val connection = RecordingConnection(View(context), accept = true)
        assertTrue(sender.commit(prepared as MediaSender.Prepared.Commit, connection, gifField()))
        assertEquals("image/gif", connection.mime)
        assertTrue(connection.flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun commitReportsRefusalAndMissingConnection() = runTest {
        val prepared = sender.prepare(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile(), listOf("image/gif")) as MediaSender.Prepared.Commit
        assertFalse(sender.commit(prepared, RecordingConnection(View(context), accept = false), gifField()))
        assertFalse(sender.commit(prepared, null, gifField()))
    }

    @Test
    fun shareOpensTheAppBeingTypedIn() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        sender.share(share, "com.zing.zalo", context)
        val intent = shadowOf(context as Application).nextStartedActivity
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("com.zing.zalo", intent.`package`)
        assertEquals("image/gif", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(share.uri, intent.clipData?.getItemAt(0)?.uri)
    }

    @Test
    fun shareWithoutKnownAppOpensChooser() {
        val share = sender.shareOf(item(MediaKind.GIF, "image/gif", "abc.gif"), gifFile())
        sender.share(share, null, context)
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(context as Application).nextStartedActivity.action)
    }

    @Test
    fun cleaningRemovesOnlyFilesOlderThanADay() {
        val dir = File(context.cacheDir, "send").apply { mkdirs() }
        val old = File(dir, "old.png").apply { writeText("x"); setLastModified(1_000L) }
        val fresh = File(dir, "fresh.png").apply { writeText("x"); setLastModified(MediaSender.DAY_MS + 500L) }
        sender.cleanSendCache(now = MediaSender.DAY_MS + 1_000L + 1)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }
}
```

- [ ] **Step 3: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaSenderTest"`
Expected: FAIL — `Unresolved reference: MediaSender`.

- [ ] **Step 4: Viết `MediaSender.kt`**

```kotlin
package vn.projectb.keyboard.media

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.projectb.data.MediaItem

/** Gửi sticker/GIF vào ô nhập (spec §4.2): commitContent qua FileProvider, không được thì mở bảng chia sẻ. */
class MediaSender(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {
    sealed interface Prepared {
        data class Commit(val uri: Uri, val mime: String) : Prepared

        data class Share(val uri: Uri, val mime: String) : Prepared

        data object Missing : Prepared
    }

    // applicationContext: lớp này sống cùng service nhưng không được giữ service lại sau onDestroy.
    private val app = context.applicationContext
    private val authority = "${app.packageName}.media"
    private val sendDir = File(app.cacheDir, "send")

    /** Đọc/đổi file ngoài luồng chính. */
    suspend fun prepare(item: MediaItem, file: File, accepted: List<String>): Prepared = withContext(io) {
        if (!file.isFile) return@withContext Prepared.Missing
        when (val plan = MediaSendPlan.choose(item.mime, item.kind, accepted)) {
            SendPlan.Share -> shareOf(item, file)
            is SendPlan.Commit -> {
                val sendFile = if (plan.convertToPng) toPng(file, item.sha256) ?: return@withContext Prepared.Missing else file
                Prepared.Commit(uriOf(sendFile), plan.mime)
            }
        }
    }

    fun shareOf(item: MediaItem, file: File): Prepared.Share = Prepared.Share(uriOf(file), item.mime)

    /** false: ô nhập từ chối (hoặc đã đóng); người gọi chuyển sang [share]. Gọi trên luồng chính. */
    fun commit(prepared: Prepared.Commit, connection: InputConnection?, info: EditorInfo): Boolean {
        connection ?: return false
        val content = InputContentInfoCompat(prepared.uri, ClipDescription(CLIP_LABEL, arrayOf(prepared.mime)), null)
        return InputConnectionCompat.commitContent(
            connection,
            info,
            content,
            InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
            null,
        )
    }

    /**
     * Mở thẳng app đang gõ [targetPackage] nếu nó nhận chia sẻ ảnh, không thì bảng chọn app của hệ thống.
     * [launcher] là context của service: mở activity từ đó cần FLAG_ACTIVITY_NEW_TASK.
     */
    fun share(prepared: Prepared.Share, targetPackage: String?, launcher: Context) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = prepared.mime
            putExtra(Intent.EXTRA_STREAM, prepared.uri)
            // Quyền đọc tạm đi theo ClipData chứ không theo EXTRA_STREAM khi intent được bọc trong chooser.
            clipData = ClipData.newRawUri(CLIP_LABEL, prepared.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (targetPackage != null) {
            try {
                launcher.startActivity(Intent(send).setPackage(targetPackage))
                return
            } catch (e: ActivityNotFoundException) {
                // App đang gõ không nhận chia sẻ ảnh: để người dùng chọn app khác.
            }
        }
        launcher.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Xoá file PNG tạm cũ hơn một ngày; gọi khi mở bảng (spec §4.2). */
    fun cleanSendCache(now: Long = System.currentTimeMillis()) {
        sendDir.listFiles()?.filter { now - it.lastModified() > DAY_MS }?.forEach { it.delete() }
    }

    private fun uriOf(file: File): Uri = FileProvider.getUriForFile(app, authority, file)

    // Đặt tên theo sha256 để lần gửi sau dùng lại, không đổi lại.
    private fun toPng(file: File, sha256: String): File? {
        val out = File(sendDir, "$sha256.png")
        if (out.isFile) return out
        if (!sendDir.isDirectory && !sendDir.mkdirs()) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        val temp = File(sendDir, "$sha256.png.tmp")
        temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
        bitmap.recycle()
        if (temp.renameTo(out)) return out
        temp.delete()
        return null
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        private const val CLIP_LABEL = "Sticker"
        private const val PNG_QUALITY = 100
    }
}
```

- [ ] **Step 5: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaSenderTest"`
Expected: PASS (9 test). Nếu `getUriForFile` báo thiếu authority, xem Điểm dễ hỏng 3.

- [ ] **Step 6: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaSender.kt android/keyboard/src/main/res/xml/media_paths.xml android/keyboard/src/main/AndroidManifest.xml android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaSenderTest.kt
git commit -m "feat(keyboard): gửi sticker/GIF bằng commitContent, chia sẻ khi ô không nhận

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 6: `MediaThumbnails` và `ThumbnailCache`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaThumbnails.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaThumbnailsTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaThumbnailsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var dir: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "thumbs").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun png(width: Int, height: Int): File = File(dir, "p.png").apply {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun missingOrBrokenFileGivesNull() {
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "none.gif"), 96))
        assertNull(MediaThumbnails.decode(context.resources, File(dir, "junk.gif").apply { writeText("x") }, 96))
    }

    @Test
    fun decodesNoLargerThanTheCell() {
        val drawable = assertNotNull(MediaThumbnails.decode(context.resources, png(400, 200), 96))
        assertTrue(drawable.intrinsicWidth <= 96, "rộng ${drawable.intrinsicWidth}")
        assertTrue(drawable.intrinsicHeight <= 96, "cao ${drawable.intrinsicHeight}")
    }

    @Test
    fun cacheReturnsTheSameDrawableWithoutDecodingAgain() {
        val cache = ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)
        val file = png(50, 50)
        var first: android.graphics.drawable.Drawable? = null
        cache.load(7L, file, 96) { first = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(first)
        file.delete()
        var second: android.graphics.drawable.Drawable? = null
        cache.load(7L, file, 96) { second = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(first, second)
        assertEquals(true, second != null)
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaThumbnailsTest"`
Expected: FAIL — `Unresolved reference: MediaThumbnails`.

- [ ] **Step 3: Viết `MediaThumbnails.kt`**

```kotlin
package vn.projectb.keyboard.media

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Giải mã sticker/GIF vừa một ô lưới. Dùng chung cho bảng trên bàn phím và màn hình trong app. */
object MediaThumbnails {
    /**
     * Ảnh động trên Android 9+ là `AnimatedImageDrawable` chưa chạy (người gọi start/stop theo lúc hiện).
     * Android 8 chỉ có khung hình đầu. null nếu file mất hoặc hỏng. Gọi ngoài luồng chính.
     */
    fun decode(resources: Resources, file: File, sizePx: Int): Drawable? {
        if (!file.isFile) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeWithImageDecoder(file, sizePx) else decodeFirstFrame(resources, file, sizePx)
        } catch (e: IOException) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(file: File, sizePx: Int): Drawable =
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > sizePx) {
                val scale = sizePx.toFloat() / longest
                decoder.setTargetSize(max(1, (info.size.width * scale).roundToInt()), max(1, (info.size.height * scale).roundToInt()))
            }
        }

    private fun decodeFirstFrame(resources: Resources, file: File, sizePx: Int): Drawable? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return BitmapDrawable(resources, bitmap)
    }
}

/**
 * Bộ đệm ảnh theo id cho lưới trên bàn phím: cuộn qua lại không giải mã lại. Không giữ kết quả null, để file
 * được chép lại (nhập lại ảnh trùng) hiện ra ở lần sau.
 */
class ThumbnailCache(
    private val resources: Resources,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cache = LruCache<Long, Drawable>(MAX_ENTRIES)

    /** [onResult] chạy trên luồng của [scope] (luồng chính của bàn phím). */
    fun load(id: Long, file: File, sizePx: Int, onResult: (Drawable?) -> Unit): Job? {
        cache.get(id)?.let {
            onResult(it)
            return null
        }
        return scope.launch {
            val drawable = withContext(io) { MediaThumbnails.decode(resources, file, sizePx) }
            if (drawable != null) cache.put(id, drawable)
            onResult(drawable)
        }
    }

    fun clear() = cache.evictAll()

    private companion object {
        // Vài màn lưới 4 cột; ảnh đã thu theo cỡ ô nên mỗi mục chỉ vài chục KB.
        const val MAX_ENTRIES = 60
    }
}
```

- [ ] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.media.MediaThumbnailsTest"`
Expected: PASS (3 test). Nếu `decodesNoLargerThanTheCell` hỏng vì `ImageDecoder` không chạy dưới Robolectric, thêm một bản test cùng nội dung với `@Config(sdk = [27])` cho đường `BitmapFactory`, đánh dấu bản sdk 34 bằng `@Ignore("ImageDecoder không chạy dưới Robolectric; kiểm trên emulator ở Task 11")`, và ghi vào cuối kế hoạch.

- [ ] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaThumbnails.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/media/MediaThumbnailsTest.kt
git commit -m "feat(keyboard): giải mã ảnh sticker/GIF theo cỡ ô, có bộ đệm

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 7: `StickerPanelView`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/StickerPanelView.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/StickerPanelViewTest.kt`

- [ ] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.keyboard.media.ThumbnailCache
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StickerPanelViewTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var panel: StickerPanelView
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        panel = StickerPanelView(context, ThumbnailCache(context.resources, scope, io = Dispatchers.Unconfined)) { File(context.cacheDir, it.localPath) }
        panel.listener = object : StickerPanelView.Listener {
            override fun onSendMedia(item: MediaItem) { events += "send ${item.id}" }
            override fun onMissingMedia(item: MediaItem) { events += "missing ${item.id}" }
            override fun onOpenStickerSettings() { events += "open" }
            override fun onAlphabet() { events += "abc" }
            override fun onBackspace() { events += "del" }
        }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun layout(widthPx: Int = 400, heightPx: Int = 300) {
        panel.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, widthPx, heightPx)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun item(id: Long) = MediaItem(
        id = id, kind = MediaKind.GIF, source = MediaSource.LOCAL_IMPORT, localPath = "none-$id.gif", mime = "image/gif",
        width = 10, height = 10, sizeBytes = 10, sha256 = "s$id", addedAt = id,
    )

    @Test
    fun emptyStoreOffersToOpenTheApp() {
        panel.showItems(emptyList())
        layout()
        assertEquals(View.VISIBLE, panel.message.visibility)
        assertEquals("Chưa có sticker nào", panel.message.text.toString())
        assertEquals(View.VISIBLE, panel.openAppButton.visibility)
        assertEquals(View.GONE, panel.grid.visibility)
        panel.openAppButton.performClick()
        assertEquals(listOf("open"), events)
    }

    @Test
    fun itemsFillTheGridAndMissingFileIsReportedOnTap() {
        panel.showItems(listOf(item(1), item(2), item(3)))
        layout()
        assertEquals(View.VISIBLE, panel.grid.visibility)
        assertEquals(3, panel.grid.childCount)
        // File không có: ô hiện dấu lỗi, chạm vào báo để xoá khỏi kho chứ không gửi.
        panel.grid.getChildAt(0).performClick()
        assertEquals(listOf("missing 1"), events)
    }

    @Test
    fun messageHidesGridAndButton() {
        panel.showMessage("Mở khoá máy để dùng sticker")
        layout()
        assertEquals("Mở khoá máy để dùng sticker", panel.message.text.toString())
        assertEquals(View.GONE, panel.openAppButton.visibility)
        assertEquals(View.GONE, panel.grid.visibility)
    }

    @Test
    fun bottomBarButtons() {
        panel.alphabetButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("abc", "del"), events)
    }

    @Test
    fun columnsGrowWithWidth() {
        assertEquals(4, StickerPanelView.columnsFor(widthPx = 411f, density = 1f))
        assertEquals(9, StickerPanelView.columnsFor(widthPx = 891f, density = 1f))
        assertEquals(4, StickerPanelView.columnsFor(widthPx = 300f, density = 1f))
    }
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.StickerPanelViewTest"`
Expected: FAIL — `Unresolved reference: StickerPanelView`.

- [ ] **Step 3: Viết `StickerPanelView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Animatable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import kotlinx.coroutines.Job
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.keyboard.media.ThumbnailCache

/** Bảng sticker/GIF thay chỗ vùng phím: lưới ảnh, chạm để gửi (spec §4.1). */
class StickerPanelView(
    context: Context,
    private val thumbnails: ThumbnailCache,
    private val fileOf: (MediaItem) -> File,
) : LinearLayout(context) {
    interface Listener {
        fun onSendMedia(item: MediaItem)

        fun onMissingMedia(item: MediaItem)

        fun onOpenStickerSettings()

        fun onAlphabet()

        fun onBackspace()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val palette = KeyboardPalette.of(context)
    private val adapter = CellAdapter()
    private val layoutManager = GridLayoutManager(context, MIN_COLUMNS)

    @VisibleForTesting
    internal val grid = RecyclerView(context).apply {
        layoutManager = this@StickerPanelView.layoutManager
        adapter = this@StickerPanelView.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    }

    @VisibleForTesting
    internal val openAppButton = button("Mở app để nhập", "Mở app ProjectB để nhập sticker", 15f) { listener?.onOpenStickerSettings() }

    @VisibleForTesting
    internal val alphabetButton = button("ABC", "Về bàn phím chữ", 15f) { listener?.onAlphabet() }

    @VisibleForTesting
    internal val backspaceButton = button("⌫", "Xoá", 15f) { listener?.onBackspace() }

    private val emptyBox = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val pad = (12 * density).toInt()
        addView(openAppButton, LayoutParams(LayoutParams.WRAP_CONTENT, (BAR_DP * density).toInt()).apply { topMargin = pad })
        openAppButton.setPadding(pad * 2, 0, pad * 2, 0)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
        val title = TextView(context).apply {
            text = "Sticker và GIF"
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(palette.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding((12 * density).toInt(), 0, 0, 0)
        }
        addView(title, LayoutParams(LayoutParams.MATCH_PARENT, (HEADER_DP * density).toInt()))
        val middle = FrameLayout(context).apply {
            addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(emptyBox, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
        showMessage(null)
    }

    /** Kho trống thì hiện lời mời mở app để nhập. */
    fun showItems(items: List<MediaItem>) {
        adapter.items = items
        if (items.isEmpty()) {
            show(text = "Chưa có sticker nào", offerImport = true)
        } else {
            show(text = null, offerImport = false)
        }
    }

    /** Hiện [text] thay cho lưới (máy chưa mở khoá, đang mở kho); null để hiện lại lưới. */
    fun showMessage(text: String?) = show(text, offerImport = false)

    private fun show(text: String?, offerImport: Boolean) {
        message.text = text.orEmpty()
        emptyBox.visibility = if (text == null) View.GONE else View.VISIBLE
        openAppButton.visibility = if (offerImport) View.VISIBLE else View.GONE
        grid.visibility = if (text == null) View.VISIBLE else View.GONE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutManager.spanCount = columnsFor(w.toFloat(), density)
    }

    // Bảng bị ẩn (về bàn phím chữ) mà ảnh động vẫn chạy thì tốn pin vô ích.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        for (i in 0 until grid.childCount) {
            (grid.getChildViewHolder(grid.getChildAt(i)) as? CellAdapter.Holder)?.animate(isVisible)
        }
    }

    private fun button(label: String, description: String, sizeSp: Float, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setBackgroundColor(palette.functionKey)
        setOnClickListener { onClick() }
    }

    private inner class CellAdapter : RecyclerView.Adapter<CellAdapter.Holder>() {
        inner class Holder(val cell: FrameLayout, val image: ImageView, val error: TextView) : RecyclerView.ViewHolder(cell) {
            var job: Job? = null
            var missing = false

            // So theo id chứ không theo vị trí: ô được tái dùng cho ảnh khác trước khi ảnh cũ giải mã xong.
            var boundId = -1L

            fun animate(running: Boolean) {
                val drawable = image.drawable as? Animatable ?: return
                if (running) drawable.start() else drawable.stop()
            }
        }

        var items: List<MediaItem> = emptyList()
            // Kho nhỏ, đổi khi gửi (thứ tự gần đây) hoặc nhập/xoá trong app: vẽ lại cả lưới là đủ.
            @SuppressLint("NotifyDataSetChanged")
            set(value) {
                field = value
                notifyDataSetChanged()
            }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val pad = (CELL_PADDING_DP * density).toInt()
            // Ô vuông: cao bằng bề rộng cột.
            val cell = object : FrameLayout(parent.context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
            }
            cell.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val image = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(pad, pad, pad, pad)
            }
            val error = TextView(parent.context).apply {
                text = "⚠"
                gravity = Gravity.CENTER
                setTextColor(palette.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                visibility = View.GONE
            }
            cell.addView(image, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            cell.addView(error, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            val holder = Holder(cell, image, error)
            cell.setOnClickListener {
                val item = items.getOrNull(holder.bindingAdapterPosition) ?: return@setOnClickListener
                if (holder.missing) listener?.onMissingMedia(item) else listener?.onSendMedia(item)
            }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.job?.cancel()
            holder.image.setImageDrawable(null)
            holder.error.visibility = View.GONE
            holder.missing = false
            holder.boundId = item.id
            holder.cell.contentDescription = if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker"
            val size = (holder.cell.width.takeIf { it > 0 } ?: (CELL_DP * density).toInt())
            holder.job = thumbnails.load(item.id, fileOf(item), size) { drawable ->
                if (holder.boundId != item.id) return@load
                if (drawable == null) {
                    holder.missing = true
                    holder.error.visibility = View.VISIBLE
                } else {
                    holder.image.setImageDrawable(drawable)
                    holder.animate(holder.cell.isAttachedToWindow && isShown)
                }
            }
        }

        override fun onViewAttachedToWindow(holder: Holder) = holder.animate(isShown)

        override fun onViewDetachedFromWindow(holder: Holder) = holder.animate(false)
    }

    companion object {
        const val MIN_COLUMNS = 4
        private const val CELL_DP = 96f
        private const val CELL_PADDING_DP = 6f
        private const val HEADER_DP = 36f
        private const val BAR_DP = 44f

        /** 4 cột khi dọc; ngang thì thêm cột để ô vẫn xấp xỉ [CELL_DP]. */
        fun columnsFor(widthPx: Float, density: Float): Int = maxOf(MIN_COLUMNS, (widthPx / density / CELL_DP).toInt())
    }
}
```

Lưu ý: test `itemsFillTheGridAndMissingFileIsReportedOnTap` cần `ThumbnailCache` trả `null` ngay (file không có) trước khi chạm; `io = Dispatchers.Unconfined` + `idle()` trong `layout()` bảo đảm điều đó.

- [ ] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.StickerPanelViewTest"`
Expected: PASS (5 test).

- [ ] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/StickerPanelView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/StickerPanelViewTest.kt
git commit -m "feat(keyboard): bảng lưới sticker/GIF

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 8: Nối bảng vào `ProjectBImeService`

**Files:**
- Create (nếu Task 9 chưa tạo): `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaLinks.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt:19`
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ToolbarViewTest.kt:50`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServiceStickerTest.kt`

- [ ] **Step 1: Tạo `MediaLinks.kt`** (bỏ qua nếu đã có từ Task 9)

```kotlin
package vn.projectb.keyboard.media

/** Bàn phím mở thẳng màn hình Sticker và GIF của app cài đặt (cùng APK) qua extra này. */
object MediaLinks {
    const val EXTRA_ROUTE = "vn.projectb.extra.ROUTE"
    const val STICKERS_ROUTE = "settings/stickers"

    /** MainActivity được export: chỉ nhận route trong danh sách, không điều hướng tới route lạ do app khác gửi. */
    fun allowedRoute(route: String?): String? = route?.takeIf { it == STICKERS_ROUTE }
}
```

- [ ] **Step 2: Viết test service**

```kotlin
package vn.projectb.keyboard.ime

import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.StickerPanelView
import vn.projectb.keyboard.view.ToolbarButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServiceStickerTest {
    private lateinit var serviceController: ServiceController<ProjectBImeService>
    private lateinit var service: ProjectBImeService
    private lateinit var root: View

    @Before
    fun setUp() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        UserData::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        serviceController = Robolectric.buildService(ProjectBImeService::class.java).create()
        service = serviceController.get()
        root = service.onCreateInputView()
        idle()
    }

    @After
    fun tearDown() {
        serviceController.destroy()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            idle()
            if (condition()) return
            Thread.sleep(20)
        }
        error("hết giờ chờ")
    }

    private fun <T : View> find(type: Class<T>, view: View = root): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    private fun start(inputType: Int) {
        service.onStartInputView(EditorInfo().apply { this.inputType = inputType }, false)
        idle()
    }

    @Test
    fun gifButtonOpensEmptyStickerPanelAndAbcReturns() {
        start(InputType.TYPE_CLASS_TEXT)
        service.onToolbarButton(ToolbarButton.STICKER)
        val panel = find(StickerPanelView::class.java)!!
        assertEquals(View.VISIBLE, panel.visibility)
        assertEquals(View.INVISIBLE, find(KeyboardView::class.java)!!.visibility)
        waitUntil { panel.message.text.toString() == "Chưa có sticker nào" }
        service.onAlphabet()
        assertEquals(View.GONE, panel.visibility)
        assertEquals(View.VISIBLE, find(KeyboardView::class.java)!!.visibility)
    }

    @Test
    fun passwordFieldRefusesToOpenPanel() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        service.onToolbarButton(ToolbarButton.STICKER)
        assertEquals("Không gửi ảnh vào ô mật khẩu", ShadowToast.getTextOfLatestToast())
        assertNull(find(StickerPanelView::class.java))
    }

    @Test
    fun newFieldClosesStickerPanel() {
        start(InputType.TYPE_CLASS_TEXT)
        service.onToolbarButton(ToolbarButton.STICKER)
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertEquals(View.GONE, find(StickerPanelView::class.java)!!.visibility)
    }
}
```

- [ ] **Step 3: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.ime.ProjectBImeServiceStickerTest"`
Expected: FAIL — bấm GIF vẫn ra "sắp có", không có `StickerPanelView`.

- [ ] **Step 4: Bật nút GIF và sửa test thanh công cụ**

`ToolbarView.kt:19`:

```kotlin
    STICKER("GIF", "Sticker và GIF", true),
```

`ToolbarViewTest.kt:50`:

```kotlin
        assertEquals("Sticker và GIF", provider.createAccessibilityNodeInfo(2)!!.contentDescription)
        assertEquals("Giao diện (sắp có)", provider.createAccessibilityNodeInfo(3)!!.contentDescription)
```

- [ ] **Step 5: Sửa `ProjectBImeService.kt`**

5a. Import (thêm vào khối import, giữ thứ tự chữ cái như file đang có):

```kotlin
import androidx.core.view.inputmethod.EditorInfoCompat
import vn.projectb.data.MediaItem
import vn.projectb.keyboard.media.MediaLinks
import vn.projectb.keyboard.media.MediaSender
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.view.StickerPanelView
```

5b. Khai báo class: thêm `StickerPanelView.Listener` vào danh sách interface (sau `ClipboardPanelView.Listener`):

```kotlin
    ClipboardPanelView.Listener,
    StickerPanelView.Listener {
```

5c. Enum và trường (gần `private enum class Panel` và các trường `clipboardPanel`, `clipboardJob`):

```kotlin
    private enum class Panel { KEYBOARD, EMOJI, CLIPBOARD, STICKER }
```

```kotlin
    private var stickerPanel: StickerPanelView? = null
    private var stickerJob: Job? = null
    private val thumbnails by lazy { ThumbnailCache(resources, scope) }
    private val mediaSender by lazy { MediaSender(this) }

    // Tăng mỗi khi đổi ô nhập: lần gửi ảnh đang chuẩn bị dở (đổi PNG) không được rơi vào ô mới.
    private var fieldSession = 0
```

5d. `onCreateInputView`: cạnh `clipboardJob?.cancel()` ở đầu hàm thêm

```kotlin
        stickerJob?.cancel()
        stickerJob = null
```

và cạnh `clipboardPanel = null` thêm

```kotlin
        stickerPanel = null
        thumbnails.clear()
```

5e. `onStartInputView`: dòng đầu tiên sau `super.onStartInputView(info, restarting)`:

```kotlin
        fieldSession++
```

5f. `onFinishInputView`: cạnh `clipboardJob = null` thêm

```kotlin
        stickerJob?.cancel()
        stickerJob = null
        fieldSession++
```

5g. `onToolbarButton`: thay nhánh

```kotlin
            ToolbarButton.STICKER, ToolbarButton.THEME ->
                Toast.makeText(this, "${button.description}: sắp có", Toast.LENGTH_SHORT).show()
```

bằng

```kotlin
            ToolbarButton.STICKER ->
                if (FieldPolicy.isPassword(fieldInputType)) {
                    Toast.makeText(this, "Không gửi ảnh vào ô mật khẩu", Toast.LENGTH_SHORT).show()
                } else {
                    showPanel(Panel.STICKER)
                }
            ToolbarButton.THEME -> Toast.makeText(this, "${button.description}: sắp có", Toast.LENGTH_SHORT).show()
```

5h. `showPanel`: sau khối `if (target == Panel.CLIPBOARD) { ... }` thêm

```kotlin
        if (target == Panel.STICKER) {
            val view = stickerPanel ?: StickerPanelView(this, thumbnails) { item -> userData?.media?.fileOf(item) ?: java.io.File(item.localPath) }.also {
                it.listener = this
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                stickerPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
            scope.launch(Dispatchers.IO) { mediaSender.cleanSendCache() }
        }
```

và cạnh hai dòng `emojiPanel?.visibility = ...`, `clipboardPanel?.visibility = ...`:

```kotlin
        stickerPanel?.visibility = visibleIf(target == Panel.STICKER)
```

cạnh `watchClipboard()` cuối hàm:

```kotlin
        watchStickers()
```

5i. `syncPanelInsets`: thêm `stickerPanel?.setPadding(0, 0, 0, inset)`.

5j. `ensureUserData`: sau dòng `watchClipboard()` trong coroutine thêm `watchStickers()`.

5k. Hàm mới (đặt ngay sau `watchClipboard`):

```kotlin
    /** Chỉ theo dõi kho khi bảng đang mở, như bộ nhớ tạm. */
    private fun watchStickers() {
        stickerJob?.cancel()
        stickerJob = null
        val view = stickerPanel ?: return
        if (panel != Panel.STICKER) return
        val data = userData
        if (data == null) {
            view.showMessage(if (UserManagerCompat.isUserUnlocked(this)) "Đang mở kho sticker…" else "Mở khoá máy để dùng sticker")
            return
        }
        stickerJob = scope.launch {
            data.media.items
                .catch { e -> Log.w(TAG, "Không đọc được kho sticker", e) }
                .collect { view.showItems(it) }
        }
    }

    override fun onSendMedia(item: MediaItem) {
        val data = userData ?: return
        val info = currentInputEditorInfo ?: return
        val session = fieldSession
        val accepted = EditorInfoCompat.getContentMimeTypes(info).toList()
        val file = data.media.fileOf(item)
        scope.launch {
            val prepared = mediaSender.prepare(item, file, accepted)
            if (session != fieldSession) return@launch
            when (prepared) {
                MediaSender.Prepared.Missing ->
                    Toast.makeText(this@ProjectBImeService, "Không gửi được ảnh này", Toast.LENGTH_SHORT).show()
                is MediaSender.Prepared.Share -> shareMedia(prepared, info)
                is MediaSender.Prepared.Commit ->
                    if (mediaSender.commit(prepared, currentInputConnection, info)) {
                        data.media.markUsed(item.id)
                    } else {
                        shareMedia(mediaSender.shareOf(item, file), info)
                    }
            }
        }
    }

    // Không đánh dấu đã dùng: không biết người dùng có gửi thật trong bảng chia sẻ hay không.
    private fun shareMedia(prepared: MediaSender.Prepared.Share, info: EditorInfo) {
        try {
            mediaSender.share(prepared, info.packageName, this)
            Toast.makeText(this, "Ô này không nhận ảnh trực tiếp, đã mở chia sẻ", Toast.LENGTH_SHORT).show()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được bảng chia sẻ", e)
            Toast.makeText(this, "Không gửi được ảnh này", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMissingMedia(item: MediaItem) {
        val data = userData ?: return
        scope.launch { data.media.delete(item) }
        Toast.makeText(this, "Ảnh không còn, đã xoá khỏi kho", Toast.LENGTH_SHORT).show()
    }

    override fun onOpenStickerSettings() {
        // CLEAR_TASK: app đang mở ở màn hình khác thì vẫn vào đúng màn hình Sticker và GIF.
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.putExtra(MediaLinks.EXTRA_ROUTE, MediaLinks.STICKERS_ROUTE)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được màn hình sticker", e)
        }
    }
```

Lưu ý: `onAlphabet()`/`onBackspace()` đã có trong service và dùng chung cho bảng sticker (Điểm dễ hỏng 7). Nếu `java.io.File` đã được import trong file thì viết `File(...)` thay cho tên đầy đủ.

- [ ] **Step 6: Chạy test service và thanh công cụ, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.ime.ProjectBImeServiceStickerTest" --tests "vn.projectb.keyboard.view.ToolbarViewTest" --tests "vn.projectb.keyboard.ime.ProjectBImeServicePanelsTest"`
Expected: PASS.

- [ ] **Step 7: Chạy toàn bộ test `:keyboard`**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, kể cả `ProjectBImeServiceTest.destroyedServiceIsNotKeptAlive`.

- [ ] **Step 8: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaLinks.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ToolbarViewTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServiceStickerTest.kt
git commit -m "feat(keyboard): nút GIF mở bảng sticker, chạm để gửi

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

(Nếu `MediaLinks.kt` đã được commit ở Task 9 thì bỏ nó khỏi `git add`.)

---

### Task 9: App — màn hình Sticker và GIF, trang chủ, mở từ bàn phím

**Files:**
- Create (nếu Task 8 chưa tạo): `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaLinks.kt` (nội dung y như Task 8 Step 1)
- Create: `android/app/src/main/kotlin/vn/projectb/app/StickerScreen.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/Routes.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/ProjectBApp.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/HomeScreen.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/SettingsSummaries.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/AppIcons.kt`
- Test: `android/app/src/test/kotlin/vn/projectb/app/SettingsSummariesTest.kt`
- Test: `android/app/src/test/kotlin/vn/projectb/app/ProjectBAppTest.kt`

- [ ] **Step 1: Tạo `MediaLinks.kt`** nếu chưa có (xem Task 8 Step 1, chép nguyên văn).

- [ ] **Step 2: Viết test dòng mô tả**

Thêm vào `SettingsSummariesTest.kt`:

```kotlin
    @Test
    fun mediaCount() {
        assertEquals("Chưa có mục nào", SettingsSummaries.media(0))
        assertEquals("12 mục", SettingsSummaries.media(12))
    }

    @Test
    fun importResultLine() {
        assertEquals("Đã thêm 3", SettingsSummaries.importResult(MediaImporter.Result(added = 3)))
        assertEquals(
            "Đã thêm 5, bỏ qua 2 (quá lớn)",
            SettingsSummaries.importResult(MediaImporter.Result(added = 5, tooLarge = 2)),
        )
        assertEquals(
            "Đã thêm 0, 1 ảnh đã có trong kho, bỏ qua 2 (quá lớn, không đọc được)",
            SettingsSummaries.importResult(MediaImporter.Result(duplicates = 1, tooLarge = 1, unreadable = 1)),
        )
    }
```

(import `vn.projectb.data.MediaImporter` ở đầu file.)

- [ ] **Step 3: Viết test điều hướng**

Trong `ProjectBAppTest.kt`, đổi `show` để nhận `startRoute` và thêm hai test:

```kotlin
    private fun show(step: SetupStep = SetupStep.DONE, startRoute: String? = null) {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        compose.setContent {
            MaterialTheme {
                ProjectBApp(step, repository, userData, AppActions(openImeSettings = {}, showImePicker = {}), startRoute = startRoute)
            }
        }
        if (startRoute == null) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun homeShowsStickerRowAndOpensItsScreen() {
        show()
        compose.onNodeWithText("Chưa có mục nào").assertExists()
        compose.onNodeWithText("Sticker và GIF").performClick()
        compose.onNodeWithText("Nhập từ máy").assertExists()
    }

    @Test
    fun keyboardLinkOpensStickerScreenDirectly() {
        show(startRoute = Routes.STICKERS)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nhập từ máy").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
    }
```

Trang chủ là `LazyColumn`: nếu dòng "Sticker và GIF" nằm ngoài màn hình 914dp nên chưa được dựng, cuộn tới bằng `compose.onNode(hasScrollAction()).performScrollToNode(hasText("Sticker và GIF"))` trước khi kiểm.

- [ ] **Step 4: Chạy, thấy hỏng**

Run: `GW :app:testDebugUnitTest --tests "vn.projectb.app.SettingsSummariesTest" --tests "vn.projectb.app.ProjectBAppTest"`
Expected: FAIL — `Unresolved reference: media`, `importResult`, tham số `startRoute`, `Routes.STICKERS`.

- [ ] **Step 5: Dòng mô tả, biểu tượng, route**

`SettingsSummaries.kt` — thêm (sau `clipboard`), import `vn.projectb.data.MediaImporter`:

```kotlin
    fun media(count: Int): String = if (count == 0) "Chưa có mục nào" else "$count mục"

    fun importResult(r: MediaImporter.Result): String {
        val reasons = buildList {
            if (r.tooLarge > 0) add("quá lớn")
            if (r.unreadable > 0) add("không đọc được")
        }
        return buildList {
            add("Đã thêm ${r.added}")
            if (r.duplicates > 0) add("${r.duplicates} ảnh đã có trong kho")
            val skipped = r.tooLarge + r.unreadable
            if (skipped > 0) add("bỏ qua $skipped (${reasons.joinToString(", ")})")
        }.joinToString(", ")
    }
```

`AppIcons.kt` — thêm import `androidx.compose.material.icons.outlined.Face` và dòng:

```kotlin
    // Biểu tượng có sẵn trong material-icons-core: không phải tải thêm Material Symbols.
    val stickers: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Face)
```

`Routes.kt` — thêm (import `vn.projectb.keyboard.media.MediaLinks`):

```kotlin
    const val STICKERS = MediaLinks.STICKERS_ROUTE
```

- [ ] **Step 6: Màn hình `StickerScreen.kt`**

```kotlin
package vn.projectb.app

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaRepository
import vn.projectb.keyboard.media.MediaThumbnails

private const val MAX_PICK = 30
private val CELL = 96.dp

@Composable
fun StickerScreen(media: MediaRepository, importer: MediaImporter, onBack: () -> Unit) {
    val items by media.items.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            result = try {
                SettingsSummaries.importResult(importer.import(uris))
            } catch (e: IOException) {
                "Không nhập được: bộ nhớ máy đầy hoặc lỗi ghi file"
            }
            importing = false
        }
    }

    SubScreen("Sticker và GIF", onBack, scrollable = false) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !importing,
            ) { Text("Nhập từ máy") }
            if (importing) CircularProgressIndicator(Modifier.size(24.dp))
        }
        result?.let { Text(it, Modifier.padding(horizontal = 16.dp)) }
        Note("Ảnh chỉ nằm trên máy này, gỡ app là mất. Ảnh động tối đa 8 MB. Nhấn giữ một ảnh để xoá. Trên bàn phím, bấm nút GIF để gửi.")
        if (items.isEmpty()) {
            Text("Chưa có mục nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CELL),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(items, key = { it.id }) { item ->
                MediaCell(media.fileOf(item), item) { pendingDelete = item }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Xoá ảnh này khỏi kho?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { media.delete(item) }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Huỷ") } },
        )
    }
}

// ImageView thay vì Image của Compose: AnimatedImageDrawable chạy được ngay trong ImageView, không phải tự vẽ lại từng khung.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(file: File, item: MediaItem, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { CELL.roundToPx() }
    val drawable by produceState<Drawable?>(null, file) {
        value = withContext(Dispatchers.IO) { MediaThumbnails.decode(context.resources, file, sizePx) }
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .padding(4.dp)
            .combinedClickable(onClick = {}, onLongClick = onLongClick, onLongClickLabel = "Xoá")
            .semantics { contentDescription = if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker" },
    ) {
        AndroidView(
            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            update = { view ->
                view.setImageDrawable(drawable)
                (drawable as? Animatable)?.start()
            },
            onRelease = { view -> (view.drawable as? Animatable)?.stop() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
```

Nếu trên emulator (Task 11) nhấn giữ không mở hộp xoá vì `ImageView` nuốt chạm, đặt `isClickable = false; isLongClickable = false; isFocusable = false` trong `factory` và ghi lại.

- [ ] **Step 7: Trang chủ, `ProjectBApp`, `MainActivity`**

`HomeScreen.kt` — thêm tham số `mediaCount: Int` sau `shortcutCount: Int`, và dòng dưới "Bộ nhớ tạm" trong nhóm Tiện ích:

```kotlin
                item { SettingsRow(AppIcons.stickers, "Sticker và GIF", SettingsSummaries.media(mediaCount)) { navigate(Routes.STICKERS) } }
```

`ProjectBApp.kt`:
- thêm tham số `startRoute: String? = null` (sau `actions`, trước `navController`);
- đọc số mục và tạo importer:

```kotlin
    val mediaCount by userData.media.count.collectAsState(initial = 0)
    val appContext = LocalContext.current.applicationContext
    val importer = remember(userData) { MediaImporter(appContext.contentResolver, userData.media) }
```

- truyền `mediaCount` vào `HomeScreen(setupStep, loaded, shortcuts.size, mediaCount, actions, open)`;
- thêm route:

```kotlin
            composable(Routes.STICKERS) { StickerScreen(userData.media, importer, back) }
```

- sau `NavHost { ... }` (vẫn trong `Column`), mở route bàn phím gửi tới một lần:

```kotlin
    // Bàn phím mở app kèm route (kho trống → "Mở app để nhập"): vào thẳng màn hình đó, nút quay lại về trang chủ.
    LaunchedEffect(startRoute) {
        if (startRoute != null) open(startRoute)
    }
```

(import `androidx.compose.runtime.LaunchedEffect`, `androidx.compose.runtime.remember`, `androidx.compose.ui.platform.LocalContext`, `vn.projectb.data.MediaImporter`.)

`MainActivity.kt` — trong `onCreate`, trước `setContent`:

```kotlin
        val startRoute = MediaLinks.allowedRoute(intent?.getStringExtra(MediaLinks.EXTRA_ROUTE))
```

và truyền `startRoute = startRoute` vào `ProjectBApp(...)`. Import `vn.projectb.keyboard.media.MediaLinks`. Bàn phím mở với `FLAG_ACTIVITY_CLEAR_TASK` nên không cần `onNewIntent`.

- [ ] **Step 8: Chạy test app, thấy qua**

Run: `GW :app:testDebugUnitTest :app:testReleaseUnitTest`
Expected: PASS, gồm test mới và các test cũ của `ProjectBAppTest`.

- [ ] **Step 9: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/StickerScreen.kt android/app/src/main/kotlin/vn/projectb/app/Routes.kt android/app/src/main/kotlin/vn/projectb/app/ProjectBApp.kt android/app/src/main/kotlin/vn/projectb/app/HomeScreen.kt android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt android/app/src/main/kotlin/vn/projectb/app/SettingsSummaries.kt android/app/src/main/kotlin/vn/projectb/app/AppIcons.kt android/app/src/test/kotlin/vn/projectb/app/SettingsSummariesTest.kt android/app/src/test/kotlin/vn/projectb/app/ProjectBAppTest.kt
git commit -m "feat(app): màn hình Sticker và GIF, nhập từ máy, mở từ bàn phím

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

(Thêm `android/keyboard/src/main/kotlin/vn/projectb/keyboard/media/MediaLinks.kt` vào `git add` nếu task này tạo nó.)

---

### Task 10: Ô "Nhận ảnh" trong Gõ thử

**Files:**
- Modify: `android/app/src/main/kotlin/vn/projectb/app/TryScreen.kt`

Màn hình không có logic riêng để test JVM (nhận ảnh đi qua `commitContent` thật); bước kiểm là build và Task 11 trên emulator.

- [ ] **Step 1: Thêm ô nhận ảnh**

Sửa KDoc đầu hàm thành `/** Năm loại ô để thử: chữ, mật khẩu, số, số điện thoại, và ô nhận ảnh từ bảng sticker. */`. Thêm `ImageReceiverField()` vào cuối `Column` (sau ô số điện thoại), và hàm mới trong cùng file:

```kotlin
// contentReceiver trong foundation 1.7 chỉ chạy với BasicTextField(TextFieldState), không chạy với OutlinedTextField(value, ...).
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageReceiverField() {
    val context = LocalContext.current
    val state = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    var received by remember { mutableStateOf<ImageBitmap?>(null) }
    var receivedMime by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Nhận ảnh: bấm GIF trên bàn phím rồi chạm một ảnh", style = MaterialTheme.typography.labelLarge)
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(16.dp)
                .contentReceiver { content ->
                    if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
                    receivedMime = content.clipMetadata.clipDescription.getMimeType(0)
                    content.consume { item ->
                        val uri = item.uri ?: return@consume false
                        scope.launch {
                            // Ảnh từ FileProvider của chính APK này nên đọc được không cần cấp quyền thêm.
                            received = withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                            }
                        }
                        true
                    }
                },
        )
        receivedMime?.let { Text("Đã nhận: $it", style = MaterialTheme.typography.bodySmall) }
        received?.let { Image(it, contentDescription = "Ảnh vừa nhận", modifier = Modifier.size(120.dp)) }
    }
}
```

Import thêm:

```kotlin
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
```

Nếu tên API trong foundation 1.7 khác (ví dụ `clipMetadata`), sửa theo bản thư viện đang dùng và ghi lại; không thêm thư viện.

- [ ] **Step 2: Build và chạy test app**

Run: `GW :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `keyboardButtonOpensTryScreen` vẫn qua.

- [ ] **Step 3: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/TryScreen.kt
git commit -m "feat(app): ô nhận ảnh trong Gõ thử để kiểm gửi sticker

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 11: Kiểm trên emulator, APK cho máy thật, đồng bộ spec

**Files:**
- Modify: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (mục 7, bảng mốc mục 11)
- Modify: `docs/superpowers/plans/2026-12-04-m6a-sticker-gif-send.md` (ghi kết quả ở cuối)

- [ ] **Step 1: Toàn bộ test và build**

Run: `GW test :app:assembleDebug`
Expected: BUILD SUCCESSFUL, 0 test hỏng. Ghi tổng số test từng module.

- [ ] **Step 2: Tạo ảnh thử** (không commit; để trong thư mục tạm của máy)

```bash
mkdir -p "$TEMP/m6a-media" && python - "$TEMP/m6a-media" <<'EOF'
import sys, os
from PIL import Image, ImageDraw
out = sys.argv[1]
frames = []
for i in range(6):
    im = Image.new("RGB", (160, 160), (255, 255, 255))
    d = ImageDraw.Draw(im)
    d.ellipse((20 + i * 15, 50, 80 + i * 15, 110), fill=(230, 60, 60))
    frames.append(im)
frames[0].save(os.path.join(out, "thu-dong.gif"), save_all=True, append_images=frames[1:], duration=120, loop=0)
st = Image.new("RGBA", (1200, 900), (0, 0, 0, 0))
ImageDraw.Draw(st).rounded_rectangle((100, 100, 1100, 800), radius=120, fill=(60, 140, 230, 255))
st.save(os.path.join(out, "thu-tinh.png"))
print(os.listdir(out))
EOF
```

- [ ] **Step 3: Cài và đưa ảnh lên emulator**

Khởi động emulator `Medium_Phone_API_36.0` (chạy nền), rồi:

```bash
adb install -r "/e/Personal Project/ProjectB/android/app/build/outputs/apk/debug/app-debug.apk"
adb push "$TEMP/m6a-media/thu-dong.gif" /sdcard/Pictures/
adb push "$TEMP/m6a-media/thu-tinh.png" /sdcard/Pictures/
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/thu-dong.gif
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/thu-tinh.png
```

Nếu Photo Picker chưa thấy ảnh, mở app Files trên emulator một lần (để quét lại) rồi thử lại.

- [ ] **Step 4: Danh sách kiểm trên emulator** (ghi Đạt/Không đạt cho từng mục)

1. Trang chủ có "Sticker và GIF — Chưa có mục nào"; mở ra, "Nhập từ máy" chọn cả hai ảnh → dòng "Đã thêm 2"; lưới hiện hai ô, ảnh GIF chuyển động.
2. Nhập lại hai ảnh đó → "Đã thêm 0, 2 ảnh đã có trong kho".
3. Gõ thử → ô "Nhận ảnh" → nút GIF trên thanh công cụ → bảng hiện hai ảnh, GIF chuyển động.
4. Chạm GIF → ô hiện "Đã nhận: image/gif" và ảnh. Chạm sticker → "Đã nhận: image/webp".
5. Mở lại bảng: ảnh vừa gửi đứng đầu.
6. Google Messages: soạn tin mới, bấm GIF, chạm GIF và sticker → ảnh vào khung soạn (ghi rõ app nhận trực tiếp hay qua bảng chia sẻ).
7. Ô không nhận ảnh (ô tìm kiếm của Chrome hoặc ô "Gõ thử ở đây") → chạm ảnh → hiện thông báo "Ô này không nhận ảnh trực tiếp, đã mở chia sẻ" và bảng chia sẻ mở.
8. Ô mật khẩu trong Gõ thử → bấm GIF → thông báo "Không gửi ảnh vào ô mật khẩu", bảng không mở.
9. Xoá hết ảnh trong app (nhấn giữ → Xoá) → bàn phím: bảng hiện "Chưa có sticker nào" + "Mở app để nhập"; bấm nút đó → app mở thẳng màn hình Sticker và GIF, nút quay lại về trang chủ.
10. Về bàn phím chữ (ABC) khi GIF đang chạy rồi mở lại: không giật, không lỗi trong `adb logcat -s ProjectBIme`.
11. Xoay ngang: bảng nhiều cột hơn, ô vẫn vuông.

- [ ] **Step 5: Đồng bộ spec tổng**

Trong `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md`:
- dòng **Trạng thái** ở đầu: thêm M6a đã xong (ngày, nhánh `feat/m6a-sticker-gif`, liên kết spec M6a), tiếp theo là M4;
- mục 7.1: ghi bảng `media_item` đã có từ M6a với các cột M6a dùng, các cột còn lại thêm ở M6;
- mục 7.2 "Nhập từ máy": ghi đã làm ở M6a (Photo Picker, WebP 512px, GIF/WebP động giữ nguyên, tối đa 8 MB);
- bảng mốc mục 11: thêm dòng `M6a | Gửi GIF và sticker nhập từ máy (làm trước M4)` và đánh dấu đã xong.

- [ ] **Step 6: Build APK cho máy thật và ghi kết quả**

APK: `android/app/build/outputs/apk/debug/app-debug.apk`. Ghi vào cuối kế hoạch này, mục "Kết quả":
- tổng số test từng module;
- bảng 11 mục ở Step 4;
- mọi chỗ lệch kế hoạch (Điểm dễ hỏng 3, 4, 10, nhấn giữ trong `StickerScreen`...);
- danh sách cho người dùng thử trên máy thật: Zalo và Messenger, mỗi app gửi GIF động và sticker tĩnh, ghi app đó nhận trực tiếp hay phải qua bảng chia sẻ.

Tắt emulator khi xong (`adb emu kill`).

- [ ] **Step 7: Commit**

```bash
git add docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md docs/superpowers/plans/2026-12-04-m6a-sticker-gif-send.md
git commit -m "docs: kết quả kiểm M6a trên emulator, đồng bộ spec chính

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Kết quả

- Ngày hoàn tất: 2026-12-04, nhánh `feat/m6a-sticker-gif`.
- APK debug cho máy thật: `android/app/build/outputs/apk/debug/app-debug.apk`.

### Kiểm thử tự động (`./gradlew test :app:assembleDebug`)

Toàn bộ 7 module đạt **663 test duy nhất** (**1.125 lượt chạy** gồm cả debug + release), **0 lỗi, 0 bỏ qua**:

| Module | Biến thể | Số test | Hỏng / Bỏ qua |
|---|---|---:|---:|
| `:core:vietnamese` | `test` | 59 | 0 / 0 |
| `:core:suggest` | `test` | 114 | 0 / 0 |
| `:core:data` | `testDebugUnitTest` / `testReleaseUnitTest` | 67 / 67 | 0 / 0 |
| `:keyboard` | `testDebugUnitTest` / `testReleaseUnitTest` | 369 / 369 | 0 / 0 |
| `:app` | `testDebugUnitTest` / `testReleaseUnitTest` | 26 / 26 | 0 / 0 |
| `:tools:dictbuilder` | `test` | 21 | 0 / 0 |
| `:tools:emojidata` | `test` | 7 | 0 / 0 |

### Kiểm trên emulator (`Medium_Phone_API_36.0`, 1080×2400)

| # | Mục kiểm | Kết quả | Ghi chú quan sát |
|---|---|---|---|
| 1 | Trang chủ → "Sticker và GIF" → nhập `thu-dong.gif` + `thu-tinh.png` | **Đạt** | Ban đầu `"Chưa có mục nào"`; sau nhập báo `"Đã thêm 2"`, lưới 2 ô, GIF chuyển động thật (khác pixel giữa 2 khung cách 300ms), trang chủ cập nhật `"2 mục"`. Photo Picker không xin quyền bộ nhớ. |
| 2 | Nhập lại cùng 2 ảnh | **Đạt** | Báo `"Đã thêm 0, 2 ảnh đã có trong kho"`, số ô vẫn là 2. |
| 3 | Gõ thử → ô "Nhận ảnh" → nút GIF → bảng hiện 2 ảnh, GIF chạy | **Đạt** | Lưới 4 cột, GIF chạy mượt trong bảng bàn phím (khác pixel giữa 2 khung cách 300ms). |
| 4 | Chạm GIF và sticker trong ô "Nhận ảnh" | **Đạt** | Chạm GIF → `"Đã nhận: image/gif"` + ảnh chấm đỏ; chạm sticker → `"Đã nhận: image/webp"` + ảnh chữ nhật xanh. |
| 5 | Mở lại bảng: ảnh vừa gửi đứng đầu | **Đạt** | Gửi GIF thì GIF lên ô 0; gửi sticker thì sticker lên ô 0 và giữ đúng thứ tự khi mở lại bảng. |
| 6 | Google Messages: soạn tin, gửi GIF và sticker | **Đạt (trực tiếp qua `commitContent`, giới hạn MMS của emulator)** | Google Messages khai báo `image/*`, nhận trực tiếp URI `content://vn.projectb.keyboard.media/media/...` qua `commitContent` (`entryPoint=INPUT_METHOD_EDITOR`) và đọc đúng kích thước file (`sizeBytes=2335`) từ `FileProvider` liên tiến trình. Do emulator không có cấu hình SIM/MMS (`mediaAttachmentsSupported=false, attachmentCountLimit=0`), bản thân Google Messages hiện hộp `"Attachments are not supported in this conversation"`. Cần xác nhận hiển thị trong khung chat trên máy thật có SIM/RCS hoặc Zalo/Messenger. |
| 7 | Ô không nhận ảnh (`"Gõ thử ở đây"`) → mở chia sẻ | **Đạt** | Hiện toast `"Ô này không nhận ảnh trực tiếp, đã mở chia sẻ"` và Sharesheet hệ thống (`Sharing image`) mở kèm ảnh xem trước. |
| 8 | Ô mật khẩu → bấm GIF | **Đạt** | Hiện toast `"Không gửi ảnh vào ô mật khẩu"`, bảng không mở. |
| 9 | Nhấn giữ xoá hết ảnh → bảng trống → `"Mở app để nhập"` → Quay lại | **Đạt** | Nhấn giữ trong `StickerScreen` mở hộp `"Xoá ảnh này khỏi kho?"`, xoá hết → bảng bàn phím hiện `"Chưa có sticker nào"` + `"Mở app để nhập"`; chạm vào mở thẳng màn hình Sticker và GIF, nút Quay lại về trang chủ Cài đặt. |
| 10 | Bấm `ABC` khi GIF đang chạy rồi mở lại bảng | **Đạt** | Chuyển mượt, không lỗi/cảnh báo trong `adb logcat -s ProjectBIme:V AndroidRuntime:E`. |
| 11 | Xoay ngang | **Đạt** | Bảng tự mở rộng thành ~9 cột trên màn hình ngang 2400px, các ô giữ hình vuông. |

### Chỗ đã điều chỉnh / sửa hợp lý hơn so với kế hoạch gốc

1. **Phụ thuộc test `:keyboard` (Task 5):** `android/keyboard/build.gradle.kts` thiếu `testImplementation(libs.kotlinx.coroutines.test)` dù thư viện đã có sẵn trong `libs.versions.toml`; đã nối thêm (không thêm thư viện ngoài mới).
2. **Điểm dễ hỏng 3 — `FileProvider` 1.15.0 trên Windows Robolectric (Task 5 & 8):** Manifest đã gộp phân giải đúng `${applicationId}.media` → `vn.projectb.keyboard.test.media`, nhưng `FileProvider.SimplePathStrategy.belongsToRoot` của `androidx.core:1.15.0` so cứng dấu `'/'` (hỏng trên đường dẫn `'\'` của Windows) và `sCache` lưu tĩnh theo authority qua nhiều thư mục tạm của từng test. Đã xử lý chỉ trong lớp test dùng chung `TestFileProviderShadow` (vẫn đọc `<provider>` và `@xml/media_paths` thật từ `PackageManager`), **không đổi mã chính hay authority**.
3. **Điểm dễ hỏng 4 — Robolectric NATIVE (Task 3 & 6):** Cả nén WebP (`MediaImporterTest`) và `ImageDecoder` ở SDK 34 (`MediaThumbnailsTest`) đều chạy qua trực tiếp với `@GraphicsMode(NATIVE)`, không cần `@Ignore`; vẫn thêm test riêng `@Config(sdk = [27])` và thu nhỏ chính xác sau `inSampleSize` cho nhánh Android 8 (`BitmapFactory`).
4. **An toàn dữ liệu và đồng thời ở `:core:data` (Task 1 & 3):**
   - `MediaRepository.delete`: dùng `withContext(NonCancellable + Dispatchers.IO)` để thoát màn hình ngay sau khi xoá không bỏ lại file mồ côi trên đĩa.
   - `MediaImporter`: không xoá `target` khi `repository.add(item)` trả `false` (tránh xoá nhầm file của luồng thắng khi nhập trùng đồng thời); tạo file tạm `converted` lười chỉ khi đổi ảnh tĩnh; kẹp kích thước thu nhỏ `.coerceAtLeast(1)`; kiểm kết quả `bitmap.compress` và giải phóng bitmap trong `try/finally`; hỗ trợ đủ 7 hướng xoay/lật EXIF (`exifMatrix`); bắt riêng `IOException` lúc `stream.read` thành `UNREADABLE` (tránh một ảnh cloud lỗi làm huỷ cả đợt nhập với thông báo sai "đầy bộ nhớ").
5. **An toàn gửi ảnh & cache ở `:keyboard` (Task 5, 6, 7, 8):**
   - `MediaSender`: tạo file tạm duy nhất bằng `File.createTempFile` trong `toPng` (tránh hỏng file khi chạm nhanh 2 lần); bắt `IllegalArgumentException`/`IOException` trong `prepare` (ghi log, trả `Missing`); trong `share`, bỏ qua `setPackage` cho chính `app.packageName`/rỗng, bắt thêm `SecurityException`, gắn rõ `FLAG_GRANT_READ_URI_PERMISSION` cho chooser.
   - `ThumbnailCache`: thêm bộ đếm `generation` tăng khi `clear()` để tác vụ giải mã đang chạy dở không ghi ngược ảnh cũ (hoặc sai cỡ sau xoay màn hình) vào bộ đệm đã xoá.
   - `StickerPanelView`: dùng `DiffUtil.calculateDiff` đồng bộ thay cho `notifyDataSetChanged()` để tránh nhấp nháy và lỗi dừng nhầm ảnh động khi đẩy ảnh vừa gửi lên đầu; huỷ job và dừng ảnh động trong `onViewRecycled`, khi `showMessage` ẩn lưới (`animateGrid`), và khi gán lại ô tại chỗ; thêm lề ngang cho `message`.
   - `ProjectBImeService`: chuyển `mediaSender.cleanSendCache()` vào `watchStickers()` sau khi đã có `userData` để không chạm CE `cacheDir` lúc Direct Boot; khởi tạo lười `thumbnails` và dọn trong `onTrimMemory(level >= TRIM_MEMORY_UI_HIDDEN)` theo spec tổng §9; đăng ký lại `watchClipboard()`/`watchStickers()` khi `onStartInputView(restarting = true)` cùng `inputType`; bỏ qua gửi nếu `currentInputConnection == null` thay vì mở nhầm bảng chia sẻ; bổ sung đủ bộ test service của spec §8 (14 test trong `ProjectBImeServiceStickerTest`).
6. **App cài đặt và Gõ thử (Task 9 & 10):**
   - `ProjectBApp`: bọc `LaunchedEffect(startRoute)` bằng `rememberSaveable(startRoute)` để xoay màn hình sau khi quay về trang chủ không tự nhảy lại vào `StickerScreen`.
   - `StickerScreen`: phân biệt trạng thái đang tải / có ảnh / mất file (hiện `"⚠"` như bàn phím); đặt `isClickable/isLongClickable/isFocusable = false` cho `ImageView` ngay từ đầu nên nhấn giữ mở hộp xoá hoạt động ngay; dừng ảnh động cũ trong `update`/`onRelease`; đặt `importing = false` trong `finally`.
   - `TryScreen`: đặt viền và đệm 16dp trong `TextFieldDecorator` để chạm đâu trong khung cũng nhận tiêu điểm; huỷ `decodeJob` cũ khi gửi liên tiếp; kiểm `mimeTypeCount > 0` và chỉ cập nhật `receivedMime` khi có URI hợp lệ.
7. **Quy ước commit:** Không gắn dòng `Co-Authored-By: Claude Opus 5.5` vào các commit thực tế.

### Kết quả thử trên máy thật (người dùng kiểm ngày 2026-12-04)

| App | GIF động | Sticker tĩnh (`image/webp`) | Cách nhận | Ghi chú |
|---|---|---|---|---|
| **Zalo** (`com.zing.zalo`) | **Đạt (giới hạn từ Zalo Android)** — gửi được trực tiếp nhưng Zalo Android chuyển sang tin video (`VideoMessageNonCaption`, `00:00`) | **Đạt** — đính vào khung soạn (thêm chú thích được, chưa gửi liền), hiển thị dạng ảnh thường (`<img>`) | **Trực tiếp `commitContent`** (không cần bảng chia sẻ) | `contentMimeTypes=[text/*, image/png, image/*, video/*, application/*]`, không có MIME sticker riêng. Gboard, nút chọn ảnh trong Zalo và `ACTION_SEND` đều ra video `00:00` y hệt với `.gif`; thử thêm WebP động (`thu-dong.webp`) thì bị Zalo Android ép thành ảnh tĩnh. |
| **Messenger** | **Đạt** — trên điện thoại hiển thị GIF bình thường (trên máy tính/web Messenger hiển thị dạng video) | *(chưa ghi riêng; dùng chung luồng `commitContent`)* | **Trực tiếp `commitContent`** | Không gặp vấn đề trên điện thoại. |

### Ghi nhận cho M6 (từ kết quả máy thật M6a)

- **Zalo Android:** giữ nguyên chiến lược gửi của M6a (`image/gif` cho GIF động, `image/webp` cho ảnh tĩnh qua `commitContent`); **không** chuyển GIF sang WebP động cho Zalo vì Zalo nén mất chuyển động.
- **Telegram:** hỗ trợ nhận `image/webp` nền trong suốt qua `commitContent` thành sticker thật (tương thích sẵn với định dạng WebP 512px của M6a; kiểm thêm trên máy thật ở M6).
- **WhatsApp:** ở M6 bổ sung hỗ trợ ưu tiên MIME `image/webp.wasticker` trong `MediaSendPlan` cho sticker tĩnh WebP (kiểm yêu cầu khung vuông 512×512 và giới hạn dung lượng của WhatsApp) để nhận thành sticker không viền thật thay vì ảnh thường.
