# Module kiểm tra phòng định kỳ — thiết kế

Ngày 23/12/2026. Nhánh `claude/kiem-tra-phong`.

## 1. Mục đích

Hiện cán bộ chỉ kiểm phòng khi có người trả phòng. Đồ hỏng giữa kỳ chỉ lộ ra khi sinh viên báo, hoặc tới lúc trả phòng mới biết.
Module này cho quản lý đặt lịch kiểm tra, cán bộ đi từng phòng đối chiếu với sổ tài sản, món hỏng thành phiếu sửa chữa ngay. Đây là
module 6, đợt 2 của kế hoạch ráp với bản draft (`InspectionScheduleService`, `InspectionRunService`), dựng trên sổ của module 5.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý đặt lịch một lần hoặc lặp lại; tới ngày hệ thống tự mở đợt kiểm với danh sách phòng.
- Sinh viên ở phòng sắp kiểm biết trước 1 ngày.
- Cán bộ ghi tình trạng từng món trong phòng; sổ tài sản cập nhật theo; món hỏng, mất có phiếu sửa chữa.
- Quản lý thấy tiến độ đợt, phòng còn sót, món hỏng tìm thấy.

**Ngoài phạm vi**: tính tiền trong đợt kiểm (chốt 23/12: để lúc trả phòng); đọc công tơ điện nước; lọc theo tầng; nhóm phòng "sắp có
người vào"; giao đích danh một người (chờ module 11, nhân viên theo khu); nội dung kiểm ngoài tài sản (vệ sinh, số người ở);
in phiếu; màn trong app cho cán bộ; sinh viên xem kết quả đợt kiểm.

**Không được**: đợt kiểm sinh hóa đơn hay đổi biên bản nhận, trả phòng; cách tính tiền đền (BR-BT-01 đến 03) bị đổi; phiếu sinh viên báo
đổi luồng xác nhận; app 1.3.0 hỏng vì phiếu do cán bộ mở.

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| **A. Lịch và đợt kiểm riêng** | Lịch → đợt → từng phòng, có trang tiến độ | **Chọn** (chốt 23/12) |
| B. Dòng trong "Việc cần làm" | Mỗi phòng một việc | Không làm: 20 phòng thành 20 dòng lẫn việc trả phòng, không xem được kết quả cả đợt |

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `DORM_MANAGER` | Tạo, sửa, tạm dừng, chạy lại lịch; và mọi việc của cán bộ |
| `DORM_STAFF` | Xem lịch; xem đợt, kiểm phòng, gửi kết quả |
| `STUDENT` | Nhận thông báo; thấy phiếu sửa chữa của phòng mình như hiện nay |

### 4.2 Lịch

1. **Nội dung**: tên (3–100 ký tự), một tòa, nhóm phòng, ngày bắt đầu, số ngày làm (1–30), lặp lại. Ngày bắt đầu sớm nhất là ngày mai,
   để kịp báo trước.
2. **Nhóm phòng**: tất cả; đang có người (có ít nhất một lượt `CHECKED_IN` hoặc `OVERSTAY`); trống (không có lượt nào như vậy). Chỉ lấy phòng
   đang hoạt động. Danh sách phòng chốt lúc mở đợt.
3. **Lặp lại**: một lần, hằng tuần, hằng tháng, mỗi kỳ.
   - Hằng tháng tính từ ngày bắt đầu gốc, nên lịch ngày 31 rơi vào ngày cuối tháng ngắn rồi trở lại 31.
   - Mỗi kỳ: giữ số ngày tính từ đầu kỳ (bắt đầu ngày thứ 24 của kỳ này thì kỳ sau cũng ngày thứ 24, không quá ngày cuối kỳ). Ngày bắt đầu phải
     nằm trong một kỳ. Chưa có kỳ sau thì lịch chờ, hệ thống tự tính khi có kỳ mới.
4. **Trạng thái**: Đang chạy, Tạm dừng, Đã xong (lịch một lần đã mở đợt). Sửa lịch không đổi đợt đã mở. Chạy lại lịch đã qua ngày thì phải
   chọn ngày mới, từ ngày mai.
5. **Báo trước**: ngày trước ngày mở, mọi sinh viên đang ở các phòng sẽ kiểm nhận thông báo trong app và đẩy: "Kiểm tra phòng từ … đến …".
   Không gửi email.
6. **Mở đợt**: tới ngày, hệ thống mở đợt mã `KP-` và 6 chữ số, hạn là hết ngày cuối (bắt đầu 01/12, làm 5 ngày → hạn hết 05/12).
   Không có phòng nào phù hợp thì không mở đợt, chỉ ghi vào báo cáo tác vụ.
7. **Một lịch không có hai đợt cùng mở**: tới ngày mà đợt trước chưa gửi kết quả thì bỏ lượt này, ghi vào báo cáo tác vụ và hẹn lượt sau.

### 4.3 Đợt kiểm

