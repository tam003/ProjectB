# M4a — Chủ đề có sẵn, lõi theme, `.kbtheme` và trình tạo theme: Thiết kế

- Ngày: 2026-12-04
- Trạng thái: đã hoàn tất mã và kiểm thử tự động trên nhánh `feat/m4a-themes` (chờ kiểm thử tay trên emulator/máy thật)
- Thuộc: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (spec tổng), phần đầu của mốc M4 (M4 tách thành M4a: chủ đề & trình tạo theme, M4b: hiệu ứng khi gõ, nền động & âm thanh)
- Phạm vi: dữ liệu (`:core:data`), bàn phím (`:keyboard`), app cài đặt (`:app`)

## 1. Mục đích

M1–M3 và M6a đã hoàn chỉnh phần gõ, bố cục, cài đặt và gửi sticker/GIF, nhưng giao diện bàn phím mới chỉ có đúng hai bảng màu cứng Sáng/Tối (`KeyboardPalette`), đọc một lần lúc tạo view (thậm chí không tự đổi khi người dùng bật/tắt Dark Mode giữa chừng), nút **🎨** trên thanh công cụ đang mờ và tab **Chủ đề** trong app vẫn đang ẩn (`SHOW_THEME_TAB = false`).

M4a xây trọn nền tảng chủ đề: chủ đề có sẵn (kể cả Material You trên Android 12+), ghép cặp Sáng/Tối theo máy, bảng chọn nhanh chủ đề ngay trên bàn phím, font chữ mở hỗ trợ tiếng Việt, trình tạo/sửa theme có xem trước trực tiếp (cắt ảnh nền, làm mờ, chỉnh màu/bo góc/viền/bóng), và định dạng gói `.kbtheme` dùng chung cho xuất/nhập chia sẻ lẫn server ở M5.

M4a xong khi người dùng đổi được chủ đề ngay từ bảng 🎨 hoặc tab **Chủ đề**, tạo được theme ảnh nền có cắt ảnh/làm mờ/chỉnh màu/font và thấy bàn phím thật đổi tức thì, xuất ra file `.kbtheme`, xoá theme đó đi rồi nhập lại file `.kbtheme` và nhận đúng giao diện ban đầu.

## 2. Mục tiêu, không làm, không được xảy ra

**Mục tiêu**

1. Mô hình `ThemeSpec` và định dạng gói `.kbtheme` (`formatVersion = 1`) chuẩn hoá, xuất và nhập được trên máy, tương thích cho M4b (hiệu ứng/âm thanh) và M5 (server).
2. 10 chủ đề có sẵn: 2 chủ đề tự thích nghi theo hệ thống (`Mặc định`, `Material You` trên Android 12+) và 8 chủ đề màu/gradient cố định.
3. Chọn chủ đề bằng cách chạm để áp ngay, kèm công tắc **Ghép cặp Sáng / Tối riêng** để ghép hai chủ đề bất kỳ cho ban ngày và ban đêm.
4. Đóng gói 4 bộ font giấy phép mở (SIL OFL 1.1) hỗ trợ đầy đủ dấu tiếng Việt cùng font mặc định hệ thống.
5. Vẽ bàn phím và toàn bộ 10 view/bảng liên quan theo theme động (nền màu/gradient/ảnh liền mạch, làm mờ, phủ tối, độ mờ đục phím, bo góc, viền, bóng, font), tự cập nhật khi đổi theme hoặc đổi Dark Mode hệ thống.
6. Nút **🎨** trên thanh công cụ mở bảng chọn nhanh chủ đề (`Panel.THEME`) ngay trên bàn phím.
7. Bật tab **Chủ đề** trong app cài đặt và xây **Trình tạo / sửa theme** với khung xem trước `KeyboardView` ghim ở đầu màn hình, bước cắt ảnh pan/zoom, và bộ chọn màu Swatch + HSV + `#RRGGBB`.

**Không làm ở M4a** (để M4b hoặc M5/M6)

| Hạng mục | Lý do, mốc |
|---|---|
| Hiệu ứng khi gõ (popup phím nảy khi bấm, gợn sóng, hạt bay sao/tim/tuyết, phím sáng, viền RGB) | M4b — tách phần hoạt ảnh chạy liên tục khỏi nền tảng theme tĩnh. |
| Nền động (GIF/WebP động làm nền bàn phím) | M4b — cần vòng đời phát/dừng nền động và cảnh báo tốn pin. |
| Âm thanh khi gõ (bộ âm hệ thống/CC0, âm lượng trong `FeedbackScreen`) | M4b — làm cùng lớp phản hồi động. |
| Cửa hàng tải theme từ server | M5/M6 — M4a chốt định dạng `.kbtheme` và móng bảng `custom_theme` để M5/M6 nối thẳng. |
| Nhập font `.ttf`/`.otf` tuỳ ý từ máy người dùng | Bản đầu dùng các bộ font mở đóng gói sẵn có đủ dấu tiếng Việt. |
| Chỉnh giao diện (màu/ảnh) riêng cho từng phím đơn lẻ | Ngoài phạm vi; chỉ chỉnh theo nhóm phím chữ và phím chức năng. |

**Không được xảy ra** (dù chạy được vẫn là hỏng)

