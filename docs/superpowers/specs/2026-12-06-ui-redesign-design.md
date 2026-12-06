# Thiết kế lại giao diện `:app` & `:keyboard` và bộ icon SVG (Architectural Clean)

**Ngày:** 2026-12-06  
**Nhánh:** `feat/ui-redesign-svg-icons` (tách từ `feat/m6-sticker-store` @ `1ab7377`)  
**Phạm vi:** Module ứng dụng cài đặt (`:app`), module bàn phím IME (`:keyboard`), và 2 chủ đề mặc định `LIGHT_SPEC` / `DARK_SPEC` (`:core:data`). Không chạm `tam003` hay logic nghiệp vụ gõ/lưu trữ/tải gói.

---

## 1. Quyết định thiết kế đã chốt

1. **Ngôn ngữ thị giác:** Architectural Clean (tối giản hiện đại, thoáng mắt, không dùng giao diện tím Material 3 mặc định).
2. **Nền & phân nhóm:**
   - **Sáng:** nền chính **trắng thuần** `#FFFFFF`, nhóm nền nhẹ `#F6F7F9`, chip/nút phụ `#F1F3F6`, chữ chính `#111318`, chữ phụ `#68707E`, biểu tượng mũi tên/mờ `#A8B0BC`, viền tinh tế `#DCE0E6` (chỉ dùng cho input/nút viền/phím).
   - **Tối:** nền chính carbon trung tính `#0B0C0E`, nhóm nền nhẹ `#13151A`, chip/nút phụ `#191C23`, chữ chính `#F3F4F6`, chữ phụ `#8B92A0`, biểu tượng mờ `#535A67`, viền tinh tế `#252A34`.
   - **Không dùng divider kẻ dòng giữa các mục:** các mục cùng nhóm đặt trong `SettingsGroup` (`#F6F7F9` / `#13151A`, bo góc `6dp`, đệm ngang `16dp` so với mép màn hình, **0 đường kẻ ngang bên trong**), tách nhóm bằng khoảng trắng và tiêu đề nhóm nhỏ gọn.
3. **Màu nhấn (WCAG AA >= 4.5:1):**
   - Sáng: `primary = #0B7A64` (Ngọc lục bảo, độ tương phản ~`5.27:1` trên `#FFFFFF`), `onPrimary = #FFFFFF`, `primaryContainer = #E6F4F0`, `onPrimaryContainer = #074D3F`.
   - Tối: `primary = #2DD4A8` (độ tương phản `> 11:1` trên `#0B0C0E`), `onPrimary = #041E18`, `primaryContainer = #112F27`, `onPrimaryContainer = #A7F3DC`.
   - Lỗi: Sáng `#C62828` / Tối `#F87171`.
4. **Độ bo góc (`6dp`):** đồng bộ cho `SettingsGroup`, thẻ chủ đề/cửa hàng/sticker, nút bấm, chip lọc, ô nhập, hộp thoại (`AlertDialog`), nút xem trước phím và phím mặc định `LIGHT_SPEC` / `DARK_SPEC`.
5. **Tab (bỏ toàn bộ đường kẻ):** thanh điều hướng đáy (`BottomTabs`), tab trong `StoreScreen`, `ThemeEditorScreen`, `StickerScreen`, `EmojiTabsView`, `StickerPanelView` và `ToolbarView` **không vẽ gạch chân / gạch trên / viên thuốc bao quanh** — trạng thái active chỉ **đổi màu sang `primary`** và tăng độ đậm chữ/nét icon.
6. **Switch kiểu Fluent 2 (`ProjectBSwitch`):**
   - Kích thước `42×22dp` hình capsule mượt (chừa riêng cho control gạt).
   - **Tắt (OFF):** nền trong suốt, viền `1.5dp` trung tính (`#7C8494` sáng / `#6D7482` tối), chấm tròn `11dp` màu trung tính.
   - **Bật (ON):** nền đặc `primary`, chấm tròn `14dp` màu `onPrimary`.
   - Animation spring mượt cho vị trí & kích thước chấm; giữ nguyên `toggleable(role = Role.Switch)` trên hàng `SettingSwitch` để tương thích TalkBack & Compose tests.
