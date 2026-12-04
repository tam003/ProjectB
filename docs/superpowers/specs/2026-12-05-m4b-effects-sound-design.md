# M4b — Hiệu ứng khi gõ, nền động GIF/WebP và âm thanh khi gõ: Thiết kế

- Ngày: 2026-12-05
- Trạng thái: đang triển khai trên nhánh `feat/m4b-effects-sound` (tách từ `feat/m4a-themes`)
- Thuộc: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (spec tổng), phần sau của mốc M4
- Phạm vi: dữ liệu (`:core:data`), bàn phím (`:keyboard`), app cài đặt (`:app`), công cụ tạo âm thanh (`tools/soundgen/`)

## 1. Mục đích

M4a đã hoàn chỉnh nền tảng chủ đề tĩnh (theme có sẵn, Material You, font mở, `.kbtheme`, tab Chủ đề, trình tạo theme). M4b hoàn tất phần phản hồi sống động khi gõ:
- **Hiệu ứng khi gõ:** bong bóng phóng to ký tự ngay trên phím đang chạm (key preview popup), gợn sóng (`RIPPLE`), hạt bay (`STAR`, `HEART`, `SNOW`), phím sáng lên (`KEY_GLOW`), và viền RGB chạy màu (`RGB_BORDER`) — vẽ trên lớp phủ với object pool không cấp phát trên mỗi khung hình.
- **Nền động GIF/WebP:** hỗ trợ ảnh nền động cho theme (tối đa 4 MB), kèm cảnh báo tốn pin khi chọn trong trình tạo theme, tự dừng phát ngay khi bàn phím ẩn.
- **Âm thanh khi gõ:** 4 bộ âm tự tổng hợp PCM WAV sạch bản quyền (`mechanical`, `typewriter`, `soft_pop`, `water_drop`) cùng âm hệ thống (`system`), chỉnh âm lượng `0–100%`, nghe thử ngay trong màn **Âm thanh và rung** (`FeedbackScreen`) và gắn mặc định trong `ThemeSpec`.

## 2. Mục tiêu, không làm, không được xảy ra

**Mục tiêu**
1. Mở rộng `ThemeSpec` (`formatVersion = 1` giữ nguyên nhờ `ignoreUnknownKeys`) thêm `effect`, `soundPack`, và `background.animatedImage`; `.kbtheme` bảo toàn byte GIF/WebP động (tối đa 4 MB).
2. Thêm cài đặt vào `KeyboardSettings` (DataStore device-protected): `keyPopupEnabled`, `keyEffect`, `soundEnabled`, `soundPack`, `soundVolume`.
3. `KeyEffectEngine` (thuần JVM, object pool cố định) + `EffectOverlayView` vẽ hiệu ứng và bong bóng phóng to ký tự (ẩn ở ô mật khẩu), dừng vòng vẽ ngay khi không có hạt/sóng hoạt động hoặc khi bàn phím ẩn.
4. Hỗ trợ nền động (`AnimatedImageDrawable` trên API 28+, khung đầu tĩnh trên API 26–27) trong `KeyboardBackgroundDrawable` và `ThemeEditorScreen` kèm hộp cảnh báo tốn pin.
5. Tạo 4 bộ âm PCM WAV (`res/raw/snd_*.wav`, tổng < 100 KB) và `KeySoundPlayer` (`SoundPool` + `AudioManager.playSoundEffect`), tôn trọng chế độ Im lặng/Rung của hệ thống và giải phóng tài nguyên ở `onDestroy`.
6. Hoàn thiện màn `FeedbackScreen` (bỏ placeholder "sắp có"), cập nhật `SettingsSummaries.feedback`, và thêm mục chọn hiệu ứng/âm thanh + nền động trong `ThemeEditorScreen`.

**Không làm ở M4b**
- Chỉnh độ mạnh/thời gian rung (giữ công tắc rung hệ thống của M3).
- Nhập file âm thanh tuỳ ý từ bộ nhớ người dùng.
- Chỉnh sửa/cắt từng khung hình GIF/WebP động (giữ nguyên khung hình động).

