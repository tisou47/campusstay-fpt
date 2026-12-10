# Lát 9 — Bảng điều khiển & hoàn thiện demo: Đặc tả

- Ngày: 2026-12-10
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), mục 1 ("Thành công nghĩa là"), mục 2 ("Thất bại nếu") và mục 12 (lát 9)
- Lát trước: lát 0–8 (đã merge)
- Trạng thái: BA đã duyệt (2026-12-10) theo đề xuất ở mục 7 (7.1 chọn A, 7.2 chọn A), bàn giao để code

## 1. Mục đích

Lát này làm hai việc:

1. **Bảng điều khiển** cho quản lý và kế toán. Mở ra là trả lời được ba câu hỏi: KTX đang lấp đầy bao nhiêu, đã thu được bao nhiêu tiền, sinh viên còn nợ bao nhiêu. Kèm danh sách việc cần làm hôm nay.
2. **Demo 15 phút chạy trơn** trước hội đồng. Demo đi qua trọn một vòng đời học kỳ (thiết kế tổng thể mục 1) và **không phải sửa dữ liệu tay trong database** (mục 2). Điều này được chứng minh bằng một test tự động chạy lại đúng kịch bản.

**Xong khi:**
- Quản lý đăng nhập thấy ngay bảng điều khiển với số liệu đúng. Mỗi con số đều khớp với một test tính tay.
- Có tài liệu kịch bản demo từng bước kèm thời lượng. Có một lệnh đặt lại demo.
- Test `DemoScriptIT` đi hết kịch bản qua API trên dữ liệu demo mới nạp và đạt.
- Các lỗi nhỏ đã hoãn ở lát 6–8 **mà khán giả sẽ nhìn thấy trong demo** đã được sửa (mục 6).

## 2. Phạm vi

**Có:**
- API số liệu tổng hợp và trang "Tổng quan" cho nhân viên.
- Xuất danh sách công nợ ra CSV.
- Tài liệu kịch bản demo.
- Script đặt lại demo.
- Test kịch bản đầu-cuối.
- Sửa các lỗi nhỏ mục 6.

**Không:**
- Biểu đồ phức tạp, báo cáo kế toán chuẩn, xuất PDF.
- Bảng điều khiển cho sinh viên. Trang chủ sinh viên giữ như hiện tại.
- k6 và các phần cộng (thiết kế tổng thể mục 12, dòng "+").

## 3. Số liệu

Mọi số liệu tính **tại thời điểm xem, theo giờ nghiệp vụ** (DemoClock), lọc theo **kỳ học**. Mặc định là kỳ `ACTIVE`; nếu không có thì lấy kỳ `OPEN` gần nhất. Số liệu được tính khi gọi API, không lưu bảng tổng hợp.

### 3.1 Lấp đầy
- **Mẫu số là giường dùng được:** giường `ACTIVE` thuộc phòng `ACTIVE` và loại phòng đang hoạt động. Giường bảo trì được đếm riêng, không nằm trong mẫu số.
- **Đang ở:** booking `CHECKED_IN` của kỳ. **Đã xếp chờ nhận:** booking `ASSIGNED` của kỳ. **Trống:** phần còn lại.
- **Tỷ lệ lấp đầy** = (đang ở + đã xếp) / giường dùng được.
- Hiện theo **tòa**, theo **loại phòng × giới tính**, và tổng.

### 3.2 Đơn đăng ký của kỳ
Đếm theo trạng thái: chờ thanh toán, đã trả chờ xếp, đã xếp, hết hạn, đã hủy. Có thêm số suất còn trống theo cụm, tính bằng đúng `QuotaService` của lát 3.

### 3.3 Tiền đã thu — [BA chốt: tiền thực nhận, mục 7.1]
**Đề xuất:** tính theo **tiền thực nhận**.

- **Tiền thu:** tổng giao dịch đã khớp hóa đơn, tính theo ngày nhận tiền, trừ những khoản đã hoàn.
- Tách theo loại: tiền phòng, điện nước, bồi thường hư hỏng, chênh lệch đổi phòng.
- **Tiền cọc hiện riêng**, không cộng vào tiền thu, vì đây là tiền giữ hộ và sẽ phải trả lại. Gồm số cọc đang giữ, đã quyết toán và đã hoàn.
- **Theo kỳ:** chỉ tính hóa đơn thuộc kỳ đó. **Theo tháng:** biểu đồ cột đơn giản 6 tháng gần nhất.

