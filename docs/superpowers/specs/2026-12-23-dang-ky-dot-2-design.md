# Module nhận phòng muộn và đăng ký đợt 2 — thiết kế

Ngày 23/12/2026. Nhánh `claude/dang-ky-dot-2`.

## 1. Mục đích

- **Nhận phòng muộn**: ai chưa nhận phòng sau `NO_SHOW_DAYS` (14) ngày từ đầu kỳ thì mất giường, mặc định không được hoàn tiền, và không có
  cách xin thêm ngày. Sinh viên ốm, đi thực tập, về quê có việc đều mất chỗ.
- **Đợt 2**: đợt đăng ký phải đóng trước ngày bắt đầu kỳ. Giường trống do không đến nhận, hủy đơn hoặc rời giữa kỳ bỏ không tới hết kỳ.

Đây là module 7, đợt 2 của kế hoạch ráp với bản draft (`LateCheckInService`, `Round2Service`).

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Sinh viên xin nhận phòng muộn trên app hoặc web, hoặc cán bộ ghi hộ; quản lý duyệt tới một ngày; giường được giữ tới ngày đó.
- Quản lý mở thêm một đợt đăng ký cho kỳ, kể cả khi kỳ đang diễn ra; tiền phòng tính từ ngày vào ở của đợt.

**Ngoài phạm vi**: danh sách chờ và mời chọn giường như bản draft (mình không bán vượt suất nên danh sách đó gần như trống); đợt 3 trở đi; tự
gửi tin khi mở đợt 2 (quản lý dùng Bảng tin); minh chứng kèm đơn xin muộn; sinh viên rút hoặc sửa đơn xin muộn; giảm tiền phòng vì đến muộn.

**Không được**: đổi cách tính tiền của người đăng ký đợt 1; hoàn nhiều hơn số đã trả; bán vượt suất; app 1.3.0 hỏng hoặc hiện sai số tiền.

## 3. Cách làm

| Hướng cho vòng 2 | Kết luận |
|---|---|
| **1. Đợt đăng ký thứ hai** | **Chọn** (chốt 23/12): lấp được giường trống, dùng lại luồng đăng ký, trả tiền, xếp phòng |
| 2. Danh sách chờ | Không: phải làm mới nhiều hơn |
| 3. Bỏ vòng 2 | Không: giường trống giữa kỳ vẫn bỏ không |

Tiền phòng đợt 2, chốt 23/12: **theo ngày vào ở của đợt**. Hai cách bị loại: theo ngày đăng ký (mỗi người một số, trả cả ngày chờ xếp), thu
trọn kỳ (không công bằng).

Mục có dấu (*) là quyết định của người viết, chưa hỏi riêng.

## 4. Nghiệp vụ: đăng ký đợt 2

### 4.1 Đặt lịch

1. Quản lý đặt ba mốc cho một kỳ: **mở**, **đóng**, **ngày vào ở**. Đặt được khi kỳ đang `OPEN` hoặc `ACTIVE`. Mỗi kỳ một đợt 2.
2. Thứ tự: đóng đợt 1 ≤ mở < đóng ≤ 00:00 ngày vào ở; ngày bắt đầu kỳ ≤ ngày vào ở < ngày kết thúc kỳ. Giờ đóng phải ở tương lai.
3. Các mốc cũ của kỳ `ACTIVE` vẫn khóa như hiện nay. Sửa mốc cũ của kỳ `OPEN` mà làm sai thứ tự với đợt 2 thì bị chặn.
4. Khi đã có đơn đợt 2 (bất kể trạng thái): không đổi ngày vào ở và ngày mở, không bỏ đợt; vẫn đổi được giờ đóng.(*)

### 4.2 Đăng ký

1. Điều kiện như đợt 1 (BR-DK): đang học, đủ điểm uy tín, không có quyết định rời ký túc xá, còn suất. Nhóm bạn cùng phòng dùng được.
2. **Chưa có chỗ trong kỳ**: không có đơn đang chờ và không có lượt ở đang giữ giường. Đơn cũ `ALLOCATED` mà lượt ở đã kết thúc (không đến,
   hủy, trả phòng) hiện vẫn chặn đăng ký lại; lúc tạo đơn đợt 2, đơn cũ đó chuyển `CANCELLED`, lý do "Đăng ký lại ở đợt 2". Hóa đơn và tiền
   hoàn của đơn cũ giữ nguyên.(*)
3. **Trùng với kỳ sau**: đợt 2 của kỳ này có thể mở cùng lúc gia hạn kỳ sau. Trang đăng ký chỉ hiện một kỳ, nên chọn theo từng sinh viên:(*)
   - Kỳ đang diễn ra, nếu đợt 2 đang mở và sinh viên chưa có chỗ, hoặc sinh viên có đơn đợt 2 đang chờ trả tiền hay chờ xếp phòng.
   - Còn lại: kỳ `OPEN` sớm nhất, như hiện nay.