- Bàn phím sập, treo hoặc chớp đen khi chọn ảnh nền lớn, khi file ảnh/JSON bị hỏng hoặc bị xoá ngoài ý muốn.
- Giải mã hoặc làm mờ ảnh nền trên luồng chính gây giật khung hình bàn phím.
- Nhập file `.kbtheme` ác ý (Zip Slip `../`, zip bomb giải nén hàng trăm MB, file giả đuôi `.kbtheme`) ghi đè file ngoài `filesDir/themes/` hoặc làm đầy bộ nhớ.
- Xin quyền đọc/ghi bộ nhớ (`READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`...). Ảnh lấy qua Photo Picker; `.kbtheme` lấy/lưu qua SAF (`OpenDocument` / `CreateDocument`).
- Lộ ảnh nền cá nhân hoặc làm sập bàn phím lúc Direct Boot (máy chưa mở khoá).
- Rò `ProjectBImeService` sau `onDestroy` (test `destroyedServiceIsNotKeptAlive` phải luôn đạt) hoặc tăng tiêu thụ RAM không giải phóng khi ẩn bàn phím.
- Thêm thư viện Gradle mới ngoài các thư viện dự án đã khai báo, hoặc dùng tài nguyên/mã của Laban Key.

## 3. Mô hình chủ đề, `.kbtheme` và lưu trữ (`:core:data`)

### 3.1 `ThemeSpec` và định dạng `.kbtheme`

`ThemeSpec` đặt trong `:core:data`, dùng `kotlinx.serialization` (thư viện đã có sẵn trong `libs.versions.toml`, chỉ cần bật plugin/phụ thuộc ở `:core:data/build.gradle.kts`) với cấu hình `Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }`.

`theme.json` nằm ngay gốc file `.kbtheme` (ZIP UTF-8) và khớp 1-1 với `ThemeSpec`:

| Nhóm | Trường | Kiểu & miền hợp lệ | Mặc định |
|---|---|---|---|
| Gốc | `formatVersion` | `Int`, phải bằng `1` | `1` |
| | `name` | `String`, cắt trắng hai đầu, tối đa 40 ký tự | `"Chủ đề mới"` |
| | `isDark` | `Boolean` | `false` |
| `background` | `type` | `SOLID` \| `GRADIENT` \| `IMAGE` | `SOLID` |
| | `color` | chuỗi hex `#AARRGGBB` hoặc `#RRGGBB` (nền chính / dự phòng) | `"#FFE8EAED"` |
| | `gradientEnd` | chuỗi hex (dùng khi `GRADIENT`) | `"#FFD2D6DC"` |
| | `gradientAngle` | `Int` trong `{0, 45, 90, 135, 180, 270}` | `135` |
| | `imageFile` | `String?`, đúng 1 đoạn tên file (không `/` hay `..`), vd. `"background.webp"` | `null` |
| | `blurRadius` | `Int`, kẹp `0..25` | `0` |
| | `dimAlpha` | `Int`, kẹp `0..80` (% lớp phủ tối lên ảnh nền) | `25` |
| `key` | `fillColor` | chuỗi hex `#AARRGGBB` hoặc `#RRGGBB` (phím chữ, phím cách; kênh alpha lấy từ `opacity`) | `"#FFFFFFFF"` |
| | `functionFillColor` | chuỗi hex `#AARRGGBB` hoặc `#RRGGBB` (Shift, Xoá, ?123, Enter...; kênh alpha lấy từ `opacity`) | `"#FFC7CBD1"` |
| | `pressedColor` | chuỗi hex `#AARRGGBB` hoặc `#RRGGBB` | `"#FFB0B5BC"` |
| | `accentColor` | chuỗi hex `#AARRGGBB` hoặc `#RRGGBB` (Shift bật, Chọn, gạch CapsLock) | `"#FF8AB4F8"` |
| | `opacity` | `Int`, kẹp `0..100` (%) | `100` |
| | `cornerRadiusDp` | `Int`, kẹp `0..16` (dp) | `6` |
| | `borderEnabled` | `Boolean` | `false` |
| | `borderColor` | chuỗi hex `#AARRGGBB` / `#RRGGBB` | `"#40000000"` |
| | `borderWidthDp` | `Float`, kẹp `0.5f..2.0f` (dp) | `1.0f` |
| | `shadowEnabled` | `Boolean` | `true` |
| `colors` | `text` | chuỗi hex (chữ phím chính) | `"#FF202124"` |
| | `functionText` | chuỗi hex (chữ phím chức năng) | `"#FF202124"` |
| | `hint` | chuỗi hex (ký tự phụ góc phím) | `"#FF5F6368"` |
| | `divider` | chuỗi hex (vạch ngăn thanh gợi ý, bảng phụ) | `"#FFC7CBD1"` |
| | `popupBg` | chuỗi hex (nền ô bảng nhấn giữ) | `"#FFFFFFFF"` |
| | `popupText` | chuỗi hex (chữ ô bảng nhấn giữ) | `"#FF202124"` |
| | `popupAccent` | chuỗi hex (ô đang chọn trong bảng nhấn giữ) | `"#FF8AB4F8"` |
| | `topBarBg` | chuỗi hex có alpha (nền thanh gợi ý/công cụ) | `"#FFE8EAED"` |
| | `topBarText` | chuỗi hex (chữ/biểu tượng thanh trên cùng) | `"#FF202124"` |
| `font` | `font` | `String` (mã font đóng gói; mã lạ lùi về `"system"`) | `"system"` |