### 3.4 Công nợ
- Gồm các hóa đơn `UNPAID` hoặc `PARTIALLY_PAID` (không tính `CANCELLED`). Số tiền nợ = `amount − paid_amount`.
- Không tính hóa đơn giữ chỗ chưa trả (BA chốt).
- Tách theo loại hóa đơn, và theo **đã quá hạn** hay **chưa tới hạn** (so `due_at` với giờ nghiệp vụ).
- Danh sách sinh viên nợ, sắp theo số tiền giảm dần: MSSV, họ tên, số hóa đơn, tổng nợ, khoản quá hạn lâu nhất, và sinh viên còn ở KTX hay đã rời.
- **Xuất CSV** danh sách này, bằng UTF-8 có BOM để mở bằng Excel không lỗi tiếng Việt.

### 3.5 Cần hoàn
Số khoản và tổng tiền chờ hoàn, gộp cả hai nguồn giống tab "Cần hoàn" ở lát 7.

### 3.6 Việc hôm nay
Danh sách đếm, mỗi dòng bấm vào sẽ mở đúng màn hình đã có:
- sắp no-show (lát 7);
- cần check-out bắt buộc (lát 7);
- booking chờ nhận phòng hôm nay;
- kỳ chốt điện nước của tháng trước chưa phát hành (lát 8);
- đơn đã trả tiền chờ xếp khi đợt gia hạn đã đóng (lát 6);
- hóa đơn quá hạn.

### 3.7 Phân quyền
| Phần | Ai xem |
|---|---|
| Lấp đầy, đơn đăng ký, việc hôm nay | `DORM_STAFF`, `DORM_MANAGER`, `ACCOUNTANT` |
| Tiền đã thu, công nợ, cần hoàn, xuất CSV | `DORM_MANAGER`, `ACCOUNTANT` |
| Không xem được | `STUDENT` → 403 |

Một API cho mỗi phần, để giao diện chỉ gọi phần mà người dùng được xem.

## 4. Giao diện

- **Trang "Tổng quan"** thay trang chủ hiện tại của nhân viên, và là trang mặc định sau khi đăng nhập.
  - Ô chọn kỳ ở đầu trang.
  - Hàng thẻ số lớn: tỷ lệ lấp đầy, tiền thu của kỳ, công nợ (phần quá hạn tô đỏ), cần hoàn.
  - Phía dưới: bảng lấp đầy theo tòa và theo loại phòng (có thanh %), biểu đồ cột tiền thu 6 tháng, danh sách việc hôm nay, và 10 sinh viên nợ nhiều nhất kèm nút "Xem tất cả / Xuất CSV".
  - Biểu đồ dùng thư viện antd/biểu đồ đã có, hoặc một thư viện nhẹ. Không tự vẽ bằng tay.
- **Trang "Công nợ"**: danh sách đầy đủ, có lọc theo loại hóa đơn, quá hạn hay chưa, còn ở hay đã rời. Có nút xuất CSV.
- **Số tiền:** định dạng `1.234.567 ₫`. **Phần trăm:** một chữ số thập phân.

## 5. Kịch bản demo & đặt lại

### 5.1 Tài liệu `docs/demo/kich-ban-demo.md`
Mỗi bước ghi rõ: vai trò, màn hình, bấm gì, khán giả cần thấy gì, thời lượng. Tổng cộng khoảng 15 phút. Khung đề xuất:

| # | Bước | ~phút |
|---|---|---|
| 1 | Quản lý: Tổng quan → tòa, phòng, loại phòng, giá theo kỳ; mở Spring2027 | 1,5 |
| 2 | Sinh viên A đăng nhập OTP, gia hạn giữ giường cũ | 1 |
| 3 | Sinh viên B đăng ký mới loại phòng, nhận QR, giả lập chuyển khoản → đã trả | 1,5 |
| 4 | Nói về chống bán vượt suất, chỉ ra test 20 luồng tranh 5 suất | 1 |
| 5 | Tua qua mốc đóng gia hạn → xếp phòng: xem trước, giải thích điểm hợp nhau, ngoại lệ nhóm 7 người, xác nhận | 2,5 |
| 6 | Tua tới ngày bắt đầu kỳ → check-in sinh viên B kèm biên bản có ảnh; người gia hạn tự chuyển kỳ | 1,5 |
| 7 | Đổi phòng sang loại đắt hơn → hóa đơn chênh lệch | 1 |
| 8 | Tua qua hạn no-show → booking tự hủy, giường trả lại, cọc hoàn | 1 |
| 9 | Tua qua cuối tháng → nhập chỉ số (CSV), xem trước chia tiền khớp từng đồng, phát hành | 2 |
| 10 | Check-out có hư hỏng → quyết toán cọc trừ hư hỏng và nợ điện nước; kế toán ghi đã hoàn | 1,5 |
| 11 | Quay lại Tổng quan: lấp đầy, tiền thu, công nợ thay đổi theo những gì vừa làm | 0,5 |

