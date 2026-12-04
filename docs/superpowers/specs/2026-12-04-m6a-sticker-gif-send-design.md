# M6a — Gửi GIF và sticker nhập từ máy: Thiết kế

- Ngày: 2026-12-04
- Trạng thái: chờ người dùng duyệt
- Thuộc: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (spec tổng), phần đầu của mốc M6, làm trước M4
- Phạm vi: app cài đặt (`:app`), bàn phím (`:keyboard`), dữ liệu (`:core:data`)

## 1. Mục đích

M6 (kho sticker/GIF, cửa hàng, server, Giphy/Klipy) là mốc lớn và dựa hết vào một việc chưa ai thử: bàn phím gửi được ảnh vào app chat. Người dùng muốn làm phần này trước để biết nó chạy được hay không, trước khi đổ công vào phần còn lại.

M6a xong khi người dùng nhập vài GIF và ảnh từ máy vào app, mở bảng GIF trên bàn phím, chạm vào một ảnh và ảnh đó được gửi vào **Zalo** và **Messenger** trên điện thoại thật.

## 2. Mục tiêu, không làm, không được xảy ra

**Mục tiêu**

1. Nhập GIF và ảnh từ máy bằng Photo Picker vào kho riêng của app.
2. Bảng sticker/GIF trên bàn phím, mở từ nút **GIF** trên thanh công cụ, chạm để gửi.
3. Gửi bằng `commitContent`. Ô nhập không nhận ảnh thì mở bảng chia sẻ thay thế.
4. Phần lưu trữ là móng của M6: M6 chỉ thêm vào, không làm lại.

**Không làm ở M6a** (để phần sau của M6)

| Hạng mục | Lý do |
|---|---|
| Bộ sticker (`pack`), tag, yêu thích, tìm kiếm | Không cần để biết gửi được hay không. |
| Giphy/Klipy, server, tải ảnh về, mục online | Cần server (M5), API key và đọc điều khoản nhà cung cấp. |
| Nhấn giữ ảnh trên bàn phím để mở menu | Thao tác quản lý làm trong app ở M6a. |
| Màn hình dung lượng, chọn nhiều để xoá, sắp xếp kéo thả | Kho nhỏ, chưa cần. |
| Nhập ảnh ngay trên bàn phím | Bàn phím không tự mở Photo Picker được (phải qua activity trung gian), và vẫn đưa người dùng ra khỏi ô chat. |

**Không được xảy ra** (dù chạy được vẫn là hỏng)

- Bàn phím sập hoặc treo khi file ảnh hỏng, bị xoá ngoài ý muốn, hay quá lớn.
- Giải mã ảnh trên luồng chính làm giật bàn phím.
- Gửi một URI mà app nhận không đọc được (thiếu quyền đọc tạm), làm app chat hiện ảnh lỗi.
- Xin quyền đọc bộ nhớ (`READ_MEDIA_IMAGES`...). Photo Picker không cần quyền.
- Bảng chia sẻ mở ra khi ô nhập đã nhận ảnh rồi (gửi hai lần).

## 3. Lưu trữ (`:core:data`)

### 3.1 Bảng `media_item`

Thêm vào `KeyboardDatabase` hiện có, nâng từ phiên bản 2 lên 3 bằng auto-migration (bảng mới, không đụng bảng cũ). Các cột lấy từ mục 7.1 spec tổng, chỉ những cột M6a dùng:

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | Long, tự tăng | |
| `kind` | `STICKER` \| `GIF` | `GIF`: file `image/gif` hoặc WebP động. `STICKER`: ảnh tĩnh. |
| `source` | `LOCAL_IMPORT` | M6 thêm `SERVER`, `GIPHY`, `KLIPY`. |
| `localPath` | String | Tên file trong `filesDir/media/`, không lưu đường dẫn tuyệt đối. |
| `mime` | String | `image/gif`, `image/webp`. |
| `width`, `height` | Int | Pixel của file đã lưu. |
| `sizeBytes` | Long | |
| `sha256` | String, unique | Chống nhập trùng. |
| `useCount` | Int | Tăng mỗi lần gửi thành công. |
| `lastUsedAt` | Long?, epoch ms | null: chưa gửi lần nào. |
| `addedAt` | Long, epoch ms | |