1. **Phòng** có trạng thái Chưa kiểm, Đã kiểm, Không vào được. Cán bộ nào cũng kiểm được; hệ thống ghi ai kiểm và lúc nào.
2. **Kiểm phòng**: hiện mọi món đang có của phòng và các giường, điền sẵn theo sổ. Cán bộ sửa món khác thực tế. Món đổi thành Hỏng hoặc Mất
   phải có ghi chú. Thêm được tối đa 10 ảnh và một ghi chú chung, đều không bắt buộc.
3. **Lưu phòng** thì có hiệu lực ngay, cùng một giao dịch:
   - Sổ tài sản đổi theo, lịch sử món ghi nguồn "Kiểm tra định kỳ".
   - Món Hỏng hoặc Mất mà chưa có phiếu đang mở (kể cả món sổ đã ghi hỏng từ trước) thì mở phiếu sửa chữa.
4. **Sổ đổi trong lúc đang ghi** (có người sửa xong, thêm hoặc bỏ món): không ghi đè, báo tải lại; lựa chọn của món không đổi được giữ.
5. **Lưu lại** phòng đã kiểm, hoặc đổi phòng "Không vào được" thành đã kiểm: được, tới khi gửi kết quả. Phiếu đã mở nhầm thì quản lý hủy phiếu.
6. **Gửi kết quả** thì đợt khóa, chỉ còn xem. Còn phòng chưa kiểm hoặc không vào được thì hỏi xác nhận, rồi gom các phòng đó vào một **đợt kiểm bù**
   3 ngày kể cả hôm gửi, mở ngay và báo sinh viên các phòng đó. Đợt kiểm bù không sinh thêm đợt bù; phòng còn sót hiện trong kết quả.
7. **Quá hạn** mà chưa gửi: đợt có nhãn "Quá hạn", vẫn làm tiếp được. Hệ thống không tự gửi.

### 4.4 Phiếu sửa chữa do cán bộ mở

- Mức Thường; loại theo nhóm của món (nội thất → Nội thất; thiết bị, chiếu sáng → Điện; phòng tắm → Nước / vệ sinh; còn lại → Khác); mô tả gồm
  mã đợt, tên món và ghi chú. Mục "Cho phép vào phòng khi vắng mặt" là Không, vì sinh viên chưa đồng ý.
- "Người báo" hiện "Cán bộ KTX". Sinh viên trong phòng thấy phiếu nhưng không hủy, xác nhận hay báo lại được.
- Nhận, giao, ghi chú, hủy như phiếu thường. **Đánh dấu đã sửa thì đóng luôn**, món về Tốt, không chờ ai xác nhận.

### 4.5 Liên quan tới tiền

Đợt kiểm không tính tiền. Lúc trả phòng, hệ thống vẫn so biên bản nhận với biên bản trả như hiện nay:
- Món còn hỏng thì tính theo giá đền. Do hao mòn thì cán bộ giảm tiền kèm lý do (BR-BT-02).
- Món đã sửa xong thì không tính.
- Món hỏng tìm thấy trong hạn nộp biên bản nhận phòng (BR-NP-04) mà sinh viên chưa nộp: biên bản tự chốt theo sổ, sinh viên không phải đền.

## 5. Kỹ thuật

### 5.1 Dữ liệu (`V33__room_checks.sql`)

- `check_schedules`: `name`, `building_id`, `scope` (`ALL`, `OCCUPIED`, `EMPTY`), `repeat` (`ONCE`, `WEEKLY`, `MONTHLY`, `TERMLY`), `first_on`, `next_on`
  (null = chờ kỳ sau hoặc đã xong), `days`, `status` (`ACTIVE`, `PAUSED`, `DONE`), `notified_on` (ngày mở đã báo, để không báo hai lần),
  người tạo, thời điểm tạo.
- `check_runs`: `schedule_id`, `starts_on`, `due_on`, `status` (`OPEN`, `SUBMITTED`), `follow_up_of`, `created_at`, `submitted_at`, `submitted_by`.
  Chỉ mục duy nhất: một lịch có tối đa một đợt `OPEN` không phải đợt bù; một đợt có tối đa một đợt bù.
- `check_run_rooms`: `run_id`, `room_id`, `status` (`PENDING`, `DONE`, `UNREACHABLE`), `items` (jsonb, chụp lại tên món, giường, tình trạng trước và sau, ghi
  chú, mã phiếu đã mở), `note`, `checked_at`, `checked_by`. `check_run_photos`: ảnh, mỗi ảnh thuộc một phòng của một đợt.
- `maintenance_requests`: `booking_id` và `reporter_student_id` cho phép null, cùng null hoặc cùng có; thêm `check_run_id`.
- `room_asset_events.source` thêm `CHECK`.

### 5.2 Backend