7. **Slider kiểu Ultra-Slim (`ProjectBSlider`):**
   - Track mỏng `2.5dp` bo tròn, phần đã kéo màu `primary`, phần chưa kéo màu trung tính nhẹ (`#E2E5EB` sáng / `#272B35` tối).
   - Thumb tròn `12dp` màu `primary` kèm vòng viền tách nền `3dp` đồng màu mặt chứa (tự chọn màu `SettingsGroup` hoặc `background`).
   - Bọc trên nền Compose `Slider` (dùng `track` & `thumb` slot của Material 3 1.3) để giữ 100% cử chỉ kéo, `steps`, `onValueChangeFinished`, semantics và Robolectric tests.
8. **Typography (`Be Vietnam Pro` + `JetBrains Mono`):**
   - Tái sử dụng trực tiếp hai font SIL OFL 1.1 đã đóng gói trong `:keyboard/src/main/assets/fonts/` (`BeVietnamPro-Medium.ttf`, `JetBrainsMono-Medium.ttf`) qua `Font(assetManager, ...)` có fallback an toàn sang `FontFamily.SansSerif` / `FontFamily.Monospace` (hỗ trợ cả Robolectric).
   - Dùng `JetBrains Mono` cho số liệu (`100%`, `14 ms`, `18.4 MB`, mã màu hex).

---

## 2. Bộ icon SVG (`Android Vector Drawable` 24×24dp)

- Toàn bộ icon được viết gốc dưới dạng vector XML `24dp × 24dp`, `viewportWidth="24"`, `viewportHeight="24"`, nét mảnh đồng nhất `strokeWidth="1.65"`, `strokeLineCap="round"`, `strokeLineJoin="round"`, màu `#FF000000` (tô màu động bằng `tint`).
- **Không phụ thuộc `material-icons-core` / `material-icons-extended`**, thay sạch toàn bộ `Icons.*` ở `:app` và toàn bộ emoji / ký tự Unicode UI ở `:keyboard` và `:app`.
- **Dùng chung (`android/keyboard/src/main/res/drawable/`):** `:app` phụ thuộc `:keyboard` nên dùng chung không trùng lặp:
  - Thanh công cụ & thanh trên: `ic_kb_smile`, `ic_kb_clipboard`, `ic_kb_gif`, `ic_kb_palette`, `ic_kb_cursor_edit`, `ic_kb_one_handed`, `ic_kb_settings`, `ic_kb_grid`, `ic_kb_chevron_left`.
  - Phím chức năng & điều hướng: `ic_kb_shift`, `ic_kb_shift_filled`, `ic_kb_caps_lock`, `ic_kb_backspace`, `ic_kb_enter`, `ic_kb_globe`, `ic_kb_arrow_left`, `ic_kb_arrow_right`, `ic_kb_arrow_up`, `ic_kb_arrow_down`, `ic_kb_line_start`, `ic_kb_line_end`, `ic_kb_swap_horiz`, `ic_kb_expand`.
  - 9 nhóm Emoji + Gần đây + Mặt chữ: `ic_kb_clock`, `ic_kb_hand`, `ic_kb_leaf`, `ic_kb_coffee`, `ic_kb_car`, `ic_kb_trophy`, `ic_kb_bulb`, `ic_kb_hash`, `ic_kb_flag`, `ic_kb_kaomoji` (cùng `ic_kb_smile`).
  - Tiện ích / huy hiệu chung: `ic_kb_search`, `ic_kb_close`, `ic_kb_check`, `ic_kb_cloud`, `ic_kb_star_filled`, `ic_kb_star_outline`, `ic_kb_warning`, `ic_kb_pin`, `ic_kb_trash`.
