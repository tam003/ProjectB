# M4b: Hiệu ứng khi gõ, nền động GIF/WebP và âm thanh khi gõ — Kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement task-by-task with strict TDD and review gates.

**Goal:** Hoàn thiện phản hồi sống động khi gõ: bong bóng phóng to ký tự (ẩn ở ô mật khẩu), 6 hiệu ứng (gợn sóng, sao, tim, tuyết, phím sáng, viền RGB chạy màu) dùng object pool trên lớp phủ, nền động GIF/WebP kèm cảnh báo tốn pin, và 4 bộ âm tự tổng hợp PCM WAV + âm hệ thống chỉnh được âm lượng.

**Architecture:** `:core:data` mở rộng `ThemeSpec` (`formatVersion = 1`, tương thích ngược M4a) với `effect`, `soundPack`, `background.animatedImage`, bảo toàn byte GIF/WebP động (<= 4 MB) trong `KbThemeArchive`/`ThemeRepository`, và thêm 5 khoá trong `KeyboardSettings`/`SettingsRepository`. `:keyboard` có 12 file WAV trong `res/raw/`, `KeySoundPlayer`, `KeyEffectEngine` (JVM thuần, object pool cố định), `EffectOverlayView` (không nhận chạm, đo `EXACTLY`), hỗ trợ `AnimatedImageDrawable` (API 28+) trong `KeyboardBackgroundDrawable`, và nối vòng đời đầy đủ vào `KeyboardView`/`ProjectBImeService`. `:app` hoàn thiện `FeedbackScreen`, `SettingsSummaries`, và thêm nền động (có cảnh báo tốn pin) + hiệu ứng/âm thanh mặc định vào `ThemeEditorScreen`.

**Tech Stack:** Kotlin 2.1.10, AGP 8.7.3, `minSdk 26`, `compileSdk 35`, `SoundPool`, `AudioManager`, `ImageDecoder`/`AnimatedImageDrawable` (API 28+), Compose Material 3, Robolectric 4.14.1 (`@GraphicsMode(NATIVE)`). Không thêm thư viện Gradle mới.

**Spec:** `docs/superpowers/specs/2026-12-05-m4b-effects-sound-design.md`.

## Global Constraints
- Nhánh làm việc: `feat/m4b-effects-sound` (tách từ `feat/m4a-themes`). Không thêm thư viện Gradle mới, không dùng `material-icons-extended`, không xin quyền bộ nhớ.
- `JAVA_HOME="C:\Program Files\Java\jdk-21.0.10"`, chạy `.\gradlew.bat` trong `e:\Personal Project\ProjectB\android`.
- Không cấp phát đối tượng trong `onDraw`; dừng vòng vẽ hoạt ảnh và nền động khi bàn phím ẩn (`onFinishInputView`/`onWindowHidden`/`onVisibilityAggregated(false)`).
- Ẩn bong bóng phóng to ký tự khi ô nhập là mật khẩu (`FieldPolicy.isPassword` / `maskCharacters`).
- Không phát âm thanh khi máy ở chế độ Im lặng hoặc Rung (`AudioManager.RINGER_MODE_NORMAL`).
- Không rò `ProjectBImeService` hoặc `SoundPool` (`destroyedServiceIsNotKeptAlive` phải đạt).
- Chú thích mã bằng tiếng Việt giải thích *vì sao*; chuỗi giao diện bằng tiếng Việt.

---

### Task 1: Mở rộng `ThemeSpec`, `KbThemeArchive`/`ThemeRepository` (nền động) và 5 khoá `KeyboardSettings` (`:core:data`)

**Files:**
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/ThemeSpec.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KbThemeArchive.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/ThemeRepository.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/KeyboardSettings.kt`
- Modify: `android/core/data/src/main/kotlin/vn/projectb/data/SettingsRepository.kt`
- Modify Tests: `ThemeSpecTest.kt`, `KbThemeArchiveTest.kt`, `ThemeRepositoryTest.kt`, `KeyboardSettingsTest.kt`, `SettingsRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `enum class KeyEffectType(val displayName: String) { NONE("Không"), RIPPLE("Gợn sóng"), STAR("Sao bay"), HEART("Tim bay"), SNOW("Tuyết rơi"), KEY_GLOW("Phím sáng"), RGB_BORDER("Viền RGB") }`
  - `enum class SoundPack(val id: String, val displayName: String) { SYSTEM("system", "Âm hệ thống"), MECHANICAL("mechanical", "Phím cơ"), TYPEWRITER("typewriter", "Máy đánh chữ"), SOFT_POP("soft_pop", "Nhẹ nhàng"), WATER_DROP("water_drop", "Giọt nước") }`
  - `ThemeBackgroundSpec.animatedImage: Boolean = false`
  - `ThemeSpec.effect: KeyEffectType = KeyEffectType.NONE`, `ThemeSpec.soundPack: String = SoundPack.SYSTEM.id`
  - `KeyboardSettings`: `keyPopupEnabled: Boolean = true`, `keyEffect: String = THEME_FOLLOW`, `soundEnabled: Boolean = false`, `soundPack: String = SoundPack.SYSTEM.id`, `soundVolume: Int = 70`; `effectiveKeyEffect(themeEffect: KeyEffectType): KeyEffectType`; `effectiveSoundPack(themeSoundPack: String): SoundPack`.
  - `ThemeRepository`: preserves animated GIF (`background.gif`) / animated WebP (`background.webp`) raw bytes <= 4 MB when `ImageSniffer.sniff(bytes)?.animated == true`, setting `animatedImage = true` and `blurRadius = 0` (also works across `saveNew`, `update`, `duplicate`, `importKbTheme`, `exportKbTheme`).

