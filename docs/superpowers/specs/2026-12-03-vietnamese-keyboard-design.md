# Bàn phím tiếng Việt cho Android + kho sticker/GIF/theme riêng — Thiết kế

- Ngày: 2026-12-03
- Trạng thái: đã hoàn tất toàn bộ mã nguồn và kiểm thử tự động từ M1 đến M6: M1 (bộ gõ và bàn phím), M2 (M2a + M2b), M3 (`feat/m3-settings-layout`), M6a (`feat/m6a-sticker-gif`), M4a (`feat/m4a-themes`), M4b (`feat/m4b-effects-sound`), M5 (module `keyboard` trong `tam003`, nhánh `feat/m5-keyboard-module`, xem [spec M5](2026-12-05-m5-keyboard-server-design.md)) và M6 (kho sticker/GIF đầy đủ, `:core:network`, Cửa hàng, hỗ trợ Telegram/WhatsApp — nhánh `feat/m6-sticker-store`, xem [spec M6](2026-12-05-m6-sticker-store-design.md)); còn bước kiểm thử thủ công trên máy thật/emulator và chạy `npm run db:migrate` khi triển khai `tam003`
- Phạm vi: app Android (bàn phím + app cài đặt) và module `keyboard` trong tam003

## 1. Mục tiêu

Một bàn phím Android tương tự Laban Key: gõ tiếng Việt tốt, tuỳ chỉnh cấu hình, layout, giao diện và hiệu ứng. Thêm thứ Laban Key không có: **kho sticker/GIF cá nhân**, gồm phần **offline** (đã tải về hoặc nhập từ máy) và phần **online** (đánh dấu nội dung trên server riêng hoặc trên Giphy/Klipy mà không tải về).

Laban Key chỉ là nguồn tham khảo về tính năng và trải nghiệm qua việc dùng thử. Không dịch ngược APK, không dùng lại code, hình ảnh, âm thanh hay từ điển của họ. File `.apkm` trong thư mục bị loại khỏi git.

### Ngoài phạm vi bản đầu

- Vuốt để gõ (gesture typing).
- Tài khoản, đăng nhập, đồng bộ giữa các máy, người dùng tự upload lên server.
- Sao lưu hoặc khôi phục kho sticker ra file.
- Trình sửa từng phím kiểu kéo thả.
- Bảng mã cũ (TCVN3, VNI-Windows). Chỉ xuất Unicode NFC.
- iOS.

## 2. Kiến trúc

### 2.1 App Android

Kotlin native, minSdk 26, `InputMethodService`. Project Gradle nằm ở `ProjectB/android/`.

| Module | Nhiệm vụ | Phụ thuộc |
|---|---|---|
| `:core:vietnamese` | Bộ máy gõ Telex/VNI/VIQR, đặt dấu, kiểm tra âm tiết, tự khôi phục | Kotlin thuần (JVM) |
| `:core:suggest` | Từ điển VI/EN, gợi ý, đoán từ tiếp theo, tự sửa, học từ người dùng, gõ tắt | Kotlin thuần; lưu trữ qua interface |
| `:core:data` | Room + DataStore: cài đặt, từ đã học, gõ tắt, clipboard, kho sticker/GIF, theme | Android |
| `:core:network` | Client gọi `/api/keyboard/v1/*` | Ktor client |
| `:keyboard` | IME service, giao diện phím vẽ bằng Canvas, layout JSON, popup, hiệu ứng, âm thanh và rung, bảng emoji, clipboard, sticker/GIF | các module core |
| `:app` | App cài đặt (Compose): hướng dẫn bật bàn phím, cài đặt, chỉnh layout, tạo và tải theme, kho sticker/GIF, cửa hàng | tất cả |

Hai module `:core:vietnamese` và `:core:suggest` không phụ thuộc Android để test nhanh trên JVM.

### 2.2 Server

Module mới `keyboard` trong tam003 (MaybeFramework: Hono + Drizzle + PostgreSQL), subdomain `keyboard.<host>`, bảng đặt trong schema `tools`. Tuân theo `tam003/CLAUDE.md`: comment chỉ để giải thích *tại sao*, không dùng workaround, menu/quyền/cấu hình mới phải đi kèm migration `INSERT`.

### 2.3 Gửi sticker/GIF

