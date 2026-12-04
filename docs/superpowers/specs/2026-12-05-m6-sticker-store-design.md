# M6: Kho sticker/GIF đầy đủ, `:core:network`, Cửa hàng & Hỗ trợ Telegram/WhatsApp — Thiết kế

- Ngày: 2026-12-05
- Cơ sở: [thiết kế tổng thể §2.1, §2.3, §7, §9](2026-12-03-vietnamese-keyboard-design.md), kế thừa M6a (`feat/m6a-sticker-gif`), M4a (`feat/m4a-themes`), M4b (`feat/m4b-effects-sound`) và khớp 1-1 với API server M5 (`/api/keyboard/v1/*`).
- Nhánh: `feat/m6-sticker-store`

## 1. Phạm vi

Hoàn thiện toàn bộ tính năng sticker/GIF & cửa hàng trên app Android theo thiết kế tổng thể:
1. **Module mới `:core:network` (Kotlin JVM + Ktor Client + kotlinx.serialization):**
   - Client gọi đầy đủ `/api/keyboard/v1/*`: `themes`, `themes/:slug`, `packs`, `packs/:slug`, `gifs/search`, `gifs/trending`, `POST .../download`.
   - Hỗ trợ `ETag` (`If-None-Match` → `304`), lưu cache JSON trên đĩa để hiển thị danh mục khi mất mạng kèm thông báo rõ ràng.
   - Bộ tải tệp có kiểm tra `sha256` theo từng khối byte trong lúc ghi ra tệp tạm; nếu sai `sha256` thì **xoá tệp ngay** và trả lỗi `HashMismatch`.
2. **Nâng cấp `:core:data` (CSDL Room v4 → v5 + WorkManager + Thống kê dung lượng):**
   - `Migration(4, 5)` bảo toàn 100% dữ liệu người dùng từ v4:
     - Mở rộng `media_item`: thêm `name`, `remoteId`, `previewUrl`, `fullUrl`, `isFavorite`; mở rộng `MediaSource` (`LOCAL_IMPORT`, `SERVER`, `GIPHY`, `KLIPY`); chuyển `localPath` và `sha256` sang nullable (`localPath == null` nghĩa là chỉ đánh dấu online, có giá trị nghĩa là đã tải offline); giữ chỉ mục duy nhất trên `sha256` và thêm chỉ mục duy nhất trên `(source, remoteId)`.
     - Thêm 4 bảng: `pack`, `pack_item` (một mục thuộc được nhiều bộ), `tag`, `item_tag`.
   - Thêm cài đặt `serverBaseUrl` (mặc định `https://keyboard.tam003.cloud`, người dùng đổi được cho server tự host) và `wifiOnlyDownload` (`Boolean`, mặc định `false`) vào DataStore `KeyboardSettings`.
   - `PackRepository`, `TagRepository`, `MediaRepository` mở rộng (tìm theo tên/tag, đổi trạng thái đánh dấu ↔ tải về ↔ xoá file giữ đánh dấu, xoá hàng loạt, đổi tên/sắp xếp bộ & mục).
   - **Tải về qua WorkManager (`MediaDownloadWorker`, `ThemeDownloadWorker`, `DownloadScheduler`):** tự thử lại khi lỗi mạng tạm thời, tôn trọng tuỳ chọn chỉ tải Wi-Fi (`NetworkType.UNMETERED`), kiểm tra `sha256` trước khi ghi nhận vào `MediaRepository` hoặc `ThemeRepository.importKbTheme`.
   - **`StorageStats` & dọn dẹp:** tính tổng dung lượng (sticker/GIF đã tải, chủ đề tự tạo, bộ nhớ đệm xem trước/gửi), dung lượng theo từng bộ, nút xoá bộ nhớ đệm và nút xoá tệp tải từ server (giữ đánh dấu online).
3. **Nâng cấp `:keyboard` (Gửi Telegram/WhatsApp + Bảng Sticker/GIF đầy đủ):**
   - **Gửi sticker thật cho Telegram & WhatsApp (§2.3):**
     - `MediaSendPlan`: với sticker WebP tĩnh (`kind == STICKER`, `mime == "image/webp"`), nếu ô nhập nhận `image/webp.wasticker` (WhatsApp) thì ưu tiên gửi `image/webp.wasticker` kèm căn khung vuông `512×512` WebP nền trong suốt trong `cache/send/`; nếu ô nhập nhận `image/webp` (Telegram, Zalo, Messenger) thì gửi nguyên `image/webp` giữ kênh alpha trong suốt; nếu chỉ nhận `image/png` thì đổi sang PNG nền trong suốt; không nhận ảnh thì mở bảng chia sẻ.
   - **Gửi mục online:** chạm mục `localPath == null` sẽ tải `fullUrl` về `cache/send/` ngoài luồng chính (có kiểm tra `sha256` nếu là mục `SERVER`), kiểm tra phiên ô nhập còn khớp rồi gửi qua `commitContent`.
   - **Cache ảnh xem trước trên đĩa (`OnlinePreviewCache`):** cache theo `sha256(url)` trong `cacheDir/preview/` (giới hạn 50 MB LRU, giải phóng bộ nhớ trong `onTrimMemory`, dùng chung bởi bảng trên bàn phím và các màn hình Compose).
   - **Bảng `StickerPanelView` mới & `MediaSearchBar`:**
     - Thanh tab: **Gần đây**, **Yêu thích**, từng **Bộ (Pack)** theo `sortOrder`, **Tìm GIF**.
     - Thanh tìm kiếm trên bàn phím (`MediaSearchBar`, cùng cơ chế với `EmojiSearchBar` — không ghi vào ô nhập của app khác): tìm theo tên/tag trong kho (không gửi lên mạng) hoặc tìm GIF trực tuyến (chỉ gửi từ khoá người dùng tự nhập ở chế độ Tìm GIF, kèm dòng ghi nguồn `Powered by GIPHY` / `Powered by KLIPY`).
     - Nhấn giữ mục trong kho mở menu ngữ cảnh: **Yêu thích / Bỏ yêu thích**, **Thêm vào bộ**, **Gắn tag**, **Tải về máy** (chỉ bật với mục `SERVER` chưa tải — mục Giphy/Klipy chỉ đánh dấu theo điều khoản API) hoặc **Xoá file (giữ đánh dấu)**, **Xoá khỏi kho**.
     - Nhấn giữ kết quả ở tab **Tìm GIF** để đánh dấu vào kho cá nhân (`localPath = null`).