**TDD Steps:**
- [ ] Write failing tests for `ThemeSpec` (`effect`, `soundPack`, `animatedImage`, backward compat with M4a JSON), `KeyboardSettings` (5 keys + `effectiveKeyEffect`/`effectiveSoundPack` + volume clamping `0..100`), `SettingsRepository` persistence, and `ThemeRepository` animated GIF round-trip via `saveNew` + `exportKbTheme` + `importKbTheme` preserving exact GIF header bytes.
- [ ] Run `:core:data:testDebugUnitTest` to confirm RED.
- [ ] Implement changes in `ThemeSpec.kt`, `KbThemeArchive.kt`, `ThemeRepository.kt`, `KeyboardSettings.kt`, `SettingsRepository.kt`.
- [ ] Run full `:core:data:testDebugUnitTest` (confirm 100% GREEN) and commit.

---

### Task 2: Tổng hợp 4 bộ âm PCM WAV và `KeySoundPlayer` (`tools/soundgen/`, `:keyboard`)

**Files:**
- Create: `tools/soundgen/generate_sounds.py`
- Create: 12 WAV files in `android/keyboard/src/main/res/raw/snd_{mech,type,pop,drop}_{key,space,del}.wav`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/sound/KeySoundPlayer.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/sound/KeySoundPlayerTest.kt`

**Interfaces:**
- Consumes: `SoundPack` (Task 1).
- Produces:
  - `enum class KeySoundKind { STANDARD, SPACE, DELETE, ENTER }`
  - `class KeySoundPlayer(context: Context)` (holds ONLY `context.applicationContext`):
    - `fun play(pack: SoundPack, kind: KeySoundKind, volumePercent: Int, enabled: Boolean)`
    - `fun preload(pack: SoundPack)`
    - `fun release()`

**TDD Steps:**
- [ ] Write `tools/soundgen/generate_sounds.py` and run it to generate all 12 mono 16-bit 22050 Hz PCM WAV files in `android/keyboard/src/main/res/raw/` (verify each starts with `RIFF` and total size < 100 KB).
- [ ] Write failing Robolectric `KeySoundPlayerTest.kt` testing: disabled/zero-volume no-op, silent & vibrate `ringerMode` suppression, `SoundPack.SYSTEM` dispatches correct `AudioManager.FX_KEYPRESS_*` effect at volume, bundled packs load & play without crash and `release()` cleans up safely.
- [ ] Run `:keyboard:testDebugUnitTest --tests "vn.projectb.keyboard.sound.KeySoundPlayerTest"` (RED).
- [ ] Implement `KeySoundPlayer.kt`.
- [ ] Run `:keyboard:testDebugUnitTest` (GREEN) and commit.

---

### Task 3: `KeyEffectEngine`, `EffectOverlayView` và nền động trong `KeyboardBackgroundDrawable` (`:keyboard`)

**Files:**
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/effect/KeyEffectEngine.kt`
- Create: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/EffectOverlayView.kt`
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/theme/ResolvedKeyboardTheme.kt` (add `animatedImage`, `effect`, `soundPack`)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/theme/KeyboardBackgroundDrawable.kt` (add animated GIF/WebP decode via `ImageDecoder` on API 28+, `setAnimatedRunning(Boolean)`, API 26–27 fallback)
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/effect/KeyEffectEngineTest.kt`
- Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/view/EffectOverlayViewTest.kt`

**Interfaces:**
- Consumes: `KeyEffectType`, `SoundPack`, `ResolvedKeyboardTheme`, `BackgroundBitmapCache`, `FontCatalog`.
- Produces:
  - `class KeyEffectEngine` (fixed pools: 16 `Ripple`, 48 `Particle`, 12 `Glow`, `rgbPhase: Float`, `onKeyPress(...)`, `step(effect, nowMs): Boolean`, `clear()`, `hasActiveEffects: Boolean`).
  - `class EffectOverlayView(context: Context) : View(context)`:
    - `fun setTheme(theme: ResolvedKeyboardTheme)`
    - `fun setEffect(effect: KeyEffectType)`
    - `fun triggerKeyEffect(cx: Float, cy: Float, left: Float, top: Float, right: Float, bottom: Float)`
    - `fun showKeyPreview(label: String, left: Float, top: Float, right: Float, bottom: Float)`
    - `fun hideKeyPreview()`
    - `fun clearEffects()`
    - `onMeasure` matches `PopupOverlayView` (accepts ONLY `EXACTLY`, never inflates `AT_MOST`).
  - `KeyboardBackgroundDrawable.setAnimatedRunning(running: Boolean)`.

**TDD Steps:**
- [ ] Write failing JVM `KeyEffectEngineTest` (pool reuse/no overflow, ripple/particle/glow expiration returning `false`, `RGB_BORDER` returning `true` & advancing phase, `clear()` stops immediately) and Robolectric `EffectOverlayViewTest` (measure `AT_MOST` returns 0, `EXACTLY` draws all 6 effects + preview bubble without crash, `onVisibilityAggregated(false)` clears active effects).
- [ ] Confirm RED.
- [ ] Implement `KeyEffectEngine.kt`, `EffectOverlayView.kt`, and update `ResolvedKeyboardTheme.kt` + `KeyboardBackgroundDrawable.kt`.
- [ ] Run `:keyboard:testDebugUnitTest` (GREEN) and commit.

---

### Task 4: Nối `EffectOverlayView`, `KeySoundPlayer`, key preview và nền động vào `KeyboardView` & `ProjectBImeService` (`:keyboard`)

**Files:**
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/view/KeyboardView.kt` (add `var effectOverlay: EffectOverlayView?`, `var keyPreviewEnabled: Boolean = true`, emit key preview bubble on press when `KeyCode.CHAR` and `!state.maskCharacters`, trigger effect at pressed key coordinates, hide preview on up/cancel/popup/detach)
- Modify: `android/keyboard/src/main/kotlin/vn/projectb/keyboard/ime/ProjectBImeService.kt` (mount `EffectOverlayView` in root `FrameLayout` below `PopupOverlayView`, create & release `KeySoundPlayer`, play key sound in `onKey` and `onBackspace`, push theme & `effectiveKeyEffect` & `keyPopupEnabled`, control `themeBackground?.setAnimatedRunning(...)` in `onStartInputView`/`onWindowShown`/`onFinishInputView`/`onWindowHidden`/`onDestroy`)
- Modify Test: `android/keyboard/src/test/kotlin/vn/projectb/keyboard/ime/ProjectBImeServiceTest.kt`