- **Khả năng mở rộng cho M4b và M5:** nhờ `ignoreUnknownKeys = true`, M4b có thể thêm trường tuỳ chọn `effect` và `soundPack` mà không tăng `formatVersion`, còn phiên bản cũ hơn vẫn đọc được bình thường.
- **Chuẩn hoá khi đọc (`sanitized()`):** mọi giá trị số ngoài khoảng được kẹp về miền hợp lệ; chuỗi màu sai cú pháp lùi về mặc định theo `isDark`; `type == IMAGE` mà thiếu `imageFile` thì lùi về `SOLID`.
- **Kiểm tra an toàn khi nhập `.kbtheme` (`KbThemeArchive`):**
  - Chặn `formatVersion <= 0` hoặc `formatVersion > 1` (trả lỗi *"Phiên bản chủ đề không được hỗ trợ"*).
  - Tối đa **10 entry** trong zip; từ chối mọi tên entry chứa `..`, `\`, hoặc bắt đầu bằng `/`.
  - Đếm byte thực tế khi giải nén (không tin `ZipEntry.size`): `theme.json` tối đa **64 KB**, file ảnh nền tối đa **4 MB**, tổng dung lượng giải nén tối đa **8 MB**.
  - Khi `background.type == IMAGE`: file `imageFile` phải tồn tại ngay gốc zip và giải mã được thành bitmap (JPG/PNG/WebP; nếu là GIF hoặc WebP động thì lấy khung hình đầu tiên làm nền tĩnh ở M4a; không giải mã được thì từ chối kèm lý do), sau đó chuẩn hoá về `background.webp` cạnh ngang tối đa **1280px**, nén WebP chất lượng 85 trước khi lưu. Khi xuất JSON, mọi màu đều ghi chuẩn dạng `#AARRGGBB`; khi đọc chấp nhận cả `#RRGGBB` (tự hiểu alpha `FF`) và `#AARRGGBB`.

### 3.2 Chủ đề có sẵn (`BuiltInThemes`)

ID có tiền tố cố định `"builtin:"`, định nghĩa bằng mã Kotlin trong `:core:data` để sẵn sàng cả lúc Direct Boot:

| ID | Tên hiển thị | Nhóm | Đặc điểm |
|---|---|---|---|
| `builtin:system` | Mặc định (theo máy) | Tự thích nghi | Dùng `Sáng` hoặc `Tối` theo `UI_MODE_NIGHT` (màu M1–M3 hiện nay). |
| `builtin:material_you` | Material You | Tự thích nghi | Chỉ hiện trên Android 12+ (API 31+). Lấy màu động hệ thống (`system_accent1_*`, `system_neutral1_*`, `system_neutral2_*`) theo sáng/tối. Trên API < 31 tự lùi về `builtin:system`. |
| `builtin:light` | Sáng | Có sẵn | Cố định tông sáng, phím trắng có bóng nhẹ. |
| `builtin:dark` | Tối | Có sẵn | Cố định tông tối xám than. |
| `builtin:amoled` | Đen tuyền | Có sẵn | Nền `#000000`, phím `#121212` có viền mảnh `#2C2C2C`, tắt bóng. |
| `builtin:ocean` | Biển xanh | Có sẵn | Gradient xanh dương dịu (`135°`), phím trắng mờ đục 22%, chữ trắng. |
| `builtin:sakura` | Hoa anh đào | Có sẵn | Nền hồng pastel dịu, phím trắng bo góc lớn (`10dp`), màu nhấn hồng đậm. |
| `builtin:forest` | Rừng chiều | Có sẵn | Nền xanh rêu trầm, phím xanh đậm hơn, chữ kem ấm. |
| `builtin:sunset` | Hoàng hôn | Có sẵn | Gradient cam–tím ấm (`45°`), phím tối mờ đục 35%, chữ trắng. |
| `builtin:retro_mono` | Cổ điển | Có sẵn | Nền giấy kem ấm, phím viền mảnh, font `jetbrains_mono`. |

### 3.3 Font chữ mở đóng gói

Đóng gói 4 file `.ttf` giấy phép **SIL OFL 1.1** hỗ trợ đầy đủ tiếng Việt trong `keyboard/src/main/assets/fonts/` kèm `NOTICE.txt` và `OFL.txt` (mỗi bộ 1 trọng lượng chính để giữ tổng dung lượng thêm vào APK ở mức ~400–600 KB):

| Mã `font` | Tên hiển thị | Tệp asset |
|---|---|---|
| `system` | Mặc định hệ thống | *(không có — dùng `Typeface.DEFAULT`)* |
| `be_vietnam` | Be Vietnam Pro | `fonts/BeVietnamPro-Medium.ttf` |
| `nunito` | Nunito | `fonts/Nunito-Medium.ttf` |
| `lora` | Lora | `fonts/Lora-Medium.ttf` |
| `jetbrains_mono` | JetBrains Mono | `fonts/JetBrainsMono-Medium.ttf` |

### 3.4 Cài đặt mới trong `KeyboardSettings` (DataStore device-protected)

| Khoá DataStore | Trường `KeyboardSettings` | Kiểu | Mặc định | Ghi chú |
|---|---|---|---|---|
| `theme_id` | `themeId` | `String` | `"builtin:system"` | Chủ đề áp dụng khi tắt ghép cặp. Rỗng → mặc định. |
| `theme_pair_enabled` | `themePairEnabled` | `Boolean` | `false` | Bật/tắt chế độ ghép cặp Sáng/Tối riêng. |
| `light_theme_id` | `lightThemeId` | `String` | `"builtin:light"` | Chủ đề ban ngày khi bật ghép cặp. Rỗng → mặc định. |
| `dark_theme_id` | `darkThemeId` | `String` | `"builtin:dark"` | Chủ đề ban đêm khi bật ghép cặp. Rỗng → mặc định. |