- Package mới `roomcheck`: dịch vụ lịch, dịch vụ đợt, controller, `RoomCheckJob` (`DailyJob`: mở đợt tới ngày, tính ngày cho lịch chờ kỳ sau, báo trước
  cho ngày mai). Chạy lại một ngày không mở hay báo lần hai.
- Lưu phòng gửi đủ món, mỗi món kèm tình trạng lúc tải. Khác với sổ hiện tại → 409 `ASSETS_CHANGED`. Khóa theo thứ tự: đợt → phòng của đợt → phiếu
  → dòng sổ theo mã tăng dần.
- `MaintenanceService` thêm hàm mở phiếu cho cán bộ; mọi câu đọc phiếu chuyển sang `LEFT JOIN students`. API luôn trả `reporterName` ("Cán bộ KTX"),
  vì app 1.3.0 đọc trường này không cho phép trống; `reporterCode` thì null. `MaintenanceNotifier` bỏ qua phiếu không có người báo.
- Ảnh dùng kho hiện có; ảnh của đợt kiểm chỉ cán bộ xem.
- Kiểm toán: `CHECK_SCHEDULE_CREATE`, `CHECK_SCHEDULE_UPDATE`, `CHECK_ROOM_SAVE`, `CHECK_RUN_SUBMIT`.

### 5.3 API (`/api/v1/admin`)

- `GET`, `POST /check-schedules`; `PUT /check-schedules/{id}`; `POST /check-schedules/{id}/pause`; `POST /check-schedules/{id}/resume` (kèm ngày nếu cần).
- `GET /check-runs?buildingId&status&page&size`; `GET /check-runs/{id}` (đợt và danh sách phòng).
- `GET /check-runs/{id}/rooms/{roomId}` (món, phiếu đang mở, kết quả đã lưu); `PUT` cùng đường dẫn để lưu; `POST …/unreachable`.
- `POST /check-runs/{id}/submit` nhận `confirmed`; còn phòng sót mà chưa xác nhận → 409 `ROOMS_LEFT` kèm số phòng.

### 5.4 Giao diện (web)

- **Vận hành → Kiểm tra phòng** (`/room-checks`): tab "Đợt kiểm" (mã, lịch, tòa, từ – hạn, tiến độ, món hỏng, trạng thái) và tab "Lịch" (lượt kế
  tiếp, trạng thái; nút tạo, sửa, tạm dừng chỉ quản lý thấy).
- **Trang đợt** (`/room-checks/{id}`): danh sách phòng, lọc theo trạng thái, nút gửi kết quả. Bấm phòng mở ngăn kiểm: đồ chung trước, rồi từng
  giường; món có phiếu đang mở hiện mã phiếu. Dùng được trên màn hình điện thoại, vì cán bộ vừa đi vừa ghi.
- **Sửa chữa**: "Người báo" hiện "Cán bộ KTX"; chi tiết phiếu có mã đợt kiểm. App không đổi.

### 5.5 Demo, tài liệu

- Demo: một lịch hằng tháng ở tòa A có đợt đang mở, vài phòng đã kiểm, một phòng không vào được, một món hỏng có phiếu; một lịch khác mở vào hôm
  sau, để tua giờ thì thấy thông báo và đợt mới.
- `quy-tac.md`: mục mới "Kiểm tra phòng định kỳ (`KT`)", sửa mục sửa chữa cho phiếu cán bộ mở. `README.md`: đoạn demo. Nhãn kiểm toán.

## 6. Kiểm thử

- IT lịch: quyền; ngày sớm nhất; ba nhóm phòng; bốn cách lặp, gồm ngày 31 và kỳ sau chưa có; báo trước đúng người, đúng một lần; tạm dừng; bỏ lượt khi
  đợt trước còn mở; tác vụ bị lỡ vài ngày rồi chạy bù; phòng ngừng hoạt động không vào đợt.
- IT đợt: lưu phòng đổi sổ và mở đúng phiếu; món đã có phiếu không mở thêm; lưu lại không nhân đôi phiếu; sổ đổi giữa chừng → 409, không ghi gì; hai
  cán bộ lưu cùng lúc; gửi kết quả, đợt bù, đợt bù không sinh đợt bù; đợt đã gửi không sửa được.
- IT phiếu cán bộ mở: sửa xong đóng luôn, món về Tốt; sinh viên trong phòng thấy nhưng không thao tác được; `reporterName` không trống; thông báo
  không lỗi. Mọi test phiếu sinh viên báo và test tiền đền đang có phải đạt mà không đổi.
- IT tiền: đợt kiểm ghi hỏng, trả phòng còn hỏng → tính như cũ; đã sửa → 0 đồng; không có hóa đơn nào sinh ra từ đợt kiểm.
- Web: vitest trang lịch, trang đợt, ngăn kiểm phòng. App: test đọc phiếu do cán bộ mở.
- Chạy tay: tạo lịch → tua giờ → thông báo trên điện thoại → kiểm phòng có món hỏng → phiếu → sửa xong → gửi kết quả → đợt bù.
