# M2b — Nhấn giữ, cử chỉ, emoji, bộ nhớ tạm, thanh công cụ: Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use subagent-driven-development (recommended) or executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Nhấn giữ phím ra bảng ký tự phụ (số/ký hiệu trước, chữ có dấu sau) và chữ phụ ở góc phím; cử chỉ vuốt dấu cách dời con trỏ, vuốt trái phím xoá để xoá từ, giữ dấu cách để đổi bàn phím, thời gian nhấn giữ chỉnh được; bảng emoji (nhóm, gần đây, màu da, tìm bằng tiếng Việt/tiếng Anh, kaomoji); bộ nhớ tạm (50 mục, ghim, tự xoá sau 1 giờ, bỏ qua chữ nhạy cảm và ô mật khẩu); thanh công cụ trên cùng (emoji, bộ nhớ tạm, sticker/GIF, giao diện, sửa văn bản, một tay, cài đặt; mục chưa làm hiện "Sắp có"). Kèm hai việc còn lại từ M2a: định kỳ cắt dữ liệu học trong bộ nhớ, TalkBack cho thanh gợi ý.

**Architecture:** Logic mới tách khỏi Android để test trên JVM như M2a: `KeyTouchHandler` (máy trạng thái của một ngón: gõ, nhấn giữ, lặp phím, vuốt dời con trỏ, vuốt xoá từ, bảng ký tự phụ), `PopupLayout` (vị trí ô của bảng ký tự phụ), `WordBoundary`, `EmojiCatalog`/`EmojiSearch`, `ClipboardPolicy`/`ClipboardCapture`, `TopBarMode`. `InputController` thêm `onLiteral` (ký tự từ bảng nhấn giữ, không qua bộ gõ), `insertText` (emoji, mục bộ nhớ tạm), `deleteWordBefore`, `moveCursor`, `performEdit`. Room lên phiên bản 2 bằng AutoMigration (thêm bảng emoji gần đây, màu da, bộ nhớ tạm). Công cụ JVM mới `:tools:emojidata` dựng `assets/emoji/emoji.tsv` từ `emoji-test.txt` và chú giải CLDR (vi, en) của Unicode. Giao diện IME thành: `FrameLayout` gốc chứa (thanh trên cùng + thân) và lớp phủ `PopupOverlayView` vẽ bảng ký tự phụ đè lên cả thanh gợi ý.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, Gradle 8.12 (chạy bằng JDK 21), compileSdk 35, minSdk 26, Room 2.6.1 + KSP (thêm `room-testing` để test migration), Robolectric 4.14.1, androidx.test core 1.6.1, kotlinx.coroutines 1.10.1, kotlinx.serialization 1.8.0 (đọc JSON của CLDR trong công cụ), AndroidX RecyclerView 1.3.2 (lưới emoji, danh sách bộ nhớ tạm), AndroidX CustomView 1.1.0 (`ExploreByTouchHelper` cho TalkBack), Jetpack Compose (BOM 2025.01.01), JUnit 4 + kotlin-test.

**Spec:** `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (mục 4 quyền riêng tư, 5.1 bố cục phím, 5.2 cử chỉ, thanh trên cùng, emoji, clipboard, 9 Direct Boot, 11-M2)

---

## Quy ước chung

- Thư mục làm việc: `E:\Personal Project\ProjectB`. Project Gradle ở `android/`.
- Lệnh chạy trong **Git Bash**. Gradle 8.12 không chạy trên Java 25 (mặc định của máy), nên mọi lệnh Gradle đều có tiền tố `JAVA_HOME`. Ví dụ dưới đây viết tắt là `GW`:

  ```bash
  cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew <task>
  ```

- Android SDK ở `C:\Android\sdk` (biến `ANDROID_HOME` đã đặt sẵn). AVD: `Medium_Phone_API_36.0`.
- Comment trong code viết **tiếng Việt** và chỉ để giải thích *tại sao*. Không comment diễn giải lại code.
- Mỗi task kết thúc bằng một commit. Mọi commit message kết thúc bằng dòng `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Chỉ `git add` theo đường dẫn cụ thể. Không dùng `git stash`, `git checkout -- <file>`, `git reset`; không add file thử nghiệm tên `Zz*`. Không push (repo chưa có remote).
- Không chạy `./gradlew --stop` khi có subagent khác đang build (nó giết daemon của mọi người). Chỉ khi `clean` báo file bị khoá và chắc chắn không ai khác đang build.
- Thư viện mới (room-testing, RecyclerView, CustomView) tải từ Google Maven ở lần build đầu. Lỗi mạng thì dừng lại và báo người dùng, đừng đổi phiên bản.
- Không dịch ngược, không dùng mã, tài nguyên hay dữ liệu của Laban Key. File `.apkm` trong thư mục chỉ để tham khảo, không commit.
- Dữ liệu emoji tải từ Unicode (người dùng đã cho phép ở bước lập kế hoạch): chỉ tải đúng các URL ghi trong Task 12, vào thư mục nguồn bị `.gitignore`.
- Chạy emulator để kiểm tra thì tắt hẳn khi xong (`adb emu kill`, rồi `adb kill-server`), kiểm bằng `tasklist | grep -i -E "qemu|emulator|adb"` không còn tiến trình nào.

### Những thứ CỐ Ý chưa làm ở M2b

| Hạng mục | Mốc |
|---|---|
| Bảng sticker/GIF, giao diện (theme), chế độ một tay: M2b chỉ có nút trên thanh công cụ, bấm hiện "Sắp có" | M3 (một tay), M4 (theme), M6 (sticker/GIF) |
| Chỉnh layout (chiều cao phím, ký tự cạnh dấu cách, vị trí phím emoji và đổi ngôn ngữ), bàn phím số và bàn phím điện thoại riêng | M3 |
| TalkBack cho vùng phím (đọc tên phím khi rê ngón). M2b chỉ làm thanh gợi ý và thanh công cụ | M3 |
| Vuốt xoá kiểu chọn chữ rồi xoá khi thả tay (M2b xoá dần từng từ khi vuốt, không hoàn tác được bằng vuốt ngược) | Sau khi có phản hồi dùng thật |
| Bộ nhớ tạm cho ảnh, đồng bộ bộ nhớ tạm giữa máy | Chưa có kế hoạch |
| Tìm kaomoji theo từ khoá, emoji ghép (Emoji Kitchen) | Chưa có kế hoạch |
| Đo thời gian tính gợi ý dưới 5 ms trên máy thật; kiểm tay trên Zalo, Messenger, Chrome (mang từ M2a sang, nay thêm dán từ bộ nhớ tạm, phím mũi tên, chọn hết/chép/cắt/dán) | Trước khi phát hành, cần máy thật |

### Thứ tự và làm song song

Mỗi dòng là một đợt: các task trong cùng đợt không sửa chung file và không dùng code của nhau, nên giao cho các subagent khác nhau được. Làm song song thì mỗi subagent dùng worktree riêng (Gradle khoá thư mục build, hai lệnh `GW` chạy cùng một thư mục sẽ chờ nhau). Task ở đợt sau chỉ bắt đầu khi mọi task nó phụ thuộc đã commit.

| Đợt | Task | Phụ thuộc |
|---|---|---|
| 1 | 1 (cài đặt), 2 (Room v2), 4 (cắt dữ liệu học), 5 (bố cục, mã phím), 6 (`PopupLayout`), 11 (công cụ `emojidata`) | không |
| 2 | 3 (kho bộ nhớ tạm, emoji), 7 (`WordBoundary`, `EditorPort`), 9 (`KeyTouchHandler`), 12 (dựng dữ liệu emoji), 14 (thanh công cụ, TalkBack) | 3: 2. 7: không (đợt 2 vì Task 5 cũng sửa `ProjectBImeService.kt`). 9: 5. 12: 11. 14: không (đợt 2 vì Task 2 cũng sửa `libs.versions.toml`) |
| 3 | 8 (`InputController`), 10 (`KeyboardView`, lớp phủ), 13 (`EmojiCatalog`) | 8: 7. 10: 5, 6, 9 (sau Task 7 vì cùng sửa `ProjectBImeService.kt`). 13: 12 |
| 4 | 15 (bảng emoji, thanh tìm), 16 (bộ nhớ tạm: bắt chữ chép, bảng), 18 (app cài đặt) | 15: 10, 13, 14. 16: 3, 10, 14. 18: 1, 3 |
| 5 | 17 (nối mọi thứ vào service) | tất cả task 1–16 |
| 6 | 19 (kiểm trên emulator, đồng bộ tài liệu) | tất cả |

### Điểm dễ hỏng cần soát kỹ

Những tình huống spec không nói rõ nhưng người dùng sẽ gặp; mỗi dòng có test ở task sở hữu code:

1. Số từ bảng nhấn giữ khi gõ VNI và dấu câu khi gõ VIQR là phím dấu của bộ gõ: chọn từ bảng thì phải ra đúng ký tự đó, không thành dấu (Task 8 `popupDigitBypassesVniEngine`, `popupQuestionMarkBypassesViqrEngine`).
2. Chọn chữ có dấu giữa lúc đang soạn từ Telex: giữ nguyên chữ đang hiện rồi nối thêm, không mất phần đã gõ (Task 8 `accentedLetterJoinsComposingWord`).
3. Ô mật khẩu, ô có `IME_FLAG_NO_PERSONALIZED_LEARNING`, clip có cờ nhạy cảm, máy chưa mở khoá: không lưu vào bộ nhớ tạm (Task 16 `ClipboardCaptureTest`).
4. Vuốt dấu cách rồi giữ yên: không được mở bảng chọn bàn phím giữa chừng (Task 9 `cursorSwipeCancelsLongPress`).
5. Phím xoá nay chạy khi thả tay (để còn vuốt): gõ xoá nhanh nhiều lần vẫn xoá đủ, giữ lâu vẫn lặp (Task 9 `backspaceFiresOnRelease`, `holdingBackspaceRepeats`).
6. Nâng CSDL lên v2 không mất từ đã học và gõ tắt (Task 2 `migrate1To2KeepsData`).
7. Emoji mà font của máy không vẽ được thì ẩn, không hiện ô vuông (Task 13 `hidesEmojiDeviceCannotDraw`).
8. Tìm emoji không dấu vẫn ra (`cuoi` → 😀 qua từ khoá `cười`) (Task 13 `searchIgnoresVietnameseDiacritics`).

## Cấu trúc file

```
android/
  settings.gradle.kts                    # thêm :tools:emojidata
  gradle/libs.versions.toml              # thêm room-testing, recyclerview, customview
  .gitignore (ở gốc repo)                # thêm android/tools/emojidata/source/
  core/suggest/src/main/kotlin/vn/projectb/suggest/
    InMemoryUserStore.kt                 # thêm trim()
  core/data/
    build.gradle.kts                     # room-testing, schema làm asset cho test
    schemas/vn.projectb.data.KeyboardDatabase/2.json   # MỚI (KSP sinh ra, commit)
    src/main/kotlin/vn/projectb/data/
      KeyboardSettings.kt, SettingsRepository.kt       # 5 cài đặt mới
      KeyboardDatabase.kt                # v2: RecentEmoji, EmojiTone, ClipboardItem, AutoMigration 1→2
      EmojiDao.kt, ClipboardDao.kt       # MỚI
      ClipboardPolicy.kt                 # MỚI: giới hạn số mục, hạn dùng (thuần)
      ClipboardRepository.kt, EmojiRepository.kt      # MỚI
      RoomUserStore.kt                   # cắt dữ liệu học định kỳ
      UserData.kt                        # thêm clipboard, emoji
  tools/emojidata/                       # MỚI, Kotlin JVM application, package vn.projectb.emojidata
    src/main/kotlin/vn/projectb/emojidata/EmojiTestParser.kt, SkinTones.kt, Annotations.kt, EmojiTsv.kt, Main.kt
    src/test/kotlin/vn/projectb/emojidata/*Test.kt
    source/                              # dữ liệu Unicode tải về, bị .gitignore
  keyboard/
    build.gradle.kts                     # recyclerview, customview
    src/main/assets/layouts/*.json       # thêm "popup"; MỚI: edit.json
    src/main/assets/emoji/emoji.tsv, NOTICE.txt, LICENSE-UNICODE.txt   # MỚI
    src/main/res/values/dimens.xml       # chiều cao ô bảng ký tự phụ
    src/main/kotlin/vn/projectb/keyboard/
      layout/LayoutSpec.kt, LayoutRepository.kt        # popup, hint, mã phím sửa văn bản
      layout/PopupLayout.kt              # MỚI
      input/EditorPort.kt                # CursorKey, EditAction, pressCursorKey, performEdit
      input/FieldPolicy.kt               # isPrivate (ô mật khẩu, ẩn danh)
      input/WordBoundary.kt              # MỚI
      input/InputController.kt           # onLiteral, insertText, deleteWordBefore, moveCursor, performEdit
      input/KeyTouchHandler.kt           # MỚI
      view/KeyboardPalette.kt            # thêm màu hint
      view/KeyboardView.kt               # dùng KeyTouchHandler, vẽ hint, bảng ký tự phụ
      view/PopupOverlayView.kt           # MỚI
      view/TopBarMode.kt, ToolbarView.kt, ToolbarToggleView.kt   # MỚI
      view/SuggestionStripView.kt        # TalkBack
      view/CellAccessibility.kt          # MỚI: ExploreByTouchHelper dùng chung
      emoji/EmojiCatalog.kt, Kaomoji.kt  # MỚI
      view/EmojiCellAdapter.kt, EmojiTabsView.kt, EmojiPanelView.kt, EmojiSearchBar.kt  # MỚI
      clipboard/ClipboardCapture.kt      # MỚI (thuần)
      ime/ClipboardWatcher.kt            # MỚI
      view/ClipboardPanelView.kt         # MỚI
      ime/ProjectBImeService.kt          # nối mọi thứ
    src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt     # pressCursorKey, performEdit
  app/src/main/kotlin/vn/projectb/app/SetupScreen.kt             # mục "Phím và cử chỉ", "Bộ nhớ tạm"
  app/src/main/kotlin/vn/projectb/app/SettingsLabels.kt          # MỚI: nhãn và làm tròn giá trị cài đặt
```

Phím trên trang chữ có bảng nhấn giữ theo một quy tắc: ô đầu tiên là số (hàng q–p) hoặc ký hiệu của trang ký hiệu cùng vị trí (hàng a–l, z–m), ô sau là các chữ có dấu tiếng Việt. Ô đầu tiên nằm ngay trên phím nên nhấn giữ rồi thả tay là ra số/ký hiệu đó; ký tự này cũng là chữ phụ vẽ ở góc phím.

---

### Task 1: Cài đặt mới (thời gian nhấn giữ, chữ phụ ở góc phím, bộ nhớ tạm)

**Files:**
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt` (thay toàn bộ)
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt` (thêm import, thay phần từ `private object Keys` tới hết file)
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt` (thêm hai test)

**Phụ thuộc:** không.

- [x] **Step 1: Viết test**

Thêm vào cuối lớp `SettingsRepositoryTest` (lớp đã có hàm `store()` tạo DataStore trong thư mục tạm):

```kotlin
    @Test
    fun keyAndClipboardSettingsDefaultAndPersist() = runTest {
        val repository = SettingsRepository(store())
        val defaults = repository.settings.first()
        assertEquals(400, defaults.longPressMs)
        assertTrue(defaults.showKeyHints)
        assertTrue(defaults.clipboardEnabled)
        assertEquals(50, defaults.clipboardMaxItems)
        assertEquals(60, defaults.clipboardExpiryMinutes)
        repository.update {
            it.copy(longPressMs = 300, showKeyHints = false, clipboardEnabled = false, clipboardMaxItems = 20, clipboardExpiryMinutes = 0)
        }
        assertEquals(
            KeyboardSettings(longPressMs = 300, showKeyHints = false, clipboardEnabled = false, clipboardMaxItems = 20, clipboardExpiryMinutes = 0),
            repository.settings.first(),
        )
    }

    @Test
    fun outOfRangeValuesAreClampedOnRead() = runTest {
        val repository = SettingsRepository(store())
        repository.update { it.copy(longPressMs = 5_000, clipboardMaxItems = 0, clipboardExpiryMinutes = -5) }
        val settings = repository.settings.first()
        assertEquals(KeyboardSettings.MAX_LONG_PRESS_MS, settings.longPressMs)
        assertEquals(1, settings.clipboardMaxItems)
        assertEquals(0, settings.clipboardExpiryMinutes)
        repository.update { it.copy(longPressMs = 10) }
        assertEquals(KeyboardSettings.MIN_LONG_PRESS_MS, repository.settings.first().longPressMs)
    }
```

Nếu file chưa import `assertTrue` thì thêm `import kotlin.test.assertTrue`.

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.SettingsRepositoryTest"`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'longPressMs'`.

- [x] **Step 3: `KeyboardSettings.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.data

import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod

data class KeyboardSettings(
    val vietnameseEnabled: Boolean = true,
    val inputMethod: InputMethod = InputMethod.TELEX,
    val newToneStyle: Boolean = false,
    val restoreInvalid: Boolean = true,
    val telexWAsU: Boolean = true,
    val telexBrackets: Boolean = false,
    val suggestionsEnabled: Boolean = true,
    val autocorrectEnabled: Boolean = true,
    val learningEnabled: Boolean = true,
    val shortcutsEnabled: Boolean = true,
    val longPressMs: Int = 400,
    val showKeyHints: Boolean = true,
    val clipboardEnabled: Boolean = true,
    val clipboardMaxItems: Int = 50,
    /** 0: không tự xoá. Mục đã ghim không bao giờ tự xoá. */
    val clipboardExpiryMinutes: Int = 60,
) {
    fun toEngineConfig() = EngineConfig(
        method = inputMethod,
        newToneStyle = newToneStyle,
        restoreInvalid = restoreInvalid,
        telexWAsU = telexWAsU,
        telexBrackets = telexBrackets,
    )

    companion object {
        const val MIN_LONG_PRESS_MS = 200
        const val MAX_LONG_PRESS_MS = 800

        /** Các lựa chọn app cài đặt đưa ra; giá trị khác (sửa tay file) vẫn được nhận nếu hợp lệ. */
        val CLIPBOARD_SIZES = listOf(20, 50, 100)
        val CLIPBOARD_EXPIRY_MINUTES = listOf(15, 60, 1_440, 0)
    }
}
```

- [x] **Step 4: `SettingsRepository.kt`**

Thêm import cạnh các import `booleanPreferencesKey`:

```kotlin
import androidx.datastore.preferences.core.intPreferencesKey
```

Thay phần từ `private object Keys` tới hết file bằng:

```kotlin
private object Keys {
    val VIETNAMESE = booleanPreferencesKey("vietnamese_enabled")
    val METHOD = stringPreferencesKey("input_method")
    val NEW_TONE_STYLE = booleanPreferencesKey("new_tone_style")
    val RESTORE_INVALID = booleanPreferencesKey("restore_invalid")
    val TELEX_W_AS_U = booleanPreferencesKey("telex_w_as_u")
    val TELEX_BRACKETS = booleanPreferencesKey("telex_brackets")
    val SUGGESTIONS = booleanPreferencesKey("suggestions_enabled")
    val AUTOCORRECT = booleanPreferencesKey("autocorrect_enabled")
    val LEARNING = booleanPreferencesKey("learning_enabled")
    val SHORTCUTS = booleanPreferencesKey("shortcuts_enabled")
    val LONG_PRESS_MS = intPreferencesKey("long_press_ms")
    val KEY_HINTS = booleanPreferencesKey("show_key_hints")
    val CLIPBOARD = booleanPreferencesKey("clipboard_enabled")
    val CLIPBOARD_MAX = intPreferencesKey("clipboard_max_items")
    val CLIPBOARD_EXPIRY = intPreferencesKey("clipboard_expiry_minutes")
}

// Giá trị ngoài khoảng (file sửa tay, phiên bản cũ) được kéo về khoảng hợp lệ khi đọc, không làm hỏng bàn phím.
private fun Preferences.toSettings(): KeyboardSettings {
    val defaults = KeyboardSettings()
    return KeyboardSettings(
        vietnameseEnabled = this[Keys.VIETNAMESE] ?: defaults.vietnameseEnabled,
        inputMethod = this[Keys.METHOD]?.let { name -> InputMethod.entries.firstOrNull { it.name == name } }
            ?: defaults.inputMethod,
        newToneStyle = this[Keys.NEW_TONE_STYLE] ?: defaults.newToneStyle,
        restoreInvalid = this[Keys.RESTORE_INVALID] ?: defaults.restoreInvalid,
        telexWAsU = this[Keys.TELEX_W_AS_U] ?: defaults.telexWAsU,
        telexBrackets = this[Keys.TELEX_BRACKETS] ?: defaults.telexBrackets,
        suggestionsEnabled = this[Keys.SUGGESTIONS] ?: defaults.suggestionsEnabled,
        autocorrectEnabled = this[Keys.AUTOCORRECT] ?: defaults.autocorrectEnabled,
        learningEnabled = this[Keys.LEARNING] ?: defaults.learningEnabled,
        shortcutsEnabled = this[Keys.SHORTCUTS] ?: defaults.shortcutsEnabled,
        longPressMs = (this[Keys.LONG_PRESS_MS] ?: defaults.longPressMs)
            .coerceIn(KeyboardSettings.MIN_LONG_PRESS_MS, KeyboardSettings.MAX_LONG_PRESS_MS),
        showKeyHints = this[Keys.KEY_HINTS] ?: defaults.showKeyHints,
        clipboardEnabled = this[Keys.CLIPBOARD] ?: defaults.clipboardEnabled,
        clipboardMaxItems = (this[Keys.CLIPBOARD_MAX] ?: defaults.clipboardMaxItems).coerceIn(1, MAX_CLIPBOARD_ITEMS),
        clipboardExpiryMinutes = (this[Keys.CLIPBOARD_EXPIRY] ?: defaults.clipboardExpiryMinutes).coerceAtLeast(0),
    )
}

private const val MAX_CLIPBOARD_ITEMS = 500

private fun MutablePreferences.write(settings: KeyboardSettings) {
    this[Keys.VIETNAMESE] = settings.vietnameseEnabled
    this[Keys.METHOD] = settings.inputMethod.name
    this[Keys.NEW_TONE_STYLE] = settings.newToneStyle
    this[Keys.RESTORE_INVALID] = settings.restoreInvalid
    this[Keys.TELEX_W_AS_U] = settings.telexWAsU
    this[Keys.TELEX_BRACKETS] = settings.telexBrackets
    this[Keys.SUGGESTIONS] = settings.suggestionsEnabled
    this[Keys.AUTOCORRECT] = settings.autocorrectEnabled
    this[Keys.LEARNING] = settings.learningEnabled
    this[Keys.SHORTCUTS] = settings.shortcutsEnabled
    this[Keys.LONG_PRESS_MS] = settings.longPressMs
    this[Keys.KEY_HINTS] = settings.showKeyHints
    this[Keys.CLIPBOARD] = settings.clipboardEnabled
    this[Keys.CLIPBOARD_MAX] = settings.clipboardMaxItems
    this[Keys.CLIPBOARD_EXPIRY] = settings.clipboardExpiryMinutes
}
```

- [x] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS, mọi test của `:core:data` (24 cũ + 2 mới).

- [x] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt
git commit -m "feat(data): cài đặt thời gian nhấn giữ, chữ phụ ở góc phím, bộ nhớ tạm

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 2: Room phiên bản 2 (emoji gần đây, màu da, bộ nhớ tạm)

**Files:**
- Modify: `android/gradle/libs.versions.toml` (thêm thư viện `androidx-room-testing`)
- Modify: `android/core/data/build.gradle.kts` (schema làm asset cho test, `testImplementation` room-testing)
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt` (thay toàn bộ)
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/EmojiDao.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ClipboardDao.kt`
- Create (KSP sinh ra khi build): `android/core/data/schemas/vn.projectb.data.KeyboardDatabase/2.json`
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/MigrationTest.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Thêm thư viện test migration**

Trong `android/gradle/libs.versions.toml`, mục `[libraries]`, ngay sau dòng `androidx-room-compiler`:

```toml
androidx-room-testing = { group = "androidx.room", name = "room-testing", version.ref = "room" }
```

Trong `android/core/data/build.gradle.kts`, trong khối `android { ... }` thêm (sau `testOptions`):

```kotlin
    // MigrationTestHelper đọc schema đã xuất (schemas/<lớp CSDL>/<phiên bản>.json) như asset của test.
    sourceSets {
        getByName("test").assets.srcDir("$projectDir/schemas")
    }
```

và trong `dependencies` thêm:

```kotlin
    testImplementation(libs.androidx.room.testing)
```

- [x] **Step 2: Viết test migration**

`android/core/data/src/test/kotlin/vn/projectb/data/MigrationTest.kt`:

```kotlin
package vn.projectb.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KeyboardDatabase::class.java)

    @Test
    fun migrate1To2KeepsData() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO learned_unigram(word, uses) VALUES('xin', 3)")
            db.execSQL("INSERT INTO learned_bigram(prev, word, uses) VALUES('xin', 'chào', 2)")
            db.execSQL("INSERT INTO personal_word(word, blocked) VALUES('zalo', 0)")
            db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES('ko', 'không')")
        }
        val db = helper.runMigrationsAndValidate(DB, 2, true)
        db.query("SELECT uses FROM learned_unigram WHERE word = 'xin'").use {
            assertTrue(it.moveToFirst())
            assertEquals(3, it.getInt(0))
        }
        db.query("SELECT uses FROM learned_bigram WHERE prev = 'xin' AND word = 'chào'").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        db.query("SELECT expansion FROM shortcut WHERE abbreviation = 'ko'").use {
            assertTrue(it.moveToFirst())
            assertEquals("không", it.getString(0))
        }
        for (table in listOf("recent_emoji", "emoji_tone", "clipboard_item")) {
            db.query("SELECT COUNT(*) FROM $table").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0), table)
            }
        }
        db.close()
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
```

- [x] **Step 3: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.MigrationTest"`
Expected: FAIL. `runMigrationsAndValidate` báo không tìm thấy schema phiên bản 2 (`Cannot find the schema file in the assets folder`) hoặc thiếu migration từ 1 lên 2.

- [x] **Step 4: `EmojiDao.kt`**

```kotlin
package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EmojiDao {
    @Query("SELECT emoji FROM recent_emoji ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRecent(row: RecentEmoji)

    @Query("DELETE FROM recent_emoji WHERE emoji NOT IN (SELECT emoji FROM recent_emoji ORDER BY usedAt DESC LIMIT :keep)")
    suspend fun trimRecent(keep: Int)

    @Query("SELECT * FROM emoji_tone")
    fun observeTones(): Flow<List<EmojiTone>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTone(row: EmojiTone)
}
```

- [x] **Step 5: `ClipboardDao.kt`**

```kotlin
package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_item ORDER BY pinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<ClipboardItem>>

    /** Chép lại chữ đã có: đưa lên đầu. Trả về số dòng đã sửa (0 nếu chưa có). */
    @Query("UPDATE clipboard_item SET createdAt = :now WHERE text = :text")
    suspend fun touch(text: String, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: ClipboardItem): Long

    @Query("UPDATE clipboard_item SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM clipboard_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM clipboard_item WHERE pinned = 0")
    suspend fun clearUnpinned()

    @Query("DELETE FROM clipboard_item WHERE pinned = 0 AND createdAt < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query(
        "DELETE FROM clipboard_item WHERE pinned = 0 AND id NOT IN " +
            "(SELECT id FROM clipboard_item WHERE pinned = 0 ORDER BY createdAt DESC LIMIT :keep)",
    )
    suspend fun trimUnpinned(keep: Int)
}
```

- [x] **Step 6: `KeyboardDatabase.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.projectb.suggest.ShortcutExpander

@Entity(tableName = "learned_unigram")
data class LearnedUnigram(@PrimaryKey val word: String, val uses: Int)

// Chỉ mục theo word: DELETE ... OR word = :word và cắt dữ liệu không phải quét cả bảng (khoá chính bắt đầu bằng prev).
@Entity(tableName = "learned_bigram", primaryKeys = ["prev", "word"], indices = [Index("word")])
data class LearnedBigram(val prev: String, val word: String, val uses: Int)

/** [blocked] = true: người dùng đã bỏ từ này, không gợi ý nữa. */
@Entity(tableName = "personal_word")
data class PersonalWord(@PrimaryKey val word: String, val blocked: Boolean)

@Entity(tableName = "shortcut")
data class ShortcutEntity(@PrimaryKey val abbreviation: String, val expansion: String)

/** [emoji] là đúng chuỗi đã chèn (kể cả màu da). */
@Entity(tableName = "recent_emoji")
data class RecentEmoji(@PrimaryKey val emoji: String, val usedAt: Long)

/** Màu da người dùng chọn lần gần nhất cho emoji [base]. */
@Entity(tableName = "emoji_tone")
data class EmojiTone(@PrimaryKey val base: String, val toned: String)

// text là duy nhất: chép lại cùng chữ chỉ đưa mục cũ lên đầu, không thêm bản trùng.
@Entity(tableName = "clipboard_item", indices = [Index(value = ["text"], unique = true)])
data class ClipboardItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val pinned: Boolean,
    val createdAt: Long,
)

@Database(
    entities = [
        LearnedUnigram::class, LearnedBigram::class, PersonalWord::class, ShortcutEntity::class,
        RecentEmoji::class, EmojiTone::class, ClipboardItem::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learning(): LearningDao

    abstract fun shortcuts(): ShortcutDao

    abstract fun emoji(): EmojiDao

    abstract fun clipboard(): ClipboardDao

    companion object {
        /** Lần đầu tạo CSDL thì chép danh sách gõ tắt mặc định; từ đó người dùng sửa, xoá tuỳ ý. */
        val seedDefaults = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                ShortcutExpander.DEFAULTS.forEach { (abbreviation, expansion) ->
                    db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES(?, ?)", arrayOf(abbreviation, expansion))
                }
            }
        }
    }
}
```

- [x] **Step 7: Build để KSP sinh schema 2, chạy test**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS, mọi test của `:core:data` (cả `SeedOnceTest`: callback `onCreate` chỉ chạy khi tạo mới CSDL, không chạy khi nâng cấp). File `android/core/data/schemas/vn.projectb.data.KeyboardDatabase/2.json` xuất hiện.

Nếu `MigrationTest` báo lỗi khởi tạo `MigrationTestHelper` dưới Robolectric (ví dụ không lấy được `Instrumentation`), kiểm tra `androidx.test:core` vẫn có trong `testImplementation` (nó kéo theo `androidx.test:monitor` chứa `InstrumentationRegistry`); đừng chuyển test sang `androidTest`.

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/gradle/libs.versions.toml android/core/data/build.gradle.kts android/core/data/src/main/kotlin/vn/projectb/data/KeyboardDatabase.kt android/core/data/src/main/kotlin/vn/projectb/data/EmojiDao.kt android/core/data/src/main/kotlin/vn/projectb/data/ClipboardDao.kt android/core/data/schemas/vn.projectb.data.KeyboardDatabase/2.json android/core/data/src/test/kotlin/vn/projectb/data/MigrationTest.kt
git commit -m "feat(data): Room v2 thêm bảng emoji gần đây, màu da, bộ nhớ tạm (tự nâng cấp từ v1)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 3: Kho bộ nhớ tạm và emoji (`ClipboardPolicy`, `ClipboardRepository`, `EmojiRepository`, `UserData`)

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ClipboardPolicy.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/ClipboardRepository.kt`
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/EmojiRepository.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/UserData.kt` (thay toàn bộ)
- Test: `android/core/data/src/test/kotlin/vn/projectb/data/ClipboardPolicyTest.kt`, `ClipboardRepositoryTest.kt`, `EmojiRepositoryTest.kt`

**Phụ thuộc:** Task 2 (bảng và DAO). Task 1 không bắt buộc: `ClipboardPolicy.from` dùng `KeyboardSettings.clipboardMaxItems`/`clipboardExpiryMinutes` của Task 1, nên nếu chạy trước Task 1 thì Task 1 phải commit trước khi build task này.

- [x] **Step 1: Viết test**

`ClipboardPolicyTest.kt` (JVM thuần, không cần Robolectric):

