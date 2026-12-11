# Lát 13 — Tự phục vụ: backend + web nhân viên: Đặc tả

- Ngày: 2026-12-11
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 6.1–6.4, 6.9, 8, 10 (lát 13), 13
- Lát trước: lát 10–12 (PR #10–#13)
- Trạng thái: BA đã duyệt (2026-12-11), gồm cách xử lý thiết bị cố định ở 8.2; bàn giao để code

## 1. Mục đích

Xây phần lõi tự phục vụ ở backend, cùng các màn nhân viên cần để vận hành nó. App Flutter (lát 16–17) sẽ chỉ gọi API của lát này.

Phần lõi gồm:
- Mã cửa phòng.
- Sinh viên tự nhận phòng.
- Biên bản có ảnh chống giả mạo.
- Sinh viên tự trả phòng, nhân viên kiểm tra rồi mới quyết toán.
- Việc của nhân viên.

**Xong khi:**
- Toàn bộ vòng nhận → ở → trả → kiểm tra → xác nhận → quyết toán của sinh viên chạy được qua API. Có test tích hợp `SelfServiceFlowIT` đi hết vòng, kèm số tiền tính tay.
- Các test bắt buộc ở thiết kế §11 thuộc lát này đều đạt:
  - Sinh viên đã trả phòng không lấy được mã cửa.
  - Nhân viên chưa xác nhận thì không quyết toán.
  - Băm ảnh sai, mã chụp hết hạn hoặc đã dùng thì bị từ chối.
  - Sinh viên không xem được mã hay biên bản của phòng khác.
- Mọi truy vấn coi giường là "đang bị chiếm" đều tính cả trạng thái mới. Có test: đơn "Chờ kiểm tra" vẫn giữ giường trước xếp phòng, đăng ký, đổi phòng.
- Nhân viên dùng web để: xem "Việc cần làm", nhập/đổi mã cửa, xem và xác nhận biên bản trả phòng của sinh viên.
- Luồng nhân viên của v1 và `DemoScriptIT` vẫn chạy.

## 2. Phạm vi

**Có:** mục 3–8.

**Không (để lát sau):**
- Chia tiền đồ dùng chung, khiếu nại và màn so ảnh, ở quá hạn, số tài khoản và tiến độ hoàn, xuất CSV: lát 14.
- Chuỗi băm và trigger của nhật ký kiểm toán, nút kiểm tra toàn vẹn: lát 15. Lát 13 đã ghi nhật ký, xem 3.4.
- Giao diện cho sinh viên: lát 17. Web sinh viên giữ như v1 (thiết kế §13). Vì vậy, sau lát này tính năng tự phục vụ chưa demo được trước hội đồng; bằng chứng là test tích hợp.

## 3. Mã cửa và thông báo

### 3.1 Lưu mã
- Thêm vào `rooms` các cột `door_code_enc`, `door_code_updated_at`, `door_code_updated_by`.
- Mã chỉ gồm 4–8 chữ số.
- Mã hóa bằng AES-GCM, khóa lấy từ biến môi trường `DOOR_CODE_KEY` (32 byte, base64). Thiếu khóa thì backend không khởi động khi bật tính năng **[Senior]**.
- Cập nhật `deploy/.env.example` và `docs/TRIEN-KHAI.md`.

### 3.2 Nhập và đổi mã
- `DORM_STAFF` và `DORM_MANAGER` nhập hoặc đổi mã ở màn phòng và ở việc "Đổi mã cửa".
- Mỗi lần đổi:
  - Ghi nhật ký kiểm toán. Không ghi bản thân mã, chỉ ghi "đã đổi".
  - Gửi email và tạo thông báo trong app cho mọi sinh viên đang `CHECKED_IN` ở phòng.

### 3.3 Sinh viên xem mã
- API: `GET /api/v1/me/door-code`.
- Chỉ trả mã khi sinh viên có đơn `CHECKED_IN` ở phòng đó. Mọi trạng thái khác (kể cả `CHECKOUT_PENDING`) trả 403 `DOOR_CODE_HIDDEN`.
- Phòng chưa có mã thì trả `{"code": null, "message": "Liên hệ nhân viên để nhận mã"}`.
- Mỗi lần xem đều ghi nhật ký kiểm toán.

### 3.4 Nhật ký kiểm toán (bản đầu)
- Lát này tạo bảng `audit_log` với đủ cột ở thiết kế §6.8, nhưng **chưa có** `prev_hash`/`hash` và trigger. Đó là việc của lát 15.
- `AuditService.record(action, target, before, after, reason)` được gọi đúng ở các điểm thiết kế liệt kê, trong cùng giao dịch với thao tác nghiệp vụ.
- Lý do **[Senior]**: các điểm gọi chỉ viết một lần, lát 15 chỉ cần thêm chuỗi băm và tính băm cho các dòng đã có.

### 3.5 Thông báo trong app
- Bảng `notifications`: sinh viên, tiêu đề, nội dung, đã đọc, thời điểm.
- API: `GET /api/v1/me/notifications` và `POST .../{id}/read`.
- Dùng cho: mã cửa đổi, bảng kê trả phòng sẵn sàng, đã quyết toán.

## 4. Ảnh có mã chụp

### 4.1 Lấy mã chụp
- API: `POST /api/v1/me/capture-tokens` với `{bookingId, recordKind: CHECK_IN|CHECK_OUT}`.
- Server trả mã ngẫu nhiên 128 bit, hạn `CAPTURE_TOKEN_MINUTES` (mặc định 5 phút).
- Chỉ cấp khi đơn của chính sinh viên đang ở trạng thái cho phép làm biên bản loại đó.

### 4.2 Tải ảnh
- API: `POST /api/v1/me/photos`, multipart gồm `file`, `token`, `sha256`.
- Server từ chối, không lưu file:
  - Mã không tồn tại, của người khác, hết hạn, hoặc đã dùng: 422 `CAPTURE_TOKEN_INVALID`.
  - SHA-256 server tính lại trên đúng các byte nhận được không khớp: 422 `PHOTO_HASH_MISMATCH`.
- Một mã dùng cho đúng một ảnh. Nhận ảnh thì đánh dấu mã đã dùng trong cùng giao dịch.
- Lưu thêm `uploaded_files.sha256`, `captured_at` (giờ server nhận), `capture_token_id`.
- Giữ giới hạn 5MB/ảnh như v1.

### 4.3 Giới hạn
Server không kiểm tra được ảnh là chụp thật. Giới hạn này đã được ghi trung thực ở thiết kế §6.3, và Play Integrity nằm trong hướng phát triển.

## 5. Tự nhận phòng và biên bản nhận

### 5.1 Nhận phòng
API: `POST /api/v1/me/bookings/{id}/check-in`. Điều kiện giống luồng nhân viên v1:
- Đơn `ASSIGNED`.
- Kỳ `OPEN` hoặc `ACTIVE`.
- Đã tới ngày được nhận (`CHECKIN_EARLY_DAYS`).

Thêm một điều kiện: không còn đơn khác đang chiếm giường đó, ở trạng thái `CHECKED_IN`, `CHECKOUT_PENDING` hay `CHECKOUT_REVIEW`. Nếu còn thì trả 409 `BED_STILL_OCCUPIED`, kèm thông báo "Liên hệ nhân viên" (thiết kế §6.6, dòng cuối).

Kết quả:
- Đơn chuyển `CHECKED_IN`, `check_in_date` = hôm nay theo giờ nghiệp vụ.
- Hạn nộp biên bản = bây giờ + `CHECKIN_REPORT_HOURS`.
- Phòng chưa có mã thì tạo việc "Nhập mã cửa", mỗi phòng tối đa một việc đang mở.

### 5.2 Nộp biên bản nhận phòng
- API: `POST /api/v1/me/bookings/{id}/inspections`, kind `CHECK_IN`.
- Biên bản gồm:
  - Mọi mục `PERSONAL` của danh mục đang hoạt động.
  - Mọi mục `SHARED` (câu hỏi 9.1).
- Ràng buộc:
  - Mục `DAMAGED`/`MISSING` bắt buộc có ghi chú và ít nhất một ảnh.
  - Biên bản có ít nhất `MIN_OVERVIEW_PHOTOS` ảnh toàn cảnh (mặc định 2).
  - Mọi ảnh phải tải lên bằng mã chụp của chính đơn này, đúng loại biên bản, và chưa thuộc biên bản nào khác.
- Đã nộp thì không sửa được. Nộp lần hai trả 409 `RECORD_ALREADY_SUBMITTED`.
- `inspection_records` thêm:
  - `submitted_by_role` (`STUDENT` / `STAFF` / `AUTO`).
  - `auto_accepted`.
  - `item_photos`: ảnh gắn theo từng mục.

### 5.3 Tự chốt
- Tác vụ chạy mỗi phút (dùng `JobScheduler` có sẵn).
- Đơn `CHECKED_IN` quá hạn nộp mà chưa có biên bản nhận thì tạo biên bản "mọi mục Tốt", `submitted_by_role = AUTO`, `auto_accepted = true`, ghi chú "Tự chốt sau 24 giờ".
- Ghi nhật ký. Theo giờ nghiệp vụ, nên tua được khi demo.

### 5.4 Nhân viên nhận phòng hộ
Luồng nhân viên của v1 vẫn giữ. Biên bản do nhân viên lập có `submitted_by_role = STAFF`.

## 6. Tự trả phòng, kiểm tra, quyết toán

### 6.1 Trạng thái đơn mới
- `CHECKOUT_PENDING`: sinh viên đã bấm trả phòng, chờ nhân viên kiểm tra.
- `CHECKOUT_REVIEW`: nhân viên đã xác nhận, chờ sinh viên đồng ý.

Cả hai đều **giữ giường**. Người làm phải rà mọi chỗ đang lọc `('ASSIGNED', 'CHECKED_IN')` hoặc `'CHECKED_IN'`: khoảng 27 chỗ trong 10 file (`AllocationLoader`, `QuotaService`, `RegistrationService`, `StayService`, `RolloverJob`, `MyRoomService`, `DashboardService`, `InventoryUsage`, `UtilityLoader`…). Với từng chỗ phải quyết và ghi lại trong kế hoạch: có tính trạng thái mới không.
- Chiếm giường: có.
- Số đêm điện nước: tính tới `check_out_date`.
- Lấp đầy trên Tổng quan: có.

### 6.2 Sinh viên trả phòng
API: `POST /api/v1/me/bookings/{id}/check-out`, gửi kèm biên bản `CHECK_OUT` với ràng buộc như 5.2 (không có tự chốt).

Kết quả:
- Đơn chuyển `CHECKOUT_PENDING`.
- `check_out_date` = hôm nay. Đây là ngày rời phòng dùng cho mọi phép tính.
- Mã cửa bị ẩn ngay.
- Tạo việc "Kiểm tra phòng và đổi mã cửa", hạn `CHECKOUT_TASK_HOURS`.

### 6.3 Nhân viên kiểm tra
Trên màn việc, nhân viên thấy biên bản trả phòng của sinh viên cạnh biên bản nhận phòng (mỗi bên một danh sách mục và ảnh). Màn so ảnh đầy đủ thuộc lát 14.

Nhân viên có hai thao tác, làm theo thứ tự nào cũng được:
- **Xác nhận kiểm tra:**
  - Đồng ý biên bản, hoặc thêm/sửa mục hỏng. Mục thêm bắt buộc ảnh, tải bằng API ảnh nhân viên của v1.
  - Hệ thống tính **bảng kê dự kiến** bằng đúng quy tắc quyết toán v1, với ngày rời phòng ở 6.2: bồi thường cá nhân, nợ điện nước/chênh lệch, hoàn tiền phòng, hoàn cọc.
  - Đơn chuyển `CHECKOUT_REVIEW`, hạn xác nhận = bây giờ + `DISPUTE_HOURS`.
  - Gửi email và thông báo cho sinh viên.
- **Đổi mã cửa:** như 3.2.

Việc đóng khi đã làm cả hai.

### 6.4 Sinh viên đồng ý / hết hạn → quyết toán một lần
- Sinh viên xem bảng kê: `GET /api/v1/me/bookings/{id}/settlement`.
- Đồng ý: `POST .../settlement/accept`. Hết hạn mà không phản hồi thì tác vụ tự chốt.
- Quyết toán:
  - Ghi đúng các bút toán của `checkOut` v1: khoản hoàn tiền phòng, cọc trả nợ, hoàn cọc, hóa đơn `DAMAGE` nếu thiếu, bảng quyết toán.
  - Đơn chuyển `CHECKED_OUT`.
  - Chỉ một lần: trạng thái đơn được khóa dòng và kiểm tra lại. Lần thứ hai trả 409.
- Bảng kê được **tính lại lúc quyết toán**: số nợ điện nước có thể đổi trong 72 giờ chờ. Nếu số khác bảng kê đã gửi, ghi chú lý do vào bảng quyết toán **[Senior]**.
- Nút "Khiếu nại": lát 14. Ở lát 13, API khiếu nại chưa có.

### 6.5 Nhân viên trả phòng hộ, đổi phòng
Theo quyết định 9.3 (luồng mới). Mỗi lần có người rời phòng (trả phòng hộ, đổi phòng) cũng phải tạo việc "Đổi mã cửa" (thiết kế §6.1).

## 7. Việc của nhân viên

- Bảng `staff_tasks`:
  - Loại: `ROOM_CHECK` (kiểm tra phòng và đổi mã cửa), `DOOR_CODE` (nhập/đổi mã cửa). Loại `OVERSTAY_CONTACT` thêm ở lát 14.
  - Phòng, đơn, hạn, trạng thái (`OPEN` / `DONE`), người làm, thời điểm xong.
- Màn web "Việc cần làm" cho `DORM_STAFF`/`DORM_MANAGER`: lọc theo tòa và loại; việc quá hạn tô đỏ; bấm vào thì mở đúng màn thao tác.
- Tổng quan: thêm thẻ "Việc quá hạn" (số lượng, bấm vào mở danh sách).

## 8. Cấu hình và danh mục tài sản

### 8.1 Cấu hình mới (màn Cấu hình nghiệp vụ)

| Khóa | Mặc định |
|---|---|
| `CHECKIN_REPORT_HOURS` | 24 |
| `MIN_OVERVIEW_PHOTOS` | 2 |
| `CAPTURE_TOKEN_MINUTES` | 5 |
| `CHECKOUT_TASK_HOURS` | 24 |
| `DISPUTE_HOURS` | 72 |

### 8.2 Danh mục tài sản (BA, câu 9.1)
- `inspection_items` thêm:
  - `scope`: `PERSONAL` / `SHARED`.
  - `category`: nhóm hiển thị.
- Màn "Danh mục tài sản" cho sửa hai cột này.
- Biên bản (và app ở lát 17) hiện tài sản theo nhóm. Trong mỗi nhóm có nút "Tất cả Tốt" để sinh viên không phải bấm từng mục.
- **Thiết bị cố định và vật liệu hoàn thiện** (đèn, thiết bị phòng tắm, tường, sàn, cửa) được xử lý **như tài sản dùng chung bình thường**. Không cần cơ chế mới; khác biệt nằm ở dữ liệu danh mục. Lý do:
  - Hư hỏng do sinh viên gây ra (vỡ lavabo, thủng tường) vẫn phải ghi nhận và bồi thường.
  - Ảnh biên bản nhận phòng là bằng chứng cho tình trạng có sẵn.
- **Hao mòn tự nhiên** (tường ố, sàn trầy nhẹ) không tính bồi thường. Nhân viên chọn "Tốt", hoặc sửa số tiền về 0 kèm lý do (quy tắc sửa tiền của v1).
- **Một danh mục chung cho mọi phòng.** Chỉ đưa vào danh mục những thứ phòng nào cũng có.
  - Danh mục riêng theo loại phòng, và lựa chọn "Không có trong phòng", là hướng phát triển.
  - Việc báo hỏng/sửa chữa giữa kỳ (không gắn với trả phòng) cũng là hướng phát triển.
- **Migration:**
  - Các mục v1 không còn dùng được tắt (`active = false`), không xóa, vì biên bản cũ còn tham chiếu mã (lỗi 40 của biên bản v1).
  - Mục mới thêm với mã mới.
  - Giá bồi thường là giá giả lập; quản lý sửa trên màn danh mục.
  - Test, `R__demo_data.sql` và `DemoScriptIT` đang dùng mã cũ (`MATTRESS`, `FAN`, `KEY`, `LAMP`…) phải chuyển sang mã mới.

| Nhóm | Mục | Phạm vi | Giá mẫu (đ) |
|---|---|---|---|
| Nội thất | Giường (`BED`, giữ mã v1) | Cá nhân | 1.500.000 |
| Nội thất | Bàn học (`DESK`, giữ mã v1) | Cá nhân | 600.000 |
| Nội thất | Tủ (`WARDROBE`, giữ mã v1) | Cá nhân | 1.200.000 |
| Nội thất | Chìa khóa tủ (`WARDROBE_KEY`) | Cá nhân | 100.000 |
| Thiết bị | Điều hòa (`AIR_CON`, giữ mã v1) | Dùng chung | 8.000.000 |
| Thiết bị | Rèm (`CURTAIN`) | Dùng chung | 500.000 |
| Thiết bị | Bình nóng lạnh (`WATER_HEATER`) | Dùng chung | 2.500.000 |
| Chiếu sáng | Đèn trần (`CEILING_LIGHT`) | Dùng chung | 300.000 |
| Chiếu sáng | Đèn tường (`WALL_LIGHT`) | Dùng chung | 250.000 |
| Phòng tắm | Vòi nước (`FAUCET`) | Dùng chung | 300.000 |
| Phòng tắm | Vòi sen (`SHOWER`) | Dùng chung | 500.000 |
| Phòng tắm | Bồn cầu (`TOILET`) | Dùng chung | 2.000.000 |
| Phòng tắm | Lavabo (`SINK`) | Dùng chung | 1.000.000 |
| Hoàn thiện | Tường và trần (`WALLS`) | Dùng chung | 500.000 |
| Hoàn thiện | Sàn (`FLOOR`) | Dùng chung | 500.000 |
| Hoàn thiện | Cửa ra vào và khóa số (`DOOR`) | Dùng chung | 3.000.000 |
| Hoàn thiện | Cửa sổ và kính (`WINDOW`) | Dùng chung | 800.000 |

- Tắt: Nệm (`MATTRESS`), Ghế (`CHAIR`), Quạt (`FAN`), Chìa khóa (`KEY`, đã thay bằng mã cửa), Đèn (`LAMP`, tách thành các mục chiếu sáng).
- Đèn đứng và đèn bàn không đưa vào danh mục mẫu, vì không phải phòng nào cũng có. BA thêm sau nếu KTX Tân Uyên trang bị đồng loạt.

## 9. Quyết định của BA (2026-12-11)

- **9.1 Đồ dùng chung:** phương án A (mỗi sinh viên xác nhận đồ dùng chung trong biên bản của mình, không có biên bản phòng riêng), với danh mục mẫu ở 8.2. Thiết bị cố định và vật liệu hoàn thiện xử lý như tài sản dùng chung (đề xuất của senior ở 8.2, BA đã duyệt).
- **9.2 Ngày bảo vệ:** không gấp. Giữ nguyên phạm vi lát 14–18.
- **9.3 Nhân viên trả phòng hộ:** phương án A. Đi cùng luồng mới: nhân viên lập biên bản và xác nhận trong một bước, đơn vào thẳng `CHECKOUT_REVIEW`, sinh viên vẫn có 72 giờ. Luồng trả phòng tức thì của v1 bỏ khỏi web.
- **9.4 Bảng kê:** phương án A. Tính lại lúc quyết toán, khác bảng kê đã gửi thì ghi lý do.

## 10. Quyết định senior (BA kiểm tra)
- Mã cửa mã hóa AES-GCM bằng `DOOR_CODE_KEY` trên VPS; nhật ký không ghi bản thân mã.
- Bảng `audit_log` tạo ngay ở lát này (chưa có băm); lát 15 thêm chuỗi băm.
- Một mã chụp cho một ảnh; băm do server tính lại trên byte nhận được.
- `CHECKOUT_PENDING` và `CHECKOUT_REVIEW` giữ giường; rà và ghi lại mọi truy vấn lọc theo trạng thái đơn.
- Tác vụ tự chốt (biên bản 24 giờ, xác nhận 72 giờ) theo giờ nghiệp vụ, chạy trong `JobScheduler` có sẵn.
