# Biên bản bàn giao — CampusStay FPT phiên bản 1.0.0

| | |
|---|---|
| Phiên bản | **1.0.0** (tag git `v1.0.0`) |
| Ngày chốt | 2026-12-10 |
| Mã nguồn | https://github.com/tisou47/campusstay-fpt (riêng tư), nhánh `main` |
| Cơ sở chốt | commit `5574749` (merge PR #9) cộng commit chốt phiên bản này |
| Vai trò | BA: chủ dự án · Senior dev: Claude |

Biên bản này ghi lại **những gì v1 đã có, những gì chưa làm, và mọi lỗi đã biết chưa sửa**. Phiên bản sau bắt đầu từ đây: đọc mục 6–8 trước khi lên kế hoạch v2.

---

## 1. Phạm vi v1 đã giao

Cả 10 lát trong thiết kế tổng thể (mục 12) đã xong. Mỗi lát có đặc tả được BA duyệt, kế hoạch thực hiện, test, một lượt review độc lập toàn nhánh, kiểm thử trên giao diện, và một PR đã merge với CI xanh.

| # | Lát | PR | Có gì |
|---|---|---|---|
| 0 | Khung dự án | (commit đầu) | Spring Boot + React + docker-compose (PostgreSQL, Mailpit); đăng nhập nhân viên; Flyway; CI GitHub Actions; Swagger |
| 1 | Không gian & kỳ học | #1 | Quản lý tòa, phòng, giường, loại phòng; sơ đồ tầng; kỳ học (Spring/Summer/Fall + năm); giá theo kỳ, chép giá từ kỳ trước; màn cấu hình nghiệp vụ |
| 2 | Sinh viên & OTP | #2 | Nhập sinh viên từ Excel/CSV có báo lỗi từng dòng; MSSV suy ra ngành và khóa; đăng nhập MSSV + mã OTP qua email; khảo sát thói quen |
| 3 | Đăng ký phòng | #3 | Sinh viên chọn loại phòng, thấy suất còn lại; giữ chỗ 24 giờ; gia hạn giữ giường cũ; nhóm bạn cùng phòng; chống bán vượt suất (test 20 luồng tranh 5 suất) |
| 4 | Thanh toán VietQR | #4 | Hóa đơn nhiều dòng, mã QR; webhook SePay có xác thực, chống trùng; trả thiếu, trả thừa, trả trễ; tiền cọc; danh sách "Cần hoàn" |
| 5 | Đồng hồ demo & tác vụ | #5 | Tua thời gian khi demo; tác vụ tự hết hạn giữ chỗ và chuyển trạng thái kỳ học |
| 6 | Xếp phòng | #6 | Xếp tự động theo nhóm và điểm hợp nhau; xem trước có giải thích rồi xác nhận; xếp tay ngoại lệ; email kết quả; chặn xếp khi đợt gia hạn chưa đóng |
| 7 | Nhận/trả phòng & đổi phòng | #7 | Biên bản tài sản có ảnh; đổi phòng; no-show; tự chuyển kỳ cho người ở lại đúng giường; quyết toán cọc; hoàn tiền phòng theo tỷ lệ |
| 8 | Điện nước | #8 | Nhập chỉ số tay hoặc CSV; chia tiền theo số đêm ở, khớp từng đồng; xem trước rồi phát hành; trừ nợ vào cọc khi trả phòng |
| 9 | Tổng quan & demo | #9 | Trang Tổng quan và Công nợ (xuất CSV); kịch bản demo 15 phút; lệnh đặt lại demo; test chạy cả kịch bản qua API |

**Tài liệu chính:**
- Thiết kế tổng thể: [docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md](superpowers/specs/2026-12-09-campusstay-fpt-design.md)
- Đặc tả từng lát: `docs/superpowers/specs/`; kế hoạch thực hiện: `docs/superpowers/plans/`
- Kịch bản demo: [docs/demo/kich-ban-demo.md](demo/kich-ban-demo.md); hướng dẫn chạy: [README.md](../README.md)
- Mô tả PR #1–#9 trên GitHub: chi tiết từng quyết định kèm "cái giá nếu sai"

## 2. Quyết định BA đã chốt

| Chủ đề | Quyết định | Lát |
|---|---|---|
| Cấu hình | Không cố định số liệu nghiệp vụ trong code. Tòa, phòng, giường, loại phòng, kỳ, giá, cọc, đơn giá điện nước đều sửa được trên giao diện | 1 |
| Kỳ học | 3 kỳ mỗi năm, tên dạng Fall2026, Spring2027 | 1 |
| MSSV | 2 chữ ngành + 2 số khóa + 4 số (SE180123 → ngành SE, khóa K18). Lệch với file chỉ cảnh báo | 2 |
| Nhập lại file | Ô "Trạng thái" để trống: sinh viên mới là Đang học, sinh viên cũ giữ trạng thái hiện tại | 2 |
| Kỳ Summer | Gia hạn chỉ tính từ kỳ liền trước, không bỏ qua Summer | 3 |
| Hủy đơn đã trả | Quản lý hủy đơn đã thanh toán thì hoàn toàn bộ, kể cả cọc | 4 |
| Xếp phòng | Chặn xem trước và xác nhận khi đợt gia hạn chưa đóng; xếp tay vẫn được | 6 |
| Rời phòng sớm | Hoàn 50% tiền phòng theo số ngày còn lại; no-show hoàn 0% tiền phòng, hoàn đủ cọc (cả hai là cấu hình) | 7 |
| Đổi loại phòng | Tính chênh lệch theo số ngày còn lại (cấu hình `ROOM_DIFF_MODE`) | 7 |
| Trả phòng giữa tháng | Hoàn cọc ngay; phần điện nước tháng chưa chốt thành hóa đơn sau | 8 |
| Định mức điện nước | Chia theo số đêm có người ở, không theo số giường | 8 |
| Tiền đã thu | Theo tiền thực nhận trừ khoản đã hoàn; cọc hiện riêng | 9 |
| Demo | Bắt đầu từ dữ liệu mẫu, giờ demo ghim 08:00 03/11/2026 | 9 |
| Công nợ | Hóa đơn giữ chỗ chưa trả không tính là công nợ | 9 |

## 3. Chạy, kiểm thử, demo

- **Chạy:** xem [README.md](../README.md). Cần Java 21, Node, Docker Desktop.
- **Test lúc chốt:**
  - backend `./mvnw verify` đạt, 0 lỗi (384 test theo báo cáo surefire/failsafe lúc chốt);
  - frontend `npm test` 35/35, `npm run build` đạt;
  - CI GitHub Actions chạy xanh trên `main`.
- **Cơ sở dữ liệu:** Flyway V1–V10, cộng dữ liệu mẫu `R__demo_data.sql` (chỉ profile `demo`, toàn bộ là **giả lập**).
- **Demo:** chạy `scripts/demo-reset.ps1` ngay trước buổi trình bày, rồi làm theo [kịch bản](demo/kich-ban-demo.md).

## 4. Chưa làm trong v1 (ngoài phạm vi, có chủ đích)

Theo thiết kế tổng thể mục 2 và 12, phần "+":

| Hạng mục | Ghi chú cho phiên bản sau |
|---|---|
| **k6 chịu tải** | Ưu tiên cao nhất: chứng minh chống bán vượt suất dưới tải thật. Hiện mới có test song song trong Testcontainers |
| Bảo trì phòng/giường | Có trạng thái "bảo trì" cho giường, chưa có quy trình báo hỏng, giao việc, nghiệm thu |
| Kỷ luật, điểm rèn luyện KTX | Chưa có |
| Ứng dụng mobile (Flutter) | Chưa có. API REST sẵn sàng dùng lại |
| Dịch vụ AI/ML ghép phòng | Chưa có. Thuật toán hiện là điểm có trọng số (cấu hình `MATCH_WEIGHT_*`) |
| Tích hợp thật FAP / FeID | Chỉ có cổng Adapter. Sinh viên vẫn nhập bằng file, đăng nhập bằng OTP |
| Kubernetes, Nginx production, HTTPS | Chưa có. Chỉ có docker-compose cho dev |
| Hợp đồng điện tử, sự kiện cộng đồng, cho thuê mùa hè | Ngoài phạm vi |
| Sinh viên tự xin đổi phòng | v1 chỉ quản lý đổi phòng |
| Phạt trả chậm, giá điện bậc thang, công tơ từng giường | v1 dùng đơn giá phẳng, một công tơ mỗi phòng |
| Bảng điều khiển cho sinh viên, báo cáo kế toán chuẩn, xuất PDF | Chưa có |

**Câu hỏi còn mở với BA** (thiết kế mục 14): số liệu thật của KTX Tân Uyên chưa có, gồm loại phòng thật, mức cọc, đơn giá và định mức điện nước. Mọi số trong v1 là giả lập, sửa được trên màn hình Cấu hình và Loại phòng.

## 5. Trước khi chạy thật (không phải demo)

v1 là bản trình diễn cho đồ án. Muốn đưa vào vận hành thật thì **phải** làm các việc sau:

1. Đặt biến môi trường `JWT_SECRET`. Để trống thì mỗi lần khởi động sinh khóa ngẫu nhiên, và mọi phiên đăng nhập mất khi khởi động lại.
2. Đặt `SEPAY_WEBHOOK_KEY`. Cân nhắc chuyển sang chữ ký HMAC-SHA256 mà SePay khuyên dùng; v1 dùng API Key theo đặc tả.
3. Thêm giới hạn OTP theo địa chỉ IP. v1 chỉ giới hạn theo MSSV, nên một người có thể làm nhiều sinh viên nhận email mã.
4. Thay Mailpit bằng máy chủ SMTP thật.
5. Không bật profile `demo`. Nút giả lập chuyển khoản và tua giờ chỉ tồn tại ở profile này.
6. Sao lưu PostgreSQL và thư mục ảnh biên bản (`UPLOAD_DIR`, mặc định `./data/uploads`).
7. Đặt sau HTTPS (Nginx hoặc tương đương) và giới hạn kích thước tải lên ở tầng proxy.
8. Bảng `demo_clock` có ở mọi profile nhưng chỉ profile demo dùng; có thể để nguyên.

## 6. Lỗi đã biết, chưa sửa

Tất cả đều được reviewer hoặc người làm đánh giá là **mức nhỏ**: không mất dữ liệu, không bán vượt suất, không sai tổng tiền. Những mục đã sửa ở lát sau không còn trong danh sách. Cột "Nguồn" là PR ghi nhận lỗi.

### 6.1 Không gian, kỳ học, cấu hình

| # | Lỗi | Nguồn |
|---|---|---|
| 1 | Hai yêu cầu tạo trùng cùng lúc (cùng mã hoặc cùng số phòng): yêu cầu thua nhận 500 thay vì 409. Dữ liệu vẫn đúng | #1 |
| 2 | Số phòng phân biệt hoa/thường: `a101` và `A101` có thể cùng tồn tại | #1 |
| 3 | Bấm "Thêm phòng" ngay sau khi sửa một phòng: form còn giữ giá trị cũ. Hộp tạo hàng loạt cũng vậy | #1 |
| 4 | Xóa trắng ô giá trong tab Giá: báo "Đã lưu" nhưng giá cũ vẫn còn. Chưa có chức năng xóa giá | #1 |
| 5 | Lỗi danh sách giá chỉ hiện thông báo chung; gửi `[null]` gây lỗi 500 | #1 |
| 6 | Lỗi cấu hình hiện tên khóa gốc (`HOLD_HOURS`) thay vì nhãn tiếng Việt | #1 |
| 7 | Cảnh báo lint (oxlint) chưa chạy trong CI | #1 |
| 8 | Số phòng và nhãn giường sắp theo chuỗi (101, 1001, 102…) | #6 |

### 6.2 Sinh viên, đăng nhập

| # | Lỗi | Nguồn |
|---|---|---|
| 9 | Chưa đo thời gian nhập 5.000 dòng; có thể mất vài chục giây | #2 |
| 10 | File .xlsx có nhiều dòng trống đã định dạng có thể bị báo nhầm vượt 5.000 dòng | #2 |
| 11 | CSV không phải UTF-8 hoặc dùng dấu chấm phẩy chỉ nhận thông báo chung | #2 |
| 12 | Hai người tạo cùng một email đúng cùng lúc: người sau nhận 500 thay vì 409 | #2 |
| 13 | Xóa sinh viên từ trang chi tiết, trang vẫn hiện sinh viên vừa xóa | #2 |
| 14 | Tìm kiếm sinh viên chưa xử lý riêng ký tự `%` và `_` | #2 |
| 15 | Bảng sinh viên phải cuộn ngang khi màn hình hẹp; hộp sửa câu hỏi đổi tiêu đề khi đang đóng | #2 |
| 16 | Thời gian phản hồi OTP khác nhau giữa MSSV có thật và không có (dò được MSSV tồn tại; MSSV vốn không bí mật) | #2 |

### 6.3 Đăng ký, thanh toán

| # | Lỗi | Nguồn |
|---|---|---|
| 17 | Giường chuyển sang bảo trì sau khi có đơn gia hạn: ghi nhận thanh toán chưa kiểm tra lại giường | #3 |
| 18 | Trang sinh viên chưa tự tải lại khi đồng hồ giữ chỗ về 0 | #3 |
| 19 | "Đăng ký loại phòng khác" hiện danh sách rỗng nếu loại phòng cũ không có giá ở kỳ mới | #3 |
| 20 | Hộp giữ chỗ còn giữ lựa chọn cũ sau khi Hủy; ngăn chi tiết đơn của quản lý không cập nhật sau khi hủy | #3 |
| 21 | Webhook thiếu `transferType` bị coi là tiền ra (trả 200) thay vì 400 | #4 |
| 22 | Số tiền ≥ 10^12, `id` dài hơn 100 ký tự hoặc ký tự NUL gây lỗi 500 (SePay gửi lại tối đa 8 lần) | #4 |
| 23 | Đúng giây hết hạn, xác nhận thanh toán có thể báo hết hạn và quay lui (SePay gửi lại sẽ đi luồng trả trễ) | #4 |
| 24 | SePay thiếu ngày giao dịch thì dùng giờ máy thay vì giờ nghiệp vụ | #4 |
| 25 | Ngày hoàn tiền nhận cả ngày trong tương lai | #4 |
| 26 | Giao dịch trả thừa đã hoàn phần thừa, nếu sau đó đơn bị hủy, không được đưa lại vào "Cần hoàn" | #4 |
| 27 | Hóa đơn hiện "Đã thanh toán" dù toàn bộ tiền đang được hoàn (trả đủ nhưng trễ cho đơn đã bị đơn mới thay thế) | #5 |

### 6.4 Tác vụ, đồng hồ demo

| # | Lỗi | Nguồn |
|---|---|---|
| 28 | Bấm "Chạy tác vụ" dồn nhiều lần: mỗi lần giữ một kết nối database | #5 |
| 29 | Database mới tinh tua một bước lớn trước lượt chạy đầu: có thể bỏ lỡ cảnh báo "tới ngày mở gia hạn" | #5 |
| 30 | Tua xong mà tác vụ lỗi: quản lý nhận 500 nhưng giờ đã tiến | #5 |
| 31 | Cột "cập nhật lúc" do database ghi theo giờ thật, không theo giờ demo | #5, #9 |
| 32 | Giờ demo trôi theo giờ thật từ lúc nạp dữ liệu; phải đặt lại demo ngay trước buổi trình bày | #9 |

### 6.5 Xếp phòng

| # | Lỗi | Nguồn |
|---|---|---|
| 33 | Hai bản xem trước có thể cùng "đang mở" nếu bấm đồng thời (bản cũ sẽ lỗi thời khi xác nhận) | #6 |
| 34 | Tỷ lệ lấp đầy trong báo cáo xếp phòng coi giường giữ cho đơn gia hạn là trống | #6 |
| 35 | Đơn thuộc loại phòng đã ngừng hoạt động bị bỏ qua lặng lẽ khi xem trước | #6 |
| 36 | Chạy lại seed demo đặt lại trạng thái bảo trì cho 2 giường R8 | #6 |
| 37 | Sinh viên sửa khảo sát sau khi xem trước không làm bản xem trước lỗi thời; điểm có thể lệch nhẹ | #6 |

### 6.6 Nhận/trả phòng, đổi phòng

| # | Lỗi | Nguồn |
|---|---|---|
| 38 | Đổi lên phòng đắt hơn (hóa đơn chênh lệch chưa trả) rồi đổi xuống lại: vẫn tạo khoản hoàn trong khi hóa đơn cũ còn mở | #7 |
| 39 | Check-in sớm booking gia hạn đúng giường khi booking kỳ cũ còn "Đang ở": tác vụ chuyển kỳ bỏ qua, phải trả phòng kỳ cũ bằng tay | #7 |
| 40 | Đổi mã một mục tài sản đã có trong biên bản làm hỏng mốc tính hư hỏng | #7 |
| 41 | Ảnh xem trước có thể rò bộ nhớ trình duyệt nếu đóng trang trước khi ảnh tải xong | #7 |
| 42 | Hai biên bản tạo cùng lúc có thể dùng chung một ảnh (chỉ nhân viên làm được) | #7 |
| 43 | Người vừa đổi lên phòng đắt hơn mà chưa trả chênh lệch, nếu rời sớm, được hoàn theo giá mới | #7 |

### 6.7 Điện nước

| # | Lỗi | Nguồn |
|---|---|---|
| 44 | Phòng bị vô hiệu sau tháng nhưng vẫn có đêm ở không hiện trên màn hình nhập chỉ số (CSV vẫn nhập được) | #8 |
| 45 | Nhập nhầm chỉ số tháng trước sau khi tháng sau đã nhập thì không sửa được (`READING_USED_LATER`), phải xử lý tay | #8 |
| 46 | Một lượt trả phòng trong tháng sau cũng buộc xem trước lại tháng đang chờ phát hành | #8 |
| 47 | Cọc trả hóa đơn điện nước chỉ ghi qua ghi chú và bảng quyết toán, không tạo giao dịch thanh toán | #8 |
| 48 | `UtilityService.issue` chạy một truy vấn mặc định thừa | #8 |
| 49 | Thiếu test trả thừa trên hóa đơn điện nước và test hai người lưu chỉ số cùng lúc | #8 |

### 6.8 Tổng quan, công nợ

| # | Lỗi | Nguồn |
|---|---|---|
| 50 | Trường quyết toán tên `unpaidUtilityAmount` nhưng đã gồm cả nợ chênh lệch giá; không có số riêng cho chênh lệch | #9 |
| 51 | Biểu đồ tiền thu theo tháng tính mọi kỳ, còn thẻ "Tiền thu kỳ …" chỉ tính kỳ đang chọn | #9 |
| 52 | CSV công nợ chưa chặn ô bắt đầu bằng ký tự tab hoặc xuống dòng | #9 |
| 53 | "Quá hạn lâu nhất" ghi 0 ngày với hóa đơn mới quá hạn chưa đủ 24 giờ | #9 |
| 54 | Thẻ "Cọc" tính cả KTX, không lọc theo kỳ | #9 |
| 55 | Tiền điện nước trừ vào cọc không tính là "tiền thu" mà nằm trong "cọc đã quyết toán" | #9 |
| 56 | Khi tải số liệu lỗi, trang Công nợ và thẻ Tổng quan hiện 0 ₫ thay vì báo lỗi | #9 |
| 57 | Khoản trả muộn đang chờ hoàn tạm thời vẫn tính là tiền thu | #9 |

## 7. Quyết định kỹ thuật cần biết khi phát triển tiếp

Mỗi PR có danh sách đầy đủ, kèm "cái giá nếu sai". Đây là những quyết định ảnh hưởng tới thiết kế các phiên bản sau:

- **Suất phòng tính động** từ trạng thái giường và đơn, khóa bằng `pg_advisory_xact_lock` cộng chỉ mục duy nhất từng phần. Không có bảng suất. Mọi luồng chiếm giường mới phải đi qua `QuotaService`.
- **Giờ nghiệp vụ** đi qua `Clock` được tiêm vào (`BusinessClock`). JWT, OTP và giới hạn tần suất dùng giờ thật. Code mới không được gọi `Instant.now()` cho nghiệp vụ.
- **Thứ tự khóa** đã thống nhất để tránh deadlock: đơn → hóa đơn → nhóm → suất, theo thứ tự tăng dần. Luồng mới cần theo đúng thứ tự này.
- **Tiền** là `NUMERIC(12,0)` đồng. Làm tròn xuống tới nghìn cho hoàn tiền và chênh lệch; điện nước chia theo phần dư lớn nhất.
- **Hóa đơn:** mỗi đơn đăng ký một hóa đơn nhiều dòng. Các loại khác (`UTILITY`, `DAMAGE`, `ROOM_DIFF`) không gắn với đơn.
- **Khoản hoàn** có hai nguồn: `refund_due` trên giao dịch (lát 4) và bảng `refunds` (lát 7). Tab "Cần hoàn" gộp cả hai.
- **Xem trước → xác nhận bằng mã băm** (lát 6, 8). Dữ liệu đổi sau khi xem trước thì báo `STALE_PREVIEW`.
- **Số liệu Tổng quan tính khi gọi API**, không có bảng tổng hợp. Khi quy mô lớn hơn một KTX thì cần xem lại.
- **Lỗi** luôn ở dạng `ApiError {code, message, details}`. Tài liệu và giao diện bằng tiếng Việt; tên trong code bằng tiếng Anh.

## 8. Gợi ý lộ trình v2

1. **k6 chịu tải** cho đăng ký và webhook: bằng chứng mạnh nhất cho hội đồng.
2. Làm cứng để vận hành thật (mục 5).
3. Sửa nhóm lỗi trả 500 thay vì 409/400 khi tạo trùng cùng lúc và khi webhook nhận dữ liệu lạ (lỗi 1, 12, 21, 22). Chúng có chung một cách sửa: chuyển vi phạm ràng buộc thành lỗi nghiệp vụ.
4. Sửa nhóm lỗi tiền (lỗi 26, 27, 38, 43, 47, 55, 57) trước khi có tiền thật.
5. Bảo trì phòng, rồi kỷ luật, rồi mobile hoặc AI, theo thứ tự thiết kế.
6. Lấy số liệu thật của KTX Tân Uyên và nhập qua màn hình cấu hình.

Mỗi phiên bản sau giữ đúng quy trình của v1: đặc tả → BA duyệt → code theo TDD → review → PR → BA đồng ý thì merge.

---

**Xác nhận bàn giao**

| | Họ tên | Ngày | Ký |
|---|---|---|---|
| BA / Chủ dự án | | | |
| Người bàn giao | Claude (senior dev) | 2026-12-10 | |
