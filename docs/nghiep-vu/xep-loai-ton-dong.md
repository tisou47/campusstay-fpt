# Xếp loại tồn đọng phiên bản 2

| | |
|---|---|
| Ngày | 13/12/2026 |
| Nền | `v2.0.0`, code đọc lại trên nhánh `main` tại `415ef96` |
| Nguồn mục | [Biên bản phiên bản 2](../BAN-GIAO-V2.md) mục 4, 7, 8 |
| Thước đo | [Danh mục quy tắc](quy-tac.md) |

## 1. Số đếm

Đủ 93 mục: T1–T5 (5), biên bản mục 7 (79), C1–C6 (6), cộng mục 81 tìm thấy khi viết đặc tả lát 22 (1), mục 82 tìm thấy khi review lát 23 (1) và mục 83 tìm thấy khi đặt lại demo trên VPS (1). Mục 7.8 (giới hạn của thiết kế) không phải tồn đọng, nên không có trong bảng; các điểm đó vẫn nêu thẳng trong báo cáo.

**Theo kết luận**

| Kết luận | Số mục |
|---|---|
| **Lỗi thật** | 48 |
| **Đúng quy tắc** | 1 |
| **Hết lý do** | 5 |
| **Đã hết** | 1 |
| **Giao diện** | 17 |
| **Chấp nhận** | 21 |
| **Cần BA** | 0 |
| **Tổng** | **93** |

**Theo lát**

| Lát | Số mục |
|---|---|
| Lát 22 | 6 |
| Lát 23 | 11 |
| Lát 24 | 5 |
| Lát 25 | 0 |
| Lát 26 | 28 |
| GĐ2 | 20 |
| GĐ3 | 7 |
| — | 16 |
| **Tổng** | **93** |

Lát 25 (điểm uy tín) là tính năng mới, không có mục tồn đọng nào. Số mục ở GĐ2 nhiều hơn số "Giao diện" vì có ba mục "Chấp nhận" phải đi thử trên điện thoại khi thiết kế lại app (C2, C3, C4).

## 2. Câu hỏi cho BA

Không còn câu hỏi mở.

**Đã chốt (BA, 13/12/2026), mục 65:** đơn trả tiền sau hạn giữ chỗ mà hết suất, đã hoàn toàn bộ tiền, thì thôi tính là đơn đang hoạt động. Sinh viên đăng ký lại được nếu còn đợt và còn suất (BR-DK-02).

**Senior đã tự quyết, BA kiểm** (đổi được mà không ảnh hưởng kế hoạch):
1. "Lỗi thật" dùng cả cho sai hành vi ở backend, hạ tầng, script dù không vi phạm quy tắc nào (ghi "Không BR"), vì thiết kế gđ1 §2 mục tiêu 5 đòi sửa hết các lỗi này.
2. Việc chưa làm mà BA đã dời (đo tải, đi thử trên máy thật) xếp "Chấp nhận", cột Lát ghi nơi làm.
3. Lỗi về bảng kê, bồi thường, công nợ (58, 59, 69, 70, 73, 53) vào lát 23, vì lát 23 viết lại quyết toán khi bỏ cọc. Sửa ở lát khác là sửa hai lần.
4. Thêm quy tắc BR-HOAN-12 (ngày hoàn không sau hôm nay) để có thước đo cho lỗi 25.
5. Lỗi 60 (khóa số tài khoản): sau khi bỏ cọc điều kiện khóa cũ không bao giờ đúng, nên đổi sang khóa khi khoản hoàn đã nằm trong file chuyển tiền kế toán xuất.

## 3. Việc của từng lát

| Lát | Mục | Ghi chú |
|---|---|---|
| Lát 22 | T1, T4, 61, 81, 16, H6 | Tài khoản nhân viên, kiểm thử bảo mật, thu hồi phiên (61 và 81 cùng sửa bằng số phiên bản token), OTP lệch giờ, giới hạn tần suất IPv6 |
| Lát 23 | 58, 59, 60, 25, 63, 69, 70, 73, 50, 53, 54 | Cùng bỏ cọc (BR-TT-03), hoàn theo lý do (BR-HOAN-03 tới 07), nhắc nợ (BR-BT-06). 50 và 54 hết lý do khi bỏ cọc: giữ trường API bằng 0, bỏ thẻ "Cọc" |
| Lát 24 | 45, 44, 46, 48, 49 | Cùng điện nước theo kỳ (BR-DN-02 tới 07). 46, 48, 49 hết lý do khi viết lại phát hành; 49 thành test của luồng mới |
| Lát 25 | — | Chỉ điểm uy tín (BR-UT-01 tới 05) |
| Lát 26 | 2, 4, 5, 7, 8, 10, 11, 14, 65, 35, 39, 40, 42, 67, 28, 36, 75, H1, H2, H3, H4, H5, H7, H8, H10, H11, 82, 83 | Cùng mốc cuối kỳ trong dữ liệu mẫu (BR-KY-02, 03). 65 theo BA chốt ở mục 2. 36 làm cùng dữ liệu mẫu |
| GĐ2 | 56, 62, 3, 6, 13, 15, 19, 20, 64, 41, 71, 72, 51, 31, 74, 77, C2, C3, C4, C5 | 64 cần thêm một trường vào API khi làm màn mới |
| GĐ3 | T2, T5, 9, 32, H12, C1, C6 | 32 trùng T2 |

## Cách đọc bảng

**Mã:** T1–T5 ở biên bản mục 4; số 2–80 và H1–H13 ở mục 7, theo đúng thứ tự và nhóm; C1–C6 là sáu gạch đầu dòng của mục 8, theo thứ tự.

**Kết luận** là một trong bảy:

| Kết luận | Nghĩa |
|---|---|
| **Lỗi thật** | Sai so với một quy tắc BR, hoặc gây lỗi 500, mất dữ liệu, sai tiền, lộ thông tin. Cũng dùng cho sai hành vi ở backend, hạ tầng, script dù không vi phạm BR nào (thiết kế gđ1 §2 mục tiêu 5); khi đó ghi "Không BR" |
| **Đúng quy tắc** | Hành vi khớp một quy tắc `Đang chạy` |
| **Hết lý do** | Quy tắc gđ1 mục 4 bỏ hoặc thay phần code chứa lỗi |
| **Đã hết** | Code hiện tại không còn lỗi |
| **Giao diện** | Backend đúng, chỉ màn hình sai. Sửa ở giai đoạn 2 |
| **Chấp nhận** | Giới hạn biết trước, sửa không đáng. Với việc chưa làm mà BA đã dời sang giai đoạn sau (đo tải, kiểm thử trên máy thật), cột Lát ghi nơi làm |
| **Cần BA** | Đúng hay sai tùy quy tắc chưa ai chốt |

**Đã kiểm:** `Code` là đã đọc lại code lúc xếp loại; `Chạy` là đã dựng lại; `PR` là chỉ dựa vào mô tả PR hoặc báo cáo thử, vì mục phụ thuộc thiết bị hoặc VPS, có ghi lý do.

**Lát:** `22`–`26` theo thiết kế gđ1 mục 5; `GĐ2` là giai đoạn 2 (giao diện); `GĐ3` là giai đoạn 3 (đo tải, demo, hồ sơ); `—` là không cần làm.

Đường dẫn code tính từ `backend/src/main/java/vn/edu/fpt/campusstay/`.

## Bảng xếp loại

