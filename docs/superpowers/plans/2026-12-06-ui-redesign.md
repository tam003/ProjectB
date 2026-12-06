# Kế hoạch triển khai: Thiết kế lại giao diện `:app` & `:keyboard` + bộ icon SVG

**Spec:** `docs/superpowers/specs/2026-12-06-ui-redesign-design.md`  
**Nhánh:** `feat/ui-redesign-svg-icons`  
**Môi trường:** Windows PowerShell 5.1, luôn đặt `$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.10"` trước khi chạy `.\gradlew.bat`.

---

## Task 1 — Bộ icon SVG Vector Drawable dùng chung (`:keyboard`) và riêng (`:app`)
- **Files:**
  - Tạo 42 file XML `24×24dp` (`strokeWidth="1.65"`, `round` cap/join) tại `android/keyboard/src/main/res/drawable/ic_kb_*.xml`.
  - Tạo `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/VectorIcons.kt` (helper `loadTinted`, `setCenteredIcon`, `setStartIcon`, `contrastOn`).
  - Thay thế các drawable cũ trong `android/app/src/main/res/drawable/` bằng bộ `24×24dp` đồng nhất (`ic_keyboard`, `ic_layout`, `ic_keys`, `ic_sound`, `ic_translate`, `ic_sparkles`, `ic_zap`, `ic_store`, `ic_sticker`, `ic_storage`, `ic_shield`, `ic_info`, `ic_add`, `ic_more_vert`, `ic_chevron_right`, `ic_arrow_back`, `ic_circle_outline`) và xoá file Material Symbols cũ + `android/app/src/main/assets/licenses/material-symbols-LICENSE.txt`.
  - Cập nhật `android/app/src/main/kotlin/vn/projectb/app/AppIcons.kt` (trỏ 100% tới `painterResource(...)` — dùng chung `KeyboardR.drawable.ic_kb_*` và `R.drawable.ic_*`).
  - Thêm test `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/VectorIconsTest.kt` xác minh mọi drawable nạp thành công trong Robolectric.
- **Commit:** `feat(ui): add unified 24dp SVG vector drawable catalog`

## Task 2 — Nâng cấp `BuiltInThemes` (`:core:data`) & toàn bộ View IME (`:keyboard`)
- **Files:**
  - `android/core/data/src/main/kotlin/vn/projectb/data/BuiltInThemes.kt` (`LIGHT_SPEC`, `DARK_SPEC` nền trung tính `#FFF1F2F5` / `#FF0C0D10`, `accent` `#FF0B7A64` / `#FF2DD4A8`, `cornerRadiusDp = 6`, `borderEnabled = true`).
  - `android/core/data/src/test/kotlin/vn/projectb/data/BuiltInThemesTest.kt` (cập nhật assertion màu mới).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/theme/ThemeCardDrawable.kt` (`cardRadius = 6f * density`).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt` (cache vector drawables trong `setTheme()`, tô phím `ENTER` bằng `theme.accent` kèm màu tương phản tự động cho `ENTER`/`SHIFT`/`SELECT`, vẽ SVG cho tất cả phím chức năng & mũi tên & `HOME`/`END`, giữ nguyên `labels` cho TalkBack).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarView.kt` (icon SVG cached, `activeButton` đổi màu `theme.accent` không kẻ gạch, highlight nhấn bo `6dp`).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/ToolbarToggleView.kt` (icon SVG `ic_kb_grid` / `ic_kb_chevron_left`, cập nhật `ProjectBImeServicePanelsTest.kt`).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/SuggestionStripView.kt` (bỏ divider dọc, highlight nhấn bo `6dp`, từ chính ở giữa màu `theme.accent`).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiTabsView.kt` (icon SVG cho 11 tab, bỏ đường kẻ gạch chân, active chỉ đổi màu `theme.accent`).
  - `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EmojiPanelView.kt`, `EmojiSearchBar.kt`, `MediaSearchBar.kt`, `ClipboardPanelView.kt`, `StickerPanelView.kt`, `ThemePanelView.kt` (thay toàn bộ `🔍`/`✕`/`⌫`/`⚠`/`☁`/`★`/`📌`/`🗑`/`✓` bằng vector drawable, nút bo `6dp` có khoảng đệm, tab bỏ gạch chân).
  - Cập nhật `StickerPanelViewTest.kt` (và các test `:keyboard` liên quan nếu assert text glyph cũ).