- **Riêng `:app` (`android/app/src/main/res/drawable/`):**
  - `ic_keyboard`, `ic_layout`, `ic_keys`, `ic_sound`, `ic_translate`, `ic_sparkles`, `ic_zap`, `ic_store`, `ic_sticker`, `ic_storage`, `ic_shield`, `ic_info`, `ic_add`, `ic_more_vert`, `ic_chevron_right`, `ic_arrow_back`, `ic_circle_outline`.
  - Gỡ bỏ 10 file Material Symbols 960×960 cũ và `assets/licenses/material-symbols-LICENSE.txt` cùng dòng ghi nguồn tương ứng trong `AboutScreen.kt`.

---

## 3. Thiết kế chi tiết `:keyboard` & `:core:data`

- **`BuiltInThemes.kt` (`LIGHT_SPEC` / `DARK_SPEC`):**
  - `LIGHT_SPEC`: nền `#FFF1F2F5`, thanh trên `#FFF8F9FA`, phím chữ `#FFFFFFFF`, phím chức năng `#FFE4E7EC`, nhấn `#FFD3D8E0`, màu nhấn `#FF0B7A64`, `cornerRadiusDp = 6`, `borderEnabled = true`, `borderColor = "#FFD8DCE3"`, `borderWidthDp = 1.0f`, `shadowEnabled = false`, chữ `#FF111318`, hint `#FF68707E`.
  - `DARK_SPEC`: nền `#FF0C0D10`, thanh trên `#FF101216`, phím chữ `#FF191C23`, phím chức năng `#FF13151B`, nhấn `#FF2B303B`, màu nhấn `#FF2DD4A8`, `cornerRadiusDp = 6`, `borderEnabled = true`, `borderColor = "#FF262B35"`, `borderWidthDp = 1.0f`, `shadowEnabled = false`, chữ `#FFF3F4F6`, chữ chức năng `#FFE2E5EB`, hint `#FF8B92A0`.
- **`VectorIcons.kt` (`vn.projectb.keyboard.view`):** helper nạp + `mutate()` + tint `Drawable` và gán compound/centered drawable; các view Canvas (`KeyboardView`, `ToolbarView`, `EmojiTabsView`) **cache toàn bộ `Drawable` đã tint trong `setTheme()`**, tuyệt đối **không cấp phát trong `onDraw()`**.
- **`KeyboardView.kt`:**
  - Phím `ENTER` tô màu `theme.accent` (đồng bộ với `ThemeCardDrawable`); màu chữ/icon trên `accent` tự chọn trắng `#FFFFFFFF` hoặc tối `#FF0B0C0E` theo `ThemeColor.isDark(theme.accent)` để luôn rõ trên cả 10 theme sẵn có & Material You.
  - Phím `SHIFT` khi `ONCE`/`LOCKED` và `SELECT` khi `selecting` cũng tự chọn màu tương phản trên `theme.accent`.
  - Vẽ icon SVG vector cho `SHIFT` (`OFF` / `ONCE` / `LOCKED` với thanh khoá tích hợp trong `ic_kb_caps_lock`), `BACKSPACE`, `ENTER` (khi `enterLabel == "↵"`, giữ text khi là `"Tìm"`/`"Gửi"`/`"Xong"`...), `LANGUAGE`, `LEFT`/`RIGHT`/`UP`/`DOWN`, `HOME` (icon + `"Đầu dòng"`), `END` (`"Cuối dòng"` + icon), `ONE_HANDED_SWITCH`, `ONE_HANDED_EXIT`.
  - Giữ nguyên map `labels[key.spec]` phục vụ `KeyDescriptions.describe(...)` và TalkBack.