### Biên bản mục 4: làm trước

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| T1 | Không có màn hay API tạo tài khoản nhân viên, đổi mật khẩu | Lỗi thật | Code | Vi phạm BR-TK-04: chỉ có `BootstrapAdmin`. Làm màn Tài khoản cho quản trị và đổi mật khẩu cho từng người | 22 |
| T2 | Giờ demo trôi theo giờ thật, kể cả khi phục hồi bản sao lưu | Lỗi thật | Code | Không BR. `demo_clock` chỉ lưu độ lệch. `deploy/demo-mark.sh` đưa giờ demo về mốc (mặc định 03/11/2026 08:00) mà không xóa dữ liệu, từ chối khi đã bấm Tua, khi giờ demo đã quá 2 ngày sau mốc hay khi mốc nằm sau giờ demo; `restore.sh` đọc giờ tạo bản dump và giữ đúng giờ demo lúc sao lưu. Test `DemoMarkSqlIT`, `deploy/test/demo-mark-test.sh` | Đã sửa ở lát 31 |
| T3 | Lỗi treo khi nhiều người mở phòng cùng lúc | Đã hết | Code | Sửa ở commit `67f3e9a` (PR #30): `MyRoomService.myRoom` chạy trong một transaction. VPS chạy `e44712b` có bản sửa. Kiểm đông người cùng lúc với T5 | — |
| T4 | Chưa kiểm thử bảo mật trên site thật | Lỗi thật | PR | Việc chưa làm trên VPS, không có gì trong code để kiểm. Thiếu bằng chứng theo thiết kế gđ1 §2 mục tiêu 4. Chạy danh sách ở đặc tả lát 19 mục 4, lỗi tìm được sửa trong lát | 22 |
| T5 | Chưa đo tải ngày nhận phòng trên VPS | Chấp nhận | Code | BA dời đo tải sang giai đoạn 3. `loadtest/run-checkin.sh` đã có | Đã đo ở lát 33: 300 sinh viên trong 3 phút, đạt ngưỡng ([báo cáo](../k6/BAO-CAO-NHAN-PHONG.md)) |

### 7.1 Nên sửa trước

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 58 | Sinh viên bấm "Đồng ý" có thể chốt theo số mới mà họ chưa thấy | Lỗi thật | Code | Vi phạm BR-NP-07. `SelfStayService.accept` không mang phiên bản bảng kê; quyết toán chỉ ghi chú thay đổi. Thêm trường phiên bản tùy chọn: có thì lệch là 409; app 1.2.1 không gửi thì giữ cách cũ | Đã sửa ở lát 23 |
| 59 | Nhân viên sửa tay tiền bồi thường, sinh viên không thấy lý do | Lỗi thật | Code | Vi phạm BR-BT-02 (phần sinh viên thấy lý do). `CheckoutReviewService.forStudent` không trả `damage_reason`; lý do chỉ vào ghi chú sau quyết toán. Thêm trường lý do vào bảng kê | Đã sửa ở lát 23 |
| 60 | Số tài khoản nhận hoàn chỉ khóa trong phạm vi một đơn | Lỗi thật | Code | Vi phạm BR-HOAN-09. `RefundAccountService.put` chỉ khóa khi cùng `booking_id` có khoản đã chuyển và khoản còn chờ. Sau khi bỏ cọc mỗi đơn thường chỉ còn một khoản (hai khoản chỉ khi đổi xuống phòng rẻ hơn rồi trả phòng), nên điều kiện hiếm khi đúng. Khóa theo sinh viên khi có khoản đã nằm trong file chuyển tiền kế toán xuất mà chưa ghi "Đã hoàn". `RefundService.queueCsv` hiện không ghi lại lần xuất, nên cần thêm dấu "đã xuất" | Đã sửa ở lát 23 |
| 61 | Không thu hồi được một phiên riêng; máy cũ vào lại được sau khi mở khóa | Lỗi thật | Code | Bảo mật, BR-TK-03. Phiên app sống 30 ngày (`app.jwt.app-ttl`). Thêm số phiên bản token theo tài khoản, tăng khi khóa hoặc khi người dùng đăng xuất mọi máy | 22 |
| 81 | Vai trò đọc từ token, bớt vai trò không có tác dụng tới khi token hết hạn | Lỗi thật | Code | Vi phạm BR-TK-01. `SecurityConfig` lấy quyền từ claim `roles` của token; phiên web sống 8 giờ, app 30 ngày. Sửa cùng 61: đổi vai trò làm tăng số phiên bản token, token cũ hết hiệu lực | 22 |
| 56 | Tải số liệu lỗi thì Tổng quan và Công nợ hiện 0 ₫ | Giao diện | Code | API trả mã lỗi HTTP đúng; `DashboardPage`, `DebtsPage` dùng `?? 0` khi không có dữ liệu. Màn mới phải báo lỗi | Đã sửa ở lát 27: thẻ và bảng báo "Không tải được…" kèm nút Thử lại |
| 62 | Không tải được kết quả kiểm tra thì nhật ký ghi "Chưa kiểm tra lần nào" | Giao diện | Code | API trả 204 khi chưa kiểm, mã lỗi khi lỗi. `AuditLogPage.CheckBanner` coi lỗi như chưa kiểm | Đã sửa ở lát 27: lỗi tải hiện dải đỏ "Không tải được kết quả kiểm tra." kèm Thử lại |
| 25 | Ngày hoàn tiền nhận cả ngày trong tương lai | Lỗi thật | Code | Vi phạm BR-HOAN-12. `RefundService.markRefunded` và `PaymentService.markRefunded` không kiểm ngày. Từ chối ngày sau hôm nay | Đã sửa ở lát 23 |
| 63 | Ghi "Đã hoàn" lần hai trên một giao dịch thì mất mã tham chiếu lần đầu | Lỗi thật | Code | BR-HOAN-11. `PaymentService.markRefunded` ghi đè `refund_note`, `refunded_at`; chỉ nhật ký kiểm toán còn giữ lần đầu. Ghi mỗi lần hoàn thành một dòng riêng | Đã sửa ở lát 23 |
| 45 | Nhập nhầm chỉ số tháng trước sau khi tháng sau đã nhập thì không sửa được | Lỗi thật | Code | BR-DN-01. `ReadingService` chặn `READING_USED_LATER` ở cả màn lẫn CSV. Cho sửa khi tháng sau chưa phát hành, chỉ số đầu tháng sau đổi theo. Test `UtilityReadingIT.editOldMonth_rewritesNextMonthPrev`, `csvOldMonth_rewritesNextPrev` | Đã sửa ở lát 24 |

### 7.2 Không gian, kỳ học, sinh viên

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 2 | `a101` và `A101` cùng tồn tại trong một tòa | Lỗi thật | Code | `UNIQUE (building_id, room_number)` phân biệt hoa thường, trong khi CSV chỉ số (`ReadingService`) tra phòng bằng `upper()`: hai phòng trùng khóa, chỉ số có thể vào nhầm phòng. Thêm chỉ mục duy nhất trên `lower(room_number)`, kiểm dữ liệu cũ trước | Đã sửa ở lát 26 (`RoomIT.createRoom_sameNumberOtherCase_returns409`) |
| 3 | "Thêm phòng" sau khi sửa phòng: form còn giá trị cũ | Giao diện | Code | `RoomFormModal` dùng `setFieldsValue` gộp với giá trị cũ, không xóa form | Đã sửa ở lát 28: mở "Thêm phòng" thì form trống |
| 4 | Xóa trắng ô giá: báo "Đã lưu" nhưng giá cũ còn | Lỗi thật | Code | Không BR. `TermPriceService.put` chỉ thêm hoặc sửa, không có cách bỏ giá. Nhận giá rỗng là bỏ giá; từ chối nếu đã có đơn dùng giá đó | Đã sửa ở lát 26 (`TermPriceIT.clearPrice_removesIt`) |
| 5 | Danh sách giá có phần tử `null` gây lỗi 500 | Lỗi thật | Code | `TermController.putPrices` nhận `List<@Valid PriceRequest>` thiếu `@NotNull` cho phần tử. Thêm để trả 400 | Đã sửa ở lát 26 (`TermPriceIT.nullElement_returns400`) |
| 6 | Lỗi cấu hình hiện tên khóa gốc (`HOLD_HOURS`) | Giao diện | Code | `SettingsService.update` trả lỗi theo từng khóa, đúng. Màn phải đổi khóa thành nhãn | Đã sửa ở lát 28: lỗi hiện ngay dưới ô có nhãn tiếng Việt, không còn tên khóa gốc |
| 7 | CI chưa chạy lint của web | Lỗi thật | Code | Không BR. `.github/workflows/ci.yml` chỉ chạy `npm test`, `npm run build`. Thêm `npm run lint` | Đã sửa ở lát 26 (CI chạy `npm run lint`) |
| 8 | Số phòng sắp theo chữ: 101, 1001, 102 | Lỗi thật | Code | Không BR. `RoomRepository` đã sắp đúng, nhưng mọi chỗ khác sắp `room_number` dạng chữ (`StayService`, `AllocationService`, `Allocator`, `ReadingService`, `UtilityService`, `UtilityPeriodService`, `UtilityLoader`, `InvoiceService`). Dùng chung thứ tự độ dài rồi số phòng | Đã sửa ở lát 26 (`UtilityReadingIT.sheetListsRoomsByNumberValue`) |
| 9 | Chưa đo thời gian nhập 5.000 sinh viên | Chấp nhận | PR | Việc đo, chưa phải lỗi. Đo trên VPS cùng đợt đo tải | Đã đo ở lát 33: lượt chậm nhất 5,24 giây, sau khi sửa cách nhập ([báo cáo](../k6/BAO-CAO-NHAP-SINH-VIEN.md)) |
| 10 | Excel nhiều dòng trống đã định dạng bị báo vượt 5.000 dòng | Lỗi thật | Code | Vi phạm BR-TK-06. `StudentImportService` đếm `getPhysicalNumberOfRows`, tính cả dòng trống. Đếm sau khi bỏ dòng trống, như CSV | Đã sửa ở lát 26 (`StudentImportIT.xlsxWithManyFormattedBlankRows_isAccepted`) |
| 11 | CSV không phải UTF-8 hoặc dùng dấu chấm phẩy chỉ nhận thông báo chung | Lỗi thật | Code | Không BR. `StudentImportService.read` giải mã UTF-8 cứng; tiêu đề "Họ tên" lệch nên chỉ báo "Dòng 1 phải là tiêu đề". Không làm sai dữ liệu. Nhận ra hai trường hợp này và báo đúng nguyên nhân | Đã sửa ở lát 26 (`StudentImportIT.csvInWindows1258_namesEncoding`) |
| 13 | Xóa sinh viên từ trang chi tiết: trang vẫn hiện người vừa xóa | Giao diện | Code | API xóa đúng; màn chỉ làm mới danh sách | Đã sửa ở lát 28: xóa từ trang chi tiết thì về danh sách, không còn hiện người vừa xóa |
| 14 | Ô tìm kiếm hiểu `%` và `_` là ký tự đại diện | Lỗi thật | Code | Không BR. `StudentService.search`, `RegistrationService.search` ghép thẳng vào `LIKE`. Thoát `%`, `_`, `\` | Đã sửa ở lát 26 (`StudentIT.search_percentIsLiteral`) |
| 15 | Bảng sinh viên phải cuộn ngang trên màn hẹp | Giao diện | Code | Thiết kế lại bảng | Đã sửa ở lát 28: bảng vừa khung ở 1366px, tên và email dài cắt bằng "…"; màn hẹp cuộn trong khung bảng |
| 16 | Thời gian trả lời khi xin OTP khác nhau giữa MSSV có và không có | Lỗi thật | Code | Vi phạm BR-TK-02. `OtpService.request` chỉ băm BCrypt khi MSSV có thật, nên chậm hơn rõ. Luôn băm một mã giả khi không có | 22 |

### 7.3 Đăng ký, thanh toán, xếp phòng

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 19 | "Đăng ký loại phòng khác" hiện danh sách rỗng nếu loại cũ không có giá ở kỳ mới | Giao diện | Code | Backend đúng BR-DK-03: trong đợt gia hạn chỉ được lấy lại đúng loại cũ. Màn phải ẩn nút và ghi ngày mở đăng ký mới | Đã sửa ở lát 29: loại cũ không có giá ở kỳ mới thì ẩn nút và ghi "Đăng ký mới mở lúc …" (`RegistrationPage.test.tsx`). App cũng mắc, sửa ở lát 30 (`registration_test.dart`) |
| 20 | Hộp giữ chỗ còn lựa chọn cũ sau khi hủy; ngăn chi tiết không tự cập nhật | Giao diện | Code | API hủy đúng; màn không làm mới | Đã sửa ở lát 29: đóng hộp giữ chỗ thì lựa chọn trở về trống (`RegistrationPage.test.tsx`); ngăn chi tiết đơn theo dữ liệu mới (`ApplicationsTab.test.tsx`). App không mắc, lát 30 thêm test chốt (`registration_test.dart`) |
| 23 | Thanh toán đúng giây hết hạn có thể báo hết hạn; SePay gửi lại thì đi luồng trả trễ | Đúng quy tắc | Code | BR-TT-07: `RegistrationService.markPaid` coi đúng giây hết hạn là đã hết; luồng trả trễ khôi phục đơn nếu còn suất, không mất tiền | — |
| 24 | Giao dịch SePay không đọc được ngày thì dùng giờ nghiệp vụ hiện tại | Chấp nhận | Code | Cố ý: không mất tiền, chỉ lệch ngày ghi nhận | — |
| 64 | Giao dịch đã hoàn một phần: "Cần hoàn" chưa nói rõ phần còn lại | Giao diện | Code | `RefundService.queue` trả đúng số còn phải hoàn. Màn mới nên ghi "còn lại"; khi đó thêm trường số đã hoàn vào API | API đã sửa ở lát 27 (thêm `refundDue`, `refundedAmount`, `amount` giữ nghĩa cũ). Đã sửa màn ở lát 28: cột "Còn phải hoàn", hoàn một phần thì ghi thêm "Đã hoàn X / Y" |
| 65 | Hủy đơn trả trễ đã bị hủy hóa đơn: báo "không có gì để hoàn" | Lỗi thật | Code | Thông báo trên không còn: `cancelByManager` từ chối đơn `LATE_PAYMENT_HOLD`. Lỗi còn lại: đơn đã hoàn toàn bộ mà vẫn tính là đang hoạt động, nên sinh viên không đăng ký lại được kỳ đó. Sửa: đơn đã hoàn toàn bộ thôi tính là đang hoạt động (BR-DK-02, BA chốt 13/12/2026) | Đã sửa ở lát 26 (`PaymentIT.lateHold_fullyRefunded_studentCanApplyAgain`) |
| 33 | Hai bản xem trước xếp phòng cùng mở được nếu bấm đồng thời | Chấp nhận | Code | `AllocationService.commit` so mã băm dữ liệu dưới khóa: bản chốt sau luôn thành "hết hiệu lực", không xếp trùng | — |
| 34 | Tỷ lệ lấp đầy tính giường giữ cho đơn gia hạn chưa trả là trống | Chấp nhận | Code | Lấp đầy chỉ tính giường đã có đơn ở (`DashboardService.occupancy`). Đơn chưa trả có thể hết hạn. Bảng suất (BR-DK-04) đã trừ các đơn này | — |
| 35 | Đơn thuộc loại phòng đã ngừng dùng bị bỏ qua lặng lẽ | Lỗi thật | Code | Vi phạm BR-XP-01. `AllocationLoader` chỉ lấy loại phòng đang dùng, nên đơn đã trả tiền không được xếp và không vào danh sách ngoại lệ. Đưa các đơn này vào ngoại lệ, kèm lý do | Đã sửa ở lát 26 (`AllocationIT.paidApplicationOfInactiveRoomType_isException`) |
| 37 | Sinh viên sửa khảo sát sau khi xem trước không làm bản xem trước hết hiệu lực | Chấp nhận | Code | Cố ý (`AllocationLoader`: khảo sát không vào mã băm). Khảo sát chỉ đổi điểm ghép, không đổi ai được giường | — |
| 66 | Hàng đợi email và thông báo đẩy nằm trong bộ nhớ, khởi động lại thì mất | Chấp nhận | Code | Đã chấp nhận ở biên bản. Quy trình: chờ vài phút sau khi xếp phòng rồi mới cập nhật VPS | — |

### 7.4 Nhận và trả phòng, bồi thường, quá hạn

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 39 | Nhận phòng sớm đơn gia hạn đúng giường khi đơn kỳ cũ còn "Đang ở" | Lỗi thật | Code | Vi phạm BR-NP-10. Đơn mới thành "Đang ở" nên `RolloverJob` và `OverstayJob` (chỉ xét đơn mới "Đã xếp") bỏ qua; đơn cũ thành "Quá hạn trả phòng" và bị tính tiền quá hạn. Nhận phòng đơn gia hạn đúng giường thì trả đơn cũ luôn như `RolloverJob` | Đã sửa ở lát 26 (`CheckInIT.earlyCheckInOfSameBedRenewal_closesOldBooking`) |
| 40 | Đổi mã một tài sản đã có trong biên bản làm hỏng mốc so hư hỏng | Lỗi thật | Code | Vi phạm BR-BT-01, sai tiền. `InspectionItemService.update` cho đổi mã dù đã dùng (chỉ xóa mới kiểm); mục mang mã mới không có trong mốc nên không bị tính. Chặn đổi mã khi đã dùng | Đã sửa ở lát 26 (`InspectionItemIT.changeCodeOfUsedItem_returns409`) |
| 41 | Ảnh xem trước có thể chiếm bộ nhớ nếu đóng trang trước khi tải xong | Giao diện | Code | `PhotoThumbs` chỉ thu hồi các URL đã tạo xong lúc đóng | Đã sửa ở lát 28: ảnh tải xong sau khi đóng vẫn được thu hồi |
| 42 | Hai biên bản nhân viên tạo cùng lúc có thể dùng chung ảnh | Lỗi thật | Code | Không BR, sai bằng chứng. `FileStorage.requirePhotos` kiểm rồi mới ghi, không khóa. Khóa dòng ảnh khi gắn vào biên bản | Đã sửa ở lát 26 (`FileIT.sameDraftPhotosInTwoRecordsAtOnce_onlyOneWins`) |
| 67 | Nhân viên thêm nhiều món hỏng chỉ cần một ảnh cho cả lần | Lỗi thật | Code | Yếu bằng chứng cho BR-BT-05. `CheckoutReviewService.reviewItems` chỉ đòi có ảnh nào đó. Đòi ảnh cho từng món, như biên bản sinh viên | Đã sửa ở lát 26 (`CheckoutReviewIT.twoStaffAddedDamages_needPhotoEach`) |
| 68 | Nhận phòng trong 24 giờ cuối kỳ rồi tự chuyển kỳ: hạn nộp biên bản không đi theo | Chấp nhận | Code | Rất hiếm, cần nhận phòng sát cuối kỳ rồi gia hạn đúng giường. Nhân viên lập biên bản tay nếu gặp | — |
| 69 | Phần chia đã miễn của người trả phòng vẫn trỏ tới hóa đơn bồi thường | Lỗi thật | Code | BR-BT-04. `DamageChargeService.issue` gán hóa đơn cho phần của người trả phòng mà không xét `WAIVED`. Số tiền không sai, liên kết sai. Bỏ qua phần đã miễn | Đã sửa ở lát 23 |
| 70 | Sửa cách chia: gửi trùng một người không báo lỗi; phần dưới 1.000 ₫ tính là 0 | Lỗi thật | Code | Sai tiền, BR-BT-03. `DisputeService.editSplit` để dòng sau ghi đè dòng trước. Khi quản lý quyết định giảm, `DamageSplit.scale` lấy trọng số là phần chia 1.000, nên các phần đều dưới 1.000 ₫ làm cả khoản giảm về 0. Báo lỗi khi trùng, tính trọng số theo đồng | Đã sửa ở lát 23 |
| 71 | Đổi mã cửa xong thì mất nút "Bồi thường" ở việc đó | Giao diện | Code | Việc đóng khi đổi mã là đúng BR-NP-06; màn phải cho mở bồi thường từ chỗ khác | Đã sửa ở lát 28: quản lý mở bồi thường từ Quầy KTX khi đơn đang chờ duyệt trả phòng |
| 72 | Nhân viên quầy thấy việc khiếu nại nhưng chỉ xem được | Giao diện | Code | Quyền đúng BR-BT-04: chỉ quản lý quyết. Màn phải ghi "chờ quản lý" | Đã sửa ở lát 28: nhân viên quầy thấy nhãn "Chờ quản lý" ở việc khiếu nại |
| 73 | Đơn trả phòng từ trước lát 13 không có bảng kê mà vẫn mời nhập số tài khoản | Lỗi thật | Code | BR-HOAN-09. `SelfStayService.refundProgress` báo thiếu tài khoản mà không xét còn khoản hoàn nào. Sau khi bỏ cọc, nhiều lượt trả phòng không còn khoản hoàn nên lỗi gặp nhiều hơn. Chỉ báo khi có khoản chưa chuyển | Đã sửa ở lát 23 |
| 82 | Ngân hàng trả lại tiền một khoản hoàn đã xuất file thì không bỏ được dấu "đã xuất" | Lỗi thật | Code | Tính năng thiếu, BR-HOAN-09. Tìm thấy khi review lát 23 PR 2. Lát 23 khóa số tài khoản khi khoản hoàn đã nằm trong file chuyển tiền (`refunds.exported_at`) mà chưa ghi "Đã hoàn". Chuyển hỏng vì sai số tài khoản thì khoản vẫn khóa, sinh viên không sửa được. Cần thao tác cho kế toán bỏ dấu đã xuất (BA 14/12/2026) | Đã sửa ở lát 26 (`RefundAccountIT.bouncedRefund_unlocksAccount`) |

### 7.5 Điện nước, Tổng quan, tác vụ

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 44 | Phòng đã ngừng dùng mà còn đêm ở không hiện ở màn nhập chỉ số | Lỗi thật | Code | Vi phạm BR-DN-07. `ReadingService` chỉ lấy phòng đang dùng hoặc đã có chỉ số. Lấy thêm phòng còn đêm ở trong kỳ. Test `UtilityReadingIT.inactiveRoomWithNights_listed`, `inactiveRoomWithNights_requiredByPreview` | Đã sửa ở lát 24 |
| 46 | Trả phòng ở tháng sau cũng buộc xem trước lại tháng đang chờ phát hành | Hết lý do | Code | Bước xem trước, phát hành theo tháng ở `UtilityPeriodService` được thay bằng phát hành theo kỳ (BR-DN-06) | Đã xử lý ở lát 24 (code bị xóa) |
| 48 | Phát hành điện nước chạy thừa một truy vấn | Hết lý do | Code | Luồng phát hành theo tháng được viết lại theo kỳ (BR-DN-06) | Đã xử lý ở lát 24 (code bị xóa) |
| 49 | Thiếu test trả thừa hóa đơn điện nước và hai người lưu chỉ số cùng lúc | Hết lý do | Code | Luồng phát hành được viết lại (BR-DN-06). Lát 24 viết hai test này cho luồng mới: `UtilityRunIT.overpay_excessToRefundQueue`, `UtilityReadingIT.concurrentSaves_sameRoom_noLossNo500` | Đã sửa ở lát 24 |
| 50 | `unpaidUtilityAmount` gồm cả nợ chênh lệch giá | Hết lý do | Code | Trường này là phần cọc trả nợ (`StayService.payUtility`). Bỏ cọc thì trường luôn bằng 0, giữ trong API cho app 1.2.1 (BR-TT-03) | Đã sửa ở lát 23 |
| 51 | Biểu đồ tiền thu theo tháng tính mọi kỳ, thẻ tiền thu chỉ tính kỳ đang chọn | Giao diện | Code | `DashboardService.revenue` cố ý: biểu đồ là dòng tiền theo tháng của cả KTX. Màn phải ghi rõ hai phạm vi | Đã sửa ở lát 28: biểu đồ ghi "của cả KTX (mọi kỳ)", thẻ ghi "Chỉ tính kỳ đang chọn" |
| 53 | Hóa đơn quá hạn chưa đủ 24 giờ ghi "0 ngày" | Lỗi thật | Code | Không BR. `DashboardService` lấy `Duration.toDays()` làm tròn xuống. Tính theo ngày lịch, quá hạn là ít nhất 1 ngày. Nhắc nợ BR-BT-06 dùng cùng số này | Đã sửa ở lát 23 |
| 54 | Thẻ "Cọc" tính cả KTX, không theo kỳ | Hết lý do | Code | Bỏ cọc (BR-TT-02 bỏ ở lát 23) | Đã sửa ở lát 23 |
| 28 | Bấm "Chạy tác vụ" dồn nhiều lần, mỗi lần giữ một kết nối database | Lỗi thật | Code | Không BR, có thể treo bản demo (pool 10 kết nối). `DemoController.run` gọi `JobRunner.tick(…, true)` nên chờ khóa. Không chờ: báo "đang chạy" | Đã sửa ở lát 26 (`DemoClockIT.runWhileTickRunning_returns409Immediately`) |
| 29 | Database mới tua một bước lớn trước lượt chạy đầu có thể lỡ cảnh báo mở gia hạn | Chấp nhận | Code | Chỉ một cảnh báo, chỉ khi database mới; `TermStatusJob` không mở kỳ thay người. Quy trình demo đã chạy tác vụ trước khi tua | — |
| 30 | Tua giờ xong mà tác vụ lỗi: báo 500 nhưng giờ đã tiến | Chấp nhận | Code | Giờ tiến là đúng ý người bấm; `JobRunner` chạy bù các ngày ở lượt sau. Chỉ có ở bản demo | — |
| 31 | Cột "cập nhật lúc" theo giờ thật, không theo giờ demo | Giao diện | Code | Đúng BR-KY-06: dấu vết kỹ thuật dùng giờ thật. Màn phải ghi rõ "giờ thật" | Đã kiểm ở lát 29: không còn màn web nào hiện `updated_at` giờ thật. Trang chủ sinh viên "cập nhật lúc" lấy `lifestyle_updated_at`, ghi bằng giờ nghiệp vụ (`SurveyIT.updatedAt_isBusinessTime`). Các giờ khác trên màn sinh viên: biên bản, hủy vi phạm, hạn giữ chỗ, hạn hóa đơn, mốc đợt đều là giờ nghiệp vụ; ngày hoàn tiền do kế toán nhập; giờ giao dịch do ngân hàng báo. Đã kiểm ở lát 30: app cũng chỉ hiện giờ nghiệp vụ |
| 32 | Giờ demo trôi theo giờ thật | Lỗi thật | Code | Trùng T2 | Đã sửa ở lát 31 |
| 36 | Nạp lại dữ liệu mẫu đặt lại trạng thái bảo trì của một số giường | Lỗi thật | Code | Không BR. `db/demo/R__demo_data.sql` có lệnh `UPDATE bed_spaces … 'MAINTENANCE'` chạy lại mỗi khi file đổi. Chỉ đặt khi giường chưa có thay đổi nào. Làm cùng mốc kỳ BR-KY-02 | Đã sửa ở lát 26 (`DemoSeedIT.reseed_keepsBedChangedByStaff`) |

### 7.6 App Android

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| 74 | Chữ trên biểu tượng khó đọc ở cỡ nhỏ | Giao diện | Code | Thiết kế của BA. Xem lại khi thiết kế lại app | Đã sửa ở lát 30 (app 1.3.0): BA chọn giữ hình tòa nhà, bỏ chữ, phóng to |
| 75 | Ghi chú gần 500 ký tự có emoji có thể bị máy chủ từ chối | Lỗi thật | Code | Không BR. App đếm theo ký tự nhìn thấy (`record.dart`, `maxLength: 500`), backend `@Size(max = 500)` đếm theo đơn vị UTF-16. Backend đếm theo ký tự; chỉ nới, không đổi API | Đã sửa ở lát 26 (`SelfCheckOutIT.noteOf500CharsWithEmoji_isAccepted`) |
| 76 | Máy nằm yên tuyệt đối thì khung ngắm có thể sai chiều | Chấp nhận | PR | Phụ thuộc cảm biến của máy, không dựng lại được ở máy dev. Ảnh lưu vẫn đúng | — |
| 77 | Máy ngủ lâu, mở lại lúc mất mạng: đếm ngược có thể hiện dư giờ | Giao diện | Code | Chỉ là hiển thị; hạn giữ chỗ do máy chủ quyết | Đã sửa ở lát 30: giờ trên app trôi theo đồng hồ tính cả lúc máy ngủ (`boot_clock.dart`). Đã thử trên Samsung A12 ngày 15/12/2026, đạt với lần khóa máy khoảng 2 phút: [danh sách thử](../demo/thu-app-1.3.0.md) |
| 78 | Giao diện A12 tự khởi động lại một lần khi thử bản debug | Chấp nhận | PR | Phụ thuộc thiết bị, không gặp lại. Theo dõi khi thử bản mới | — |
| 79 | Google khuyên bỏ token thiết bị, chuyển sang Installation ID | Chấp nhận | Code | `push.dart` dùng `getToken`, vẫn chạy, chưa có ngày ngừng | — |
| 80 | App không tự cập nhật | Chấp nhận | Code | Ràng buộc thiết kế gđ1 mục 6: API chỉ thêm trường. Báo người dùng tải bản mới | — |

### 7.7 Hạ tầng và script

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| H1 | Log Docker không xoay vòng, lâu dài có thể đầy đĩa | Lỗi thật | Code | Không BR. `docker-compose.prod.yml` không có `logging`. Thêm `max-size`, `max-file` cho mọi dịch vụ | Đã sửa ở lát 26 (`docker compose config` in `max-size` cho cả bốn dịch vụ) |
| H2 | Sao lưu lỗi chỉ ghi vào file log | Lỗi thật | Code | Không BR, có thể mất dữ liệu mà không biết. `deploy/backup.sh` không báo ai. Gửi email khi lỗi | Đã sửa ở lát 26 (`deploy/test/backup-test.sh`) |
| H3 | `demo-reset.sh` không chặn khi đang chạy bản thật | Lỗi thật | Code | Mất dữ liệu nếu gọi nhầm. Script chỉ hỏi gõ "xoa". Từ chối khi `.env` không bật profile `demo` | Đã sửa ở lát 26 (`deploy/test/demo-reset-test.sh`) |
| H4 | `backup.sh` có thể lỗi nếu ảnh đang ghi đúng lúc nén; file `.part` không được dọn | Lỗi thật | Code | Không BR. `set -e` dừng giữa chừng để lại `.part`. Dọn bằng `trap`, chấp nhận cảnh báo "file changed" của `tar` | Đã sửa ở lát 26 (`deploy/test/backup-test.sh`) |
| H5 | `nginx:1.27-alpine` đã hết hỗ trợ | Lỗi thật | Code | Không BR. `frontend/Dockerfile` dùng bản này. Đổi sang `stable-alpine` | Đã sửa ở lát 26 (`nginx -t` trên `nginx:stable-alpine`) |
| H6 | Giới hạn tần suất tính theo từng địa chỉ IPv6 | Lỗi thật | Code | Bảo mật. `deploy/nginx/default.conf` dùng `$binary_remote_addr`. Gộp IPv6 theo dải /64 | 22 |
| H7 | Thiếu file tĩnh thì trả trang chủ thay vì 404; `index.html` chưa `no-cache` | Lỗi thật | Code | Không BR. `try_files $uri /index.html` áp cả cho file có đuôi. Trả 404 cho file tĩnh thiếu, thêm `no-cache` cho `index.html` | Đã sửa ở lát 26 (kiểm bằng `curl` trên nginx, ghi trong PR) |
| H8 | File trên 6 MB nhận trang lỗi 413 của nginx | Lỗi thật | Code | Không BR. `client_max_body_size 6m` không có `error_page`. Trả JSON lỗi tiếng Việt cùng dạng `ApiError` | Đã sửa ở lát 26 (kiểm bằng `curl` tải 7 MB, ghi trong PR) |
| H9 | Một VPS, không dự phòng | Chấp nhận | PR | Thiết kế, không kiểm được bằng code. Đã diễn tập phục hồi từ R2 (lát 10) | — |
| H10 | Hướng dẫn đổi khóa R2 và mật khẩu database để lại bí mật trong lịch sử lệnh | Lỗi thật | Code | Không BR. `docs/TRIEN-KHAI.md` dòng 277, 279 ghi bí mật trên dòng lệnh. Đổi sang đọc từ biến nhập ẩn | Đã sửa ở lát 26 (`grep` không còn bí mật trên dòng lệnh, lệnh đổi mật khẩu đã chạy thử) |
| H11 | `DemoSeedIT` thỉnh thoảng hỏng vì lệch đồng hồ 0,12 giây | Lỗi thật | Code | Không BR, test chập chờn làm CI đỏ giả. So sánh có dung sai | Đã sửa ở lát 26 (`DemoSeedIT.clockPinnedAtSeedAnchor`) |
| H12 | Vài lỗi nhỏ của script đo tải đăng ký | Lỗi thật | PR | Không BR. Script đo tải chỉ chạy được trên VPS; sửa khi đo lại | Đã sửa ở lát 33, có `loadtest/test/script-test.sh` |
| H13 | Nhiều GB ảnh thì "Kiểm tra toàn vẹn" có thể báo quá giờ dù kết quả vẫn lưu | Chấp nhận | Code | Kết quả vẫn lưu và kiểm hằng ngày vẫn chạy (`AuditCheckJob`). Ảnh demo nhỏ | — |
| 83 | Gọi `demo-reset.sh` qua SSH mà output bị pipe vào lệnh đóng sớm (`head`) thì script dừng giữa chừng, sau khi đã tắt stack | Lỗi thật | Code | Không BR, có thể để demo tắt hẳn. `set -e` cùng tín hiệu PIPE dừng script sau `down -v`. Bỏ qua PIPE/HUP, ghi log qua `tee -p`, `trap EXIT` bật lại stack | Đã sửa ở lát 26 (`deploy/test/demo-reset-test.sh`) |

### Biên bản mục 8: chưa kiểm

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| C1 | Trên VPS: tự nhận phòng và khiếu nại bằng app | Chấp nhận | PR | Cần VPS và điện thoại; đã đạt ở máy dev. Đi thử khi diễn tập demo | Chờ diễn tập trên VPS: [danh sách](../demo/dien-tap-vps.md) việc 10 và 14 |
| C2 | Hộp xin quyền thông báo trên Android 13+; quyền lưu ảnh trên Android 9 trở xuống | Chấp nhận | PR | Cần máy đúng phiên bản. Code có: `push.dart` xin quyền, manifest khai `WRITE_EXTERNAL_STORAGE` tới SDK 29 | Vẫn chờ máy Android 13 trở lên và máy Android 9 trở xuống: [danh sách thử](../demo/thu-app-1.3.0.md) |
| C3 | Đổi sang sinh viên khác trên cùng điện thoại; dòng "Được miễn, không tính tiền" | Chấp nhận | Code | Đã có test tự động. Đi thử tay khi thiết kế lại app | Đạt trên Samsung A12 ngày 15/12/2026: [danh sách thử](../demo/thu-app-1.3.0.md) |
| C4 | Trên A12: mở lại camera sau khi khóa máy, cầm máy xoay ngang | Chấp nhận | PR | Cần máy thật. Đi thử khi thiết kế lại app | Đạt trên Samsung A12 ngày 15/12/2026: [danh sách thử](../demo/thu-app-1.3.0.md) |
| C5 | Biên bản trên 10 ảnh xem trên web; web nhân viên trên điện thoại | Giao diện | Code | Thuộc thiết kế lại web | Đã sửa ở lát 28: biên bản trên 10 ảnh hiện đủ (test chốt 13 ảnh); mọi màn nhân viên đạt kiểm tràn ngang ở 375px |
| C6 | Dựng hệ thống từ đầu trên một máy sạch theo hướng dẫn | Chấp nhận | Code | Report 6 bắt buộc có. Làm cùng hồ sơ | GĐ3 |

### Hồ sơ lát 20a: code làm khác quy tắc

Tìm thấy khi viết Report 3 (lát 20a), lúc đối chiếu từng dòng của [danh mục quy tắc](quy-tac.md) với code. Không thuộc 93 mục ở trên nên không cộng vào số đếm mục 1. Lát 20a không sửa code sản phẩm. Kết luận thêm một loại: **Tài liệu sai** là code làm đúng đặc tả lát, chỉ câu chữ ở `quy-tac.md` sai hoặc dễ hiểu sai.

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| A1 | BR-BT-04 ghi "lý do ít nhất 20 ký tự" ngay sau việc quản lý quyết, đọc như lý do của quản lý. Code chỉ đòi 20 ký tự ở lý do khiếu nại của sinh viên (`DisputeService.MIN_REASON`); lý do quyết của quản lý chỉ cần không rỗng, tối đa 500 ký tự (`DisputeService.ChargeDecision`), đúng đặc tả lát 14 §4 | Tài liệu sai | Code | Đã sửa tài liệu (BA đồng ý 15/12/2026, PR #51): `quy-tac.md` và Report 3 ghi 20 ký tự là lý do khiếu nại của sinh viên | 20a |
| A2 | BR-TT-09 ghi hóa đơn chênh lệch giá khi đổi phòng hạn 14 ngày. Code cho hạn 7 ngày (`StayService.transfer`, `Duration.ofDays(7)`), màn Đang ở cũng ghi "hóa đơn hạn 7 ngày", đúng đặc tả lát 7 §7.2. Bồi thường và quá hạn đúng 14 ngày | Tài liệu sai | Code | Đã sửa tài liệu (BA đồng ý 15/12/2026, PR #51): `quy-tac.md` và Report 3 ghi hạn 7 ngày cho chênh lệch giá | 20a |
| A3 | BR-XP-01 ghi "nhóm lớn hơn phòng thì không xếp", không nhắc tùy chọn **Cho phép tách nhóm quá lớn** mà code có (`AllocationService.Options.splitOversizedGroups`, `Allocator`) và kịch bản demo bước 5 dùng | Tài liệu sai | Code | Đã sửa tài liệu (BA đồng ý 15/12/2026, PR #51): `quy-tac.md` thêm tùy chọn, Report 3 ghi ở cột Exceptions | 20a |
| A4 | BR-KY-05 ghi hai bước Mở → Đang diễn ra → Đã đóng do tác vụ hằng ngày làm theo ngày. Code cho quản lý tự bấm chuyển bước kế tiếp bất kỳ lúc nào (`TermService.changeStatus` chỉ kiểm ngày khi mở kỳ; màn Chi tiết kỳ có nút chuyển), nên có thể đóng kỳ trước ngày kết thúc | Tài liệu sai (BA chốt 15/12/2026) | Code | Đã sửa tài liệu (BA 15/12/2026, PR #51): giữ code; BR-KY-05 ghi tác vụ nền chuyển kỳ theo ngày, quản lý được chuyển sớm bằng tay; Report 3 cập nhật BR, FR-38 và bảng chuyển trạng thái kỳ | 20a |

### Hồ sơ lát 20b: code làm khác quy tắc

Tìm thấy khi viết Report 4 (lát 20b), lúc lập bảng endpoint kèm quyền. Không thuộc 93 mục ở trên nên không cộng vào số đếm mục 1. Lát 20b không sửa code sản phẩm.

| Mã | Mô tả ngắn | Kết luận | Đã kiểm | Hướng xử lý | Lát |
|---|---|---|---|---|---|
| B1 | FR-47 (BR-TT-10) ghi bản demo cho **quản lý** giả lập một khoản chuyển khoản. `DemoPaymentController.simulate` (`POST /api/v1/demo/payments/simulate`) không có `@PreAuthorize`, còn đường dẫn `/api/v1/demo/**` chỉ rơi vào luật `anyRequest().authenticated()` của `SecurityConfig`, nên trên bản demo mọi người đã đăng nhập, kể cả sinh viên, đều gọi được. Hai endpoint demo còn lại (`DemoController.advance`, `run`) có `@PreAuthorize` quản lý và quản trị. Bản production không có controller này (`@Profile("demo")`) | Sửa code và tài liệu (BA chốt K4 ngày 15/12/2026) | Code | Đã sửa ở lát 32: nhân viên giả lập được mọi hóa đơn, sinh viên chỉ hóa đơn của mình, hóa đơn khác trả 404. Test `DemoSeedIT.demoSimulator_studentPaysOnlyOwnInvoice_staffPayAny` | 32 |