Hàm thuần trên `KeyboardSettings`:
- `activeThemeId(isSystemDark: Boolean): String`: trả `if (!themePairEnabled) themeId else if (isSystemDark) darkThemeId else lightThemeId`.

### 3.5 Bảng Room `custom_theme` và `ThemeRepository`

Thêm entity `CustomThemeEntity` vào `KeyboardDatabase`, nâng từ phiên bản **3 lên 4** bằng `AutoMigration(from = 3, to = 4)` (chỉ thêm bảng mới, không đụng bảng cũ; commit file schema `4.json`):

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `String`, `@PrimaryKey` | Dạng `"custom:<uuid>"`. |
| `name` | `String` | Tên hiển thị (đồng bộ với `theme.json`). |
| `source` | `String` | `"USER"` \| `"IMPORTED"` (M5/M6 thêm `"SERVER"`). |
| `isDark` | `Boolean` | Đồng bộ với `theme.json`. |
| `dirName` | `String` | Tên thư mục con trong `filesDir/themes/` (trùng `<uuid>`), không lưu đường dẫn tuyệt đối. |
| `createdAt` | `Long` | Epoch ms. |
| `updatedAt` | `Long` | Epoch ms; dùng để sắp xếp (mới sửa đứng đầu) và làm khoá vô hiệu hoá cache ảnh nền. |

Thư mục lưu file: `filesDir/themes/<dirName>/` gồm `theme.json` và (nếu là nền ảnh) `background.webp`. Nằm trong vùng credential-protected giống `filesDir/media/`.

`ThemeRepository` truy cập qua `UserData.themes`:
- `themes: Flow<List<CustomThemeEntity>>` theo thứ tự `updatedAt DESC`.
- `loadSpec(id): ThemeSpec?` và `backgroundFile(id): File?`.
- `saveNew(spec, backgroundBytes?): CustomThemeEntity` và `update(id, spec, backgroundChange): CustomThemeEntity` (ghi file theo kiểu viết file tạm rồi đổi tên nguyên tử trước khi cập nhật Room).
- `duplicate(sourceSpec, sourceBgFile?, newName): CustomThemeEntity`.
- `delete(id)`: xoá bản ghi Room và xoá đệ quy thư mục `filesDir/themes/<dirName>/`.
- `importKbTheme(inputStream): ImportThemeResult` (trả `Success(entity)` hoặc `Error(reason)` bằng tiếng Việt).
- `exportKbTheme(id, outputStream): Boolean` (đóng gói zip `theme.json` + `background.webp` nếu có).

## 4. Bàn phím (`:keyboard`)

### 4.1 `ResolvedKeyboardTheme` và cập nhật động toàn bộ view

Thay `KeyboardPalette` cố định bằng `ResolvedKeyboardTheme` (chứa đủ các màu ARGB đã giải, `BackgroundSpec` gồm loại/màu/gradient/file ảnh/blur/dim/cacheKey, hình dạng phím `keyAlpha`/`cornerRadiusDp`/`borderEnabled`/`borderColor`/`borderWidthDp`/`shadowEnabled`, `fontId` và `isDark`).

- `ThemeResolver` kết hợp `KeyboardSettings`, `isSystemDark`, `MaterialYouColors.resolve(context, isSystemDark)` (API 31+, đọc từ `android.R.color.system_*`), và `ThemeRepository?` (null lúc Direct Boot) để tạo `ResolvedKeyboardTheme`.
- `FontCatalog` cache `Typeface` theo `fontId` ở cấp tiến trình (không giữ `Service` context, nạp qua `applicationContext.assets`); mã lạ hoặc lỗi đọc trả `Typeface.DEFAULT`.
- **Toàn bộ 10 view hiện có** (`KeyboardView`, `SuggestionStripView`, `ToolbarView`, `ToolbarToggleView`, `EmojiSearchBar`, `PopupOverlayView`, `EmojiPanelView`, `EmojiTabsView`, `ClipboardPanelView`, `StickerPanelView`) và bảng mới `ThemePanelView` đều có hàm `setTheme(theme: ResolvedKeyboardTheme)` cập nhật màu/font và `invalidate()` ngay lập tức, không tạo lại view.
- `ProjectBImeService` theo dõi đồng thời `repository.settings`, `userData.themes` (sau khi mở khoá) và `onConfigurationChanged`: mỗi khi cài đặt, danh sách theme tự tạo, hoặc chế độ Sáng/Tối hệ thống thay đổi, service tính lại `ResolvedKeyboardTheme` và đẩy xuống tất cả view đang tồn tại.

### 4.2 Nền liền mạch, vẽ phím và làm mờ ảnh nền

