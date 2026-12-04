# M3 — App cài đặt mới, bố cục bàn phím, bàn phím số, rung: Thiết kế

- Ngày: 2026-12-04
- Trạng thái: chờ người dùng duyệt
- Thuộc: `docs/superpowers/specs/2026-12-03-vietnamese-keyboard-design.md` (spec tổng), mốc M3
- Phạm vi: app cài đặt (`:app`), bàn phím (`:keyboard`), cài đặt (`:core:data`)

## 1. Mục đích

M1 và M2 làm xong phần gõ. Còn lại hai chỗ người dùng thấy khó chịu hằng ngày:

- **App cài đặt là một màn hình cuộn dài.** Mọi công tắc dồn vào `SetupScreen`, càng thêm tính năng càng khó tìm. Người dùng muốn sắp xếp lại theo cách của Laban Key (thanh tab dưới, danh sách chia mục, mỗi dòng có mô tả), xem mục 3.
- **Bàn phím không chỉnh được kích cỡ.** Chiều cao hàng phím cố định 54dp, khe giữa phím 3dp, cỡ chữ cố định. Không có bàn phím số riêng (ô nhập số mở trang ký hiệu), không có chế độ một tay, không tắt được rung.

M3 xong khi người dùng mở app thấy các nhóm cài đặt gọn như Laban Key, chỉnh được kích cỡ bàn phím và thấy ngay kết quả trên khung xem trước, gõ số trên bàn phím số riêng, và tắt được rung.

## 2. Mục tiêu, không làm, không được xảy ra

**Mục tiêu**

1. App cài đặt mới: danh sách nhóm chia mục, mỗi nhóm một màn hình con, điều hướng bằng Navigation Compose.
2. Bố cục bàn phím chỉnh được: chiều cao bàn phím, cỡ chữ trên phím, khoảng cách giữa các phím, chế độ một tay (trái/phải), có khung xem trước dùng chính `KeyboardView`.
3. Bật/tắt hàng số trên bàn phím chữ (Telex, VIQR; VNI luôn có hàng số).
4. Bàn phím số riêng cho ô nhập số, bàn phím điện thoại riêng cho ô số điện thoại.
5. Công tắc rung khi gõ.
6. TalkBack đọc tên phím khi rê ngón trên vùng phím (mang từ M2b sang).

**Không làm ở M3** (mốc sau)

| Hạng mục | Lý do, mốc |
|---|---|
| Âm thanh khi gõ (bộ âm, âm lượng) | Người dùng để sau. Spec tổng xếp bộ âm thanh vào theme: làm cùng M4. |
| Chỉnh độ mạnh, thời gian rung | Người dùng không cần lúc này; cần quyền `VIBRATE` và nhiều máy không chỉnh được độ mạnh. |
| Tab "Chủ đề" và mọi thứ về theme | M4. Ở M3 tab này ẩn hẳn (xem 3.1). |
| Chọn ký tự cạnh phím cách, vị trí phím emoji và phím đổi ngôn ngữ | Phải sửa bố cục theo cài đặt; để mốc sau, khi có phản hồi dùng thật. |
| Tài khoản, đăng nhập | Bản đầu không có đăng nhập (spec tổng, mục server). |
| Sticker/GIF | M6. |
| Gõ bằng cách nhấc ngón khi dùng TalkBack (lift-to-type) | M3 dùng cách chuẩn của TalkBack: rê để nghe, chạm hai lần để gõ. |

**Không được xảy ra** (dù chạy được vẫn là hỏng)

- Chép giao diện, biểu tượng, màu hay chữ của Laban Key. Chỉ học cách sắp xếp từ ảnh chụp người dùng gửi.
- Khung xem trước khác bàn phím thật (vẽ một bàn phím giả).
- Đổi cài đặt mà phải tắt mở lại bàn phím mới thấy tác dụng.
- Bàn phím chiếm quá nửa màn hình ở mức lớn nhất, hoặc phím nhỏ tới mức bấm trượt ở mức nhỏ nhất (giới hạn khi chạy, xem 4.1).
- TalkBack đọc to mật khẩu đang gõ cho người xung quanh nghe (xem 4.7).
- App cài đặt mới mất cài đặt nào đang có ở `SetupScreen` (mọi công tắc M1, M2 phải còn, chỉ đổi chỗ).
- Tăng kích thước APK đáng kể chỉ vì biểu tượng (xem 3.4).