4. **Nâng cấp `:app` (Cửa hàng + Kho của tôi + Màn hình Dung lượng):**
   - Thêm tab gốc **Cửa hàng** (`Routes.STORE`) trên thanh điều hướng dưới (cùng **Chủ đề** và **Cài đặt**), giữ nguyên lối vào **Sticker và GIF** và thêm mục **Dung lượng** (`Routes.STORAGE`) trong Cài đặt & Kho của tôi.
   - **Cửa hàng (`StoreScreen`):** 3 phân mục (`Chủ đề`, `Bộ sticker/GIF`, `Tìm GIF`), hiện banner cảnh báo khi mất mạng & hiển thị danh mục từ cache đĩa, xem chi tiết bộ, đánh dấu nhanh (online, 0 MB) hoặc tải toàn bộ qua WorkManager, cài đặt URL máy chủ & công tắc chỉ tải khi có Wi-Fi.
   - **Kho của tôi (`StickerScreen` nâng cấp):** giữ nút `"Nhập từ máy"` và nhãn rỗng tương thích M6a; thêm lọc (`Tất cả`, `Yêu thích`, `Đã tải`, `Online`, từng bộ), ô tìm kiếm theo tên/tag, quản lý bộ (tạo/đổi tên/xoá/sắp xếp bộ, sắp xếp mục trong bộ), chế độ chọn nhiều mục (chuyển bộ, gắn tag, xoá), hộp thoại chi tiết mục (sửa tên/tag, tải về hoặc xoá file giữ đánh dấu).
   - **Dung lượng (`StorageScreen`):** hiển thị tổng dung lượng, chia theo nhóm (Sticker & GIF, Chủ đề, Bộ nhớ đệm), chia theo từng bộ, nút dọn bộ nhớ đệm và xoá file giữ đánh dấu.

## 2. Quyền riêng tư & An toàn

- Thêm `<uses-permission android:name="android.permission.INTERNET" />` và `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` trong `app/src/main/AndroidManifest.xml`.
- **Không bao giờ gửi nội dung đang gõ lên mạng.** Chỉ từ khoá người dùng tự gõ khi đang ở chế độ **Tìm GIF** mới gọi `/api/keyboard/v1/gifs/search`.
- **Direct Boot:** toàn bộ kho sticker/pack/tag và thao tác tải nền chỉ mở khi `UserManager.isUserUnlocked`.
- **Điều khoản GIPHY / Klipy:** các mục nguồn `GIPHY` / `KLIPY` có `allowOfflineDownload = false` → chỉ đánh dấu online (`localPath = null`), tải tạm vào `cache/send/` khi người dùng chạm gửi và tự dọn sau 24 giờ, luôn hiển thị ghi nguồn `Powered by GIPHY` / `Powered by KLIPY`.
- **An toàn URL:** chỉ chấp nhận URL `https://` hoặc `http://` hợp lệ (từ chối `file://`, `content://`, `javascript:` khi nhận dữ liệu từ server).

## 3. Kiểm thử

- `:core:network` (JVM thuần): `MockEngine` kiểm tra toàn bộ endpoint `/api/keyboard/v1/*`, ETag `304`, fallback offline cache, lỗi 502/503 tiếng Việt, tải tệp khớp `sha256` và xoá ngay tệp khi sai `sha256`.
- `:core:data` (Robolectric + Room): test `Migration(4, 5)` giữ nguyên bản ghi M6a, test `MediaRepository`/`PackRepository`/`TagRepository` (đánh dấu → tải về → xoá file giữ đánh dấu, đa bộ, lọc tag/tên, thống kê dung lượng), test `MediaDownloadWorker` & `ThemeDownloadWorker` với `WorkManagerTestInitHelper`.
- `:keyboard` (JVM + Robolectric): test `MediaSendPlan` cho WhatsApp `image/webp.wasticker` & Telegram transparent `image/webp`, `MediaSender` pad vuông `512×512` & gửi mục online, `StickerPanelView` tabs/search/long-press menu/attribution.
- `:app` (Compose + Robolectric Debug & Release): test `StoreScreen`, `StickerScreen` (Kho của tôi: lọc/chọn nhiều/bộ/tag), `StorageScreen` (hiển thị & dọn cache) + toàn bộ bài test hồi quy M1–M4b + `assembleDebug` + `assembleRelease` + `lintVitalRelease`.
