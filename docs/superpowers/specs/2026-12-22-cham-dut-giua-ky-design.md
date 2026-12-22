# Module chấm dứt ở giữa kỳ (quản lý ra quyết định buộc rời) — thiết kế

Ngày 22/12/2026. Nhánh `claude/cham-dut-giua-ky`.

## 1. Mục đích

Sinh viên tự trả phòng giữa kỳ được, và khi trả thì đã có lý do rời, tỷ lệ hoàn, bảng kê, khiếu nại, quyết toán.
Nhưng khi KTX buộc một sinh viên đang ở phải rời (kỷ luật, đóng phòng để sửa), quản lý không có chỗ ra quyết định, báo
hạn rời, và theo dõi ai quá hạn chưa đi. Module này thêm đúng phần đó, còn việc trả phòng và tiền dùng luồng đang chạy.
Đây là module 4, cuối đợt 1 của kế hoạch ráp với bản draft (`TerminationService`).

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý ra quyết định cho một sinh viên đang ở: lý do, ghi chú, hạn rời; hủy được khi sinh viên chưa trả phòng.
- Sinh viên được báo và thấy quyết định trên web, app; trả phòng như bình thường, tiền hoàn theo lý do của quyết định.
- Quá hạn: nhắc sinh viên mỗi ngày, hiện trong danh sách buộc rời để nhân viên trả phòng hộ.

**Ngoài phạm vi**: tự chấm dứt vì nợ (nợ đã có hóa đơn và nhắc nợ); tự đổi mã cửa khi quá hạn (khóa cả bạn cùng phòng);
sinh viên đã xếp phòng nhưng chưa nhận; ra quyết định hàng loạt cho cả phòng hoặc tòa; sửa quyết định (hủy rồi ra lại);
gửi email; đơn kháng nghị quyết định; văn bản quyết định dạng PDF.

**Không được**: sinh viên có quyết định vẫn tự chuyển sang kỳ sau; hoàn tiền kỳ sau hai lần; nhân viên đổi được lý do
rời đã ghi trong quyết định.

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| **Quyết định lưu riêng**, gắn với lượt ở | Lượt ở vẫn `CHECKED_IN`, kèm một quyết định đang mở | **Chọn** (Leader chọn 22/12): dùng lại nguyên luồng trả phòng, hủy dễ |
| Thêm trạng thái mới cho lượt ở | `CHECKED_IN` → "Chờ rời" | Không làm: phải sửa điện nước, mã cửa, đổi phòng, báo cáo, app 1.3.0 |

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `DORM_MANAGER` | Ra, hủy, xem quyết định |
| `DORM_STAFF` | Xem quyết định; trả phòng hộ như hiện nay |
| `STUDENT` | Xem quyết định của mình |
| Vai trò khác | Không vào được |

### 4.2 Quy tắc

1. **Ra quyết định** cho lượt ở `CHECKED_IN`, trạng thái khác → 409 `INVALID_STATE`. Mỗi lượt ở có tối đa một quyết định
   chưa hủy, thêm nữa → 409 `ALREADY_TERMINATED`.
2. **Nội dung**: lý do `DISCIPLINE` "Kỷ luật" hoặc `SCHOOL` "Từ phía nhà trường"; ghi chú cho sinh viên 10–500 ký tự;
   hạn rời từ hôm nay đến ngày kết thúc kỳ, sai → 422 `LEAVE_BY_INVALID`.
3. **Trạng thái** tính ra, không lưu: `OPEN` "Chờ rời"; `OVERDUE` "Quá hạn" (đang ở và đã qua hết ngày hạn rời);
   `LEAVING` "Đang quyết toán" (`CHECKOUT_PENDING`, `CHECKOUT_REVIEW`); `LEFT` "Đã rời"; `CANCELLED` "Đã hủy".
   Quyết định **còn hiệu lực** = chưa hủy và sinh viên chưa `CHECKED_OUT`.