M6 sẽ thêm `remoteId`, `previewUrl`, `fullUrl`, `isFavorite` và cho `localPath` nhận null.

`MediaDao` / `MediaRepository`:

- `items(): Flow<List<MediaItem>>` theo thứ tự `lastUsedAt` giảm dần (null xếp sau), rồi `addedAt` giảm dần.
- `count(): Flow<Int>` cho dòng tóm tắt ở trang chủ app.
- `markUsed(id, now)`, `delete(id)` (xoá bản ghi và file).

Truy cập qua `UserData` như các kho khác.

### 3.2 File ảnh

- Thư mục `filesDir/media/`, tên file là `sha256` kèm đuôi (`.gif`, `.webp`).
- Cùng vùng credential-protected với CSDL: chỉ đọc được khi máy đã mở khoá. Lúc Direct Boot, bảng trên bàn phím hiện "Mở khoá máy để dùng sticker", như bộ nhớ tạm đang làm.
- Bản ghi còn mà file mất (người dùng xoá dữ liệu kiểu khác, lỗi đĩa): ô đó hiện ô trống có dấu lỗi. Chạm vào thì xoá bản ghi và báo "Ảnh không còn, đã xoá khỏi kho". Không sập.

### 3.3 Nhập ảnh (`MediaImporter`)

Đầu vào là danh sách URI từ Photo Picker. Chạy trên `Dispatchers.IO`, trả kết quả tổng hợp.

- **Ảnh động** (mọi file GIF, kể cả GIF chỉ một khung hình, cho đơn giản; WebP có cờ animation trong khối `VP8X`): giữ nguyên file. Quá **8 MB** thì bỏ qua.
- **Ảnh tĩnh** (JPG, PNG, WebP tĩnh): đổi sang WebP, cạnh dài nhất **512px** (ảnh nhỏ hơn thì giữ cỡ), có kênh trong suốt. Ảnh tĩnh sau khi đổi không bị giới hạn 8 MB vì 512px WebP luôn nhỏ.
- Tính `sha256` trên file **đã lưu**. Trùng thì bỏ file vừa tạo và tính là "đã có".
- Ảnh không đọc được (hỏng, định dạng lạ như HEIC không giải mã được) thì bỏ qua.
- Kết quả: số đã thêm, số đã có, số bỏ qua kèm lý do (quá 8 MB, không đọc được). App hiện một dòng, ví dụ "Đã thêm 5, bỏ qua 2 (quá 8 MB)".

Con số 8 MB và 512px là lựa chọn của thiết kế: 512px là cỡ sticker thường dùng, 8 MB để Zalo/Messenger không từ chối GIF. Đổi được sau khi thử thật.

## 4. Bàn phím (`:keyboard`)

### 4.1 Bảng sticker/GIF

- Nút **GIF** trên thanh công cụ (đang báo "sắp có") mở bảng thay chỗ vùng phím: thêm `Panel.STICKER` bên cạnh `EMOJI` và `CLIPBOARD`, cao bằng bàn phím, chừa thanh điều hướng như hai bảng kia.
- Lưới ô vuông: 4 cột khi dọc; khi ngang chia theo bề rộng sao cho ô vuông xấp xỉ cùng cỡ.
- Thứ tự theo `MediaRepository.items()`: ảnh vừa dùng đứng đầu, rồi ảnh mới nhập.
- **Giải mã ảnh:** ở luồng nền, thu theo cỡ ô. Android 9 trở lên dùng `ImageDecoder`: ảnh động là `AnimatedImageDrawable`, chạy khi ô hiện trên màn hình, dừng khi ô cuộn khuất hoặc bảng đóng. Android 8 hiện khung hình đầu. Có bộ đệm nhỏ (LRU) theo `id`. Không thêm thư viện ảnh.
- Hàng dưới: nút `ABC` về bàn phím và nút xoá, giống bảng emoji.
- **Kho trống:** "Chưa có sticker nào" và nút "Mở app để nhập", mở thẳng màn hình Sticker và GIF của app (intent tới `MainActivity` kèm route).
- **Ô mật khẩu:** bấm nút GIF không mở bảng, chỉ báo "Không gửi ảnh vào ô mật khẩu".
- Gửi xong bảng vẫn mở để gửi tiếp. Bảng đóng khi chuyển ô nhập, như bảng emoji (đã có ở `onStartInputView`).