## 3. App cài đặt

### 3.1 Khung chung

- Một `MainActivity`, Compose, Material 3, sáng/tối theo hệ thống như hiện nay.
- Điều hướng bằng Navigation Compose (thư viện `androidx.navigation:navigation-compose`). Mỗi màn hình một route, ví dụ `settings`, `settings/layout`, `settings/keys`, `settings/shortcuts`, `try`.
- Thanh tab dưới kiểu Laban Key có hai tab "Chủ đề" và "Cài đặt", nhưng **ở M3 ẩn thanh tab**: chỉ có màn hình Cài đặt. Code dựng sẵn khung có thanh tab (một cờ ẩn/hiện) để M4 bật tab Chủ đề mà không xếp lại.
- Nút ⚙ trên thanh công cụ bàn phím mở màn hình Cài đặt (đã có), nay qua route; app đang mở ở màn hình con nào thì về màn hình Cài đặt.

### 3.2 Màn hình Cài đặt (màn hình chính)

Theo bản phác người dùng duyệt (`.superpowers/brainstorm/.../settings-laban-style.html`):

- Thanh trên: chữ "Cài đặt", bên phải nút ⌨ mở màn hình **Gõ thử** (3.3, mục cuối).
- **Thẻ hướng dẫn bật bàn phím** ở đầu danh sách, chỉ hiện khi chưa xong hai bước (bật trong hệ thống, chọn làm bàn phím đang dùng). Nội dung và logic lấy từ `SetupCard`/`SetupStatus` hiện có. Xong cả hai bước thì thẻ biến mất.
- Danh sách chia mục, tiêu đề mục chữ màu nhấn. Mỗi dòng: biểu tượng, tên nhóm, dòng mô tả xám. Dòng mô tả ghi giá trị đang đặt khi có thể (vd. "Telex", "Rung khi gõ: bật", "50 mục, tự xoá sau 1 giờ"), không thì ghi nhóm có gì.

| Mục | Dòng | Mô tả mẫu |
|---|---|---|
| Bàn phím | Bố cục bàn phím | "Chiều cao 100%, một tay: tắt" |
| | Phím | "Hàng số, ký tự ở góc phím, nhấn giữ 0,4 giây" |
| | Âm thanh và rung | "Rung khi gõ: bật" |
| Kiểu gõ | Kiểu gõ | "Telex · tiếng Việt bật" |
| | Gợi ý và tự sửa | "Gợi ý, tự sửa, học từ" (theo công tắc đang bật) |
| | Gõ tắt | "12 mục" hoặc "Tắt" |
| Tiện ích | Bộ nhớ tạm | "50 mục, tự xoá sau 1 giờ" hoặc "Tắt" |
| Quyền riêng tư | Dữ liệu và quyền riêng tư | "Xoá dữ liệu đã học, bộ nhớ tạm" |
| Khác | Giới thiệu và giấy phép | phiên bản app |

### 3.3 Các màn hình con

Mỗi màn hình con có thanh trên với nút quay lại và tên nhóm. Nội dung:

- **Bố cục bàn phím**
  - Khung xem trước ở trên cùng: `KeyboardView` thật (qua `AndroidView`) dựng với cài đặt đang chỉnh, chỉ để xem (không nhận chạm). Kéo thanh trượt là khung đổi ngay, kể cả khi người dùng chưa thả tay (giá trị đang kéo chỉ dùng cho khung; lưu khi thả tay, như thanh trượt nhấn giữ hiện nay).
  - Thanh trượt "Chiều cao bàn phím": 80–130%, bước 5%, mặc định 100%.
  - Thanh trượt "Cỡ chữ trên phím": 80–130%, bước 5%, mặc định 100%.
  - Thanh trượt "Khoảng cách giữa các phím": 0–8 dp, bước 1 dp, mặc định 3 dp.
  - "Một tay": nút chọn ba ô Trái / Tắt / Phải.
  - Nút "Khôi phục mặc định" cho riêng các mục của màn hình này.
