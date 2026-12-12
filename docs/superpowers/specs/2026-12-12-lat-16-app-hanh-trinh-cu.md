# Lát 16 — App Flutter, hành trình cũ: Đặc tả

- Ngày: 2026-12-12
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 2, 7, 9 (CI), 10 (lát 16), 11
- Nền: API sinh viên `/api/v1/me/**` và web sinh viên của v1 (lát 2–6). Lát 13–15 đã xong backend cho lát 17.
- Trạng thái: BA đã duyệt (2026-12-12): 9.1 A, 9.2 A, 9.3 A, 9.4 B

## 1. Mục đích

Sinh viên đăng ký chỗ ở bằng điện thoại Android, từ đăng nhập tới lúc biết mình ở phòng nào. Lát này cũng dựng khung app (đăng nhập, gọi API, báo lỗi, build, cài đặt) để lát 17 chỉ còn thêm màn tự phục vụ.

**Xong khi** cả hành trình sau chạy được trên **một điện thoại Android thật**, với `https://campusstay.bid`, bằng bản release đã ký:
1. Nhập MSSV, nhận mã OTP qua email thật, đăng nhập. Tắt hẳn app rồi mở lại vẫn còn đăng nhập.
2. Làm khảo sát, sửa lại khảo sát.
3. Giữ chỗ một loại phòng, thấy đồng hồ đếm ngược đúng theo giờ máy chủ.
4. Thanh toán hóa đơn, app tự chuyển sang "Đã thanh toán" mà không phải bấm tải lại.
5. Sau khi quản lý xếp phòng trên web, app hiện tòa, phòng, giường và bạn cùng phòng.

Thêm vào đó:
- Mất mạng, hết phiên, hết suất, hết hạn giữ chỗ đều có thông báo tiếng Việt rõ ràng. App không treo và không gửi trùng đơn.
- CI chạy `flutter analyze`, `flutter test` và build APK. CI backend và web vẫn xanh.

## 2. Phạm vi

**Có:**
- Thư mục `mobile/` với các màn ở mục 4.
- Thay đổi nhỏ ở backend cho phiên đăng nhập của app (mục 6).
- CI, chữ ký bản release, cách phát file cài, tài liệu.

**Không:**
- Lát 17: tự nhận và trả phòng, mã cửa, biên bản và camera, khiếu nại, số tài khoản, tiến độ hoàn, danh sách thông báo.
- Phần cộng: iOS, thông báo đẩy, đưa lên Google Play.
- Màn cho nhân viên. Nhân viên vẫn dùng web.
- Dùng khi không có mạng, lưu dữ liệu trên máy (trừ phiên đăng nhập).
- Giao diện tối, tiếng Anh.
- Đổi web sinh viên. Web giữ nguyên và vẫn dùng được song song.

## 3. Hiện trạng (đã kiểm tra)

| Việc | Kết quả | Hệ quả |
|---|---|---|
| API cho hành trình này | Đã đủ, web đang dùng | Không cần API mới |
| Máy chủ nhận yêu cầu từ app Dart | Có, trả JSON bình thường, Cloudflare không chặn | Không đổi nginx cho phần API |
| Phiên đăng nhập | Token sống **8 giờ**, không có cách gia hạn | Câu hỏi 9.1 |
| Mã QR | Là ảnh trên `img.vietqr.io`, do backend tạo link | Sinh viên mở app trên chính điện thoại dùng để trả tiền nên **không tự quét được**. Câu hỏi 9.2 |
| Lỗi 429 của nginx | Trả HTML, không phải JSON | App phải hiểu cả lỗi không phải JSON |
| Email sinh viên mẫu trên VPS | Là địa chỉ giả `@demo.campusstay.local`, thư không tới | Trước khi thử, đổi email một sinh viên sang hộp thư thật |
| Repo GitHub | Riêng tư | Không phát APK cho sinh viên qua GitHub được. Câu hỏi 9.3 |
| Máy dev | Có Flutter 3.50.2, Android SDK 36, máy ảo Pixel 10. Thiếu `cmdline-tools`, chưa xác nhận được giấy phép SDK | Phải cài thêm trước khi code (mục 8). **Chưa thử build APK nào trên máy này** |

## 4. Các màn

Sau khi đăng nhập có 4 tab ở dưới: **Trang chủ · Đăng ký · Phòng · Hóa đơn**. Nhãn, quy tắc ẩn hiện và câu chữ theo đúng web sinh viên hiện có, trừ những chỗ ghi dưới đây.

