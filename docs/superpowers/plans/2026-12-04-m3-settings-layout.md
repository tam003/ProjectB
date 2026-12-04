# M3: App cài đặt mới, bố cục bàn phím, bàn phím số, rung, TalkBack đọc phím — Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thay app cài đặt cuộn dài bằng app chia màn hình theo kiểu Laban Key (danh sách chia mục, mỗi mục một màn hình con), thêm chỉnh chiều cao/cỡ chữ/khe phím có khung xem trước thật, chế độ một tay, công tắc hàng số, bàn phím số/điện thoại/ngày giờ riêng, công tắc rung và cho TalkBack đọc từng phím.

**Architecture:** Cài đặt mới nằm trong `KeyboardSettings` (cùng DataStore, kẹp giá trị khi đọc). Phần tính toán thuần (chiều cao hàng có giới hạn 50% cửa sổ, chọn trang/bố cục theo ô nhập, bàn phím số theo cờ, lời đọc TalkBack, dòng mô tả trong app) tách thành object/hàm thuần có test JVM. `KeyboardView` nhận thêm `Appearance` (chiều cao, cỡ chữ, khe, một tay), `KeyHaptics` và nút ảo TalkBack qua `CellAccessibility` có sẵn. App cài đặt dùng Navigation Compose với route chuỗi; màn hình Bố cục nhúng `KeyboardView` thật qua `AndroidView`.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, Compose BOM 2025.01.01 (material3 1.3.x), Navigation Compose 2.8.5, `material-icons-core`, DataStore Preferences, Robolectric 4.14.1, Compose UI test (Robolectric).

**Spec:** `docs/superpowers/specs/2026-12-04-m3-settings-layout-design.md` (đã duyệt).

---

## Quy ước chung

- Làm trên nhánh `feat/m3-settings-layout` tạo từ `main` (như M2a). Không push: repo không có remote.
- Lệnh Gradle (gọi tắt `GW` trong các bước):
  `cd "/e/Personal Project/ProjectB/android" && JAVA_HOME="/c/Program Files/Java/jdk-21.0.10" ./gradlew`
  Java mặc định của máy (25) làm Gradle 8.12 hỏng, nên luôn đặt `JAVA_HOME` như trên. Không chạy `./gradlew --stop` khi có agent khác đang build.
- Mỗi task theo TDD: viết test → chạy thấy hỏng → viết mã → chạy thấy qua → commit. Riêng màn hình Compose không có logic, bước kiểm là build (`GW :app:assembleDebug`) và test điều hướng ở Task 14.
- Chú thích trong mã viết tiếng Việt và chỉ giải thích *vì sao*, không kể lại mã làm gì.
- Commit theo đường dẫn (`git add <file>...`), không `git add -A`/`git add .`, không bao giờ stage file `Zz*`. Không dùng `git stash`, `git checkout -- <file>`, `git reset`.
- Mọi commit kết thúc bằng dòng:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`
- Test Robolectric dùng `@RunWith(RobolectricTestRunner::class)` và `@Config(sdk = [34])`; mật độ mặc định là 1 (một dp là một pixel).
- Không tải gì ngoài phụ thuộc Gradle ghi trong Task 9. Bước tải biểu tượng (Task 9, Step 3) phải được người dùng đồng ý trước; agent thực thi dừng lại và báo controller hỏi.
- Không lấy mã, tài nguyên, từ điển của Laban Key; Laban Key chỉ là nơi tham khảo cách sắp xếp. Không commit file `.apkm`.
- Đếm dòng/đường dẫn trong kế hoạch theo mã ở commit `f2253b4`; nếu số dòng lệch, tìm theo đoạn mã được trích.

## CỐ Ý chưa làm ở M3

| Việc | Lý do / để khi nào |
|---|---|
| Âm thanh khi gõ | Làm cùng chủ đề ở M4 (người dùng chốt). |
| Chỉnh độ mạnh rung | Người dùng chốt: chỉ bật/tắt. |
| Nội dung tab Chủ đề | M4. Khung thanh tab dưới có sẵn nhưng ẩn bằng `SHOW_THEME_TAB = false`. |
| Phím cạnh phím cách, vị trí phím emoji/đổi ngôn ngữ | Để sau (spec §2). |
| Quay lại bàn phím số từ trang ký hiệu | Phím ABC ở trang ký hiệu vẫn về bàn phím chữ; vào lại ô số là có bàn phím số. |
| Nâng ngón để gõ (TalkBack) | Spec §2: chỉ chạm để nghe, chạm đúp để gõ. |
| Báo trong app khi chiều cao bị giới hạn | Spec §4.1: khung xem trước tự cho thấy. |
| Hai lỗi nhỏ còn lại của M2b (mất mục chép đầu tiên sau khi bàn phím khởi động, 🥰 đứng trước ❤️) | Spec §9 để tuỳ chọn; không nằm trong kế hoạch này. |
| Bề ngang một tay cuối cùng | Kế hoạch dùng 80%; người làm Task 15 chỉnh hằng `ONE_HANDED_WIDTH` nếu thử trên emulator thấy chật. |

## Thứ tự và các đợt (wave)

Task trong cùng một đợt sửa các file khác nhau, có thể giao song song. Đợt sau phụ thuộc đợt trước.

| Đợt | Task | Phụ thuộc |
|---|---|---|
| 1 | 1. Cài đặt mới · 2. `KeyboardSizing` · 3. Trang và bố cục số · 5. Rung có công tắc · 9. Phụ thuộc app và biểu tượng · 11. Thành phần giao diện app | — |
| 2 | 4. Phím một tay và hình học · 10. Dòng mô tả và làm tròn thanh trượt · 12. Các màn hình con | 4 cần 1; 10 cần 1; 12 cần 1, 11 |
| 3 | 6. `KeyboardView` theo `Appearance` | 1, 2, 4, 5 |
| 4 | 7. TalkBack đọc phím · 13. Màn hình Bố cục có khung xem trước | 7 cần 6; 13 cần 3, 6, 9, 10, 11 |
| 5 | 8. Nối mọi thứ vào `ProjectBImeService` · 14. Trang chủ, điều hướng, `MainActivity` | 8 cần 3, 4, 5, 6, 7; 14 cần 9–13 |
| 6 | 15. Kiểm trên emulator và đồng bộ spec | tất cả |

File dùng chung cần để ý: `KeyboardView.kt` (Task 4, 5, 6, 7 — mỗi đợt một task), `ProjectBImeService.kt` (Task 4, 8), `ToolbarView.kt` (Task 5, 8).

## Điểm dễ hỏng

1. **Thêm `KeyCode` làm hỏng các `when` vét cạn.** `KeyboardView.labelFor` và `ProjectBImeService.handleKey` không có nhánh `else`; Task 4 thêm nhánh cho hai mã mới ngay trong cùng commit. `KeyDescriptions` (Task 7) cũng vét cạn.
2. **Chiều cao hàng giờ phụ thuộc số hàng.** `KeyboardView` phải tính lại chiều cao hàng trong `onMeasure` và dùng đúng con số đó cho `KeyboardGeometry`, không dùng `key_row_height` thô nữa.
3. **Giới hạn 50% không được kéo bàn phím thấp hơn mặc định.** Điện thoại nằm ngang 360dp ở mức 100% đã hơi quá 50% (4 × 40 + 32 = 192 > 180). Test `landscapeIsShorter` giữ nguyên 4 × 40 (spec §4.1 đã ghi).
4. **Khung xem trước trong app tự cộng khoảng đệm thanh điều hướng** của Activity (edge-to-edge). Phải đặt `reserveNavigationInset = false`.
5. **`currentInputEditorInfo` là null trong Robolectric** và không phải lúc nào cũng mới. Service lưu `inputType`/`imeOptions` của ô nhập ở `onStartInputView`.
6. **`AudioDeviceCallback` phải huỷ đăng ký trong `onDestroy`**, không thì test `destroyedServiceIsNotKeptAlive` hỏng vì callback giữ service.
7. **`ExploreByTouchHelper` không tự biết bố cục đổi.** `KeyboardView` gọi `accessibility.invalidateRoot()` mỗi lần `setState`/`setAppearance`.
8. **Thêm khoá DataStore không được làm mất cài đặt cũ.** Thiếu khoá thì dùng mặc định; enum lạ thì về mặc định.
9. **Navigation Compose:** dùng route chuỗi. Route kiểu an toàn cần plugin serialization cho `:app`, kế hoạch không thêm.
10. **`Slider.steps` là số nấc ở giữa**, không phải số bước: 80..130 bước 5 là 10 khoảng, tức `steps = 9`.
11. **Hai `Scaffold` lồng nhau** sẽ cộng khoảng đệm thanh hệ thống hai lần. Ngoài cùng dùng `Column`, chỉ màn hình con dùng `Scaffold`.

## Cấu trúc file

**`:core:data`**
- `OneHanded.kt` (mới): `enum class OneHanded { OFF, LEFT, RIGHT }`, `enum class HandSide { LEFT, RIGHT }`.
- `KeyboardSettings.kt`: 7 trường mới, hằng số khoảng giá trị, `numberRowShown`, `withOneHanded`, `toggledOneHanded`, `switchedOneHandedSide`.
- `SettingsRepository.kt`: 7 khoá mới, kẹp khi đọc, ghi.

**`:keyboard`**
- `layout/KeyboardSizing.kt` (mới): chiều cao hàng có giới hạn.
- `layout/Page.kt` (mới): `enum class Page`, `object LayoutChooser`.
- `layout/NumberPad.kt` (mới): bỏ `.`/`-` theo cờ ô số, nới phím 0.
- `layout/LayoutRepository.kt`: `get(name)` có cache (Task 3), bỏ các thuộc tính cũ (Task 8).
- `layout/LayoutSpec.kt`: `KeyCode.ONE_HANDED_SWITCH`, `KeyCode.ONE_HANDED_EXIT`.
- `layout/KeyboardGeometry.kt`: tham số `oneHanded`, hai nút bên phần trống.
- `assets/layouts/number.json`, `phone.json`, `datetime.json` (mới).
- `view/KeyHaptics.kt` (mới): rung có công tắc.
- `view/KeyDescriptions.kt` (mới): lời đọc TalkBack.
- `view/KeyboardView.kt`: nhãn hai phím mới (4), `haptics` (5), `Appearance` + `reserveNavigationInset` (6), TalkBack (7).
- `view/SuggestionStripView.kt`, `view/ToolbarView.kt`: `haptics` (5); `ToolbarButton.ONE_HANDED` sẵn sàng (8).
- `ime/Headphones.kt` (mới): theo dõi tai nghe.
- `ime/ProjectBImeService.kt`: `saveSettings`, xử lý hai phím một tay (4); trang/bố cục, cài đặt mới, tai nghe, nút một tay (8).
- `input/FieldPolicy.kt`: thêm `isPassword`, bỏ `prefersSymbols` (8).

**`:app`** (gói `vn.projectb.app`)
- `AppIcons.kt` (mới, Task 9); `res/drawable/ic_*.xml`, `assets/licenses/material-symbols-LICENSE.txt` (mới, nếu người dùng đồng ý tải).
- `SettingsSummaries.kt` (mới, Task 10); `SettingsLabels.kt`: thêm `snapToStep`.
- `SettingsEditor.kt`, `SettingsComponents.kt` (mới, Task 11).
- `InputMethodScreen.kt`, `SuggestionsScreen.kt`, `KeysScreen.kt`, `FeedbackScreen.kt`, `ClipboardScreen.kt`, `PrivacyScreen.kt`, `AboutScreen.kt`, `TryScreen.kt` (mới, Task 12).
- `LayoutScreen.kt` (mới, Task 13).
- `Routes.kt`, `ProjectBApp.kt`, `HomeScreen.kt` (mới), `ShortcutScreen.kt`, `MainActivity.kt` (sửa), `SetupScreen.kt` (xoá) — Task 14.

---

## Task 1: Cài đặt mới trong `KeyboardSettings`

**Files:**
- Create: `android/core/data/src/main/kotlin/vn/projectb/data/OneHanded.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt`
- Create test: `android/core/data/src/test/kotlin/vn/projectb/data/KeyboardSettingsTest.kt`
- Modify test: `android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Viết test hỏng**

`KeyboardSettingsTest.kt`:

```kotlin
package vn.projectb.data

import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyboardSettingsTest {
    @Test
    fun vniAlwaysShowsNumberRow() {
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VNI, numberRow = false).numberRowShown)
        assertFalse(KeyboardSettings(inputMethod = InputMethod.TELEX, numberRow = false).numberRowShown)
        assertTrue(KeyboardSettings(inputMethod = InputMethod.VIQR, numberRow = true).numberRowShown)
    }

    @Test
    fun toggleRemembersLastSide() {
        val left = KeyboardSettings().withOneHanded(OneHanded.LEFT)
        assertEquals(HandSide.LEFT, left.oneHandedSide)
        val off = left.toggledOneHanded()
        assertEquals(OneHanded.OFF, off.oneHanded)
        assertEquals(HandSide.LEFT, off.oneHandedSide)
        assertEquals(OneHanded.LEFT, off.toggledOneHanded().oneHanded)
    }

    @Test
    fun toggleDefaultsToRight() {
        assertEquals(OneHanded.RIGHT, KeyboardSettings().toggledOneHanded().oneHanded)
    }

    @Test
    fun switchSideOnlyWhileOneHanded() {
        val right = KeyboardSettings().withOneHanded(OneHanded.RIGHT)
        assertEquals(OneHanded.LEFT, right.switchedOneHandedSide().oneHanded)
        assertEquals(HandSide.LEFT, right.switchedOneHandedSide().oneHandedSide)
        assertEquals(OneHanded.OFF, KeyboardSettings().switchedOneHandedSide().oneHanded)
    }
}
```

Thêm vào `SettingsRepositoryTest.kt` (thêm import `androidx.datastore.preferences.core.intPreferencesKey`):

```kotlin
    @Test
    fun layoutSettingsPersist() = runTest {
        val repository = SettingsRepository(store())
        repository.update {
            it.copy(keyboardHeightPercent = 120, keyTextPercent = 90, keyGapDp = 5, numberRow = true, hapticsEnabled = false)
                .withOneHanded(OneHanded.LEFT)
        }
        val saved = repository.settings.first()
        assertEquals(120, saved.keyboardHeightPercent)
        assertEquals(90, saved.keyTextPercent)
        assertEquals(5, saved.keyGapDp)
        assertEquals(true, saved.numberRow)
        assertEquals(false, saved.hapticsEnabled)
        assertEquals(OneHanded.LEFT, saved.oneHanded)
        assertEquals(HandSide.LEFT, saved.oneHandedSide)
    }

    @Test
    fun outOfRangeLayoutValuesAreClamped() = runTest {
        val store = store()
        store.edit {
            it[intPreferencesKey("keyboard_height_percent")] = 500
            it[intPreferencesKey("key_text_percent")] = 10
            it[intPreferencesKey("key_gap_dp")] = -4
            it[stringPreferencesKey("one_handed")] = "MIDDLE"
            it[stringPreferencesKey("one_handed_side")] = "UP"
        }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(130, settings.keyboardHeightPercent)
        assertEquals(80, settings.keyTextPercent)
        assertEquals(0, settings.keyGapDp)
        assertEquals(OneHanded.OFF, settings.oneHanded)
        assertEquals(HandSide.RIGHT, settings.oneHandedSide)
    }

    // File cài đặt của bản M2b không có khoá mới: giữ giá trị cũ, phần mới lấy mặc định.
    @Test
    fun oldFileKeepsValuesAndGetsNewDefaults() = runTest {
        val store = store()
        store.edit {
            it[stringPreferencesKey("input_method")] = "VNI"
            it[intPreferencesKey("long_press_ms")] = 300
        }
        val settings = SettingsRepository(store).settings.first()
        assertEquals(InputMethod.VNI, settings.inputMethod)
        assertEquals(300, settings.longPressMs)
        assertEquals(100, settings.keyboardHeightPercent)
        assertEquals(3, settings.keyGapDp)
        assertEquals(true, settings.hapticsEnabled)
        assertEquals(false, settings.numberRow)
    }
```

- [x] **Step 2: Chạy, thấy hỏng biên dịch**

Run: `GW :core:data:testDebugUnitTest --tests "vn.projectb.data.KeyboardSettingsTest" --tests "vn.projectb.data.SettingsRepositoryTest"`
Expected: FAIL, `Unresolved reference: OneHanded` / `numberRowShown`.

- [x] **Step 3: Viết mã**

`OneHanded.kt`:

```kotlin
package vn.projectb.data

/** Chế độ một tay: tắt, hoặc dồn phím về bên trái/phải. */
enum class OneHanded { OFF, LEFT, RIGHT }

/** Bên dùng lại khi bật chế độ một tay từ thanh công cụ. */
enum class HandSide { LEFT, RIGHT }
```

`KeyboardSettings.kt`: thêm vào cuối danh sách tham số (sau `clipboardExpiryMinutes`):

```kotlin
    val keyboardHeightPercent: Int = DEFAULT_HEIGHT_PERCENT,
    val keyTextPercent: Int = DEFAULT_TEXT_PERCENT,
    /** Khoảng lùi vào mỗi cạnh khi vẽ phím; vùng nhận chạm không đổi. */
    val keyGapDp: Int = DEFAULT_KEY_GAP_DP,
    val oneHanded: OneHanded = OneHanded.OFF,
    val oneHandedSide: HandSide = HandSide.RIGHT,
    val numberRow: Boolean = false,
    val hapticsEnabled: Boolean = true,
```

Thêm vào thân class (sau `toEngineConfig`):