- **Verify:** `.\gradlew.bat :core:data:testDebugUnitTest :keyboard:testDebugUnitTest`
- **Commit:** `feat(keyboard): redesign IME views with SVG icons and crisp 6dp default themes`

## Task 3 — Hệ thống theme `:app`, Fluent 2 Switch, Ultra-Slim Slider & component dùng chung
- **Files:**
  - Tạo `android/app/src/main/kotlin/vn/projectb/app/ProjectBTheme.kt` (trắng thuần `#FFFFFF` / carbon `#0B0C0E`, Jade accent, `SettingsGroup` surface `#F6F7F9` / `#13151A`, `Shapes` `6dp`, `Be Vietnam Pro` + `JetBrains Mono`).
  - Tạo `android/app/src/main/kotlin/vn/projectb/app/ProjectBControls.kt` (`ProjectBSwitch` Fluent 2, `ProjectBSlider` Ultra-Slim, `CleanTabBar` không kẻ gạch, `CleanChip` bo `6dp`, `SettingsGroup` không divider, `LocalSurfaceColor`).
  - Cập nhật `android/app/src/main/kotlin/vn/projectb/app/SettingsComponents.kt`, `MainActivity.kt`, `ProjectBApp.kt` (`BottomTabs` không kẻ gạch, không pill).
  - Cập nhật `android/app/build.gradle.kts` (gỡ `androidx.compose.material.icons.core` sau Task 4 khi hết `Icons.*`).
- **Commit:** `feat(app): add ProjectBTheme, Fluent 2 switch, ultra-slim slider, and clean tabs`

## Task 4 — Thiết kế lại toàn bộ màn hình `:app` & bỏ sạch `Icons.*` / divider thừa
- **Files:**
  - Nhóm A (Cài đặt & màn hình con): `HomeScreen.kt`, `LayoutScreen.kt`, `KeysScreen.kt`, `FeedbackScreen.kt`, `InputMethodScreen.kt`, `SuggestionsScreen.kt`, `ShortcutScreen.kt`, `ClipboardScreen.kt`, `PrivacyScreen.kt`, `AboutScreen.kt`, `TryScreen.kt`, `StorageScreen.kt`.
  - Nhóm B (Chủ đề, Cửa hàng, Kho Sticker & Dialog): `ThemesScreen.kt`, `ThemeEditorScreen.kt`, `StoreScreen.kt`, `StickerScreen.kt`, `ColorPickerDialog.kt`, `ImageCropDialog.kt`, `MediaPreviewView.kt`, `android/app/build.gradle.kts`.
  - Đảm bảo 0 import `androidx.compose.material.icons.*`, 0 `HorizontalDivider` giữa các hàng trong `SettingsGroup`, mọi `AlertDialog` có `OutlinedTextField` giữ `usePlatformDefaultWidth = false` + `widthIn(max = 420.dp)`.
  - Thêm / cập nhật test kiểm tra `ProjectBControlsTest.kt` và chạy toàn bộ `:app:testDebugUnitTest`.
- **Commit:** `feat(app): redesign all screens with 6dp tinted groups, no row dividers, and SVG icons`

## Task 5 — Review toàn nhánh, sửa tồn đọng & verify Debug/Release + APK
- Kiểm tra chéo (grep kiểm chứng 0 `Icons.*`, 0 emoji/Unicode UI glyph sót, 0 cấp phát Drawable trong `onDraw`, tương phản màu WCAG AA, Direct Boot an toàn).
- Chạy `code-reviewer` subagent (nếu cần) kiểm tra toàn bộ diff `feat/m6-sticker-store..HEAD`.
- Chạy full verification:
  `.\gradlew.bat :core:vietnamese:test :core:suggest:test :core:network:test :core:data:testDebugUnitTest :core:data:testReleaseUnitTest :keyboard:testDebugUnitTest :keyboard:testReleaseUnitTest :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintVitalRelease :app:assembleDebug :app:assembleRelease`
- Báo cáo file APK, test counts, diff summary và link file.
