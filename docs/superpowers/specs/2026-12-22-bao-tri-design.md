# Module bảo trì (sửa chữa) — thiết kế

Ngày 22/12/2026. Nhánh `claude/bao-tri`.

## 1. Mục đích

Sinh viên đang ở báo hư hỏng trong phòng; cán bộ KTX nhận, sửa và đánh dấu xong; sinh viên xác nhận đã sửa.
Đây là phần còn thiếu khi so với bản draft (`tisou47/CampusStay-FPT-draft`, `MaintenanceController`), làm cho
hệ thống đủ luồng vận hành cơ bản của KTX.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Sinh viên tạo phiếu sửa chữa cho phòng mình đang ở, theo dõi trạng thái, xác nhận hoặc báo chưa sửa xong.
- Cán bộ xem danh sách phiếu (lọc theo tòa, trạng thái, loại, khẩn), nhận việc, ghi chú, đánh dấu đã sửa.
- Quản lý giao hoặc chuyển phiếu cho một cán bộ.
- Phiếu đã sửa mà sinh viên không phản hồi thì tự đóng sau N ngày.

**Ngoài phạm vi (hướng A)**: danh mục nội thất/thiết bị, vật tư, ca trực và phân khu, tự phân việc, tính phí hư hỏng,
tự khóa giường `MAINTENANCE`, cán bộ tự tạo phiếu cho phòng trống, xuất báo cáo, số liệu trên dashboard.

**Không được**: phiếu của phòng này lộ cho sinh viên phòng khác; sinh viên chưa nhận phòng (hoặc đã trả phòng) tạo được phiếu.

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| **A. Phiếu sửa chữa gọn** | Phiếu theo phòng, loại hư hỏng cố định, ảnh, giao việc, xác nhận | **Chọn** (Leader chọn 22/12) |
| B. A + nối nghiệp vụ | Thêm phí hư hỏng, khóa giường | Để sau; A không chặn B |
| C. Như draft | Danh mục nội thất, vật tư, ca trực | Gấp ~3 lần A, cần module nội thất trước |

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `STUDENT` | Đang ở phòng (lượt ở `CHECKED_IN` hoặc `OVERSTAY`): tạo phiếu cho phòng đó; xem mọi phiếu của phòng (cả của bạn cùng phòng); hủy phiếu mình tạo khi còn `OPEN`; xác nhận / báo chưa xong phiếu mình tạo. Đã rời phòng của phiếu (trả phòng, hoặc chuyển phòng: lượt cũ `TRANSFERRED`): chỉ **xem** phiếu chính mình tạo và vẫn nhận thông báo của nó; không hủy, xác nhận, báo chưa xong; không thấy phiếu của bạn cùng phòng cũ |
| `DORM_STAFF` | Xem mọi phiếu; nhận phiếu `OPEN`; ghi chú; đánh dấu đã sửa phiếu mình đang giữ |
| `DORM_MANAGER`, `SUPER_ADMIN` | Như cán bộ, thêm: giao / chuyển phiếu cho bất kỳ `DORM_STAFF` hoặc `DORM_MANAGER` đang hoạt động; đánh dấu đã sửa mọi phiếu; hủy phiếu chưa đóng (bắt buộc lý do) |
| `ACCOUNTANT` | Không truy cập |

### 4.2 Trạng thái

```
OPEN ──nhận/giao──▶ IN_PROGRESS ──đã sửa──▶ RESOLVED ──SV xác nhận / quá hạn──▶ CLOSED
  │                     ▲                        │
  │                     └──── SV báo chưa xong ◀─┘
  └─SV hủy / QL hủy──▶ CANCELLED   (QL hủy được cả IN_PROGRESS, RESOLVED)
```

- `OPEN` (Mới): chưa ai giữ.
- `IN_PROGRESS` (Đang xử lý): có `assignee`. Giao lại khi đang `IN_PROGRESS` chỉ đổi người giữ.
- `RESOLVED` (Chờ xác nhận): cán bộ ghi kết quả (bắt buộc ghi chú). Sinh viên tạo phiếu xác nhận → `CLOSED`,
  hoặc báo chưa xong (bắt buộc lý do) → `IN_PROGRESS`, giữ nguyên người giữ.
- Tự đóng: `RESOLVED` quá `MAINTENANCE_CONFIRM_DAYS` ngày (cài đặt, mặc định 3) → `CLOSED`, ghi "tự đóng".
- Sinh viên tạo phiếu đã rời phòng (trả phòng hoặc chuyển phòng) khi phiếu `RESOLVED`: vẫn tự đóng theo hạn như trên.
- Trả phòng, chuyển phòng không hủy phiếu: phiếu thuộc phòng, cán bộ vẫn sửa tiếp.
- Hạn N ngày đếm theo đồng hồ nghiệp vụ (`BusinessClock`). *(người làm tự quyết)*