- **Nền liền mạch:** trong `ProjectBImeService`, lớp chứa `content` (bao gồm `topBar` và `bodyFrame`) dùng một `KeyboardBackgroundDrawable` vẽ nền (màu đặc / `LinearGradient` theo góc / ảnh nền `centerCrop` + phủ `dimAlpha`) phủ kín từ thanh trên cùng xuống hết vùng phím và khoảng đệm thanh điều hướng. `KeyboardView` trong IME đặt `drawOwnBackground = false` (nền trong suốt); các thanh trên cùng tô `topBarBg`; các bảng phụ (Emoji, Clipboard, Sticker, Theme) khi nền là `IMAGE` phủ thêm một lớp `scrim` bán trong suốt theo `isDark` để giữ độ dễ đọc. Trong khung xem trước ở app (`LayoutScreen`, `ThemeEditorScreen`), `KeyboardView` đặt `drawOwnBackground = true` để tự vẽ nền y hệt bàn phím thật.
- **Vẽ phím trong `KeyboardView`:**
  - Nếu `shadowEnabled` và `keyAlpha > 0`: vẽ hình bo góc dịch xuống `1dp` với màu đen alpha tỉ lệ theo `keyAlpha` (tối đa `0x28`) trước khi vẽ mặt phím — không dùng `setShadowLayer`.
  - Áp `keyAlpha` lên `fillColor`/`functionFillColor` (riêng phím đang bấm và phím nổi bật `accent` giữ đủ rõ để người dùng nhận phản hồi).
  - Nếu `borderEnabled`: vẽ nét `Paint.Style.STROKE` co vào `borderWidth / 2`.
  - Áp `Typeface` của theme cho chữ phím chính, chữ phụ góc phím, chữ thanh gợi ý và popup nhấn giữ.
  - Mọi `Paint`, `RectF`, `LinearGradient` chỉ cập nhật khi đổi theme hoặc đổi kích thước (`onSizeChanged`), không cấp phát mới trong `onDraw`.
- **Ảnh nền và Stack Blur (`BackgroundBitmapCache`):**
  - Giải mã và xử lý ảnh hoàn toàn ngoài luồng chính (`Dispatchers.Default`/`IO`). Khi đang chuẩn bị ảnh, vẽ tạm `background.color` nên không giật hay chớp đen.
  - Tính `inSampleSize` để không giải mã ảnh lớn hơn kích thước cần thiết; `centerCrop` theo tỉ lệ khung vẽ.
  - Nếu `blurRadius > 0`: thu nhỏ bitmap tỉ lệ 1/4 rồi chạy **Stack Blur thuần Kotlin** (`StackBlur.blur`), sau đó vẽ scale mịn (`FILTER_BITMAP_FLAG`) lên canvas. Mượt ~2–5ms và chạy đồng nhất trên Android 8–15, không phụ thuộc RenderScript.
  - Cache LRU nhỏ (tối đa 2 bitmap cho IME), khoá gồm `(path, updatedAt, width, height, blurRadius)`. Giải phóng trong `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` và `onDestroy`. Không lưu trong singleton giữ `Service`.

### 4.3 Bảng chọn nhanh chủ đề (`Panel.THEME`, nút 🎨)

- Bật `ToolbarButton.THEME` (`ready = true`). Bấm 🎨 mở `ThemePanelView` thay chỗ vùng phím (`Panel.THEME`), cao bằng `KeyboardView`, chừa thanh điều hướng như các bảng khác.
- **Nội dung:**
  - Nếu `themePairEnabled == true`: hiện thanh chuyển nhanh hai nút **Ban ngày** / **Ban đêm** ngay đầu bảng (mặc định chọn đúng chế độ Sáng/Tối máy đang dùng) để gán trực tiếp khe đang xem.
  - Lưới thẻ bàn phím thu nhỏ (`RecyclerView`, 3 cột dọc; ngang chia thêm cột theo bề rộng). Mỗi thẻ dùng chung lớp vẽ `ThemeCardDrawable` (vẽ nền màu/gradient/ảnh thu nhỏ đã cache + 3 hàng phím mini đúng màu, độ mờ đục, bo góc, viền) + tên chủ đề 1 dòng + dấu `✓` khi đang chọn. Chia hai mục: **Của tôi** (nếu có) và **Có sẵn** (gồm cả Tự thích nghi).
  - Chạm thẻ cập nhật `SettingsRepository` ngay lập tức (không đóng bảng để người dùng thử liên tiếp nhiều theme).
  - Hàng dưới cùng: nút `ABC` quay lại bàn phím và nút **Tuỳ chỉnh** mở thẳng `Routes.THEMES` trong app (`FLAG_ACTIVITY_NEW_TASK`).
- Ở trạng thái Direct Boot (chưa mở khoá máy), bảng vẫn mở được bình thường để chọn các chủ đề có sẵn; mục **Của tôi** ẩn và hiện ghi chú ngắn *"Mở khoá máy để dùng chủ đề tự tạo"*.

### 4.4 Direct Boot và xử lý lỗi

- **Direct Boot:** `SettingsRepository` ở vùng device-protected nên đọc được `themeId` ngay khi khởi động. Chủ đề `builtin:*` áp ngay; nếu đang đặt `custom:*` mà `userData == null`, `ThemeResolver` lùi êm về `builtin:system` cho tới khi `ACTION_USER_UNLOCKED` kích hoạt nạp lại `UserData`.
- **Mất hoặc hỏng dữ liệu:** `custom:*` không còn trong CSDL hoặc `theme.json` bị hỏng → lùi về `builtin:system`, ghi log. Mất/hỏng `background.webp` → vẫn giữ màu phím/font của theme và tô `background.color` làm nền.
- **Xoá theme đang dùng:** khi người dùng xoá một chủ đề tự tạo đang được chọn trong `themeId`, `lightThemeId` hoặc `darkThemeId`, app tự đặt lại khoá đó về giá trị mặc định tương ứng (`builtin:system`, `builtin:light`, `builtin:dark`).

## 5. App cài đặt (`:app`)

### 5.1 Thanh tab dưới và điểm nối sẵn có