### 4.1 Đăng nhập
- Nhập MSSV → "Gửi mã" → nhập mã 6 số. Nút "Gửi lại" khóa 60 giây. Có nút "Đổi MSSV".
- Câu thông báo không cho biết MSSV có tồn tại hay không, như web.
- Sinh viên phải rời app để mở email. Quay lại thì app vẫn ở bước nhập mã.

### 4.2 Trang chủ
- Lời chào, MSSV, tình trạng khảo sát, nút làm hoặc sửa khảo sát.
- Thẻ **"Việc tiếp theo"** có một nút dẫn tới đúng màn. App lấy trường hợp đầu tiên khớp:
  1. Đơn đang chờ thanh toán → "Thanh toán trước …".
  2. Còn hóa đơn khác chưa trả → "Bạn còn N hóa đơn chưa trả".
  3. Đã trả tiền, chờ xếp phòng → "Đang chờ xếp phòng".
  4. Đang trong đợt và chưa có đơn → "Gia hạn giường trước …" nếu giữ được giường cũ, còn lại "Đăng ký phòng". Đứng trước mục 5 để người đang ở không lỡ đợt gia hạn (BA duyệt sửa 2026-12-12).
  5. Đã có giường → "Phòng của bạn: …".
  6. Còn lại → "Hiện không có việc cần làm".
- Hồ sơ (chỉ xem) và nút Đăng xuất nằm ở góc trên.

### 4.3 Khảo sát
- Mỗi câu chọn từ 1 đến 5 bằng nút, hiện nghĩa của mức 1 và mức 5. Phải trả lời đủ mới lưu được. Câu mới thêm được đánh dấu "câu mới".

### 4.4 Đăng ký
- Đợt đang mở, đếm ngược tới lúc đóng.
- Đợt gia hạn: giữ giường cũ, hoặc lý do không giữ được và nút đăng ký mới cùng loại phòng.
- Đợt đăng ký mới: danh sách loại phòng, giá, số suất còn. Giữ chỗ một mình, tạo nhóm hoặc vào nhóm bằng mã 6 ký tự.
- Đơn hiện tại: trạng thái, hạn giữ chỗ, nhóm, nút hủy (hỏi lại trước khi hủy), phần thanh toán.

### 4.5 Thanh toán và hóa đơn
- Danh sách mọi hóa đơn, gồm cả điện nước, bồi thường và quá hạn. Bấm vào xem từng khoản, đã trả, còn lại, lịch sử giao dịch. Hóa đơn điện nước có cách tính, trình bày dạng thẻ thay vì bảng 720px của web.
- Còn nợ thì hiện mã QR, số tiền, số tài khoản, tên tài khoản, nội dung chuyển khoản. Ba dòng có nút **Sao chép**: số tài khoản, số tiền, nội dung.
- Có nút **"Lưu mã QR vào máy"** để chọn ảnh trong app ngân hàng.
- Ảnh QR không tải được (dịch vụ VietQR lỗi) thì phần thông tin chuyển khoản vẫn hiện đủ để chuyển tay.
- App **không** có nút "Giả lập đã chuyển khoản" (BA chọn 9.4 B). Khi demo thì bấm giả lập trên web, app tự cập nhật trong khoảng 5 giây.

### 4.6 Phòng
- Chưa có phòng, đang chờ xếp phòng, hoặc thông tin phòng, giường, bạn cùng phòng, trạng thái đơn.
- Đơn chưa nhận phòng vẫn ghi "mang CCCD/thẻ sinh viên tới quầy KTX". Lát 17 thay dòng này bằng nút "Nhận phòng".
- Biên bản và khoản hoàn chưa có trong app ở lát này. Sinh viên xem trên web.

## 5. Quy tắc chung của app

### 5.1 Giờ
- Mọi đếm ngược tính theo giờ máy chủ trả về, không theo đồng hồ điện thoại. Nhờ vậy vẫn đúng khi tua giờ demo hoặc khi điện thoại sai giờ.
- Giờ hiển thị luôn là giờ Việt Nam, dù điện thoại đặt múi giờ khác.
- Profile demo đang bật thì trên cùng có dòng "Giờ demo: …", như web.

### 5.2 Gọi API
- Không tự gửi lại yêu cầu **ghi** (giữ chỗ, hủy, vào nhóm, lưu khảo sát). Gửi mà mất mạng giữa chừng thì app tải lại trạng thái từ máy chủ rồi mới cho bấm tiếp, vì đơn có thể đã được tạo.
- Nút ghi bị khóa trong lúc đang gửi.
- Đang chờ thanh toán thì hỏi lại máy chủ mỗi 5 giây, **chỉ khi app đang mở trên màn hình**. Quay lại app từ app ngân hàng thì tải lại ngay. Các màn khác có kéo xuống để tải lại.
- Mỗi yêu cầu chờ tối đa 15 giây.