### 4.3 Nội dung phiếu

- Mã phiếu `SC-000001` (tăng dần).
- Phòng (lấy từ lượt ở, sinh viên không chọn), người tạo, lượt ở.
- Loại: `ELECTRICAL` Điện, `PLUMBING` Nước / vệ sinh, `FURNITURE` Nội thất, `OTHER` Khác.
- Mô tả: bắt buộc, tối đa 2000 ký tự.
- Mức: `NORMAL` Thường, `URGENT` Khẩn.
- Cho phép cán bộ vào phòng khi vắng mặt: có / không.
- Ảnh: 0–5 ảnh.
- Nhật ký: mỗi lần đổi trạng thái, giao việc, ghi chú là một dòng (thời điểm, người, nội dung). Sinh viên thấy cả nhật ký.
- Chống trùng: không chặn, nhưng màn tạo phiếu hiện các phiếu chưa đóng của phòng để sinh viên khỏi báo lại.

### 4.4 Thông báo

Dùng `NotificationService.notify` (trong app + push + email như hiện tại), gửi cho sinh viên tạo phiếu khi:
phiếu được nhận/giao, đã sửa (kèm hạn xác nhận), bị hủy bởi quản lý, tự đóng.
Cán bộ không nhận thông báo; phiếu khẩn nổi lên đầu danh sách.

## 5. Phần kỹ thuật đã chốt

- **Backend**: package mới `vn.edu.fpt.campusstay.maintenance` (theo kiểu chia theo nghiệp vụ hiện có).
  Endpoint dưới `/api/v1/me/maintenance-requests` (sinh viên) và `/api/v1/admin/maintenance-requests` (cán bộ),
  khớp phân quyền đã có trong `SecurityConfig`; kiểm vai trò cụ thể trong service.
- **CSDL**: migration `V28__maintenance.sql`: bảng `maintenance_requests`, `maintenance_request_photos`,
  `maintenance_request_events`; mở `capture_tokens.record_kind` thêm `MAINTENANCE`. Cài đặt
  `MAINTENANCE_CONFIRM_DAYS` khai báo trong `SettingKey` (giá trị mặc định nằm ở code, không cần migration).
- **Ảnh**: dùng lại luồng chụp ảnh qua token của mobile (`/me/capture-tokens` với `recordKind = MAINTENANCE`,
  `/me/photos`), không cho chọn ảnh từ thư viện, giống nhận/trả phòng. Token gắn với lượt ở hiện tại của sinh viên;
  khi tạo phiếu kiểm ảnh bằng `requireCapturedPhotos(ids, bookingId, "MAINTENANCE")`.
- **Tự đóng**: một `DailyJob` mới, chỉ đổi phiếu còn `RESOLVED` (chạy lại không đổi gì), chạy theo đồng hồ nghiệp vụ
  nên tua giờ demo được.
- **Nhật ký kiểm toán**: tạo, giao, đã sửa, hủy ghi qua `AuditService` như các thao tác khác.
- **Web cán bộ**: trang mới "Sửa chữa" (`/maintenance`): bảng lọc + ngăn chi tiết (ảnh, nhật ký, nút theo quyền).
- **Web sinh viên**: mục "Sửa chữa" trong "Phòng của tôi": danh sách, tạo phiếu **không ảnh** (web chưa có luồng chụp),
  xác nhận / báo chưa xong.
- **Mobile**: màn "Sửa chữa" vào từ màn Phòng: danh sách, tạo phiếu có chụp ảnh, xác nhận / báo chưa xong.
- **Dữ liệu demo**: vài phiếu ở các trạng thái khác nhau cho phòng của sinh viên giả lập đang ở Fall2026.
- **Test**: test tích hợp backend cho mọi chuyển trạng thái và quyền (kể cả sinh viên phòng khác bị chặn, sinh viên
  chưa nhận phòng bị chặn, tự đóng chạy lại an toàn); test web cho trang cán bộ; test mobile cho màn tạo phiếu.

## 6. Để người làm tự quyết

Tên cột, hình dạng JSON, phân trang (theo `PageResult` sẵn có), câu chữ giao diện, mã lỗi (theo kiểu `BusinessException`
hiện có), bố cục chi tiết màn hình theo Ant Design / theme hiện tại.