**Không được xảy ra**
- Cấp phát đối tượng (`Paint`, `RectF`, `Particle`, `Ripple`) trong `onDraw` hoặc giữ vòng `postInvalidateOnAnimation` chạy khi bàn phím ẩn / không có hiệu ứng hoạt động.
- Nền động tiếp tục phát khi bàn phím ẩn gây hao pin, hoặc sập trên Android 8 (API 26–27).
- Bong bóng phóng to ký tự hiện chữ mật khẩu ở ô mật khẩu (`maskCharacters` / `FieldPolicy.isPassword`).
- Phát âm thanh khi máy đang ở chế độ Im lặng hoặc Rung (`AudioManager.RINGER_MODE_NORMAL` bắt buộc).
- Rò `SoundPool` hoặc `ProjectBImeService` (`destroyedServiceIsNotKeptAlive` phải đạt).
- Làm vỡ khả năng đọc gói `.kbtheme` tạo từ M4a.

## 3. Dữ liệu (`:core:data`)

### 3.1 Mở rộng `ThemeSpec` (`formatVersion = 1`)
- `enum class KeyEffectType { NONE, RIPPLE, STAR, HEART, SNOW, KEY_GLOW, RGB_BORDER }`
- `enum class SoundPack(val id: String, val displayName: String)`:
  - `SYSTEM("system", "Âm hệ thống")`
  - `MECHANICAL("mechanical", "Phím cơ")`
  - `TYPEWRITER("typewriter", "Máy đánh chữ")`
  - `SOFT_POP("soft_pop", "Nhẹ nhàng")`
  - `WATER_DROP("water_drop", "Giọt nước")`
- `ThemeBackgroundSpec`: thêm `val animatedImage: Boolean = false`.
- `ThemeSpec`: thêm `val effect: KeyEffectType = KeyEffectType.NONE` và `val soundPack: String = SoundPack.SYSTEM.id` (`sanitized()` chuẩn hoá mã lạ về `SoundPack.SYSTEM.id`).
- **`KbThemeArchive` & `ThemeRepository`:**
  - Khi lưu/nhập ảnh nền: dùng `ImageSniffer.sniff(bytes)`. Nếu `animated == true` và `bytes.size <= KbThemeArchive.MAX_IMAGE_BYTES` (4 MB), giữ nguyên byte ảnh động với tên `background.gif` (nếu `image/gif`) hoặc `background.webp` (nếu `image/webp`) và đặt `background.animatedImage = true`, `blurRadius = 0`.
  - Ảnh tĩnh giữ nguyên quy trình nén WebP 1280px chất lượng 85 (`animatedImage = false`).

### 3.2 Cài đặt mới trong `KeyboardSettings` (DataStore device-protected)

| Khoá DataStore | Trường `KeyboardSettings` | Kiểu | Mặc định | Miền hợp lệ |
|---|---|---|---|---|
| `key_popup_enabled` | `keyPopupEnabled` | `Boolean` | `true` | |
| `key_effect` | `keyEffect` | `String` | `"theme"` | `"theme"` hoặc tên `KeyEffectType` |
| `sound_enabled` | `soundEnabled` | `Boolean` | `false` | |
| `sound_pack` | `soundPack` | `String` | `"system"` | `"theme"` hoặc `SoundPack.id` |
| `sound_volume` | `soundVolume` | `Int` | `70` | `0..100` |

Hàm thuần trên `KeyboardSettings`:
- `effectiveKeyEffect(themeEffect: KeyEffectType): KeyEffectType`
- `effectiveSoundPack(themeSoundPack: String): SoundPack`

## 4. Bàn phím (`:keyboard`)