### 4.2 Gửi ảnh

**Quyết định (`MediaSendPlan`, hàm thuần, không phụ thuộc Android):** đầu vào là MIME của ảnh và danh sách MIME ô nhập nhận (`EditorInfoCompat.getContentMimeTypes`, có thể có ký tự đại diện như `image/*`). Đầu ra là một trong ba:

| Ảnh | Ô nhập nhận | Kết quả |
|---|---|---|
| `image/gif` | `image/gif` | Gửi nguyên file |
| WebP tĩnh | `image/webp` | Gửi nguyên file |
| WebP tĩnh | không nhận `image/webp`, nhận `image/png` | Đổi sang PNG rồi gửi |
| WebP động | `image/webp` | Gửi nguyên file |
| bất kỳ | không khớp gì | Chia sẻ thay thế |

So khớp MIME theo luật của `ClipDescription.compareMimeTypes` (hỗ trợ `image/*`, `*/*`).

**Gửi qua `commitContent`:**

- `FileProvider` khai báo trong manifest của `:keyboard`, authority `${applicationId}.media`, chia sẻ `files/media/` và `cache/send/`.
- File PNG đổi tạm ghi vào `cache/send/`, đặt tên theo `sha256` để dùng lại. Thư mục này xoá các file cũ hơn một ngày mỗi khi mở bảng.
- `InputConnectionCompat.commitContent` với `InputContentInfoCompat(uri, ClipDescription(label, arrayOf(mime)), null)` và cờ `INPUT_CONTENT_GRANT_READ_URI_PERMISSION`.
- Trả `true` thì gọi `markUsed`. Trả `false` thì sang chia sẻ thay thế.

**Chia sẻ thay thế:**

- Intent `ACTION_SEND`, `type` là MIME của file, `EXTRA_STREAM` là URI, cờ `FLAG_GRANT_READ_URI_PERMISSION` và `FLAG_ACTIVITY_NEW_TASK`.
- Nếu app đang gõ (`EditorInfo.packageName`) có activity nhận intent này thì `setPackage` để mở thẳng app đó. Không có thì mở `Intent.createChooser`.
- Kèm thông báo ngắn "Ô này không nhận ảnh trực tiếp, đã mở chia sẻ". Không gọi `markUsed` vì không biết người dùng có gửi thật không.
- Không dùng cách chép ảnh vào clipboard: nhiều app chat không dán ra ảnh, người dùng sẽ tưởng hỏng.

### 4.3 Lỗi

- File mất hoặc đọc lỗi khi gửi: báo "Không gửi được ảnh này", ghi log, không sập.
- Ô nhập đóng giữa lúc đang đổi PNG: bỏ qua, không gửi vào ô khác.
- Mọi việc đọc file, đổi PNG chạy ngoài luồng chính. Gửi (`commitContent`) gọi trên luồng chính sau khi file sẵn sàng, kiểm lại ô nhập vẫn là ô lúc bấm.

## 5. App cài đặt (`:app`)

- Trang chủ, nhóm **Tiện ích**: thêm dòng **"Sticker và GIF"** dưới "Bộ nhớ tạm", tóm tắt là số mục ("12 mục", "Chưa có mục nào").
- Màn hình con **Sticker và GIF**:
  - Nút **"Nhập từ máy"**: `PickMultipleVisualMedia` chỉ ảnh (`ImageOnly`; GIF nằm trong đó). Đang nhập thì hiện vòng tiến độ, xong thì hiện dòng kết quả (mục 3.3).
  - Lưới ảnh cùng thứ tự với bàn phím, ảnh động chạy được.
  - Nhấn giữ một ảnh: hộp xác nhận "Xoá ảnh này khỏi kho?", đồng ý thì xoá file và bản ghi.
  - Một dòng ghi chú: ảnh chỉ nằm trên máy này, gỡ app là mất.
- Màn hình **Gõ thử**: thêm ô thứ năm **"Nhận ảnh"**. Ô này nhận ảnh qua `contentReceiver` của Compose (MIME `image/*`) và hiện ảnh vừa nhận ngay bên dưới. Dùng để kiểm `commitContent` mà không cần app chat.
- Route mới trong `Routes`, mở được từ intent của bàn phím (mục 4.1, kho trống).

## 6. Cách làm đã chọn