- **`ToolbarView.kt`:** thay `emoji`/`"GIF"` bằng `resId` vectorDrawable tint `theme.topBarText` (active nhấn `theme.accent` nếu có hỗ trợ `activeButton`), highlight khi nhấn bo `6dp` thay cho `drawRect` vuông sát mép.
- **`ToolbarToggleView.kt`:** dùng icon SVG `ic_kb_grid` / `ic_kb_chevron_left` tint `theme.topBarText` (giữ kế thừa hoặc API `contentDescription` / `mode` rõ ràng; cập nhật `ProjectBImeServicePanelsTest`).
- **`SuggestionStripView.kt`:** bỏ 2 vạch divider dọc rườm rà; gợi ý chính ở giữa tô màu `theme.accent` đậm nhẹ; highlight nhấn bo `6dp`.
- **`EmojiTabsView.kt`:** thay toàn bộ emoji màu (`🕘😀👋...`) và `":-)"` bằng icon SVG đơn sắc; **bỏ gạch chân 2dp**, tab đang chọn đổi sang `theme.accent` (alpha 255), tab khác `theme.text` (alpha 140).
- **`EmojiPanelView.kt`, `EmojiSearchBar.kt`, `MediaSearchBar.kt`, `ClipboardPanelView.kt`, `StickerPanelView.kt`, `ThemePanelView.kt`:**
  - Nút thanh đáy & tìm kiếm bo `6dp`, chừa khe `6dp` thoáng thay vì các ô chữ nhật dính liền; dùng `ic_kb_search`, `ic_kb_close`, `ic_kb_backspace`, `ic_kb_check`, `ic_kb_cloud`, `ic_kb_star_filled`, `ic_kb_warning`, `ic_kb_pin`, `ic_kb_trash`.
  - Tab trong `StickerPanelView`: **bỏ đường kẻ gạch chân / nền nặng**, chỉ đổi màu `theme.accent` + đậm chữ khi chọn.
  - `ThemeCardDrawable.kt`: `cardRadius = 6f * density`.

---

## 4. Thiết kế chi tiết `:app`

- **`ProjectBTheme.kt` (mới):** định nghĩa `ProjectBColorScheme` (Light `#FFFFFF` + `#F6F7F9`, Dark `#0B0C0E` + `#13151A`, accent Jade), `ProjectBExtendedColors` (`CompositionLocal` chứa `groupSurface`, `chipSurface`, `subtleBorder`, `faintIcon`, `switchOffBorder`, `switchOffThumb`, `sliderTrackOff`), `ProjectBShapes` (`extraSmall = 4.dp`, `small = 6.dp`, `medium = 6.dp`, `large = 6.dp`), và `ProjectBTypography` (`Be Vietnam Pro` + `monoTextStyle` `JetBrains Mono`).
- **`ProjectBControls.kt` (mới):**
  - `ProjectBSwitch` (Fluent 2)
  - `ProjectBSlider` (Ultra-Slim, kèm `thumbHaloColor` mặc định theo `LocalSurfaceColor`)
  - `CleanTabBar` (hàng tab ngang **không đường kẻ**, chỉ đổi màu `primary` + `FontWeight.SemiBold` khi chọn)
  - `CleanChip` (chip chọn bo `6dp`, nền nhẹ `#F1F3F6` / `#191C23`, active đổi màu chữ + viền/nền `primaryContainer` tinh tế)
  - `SettingsGroup` (khối nền nhẹ bo `6dp`, margin ngang `16dp`, padding dọc `4dp`, **không divider bên trong**, cung cấp `LocalSurfaceColor = groupSurface` cho halo của `ProjectBSlider`!)
