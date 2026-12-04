# M5: Module `keyboard` trong `tam003` — Thiết kế

- Ngày: 2026-12-05
- Cơ sở: [thiết kế tổng thể §8](2026-12-03-vietnamese-keyboard-design.md#8-server-module-keyboard-trong-tam003)
- Kho đích: `tam003` (nhánh `feat/m5-keyboard-module` tạo từ `main`, worktree tách biệt hoàn toàn khỏi thay đổi chưa commit của `game_localization`)
- Phụ thuộc ngược với Android: hợp đồng JSON của `/api/keyboard/v1/*` và cấu trúc `.kbtheme` khớp 1-1 với M4a/M4b (`ThemeSpec.kt`, `KbThemeArchive.kt`) và được tiêu thụ bởi `:core:network` ở M6.

## 1. Phạm vi

Xây dựng module `keyboard` hoàn chỉnh trong `tam003`:
1. **Đăng ký module & phân quyền:** module `keyboard` (subdomain `keyboard.<host>`, schema `tools`), 4 quyền quản trị chuẩn (`keyboard.members.manage`, `keyboard.roles.manage`, `keyboard.settings.manage`, `keyboard.menus.manage`) + quyền nội dung (`keyboard.content.manage`), 4 cấu hình module (`keyboard.gif.provider`, `keyboard.gif.giphy_api_key`, `keyboard.gif.klipy_api_key`, `keyboard.upload.max_mb`), loại tag `core.tag_types` (`keyboard_tag`), đủ menu và quyền menu qua migration SQL.
2. **Cơ sở dữ liệu (schema `tools`):** `keyboard_themes`, `keyboard_packs`, `keyboard_pack_items` với cột audit chuẩn (`withTimezone: true`) và soft-delete (`is_deleted = false`). File lưu bằng `Storage` của framework + bảng `core.files` (`module_code = 'keyboard'`), phục vụ qua `/storage/keyboard/:folder/:filename` với kiểm tra trạng thái xuất bản / quyền quản trị.
3. **API công khai `/api/keyboard/v1`:** đặt **ngoài** nhóm middleware `api` (tránh CSRF cookie), không cần đăng nhập, có giới hạn tần suất (rate limit theo IP hash), hỗ trợ `ETag` / `If-None-Match` → `304`, trả lỗi thống nhất qua `ApiResponse` tiếng Việt:
   - `GET /api/keyboard/v1/themes`, `GET /api/keyboard/v1/themes/:slug`
   - `GET /api/keyboard/v1/packs?kind=sticker|gif`, `GET /api/keyboard/v1/packs/:slug`
   - `GET /api/keyboard/v1/gifs/search?q=&provider=&limit=&cursor=`
   - `GET /api/keyboard/v1/gifs/trending?provider=&limit=&cursor=`
   - `POST /api/keyboard/v1/themes/:slug/download`
   - `POST /api/keyboard/v1/packs/:slug/download`
4. **API quản trị `/api/keyboard-admin/*`:** đặt trong nhóm `api` (CSRF + cookie phiên), middleware `RequireAuthMiddleware` + kiểm tra quyền `keyboard.content.manage` + giới hạn dung lượng upload `KeyboardPayloadLimit` (32 MB, hạn mức thực theo cài đặt `keyboard.upload.max_mb`), CRUD theme (upload `.kbtheme` có kiểm tra cấu trúc ZIP + ảnh xem trước + tag + sắp xếp + trạng thái), CRUD bộ sticker/GIF (ảnh bìa, upload nhiều tệp cùng lúc, sắp xếp lại mục, xoá mục, tag, trạng thái).
5. **Giao diện quản trị & trang chủ module:**
   - `keyboard.<host>/` (`KeyboardHomePage`): trang giới thiệu ngắn + lối tắt quản trị.
   - `keyboard.<host>/quan-tri`: `AdminDashboardPage` (hiển thị bộ đếm chủ đề & bộ sticker đã xuất bản) + 4 trang hệ thống chuẩn (`/quan-tri/nguoi-dung`, `/vai-tro`, `/cau-hinh`, `/menu`).
   - `keyboard.<host>/quan-tri/chu-de` (`KeyboardThemesAdminPage`): quản lý chủ đề, upload `.kbtheme` + ảnh xem trước, đổi trạng thái, sắp xếp, gắn tag.
   - `keyboard.<host>/quan-tri/bo-sticker` (`KeyboardPacksAdminPage`): quản lý bộ sticker/GIF, upload nhiều mục, sắp xếp thứ tự mục, xoá mục, đổi trạng thái, gắn tag.

## 2. Lược đồ CSDL (migration `0069_keyboard_module.sql`)

Tất cả bảng đặt trong schema `tools`, cột thời gian dùng `timestamp with time zone`:

- **`tools.keyboard_themes`:**
  - `id` uuid PK
  - `slug` text NOT NULL (unique index trên `is_deleted = false`, regex `^[a-z0-9]+(?:-[a-z0-9]+)*$`)
  - `name` text NOT NULL
  - `description` text DEFAULT `''` NOT NULL
  - `preview_file_id` uuid NULL → `core.files(id)` ON DELETE SET NULL
  - `package_file_id` uuid NOT NULL → `core.files(id)` ON DELETE RESTRICT
  - `package_sha256` text NOT NULL (check `^[a-f0-9]{64}$`)
  - `package_size_bytes` integer NOT NULL (check `> 0`)
  - `version` integer DEFAULT 1 NOT NULL (check `>= 1`)
  - `min_app_version` integer DEFAULT 1 NOT NULL (check `>= 1`)
  - `status` text DEFAULT `'draft'` NOT NULL (check `IN ('draft','published','hidden')`)
  - `sort_order` integer DEFAULT 0 NOT NULL
  - `download_count` integer DEFAULT 0 NOT NULL (check `>= 0`)
  - `...buildAuditColumns({ withTimezone: true })`

- **`tools.keyboard_packs`:**
  - `id` uuid PK
  - `slug` text NOT NULL (unique index trên `is_deleted = false`)
  - `name` text NOT NULL
  - `description` text DEFAULT `''` NOT NULL
  - `cover_file_id` uuid NULL → `core.files(id)` ON DELETE SET NULL
  - `kind` text NOT NULL (check `IN ('sticker','gif')`)
  - `version` integer DEFAULT 1 NOT NULL (check `>= 1`)
  - `status` text DEFAULT `'draft'` NOT NULL (check `IN ('draft','published','hidden')`)
  - `sort_order` integer DEFAULT 0 NOT NULL
  - `download_count` integer DEFAULT 0 NOT NULL (check `>= 0`)
  - `...buildAuditColumns({ withTimezone: true })`

- **`tools.keyboard_pack_items`:**
  - `id` uuid PK
  - `pack_id` uuid NOT NULL → `tools.keyboard_packs(id)` ON DELETE CASCADE
  - `file_id` uuid NOT NULL → `core.files(id)` ON DELETE RESTRICT
  - `mime` text NOT NULL (check `IN ('image/webp','image/png','image/jpeg','image/gif')`)
  - `width` integer NOT NULL (check `> 0`)
  - `height` integer NOT NULL (check `> 0`)
  - `size_bytes` integer NOT NULL (check `> 0`)
  - `sha256` text NOT NULL (check `^[a-f0-9]{64}$`)
  - `sort_order` integer DEFAULT 0 NOT NULL
  - `...buildAuditColumns({ withTimezone: true })`

- **Tag:** sử dụng `core.tag_types` (`code = 'keyboard_tag'`), `core.tags`, `core.tag_maps` (`module_code = 'keyboard'`, `target_type` = `'keyboard_theme'` | `'keyboard_pack'`). Mọi truy vấn tag đều lọc `tags.type_code = 'keyboard_tag'` và `is_deleted = false`.
- **File:** lưu qua `Storage.getInstance().putFile('keyboard/themes', ...)` hoặc `'keyboard/packs'`, ghi vào `core.files` (`module_code = 'keyboard'`). Thêm `'keyboard'` vào `Kernel.protectedStorageFolders` và đăng ký route `GET /storage/keyboard/:folder/:filename` (`KeyboardMediaController`) trước `/storage/:folder/:filename` để phục vụ công khai tệp thuộc mục `published` và cho phép quản trị viên xem trước mục `draft`/`hidden`.

## 3. Kiểm tra tệp tải lên & `.kbtheme`

Hàm thuần nằm ở `src/Shared/keyboard/`:
- **Nhận dạng định dạng theo nội dung file (`magic.ts`):** kiểm tra magic bytes (KHÔNG tin phần mở rộng hay `Content-Type` do client gửi):
  - ZIP: `50 4B 03 04`
  - PNG: `89 50 4E 47 0D 0A 1A 0A`
  - JPEG: `FF D8 FF`
  - GIF: `GIF87a` / `GIF89a`
  - WebP: `RIFF....WEBP`
- **Kiểm tra `.kbtheme` (`kbtheme.ts`):** giải nén an toàn bằng parser ZIP thuần TypeScript + `node:zlib.inflateRawSync(..., { maxOutputLength })`:
  - Khớp 1-1 giới hạn Android: tối đa 10 tệp (`MAX_ENTRIES = 10`), đường dẫn một phân đoạn hợp lệ (cấm `/`, `\`, `..`, `.`, `\0`, rỗng, > 64 ký tự), cấm trùng tên tệp, `theme.json` <= 64 KB, ảnh nền <= 4 MB, tổng byte giải nén thực <= 8 MB (chống zip bomb bất kể kích thước khai báo trong header).
  - Yêu cầu có `theme.json` UTF-8 hợp lệ, `formatVersion === 1`, khớp schema `ThemeSpec` (hỗ trợ cả trường M4b `animatedImage`, `effect`, `soundPack`, cho phép trường mở rộng chưa biết).
  - Nếu `background.type === 'IMAGE'`, bắt buộc tệp `background.imageFile` tồn tại trong gói, không trùng `theme.json`, và magic bytes phải là ảnh hợp lệ (`image/webp`, `image/png`, `image/jpeg`, `image/gif`; riêng `animatedImage === true` chấp nhận `image/gif` hoặc `image/webp`).
- **Tệp sticker/GIF trong pack:**
  - `kind === 'sticker'`: chấp nhận `image/webp`, `image/png`, `image/jpeg` (và `image/webp` động nếu cần).
  - `kind === 'gif'`: chấp nhận `image/gif`, `image/webp`.
  - Đọc `width`/`height` thực bằng `sharp(buf).metadata()` (hoặc bộ đọc header dự phòng khi test không có ảnh đầy đủ), tính `sha256` hex chữ thường 64 ký tự, đối chiếu kích thước với cấu hình `keyboard.upload.max_mb` (mặc định 8 MB).

## 4. Hợp đồng API công khai `/api/keyboard/v1`

Tất cả phản hồi đều bọc trong `ApiResponse.ok(data)` / `ApiResponse.fail(code, message)`.

- **`GET /api/keyboard/v1/themes`:** query `q?`, `tag?`, `page?`, `perPage?` (mặc định 50, tối đa 100). Trả danh sách `published` sắp xếp theo `sort_order ASC, updated_at DESC`:
  ```json
  {
    "items": [{
      "id": "...", "slug": "pastel-sakura", "name": "Anh đào", "description": "...",
      "previewUrl": "/storage/keyboard/themes/...", "packageUrl": "/storage/keyboard/themes/...",
      "packageSha256": "...", "packageSizeBytes": 123456,
      "version": 1, "minAppVersion": 1, "downloadCount": 42,
      "tags": ["pastel", "sáng"], "updatedAt": "2026-12-05T00:00:00.000Z"
    }],
    "total": 1, "page": 1, "perPage": 50
  }
  ```
- **`GET /api/keyboard/v1/themes/:slug`:** chi tiết 1 theme `published` (404 nếu không có hoặc không `published`).
- **`GET /api/keyboard/v1/packs`:** query `kind?` (`sticker`|`gif`), `q?`, `tag?`, `page?`, `perPage?`. Trả danh sách bộ `published` kèm `itemCount`, `coverUrl`, `tags`, và `previewItems` (tối đa 4 mục đầu).
- **`GET /api/keyboard/v1/packs/:slug`:** chi tiết 1 bộ `published` kèm đầy đủ mảng `items` (`id`, `url`, `mime`, `width`, `height`, `sizeBytes`, `sha256`, `sortOrder`).
- **`GET /api/keyboard/v1/gifs/search` & `/gifs/trending`:**
  - Đọc `keyboard.gif.provider` (`giphy`|`klipy`) hoặc query `provider` hợp lệ; đọc API key bí mật tương ứng qua `SettingService.getSecret(..., { moduleCode: 'keyboard' })` (tạo instance mới mỗi yêu cầu).
  - Thiếu API key → HTTP `503` (`GIF_PROVIDER_UNCONFIGURED`, `"Chưa cấu hình nhà cung cấp GIF."`).
  - Lỗi mạng/HTTP từ nhà cung cấp → HTTP `502` (`GIF_PROVIDER_ERROR`, `"Không thể tải GIF từ nhà cung cấp."`).
  - Cache ngắn trong bộ nhớ (TTL 120s cho search, 300s cho trending, giới hạn 200 khóa theo LRU đơn giản).
  - Chuẩn hoá đầu ra thống nhất:
    ```json
    {
      "provider": "giphy",
      "attribution": { "name": "GIPHY", "text": "Powered by GIPHY", "url": "https://giphy.com" },
      "allowOfflineDownload": false,
      "nextCursor": "25",
      "items": [{
        "remoteId": "giphy:abc123",
        "title": "Happy cat",
        "previewUrl": "https://...",
        "fullUrl": "https://...",
        "mime": "image/gif",
        "width": 480,
        "height": 360,
        "sizeBytes": 512000
      }]
    }
    ```
    *Ghi chú điều khoản:* Cả GIPHY API Terms và Klipy API Terms cấm lưu trữ vĩnh viễn nội dung GIF về bộ nhớ máy người dùng ngoài cache tạm, nên mặc định `allowOfflineDownload: false` — Android M6 chỉ cho phép đánh dấu online với mục Giphy/Klipy và hiển thị đúng chuỗi ghi nguồn `attribution.text`!
- **`POST /api/keyboard/v1/themes/:slug/download` & `/packs/:slug/download`:**
  - Chống spam theo IP: khóa `HMAC-SHA256(APP_KEY, "kb-dl:<kind>:<slug>:<ip>")`, giới hạn 1 lượt tăng mỗi 10 phút trên mỗi IP + slug (vẫn trả `200` với `counted: false` và `downloadCount` hiện tại khi lặp lại để client không coi là lỗi).
- **ETag & Rate limit:**
  - Các endpoint `GET /themes`, `/themes/:slug`, `/packs`, `/packs/:slug` tính weak/strong `ETag` từ hash SHA-256 rút gọn của payload JSON và trả `304 Not Modified` nếu `If-None-Match` khớp (`Cache-Control: public, max-age=60, must-revalidate`).
  - Mọi endpoint công khai giới hạn tần suất theo IP (120 req/phút cho catalog, 60 req/phút cho GIF proxy/download) thông qua `accountRateLimiter`.

## 5. Chiến lược kiểm thử

1. **Hàm thuần (`tests/server/KeyboardValidation.test.ts`):** kiểm tra magic-byte sniffer, `.kbtheme` ZIP validator (hợp lệ tĩnh/động, zip slip `../`, đường dẫn thư mục, vượt 10 tệp, trùng tên tệp, `theme.json` > 64 KB, zip bomb > 8 MB, `formatVersion != 1`, thiếu ảnh nền khai báo, ảnh giả mạo magic bytes), bộ chuẩn hoá Giphy & Klipy, slug/status/tag validator.
2. **Schema & migration (`tests/server/KeyboardSchema.test.ts`):** xác minh migration `0069_keyboard_module.sql` khai đủ 3 bảng `tools.*`, cột thời gian `with time zone`, module `keyboard`, `core.tag_types` (`keyboard_tag`), 5 quyền, 7 menu + ánh xạ quyền, 4 cấu hình.
3. **Controller & Route (`tests/server/KeyboardPublicApi.test.ts`, `tests/server/KeyboardAdminApi.test.ts`):** test toàn bộ endpoint công khai (200/304 ETag, 404, 429 rate limit, 502 upstream error, 503 missing key, download dedup, xác nhận nằm ngoài nhóm CSRF `api`) và endpoint quản trị (401/403 khi thiếu quyền, CRUD theme/pack, upload `.kbtheme` lỗi → 422, sắp xếp mục).
4. **Hồi quy toàn bộ repo `tam003`:** `npm run icons:subset`, `npm run routes:build`, `npm run typecheck`, `npm test` (gồm `MenuRoutes.test.ts`, `UiBarrelImports.test.ts`, `AppLazyLayouts.test.ts`, `JsonbColumn.test.ts`, `ModuleAdmin.test.ts`, `ModuleAdminScope.test.ts`), và `npm run build`.