**TDD Steps:**
- [ ] Add failing tests in `ProjectBImeServiceTest.kt`: `inputViewDoesNotExpandToAtMostWindowHeight` stays exact with `EffectOverlayView` mounted, `effectOverlay` hides key preview on password fields (`maskCharacters = true`) and shows it on normal fields, `KeySoundPlayer` plays sound when `soundEnabled = true` and stays silent when disabled, `destroyedServiceIsNotKeptAlive` passes after enabling effects & sound.
- [ ] Confirm RED.
- [ ] Wire `KeyboardView.kt` and `ProjectBImeService.kt`.
- [ ] Run full `:keyboard:testDebugUnitTest` and `:app:compileDebugKotlin` (GREEN), then commit.

---

### Task 5: Hoàn thiện `FeedbackScreen`, `SettingsSummaries` và nền động/hiệu ứng/âm thanh trong `ThemeEditorScreen` (`:app`)

**Files:**
- Modify: `android/app/src/main/kotlin/vn/projectb/app/FeedbackScreen.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/SettingsSummaries.kt`
- Modify: `android/app/src/main/kotlin/vn/projectb/app/ThemeEditorScreen.kt` (detect animated GIF/WebP via `ImageSniffer.sniff` on `Dispatchers.IO`, enforce <= 4 MB limit, show battery warning confirmation dialog, keep raw animated bytes as `editor-draft-*.gif`/`.webp` with `animatedImage = true` & `blurRadius = 0`; add default `effect` and `soundPack` pickers in General tab!)
- Modify Tests: `SettingsSummariesTest.kt`, `ProjectBAppTest.kt`

**TDD Steps:**
- [ ] Update `SettingsSummariesTest.kt` and add tests in `ProjectBAppTest.kt` verifying `FeedbackScreen` shows sound switch, sound pack choices, volume slider, key popup switch, effect picker, haptics switch (and NO `"sắp có"` text), and `ThemeEditorScreen` General tab displays effect & sound pack pickers.
- [ ] Confirm RED.
- [ ] Implement `FeedbackScreen.kt`, `SettingsSummaries.kt`, and `ThemeEditorScreen.kt` updates.
- [ ] Run `:app:testDebugUnitTest` and `:app:testReleaseUnitTest` (GREEN), then commit.


---

## Kết quả kiểm thử M4b (2026-12-05)
- Toàn bộ 5 module (`:core:vietnamese` 59/59, `:core:suggest` 114/114, `:core:data` 110/110, `:keyboard` 452/452, `:app` 51/51 — **786/786** test duy nhất, 613 test Android chạy sạch trên cả Debug & Release) + `assembleDebug` + `assembleRelease` + `lintVitalRelease` **BUILD SUCCESSFUL (`exit 0`)**.
- APK debug: **14,38 MB** (`15.082.025` byte); APK release: **10,25 MB** (`10.751.665` byte); 12 tệp WAV tổng **22,6 KB**.
- Kiểm duyệt toàn nhánh đạt sau commit sửa `3c725dc`.
