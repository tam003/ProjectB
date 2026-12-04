# M6: Kế hoạch triển khai Android (Kho sticker/GIF, `:core:network`, Cửa hàng, Telegram/WhatsApp)

- Spec: [2026-12-05-m6-sticker-store-design.md](../specs/2026-12-05-m6-sticker-store-design.md)
- Nhánh: `feat/m6-sticker-store` (tạo từ `feat/m5-server-docs`)
- Lưu ý môi trường Windows: luôn đặt `$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.10"` trước mọi lệnh `.\gradlew.bat`.

## Danh sách tác vụ

### Task 1: Module `:core:network` (Ktor Client + ETag + Offline Disk Cache + Verified SHA-256 Downloader)
- Cập nhật `android/gradle/libs.versions.toml` thêm Ktor (`ktor-client-core`, `ktor-client-okhttp`, `ktor-client-mock`) và WorkManager (`androidx-work-runtime-ktx`, `androidx-work-testing`).
- Thêm `:core:network` vào `android/settings.gradle.kts` và tạo `android/core/network/build.gradle.kts` (Kotlin JVM + Serialization).
- Viết `KeyboardApiModels.kt`, `CatalogDiskCache.kt`, `FileVerifier.kt`, `KeyboardApiClient.kt` (hỗ trợ `/api/keyboard/v1/*`, ETag `304`, offline cache fallback, tải tệp có kiểm tra `sha256` và tự xoá nếu lệch hash, chặn URL scheme không phải `http`/`https`).
- Viết bộ unit test JVM thuần (`KeyboardApiClientTest.kt`, `FileVerifierTest.kt`) với `MockEngine`.

### Task 2: `:core:data` — Room v4 → v5 Migration, Pack/Tag/Media Repositories, Settings & WorkManager Downloads
- Cập nhật `MediaItem.kt` (`MediaSource` thêm `SERVER`, `GIPHY`, `KLIPY`; `name`, `remoteId`, `previewUrl`, `fullUrl`, `isFavorite`; `localPath: String?`, `sha256: String?`).
- Tạo `PackEntity.kt` (`PackSource`, `PackEntity`, `PackItemCrossRef`), `TagEntity.kt` (`TagEntity`, `ItemTagCrossRef`), `PackDao.kt`, `TagDao.kt`, `PackRepository.kt`, `TagRepository.kt`, `StorageStats.kt`.
- Cập nhật `MediaDao.kt`, `MediaRepository.kt`, `MediaImporter.kt`, `KeyboardDatabase.kt` (version = 5, manual `MIGRATION_4_5`, xuất schema `5.json`), `UserData.kt` (gắn `packs`, `tags`, `storageStats`, đăng ký `.addMigrations(KeyboardDatabase.MIGRATION_4_5)`).
- Thêm `serverBaseUrl` & `wifiOnlyDownload` vào `KeyboardSettings.kt` và `SettingsRepository.kt`.
- Viết `MediaDownloadWorker.kt`, `ThemeDownloadWorker.kt`, `DownloadScheduler.kt` (WorkManager với `NetworkType.UNMETERED` khi bật Wi-Fi-only, kiểm tra `sha256`, xoá file nếu lỗi hash, tự thử lại khi lỗi mạng tạm).
- Viết test trong `:core:data`: `Migration4To5Test.kt`, `PackTagMediaRepositoryTest.kt`, `StorageStatsTest.kt`, `DownloadWorkerTest.kt`.