```kotlin
    /** VNI dùng số để bỏ dấu nên luôn có hàng số, bất kể công tắc. */
    val numberRowShown: Boolean get() = numberRow || inputMethod == InputMethod.VNI

    fun withOneHanded(mode: OneHanded): KeyboardSettings = copy(
        oneHanded = mode,
        oneHandedSide = when (mode) {
            OneHanded.LEFT -> HandSide.LEFT
            OneHanded.RIGHT -> HandSide.RIGHT
            OneHanded.OFF -> oneHandedSide
        },
    )

    /** Nút một tay trên thanh công cụ: đang bật thì tắt, đang tắt thì bật lại bên đã dùng lần trước. */
    fun toggledOneHanded(): KeyboardSettings =
        if (oneHanded != OneHanded.OFF) {
            copy(oneHanded = OneHanded.OFF)
        } else {
            withOneHanded(if (oneHandedSide == HandSide.LEFT) OneHanded.LEFT else OneHanded.RIGHT)
        }

    fun switchedOneHandedSide(): KeyboardSettings = when (oneHanded) {
        OneHanded.LEFT -> withOneHanded(OneHanded.RIGHT)
        OneHanded.RIGHT -> withOneHanded(OneHanded.LEFT)
        OneHanded.OFF -> this
    }
```

Thêm vào `companion object`:

```kotlin
        const val MIN_SIZE_PERCENT = 80
        const val MAX_SIZE_PERCENT = 130
        const val SIZE_PERCENT_STEP = 5
        const val DEFAULT_HEIGHT_PERCENT = 100
        const val DEFAULT_TEXT_PERCENT = 100
        const val MIN_KEY_GAP_DP = 0
        const val MAX_KEY_GAP_DP = 8
        const val DEFAULT_KEY_GAP_DP = 3
```

`SettingsRepository.kt`: thêm vào `private object Keys`:

```kotlin
    val HEIGHT_PERCENT = intPreferencesKey("keyboard_height_percent")
    val TEXT_PERCENT = intPreferencesKey("key_text_percent")
    val KEY_GAP = intPreferencesKey("key_gap_dp")
    val ONE_HANDED = stringPreferencesKey("one_handed")
    val ONE_HANDED_SIDE = stringPreferencesKey("one_handed_side")
    val NUMBER_ROW = booleanPreferencesKey("number_row")
    val HAPTICS = booleanPreferencesKey("haptics_enabled")
```

Trong `Preferences.toSettings()`, đổi dòng `inputMethod = ...` sang dùng hàm chung và thêm các trường mới sau `clipboardExpiryMinutes`:

```kotlin
        inputMethod = enumOrDefault(this[Keys.METHOD], defaults.inputMethod),
```

```kotlin
        keyboardHeightPercent = (this[Keys.HEIGHT_PERCENT] ?: defaults.keyboardHeightPercent)
            .coerceIn(KeyboardSettings.MIN_SIZE_PERCENT, KeyboardSettings.MAX_SIZE_PERCENT),
        keyTextPercent = (this[Keys.TEXT_PERCENT] ?: defaults.keyTextPercent)
            .coerceIn(KeyboardSettings.MIN_SIZE_PERCENT, KeyboardSettings.MAX_SIZE_PERCENT),
        keyGapDp = (this[Keys.KEY_GAP] ?: defaults.keyGapDp)
            .coerceIn(KeyboardSettings.MIN_KEY_GAP_DP, KeyboardSettings.MAX_KEY_GAP_DP),
        oneHanded = enumOrDefault(this[Keys.ONE_HANDED], defaults.oneHanded),
        oneHandedSide = enumOrDefault(this[Keys.ONE_HANDED_SIDE], defaults.oneHandedSide),
        numberRow = this[Keys.NUMBER_ROW] ?: defaults.numberRow,
        hapticsEnabled = this[Keys.HAPTICS] ?: defaults.hapticsEnabled,
```

Thêm hàm (cạnh `MAX_CLIPBOARD_ITEMS`):

```kotlin
private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    name?.let { stored -> enumValues<E>().firstOrNull { it.name == stored } } ?: default
```

Trong `MutablePreferences.write`, thêm:

```kotlin
    this[Keys.HEIGHT_PERCENT] = settings.keyboardHeightPercent
    this[Keys.TEXT_PERCENT] = settings.keyTextPercent
    this[Keys.KEY_GAP] = settings.keyGapDp
    this[Keys.ONE_HANDED] = settings.oneHanded.name
    this[Keys.ONE_HANDED_SIDE] = settings.oneHandedSide.name
    this[Keys.NUMBER_ROW] = settings.numberRow
    this[Keys.HAPTICS] = settings.hapticsEnabled
```

Import `vn.projectb.vietnamese.InputMethod` trong `SettingsRepository.kt` có thể thành thừa sau khi đổi dòng `inputMethod`; xoá nếu trình biên dịch báo.

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :core:data:testDebugUnitTest`
Expected: PASS (cả các test cũ của `:core:data`).

- [x] **Step 5: Commit**

```bash
git add android/core/data/src/main/kotlin/vn/projectb/data/OneHanded.kt android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt android/core/data/src/test/kotlin/vn/projectb/data/KeyboardSettingsTest.kt android/core/data/src/test/kotlin/vn/projectb/data/SettingsRepositoryTest.kt
git commit -m "feat(data): cài đặt chiều cao, cỡ chữ, khe phím, một tay, hàng số và rung

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 2: `KeyboardSizing` — chiều cao hàng có giới hạn

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardSizing.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/KeyboardSizingTest.kt`

**Phụ thuộc:** không.

Quy tắc (spec §4.1): hàng = gốc × phần trăm; thanh trên cùng + các hàng không quá 50% chiều cao cửa sổ, **nhưng giới hạn này không kéo xuống thấp hơn chiều cao gốc 100%**; hàng không thấp hơn mức tối thiểu (36dp dọc, 30dp ngang); mâu thuẫn thì giữ tối thiểu.

- [x] **Step 1: Viết test hỏng**

```kotlin
package vn.projectb.keyboard.layout

import kotlin.test.Test
import kotlin.test.assertEquals

// Mọi số tính theo dp với mật độ 1. Thanh trên cùng 40 khi dọc, 32 khi ngang.
class KeyboardSizingTest {
    private fun row(base: Float = 54f, percent: Int, rows: Int = 4, window: Float, top: Float = 40f, min: Float = 36f) =
        KeyboardSizing.rowHeight(base, percent, rows, window, top, min)

    @Test
    fun defaultIsUnchanged() {
        assertEquals(54f, row(percent = 100, window = 640f))
    }

    @Test
    fun tallPhoneGrowsFully() {
        assertEquals(70.2f, row(percent = 130, window = 914f), 0.01f)
    }

    // (640 / 2 - 40) / 4 = 70.
    @Test
    fun smallPhoneStopsAtHalfWindow() {
        assertEquals(70f, row(percent = 130, window = 640f), 0.01f)
    }

    // (640 / 2 - 40) / 5 = 56: cùng phần trăm nhưng có hàng số (VNI) thì mỗi hàng thấp hơn.
    @Test
    fun fiveRowsShareTheSameLimit() {
        assertEquals(56f, row(percent = 130, rows = 5, window = 640f), 0.01f)
    }

    @Test
    fun shrinkingIsNeverLimited() {
        assertEquals(43.2f, row(percent = 80, window = 640f), 0.01f)
    }

    // Nằm ngang: (360 / 2 - 32) / 4 = 37 < 40. Mặc định giữ 40 như M2b, phóng to thì không cao thêm.
    @Test
    fun lowLandscapeKeepsDefaultButDoesNotGrow() {
        assertEquals(40f, row(base = 40f, percent = 100, window = 360f, top = 32f, min = 30f))
        assertEquals(40f, row(base = 40f, percent = 130, window = 360f, top = 32f, min = 30f))
        assertEquals(32f, row(base = 40f, percent = 80, window = 360f, top = 32f, min = 30f), 0.01f)
    }

    @Test
    fun minimumWins() {
        assertEquals(36f, row(base = 40f, percent = 80, window = 640f))
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.KeyboardSizingTest"`
Expected: FAIL, `Unresolved reference: KeyboardSizing`.

- [x] **Step 3: Viết mã**

```kotlin
package vn.projectb.keyboard.layout

/** Chiều cao một hàng phím theo cài đặt; bàn phím thật và khung xem trước trong app dùng chung. Đơn vị: pixel. */
object KeyboardSizing {
    /** Thanh trên cùng cộng các hàng phím không chiếm quá phần này của chiều cao cửa sổ khi người dùng phóng to. */
    const val MAX_WINDOW_SHARE = 0.5f
    const val MIN_ROW_DP_PORTRAIT = 36f
    const val MIN_ROW_DP_LANDSCAPE = 30f

    fun rowHeight(baseRow: Float, heightPercent: Int, rows: Int, windowHeight: Float, topBar: Float, minRow: Float): Float {
        val desired = baseRow * heightPercent / 100f
        val fit = (windowHeight * MAX_WINDOW_SHARE - topBar) / rows.coerceAtLeast(1)
        // Chỉ chặn phần phóng to: ở mức mặc định, điện thoại nằm ngang thấp đã hơi quá 50% từ M2b và giữ nguyên.
        val limit = maxOf(baseRow, fit)
        return desired.coerceAtMost(limit).coerceAtLeast(minRow)
    }
}
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.KeyboardSizingTest"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardSizing.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/KeyboardSizingTest.kt
git commit -m "feat(keyboard): tính chiều cao hàng phím theo phần trăm, giới hạn nửa cửa sổ

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 3: Trang, chọn bố cục và bàn phím số/điện thoại/ngày giờ

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/Page.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/NumberPad.kt`
- Create: `android/keyboard/src/main/assets/layouts/number.json`, `phone.json`, `datetime.json`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/LayoutChooserTest.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/NumberPadTest.kt`

**Phụ thuộc:** không. (Service chưa dùng tới; Task 8 nối vào.)

Bố cục số (4 cột, mọi hàng 4 đơn vị):

```
number:    1 2 3 ⌫ | 4 5 6 ?123 | 7 8 9 ABC | - 0 . ↵
phone:     1 2 3 ⌫ | 4 5 6 ␣    | 7 8 9 ABC | * 0 # ↵   (giữ * ra , ; ( ) - /, giữ 0 ra +)
datetime:  1 2 3 ⌫ | 4 5 6 /    | 7 8 9 :   | ABC 0 - ↵
```

Ô số không có cờ `NUMBER_FLAG_DECIMAL` thì ẩn `.`; không có `NUMBER_FLAG_SIGNED` thì ẩn `-`; phím 0 rộng ra lấp chỗ trống (chọn ẩn chứ không làm mờ: phím mờ vẫn phải xử lý chạm và đọc TalkBack, ẩn thì không).

- [x] **Step 1: Viết test hỏng**

`LayoutChooserTest.kt`:

```kotlin
package vn.projectb.keyboard.layout

import android.text.InputType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LayoutChooserTest {
    @Test
    fun initialPageFollowsFieldClass() {
        assertEquals(Page.NUMBER, LayoutChooser.initialPage(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        assertEquals(Page.NUMBER, LayoutChooser.initialPage(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(Page.PHONE, LayoutChooser.initialPage(InputType.TYPE_CLASS_PHONE))
        assertEquals(Page.DATETIME, LayoutChooser.initialPage(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE))
        assertEquals(Page.ALPHABET, LayoutChooser.initialPage(InputType.TYPE_CLASS_TEXT))
        assertEquals(Page.ALPHABET, LayoutChooser.initialPage(InputType.TYPE_NULL))
    }

    @Test
    fun alphabetUsesNumberRowOnlyWhenShown() {
        assertEquals("qwerty_number_row", LayoutChooser.layoutName(Page.ALPHABET, numberRowShown = true))
        assertEquals("qwerty", LayoutChooser.layoutName(Page.ALPHABET, numberRowShown = false))
        assertEquals("symbols", LayoutChooser.layoutName(Page.SYMBOLS, numberRowShown = true))
    }

    @Test
    fun everyPageHasAValidLayoutFile() {
        for (page in Page.entries) {
            for (numberRow in listOf(true, false)) {
                val file = File("src/main/assets/layouts/${LayoutChooser.layoutName(page, numberRow)}.json")
                assertTrue(file.exists(), file.path)
                LayoutParser.parse(file.readText())
            }
        }
    }

    @Test
    fun numberPadsAreFourEvenRows() {
        for (name in listOf("number", "phone", "datetime")) {
            val layout = LayoutParser.parse(File("src/main/assets/layouts/$name.json").readText())
            assertEquals(4, layout.rows.size, name)
            layout.rows.forEach { assertEquals(4f, it.units, name) }
        }
    }
}
```

`NumberPadTest.kt`:

```kotlin
package vn.projectb.keyboard.layout

import android.text.InputType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class NumberPadTest {
    private val pad = LayoutParser.parse(File("src/main/assets/layouts/number.json").readText())

    private fun lastRow(layout: LayoutSpec) = layout.rows.last().keys.map { it.label ?: it.code.name }

    @Test
    fun plainNumberHidesDecimalAndMinus() {
        val adapted = NumberPad.adapt(pad, InputType.TYPE_CLASS_NUMBER)
        assertEquals(listOf("0", "ENTER"), lastRow(adapted))
        assertEquals(3f, adapted.rows.last().keys.first().width)
        adapted.rows.forEach { assertEquals(4f, it.units) }
    }

    @Test
    fun decimalKeepsDot() {
        val adapted = NumberPad.adapt(pad, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        assertEquals(listOf("0", ".", "ENTER"), lastRow(adapted))
        assertEquals(2f, adapted.rows.last().keys.first().width)
    }

    @Test
    fun signedDecimalKeepsEverything() {
        val flags = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        assertEquals(pad, NumberPad.adapt(pad, flags))
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.LayoutChooserTest" --tests "vn.projectb.keyboard.layout.NumberPadTest"`
Expected: FAIL, `Unresolved reference: Page` / `NumberPad`.

- [x] **Step 3: Viết mã**

`Page.kt`:

```kotlin
package vn.projectb.keyboard.layout

import android.text.InputType

enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT, EDIT, NUMBER, PHONE, DATETIME }

object LayoutChooser {
    /** Trang mở ra khi vào một ô nhập mới. */
    fun initialPage(inputType: Int): Page = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER -> Page.NUMBER
        InputType.TYPE_CLASS_PHONE -> Page.PHONE
        InputType.TYPE_CLASS_DATETIME -> Page.DATETIME
        else -> Page.ALPHABET
    }

    /** Tên file trong `assets/layouts`, không có đuôi. */
    fun layoutName(page: Page, numberRowShown: Boolean): String = when (page) {
        Page.ALPHABET -> if (numberRowShown) "qwerty_number_row" else "qwerty"
        Page.SYMBOLS -> "symbols"
        Page.SYMBOLS_SHIFT -> "symbols_shift"
        Page.EDIT -> "edit"
        Page.NUMBER -> "number"
        Page.PHONE -> "phone"
        Page.DATETIME -> "datetime"
    }
}
```

`NumberPad.kt`:

```kotlin
package vn.projectb.keyboard.layout

import android.text.InputType

/**
 * Bàn phím số chỉ hiện dấu thập phân, dấu trừ khi ô nhập nhận chúng: ô không nhận thì bấm vào chẳng ra gì,
 * người dùng tưởng bàn phím hỏng. Phím 0 rộng ra lấp chỗ trống để hàng không bị hụt.
 */
object NumberPad {
    private const val DECIMAL = "."
    private const val MINUS = "-"

    fun adapt(layout: LayoutSpec, inputType: Int): LayoutSpec {
        val hidden = buildSet {
            if ((inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL) == 0) add(DECIMAL)
            if ((inputType and InputType.TYPE_NUMBER_FLAG_SIGNED) == 0) add(MINUS)
        }
        if (hidden.isEmpty()) return layout
        return LayoutSpec(layout.rows.map { widenZero(it, hidden) })
    }

    private fun widenZero(row: RowSpec, hidden: Set<String>): RowSpec {
        val removed = row.keys.filter { it.code == KeyCode.CHAR && it.label in hidden }
        if (removed.isEmpty()) return row
        val extra = removed.fold(0f) { sum, key -> sum + key.width }
        val keys = row.keys.filterNot { it in removed }.map { if (it.label == "0") it.copy(width = it.width + extra) else it }
        return row.copy(keys = keys)
    }
}
```

`assets/layouts/number.json` (dấu `.` giữ ra `,` vì người Việt viết số thập phân bằng dấu phẩy):

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"code":"backspace"} ] },
    { "keys": [ {"label":"4"},{"label":"5"},{"label":"6"},{"code":"symbols"} ] },
    { "keys": [ {"label":"7"},{"label":"8"},{"label":"9"},{"code":"alphabet"} ] },
    { "keys": [ {"label":"-"},{"label":"0"},{"label":".","popup":[","]},{"code":"enter"} ] }
  ]
}
```

`assets/layouts/phone.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"code":"backspace"} ] },
    { "keys": [ {"label":"4"},{"label":"5"},{"label":"6"},{"code":"space"} ] },
    { "keys": [ {"label":"7"},{"label":"8"},{"label":"9"},{"code":"alphabet"} ] },
    { "keys": [ {"label":"*","popup":[",",";","(",")","-","/"]},{"label":"0","popup":["+"]},{"label":"#"},{"code":"enter"} ] }
  ]
}
```

`assets/layouts/datetime.json`:

```json
{
  "rows": [
    { "keys": [ {"label":"1"},{"label":"2"},{"label":"3"},{"code":"backspace"} ] },
    { "keys": [ {"label":"4"},{"label":"5"},{"label":"6"},{"label":"/"} ] },
    { "keys": [ {"label":"7"},{"label":"8"},{"label":"9"},{"label":":"} ] },
    { "keys": [ {"code":"alphabet"},{"label":"0"},{"label":"-"},{"code":"enter"} ] }
  ]
}
```

`LayoutRepository.kt` (giữ các thuộc tính cũ cho tới Task 8 để service vẫn biên dịch):

```kotlin
package vn.projectb.keyboard.layout

import android.content.res.AssetManager

/** Chỉ dùng trên luồng chính: cache không khoá. */
class LayoutRepository(private val assets: AssetManager) {
    private val cache = HashMap<String, LayoutSpec>()

    fun get(name: String): LayoutSpec = cache.getOrPut(name) { load(name) }

    val qwerty: LayoutSpec get() = get("qwerty")
    val qwertyNumberRow: LayoutSpec get() = get("qwerty_number_row")
    val symbols: LayoutSpec get() = get("symbols")
    val symbolsShift: LayoutSpec get() = get("symbols_shift")
    val edit: LayoutSpec get() = get("edit")