- Bật `SHOW_THEME_TAB = true` trong `Routes.kt`.
- Thanh tab dưới (**Chủ đề** / **Cài đặt**) chỉ hiển thị khi đang ở một trong hai màn hình gốc (`Routes.THEMES` hoặc `Routes.SETTINGS`), tự ẩn khi mở bất kỳ màn hình con nào (`themes/editor`, `settings/*`, `try`).
- Màn hình khởi đầu mặc định giữ là `Routes.SETTINGS` (giữ luồng hướng dẫn bật bàn phím lần đầu). Bổ sung `THEMES_ROUTE = "themes"` vào danh sách route cho phép của `MediaLinks` và xử lý `onNewIntent` ở `MainActivity` để bấm **Tuỳ chỉnh** từ bàn phím mở thẳng tab **Chủ đề** ngay cả khi app đang mở sẵn ở màn hình khác.
- Khung `KeyboardPreview` trong `LayoutScreen` nhận thêm `ResolvedKeyboardTheme` hiện tại để phản ánh đúng giao diện đang dùng.
- `AboutScreen` bổ sung `fonts/NOTICE.txt` và `fonts/OFL.txt` vào danh sách giấy phép.

### 5.2 Tab "Chủ đề" (`ThemesScreen`)

- **Thanh trên:** tiêu đề `"Chủ đề"`, nút **Nhập `.kbtheme`** (`OpenDocument(arrayOf("*/*"))` vì Android thường không gắn MIME riêng cho đuôi `.kbtheme`), nút **⌨ Gõ thử**. Góc dưới phải có nút nổi **`+ Tạo chủ đề`**.
- **Thẻ ghép cặp Sáng / Tối:** đặt đầu trang.
  - Công tắc **"Ghép cặp Sáng / Tối riêng"**.
  - Khi tắt: hiện dòng mô tả *"Đang dùng: <tên chủ đề>"*; chạm bất kỳ thẻ nào bên dưới là áp ngay.
  - Khi bật: hiện 2 ô chọn khe **Ban ngày** và **Ban đêm** (mỗi ô ghi tên chủ đề đang gán); chạm thẻ bên dưới sẽ gán vào khe đang chọn.
- **Lưới chủ đề (2 cột dọc, tự tăng khi ngang):**
  - Ba nhóm: **Của tôi** (ẩn nếu trống), **Tự thích nghi** (`Mặc định`, `Material You` chỉ trên API 31+), **Có sẵn** (8 chủ đề).
  - Mỗi thẻ hiển thị hình bàn phím mini (vẽ bằng Canvas dùng chung với `ThemePanelView`), tên chủ đề, dấu chọn `✓` (hoặc nhãn `Ngày` / `Đêm`), và nút **`⋮`**:
    - Nhóm **Của tôi:** *Sửa*, *Nhân bản*, *Xuất `.kbtheme`*, *Xoá* (hộp xác nhận).
    - Nhóm **Tự thích nghi / Có sẵn:** *Nhân bản để tuỳ biến* (mở `ThemeEditorScreen` với bản sao; với Material You chụp lại bảng màu động hiện tại).
- **Xuất `.kbtheme`:** hiện hộp chọn 2 cách:
  - **Lưu vào máy:** `CreateDocument("application/octet-stream")` với tên gợi ý `<slug-ten>.kbtheme`.
  - **Chia sẻ:** ghi tạm ra `cache/themes/<slug>.kbtheme` (bổ sung `<cache-path name="themes" path="themes/" />` vào `media_paths.xml`, dọn file cũ hơn 1 ngày khi mở màn hình) rồi mở `Intent.createChooser` với `ACTION_SEND` và cờ `FLAG_GRANT_READ_URI_PERMISSION`.

### 5.3 Trình tạo / sửa theme (`ThemeEditorScreen`)

- **Route:** `themes/editor?id={id}&from={from}&slot={slot}` (các tham số đều tuỳ chọn: trống `id` và `from` → tạo mới từ mẫu Sáng; có `id` → sửa chủ đề tự tạo; có `from` → nhân bản từ ID chủ đề nguồn; `slot` là `"light"` hoặc `"dark"` khi mở từ chế độ ghép cặp).
- **Thanh trên:** nút đóng `✕` (hỏi *"Bỏ thay đổi?"* nếu bản nháp khác bản gốc), tiêu đề *"Tạo chủ đề"* hoặc *"Sửa chủ đề"*, nút **Lưu** (lưu vào `ThemeRepository` rồi áp dụng ngay: nếu tắt ghép cặp thì đặt `themeId`; nếu bật ghép cặp thì gán vào khe `slot`, mặc định là khe tương ứng chế độ Sáng/Tối hiện tại của máy).
- **Khung xem trước ghim cố định ngay dưới thanh trên:** nhúng chính `KeyboardView` thật (`drawOwnBackground = true`, `reserveNavigationInset = false`), cập nhật tức thì theo bản nháp `ThemeSpec` và ảnh cắt tạm. Bên trên/góc có thanh chuyển gọn **Chữ / Ký hiệu / Popup** (ở chế độ Popup hiện một mẫu ô nhấn giữ nổi phía trên phím `a` dùng `PopupOverlayView` thật để người dùng thấy trực tiếp màu `popupBg`/`popupText`/`popupAccent`).
- **4 tab chỉnh sửa cuộn bên dưới khung xem trước:**
  1. **Nền:** chọn `Màu đơn` / `Gradient` / `Ảnh`.
     - `Màu đơn`: chọn màu nền.
     - `Gradient`: chọn màu đầu, màu cuối, và chọn góc (`0°`, `45°`, `90°`, `135°`, `180°`, `270°`).
     - `Ảnh`: nút **Chọn ảnh** (`PickVisualMedia(ImageOnly)`), mở **`ImageCropDialog`** (kéo 1 ngón, chụm 2 ngón phóng/thu trong khung đúng tỉ lệ bề ngang/chiều cao bàn phím; xác nhận cắt ra ảnh tạm tối đa `1280px` ngang), nút **Cắt lại / Đổi ảnh**, thanh trượt **Độ mờ (`0–25`)**, **Độ tối (`0–80%`)**, và màu nền dự phòng.
  2. **Phím:** thanh trượt **Độ mờ đục (`0–100%`)**, **Bo góc (`0–16 dp`)**, công tắc **Viền phím** (kèm màu viền và độ dày `0,5–2,0 dp`), công tắc **Bóng phím**; chọn màu **Phím chữ**, **Phím chức năng**, **Khi bấm**, **Màu nhấn**.
  3. **Chữ & Font:** danh sách 5 font (mỗi dòng hiển thị chữ mẫu *"Tiếng Việt · ĂÂÊÔƠƯĐ"* bằng chính `Typeface` của font đó); chọn màu **Chữ chính**, **Chữ phím chức năng**, **Ký tự góc phím**, **Nền thanh trên cùng** (chỉnh được Alpha), **Chữ thanh trên cùng**, **Nền popup**, **Chữ popup**, công tắc **Tông tối** (`isDark`, tự gợi ý theo độ sáng nền khi đổi màu nhưng cho phép sửa tay).
  4. **Chung:** ô nhập **Tên chủ đề** (tối đa 40 ký tự, mặc định *"Chủ đề mới"*), nút **Khôi phục bản gốc** (chỉ hiện khi đang sửa).