4. **Giá** = giá kỳ × số ngày từ ngày vào ở tới cuối kỳ ÷ số ngày của kỳ, làm tròn xuống nghìn đồng (cùng công thức hoàn tiền). Mọi chỗ sinh viên
   thấy giá đều là số này. Ví dụ kỳ 120 ngày, 6.000.000đ, còn 90 ngày: 4.500.000đ.
5. Xếp phòng như cũ: chạy theo cụm hoặc xếp tay.

### 4.3 Sau khi có giường

1. **Nhận phòng** từ `CHECKIN_EARLY_DAYS` ngày trước ngày vào ở.
2. **Hạn nhận phòng** = ngày vào ở + `NO_SHOW_DAYS`. Người đợt 1 vẫn tính từ ngày bắt đầu kỳ.
3. **Xếp phòng trễ**: nếu lúc xếp đã qua ngày vào ở (hoặc ngày bắt đầu kỳ với đơn đợt 1), hạn là ngày xếp + `NO_SHOW_DAYS`. Thiếu quy tắc này,
   người được xếp ngày thứ 20 mất giường ngay hôm sau. Quy tắc này sửa luôn lỗi đang có ở đợt 1.(*)
4. **Tiền**: hoàn khi trả phòng sớm và chênh lệch khi đổi phòng tính từ ngày muộn hơn giữa ngày rời (đổi) và ngày vào ở. Không đến nhận hoặc bị
   buộc rời trước khi vào ở: tỷ lệ hoàn tính trên giá đợt 2. Tiền ở quá hạn vẫn theo đơn giá ngày của cả kỳ.
5. Gia hạn kỳ sau như mọi người đang ở.

## 5. Nghiệp vụ: nhận phòng muộn

1. **Ai xin**: sinh viên có giường chưa nhận, còn trong hạn nhận phòng. Gia hạn cùng giường thì không cần (hệ thống tự chuyển kỳ).
2. **Nội dung**: lý do (10–500 ký tự) và ngày dự kiến đến. Ngày đến phải sau hạn hiện tại, không quá `LATE_CHECKIN_MAX_DAYS` ngày sau hạn (cài
   đặt mới, mặc định 14, từ 1 tới 60) và trước ngày kết thúc kỳ.
3. **Mỗi kỳ một lần**, bất kể kết quả và ai ghi. Cán bộ ghi hộ tại Lễ tân; đơn vẫn chờ quản lý duyệt.
4. **Duyệt**: chỉ quản lý. Duyệt với ngày sinh viên xin, hoặc sửa trong giới hạn ở mục 2. Từ chối phải có lý do. Quyết định là cuối cùng.
5. **Đang chờ duyệt thì chưa mất giường**, tới hết ngày sinh viên xin. Nếu không, đơn nộp ngày cuối sẽ vô nghĩa vì quản lý chưa kịp xem. Từ chối sau
   hạn thì giường được trả ở lượt chạy tác vụ kế tiếp.(*)
6. **Duyệt rồi** thì hạn nhận phòng là ngày được duyệt. Đổi giường trong lúc chờ vẫn giữ hạn này. Quá ngày mà chưa đến: xử lý không đến nhận
   như cũ. Tiền phòng không giảm.
7. **Báo tin**: sinh viên nhận thông báo trong app và đẩy khi có quyết định. Thư nhắc trước hạn 3 ngày tính theo hạn mới.
8. Đơn chờ của người đã nhận phòng, mất giường hoặc hủy chỗ tự biến khỏi danh sách cần duyệt.

| Vai trò | Quyền |
|---|---|
| `DORM_MANAGER` | Đặt đợt 2; duyệt, từ chối; và mọi việc của cán bộ |
| `DORM_STAFF` | Xem đợt 2, xem danh sách, ghi hộ đơn xin muộn |
| `STUDENT` | Đăng ký đợt 2; xin nhận phòng muộn cho mình |

## 6. Kỹ thuật

### 6.1 Dữ liệu (`V34__second_round_late_checkin.sql`)

- `academic_terms`: `round2_open_at`, `round2_close_at`, `round2_move_in_on`; cùng null hoặc cùng có.
- `room_applications.move_in_on`: ngày vào ở, null là đợt 1. Lượt ở lấy ngày này qua `application_id`.
- `bookings.hold_until`: hạn nhận phòng riêng (xếp trễ hoặc đã duyệt muộn), null là tính theo quy tắc. Đổi giường chép sang lượt mới.
- `late_checkin_requests`: `student_id`, `term_id` (duy nhất theo cặp), `reason`, `requested_on`, `status` (`PENDING`, `APPROVED`, `REJECTED`),
  `approved_on`, `decision_note`, `created_by`, `created_at`, `decided_by`, `decided_at`.