    private fun load(name: String): LayoutSpec =
        LayoutParser.parse(assets.open("layouts/$name.json").bufferedReader().use { it.readText() })
}
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.*"`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/Page.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/NumberPad.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt android/keyboard/src/main/assets/layouts/number.json android/keyboard/src/main/assets/layouts/phone.json android/keyboard/src/main/assets/layouts/datetime.json android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/LayoutChooserTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/NumberPadTest.kt
git commit -m "feat(keyboard): bố cục bàn phím số, điện thoại, ngày giờ và hàm chọn trang

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 4: Phím một tay và hình học một tay

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutSpec.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardGeometry.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt` (chỉ nhãn và bảng nhãn)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (chỉ `handleKey` và hàm `saveSettings`)
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/KeyboardGeometryOneHandedTest.kt`

**Phụ thuộc:** Task 1 (`OneHanded`, `withOneHanded`, `switchedOneHandedSide`).

Khi gõ một tay, phím chiếm `ONE_HANDED_WIDTH` (80%) bề ngang, dồn về bên đã chọn. Dải trống bên kia chia đôi theo chiều cao: nửa trên là nút đổi bên (`⇆`), nửa dưới là nút thoát (`⤢`). Hai nút là `PlacedKey` bình thường nên chạm, vẽ, TalkBack đều đi qua đường sẵn có.

- [x] **Step 1: Viết test hỏng**

```kotlin
package vn.projectb.keyboard.layout

import vn.projectb.data.OneHanded
import kotlin.test.Test
import kotlin.test.assertEquals

// Hai hàng 10 phím, rộng 1000, hàng cao 50: cao cả thảy 100.
class KeyboardGeometryOneHandedTest {
    private val layout = LayoutSpec(
        listOf(
            RowSpec((0 until 10).map { KeySpec(label = "$it") }),
            RowSpec((0 until 10).map { KeySpec(label = "${'a' + it}") }),
        ),
    )

    @Test
    fun offUsesFullWidthAndHasNoSideButtons() {
        val g = KeyboardGeometry(layout, 1000f, 50f)
        assertEquals(0f, g.keys.first().bounds.left)
        assertEquals(1000f, g.keys[9].bounds.right)
        assertEquals(20, g.keys.size)
    }

    @Test
    fun rightSqueezesKeysRightAndPutsButtonsLeft() {
        val g = KeyboardGeometry(layout, 1000f, 50f, OneHanded.RIGHT)
        assertEquals(200f, g.keys.first().bounds.left, 0.01f)
        assertEquals(1000f, g.keys[9].bounds.right, 0.01f)
        assertEquals(22, g.keys.size)
        assertEquals(KeyCode.ONE_HANDED_SWITCH, g.keyAt(100f, 10f)?.spec?.code)
        assertEquals(KeyCode.ONE_HANDED_EXIT, g.keyAt(100f, 90f)?.spec?.code)
        assertEquals("0", g.keyAt(210f, 10f)?.spec?.label)
    }

    @Test
    fun leftMirrors() {
        val g = KeyboardGeometry(layout, 1000f, 50f, OneHanded.LEFT)
        assertEquals(0f, g.keys.first().bounds.left, 0.01f)
        assertEquals(800f, g.keys[9].bounds.right, 0.01f)
        assertEquals(KeyCode.ONE_HANDED_SWITCH, g.keyAt(900f, 10f)?.spec?.code)
        assertEquals(KeyCode.ONE_HANDED_EXIT, g.keyAt(900f, 60f)?.spec?.code)
        assertEquals("9", g.keyAt(790f, 10f)?.spec?.label)
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.layout.KeyboardGeometryOneHandedTest"`
Expected: FAIL, `Unresolved reference: ONE_HANDED_SWITCH`.

- [x] **Step 3: Viết mã**

`LayoutSpec.kt`: thêm vào `enum class KeyCode` (sau `PASTE`, trước `;`):

```kotlin

    // Hai nút ở phần trống khi gõ một tay; không nằm trong file bố cục nào, KeyboardGeometry tự thêm.
    @SerialName("one_handed_switch") ONE_HANDED_SWITCH,
    @SerialName("one_handed_exit") ONE_HANDED_EXIT,
```

`KeyboardGeometry.kt`: thay toàn bộ class `KeyboardGeometry` (giữ nguyên `KeyBounds`, `PlacedKey`):

```kotlin
/**
 * Vị trí từng phím theo pixel. Bề rộng một đơn vị phím lấy theo hàng rộng nhất; hàng hẹp hơn được căn giữa.
 * Gõ một tay: phím dồn về một bên, dải trống bên kia có nút đổi bên (nửa trên) và nút thoát (nửa dưới).
 */
class KeyboardGeometry(
    layout: LayoutSpec,
    width: Float,
    private val rowHeight: Float,
    oneHanded: OneHanded = OneHanded.OFF,
) {
    private val rows: List<List<PlacedKey>>
    private val sideKeys: List<PlacedKey>
    private val sideLeft: Float
    private val sideRight: Float
    val height: Float = rowHeight * layout.rows.size
    val keys: List<PlacedKey>

    init {
        val keysWidth = if (oneHanded == OneHanded.OFF) width else width * ONE_HANDED_WIDTH
        val keysLeft = if (oneHanded == OneHanded.RIGHT) width - keysWidth else 0f
        val unit = keysWidth / (layout.rows.maxOfOrNull { it.units } ?: 1f)
        rows = layout.rows.mapIndexed { r, row ->
            val top = r * rowHeight
            var x = keysLeft + (keysWidth - row.units * unit) / 2 + row.indent * unit
            row.keys.map { key ->
                val right = x + key.width * unit
                PlacedKey(key, KeyBounds(x, top, right, top + rowHeight)).also { x = right }
            }
        }
        if (oneHanded == OneHanded.OFF) {
            sideLeft = 0f
            sideRight = 0f
            sideKeys = emptyList()
        } else {
            sideLeft = if (oneHanded == OneHanded.RIGHT) 0f else keysWidth
            sideRight = if (oneHanded == OneHanded.RIGHT) keysLeft else width
            val middle = height / 2
            sideKeys = listOf(
                PlacedKey(SWITCH_KEY, KeyBounds(sideLeft, 0f, sideRight, middle)),
                PlacedKey(EXIT_KEY, KeyBounds(sideLeft, middle, sideRight, height)),
            )
        }
        keys = rows.flatten() + sideKeys
    }

    /** Chạm ngoài mọi phím (phần thụt đầu hàng, mép trên/dưới) vẫn chọn phím gần nhất trong hàng đó. */
    fun keyAt(x: Float, y: Float): PlacedKey? {
        if (sideKeys.isNotEmpty() && x >= sideLeft && x < sideRight) return if (y < height / 2) sideKeys[0] else sideKeys[1]
        if (rows.isEmpty()) return null
        val row = rows[(y / rowHeight).toInt().coerceIn(0, rows.lastIndex)]
        return row.firstOrNull { x >= it.bounds.left && x < it.bounds.right }
            ?: row.minByOrNull { abs(it.bounds.centerX - x) }
    }

    companion object {
        /** Phần bề ngang dành cho phím khi gõ một tay; chỉnh sau khi thử trên máy thật. */
        const val ONE_HANDED_WIDTH = 0.8f
        val SWITCH_KEY = KeySpec(code = KeyCode.ONE_HANDED_SWITCH)
        val EXIT_KEY = KeySpec(code = KeyCode.ONE_HANDED_EXIT)
    }
}
```

Thêm import `vn.projectb.data.OneHanded` (giữ `kotlin.math.abs`).

`KeyboardView.kt`, trong `labelFor` thêm hai nhánh sau `KeyCode.PASTE -> "Dán"`:

```kotlin
        KeyCode.ONE_HANDED_SWITCH -> "⇆"
        KeyCode.ONE_HANDED_EXIT -> "⤢"
```

Trong `setState`, đổi dòng tính `labels` để có cả nhãn hai nút một tay (chúng không nằm trong bố cục):

```kotlin
        labels = (newState.layout.rows.flatMap { it.keys } + KeyboardGeometry.SWITCH_KEY + KeyboardGeometry.EXIT_KEY)
            .associateWith { labelFor(it, newState) }
```

`ProjectBImeService.kt`:
1. Thêm import `vn.projectb.data.OneHanded`.
2. Trong `handleKey`, đổi nhánh `KeyCode.LANGUAGE` và thêm hai nhánh mới sau `KeyCode.PASTE -> ...`:

```kotlin
            KeyCode.LANGUAGE -> saveSettings("chế độ tiếng Việt") { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
```

```kotlin
            KeyCode.ONE_HANDED_SWITCH -> saveSettings("bên gõ một tay") { it.switchedOneHandedSide() }
            KeyCode.ONE_HANDED_EXIT -> saveSettings("chế độ một tay") { it.withOneHanded(OneHanded.OFF) }
```

3. Thêm hàm (ngay sau `finishSelection`):

```kotlin
    // Cài đặt đổi từ bàn phím đi qua DataStore như từ app; Flow cài đặt sẽ gọi applySettings để vẽ lại.
    private fun saveSettings(what: String, transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được $what", e)
            }
        }
    }
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS (cả `KeyboardGeometryTest` cũ và các test service).

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutSpec.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardGeometry.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/layout/KeyboardGeometryOneHandedTest.kt
git commit -m "feat(keyboard): hình học bàn phím một tay với nút đổi bên và thoát

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 5: Rung có công tắc (`KeyHaptics`)

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyHaptics.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyHapticsTest.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Viết test hỏng**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyHapticsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun tap(view: View, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, x, y, 0)
            view.onTouchEvent(event)
            event.recycle()
        }
    }

    private fun <T : View> laidOut(view: T, width: Int): T = view.apply {
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, width, measuredHeight)
    }

    @Test
    fun keyboardVibratesOnlyWhenEnabled() {
        val keyboard = laidOut(
            KeyboardView(context).apply {
                currentNavInset = { 0 }
                setState(
                    KeyboardView.State(
                        layout = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText()),
                        uppercase = false,
                        shiftMode = ShiftState.Mode.OFF,
                        spaceLabel = "space",
                        enterLabel = "enter",
                    ),
                )
            },
            1000,
        )
        val felt = mutableListOf<Int>()
        keyboard.haptics.perform = { felt += it }
        tap(keyboard, 50f, 20f)
        assertEquals(listOf(HapticFeedbackConstants.KEYBOARD_TAP), felt)

        keyboard.haptics.enabled = false
        tap(keyboard, 50f, 20f)
        assertEquals(1, felt.size)
    }

    @Test
    fun toolbarRespectsSwitch() {
        val toolbar = laidOut(ToolbarView(context), 700)
        val felt = mutableListOf<Int>()
        toolbar.haptics.perform = { felt += it }
        toolbar.haptics.enabled = false
        tap(toolbar, 50f, 10f)
        assertTrue(felt.isEmpty())
        toolbar.haptics.enabled = true
        tap(toolbar, 50f, 10f)
        assertEquals(listOf(HapticFeedbackConstants.KEYBOARD_TAP), felt)
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.KeyHapticsTest"`
Expected: FAIL, `Unresolved reference: haptics`.

- [x] **Step 3: Viết mã**

`KeyHaptics.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.VisibleForTesting

/**
 * Rung khi chạm của các view bàn phím. Tắt trong cài đặt thì không gọi gì cả; bật thì theo kiểu rung của hệ thống
 * (không xin quyền VIBRATE; hệ thống tắt rung khi chạm thì cũng không rung, app không vượt được từ Android 13).
 */
class KeyHaptics(private val view: View) {
    var enabled: Boolean = true

    @VisibleForTesting
    internal var perform: (Int) -> Unit = { view.performHapticFeedback(it) }

    fun tap() = emit(HapticFeedbackConstants.KEYBOARD_TAP)

    fun tick() = emit(HapticFeedbackConstants.CLOCK_TICK)

    private fun emit(constant: Int) {
        if (enabled) perform(constant)
    }
}
```

`KeyboardView.kt`:
- Thêm thuộc tính công khai (cạnh `var longPressMs`): `val haptics = KeyHaptics(this)`
- `performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)` → `haptics.tap()`
- Hai chỗ `performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)` → `haptics.tick()`
- Xoá import `android.view.HapticFeedbackConstants`.

`SuggestionStripView.kt`: thêm `val haptics = KeyHaptics(this)` (cạnh `var listener`), `performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)` → `haptics.tap()`, xoá import `HapticFeedbackConstants`.

`ToolbarView.kt`: thêm `val haptics = KeyHaptics(this)` (cạnh `var listener`), `if (pressed >= 0) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)` → `if (pressed >= 0) haptics.tap()`, xoá import `HapticFeedbackConstants`.

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyHaptics.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyHapticsTest.kt
git commit -m "feat(keyboard): rung khi gõ có công tắc tắt

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 6: `KeyboardView` theo `Appearance` (chiều cao, cỡ chữ, khe, một tay)

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewAppearanceTest.kt`

**Phụ thuộc:** Task 1, 2, 4, 5 (Task 5 cùng file, phải xong trước).

- [x] **Step 1: Viết test hỏng**

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals

// Máy cao 914dp: nửa màn hình đủ cho 130%, không bị giới hạn. Mật độ 1.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class KeyboardViewAppearanceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val typed = mutableListOf<KeySpec>()

    private fun view(appearance: KeyboardView.Appearance, navInset: Int = 0, reserve: Boolean = true) = KeyboardView(context).apply {
        currentNavInset = { navInset }
        reserveNavigationInset = reserve
        listener = object : KeyboardView.Listener {
            override fun onKey(key: KeySpec) {
                typed += key
            }

            override fun onKeyLongPress(key: KeySpec): Boolean = false

            override fun onPopupCharacter(key: KeySpec, text: String) = Unit

            override fun onCursorSwipe(steps: Int) = Unit

            override fun onDeleteWordSwipe() = Unit
        }
        setState(KeyboardView.State(qwerty, uppercase = false, shiftMode = ShiftState.Mode.OFF, spaceLabel = "space", enterLabel = "enter"))
        setAppearance(appearance)
        measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 1000, measuredHeight)
    }

    @Test
    fun heightFollowsPercent() {
        assertEquals(4 * 54, view(KeyboardView.Appearance()).measuredHeight)
        assertEquals(173, view(KeyboardView.Appearance(heightPercent = 80)).measuredHeight) // 4 × 43,2
        assertEquals(281, view(KeyboardView.Appearance(heightPercent = 130)).measuredHeight) // 4 × 70,2
    }

    @Test
    fun oneHandedPutsSideButtonsInTheEmptyStrip() {
        val keyboard = view(KeyboardView.Appearance(oneHanded = OneHanded.RIGHT))
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, 100f, 20f, 0)
            keyboard.onTouchEvent(event)
            event.recycle()
        }
        assertEquals(listOf(KeyCode.ONE_HANDED_SWITCH), typed.map { it.code })
    }

    // Khung xem trước trong app nằm giữa màn hình: không chừa chỗ cho thanh điều hướng.
    @Test
    fun previewDoesNotReserveNavigationBar() {
        assertEquals(4 * 54 + 63, view(KeyboardView.Appearance(), navInset = 63).measuredHeight)
        assertEquals(4 * 54, view(KeyboardView.Appearance(), navInset = 63, reserve = false).measuredHeight)
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.KeyboardViewAppearanceTest"`
Expected: FAIL, `Unresolved reference: Appearance`.

- [x] **Step 3: Viết mã** (`KeyboardView.kt`)

1. Thêm import: `android.content.res.Configuration`, `vn.projectb.data.KeyboardSettings`, `vn.projectb.data.OneHanded`, `vn.projectb.keyboard.layout.KeyboardSizing`.

2. Thêm vào class (sau `data class State`):

```kotlin
    /** Hình dáng bàn phím theo cài đặt; đổi lúc nào cũng được, kể cả khi bàn phím đang mở. */
    data class Appearance(
        val heightPercent: Int = KeyboardSettings.DEFAULT_HEIGHT_PERCENT,
        val textPercent: Int = KeyboardSettings.DEFAULT_TEXT_PERCENT,
        val keyGapDp: Int = KeyboardSettings.DEFAULT_KEY_GAP_DP,
        val oneHanded: OneHanded = OneHanded.OFF,
    ) {
        companion object {
            fun from(settings: KeyboardSettings) = Appearance(
                heightPercent = settings.keyboardHeightPercent,
                textPercent = settings.keyTextPercent,
                keyGapDp = settings.keyGapDp,
                oneHanded = settings.oneHanded,
            )
        }
    }
```

3. Thay các thuộc tính đo cũ:

```kotlin
    private val rowHeight = resources.getDimension(R.dimen.key_row_height)
```
→
```kotlin
    private val baseRowHeight = resources.getDimension(R.dimen.key_row_height)
    private val topBarHeight = resources.getDimension(R.dimen.suggestion_strip_height)
    private var appearance = Appearance()
    private var rowHeight = baseRowHeight
    private var textScale = 1f
```

```kotlin
    private val gap = 3f * density
```
→
```kotlin
    private var gap = KeyboardSettings.DEFAULT_KEY_GAP_DP * density
```

Xoá `private val hintTextSize = 10f * density`; trong `hintPaint` đổi `textSize = hintTextSize` → `textSize = HINT_TEXT_DP * density`. Thêm vào `companion object`: `const val HINT_TEXT_DP = 10f`.

4. Thêm thuộc tính công khai (cạnh `onNavigationInsetChanged`):

```kotlin
    /** false: không chừa chỗ cho thanh điều hướng — khung xem trước trong app cài đặt không nằm sát đáy màn hình. */
    var reserveNavigationInset: Boolean = true
        set(value) {
            field = value
            if (!value) navInset = 0
            requestLayout()
        }
```

5. Thêm hàm (sau `setState`):