- Tài liệu kèm **phần dự phòng**: nếu một bước lỗi thì đi tiếp thế nào. Kèm danh sách **câu hỏi phản biện thường gặp** và test chứng minh tương ứng (tên file test).
- Dữ liệu demo được chỉnh để kịch bản này đi được **từ dữ liệu mới nạp**, không phải sửa mốc ngày bằng tay. Hiện README đang ghi "quản lý sửa mốc ngày của Spring2027…"; phần này phải bỏ, thay bằng mốc ngày phù hợp sẵn trong dữ liệu mẫu, hoặc bằng thao tác tua giờ.

### 5.2 Đặt lại demo
- Thêm script `scripts/demo-reset.ps1` cho Windows và `scripts/demo-reset.sh`. Script xóa volume database (hỏi xác nhận trước), khởi động lại Postgres và Mailpit, rồi in lệnh chạy backend với profile `demo`.
- Script **không** chạy trên database có dữ liệu mà không hỏi. Có cờ `-Force` để bỏ qua bước hỏi.
- README trỏ tới script và tài liệu kịch bản.

### 5.3 Test `DemoScriptIT`
- Chạy profile `demo` trên Testcontainers, rồi gọi **API** đi đúng các bước 2–10. Tua giờ bằng chính API demo-clock.
- Kiểm tra trạng thái và số tiền ở từng bước, rồi kiểm tra số liệu Tổng quan cuối cùng khớp với những gì đã làm.
- Không bước nào được ghi thẳng vào database. Test được phép **đọc** database để kiểm tra.

## 6. Hoàn thiện (lỗi nhỏ đã hoãn mà demo sẽ chạm tới)

1. Hộp "Ghi nhận đã hoàn" lấy ngày mặc định theo giờ thật. Sửa để theo giờ nghiệp vụ (lát 7).
2. Trả phòng khi còn hóa đơn chênh lệch giá chưa trả: khoản nợ phải được trừ vào cọc giống nợ điện nước (lát 7, 8).
3. Nhãn "Số đêm của bạn" / "Phần của bạn" hiện cả khi nhân viên xem hóa đơn. Đổi nhãn theo người xem (lát 8).
4. Lý do hoàn cọc luôn ghi "…và điện nước chưa trả" kể cả khi không trừ gì. Chỉ ghi phần thực sự bị trừ (lát 8).
5. Trừ cọc ghi đè `invoices.note` đã có. Sửa thành nối thêm (lát 8).
6. Màn đổi phòng chưa cho lập biên bản. Thêm tùy chọn lập biên bản check-in ở phòng mới, để khi trả phòng có mốc so hư hỏng (lát 7).

Các lỗi nhỏ đã hoãn khác vẫn để nguyên và được liệt kê trong mục "Hạn chế đã biết" của tài liệu kịch bản.

## 7. Câu hỏi — [BA chốt theo đề xuất]

### 7.1 "Doanh thu" hiển thị theo cách nào?
- **A (đề xuất):** theo **tiền thực nhận**. Trừ các khoản đã hoàn. **Tiền cọc tách riêng**, không tính vào doanh thu. Cách này dễ giải thích và khớp với sao kê ngân hàng.
- **B:** theo **hóa đơn đã phát hành**, dù sinh viên đã trả hay chưa. Khi đó công nợ là phần chênh giữa hai con số.