- **Phím**
  - "Hàng số trên bàn phím chữ" (công tắc). Chỉ tắt được khi kiểu gõ là Telex hoặc VIQR; khi kiểu gõ là VNI, công tắc hiện bật và bị khoá, kèm ghi chú "Kiểu gõ VNI dùng số để bỏ dấu nên luôn có hàng số" (người dùng chốt).
  - "Hiện số và ký hiệu ở góc phím" (đã có, chuyển từ `SetupScreen`).
  - "Thời gian nhấn giữ" (đã có).
  - Dòng chữ nhỏ mô tả cử chỉ (đã có).
- **Âm thanh và rung**
  - "Rung khi gõ" (công tắc, mặc định bật). Ghi chú nhỏ: bàn phím dùng kiểu rung của hệ thống; nếu tắt "phản hồi chạm/rung bàn phím" trong Cài đặt hệ thống thì không rung (xem 4.5).
  - Không có mục âm thanh ở M3.
- **Kiểu gõ**: chọn Telex/VNI/VIQR, "Gõ tiếng Việt", "Đặt dấu kiểu mới", "Tự khôi phục từ không phải tiếng Việt", hai tuỳ chọn Telex (chỉ hiện khi chọn Telex). Đều đã có, chuyển chỗ.
- **Gợi ý và tự sửa**: "Hiện gợi ý từ", "Tự sửa lỗi gõ", "Học từ bạn hay gõ". Đã có.
- **Gõ tắt**: công tắc "Gõ tắt" ở đầu, bên dưới là danh sách gõ tắt (gộp `ShortcutScreen` hiện có vào đây, thay vì một màn hình riêng mở bằng nút).
- **Bộ nhớ tạm**: các mục đã có ở M2b (bật/tắt, giữ tối đa, tự xoá sau, ghi chú quyền riêng tư).
- **Dữ liệu và quyền riêng tư**: "Xoá dữ liệu đã học" (hộp xác nhận như hiện nay), "Xoá bộ nhớ tạm (giữ mục đã ghim)", đoạn chữ ngắn nói bàn phím lưu gì trên máy (từ đã học, gõ tắt, emoji gần đây, bộ nhớ tạm) và không gửi đi đâu.
- **Giới thiệu và giấy phép**: phiên bản app; nội dung các file `NOTICE.txt` đã đóng gói (`assets/dict/NOTICE.txt` của Leipzig Corpora, giấy phép CC BY yêu cầu ghi nguồn; `assets/emoji/NOTICE.txt` và `LICENSE-UNICODE.txt`), đọc thẳng từ assets để không lệch.
- **Gõ thử** (mở từ nút ⌨): bốn ô nhập để thử bàn phím: chữ thường, mật khẩu, số, số điện thoại. Hai ô cuối dùng để thử bàn phím số và bàn phím điện thoại. Thay cho hai ô gõ thử đang nằm cuối `SetupScreen`.

### 3.4 Biểu tượng

Dùng biểu tượng Material (Google, giấy phép Apache 2.0), nét đồng đều. Không dùng emoji làm biểu tượng trong app cài đặt. Không thêm `material-icons-extended` (thư viện rất lớn, app chưa bật thu gọn mã): dùng biểu tượng có sẵn trong `material-icons-core`, cái nào thiếu thì thêm riêng dưới dạng vector drawable lấy từ Material Symbols, ghi nguồn trong màn hình Giới thiệu.

## 4. Bàn phím

### 4.1 Kích cỡ

Ba giá trị trong `KeyboardSettings` (4.6) áp vào `KeyboardView`:

- **Chiều cao**: chiều cao mỗi hàng = `key_row_height` (54dp dọc, 40dp ngang như hiện có) × phần trăm. Bảng emoji và bộ nhớ tạm cao theo bàn phím nên tự đổi theo. Thanh gợi ý, thanh công cụ và ô của bảng nhấn giữ giữ nguyên chiều cao.
- **Cỡ chữ**: cỡ chữ nhãn phím (22sp/15sp hiện nay) và chữ phụ ở góc phím nhân với phần trăm.
- **Khoảng cách**: khe giữa các phím (hiện cố định 3dp) lấy từ cài đặt. Vùng nhận chạm của phím không đổi (khe không làm hụt chạm), chỉ phần vẽ phím co lại.

**Giới hạn khi chạy** (quyết định của Claude, để giữ mục "không được xảy ra"): thanh trượt vẫn là 80–130% trên mọi máy, nhưng chiều cao hàng thật được kẹp bởi một hàm thuần:

- phần thanh trên cùng cộng các hàng phím (không tính khoảng đệm thanh điều hướng) không vượt quá 50% chiều cao cửa sổ, ở cả màn hình dọc và ngang;
- hàng phím không thấp hơn 36dp khi dọc, 30dp khi ngang;
- nếu hai điều trên mâu thuẫn (màn hình quá thấp) thì giữ mức tối thiểu;
- giới hạn 50% chỉ chặn phần tăng thêm: không bao giờ kéo hàng thấp hơn chiều cao mặc định (100%). Điện thoại nằm ngang thấp (khoảng 360dp) ở mức mặc định đã hơi quá 50%; bàn phím của người không chỉnh gì giữ nguyên như M2b (quyết định của Claude khi viết kế hoạch, để không phá các kiểm tra chiều cao hiện có);
- số hàng tính theo bố cục đang hiện (5 hàng khi có hàng số), nên cùng một phần trăm có thể cho hàng thấp hơn ở VNI;
- app cài đặt không báo việc kẹp: trên máy nhỏ, kéo thanh trượt quá một mức thì bàn phím không cao thêm nữa, khung xem trước cho thấy đúng điều đó vì dùng cùng hàm.

Áp ngay khi cài đặt đổi (bàn phím đang theo dõi Flow cài đặt như mọi cài đặt khác), kể cả khi bàn phím đang mở.

### 4.2 Một tay

- Bàn phím thu còn 80% bề ngang (do builder chốt con số cuối sau khi thử trên emulator), dồn về bên đã chọn. Phần trống bên kia có hai nút xếp dọc: đổi sang bên kia, và thoát chế độ một tay.
- Nút 🤏 trên thanh công cụ (đang báo "sắp có") nay bật/tắt chế độ một tay; bật lên thì dùng bên đã chọn lần trước, mặc định bên phải.
- Chế độ một tay là một cài đặt lưu lại (`OFF`/`LEFT`/`RIGHT`), đổi từ thanh công cụ hay từ app đều như nhau.
- Thanh trên cùng, bảng emoji và bảng bộ nhớ tạm vẫn đủ bề ngang; chỉ vùng phím thu lại.
- Khi màn hình ngang: vẫn theo cài đặt (người dùng tự tắt nếu không cần).

### 4.3 Hàng số

Cài đặt "Hàng số trên bàn phím chữ" (mặc định tắt) chọn bố cục `qwerty_number_row` cho Telex và VIQR. VNI vẫn luôn dùng bố cục có hàng số như hiện nay.

### 4.4 Bàn phím số và bàn phím điện thoại

Bố cục JSON mới, mở tự động theo loại ô nhập (thay cho việc mở trang ký hiệu như `FieldPolicy.prefersSymbols` đang làm):

| Loại ô | Bố cục | Phím |
|---|---|---|
| `TYPE_CLASS_NUMBER` | `number.json` | 1–9, 0 xếp kiểu máy tính bỏ túi/điện thoại (3 cột), ⌫, ↵. Dấu `.` chỉ hiện khi ô có cờ `NUMBER_FLAG_DECIMAL`, dấu `-` khi có `NUMBER_FLAG_SIGNED` (builder chọn: ẩn hay hiện mờ). Một phím chuyển sang bàn phím ký hiệu, một phím về bàn phím chữ. |
| `TYPE_CLASS_PHONE` | `phone.json` | 1–9, 0, `*`, `#`, `+`, phím phụ chứa `,` (dừng), `;` (chờ), `(`, `)`, `-`, dấu cách, ⌫, ↵, phím về bàn phím chữ. |
| `TYPE_CLASS_DATETIME` | `number.json` có thêm `/`, `:`, `-` | như số, phím phụ cho ký tự ngày giờ. |

- Không có hàng gợi ý cho các ô này (đã không gợi ý); thanh trên cùng hiện thanh công cụ như mọi khi không có gợi ý.
- Bàn phím số dùng chung chiều cao, cỡ chữ, khoảng cách của 4.1; phím to hơn vì ít cột.
- Không có công tắc bật/tắt bàn phím số: ô số luôn mở bàn phím số. (Bản phác có công tắc này; bỏ vì không có lý do để tắt.)

### 4.5 Rung