### 4.1 `KeyEffectEngine` và `EffectOverlayView`
- **`KeyEffectEngine` (thuần JVM, không phụ thuộc Android):**
  - Object pool cấp phát một lần: `ripples = Array(16)`, `particles = Array(48)`, `glows = Array(12)`.
  - `onKeyPress(effect, cx, cy, left, top, right, bottom, nowMs)`: kích hoạt 1 ripple / 6 hạt (STAR/HEART/SNOW với vận tốc & góc quay xác định) / 1 glow, ghi đè slot cũ nhất nếu đầy.
  - `step(effect, nowMs): Boolean`: cập nhật vị trí/alpha/pha `rgbPhase` (`0..360°`, chu kỳ 3000ms), trả `true` khi còn hoạt ảnh cần vẽ tiếp (`effect == RGB_BORDER` hoặc còn phần tử đang sống).
  - `clear()`: đặt toàn bộ phần tử về trạng thái ngủ.
- **`EffectOverlayView` (`View`, gắn vào `FrameLayout` gốc của IME ngay dưới `PopupOverlayView`, không chặn chạm `onTouchEvent = false`, `onMeasure` chỉ nhận `EXACTLY` như `PopupOverlayView`):**
  - Vẽ:
    - Bong bóng phóng to ký tự (`showKeyPreview(label, bounds, offsetX, offsetY)` / `hideKeyPreview()`) khi `keyPopupEnabled == true` và không phải ô mật khẩu; tự ẩn khi nhấc ngón hoặc khi mở bảng nhấn giữ phụ.
    - `RIPPLE`: vòng tròn lan rộng màu `theme.accent`.
    - `STAR` / `HEART` / `SNOW`: vẽ hình sao 5 cánh, hình tim (tái sử dụng `Path`), hoặc bông tuyết bằng 3 đoạn chéo theo `rotation`/`alpha`.
    - `KEY_GLOW`: hình bo góc sáng viền + phủ sáng màu `theme.accent` theo `alpha`.
    - `RGB_BORDER`: viền chạy màu cầu vồng (`SweepGradient` xoay bằng `Matrix` theo `rgbPhase`, tái sử dụng `Matrix` và `Shader` không cấp phát trong `onDraw`) bao quanh khung phím đang nhấn hoặc khung bàn phím.
  - Khi `onVisibilityAggregated(false)` hoặc `onDetachedFromWindow()`: gọi `clear()` và dừng `postInvalidateOnAnimation()`.

### 4.2 Nền động GIF/WebP (`KeyboardBackgroundDrawable`)
- Khi `bg.type == IMAGE` và `bg.animatedImage == true` và `bg.imageFile != null`:
  - API 28+ (`Build.VERSION_CODES.P`): giải mã `ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))` ngoài luồng chính (`Dispatchers.IO`); nếu là `AnimatedImageDrawable`, gán `callback = this`, `setBounds(bounds)` `centerCrop`, tự `start()` khi `running && isVisible` và `stop()` ngay khi ẩn / `setAnimatedRunning(false)` / đổi theme / `onDestroy`.
  - API 26–27: dùng đường bitmap tĩnh của `BackgroundBitmapCache` (hiện khung đầu, không sập).
- Trong `ProjectBImeService`: gọi `themeBackground?.setAnimatedRunning(true)` ở `onStartInputView`/`onWindowShown` và `false` ở `onFinishInputView`/`onWindowHidden`/`onDestroy`.

### 4.3 Âm thanh khi gõ (`KeySoundPlayer` + `tools/soundgen/`)
- Script tái lập `tools/soundgen/generate_sounds.py` tạo 12 tệp WAV mono 16-bit 22050 Hz (~55 KB tổng) đặt tại `android/keyboard/src/main/res/raw/`:
  - `snd_mech_key.wav`, `snd_mech_space.wav`, `snd_mech_del.wav`
  - `snd_type_key.wav`, `snd_type_space.wav`, `snd_type_del.wav`
  - `snd_pop_key.wav`, `snd_pop_space.wav`, `snd_pop_del.wav`
  - `snd_drop_key.wav`, `snd_drop_space.wav`, `snd_drop_del.wav`