### 5.3 Lỗi

| Tình huống | App làm |
|---|---|
| Backend trả `ApiError` | Hiện nguyên `message` tiếng Việt |
| 401 khi đang dùng | Xóa phiên, về màn đăng nhập, báo "Phiên đăng nhập đã hết" |
| 401 khi nhập mã OTP | Báo sai mã, ở lại màn |
| 429 không phải JSON | "Bạn thao tác quá nhanh, hãy thử lại sau một phút" |
| 5xx hoặc nội dung không đọc được | "Máy chủ đang bận, hãy thử lại" |
| Mất mạng, quá giờ | "Không kết nối được máy chủ" và nút Thử lại |
| Trạng thái app chưa biết tới (app cũ, backend mới) | Hiện "Trạng thái khác, hãy cập nhật ứng dụng", không lỗi màn hình |

### 5.4 Bảo mật
- Token lưu trong `flutter_secure_storage`, không ghi vào log. Tắt sao lưu dữ liệu app của Android để token không theo bản sao lưu ra ngoài.
- Đăng xuất thì xóa token trên máy.
- Bản release chỉ gọi HTTPS. Chỉ bản debug được gọi HTTP tới máy dev.
- Quyền Android: Internet (mẫu dự án Flutter chỉ khai quyền này cho bản debug, phải tự thêm cho bản release). Không xin camera, vị trí, danh bạ. Để lưu ảnh QR, Android 10 trở xuống cần thêm quyền ghi ảnh; từ Android 11 thì không.

## 6. Kỹ thuật

- **Mã ứng dụng:** `bid.campusstay.app` (theo tên miền nhóm sở hữu). Đã phát file cài thì **không đổi được nữa**. Tên hiển thị: "CampusStay".
- **Thư viện thêm vào:** `http`, `flutter_secure_storage`, `intl`, `flutter_localizations` (có sẵn trong Flutter), và `gal` để lưu ảnh QR. Không dùng thư viện quản lý trạng thái hay sinh mã: app có 6 màn và một luồng dữ liệu đơn giản, đồ có sẵn của Flutter là đủ.
- **Địa chỉ máy chủ:** đặt lúc build (`--dart-define=API_BASE=…`), mặc định là `https://campusstay.bid`.
- **Android tối thiểu:** 7.0 (API 24), mặc định của Flutter 3.50.
- **Màu chủ đạo** `#F37021`, như web.
- **Chữ ký release:** khóa do BA tự tạo và giữ, không đưa vào git hay gửi qua chat. Mất khóa thì không cập nhật được bản đã cài, người dùng phải gỡ ra cài lại. Vì vậy phải có bản sao lưu của khóa.
- **CI:** thêm job `mobile`: `flutter analyze`, `flutter test`, build APK debug. Cố định phiên bản Flutter 3.50.2. CI không giữ khóa release; bản release build trên máy dev.

### Thay đổi backend
- `POST /api/v1/auth/otp/verify` nhận thêm trường không bắt buộc `app: true`. Có trường này thì token sống theo `app.jwt.app-ttl` (mặc định 30 ngày), không có thì vẫn 8 giờ như cũ.
- Web không gửi trường này nên không đổi gì.
- Khóa tài khoản vẫn có tác dụng ngay, vì mỗi yêu cầu đều kiểm tra lại tài khoản.
- Không có migration.

## 7. Kiểm thử

**Tự động (`flutter test`, chạy trên CI):**
- Lớp gọi API: từng dòng ở bảng 5.3; yêu cầu ghi không bị gửi lại.
- Đếm ngược theo giờ máy chủ khi đồng hồ máy lệch; hiển thị giờ Việt Nam khi máy ở múi giờ khác; định dạng tiền.
- "Việc tiếp theo" cho đủ 6 trường hợp.
- Test widget: đăng nhập; khảo sát thiếu câu không lưu được; giữ chỗ một mình, tạo nhóm, vào nhóm; hết suất; hủy đơn; hóa đơn còn nợ, trả một phần, trả đủ; tự chuyển sang "Đã thanh toán"; ba trạng thái phòng.
- App vào nền thì ngừng hỏi lại mỗi 5 giây, mở lại thì tải ngay.
- Mọi trạng thái trong enum của backend đều có nhãn tiếng Việt. Test đọc thẳng file Java, như `settingLabels.test.ts`.
- Màn hình hẹp 360 và cỡ chữ hệ thống 1,3 không bị tràn.