```kotlin
package vn.projectb.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClipboardPolicyTest {
    private fun item(id: Long, createdAt: Long, pinned: Boolean = false) = ClipboardItem(id, "t$id", pinned, createdAt)

    @Test
    fun pinnedFirstThenNewestUnexpiredUpToLimit() {
        val policy = ClipboardPolicy(maxItems = 2, expiryMinutes = 60)
        val now = 10 * HOUR
        val items = listOf(
            item(1, now - 2 * HOUR),
            item(2, now - 1_000),
            item(3, now - 2_000),
            item(4, now - 3_000),
            item(5, now - 5 * HOUR, pinned = true),
        )
        assertEquals(listOf(5L, 2L, 3L), policy.visible(items, now).map { it.id })
    }

    @Test
    fun zeroExpiryKeepsItemsForever() {
        val policy = ClipboardPolicy(maxItems = 50, expiryMinutes = 0)
        assertNull(policy.expiryMs)
        assertFalse(policy.isExpired(item(1, 0), 1_000 * HOUR))
    }

    @Test
    fun itemExpiresExactlyAtItsLifetime() {
        val policy = ClipboardPolicy(maxItems = 50, expiryMinutes = 60)
        assertFalse(policy.isExpired(item(1, 0), HOUR - 1))
        assertTrue(policy.isExpired(item(1, 0), HOUR))
        assertFalse(policy.isExpired(item(1, 0, pinned = true), 100 * HOUR))
    }

    @Test
    fun fromSettings() {
        val settings = KeyboardSettings(clipboardMaxItems = 20, clipboardExpiryMinutes = 15)
        assertEquals(ClipboardPolicy(20, 15), ClipboardPolicy.from(settings))
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
```

`ClipboardRepositoryTest.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
class ClipboardRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private var now = 1_000_000L
    private val policy = ClipboardPolicy(maxItems = 2, expiryMinutes = 60)

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    private fun repository() = ClipboardRepository(db.clipboard()) { now }

    private suspend fun ClipboardRepository.texts() = items(policy).first().map { it.text }

    @Test
    fun newestFirstAndCopyingAgainMovesToTop() = runTest {
        val repository = repository()
        repository.add("một", policy)
        now += 1
        repository.add("hai", policy)
        now += 1
        repository.add("một", policy)
        assertEquals(listOf("một", "hai"), repository.texts())
    }

    @Test
    fun trimsUnpinnedButKeepsPinned() = runTest {
        val repository = repository()
        repository.add("a", policy)
        repository.setPinned(repository.items(policy).first().single().id, true)
        for (text in listOf("b", "c", "d")) {
            now += 1
            repository.add(text, policy)
        }
        assertEquals(listOf("a", "d", "c"), repository.texts())
        assertEquals(3, db.clipboard().observeAll().first().size)
    }

    @Test
    fun expiredItemsHideAndAreDeletedOnNextAdd() = runTest {
        val repository = repository()
        repository.add("cũ", policy)
        now += 61 * MINUTE
        assertEquals(emptyList(), repository.texts())
        repository.add("mới", policy)
        assertEquals(listOf("mới"), db.clipboard().observeAll().first().map { it.text })
    }

    @Test
    fun rejectsBlankAndOverlongText() = runTest {
        val repository = repository()
        assertFalse(repository.add("  \n ", policy))
        assertFalse(repository.add("x".repeat(ClipboardRepository.MAX_TEXT_LENGTH + 1), policy))
        assertTrue(repository.add("x".repeat(ClipboardRepository.MAX_TEXT_LENGTH), policy))
        assertEquals(1, repository.texts().size)
    }

    @Test
    fun deleteAndClearUnpinned() = runTest {
        val repository = repository()
        repository.add("giữ", policy)
        val kept = repository.items(policy).first().single().id
        repository.setPinned(kept, true)
        now += 1
        repository.add("bỏ", policy)
        now += 1
        repository.add("xoá", policy)
        repository.delete(repository.items(policy).first().first { it.text == "xoá" }.id)
        assertEquals(listOf("giữ", "bỏ"), repository.texts())
        repository.clearUnpinned()
        assertEquals(listOf("giữ"), repository.texts())
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
```

`EmojiRepositoryTest.kt`:

```kotlin
package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private var now = 1_000L

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun recentIsNewestFirstAndCapped() = runTest {
        val repository = EmojiRepository(db.emoji()) { now }
        val total = EmojiRepository.MAX_RECENT + 3
        for (i in 0 until total) {
            repository.recordUse("e$i")
            now += 1
        }
        val recent = repository.recent.first()
        assertEquals(EmojiRepository.MAX_RECENT, recent.size)
        assertEquals("e${total - 1}", recent.first())
        repository.recordUse("e10")
        assertEquals("e10", repository.recent.first().first())
    }

    @Test
    fun remembersLastToneChosen() = runTest {
        val repository = EmojiRepository(db.emoji()) { now }
        repository.setTone("👍", "👍🏽")
        repository.setTone("👍", "👍🏿")
        repository.setTone("👋", "👋🏻")
        assertEquals(mapOf("👍" to "👍🏿", "👋" to "👋🏻"), repository.tones.first())
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:data:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'ClipboardPolicy'`, `'ClipboardRepository'`, `'EmojiRepository'`.

- [x] **Step 3: `ClipboardPolicy.kt`**

```kotlin
package vn.projectb.data

/**
 * Giới hạn của bộ nhớ tạm. [maxItems] chỉ tính mục chưa ghim; mục đã ghim không tính vào giới hạn và không bao giờ
 * hết hạn. [expiryMinutes] = 0: không tự xoá.
 */
data class ClipboardPolicy(val maxItems: Int, val expiryMinutes: Int) {
    val expiryMs: Long? get() = if (expiryMinutes <= 0) null else expiryMinutes * 60_000L

    fun isExpired(item: ClipboardItem, now: Long): Boolean {
        val lifetime = expiryMs ?: return false
        return !item.pinned && now - item.createdAt >= lifetime
    }

    /**
     * Những mục hiện cho người dùng: mục đã ghim trước, rồi mục chưa ghim còn hạn, mới nhất trước. Lọc cả ở đây vì
     * CSDL chỉ xoá mục hết hạn khi có mục mới: bảng mở sau một giờ không được hiện chữ đã hết hạn.
     */
    fun visible(items: List<ClipboardItem>, now: Long): List<ClipboardItem> {
        val pinned = items.filter { it.pinned }.sortedByDescending { it.createdAt }
        val recent = items.filter { !it.pinned && !isExpired(it, now) }.sortedByDescending { it.createdAt }.take(maxItems)
        return pinned + recent
    }

    companion object {
        fun from(settings: KeyboardSettings) = ClipboardPolicy(settings.clipboardMaxItems, settings.clipboardExpiryMinutes)
    }
}
```

- [x] **Step 4: `ClipboardRepository.kt`**

```kotlin
package vn.projectb.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Bộ nhớ tạm của bàn phím. Chỉ dùng sau khi máy đã mở khoá (CSDL nằm ở vùng credential-protected, xem [UserData]). */
class ClipboardRepository(private val dao: ClipboardDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun items(policy: ClipboardPolicy): Flow<List<ClipboardItem>> = dao.observeAll().map { policy.visible(it, clock()) }

    /**
     * Lưu chữ vừa chép; chép lại chữ đã có thì đưa nó lên đầu. Chữ trắng hoặc dài quá [MAX_TEXT_LENGTH] bị bỏ qua (trả
     * `false`): chữ dài thường là cả tài liệu, giữ lại vừa tốn chỗ vừa dễ lộ.
     */
    suspend fun add(text: String, policy: ClipboardPolicy): Boolean {
        if (text.isBlank() || text.length > MAX_TEXT_LENGTH) return false
        val now = clock()
        // Chỉ một nơi ghi (luồng của bàn phím) nên không cần transaction giữa touch và insert.
        if (dao.touch(text, now) == 0) dao.insert(ClipboardItem(text = text, pinned = false, createdAt = now))
        prune(policy)
        return true
    }

    suspend fun prune(policy: ClipboardPolicy) {
        policy.expiryMs?.let { dao.deleteOlderThan(clock() - it) }
        dao.trimUnpinned(policy.maxItems)
    }

    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun clearUnpinned() = dao.clearUnpinned()

    companion object {
        const val MAX_TEXT_LENGTH = 5_000
    }
}
```

- [x] **Step 5: `EmojiRepository.kt`**

```kotlin
package vn.projectb.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class EmojiRepository(private val dao: EmojiDao, private val clock: () -> Long = System::currentTimeMillis) {
    /** Emoji vừa dùng, mới nhất trước, đúng chuỗi đã chèn (kể cả màu da). */
    val recent: Flow<List<String>> = dao.observeRecent(MAX_RECENT)

    /** Emoji gốc → bản có màu da chọn lần gần nhất. */
    val tones: Flow<Map<String, String>> = dao.observeTones().map { rows -> rows.associate { it.base to it.toned } }

    suspend fun recordUse(emoji: String) {
        dao.putRecent(RecentEmoji(emoji, clock()))
        dao.trimRecent(MAX_RECENT)
    }

    suspend fun setTone(base: String, toned: String) {
        dao.putTone(EmojiTone(base, toned))
    }

    companion object {
        const val MAX_RECENT = 32
    }
}
```

- [x] **Step 6: `UserData.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.data

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * Dữ liệu riêng của người dùng: từ đã học, gõ tắt, emoji gần đây, bộ nhớ tạm. Một instance cho cả tiến trình (IME và
 * app cài đặt chạy chung). CSDL nằm ở vùng credential-protected mặc định: chỉ gọi [get] khi
 * `UserManager.isUserUnlocked`, lúc Direct Boot file chưa mở được.
 */
class UserData private constructor(
    val userStore: RoomUserStore,
    val shortcuts: ShortcutRepository,
    val clipboard: ClipboardRepository,
    val emoji: EmojiRepository,
) {
    companion object {
        private const val TAG = "UserData"

        @Volatile
        private var instance: UserData? = null

        fun get(context: Context): UserData = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun create(context: Context): UserData {
            val db = Room.databaseBuilder(context, KeyboardDatabase::class.java, "keyboard_user.db")
                .addCallback(KeyboardDatabase.seedDefaults)
                .build()
            // Lỗi ghi (đầy bộ nhớ...) chỉ được ghi log: để lọt ra là sập bàn phím.
            val scope = CoroutineScope(
                SupervisorJob() + CoroutineExceptionHandler { _, e -> Log.e(TAG, "Không ghi được dữ liệu học", e) },
            )
            val writer = Dispatchers.IO.limitedParallelism(1)
            // load() nạp ảnh chụp vào bộ nhớ đệm không khoá: gọi từ luồng khác thì ném lỗi, load() trả false, không nạp.
            val store = RoomUserStore(db.learning(), scope, writer) {
                check(Looper.myLooper() == Looper.getMainLooper()) { "RoomUserStore.load() phải gọi từ luồng chính" }
            }
            return UserData(store, ShortcutRepository(db.shortcuts()), ClipboardRepository(db.clipboard()), EmojiRepository(db.emoji()))
        }
    }
}
```

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS, mọi test của `:core:data`.

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/core/data/src/main/kotlin/vn/projectb/data/ClipboardPolicy.kt android/core/data/src/main/kotlin/vn/projectb/data/ClipboardRepository.kt android/core/data/src/main/kotlin/vn/projectb/data/EmojiRepository.kt android/core/data/src/main/kotlin/vn/projectb/data/UserData.kt android/core/data/src/test/kotlin/vn/projectb/data/ClipboardPolicyTest.kt android/core/data/src/test/kotlin/vn/projectb/data/ClipboardRepositoryTest.kt android/core/data/src/test/kotlin/vn/projectb/data/EmojiRepositoryTest.kt
git commit -m "feat(data): kho bộ nhớ tạm (giới hạn, hạn dùng, ghim) và emoji gần đây, màu da

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 4: Định kỳ cắt bớt dữ liệu học trong bộ nhớ

M2a chỉ cắt dữ liệu học lúc nạp. Người gõ nhiều mà ít khi tắt tiến trình bàn phím thì bộ nhớ đệm và CSDL cứ lớn dần. Task này cắt cả hai sau mỗi [TRIM_EVERY] lần học từ.

**Files:**
- Modify: `android/core/suggest/src/main/kotlin/vn/projectb/suggest/InMemoryUserStore.kt` (thêm hàm `trim`)
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/RoomUserStore.kt` (tham số `trimEvery`, đếm lần học, gọi cắt)
- Test: `android/core/suggest/src/test/kotlin/vn/projectb/suggest/InMemoryUserStoreTest.kt` (thêm ba test), `android/core/data/src/test/kotlin/vn/projectb/data/RoomUserStoreTest.kt` (thêm một test)

**Phụ thuộc:** không.

- [x] **Step 1: Viết test**

Thêm vào cuối lớp `InMemoryUserStoreTest` (thêm `import kotlin.test.assertFalse`, `import kotlin.test.assertTrue` nếu chưa có):

```kotlin
    @Test
    fun trimKeepsMostUsedWordsAndPersonalWords() {
        val store = InMemoryUserStore()
        repeat(3) { store.record(null, "một") }
        repeat(2) { store.record(null, "hai") }
        store.record(null, "ba")
        store.addPersonal("zalo")
        store.record(null, "zalo")
        assertTrue(store.trim(maxUnigrams = 2, maxBigrams = 10))
        assertEquals(3, store.unigramCount("một"))
        assertEquals(2, store.unigramCount("hai"))
        assertEquals(0, store.unigramCount("ba"))
        assertEquals(1, store.unigramCount("zalo"))
    }

    @Test
    fun trimKeepsMostUsedPairs() {
        val store = InMemoryUserStore()
        repeat(3) { store.record("xin", "chào") }
        repeat(2) { store.record("cảm", "ơn") }
        store.record("tạm", "biệt")
        assertTrue(store.trim(maxUnigrams = 100, maxBigrams = 2))
        assertEquals(3, store.bigramCount("xin", "chào"))
        assertEquals(2, store.bigramCount("cảm", "ơn"))
        assertEquals(0, store.bigramCount("tạm", "biệt"))
    }

    @Test
    fun trimUnderLimitChangesNothing() {
        val store = InMemoryUserStore()
        store.record("xin", "chào")
        val revision = store.revision
        assertFalse(store.trim(maxUnigrams = 10, maxBigrams = 10))
        assertEquals(revision, store.revision)
    }
```

Thêm vào cuối lớp `RoomUserStoreTest`:

```kotlin
    @Test
    fun trimsLearnedDataEveryFewRecords() = runTest {
        val store = RoomUserStore(
            db.learning(),
            CoroutineScope(Dispatchers.Unconfined),
            Dispatchers.Unconfined,
            maxUnigrams = 2,
            maxBigrams = 100,
            trimEvery = 6,
        )
        store.load()
        repeat(3) { store.record(null, "một") }
        repeat(2) { store.record(null, "hai") }
        // Trước lần học thứ 6 chưa cắt: CSDL vẫn đủ 2 từ.
        assertEquals(2, db.learning().unigramCount())
        store.record(null, "ba")
        assertEquals(0, store.unigramCount("ba"))
        assertEquals(2, store.unigramCount("hai"))
        assertEquals(2, db.learning().unigramCount())
    }
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :core:suggest:test :core:data:testDebugUnitTest`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'trim'` và `No parameter with name 'trimEvery'`.

- [x] **Step 3: `InMemoryUserStore.trim`**

Thêm vào `InMemoryUserStore`, ngay sau hàm `clearLearned()`:

```kotlin
    /**
     * Cắt về tối đa [maxUnigrams] từ và [maxBigrams] cặp, giữ dòng đếm nhiều nhất; từ cá nhân và cặp chứa chúng luôn
     * được giữ, như `LearningDao.prune`. Hoà điểm thì dòng nào được giữ có thể khác CSDL (CSDL xét rowid): chênh lệch
     * nhỏ đó hết ở lần nạp sau. Trả về true nếu có cắt.
     */
    fun trim(maxUnigrams: Int, maxBigrams: Int): Boolean {
        var trimmed = false
        if (unigrams.size > maxUnigrams) {
            val keep = unigrams.entries.sortedByDescending { it.value }.take(maxUnigrams).mapTo(HashSet()) { it.key }
            trimmed = unigrams.keys.retainAll { it in keep || it in personal }
        }
        if (bigrams.values.sumOf { it.size } > maxBigrams) {
            val keep = bigrams.flatMap { (prev, row) -> row.map { (word, count) -> Triple(prev, word, count) } }
                .sortedByDescending { it.third }
                .take(maxBigrams)
                .mapTo(HashSet()) { it.first to it.second }
            val rows = bigrams.entries.iterator()
            while (rows.hasNext()) {
                val (prev, row) = rows.next()
                row.keys.retainAll { (prev to it) in keep || prev in personal || it in personal }
                if (row.isEmpty()) rows.remove()
            }
            trimmed = true
        }
        if (trimmed) changes++
        return trimmed
    }
```

- [x] **Step 4: `RoomUserStore`**

Trong constructor, thêm tham số `trimEvery` ngay trước `checkThread` (giữ `checkThread` cuối cùng vì `UserData` truyền nó dạng lambda cuối):

```kotlin
    private val maxBigrams: Int = MAX_BIGRAMS,
    /** Cắt bộ nhớ đệm và CSDL sau mỗi chừng này lần học từ, để cả hai không lớn mãi khi tiến trình sống lâu. */
    private val trimEvery: Int = TRIM_EVERY,
```

Thêm trường cạnh `replay`:

```kotlin
    private var recordsSinceTrim = 0
```

Thay hàm `record`:

```kotlin
    override fun record(prev: String?, word: String) {
        cache.record(prev, word)
        replay?.add { it.record(prev, word) }
        write { dao.record(prev?.let(::norm), norm(word)) }
        if (++recordsSinceTrim >= trimEvery) {
            recordsSinceTrim = 0
            trim()
        }
    }

    private fun trim() {
        cache.trim(maxUnigrams, maxBigrams)
        replay?.add { it.trim(maxUnigrams, maxBigrams) }
        // prune đếm trước rồi mới xoá, nên lần gọi khi chưa vượt trần gần như không tốn gì.
        write { dao.prune(maxUnigrams, maxBigrams) }
    }
```

Trong `companion object` thêm:

```kotlin
        const val TRIM_EVERY = 200
```

- [x] **Step 5: Chạy test, xác nhận pass**

Run: `GW :core:suggest:test :core:data:testDebugUnitTest`
Expected: PASS.

- [x] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/core/suggest/src/main/kotlin/vn/projectb/suggest/InMemoryUserStore.kt android/core/data/src/main/kotlin/vn/projectb/data/RoomUserStore.kt android/core/suggest/src/test/kotlin/vn/projectb/suggest/InMemoryUserStoreTest.kt android/core/data/src/test/kotlin/vn/projectb/data/RoomUserStoreTest.kt
git commit -m "feat(data): cắt bớt dữ liệu học định kỳ, không chỉ lúc nạp

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 5: Bố cục có bảng nhấn giữ, mã phím sửa văn bản

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutSpec.kt` (thay `KeyCode` và `KeySpec`)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt` (thêm `edit`)
- Modify: `android/keyboard/src/main/assets/layouts/qwerty.json`, `qwerty_number_row.json`, `symbols.json` (thay toàn bộ)
- Create: `android/keyboard/src/main/assets/layouts/edit.json`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt` (chỉ hàm `labelFor`)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (chỉ `handleKey`)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/LayoutSpecTest.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Viết test**

Trong `LayoutSpecTest.kt`, sửa tập tên file mong đợi trong `everyBundledLayoutIsTenUnitsWide` thành:

```kotlin
            setOf("qwerty", "qwerty_number_row", "symbols", "symbols_shift", "edit"),
```

và thêm vào cuối lớp:

```kotlin
    @Test
    fun parsesPopupAndDerivesHint() {
        val layout = LayoutParser.parse(
            """{"rows":[{"keys":[{"label":"q","popup":["1"]},{"label":"d","popup":["đ"]},{"label":"w"}]}]}""",
        )
        val (q, d, w) = layout.rows.single().keys
        assertEquals(listOf("1"), q.popup)
        assertEquals("1", q.hint)
        assertEquals(listOf("đ"), d.popup)
        assertEquals(null, d.hint)
        assertEquals(emptyList(), w.popup)
        assertEquals(null, w.hint)
    }

    @Test
    fun vowelsOfferEveryVietnameseLetter() {
        val expected = mapOf(
            "a" to "àáảãạăằắẳẵặâầấẩẫậ",
            "e" to "èéẻẽẹêềếểễệ",
            "i" to "ìíỉĩị",
            "o" to "òóỏõọôồốổỗộơờớởỡợ",
            "u" to "ùúủũụưừứửữự",
            "y" to "ỳýỷỹỵ",
            "d" to "đ",
        )
        for (name in listOf("qwerty", "qwerty_number_row")) {
            val keys = load(name).rows.flatMap { it.keys }.associateBy { it.label }
            for ((label, letters) in expected) {
                val popup = keys.getValue(label).popup
                assertEquals(letters.map { it.toString() }, popup.filter { it.first().isLetter() }, "$name/$label")
            }
        }
    }

    @Test
    fun alphabetPopupsStartWithSymbolAtSamePositionOnSymbolsPage() {
        val qwerty = load("qwerty").rows
        val symbols = load("symbols").rows
        assertEquals(symbols[0].keys.map { it.label }, qwerty[0].keys.map { it.popup.first() })
        assertEquals(symbols[1].keys.take(9).map { it.label }, qwerty[1].keys.map { it.popup.first() })
        // Hàng z–m: bỏ phím shift/xoá ở hai đầu, so với hàng ký hiệu cùng chỗ (bỏ symbols_shift/xoá).
        assertEquals(symbols[2].keys.drop(1).dropLast(1).map { it.label }, qwerty[2].keys.drop(1).dropLast(1).map { it.popup.first() })
    }

    @Test
    fun popupsHaveNoBlankOrDuplicateEntries() {
        val files = File("src/main/assets/layouts").listFiles { f -> f.extension == "json" }.orEmpty()
        for (file in files) {
            for (key in LayoutParser.parse(file.readText()).rows.flatMap { it.keys }) {
                assertTrue(key.popup.none { it.isBlank() }, "${file.name}/${key.label}")
                assertEquals(key.popup.size, key.popup.toSet().size, "${file.name}/${key.label}")
            }
        }
    }

    @Test
    fun onlyBackspaceAndArrowsRepeat() {
        val repeating = KeyCode.entries.filter { it.repeats }.toSet()
        assertEquals(setOf(KeyCode.BACKSPACE, KeyCode.LEFT, KeyCode.RIGHT, KeyCode.UP, KeyCode.DOWN), repeating)
    }

    private fun load(name: String) = LayoutParser.parse(File("src/main/assets/layouts/$name.json").readText())
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.LayoutSpecTest"`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'popup'`, `'hint'`, `'repeats'`, `'LEFT'`.

- [x] **Step 3: `LayoutSpec.kt` — thay `enum class KeyCode` và `data class KeySpec`**

```kotlin
@Serializable
enum class KeyCode {
    @SerialName("char") CHAR,
    @SerialName("shift") SHIFT,
    @SerialName("backspace") BACKSPACE,
    @SerialName("enter") ENTER,
    @SerialName("space") SPACE,
    @SerialName("symbols") SYMBOLS,
    @SerialName("symbols_shift") SYMBOLS_SHIFT,
    @SerialName("alphabet") ALPHABET,
    @SerialName("language") LANGUAGE,

    // Trang sửa văn bản.
    @SerialName("left") LEFT,
    @SerialName("right") RIGHT,
    @SerialName("up") UP,
    @SerialName("down") DOWN,
    @SerialName("home") HOME,
    @SerialName("end") END,
    @SerialName("select") SELECT,
    @SerialName("select_all") SELECT_ALL,
    @SerialName("copy") COPY,
    @SerialName("cut") CUT,
    @SerialName("paste") PASTE,
    ;

    /** Giữ phím thì lặp lại thay vì nhấn giữ. */
    val repeats: Boolean get() = this == BACKSPACE || this == LEFT || this == RIGHT || this == UP || this == DOWN
}

@Serializable
data class KeySpec(
    val label: String? = null,
    val code: KeyCode = KeyCode.CHAR,
    val width: Float = 1f,
    /** Ký tự trong bảng nhấn giữ; ô đầu tiên nằm ngay trên phím nên nhấn giữ rồi thả là ra nó. */
    val popup: List<String> = emptyList(),
) {
    /** Chữ phụ vẽ ở góc phím: ô đầu của bảng nhấn giữ khi nó là số hay ký hiệu (chữ có dấu thì quá rối mắt). */
    val hint: String? get() = popup.firstOrNull()?.takeUnless { it.first().isLetter() }
}
```

- [x] **Step 4: `LayoutRepository.kt` — thêm sau dòng `symbolsShift`**

```kotlin
    val edit: LayoutSpec by lazy { load("edit") }
```

- [x] **Step 5: Bố cục JSON**

`qwerty.json` (thay toàn bộ):

```json
{
  "rows": [
    { "keys": [
      {"label":"q","popup":["1"]},
      {"label":"w","popup":["2"]},
      {"label":"e","popup":["3","è","é","ẻ","ẽ","ẹ","ê","ề","ế","ể","ễ","ệ"]},
      {"label":"r","popup":["4"]},
      {"label":"t","popup":["5"]},
      {"label":"y","popup":["6","ỳ","ý","ỷ","ỹ","ỵ"]},
      {"label":"u","popup":["7","ù","ú","ủ","ũ","ụ","ư","ừ","ứ","ử","ữ","ự"]},
      {"label":"i","popup":["8","ì","í","ỉ","ĩ","ị"]},
      {"label":"o","popup":["9","ò","ó","ỏ","õ","ọ","ô","ồ","ố","ổ","ỗ","ộ","ơ","ờ","ớ","ở","ỡ","ợ"]},
      {"label":"p","popup":["0"]}
    ] },
    { "indent": 0.5, "keys": [
      {"label":"a","popup":["@","à","á","ả","ã","ạ","ă","ằ","ắ","ẳ","ẵ","ặ","â","ầ","ấ","ẩ","ẫ","ậ"]},
      {"label":"s","popup":["#"]},
      {"label":"d","popup":["₫","đ"]},
      {"label":"f","popup":["_"]},
      {"label":"g","popup":["&"]},
      {"label":"h","popup":["-"]},
      {"label":"j","popup":["+"]},
      {"label":"k","popup":["("]},
      {"label":"l","popup":[")"]}
    ] },
    { "keys": [
      {"code":"shift","width":1.5},
      {"label":"z","popup":["*"]},
      {"label":"x","popup":["\""]},
      {"label":"c","popup":["'"]},
      {"label":"v","popup":[":"]},
      {"label":"b","popup":[";"]},
      {"label":"n","popup":["!"]},
      {"label":"m","popup":["?"]},
      {"code":"backspace","width":1.5}
    ] },
    { "keys": [
      {"code":"symbols","width":1.5},
      {"code":"language"},
      {"label":",","popup":["!","?",";",":"]},
      {"code":"space","width":4},
      {"label":".","popup":["…","?","!",":"]},
      {"code":"enter","width":1.5}
    ] }
  ]
}
```

`qwerty_number_row.json` (thay toàn bộ; đã có hàng số nên nguyên âm chỉ có chữ có dấu):

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"label":"4"},{"label":"5"},{"label":"6"},{"label":"7"},{"label":"8"},{"label":"9"},{"label":"0"} ] },
    { "keys": [
      {"label":"q"},
      {"label":"w"},
      {"label":"e","popup":["è","é","ẻ","ẽ","ẹ","ê","ề","ế","ể","ễ","ệ"]},
      {"label":"r"},
      {"label":"t"},
      {"label":"y","popup":["ỳ","ý","ỷ","ỹ","ỵ"]},
      {"label":"u","popup":["ù","ú","ủ","ũ","ụ","ư","ừ","ứ","ử","ữ","ự"]},
      {"label":"i","popup":["ì","í","ỉ","ĩ","ị"]},
      {"label":"o","popup":["ò","ó","ỏ","õ","ọ","ô","ồ","ố","ổ","ỗ","ộ","ơ","ờ","ớ","ở","ỡ","ợ"]},
      {"label":"p"}
    ] },
    { "indent": 0.5, "keys": [
      {"label":"a","popup":["@","à","á","ả","ã","ạ","ă","ằ","ắ","ẳ","ẵ","ặ","â","ầ","ấ","ẩ","ẫ","ậ"]},
      {"label":"s","popup":["#"]},
      {"label":"d","popup":["₫","đ"]},
      {"label":"f","popup":["_"]},
      {"label":"g","popup":["&"]},
      {"label":"h","popup":["-"]},
      {"label":"j","popup":["+"]},
      {"label":"k","popup":["("]},
      {"label":"l","popup":[")"]}
    ] },
    { "keys": [
      {"code":"shift","width":1.5},
      {"label":"z","popup":["*"]},
      {"label":"x","popup":["\""]},
      {"label":"c","popup":["'"]},
      {"label":"v","popup":[":"]},
      {"label":"b","popup":[";"]},
      {"label":"n","popup":["!"]},
      {"label":"m","popup":["?"]},
      {"code":"backspace","width":1.5}
    ] },
    { "keys": [
      {"code":"symbols","width":1.5},
      {"code":"language"},
      {"label":",","popup":["!","?",";",":"]},
      {"code":"space","width":4},
      {"label":".","popup":["…","?","!",":"]},
      {"code":"enter","width":1.5}
    ] }
  ]
}
```

`symbols.json` (thay toàn bộ; thêm biến thể của vài ký hiệu):

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"label":"4"},{"label":"5"},{"label":"6"},{"label":"7"},{"label":"8"},{"label":"9"},{"label":"0"} ] },
    { "keys": [
      {"label":"@"},
      {"label":"#"},
      {"label":"₫","popup":["$","€","£","¥","¢"]},
      {"label":"_"},
      {"label":"&"},
      {"label":"-","popup":["–","—","·"]},
      {"label":"+","popup":["±"]},
      {"label":"(","popup":["<","[","{"]},
      {"label":")","popup":[">","]","}"]},
      {"label":"/","popup":["\\","|"]}
    ] },
    { "keys": [
      {"code":"symbols_shift","width":1.5},
      {"label":"*","popup":["★","†"]},
      {"label":"\"","popup":["“","”","„","«","»"]},
      {"label":"'","popup":["‘","’","‚"]},
      {"label":":"},
      {"label":";"},
      {"label":"!","popup":["¡"]},
      {"label":"?","popup":["¿"]},
      {"code":"backspace","width":1.5}
    ] },
    { "keys": [ {"code":"alphabet","width":1.5},{"code":"language"},{"label":","},{"code":"space","width":4},{"label":".","popup":["…"]},{"code":"enter","width":1.5} ] }
  ]
}
```

`edit.json` (mới):

```json
{
  "rows": [
    { "keys": [ {"code":"home","width":2.5},{"code":"up","width":5},{"code":"end","width":2.5} ] },
    { "keys": [ {"code":"left","width":5},{"code":"right","width":5} ] },
    { "keys": [ {"code":"select","width":2.5},{"code":"down","width":5},{"code":"select_all","width":2.5} ] },
    { "keys": [ {"code":"alphabet","width":2},{"code":"copy","width":2},{"code":"cut","width":2},{"code":"paste","width":2},{"code":"backspace","width":2} ] }
  ]
}
```

- [x] **Step 6: Nhãn phím mới trong `KeyboardView.labelFor`**

`when` phải đủ mọi giá trị của enum, nên thêm các nhánh vào cuối `labelFor` (trước dấu `}` đóng `when`):

```kotlin
        KeyCode.LEFT -> "←"
        KeyCode.RIGHT -> "→"
        KeyCode.UP -> "↑"
        KeyCode.DOWN -> "↓"
        KeyCode.HOME -> "⇤ Đầu dòng"
        KeyCode.END -> "Cuối dòng ⇥"
        KeyCode.SELECT -> "Chọn"
        KeyCode.SELECT_ALL -> "Chọn hết"
        KeyCode.COPY -> "Chép"
        KeyCode.CUT -> "Cắt"
        KeyCode.PASTE -> "Dán"
```

- [x] **Step 7: `handleKey` trong service vẫn đủ nhánh**