### 6.2 Backend

- **Một chỗ tính hạn**: một biểu thức SQL dùng chung trong `StayService` cho `NoShowJob`, danh sách sắp no-show, bảng việc cần làm và lượt ở của
  sinh viên. Một chỗ tính ngày vào ở, dùng cho nhận phòng, hoàn tiền, chênh lệch.
- `RegistrationService`: kỳ theo mục 4.2.3; `phase` trả `REGISTRATION` trong đợt 2; giá theo ngày vào ở. `InvoiceService.createForApplication` nhận số
  tiền đã tính, dòng hóa đơn ghi "từ dd/MM/yyyy".
- Đơn giữ `move_in_on` chụp lúc đăng ký. Tạo đơn và sửa đợt 2 khóa cùng dòng kỳ, nên không có đơn lọt vào giữa lúc đổi ngày vào ở.
- `LateCheckInService` trong package `operations`. Khóa lượt ở trước, rồi đơn, để duyệt và tác vụ no-show không đè nhau.
- Kiểm toán: `TERM_ROUND2_SET`, `TERM_ROUND2_CLEAR`, `LATE_CHECKIN_REQUEST`, `LATE_CHECKIN_DECIDE`.

### 6.3 API

- `PUT`, `DELETE /api/v1/admin/terms/{id}/round2`. `TermView` thêm ba trường.
- `GET /api/v1/admin/late-checkins?status`; `POST /api/v1/admin/late-checkins` (ghi hộ, theo lượt ở); `POST …/{id}/approve` (`until`); `POST …/{id}/reject` (`note`).
- `POST /api/v1/me/late-checkin` (`bookingId`, `reason`, `requestedOn`). `StayView` thêm `moveInOn`, `checkInDeadline`, và đơn xin muộn kèm giới hạn ngày.
- `RegistrationView` thêm `moveInOn` (null là đợt 1).

### 6.4 Giao diện

- **Web, Kỳ học**: chi tiết kỳ có khối "Đăng ký đợt 2" (ba mốc, nút đặt, sửa, bỏ). Khi nhập ngày vào ở, hiện ngay giá từng loại phòng.
- **Web, Lễ tân**: tab "Nhận phòng muộn" (đơn chờ trước, rồi đơn đã quyết định); nút "Ghi đơn xin muộn" ở tab Sắp no-show. "Việc cần làm" ở trang chủ có
  dòng đơn chờ duyệt.
- **Web và app sinh viên**: trang đăng ký ghi "Đợt 2, vào ở từ dd/MM/yyyy, giá tính cho số ngày còn lại". Trang phòng của tôi ghi hạn nhận phòng, nút
  "Xin nhận phòng muộn", rồi trạng thái đơn.
- **App 1.3.0** không cần cập nhật để đăng ký đợt 2: máy chủ trả đúng giá và trạng thái đang mở. Xin nhận phòng muộn thì cần bản app mới hoặc dùng web.

### 6.5 Demo, tài liệu

- Demo: một kỳ có đợt 2. Đơn xin muộn làm trực tiếp lúc demo, không cài sẵn: đơn chờ duyệt sẽ giữ giường và làm sai bước “bốn người không đến nhận phòng”
  của kịch bản đang có.
- `quy-tac.md`: BR-KY-04, BR-DK, BR-NP-01, BR-NP-02, mục hoàn tiền; quy tắc mới cho đợt 2 và nhận phòng muộn. Nhãn kiểm toán, nhãn cài đặt.

## 7. Kiểm thử

- **Đợt 2**: thứ tự mốc và quyền; đặt khi kỳ `ACTIVE`; khóa ngày vào ở khi đã có đơn; đăng ký ngoài giờ bị chặn; người mất giường đăng ký lại được,
  người đang có giường thì không; trang đăng ký chọn đúng kỳ khi trùng gia hạn kỳ sau; hai người giành suất cuối.
- **Tiền**: giá 4.500.000đ như ví dụ; hóa đơn, trang đăng ký và đơn cùng một số; trả phòng trước và sau ngày vào ở; không đến nhận với tỷ lệ 100% hoàn
  đúng số đã trả; đổi phòng trước ngày vào ở; người đợt 1 không đổi một đồng.
- **Hạn nhận phòng**: đợt 1, đợt 2, xếp trễ; ngày cuối còn nhận được, ngày sau mất giường; nhắc đúng ngày.
- **Nhận phòng muộn**: giới hạn ngày; một lần mỗi kỳ; chờ duyệt giữ giường tới ngày xin; từ chối sau hạn; duyệt cùng lúc với tác vụ no-show; đổi giường
  giữ hạn; quyền từng vai trò; sinh viên không xin được cho lượt ở của người khác.
- Test web và app cho các màn ở 6.4; chạy thử bằng tay trên trình duyệt và app 1.3.0 với máy chủ mới.