Dùng `InputConnectionCompat.commitContent` với URI của FileProvider, chọn MIME khớp với `EditorInfo.contentMimeTypes`. Ô nhập không nhận thì mở bảng chia sẻ (nhắm app đang gõ hoặc chooser hệ thống), kèm thông báo ngắn. Kết quả thử máy thật M6a: cả Zalo và Messenger đều nhận trực tiếp qua `commitContent`; ở M6 bổ sung hỗ trợ sticker thật cho Telegram (`image/webp` nền trong suốt) và WhatsApp (ưu tiên MIME `image/webp.wasticker` cho sticker tĩnh WebP 512×512).

## 3. Bộ gõ tiếng Việt (`:core:vietnamese`)

- **Bộ đệm theo từ:** giữ chuỗi phím thô đã bấm. Mỗi lần bấm phím thì dựng lại toàn bộ từ từ các phím thô, nhờ đó bỏ dấu tự do (`tieesng` và `tiengs` đều ra `tiếng`) và xoá lùi chính xác.
- **Telex:** `aa aw ee oo ow uw dd` ra `â ă ê ô ơ ư đ`. Dấu thanh `s f r x j`, `z` để xoá dấu. Bấm lặp phím thì huỷ dấu (`ass` ra `as`). Tuỳ chọn thêm: `w` đứng riêng ra `ư`, `[` `]` ra `ơ` `ư`.
- **VNI:** `6` (mũ), `7` (móc), `8` (trăng), `9` (đ), `1` đến `5` (dấu thanh), `0` để xoá dấu.
- **VIQR:** `^` (mũ), `+` (móc), `(` (trăng), `dd` (đ). Dấu thanh `'` `` ` `` `?` `~` `.`.
- **Đặt dấu:** theo luật nhóm nguyên âm, có hai kiểu: cũ (`hòa`, `khỏe`, `thúy`, mặc định) và mới (`hoà`, `khoẻ`, `thuý`). Hai kiểu chỉ khác nhau ở `oa`, `oe`, `uy` khi không có âm cuối.
- **Kiểm tra âm tiết:** tách thành phụ âm đầu, âm đệm, nguyên âm chính, âm cuối. Không hợp lệ thì trả về chuỗi phím thô (giữ nguyên `windows`, `test`). Tắt được.
- **Hiển thị:** từ đang gõ là composing text. Có tuỳ chọn chế độ thay chữ trực tiếp cho các ô nhập xử lý composing kém.
- **Đầu ra:** Unicode NFC.

**Giao diện công khai:** `VietnameseEngine(config)` giữ một từ đang soạn (`composing`). `accepts(c)` cho biết phím có thuộc từ không (nếu không, IME chốt từ rồi gõ thẳng phím), `type(c)` và `backspace()` trả về chữ đang soạn, `finishWord()` trả về chữ cần ghi vào ô nhập rồi bắt đầu từ mới, `finalWord` cho biết chữ đó mà không chốt, `reset()` bỏ từ. `restore(word)` dựng lại trạng thái soạn từ một từ đã chốt (để mở lại từ trước con trỏ), `rawKeys` là các phím đã gõ của từ đang soạn (để so chữ tắt), `looksForeign` báo từ đang soạn không phải tiếng Việt (để gợi ý thêm từ tiếng Anh). `EngineConfig` gồm kiểu gõ (`method`), kiểu đặt dấu (`newToneStyle`), bật/tắt khôi phục khi sai chính tả (`restoreInvalid`) và các tuỳ chọn Telex (`telexWAsU`, `telexBrackets`).

## 4. Gợi ý từ (`:core:suggest`)

- **Từ điển:** VI (âm tiết, từ ghép, tần suất, bigram) và EN (danh sách từ theo tần suất) lấy từ nguồn mở có giấy phép tương thích. Nguồn cụ thể chốt trong kế hoạch M2. Dữ liệu được dựng lúc build thành file nhị phân (mảng từ đã sắp xếp kèm chỉ mục, tra tiền tố bằng tìm kiếm nhị phân) và đóng gói trong `assets`.
- **Gợi ý:** khớp tiền tố có dấu, khớp không dấu (`khong` gợi ý `không`, `khống`), đoán từ tiếp theo bằng bigram sau dấu cách.
- **Tự sửa:** chỉ khi gõ dấu cách và độ tin cậy cao (ví dụ khoảng cách chỉnh sửa bằng 1 và tần suất vượt trội). Bấm xoá lùi ngay sau đó thì hoàn tác.
- **Học từ người dùng:** đếm unigram/bigram trong Room. Có nút xoá dữ liệu học và từ điển cá nhân (thêm, xoá từ).
- **Gõ tắt:** bung khi gõ dấu cách hoặc dấu câu. Có danh sách mặc định, người dùng sửa được.
- **Hiệu năng:** mỗi lần tính gợi ý dưới 5ms trên máy tầm trung.

### Quyền riêng tư

- Không bao giờ gửi nội dung gõ lên mạng. Chỉ từ khoá do người dùng tự nhập vào ô tìm GIF mới được gửi lên server.
- Không học và không lưu clipboard khi ô nhập là mật khẩu hoặc có `IME_FLAG_NO_PERSONALIZED_LEARNING`.

## 5. Bàn phím, layout và cài đặt

### 5.1 Layout

- Layout định nghĩa bằng JSON: các hàng, mỗi phím có mã, nhãn, độ rộng tương đối, ký tự khi nhấn giữ, gợi ý ở góc phím.
- Có sẵn: QWERTY (Telex/VIQR), QWERTY có hàng số (tuỳ chọn cho Telex/VIQR, luôn bật cho VNI), ký hiệu 1 và 2, bảng sửa văn bản, bàn phím số (`number.json`, tự ẩn `.`/`-` theo cờ ô nhập), bàn phím điện thoại (`phone.json`), bàn phím ngày giờ (`datetime.json`).
- Người dùng chỉnh được (xem thay đổi trực tiếp trên khung xem trước trong app và bàn phím thật):
  - bật/tắt hàng số trên bàn phím chữ (Telex, VIQR; VNI luôn bật);
  - chiều cao bàn phím (`80–130%`, giới hạn tối đa 50% chiều cao cửa sổ ở phần phóng to, tối thiểu 36dp dọc / 30dp ngang);
  - cỡ chữ trên phím (`80–130%`);
  - khoảng cách giữa các phím (`0–8 dp`, vùng nhận chạm giữ nguyên);
  - chế độ một tay (trái/tắt/phải, dồn 80% bề ngang kèm nút đổi bên `⇆` và thoát `⤢`, bật/tắt nhanh từ thanh công cụ);
  - hiện ký tự phụ ở góc phím, thời gian nhấn giữ (`200–800 ms`).
- Để mốc sau: chọn ký tự cho các phím cạnh dấu cách, vị trí phím emoji và phím đổi ngôn ngữ.

### 5.2 Giao diện phím và thao tác

- Một View vẽ bằng Canvas, nền phím cache theo theme, mỗi khung hình dưới 16ms. Chạm chọn phím gần nhất với vùng chạm nới rộng, hỗ trợ đa chạm.
- Cử chỉ và phím chức năng:
  - phím xoá gửi thao tác khi thả tay (nếu không vuốt và chưa vào chế độ lặp) để hỗ trợ vuốt trái xoá từng từ; giữ phím xoá thì xoá liên tục và nhanh dần;
  - vuốt trái từ phím xoá để xoá cả từ (mỗi nấc `40dp`);
  - vuốt trên dấu cách để di con trỏ (mỗi nấc `12dp`; đã vuốt rồi giữ yên không mở bảng chọn bàn phím);
  - giữ dấu cách (không vuốt) để mở bảng chọn bàn phím;
  - thời gian nhấn giữ chỉnh được (`200–800 ms`, mặc định `400 ms`); nhấn giữ phím chữ mở bảng ký tự phụ với ô đầu trùng gợi ý góc phím / ký hiệu cùng vị trí nằm ngay trên ngón, giữ chữ đang soạn và nối thêm ký tự vừa chọn nguyên văn (không kích hoạt bỏ dấu của kiểu gõ).
- **Thanh trên cùng:** mặc định hiện gợi ý khi có từ gợi ý (nút `▦` bên trái để chuyển sang thanh công cụ mà vẫn giữ từ đang soạn), khi không có gợi ý hoặc bấm `▦` thì hiện thanh công cụ (emoji, clipboard, sticker/GIF, theme, bảng chỉnh sửa — gồm mũi tên, Đầu dòng, Cuối dòng, Chọn, Chọn hết, Sao chép, Cắt, Dán — một tay, cài đặt; bấm `‹` để quay lại gợi ý nếu còn gợi ý).
- **Emoji:** chia nhóm, mục gần đây, chọn màu da (nhớ theo từng emoji gốc), tìm theo tiếng Việt/Anh (chú thích CLDR không phân biệt dấu, giấy phép Unicode). Có bảng kaomoji (`:-)`).
- **Clipboard:** lưu tối đa 50 mục (chỉnh được: 20/50/100), ghim được, mục không ghim tự hết hạn (15 phút / 1 giờ / 1 ngày / không tự xoá; dọn mục hết hạn khi mở bảng và khi thêm mục mới). Bỏ qua clip khi ô đang mở là ô mật khẩu, ô ẩn danh (`IME_FLAG_NO_PERSONALIZED_LEARNING`), máy chưa mở khoá Direct Boot hoặc có `ClipDescription.EXTRA_IS_SENSITIVE`.

### 5.3 Cài đặt

App cài đặt dùng Navigation Compose, chia thành danh sách mục có mô tả tóm tắt và các màn hình con (chi tiết ở [spec M3](2026-12-04-m3-settings-layout-design.md)):
- **Bàn phím:** Bố cục bàn phím (khung xem trước thật theo chủ đề đang dùng, chiều cao, cỡ chữ, khoảng cách phím, chế độ một tay), Phím (hàng số, ký tự ở góc phím, thời gian nhấn giữ), Âm thanh và rung (công tắc rung khi gõ; âm thanh sang M4b).
- **Kiểu gõ:** Kiểu gõ (Telex/VNI/VIQR và tuỳ chọn), Gợi ý và tự sửa, Gõ tắt.
- **Tiện ích:** Bộ nhớ tạm, Sticker và GIF (đã có từ M6a).
- **Quyền riêng tư:** Dữ liệu và quyền riêng tư (xoá dữ liệu đã học, xoá bộ nhớ tạm giữ mục đã ghim).
- **Khác:** Giới thiệu và giấy phép (phiên bản và các tệp `NOTICE.txt`/LICENSE).
- Nút **Gõ thử** trên thanh trên cùng mở màn hình thử 5 loại ô nhập (chữ thường, mật khẩu, số, số điện thoại, và ô nhận ảnh từ bảng sticker).
- Thanh tab dưới (Chủ đề / Cài đặt) đã bật ở M4a (`SHOW_THEME_TAB = true`), chỉ hiển thị ở hai màn hình gốc và tự ẩn ở các màn hình con.

Cài đặt lưu bằng DataStore (vùng device-protected cho Direct Boot). IME theo dõi qua Flow nên thay đổi có hiệu lực ngay.

### 5.4 Trợ năng (TalkBack)

`KeyboardView` gắn `ExploreByTouchHelper` (`CellAccessibility`) để TalkBack đọc từng phím bằng tiếng Việt (chạm để nghe, chạm đúp để gõ). Ở ô mật khẩu, phím ký tự được đọc là `"dấu chấm"`, trừ khi người dùng đang kết nối tai nghe (có dây, Bluetooth hoặc USB).

## 6. Theme, hiệu ứng, âm thanh

- **Một theme gồm** *(đã làm phần tĩnh ở M4a; hiệu ứng và âm thanh ở M4b)*:
  - nền: màu, gradient, hoặc ảnh có làm mờ (Stack Blur thuần Kotlin) và chỉnh độ tối;
  - phím: màu, độ trong, bo góc, viền, bóng;
  - màu chữ, màu phím chức năng, màu popup, màu thanh trên cùng;
  - font (đóng gói 4 bộ font SIL OFL 1.1 hỗ trợ đủ tiếng Việt: Be Vietnam Pro, Nunito, Lora, JetBrains Mono);
  - hiệu ứng bấm phím và bộ âm thanh *(M4b)*.
- **Theme có sẵn** *(đã xong ở M4a)*: 2 chủ đề tự thích nghi (Mặc định theo máy, Material You Android 12+) và 8 chủ đề màu/gradient cố định. Chọn chạm là áp ngay, kèm công tắc ghép cặp Sáng/Tối riêng và bảng chọn nhanh 🎨 ngay trên bàn phím (`Panel.THEME`).
- **`.kbtheme`** *(đã xong ở M4a)*: file zip gồm `theme.json` (`formatVersion = 1`, `ignoreUnknownKeys = true` sẵn cho M4b) và ảnh nền `background.webp`. Xuất (lưu vào máy hoặc chia sẻ) và nhập an toàn (chống Zip Slip, giới hạn dung lượng thực). Bảng Room `custom_theme` (CSDL v4) và thư mục `filesDir/themes/`.
- **Trình tạo theme** *(đã xong ở M4a)*: khung xem trước `KeyboardView` + `PopupOverlayView` ghim đầu màn hình (Chữ / Ký hiệu / Popup), cắt ảnh pan/zoom, chọn màu Swatch + HSV + HEX kèm gợi ý tương phản.
- **Hiệu ứng** *(M4b)*: popup phím, gợn sóng, hạt bay (sao, tim, tuyết), phím sáng lên, viền RGB chạy màu. Nền động (GIF/WebP) có cảnh báo tốn pin. Vẽ trên lớp phủ, dùng object pool.
- **Âm thanh** *(M4b)*: vài bộ âm gõ phím (tự làm hoặc CC0) cùng âm của hệ thống, chỉnh âm lượng.
- **Rung:** ở M3 có công tắc bật/tắt rung khi gõ theo kiểu rung mặc định của hệ thống; chỉnh độ mạnh và thời gian (`VibrationEffect`) để sau nếu cần.

## 7. Sticker/GIF trên máy

### 7.1 Dữ liệu (Room)

- `media_item` *(đã có từ M6a ở CSDL v3 với các cột M6a dùng: `id`, `kind`, `source`, `localPath`, `mime`, `width`, `height`, `sizeBytes`, `sha256`, `useCount`, `lastUsedAt`, `addedAt`; các cột `remoteId`, `previewUrl`, `fullUrl`, `isFavorite` và cho `localPath` nhận null sẽ thêm ở M6)*:
  - `id`, `kind` (`STICKER` | `GIF`), `source` (`SERVER` | `GIPHY` | `KLIPY` | `LOCAL_IMPORT`);
  - `remoteId`, `previewUrl`, `fullUrl`;
  - **`localPath`**: null nghĩa là chỉ đánh dấu (online), có giá trị nghĩa là đã tải (offline);
  - `mime`, `width`, `height`, `sizeBytes`, `sha256`;
  - `isFavorite`, `useCount`, `lastUsedAt`, `addedAt`.
- `pack` (`id`, `name`, `coverItemId`, `source` server/người dùng, `serverSlug`, `serverVersion`, `sortOrder`) và `pack_item` (`packId`, `itemId`, `sortOrder`). Một mục có thể nằm trong nhiều bộ.
- `tag`, `item_tag`.

### 7.2 Hành vi

- Chuyển trạng thái tự do: đánh dấu → tải về → xoá file (vẫn giữ đánh dấu). Ảnh xem trước của mục online được cache trên đĩa bằng Coil.
- **Nhập từ máy** *(đã làm ở M6a)*: dùng Photo Picker (không cần quyền), chép vào bộ nhớ riêng của app (`filesDir/media/`). Ảnh tĩnh thu về WebP 512px, GIF/WebP động giữ nguyên (tối đa 8 MB).
- **Tải về:** chạy qua WorkManager, tự thử lại, có tuỳ chọn chỉ tải khi có Wi-Fi, kiểm tra `sha256`.
- Màn hình dung lượng: tổng, theo bộ, nút dọn.
- **Bảng trên bàn phím:**
  - tab Gần đây, Yêu thích, từng bộ, Tìm GIF;
  - tìm theo tên hoặc tag;
  - chạm để gửi (mục online được tải vào bộ nhớ đệm rồi mới gửi);
  - nhấn giữ để mở menu: yêu thích, thêm vào bộ, gắn tag, tải về hoặc xoá file.
- **Trong app:** "Cửa hàng" để duyệt theme và bộ sticker từ server, tìm GIF, đánh dấu và tải về. "Kho của tôi" có chọn nhiều mục, kéo để sắp xếp, sửa tag, chuyển bộ, xoá.
- **Giphy/Klipy:** hiện ghi nguồn đúng yêu cầu. Trước M6 phải đọc điều khoản API. Nếu nhà cung cấp cấm lưu lâu dài thì mục của họ chỉ cho đánh dấu, không cho tải về.

## 8. Server: module `keyboard` trong tam003

### 8.1 Bảng (schema `tools`, có cột audit chuẩn, soft-delete)

- `keyboard_themes`: `slug` (unique), `name`, `description`, `preview_file_id`, `package_file_id`, `package_sha256`, `version`, `min_app_version`, `status` (`draft`/`published`/`hidden`), `sort_order`, `download_count`.
- `keyboard_packs`: `slug` (unique), `name`, `description`, `cover_file_id`, `kind` (`sticker`/`gif`), `version`, `status`, `sort_order`, `download_count`.
- `keyboard_pack_items`: `pack_id`, `file_id`, `mime`, `width`, `height`, `size_bytes`, `sha256`, `sort_order`.
- **Tag:** `core.tags` và `core.tag_maps` với `type_code='keyboard_tag'`. Mọi truy vấn đều lọc theo `type_code`.
- **File:** `core.files` với `module_code='keyboard'`, lưu bằng `Storage` của framework, phục vụ qua `/storage/...` (giống `NovelCoverService`).

### 8.2 API công khai `/api/keyboard/v1`

Đặt ngoài nhóm `api` (nhóm này có CSRF bằng cookie), giống `/localization/v1`. Không cần đăng nhập, có giới hạn tần suất, có ETag.

| Method | Path | Mô tả |
|---|---|---|
| GET | `/themes`, `/themes/:slug` | Danh mục theme `published`, kèm URL file và `sha256` |
| GET | `/packs?kind=`, `/packs/:slug` | Bộ sticker/GIF kèm danh sách mục |
| GET | `/gifs/search?q=&provider=`, `/gifs/trending` | Proxy Giphy/Klipy. API key lấy từ cấu hình kiểu `secret`. Cache ngắn trong bộ nhớ |
| POST | `/themes/:slug/download`, `/packs/:slug/download` | Đếm lượt tải, chống spam theo IP |

Trả lỗi theo `ApiResponse` của tam003, thông báo bằng tiếng Việt. Nhà cung cấp lỗi thì trả 502. Chưa đặt API key thì trả 503 ("Chưa cấu hình nhà cung cấp GIF").

### 8.3 Quản trị (`keyboard.<host>/quan-tri`)

- CRUD theme và bộ sticker/GIF, upload nhiều file, sắp xếp, ẩn/hiện.
- Kiểm tra `.kbtheme` khi upload: đúng cấu trúc zip, có `theme.json` hợp lệ, giới hạn dung lượng, nhận dạng định dạng theo nội dung file.
- Bốn trang hệ thống chuẩn (người dùng, vai trò, cấu hình, menu).
- Cấu hình: nhà cung cấp GIF (`enum`), API key Giphy/Klipy (`secret`), giới hạn dung lượng upload.
- Mọi menu, quyền và cấu hình mới đều có migration `INSERT`. Thêm module vào `MODULE_ADMIN_PERMISSIONS` và `LIVE_MODULES`.

## 9. Xử lý lỗi

- IME không được sập. Lỗi của bộ máy gõ ở mỗi lần bấm phím được bắt lại, khi đó gửi ký tự thô và ghi log. Lỗi của một bảng chỉ đóng bảng đó.
- Luôn kiểm tra `InputConnection` null hoặc đã cũ.
- Cache ảnh dùng LRU, giải phóng trong `onTrimMemory`, giới hạn độ phân giải ảnh nền.
- Direct Boot: chỉ dùng vùng nhớ device-protected cho cài đặt tối thiểu. Tắt học từ, clipboard và sticker cho tới khi máy được mở khoá.
- Mất mạng: hiện danh mục đã cache kèm thông báo. File tải về sai `sha256` thì xoá và đánh dấu lỗi.
- `.kbtheme` sai cấu trúc thì từ chối kèm lý do. Thiếu thuộc tính thì dùng giá trị mặc định.

## 10. Kiểm thử

- `:core:vietnamese`: viết test trước (TDD), bảng test lớn cho Telex/VNI/VIQR, cả hai kiểu đặt dấu, xoá lùi, bỏ dấu tự do, danh sách từ tiếng Anh phải được giữ nguyên.
- `:core:suggest`: test thứ tự gợi ý, benchmark dưới 5ms.
- `:core:data`: test Room. `:keyboard`: logic (con trỏ, xoá lùi, chính sách theo ô nhập) tách qua `EditorPort`/`CursorTracker` để test trên JVM thuần; Robolectric dùng cho test service (không rò service đã huỷ) và kích thước view (cỡ chữ theo dp, chiều cao khi xoay ngang, khoảng đệm thanh điều hướng). Hành vi gõ trong `InputMethodService` kiểm trên emulator. Roborazzi chụp ảnh giao diện theo theme để sau.
- Thủ công trên emulator: Zalo, Messenger, Chrome (composing, `commitContent`).
- Server: `tsx --test` cho hàm thuần (kiểm tra `.kbtheme`, chuyển đổi dữ liệu nhà cung cấp GIF), test controller, Playwright cho trang quản trị.

## 11. Lộ trình

Mỗi mốc có kế hoạch, code và kiểm tra riêng.

| Mốc | Nội dung |
|---|---|
| M1 | Bộ máy gõ Telex/VNI/VIQR, bàn phím QWERTY và ký hiệu, gõ được trong mọi app, màn hình hướng dẫn bật bàn phím |
| M2 | Gợi ý và tự sửa, gõ tắt, nhấn giữ ra ký tự phụ, cử chỉ, emoji, clipboard (**đã xong M2a + M2b trên `main`**) |
| M3 | App cài đặt mới, bố cục bàn phím, bàn phím số, rung, TalkBack đọc phím (**đã xong trên nhánh `feat/m3-settings-layout`**) |
| M6a | Gửi GIF và sticker nhập từ máy (làm trước M4; **đã xong trên nhánh `feat/m6a-sticker-gif`**) |
| M4a | Chủ đề có sẵn (10 chủ đề gồm Material You), lõi theme động, 4 font mở, bảng chọn nhanh 🎨, `.kbtheme` xuất/nhập, tab Chủ đề & trình tạo theme (**đã xong mã & kiểm thử tự động trên nhánh `feat/m4a-themes`, chờ kiểm tay trên emulator/máy thật**) |
| M4b | Hiệu ứng khi gõ (bong bóng phím ẩn ở ô mật khẩu, gợn sóng, sao/tim/tuyết, phím sáng, viền RGB), nền động GIF/WebP có cảnh báo tốn pin, 4 bộ âm PCM WAV + âm hệ thống (**đã xong mã & kiểm thử tự động trên nhánh `feat/m4b-effects-sound`**) |
| M5 | Module `keyboard` trong `tam003`: schema `tools.keyboard_*`, migration `0069_keyboard_module.sql`, kiểm tra `.kbtheme` an toàn (LFH-CD/CRC-32/zip-bomb), API công khai `/api/keyboard/v1` (ETag, rate limit, chống spam tải, proxy GIPHY/Klipy), trang quản trị chủ đề & bộ sticker/GIF (**đã xong mã, rà soát và kiểm thử tự động trên nhánh `feat/m5-keyboard-module`**) |
| M6 | Sticker/GIF đầy đủ trên Android: `:core:network` (Ktor + ETag + cache offline + SHA-256 streaming), Room v4→v5 (`pack`/`pack_item`/`tag`/`item_tag`), WorkManager Wi-Fi-only an toàn Direct Boot, hỗ trợ Telegram WebP & WhatsApp `image/webp.wasticker` 512px, bảng sticker tab/tìm kiếm/menu nhấn giữ, Cửa hàng, Kho của tôi & màn hình Dung lượng (**đã xong mã, rà soát và kiểm thử tự động trên nhánh `feat/m6-sticker-store`**) |

## 12. Cấu trúc repo

```
ProjectB/            # git: app Android + tài liệu
  android/           # project Gradle (các module ở mục 2.1)
  docs/superpowers/specs/, docs/superpowers/plans/
tam003/              # repo riêng: module keyboard (server)
```