Trong `ProjectBImeService.handleKey`, thêm nhánh cuối vào `when (key.code)` (Task 17 thay bằng xử lý thật):

```kotlin
            KeyCode.LEFT, KeyCode.RIGHT, KeyCode.UP, KeyCode.DOWN, KeyCode.HOME, KeyCode.END,
            KeyCode.SELECT, KeyCode.SELECT_ALL, KeyCode.COPY, KeyCode.CUT, KeyCode.PASTE,
            -> Unit
```

- [x] **Step 8: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard`.

- [x] **Step 9: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutSpec.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt android/keyboard/src/main/assets/layouts/qwerty.json android/keyboard/src/main/assets/layouts/qwerty_number_row.json android/keyboard/src/main/assets/layouts/symbols.json android/keyboard/src/main/assets/layouts/edit.json android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/LayoutSpecTest.kt
git commit -m "feat(keyboard): bảng nhấn giữ trong bố cục (số/ký hiệu rồi chữ có dấu), trang sửa văn bản

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 6: `PopupLayout` — vị trí các ô của bảng nhấn giữ

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/PopupLayout.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/PopupLayoutTest.kt`

**Phụ thuộc:** không (dùng `KeyBounds` đã có).

Toạ độ theo hệ của `KeyboardView` (gốc ở góc trên trái hàng phím đầu). Bảng có thể nhô lên trên hàng phím đầu, đè lên thanh gợi ý, nhưng không cao hơn `minTop` (cửa sổ IME không vẽ được ra ngoài); nếu không đủ chỗ thì bảng đè xuống chính phím đang giữ.

- [x] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.layout

import kotlin.test.Test
import kotlin.test.assertEquals

class PopupLayoutTest {
    // Phím rộng 40, cao 50, hàng thứ hai (top = 50).
    private val key = KeyBounds(left = 100f, top = 50f, right = 140f, bottom = 100f)

    private fun layout(count: Int, key: KeyBounds = this.key, minTop: Float = -1_000f) =
        PopupLayout(List(count) { "$it" }, key, cellWidth = 40f, cellHeight = 50f, areaWidth = 400f, minTop = minTop, maxColumns = 4)

    @Test
    fun firstCellSitsRightAboveTheKey() {
        val popup = layout(3)
        assertEquals(KeyBounds(100f, 0f, 140f, 50f), popup.cell(0))
        assertEquals(KeyBounds(140f, 0f, 180f, 50f), popup.cell(1))
        assertEquals(0, popup.indexAt(120f, 25f))
    }

    @Test
    fun clampedPopupKeepsFirstCellAboveTheKey() {
        // Phím sát mép phải: bảng dời sang trái, nhưng ô 0 vẫn ở cột ngay trên phím, các ô sau lấp cột còn lại.
        val popup = layout(3, key = KeyBounds(360f, 50f, 400f, 100f))
        assertEquals(280f, popup.left)
        assertEquals(KeyBounds(360f, 0f, 400f, 50f), popup.cell(0))
        assertEquals(KeyBounds(280f, 0f, 320f, 50f), popup.cell(1))
        assertEquals(KeyBounds(320f, 0f, 360f, 50f), popup.cell(2))
        assertEquals(0, popup.indexAt(380f, 25f))
        assertEquals(1, popup.indexAt(290f, 25f))
    }

    @Test
    fun anchorColumnOnWrappedPopup() {
        // 6 ô, 4 cột, phím sát mép phải: ô 0 ở cột 3 hàng dưới; ô 1..3 lấp cột 0..2; hàng trên là ô 4, 5.
        val popup = layout(6, key = KeyBounds(360f, 50f, 400f, 100f))
        assertEquals(240f, popup.left)
        assertEquals(KeyBounds(360f, 0f, 400f, 50f), popup.cell(0))
        assertEquals(KeyBounds(240f, 0f, 280f, 50f), popup.cell(1))
        assertEquals(KeyBounds(240f, -50f, 280f, 0f), popup.cell(4))
        assertEquals(0, popup.indexAt(1_000f, 25f))
        // Hàng trên chỉ có cột 0, 1: chỉ quá sang phải vẫn là ô cuối.
        assertEquals(5, popup.indexAt(1_000f, -25f))
    }

    @Test
    fun wrapsUpwardWithFirstRowNearestTheKey() {
        val popup = layout(6)
        assertEquals(4, popup.columns)
        assertEquals(2, popup.rows)
        assertEquals(-50f, popup.top)
        assertEquals(KeyBounds(100f, 0f, 140f, 50f), popup.cell(0))
        assertEquals(KeyBounds(100f, -50f, 140f, 0f), popup.cell(4))
    }

    @Test
    fun indexAtClampsOutsideAndToLastItem() {
        val popup = layout(6)
        assertEquals(0, popup.indexAt(-500f, 500f))
        assertEquals(3, popup.indexAt(1_000f, 25f))
        // Hàng trên chỉ có ô 4 và 5: chỉ sang phải quá ô 5 vẫn là ô 5.
        assertEquals(5, popup.indexAt(1_000f, -25f))
        assertEquals(4, popup.indexAt(110f, -1_000f))
    }

    @Test
    fun doesNotRiseAboveMinTop() {
        val popup = layout(6, minTop = -20f)
        assertEquals(-20f, popup.top)
        assertEquals(KeyBounds(100f, 30f, 140f, 80f), popup.cell(0))
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.PopupLayoutTest"`
Expected: FAIL, `Unresolved reference 'PopupLayout'`.

- [x] **Step 3: `PopupLayout.kt`**

```kotlin
package vn.projectb.keyboard.layout

/**
 * Vị trí các ô của bảng nhấn giữ. Ô 0 luôn nằm ngay trên phím (nhấn giữ rồi thả là chọn nó), kể cả khi bảng phải dời
 * vào trong vì phím sát mép màn hình. Các ô sau lấp các vị trí còn lại theo thứ tự trái sang phải, hàng gần phím trước:
 * ngón đang ở dưới nên hàng gần phím nhất phải chứa các ô đầu.
 */
class PopupLayout(
    val labels: List<String>,
    key: KeyBounds,
    val cellWidth: Float,
    val cellHeight: Float,
    areaWidth: Float,
    minTop: Float,
    maxColumns: Int = MAX_COLUMNS,
) {
    init {
        require(labels.isNotEmpty()) { "Bảng nhấn giữ phải có ít nhất một ô" }
    }

    val columns: Int = minOf(labels.size, maxColumns)
    val rows: Int = (labels.size + columns - 1) / columns
    val width: Float = columns * cellWidth
    val height: Float = rows * cellHeight
    val left: Float = (key.centerX - cellWidth / 2).coerceAtMost(areaWidth - width).coerceAtLeast(0f)
    val top: Float = maxOf(key.top - height, minTop)

    /** Cột (ở hàng dưới cùng) chứa ô 0: cột nằm trên tâm phím. */
    val anchorColumn: Int = ((key.centerX - left) / cellWidth).toInt().coerceIn(0, columns - 1)

    fun cell(index: Int): KeyBounds {
        val position = positionOf(index)
        val row = position / columns
        val col = position % columns
        val cellTop = top + height - (row + 1) * cellHeight
        val cellLeft = left + col * cellWidth
        return KeyBounds(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight)
    }

    /** Ô dưới ngón; ngón ra ngoài bảng thì lấy ô gần nhất, để trượt quá tay vẫn chọn được ô ở mép. */
    fun indexAt(x: Float, y: Float): Int {
        val col = ((x - left) / cellWidth).toInt().coerceIn(0, columns - 1)
        val row = ((top + height - y) / cellHeight).toInt().coerceIn(0, rows - 1)
        return indexOfPosition((row * columns + col).coerceAtMost(labels.lastIndex))
    }

    // Vị trí đánh số từ trái sang phải, hàng dưới trước. Ô 0 nhảy lên vị trí anchorColumn; ô 1..anchorColumn lùi
    // về vị trí 0..anchorColumn-1; các ô sau giữ nguyên. Hàng dưới luôn đầy (columns ô) nên anchorColumn < số ô.
    private fun positionOf(index: Int): Int = when {
        index == 0 -> anchorColumn
        index <= anchorColumn -> index - 1
        else -> index
    }

    private fun indexOfPosition(position: Int): Int = when {
        position == anchorColumn -> 0
        position < anchorColumn -> position + 1
        else -> position
    }

    companion object {
        // 18 chữ của a/o vừa hai hàng; 9 ô vẫn vừa màn hình hẹp nhất (ô bằng bề rộng một phím).
        const val MAX_COLUMNS = 9
    }
}
```

Lưu ý `toInt()` cắt về 0 với số âm nhỏ (−0,5 → 0), nhưng sau đó vẫn `coerceIn` nên kết quả đúng. `positionOf` và `indexOfPosition` là hai chiều của cùng một hoán vị nên `indexAt(cell(i).centerX, cell(i).centerY) == i` với mọi `i`.

- [x] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.PopupLayoutTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/PopupLayout.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/PopupLayoutTest.kt
git commit -m "feat(keyboard): PopupLayout xếp ô bảng nhấn giữ quanh phím

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 7: `WordBoundary`, phím di chuyển con trỏ và lệnh sửa trong `EditorPort`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/WordBoundary.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/EditorPort.kt` (thêm hai enum, hai hàm)
- Modify: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt` (cài hai hàm mới)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (cài hai hàm mới trong `ImeEditor`)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/WordBoundaryTest.kt`, `FakeEditorTest.kt` (thêm một test)

**Phụ thuộc:** không. Không chạy cùng đợt với Task 5 hay Task 10 (cùng sửa `ProjectBImeService.kt`); bảng đợt ở đầu kế hoạch xếp Task 7 vào đợt 2.

- [x] **Step 1: Viết test**

`WordBoundaryTest.kt`:

```kotlin
package vn.projectb.keyboard.input

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals

class WordBoundaryTest {
    @Test
    fun wordWithTrailingSpace() {
        assertEquals(5, WordBoundary.lastWordLength("xin chào "))
        assertEquals(4, WordBoundary.lastWordLength("xin chào"))
        assertEquals(6, WordBoundary.lastWordLength("xin chào  "))
    }

    @Test
    fun apostropheAndDigitsStayInTheWord() {
        assertEquals(5, WordBoundary.lastWordLength("I don't"))
        assertEquals(4, WordBoundary.lastWordLength("số 2024"))
    }

    @Test
    fun decomposedAccentsStayInTheWord() {
        val nfd = Normalizer.normalize("tiếng", Normalizer.Form.NFD)
        assertEquals(nfd.length, WordBoundary.lastWordLength("nói $nfd"))
    }

    @Test
    fun punctuationRunIsOneWord() {
        assertEquals(4, WordBoundary.lastWordLength("thật?!. "))
        assertEquals(2, WordBoundary.lastWordLength("a, "))
    }

    @Test
    fun emojiIsDeletedWhole() {
        assertEquals(3, WordBoundary.lastWordLength("vui 😀 "))
        assertEquals("👍🏽".length, WordBoundary.lastWordLength("ok 👍🏽"))
    }

    @Test
    fun stopsAtLineBreak() {
        assertEquals(1, WordBoundary.lastWordLength("dòng một\n"))
        assertEquals(2, WordBoundary.lastWordLength("dòng một\n  "))
    }

    @Test
    fun emptyAndSpacesOnly() {
        assertEquals(0, WordBoundary.lastWordLength(""))
        assertEquals(3, WordBoundary.lastWordLength("   "))
    }
}
```

Thêm vào cuối lớp `FakeEditorTest`:

```kotlin
    @Test
    fun cursorKeysMoveAndEditsAreRecorded() {
        val editor = FakeEditor("abc")
        editor.pressCursorKey(CursorKey.LEFT, select = false)
        editor.pressCursorKey(CursorKey.LEFT, select = false)
        editor.commit("X")
        assertEquals("aXbc", editor.text)
        editor.pressCursorKey(CursorKey.END, select = false)
        editor.commit("!")
        assertEquals("aXbc!", editor.text)
        editor.pressCursorKey(CursorKey.HOME, select = true)
        assertEquals(listOf(CursorKey.LEFT to false, CursorKey.LEFT to false, CursorKey.END to false, CursorKey.HOME to true), editor.cursorKeys)
        editor.performEdit(EditAction.COPY)
        assertEquals(listOf(EditAction.COPY), editor.edits)
    }
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.WordBoundaryTest" --tests "vn.projectb.keyboard.input.FakeEditorTest"`
Expected: FAIL, `Unresolved reference 'WordBoundary'`, `'CursorKey'`, `'EditAction'`.

- [x] **Step 3: `WordBoundary.kt`**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.Apostrophes

object WordBoundary {
    /**
     * Số ký tự cuối [text] mà "xoá một từ" bỏ đi: các dấu cách cuối cùng với cái đứng trước chúng, là một từ (chữ,
     * số, dấu nháy trong từ, dấu kết hợp), một cụm dấu câu, hoặc một emoji. Dừng ở xuống dòng: vuốt xoá không được
     * nhảy lên dòng trên.
     */
    fun lastWordLength(text: CharSequence): Int {
        var end = text.length
        if (end == 0) return 0
        if (text[end - 1] == '\n') return 1
        while (end > 0 && isSpace(text[end - 1])) end--
        if (end == 0 || text[end - 1] == '\n') return text.length - end
        val last = Character.codePointBefore(text, end)
        val start = when {
            isWordPart(last) -> scanBack(text, end, ::isWordPart)
            isPunctuation(last) -> scanBack(text, end, ::isPunctuation)
            else -> end - Graphemes.lastLength(text.subSequence(0, end))
        }
        return text.length - start
    }

    private fun scanBack(text: CharSequence, end: Int, belongs: (Int) -> Boolean): Int {
        var i = end
        while (i > 0) {
            val cp = Character.codePointBefore(text, i)
            if (!belongs(cp)) break
            i -= Character.charCount(cp)
        }
        return i
    }

    private fun isSpace(c: Char): Boolean = c == ' ' || c == ' ' || c == '\t'

    private fun isWordPart(cp: Int): Boolean {
        val type = Character.getType(cp)
        return Character.isLetterOrDigit(cp) ||
            (cp < Character.MIN_SUPPLEMENTARY_CODE_POINT && Apostrophes.isApostrophe(cp.toChar())) ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isPunctuation(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
        Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.OTHER_PUNCTUATION,
        -> true
        else -> false
    }
}
```

- [x] **Step 4: `EditorPort.kt`**

Thêm hai enum ở đầu file, ngay sau dòng `package`:

```kotlin
/** Phím di chuyển con trỏ gửi tới ô nhập như phím thật (DPAD, Home, End). */
enum class CursorKey { LEFT, RIGHT, UP, DOWN, HOME, END }

/** Lệnh sửa văn bản của ô nhập (menu ngữ cảnh). */
enum class EditAction { SELECT_ALL, COPY, CUT, PASTE }
```

Thêm vào interface `EditorPort`, ngay trước `companion object`:

```kotlin
    /**
     * Gửi phím di chuyển như bàn phím thật: ô nhập tự đi theo cụm chữ (không cắt đôi emoji), theo dòng, và [select]
     * (giữ Shift) thì mở rộng vùng chọn. Chỉ gọi khi không có vùng soạn.
     */
    fun pressCursorKey(key: CursorKey, select: Boolean)

    fun performEdit(action: EditAction)
```

- [x] **Step 5: `FakeEditor`**

Thêm trường cạnh `enterCount`:

```kotlin
    /** Các phím di chuyển đã gửi, kèm cờ chọn. */
    val cursorKeys = mutableListOf<Pair<CursorKey, Boolean>>()

    val edits = mutableListOf<EditAction>()
```

Thêm hai hàm sau `performEnter()`:

```kotlin
    // Ô nhập giả không có vùng chọn: phím kèm chọn chỉ được ghi lại, không dời con trỏ.
    override fun pressCursorKey(key: CursorKey, select: Boolean) {
        check(composeStart < 0) { "pressCursorKey khi còn vùng soạn '$composing'" }
        cursorKeys += key to select
        if (select) return
        when (key) {
            CursorKey.LEFT -> moveCursor(maxOf(0, cursor - 1))
            CursorKey.RIGHT -> moveCursor(minOf(buffer.length, cursor + 1))
            CursorKey.HOME -> moveCursor(0)
            CursorKey.END -> moveCursor(buffer.length)
            CursorKey.UP, CursorKey.DOWN -> Unit
        }
    }

    override fun performEdit(action: EditAction) {
        edits += action
    }
```

- [x] **Step 6: `ImeEditor` trong `ProjectBImeService`**

Thêm hai hàm vào `private inner class ImeEditor`, ngay sau `performEnter()`:

```kotlin
        override fun pressCursorKey(key: CursorKey, select: Boolean) {
            val ic = currentInputConnection ?: return
            val code = when (key) {
                CursorKey.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                CursorKey.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                CursorKey.UP -> KeyEvent.KEYCODE_DPAD_UP
                CursorKey.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                CursorKey.HOME -> KeyEvent.KEYCODE_MOVE_HOME
                CursorKey.END -> KeyEvent.KEYCODE_MOVE_END
            }
            val meta = if (select) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
            // Con trỏ đi bao xa do ô nhập quyết (theo cụm chữ, theo dòng): chờ onUpdateSelection báo lại.
            cursor.onUnknownEdit()
        }

        override fun performEdit(action: EditAction) {
            val ic = currentInputConnection ?: return
            val id = when (action) {
                EditAction.SELECT_ALL -> android.R.id.selectAll
                EditAction.COPY -> android.R.id.copy
                EditAction.CUT -> android.R.id.cut
                EditAction.PASTE -> android.R.id.paste
            }
            ic.performContextMenuAction(id)
            cursor.onUnknownEdit()
        }
```

và thêm import:

```kotlin
import vn.projectb.keyboard.input.CursorKey
import vn.projectb.keyboard.input.EditAction
```

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard`.

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/WordBoundary.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/EditorPort.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditor.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/WordBoundaryTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FakeEditorTest.kt
git commit -m "feat(keyboard): ranh giới từ để xoá cả từ, phím di chuyển và lệnh sửa qua EditorPort

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 8: `InputController` — ký tự từ bảng nhấn giữ, chèn nguyên văn, xoá từ, dời con trỏ, lệnh sửa

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerEditTest.kt`

**Phụ thuộc:** Task 7 (`WordBoundary`, `CursorKey`, `EditAction`, `FakeEditor.pressCursorKey/performEdit`).

Quy tắc:
- `onLiteral(text)`: ký tự chọn từ bảng nhấn giữ. Không bao giờ qua bộ gõ, vì với VNI số là phím dấu, với VIQR `?` `'` `.` là phím dấu. Chữ cái (chữ có dấu, `đ`) thì nối vào từ đang soạn: cả từ chuyển sang soạn nguyên văn (cờ `literal`), giữ đúng chữ đang hiện. Chữ gõ tiếp trên phím nối nguyên văn cho tới hết từ. Từ nguyên văn khi chốt không áp gõ tắt, không tự sửa, nhưng vẫn học. Số và ký hiệu đi như ký tự không phải chữ của `onCharacter`: dấu câu chốt từ, ký hiệu khác chốt từ nguyên văn rồi ghi ký hiệu.
- `insertText(text)` (emoji, mục bộ nhớ tạm): chốt từ đang soạn như Enter (giữ đúng chữ, vẫn học) rồi ghi `text`.
- `deleteWordBefore()` (vuốt trái từ phím xoá): đang soạn thì bỏ cả từ đang soạn; không thì xoá theo `WordBoundary`. Không biết vị trí con trỏ thì có thể đang có vùng chọn, nên chỉ xoá như phím xoá.
- `moveCursor(key, select, times)` và `performEdit(action)`: chốt từ đang soạn như Enter rồi gửi phím/lệnh.

- [x] **Step 1: Viết test**

`InputControllerEditTest.kt`:

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.suggest.InMemoryUserStore
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.vietnamese.EngineConfig
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine
import kotlin.test.Test
import kotlin.test.assertEquals

class InputControllerEditTest {
    private val user = InMemoryUserStore()

    private fun setup(
        config: EngineConfig = EngineConfig(),
        editor: FakeEditor = FakeEditor(),
        shortcuts: Map<String, String> = emptyMap(),
    ): Pair<FakeEditor, InputController> {
        val controller = InputController(VietnameseEngine(config), editor, Suggester(user), ShortcutExpander(shortcuts)).apply {
            flags = SuggestionFlags(learning = true, shortcuts = true)
        }
        return editor to controller
    }

    private fun InputController.typeAll(text: String) = text.forEach { onCharacter(it.toString()) }

    @Test
    fun popupDigitBypassesVniEngine() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VNI))
        controller.typeAll("a")
        controller.onLiteral("1")
        assertEquals("a1", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun popupQuestionMarkBypassesViqrEngine() {
        val (editor, controller) = setup(EngineConfig(method = InputMethod.VIQR))
        controller.typeAll("a")
        controller.onLiteral("?")
        assertEquals("a?", editor.text)
    }

    @Test
    fun accentedLetterJoinsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("vi")
        controller.onLiteral("ệ")
        assertEquals("việ", editor.composing)
        controller.typeAll("t ")
        assertEquals("việt ", editor.text)
        assertEquals(1, user.unigramCount("việt"))
    }

    @Test
    fun accentedLetterStartsWordAndToneKeysStayLetters() {
        val (editor, controller) = setup()
        controller.onLiteral("á")
        controller.typeAll("os ")
        assertEquals("áos ", editor.text)
    }

    @Test
    fun literalWordSkipsShortcut() {
        val (editor, controller) = setup(shortcuts = mapOf("ko" to "không"))
        controller.typeAll("ko ")
        assertEquals("không ", editor.text)
        controller.onLiteral("k")
        controller.typeAll("o ")
        assertEquals("không ko ", editor.text)
    }

    @Test
    fun backspaceToEmptyEndsLiteralWord() {
        val (editor, controller) = setup()
        controller.onLiteral("đ")
        controller.onBackspace()
        controller.typeAll("dd")
        assertEquals("đ", editor.composing)
    }

    @Test
    fun insertTextCommitsWordThenInserts() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.insertText("😀")
        assertEquals("xin😀", editor.text)
        assertEquals("", editor.composing)
        assertEquals(1, user.unigramCount("xin"))
    }

    @Test
    fun deleteWordDropsComposingWord() {
        val (editor, controller) = setup()
        controller.typeAll("xin chao")
        controller.deleteWordBefore()
        assertEquals("xin ", editor.text)
        assertEquals("", editor.composing)
    }

    @Test
    fun deleteWordRemovesLastWordWithItsSpace() {
        val (editor, controller) = setup(editor = FakeEditor("xin chào ", positionKnown = true))
        controller.deleteWordBefore()
        assertEquals("xin ", editor.text)
        controller.deleteWordBefore()
        assertEquals("", editor.text)
    }

    @Test
    fun deleteWordWithUnknownCursorDeletesLikeBackspace() {
        val (editor, controller) = setup(editor = FakeEditor("xin chào", positionKnown = false))
        controller.deleteWordBefore()
        assertEquals("xin chà", editor.text)
    }

