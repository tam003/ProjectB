# M5: Kế hoạch triển khai module `keyboard` trong `tam003`

- Spec: [2026-12-05-m5-keyboard-server-design.md](../specs/2026-12-05-m5-keyboard-server-design.md)
- Worktree làm việc: `C:\Users\Tam003\.config\superpowers\worktrees\tam003\feat-m5-keyboard` (nhánh `feat/m5-keyboard-module`)
- Không đụng tới bất kỳ file nào trong `e:\Personal Project\tam003` (giữ nguyên 100% phần `game_localization` chưa commit).

## Danh sách tác vụ

### Task 1: Schema Drizzle, Migration `0069_keyboard_module.sql` và đăng ký module hệ thống
- Thêm 3 bảng `keyboard_themes`, `keyboard_packs`, `keyboard_pack_items` vào `src/App/Models/schema.ts` (schema `tools`, `buildAuditColumns({ withTimezone: true })`, CHECK constraints, partial unique indexes trên `is_deleted = false`).
- Chạy `npm run db:generate -- --name keyboard_module` (hoặc tạo `drizzle/0069_keyboard_module.sql` + cập nhật `drizzle/meta/_journal.json` & `drizzle/meta/0069_snapshot.json`) rồi nối thêm phần SQL seed:
  - `INSERT INTO "sys"."modules"` cho `keyboard` (`subdomain = 'keyboard'`, `route_path = '/ban-phim'`, `module_schema = 'tools'`).
  - `INSERT INTO "core"."tag_types"` cho `keyboard_tag`.
  - `INSERT INTO "auth"."permissions"` cho 5 quyền (`keyboard.members.manage`, `keyboard.roles.manage`, `keyboard.settings.manage`, `keyboard.menus.manage`, `keyboard.content.manage`) + gán vào vai trò siêu quản trị nếu cần.
  - `INSERT INTO "sys"."module_menus"` + `sys.module_menu_permissions` cho 7 menu (`keyboard.admin.dashboard`, `keyboard.admin.themes`, `keyboard.admin.packs`, `keyboard.admin.users`, `keyboard.admin.roles`, `keyboard.admin.settings`, `keyboard.admin.menus`) theo đúng cú pháp `VALUES (...)` mà `MenuRoutes.test.ts` quét.
  - `INSERT INTO "sys"."setting_definitions"` cho 4 cấu hình của `keyboard`: `keyboard.gif.provider`, `keyboard.gif.giphy_api_key`, `keyboard.gif.klipy_api_key`, `keyboard.upload.max_mb`.
- Đăng ký module vào:
  - `src/Shared/moduleAdmin.ts` (`MODULE_ADMIN_PERMISSIONS`, `LIVE_MODULES`, `ROLE_PREFIX`)
  - `src/Shared/menuAccess.ts` (`MENU_ICONS`: thêm `'keyboard'`, `'palette'`, `'collections'`)
  - `src/App/Support/ModuleDirectory.ts`
  - `src/App/Database/Seeders/SystemRegistrySeeder.ts`
  - `src/App/Services/System/SystemSettingDefinitions.ts`
  - `src/App/Services/Admin/AdminReadService.ts` (thêm counter `keyboard_themes_published`, `keyboard_packs_published`)
  - `src/App/Http/Kernel.ts` (thêm `'keyboard'` vào `protectedStorageFolders`)
  - `src/App/Http/Controllers/Web/ModuleHomeController.ts`
  - `src/Client/scripts/ModuleDomain.ts`
  - `src/Client/scripts/main.ts`
  - `src/Client/scripts/layouts/AdminLayout/AdminLayout.ts` (`shellClass`)
- Viết `tests/server/KeyboardSchema.test.ts` và cập nhật `tests/server/MenuRoutes.test.ts`, `tests/server/ModuleAdmin.test.ts`, `tests/server/ModuleAdminScope.test.ts`.

### Task 2: Lõi thuần `src/Shared/keyboard/*` (`.kbtheme` ZIP validator, magic bytes, GIF normalizer, Zod schemas)
- `src/Shared/keyboard/types.ts`: kiểu dữ liệu chia sẻ giữa server & admin UI (public theme, public pack, pack item, GIF search result, admin theme/pack).
- `src/Shared/keyboard/validation.ts`: Zod schemas cho slug, tên, mô tả, trạng thái (`draft`|`published`|`hidden`), loại pack (`sticker`|`gif`), danh sách tag, thứ tự sắp xếp, query tìm kiếm/phân trang.
- `src/Shared/keyboard/magic.ts`: nhận dạng định dạng thực theo nội dung byte (`image/webp`, `image/png`, `image/jpeg`, `image/gif`, `application/zip`).
- `src/Shared/keyboard/kbtheme.ts`: parser ZIP thuần TypeScript + `node:zlib` kiểm tra an toàn `.kbtheme` (tối đa 10 tệp, chống Zip Slip, giới hạn giải nén thực 64 KB JSON / 4 MB ảnh / 8 MB tổng, xác thực `theme.json` `formatVersion === 1` + kiểm tra ảnh nền theo magic bytes).
- `src/Shared/keyboard/gifProviders.ts`: chuẩn hoá phản hồi API của GIPHY v1 và Klipy v1 về cấu trúc thống nhất kèm `attribution` và `allowOfflineDownload: false`.
- Viết `tests/server/KeyboardValidation.test.ts` phủ toàn bộ trường hợp biên & bảo mật.