Đã cân nhắc ba nguồn ảnh: nhập từ máy, vài sticker mẫu có sẵn, tìm trên Giphy/Klipy. Người dùng chọn **nhập từ máy**: không cần mạng hay server, thử được cả GIF động lẫn ảnh tĩnh của chính người dùng, và là phần "nhập từ máy" của M6 nên không bỏ đi. Sticker mẫu chỉ chứng minh được việc gửi rồi bỏ; Giphy/Klipy cần server, API key và đọc điều khoản.

Về độ sâu, đã cân nhắc hai cách:

- **A. Làm móng M6** (người dùng chọn): bảng Room `media_item`, màn hình trong app, bảng trên bàn phím. M6 chỉ thêm bộ sticker, tag, tải về.
- **B. Bản thử không CSDL**: app chép ảnh vào thư mục, bàn phím đọc thư mục. Nhanh hơn khoảng một nửa nhưng M6 phải làm lại lưu trữ, thứ tự gần đây, thông tin ảnh.

Cách thay thế khi ô không nhận ảnh: chọn **bảng chia sẻ nhắm vào app đang gõ** thay cho chép vào clipboard, vì đi được với app chat không hỗ trợ `commitContent` (có thể là Zalo) mà người dùng không phải tự dán.

## 7. Ràng buộc

- Không dùng hay dịch ngược code, ảnh, tài nguyên của Laban Key.
- Không xin quyền đọc bộ nhớ; không thêm thư viện ảnh (dùng `ImageDecoder` có sẵn). Thêm thư viện nào khác thì hỏi người dùng trước.
- `minSdk` 26: mọi đường chạy phải chạy được trên Android 8, ảnh động chỉ cần chạy từ Android 9.
- Comment chỉ để giải thích *tại sao*; chữ hiện cho người dùng bằng tiếng Việt.
- Ảnh người dùng chỉ nằm trên máy, không gửi đi đâu ngoài app chat người dùng chọn.

## 8. Kiểm tra

- **JVM:** bảng quyết định của `MediaSendPlan` (mọi dòng ở mục 4.2, thêm `image/*`, `*/*`, danh sách rỗng); nhận ra WebP động qua header.
- **Robolectric:**
  - `MediaImporter`: ảnh tĩnh lớn ra WebP cạnh dài 512px, ảnh nhỏ giữ cỡ, GIF giữ nguyên byte, GIF quá 8 MB bị bỏ qua, nhập trùng tính là "đã có", file hỏng bị bỏ qua.
  - Migration CSDL 2 → 3 (test của Room với schema đã xuất).
  - `MediaDao`: thứ tự `lastUsedAt`/`addedAt`, `markUsed`, xoá.
  - `StickerPanelView`: hiện đúng số ô, trạng thái trống, trạng thái chưa mở khoá.
  - Service: ô nhận `image/gif` thì `commitContent` được gọi với đúng MIME và có cờ quyền đọc; ô không nhận gì thì tạo intent `ACTION_SEND` có `package` là app đang gõ; ô mật khẩu không mở bảng.
- **Emulator** (người làm tự kiểm): nhập ảnh, gửi GIF và sticker vào ô "Nhận ảnh" của Gõ thử và vào Google Messages; ô không nhận ảnh (ví dụ ô tìm kiếm của Chrome) mở bảng chia sẻ.
- **Máy thật** (người dùng kiểm): Zalo và Messenger, mỗi app thử GIF động, sticker tĩnh, và ghi lại app đó nhận trực tiếp hay phải qua bảng chia sẻ. Người làm build APK debug để người dùng cài.

## 9. Để builder tự chốt

- Cách vẽ lưới (RecyclerView như bảng emoji, hay lưới tự vẽ) và cỡ bộ đệm ảnh.
- Biểu tượng cho ô ảnh lỗi, vòng tiến độ, kiểu hộp xác nhận xoá (theo các màn hình M3 đã có).
- Chuỗi `label` trong `ClipDescription`.

## 10. Việc kèm theo

- Cập nhật spec tổng: mục 7 ghi phần đã làm ở M6a, bảng mốc ghi M6a làm trước M4.
- Ghi kết quả thử Zalo/Messenger của người dùng vào cuối kế hoạch M6a: nếu app nào chỉ đi được qua bảng chia sẻ, M6 cần xem lại cách gửi cho app đó.