```kotlin
    fun setAppearance(value: Appearance) {
        if (value == appearance) return
        appearance = value
        gap = value.keyGapDp * density
        textScale = value.textPercent / 100f
        hintPaint.textSize = HINT_TEXT_DP * density * textScale
        geometry = null
        requestLayout()
        invalidate()
    }

    // Số hàng đổi theo trang (có hàng số thì 5) nên chiều cao hàng tính lại mỗi lần đo, theo cùng hàm với app cài đặt.
    private fun rowHeightFor(rows: Int): Float {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val minRow = (if (landscape) KeyboardSizing.MIN_ROW_DP_LANDSCAPE else KeyboardSizing.MIN_ROW_DP_PORTRAIT) * density
        return KeyboardSizing.rowHeight(
            baseRow = baseRowHeight,
            heightPercent = appearance.heightPercent,
            rows = rows,
            windowHeight = resources.displayMetrics.heightPixels.toFloat(),
            topBar = topBarHeight,
            minRow = minRow,
        )
    }
```

6. `updateNavInset`: đổi thân thành

```kotlin
    private fun updateNavInset(bottom: Int) {
        val inset = if (reserveNavigationInset) bottom else 0
        if (inset == navInset) return
        navInset = inset
        onNavigationInsetChanged?.invoke(inset)
        requestLayout()
    }
```

7. `onMeasure`: thay toàn bộ bằng

```kotlin
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        // Lấy insets hiện tại của cửa sổ mỗi lần đo, không chỉ tin bản gửi gần nhất: bản gửi có thể bị lỡ.
        currentNavInset()?.let {
            val inset = if (reserveNavigationInset) it else 0
            if (inset != navInset) {
                navInset = inset
                onNavigationInsetChanged?.invoke(inset)
            }
        }
        val newRowHeight = rowHeightFor(rows)
        if (newRowHeight != rowHeight) {
            rowHeight = newRowHeight
            geometry = null
        }
        val height = (rows * rowHeight).roundToInt() + navInset
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }
```

8. `currentGeometry`: `KeyboardGeometry(layout, width.toFloat(), rowHeight)` → `KeyboardGeometry(layout, width.toFloat(), rowHeight, appearance.oneHanded)`.

9. `onDraw`: trong dòng vẽ chữ phụ, `rect.top + hintInset + hintTextSize` → `rect.top + hintInset + hintPaint.textSize`.