- `KeySoundPlayer(context)`:
  - Chỉ giữ `context.applicationContext` (không giữ `Service`!).
  - `enum class KeySoundKind { STANDARD, SPACE, DELETE, ENTER }`.
  - `play(pack: SoundPack, kind: KeySoundKind, volumePercent: Int, enabled: Boolean)`:
    - Nếu `!enabled || volumePercent <= 0` → bỏ qua.
    - Kiểm tra `AudioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL`; nếu Im lặng/Rung → bỏ qua.
    - `SoundPack.SYSTEM`: gọi `audioManager.playSoundEffect(fxType, volume)` (`FX_KEYPRESS_STANDARD`, `FX_KEYPRESS_SPACEBAR`, `FX_KEYPRESS_DELETE`, `FX_KEYPRESS_RETURN`).
    - Các bộ âm đóng gói: nạp lười `SoundPool` đúng bộ đang chọn, phát `soundPool.play(sampleId, vol, vol, 1, 0, 1f)`.
  - `release()`: gọi `soundPool.release()` trong `onDestroy()` (và `DisposableEffect` của `FeedbackScreen`).

## 5. App cài đặt (`:app`)

- **`FeedbackScreen` ("Âm thanh và rung"):**
  - Mục **Âm thanh**: công tắc "Âm thanh khi gõ", chọn bộ âm (`Theo chủ đề`, `Âm hệ thống`, `Phím cơ`, `Máy đánh chữ`, `Nhẹ nhàng`, `Giọt nước` — chạm để chọn và phát thử tiếng ngay), thanh trượt **Âm lượng (`0–100%`)**, ghi chú máy ở chế độ Im lặng/Rung sẽ không phát âm.
  - Mục **Hiệu ứng**: công tắc "Phóng to phím khi chạm", chọn hiệu ứng khi gõ (`Theo chủ đề`, `Không`, `Gợn sóng`, `Sao bay`, `Tim bay`, `Tuyết rơi`, `Phím sáng`, `Viền RGB`).
  - Mục **Rung**: công tắc "Rung khi gõ" (giữ nguyên M3).
- **`SettingsSummaries.feedback(settings)`:** hiển thị gọn cả rung và âm thanh (vd. `"Rung: bật · Âm: Phím cơ"` hoặc `"Rung: bật · Âm: tắt"`).
- **`ThemeEditorScreen`:**
  - Khi chọn ảnh nền là GIF/WebP động (`ImageSniffer.sniff` thấy `animated == true`): kiểm giới hạn <= 4 MB, hiện hộp xác nhận cảnh báo tốn pin *"Nền động có thể tốn pin hơn nền tĩnh. Bạn có muốn dùng ảnh động này không?"*; đồng ý thì gắn thẳng làm nền động (`animatedImage = true`, `blurRadius = 0`, ẩn thanh trượt Độ mờ và nút Cắt lại).
  - Trong tab **Chung**: thêm bộ chọn **Hiệu ứng mặc định của chủ đề** (`KeyEffectType`) và **Bộ âm mặc định của chủ đề** (`SoundPack`).

## 6. Kiểm tra
- **JVM:** `ThemeSpec` round-trip với `effect`/`soundPack`/`animatedImage` + tương thích ngược JSON M4a; `KeyboardSettings` 5 khoá mới + `effectiveKeyEffect`/`effectiveSoundPack`; `KeyEffectEngine` (pool không tràn, vật lý hạt/sóng/sáng tắt đúng hạn trả `false`, `RGB_BORDER` giữ `true`, `clear()` dừng ngay).
- **Robolectric:** `KbThemeArchive` + `ThemeRepository` bảo toàn byte GIF động; `EffectOverlayView` vẽ đủ 6 loại hiệu ứng + bong bóng phím mà không sập và không làm nở chiều cao IME (`inputViewDoesNotExpandToAtMostWindowHeight`); `KeySoundPlayer` tôn trọng chế độ Im lặng/Rung và không rò; `ProjectBImeService` phát hiệu ứng/âm thanh khi gõ, ẩn bong bóng ở ô mật khẩu, dừng nền động ở `onFinishInputView`, `destroyedServiceIsNotKeptAlive` xanh; `FeedbackScreen` & `ProjectBAppTest` cho âm thanh và hiệu ứng.