- Cài đặt "Rung khi gõ" (mặc định bật). Tắt thì không có view nào của bàn phím gọi `performHapticFeedback` (vùng phím, thanh gợi ý, thanh công cụ, bảng emoji, bảng bộ nhớ tạm, thanh tìm emoji, nút một tay).
- Bật thì giữ cách hiện nay: `performHapticFeedback` với kiểu rung của hệ thống, không cần quyền `VIBRATE`. Hệ quả: nếu người dùng tắt rung bàn phím/phản hồi chạm trong Cài đặt hệ thống thì bật trong app cũng không rung. App không cố vượt qua cài đặt hệ thống (từ Android 13 app thường không làm được việc đó nữa).

### 4.6 Cài đặt mới trong `KeyboardSettings`

| Khoá | Kiểu | Mặc định | Giới hạn khi đọc |
|---|---|---|---|
| `keyboardHeightPercent` | Int | 100 | 80..130 |
| `keyTextPercent` | Int | 100 | 80..130 |
| `keyGapDp` | Int | 3 | 0..8 |
| `oneHanded` | `OFF`/`LEFT`/`RIGHT` | `OFF` | giá trị lạ → `OFF` |
| `oneHandedSide` | `LEFT`/`RIGHT` | `RIGHT` | bên dùng khi bật từ thanh công cụ |
| `numberRow` | Boolean | false | |
| `hapticsEnabled` | Boolean | true | |

Lưu cùng DataStore hiện có, đọc với giới hạn như các cài đặt M2b (giá trị ngoài khoảng thì kẹp lại, không làm sập).

### 4.7 TalkBack đọc tên phím

- `KeyboardView` có `ExploreByTouchHelper` (dùng lại `CellAccessibility` của M2b): mỗi phím là một nút ảo, mô tả bằng tiếng Việt ("a", "Viết hoa", "Xoá", "Dấu cách", "Xuống dòng" hoặc tên hành động của ô nhập như "Gửi", "Ký hiệu", "Bàn phím chữ", "Đổi ngôn ngữ", các phím của trang sửa văn bản và bàn phím số).
- Rê ngón để nghe tên phím, chạm hai lần để gõ.
- **Ô mật khẩu** (người dùng chọn cách của bàn phím gốc Android): khi ô đang mở là ô riêng tư (`FieldPolicy.isPrivate`: mật khẩu chữ, chữ hiện, web, mật khẩu số), phím ký tự được đọc là "dấu chấm" thay cho tên phím, trừ khi đang có tai nghe (có dây, Bluetooth hoặc USB, kiểm qua `AudioManager.getDevices(GET_DEVICES_OUTPUTS)`). Phím chức năng (Xoá, Viết hoa, Xuống dòng...) vẫn đọc tên vì không lộ gì. Ô ẩn danh (`IME_FLAG_NO_PERSONALIZED_LEARNING`) không phải mật khẩu nên vẫn đọc tên phím. Khi TalkBack bật, nhấn giữ và cử chỉ vuốt của vùng phím không chạy (TalkBack tự dùng cử chỉ).
- Danh sách nút ảo cập nhật khi đổi trang phím, viết hoa, một tay.

## 5. Cách làm đã chọn

**Điều hướng trong app cài đặt**

| Cách | Được | Mất |
|---|---|---|
| **A. Navigation Compose (đã chọn)** | Nút Back, vuốt về, xoay màn hình, mở thẳng một màn hình đều có sẵn. | Thêm một thư viện. |
| B. Tự quản lý danh sách màn hình | Không thêm thư viện. | Tự lo Back, lưu trạng thái khi xoay, mở thẳng màn hình; càng nhiều màn hình càng dễ lỗi. |
| C. `androidx.preference` (XML) | Có sẵn dòng cài đặt, công tắc. | Không hợp Compose đang dùng, khó làm khung xem trước và thanh trượt theo ý, trông cũ. |

Người dùng chọn A.

**Cách sắp xếp app**: người dùng chê ba bản phác đầu (danh sách đơn giản, tab dưới bốn tab, lưới ô) và chọn theo cách của Laban Key (tab dưới hai tab, danh sách chia mục có mô tả); chấp nhận tạm, biểu tượng sẽ làm đẹp hơn bằng Material Icons (3.4).

**Khung xem trước**: chỉ có một cách hợp lý là nhúng `KeyboardView` thật; vẽ bàn phím giả dễ lệch với bàn phím thật (vi phạm mục "không được xảy ra").