### 7.2 Demo trước hội đồng bắt đầu từ trạng thái nào?
- **A (đề xuất):** bắt đầu từ dữ liệu demo sẵn có, mở rộng thêm cho khớp kịch bản: Fall2026 đang diễn ra, Spring2027 đang mở gia hạn, có sẵn 40 đơn đã trả chờ xếp. Hội đồng thấy hệ thống "đang sống" với số liệu thật sự trên Tổng quan.
- **B:** bắt đầu từ database trống, quản lý tạo tòa, phòng và kỳ ngay trước hội đồng. Cách này chứng minh không có dữ liệu cài sẵn, nhưng tốn khoảng 5 phút và Tổng quan gần như trống.

## 8. API (tóm tắt)

| Phương thức & đường dẫn | Vai trò |
|---|---|
| `GET /api/v1/dashboard/occupancy?termId=` | STAFF, MANAGER, ACCOUNTANT |
| `GET /api/v1/dashboard/applications?termId=` | STAFF, MANAGER, ACCOUNTANT |
| `GET /api/v1/dashboard/todo` | STAFF, MANAGER, ACCOUNTANT |
| `GET /api/v1/dashboard/revenue?termId=&months=6` | MANAGER, ACCOUNTANT |
| `GET /api/v1/dashboard/debts?termId=&kind=&overdue=&staying=&page=` · `GET …/debts.csv` | MANAGER, ACCOUNTANT |

## 9. Test bắt buộc

Test tích hợp chạy trên PostgreSQL thật.

1. **Lấp đầy, ví dụ tính tay:**
   - 10 giường: 1 bảo trì, 4 `CHECKED_IN`, 2 `ASSIGNED`, 1 booking `NO_SHOW`, 1 booking `TRANSFERRED` → mẫu số 9, tỷ lệ 6/9 = 66,7%.
   - Giường của phòng ngừng hoạt động không nằm trong mẫu số.
2. **Đơn đăng ký:** số đếm theo trạng thái khớp dữ liệu. Suất còn trống bằng đúng số `QuotaService` trả về.
3. **Tiền thu:**
   - Giao dịch 3.000.000 khớp hóa đơn phòng, rồi một khoản hoàn 500.000 đã ghi "đã hoàn" → tiền thu 2.500.000.
   - Tiền cọc không nằm trong tiền thu mà ở mục cọc.
   - Giao dịch không khớp hóa đơn nào không được tính.
4. **Theo tháng:** giao dịch được xếp vào tháng theo ngày nhận tiền, giờ Việt Nam. Giao dịch 23:30 ngày 31/10 thuộc tháng 10.
5. **Công nợ:**
   - Hóa đơn đã trả một phần chỉ tính phần còn thiếu. `CANCELLED` không tính.
   - Quá hạn hay chưa tính theo DemoClock: tua qua `due_at` thì khoản đó chuyển sang quá hạn.
   - Bộ lọc còn ở / đã rời đúng.
6. **CSV công nợ:** có BOM, đúng tiêu đề cột, tên tiếng Việt có dấu không lỗi, và chống chèn công thức: ô bắt đầu bằng `= + - @` được thêm `'` phía trước.
7. **Việc hôm nay:** mỗi số đếm khớp với màn hình tương ứng của lát 6–8 (so cùng truy vấn hoặc cùng service).
8. **Phân quyền:** `STUDENT` gọi bất kỳ API dashboard nào → 403. `DORM_STAFF` gọi revenue, debts hoặc CSV → 403.
9. **`DemoScriptIT`:** như mục 5.3.
10. **Hoàn thiện:** mỗi mục ở phần 6 có test tái hiện, chạy thấy hỏng trước khi sửa.
11. **Hiệu năng:** 2.000 sinh viên, 5.000 hóa đơn → mỗi API dashboard trả về dưới 1 giây.

## 10. Quyết định senior (BA kiểm tra)

1. Số liệu tính khi gọi API, không lưu bảng tổng hợp. Đủ nhanh ở quy mô một KTX và không bao giờ bị lệch dữ liệu.
2. Mẫu số lấp đầy chỉ gồm giường dùng được. Giường bảo trì đếm riêng.
3. Tỷ lệ lấp đầy tính cả giường đã xếp chờ nhận, vì những giường này không còn bán được.
4. Mỗi phần dashboard là một API riêng, phân quyền theo phần.
5. Test kịch bản demo chạy hoàn toàn qua API, không ghi thẳng vào database. Đó là bằng chứng cho tiêu chí "không phải sửa dữ liệu tay".
6. CSV có BOM và chống chèn công thức.