**Backend:** có `app: true` thì token 30 ngày, không có thì 8 giờ; token dài của tài khoản bị khóa thì bị từ chối.

**Chạy tay, ghi kết quả vào PR:**
1. Máy ảo với backend trên máy dev, profile `demo`: đi hết kịch bản ở mục 1, thêm gia hạn giường cũ và vào nhóm.
2. Điện thoại thật với VPS: đi hết kịch bản ở mục 1. Bước này **làm thay đổi dữ liệu demo trên VPS** nên phải hỏi BA trước và sao lưu trước.
3. Tắt mạng đúng lúc bấm "Giữ chỗ", bật lại: chỉ có một đơn.

**Giới hạn:** test tự động dùng dữ liệu JSON mẫu, nên không phát hiện được việc backend đổi tên trường. Bước chạy tay 1 kiểm việc này.

## 8. Việc cần BA chuẩn bị

| Việc | Khi nào |
|---|---|
| Trong Android Studio: SDK Manager → SDK Tools → cài "Android SDK Command-line Tools". Sau đó chạy `flutter doctor --android-licenses` và tự đọc, chấp nhận giấy phép | Trước khi code |
| Một điện thoại Android thật, bật chế độ nhà phát triển | Trước bước chạy tay 2 |
| Một sinh viên trên VPS có email thật để nhận OTP, đổi trong màn Sinh viên | Trước bước chạy tay 2 |
| Tự tạo khóa ký và cất bản sao. Mình sẽ đưa lệnh | Trước khi build release |

## 9. Câu hỏi cho BA (đã trả lời 2026-12-12)

**BA chọn:** 9.1 A · 9.2 A · 9.3 A · 9.4 B, vì web đã có nút giả lập nên app không cần.

**9.1 Đăng nhập app giữ được bao lâu?**
- **A (đề xuất):** 30 ngày trên app, web vẫn 8 giờ. Sinh viên không phải lấy OTP mỗi ngày. Đổi lại, mất điện thoại không khóa màn hình thì người khác vào được app cho tới khi quản lý khóa tài khoản.
- B: giữ 8 giờ như web. Không phải sửa backend, nhưng gần như lần nào mở app cũng phải lấy OTP.

**9.2 Trả tiền khi app và ngân hàng ở cùng một điện thoại?**
- **A (đề xuất):** nút "Lưu mã QR vào máy" để chọn ảnh trong app ngân hàng, kèm nút sao chép từng dòng. Cần thêm một thư viện nhỏ.
- B: chỉ có nút sao chép. Ít việc hơn, nhưng sinh viên dễ dán thiếu nội dung, và giao dịch thành "Không khớp".

**9.3 Phát file cài cho sinh viên và hội đồng thế nào?**
- **A (đề xuất):** đặt APK trên VPS, tải tại `https://campusstay.bid/app/campusstay.apk`, có thể in mã QR cho hội đồng quét. Cần thêm một thư mục trên VPS và vài dòng cấu hình nginx (không cho Cloudflare giữ bản cũ). Ai có link cũng tải được, nhưng phải có MSSV và OTP mới vào được. Android sẽ cảnh báo vì file không đến từ Google Play.
- B: chỉ cài qua cáp từ máy dev. Không phải làm gì thêm, nhưng mỗi điện thoại phải cắm máy.

**9.4 Nút "Giả lập đã chuyển khoản" trong app?**
- **A (đề xuất):** có, chỉ hiện khi backend chạy profile `demo`. Buổi bảo vệ không phụ thuộc vào mạng ngân hàng.
- B: không có. Khi demo phải chuyển tiền thật hoặc bấm giả lập trên web.

## 10. Quyết định senior (BA kiểm tra)

1. Hóa đơn trong app gồm mọi loại, không chỉ tiền phòng, vì sinh viên cần trả cả điện nước.
2. Thẻ "Việc tiếp theo" là phần duy nhất web không có. Trên điện thoại, sinh viên cần biết ngay phải làm gì.
3. Danh sách thông báo để lát 17, vì nội dung là mã cửa, trả phòng, bồi thường và quá hạn.
4. Không có cơ chế bắt buộc cập nhật app. Gặp trạng thái lạ thì app nhắc cập nhật.
5. Một PR cho cả lát.