4. **Kỳ sau** được xử lý ngay lúc ra quyết định, cùng giao dịch, với mọi đơn ở kỳ bắt đầu sau kỳ đang ở:
   - đơn chờ thanh toán hoặc đã thanh toán chờ xếp: hủy như quản lý hủy đơn hiện nay (BR-DK-06), tiền đã trả vào Cần hoàn;
   - đơn đã xếp giường: lượt ở kỳ sau thành `CANCELLED`, đơn thành `CANCELLED`, hoàn **100%** tiền phòng kỳ sau vì chưa
     ở ngày nào, trừ phần chênh lệch giá chưa trả như BA 5.2 A.

   Hộp ra quyết định liệt kê các đơn sẽ bị hủy trước khi quản lý bấm. Nhờ vậy không còn đơn nào để tự chuyển kỳ.
5. **Khi quyết định còn hiệu lực**, 409 `TERMINATION_OPEN` với: đăng ký hoặc gia hạn; xin, nhận, duyệt đổi phòng; quản lý
   chuyển giường. Đơn đổi phòng đang mở của sinh viên được việc dọn hằng phút hủy với lý do "Lượt ở đã thay đổi".
   Tiền của đơn đã hết hạn về trễ thì vào chờ hoàn, không khôi phục đơn.
6. **Trả phòng**: sinh viên tự trả hoặc nhân viên trả hộ như hiện nay. Rời trước ngày kết thúc kỳ thì lý do rời luôn là lý
   do của quyết định, dù màn hình gửi lên gì; nhân viên không cần quyền quản lý để dùng lý do `SCHOOL` của quyết định.
   Tỷ lệ hoàn theo BR-HOAN-04, BR-HOAN-05.
7. **Quá hạn**: mỗi ngày một thông báo cho sinh viên tới khi trả phòng. Hết kỳ mà vẫn ở thì thành quá hạn trả phòng như
   BR-NP-08, và việc nhắc chuyển sang luồng đó. Trong kỳ không tính thêm tiền phạt.
8. **Hủy** khi lượt ở còn `CHECKED_IN` hoặc `OVERSTAY`, lý do 10–500 ký tự; đã trả phòng → 409 `TERMINATION_CLOSED`. Hủy
   **không** khôi phục đơn kỳ sau; sinh viên đăng ký lại nếu còn đợt. Hộp hủy ghi rõ điều này.
9. **Sau khi đã rời**: đăng ký lại theo quy tắc chung. Muốn chặn người bị kỷ luật ở kỳ sau thì quản lý ghi vi phạm để điểm
   uy tín xuống dưới mức tối thiểu (BR-UT-05), hộp ra quyết định nhắc điều này khi chọn lý do kỷ luật.

### 4.3 Thông báo, kiểm toán

- Ra quyết định: "Bạn phải rời ký túc xá trước hết ngày dd/MM/yyyy", kèm lý do, ghi chú và các đơn kỳ sau bị hủy. Quá hạn:
  nhắc mỗi ngày. Hủy: "Quyết định rời ký túc xá đã được hủy". Đều vào mục Thông báo và đẩy tới điện thoại.
- `TERMINATION_CREATE`, `TERMINATION_CANCEL` trên `AuditTarget.booking`; việc hủy đơn và lượt ở kỳ sau ghi trong giá trị
  sau của `TERMINATION_CREATE`.

## 5. Kỹ thuật

### 5.1 Dữ liệu (`V31__terminations.sql`)

`terminations`: `id`, `booking_id`, `reason`, `note`, `leave_by` (DATE), `created_by`, `created_at`, `cancelled_by`,
`cancelled_at`, `cancel_reason`. CHECK cho `reason`; chỉ mục duy nhất trên `booking_id` khi `cancelled_at IS NULL`.

### 5.2 Backend

- Package mới `termination`: dịch vụ, hai controller, việc nhắc hằng ngày (`DailyJob`, đã có chống chạy lại theo ngày).
- Điều kiện "lượt ở này có quyết định còn hiệu lực" viết một lần trong `StayService`, để `transfer`, `swap`, trả phòng,
  đổi phòng và đăng ký cùng dùng mà không tạo vòng phụ thuộc.