10. `drawLabel`: `textPaint.textSize = (if (big) 22f else 15f) * density` → `textPaint.textSize = (if (big) 22f else 15f) * density * textScale`.

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, gồm cả `ProjectBImeServiceTest.portraitHeights`, `landscapeIsShorter`, `tallLandscapeKeepsPortraitHeights`, `inputViewDoesNotExpandToAtMostWindowHeight` (mức 100% không đổi chiều cao).

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewAppearanceTest.kt
git commit -m "feat(keyboard): chiều cao, cỡ chữ, khe phím và một tay theo cài đặt

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 7: TalkBack đọc từng phím

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyDescriptions.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyDescriptionsTest.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewAccessibilityTest.kt`

**Phụ thuộc:** Task 4 (mã phím một tay), Task 6 (cùng file, `appearance`).

Chạm để nghe, chạm đúp để gõ (TalkBack gửi `ACTION_CLICK` cho nút ảo). Nhấn giữ và vuốt không chạy khi bật TalkBack vì TalkBack không gửi sự kiện chạm thường. Ô mật khẩu: phím ký tự đọc "dấu chấm", phím chức năng vẫn đọc tên (spec §4.7). Service quyết định khi nào che (Task 8) qua `State.maskCharacters`.

- [x] **Step 1: Viết test hỏng**

`KeyDescriptionsTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyDescriptionsTest {
    private fun describe(
        code: KeyCode,
        label: String = "",
        shift: ShiftState.Mode = ShiftState.Mode.OFF,
        oneHanded: OneHanded = OneHanded.OFF,
        masked: Boolean = false,
    ) = KeyDescriptions.describe(code, label, shift, oneHanded, masked)

    @Test
    fun charactersReadAsShownOrMasked() {
        assertEquals("a", describe(KeyCode.CHAR, "a"))
        assertEquals("A", describe(KeyCode.CHAR, "A"))
        assertEquals("dấu phẩy", describe(KeyCode.CHAR, ","))
        assertEquals("dấu chấm", describe(KeyCode.CHAR, "a", masked = true))
        assertEquals("dấu chấm", describe(KeyCode.CHAR, "5", masked = true))
    }

    @Test
    fun functionKeysAreNamedEvenWhenMasked() {
        assertEquals("Xoá", describe(KeyCode.BACKSPACE, "⌫", masked = true))
        assertEquals("Dấu cách", describe(KeyCode.SPACE, "Tiếng Việt · Telex", masked = true))
        assertEquals("Ký hiệu", describe(KeyCode.SYMBOLS, "?123"))
        assertEquals("Bàn phím chữ", describe(KeyCode.ALPHABET, "ABC"))
        assertEquals("Đổi ngôn ngữ", describe(KeyCode.LANGUAGE, "🌐"))
    }

    @Test
    fun shiftReadsItsState() {
        assertEquals("Viết hoa", describe(KeyCode.SHIFT, "⇧"))
        assertEquals("Viết hoa, đang bật", describe(KeyCode.SHIFT, "⇧", shift = ShiftState.Mode.ONCE))
        assertEquals("Viết hoa, đã khoá", describe(KeyCode.SHIFT, "⇪", shift = ShiftState.Mode.LOCKED))
    }

    @Test
    fun enterReadsItsAction() {
        assertEquals("Xuống dòng", describe(KeyCode.ENTER, "↵"))
        assertEquals("Gửi", describe(KeyCode.ENTER, "Gửi"))
    }

    @Test
    fun oneHandedButtonsSayWhereKeysGo() {
        assertEquals("Chuyển bàn phím sang trái", describe(KeyCode.ONE_HANDED_SWITCH, "⇆", oneHanded = OneHanded.RIGHT))
        assertEquals("Chuyển bàn phím sang phải", describe(KeyCode.ONE_HANDED_SWITCH, "⇆", oneHanded = OneHanded.LEFT))
        assertEquals("Thoát chế độ một tay", describe(KeyCode.ONE_HANDED_EXIT, "⤢"))
    }
}
```

`KeyboardViewAccessibilityTest.kt`:

```kotlin
package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyboardViewAccessibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val typed = mutableListOf<KeySpec>()

    private fun view(masked: Boolean = false, oneHanded: OneHanded = OneHanded.OFF) = KeyboardView(context).apply {
        currentNavInset = { 0 }
        listener = object : KeyboardView.Listener {
            override fun onKey(key: KeySpec) {
                typed += key
            }

            override fun onKeyLongPress(key: KeySpec): Boolean = false

            override fun onPopupCharacter(key: KeySpec, text: String) = Unit

            override fun onCursorSwipe(steps: Int) = Unit

            override fun onDeleteWordSwipe() = Unit
        }
        setState(
            KeyboardView.State(
                layout = qwerty,
                uppercase = false,
                shiftMode = ShiftState.Mode.OFF,
                spaceLabel = "Tiếng Việt · Telex",
                enterLabel = "↵",
                maskCharacters = masked,
            ),
        )
        setAppearance(KeyboardView.Appearance(oneHanded = oneHanded))
        measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 1000, measuredHeight)
    }

    private fun descriptions(keyboard: KeyboardView): List<String> {
        val provider = keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!
        return (0 until 60).mapNotNull { provider.createAccessibilityNodeInfo(it)?.contentDescription?.toString() }
            .filter { it.isNotEmpty() }
    }

    @Test
    fun everyKeyHasAName() {
        val names = descriptions(view())
        for (expected in listOf("q", "m", "Viết hoa", "Xoá", "Ký hiệu", "Đổi ngôn ngữ", "Dấu cách", "Xuống dòng")) {
            assertTrue(expected in names, "thiếu \"$expected\" trong $names")
        }
    }

    @Test
    fun passwordFieldHidesCharacters() {
        val names = descriptions(view(masked = true))
        assertFalse("q" in names)
        assertTrue("dấu chấm" in names)
        assertTrue("Xoá" in names)
    }

    @Test
    fun doubleTapTypesTheKey() {
        val keyboard = view()
        val provider = keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!
        assertTrue(provider.performAction(0, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf("q"), typed.map { it.label })
    }

    @Test
    fun oneHandedButtonsAreReadable() {
        val names = descriptions(view(oneHanded = OneHanded.RIGHT))
        assertTrue("Chuyển bàn phím sang trái" in names)
        assertTrue("Thoát chế độ một tay" in names)
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.view.KeyDescriptionsTest" --tests "vn.projectb.keyboard.view.KeyboardViewAccessibilityTest"`
Expected: FAIL, `Unresolved reference: KeyDescriptions` / `maskCharacters`.

- [x] **Step 3: Viết mã**

`KeyDescriptions.kt`:

```kotlin
package vn.projectb.keyboard.view

import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode

/** Lời TalkBack đọc cho từng phím. */
object KeyDescriptions {
    /** Lời đọc thay cho mọi phím ký tự ở ô mật khẩu khi không đeo tai nghe, như bàn phím của hệ thống. */
    const val MASKED = "dấu chấm"

    // TalkBack đọc ký hiệu trơ trọi rất khó nghe (hoặc bỏ qua), nên dấu câu hay gặp có tên tiếng Việt.
    private val PUNCTUATION = mapOf(
        "." to "dấu chấm", "," to "dấu phẩy", "?" to "dấu hỏi", "!" to "dấu chấm than",
        ":" to "dấu hai chấm", ";" to "dấu chấm phẩy", "-" to "gạch ngang", "_" to "gạch dưới",
        "/" to "gạch chéo", "@" to "a còng", "#" to "dấu thăng", "*" to "dấu sao", "+" to "dấu cộng",
        "&" to "và", "(" to "mở ngoặc", ")" to "đóng ngoặc", "\"" to "ngoặc kép", "'" to "nháy đơn",
    )

    /** [label] là chữ đang vẽ trên phím (đã viết hoa, nhãn Enter theo ô nhập, "Đang chọn"...). */
    fun describe(code: KeyCode, label: String, shiftMode: ShiftState.Mode, oneHanded: OneHanded, masked: Boolean): String =
        when (code) {
            KeyCode.CHAR -> if (masked) MASKED else PUNCTUATION[label] ?: label
            KeyCode.SHIFT -> when (shiftMode) {
                ShiftState.Mode.OFF -> "Viết hoa"
                ShiftState.Mode.ONCE -> "Viết hoa, đang bật"
                ShiftState.Mode.LOCKED -> "Viết hoa, đã khoá"
            }
            KeyCode.BACKSPACE -> "Xoá"
            KeyCode.ENTER -> if (label == "↵") "Xuống dòng" else label
            KeyCode.SPACE -> "Dấu cách"
            KeyCode.SYMBOLS -> "Ký hiệu"
            KeyCode.SYMBOLS_SHIFT -> "Ký hiệu khác"
            KeyCode.ALPHABET -> "Bàn phím chữ"
            KeyCode.LANGUAGE -> "Đổi ngôn ngữ"
            KeyCode.LEFT -> "Sang trái"
            KeyCode.RIGHT -> "Sang phải"
            KeyCode.UP -> "Lên"
            KeyCode.DOWN -> "Xuống"
            KeyCode.HOME -> "Về đầu dòng"
            KeyCode.END -> "Về cuối dòng"
            KeyCode.SELECT, KeyCode.SELECT_ALL, KeyCode.COPY, KeyCode.CUT, KeyCode.PASTE -> label
            KeyCode.ONE_HANDED_SWITCH ->
                if (oneHanded == OneHanded.LEFT) "Chuyển bàn phím sang phải" else "Chuyển bàn phím sang trái"
            KeyCode.ONE_HANDED_EXIT -> "Thoát chế độ một tay"
        }
}
```

`KeyboardView.kt`:

1. Thêm import `android.graphics.Rect`.
2. Trong `data class State`, thêm tham số cuối:

```kotlin
        /** Ô mật khẩu khi không đeo tai nghe: TalkBack đọc phím ký tự là "dấu chấm". */
        val maskCharacters: Boolean = false,
```

3. Thêm ngay trước khối `init` (thuộc tính phải khai báo trước `init` vì `init` dùng tới nó):

```kotlin
    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::accessibilityCells) { index ->
        currentGeometry()?.keys?.getOrNull(index)?.let { listener?.onKey(it.spec) }
    }
```

4. Trong khối `init`, thêm dòng đầu: `ViewCompat.setAccessibilityDelegate(this, accessibility)`.
5. Cuối `setState` (sau `invalidate()`) và cuối `setAppearance` (sau `invalidate()`), thêm:

```kotlin
        // Nút ảo của TalkBack đổi theo bố cục, chữ hoa, một tay: báo để TalkBack hỏi lại.
        accessibility.invalidateRoot()
```

6. Thêm hàm:

```kotlin
    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun accessibilityCells(): List<CellAccessibility.Cell> {
        val s = state ?: return emptyList()
        val g = currentGeometry() ?: return emptyList()
        return g.keys.mapIndexed { i, key ->
            val b = key.bounds
            CellAccessibility.Cell(
                id = i,
                bounds = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()),
                description = KeyDescriptions.describe(key.spec.code, labels[key.spec].orEmpty(), s.shiftMode, appearance.oneHanded, s.maskCharacters),
            )
        }
    }
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyDescriptions.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyDescriptionsTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/KeyboardViewAccessibilityTest.kt
git commit -m "feat(keyboard): TalkBack đọc từng phím, che phím ký tự ở ô mật khẩu

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 8: Nối mọi thứ vào `ProjectBImeService`

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/Headphones.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt`
- Modify test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FieldPolicyTest.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/HeadphonesTest.kt`
- Create test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServiceLayoutTest.kt`

**Phụ thuộc:** Task 3, 4, 5, 6, 7.

- [x] **Step 1: Viết test hỏng**

`FieldPolicyTest.kt`: xoá hàm `numericFieldsOpenOnSymbols` (kiểm `prefersSymbols`, hàm này bị bỏ vì `LayoutChooser.initialPage` thay thế), thêm:

```kotlin
    @Test
    fun passwordFieldsOnly() {
        assertTrue(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(FieldPolicy.isPassword(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(FieldPolicy.isPassword(text))
        assertFalse(FieldPolicy.isPassword(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
    }
```

`HeadphonesTest.kt`:

```kotlin
package vn.projectb.keyboard.ime

import android.media.AudioDeviceInfo
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeadphonesTest {
    @Test
    fun onlyPersonalOutputsCount() {
        assertFalse(Headphones.isPrivateOutput(emptyList()))
        assertFalse(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_USB_HEADSET)))
    }
}
```

`ProjectBImeServiceLayoutTest.kt`:

```kotlin
package vn.projectb.keyboard.ime

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServiceLayoutTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var service: ProjectBImeService
    private lateinit var root: View

    @Before
    fun setUp() {
        // Singleton của cả tiến trình: phải tạo lại để không dùng DataStore của test trước.
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        service = Robolectric.buildService(ProjectBImeService::class.java).create().get()
        root = service.onCreateInputView()
        keyboard().currentNavInset = { 0 }
        idle()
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

    private fun update(transform: (KeyboardSettings) -> KeyboardSettings) = runBlocking {
        SettingsRepository.get(service).update(transform)
    }

    private fun start(inputType: Int) {
        service.onStartInputView(EditorInfo().apply { this.inputType = inputType }, restarting = false)
        idle()
    }

    private fun <T : View> find(type: Class<T>, view: View = root): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    private fun keyboard(): KeyboardView = find(KeyboardView::class.java)!!

    private fun rows(): List<List<String>> {
        val state = KeyboardView::class.java.getDeclaredField("state").apply { isAccessible = true }.get(keyboard()) as KeyboardView.State
        return state.layout.rows.map { row -> row.keys.map { it.label ?: it.code.name } }
    }

    private fun firstKeyDescription(): String? {
        val keyboard = keyboard()
        root.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        root.layout(0, 0, 800, root.measuredHeight)
        return keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!.createAccessibilityNodeInfo(0)?.contentDescription?.toString()
    }

    @Test
    fun numberFieldsShowOnlyAllowedSigns() {
        start(InputType.TYPE_CLASS_NUMBER)
        assertEquals(listOf("1", "2", "3", "BACKSPACE"), rows().first())
        assertEquals(listOf("0", "ENTER"), rows().last())
        start(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
        assertEquals(listOf("-", "0", ".", "ENTER"), rows().last())
    }

    @Test
    fun phoneAndDateFieldsHaveTheirOwnPads() {
        start(InputType.TYPE_CLASS_PHONE)
        assertEquals(listOf("*", "0", "#", "ENTER"), rows().last())
        start(InputType.TYPE_CLASS_DATETIME)
        assertEquals(listOf("4", "5", "6", "/"), rows()[1])
    }

    @Test
    fun numberRowSettingAddsARowForTelex() {
        start(InputType.TYPE_CLASS_TEXT)
        assertEquals(4, rows().size)
        update { it.copy(numberRow = true) }
        waitUntil { rows().size == 5 }
    }

    @Test
    fun hapticsSwitchReachesEveryView() {
        update { it.copy(hapticsEnabled = false) }
        waitUntil { !keyboard().haptics.enabled }
        assertFalse(find(ToolbarView::class.java)!!.haptics.enabled)
    }

    @Test
    fun toolbarButtonTogglesOneHanded() {
        service.onToolbarButton(ToolbarButton.ONE_HANDED)
        waitUntil { runBlocking { SettingsRepository.get(service).settings.first() }.oneHanded == OneHanded.RIGHT }
    }

    @Test
    fun passwordKeysAreMaskedUntilHeadphonesConnect() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals("dấu chấm", firstKeyDescription())
        shadowOf(service.getSystemService(AudioManager::class.java)).addOutputDevice(
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build(),
            /* notifyAudioDeviceCallbacks = */ true,
        )
        waitUntil { firstKeyDescription() == "q" }
    }
}
```

Ghi chú: `ShadowAudioManager.addOutputDevice(AudioDeviceInfo, Boolean)` và `AudioDeviceInfoBuilder` có trong Robolectric 4.14. Nếu tên hàm khác, tìm trong `ShadowAudioManager` hàm thêm thiết bị ra có báo cho `AudioDeviceCallback`, giữ nguyên ý của test.

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.ime.*" --tests "vn.projectb.keyboard.input.FieldPolicyTest"`
Expected: FAIL, `Unresolved reference: Headphones` / `isPassword`.

- [x] **Step 3: Viết mã**

`Headphones.kt`:

```kotlin
package vn.projectb.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Có đeo tai nghe hay không, để TalkBack chỉ đọc phím ô mật khẩu khi người bên cạnh không nghe được. */
internal class Headphones(context: Context, private val onChange: () -> Unit) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    var connected: Boolean = false
        private set

    // Hỏi lại khi thiết bị ra đổi chứ không hỏi mỗi lần vẽ: getDevices là lời gọi sang hệ thống, còn vẽ lại xảy ra mỗi phím.
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    fun start() {
        audio?.registerAudioDeviceCallback(callback, handler)
        refresh()
    }

    fun stop() {
        audio?.unregisterAudioDeviceCallback(callback)
    }

    private fun refresh() {
        val now = isPrivateOutput(audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }.orEmpty())
        if (now == connected) return
        connected = now
        onChange()
    }

    companion object {
        // Hằng số được chép vào lúc biên dịch; máy dưới API 31 chỉ đơn giản không bao giờ báo TYPE_BLE_HEADSET.
        @SuppressLint("InlinedApi")
        private val PRIVATE_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )

        fun isPrivateOutput(types: List<Int>): Boolean = types.any { it in PRIVATE_OUTPUTS }
    }
}
```

`FieldPolicy.kt`: xoá `prefersSymbols`; thay thân `isPrivate` và thêm `isPassword`:

```kotlin
    fun isPrivate(inputType: Int, imeOptions: Int): Boolean =
        (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0 || isPassword(inputType)

    /** Ô mật khẩu chữ hoặc số; khác [isPrivate] ở chỗ không tính ô ẩn danh (TalkBack vẫn đọc phím ở đó). */
    fun isPassword(inputType: Int): Boolean {
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation in PASSWORD_VARIATIONS
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
```

(Giữ nguyên KDoc phía trên `isPrivate`.)

`LayoutRepository.kt`: xoá năm thuộc tính `qwerty`, `qwertyNumberRow`, `symbols`, `symbolsShift`, `edit` (giờ chỉ dùng `get(name)`).

`ToolbarView.kt`: `ONE_HANDED("🤏", "Bàn phím một tay", false)` → `ONE_HANDED("🤏", "Bàn phím một tay", true)`.

`ProjectBImeService.kt`:

1. Xoá `private enum class Page { ALPHABET, SYMBOLS, SYMBOLS_SHIFT, EDIT }` (và chú thích ngay trên nó nếu có). Thêm import `vn.projectb.keyboard.layout.Page`, `vn.projectb.keyboard.layout.LayoutChooser`, `vn.projectb.keyboard.layout.NumberPad`, `vn.projectb.keyboard.layout.LayoutSpec`.
2. Thêm thuộc tính (cạnh `private lateinit var clipboardWatcher`):

```kotlin
    private lateinit var headphones: Headphones

    // Lưu ở onStartInputView: currentInputEditorInfo có thể chưa có (Robolectric) hoặc vẫn là của ô trước.
    private var fieldInputType = InputType.TYPE_NULL
    private var fieldImeOptions = 0
```

3. `onCreate`: sau dòng `clipboardWatcher = ...` thêm `headphones = Headphones(this) { render() }.also { it.start() }`.
4. `onDestroy`: thêm `headphones.stop()` ngay sau `clipboardWatcher.stop()`.
5. `onCreateInputView`: trong khối tạo `KeyboardView`, xoá dòng `it.longPressMs = settings.longPressMs.toLong()`; ngay trước `render()` ở cuối hàm thêm `applyViewSettings()`.
6. Thêm hàm (cạnh `applySettings`):

```kotlin
    private fun applyViewSettings() {
        keyboardView?.let {
            it.longPressMs = settings.longPressMs.toLong()
            it.haptics.enabled = settings.hapticsEnabled
            it.setAppearance(KeyboardView.Appearance.from(settings))
        }
        stripView?.haptics?.enabled = settings.hapticsEnabled
        toolbarView?.haptics?.enabled = settings.hapticsEnabled
    }
```

7. `applySettings`: thay dòng `keyboardView?.longPressMs = newSettings.longPressMs.toLong()` bằng `applyViewSettings()`.
8. `onStartInputView`: ngay sau `super.onStartInputView(info, restarting)` thêm

```kotlin
        fieldInputType = info.inputType
        fieldImeOptions = info.imeOptions
```

   và đổi `page = if (FieldPolicy.prefersSymbols(info.inputType)) Page.SYMBOLS else Page.ALPHABET` → `page = LayoutChooser.initialPage(info.inputType)`.
9. `onToolbarButton`: thay nhánh cuối bằng

```kotlin
            ToolbarButton.ONE_HANDED -> saveSettings("chế độ một tay") { it.toggledOneHanded() }
            ToolbarButton.STICKER, ToolbarButton.THEME ->
                Toast.makeText(this, "${button.description}: sắp có", Toast.LENGTH_SHORT).show()
```

10. `render()`: thay khối `val layout = when (page) { ... }` bằng `val layout = currentLayout()`; trong `KeyboardView.State(...)` đổi `spaceLabel = ...` thành `spaceLabel = spaceLabel(),` và thêm `maskCharacters = maskCharacters(),`. Thêm các hàm:

```kotlin
    private fun currentLayout(): LayoutSpec {
        val layout = layouts.get(LayoutChooser.layoutName(page, settings.numberRowShown))
        return if (page == Page.NUMBER) NumberPad.adapt(layout, fieldInputType) else layout
    }

    // Phím cách của bàn phím điện thoại chỉ rộng một ô: tên kiểu gõ không vừa và cũng chẳng có tác dụng ở đó.
    private fun spaceLabel(): String = when {
        page == Page.PHONE -> "␣"
        controller.isVietnameseActive -> "Tiếng Việt · ${methodName()}"
        else -> "English"
    }

    // Ô mật khẩu: TalkBack chỉ đọc "dấu chấm" cho phím ký tự, trừ khi đang đeo tai nghe.
    private fun maskCharacters(): Boolean = FieldPolicy.isPassword(fieldInputType) && !headphones.connected
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :keyboard:testDebugUnitTest`
Expected: PASS, gồm cả `ProjectBImeServiceTest.destroyedServiceIsNotKeptAlive` (callback tai nghe đã huỷ trong `onDestroy`) và `ProjectBImeServicePanelsTest`.

- [x] **Step 5: Commit**

```bash
git add android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/Headphones.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/LayoutRepository.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt android/keyboard/src/main/kotlin/vn/projectb/keyboard/input/FieldPolicy.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/input/FieldPolicyTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/HeadphonesTest.kt android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServiceLayoutTest.kt
git commit -m "feat(keyboard): bàn phím số theo ô nhập, hàng số, kích cỡ, rung, một tay và TalkBack trong service

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 9: Phụ thuộc của app và biểu tượng

**Files:**
- Modify: `android/gradle/libs.versions.toml`
- Modify: `android/app/build.gradle.kts`
- Create: `android/app/src/main/res/drawable/ic_keyboard.xml`, `ic_text_fields.xml`, `ic_vibration.xml`, `ic_translate.xml`, `ic_spellcheck.xml`, `ic_short_text.xml`, `ic_content_paste.xml`, `ic_shield.xml`, `ic_palette.xml`
- Create: `android/app/src/main/assets/licenses/material-symbols-LICENSE.txt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/AppIcons.kt`

**Phụ thuộc:** không.

- [x] **Step 1: Thêm phụ thuộc**

`libs.versions.toml`, mục `[versions]` thêm `navigationCompose = "2.8.5"`; mục `[libraries]` thêm:

```toml
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }
androidx-compose-material-icons-core = { group = "androidx.compose.material", name = "material-icons-core" }
androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
```

`app/build.gradle.kts`: trong `android { }` thêm `testOptions { unitTests.isIncludeAndroidResources = true }`; trong `dependencies { }` thêm:

```kotlin
    implementation(libs.androidx.navigation.compose)
    // Ghi rõ dù material3 1.3 đã kéo theo: material3 bản sau bỏ phụ thuộc này.
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
```

Không thêm `material-icons-extended` (rất lớn, app chưa bật thu gọn mã — spec §3.4).

- [x] **Step 2: Build thử**

Run: `GW :app:assembleDebug`
Expected: BUILD SUCCESSFUL (Gradle tải các thư viện trên từ Google Maven).

- [x] **Step 3: Hỏi người dùng rồi tải biểu tượng Material Symbols**

**Dừng ở đây, báo controller hỏi người dùng** trước khi tải. Tải 9 tệp SVG (vài KB mỗi tệp) và tệp LICENSE (Apache 2.0) từ `raw.githubusercontent.com/google/material-design-icons`. Nếu người dùng không đồng ý, bỏ Step 3–4 và dùng bản `AppIcons.kt` dự phòng ở Step 5.

Tệp tải về đặt trong thư mục trống mới ở scratchpad, không đặt trong repo:

```bash
ICONS="<scratchpad>/icons-src"; mkdir -p "$ICONS"
for n in keyboard text_fields vibration translate spellcheck short_text content_paste shield palette; do
  curl -fsSL -o "$ICONS/${n}_24px.svg" "https://raw.githubusercontent.com/google/material-design-icons/master/symbols/web/$n/materialsymbolsoutlined/${n}_24px.svg"
done
mkdir -p "/e/Personal Project/ProjectB/android/app/src/main/assets/licenses"
curl -fsSL -o "/e/Personal Project/ProjectB/android/app/src/main/assets/licenses/material-symbols-LICENSE.txt" "https://raw.githubusercontent.com/google/material-design-icons/master/LICENSE"
```

Mở tệp LICENSE đã tải, xác nhận đó là văn bản Apache License 2.0. Mở một tệp SVG, xác nhận nó bắt đầu bằng `<svg`, có `viewBox="0 -960 960 960"` và một thẻ `<path d="...">`.

- [x] **Step 4: Đổi SVG sang vector drawable**

Viết script này vào scratchpad (không vào repo) rồi chạy `python -I <scratchpad>/svg2vd.py "$ICONS" "/e/Personal Project/ProjectB/android/app/src/main/res/drawable"`:

```python
import pathlib
import re
import sys

src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
for svg in sorted(src.glob("*.svg")):
    text = svg.read_text(encoding="utf-8")
    if 'viewBox="0 -960 960 960"' not in text:
        raise SystemExit(f"{svg.name}: viewBox lạ")
    paths = re.findall(r'<path[^>]*\sd="([^"]+)"', text)
    if len(paths) != 1:
        raise SystemExit(f"{svg.name}: có {len(paths)} path")
    name = "ic_" + svg.stem.removesuffix("_24px")
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Material Symbols (Google), giấy phép Apache 2.0: assets/licenses/material-symbols-LICENSE.txt -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="960"
    android:viewportHeight="960">
    <group android:translateY="960">
        <path
            android:fillColor="#FF000000"
            android:pathData="{paths[0]}" />
    </group>
</vector>
'''
    (out / f"{name}.xml").write_text(xml, encoding="utf-8", newline="\n")
    print(name)
```

Expected: in ra 9 tên `ic_content_paste` … `ic_vibration`. (Material Symbols dùng toạ độ y âm từ -960 tới 0, nên nhóm dịch xuống 960.)

- [x] **Step 5: `AppIcons.kt`**

Bản dùng biểu tượng đã tải:

```kotlin
package vn.projectb.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource

/** Biểu tượng của app cài đặt: Material Symbols trong res/drawable, cộng vài cái có sẵn trong material-icons-core. */
object AppIcons {
    val keyboard: Painter @Composable get() = painterResource(R.drawable.ic_keyboard)
    val keys: Painter @Composable get() = painterResource(R.drawable.ic_text_fields)
    val vibration: Painter @Composable get() = painterResource(R.drawable.ic_vibration)
    val inputMethod: Painter @Composable get() = painterResource(R.drawable.ic_translate)
    val suggestions: Painter @Composable get() = painterResource(R.drawable.ic_spellcheck)
    val shortcuts: Painter @Composable get() = painterResource(R.drawable.ic_short_text)
    val clipboard: Painter @Composable get() = painterResource(R.drawable.ic_content_paste)
    val privacy: Painter @Composable get() = painterResource(R.drawable.ic_shield)
    val themes: Painter @Composable get() = painterResource(R.drawable.ic_palette)
    val about: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Info)
    val settings: Painter @Composable get() = rememberVectorPainter(Icons.Outlined.Settings)
}
```

Bản dự phòng (người dùng không cho tải): mọi thuộc tính dùng `rememberVectorPainter` với biểu tượng core — `keyboard` → `Icons.Outlined.Create`, `keys` → `Icons.Outlined.Build`, `vibration` → `Icons.Outlined.Notifications`, `inputMethod` → `Icons.Outlined.Edit`, `suggestions` → `Icons.Outlined.Star`, `shortcuts` → `Icons.AutoMirrored.Outlined.List`, `clipboard` → `Icons.Outlined.Share`, `privacy` → `Icons.Outlined.Lock`, `themes` → `Icons.Outlined.Face`, `about` → `Icons.Outlined.Info`, `settings` → `Icons.Outlined.Settings`. Ghi lựa chọn này vào mục "Chỗ mã thật khác kế hoạch" ở Task 15.

- [x] **Step 6: Build**

Run: `GW :app:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [x] **Step 7: Commit**

```bash
git add android/gradle/libs.versions.toml android/app/build.gradle.kts android/app/src/main/kotlin/vn/projectb/app/AppIcons.kt android/app/src/main/res/drawable android/app/src/main/assets/licenses
git commit -m "build(app): Navigation Compose, biểu tượng Material và thư viện test giao diện

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

(Bản dự phòng không có `res/drawable` và `assets/licenses`: bỏ hai đường dẫn đó khỏi `git add`.)

---

## Task 10: Dòng mô tả trên trang chủ và làm tròn thanh trượt

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/SettingsSummaries.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/SettingsLabels.kt`
- Create test: `android/app/src/test/kotlin/vn/projectb/app/SettingsSummariesTest.kt`
- Modify test: `android/app/src/test/kotlin/vn/projectb/app/SettingsLabelsTest.kt`

**Phụ thuộc:** Task 1.

- [x] **Step 1: Viết test hỏng**

`SettingsSummariesTest.kt`:

```kotlin
package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.vietnamese.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsSummariesTest {
    private val defaults = KeyboardSettings()

    @Test
    fun layout() {
        assertEquals("Chiều cao 100%, một tay: tắt", SettingsSummaries.layout(defaults))
        assertEquals(
            "Chiều cao 120%, một tay: phải",
            SettingsSummaries.layout(defaults.copy(keyboardHeightPercent = 120).withOneHanded(OneHanded.RIGHT)),
        )
    }

    @Test
    fun keys() {
        assertEquals("Ký tự ở góc phím, nhấn giữ 0,4 giây", SettingsSummaries.keys(defaults))
        assertEquals("Hàng số, ký tự ở góc phím, nhấn giữ 0,4 giây", SettingsSummaries.keys(defaults.copy(inputMethod = InputMethod.VNI)))
        assertEquals("Nhấn giữ 0,3 giây", SettingsSummaries.keys(defaults.copy(showKeyHints = false, longPressMs = 300)))
    }

    @Test
    fun feedbackAndInputMethod() {
        assertEquals("Rung khi gõ: bật", SettingsSummaries.feedback(defaults))
        assertEquals("Rung khi gõ: tắt", SettingsSummaries.feedback(defaults.copy(hapticsEnabled = false)))
        assertEquals("Telex · tiếng Việt bật", SettingsSummaries.inputMethod(defaults))
        assertEquals("VNI · tiếng Việt tắt", SettingsSummaries.inputMethod(defaults.copy(inputMethod = InputMethod.VNI, vietnameseEnabled = false)))
    }

    @Test
    fun suggestions() {
        assertEquals("Gợi ý, tự sửa, học từ", SettingsSummaries.suggestions(defaults))
        assertEquals("Học từ", SettingsSummaries.suggestions(defaults.copy(suggestionsEnabled = false, autocorrectEnabled = false)))
        assertEquals(
            "Tắt",
            SettingsSummaries.suggestions(defaults.copy(suggestionsEnabled = false, autocorrectEnabled = false, learningEnabled = false)),
        )
    }

    @Test
    fun shortcutsAndClipboard() {
        assertEquals("12 mục", SettingsSummaries.shortcuts(enabled = true, count = 12))
        assertEquals("Tắt", SettingsSummaries.shortcuts(enabled = false, count = 12))
        assertEquals("50 mục, tự xoá sau 1 giờ", SettingsSummaries.clipboard(defaults))
        assertEquals("50 mục, không tự xoá", SettingsSummaries.clipboard(defaults.copy(clipboardExpiryMinutes = 0)))
        assertEquals("Tắt", SettingsSummaries.clipboard(defaults.copy(clipboardEnabled = false)))
    }
}
```

Thêm vào `SettingsLabelsTest.kt`:

```kotlin
    @Test
    fun snapToStepRoundsAndClamps() {
        assertEquals(105, snapToStep(103.4f, step = 5, min = 80, max = 130))
        assertEquals(100, snapToStep(102.4f, step = 5, min = 80, max = 130))
        assertEquals(130, snapToStep(200f, step = 5, min = 80, max = 130))
        assertEquals(4, snapToStep(3.6f, step = 1, min = 0, max = 8))
    }
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :app:testDebugUnitTest --tests "vn.projectb.app.SettingsSummariesTest" --tests "vn.projectb.app.SettingsLabelsTest"`
Expected: FAIL, `Unresolved reference: SettingsSummaries` / `snapToStep`.

- [x] **Step 3: Viết mã**

`SettingsLabels.kt`: thêm `snapToStep`, cho `snapLongPress` dùng nó:

```kotlin
/** Giá trị thanh trượt về nấc gần nhất rồi kẹp vào khoảng cho phép. */
internal fun snapToStep(value: Float, step: Int, min: Int, max: Int): Int =
    ((value / step).roundToInt() * step).coerceIn(min, max)

internal fun snapLongPress(value: Float): Int =
    snapToStep(value, LONG_PRESS_STEP_MS, KeyboardSettings.MIN_LONG_PRESS_MS, KeyboardSettings.MAX_LONG_PRESS_MS)
```

`SettingsSummaries.kt`:

```kotlin
package vn.projectb.app

import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.vietnamese.InputMethod

/** Dòng chữ xám dưới mỗi mục ở trang Cài đặt: cho biết đang chọn gì mà không phải mở mục ra. */
internal object SettingsSummaries {
    fun layout(s: KeyboardSettings): String =
        "Chiều cao ${s.keyboardHeightPercent}%, một tay: ${oneHandedLabel(s.oneHanded).lowercase()}"

    fun keys(s: KeyboardSettings): String = sentence(
        buildList {
            if (s.numberRowShown) add("hàng số")
            if (s.showKeyHints) add("ký tự ở góc phím")
            add("nhấn giữ ${longPressLabel(s.longPressMs)}")
        },
    )

    fun feedback(s: KeyboardSettings): String = "Rung khi gõ: ${onOff(s.hapticsEnabled)}"

    fun inputMethod(s: KeyboardSettings): String = "${methodName(s.inputMethod)} · tiếng Việt ${onOff(s.vietnameseEnabled)}"

    fun suggestions(s: KeyboardSettings): String {
        val on = buildList {
            if (s.suggestionsEnabled) add("gợi ý")
            if (s.autocorrectEnabled) add("tự sửa")
            if (s.learningEnabled) add("học từ")
        }
        return if (on.isEmpty()) "Tắt" else sentence(on)
    }

    fun shortcuts(enabled: Boolean, count: Int): String = if (enabled) "$count mục" else "Tắt"

    fun clipboard(s: KeyboardSettings): String {
        if (!s.clipboardEnabled) return "Tắt"
        val expiry = if (s.clipboardExpiryMinutes == 0) "không tự xoá" else "tự xoá sau ${expiryLabel(s.clipboardExpiryMinutes)}"
        return "${s.clipboardMaxItems} mục, $expiry"
    }

    fun oneHandedLabel(mode: OneHanded): String = when (mode) {
        OneHanded.OFF -> "Tắt"
        OneHanded.LEFT -> "Trái"
        OneHanded.RIGHT -> "Phải"
    }

    fun methodName(method: InputMethod): String = when (method) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    private fun onOff(on: Boolean) = if (on) "bật" else "tắt"

    private fun sentence(parts: List<String>) = parts.joinToString(", ").replaceFirstChar { it.uppercase() }
}
```

- [x] **Step 4: Chạy, thấy qua**

Run: `GW :app:testDebugUnitTest`
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/SettingsSummaries.kt android/app/src/main/kotlin/vn/projectb/app/SettingsLabels.kt android/app/src/test/kotlin/vn/projectb/app/SettingsSummariesTest.kt android/app/src/test/kotlin/vn/projectb/app/SettingsLabelsTest.kt
git commit -m "feat(app): dòng mô tả cho từng mục cài đặt

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 11: Thành phần giao diện dùng chung của app

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/SettingsEditor.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/SettingsComponents.kt`

**Phụ thuộc:** không. (Tên mới không trùng hàm `private` trong `SetupScreen.kt`, tệp đó vẫn ở nguyên tới Task 14.)

Không có logic để test riêng; kiểm bằng build ở đây và test điều hướng ở Task 14.

- [x] **Step 1: `SettingsEditor.kt`**

```kotlin
package vn.projectb.app

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SettingsRepository

/** Mọi màn hình ghi cài đặt qua đây, để lỗi ghi file được xử lý một chỗ. */
class SettingsEditor(private val repository: SettingsRepository, private val scope: CoroutineScope) {
    /** [onFailure]: ghi không được thì màn hình trả thanh trượt về giá trị đã lưu. */
    fun update(onFailure: () -> Unit = {}, transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được cài đặt", e)
                onFailure()
            }
        }
    }

    private companion object {
        const val TAG = "SettingsEditor"
    }
}

@Composable
fun rememberSettingsEditor(repository: SettingsRepository): SettingsEditor {
    val scope = rememberCoroutineScope()
    return remember(repository, scope) { SettingsEditor(repository, scope) }
}
```

- [x] **Step 2: `SettingsComponents.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** Khung của mọi màn hình con: thanh tiêu đề có nút quay lại, nội dung cuộn được và tránh bàn phím. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    scrollable: Boolean = true,
    snackbarHost: SnackbarHostState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
            )
        },
        snackbarHost = { snackbarHost?.let { SnackbarHost(it) } },
    ) { padding ->
        // consumeWindowInsets: phần thanh điều hướng Scaffold đã chừa không bị imePadding cộng thêm lần nữa.
        val base = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
        Column(if (scrollable) base.verticalScroll(rememberScrollState()) else base, content = content)
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/** Một mục dẫn sang màn hình con: biểu tượng, tên, dòng mô tả xám. */
@Composable
fun SettingsRow(icon: Painter?, title: String, summary: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean = true, note: String? = null, onChange: (Boolean) -> Unit) {
    // toggleable ở cả hàng: TalkBack đọc nhãn cùng công tắc và chạm vào nhãn cũng bật/tắt được.
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Thanh trượt đổi giá trị liên tục khi kéo; [onDone] (thả tay) mới lưu, khỏi ghi DataStore hàng chục lần. */
@Composable
fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(valueText, style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            steps = steps,
            modifier = Modifier.semantics { stateDescription = valueText },
        )
    }
}

@Composable
fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Thẻ thiết lập ở đầu trang Cài đặt; chỉ hiện bước đang làm, xong cả hai bước thì ẩn. */
@Composable
fun SetupBanner(step: SetupStep, onOpenImeSettings: () -> Unit, onShowImePicker: () -> Unit) {
    if (step == SetupStep.DONE) return
    val enable = step == SetupStep.ENABLE
    Card(
        Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (enable) "Bước 1/2: Bật ProjectB Keyboard" else "Bước 2/2: Chọn ProjectB Keyboard",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (enable) "Bật ProjectB Keyboard trong danh sách bàn phím của hệ thống." else "Chọn ProjectB Keyboard trong hộp chọn bàn phím.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = if (enable) onOpenImeSettings else onShowImePicker) {
                Text(if (enable) "Mở cài đặt bàn phím" else "Chọn bàn phím")
            }
        }
    }
}
```

- [x] **Step 3: Build**

Run: `GW :app:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [x] **Step 4: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/SettingsEditor.kt android/app/src/main/kotlin/vn/projectb/app/SettingsComponents.kt
git commit -m "feat(app): khung màn hình con và các hàng cài đặt dùng chung

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 12: Các màn hình con

**Files (tất cả tạo mới trong `android/app/src/main/kotlin/vn/projectb/app/`):**
- `InputMethodScreen.kt`, `SuggestionsScreen.kt`, `KeysScreen.kt`, `FeedbackScreen.kt`, `ClipboardScreen.kt`, `PrivacyScreen.kt`, `AboutScreen.kt`, `TryScreen.kt`

**Phụ thuộc:** Task 1 (trường mới), Task 11 (thành phần).

Nội dung chuyển từ `SetupScreen.kt` sang, giữ nguyên chữ và hành vi, chỉ chia màn hình. `SetupScreen.kt` chưa xoá ở đây (Task 14 xoá). Hàm `private` trùng tên với `SetupScreen.kt` (vd. `methodLabel`, `TAG`) không xung đột vì `private` ở mức tệp. Kiểm bằng build ở đây và test điều hướng ở Task 14.

- [x] **Step 1: `InputMethodScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyboardSettings
import vn.projectb.vietnamese.InputMethod

@Composable
fun InputMethodScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Kiểu gõ", onBack) {
        SectionHeader("Kiểu gõ")
        InputMethod.entries.forEach { method ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = settings.inputMethod == method,
                        role = Role.RadioButton,
                        onClick = { editor.update { it.copy(inputMethod = method) } },
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.inputMethod == method, onClick = null)
                Text(methodLabel(method), Modifier.padding(start = 16.dp))
            }
        }
        SectionHeader("Tuỳ chọn")
        SettingSwitch("Gõ tiếng Việt", settings.vietnameseEnabled) { v -> editor.update { it.copy(vietnameseEnabled = v) } }
        SettingSwitch("Đặt dấu kiểu mới (oà, uý)", settings.newToneStyle) { v -> editor.update { it.copy(newToneStyle = v) } }
        SettingSwitch("Tự khôi phục từ không phải tiếng Việt", settings.restoreInvalid) { v -> editor.update { it.copy(restoreInvalid = v) } }
        if (settings.inputMethod == InputMethod.TELEX) {
            SettingSwitch("Telex: w thành ư", settings.telexWAsU) { v -> editor.update { it.copy(telexWAsU = v) } }
            SettingSwitch("Telex: [ ] thành ơ ư", settings.telexBrackets) { v -> editor.update { it.copy(telexBrackets = v) } }
        }
    }
}

private fun methodLabel(method: InputMethod): String = when (method) {
    InputMethod.TELEX -> "Telex (aa → â, s → sắc)"
    InputMethod.VNI -> "VNI (a6 → â, a1 → á)"
    InputMethod.VIQR -> "VIQR (a^ → â, a' → á)"
}
```

- [x] **Step 2: `SuggestionsScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.runtime.Composable
import vn.projectb.data.KeyboardSettings

@Composable
fun SuggestionsScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Gợi ý và tự sửa", onBack) {
        SettingSwitch("Hiện gợi ý từ", settings.suggestionsEnabled) { v -> editor.update { it.copy(suggestionsEnabled = v) } }
        SettingSwitch("Tự sửa lỗi gõ khi bấm dấu cách", settings.autocorrectEnabled) { v -> editor.update { it.copy(autocorrectEnabled = v) } }
        SettingSwitch("Học từ bạn hay gõ", settings.learningEnabled) { v -> editor.update { it.copy(learningEnabled = v) } }
        Note("Xoá những gì bàn phím đã học ở mục Dữ liệu và quyền riêng tư.")
    }
}
```

- [x] **Step 3: `KeysScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import vn.projectb.data.KeyboardSettings
import vn.projectb.vietnamese.InputMethod

@Composable
fun KeysScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Phím", onBack) {
        // VNI dùng số để bỏ dấu: công tắc hiện bật và khoá thay vì ẩn đi, để người dùng biết vì sao hàng số không tắt được.
        val vni = settings.inputMethod == InputMethod.VNI
        SettingSwitch(
            label = "Hàng số trên bàn phím chữ",
            checked = settings.numberRowShown,
            enabled = !vni,
            note = if (vni) "Kiểu gõ VNI dùng số để bỏ dấu nên luôn có hàng số" else null,
        ) { v -> editor.update { it.copy(numberRow = v) } }
        SettingSwitch("Hiện số và ký hiệu ở góc phím", settings.showKeyHints) { v -> editor.update { it.copy(showKeyHints = v) } }

        var longPressDraft by remember(settings.longPressMs) { mutableFloatStateOf(settings.longPressMs.toFloat()) }
        SliderRow(
            label = "Thời gian nhấn giữ",
            valueText = longPressLabel(snapLongPress(longPressDraft)),
            value = longPressDraft,
            range = KeyboardSettings.MIN_LONG_PRESS_MS.toFloat()..KeyboardSettings.MAX_LONG_PRESS_MS.toFloat(),
            // 200..800 bước 50 là 12 khoảng, tức 11 nấc ở giữa.
            steps = (KeyboardSettings.MAX_LONG_PRESS_MS - KeyboardSettings.MIN_LONG_PRESS_MS) / LONG_PRESS_STEP_MS - 1,
            onChange = { longPressDraft = it },
            onDone = {
                editor.update(onFailure = { longPressDraft = settings.longPressMs.toFloat() }) {
                    it.copy(longPressMs = snapLongPress(longPressDraft))
                }
            },
        )
        Note("Vuốt trên phím cách để dời con trỏ, vuốt sang trái từ phím xoá để xoá từng từ, giữ phím cách để đổi bàn phím.")
    }
}
```

- [x] **Step 4: `FeedbackScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.runtime.Composable
import vn.projectb.data.KeyboardSettings

@Composable
fun FeedbackScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Âm thanh và rung", onBack) {
        SettingSwitch(
            label = "Rung khi gõ",
            checked = settings.hapticsEnabled,
            note = "Dùng kiểu rung của hệ thống. Nếu tắt rung khi chạm trong Cài đặt của máy thì bàn phím cũng không rung.",
        ) { v -> editor.update { it.copy(hapticsEnabled = v) } }
        Note("Âm thanh khi gõ sẽ có ở bản sau.")
    }
}
```

- [x] **Step 5: `ClipboardScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyboardSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipboardScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    SubScreen("Bộ nhớ tạm", onBack) {
        SettingSwitch("Lưu chữ đã chép", settings.clipboardEnabled) { v -> editor.update { it.copy(clipboardEnabled = v) } }
        if (settings.clipboardEnabled) {
            SectionHeader("Giữ tối đa")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyboardSettings.CLIPBOARD_SIZES.forEach { size ->
                    FilterChip(
                        selected = settings.clipboardMaxItems == size,
                        onClick = { editor.update { it.copy(clipboardMaxItems = size) } },
                        label = { Text("$size mục") },
                    )
                }
            }
            SectionHeader("Tự xoá mục chưa ghim sau")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyboardSettings.CLIPBOARD_EXPIRY_MINUTES.forEach { minutes ->
                    FilterChip(
                        selected = settings.clipboardExpiryMinutes == minutes,
                        onClick = { editor.update { it.copy(clipboardExpiryMinutes = minutes) } },
                        label = { Text(expiryLabel(minutes)) },
                    )
                }
            }
        }
        Note("Không lưu chữ chép từ ô mật khẩu, ô ẩn danh và chữ app đánh dấu nhạy cảm (mã OTP, mật khẩu). Xoá bộ nhớ tạm ở mục Dữ liệu và quyền riêng tư.")
    }
}
```

- [x] **Step 6: `PrivacyScreen.kt`**

```kotlin
package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import vn.projectb.data.UserData

private const val TAG = "PrivacyScreen"

@Composable
fun PrivacyScreen(userData: UserData, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    SubScreen("Dữ liệu và quyền riêng tư", onBack, snackbarHost = snackbar) {
        Note(
            "Mọi dữ liệu chỉ nằm trên máy này; bàn phím không gửi gì lên mạng. Bàn phím lưu: từ và cặp từ bạn hay gõ " +
                "(khi bật Học từ), danh sách gõ tắt, emoji dùng gần đây và bộ nhớ tạm (khi bật).",
        )
        SettingsRow(icon = null, title = "Xoá dữ liệu đã học", summary = "Quên mọi từ và cặp từ đã học") { confirmClear = true }
        SettingsRow(icon = null, title = "Xoá bộ nhớ tạm", summary = "Giữ lại các mục đã ghim") {
            scope.launch {
                try {
                    userData.clipboard.clearUnpinned()
                    snackbar.showSnackbar("Đã xoá bộ nhớ tạm (giữ mục đã ghim)")
                } catch (e: SQLiteException) {
                    Log.w(TAG, "Không xoá được bộ nhớ tạm", e)
                    snackbar.showSnackbar("Không xoá được, thử lại sau")
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Xoá dữ liệu đã học?") },
            text = { Text("Bàn phím sẽ quên mọi từ và cặp từ đã học, cả những từ bạn đã giữ lại khi hoàn tác tự sửa. Danh sách gõ tắt không bị xoá. Không khôi phục lại được.") },
            confirmButton = {
                TextButton(onClick = {
                    userData.userStore.clearLearned()
                    confirmClear = false
                    scope.launch { snackbar.showSnackbar("Đã xoá") }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Huỷ") } },
        )
    }
}
```

- [x] **Step 7: `AboutScreen.kt`**

```kotlin
package vn.projectb.app

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "AboutScreen"

/** Tệp ghi nguồn đi kèm dữ liệu. Assets của module bàn phím được gộp vào APK nên app đọc được. */
private val NOTICES = listOf(
    "Từ điển gợi ý" to "dict/NOTICE.txt",
    "Dữ liệu emoji" to "emoji/NOTICE.txt",
    "Giấy phép Unicode" to "emoji/LICENSE-UNICODE.txt",
    "Biểu tượng Material Symbols (Apache 2.0)" to "licenses/material-symbols-LICENSE.txt",
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    val notices by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            NOTICES.mapNotNull { (title, path) -> readAsset(context, path)?.let { title to it } }
        }
    }
    SubScreen("Giới thiệu và giấy phép", onBack) {
        Text("ProjectB Keyboard", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Text("Phiên bản $version", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp))
        SectionHeader("Nguồn dữ liệu và giấy phép")
        notices.forEach { (title, text) ->
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}

@Suppress("DEPRECATION") // Bản nhận PackageInfoFlags chỉ có từ API 33, minSdk là 26.
private fun appVersion(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

// Thiếu tệp nào (vd. không tải biểu tượng nên không có giấy phép của chúng) thì bỏ mục đó, không làm hỏng màn hình.
private fun readAsset(context: Context, path: String): String? = try {
    context.assets.open(path).bufferedReader().use { it.readText() }
} catch (e: IOException) {
    Log.w(TAG, "Không có $path", e)
    null
}
```

- [x] **Step 8: `TryScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Bốn loại ô để thử đủ các bàn phím: chữ, mật khẩu, số, số điện thoại. */
@Composable
fun TryScreen(onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    SubScreen("Gõ thử", onBack) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Gõ thử ở đây") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Ô mật khẩu (không gợi ý, không học)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text("Ô số") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Ô số điện thoại") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
        }
    }
}
```

- [x] **Step 9: Build**

Run: `GW :app:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [x] **Step 10: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/InputMethodScreen.kt android/app/src/main/kotlin/vn/projectb/app/SuggestionsScreen.kt android/app/src/main/kotlin/vn/projectb/app/KeysScreen.kt android/app/src/main/kotlin/vn/projectb/app/FeedbackScreen.kt android/app/src/main/kotlin/vn/projectb/app/ClipboardScreen.kt android/app/src/main/kotlin/vn/projectb/app/PrivacyScreen.kt android/app/src/main/kotlin/vn/projectb/app/AboutScreen.kt android/app/src/main/kotlin/vn/projectb/app/TryScreen.kt
git commit -m "feat(app): các màn hình con kiểu gõ, gợi ý, phím, rung, bộ nhớ tạm, quyền riêng tư, giới thiệu, gõ thử

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 13: Màn hình Bố cục bàn phím có khung xem trước thật

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/LayoutScreen.kt`

**Phụ thuộc:** Task 3 (`LayoutChooser`, `LayoutRepository.get`), Task 6 (`Appearance`, `reserveNavigationInset`), Task 9 (Material), Task 10 (`snapToStep`, `SettingsSummaries`), Task 11.

Khung xem trước là `KeyboardView` thật dựng qua `AndroidView`, dùng đúng hàm tính chiều cao của bàn phím (spec §3.3). Giá trị đang kéo chỉ đổi khung; thả tay mới lưu.

- [x] **Step 1: Viết `LayoutScreen.kt`**

```kotlin
package vn.projectb.app

import android.annotation.SuppressLint
import android.view.View
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.LayoutChooser
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.layout.Page
import vn.projectb.keyboard.view.KeyboardView

private const val MIN_PERCENT = KeyboardSettings.MIN_SIZE_PERCENT
private const val MAX_PERCENT = KeyboardSettings.MAX_SIZE_PERCENT
private const val PERCENT_STEP = KeyboardSettings.SIZE_PERCENT_STEP

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    var height by remember(settings.keyboardHeightPercent) { mutableFloatStateOf(settings.keyboardHeightPercent.toFloat()) }
    var text by remember(settings.keyTextPercent) { mutableFloatStateOf(settings.keyTextPercent.toFloat()) }
    var gap by remember(settings.keyGapDp) { mutableFloatStateOf(settings.keyGapDp.toFloat()) }
    val draft = KeyboardView.Appearance(
        heightPercent = snapToStep(height, PERCENT_STEP, MIN_PERCENT, MAX_PERCENT),
        textPercent = snapToStep(text, PERCENT_STEP, MIN_PERCENT, MAX_PERCENT),
        keyGapDp = snapToStep(gap, 1, KeyboardSettings.MIN_KEY_GAP_DP, KeyboardSettings.MAX_KEY_GAP_DP),
        oneHanded = settings.oneHanded,
    )
    // 80..130 bước 5 là 10 khoảng, tức 9 nấc ở giữa.
    val percentSteps = (MAX_PERCENT - MIN_PERCENT) / PERCENT_STEP - 1
    val percentRange = MIN_PERCENT.toFloat()..MAX_PERCENT.toFloat()

    SubScreen("Bố cục bàn phím", onBack) {
        KeyboardPreview(settings, draft)
        SliderRow(
            label = "Chiều cao bàn phím",
            valueText = "${draft.heightPercent}%",
            value = height,
            range = percentRange,
            steps = percentSteps,
            onChange = { height = it },
            onDone = {
                editor.update(onFailure = { height = settings.keyboardHeightPercent.toFloat() }) {
                    it.copy(keyboardHeightPercent = draft.heightPercent)
                }
            },
        )
        SliderRow(
            label = "Cỡ chữ trên phím",
            valueText = "${draft.textPercent}%",
            value = text,
            range = percentRange,
            steps = percentSteps,
            onChange = { text = it },
            onDone = {
                editor.update(onFailure = { text = settings.keyTextPercent.toFloat() }) { it.copy(keyTextPercent = draft.textPercent) }
            },
        )
        SliderRow(
            label = "Khoảng cách giữa các phím",
            valueText = "${draft.keyGapDp} dp",
            value = gap,
            range = KeyboardSettings.MIN_KEY_GAP_DP.toFloat()..KeyboardSettings.MAX_KEY_GAP_DP.toFloat(),
            steps = KeyboardSettings.MAX_KEY_GAP_DP - KeyboardSettings.MIN_KEY_GAP_DP - 1,
            onChange = { gap = it },
            onDone = {
                editor.update(onFailure = { gap = settings.keyGapDp.toFloat() }) { it.copy(keyGapDp = draft.keyGapDp) }
            },
        )
        SectionHeader("Một tay")
        val modes = listOf(OneHanded.LEFT, OneHanded.OFF, OneHanded.RIGHT)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = settings.oneHanded == mode,
                    onClick = { editor.update { it.withOneHanded(mode) } },
                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                ) { Text(SettingsSummaries.oneHandedLabel(mode)) }
            }
        }
        TextButton(
            onClick = {
                editor.update {
                    it.copy(
                        keyboardHeightPercent = KeyboardSettings.DEFAULT_HEIGHT_PERCENT,
                        keyTextPercent = KeyboardSettings.DEFAULT_TEXT_PERCENT,
                        keyGapDp = KeyboardSettings.DEFAULT_KEY_GAP_DP,
                    ).withOneHanded(OneHanded.OFF)
                }
            },
            modifier = Modifier.padding(8.dp),
        ) { Text("Khôi phục mặc định") }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun KeyboardPreview(settings: KeyboardSettings, appearance: KeyboardView.Appearance) {
    val context = LocalContext.current
    val layouts = remember(context) { LayoutRepository(context.assets) }
    val layout = remember(layouts, settings.numberRowShown) { layouts.get(LayoutChooser.layoutName(Page.ALPHABET, settings.numberRowShown)) }
    AndroidView(
        factory = { ctx ->
            KeyboardView(ctx).apply {
                // Khung nằm giữa màn hình, không sát thanh điều hướng.
                reserveNavigationInset = false
                // Chỉ để xem: chạm vào không gõ gì. TalkBack đọc cả khung như một hình thay vì từng phím.
                setOnTouchListener { _, _ -> true }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
        },
        update = { view ->
            view.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = false,
                    shiftMode = ShiftState.Mode.OFF,
                    spaceLabel = "Tiếng Việt · ${SettingsSummaries.methodName(settings.inputMethod)}",
                    enterLabel = "↵",
                    showHints = settings.showKeyHints,
                ),
            )
            view.setAppearance(appearance)
        },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Xem trước bàn phím" },
    )
}
```

- [x] **Step 2: Build**

Run: `GW :app:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [x] **Step 3: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/LayoutScreen.kt
git commit -m "feat(app): màn hình bố cục bàn phím với khung xem trước thật

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

## Task 14: Trang chủ, điều hướng và `MainActivity`

**Files:**
- Create: `android/app/src/main/kotlin/vn/projectb/app/Routes.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/HomeScreen.kt`
- Create: `android/app/src/main/kotlin/vn/projectb/app/ProjectBApp.kt`
- Modify (viết lại): `android/app/src/main/kotlin/vn/projectb/app/ShortcutScreen.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt`
- Delete: `android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt`
- Create test: `android/app/src/test/kotlin/vn/projectb/app/ProjectBAppTest.kt`

**Phụ thuộc:** Task 9–13.

- [x] **Step 1: Viết test hỏng**

```kotlin
package vn.projectb.app

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData
import vn.projectb.vietnamese.InputMethod

// Màn hình cao để danh sách trang chủ (LazyColumn) dựng đủ các mục cần kiểm.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ProjectBAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // Singleton của cả tiến trình: tạo lại để không dùng DataStore/CSDL của test trước.
    @Before
    fun resetSingletons() {
        for (type in listOf(SettingsRepository::class.java, UserData::class.java)) {
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }

    private fun show(step: SetupStep = SetupStep.DONE) {
        val repository = SettingsRepository.get(context)
        val userData = UserData.get(context)
        compose.setContent {
            MaterialTheme { ProjectBApp(step, repository, userData, AppActions(openImeSettings = {}, showImePicker = {})) }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Bố cục bàn phím").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun homeOpensLayoutScreenAndComesBack() {
        show()
        compose.onNodeWithText("Chiều cao 100%, một tay: tắt").assertExists()
        compose.onNodeWithText("Bộ nhớ tạm").assertExists()
        compose.onNodeWithText("Bố cục bàn phím").performClick()
        compose.onNodeWithText("Chiều cao bàn phím").assertExists()
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithText("Bộ nhớ tạm").assertExists()
    }

    @Test
    fun setupBannerShowsCurrentStep() {
        show(SetupStep.SELECT)
        compose.onNodeWithText("Chọn bàn phím").assertExists()
    }

    @Test
    fun keyboardButtonOpensTryScreen() {
        show()
        compose.onNodeWithContentDescription("Gõ thử").performClick()
        compose.onNodeWithText("Ô số điện thoại").assertExists()
    }

    @Test
    fun numberRowSwitchIsLockedForVni() {
        runBlocking { SettingsRepository.get(context).update { it.copy(inputMethod = InputMethod.VNI) } }
        show()
        compose.onNodeWithText("Phím").performClick()
        compose.onNodeWithText("Kiểu gõ VNI dùng số để bỏ dấu nên luôn có hàng số").assertExists()
        compose.onNodeWithText("Hàng số trên bàn phím chữ").assertIsNotEnabled()
    }
}
```

- [x] **Step 2: Chạy, thấy hỏng**

Run: `GW :app:testDebugUnitTest --tests "vn.projectb.app.ProjectBAppTest"`
Expected: FAIL, `Unresolved reference: ProjectBApp`.

- [x] **Step 3: `Routes.kt`**

```kotlin
package vn.projectb.app

object Routes {
    const val SETTINGS = "settings"
    const val THEMES = "themes"
    const val LAYOUT = "settings/layout"
    const val KEYS = "settings/keys"
    const val FEEDBACK = "settings/feedback"
    const val INPUT_METHOD = "settings/input"
    const val SUGGESTIONS = "settings/suggestions"
    const val SHORTCUTS = "settings/shortcuts"
    const val CLIPBOARD = "settings/clipboard"
    const val PRIVACY = "settings/privacy"
    const val ABOUT = "settings/about"
    const val TRY = "try"
}

/** Tab Chủ đề có nội dung từ M4; ở M3 thanh tab dưới ẩn hẳn, chỉ còn trang Cài đặt. */
const val SHOW_THEME_TAB = false
```

- [x] **Step 4: `HomeScreen.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import vn.projectb.data.KeyboardSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    setupStep: SetupStep,
    settings: KeyboardSettings?,
    shortcutCount: Int,
    actions: AppActions,
    navigate: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cài đặt") },
                actions = {
                    IconButton(onClick = { navigate(Routes.TRY) }) { Icon(AppIcons.keyboard, contentDescription = "Gõ thử") }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SetupBanner(setupStep, actions.openImeSettings, actions.showImePicker) }
            // Cài đặt chưa đọc xong thì chưa hiện các mục có dòng mô tả, tránh một khung hình hiện giá trị mặc định.
            if (settings != null) {
                item { SectionHeader("Bàn phím") }
                item { SettingsRow(AppIcons.keyboard, "Bố cục bàn phím", SettingsSummaries.layout(settings)) { navigate(Routes.LAYOUT) } }
                item { SettingsRow(AppIcons.keys, "Phím", SettingsSummaries.keys(settings)) { navigate(Routes.KEYS) } }
                item { SettingsRow(AppIcons.vibration, "Âm thanh và rung", SettingsSummaries.feedback(settings)) { navigate(Routes.FEEDBACK) } }
                item { SectionHeader("Kiểu gõ") }
                item { SettingsRow(AppIcons.inputMethod, "Kiểu gõ", SettingsSummaries.inputMethod(settings)) { navigate(Routes.INPUT_METHOD) } }
                item { SettingsRow(AppIcons.suggestions, "Gợi ý và tự sửa", SettingsSummaries.suggestions(settings)) { navigate(Routes.SUGGESTIONS) } }
                item {
                    SettingsRow(AppIcons.shortcuts, "Gõ tắt", SettingsSummaries.shortcuts(settings.shortcutsEnabled, shortcutCount)) {
                        navigate(Routes.SHORTCUTS)
                    }
                }
                item { SectionHeader("Tiện ích") }
                item { SettingsRow(AppIcons.clipboard, "Bộ nhớ tạm", SettingsSummaries.clipboard(settings)) { navigate(Routes.CLIPBOARD) } }
            }
            item { SectionHeader("Quyền riêng tư") }
            item { SettingsRow(AppIcons.privacy, "Dữ liệu và quyền riêng tư", "Xoá dữ liệu đã học, xoá bộ nhớ tạm") { navigate(Routes.PRIVACY) } }
            item { SectionHeader("Khác") }
            item { SettingsRow(AppIcons.about, "Giới thiệu và giấy phép", null) { navigate(Routes.ABOUT) } }
        }
    }
}
```

- [x] **Step 5: `ProjectBApp.kt`**

```kotlin
package vn.projectb.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData

class AppActions(val openImeSettings: () -> Unit, val showImePicker: () -> Unit)

@Composable
fun ProjectBApp(
    setupStep: SetupStep,
    repository: SettingsRepository,
    userData: UserData,
    actions: AppActions,
    navController: NavHostController = rememberNavController(),
) {
    val loaded by repository.settings.collectAsState(initial = null)
    val shortcuts by userData.shortcuts.shortcuts.collectAsState(initial = emptyMap())
    val editor = rememberSettingsEditor(repository)
    val back: () -> Unit = { navController.navigateUp() }
    // launchSingleTop: bấm nhanh hai lần vào một mục không mở hai màn hình chồng nhau.
    val open: (String) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    // Ngoài cùng là Column chứ không phải Scaffold: mỗi màn hình có Scaffold riêng, lồng nhau sẽ chừa thanh hệ thống hai lần.
    Column(Modifier.fillMaxSize()) {
        NavHost(navController, startDestination = Routes.SETTINGS, modifier = Modifier.weight(1f)) {
            composable(Routes.SETTINGS) { HomeScreen(setupStep, loaded, shortcuts.size, actions, open) }
            composable(Routes.THEMES) { ThemesPlaceholder() }
            composable(Routes.TRY) { TryScreen(back) }
            composable(Routes.PRIVACY) { PrivacyScreen(userData, back) }
            composable(Routes.ABOUT) { AboutScreen(back) }
            // Cài đặt chưa đọc xong thì màn hình con trống một khung hình, không vẽ theo giá trị mặc định.
            composable(Routes.LAYOUT) { loaded?.let { LayoutScreen(it, editor, back) } }
            composable(Routes.KEYS) { loaded?.let { KeysScreen(it, editor, back) } }
            composable(Routes.FEEDBACK) { loaded?.let { FeedbackScreen(it, editor, back) } }
            composable(Routes.INPUT_METHOD) { loaded?.let { InputMethodScreen(it, editor, back) } }
            composable(Routes.SUGGESTIONS) { loaded?.let { SuggestionsScreen(it, editor, back) } }
            composable(Routes.SHORTCUTS) { loaded?.let { ShortcutScreen(it, editor, userData.shortcuts, back) } }
            composable(Routes.CLIPBOARD) { loaded?.let { ClipboardScreen(it, editor, back) } }
        }
        if (SHOW_THEME_TAB) BottomTabs(navController)
    }
}

@Composable
private fun BottomTabs(navController: NavHostController) {
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar {
        NavigationBarItem(
            selected = route == Routes.THEMES,
            onClick = {
                navController.navigate(Routes.THEMES) {
                    popUpTo(Routes.SETTINGS)
                    launchSingleTop = true
                }
            },
            icon = { Icon(AppIcons.themes, contentDescription = null) },
            label = { Text("Chủ đề") },
        )
        NavigationBarItem(
            selected = route != Routes.THEMES,
            onClick = { navController.popBackStack(Routes.SETTINGS, inclusive = false) },
            icon = { Icon(AppIcons.settings, contentDescription = null) },
            label = { Text("Cài đặt") },
        )
    }
}

@Composable
private fun ThemesPlaceholder() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Chủ đề bàn phím sẽ có ở bản sau.") }
}
```

- [x] **Step 6: Viết lại `ShortcutScreen.kt`**

Giữ nguyên logic thêm/sửa/xoá, bỏ `BackHandler` và hàng "Quay lại" (khung `SubScreen` đã có), thêm công tắc gõ tắt từ `SetupScreen`:

```kotlin
package vn.projectb.app

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.ShortcutRepository

private const val TAG = "ShortcutScreen"

@Composable
fun ShortcutScreen(settings: KeyboardSettings, editor: SettingsEditor, repository: ShortcutRepository, onBack: () -> Unit) {
    val shortcuts by repository.shortcuts.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var abbreviation by rememberSaveable { mutableStateOf("") }
    var expansion by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun save() {
        error = ShortcutInput.validate(abbreviation, expansion)
        if (error != null) return
        val newAbbreviation = ShortcutInput.normalizeAbbreviation(abbreviation)
        val newExpansion = ShortcutInput.normalizeExpansion(expansion)
        scope.launch {
            try {
                repository.put(newAbbreviation, newExpansion)
                abbreviation = ""
                expansion = ""
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không lưu được gõ tắt", e)
                error = "Không lưu được, thử lại sau"
            }
        }
    }

    fun delete(abbreviation: String) {
        scope.launch {
            try {
                repository.delete(abbreviation)
            } catch (e: SQLiteException) {
                Log.w(TAG, "Không xoá được gõ tắt", e)
            }
        }
    }

    // Không cuộn cả màn hình: danh sách gõ tắt là LazyColumn tự cuộn, lồng vào verticalScroll sẽ lỗi.
    SubScreen("Gõ tắt", onBack, scrollable = false) {
        SettingSwitch("Bật gõ tắt (ko → không)", settings.shortcutsEnabled, note = "Chỉ hoạt động khi đang gõ tiếng Việt.") { v ->
            editor.update { it.copy(shortcutsEnabled = v) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Gõ chữ tắt rồi dấu cách hoặc dấu câu để bung ra. Xoá lùi ngay sau đó để lấy lại chữ tắt.")
            OutlinedTextField(
                value = abbreviation,
                onValueChange = {
                    abbreviation = it
                    error = null
                },
                label = { Text("Chữ tắt (vd. hn)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = expansion,
                onValueChange = {
                    expansion = it
                    error = null
                },
                label = { Text("Thay bằng (vd. Hà Nội)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (error == null && ShortcutInput.replacesExisting(abbreviation, shortcuts.keys)) {
                Text("Sẽ thay gõ tắt đã có", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Button(onClick = ::save) { Text("Thêm hoặc sửa") }
            LazyColumn(Modifier.weight(1f)) {
                items(shortcuts.entries.sortedBy { it.key }, key = { it.key }) { (short, full) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(short, Modifier.width(96.dp), fontWeight = FontWeight.Bold)
                        Text(full, Modifier.weight(1f))
                        TextButton(
                            onClick = { delete(short) },
                            modifier = Modifier.semantics { contentDescription = "Xoá gõ tắt $short" },
                        ) { Text("Xoá") }
                    }
                }
            }
        }
    }
}
```

So lại với `ShortcutScreen.kt` cũ trước khi ghi đè: mọi chữ và hành vi của phần thêm/sửa/xoá phải giữ nguyên (đoạn mã trên chép từ bản ở commit `f2253b4`).

- [x] **Step 7: `MainActivity.kt`**

Thay khối `setContent { ... }` bằng:

```kotlin
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    ProjectBApp(
                        setupStep = setupStep,
                        repository = repository,
                        userData = userData,
                        actions = AppActions(
                            openImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                            showImePicker = { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                        ),
                    )
                }
            }
        }
```

Xoá các import không còn dùng: `androidx.compose.runtime.saveable.rememberSaveable`. (`mutableStateOf`, `getValue`, `setValue` vẫn dùng cho `setupStep`.)

- [x] **Step 8: Xoá `SetupScreen.kt`**

```bash
git rm android/app/src/main/kotlin/vn/projectb/app/SetupScreen.kt
```

Mọi phần của nó đã chuyển sang các màn hình con (Task 12), `SetupBanner`/`SettingSwitch` (Task 11). Tìm lại để chắc không còn ai gọi: `grep -rn "SetupScreen\|SwitchRow\|SetupCard" android/app/src` phải không ra gì.

- [x] **Step 9: Chạy, thấy qua**

Run: `GW :app:testDebugUnitTest`, rồi `GW :app:assembleDebug`
Expected: PASS và BUILD SUCCESSFUL.

- [x] **Step 10: Commit**

```bash
git add android/app/src/main/kotlin/vn/projectb/app/Routes.kt android/app/src/main/kotlin/vn/projectb/app/HomeScreen.kt android/app/src/main/kotlin/vn/projectb/app/ProjectBApp.kt android/app/src/main/kotlin/vn/projectb/app/ShortcutScreen.kt android/app/src/main/kotlin/vn/projectb/app/MainActivity.kt android/app/src/test/kotlin/vn/projectb/app/ProjectBAppTest.kt
git commit -m "feat(app): trang Cài đặt chia mục với Navigation Compose, bỏ màn hình cuộn dài

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

(`git rm` ở Step 8 đã đưa việc xoá `SetupScreen.kt` vào commit này.)

---

## Task 15: Kiểm trên emulator và đồng bộ spec

**Files:**
- Modify: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md`
- Modify: `docs/superpowers/plans/2026-12-04-m3-settings-layout.md` (thêm kết quả kiểm ở cuối)
- Có thể sửa: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardGeometry.kt` (`ONE_HANDED_WIDTH`)

**Phụ thuộc:** tất cả.

- [x] **Step 1: Chạy toàn bộ test và build**

Run: `GW test :app:assembleDebug`
Expected: PASS ở mọi module (cả module JVM thuần như `:core:vietnamese`, `:core:suggest`), BUILD SUCCESSFUL. Ghi số test.

- [x] **Step 2: Cài lên emulator**

Dùng AVD đã dùng ở M2b (`emulator -list-avds`). Cài đè lên bản M2b (không gỡ) để kiểm việc giữ cài đặt cũ: `GW :app:installDebug`. Trước khi cài, ghi lại vài cài đặt đang có (kiểu gõ, thời gian nhấn giữ).

- [x] **Step 3: Đi hết danh sách kiểm, ghi Đạt/Không đạt cho từng mục**

1. Cài đè giữ nguyên kiểu gõ, thời gian nhấn giữ, bộ nhớ tạm, gõ tắt đã có.
2. Mở app: trang "Cài đặt" chia mục (Bàn phím, Kiểu gõ, Tiện ích, Quyền riêng tư, Khác), mỗi mục có biểu tượng và dòng mô tả đúng; không có thanh tab dưới.
3. Thẻ thiết lập: tắt ProjectB trong cài đặt hệ thống → thẻ "Bước 1/2" hiện; bật lại và chọn → thẻ biến mất.
4. Nút ⌨ mở "Gõ thử" với bốn ô; ô số mở bàn phím số không có `.` và `-`; ô điện thoại mở bàn phím điện thoại (giữ 0 ra `+`); ô mật khẩu không gợi ý.
5. Bố cục: kéo "Chiều cao bàn phím" → khung xem trước đổi ngay khi đang kéo; thả tay rồi mở ô Gõ thử → bàn phím thật đổi chiều cao, không cần khởi động lại.
6. 130% trên AVD: thanh trên cùng cộng phím không quá nửa màn hình. Xoay ngang ở mức 100%: chiều cao như M2b.
7. Cỡ chữ 80%/130% và khe 0/8 dp đổi đúng trên khung xem trước và bàn phím thật; chạm sát mép phím khi khe 8 dp vẫn trúng phím.
8. Một tay: chọn Phải → phím dồn phải, dải trái có ⇆ (trên) và ⤢ (dưới); ⇆ đổi sang trái; ⤢ thoát. Nút 🤏 trên thanh công cụ bật lại đúng bên vừa dùng. Thanh gợi ý và bảng emoji vẫn đủ bề ngang. Thử chữ trong chế độ một tay xem có chật không; chật thì nâng `ONE_HANDED_WIDTH` (vd. 0.85) và ghi lại.
9. "Khôi phục mặc định" đưa về 100% / 100% / 3 dp / tắt một tay.
10. Phím: Telex bật/tắt hàng số được, bàn phím đổi theo; chọn VNI → công tắc hiện bật, bị khoá, có ghi chú.
11. Rung: tắt "Rung khi gõ" → gõ không rung (emulator không rung thật: kiểm bằng `adb shell dumpsys vibrator_manager` trước/sau, hoặc ghi "kiểm qua test" nếu không đọc được).
12. TalkBack: bật TalkBack, chạm từng phím nghe tên tiếng Việt (q, Viết hoa, Xoá, Dấu cách…), chạm đúp gõ được; ô mật khẩu đọc "dấu chấm"; phím ⇆/⤢ đọc đúng.
13. Kiểu gõ, Gợi ý, Gõ tắt (công tắc + thêm/xoá mục), Bộ nhớ tạm, Quyền riêng tư (hai nút xoá, hộp xác nhận), Giới thiệu (hiện phiên bản và đủ các tệp NOTICE) chạy như bản cũ.
14. Đổi kiểu gõ trong app khi bàn phím đang mở ở app khác → bàn phím đổi ngay.
15. Nút ⚙ trên thanh công cụ của bàn phím mở app Cài đặt.
16. Xoay màn hình ở từng màn hình con: không mất chữ đang gõ trong ô Gõ thử/Gõ tắt, không quay về trang chủ.
17. Direct Boot: khởi động lại emulator, trước khi mở khoá, bàn phím ở màn hình khoá (ô mật khẩu) hiện với kích cỡ đã chỉnh.

- [x] **Step 4: Đồng bộ spec chính** (`2026-12-03-vietnamese-keyboard-design.md`)

- Dòng trạng thái ở đầu: ghi M3 đã xong (ngày, nhánh).
- §5.1 (tuỳ biến): thêm chiều cao/cỡ chữ/khe phím có xem trước, chế độ một tay, hàng số bật/tắt cho Telex/VIQR, bàn phím số/điện thoại/ngày giờ riêng.
- §5.3 (nhóm cài đặt): thay bằng cách sắp xếp mới (Bàn phím: Bố cục, Phím, Âm thanh và rung; Kiểu gõ: Kiểu gõ, Gợi ý và tự sửa, Gõ tắt; Tiện ích: Bộ nhớ tạm; Quyền riêng tư; Khác: Giới thiệu và giấy phép), dẫn sang spec M3.
- §6: âm thanh khi gõ dời sang M4 cùng chủ đề; rung chỉ có bật/tắt.
- Bảng mốc: M3 = "App cài đặt mới, bố cục bàn phím, bàn phím số, rung, TalkBack đọc phím"; M4 = "Chủ đề và âm thanh khi gõ". Ghi "phím cạnh phím cách, vị trí phím emoji/đổi ngôn ngữ: để sau".

- [x] **Step 5: Ghi kết quả vào cuối kế hoạch này**

Thêm hai mục cuối tệp: "Chỗ mã thật khác kế hoạch & lỗi đã sửa" (kể cả lựa chọn biểu tượng ở Task 9 và con số `ONE_HANDED_WIDTH` cuối cùng) và "Kết quả kiểm trên emulator" (bảng 17 mục, Đạt/Không đạt, ghi chú).

- [x] **Step 6: Tắt emulator**

Tắt emulator và mọi tiến trình nền đã mở (`adb emu kill`). Không chạy `gradlew --stop` nếu còn agent khác đang build.

- [x] **Step 7: Commit**

```bash
git add docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md docs/superpowers/plans/2026-12-04-m3-settings-layout.md
git commit -m "docs: kết quả kiểm M3 trên emulator, đồng bộ spec chính

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

(Nếu đã đổi `ONE_HANDED_WIDTH`, thêm `android/keyboard/src/main/kotlin/vn/projectb/keyboard/layout/KeyboardGeometry.kt` vào commit này, kèm câu giải thích trong thông điệp.)

---

## Chỗ mã thật khác kế hoạch & lỗi đã sửa

1. **Cập nhật `LayoutSpecTest.kt` (Task 3):** `everyBundledLayoutIsTenUnitsWide` trước đây đòi mọi file trong `assets/layouts/` phải nằm trong tập 5 bố cục cũ và rộng 10 đơn vị. Đổi thành `everyBundledLayoutHasExpectedWidth` kiểm tra 5 bố cục 10 đơn vị và 3 bố cục số 4 đơn vị (`number`, `phone`, `datetime`).
2. **Dùng biểu tượng Material Symbols (Task 9):** Người dùng đồng ý tải 9 tệp SVG Material Symbols + `material-symbols-LICENSE.txt` (Apache 2.0), chuyển sang Vector Drawable (`ic_*.xml`) và dùng bản chính `AppIcons.kt`.
3. **Truyền `fieldImeOptions` dự phòng trong `ProjectBImeService.render()` (Task 8):** Truyền `FieldPolicy.enterLabel(info?.imeOptions ?: fieldImeOptions, info?.inputType ?: fieldInputType)` thay vì `0`, vừa tránh cảnh báo biến chưa dùng vừa đảm bảo nhãn nút Enter đúng trong Robolectric.
4. **Đăng ký `ComponentActivity` trong `ProjectBAppTest.kt` (Task 14/15):** `ui-test-manifest` chỉ gắn vào `debugImplementation` để không lọt vào APK release, khiến `:app:testReleaseUnitTest` không tìm thấy `ComponentActivity`. Thêm `@get:Rule(order = 0)` dùng `ShadowPackageManager.addActivityIfNotPresent` để `gradlew test` qua ở cả debug và release.
5. **Sửa lỗi chuyển ô nhập trong cùng View Compose (`ProjectBImeService.onStartInputView`, phát hiện khi thử trên emulator):** Các `OutlinedTextField` của Compose dùng chung `AndroidComposeView`, nên bấm thẳng từ `Ô số` sang `Ô số điện thoại` hoặc `Ô mật khẩu` gửi `restarting = true` kèm `inputType` mới. Trước đây điều kiện `if (!restarting)` bỏ qua `LayoutChooser.initialPage(info.inputType)` nên bàn phím kẹt ở trang số. Đổi thành `if (!restarting || info.inputType != fieldInputType)` và thêm 2 test `switchingFieldsDuringRestartUpdatesPad`, `sameFieldRestartKeepsCurrentPage` trong `ProjectBImeServiceLayoutTest`.
6. **Bề ngang một tay `ONE_HANDED_WIDTH`:** Giữ nguyên `0.8f` sau khi kiểm tra trực quan trên emulator (các phím chữ và nhãn `"Tiếng Việt · Telex"` / `"English"` hiển thị vừa vặn).

## Kết quả kiểm trên emulator

- **Toàn bộ unit test (`.\gradlew.bat test :app:assembleDebug`):** ĐẠT ở cả bản debug, release và các module JVM (tổng **589 test** ở bản debug/JVM, 0 lỗi, 0 bỏ qua): `:core:vietnamese` (59), `:core:suggest` (114), `:tools:dictbuilder` (21), `:tools:emojidata` (7), `:core:data` (46), `:keyboard` (323), `:app` (19).
- **Emulator kiểm tra:** `Medium_Phone_API_36.0` (Android 16, API 36, `emulator-5556`).

| # | Hạng mục kiểm | Kết quả | Ghi chú |
|---|---|---|---|
| 1 | Cài đè giữ nguyên cài đặt M2b cũ | Kiểm qua test | AVD chưa cài sẵn bản M2b trước đó; hành vi giữ dữ liệu cũ và mặc định mới đã kiểm qua `SettingsRepositoryTest.oldFileKeepsValuesAndGetsNewDefaults`, và các cài đặt chỉnh trên emulator được giữ qua lần `installDebug` sửa lỗi. |
| 2 | Trang "Cài đặt" chia mục, biểu tượng, mô tả, không thanh tab dưới | Đạt | Đủ 5 mục (`Bàn phím`, `Kiểu gõ`, `Tiện ích`, `Quyền riêng tư`, `Khác`), có mô tả tóm tắt, không có thanh tab dưới. |
| 3 | Thẻ thiết lập Bước 1/2 → Bước 2/2 → biến mất | Đạt | Kiểm qua `ime reset` / `ime enable` / `ime set` + quay lại `MainActivity`. |
| 4 | Nút ⌨ mở Gõ thử 4 ô; ô số/điện thoại/mật khẩu | Đạt | Ô số mở `number.json` (ẩn `.`/`-`, phím `0` rộng); chuyển thẳng sang ô điện thoại mở `phone.json`; ô mật khẩu mở `qwerty.json` không gợi ý (đã sửa lỗi chuyển ô Compose ở commit `07f148e`). |
| 5 | Bố cục: kéo thanh trượt đổi khung xem trước ngay và bàn phím thật đổi theo | Đạt | Kiểm khung xem trước khi kéo 130% và tóm tắt/bàn phím cập nhật ngay không cần khởi động lại. |
| 6 | 130% không quá nửa màn hình; xoay ngang 100% giữ nguyên | Đạt | Khung 130% chiếm 842/2400 px (~35%); bàn phím ngang 100% hiển thị gọn như M2b (`landscape_kb.png`). |
| 7 | Cỡ chữ 80%/130%, khe 0/8 dp | Đạt | Khung xem trước đổi rõ ràng ở 130% cỡ chữ và 8 dp khe (`layout_max2.png`); chạm mép phím kiểm thêm qua `KeyboardViewAppearanceTest`. |
| 8 | Một tay trái/phải, nút ⇆ / ⤢, nút 🤏 trên thanh công cụ, emoji đủ bề ngang | Đạt | Đã thử qua ảnh chụp `v5_num`, `oh_left`, `oh_off`, `oh_toolbar`, `oh_emoji`. Giữ `ONE_HANDED_WIDTH = 0.8f`. |
| 9 | "Khôi phục mặc định" trả về 100% / 100% / 3 dp / tắt một tay | Đạt | Xác nhận qua `layout_reset.xml`. |
| 10 | Phím: Telex bật/tắt hàng số; VNI khoá bật kèm ghi chú | Đạt | Xác nhận qua `keys_telex.xml`, `input_method.xml` và `keys_vni.png`. |
| 11 | Rung khi gõ: công tắc bật/tắt | Đạt (UI) + Kiểm qua test | Công tắc và ghi chú hiện đúng trong `FeedbackScreen` (`fb.xml`); tắt gọi `performHapticFeedback` kiểm qua `KeyHapticsTest` và `ProjectBImeServiceLayoutTest.hapticsSwitchReachesEveryView`. |
| 12 | TalkBack đọc phím tiếng Việt, mật khẩu đọc "dấu chấm", nút ⇆/⤢ | Kiểm qua node trợ năng & test | `uiautomator dump` thấy đầy đủ nút ảo từng phím (`q`, `Viết hoa`, `Xoá`, `Dấu cách`, `Xuống dòng`...); che ký tự mật khẩu & tai nghe kiểm qua `KeyDescriptionsTest`, `KeyboardViewAccessibilityTest`, `ProjectBImeServiceLayoutTest`. |
| 13 | Các màn hình con khác (Kiểu gõ, Gợi ý, Gõ tắt, Bộ nhớ tạm, Quyền riêng tư, Giới thiệu) | Đạt | Mở và kiểm `InputMethodScreen`, `ShortcutScreen`, `ClipboardScreen`, `PrivacyScreen` (cùng hộp xác nhận), `AboutScreen` (phiên bản `0.1.0` + đủ NOTICE và Apache 2.0). |
| 14 | Đổi cài đặt trong app tác dụng ngay khi bàn phím đang mở | Đạt | Đổi hàng số/một tay/cỡ phím cập nhật qua Flow ngay trên trang Cài đặt và bàn phím. |
| 15 | Nút ⚙ trên thanh công cụ mở app Cài đặt | Đạt | Bấm ⚙ ở `Gõ thử` mở về trang Cài đặt (`after_gear.xml`). |
| 16 | Xoay màn hình ở màn hình con giữ nguyên chỗ và chữ đang gõ | Đạt | Xoay ngang ở `Gõ tắt` vẫn ở `Gõ tắt` và giữ nguyên chữ `"testrot"` (`sc_rot2.xml`). |
| 17 | Direct Boot (trước khi mở khoá màn hình) | Kiểm qua thiết kế & test | AVD không đặt PIN khoá màn hình để thử màn hình khoá trước mở khoá; cài đặt mới lưu cùng DataStore `createDeviceProtectedStorageContext()` trong `SettingsRepository.get`, có test đọc/ghi trong `SettingsRepositoryTest`. |