### Task 3: `:keyboard` — Hỗ trợ Telegram/WhatsApp, Online Preview Cache, `MediaSearchBar`, nâng cấp `StickerPanelView` & `ProjectBImeService`
- Cập nhật `MediaSendPlan.kt` ưu tiên `image/webp.wasticker` cho sticker WebP tĩnh (WhatsApp) và giữ `image/webp` nền trong suốt (Telegram).
- Cập nhật `MediaSender.kt`: căn vuông `512×512` WebP cho `wasticker` trong `cache/send/`, thêm `prepareOnline(...)` tải mục online vào `cache/send/` ngoài luồng chính (có kiểm tra `sha256` nếu có).
- Thêm `OnlinePreviewCache.kt` (`cacheDir/preview/` LRU 50 MB + `clear()` + `onTrimMemory`), nâng cấp `ThumbnailCache` hỗ trợ cả file cục bộ và URL xem trước online.
- Thêm `MediaSearchBar.kt` (cùng mẫu `EmojiSearchBar.kt`, hỗ trợ 2 chế độ tìm trong kho và tìm GIF trực tuyến).
- Nâng cấp `StickerPanelView.kt`: tab `Gần đây`, `Yêu thích`, từng `Pack`, `Tìm GIF`; banner ghi nguồn GIPHY/Klipy; nhấn giữ mở menu ngữ cảnh (yêu thích, thêm vào bộ, gắn tag, tải về / xoá file giữ đánh dấu, xoá khỏi kho).
- Nối toàn bộ vào `ProjectBImeService.kt` (kèm `onTrimMemory`, bảo vệ Direct Boot, giữ nguyên hiệu năng và không làm rò service).
- Viết/cập nhật test trong `:keyboard`: `MediaSendPlanTest.kt`, `MediaSenderTest.kt`, `StickerPanelViewTest.kt`, `OnlinePreviewCacheTest.kt`.

### Task 4: `:app` — Màn hình Cửa hàng (`StoreScreen`), nâng cấp Kho của tôi (`StickerScreen`), Màn hình Dung lượng (`StorageScreen`) & Manifest
- Thêm quyền `INTERNET` & `ACCESS_NETWORK_STATE` vào `android/app/src/main/AndroidManifest.xml`, cập nhật `media_paths.xml` nếu cần.
- Cập nhật `Routes.kt`, `AppIcons.kt`, `ProjectBApp.kt` (tab gốc `Cửa hàng`, `Chủ đề`, `Cài đặt` + màn hình `Routes.STORAGE`), `HomeScreen.kt` (thêm mục `Dung lượng`), `SettingsSummaries.kt`.
- Tạo `StoreScreen.kt` (Chủ đề / Bộ sticker & GIF / Tìm GIF, banner offline cache, tải theme `.kbtheme`, đánh dấu/tải bộ, ghi nguồn GIF, hộp thoại cài đặt URL server + chỉ tải Wi-Fi).
- Nâng cấp `StickerScreen.kt` (Kho của tôi: giữ tương thích nút `"Nhập từ máy"` + trạng thái rỗng, lọc theo Tất cả/Yêu thích/Đã tải/Online/Bộ, tìm kiếm tên/tag, quản lý bộ & sắp xếp thứ tự, chế độ chọn nhiều mục, chi tiết sửa tên/tag/tải về/xoá file giữ đánh dấu).
- Tạo `StorageScreen.kt` (tổng dung lượng, phân rã theo loại & theo từng bộ, dọn bộ nhớ đệm, xoá tệp tải từ server giữ đánh dấu, công tắc Wi-Fi-only).
- Viết test Compose + Robolectric trong `:app` (`StoreScreenTest.kt`, `StorageScreenTest.kt`, mở rộng `ProjectBAppTest.kt`).

### Task 5: Rà soát toàn nhánh M6, sửa phát hiện, kiểm thử đầy đủ & cập nhật thiết kế tổng thể
- Chạy review toàn nhánh `feat/m6-sticker-store` với `code-reviewer`.
- Sửa toàn bộ phát hiện Critical/Important.
- Chạy kiểm thử đầy đủ trên commit cuối cùng (`:core:vietnamese:test`, `:core:suggest:test`, `:core:network:test`, `testDebugUnitTest`, `testReleaseUnitTest`, `assembleDebug`, `assembleRelease`, `lintVitalRelease`).
- Cập nhật trạng thái M5 & M6 trong `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md`.