## 6. Ràng buộc

- Kotlin, Compose, minSdk 26, compileSdk 35, các phiên bản thư viện như M2b. Thư viện mới (Navigation Compose) tải từ Google Maven ở lần build đầu.
- Không đụng tới cách bàn phím chạy ở Direct Boot: cài đặt mới nằm cùng DataStore với cài đặt cũ.
- Không dịch ngược hay dùng tài nguyên của Laban Key.
- Logic thuần (giới hạn giá trị, chọn bố cục theo loại ô, mô tả dòng cài đặt, kích thước phím theo phần trăm) tách khỏi view để test trên JVM; view và service test bằng Robolectric như M2.
- Các kiểm tra hiện có (`ProjectBImeServiceTest`: không rò service, khoảng đệm thanh điều hướng, cửa sổ IME không giãn cao) phải vẫn đạt sau khi chiều cao thành biến số.

## 7. Kiểm tra

- **JVM**: kẹp giá trị cài đặt; hàm chọn bố cục theo `inputType` (số, số thập phân, số có dấu, điện thoại, ngày giờ, chữ, VNI/hàng số); hàm tạo dòng mô tả cho từng nhóm; tính chiều cao/cỡ chữ/khe theo phần trăm.
- **Robolectric**: chiều cao `KeyboardView` ở 80%, 100%, 130% (dọc và ngang); bảng emoji cao theo bàn phím; một tay thu vùng phím về đúng bên và hai nút bên cạnh hoạt động; tắt rung thì không có `performHapticFeedback` (đếm qua lớp con hoặc shadow); TalkBack đọc tên và gõ được phím bằng `ExploreByTouchHelper`, ô mật khẩu đọc "dấu chấm" khi không có tai nghe và đọc tên khi có (giả lập thiết bị âm thanh qua shadow của `AudioManager`); hàm kẹp chiều cao ở máy 360×640dp, 411×914dp, màn hình ngang, bố cục 4 và 5 hàng; service mở `number.json`/`phone.json` theo `EditorInfo`.
- **App**: điều hướng giữa các màn hình (test Compose nếu thêm `ui-test-junit4` chạy trên Robolectric, hoặc test hàm thuần cho route); mọi cài đặt cũ vẫn có chỗ chỉnh (đối chiếu danh sách trường của `KeyboardSettings`).
- **Emulator**: kéo từng thanh trượt và thấy khung xem trước đổi; bàn phím trong app khác đổi theo ngay; ô số, ô điện thoại, ô ngày giờ trong màn hình Gõ thử mở đúng bàn phím; một tay trái/phải, đổi bên, thoát; tắt rung; TalkBack rê ngón đọc phím và gõ được; nút ⚙ mở Cài đặt; xoay màn hình ở màn hình con giữ nguyên chỗ.

## 8. Để builder tự chốt

- Bề ngang chính xác ở chế độ một tay (khởi điểm 80%) và hình dạng hai nút ở phần trống.
- Thứ tự và nhãn phím chính xác của `number.json`, `phone.json`, phím phụ của ô ngày giờ, cách thể hiện phím `.`/`-` khi ô không cho phép.
- Tên route, cách tổ chức file Compose (mỗi màn hình một file là hợp lý).
- Cách đọc nội dung `NOTICE.txt` từ assets của module `:keyboard` trong app.
- Có thêm `ui-test-junit4` để test điều hướng hay không.
- Cách theo dõi tai nghe cắm/rút giữa lúc gõ (đọc lại mỗi lần tạo mô tả nút ảo là đủ, hoặc đăng ký `AudioDeviceCallback`).

## 9. Việc kèm theo khi làm M3

- Cập nhật spec tổng: mốc M3 ghi lại nội dung thật (bỏ âm thanh, chuyển sang M4 cùng theme; chuyển "ký tự cạnh phím cách, vị trí phím emoji/đổi ngôn ngữ" sang mốc sau); mục 5.1 ghi bàn phím số và điện thoại đã có.
- Hai lỗi nhỏ còn lại từ M2b, sửa nếu tiện (không bắt buộc cho M3): lần chép đầu tiên ngay sau khi bàn phím khởi động bị bỏ lỡ; tìm `heart` thì 🥰 đứng trước ❤️ vì bằng điểm.