### Task 3: Dịch vụ Backend (`src/App/Services/Keyboard/*`)
- `KeyboardError.ts`: lớp lỗi chuẩn (`code`, `message`, `status`, `details`).
- `KeyboardSettings.ts`: đọc cấu hình `keyboard.*` qua `SettingService` (tạo mới mỗi lượt gọi) gồm provider, secret keys, `uploadMaxMb`.
- `KeyboardFileService.ts`: lưu tệp `.kbtheme` / ảnh xem trước / ảnh bìa / sticker / GIF qua `Storage` + `core.files` (`module_code = 'keyboard'`), tính SHA-256 + đọc kích thước thực bằng `sharp`, xoá mềm tệp cũ, kiểm tra quyền phục vụ cho `KeyboardMediaController`.
- `KeyboardTagService.ts`: đồng bộ và tra cứu tag theo `core.tags` + `core.tag_maps` với `type_code = 'keyboard_tag'` & `module_code = 'keyboard'`.
- `KeyboardCatalogService.ts`: truy vấn danh mục công khai (`published`), chi tiết theme/pack kèm URL `/storage/keyboard/...` + tags + items, tăng `download_count`, quản trị CRUD theme/pack/items/reorder/status.
- `KeyboardGifProxyService.ts`: gọi upstream Giphy/Klipy có timeout (`AbortSignal.timeout(8000)`), bộ nhớ đệm LRU ngắn hạn, phân biệt rõ lỗi `503` (chưa cấu hình) và `502` (lỗi nhà cung cấp).

### Task 4: Controllers, Middleware & Routes (Public API + Admin API + Media serving)
- `src/App/Http/Middleware/KeyboardPayloadLimit.ts`: giới hạn body upload cho `/api/keyboard-admin/*` (32 MB).
- `src/App/Http/Controllers/Web/KeyboardMediaController.ts`: phục vụ `GET /storage/keyboard/:folder/:filename` (kiểm tra `published` hoặc quyền `keyboard.content.manage`, đặt header cache + `X-Content-Type-Options: nosniff`).
- `src/App/Http/Controllers/Api/KeyboardPublicController.ts`:
  - `/api/keyboard/v1/themes`, `/themes/:slug` (ETag + 304)
  - `/api/keyboard/v1/packs`, `/packs/:slug` (ETag + 304)
  - `/api/keyboard/v1/gifs/search`, `/gifs/trending`
  - `POST /themes/:slug/download`, `POST /packs/:slug/download` (chống spam theo IP)
  - Rate limit theo IP cho mọi endpoint công khai.
- `src/App/Http/Controllers/Api/KeyboardAdminController.ts`: CRUD theme, upload `.kbtheme` + ảnh xem trước, CRUD pack, ảnh bìa, upload nhiều tệp sticker/GIF, sắp xếp lại mục, xoá mục — yêu cầu `RequireAuthMiddleware` + quyền `keyboard.content.manage`.
- Đăng ký route trong `src/App/Routes/api.ts` (nhóm `/api/keyboard/v1` đặt **ngoài** `middleware: ['api']`; `/api/keyboard-admin` đặt **trong** `middleware: ['api']`) và `src/App/Routes/web.ts` (`/storage/keyboard/:folder/:filename` đặt **trước** `/storage/:folder/:filename`).
- Viết `tests/server/KeyboardPublicApi.test.ts` và `tests/server/KeyboardAdminApi.test.ts`.

### Task 5: Giao diện Client & Quản trị (`src/Client/scripts/pages/Keyboard/*`) + Build & Verification
- `src/Client/scripts/services/KeyboardAdminService.ts`: gọi API `/api/keyboard-admin/*` (hỗ trợ cả JSON và `FormData` upload tệp qua `apiFetch`).
- `src/Client/scripts/pages/Keyboard/KeyboardHomePage/` (`.ts`, `.html`, `.css`): trang chủ subdomain `keyboard.<host>/`.
- `src/Client/scripts/pages/Keyboard/KeyboardThemesAdminPage/` (`.ts`, `.html`, `.css`): quản lý danh sách theme, lọc trạng thái/tìm kiếm, tạo/sửa modal (`MbForm` + `FormControl` + `<div footer>`), upload `.kbtheme` và ảnh xem trước, gắn tag, chỉnh thứ tự, đổi trạng thái, xoá mềm.
- `src/Client/scripts/pages/Keyboard/KeyboardPacksAdminPage/` (`.ts`, `.html`, `.css`): quản lý bộ sticker/GIF, lọc loại/trạng thái, tạo/sửa bộ, tải ảnh bìa, drawer/modal quản lý mục bên trong (upload nhiều tệp cùng lúc, nút lên/xuống để sắp xếp lại, xoá mục).
- Đăng ký đủ 7 trang quản trị của `keyboard` trong `src/App/Routes/web.ts`.
- Chạy `npm run icons:subset`, `npm run routes:build`, `npm run typecheck`, `npm test`, `npm run build` và rà soát toàn nhánh.