- **Hộp chọn màu (`ColorPickerDialog`):**
  - 24 ô màu gợi ý (trung tính, pastel, rực rỡ, tối).
  - 3 thanh trượt **H (`0–360°`)**, **S (`0–100%`)**, **V (`0–100%`)**, thêm thanh **Alpha (`0–100%`)** khi màu hỗ trợ trong suốt (`topBarBg`, `borderColor`).
  - Ô xem mẫu màu cũ/mới + ô nhập mã `#RRGGBB` (hoặc `#AARRGGBB` khi có Alpha), kiểm tra hợp lệ khi nhập.
  - Nếu đang chỉnh màu chữ hoặc màu mặt phím (với `opacity >= 60%`) mà tỉ lệ tương phản WCAG < 3.0, hiện dòng nhắc nhẹ *"Độ tương phản chữ và phím hơi thấp"* (chỉ nhắc, không chặn).

## 6. Cách làm đã chọn

**Phạm vi M4:** tách M4 thành **M4a** (nền tảng chủ đề, theme có sẵn, `.kbtheme`, trình tạo theme) và **M4b** (hiệu ứng khi gõ, nền động, âm thanh), vì hai mảng có vòng đời và độ phức tạp khác nhau; làm M4a trước để sớm chốt định dạng `.kbtheme` cho M5.

**Lưu trữ chủ đề tự tạo:**

| Cách | Được | Mất |
|---|---|---|
| **A. Bảng Room `custom_theme` (CSDL v4) + thư mục `filesDir/themes/<dirName>/` (đã chọn)** | `Flow` Room tự đồng bộ tức thì giữa app và IME; đi đúng ranh giới Direct Boot của `UserData`; sẵn móng cho theme server M5/M6. | Thêm một auto-migration Room v3 → v4. |
| B. Chỉ lưu thư mục `filesDir/themes/` (không Room) | Không đụng CSDL. | Tự làm đồng bộ app ↔ IME và đến M5/M6 vẫn cần thêm lớp metadata. |
| C. Lưu nguyên file `.kbtheme` (zip) chưa giải nén | 1 file duy nhất mỗi theme. | Phải giải nén lại mỗi lần nạp hoặc xem lưới, sửa theme phải đóng gói lại cả zip. |

**Các lựa chọn UX người dùng đã chốt:**
- Nút **🎨** trên thanh công cụ mở **bảng chọn nhanh chủ đề ngay trên bàn phím** (kèm nút mở app để tạo/sửa), thay vì đá thẳng ra app.
- Chọn chủ đề theo kiểu **chạm là áp ngay** với 2 chủ đề tự thích nghi có sẵn, cộng thêm công tắc **Ghép cặp Sáng / Tối riêng** khi cần tuỳ biến hai khe Ngày/Đêm.
- Trình tạo theme có đủ thuộc tính spec, thêm **bước cắt ảnh pan/zoom** và bộ chọn màu **Swatch + HSV + HEX**.
- Làm mờ ảnh nền dùng **thu nhỏ 1/4 + Stack Blur thuần Kotlin** chạy nền và cache bitmap, tránh RenderScript đã bị loại bỏ và không thêm thư viện ngoài.

## 7. Ràng buộc

- Kotlin, Compose, `minSdk 26`, `compileSdk 35`. Không thêm thư viện Gradle mới (chỉ bật `kotlinx-serialization-json` đã khai báo trong `libs.versions.toml` cho `:core:data`).
- Không xin quyền đọc/ghi bộ nhớ; dùng Photo Picker và SAF.
- Không dịch ngược hay lấy tài nguyên của Laban Key. Các font đóng gói phải có giấy phép mở SIL OFL 1.1 kèm tệp ghi nguồn hiển thị ở màn **Giới thiệu và giấy phép**.
- Direct Boot giữ nguyên nguyên tắc cũ: `SettingsRepository` ở vùng device-protected, `UserData` và `filesDir/themes/` ở vùng credential-protected.
- Mọi chú thích trong mã bằng tiếng Việt và chỉ giải thích *vì sao*; giao diện người dùng hoàn toàn bằng tiếng Việt.
- Các test hiện có (`ProjectBImeServiceTest`: không rò service, khoảng đệm thanh điều hướng, cửa sổ IME không giãn cao; `ProjectBAppTest`; `ToolbarViewTest`) đều phải tiếp tục đạt (cập nhật khẳng định đã bật nút 🎨 và tab Chủ đề).