- **`SettingsComponents.kt`:** nâng cấp `SubScreen` (TopAppBar nền đồng nhất `background` phẳng không bóng/divider, nút back `AppIcons.arrowBack`), `SectionHeader` (nhỏ gọn `12sp SemiBold` màu `onSurfaceVariant`, không tím), `SettingsRow` (icon `20dp` mảnh + tiêu đề + mô tả/giá trị + `AppIcons.chevronRight` mờ), `SettingSwitch` (dùng `ProjectBSwitch`), `SliderRow` (dùng `ProjectBSlider` + valueText monospace màu `primary`), `SetupBanner` (khối bo `6dp` nền `primaryContainer` gọn gàng).
- **`ProjectBApp.kt`:** thay Material `NavigationBar` bằng `BottomTabs` tuỳ chỉnh nền đồng nhất `background`, **không pill, không đường kẻ active** — chỉ đổi màu icon + nhãn sang `primary` (`SemiBold`). Giữ đúng nhãn `"Cửa hàng"`, `"Chủ đề"`, `"Cài đặt"` và hành vi `popUpTo` / `launchSingleTop`.
- **Toàn bộ màn hình `:app`:**
  - `HomeScreen`: header lớn `"Cài đặt"` + chỉ báo trạng thái IME gọn + nút chip `"Gõ thử"` bo `6dp`; 5 nhóm bọc `SettingsGroup` (`Bàn phím`, `Kiểu gõ`, `Tiện ích`, `Quyền riêng tư`, `Khác`), giữ nguyên mọi text & `contentDescription` đã được test kiểm tra.
  - `LayoutScreen`, `KeysScreen`, `FeedbackScreen`, `InputMethodScreen`, `SuggestionsScreen`, `ShortcutScreen`, `ClipboardScreen`, `PrivacyScreen`, `AboutScreen`, `TryScreen`, `StorageScreen`: bọc các mục trong `SettingsGroup`, thay `FilterChip`/`HorizontalDivider` rườm rà bằng `CleanChip` và khoảng thở, bo `6dp`.
  - `ThemesScreen`, `StoreScreen`, `StickerScreen`, `ThemeEditorScreen`, `ColorPickerDialog`, `ImageCropDialog`, `MediaPreviewView`:
    - Bo `6dp` toàn bộ thẻ, nút, FAB, ô tìm kiếm, hộp thoại (giữ `DialogProperties(usePlatformDefaultWidth = false)` + `Modifier.widthIn(max = 420.dp)` cho mọi `AlertDialog` có `OutlinedTextField`).
    - Thay `PrimaryTabRow` / `TabRow` bằng `CleanTabBar` (không đường kẻ).
    - Thay toàn bộ `Icons.*` và ký tự Unicode badge (`☁`, `★`, `☆`, `⚠`, `↑`, `↓`, `←`, `→`, `✓`, `○`) bằng `Icon(AppIcons.*)` (giữ `contentDescription` tiếng Việt rõ ràng).

---

## 5. Khả năng tương thích & kiểm thử

- Bảo toàn toàn bộ chuỗi tiếng Việt và `contentDescription` quan trọng trong `ProjectBAppTest`, `ThemesScreenTest`, `VaultScreenTest`, `StoreScreenTest`, `StorageScreenTest`.
- Cập nhật có chủ đích các test kiểm tra trực tiếp giá trị cũ:
  - `BuiltInThemesTest`: cập nhật hex nền `LIGHT_SPEC` (`#FFF1F2F5`) và `DARK_SPEC` (`#FF0C0D10`).
  - `ProjectBImeServicePanelsTest`: kiểm tra `ToolbarToggleView` bằng `contentDescription` / icon resource thay vì `toggle.text == "▦"`.
  - `StickerPanelViewTest`: kiểm tra lỗi / huy hiệu bằng `visibility` + `contentDescription` / drawable thay vì `errorView.text == "⚠"`.
  - Thêm test đơn vị mới xác minh toàn bộ drawable vector nạp được không lỗi, `ProjectBSwitch` / `ProjectBSlider` / `CleanTabBar` hoạt động đúng semantics, và độ tương phản `LIGHT_SPEC` / `DARK_SPEC` đạt `>= 4.5:1`.
- Xác minh cuối cùng trên Windows với `JAVA_HOME = C:\Program Files\Java\jdk-21.0.10`:
  - Toàn bộ unit tests Debug & Release (`:core:vietnamese`, `:core:suggest`, `:core:network`, `:core:data`, `:keyboard`, `:app`)
  - `lintVitalRelease`
  - `assembleDebug` & `assembleRelease`