- `RegistrationService` thêm một hàm hủy đơn các kỳ sau; `StayService` thêm một hàm trả lại lượt ở chưa nhận với tỷ lệ 100%
  (dùng lại `leaveUnused`, nên phần bù trừ chênh lệch giá không viết lại).
- **Thứ tự khóa**: sinh viên → mọi đơn kỳ sau, kể cả đơn đã hết hạn → lượt ở. Đăng ký và duyệt đổi phòng cũng khóa sinh viên
  trước. Khóa cả đơn hết hạn để tiền về trễ không khôi phục đơn ngay lúc quyết định đang được ghi.
- `BookingView` thêm lý do và hạn rời. Danh sách buộc rời (`forcedCheckouts`) thêm người quá hạn quyết định; số trên
  trang Tổng quan tăng theo vì dùng chung danh sách.

### 5.3 API

- Quản lý, nhân viên: `GET /api/v1/admin/terminations?status&page&size`.
- Quản lý: `GET /admin/terminations/preview?bookingId` (đơn kỳ sau sẽ bị hủy, tiền sẽ hoàn); `POST /admin/terminations`
  `{bookingId, reason, note, leaveBy}`; `POST /admin/terminations/{id}/cancel` `{reason}`.
- Sinh viên: `GET /api/v1/me/stays` thêm `termination` `{reason, note, leaveBy, overdue}`, null khi không có quyết định còn
  hiệu lực. App 1.3.0 bỏ qua trường lạ và vẫn nhận được thông báo.

### 5.4 Giao diện

- **Web nội bộ**: trang **Vận hành → Buộc rời** (`/terminations`). Bảng: sinh viên, phòng, lý do, hạn rời, trạng thái, người ra;
  lọc trạng thái, bấm dòng mở chi tiết có nút Hủy. Nút "Ra quyết định" (chỉ quản lý): tìm sinh viên như ở Quầy KTX,
  nhập lý do, hạn rời, ghi chú, xem đơn kỳ sau bị hủy, hỏi lại rồi mới ghi.
- **Quầy KTX**: thẻ "Cần check-out bắt buộc" đổi cột "Tình trạng học" thành "Vì sao" (Bảo lưu, Thôi học, Quá hạn rời). Hộp trả
  phòng và ngăn kiểm phòng điền sẵn lý do của quyết định và khóa ô đó.
- **Sinh viên, web và app**: trang chủ báo ở thẻ "Việc tiếp theo" sẵn có, đứng trước mọi việc khác. Phần phòng có khung cảnh báo:
  phải rời trước ngày nào, vì sao, ghi chú; quá hạn thì đổi sang màu lỗi. App có nút Trả phòng; web ghi trả phòng trên app hoặc tại
  quầy, vì web không có chức năng tự trả phòng.

### 5.5 Demo, tài liệu

- `R__demo_data.sql`: một quyết định đang chờ rời. `quy-tac.md`: mục mới "Chấm dứt ở giữa kỳ (`CD`)". `README.md`: đoạn demo. Nhãn
  kiểm toán trong `auditLabels.ts`.

## 6. Kiểm thử

- IT backend: ra và hủy, từng lỗi ở 4.2; quyền từng vai trò; đơn kỳ sau ở cả ba trạng thái (tiền hoàn đúng một lần, có và không
  có chênh lệch giá chưa trả); đúng ngày kết thúc kỳ thì không tự chuyển kỳ; chặn đăng ký, đổi phòng, chuyển giường; tiền về
  trễ không khôi phục đơn; hai quản lý ra quyết định cùng lúc chỉ được một; lý do rời bị khóa ở cả bốn đường trả phòng; hoàn 0%
  và 100%; nhắc mỗi ngày một lần, đúng hạn chưa nhắc, dừng khi đã trả phòng; danh sách buộc rời không lặp người.
- Web: vitest trang Buộc rời, thẻ buộc rời, lý do khóa, khung cảnh báo. App: widget test khung cảnh báo.
- Chạy tay: quản lý ra quyết định → sinh viên thấy trên web và app → tua quá hạn, vào danh sách buộc rời → trả phòng, hoàn đúng tỷ lệ.