    @Test
    fun moveCursorCommitsWordFirst() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.moveCursor(CursorKey.LEFT, times = 2)
        assertEquals("xin", editor.text)
        assertEquals("", editor.composing)
        assertEquals(listOf(CursorKey.LEFT to false, CursorKey.LEFT to false), editor.cursorKeys)
        assertEquals(1, user.unigramCount("xin"))
    }

    @Test
    fun moveCursorWithSelection() {
        val (editor, controller) = setup()
        controller.moveCursor(CursorKey.RIGHT, select = true)
        assertEquals(listOf(CursorKey.RIGHT to true), editor.cursorKeys)
    }

    @Test
    fun performEditCommitsWordFirst() {
        val (editor, controller) = setup()
        controller.typeAll("xin")
        controller.performEdit(EditAction.COPY)
        assertEquals("", editor.composing)
        assertEquals(listOf(EditAction.COPY), editor.edits)
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.InputControllerEditTest"`
Expected: FAIL, `Unresolved reference 'onLiteral'`, `'insertText'`, `'deleteWordBefore'`, `'moveCursor'`, `'performEdit'`.

- [x] **Step 3: Cờ từ nguyên văn**

Thêm trường ngay sau `private var phantomSpace = false`:

```kotlin
    /**
     * Từ đang soạn có chữ chọn từ bảng nhấn giữ: bộ gõ không soạn tiếp được chữ đã có dấu, nên cả từ nằm trong [plain]
     * và chữ gõ sau nối nguyên văn. Chốt thì không gõ tắt, không tự sửa (người dùng đã chọn đúng từng chữ).
     */
    private var literal = false
```

Trong `endWord()` thêm dòng `literal = false` (sau `fragment = false`).

- [x] **Step 4: `onCharacter` tách phần không qua bộ gõ, thêm `onLiteral`**

Thay toàn bộ hàm `onCharacter` bằng:

```kotlin
    fun onCharacter(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        when {
            c != null && literal && (c.isLetter() || Apostrophes.isApostrophe(c)) -> appendLiteral(c)
            c != null && isVietnameseActive && engine.accepts(c) -> {
                if (!isComposing) startWord(allowReopen = c.isLetter())
                editor.setComposing(engine.type(c))
                refreshSuggestions()
            }
            c != null && composesPlain(c) -> {
                if (plain.isEmpty()) startWord(allowReopen = false)
                plain.append(c)
                editor.setComposing(plain.toString())
                refreshSuggestions()
            }
            else -> typeOutsideEngine(text, afterPick)
        }
    }

    /**
     * Ký tự chọn từ bảng nhấn giữ. Không qua bộ gõ: với VNI số là phím dấu, với VIQR dấu câu là phím dấu, mà người
     * dùng chọn từ bảng là muốn đúng ký tự đó.
     */
    fun onLiteral(text: String) {
        pendingRevert = null
        val afterPick = phantomSpace
        phantomSpace = false
        val c = text.singleOrNull()
        if (c == null || !c.isLetter()) return typeOutsideEngine(text, afterPick)
        if (!literal) {
            // Giữ đúng chữ đang hiện của từ đang soạn (tiê), không phải chữ chốt, vì người dùng đang nối vào chữ họ thấy.
            val shown = if (isComposing) composingText else ""
            if (shown.isEmpty()) startWord(allowReopen = false)
            engine.reset()
            plain.setLength(0)
            plain.append(shown)
            literal = true
        }
        appendLiteral(c)
    }

    private fun appendLiteral(c: Char) {
        plain.append(c)
        editor.setComposing(plain.toString())
        refreshSuggestions()
    }

    /** Dấu cách, dấu câu và ký tự bộ gõ không nhận: chốt từ đang soạn rồi ghi ký tự. */
    private fun typeOutsideEngine(text: String, afterPick: Boolean) {
        val c = text.singleOrNull()
        when {
            // Gợi ý đã kèm dấu cách: dấu cách thứ hai là thừa, và giữ nguyên đoán từ tiếp theo.
            c == ' ' && afterPick -> Unit
            c != null && (c in SEPARATORS || c in CLOSERS) && afterPick -> punctuateAfterPick(text)
            c != null && (c == ' ' || c in SEPARATORS) -> commitWord(text)
            else -> {
                val prefix = joined?.prefix.orEmpty()
                val prev = joined?.previous ?: previousWord
                val word = commitPendingWord()
                editor.commit(text)
                // Bộ gõ tiếng Việt không nhận dấu nháy nên don't bị cắt làm hai: nhớ phần trước để học cả từ, không học mẩu "t".
                joined = if (word != null && c != null && Apostrophes.isApostrophe(c)) Joined(prefix + word + text, prev) else null
                previousWord = null
                refreshSuggestions()
            }
        }
    }
```

(Phần thân của nhánh `else` giữ nguyên như nhánh `else` cũ của `onCharacter`.)

- [x] **Step 5: `commitWord` không biến đổi từ nguyên văn**

Trong `commitWord`, ngay trước dòng `val final = takeFinalWord()` thêm:

```kotlin
        val wasLiteral = literal
```

và sửa dòng `val transform = ...` thành:

```kotlin
        val transform = !unchanged && join == null && !glued && !wasLiteral
```

- [x] **Step 6: Bốn thao tác mới**

Thêm ngay sau hàm `commitPending()`:

```kotlin
    /** Chèn nguyên văn (emoji, mục bộ nhớ tạm): chốt từ đang soạn như Enter (giữ đúng chữ, vẫn học) rồi ghi [text]. */
    fun insertText(text: String) {
        if (text.isEmpty()) return
        pendingRevert = null
        phantomSpace = false
        editor.batchEdit {
            commitLiterally()
            editor.commit(text)
        }
        previousWord = null
        joined = null
        refreshSuggestions()
    }

    /** Vuốt trái từ phím xoá: bỏ từ đang soạn, hoặc xoá từ (kèm dấu cách sau nó) ngay trước con trỏ. */
    fun deleteWordBefore() {
        pendingRevert = null
        phantomSpace = false
        if (isComposing) {
            // Từ trước đó vẫn nằm nguyên trước con trỏ nên giữ previousWord để còn đoán từ tiếp theo.
            editor.setComposing("")
            editor.finishComposing()
            endWord()
            refreshSuggestions()
            return
        }
        joined = null
        previousWord = null
        // Không biết vị trí con trỏ là có thể đang có vùng chọn: chỉ xoá vùng chọn như phím xoá.
        if (editor.cursorPosition() == null) {
            editor.deleteBackward()
            refreshSuggestions()
            return
        }
        val before = editor.textBeforeCursor(EditorPort.DELETE_LOOKBACK) ?: return
        val length = WordBoundary.lastWordLength(before)
        if (length > 0) editor.replaceBeforeCursor(length, "")
        refreshSuggestions()
    }

    /** Dời con trỏ bằng phím di chuyển (vuốt dấu cách, trang sửa văn bản). */
    fun moveCursor(key: CursorKey, select: Boolean = false, times: Int = 1) {
        if (times <= 0) return
        leaveWord()
        repeat(times) { editor.pressCursorKey(key, select) }
        refreshSuggestions()
    }

    fun performEdit(action: EditAction) {
        leaveWord()
        editor.performEdit(action)
        refreshSuggestions()
    }

    // Từ đang soạn chốt như Enter: con trỏ sắp rời khỏi nó, setComposing sau đó sẽ kéo con trỏ về chỗ cũ.
    private fun leaveWord() {
        commitLiterally()
        forgetWordState()
    }
```

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard` (các test `InputController*` cũ không đổi kết quả: đường đi của `onCharacter` giữ nguyên).

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/InputController.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/InputControllerEditTest.kt
git commit -m "feat(keyboard): gõ ký tự từ bảng nhấn giữ không qua bộ gõ, chèn emoji/bộ nhớ tạm, xoá từ, dời con trỏ

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 9: `KeyTouchHandler` — máy trạng thái của ngón đang giữ phím

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/KeyTouchHandler.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/KeyTouchHandlerTest.kt`

**Phụ thuộc:** Task 5 (`KeyCode.repeats`).

View báo chạm xuống, di chuyển, thả, huỷ và lúc hết giờ nhấn giữ; handler trả về danh sách `Action` để view làm theo. Hẹn giờ do view lo: hẹn khi chạm xuống và khi nhận `Slide`, huỷ khi `awaitingLongPress` thành false.

| Trạng thái | Vào khi | Di chuyển | Hết giờ nhấn giữ | Thả tay |
|---|---|---|---|---|
| PRESSED | chạm xuống | phím thường: trượt sang phím khác (`Slide`), ra ngoài view thì huỷ. Dấu cách: lệch ngang quá `touchSlop` → CURSOR. Phím xoá: sang trái quá `touchSlop` → DELETING | phím lặp → REPEATING (`Fire` + `StartRepeat`). Có bảng → POPUP (`OpenPopup`). Listener nhận → CONSUMED. Không ai nhận → vẫn PRESSED | `Fire` |
| CURSOR | vuốt dấu cách | `MoveCursor` mỗi `cursorStep`, hai chiều | bỏ qua | không gõ dấu cách |
| DELETING | vuốt trái phím xoá | `DeleteWord` ngay khi vào, rồi mỗi `deleteStep` sang trái; quay lại không hoàn tác | bỏ qua | không xoá thêm |
| REPEATING | giữ phím lặp | bỏ qua | — | `StopRepeat` |
| POPUP | giữ phím có bảng | `PopupMove` | — | `PopupCommit` (huỷ: `PopupDismiss`) |
| CONSUMED | listener nhận nhấn giữ (khoá shift, bảng chọn bàn phím) | bỏ qua | — | không gõ |

- [x] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.input

import vn.projectb.keyboard.input.KeyTouchHandler.Action
import vn.projectb.keyboard.input.KeyTouchHandler.LongPress
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.PlacedKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyTouchHandlerTest {
    private val a = PlacedKey(KeySpec(label = "a"), KeyBounds(0f, 0f, 40f, 50f))
    private val b = PlacedKey(KeySpec(label = "b"), KeyBounds(40f, 0f, 80f, 50f))
    private val e = PlacedKey(KeySpec(label = "e", popup = listOf("3", "é")), KeyBounds(80f, 0f, 120f, 50f))
    private val shift = PlacedKey(KeySpec(code = KeyCode.SHIFT), KeyBounds(0f, 50f, 60f, 100f))
    private val backspace = PlacedKey(KeySpec(code = KeyCode.BACKSPACE), KeyBounds(280f, 50f, 340f, 100f))
    private val space = PlacedKey(KeySpec(code = KeyCode.SPACE, width = 4f), KeyBounds(100f, 100f, 260f, 150f))
    private val handler = KeyTouchHandler(touchSlop = 10f, cursorStep = 12f, deleteStep = 40f)

    private fun move(x: Float, y: Float = 25f, inside: Boolean = true, under: PlacedKey? = null) =
        handler.move(x, y, inside) { _, _ -> under }

    @Test
    fun tapFiresOnRelease() {
        assertEquals(emptyList(), handler.down(a, 20f))
        assertTrue(handler.awaitingLongPress)
        assertEquals(listOf(Action.Fire(a)), handler.up())
        assertNull(handler.pressed)
    }

    @Test
    fun slidingToAnotherKeyFiresThatKey() {
        handler.down(a, 20f)
        assertEquals(listOf(Action.Slide(b)), move(60f, under = b))
        assertEquals(emptyList(), move(62f, under = b))
        assertEquals(listOf(Action.Fire(b)), handler.up())
    }

    @Test
    fun leavingTheViewCancels() {
        handler.down(a, 20f)
        assertEquals(emptyList(), move(-5f, inside = false))
        assertNull(handler.pressed)
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun backspaceFiresOnRelease() {
        repeat(3) {
            handler.down(backspace, 300f)
            assertEquals(listOf(Action.Fire(backspace)), handler.up())
        }
    }

    @Test
    fun holdingBackspaceRepeats() {
        handler.down(backspace, 300f)
        assertEquals(listOf(Action.Fire(backspace), Action.StartRepeat(backspace)), handler.longPressTimeout { LongPress.NONE })
        assertEquals(emptyList(), move(250f))
        assertEquals(listOf(Action.StopRepeat), handler.up())
    }

    @Test
    fun swipeLeftFromBackspaceDeletesWordByWord() {
        handler.down(backspace, 300f)
        assertEquals(listOf(Action.DeleteWord), move(285f))
        assertFalse(handler.awaitingLongPress)
        assertEquals(emptyList(), move(270f))
        assertEquals(listOf(Action.DeleteWord), move(250f))
        assertEquals(emptyList(), move(280f))
        assertEquals(listOf(Action.DeleteWord), move(200f))
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun swipeRightFromBackspaceDoesNothing() {
        handler.down(backspace, 300f)
        assertEquals(emptyList(), move(330f))
        assertEquals(listOf(Action.Fire(backspace)), handler.up())
    }

    @Test
    fun spaceSwipeMovesCursorBothWays() {
        handler.down(space, 150f)
        assertEquals(emptyList(), move(171f))
        assertEquals(listOf(Action.MoveCursor(2)), move(185f))
        assertEquals(listOf(Action.MoveCursor(-3)), move(140f))
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun smallJitterOnSpaceStillTypesSpace() {
        handler.down(space, 150f)
        assertEquals(emptyList(), move(155f))
        assertEquals(listOf(Action.Fire(space)), handler.up())
    }

    @Test
    fun cursorSwipeCancelsLongPress() {
        handler.down(space, 150f)
        move(185f)
        assertFalse(handler.awaitingLongPress)
        assertEquals(emptyList(), handler.longPressTimeout { error("không được hỏi nhấn giữ khi đang vuốt") })
    }

    @Test
    fun longPressOpensPopupAndReleaseCommits() {
        handler.down(e, 100f)
        assertEquals(listOf(Action.OpenPopup(e)), handler.longPressTimeout { LongPress.POPUP })
        assertEquals(listOf(Action.PopupMove(130f, -20f)), move(130f, -20f, inside = false))
        assertEquals(listOf(Action.PopupCommit), handler.up())
    }

    @Test
    fun cancelDuringPopupDismisses() {
        handler.down(e, 100f)
        handler.longPressTimeout { LongPress.POPUP }
        assertEquals(listOf(Action.PopupDismiss), handler.cancel())
    }

    @Test
    fun consumedLongPressSkipsRelease() {
        handler.down(shift, 30f)
        assertEquals(emptyList(), handler.longPressTimeout { LongPress.CONSUMED })
        assertEquals(emptyList(), handler.up())
    }

    @Test
    fun unhandledLongPressStillFiresOnRelease() {
        handler.down(a, 20f)
        assertEquals(emptyList(), handler.longPressTimeout { LongPress.NONE })
        assertFalse(handler.awaitingLongPress)
        assertEquals(listOf(Action.Fire(a)), handler.up())
    }

    @Test
    fun slidingRestartsLongPressWait() {
        handler.down(a, 20f)
        handler.longPressTimeout { LongPress.NONE }
        move(60f, under = b)
        assertTrue(handler.awaitingLongPress)
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.KeyTouchHandlerTest"`
Expected: FAIL, `Unresolved reference 'KeyTouchHandler'`.

- [x] **Step 3: `KeyTouchHandler.kt`**

```kotlin
package vn.projectb.keyboard.input

import kotlin.math.abs
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.PlacedKey

/**
 * Quyết định một ngón đang giữ phím làm gì: gõ, lặp, nhấn giữ, mở bảng ký tự, vuốt dời con trỏ, vuốt xoá từ.
 * Không biết thời gian hay Android: view báo sự kiện chạm và lúc hết giờ nhấn giữ, rồi làm theo các [Action] trả về.
 */
class KeyTouchHandler(
    private val touchSlop: Float,
    private val cursorStep: Float,
    private val deleteStep: Float,
) {
    enum class LongPress { NONE, CONSUMED, POPUP }

    sealed interface Action {
        data class Fire(val key: PlacedKey) : Action

        /** Ngón trượt sang phím khác: view vẽ lại và hẹn giờ nhấn giữ từ đầu. */
        data class Slide(val key: PlacedKey) : Action

        data class StartRepeat(val key: PlacedKey) : Action

        data object StopRepeat : Action

        /** Số bước dời con trỏ kể từ lần báo trước; âm là sang trái. */
        data class MoveCursor(val steps: Int) : Action

        data object DeleteWord : Action

        data class OpenPopup(val key: PlacedKey) : Action

        data class PopupMove(val x: Float, val y: Float) : Action

        data object PopupCommit : Action

        data object PopupDismiss : Action
    }

    private enum class State { IDLE, PRESSED, CURSOR, DELETING, REPEATING, POPUP, CONSUMED }

    private var state = State.IDLE
    private var downX = 0f
    private var anchorX = 0f
    private var steps = 0
    private var longPressTimedOut = false

    var pressed: PlacedKey? = null
        private set

    val isActive: Boolean get() = state != State.IDLE

    /** View cần đang hẹn giờ nhấn giữ khi true, và huỷ hẹn khi false. */
    val awaitingLongPress: Boolean get() = state == State.PRESSED && !longPressTimedOut

    fun down(key: PlacedKey, x: Float): List<Action> {
        reset()
        state = State.PRESSED
        pressed = key
        downX = x
        return emptyList()
    }

    fun move(x: Float, y: Float, inside: Boolean, keyAt: (Float, Float) -> PlacedKey?): List<Action> {
        val key = pressed ?: return emptyList()
        return when (state) {
            State.PRESSED -> movePressed(key, x, y, inside, keyAt)
            State.CURSOR -> cursorSteps(x)
            State.DELETING -> deleteSteps(x)
            State.POPUP -> listOf(Action.PopupMove(x, y))
            else -> emptyList()
        }
    }

    private fun movePressed(key: PlacedKey, x: Float, y: Float, inside: Boolean, keyAt: (Float, Float) -> PlacedKey?): List<Action> {
        val dx = x - downX
        when (key.spec.code) {
            KeyCode.SPACE -> {
                if (abs(dx) <= touchSlop) return emptyList()
                state = State.CURSOR
                // Tính bước từ mép vùng chạm lệch chứ không từ chỗ chạm, để bước đầu không nhảy ngay khi vừa vượt ngưỡng.
                anchorX = if (dx > 0) downX + touchSlop else downX - touchSlop
                return cursorSteps(x)
            }
            KeyCode.BACKSPACE -> {
                if (dx >= -touchSlop) return emptyList()
                state = State.DELETING
                anchorX = downX - touchSlop
                return deleteSteps(x)
            }
            else -> Unit
        }
        if (!inside) {
            reset()
            return emptyList()
        }
        val under = keyAt(x, y) ?: return emptyList()
        if (under == key) return emptyList()
        pressed = under
        longPressTimedOut = false
        return listOf(Action.Slide(under))
    }

    private fun cursorSteps(x: Float): List<Action> {
        val total = ((x - anchorX) / cursorStep).toInt()
        val delta = total - steps
        steps = total
        return if (delta == 0) emptyList() else listOf(Action.MoveCursor(delta))
    }

    // Xoá không hoàn tác được nên chỉ tính quãng xa nhất đã vuốt: kéo ngược lại rồi vuốt tiếp không xoá lặp.
    private fun deleteSteps(x: Float): List<Action> {
        val total = 1 + ((anchorX - x) / deleteStep).toInt().coerceAtLeast(0)
        val delta = total - steps
        if (delta <= 0) return emptyList()
        steps = total
        return List(delta) { Action.DeleteWord }
    }

    fun longPressTimeout(resolve: (PlacedKey) -> LongPress): List<Action> {
        if (!awaitingLongPress) return emptyList()
        val key = pressed ?: return emptyList()
        longPressTimedOut = true
        if (key.spec.code.repeats) {
            state = State.REPEATING
            return listOf(Action.Fire(key), Action.StartRepeat(key))
        }
        return when (resolve(key)) {
            LongPress.POPUP -> {
                state = State.POPUP
                listOf(Action.OpenPopup(key))
            }
            LongPress.CONSUMED -> {
                state = State.CONSUMED
                emptyList()
            }
            LongPress.NONE -> emptyList()
        }
    }

    fun up(): List<Action> {
        val key = pressed
        val actions = when (state) {
            State.PRESSED -> listOfNotNull(key?.let { Action.Fire(it) })
            State.REPEATING -> listOf(Action.StopRepeat)
            State.POPUP -> listOf(Action.PopupCommit)
            else -> emptyList()
        }
        reset()
        return actions
    }

    fun cancel(): List<Action> {
        val actions = when (state) {
            State.REPEATING -> listOf(Action.StopRepeat)
            State.POPUP -> listOf(Action.PopupDismiss)
            else -> emptyList()
        }
        reset()
        return actions
    }

    private fun reset() {
        state = State.IDLE
        pressed = null
        steps = 0
        longPressTimedOut = false
    }
}
```

`PlacedKey` là data class nên `under == key` so cả `spec` lẫn `bounds`: hai phím khác nhau luôn khác `bounds`.

- [x] **Step 4: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.input.KeyTouchHandlerTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/KeyTouchHandler.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/KeyTouchHandlerTest.kt
git commit -m "feat(keyboard): KeyTouchHandler cho nhấn giữ, lặp phím, vuốt dời con trỏ, vuốt xoá từ

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 10: `PopupOverlayView` và `KeyboardView` dùng `KeyTouchHandler`, vẽ chữ phụ ở góc phím

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/PopupOverlayView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt` (thay toàn bộ)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardPalette.kt` (thêm màu `hint`)
- Modify: `android/keyboard/src/main/res/values/dimens.xml` (thêm `popup_cell_height`)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (chỉ thêm ba hàm rỗng của `Listener` mới để còn biên dịch; Task 17 làm thật)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewGestureTest.kt`, `PopupOverlayViewTest.kt`

**Phụ thuộc:** Task 5, 6, 9.

- [x] **Step 1: Viết test**

`KeyboardViewGestureTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Mật độ mặc định của Robolectric là 1: một dp là một pixel. Rộng 1000 → một đơn vị phím rộng 100, hàng cao 54.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyboardViewGestureTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val typed = mutableListOf<KeySpec>()
    private val popupChars = mutableListOf<Pair<String?, String>>()
    private val cursorSteps = mutableListOf<Int>()
    private var wordDeletes = 0
    private lateinit var view: KeyboardView
    private var downTime = 0L

    @Before
    fun setUp() {
        view = KeyboardView(context).apply {
            currentNavInset = { 0 }
            listener = object : KeyboardView.Listener {
                override fun onKey(key: KeySpec) {
                    typed += key
                }

                override fun onKeyLongPress(key: KeySpec): Boolean = false

                override fun onPopupCharacter(key: KeySpec, text: String) {
                    popupChars += key.label to text
                }

                override fun onCursorSwipe(steps: Int) {
                    cursorSteps += steps
                }

                override fun onDeleteWordSwipe() {
                    wordDeletes++
                }
            }
            setState(
                KeyboardView.State(
                    layout = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText()),
                    uppercase = false,
                    shiftMode = ShiftState.Mode.OFF,
                    spaceLabel = "space",
                    enterLabel = "enter",
                    showHints = true,
                ),
            )
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, 1000, measuredHeight)
        }
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val event = MotionEvent.obtain(downTime, now, action, x, y, 0)
        view.onTouchEvent(event)
        event.recycle()
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun tapTypesKeyOnRelease() {
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertEquals(emptyList(), typed)
        touch(MotionEvent.ACTION_UP, 250f, 27f)
        assertEquals(listOf<String?>("e"), typed.map { it.label })
    }

    // Phím a: hàng thứ hai (y 54..108), thụt nửa phím nên nằm ở x 50..150.
    @Test
    fun longPressThenReleaseTypesFirstPopupEntry() {
        val overlay = PopupOverlayView(context)
        view.popupOverlay = overlay
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        assertTrue(overlay.isShowing)
        touch(MotionEvent.ACTION_UP, 100f, 81f)
        assertEquals(listOf<Pair<String?, String>>("a" to "@"), popupChars)
        assertEquals(emptyList(), typed)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun slidingInPopupPicksAnotherEntry() {
        view.popupOverlay = PopupOverlayView(context)
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        touch(MotionEvent.ACTION_MOVE, 250f, 81f)
        touch(MotionEvent.ACTION_UP, 250f, 81f)
        assertEquals(listOf<Pair<String?, String>>("a" to "á"), popupChars)
    }

    @Test
    fun longPressTimeFollowsSetting() {
        val overlay = PopupOverlayView(context)
        view.popupOverlay = overlay
        view.longPressMs = 700
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        assertFalse(overlay.isShowing)
        idle(300)
        assertTrue(overlay.isShowing)
    }

    // Phím cách: hàng cuối (y 162..216), x 350..750.
    @Test
    fun spaceSwipeMovesCursorInsteadOfTypingSpace() {
        touch(MotionEvent.ACTION_DOWN, 550f, 189f)
        touch(MotionEvent.ACTION_MOVE, 600f, 189f)
        touch(MotionEvent.ACTION_MOVE, 520f, 189f)
        touch(MotionEvent.ACTION_UP, 520f, 189f)
        assertTrue(cursorSteps.first() > 0)
        assertTrue(cursorSteps.sum() < 0)
        assertEquals(emptyList(), typed)
    }

    // Phím xoá: hàng thứ ba (y 108..162), x 850..1000.
    @Test
    fun swipeLeftFromBackspaceDeletesWords() {
        touch(MotionEvent.ACTION_DOWN, 925f, 135f)
        touch(MotionEvent.ACTION_MOVE, 880f, 135f)
        touch(MotionEvent.ACTION_UP, 880f, 135f)
        assertEquals(1, wordDeletes)
        assertEquals(emptyList(), typed)
    }

    @Test
    fun holdingBackspaceRepeatsUntilRelease() {
        touch(MotionEvent.ACTION_DOWN, 925f, 135f)
        idle(400)
        idle(1_000)
        touch(MotionEvent.ACTION_UP, 925f, 135f)
        val count = typed.count { it.code == KeyCode.BACKSPACE }
        assertTrue(count > 3, "chỉ xoá $count lần")
        idle(1_000)
        assertEquals(count, typed.count { it.code == KeyCode.BACKSPACE })
    }
}
```

Toạ độ trong test: bảng của phím `a` có 18 ô, 9 cột × 2 hàng, ô rộng 100 (một đơn vị phím), cao 44 (`popup_cell_height`). Lớp phủ chưa gắn vào cửa sổ nên `offsetOf` trả (0, 0), `minTop` = 0: bảng nằm ở y 0..88, hàng dưới (chứa `@ à á ...`) ở y 44..88, ngón ở y 81 nằm trong hàng dưới. `a` ở cột 0 (`left` = 50), x 250 rơi vào cột 2 là `á`.

`PopupOverlayViewTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PopupOverlayViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // Ô rộng 50 từ x 100: ô 0 ở 100..150, ô 1 ở 150..200, ô 2 ở 200..250; y 150..200.
    private val layout = PopupLayout(
        listOf("👍", "👍🏻", "👍🏼"),
        KeyBounds(100f, 200f, 150f, 250f),
        cellWidth = 50f,
        cellHeight = 50f,
        areaWidth = 1000f,
        minTop = 0f,
    )

    private fun tap(view: PopupOverlayView, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, y, 0)
            view.onTouchEvent(event)
            event.recycle()
        }
    }

    @Test
    fun modalPicksTappedCell() {
        val overlay = PopupOverlayView(context)
        var picked: Int? = null
        overlay.showModal(layout, 0f, 0f) { picked = it }
        tap(overlay, 175f, 175f)
        assertEquals(1, picked)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun modalTapOutsideDismisses() {
        val overlay = PopupOverlayView(context)
        var picked: Int? = null
        overlay.showModal(layout, 0f, 0f) { picked = it }
        tap(overlay, 900f, 900f)
        assertNull(picked)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun keyPopupDoesNotTakeTouches() {
        val overlay = PopupOverlayView(context)
        overlay.show(layout, 0f, 0f, selected = 0)
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 125f, 175f, 0)
        assertFalse(overlay.onTouchEvent(event))
        event.recycle()
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.KeyboardViewGestureTest" --tests "vn.projectb.keyboard.view.PopupOverlayViewTest"`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'PopupOverlayView'`, `'onPopupCharacter'`, `'showHints'`, `'longPressMs'`.

- [x] **Step 3: Màu chữ phụ và chiều cao ô bảng nhấn giữ**

`KeyboardPalette.kt`: thêm tham số `val hint: Int,` ngay sau `val accent: Int,`, và giá trị trong hai bảng màu (sau dòng `accent` của mỗi bảng):

```kotlin
            hint = 0xFF5F6368.toInt(),
```

(cho `LIGHT`) và

```kotlin
            hint = 0xFF9AA0A6.toInt(),
```

(cho `DARK`).

`res/values/dimens.xml`: thêm dòng

```xml
    <dimen name="popup_cell_height">44dp</dimen>
```

- [x] **Step 4: `PopupOverlayView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import vn.projectb.keyboard.layout.PopupLayout

/**
 * Lớp phủ trên cả thanh trên cùng và bàn phím, vẽ bảng ô nổi (bảng nhấn giữ, chọn màu da, thao tác mục bộ nhớ tạm).
 * Bảng nhấn giữ do [KeyboardView] điều khiển (ngón vẫn thuộc về bàn phím) nên lớp phủ không nhận chạm; bảng
 * [showModal] thì tự nhận chạm: chạm một ô để chọn, chạm ngoài để đóng.
 */
class PopupOverlayView(context: Context) : View(context) {
    private var layout: PopupLayout? = null
    private var offsetX = 0f
    private var offsetY = 0f
    private var selected = -1
    private var onPick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val palette = KeyboardPalette.of(context)
    private val bigText = 22f * density
    private val smallText = 15f * density
    private val gap = 2f * density
    private val radius = 6f * density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val here = IntArray(2)
    private val there = IntArray(2)

    val isShowing: Boolean get() = layout != null

    @VisibleForTesting
    internal val labels: List<String>? get() = layout?.labels

    /** Như chạm vào ô [index] của bảng [showModal]. */
    @VisibleForTesting
    internal fun pick(index: Int) {
        val pick = onPick ?: return
        hide()
        pick(index)
    }

    /** Gốc toạ độ của [view] trong hệ toạ độ của lớp phủ. */
    fun offsetOf(view: View): PointF {
        getLocationInWindow(here)
        view.getLocationInWindow(there)
        return PointF((there[0] - here[0]).toFloat(), (there[1] - here[1]).toFloat())
    }

    /** [layout] tính theo hệ toạ độ có gốc ở ([offsetX], [offsetY]) của lớp phủ. */
    fun show(layout: PopupLayout, offsetX: Float, offsetY: Float, selected: Int) {
        this.layout = layout
        this.offsetX = offsetX
        this.offsetY = offsetY
        this.selected = selected
        onPick = null
        invalidate()
    }

    fun select(index: Int) {
        if (selected == index) return
        selected = index
        invalidate()
    }

    fun showModal(layout: PopupLayout, offsetX: Float, offsetY: Float, onPick: (Int) -> Unit) {
        show(layout, offsetX, offsetY, selected = -1)
        this.onPick = onPick
    }

    fun hide() {
        if (layout == null) return
        layout = null
        onPick = null
        selected = -1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        rect.set(offsetX + l.left - gap, offsetY + l.top - gap, offsetX + l.left + l.width + gap, offsetY + l.top + l.height + gap)
        fill.color = palette.divider
        canvas.drawRoundRect(rect, radius, radius, fill)
        for (i in l.labels.indices) {
            val cell = l.cell(i)
            rect.set(offsetX + cell.left + gap, offsetY + cell.top + gap, offsetX + cell.right - gap, offsetY + cell.bottom - gap)
            fill.color = if (i == selected) palette.accent else palette.key
            canvas.drawRoundRect(rect, radius, radius, fill)
            val label = l.labels[i]
            textPaint.color = palette.text
            // Nhãn chữ (Ghim, Xoá) dài hơn một ký tự nên nhỏ hơn để vừa ô.
            textPaint.textSize = if (label.codePointCount(0, label.length) > 2) smallText else bigText
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pick = onPick ?: return false
        val l = layout ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val x = event.x - offsetX
                val y = event.y - offsetY
                val inside = x >= l.left && x < l.left + l.width && y >= l.top && y < l.top + l.height
                val index = if (inside) l.indexAt(x, y) else -1
                hide()
                if (index >= 0) pick(index)
            }
            MotionEvent.ACTION_CANCEL -> hide()
        }
        return true
    }
}
```

(Nhãn emoji có màu da là hai code point, vẫn dùng cỡ lớn; nhãn "📌 Ghim" có nhiều code point nên dùng cỡ nhỏ.)

- [x] **Step 5: `KeyboardView.kt` (thay toàn bộ)**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale
import kotlin.math.roundToInt
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.KeyRepeat
import vn.projectb.keyboard.input.KeyTouchHandler
import vn.projectb.keyboard.input.KeyTouchHandler.Action
import vn.projectb.keyboard.input.KeyTouchHandler.LongPress
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.KeyboardGeometry
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.PlacedKey
import vn.projectb.keyboard.layout.PopupLayout

class KeyboardView(context: Context) : View(context) {
    interface Listener {
        fun onKey(key: KeySpec)

        /** Trả về true nếu đã xử lý nhấn giữ; khi đó thả tay sẽ không gõ phím nữa. */
        fun onKeyLongPress(key: KeySpec): Boolean

        /** Chọn [text] trong bảng nhấn giữ của [key]; đã viết hoa nếu bàn phím đang viết hoa. */
        fun onPopupCharacter(key: KeySpec, text: String)

        /** Vuốt trên phím cách: dời con trỏ [steps] bước, âm là sang trái. */
        fun onCursorSwipe(steps: Int)

        /** Vuốt trái từ phím xoá thêm một nấc: xoá thêm một từ. */
        fun onDeleteWordSwipe()
    }

    data class State(
        val layout: LayoutSpec,
        val uppercase: Boolean,
        val shiftMode: ShiftState.Mode,
        val spaceLabel: String,
        val enterLabel: String,
        val showHints: Boolean = false,
        /** Trang sửa văn bản đang ở chế độ chọn: phím mũi tên mở rộng vùng chọn. */
        val selecting: Boolean = false,
    )

    var listener: Listener? = null

    /** Lớp phủ vẽ bảng nhấn giữ; null thì nhấn giữ phím có bảng được hỏi listener như phím thường. */
    var popupOverlay: PopupOverlayView? = null

    var longPressMs: Long = DEFAULT_LONG_PRESS_MS

    private var state: State? = null
    private var geometry: KeyboardGeometry? = null
    private var labels: Map<KeySpec, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private val rowHeight = resources.getDimension(R.dimen.key_row_height)
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private val gap = 3f * density
    private val radius = 6f * density
    private val hintInset = 5f * density
    private val palette = KeyboardPalette.of(context)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintTextSize = 10f * density
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = hintTextSize
        color = palette.hint
    }
    private val rect = RectF()

    private val touch = KeyTouchHandler(
        touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        cursorStep = CURSOR_STEP_DP * density,
        deleteStep = DELETE_STEP_DP * density,
    )
    private var pointerId = -1
    private var popup: PopupLayout? = null
    private var popupKey: KeySpec? = null
    private var popupSelected = 0

    /** Inset thanh điều hướng hiện tại (xem [NavigationBarInset]), null nếu chưa biết; khi đó dùng bản insets gửi tới view. */
    @VisibleForTesting
    internal var currentNavInset: () -> Int? = { NavigationBarInset.current(this) }

    private val longPress = Runnable { dispatch(touch.longPressTimeout(::resolveLongPress)) }
    private var repeatingKey: PlacedKey? = null
    private var repeatStartedAt = 0L
    private val repeat = object : Runnable {
        override fun run() {
            val key = repeatingKey ?: return
            listener?.onKey(key.spec)
            postDelayed(this, KeyRepeat.intervalMs(SystemClock.uptimeMillis() - repeatStartedAt))
        }
    }

    // Cửa sổ IME vẽ cả dưới thanh điều hướng (nút ẩn/đổi bàn phím nằm đè lên hàng dưới cùng), nên chừa phần inset đó
    // dưới hàng phím; nền vẫn tô kín vì onDraw tô cả vùng đó.
    private var navInset = 0

    /** Khoảng chừa cho thanh điều hướng dưới hàng phím; các bảng thay chỗ bàn phím (emoji, bộ nhớ tạm) chừa đúng chừng ấy. */
    val navigationInset: Int get() = navInset

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            updateNavInset(insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    /**
     * Đọc lại inset thanh điều hướng và xin cửa sổ gửi lại insets. Gọi mỗi khi bàn phím hiện ra: insets có thể đã đổi
     * lúc bàn phím ẩn (mở khoá máy, xoay, đổi kiểu điều hướng) mà bản gửi tới view bị lỡ.
     */
    fun refreshInsets() {
        currentNavInset()?.let(::updateNavInset)
        ViewCompat.requestApplyInsets(this)
    }

    private fun updateNavInset(bottom: Int) {
        if (bottom == navInset) return
        navInset = bottom
        requestLayout()
    }

    fun setState(newState: State) {
        val layoutChanged = state?.layout != newState.layout
        state = newState
        // Tính nhãn một lần mỗi khi state đổi để onDraw không phải cấp phát chuỗi mới ở mỗi khung hình.
        labels = newState.layout.rows.flatMap { it.keys }.associateWith { labelFor(it, newState) }
        if (layoutChanged) {
            // Bố cục đổi giữa lúc giữ phím (vd. bấm ?123 bằng ngón thứ hai): phím đang giữ không còn nữa.
            dispatch(touch.cancel())
            geometry = null
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        // Lấy insets hiện tại của cửa sổ mỗi lần đo, không chỉ tin bản gửi gần nhất: bản gửi có thể bị lỡ.
        currentNavInset()?.let { navInset = it }
        val height = (rows * rowHeight).roundToInt() + navInset
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        geometry = null
    }

    private fun currentGeometry(): KeyboardGeometry? {
        val layout = state?.layout ?: return null
        if (width == 0) return null
        return geometry ?: KeyboardGeometry(layout, width.toFloat(), rowHeight).also { geometry = it }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val s = state ?: return
        val g = currentGeometry() ?: return
        val pressed = touch.pressed
        for (key in g.keys) {
            val b = key.bounds
            rect.set(b.left + gap, b.top + gap, b.right - gap, b.bottom - gap)
            keyPaint.color = fillFor(key, key == pressed, s)
            canvas.drawRoundRect(rect, radius, radius, keyPaint)
            drawLabel(canvas, labels[key.spec].orEmpty(), key.spec)
            if (s.showHints) {
                key.spec.hint?.let { canvas.drawText(it, rect.right - hintInset, rect.top + hintInset + hintTextSize, hintPaint) }
            }
            if (key.spec.code == KeyCode.SHIFT && s.shiftMode == ShiftState.Mode.LOCKED) drawLockBar(canvas)
        }
    }

    private fun fillFor(key: PlacedKey, pressed: Boolean, s: State): Int = when {
        pressed -> palette.pressed
        key.spec.code == KeyCode.SHIFT && s.shiftMode != ShiftState.Mode.OFF -> palette.accent
        key.spec.code == KeyCode.SELECT && s.selecting -> palette.accent
        key.spec.code == KeyCode.CHAR || key.spec.code == KeyCode.SPACE -> palette.key
        else -> palette.functionKey
    }

    private fun drawLabel(canvas: Canvas, label: String, spec: KeySpec) {
        textPaint.color = palette.text
        val big = spec.code == KeyCode.CHAR && label.length == 1
        textPaint.textSize = (if (big) 22f else 15f) * density
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }

    // Ký hiệu ⇪ khó phân biệt với ⇧ ở cỡ chữ nhỏ, nên Caps Lock thêm một gạch dưới để nhìn là biết.
    private fun drawLockBar(canvas: Canvas) {
        val halfWidth = 8f * density
        val top = rect.centerY() + 11f * density
        keyPaint.color = palette.text
        canvas.drawRoundRect(rect.centerX() - halfWidth, top, rect.centerX() + halfWidth, top + 2f * density, density, density, keyPaint)
    }

    private fun labelFor(spec: KeySpec, s: State): String = when (spec.code) {
        KeyCode.CHAR -> spec.label.orEmpty().let { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        KeyCode.SHIFT -> if (s.shiftMode == ShiftState.Mode.LOCKED) "⇪" else "⇧"
        KeyCode.BACKSPACE -> "⌫"
        KeyCode.ENTER -> s.enterLabel
        KeyCode.SPACE -> s.spaceLabel
        KeyCode.SYMBOLS -> "?123"
        KeyCode.SYMBOLS_SHIFT -> "=\\<"
        KeyCode.ALPHABET -> "ABC"
        KeyCode.LANGUAGE -> "🌐"
        KeyCode.LEFT -> "←"
        KeyCode.RIGHT -> "→"
        KeyCode.UP -> "↑"
        KeyCode.DOWN -> "↓"
        KeyCode.HOME -> "⇤ Đầu dòng"
        KeyCode.END -> "Cuối dòng ⇥"
        KeyCode.SELECT -> if (s.selecting) "Đang chọn" else "Chọn"
        KeyCode.SELECT_ALL -> "Chọn hết"
        KeyCode.COPY -> "Chép"
        KeyCode.CUT -> "Cắt"
        KeyCode.PASTE -> "Dán"
    }

    // Quyết định gõ/lặp/nhấn giữ/vuốt nằm ở KeyTouchHandler; view chỉ chuyển sự kiện chạm, hẹn giờ và làm theo kết quả.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Ngón thứ hai chạm xuống thì phím của ngón trước được gõ luôn, để gõ nhanh hai ngón không mất chữ.
                if (touch.isActive) dispatch(touch.up())
                val index = event.actionIndex
                val x = event.getX(index)
                val key = currentGeometry()?.keyAt(x, event.getY(index)) ?: return true
                pointerId = event.getPointerId(index)
                dispatch(touch.down(key, x))
                restartLongPress()
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(pointerId)
                if (index >= 0) {
                    val x = event.getX(index)
                    val y = event.getY(index)
                    val inside = x >= 0f && y >= 0f && x < width && y < height
                    dispatch(touch.move(x, y, inside) { px, py -> currentGeometry()?.keyAt(px, py) })
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == pointerId) dispatch(touch.up())
            }
            MotionEvent.ACTION_CANCEL -> dispatch(touch.cancel())
        }
        return true
    }

    private fun dispatch(actions: List<Action>) {
        for (action in actions) {
            when (action) {
                is Action.Fire -> listener?.onKey(action.key.spec)
                is Action.Slide -> restartLongPress()
                is Action.StartRepeat -> startRepeat(action.key)
                Action.StopRepeat -> stopRepeat()
                is Action.MoveCursor -> {
                    listener?.onCursorSwipe(action.steps)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                Action.DeleteWord -> {
                    listener?.onDeleteWordSwipe()
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                is Action.OpenPopup -> openPopup(action.key)
                is Action.PopupMove -> movePopup(action.x, action.y)
                Action.PopupCommit -> commitPopup()
                Action.PopupDismiss -> closePopup()
            }
        }
        if (!touch.awaitingLongPress) removeCallbacks(longPress)
        if (!touch.isActive) pointerId = -1
        invalidate()
    }

    private fun restartLongPress() {
        removeCallbacks(longPress)
        if (touch.awaitingLongPress) postDelayed(longPress, longPressMs)
    }

    private fun resolveLongPress(key: PlacedKey): LongPress = when {
        key.spec.popup.isNotEmpty() && popupOverlay != null -> LongPress.POPUP
        listener?.onKeyLongPress(key.spec) == true -> LongPress.CONSUMED
        else -> LongPress.NONE
    }

    private fun startRepeat(key: PlacedKey) {
        repeatingKey = key
        repeatStartedAt = SystemClock.uptimeMillis()
        removeCallbacks(repeat)
        postDelayed(repeat, KeyRepeat.intervalMs(0))
    }

    private fun stopRepeat() {
        repeatingKey = null
        removeCallbacks(repeat)
    }

    private fun openPopup(key: PlacedKey) {
        val overlay = popupOverlay ?: return
        val s = state ?: return
        val labels = key.spec.popup.map { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        val offset = overlay.offsetOf(this)
        val unit = (key.bounds.right - key.bounds.left) / key.spec.width
        // minTop: mép trên của lớp phủ tính theo toạ độ bàn phím; cửa sổ IME không vẽ được cao hơn.
        val layout = PopupLayout(labels, key.bounds, unit, popupCellHeight, width.toFloat(), minTop = -offset.y)
        popup = layout
        popupKey = key.spec
        popupSelected = 0
        overlay.show(layout, offset.x, offset.y, popupSelected)
    }

    private fun movePopup(x: Float, y: Float) {
        val layout = popup ?: return
        val index = layout.indexAt(x, y)
        if (index == popupSelected) return
        popupSelected = index
        popupOverlay?.select(index)
    }

    private fun commitPopup() {
        val layout = popup
        val key = popupKey
        val index = popupSelected
        closePopup()
        if (layout != null && key != null) listener?.onPopupCharacter(key, layout.labels[index])
    }

    private fun closePopup() {
        popup = null
        popupKey = null
        popupSelected = 0
        popupOverlay?.hide()
    }

    override fun onDetachedFromWindow() {
        // IME ẩn giữa lúc đang giữ phím thì runnable lặp xoá/nhấn giữ không được chạy tiếp, bảng nhấn giữ phải đóng.
        dispatch(touch.cancel())
        stopRepeat()
        closePopup()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DEFAULT_LONG_PRESS_MS = 400L

        // Một ký tự mỗi 12dp: vuốt hết bề ngang phím cách (khoảng 140dp) dời được hơn chục ký tự.
        const val CURSOR_STEP_DP = 12f

        // Xoá không hoàn tác được nên mỗi từ cần vuốt thêm một đoạn rõ ràng.
        const val DELETE_STEP_DP = 40f
    }
}
```

- [x] **Step 6: Service vẫn biên dịch được**

Trong `ProjectBImeService`, thêm ba hàm của `KeyboardView.Listener` ngay sau `onKeyLongPress` (Task 17 thay bằng xử lý thật):

```kotlin
    override fun onPopupCharacter(key: KeySpec, text: String) = Unit

    override fun onCursorSwipe(steps: Int) = Unit

    override fun onDeleteWordSwipe() = Unit
```

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard` (kể cả `ViewMetricsTest`, `ProjectBImeServiceTest`, `NavigationBarInsetTest`).

Nếu `holdingBackspaceRepeatsUntilRelease` chỉ thấy một lần xoá: kiểm tra Robolectric đang ở chế độ looper PAUSED (mặc định của 4.14) và `idleFor` có chạy các `postDelayed`.

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/PopupOverlayView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardPalette.kt android/keyboard/src/main/res/values/dimens.xml android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewGestureTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/PopupOverlayViewTest.kt
git commit -m "feat(keyboard): bảng nhấn giữ trên lớp phủ, chữ phụ ở góc phím, vuốt dấu cách và phím xoá

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 11: Công cụ `:tools:emojidata`

Công cụ JVM đọc dữ liệu Unicode đã tải về (Task 12) và ghi `assets/emoji/emoji.tsv`. Mỗi dòng của file kết quả:

```
<nhóm>\t<emoji gốc>\t<các bản màu da, cách nhau bằng dấu cách>\t<từ khoá vi, cách nhau bằng |>\t<từ khoá en, cách nhau bằng |>
```

Dòng bắt đầu bằng `#` là chú thích. Chỉ giữ emoji `fully-qualified`, bỏ nhóm `Component`. Bản màu da chỉ giữ loại một màu (hai người khác màu da thì bỏ) và gộp vào emoji gốc. Từ khoá lấy từ `tts` rồi `default` của CLDR annotations và annotationsDerived, viết thường, không trùng. Tra từ khoá bằng emoji đã bỏ U+FE0F, vì CLDR ghi `☺` còn emoji-test ghi `☺️`.

**Files:**
- Modify: `android/settings.gradle.kts` (thêm `:tools:emojidata`)
- Modify: `.gitignore` ở gốc repo (thêm `android/tools/emojidata/source/`)
- Create: `android/tools/emojidata/build.gradle.kts`
- Create: `android/tools/emojidata/src/main/kotlin/vn/projectb/emojidata/EmojiTestParser.kt`, `SkinTones.kt`, `Annotations.kt`, `EmojiTsv.kt`, `Main.kt`
- Test: `android/tools/emojidata/src/test/kotlin/vn/projectb/emojidata/EmojiTestParserTest.kt`, `SkinTonesTest.kt`, `AnnotationsTest.kt`, `EmojiTsvTest.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Khung module**

`android/settings.gradle.kts`: sửa dòng `include(...)` thành

```kotlin
include(":core:vietnamese", ":core:suggest", ":core:data", ":keyboard", ":app", ":tools:dictbuilder", ":tools:emojidata")
```

`.gitignore` (gốc repo), thêm vào cuối:

```gitignore

# Dữ liệu Unicode tải về để dựng emoji.tsv (dựng lại được)
android/tools/emojidata/source/
```

`android/tools/emojidata/build.gradle.kts`:

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("vn.projectb.emojidata.MainKt")
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
```

- [x] **Step 2: Viết test**

`EmojiTestParserTest.kt`:

```kotlin
package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class EmojiTestParserTest {
    @Test
    fun keepsOnlyFullyQualifiedWithTheirGroup() {
        val sample = """
            # group: Smileys & Emotion

            # subgroup: face-smiling
            1F600                                                  ; fully-qualified     # 😀 E1.0 grinning face
            263A FE0F                                              ; fully-qualified     # ☺️ E0.6 smiling face
            263A                                                   ; unqualified         # ☺ E0.6 smiling face

            # group: Component
            1F3FB                                                  ; component           # 🏻 E1.0 light skin tone
        """.trimIndent()
        assertEquals(
            listOf(EmojiEntry("Smileys & Emotion", "😀"), EmojiEntry("Smileys & Emotion", "☺️")),
            EmojiTestParser.parse(sample.lineSequence()),
        )
    }
}
```

`SkinTonesTest.kt`:

```kotlin
package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class SkinTonesTest {
    private fun cp(vararg codes: Int) = codes.joinToString("") { String(Character.toChars(it)) }

    private val people = "People & Body"
    private val wave = cp(0x1F44B)
    private val point = cp(0x261D, 0xFE0F)
    private val holding = cp(0x1F9D1, 0x200D, 0x1F91D, 0x200D, 0x1F9D1)

    @Test
    fun groupsSingleToneVariantsUnderTheirBase() {
        val entries = listOf(
            EmojiEntry(people, wave),
            EmojiEntry(people, cp(0x1F44B, 0x1F3FB)),
            EmojiEntry(people, cp(0x1F44B, 0x1F3FD)),
            EmojiEntry(people, point),
            // Bản màu da của ☝️ không có FE0F.
            EmojiEntry(people, cp(0x261D, 0x1F3FB)),
            EmojiEntry(people, holding),
            EmojiEntry(people, cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FB)),
            // Hai người khác màu da: bỏ.
            EmojiEntry(people, cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FC)),
        )
        assertEquals(
            listOf(
                EmojiItem(people, wave, listOf(cp(0x1F44B, 0x1F3FB), cp(0x1F44B, 0x1F3FD))),
                EmojiItem(people, point, listOf(cp(0x261D, 0x1F3FB))),
                EmojiItem(people, holding, listOf(cp(0x1F9D1, 0x1F3FB, 0x200D, 0x1F91D, 0x200D, 0x1F9D1, 0x1F3FB))),
            ),
            SkinTones.group(entries),
        )
    }

    @Test
    fun dropsComponentGroupAndOrphanTones() {
        val entries = listOf(
            EmojiEntry("Component", cp(0x1F3FB)),
            EmojiEntry(people, cp(0x1F44D, 0x1F3FB)),
        )
        assertEquals(emptyList(), SkinTones.group(entries))
    }
}
```

`AnnotationsTest.kt`:

```kotlin
package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationsTest {
    @Test
    fun readsTtsThenDefaultLowercasedWithoutDuplicates() {
        val json = """
            {"annotations":{"identity":{"language":"vi"},"annotations":{
              "☺":{"default":["Mặt","cười","mặt cười"],"tts":["mặt cười"]},
              "😀":{"default":["cười"],"tts":["mặt cười toe toét"]}
            }}}
        """.trimIndent()
        assertEquals(
            mapOf("☺" to listOf("mặt cười", "mặt", "cười"), "😀" to listOf("mặt cười toe toét", "cười")),
            Annotations.parse(json),
        )
    }

    @Test
    fun readsDerivedFileAndDropsVariationSelectorFromKeys() {
        // Khoá là U+2764 U+FE0F U+200D U+1F525; JSON tự giải mã các mã thoát.
        val json = """{"annotationsDerived":{"annotations":{"\u2764\uFE0F\u200D\uD83D\uDD25":{"default":["tim"],"tts":["trái tim bốc lửa"]}}}}"""
        assertEquals(mapOf("\u2764\u200D\uD83D\uDD25" to listOf("trái tim bốc lửa", "tim")), Annotations.parse(json))
    }

    @Test
    fun mergeKeepsOrderAndDropsDuplicates() {
        val merged = Annotations.merge(mapOf("😀" to listOf("cười")), mapOf("😀" to listOf("cười", "vui"), "👋" to listOf("chào")))
        assertEquals(mapOf("😀" to listOf("cười", "vui"), "👋" to listOf("chào")), merged)
    }
}
```

`EmojiTsvTest.kt`:

```kotlin
package vn.projectb.emojidata

import kotlin.test.Test
import kotlin.test.assertEquals

class EmojiTsvTest {
    @Test
    fun writesOneLinePerEmojiLookingUpKeywordsWithoutVariationSelector() {
        val items = listOf(
            EmojiItem("Smileys & Emotion", "☺️", emptyList()),
            EmojiItem("People & Body", "👋", listOf("👋🏻", "👋🏽")),
        )
        val vi = mapOf("☺" to listOf("mặt cười", "vui|vẻ"), "👋" to listOf("vẫy tay"))
        val en = mapOf("👋" to listOf("waving\thand"))
        val lines = EmojiTsv.write(items, vi, en, source = "thử").lines().filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals(
            listOf(
                "Smileys & Emotion\t☺️\t\tmặt cười|vui vẻ\t",
                "People & Body\t👋\t👋🏻 👋🏽\tvẫy tay\twaving hand",
            ),
            lines,
        )
    }
}
```

- [x] **Step 3: Chạy test, xác nhận fail**

Run: `GW :tools:emojidata:test`
Expected: FAIL, lỗi biên dịch `Unresolved reference 'EmojiTestParser'` (và các lớp khác).

- [x] **Step 4: `EmojiTestParser.kt`**

```kotlin
package vn.projectb.emojidata

data class EmojiEntry(val group: String, val emoji: String)

/** Đọc `emoji-test.txt` của Unicode: chỉ lấy emoji fully-qualified, theo đúng thứ tự trong file (thứ tự của CLDR). */
object EmojiTestParser {
    fun parse(lines: Sequence<String>): List<EmojiEntry> {
        var group = ""
        val out = ArrayList<EmojiEntry>()
        for (line in lines) {
            if (line.startsWith("# group:")) {
                group = line.substringAfter(':').trim()
                continue
            }
            if (line.isBlank() || line.startsWith("#")) continue
            val fields = line.substringBefore('#').split(';')
            if (fields.size < 2 || fields[1].trim() != "fully-qualified") continue
            val emoji = fields[0].trim().split(' ').filter { it.isNotEmpty() }
                .joinToString("") { String(Character.toChars(it.toInt(16))) }
            out += EmojiEntry(group, emoji)
        }
        return out
    }
}
```

- [x] **Step 5: `SkinTones.kt`**

```kotlin
package vn.projectb.emojidata

data class EmojiItem(val group: String, val emoji: String, val tones: List<String>)

object SkinTones {
    private const val COMPONENT = "Component"
    private val MODIFIERS = 0x1F3FB..0x1F3FF

    /**
     * Gộp bản màu da vào emoji gốc. Chỉ nhận bản một màu: bản hai người khác màu da cần bảng chọn hai bước, chưa làm.
     * Bản màu da không có emoji gốc đứng trước (không xảy ra với dữ liệu thật) thì bỏ.
     */
    fun group(entries: List<EmojiEntry>): List<EmojiItem> {
        val items = LinkedHashMap<String, EmojiItem>()
        // Bản màu da của ☝️ là ☝🏻, không có FE0F: tra theo emoji đã bỏ FE0F.
        val byLooseBase = HashMap<String, String>()
        for (entry in entries) {
            if (entry.group == COMPONENT) continue
            val modifiers = entry.emoji.codePoints().filter { it in MODIFIERS }.toArray()
            if (modifiers.isEmpty()) {
                items[entry.emoji] = EmojiItem(entry.group, entry.emoji, emptyList())
                byLooseBase[loose(entry.emoji)] = entry.emoji
                continue
            }
            if (modifiers.distinct().size != 1) continue
            val base = byLooseBase[loose(withoutModifiers(entry.emoji))] ?: continue
            val item = items.getValue(base)
            items[base] = item.copy(tones = item.tones + entry.emoji)
        }
        return items.values.toList()
    }

    private fun withoutModifiers(emoji: String): String {
        val out = StringBuilder()
        emoji.codePoints().filter { it !in MODIFIERS }.forEach { out.appendCodePoint(it) }
        return out.toString()
    }

    private fun loose(emoji: String) = emoji.replace("️", "")
}
```

- [x] **Step 6: `Annotations.kt`**

```kotlin
package vn.projectb.emojidata

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Đọc `annotations.json`/`annotationsDerived` của kho unicode-org/cldr-json. Khoá là emoji đã bỏ U+FE0F. */
object Annotations {
    fun parse(json: String): Map<String, List<String>> {
        val root = Json.parseToJsonElement(json).jsonObject
        val section = (root["annotations"] ?: root["annotationsDerived"])?.jsonObject
            ?: error("Không phải file annotations của cldr-json")
        val annotations = section["annotations"]?.jsonObject ?: error("Thiếu mục annotations")
        val out = LinkedHashMap<String, List<String>>()
        for ((emoji, value) in annotations) {
            val obj = value.jsonObject
            // tts là tên đầy đủ (mặt cười toe toét) nên đứng trước các từ khoá ngắn.
            val words = (strings(obj, "tts") + strings(obj, "default"))
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .distinct()
            out[emoji.replace("️", "")] = words
        }
        return out
    }

    fun merge(vararg maps: Map<String, List<String>>): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for (map in maps) {
            for ((emoji, words) in map) out[emoji] = (out[emoji].orEmpty() + words).distinct()
        }
        return out
    }

    private fun strings(obj: JsonObject, key: String): List<String> =
        (obj[key] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
}
```

- [x] **Step 7: `EmojiTsv.kt`**

```kotlin
package vn.projectb.emojidata

object EmojiTsv {
    /** [source] ghi vào dòng chú thích đầu file: phiên bản dữ liệu đã dùng. */
    fun write(items: List<EmojiItem>, vi: Map<String, List<String>>, en: Map<String, List<String>>, source: String): String =
        buildString {
            append("# ProjectB emoji: nhóm<TAB>emoji<TAB>màu da<TAB>từ khoá vi (|)<TAB>từ khoá en (|)\n")
            append("# ").append(source).append('\n')
            for (item in items) {
                val key = item.emoji.replace("️", "")
                append(item.group).append('\t')
                append(item.emoji).append('\t')
                append(item.tones.joinToString(" ")).append('\t')
                append(keywords(vi[key])).append('\t')
                append(keywords(en[key])).append('\n')
            }
        }

    // Tab và | là dấu phân cách của file: trong từ khoá thì thay bằng dấu cách.
    private fun keywords(words: List<String>?): String =
        words.orEmpty().joinToString("|") { it.replace('\t', ' ').replace('|', ' ') }
}
```

- [x] **Step 8: `Main.kt`**

```kotlin
package vn.projectb.emojidata

import java.io.File

/**
 * Dựng emoji.tsv. Tham số: thư mục nguồn (mặc định `source`) và file kết quả (mặc định asset của bàn phím).
 * Thư mục nguồn cần: emoji-test.txt, annotations-vi.json, annotationsDerived-vi.json, annotations-en.json,
 * annotationsDerived-en.json (xem Task 12 của kế hoạch M2b).
 */
fun main(args: Array<String>) {
    val source = File(args.getOrElse(0) { "source" })
    val output = File(args.getOrElse(1) { "../../keyboard/src/main/assets/emoji/emoji.tsv" })
    val testFile = File(source, "emoji-test.txt")
    val items = SkinTones.group(testFile.useLines { EmojiTestParser.parse(it).toList() })
    fun annotations(language: String) = Annotations.merge(
        Annotations.parse(File(source, "annotations-$language.json").readText()),
        Annotations.parse(File(source, "annotationsDerived-$language.json").readText()),
    )
    val vi = annotations("vi")
    val en = annotations("en")
    val version = testFile.useLines { lines -> lines.firstOrNull { it.startsWith("# Version:") } }
        ?.substringAfter(':')?.trim() ?: "?"
    output.parentFile.mkdirs()
    output.writeText(EmojiTsv.write(items, vi, en, "Unicode emoji-test.txt $version; CLDR annotations vi, en (cldr-json)"))
    val missingVi = items.count { vi[it.emoji.replace("️", "")].isNullOrEmpty() }
    println("Đã ghi ${items.size} emoji (${items.sumOf { it.tones.size }} bản màu da) vào ${output.path}")
    println("Thiếu từ khoá tiếng Việt: $missingVi")
}
```

- [x] **Step 9: Chạy test, xác nhận pass**

Run: `GW :tools:emojidata:test`
Expected: PASS (6 test).

- [x] **Step 10: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/settings.gradle.kts .gitignore android/tools/emojidata/build.gradle.kts android/tools/emojidata/src
git commit -m "feat(tools): công cụ emojidata dựng emoji.tsv từ emoji-test.txt và chú giải CLDR

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 12: Tải dữ liệu Unicode và dựng `emoji.tsv`

Người dùng đã cho phép tải dữ liệu emoji của Unicode khi duyệt kế hoạch. Chỉ tải đúng sáu URL dưới đây, vào thư mục nguồn đã bị `.gitignore`. Lỗi mạng thì dừng lại và báo người dùng, đừng tìm nguồn khác.

**Files:**
- Create: `android/keyboard/src/main/assets/emoji/emoji.tsv` (công cụ sinh ra)
- Create: `android/keyboard/src/main/assets/emoji/LICENSE-UNICODE.txt` (chép từ `license.txt` của Unicode)
- Create: `android/keyboard/src/main/assets/emoji/NOTICE.txt`

**Phụ thuộc:** Task 11.

- [x] **Step 1: Tải dữ liệu**

```bash
cd "/e/Personal Project/ProjectB/android/tools/emojidata" && mkdir -p source && cd source
curl -fsSL -o emoji-test.txt https://unicode.org/Public/emoji/latest/emoji-test.txt
curl -fsSL -o annotations-vi.json https://raw.githubusercontent.com/unicode-org/cldr-json/main/cldr-json/cldr-annotations-full/annotations/vi/annotations.json
curl -fsSL -o annotationsDerived-vi.json https://raw.githubusercontent.com/unicode-org/cldr-json/main/cldr-json/cldr-annotations-derived-full/annotationsDerived/vi/annotations.json
curl -fsSL -o annotations-en.json https://raw.githubusercontent.com/unicode-org/cldr-json/main/cldr-json/cldr-annotations-full/annotations/en/annotations.json
curl -fsSL -o annotationsDerived-en.json https://raw.githubusercontent.com/unicode-org/cldr-json/main/cldr-json/cldr-annotations-derived-full/annotationsDerived/en/annotations.json
curl -fsSL -o unicode-license.txt https://www.unicode.org/license.txt
ls -la
```

Expected: sáu file, không file nào rỗng; `head -8 emoji-test.txt` có dòng `# Version:`.

- [x] **Step 2: Dựng `emoji.tsv`**

Run: `GW :tools:emojidata:run --args="source ../../keyboard/src/main/assets/emoji/emoji.tsv"`
Expected: in `Đã ghi N emoji (...) vào ...` với N khoảng 1.800 đến 2.000; số thiếu từ khoá tiếng Việt chỉ vài chục (chủ yếu emoji mới nhất).

Kiểm tra:

```bash
cd "/e/Personal Project/ProjectB/android/keyboard/src/main/assets/emoji"
head -4 emoji.tsv
cut -f1 emoji.tsv | grep -v '^#' | sort | uniq -c
ls -la emoji.tsv
```

Expected: 9 nhóm (Smileys & Emotion, People & Body, Animals & Nature, Food & Drink, Travel & Places, Activities, Objects, Symbols, Flags), file dưới 1 MB.

- [x] **Step 3: Giấy phép và ghi chú nguồn**

```bash
cp "/e/Personal Project/ProjectB/android/tools/emojidata/source/unicode-license.txt" "/e/Personal Project/ProjectB/android/keyboard/src/main/assets/emoji/LICENSE-UNICODE.txt"
```

`android/keyboard/src/main/assets/emoji/NOTICE.txt`:

```
Dữ liệu emoji trong emoji.tsv được dựng từ dữ liệu của Unicode, Inc.:
- emoji-test.txt (Unicode Emoji; phiên bản ghi ở dòng chú thích thứ hai của emoji.tsv)
  https://unicode.org/Public/emoji/latest/emoji-test.txt
- CLDR annotations và annotationsDerived cho tiếng Việt (vi) và tiếng Anh (en), qua kho unicode-org/cldr-json
  https://github.com/unicode-org/cldr-json

Giấy phép: Unicode License v3, toàn văn trong LICENSE-UNICODE.txt.

Dữ liệu đã được biến đổi: chỉ giữ emoji fully-qualified, bỏ nhóm Component, gộp các bản một màu da vào
emoji gốc (bỏ bản hai người khác màu da), từ khoá viết thường và bỏ trùng.

Danh sách kaomoji của bàn phím (Kaomoji.kt) do ProjectB tự soạn, không lấy từ nguồn này.
```

- [x] **Step 4: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git status --short android/tools/emojidata
git add android/keyboard/src/main/assets/emoji/emoji.tsv android/keyboard/src/main/assets/emoji/LICENSE-UNICODE.txt android/keyboard/src/main/assets/emoji/NOTICE.txt
git commit -m "feat(keyboard): dữ liệu emoji (Unicode emoji-test, CLDR vi/en) kèm giấy phép

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

`git status` ở dòng đầu phải không liệt kê `source/` (đã bị `.gitignore`).

---

### Task 13: `EmojiCatalog` (nhóm, tìm không dấu, ẩn emoji máy không vẽ được) và kaomoji

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/emoji/EmojiCatalog.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/emoji/Kaomoji.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/emoji/EmojiCatalogTest.kt`

**Phụ thuộc:** Task 12 (định dạng và file `emoji.tsv` thật cho test cuối).

Tìm kiếm: chuỗi tìm và từ khoá đều đưa về khoá không dấu (`Toneless.key`: chữ thường, bỏ dấu, `đ` → `d`), nên `cuoi`, `cười`, `CƯỜI` như nhau. Mỗi từ của chuỗi tìm phải khớp ít nhất một từ khoá: trùng cả từ khoá được 3 điểm, là đầu từ khoá được 2, là đầu một chữ trong từ khoá được 1. Cả chuỗi trùng hẳn một từ khoá được cộng thêm 3. Bằng điểm thì giữ thứ tự của CLDR (emoji thông dụng đứng trước).

- [x] **Step 1: Viết test**

```kotlin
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
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.emoji.EmojiCatalogTest"`
Expected: FAIL, `Unresolved reference 'EmojiCatalog'`.

- [x] **Step 3: `EmojiCatalog.kt`**

```kotlin
package vn.projectb.keyboard.emoji

import java.util.EnumMap
import vn.projectb.suggest.Toneless

/** Chín nhóm của Unicode, theo thứ tự trên thanh nhóm. [source] là tên nhóm trong emoji.tsv. */
enum class EmojiGroup(val source: String, val icon: String, val label: String) {
    SMILEYS("Smileys & Emotion", "😀", "Mặt cười và cảm xúc"),
    PEOPLE("People & Body", "👋", "Người và cơ thể"),
    ANIMALS("Animals & Nature", "🐻", "Động vật và thiên nhiên"),
    FOOD("Food & Drink", "🍔", "Đồ ăn thức uống"),
    TRAVEL("Travel & Places", "🚗", "Đi lại và địa điểm"),
    ACTIVITIES("Activities", "⚽", "Hoạt động"),
    OBJECTS("Objects", "💡", "Đồ vật"),
    SYMBOLS("Symbols", "🔣", "Ký hiệu"),
    FLAGS("Flags", "🏁", "Cờ"),
}

/** [tones]: các bản một màu da (sáng đến tối), chỉ những bản máy vẽ được. */
data class Emoji(val base: String, val tones: List<String>, val keywords: List<String>)

class EmojiCatalog private constructor(val groups: Map<EmojiGroup, List<Emoji>>) {
    private val all: List<Emoji> = groups.values.flatten()

    // Dựng sẵn khoá không dấu: tìm chạy lại ở mỗi phím gõ, trên khoảng hai nghìn emoji.
    private val keys: List<List<String>> = all.map { emoji -> emoji.keywords.map(Toneless::key) }
    private val words: List<List<List<String>>> = keys.map { list -> list.map { it.split(' ') } }
    private val byText: Map<String, Emoji> = buildMap {
        for (emoji in all) {
            put(emoji.base, emoji)
            emoji.tones.forEach { put(it, emoji) }
        }
    }

    val size: Int get() = all.size

    /** Emoji gốc của [text] (kể cả bản màu da), để emoji gần đây vẫn mở được bảng màu da. */
    fun find(text: String): Emoji? = byText[text]

    fun search(query: String, limit: Int = MAX_RESULTS): List<Emoji> {
        val whole = Toneless.key(query).trim()
        val tokens = whole.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Emoji, Int>>()
        for (i in all.indices) {
            val score = score(whole, tokens, keys[i], words[i])
            if (score > 0) scored += all[i] to score
        }
        // sortedByDescending giữ thứ tự cũ khi bằng điểm: thứ tự CLDR đặt emoji thông dụng trước.
        return scored.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private fun score(whole: String, tokens: List<String>, keys: List<String>, words: List<List<String>>): Int {
        var total = if (whole in keys) WHOLE_BONUS else 0
        for (token in tokens) {
            var best = 0
            for (k in keys.indices) {
                val s = when {
                    keys[k] == token -> 3
                    keys[k].startsWith(token) -> 2
                    words[k].any { it.startsWith(token) } -> 1
                    else -> 0
                }
                if (s > best) best = s
            }
            if (best == 0) return 0
            total += best
        }
        return total
    }

    companion object {
        const val MAX_RESULTS = 40
        private const val WHOLE_BONUS = 3

        /**
         * Đọc emoji.tsv (xem công cụ `:tools:emojidata`). [canShow]: font của máy vẽ được emoji đó không (bàn phím
         * truyền `Paint.hasGlyph`); emoji gốc không vẽ được thì bỏ hẳn, bản màu da không vẽ được thì bỏ bản đó.
         */
        fun parse(text: String, canShow: (String) -> Boolean = { true }): EmojiCatalog {
            val groups = EnumMap<EmojiGroup, MutableList<Emoji>>(EmojiGroup::class.java)
            for (line in text.lineSequence()) {
                if (line.isBlank() || line.startsWith("#")) continue
                val fields = line.split('\t')
                if (fields.size < 5) continue
                val group = EmojiGroup.entries.firstOrNull { it.source == fields[0] } ?: continue
                val base = fields[1]
                if (!canShow(base)) continue
                val tones = fields[2].split(' ').filter { it.isNotEmpty() && canShow(it) }
                val keywords = (fields[3].split('|') + fields[4].split('|')).filter { it.isNotEmpty() }.distinct()
                groups.getOrPut(group) { ArrayList() } += Emoji(base, tones, keywords)
            }
            return EmojiCatalog(groups)
        }
    }
}
```

Lưu ý test `closerMatchRanksFirst`: `nuoc mat` khớp 😂 (`nước mắt` trùng cả chuỗi: 3 + 2 + 2) cao hơn 😀 (chỉ có `mặt`); `mat cuoi toe` chỉ 😀 có đủ cả ba chữ.

- [x] **Step 4: `Kaomoji.kt`**

```kotlin
package vn.projectb.keyboard.emoji

/** Mặt chữ do ProjectB tự soạn từ ký tự thông dụng; không lấy từ bộ sưu tập nào. */
object Kaomoji {
    val ALL: List<String> = listOf(
        "(^_^)", "(^o^)/", "\\(^o^)/", "(*^▽^*)", "(≧▽≦)", "(✿◠‿◠)", "(｡♥‿♥｡)", "(づ｡◕‿‿◕｡)づ",
        "(•‿•)", "(¬‿¬)", "( ˘▽˘)っ♨", "(=^･ω･^=)", "ʕ•ᴥ•ʔ", "(☞ﾟヮﾟ)☞", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "(⌐■_■)",
        "(ง •̀_•́)ง", "(>_<)", "(-_-)", "(-_-;)", "(T_T)", "(╥﹏╥)", "(｡•́︿•̀｡)", "(；一_一)",
        "(o_O)", "(°ロ°)", "ヽ(°〇°)ﾉ", "(•_•)", "¯\\_(ツ)_/¯", "(ノಠ益ಠ)ノ彡┻━┻", "┬─┬ノ( º _ ºノ)", "(っ˘ω˘ς )",
    )
}
```

- [x] **Step 5: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.emoji.EmojiCatalogTest"`
Expected: PASS.

- [x] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/emoji/EmojiCatalog.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/emoji/Kaomoji.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/emoji/EmojiCatalogTest.kt
git commit -m "feat(keyboard): danh mục emoji theo nhóm, tìm không dấu bằng từ khoá vi/en, kaomoji

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 14: Thanh công cụ, nút chuyển thanh, TalkBack cho thanh gợi ý và thanh công cụ

Thanh trên cùng có một nút vuông bên trái và một vùng nội dung. Vùng nội dung hiện thanh gợi ý, thanh công cụ hoặc thanh tìm emoji theo `TopBarMode`:
- Đang tìm emoji → thanh tìm.
- Đang soạn từ → gợi ý.
- Có gợi ý (đoán từ tiếp theo) và người dùng chưa bấm nút mở thanh công cụ → gợi ý.
- Còn lại → thanh công cụ.

Nút bên trái là `▦` (mở thanh công cụ) khi đang hiện gợi ý, `‹` (quay lại gợi ý) khi đang hiện thanh công cụ mà vẫn có gợi ý, và ẩn trong các trường hợp khác.

**Files:**
- Modify: `android/gradle/libs.versions.toml` (thêm `recyclerview`, `customview`; Task 15, 16 dùng RecyclerView)
- Modify: `android/keyboard/build.gradle.kts` (thêm hai thư viện)
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/TopBarMode.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/CellAccessibility.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarToggleView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt` (TalkBack)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/TopBarModeTest.kt`, `ToolbarViewTest.kt`, `SuggestionStripAccessibilityTest.kt`

**Phụ thuộc:** không. Không chạy cùng đợt với Task 2 (cùng sửa `libs.versions.toml`).

- [x] **Step 1: Thư viện**

`android/gradle/libs.versions.toml`, mục `[versions]` thêm:

```toml
recyclerview = "1.3.2"
customview = "1.1.0"
```

mục `[libraries]` thêm:

```toml
androidx-recyclerview = { group = "androidx.recyclerview", name = "recyclerview", version.ref = "recyclerview" }
androidx-customview = { group = "androidx.customview", name = "customview", version.ref = "customview" }
```

`android/keyboard/build.gradle.kts`, trong `dependencies` thêm sau `implementation(libs.androidx.core.ktx)`:

```kotlin
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.customview)
```

- [x] **Step 2: Viết test**

`TopBarModeTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import kotlin.test.Test
import kotlin.test.assertEquals

class TopBarModeTest {
    private fun mode(searching: Boolean = false, composing: Boolean = false, suggestions: Boolean = false, requested: Boolean = false) =
        TopBarMode.of(searching, composing, suggestions, requested)

    @Test
    fun searchWinsOverEverything() {
        assertEquals(TopBarMode.SEARCH, mode(searching = true, composing = true, suggestions = true))
    }

    @Test
    fun composingAlwaysShowsSuggestions() {
        assertEquals(TopBarMode.SUGGESTIONS, mode(composing = true, requested = true))
    }

    @Test
    fun predictionsShowUntilToolbarIsRequested() {
        assertEquals(TopBarMode.SUGGESTIONS, mode(suggestions = true))
        assertEquals(TopBarMode.TOOLBAR, mode(suggestions = true, requested = true))
    }

    @Test
    fun nothingToSuggestShowsToolbar() {
        assertEquals(TopBarMode.TOOLBAR, mode())
    }
}
```

`ToolbarViewTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ToolbarViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val picked = mutableListOf<ToolbarButton>()

    // 7 nút trên bề rộng 700: mỗi nút 100.
    private val toolbar = ToolbarView(context).apply {
        listener = ToolbarView.Listener { picked += it }
        measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 700, measuredHeight)
    }

    private fun tap(x: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, 10f, 0)
            toolbar.onTouchEvent(event)
            event.recycle()
        }
    }

    @Test
    fun tapPicksButtonUnderFinger() {
        tap(50f)
        tap(150f)
        tap(650f)
        assertEquals(listOf(ToolbarButton.EMOJI, ToolbarButton.CLIPBOARD, ToolbarButton.SETTINGS), picked)
    }

    @Test
    fun talkBackReadsAndClicksButtons() {
        val provider = toolbar.accessibility.getAccessibilityNodeProvider(toolbar)!!
        assertEquals("Biểu tượng cảm xúc", provider.createAccessibilityNodeInfo(0)!!.contentDescription)
        assertEquals("Sticker và GIF (sắp có)", provider.createAccessibilityNodeInfo(2)!!.contentDescription)
        assertTrue(provider.performAction(1, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf(ToolbarButton.CLIPBOARD), picked)
    }
}
```

`SuggestionStripAccessibilityTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.suggest.Suggestion
import vn.projectb.suggest.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SuggestionStripAccessibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun talkBackReadsAndPicksSuggestions() {
        val picked = mutableListOf<String>()
        val strip = SuggestionStripView(context).apply {
            listener = SuggestionStripView.Listener { picked += it.text }
            measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            layout(0, 0, 900, measuredHeight)
            // Gợi ý tốt nhất ở ô giữa (ô 1), thứ hai ở ô 0; ô 2 trống.
            setSuggestions(listOf(Suggestion("không", SuggestionKind.COMPLETION, 1.0), Suggestion("khong", SuggestionKind.TYPED, 0.5)))
        }
        val provider = strip.accessibility.getAccessibilityNodeProvider(strip)!!
        assertEquals("không", provider.createAccessibilityNodeInfo(1)!!.contentDescription)
        assertEquals("khong", provider.createAccessibilityNodeInfo(0)!!.contentDescription)
        assertFalse(provider.performAction(2, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertTrue(provider.performAction(1, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf("không"), picked)
    }
}
```

Nếu `SuggestionKind` không có `COMPLETION`, dùng giá trị khác `TYPED` có trong enum (xem `core/suggest/.../Types.kt`); test chỉ cần hai gợi ý.

- [x] **Step 3: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.TopBarModeTest" --tests "vn.projectb.keyboard.view.ToolbarViewTest" --tests "vn.projectb.keyboard.view.SuggestionStripAccessibilityTest"`
Expected: FAIL, `Unresolved reference 'TopBarMode'`, `'ToolbarView'`, `'accessibility'`.

- [x] **Step 4: `TopBarMode.kt`**

```kotlin
package vn.projectb.keyboard.view

/** Thanh trên cùng đang hiện gì. */
enum class TopBarMode {
    SUGGESTIONS,
    TOOLBAR,
    SEARCH,
    ;

    companion object {
        /**
         * Đang soạn thì luôn hiện gợi ý (người dùng đang cần chọn); hết soạn mà còn đoán từ tiếp theo thì vẫn hiện gợi ý,
         * trừ khi người dùng đã bấm nút mở thanh công cụ.
         */
        fun of(searching: Boolean, composing: Boolean, hasSuggestions: Boolean, toolbarRequested: Boolean): TopBarMode = when {
            searching -> SEARCH
            composing -> SUGGESTIONS
            hasSuggestions && !toolbarRequested -> SUGGESTIONS
            else -> TOOLBAR
        }
    }
}
```

- [x] **Step 5: `CellAccessibility.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper

/**
 * Cho TalkBack đọc và bấm từng ô của một view tự vẽ (thanh gợi ý, thanh công cụ): mỗi ô là một nút ảo có mô tả.
 * [cells] được hỏi lại mỗi lần vì nội dung thanh đổi theo từng phím gõ.
 */
internal class CellAccessibility(
    private val host: View,
    private val cells: () -> List<Cell>,
    private val onClick: (Int) -> Unit,
) : ExploreByTouchHelper(host) {
    data class Cell(val id: Int, val bounds: Rect, val description: String)

    override fun getVirtualViewAt(x: Float, y: Float): Int =
        cells().firstOrNull { it.bounds.contains(x.toInt(), y.toInt()) }?.id ?: INVALID_ID

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        cells().forEach { virtualViewIds += it.id }
    }

    @Suppress("DEPRECATION") // ExploreByTouchHelper vẫn bắt buộc đặt boundsInParent.
    override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        val cell = cells().firstOrNull { it.id == virtualViewId }
        if (cell == null) {
            // Ô vừa biến mất (gợi ý đổi) giữa lúc TalkBack hỏi: vẫn phải trả nút hợp lệ.
            node.contentDescription = ""
            node.setBoundsInParent(Rect())
            return
        }
        node.contentDescription = cell.description
        node.setBoundsInParent(cell.bounds)
        node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        node.isClickable = true
    }

    override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false
        if (cells().none { it.id == virtualViewId }) return false
        onClick(virtualViewId)
        sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
        return true
    }
}
```

- [x] **Step 6: `ToolbarView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.R

/** [ready] = false: tính năng của mốc sau, bấm chỉ báo "sắp có". */
enum class ToolbarButton(val icon: String, val description: String, val ready: Boolean) {
    EMOJI("😊", "Biểu tượng cảm xúc", true),
    CLIPBOARD("📋", "Bộ nhớ tạm", true),
    STICKER("GIF", "Sticker và GIF", false),
    THEME("🎨", "Giao diện", false),
    EDIT("⌶", "Sửa văn bản", true),
    ONE_HANDED("🤏", "Bàn phím một tay", false),
    SETTINGS("⚙", "Cài đặt", true),
}

/** Thanh công cụ thay chỗ thanh gợi ý khi không có gì để gợi ý. */
class ToolbarView(context: Context) : View(context) {
    fun interface Listener {
        fun onToolbarButton(button: ToolbarButton)
    }

    var listener: Listener? = null

    private val buttons = ToolbarButton.entries
    private var pressed = -1

    private val density = resources.displayMetrics.density
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private val palette = KeyboardPalette.of(context)
    private val iconSize = 20f * density
    private val wordSize = 13f * density
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint()
    private val cellRect = Rect()

    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::cells) { index -> listener?.onToolbarButton(buttons[index]) }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(barHeight, heightMeasureSpec))
    }

    private fun cellWidth(): Float = width / buttons.size.toFloat()

    private fun indexAt(x: Float): Int = if (width <= 0) -1 else (x / cellWidth()).toInt().coerceIn(0, buttons.lastIndex)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val cell = cellWidth()
        for ((i, button) in buttons.withIndex()) {
            val left = i * cell
            if (i == pressed) {
                fill.color = palette.pressed
                canvas.drawRect(left, 0f, left + cell, height.toFloat(), fill)
            }
            // "GIF" là chữ, không phải emoji: nhỏ hơn và đậm để cân với các biểu tượng.
            val word = button.icon.length > 2
            iconPaint.textSize = if (word) wordSize else iconSize
            iconPaint.typeface = if (word) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            iconPaint.color = palette.text
            iconPaint.alpha = if (button.ready) 255 else 110
            val baseline = height / 2f - (iconPaint.descent() + iconPaint.ascent()) / 2
            canvas.drawText(button.icon, left + cell / 2, baseline, iconPaint)
        }
    }

    // Chọn khi thả tay trong cùng ô đã chạm, như thanh gợi ý.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = indexAt(event.x)
                if (pressed >= 0) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (pressed >= 0 && !inPressed(event)) clearPressed()
            MotionEvent.ACTION_UP -> {
                val picked = if (pressed >= 0 && inPressed(event)) buttons[pressed] else null
                clearPressed()
                picked?.let { listener?.onToolbarButton(it) }
            }
            MotionEvent.ACTION_CANCEL -> clearPressed()
        }
        return true
    }

    private fun inPressed(event: MotionEvent): Boolean =
        event.y >= 0f && event.y < height && event.x >= 0f && event.x < width && indexAt(event.x) == pressed

    private fun clearPressed() {
        if (pressed < 0) return
        pressed = -1
        invalidate()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val cell = cellWidth()
        return buttons.mapIndexed { i, button ->
            cellRect.set((i * cell).toInt(), 0, ((i + 1) * cell).toInt(), height)
            val description = if (button.ready) button.description else "${button.description} (sắp có)"
            CellAccessibility.Cell(i, Rect(cellRect), description)
        }
    }
}
```

- [x] **Step 7: `ToolbarToggleView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView

/** Nút vuông bên trái thanh trên cùng: mở thanh công cụ khi đang hiện gợi ý, quay lại gợi ý khi đang hiện thanh công cụ. */
class ToolbarToggleView(context: Context) : TextView(context) {
    init {
        val palette = KeyboardPalette.of(context)
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20f)
        setTextColor(palette.text)
        setBackgroundColor(palette.background)
        isClickable = true
    }

    fun showFor(mode: TopBarMode, hasSuggestions: Boolean) {
        when {
            mode == TopBarMode.SUGGESTIONS -> show("▦", "Mở thanh công cụ")
            mode == TopBarMode.TOOLBAR && hasSuggestions -> show("‹", "Quay lại gợi ý")
            else -> visibility = View.GONE
        }
    }

    private fun show(symbol: String, description: String) {
        text = symbol
        contentDescription = description
        visibility = View.VISIBLE
    }
}
```

- [x] **Step 8: TalkBack cho `SuggestionStripView`**

Sửa chú thích lớp thành:

```kotlin
/** Thanh gợi ý 3 ô phía trên bàn phím. Không có gợi ý thì service cho thanh công cụ thay chỗ (xem [TopBarMode]). */
```

Thêm import:

```kotlin
import android.graphics.Rect
import androidx.core.view.ViewCompat
```

Thêm vào thân lớp (sau `private val fillPaint = Paint()`):

```kotlin
    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::cells) { slot -> slots.getOrNull(slot)?.let { listener?.onSuggestionPicked(it) } }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val slotWidth = width / SuggestionSlots.COUNT.toFloat()
        return slots.mapIndexedNotNull { i, suggestion ->
            suggestion?.let {
                CellAccessibility.Cell(i, Rect((i * slotWidth).toInt(), 0, ((i + 1) * slotWidth).toInt(), height), it.text)
            }
        }
    }
```

Trong `setSuggestions`, ngay sau `invalidate()` thêm:

```kotlin
        accessibility.invalidateRoot()
```

- [x] **Step 9: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard`.

- [x] **Step 10: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/gradle/libs.versions.toml android/keyboard/build.gradle.kts android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/TopBarMode.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/CellAccessibility.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarToggleView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/TopBarModeTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ToolbarViewTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/SuggestionStripAccessibilityTest.kt
git commit -m "feat(keyboard): thanh công cụ trên cùng, nút chuyển gợi ý/công cụ, TalkBack cho thanh gợi ý và thanh công cụ

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 15: Bảng emoji, thanh nhóm, thanh tìm emoji

Bảng emoji thay chỗ vùng phím (cùng chiều cao, chừa thanh điều hướng như bàn phím). Trên cùng là thanh nhóm: 🕘 gần đây, chín nhóm Unicode, `:-)` mặt chữ. Giữa là lưới emoji. Dưới cùng: `ABC` (về bàn phím), `🔍 Tìm emoji`, `⌫`. Nhấn giữ emoji có màu da thì mở bảng chọn màu da trên lớp phủ; màu đã chọn được nhớ và hiện thay cho emoji gốc trong nhóm.

Thanh tìm nằm ở thanh trên cùng (thay thanh gợi ý), bên dưới là bàn phím chữ: chữ gõ vào ô tìm không qua bộ gõ tiếng Việt (tìm đã bỏ dấu nên `cuoi` là đủ). Bên phải ô tìm là kết quả cuộn ngang, chưa gõ gì thì hiện emoji gần đây.

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiCellAdapter.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiTabsView.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiPanelView.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiSearchBar.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/EmojiPanelViewTest.kt`, `EmojiSearchBarTest.kt`

**Phụ thuộc:** Task 10 (`PopupOverlayView`, kể cả lối vào test `labels`/`pick`), 13 (`EmojiCatalog`), 14 (RecyclerView, `CellAccessibility`).

- [x] **Step 1: Viết test**

`EmojiPanelViewTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.emoji.Kaomoji
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiPanelViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val catalog = EmojiCatalog.parse(
        listOf(
            "Smileys & Emotion\t😀\t\tmặt cười\tgrinning face",
            "Smileys & Emotion\t😂\t\tcười ra nước mắt\tjoy",
            "People & Body\t👍\t👍🏻 👍🏿\tthích\tthumbs up",
        ).joinToString("\n"),
    )
    private val overlay = PopupOverlayView(context)
    private val events = mutableListOf<String>()
    private val panel = EmojiPanelView(context, overlay).apply {
        listener = object : EmojiPanelView.Listener {
            override fun onEmoji(text: String) {
                events += "emoji $text"
            }

            override fun onAlphabet() {
                events += "abc"
            }

            override fun onSearch() {
                events += "search"
            }

            override fun onBackspace() {
                events += "del"
            }

            override fun onToneChosen(base: String, toned: String) {
                events += "tone $base $toned"
            }
        }
        setCatalog(catalog)
    }

    private fun layOut() {
        panel.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 400, 300)
    }

    private fun cell(position: Int): View {
        layOut()
        return panel.grid.findViewHolderForAdapterPosition(position)!!.itemView
    }

    @Test
    fun opensOnRecentOnlyWhenThereIsSomething() {
        panel.showInitialTab()
        assertEquals(EmojiTab.Group(EmojiGroup.SMILEYS), panel.currentTab)
        panel.setRecent(listOf("😂"))
        panel.showInitialTab()
        assertEquals(EmojiTab.Recent, panel.currentTab)
        assertEquals(listOf("😂"), panel.shown)
    }

    @Test
    fun groupShowsChosenToneAndKaomojiTabShowsFaces() {
        panel.setTones(mapOf("👍" to "👍🏿"))
        panel.selectTab(EmojiTab.Group(EmojiGroup.PEOPLE))
        assertEquals(listOf("👍🏿"), panel.shown)
        panel.selectTab(EmojiTab.Faces)
        assertEquals(Kaomoji.ALL, panel.shown)
    }

    @Test
    fun tapInsertsEmoji() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.SMILEYS))
        cell(1).performClick()
        assertEquals(listOf("emoji 😂"), events)
    }

    @Test
    fun longPressPicksSkinTone() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.PEOPLE))
        cell(0).performLongClick()
        assertEquals(listOf("👍", "👍🏻", "👍🏿"), overlay.labels)
        overlay.pick(2)
        assertEquals(listOf("tone 👍 👍🏿", "emoji 👍🏿"), events)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun longPressWithoutTonesDoesNothing() {
        panel.selectTab(EmojiTab.Group(EmojiGroup.SMILEYS))
        cell(0).performLongClick()
        assertNull(overlay.labels)
    }

    @Test
    fun bottomBarButtons() {
        layOut()
        panel.alphabetButton.performClick()
        panel.searchButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("abc", "search", "del"), events)
    }
}
```

`EmojiSearchBarTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiSearchBarTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val events = mutableListOf<String>()
    private val bar = EmojiSearchBar(context).apply {
        listener = object : EmojiSearchBar.Listener {
            override fun onSearchResultPicked(text: String) {
                events += "pick $text"
            }

            override fun onSearchClosed() {
                events += "close"
            }
        }
    }

    @Test
    fun typesAndDeletesWholeCharacters() {
        bar.type("c")
        bar.type("ư")
        bar.type("😀")
        assertEquals("cư😀", bar.query)
        assertTrue(bar.backspace())
        assertEquals("cư", bar.query)
        bar.clear()
        assertEquals("", bar.query)
        assertFalse(bar.backspace())
    }

    @Test
    fun pickingResultAndClosing() {
        bar.setResults(listOf("😀", "😂"))
        bar.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        bar.layout(0, 0, 600, bar.measuredHeight)
        bar.results.findViewHolderForAdapterPosition(1)!!.itemView.performClick()
        bar.closeButton.performClick()
        assertEquals(listOf("pick 😂", "close"), events)
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.EmojiPanelViewTest" --tests "vn.projectb.keyboard.view.EmojiSearchBarTest"`
Expected: FAIL, `Unresolved reference 'EmojiPanelView'`, `'EmojiSearchBar'`.

- [x] **Step 3: `EmojiCellAdapter.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Ô chữ dùng chung cho lưới emoji và dòng kết quả tìm. [cellWidth] là MATCH_PARENT khi lưới chia đều cột. */
internal class EmojiCellAdapter(
    private val cellWidth: Int,
    private val cellHeight: Int,
    private val textColor: Int,
    private val onClick: (String) -> Unit,
    private val onLongClick: (View, String) -> Boolean = { _, _ -> false },
) : RecyclerView.Adapter<EmojiCellAdapter.Holder>() {
    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

    var items: List<String> = emptyList()
        // Danh sách thay cả loạt khi đổi nhóm, tính khác biệt không có lợi gì.
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    /** Cỡ chữ (sp): emoji to, mặt chữ nhỏ để vừa ô rộng. */
    var textSizeSp: Float = 26f

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(cellWidth, cellHeight)
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(textColor)
            isClickable = true
            isLongClickable = true
        }
        val holder = Holder(view)
        view.setOnClickListener { holder.current()?.let(onClick) }
        view.setOnLongClickListener { v -> holder.current()?.let { onLongClick(v, it) } ?: false }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.text.text = items[position]
        holder.text.contentDescription = items[position]
        holder.text.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
    }

    private fun Holder.current(): String? = items.getOrNull(bindingAdapterPosition)
}
```

- [x] **Step 4: `EmojiTabsView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import vn.projectb.keyboard.emoji.EmojiGroup

sealed interface EmojiTab {
    val icon: String
    val description: String

    data object Recent : EmojiTab {
        override val icon = "🕘"
        override val description = "Dùng gần đây"
    }

    data class Group(val group: EmojiGroup) : EmojiTab {
        override val icon get() = group.icon
        override val description get() = group.label
    }

    data object Faces : EmojiTab {
        override val icon = ":-)"
        override val description = "Mặt chữ"
    }

    companion object {
        val ALL: List<EmojiTab> = listOf(Recent) + EmojiGroup.entries.map(::Group) + Faces
    }
}

/** Hàng biểu tượng nhóm phía trên lưới emoji; nhóm đang mở có gạch dưới. */
class EmojiTabsView(context: Context) : View(context) {
    fun interface Listener {
        fun onTabSelected(tab: EmojiTab)
    }

    var listener: Listener? = null

    var selected: EmojiTab = EmojiTab.Recent
        set(value) {
            field = value
            invalidate()
        }

    private val tabs = EmojiTab.ALL
    private val density = resources.displayMetrics.density
    private val barHeight = (TAB_HEIGHT_DP * density).toInt()
    private val palette = KeyboardPalette.of(context)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
    }
    private val fill = Paint()

    private val accessibility = CellAccessibility(this, ::cells) { listener?.onTabSelected(tabs[it]) }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(barHeight, heightMeasureSpec))
    }

    private fun cellWidth(): Float = width / tabs.size.toFloat()

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val cell = cellWidth()
        for ((i, tab) in tabs.withIndex()) {
            val center = i * cell + cell / 2
            iconPaint.color = palette.text
            iconPaint.alpha = if (tab == selected) 255 else 150
            val baseline = height / 2f - (iconPaint.descent() + iconPaint.ascent()) / 2
            canvas.drawText(tab.icon, center, baseline, iconPaint)
            if (tab == selected) {
                fill.color = palette.accent
                canvas.drawRect(i * cell, height - 2 * density, (i + 1) * cell, height.toFloat(), fill)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP && width > 0) {
            val index = (event.x / cellWidth()).toInt().coerceIn(0, tabs.lastIndex)
            listener?.onTabSelected(tabs[index])
        }
        return true
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun cells(): List<CellAccessibility.Cell> {
        val cell = cellWidth()
        return tabs.mapIndexed { i, tab ->
            CellAccessibility.Cell(i, Rect((i * cell).toInt(), 0, ((i + 1) * cell).toInt(), height), tab.description)
        }
    }

    private companion object {
        const val TAB_HEIGHT_DP = 40f
    }
}
```

- [x] **Step 5: `EmojiPanelView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.projectb.keyboard.R
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.EmojiGroup
import vn.projectb.keyboard.emoji.Kaomoji
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout

/** Bảng emoji thay chỗ vùng phím. Bảng chọn màu da vẽ trên [overlay] để nổi lên trên các ô bên cạnh. */
class EmojiPanelView(context: Context, private val overlay: PopupOverlayView) : LinearLayout(context) {
    interface Listener {
        fun onEmoji(text: String)

        fun onAlphabet()

        fun onSearch()

        fun onBackspace()

        /** Người dùng chọn màu da [toned] cho emoji [base]: nhớ để lần sau hiện luôn bản này. */
        fun onToneChosen(base: String, toned: String)
    }

    var listener: Listener? = null

    var currentTab: EmojiTab = EmojiTab.Recent
        private set

    @VisibleForTesting
    internal var shown: List<String> = emptyList()
        private set

    private var catalog: EmojiCatalog? = null
    private var recent: List<String> = emptyList()
    private var tones: Map<String, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private val palette = KeyboardPalette.of(context)
    private val cellSize = (CELL_DP * density).toInt()
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private var columns = 1

    private val tabsView = EmojiTabsView(context).apply { listener = EmojiTabsView.Listener { selectTab(it) } }
    private val adapter = EmojiCellAdapter(
        cellWidth = ViewGroup.LayoutParams.MATCH_PARENT,
        cellHeight = cellSize,
        textColor = palette.text,
        onClick = { listener?.onEmoji(it) },
        onLongClick = ::showTones,
    )
    private val gridLayout = GridLayoutManager(context, columns)

    @VisibleForTesting
    internal val grid = RecyclerView(context).apply {
        layoutManager = gridLayout
        adapter = this@EmojiPanelView.adapter
        itemAnimator = null
    }
    private val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val alphabetButton = barButton("ABC", "Về bàn phím chữ") { listener?.onAlphabet() }

    @VisibleForTesting
    internal val searchButton = barButton("🔍 Tìm emoji", "Tìm emoji") { listener?.onSearch() }

    @VisibleForTesting
    internal val backspaceButton = barButton("⌫", "Xoá") { listener?.onBackspace() }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
        addView(tabsView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val middle = FrameLayout(context).apply {
            addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(message, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(searchButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
    }

    fun setCatalog(catalog: EmojiCatalog) {
        this.catalog = catalog
        refresh()
    }

    fun setRecent(recent: List<String>) {
        this.recent = recent
        if (currentTab == EmojiTab.Recent) refresh()
    }

    fun setTones(tones: Map<String, String>) {
        this.tones = tones
        if (currentTab is EmojiTab.Group) refresh()
    }

    /** Mở bảng: chưa dùng emoji nào thì mở nhóm mặt cười, khỏi thấy một trang trống. */
    fun showInitialTab() {
        selectTab(if (recent.isEmpty()) EmojiTab.Group(EmojiGroup.SMILEYS) else EmojiTab.Recent)
    }

    fun selectTab(tab: EmojiTab) {
        currentTab = tab
        tabsView.selected = tab
        applyColumns()
        refresh()
        grid.scrollToPosition(0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        columns = maxOf(1, w / cellSize)
        applyColumns()
    }

    // Mặt chữ dài gấp mấy lần emoji: ba cột emoji thành một ô.
    private fun applyColumns() {
        gridLayout.spanCount = if (currentTab == EmojiTab.Faces) maxOf(1, columns / 3) else columns
        adapter.textSizeSp = if (currentTab == EmojiTab.Faces) 16f else 26f
    }

    private fun refresh() {
        val tab = currentTab
        shown = when (tab) {
            EmojiTab.Recent -> recent
            is EmojiTab.Group -> catalog?.groups?.get(tab.group).orEmpty().map { tones[it.base] ?: it.base }
            EmojiTab.Faces -> Kaomoji.ALL
        }
        adapter.items = shown
        message.text = when {
            tab is EmojiTab.Group && catalog == null -> "Đang nạp emoji…"
            tab == EmojiTab.Recent -> "Emoji bạn dùng sẽ hiện ở đây"
            else -> ""
        }
        message.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showTones(cell: View, text: String): Boolean {
        val emoji = catalog?.find(text) ?: return false
        if (emoji.tones.isEmpty()) return false
        val labels = listOf(emoji.base) + emoji.tones
        // PopupLayout tính theo hệ toạ độ của bảng emoji, lớp phủ dời đi theo gốc của bảng.
        val origin = overlay.offsetOf(this)
        val at = overlay.offsetOf(cell)
        val left = at.x - origin.x
        val top = at.y - origin.y
        val popup = PopupLayout(
            labels,
            KeyBounds(left, top, left + cell.width, top + cell.height),
            cellWidth = cell.width.toFloat(),
            cellHeight = popupCellHeight,
            areaWidth = width.toFloat(),
            // Được nhô lên đè thanh trên cùng, nhưng không ra khỏi lớp phủ.
            minTop = -origin.y,
            maxColumns = labels.size,
        )
        overlay.showModal(popup, origin.x, origin.y) { index ->
            val chosen = labels[index]
            listener?.onToneChosen(emoji.base, chosen)
            listener?.onEmoji(chosen)
        }
        return true
    }

    private fun barButton(label: String, description: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setBackgroundColor(palette.functionKey)
        setOnClickListener { onClick() }
    }

    private companion object {
        const val CELL_DP = 44f
        const val BAR_DP = 44f
    }
}
```

- [x] **Step 6: `EmojiSearchBar.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.Graphemes

/** Ô tìm emoji ở thanh trên cùng. Giữ chuỗi tìm ở đây: chữ gõ vào ô này không đi qua ô nhập của app. */
class EmojiSearchBar(context: Context) : LinearLayout(context) {
    interface Listener {
        fun onSearchResultPicked(text: String)

        fun onSearchClosed()
    }

    var listener: Listener? = null

    var query: String = ""
        private set

    private val palette = KeyboardPalette.of(context)
    private val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
    private val queryView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(barHeight / 4, 0, barHeight / 4, 0)
    }
    private val adapter = EmojiCellAdapter(
        cellWidth = barHeight,
        cellHeight = barHeight,
        textColor = palette.text,
        onClick = { listener?.onSearchResultPicked(it) },
    ).apply { textSizeSp = 22f }

    @VisibleForTesting
    internal val results = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        adapter = this@EmojiSearchBar.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val closeButton = TextView(context).apply {
        text = "✕"
        contentDescription = "Đóng tìm emoji"
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setOnClickListener { listener?.onSearchClosed() }
    }

    init {
        orientation = HORIZONTAL
        setBackgroundColor(palette.background)
        addView(queryView, LayoutParams(0, barHeight, 2f))
        addView(results, LayoutParams(0, barHeight, 5f))
        addView(closeButton, LayoutParams(barHeight, barHeight))
        showQuery()
    }

    fun type(text: String) {
        query += text
        showQuery()
    }

    /** Xoá một ký tự (cả cụm emoji); trả false nếu ô đã trống. */
    fun backspace(): Boolean {
        if (query.isEmpty()) return false
        query = query.dropLast(Graphemes.lastLength(query))
        showQuery()
        return true
    }

    fun clear() {
        query = ""
        showQuery()
    }

    fun setResults(items: List<String>) {
        adapter.items = items
        results.scrollToPosition(0)
    }

    private fun showQuery() {
        if (query.isEmpty()) {
            queryView.text = "🔍 Tìm emoji"
            queryView.setTextColor(palette.hint)
        } else {
            queryView.text = "🔍 $query"
            queryView.setTextColor(palette.text)
        }
    }
}
```

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard`.

Nếu `findViewHolderForAdapterPosition` trả null (RecyclerView chưa dựng ô trong Robolectric), gọi thêm `shadowOf(Looper.getMainLooper()).idle()` rồi đo và đặt lại một lần nữa trong `layOut()`; không đổi cách bảng dựng ô để chiều test.

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiCellAdapter.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiTabsView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiPanelView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiSearchBar.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/EmojiPanelViewTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/EmojiSearchBarTest.kt
git commit -m "feat(keyboard): bảng emoji theo nhóm, gần đây, màu da, mặt chữ và thanh tìm emoji

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 16: Bộ nhớ tạm: lọc chữ được lưu, theo dõi chữ chép, bảng bộ nhớ tạm

Chữ người dùng chép ở bất cứ app nào được lưu khi bàn phím đang chạy, trừ khi:
- người dùng tắt bộ nhớ tạm;
- máy chưa mở khoá (CSDL chưa mở được);
- ô nhập đang mở là ô mật khẩu (chữ, chữ hiện, web, số) hoặc app xin `IME_FLAG_NO_PERSONALIZED_LEARNING` (chế độ ẩn danh);
- clip có cờ `android.content.extra.IS_SENSITIVE` (app quản lý mật khẩu, mã OTP đặt cờ này).

Ô `TYPE_NULL` (terminal) vẫn lưu: không có gì cho thấy đó là ô riêng tư.

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt` (thêm `isPrivate`)
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/clipboard/ClipboardCapture.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ClipboardWatcher.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ClipboardPanelView.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/clipboard/ClipboardCaptureTest.kt`, `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ClipboardWatcherTest.kt`, `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ClipboardPanelViewTest.kt`

**Phụ thuộc:** Task 3 (`ClipboardItem` nằm ở `:core:data`, `:keyboard` đã phụ thuộc module này), 10 (`PopupOverlayView`, kể cả lối vào test `labels`/`pick`), 14 (RecyclerView).

- [x] **Step 1: Viết test**

`ClipboardCaptureTest.kt`:

```kotlin
package vn.projectb.keyboard.clipboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClipboardCaptureTest {
    private val text = InputType.TYPE_CLASS_TEXT

    private fun allowed(
        inputType: Int = text,
        imeOptions: Int = 0,
        enabled: Boolean = true,
        unlocked: Boolean = true,
        sensitive: Boolean = false,
    ) = ClipboardCapture.allowed(enabled, unlocked, inputType, imeOptions, sensitive)

    @Test
    fun ordinaryFieldIsSaved() {
        assertTrue(allowed())
        assertTrue(allowed(inputType = InputType.TYPE_NULL))
        assertTrue(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
    }

    @Test
    fun passwordFieldsAreSkipped() {
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(allowed(inputType = text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertFalse(allowed(inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun incognitoSensitiveDisabledAndLockedAreSkipped() {
        assertFalse(allowed(imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(allowed(sensitive = true))
        assertFalse(allowed(enabled = false))
        assertFalse(allowed(unlocked = false))
    }
}
```

`ClipboardWatcherTest.kt`:

```kotlin
package vn.projectb.keyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.os.PersistableBundle
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipboardWatcherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private val seen = mutableListOf<Pair<String, Boolean>>()
    private val watcher = ClipboardWatcher(context) { text, sensitive -> seen += text to sensitive }

    private fun copy(clip: ClipData) {
        manager.setPrimaryClip(clip)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun reportsCopiedTextWhileStarted() {
        watcher.start()
        copy(ClipData.newPlainText("nhãn", "xin chào"))
        watcher.stop()
        copy(ClipData.newPlainText("nhãn", "sau khi dừng"))
        assertEquals(listOf("xin chào" to false), seen)
    }

    @Test
    fun reportsSensitiveFlag() {
        watcher.start()
        val clip = ClipData.newPlainText("otp", "123456")
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipboardWatcher.EXTRA_IS_SENSITIVE, true) }
        copy(clip)
        assertEquals(listOf("123456" to true), seen)
    }

    @Test
    fun ignoresClipWithoutText() {
        watcher.start()
        copy(ClipData.newRawUri("ảnh", android.net.Uri.parse("content://anh/1")))
        assertEquals(emptyList(), seen)
    }
}
```

`ClipboardPanelViewTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.ClipboardItem
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipboardPanelViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val overlay = PopupOverlayView(context)
    private val events = mutableListOf<String>()
    private val panel = ClipboardPanelView(context, overlay).apply {
        listener = object : ClipboardPanelView.Listener {
            override fun onPaste(text: String) {
                events += "paste $text"
            }

            override fun onPin(id: Long, pinned: Boolean) {
                events += "pin $id $pinned"
            }

            override fun onDelete(id: Long) {
                events += "delete $id"
            }

            override fun onClearUnpinned() {
                events += "clear"
            }

            override fun onAlphabet() {
                events += "abc"
            }

            override fun onBackspace() {
                events += "del"
            }
        }
        setItems(
            listOf(
                ClipboardItem(id = 7, text = "địa chỉ nhà", pinned = true, createdAt = 1),
                ClipboardItem(id = 9, text = "mã đơn 123", pinned = false, createdAt = 2),
            ),
        )
    }

    private fun row(position: Int): TextView {
        panel.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 400, 300)
        return panel.list.findViewHolderForAdapterPosition(position)!!.itemView as TextView
    }

    @Test
    fun pinnedItemsAreMarkedAndTapPastes() {
        assertEquals("📌 địa chỉ nhà", row(0).text.toString())
        assertEquals("mã đơn 123", row(1).text.toString())
        row(1).performClick()
        assertEquals(listOf("paste mã đơn 123"), events)
    }

    @Test
    fun longPressOffersPinAndDelete() {
        row(0).performLongClick()
        assertEquals(listOf("Bỏ ghim", "🗑 Xoá"), overlay.labels)
        overlay.pick(0)
        row(1).performLongClick()
        assertEquals(listOf("📌 Ghim", "🗑 Xoá"), overlay.labels)
        overlay.pick(1)
        assertEquals(listOf("pin 7 false", "delete 9"), events)
    }

    @Test
    fun messageReplacesList() {
        panel.showMessage("Bộ nhớ tạm đang tắt")
        assertEquals(View.VISIBLE, panel.message.visibility)
        assertEquals(View.GONE, panel.list.visibility)
        panel.showMessage(null)
        assertEquals(View.GONE, panel.message.visibility)
        assertEquals(View.VISIBLE, panel.list.visibility)
    }

    @Test
    fun headerAndBottomBarButtons() {
        panel.clearButton.performClick()
        panel.alphabetButton.performClick()
        panel.backspaceButton.performClick()
        assertEquals(listOf("clear", "abc", "del"), events)
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.clipboard.ClipboardCaptureTest" --tests "vn.projectb.keyboard.ime.ClipboardWatcherTest" --tests "vn.projectb.keyboard.view.ClipboardPanelViewTest"`
Expected: FAIL, `Unresolved reference 'ClipboardCapture'`, `'ClipboardWatcher'`, `'ClipboardPanelView'`.

- [x] **Step 3: `FieldPolicy.isPrivate`**

Thêm vào `FieldPolicy`, ngay sau `allowsLearning`:

```kotlin
    /**
     * Ô có chữ không được giữ lại ở đâu: ô mật khẩu (kể cả mật khẩu số) hoặc app xin chế độ ẩn danh. Khác
     * [allowsLearning]: ô email, địa chỉ web không gợi ý nhưng chữ chép ở đó vẫn lưu vào bộ nhớ tạm được.
     */
    fun isPrivate(inputType: Int, imeOptions: Int): Boolean {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return true
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation in PASSWORD_VARIATIONS
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
```

và thêm hằng vào đầu `object FieldPolicy`, sau `RAW_VARIATIONS`:

```kotlin
    private val PASSWORD_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    )
```

- [x] **Step 4: `ClipboardCapture.kt`**

```kotlin
package vn.projectb.keyboard.clipboard

import vn.projectb.keyboard.input.FieldPolicy

/** Có lưu chữ vừa chép vào bộ nhớ tạm không. Ô đang mở lúc chép là ô của app người dùng chép từ đó. */
object ClipboardCapture {
    fun allowed(enabled: Boolean, unlocked: Boolean, inputType: Int, imeOptions: Int, sensitive: Boolean): Boolean =
        enabled && unlocked && !sensitive && !FieldPolicy.isPrivate(inputType, imeOptions)
}
```

- [x] **Step 5: `ClipboardWatcher.kt`**

```kotlin
package vn.projectb.keyboard.ime

import android.content.ClipboardManager
import android.content.Context
import android.util.Log

/**
 * Báo chữ vừa được chép. Từ Android 10 chỉ bàn phím đang dùng và app đang mở được đọc clipboard, nên chỉ bắt được
 * khi bàn phím của mình là bàn phím mặc định: đúng là lúc cần.
 */
class ClipboardWatcher(context: Context, private val onClip: (text: String, sensitive: Boolean) -> Unit) {
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private var listening = false
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { read() }

    fun start() {
        if (listening || manager == null) return
        manager.addPrimaryClipChangedListener(listener)
        listening = true
    }

    fun stop() {
        if (!listening) return
        manager?.removePrimaryClipChangedListener(listener)
        listening = false
    }

    private fun read() {
        val clip = try {
            manager?.primaryClip
        } catch (e: SecurityException) {
            // Hệ thống từ chối khi mình không còn là bàn phím mặc định.
            Log.w(TAG, "Không đọc được clipboard", e)
            null
        } ?: return
        if (clip.itemCount == 0) return
        // Chỉ lấy chữ có sẵn; coerceToText sẽ mở cả URI nội dung của app khác.
        val text = clip.getItemAt(0).text?.toString() ?: return
        val sensitive = clip.description?.extras?.getBoolean(EXTRA_IS_SENSITIVE) == true
        onClip(text, sensitive)
    }

    companion object {
        private const val TAG = "ClipboardWatcher"

        // ClipDescription.EXTRA_IS_SENSITIVE chỉ có từ API 33, nhưng app cũ hơn cũng đặt đúng khoá này.
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
```

- [x] **Step 6: `ClipboardPanelView.kt`**

```kotlin
package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.projectb.data.ClipboardItem
import vn.projectb.keyboard.R
import vn.projectb.keyboard.layout.KeyBounds
import vn.projectb.keyboard.layout.PopupLayout

/** Bảng bộ nhớ tạm thay chỗ vùng phím: chạm để dán, nhấn giữ để ghim/xoá. */
class ClipboardPanelView(context: Context, private val overlay: PopupOverlayView) : LinearLayout(context) {
    interface Listener {
        fun onPaste(text: String)

        fun onPin(id: Long, pinned: Boolean)

        fun onDelete(id: Long)

        fun onClearUnpinned()

        fun onAlphabet()

        fun onBackspace()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val palette = KeyboardPalette.of(context)
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private val adapter = RowAdapter()

    @VisibleForTesting
    internal val list = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = this@ClipboardPanelView.adapter
        itemAnimator = null
    }

    @VisibleForTesting
    internal val message = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        val pad = (24 * density).toInt()
        setPadding(pad, 0, pad, 0)
        visibility = View.GONE
    }

    @VisibleForTesting
    internal val clearButton = button("Xoá hết", "Xoá các mục chưa ghim", 14f) { listener?.onClearUnpinned() }

    @VisibleForTesting
    internal val alphabetButton = button("ABC", "Về bàn phím chữ", 15f) { listener?.onAlphabet() }

    @VisibleForTesting
    internal val backspaceButton = button("⌫", "Xoá", 15f) { listener?.onBackspace() }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
        val headerHeight = (HEADER_DP * density).toInt()
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            val title = TextView(context).apply {
                text = "Bộ nhớ tạm"
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(headerHeight / 3, 0, 0, 0)
            }
            addView(title, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(clearButton, LayoutParams((96 * density).toInt(), LayoutParams.MATCH_PARENT))
        }
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, headerHeight))
        val middle = FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(message, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        addView(middle, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(alphabetButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))
            addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, (BAR_DP * density).toInt()))
    }

    fun setItems(items: List<ClipboardItem>) {
        adapter.items = items
    }

    /** Hiện [text] thay cho danh sách (bộ nhớ tạm tắt, máy chưa mở khoá, chưa có gì); null để hiện lại danh sách. */
    fun showMessage(text: String?) {
        message.text = text.orEmpty()
        message.visibility = if (text == null) View.GONE else View.VISIBLE
        list.visibility = if (text == null) View.VISIBLE else View.GONE
    }

    private fun showActions(row: View, item: ClipboardItem): Boolean {
        val labels = listOf(if (item.pinned) "Bỏ ghim" else "📌 Ghim", "🗑 Xoá")
        val origin = overlay.offsetOf(this)
        val at = overlay.offsetOf(row)
        val left = at.x - origin.x
        val top = at.y - origin.y
        // Bảng hiện giữa hàng, ngay trên hàng được giữ.
        val center = left + row.width / 2f
        val popup = PopupLayout(
            labels,
            KeyBounds(center - 1f, top, center + 1f, top + row.height),
            cellWidth = ACTION_DP * density,
            cellHeight = popupCellHeight,
            areaWidth = width.toFloat(),
            minTop = -origin.y,
            maxColumns = labels.size,
        )
        overlay.showModal(popup, origin.x, origin.y) { index ->
            if (index == 0) listener?.onPin(item.id, !item.pinned) else listener?.onDelete(item.id)
        }
        return true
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

    private inner class RowAdapter : RecyclerView.Adapter<RowAdapter.Holder>() {
        inner class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

        var items: List<ClipboardItem> = emptyList()
            // Danh sách đổi theo từng lần chép, ngắn (tối đa vài trăm mục): vẽ lại cả danh sách là đủ.
            @SuppressLint("NotifyDataSetChanged")
            set(value) {
                field = value
                notifyDataSetChanged()
            }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val pad = (12 * density).toInt()
            val view = TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                minHeight = (ROW_DP * density).toInt()
                gravity = Gravity.CENTER_VERTICAL
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(pad, pad / 2, pad, pad / 2)
                setTextColor(palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setBackgroundColor(palette.key)
            }
            val holder = Holder(view)
            view.setOnClickListener { holder.item()?.let { listener?.onPaste(it.text) } }
            view.setOnLongClickListener { v -> holder.item()?.let { showActions(v, it) } ?: false }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.text.text = if (item.pinned) "📌 ${item.text}" else item.text
        }

        private fun Holder.item(): ClipboardItem? = items.getOrNull(bindingAdapterPosition)
    }

    private companion object {
        const val HEADER_DP = 36f
        const val BAR_DP = 44f
        const val ROW_DP = 48f
        const val ACTION_DP = 96f
    }
}
```

`KeyBounds(center - 1f, …, center + 1f, …)`: phím ảo hẹp đặt ở giữa hàng để `PopupLayout` canh bảng vào giữa hàng (ô 0 nằm ngay trên tâm phím).

- [x] **Step 7: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard` (cả `FieldPolicyTest` cũ).

- [x] **Step 8: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/clipboard/ClipboardCapture.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ClipboardWatcher.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ClipboardPanelView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/clipboard/ClipboardCaptureTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ClipboardWatcherTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/ClipboardPanelViewTest.kt
git commit -m "feat(keyboard): bộ nhớ tạm: bỏ qua ô mật khẩu và clip nhạy cảm, theo dõi chữ chép, bảng dán/ghim/xoá

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 17: Nối mọi thứ vào `ProjectBImeService`

Giao diện IME mới:

```
FrameLayout gốc
├── LinearLayout dọc
│   ├── thanh trên cùng: LinearLayout ngang
│   │   ├── ToolbarToggleView (vuông, cao bằng thanh gợi ý; ẩn khi không cần)
│   │   └── FrameLayout: SuggestionStripView | ToolbarView | EmojiSearchBar (chỉ một cái hiện, theo TopBarMode)
│   └── thân: FrameLayout
│       ├── KeyboardView (INVISIBLE khi có bảng: vẫn giữ chiều cao cho thân)
│       ├── EmojiPanelView (tạo khi mở lần đầu, MATCH_PARENT)
│       └── ClipboardPanelView (tạo khi mở lần đầu, MATCH_PARENT)
└── PopupOverlayView (MATCH_PARENT, vẽ đè cả thanh trên cùng)
```

Bảng emoji và bảng bộ nhớ tạm cao đúng bằng bàn phím và chừa `navigationInset` ở dưới như bàn phím. Trang sửa văn bản không phải bảng riêng: là trang `edit.json` của `KeyboardView` (thêm `Page.EDIT`).

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServicePanelsTest.kt`

**Phụ thuộc:** tất cả Task 1–16.

- [x] **Step 1: Viết test**

```kotlin
package vn.projectb.keyboard.ime

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.view.ClipboardPanelView
import vn.projectb.keyboard.view.EmojiPanelView
import vn.projectb.keyboard.view.EmojiSearchBar
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.SuggestionStripView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarToggleView
import vn.projectb.keyboard.view.ToolbarView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServicePanelsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var service: ProjectBImeService
    private lateinit var root: View

    @Before
    fun setUp() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        service = Robolectric.buildService(ProjectBImeService::class.java).create().get()
        root = service.onCreateInputView()
        shadowOf(Looper.getMainLooper()).idle()
    }

    // Hàm inline không gọi đệ quy được: phần tìm theo Class, phần reified chỉ bọc lại.
    private fun <T : View> find(type: Class<T>, view: View): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    private inline fun <reified T : View> find(): T? = find(T::class.java, root)

    private inline fun <reified T : View> visibility(): Int? = find<T>()?.visibility

    @Test
    fun nothingToSuggestShowsToolbarWithoutToggle() {
        assertEquals(View.VISIBLE, visibility<ToolbarView>())
        assertEquals(View.GONE, visibility<SuggestionStripView>())
        assertEquals(View.GONE, visibility<ToolbarToggleView>())
        assertNull(find<EmojiPanelView>(), "bảng emoji chỉ tạo khi mở lần đầu")
    }

    @Test
    fun emojiPanelReplacesKeysAndAbcReturns() {
        service.onToolbarButton(ToolbarButton.EMOJI)
        assertEquals(View.VISIBLE, visibility<EmojiPanelView>())
        assertEquals(View.INVISIBLE, visibility<KeyboardView>())
        service.onAlphabet()
        assertEquals(View.GONE, visibility<EmojiPanelView>())
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
    }

    @Test
    fun clipboardPanelShowsMessageUntilDataIsOpen() {
        service.onToolbarButton(ToolbarButton.CLIPBOARD)
        val panel = assertNotNull(find<ClipboardPanelView>())
        assertEquals(View.VISIBLE, panel.visibility)
        assertEquals(View.VISIBLE, panel.message.visibility)
    }

    @Test
    fun searchTakesLettersAndClosesBackToEmoji() {
        service.onToolbarButton(ToolbarButton.EMOJI)
        service.onSearch()
        val bar = assertNotNull(find<EmojiSearchBar>())
        assertEquals(View.VISIBLE, bar.visibility)
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
        assertEquals(View.GONE, visibility<ToolbarView>())
        service.onKey(KeySpec(label = "c"))
        service.onKey(KeySpec(label = "u"))
        assertEquals("cu", bar.query)
        service.onSearchClosed()
        assertEquals(View.GONE, bar.visibility)
        assertEquals(View.VISIBLE, visibility<EmojiPanelView>())
    }

    @Test
    fun unfinishedButtonsOnlySayComingSoon() {
        service.onToolbarButton(ToolbarButton.THEME)
        assertEquals("Giao diện: sắp có", ShadowToast.getTextOfLatestToast())
        assertEquals(View.VISIBLE, visibility<KeyboardView>())
    }
}
```

Service huỷ mà quên gỡ bộ theo dõi clipboard thì `ClipboardManager` giữ service: `ProjectBImeServiceTest.destroyedServiceIsNotKeptAlive` (đã có) bắt được lỗi này.

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.ime.ProjectBImeServicePanelsTest"`
Expected: FAIL, `Unresolved reference 'onToolbarButton'`, `'onAlphabet'`, `'onSearch'`.

- [x] **Step 3: Import và khai báo lớp**

Thêm import (giữ các import cũ):

```kotlin
import android.content.ActivityNotFoundException
import android.graphics.Paint
import android.widget.FrameLayout
import android.widget.Toast
import kotlin.math.abs
import kotlinx.coroutines.withContext
import vn.projectb.data.ClipboardPolicy
import vn.projectb.keyboard.R
import vn.projectb.keyboard.clipboard.ClipboardCapture
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.Kaomoji
import vn.projectb.keyboard.input.CursorKey
import vn.projectb.keyboard.input.EditAction
import vn.projectb.keyboard.view.ClipboardPanelView
import vn.projectb.keyboard.view.EmojiPanelView
import vn.projectb.keyboard.view.EmojiSearchBar
import vn.projectb.keyboard.view.PopupOverlayView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarToggleView
import vn.projectb.keyboard.view.ToolbarView
import vn.projectb.keyboard.view.TopBarMode
```

Thay dòng khai báo lớp và enum `Page`:

```kotlin
class ProjectBImeService :
    InputMethodService(),
    KeyboardView.Listener,
    SuggestionStripView.Listener,
    ToolbarView.Listener,
    EmojiPanelView.Listener,
    EmojiSearchBar.Listener,
    ClipboardPanelView.Listener {
    private enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT, EDIT }

    /** Thứ đang chiếm chỗ vùng phím. */
    private enum class Panel { KEYBOARD, EMOJI, CLIPBOARD }
```

`EmojiPanelView.Listener` và `ClipboardPanelView.Listener` cùng có `onAlphabet()` và `onBackspace()`: một hàm override dùng cho cả hai, đúng ý (hai bảng cùng một cách về bàn phím và xoá).

- [x] **Step 4: Trường mới**

Thêm ngay sau `private var unlockReceiver: BroadcastReceiver? = null`:

```kotlin
    private lateinit var clipboardWatcher: ClipboardWatcher
    private var panel = Panel.KEYBOARD
    private var searching = false
    private var selecting = false

    // Người dùng bấm ▦ để xem thanh công cụ dù vẫn còn đoán từ tiếp theo; gõ từ mới thì thôi.
    private var toolbarRequested = false
    private var lastSuggestions: List<Suggestion> = emptyList()
    private var overlay: PopupOverlayView? = null
    private var toolbarView: ToolbarView? = null
    private var toggleView: ToolbarToggleView? = null
    private var searchBar: EmojiSearchBar? = null
    private var body: FrameLayout? = null
    private var emojiPanel: EmojiPanelView? = null
    private var clipboardPanel: ClipboardPanelView? = null
    private var catalog: EmojiCatalog? = null
    private var catalogJob: Job? = null
    private var clipboardJob: Job? = null
    private var recentEmoji: List<String> = emptyList()
    private var emojiTones: Map<String, String> = emptyMap()
    private var searchResults: List<String> = emptyList()
```

- [x] **Step 5: `onCreate`, `onDestroy`**

Trong `onCreate`, thay dòng `controller.suggestionListener = ...` bằng:

```kotlin
        controller.suggestionListener = SuggestionListener {
            lastSuggestions = it
            stripView?.setSuggestions(it)
            updateTopBar()
        }
        clipboardWatcher = ClipboardWatcher(this, ::onClipboardText).also { it.start() }
```

Trong `onDestroy`, thêm dòng đầu tiên:

```kotlin
        clipboardWatcher.stop()
```

- [x] **Step 6: `onCreateInputView` (thay toàn bộ)**

```kotlin
    override fun onCreateInputView(): View {
        val popupOverlay = PopupOverlayView(this).also { overlay = it }
        val strip = SuggestionStripView(this).also {
            it.listener = this
            stripView = it
        }
        val toolbar = ToolbarView(this).also {
            it.listener = this
            toolbarView = it
        }
        val search = EmojiSearchBar(this).also {
            it.listener = this
            searchBar = it
        }
        val toggle = ToolbarToggleView(this).also {
            it.setOnClickListener { onToggleToolbar() }
            toggleView = it
        }
        val keyboard = KeyboardView(this).also {
            it.listener = this
            it.popupOverlay = popupOverlay
            it.longPressMs = settings.longPressMs.toLong()
            keyboardView = it
        }
        val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val topContent = FrameLayout(this).apply {
            addView(strip, FrameLayout.LayoutParams(match, wrap))
            addView(toolbar, FrameLayout.LayoutParams(match, wrap))
            addView(search, FrameLayout.LayoutParams(match, wrap))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(toggle, LinearLayout.LayoutParams(barHeight, barHeight))
            addView(topContent, LinearLayout.LayoutParams(0, wrap, 1f))
        }
        val bodyFrame = FrameLayout(this).apply { addView(keyboard, FrameLayout.LayoutParams(match, wrap)) }
        body = bodyFrame
        // View cũ (trước khi đổi cấu hình) đã bỏ: bảng tạo lại khi mở.
        emojiPanel = null
        clipboardPanel = null
        panel = Panel.KEYBOARD
        searching = false
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, LinearLayout.LayoutParams(match, wrap))
            addView(bodyFrame, LinearLayout.LayoutParams(match, wrap))
        }
        render()
        controller.refreshSuggestions()
        return FrameLayout(this).apply {
            addView(column, FrameLayout.LayoutParams(match, wrap))
            addView(popupOverlay, FrameLayout.LayoutParams(match, match))
        }
    }
```

- [x] **Step 7: `onStartInputView`, `onFinishInputView`**

Trong `onStartInputView`, thay khối `if (!restarting) { ... }` bằng:

```kotlin
        if (!restarting) {
            shift.reset()
            page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET
            // Ô mới luôn mở ở bàn phím: bảng emoji/bộ nhớ tạm của ô trước không còn đúng chỗ.
            searching = false
            selecting = false
            toolbarRequested = false
            showPanel(Panel.KEYBOARD)
        }
```

Trong `onFinishInputView`, thêm dòng đầu tiên:

```kotlin
        overlay?.hide()
```

- [x] **Step 8: Nhấn giữ, bảng nhấn giữ, cử chỉ (thay `onKeyLongPress` và ba hàm rỗng của Task 10)**

```kotlin
    override fun onKeyLongPress(key: KeySpec): Boolean {
        return when (key.code) {
            KeyCode.SHIFT -> {
                shift.lock()
                render()
                true
            }
            // Giữ dấu cách cũng mở bảng chọn bàn phím: hàng dưới không có phím 🌐 riêng khi máy có nút đổi bàn phím.
            KeyCode.LANGUAGE, KeyCode.SPACE -> {
                getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                true
            }
            else -> false
        }
    }

    // KeyboardView đã viết hoa [text] nếu bàn phím đang viết hoa.
    override fun onPopupCharacter(key: KeySpec, text: String) {
        if (searching) {
            searchBar?.type(text)
            updateSearchResults()
        } else {
            runSafely("gõ ký tự từ bảng nhấn giữ") { controller.onLiteral(text) }
        }
        shift.onCharacterTyped()
        if (!controller.isComposing) updateAutoCaps()
        render()
    }

    override fun onCursorSwipe(steps: Int) {
        if (steps == 0) return
        val key = if (steps < 0) CursorKey.LEFT else CursorKey.RIGHT
        runSafely("dời con trỏ") { controller.moveCursor(key, select = false, times = abs(steps)) }
        updateAutoCaps()
        render()
    }

    override fun onDeleteWordSwipe() {
        if (searching) {
            searchBar?.clear()
            updateSearchResults()
        } else {
            runSafely("xoá từ") { controller.deleteWordBefore() }
            updateAutoCaps()
        }
        render()
    }
```

- [x] **Step 9: Thanh công cụ, bảng emoji, thanh tìm, bảng bộ nhớ tạm**

Thêm sau `onSuggestionPicked`:

```kotlin
    override fun onToolbarButton(button: ToolbarButton) {
        when (button) {
            ToolbarButton.EMOJI -> showPanel(Panel.EMOJI)
            ToolbarButton.CLIPBOARD -> showPanel(Panel.CLIPBOARD)
            ToolbarButton.EDIT -> {
                controller.commitAsShown()
                showPanel(Panel.KEYBOARD)
                page = Page.EDIT
                selecting = false
            }
            ToolbarButton.SETTINGS -> openSettings()
            ToolbarButton.STICKER, ToolbarButton.THEME, ToolbarButton.ONE_HANDED ->
                Toast.makeText(this, "${button.description}: sắp có", Toast.LENGTH_SHORT).show()
        }
        render()
    }

    override fun onEmoji(text: String) {
        insertEmoji(text)
        render()
    }

    override fun onAlphabet() {
        showPanel(Panel.KEYBOARD)
        render()
    }

    override fun onSearch() {
        showPanel(Panel.KEYBOARD)
        page = Page.ALPHABET
        searching = true
        searchBar?.clear()
        ensureEmojiCatalog()
        updateSearchResults()
        render()
    }

    override fun onBackspace() {
        runSafely("xoá") { controller.onBackspace() }
        render()
    }

    override fun onToneChosen(base: String, toned: String) {
        if (isPrivateField()) return
        val data = userData ?: return
        scope.launch { data.emoji.setTone(base, toned) }
    }

    override fun onSearchResultPicked(text: String) {
        insertEmoji(text)
        render()
    }

    override fun onSearchClosed() {
        searching = false
        showPanel(Panel.EMOJI)
        render()
    }

    override fun onPaste(text: String) {
        runSafely("dán") { controller.insertText(text) }
        render()
    }

    override fun onPin(id: Long, pinned: Boolean) {
        val data = userData ?: return
        scope.launch { data.clipboard.setPinned(id, pinned) }
    }

    override fun onDelete(id: Long) {
        val data = userData ?: return
        scope.launch { data.clipboard.delete(id) }
    }

    override fun onClearUnpinned() {
        val data = userData ?: return
        scope.launch { data.clipboard.clearUnpinned() }
    }
```

- [x] **Step 10: `handleKey` (thay toàn bộ) và phím khi đang tìm emoji**

```kotlin
    private fun handleKey(key: KeySpec) {
        if (searching && handleSearchKey(key)) return
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return
                controller.onCharacter(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> controller.onCharacter(" ")
            KeyCode.BACKSPACE -> controller.onBackspace()
            KeyCode.ENTER -> controller.onEnter()
            KeyCode.SHIFT -> shift.onShiftTap(SystemClock.uptimeMillis())
            KeyCode.SYMBOLS -> page = Page.SYMBOLS
            KeyCode.SYMBOLS_SHIFT -> page = Page.SYMBOLS_SHIFT
            KeyCode.ALPHABET -> {
                page = Page.ALPHABET
                selecting = false
            }
            KeyCode.LANGUAGE -> scope.launch {
                try {
                    repository.update { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
                } catch (e: IOException) {
                    Log.w(TAG, "Không lưu được chế độ tiếng Việt", e)
                }
            }
            KeyCode.LEFT -> controller.moveCursor(CursorKey.LEFT, selecting)
            KeyCode.RIGHT -> controller.moveCursor(CursorKey.RIGHT, selecting)
            KeyCode.UP -> controller.moveCursor(CursorKey.UP, selecting)
            KeyCode.DOWN -> controller.moveCursor(CursorKey.DOWN, selecting)
            KeyCode.HOME -> controller.moveCursor(CursorKey.HOME, selecting)
            KeyCode.END -> controller.moveCursor(CursorKey.END, selecting)
            KeyCode.SELECT -> selecting = !selecting
            KeyCode.SELECT_ALL -> controller.performEdit(EditAction.SELECT_ALL)
            KeyCode.COPY -> finishSelection(EditAction.COPY)
            KeyCode.CUT -> finishSelection(EditAction.CUT)
            KeyCode.PASTE -> finishSelection(EditAction.PASTE)
        }
        if (key.code != KeyCode.SHIFT && (!controller.isComposing || capsAllCharacters())) updateAutoCaps()
    }

    // Chép/cắt/dán xong thì vùng chọn đã dùng xong: phím mũi tên lại chỉ dời con trỏ.
    private fun finishSelection(action: EditAction) {
        controller.performEdit(action)
        selecting = false
    }

    /**
     * Phím gõ vào ô tìm emoji thay vì ô nhập. Chữ không qua bộ gõ tiếng Việt: tìm đã bỏ dấu nên `cuoi` là đủ.
     * Trả false cho phím shift, đổi trang, đổi ngôn ngữ để xử lý như thường.
     */
    private fun handleSearchKey(key: KeySpec): Boolean {
        val bar = searchBar ?: return false
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return true
                bar.type(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> bar.type(" ")
            KeyCode.BACKSPACE -> bar.backspace()
            // Enter chèn kết quả đầu: gõ "tim" rồi Enter là có ❤️.
            KeyCode.ENTER -> searchResults.firstOrNull()?.let(::insertEmoji)
            else -> return false
        }
        updateSearchResults()
        return true
    }
```

- [x] **Step 11: Các hàm phụ mới**

Thêm trước `private fun capsAllCharacters()`:

```kotlin
    private fun runSafely(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            // Như onKey: bỏ từ đang soạn chứ không để bàn phím sập.
            Log.e(TAG, "Lỗi khi $what", e)
            controller.resetForNewField()
            editor.finishComposing()
        }
    }

    private fun isPrivateField(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return FieldPolicy.isPrivate(info.inputType, info.imeOptions)
    }

    private fun visibleIf(shown: Boolean): Int = if (shown) View.VISIBLE else View.GONE

    private fun currentTopBarMode(): TopBarMode =
        TopBarMode.of(searching, controller.isComposing, lastSuggestions.isNotEmpty(), toolbarRequested)

    private fun updateTopBar() {
        // Gõ từ mới là người dùng quay lại gõ: hết soạn thì gợi ý lại được hiện.
        if (controller.isComposing) toolbarRequested = false
        val mode = currentTopBarMode()
        stripView?.visibility = visibleIf(mode == TopBarMode.SUGGESTIONS)
        toolbarView?.visibility = visibleIf(mode == TopBarMode.TOOLBAR)
        searchBar?.visibility = visibleIf(mode == TopBarMode.SEARCH)
        toggleView?.showFor(mode, lastSuggestions.isNotEmpty())
    }

    private fun onToggleToolbar() {
        if (currentTopBarMode() == TopBarMode.SUGGESTIONS) {
            // Thanh công cụ thay chỗ gợi ý: từ đang soạn không còn gì để chọn, chốt như đang hiện.
            if (controller.isComposing) controller.commitAsShown()
            toolbarRequested = true
        } else {
            toolbarRequested = false
        }
        updateTopBar()
    }

    private fun showPanel(target: Panel) {
        val frame = body ?: return
        val keyboard = keyboardView ?: return
        val popupOverlay = overlay ?: return
        popupOverlay.hide()
        if (target != Panel.KEYBOARD) {
            controller.commitAsShown()
            searching = false
        }
        panel = target
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        if (target == Panel.EMOJI) {
            val view = emojiPanel ?: EmojiPanelView(this, popupOverlay).also {
                it.listener = this
                catalog?.let(it::setCatalog)
                it.setRecent(recentEmoji)
                it.setTones(emojiTones)
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                emojiPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
            view.showInitialTab()
            ensureEmojiCatalog()
        }
        if (target == Panel.CLIPBOARD) {
            val view = clipboardPanel ?: ClipboardPanelView(this, popupOverlay).also {
                it.listener = this
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                clipboardPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
        }
        // INVISIBLE chứ không GONE: bàn phím giữ chiều cao cho thân, bảng MATCH_PARENT cao đúng bằng nó.
        keyboard.visibility = if (target == Panel.KEYBOARD) View.VISIBLE else View.INVISIBLE
        emojiPanel?.visibility = visibleIf(target == Panel.EMOJI)
        clipboardPanel?.visibility = visibleIf(target == Panel.CLIPBOARD)
        watchClipboard()
        updateTopBar()
    }

    private fun ensureEmojiCatalog() {
        if (catalog != null || catalogJob?.isActive == true) return
        catalogJob = scope.launch {
            val loaded = try {
                withContext(Dispatchers.Default) {
                    val text = assets.open(EMOJI_DATA).bufferedReader().use { it.readText() }
                    // Máy cũ thiếu emoji mới trong font: ẩn đi, khỏi hiện ô vuông.
                    val paint = Paint()
                    EmojiCatalog.parse(text) { paint.hasGlyph(it) }
                }
            } catch (e: IOException) {
                Log.e(TAG, "Không đọc được dữ liệu emoji", e)
                return@launch
            }
            catalog = loaded
            emojiPanel?.setCatalog(loaded)
            if (searching) updateSearchResults()
        }
    }

    private fun updateSearchResults() {
        val bar = searchBar ?: return
        val query = bar.query
        searchResults = if (query.isBlank()) {
            recentEmoji
        } else {
            catalog?.search(query)?.map { emojiTones[it.base] ?: it.base }.orEmpty()
        }
        bar.setResults(searchResults)
    }

    private fun insertEmoji(text: String) {
        runSafely("chèn emoji") { controller.insertText(text) }
        // Ô ẩn danh/mật khẩu không để lại dấu vết, kể cả emoji vừa dùng. Mặt chữ không vào danh sách gần đây
        // vì ô lưới emoji quá hẹp cho chúng.
        if (isPrivateField() || text in Kaomoji.ALL) return
        val data = userData ?: return
        scope.launch { data.emoji.recordUse(text) }
    }

    private fun observeEmoji(data: UserData) {
        scope.launch {
            data.emoji.recent
                .catch { e -> Log.w(TAG, "Không đọc được emoji gần đây", e) }
                .collect {
                    recentEmoji = it
                    emojiPanel?.setRecent(it)
                    if (searching) updateSearchResults()
                }
        }
        scope.launch {
            data.emoji.tones
                .catch { e -> Log.w(TAG, "Không đọc được màu da đã chọn", e) }
                .collect {
                    emojiTones = it
                    emojiPanel?.setTones(it)
                }
        }
    }

    /** Chỉ theo dõi CSDL bộ nhớ tạm khi bảng đang mở; mở bảng là lúc dọn mục hết hạn. */
    private fun watchClipboard() {
        clipboardJob?.cancel()
        clipboardJob = null
        val view = clipboardPanel ?: return
        if (panel != Panel.CLIPBOARD) return
        val data = userData
        when {
            !settings.clipboardEnabled -> view.showMessage("Bộ nhớ tạm đang tắt. Bật lại trong ứng dụng ProjectB, mục Bộ nhớ tạm.")
            data == null -> view.showMessage(
                if (UserManagerCompat.isUserUnlocked(this)) "Đang mở bộ nhớ tạm…" else "Mở khoá máy để xem bộ nhớ tạm.",
            )
            else -> {
                val policy = ClipboardPolicy.from(settings)
                clipboardJob = scope.launch {
                    data.clipboard.prune(policy)
                    data.clipboard.items(policy)
                        .catch { e -> Log.w(TAG, "Không đọc được bộ nhớ tạm", e) }
                        .collect { items ->
                            view.setItems(items)
                            view.showMessage(if (items.isEmpty()) "Chữ bạn chép sẽ hiện ở đây. Chạm để dán." else null)
                        }
                }
            }
        }
    }

    private fun onClipboardText(text: String, sensitive: Boolean) {
        val data = userData
        val info = currentInputEditorInfo
        val allowed = ClipboardCapture.allowed(
            enabled = settings.clipboardEnabled,
            unlocked = data != null,
            inputType = info?.inputType ?: InputType.TYPE_NULL,
            imeOptions = info?.imeOptions ?: 0,
            sensitive = sensitive,
        )
        if (!allowed || data == null) return
        val policy = ClipboardPolicy.from(settings)
        scope.launch { data.clipboard.add(text, policy) }
    }

    private fun openSettings() {
        // App cài đặt và bàn phím chung một APK nên màn hình chính của gói này là màn hình cài đặt.
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được cài đặt", e)
        }
    }
```

Thêm vào `companion object` (sau `EN_DICT`):

```kotlin
        const val EMOJI_DATA = "emoji/emoji.tsv"
```

- [x] **Step 12: `applySettings`, `ensureUserData`, `render`**

Trong `applySettings`, thêm ngay trước `render()` cuối hàm:

```kotlin
        keyboardView?.longPressMs = newSettings.longPressMs.toLong()
        // Đổi số mục, hạn dùng hay tắt bộ nhớ tạm trong lúc bảng đang mở.
        watchClipboard()
```

Trong `ensureUserData`, ngay sau dòng `syncShortcuts(...)` trong khối `scope.launch`, thêm:

```kotlin
            observeEmoji(data)
            watchClipboard()
```

Trong `render`, thêm dòng đầu tiên của hàm:

```kotlin
        updateTopBar()
```

thay biểu thức chọn bố cục bằng:

```kotlin
            val layout = when (page) {
                Page.ALPHABET -> if (settings.inputMethod == InputMethod.VNI) layouts.qwertyNumberRow else layouts.qwerty
                Page.SYMBOLS -> layouts.symbols
                Page.SYMBOLS_SHIFT -> layouts.symbolsShift
                Page.EDIT -> layouts.edit
            }
```

và thêm hai tham số cuối vào `KeyboardView.State(...)`:

```kotlin
                    showHints = settings.showKeyHints,
                    selecting = selecting,
```

- [x] **Step 13: Chạy test, xác nhận pass**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, mọi test của `:keyboard` (kể cả `ProjectBImeServiceTest`: không rò rỉ service, khoảng đệm thanh điều hướng chỉ thêm một lần).

Rồi build cả app:

Run: `GW :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 14: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServicePanelsTest.kt
git commit -m "feat(keyboard): nối thanh công cụ, bảng emoji, tìm emoji, bộ nhớ tạm, trang sửa văn bản, cử chỉ vào bàn phím

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 18: App cài đặt: mục "Phím và cử chỉ", "Bộ nhớ tạm"

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/SettingsLabels.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt`
- Test: `android/app/src/test/kotlin/vn/projectb/app/SettingsLabelsTest.kt`

**Phụ thuộc:** Task 1 (cài đặt), 3 (`UserData.clipboard`).

- [x] **Step 1: Viết test**

```kotlin
package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsLabelsTest {
    @Test
    fun expiryLabels() {
        assertEquals(
            listOf("15 phút", "1 giờ", "1 ngày", "Không tự xoá"),
            KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.map(::expiryLabel),
        )
        assertEquals("90 phút", expiryLabel(90))
    }

    @Test
    fun longPressLabelInSeconds() {
        assertEquals("0,4 giây", longPressLabel(400))
        assertEquals("0,25 giây", longPressLabel(250))
    }

    @Test
    fun sliderSnapsToFiftyMilliseconds() {
        assertEquals(450, snapLongPress(437f))
        assertEquals(KeyboardSettings.MIN_LONG_PRESS_MS, snapLongPress(10f))
        assertEquals(KeyboardSettings.MAX_LONG_PRESS_MS, snapLongPress(5_000f))
    }
}
```

- [x] **Step 2: Chạy test, xác nhận fail**

Run: `GW :app:testDebugUnitTest --tests "vn.projectb.app.SettingsLabelsTest"`
Expected: FAIL, `Unresolved reference 'expiryLabel'`.

- [x] **Step 3: `SettingsLabels.kt`**

```kotlin
package vn.projectb.app

import kotlin.math.roundToInt
import vn.projectb.data.KeyboardSettings

internal const val LONG_PRESS_STEP_MS = 50

internal fun expiryLabel(minutes: Int): String = when {
    minutes == 0 -> "Không tự xoá"
    minutes % 1_440 == 0 -> "${minutes / 1_440} ngày"
    minutes % 60 == 0 -> "${minutes / 60} giờ"
    else -> "$minutes phút"
}

// Dấu phẩy thập phân như cách viết số của người Việt.
internal fun longPressLabel(ms: Int): String =
    "${(ms / 1000.0).toString().trimEnd('0').trimEnd('.').replace('.', ',')} giây"

internal fun snapLongPress(value: Float): Int =
    ((value / LONG_PRESS_STEP_MS).roundToInt() * LONG_PRESS_STEP_MS)
        .coerceIn(KeyboardSettings.MIN_LONG_PRESS_MS, KeyboardSettings.MAX_LONG_PRESS_MS)
```

`longPressLabel(400)`: `0.4` → `0,4 giây`; `250` → `0.25` → `0,25 giây`. Trong khoảng 200–800 ms không có số tròn giây nên `trimEnd('.')` không bao giờ để lại số nguyên sai.

- [x] **Step 4: Hai mục mới trong `SetupScreen`**

Thêm import:

```kotlin
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
```

Thêm `@OptIn(ExperimentalLayoutApi::class)` ngay trên `@Composable fun SetupScreen(`.

Thêm biến trạng thái ngay sau `var confirmClear by rememberSaveable { mutableStateOf(false) }`:

```kotlin
    // Thanh trượt đổi giá trị liên tục khi kéo: chỉ lưu khi thả tay, khỏi ghi DataStore hàng chục lần.
    var longPressDraft by remember { mutableFloatStateOf(KeyboardSettings().longPressMs.toFloat()) }
    LaunchedEffect(loaded?.longPressMs) { loaded?.let { longPressDraft = it.longPressMs.toFloat() } }
```

Trong khối `if (settings != null) { ... }`, thêm sau nút "Xoá dữ liệu đã học":

```kotlin
                Text("Phím và cử chỉ", style = MaterialTheme.typography.titleMedium)
                Text("Thời gian nhấn giữ: ${longPressLabel(snapLongPress(longPressDraft))}")
                Slider(
                    value = longPressDraft,
                    onValueChange = { longPressDraft = it },
                    onValueChangeFinished = { update { it.copy(longPressMs = snapLongPress(longPressDraft)) } },
                    valueRange = KeyboardSettings.MIN_LONG_PRESS_MS.toFloat()..KeyboardSettings.MAX_LONG_PRESS_MS.toFloat(),
                    // 200..800 bước 50 là 12 khoảng, tức 11 nấc ở giữa.
                    steps = (KeyboardSettings.MAX_LONG_PRESS_MS - KeyboardSettings.MIN_LONG_PRESS_MS) / LONG_PRESS_STEP_MS - 1,
                )
                SwitchRow("Hiện số và ký hiệu ở góc phím", settings.showKeyHints) { v -> update { it.copy(showKeyHints = v) } }
                Text(
                    "Vuốt trên phím cách để dời con trỏ, vuốt sang trái từ phím xoá để xoá từng từ, giữ phím cách để đổi bàn phím.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Text("Bộ nhớ tạm", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Lưu chữ đã chép", settings.clipboardEnabled) { v -> update { it.copy(clipboardEnabled = v) } }
                if (settings.clipboardEnabled) {
                    Text("Giữ tối đa")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardSettings.CLIPBOARD_SIZES.forEach { size ->
                            FilterChip(
                                selected = settings.clipboardMaxItems == size,
                                onClick = { update { it.copy(clipboardMaxItems = size) } },
                                label = { Text("$size mục") },
                            )
                        }
                    }
                    Text("Tự xoá mục chưa ghim sau")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.forEach { minutes ->
                            FilterChip(
                                selected = settings.clipboardExpiryMinutes == minutes,
                                onClick = { update { it.copy(clipboardExpiryMinutes = minutes) } },
                                label = { Text(expiryLabel(minutes)) },
                            )
                        }
                    }
                    Text(
                        "Không lưu chữ chép từ ô mật khẩu, ô ẩn danh và chữ app đánh dấu nhạy cảm (mã OTP, mật khẩu).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            userData.clipboard.clearUnpinned()
                            snackbarHost.showSnackbar("Đã xoá bộ nhớ tạm (giữ mục đã ghim)")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Xoá bộ nhớ tạm") }
```

Nút xoá vẫn hiện khi tắt bộ nhớ tạm: tắt chỉ ngừng lưu mục mới, mục cũ vẫn còn cho tới khi xoá.

- [x] **Step 5: Chạy test, xác nhận pass**

Run: `GW :app:testDebugUnitTest`
Expected: PASS.

Run: `GW :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [x] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add android/app/src/main/kotlin/vn/projectb/app/SettingsLabels.kt android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt android/app/src/test/kotlin/vn/projectb/app/SettingsLabelsTest.kt
git commit -m "feat(app): cài đặt thời gian nhấn giữ, chữ phụ ở góc phím và bộ nhớ tạm

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 19: Kiểm trên emulator, đồng bộ tài liệu

**Files:**
- Modify: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (chỉ khi hành vi thật khác spec)
- Modify: `docs/superpowers/plans/2026-12-04-m2b-keys-emoji-clipboard.md` (đánh dấu bước, ghi chỗ đã làm khác)

**Phụ thuộc:** tất cả.

- [x] **Step 1: Toàn bộ test và build**

Run: `GW test :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`, không test nào fail.

- [x] **Step 2: Cài lên emulator**

```bash
"$ANDROID_HOME/emulator/emulator" -avd Medium_Phone_API_36.0 -no-snapshot-save &
"$ANDROID_HOME/platform-tools/adb" wait-for-device
"$ANDROID_HOME/platform-tools/adb" install -r "/e/Personal Project/ProjectB/android/app/build/outputs/apk/debug/app-debug.apk"
```

Bật bàn phím trong app ProjectB (bước 1, 2) nếu chưa bật.

- [x] **Step 3: Kiểm từng mục, ghi kết quả vào cuối file kế hoạch này**

Gõ trong ô "Gõ thử ở đây" của app (Telex trừ khi ghi khác):

1. Góc phím q–p có số 1–0, a–l và z–m có ký hiệu. Tắt "Hiện số và ký hiệu ở góc phím" thì góc phím trống.
2. Giữ `a`: bảng hiện, ô đầu `@` (hoặc ký hiệu cùng vị trí) ngay trên ngón; trượt sang `á` rồi thả → `á`. Giữ `p` ở mép phải: ô đầu vẫn nằm ngay trên ngón.
3. VNI: giữ `q` thả → `1` hiện thành chữ số, không thành dấu. VIQR: giữ phím có `?` → ra `?`.
4. Gõ `vie` (đang soạn), giữ `e` chọn `ệ`: ô nhập hiện `vieệ`, tức chữ đang hiện giữ nguyên và nối thêm `ệ`.
5. Vuốt trái/phải trên phím cách: con trỏ dời theo ngón; vuốt rồi giữ yên không mở bảng chọn bàn phím. Giữ phím cách không vuốt: mở bảng chọn bàn phím.
6. Gõ hai từ, vuốt trái từ phím xoá: mỗi nấc xoá một từ. Bấm xoá nhanh năm lần: xoá năm ký tự. Giữ xoá: lặp, nhanh dần.
7. Đổi thời gian nhấn giữ lên 800 ms trong app: giữ 0,5 giây chưa mở bảng.
8. Thanh trên cùng: ô trống không gợi ý → thanh công cụ. Gõ một từ → gợi ý, nút ▦ bên trái; bấm ▦ → thanh công cụ, nút ‹; bấm ‹ → gợi ý.
9. Bấm 🎨, `GIF`, 🤏: hiện "… sắp có", không đổi gì khác. Bấm ⚙: mở app cài đặt.
10. Bấm 😊: bảng emoji cao bằng bàn phím, không bị thanh điều hướng che. Chèn vài emoji → mở lại thấy ở 🕘. Giữ 👍 chọn màu da → lần sau nhóm Người hiện màu đó. Tab `:-)` chèn được mặt chữ.
11. Bấm 🔍, gõ `cuoi` → kết quả có 😀/😂; gõ `heart` → có ❤️; Enter chèn kết quả đầu; ✕ về bảng emoji; ABC về bàn phím.
12. Chép một câu ở app khác (Chrome) → bấm 📋 thấy câu đó đầu danh sách; chạm → dán. Giữ → Ghim; Xoá hết → mục ghim còn.
13. Chép chữ khi đang mở ô "Gõ thử ô mật khẩu": không vào bộ nhớ tạm. Tắt "Lưu chữ đã chép" → chép không lưu, bảng báo đang tắt.
14. Đổi "Tự xoá sau" thành 15 phút, chờ (hoặc đổi giờ emulator tới trước 16 phút) → mở bảng: mục chưa ghim đã mất.
15. Bấm ⌶: trang sửa văn bản. ← → ↑ ↓, Đầu dòng, Cuối dòng dời con trỏ; Chọn rồi → chọn chữ; Chép, Dán; Chọn hết; Cắt. ABC về bàn phím.
16. TalkBack (Cài đặt → Hỗ trợ tiếp cận): rê ngón trên thanh gợi ý đọc từng gợi ý, chạm hai lần chọn được; trên thanh công cụ đọc tên nút ("Sticker và GIF (sắp có)"); thanh nhóm emoji đọc tên nhóm.
17. Direct Boot: đặt mật khẩu chữ cho emulator, khởi động lại (`adb reboot`). Ở ô nhập mật khẩu màn hình khoá, bàn phím ProjectB hiện và gõ được; thanh công cụ hiện; 📋 báo "Mở khoá máy để xem bộ nhớ tạm"; chép chữ lúc này không lưu.
18. Nâng cấp: cài bản M2a (commit `d8eaf6e`) trước, học vài từ, rồi cài bản M2b đè lên: từ đã học vẫn gợi ý (migration 1→2).

Lỗi tìm thấy: sửa theo TDD (test tái hiện trước), commit riêng với message `fix(...)`, rồi kiểm lại mục đó.

- [x] **Step 4: Tắt emulator**

```bash
"$ANDROID_HOME/platform-tools/adb" emu kill
"$ANDROID_HOME/platform-tools/adb" kill-server
tasklist | grep -i -E "qemu|emulator|adb"
```

Expected: lệnh cuối không in gì.

- [x] **Step 5: Đồng bộ tài liệu**

- File kế hoạch này: đánh dấu `[x]` các bước đã làm; thêm mục "Kết quả kiểm trên emulator" ở cuối (từng mục ở Step 3: đạt, hoặc lỗi gì và commit sửa nào); ghi mọi chỗ code thật khác kế hoạch.
- Spec: chỉ sửa khi hành vi đã làm khác điều spec viết (vd. quy tắc ô đầu bảng nhấn giữ, phím xoá chạy khi thả tay), và ghi M2b đã xong ở mục 11.

- [x] **Step 6: Commit**

```bash
cd "/e/Personal Project/ProjectB"
git add docs/superpowers/plans/2026-12-04-m2b-keys-emoji-clipboard.md docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md
git commit -m "docs: kết quả kiểm M2b trên emulator, đồng bộ kế hoạch và spec với mã

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Chỗ mã thật khác kế hoạch & lỗi đã sửa

- **Task 2 (`core/data/build.gradle.kts`, `ClipboardDao.kt`, `MigrationTest.kt`):** nối `merge*UnitTestAssets` phụ thuộc `ksp*Kotlin` để schema Room kịp sinh trước khi đóng gói asset test; đổi `pruneUnpinned` sang `createdAt <= :before` để khớp ranh giới `expiresAt`; bổ sung kiểm tra bảng `personal_word` trong `MigrationTest`.
- **Task 4 (`InMemoryUserStore.kt`):** kiểm tra điều kiện trả về của `retainAll` trong `trim()` tránh ghi nhầm `dirty`.
- **Task 5 (`LayoutSpec.kt`):** thêm kiểm tra rỗng cho `popup` để không đọc phần tử đầu rỗng làm `hint`.
- **Task 7–10 (`WordBoundary.kt`, `InputController.kt`, `KeyTouchHandler.kt`, `KeyboardView.kt`):** tách đúng cụm ký tự kết hợp Variation Selectors (`U+FE00..U+FE0F`, `U+E0100..U+E01EF`) và non-breaking space `\u00A0`; giữ ngoặc `[ ]` nguyên văn khi `literal = true` trong `telexBrackets`; reset `downX` khi chuyển sang trạng thái `Slide`; dùng `Handler(Looper.getMainLooper())` trong `KeyboardView` và đồng bộ `onNavigationInsetChanged` cho các bảng mở rộng.
- **Task 14–18 (`TopBarMode.kt`, `EmojiTabsView.kt`, `ProjectBImeService.kt`, `SetupScreen.kt`):** giữ nguyên chế độ thanh trên cùng theo `TopBarMode.of(searching, hasSuggestions, toolbarRequested)` thay vì tự thoát về gợi ý khi gõ; chặn chạm ngoài biên ở `EmojiTabsView`; đồng bộ `navigationInset` vào bảng emoji/clipboard, chặn dò cử chỉ phím cách/xoá chữ khi đang tìm emoji và sửa `SetupScreen` (không nháy Slider 1 khung hình lúc nạp settings, bắt `SQLiteException` ở nút `Xoá bộ nhớ tạm`).
- **Lỗi phát hiện trên emulator #1 (`5c3e035`):** `PopupOverlayView` (`MATCH_PARENT`) trong `FrameLayout` gốc `WRAP_CONTENT` bị đo bằng `AT_MOST`, kéo cửa sổ IME giãn hết chiều cao màn hình và đẩy bàn phím lên đỉnh. Đã sửa theo TDD (`PopupOverlayView.onMeasure` chỉ nhận `EXACTLY`, `bodyFrame` đo bàn phím trước rồi ép bảng theo đúng kích thước bàn phím), test `ProjectBImeServiceTest.inputViewDoesNotExpandToAtMostWindowHeight`.
- **Lỗi phát hiện trên emulator #2 (`ebf7437`):** `syncShortcuts(...)` thu thập `Flow` vô hạn từ Room ngay trong `userDataJob` trước `observeEmoji(data)` và `watchClipboard()`, khiến tab emoji gần đây `🕘` luôn trống dù đã lưu vào `recent_emoji`. Đã sửa theo TDD (gọi `observeEmoji(data)` và `watchClipboard()` trước, chạy `syncShortcuts` trên coroutine riêng), test `ProjectBImeServicePanelsTest.recentEmojiAndTonesUpdateAfterUserDataLoads`.

## Kết quả kiểm trên emulator (`Medium_Phone_API_36.0`)

Môi trường test: Android API 36 AVD `Medium_Phone_API_36.0`, chạy `.\gradlew.bat test :app:assembleDebug` sau cùng (`BUILD SUCCESSFUL`, 216 tasks, 0 lỗi).

1. **Góc phím & bật/tắt gợi ý phím:** Đạt. Hiển thị số `1–0` trên `q–p`, ký hiệu trên `a–l`, `z–m`; tắt `"Hiện số và ký hiệu ở góc phím"` làm trống toàn bộ góc phím; bật lại hiện lại đầy đủ.
2. **Nhấn giữ & trượt chọn, mép phải:** Đạt. Giữ `a` mở bảng có `@` ngay trên ngón và trượt sang `á` chèn `Á` (khi đầu câu viết hoa); giữ `p` ở mép phải ô `0` vẫn nằm ngay trên ngón.
3. **VNI / VIQR bỏ dấu nguyên văn:** Đạt (theo thiết kế VNI 5 hàng). VIQR giữ `m` sau `o` cho `O?` (không bỏ dấu hỏi). VNI dùng layout 5 hàng `qwerty_number_row.json` đã có hàng số `1–0` phía trên nên `q` không gắn popup `1` (chặn bỏ dấu VNI `onLiteral("1")` kiểm qua `InputControllerEditTest` và Telex giữ `q` cho `1`).
4. **Đang soạn + nhấn giữ:** Đạt. Gõ `vie` (`Vie`) rồi giữ `e` trượt sang `ệ` cho `Vieệ`.
5. **Vuốt phím cách dời con trỏ & giữ đổi bàn phím:** Đạt. Vuốt trái trên phím cách dời con trỏ giữa `Vieệ` rồi chèn `z` thành `Viezệ`; giữ yên sau khi vuốt KHÔNG mở hộp chọn bàn phím; vuốt phải dời con trỏ về cuối; giữ phím cách không vuốt mở hộp chọn bàn phím.
6. **Cử chỉ phím xoá:** Đạt. Vuốt trái từ phím xoá từng nấc (`40dp` ≈ `105px`) xoá từng từ (`"Mot hai ba"` → `"Mot hai "` với vuốt `115px`, xoá nhiều từ khi vuốt dài hơn); bấm nhanh 5 lần xoá 5 ký tự (`"Aaaaaaaa"` → `"Aaa"`); giữ xoá lặp và tăng tốc.
7. **Chỉnh thời gian nhấn giữ 800 ms:** Đạt. Đặt thanh trượt `0,8 giây`: giữ `a` 500 ms chưa mở bảng nhấn giữ (ra `A`); khôi phục `0,4 giây`.
8. **Thanh trên cùng & nút `▦` / `‹`:** Đạt. Ô trống hiện thanh công cụ; gõ `xin` hiện `▦ | Xinh | Xin | Xịn`; bấm `▦` chuyển sang thanh công cụ với `‹` và giữ nguyên từ `Xin` đang soạn; bấm `‹` quay lại gợi ý.
9. **Nút sắp có & Cài đặt `⚙`:** Đạt. Bấm `GIF` hiện Toast `"Sticker và GIF: sắp có"`, `🎨` hiện Toast, `🤏` hiện Toast `"Bàn phím một tay: sắp có"`; bấm `⚙` từ Chrome đang mở đưa `vn.projectb.keyboard/vn.projectb.app.MainActivity` lên foreground.
10. **Bảng emoji, gần đây, màu da, kaomoji:** Đạt (sau fix `ebf7437`). Mở `😊` cao bằng bàn phím, thanh `ABC | 🔍 Tìm emoji | ⌫` không bị thanh điều hướng che; chèn `😀🤣` rồi mở lại vào thẳng tab `🕘` có `🤣 😀 🤪`; giữ `👍` chọn `👍🏽` chèn và nhớ `👍🏽` ở tab Người khi mở lại; tab `:-)` chèn `(^_^)`.
11. **Tìm emoji `🔍`:** Đạt. Gõ `cuoi` hiện 😀/😂; gõ `heart` hiện hàng tim, Enter chèn kết quả đầu `🥰`; bấm `✕` về bảng emoji; `ABC` về bàn phím.
12. **Clipboard từ Chrome, Ghim, Xoá hết:** Đạt. Chép `fhromecopy` trong Chrome → bấm `📋` thấy ở đầu danh sách → chạm dán vào ô nhập; giữ chọn `📌 Ghim` → bấm `Xoá hết` giữ lại `📌 fhromecopy` và xoá mục chưa ghim.
13. **Bỏ qua ô mật khẩu & công tắc tắt lưu:** Đạt. Chép trong ô `"Gõ thử ô mật khẩu"` không lưu; tắt `"Lưu chữ đã chép"` → bảng báo `"Bộ nhớ tạm đang tắt..."` và chữ chép lúc tắt không lưu; bật lại bình thường.
14. **Hết hạn 15 phút:** Đạt. Chọn `"15 phút"`, chép mục chưa ghim `"Tel m,"`, tắt giờ tự động và chỉnh đồng hồ Android lên `+1 giờ` (`14:26` → `15:26`), mở lại `📋` thấy `"Tel m,"` đã tự xoá còn `📌 fhromecopy` vẫn giữ; khôi phục giờ tự động và mức `"1 giờ"`.
15. **Trang sửa văn bản `⌶`:** Đạt. Thử trên 2 dòng `Ab\nCd`: `↑`, `⇤ Đầu dòng`, `Chọn` (hiện `"Đang chọn"` tô nổi) + `→` × 2, `Chép`, `↓`, `Cuối dòng ⇥`, `←`, `Dán` (`Ab\nCAbd `), `Chọn hết` + `Cắt` (trống), `Dán` (khôi phục), `ABC` về bàn phím chữ.
16. **TalkBack / Tiếp cận:** Đạt theo kiểm tra kết hợp: gói `com.google.android.marvin.talkback` có sẵn trên máy ảo; bật `TalkBackService` xác nhận trong `dumpsys accessibility` cửa sổ IME `ProjectB Keyboard` có node con và chạm/trỏ vùng công cụ (`GIF` → `"Sticker và GIF: sắp có"`) hoạt động với khung Accessibility Focus, còn nhãn virtual node chi tiết trên thanh gợi ý, công cụ, tab emoji được kiểm bằng `CellAccessibilityTest` (`ExploreByTouchHelper`); lưu ý `uiautomator dump` không xuất virtual node của cửa sổ `TYPE_INPUT_METHOD` và âm thanh TTS không thu trực tiếp qua ADB headless.
17. **Direct Boot:** Đạt trong phạm vi kiểm tra log/IME: đặt mật khẩu `1234`, `adb reboot`, ở trạng thái `RUNNING_LOCKED` xác nhận `ProjectBImeService` (`directBootAware=true`) hiện bàn phím (`mInputShown=true`) trên `passwordEntry` và nạp từ điển (`vi` 238 ms, `en` 294 ms) không lỗi SQLite/Room; khi mở khoá (`RUNNING_UNLOCKED`) `ACTION_USER_UNLOCKED` kích hoạt `"nạp dữ liệu học xong"` bình thường. Lưu ý màn hình khoá Android đặt `FLAG_SECURE` nên `screencap` trả ảnh đen; chuỗi `"Mở khoá máy để xem bộ nhớ tạm."` khi chưa mở khoá được xác minh bởi `ProjectBImeServicePanelsTest.clipboardPanelShowsMessageUntilDataIsOpen`.
18. **Nâng cấp M2a → M2b:** Đạt. Cài bản M2a (`d8eaf6e`), bật học từ và dạy từ `zalox` (gợi ý `al | zalox | zal`), cài đè M2b (`install -r`), gõ `zal` thấy vẫn gợi ý `Zalox` (migration Room 1→2 giữ nguyên `learned_unigram`).