## 8. Kiểm tra

- **JVM:**
  - `ThemeSpec` JSON round-trip, giá trị mặc định khi thiếu trường, `ignoreUnknownKeys` với trường tương lai (`effect`/`soundPack`), chuẩn hoá giá trị ngoài khoảng, từ chối `formatVersion` lạ.
  - `KbThemeArchive`: đóng gói/giải nén hợp lệ, chặn đường dẫn `../` và đường dẫn tuyệt đối, chặn vượt quá 10 entry, chặn vượt giới hạn byte thực tế (JSON > 64 KB, ảnh > 4 MB, tổng > 8 MB).
  - `KeyboardSettings.activeThemeId`: chế độ thường, ghép cặp Sáng/Tối, Material You fallback trên API < 31.
  - Toán học cắt ảnh pan/zoom (`CropMath`: kẹp zoom và vị trí để khung cắt không bao giờ lòi ra ngoài ảnh), `StackBlur` (biên ảnh nhỏ/lớn không ngoại lệ), chuyển đổi HSV ↔ RGB ↔ `#RRGGBB` và tính tương phản WCAG.
- **Robolectric:**
  - Migration Room v3 → v4 (`MigrationTest` với schema `4.json`).
  - `ThemeRepository`: lưu mới, sửa, nhân bản, xoá dọn sạch thư mục, xuất/nhập `.kbtheme` kèm ảnh (`@GraphicsMode(NATIVE)`).
  - Các view bàn phím (`KeyboardView`, `PopupOverlayView`, `ToolbarView`, `SuggestionStripView`, các bảng phụ) nhận `setTheme` đổi màu/bo góc/viền/bóng/font và vẽ không sập.
  - `ThemePanelView`: hiện lưới chủ đề, chạm chọn ở chế độ thường và chế độ ghép cặp Ngày/Đêm, trạng thái Direct Boot.
  - `ProjectBImeService`: bấm 🎨 mở `Panel.THEME`, `onConfigurationChanged` đổi Sáng/Tối cập nhật màu ngay, Direct Boot lùi `custom:*` về `builtin:system`, `destroyedServiceIsNotKeptAlive` vẫn đạt sau khi dùng theme ảnh nền.
  - `ProjectBAppTest`: thanh tab dưới hiện ở `Routes.THEMES` và `Routes.SETTINGS`, ẩn ở màn hình con, điều hướng vào `ThemesScreen` và `ThemeEditorScreen`, mở thẳng `Routes.THEMES` từ `startRoute`.
- **Emulator:**
  - Đổi lần lượt toàn bộ 10 chủ đề có sẵn (kể cả Material You trên API 31+); bật/tắt Dark Mode hệ thống thấy bàn phím tự đổi ngay.
  - Mở bảng 🎨 trên bàn phím đổi theme tức thì trong khi đang gõ; bật ghép cặp Sáng/Tối và kiểm thử cả hai khe Ngày/Đêm.
  - Tạo chủ đề ảnh nền: chọn ảnh → kéo/phóng cắt → chỉnh độ mờ & độ tối → hạ độ mờ đục phím, bật viền, đổi bo góc, đổi font tiếng Việt → kiểm khung xem trước (Chữ / Ký hiệu / Popup) → Lưu → gõ thử trong app khác.
  - Xuất `.kbtheme` → xoá chủ đề → nhập lại `.kbtheme` và kiểm kết quả trùng khớp bản gốc; thử nhập file hỏng thấy báo lỗi tiếng Việt rõ ràng.
  - Xoay màn hình ở tab Chủ đề và trong Trình tạo theme.

## 9. Để builder tự chốt

- Bảng mã màu chi tiết (hex cụ thể) cho 6 chủ đề màu có sẵn mới (`amoled`, `ocean`, `sakura`, `forest`, `sunset`, `retro_mono`), miễn bảo đảm độ tương phản dễ đọc (tối thiểu 4.5 cho chữ chính trên mặt phím).
- Hình dạng cụ thể của các nút chuyển **Chữ / Ký hiệu / Popup** trong khung xem trước của `ThemeEditorScreen` và cách bố trí các hàng điều khiển trong 4 tab.
- 24 mã màu gợi ý cụ thể trong `ColorPickerDialog`.
- Tên file `.ttf` cụ thể nếu font mở tải về dùng trọng lượng `Regular` thay vì `Medium` (miễn đủ dấu tiếng Việt và thống nhất giữa `FontCatalog` và `assets/fonts/`).
- Kích thước cache ảnh thu nhỏ cho thẻ trong `ThemesScreen` / `ThemePanelView`.

## 10. Việc kèm theo khi làm M4a

- Cập nhật spec tổng (`docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md`): bảng mốc tách M4 thành **M4a** (đã xong sau khi hoàn tất) và **M4b** (hiệu ứng khi gõ, nền động và âm thanh); cập nhật mục 5.3 và 6 cho khớp với những gì M4a đã làm.
- Sau khi đóng gói 4 font mở, đo mức tăng kích thước APK debug/release và ghi vào cuối kế hoạch M4a.
