# Lát 3 — Đăng ký theo loại phòng: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), các mục 6.1–6.6, 6.8, 8 và 12 (lát 3)
- Các lát trước: [lát 1](2026-12-09-lat-1-khong-gian-ky-hoc.md), [lát 2](2026-12-09-lat-2-sinh-vien-otp.md), cả hai đã merge
- Trạng thái: BA đã duyệt (2026-12-09), bàn giao để code

## 1. Mục đích

Sinh viên đăng ký ở KTX cho một kỳ, theo một trong hai cách:
- **Gia hạn:** giữ lại đúng giường đang ở.
- **Đăng ký mới:** chọn một loại phòng và giữ một suất. Có thể kèm nhóm bạn cùng phòng.

Hệ thống phải không bao giờ **bán vượt** số suất, kể cả khi rất nhiều người bấm cùng lúc.

Lát này dừng ở trạng thái **giữ chỗ chờ thanh toán**:
- Hóa đơn và thanh toán làm ở lát 4.
- Tự động chuyển đơn quá hạn sang `EXPIRED` làm ở lát 5.
- Xếp vào giường cụ thể cho đơn mới làm ở lát 6.

**Xong khi**:
- Trên giao diện, sinh viên xem được các loại phòng cùng giá và số suất còn lại cho giới tính của mình, rồi giữ chỗ.
- Sinh viên tạo nhóm hoặc vào nhóm bằng mã, và hủy được đơn.
- Sinh viên đang ở kỳ trước gia hạn được đúng giường cũ.
- Quản lý xem được danh sách đơn và bảng suất.
- **Test 20 luồng cùng tranh 5 suất cho kết quả đúng 5 đơn thành công.**

## 2. Phạm vi

**Có:**
- Bảng `room_applications`, `roommate_groups` và `bookings`. Bảng `bookings` cần ngay từ lát này, vì gia hạn đọc booking của kỳ trước và việc tính suất đếm booking.
- Tính suất theo thời gian thực.
- Tạo đơn gia hạn và đơn mới, nhóm bạn, hủy đơn.
- Hàm nội bộ `markPaid` để lát 4 gọi (chưa có API hay nút bấm).
- Màn hình cho sinh viên và cho quản lý.
- Bổ sung điều kiện "đang được dùng" mà lát 1 và lát 2 đã chừa chỗ.

**Không:**
- Hóa đơn, mã QR, tiền cọc (lát 4).
- Tác vụ tự hết hạn và đồng hồ demo (lát 5).
- Xếp phòng (lát 6).
- Đổi phòng, check-in, no-show (lát 7).

## 3. Trạng thái

**Đơn `room_applications.status`:**

| Trạng thái | Nghĩa | Có chiếm suất? |
|---|---|---|
| `PENDING_PAYMENT` | Đã giữ chỗ, đang chờ trả tiền, còn trong hạn | Có, khi `hold_expires_at > now` |
| `PAID_WAITING_ALLOCATION` | Đơn mới đã trả tiền, chờ xếp phòng | Có |
| `ALLOCATED` | Đã có booking (gia hạn: ngay khi trả; đơn mới: sau khi xếp) | Có, qua booking |
| `LATE_PAYMENT_HOLD` | Trả tiền sau hạn khi đã hết suất (lát 4) | Không |
| `EXPIRED` | Quá hạn mà chưa trả | Không |
| `CANCELLED` | Sinh viên hoặc quản lý hủy | Không |

Các chuyển trạng thái trong lát này:
- Từ `PENDING_PAYMENT`:
  - sang `CANCELLED` khi sinh viên hoặc quản lý hủy;
  - sang `PAID_WAITING_ALLOCATION` qua `markPaid` nếu là đơn mới;
  - sang `ALLOCATED` qua `markPaid` nếu là đơn gia hạn, và tạo luôn booking `ASSIGNED` trên giường cũ.
- **Hết hạn theo kiểu lười:** đơn `PENDING_PAYMENT` có `hold_expires_at ≤ now` **không còn chiếm suất ngay lập tức**, dù trạng thái chưa đổi. Lát 5 chỉ việc đổi trạng thái cho gọn. Nhờ vậy suất được trả đúng giờ mà không phải chờ tác vụ nền.
- Khi sinh viên tạo đơn mới mà đang có một đơn `PENDING_PAYMENT` đã quá hạn, đơn cũ được chuyển sang `EXPIRED` ngay trong cùng transaction.

**Booking `bookings.status`:** `ASSIGNED`, `CHECKED_IN`, `CHECKED_OUT`, `TRANSFERRED`, `CANCELLED`, `NO_SHOW`. Lát này chỉ tạo `ASSIGNED`. Các trạng thái còn lại được khai báo sẵn cho lát 6 và 7.

## 4. Tính suất (thiết kế tổng thể mục 6.3)

```
Sức chứa(kỳ, loại, giới tính) = số giường ACTIVE, thuộc phòng ACTIVE, thuộc tòa active, đúng loại và giới tính
Đã dùng = booking ASSIGNED/CHECKED_IN của kỳ đó trên các giường trên
        + đơn PENDING_PAYMENT còn hạn + đơn PAID_WAITING_ALLOCATION (cùng kỳ, loại, giới tính)
Còn lại = max(0, Sức chứa − Đã dùng)
```

- Giới tính của đơn lấy theo giới tính của sinh viên.
- Một đơn gia hạn đã có booking thì chỉ được đếm một lần, qua booking.
- **Chống bán vượt:**
  - Khi tạo đơn: `pg_advisory_xact_lock(term_id, room_type_id * 2 + gender_ordinal)`, đếm lại "Còn lại" ngay trong khóa, rồi mới insert.
  - Đơn gia hạn lấy cùng khóa đó, vì nó cũng làm giảm suất của nhóm loại phòng và giới tính.
- **Chốt chặn cuối ở cơ sở dữ liệu:**
  - `UNIQUE (student_id, term_id) WHERE status IN (PENDING_PAYMENT, PAID_WAITING_ALLOCATION, ALLOCATED, LATE_PAYMENT_HOLD)`.
  - `UNIQUE (renewal_bed_space_id, term_id) WHERE status IN (PENDING_PAYMENT, PAID_WAITING_ALLOCATION, ALLOCATED)`.
  - `UNIQUE (bed_space_id, term_id) WHERE status IN (ASSIGNED, CHECKED_IN)` trên `bookings`.
  - Vi phạm các ràng buộc này phải trả 409 có mã lỗi rõ ràng, không được ra 500.

## 5. Điều kiện chung khi tạo đơn

Trả 422 với mã lỗi tương ứng nếu một điều kiện không thỏa:

| Điều kiện | Mã lỗi |
|---|---|
| Sinh viên có `academic_status = ACTIVE` (kiểm tra qua `AcademicSystemPort`) | `NOT_ELIGIBLE` |
| Kỳ đang ở trạng thái `OPEN` | `TERM_NOT_OPEN` |
| Đang trong đúng đợt: gia hạn trong `[renewal_open_at, renewal_close_at)`, đăng ký mới trong `[registration_open_at, registration_close_at)`, giờ lấy từ `Clock` | `OUTSIDE_WINDOW` |
| Chưa có đơn đang hoạt động trong kỳ | 409 `ALREADY_APPLIED` |
| Loại phòng đang active và có giá trong kỳ | `ROOM_TYPE_UNAVAILABLE` |

- Hạn giữ chỗ: `hold_expires_at = now + HOLD_HOURS`. `HOLD_HOURS` là mục cấu hình đã có từ lát 1.
- **[Đề xuất]** Không bắt làm khảo sát trước khi đăng ký. Sinh viên chưa làm thì nhận điểm trung tính khi ghép phòng. Giao diện có nhắc làm khảo sát.

## 6. Gia hạn (`type = RENEWAL`)

- **Ai được gia hạn:** sinh viên đang có booking `ASSIGNED` hoặc `CHECKED_IN` ở **kỳ liền trước**. Kỳ liền trước dùng hàm `TermService.previousTerm` đã có.
- **Gia hạn vào đâu:** đúng giường của booking đó. Giường cũ phải đáp ứng đủ các điều kiện sau:
  - giường đang `ACTIVE`, phòng đang `ACTIVE`, tòa đang active;
  - giới tính của phòng trùng giới tính sinh viên;
  - loại phòng hiện tại của phòng có giá trong kỳ mới;
  - giường chưa bị đơn gia hạn khác hoặc booking khác giữ trong kỳ mới.

  Nếu không đủ, hệ thống báo 422 `RENEWAL_BED_UNAVAILABLE` kèm lý do. **[Đề xuất]** Sinh viên khi đó được tạo **đơn mới cùng loại phòng ngay trong đợt gia hạn**, để không mất lượt ưu tiên vì một lý do không phải lỗi của mình.
- Đơn gia hạn lưu `renewal_bed_space_id` và `room_type_id` là loại phòng hiện tại của giường. Đơn gia hạn không có nhóm.
- **`markPaid` với đơn gia hạn:**
  - tạo booking `ASSIGNED` với `bed_space_id` là giường cũ và `previous_booking_id` là booking kỳ trước;
  - chuyển đơn sang `ALLOCATED`.
- **Kỳ Summer: [BA chốt] không.** Sinh viên ở Spring, nghỉ Summer thì không được gia hạn giữ giường sang Fall.
  - Gia hạn chỉ tính từ kỳ liền trước. Sinh viên nghỉ Summer thì sang Fall đăng ký mới.

## 7. Đăng ký mới & nhóm bạn

**Tạo đơn mới:** `POST /me/applications` với body:

```
{ type: "NEW", roomTypeId, group?: { create: true } | { code: "ABC123" } }
```

**Nhóm bạn (`roommate_groups`):**
- **Cấu trúc:** mỗi nhóm có `code` (6 ký tự `A–Z 2–9`, bỏ các ký tự dễ nhầm như `0 O 1 I`), `term_id`, `room_type_id`, `gender`, `leader_student_id`.
- **Tạo nhóm:** khi tạo đơn mới với `group.create`. Nhóm lấy kỳ, loại phòng và giới tính của đơn, người tạo làm trưởng nhóm.
- **Vào nhóm:** khi tạo đơn mới với `group.code`. Nhóm phải cùng kỳ, cùng loại phòng và cùng giới tính với đơn, nếu không thì 422 `GROUP_MISMATCH`. Số thành viên tính cả người mới phải không vượt quá sức chứa của loại phòng, nếu không thì 409 `GROUP_FULL`.
  - Thành viên được tính là các đơn đang hoạt động có `group_id` trỏ tới nhóm.
  - Khóa dòng nhóm bằng `SELECT … FOR UPDATE` để hai người không cùng lấy được chỗ cuối.
  - Mã không tồn tại thì 404 `GROUP_NOT_FOUND`. Có giới hạn số lần thử, để không ai dò được mã: dùng chung cơ chế giới hạn của OTP, tối đa 10 lần sai mỗi giờ cho một sinh viên.
- **Vào nhóm sau khi đã có đơn:** `POST /me/applications/{id}/group` để tạo hoặc vào nhóm, `DELETE` để rời nhóm. Chỉ làm được khi đơn còn `PENDING_PAYMENT` hoặc `PAID_WAITING_ALLOCATION`.
- **Khi đơn bị hủy hoặc hết hạn:** thành viên đó rời nhóm. Nếu người rời là trưởng nhóm thì quyền trưởng nhóm chuyển cho thành viên vào sớm nhất. Nhóm không còn ai thì bị xóa.
- **Ai xem được gì:** sinh viên trong nhóm xem được mã nhóm và **họ tên, MSSV** của các thành viên cùng trạng thái thanh toán của từng người. Người ngoài nhóm không xem được gì.
- Nhóm chỉ là **mong muốn ở cùng phòng**. Lát 6 xếp phòng mới cố đáp ứng mong muốn này.

## 8. Hủy đơn

**Sinh viên** hủy đơn của mình khi đơn còn `PENDING_PAYMENT`:
- đơn chuyển sang `CANCELLED` và trả suất ngay;
- sinh viên rời nhóm.

Sau khi đã trả tiền thì không tự hủy được nữa. Quy tắc hoàn tiền là câu hỏi mở cho lát 7.

**Quản lý** (`DORM_MANAGER`) hủy được đơn `PENDING_PAYMENT` hoặc `PAID_WAITING_ALLOCATION`, kèm **lý do bắt buộc**. Đơn đã trả tiền mà bị hủy thì hiện cảnh báo: "cần hoàn tiền thủ công".

## 9. Bổ sung điều kiện "đang được dùng" (lát 1 và lát 2 đã chừa chỗ)

Các chặn dưới đây đều trả 409 `IN_USE`:
- Không xóa được giường hoặc phòng có booking, dù ở trạng thái nào. Không giảm được sức chứa khi giường bị bớt có booking hay đơn gia hạn.
- Không đổi giới tính được với phòng có booking `ASSIGNED` hoặc `CHECKED_IN` thuộc kỳ ở trạng thái `OPEN` hoặc `ACTIVE`.
- Không xóa được sinh viên đã có đơn hoặc booking.
- Không xóa được kỳ đã có đơn; xóa kỳ vốn chỉ làm được khi kỳ còn `DRAFT`, nên chỗ này được chặn thêm cho chắc.
- Không đổi loại phòng của phòng có booking `ASSIGNED` hoặc `CHECKED_IN` trong kỳ `OPEN` hoặc `ACTIVE`.

## 10. API

Tiền tố `/api/v1`.

| Method | Đường dẫn | Ai gọi | Ghi chú |
|---|---|---|---|
| GET | `/me/registration` | STUDENT | Trả về: kỳ đang mở, đợt hiện tại, quyền gia hạn (kèm giường cũ và lý do nếu không gia hạn được), danh sách loại phòng gồm giá, sức chứa, **suất còn lại cho giới tính của mình** và có điều hòa không, cùng đơn hiện tại nếu có |
| POST | `/me/applications` | STUDENT | `{ type: RENEWAL }` hoặc `{ type: NEW, roomTypeId, group? }` |
| GET | `/me/applications` | STUDENT | Các đơn của mình, gồm cả kỳ cũ |
| POST | `/me/applications/{id}/cancel` | STUDENT | |
| POST/DELETE | `/me/applications/{id}/group` | STUDENT | |
| GET | `/admin/terms/{id}/applications?status=&type=&roomTypeId=&gender=&q=&page=` | nhân viên | |
| POST | `/admin/applications/{id}/cancel` | DORM_MANAGER | `{ reason }` |
| GET | `/admin/terms/{id}/quota` | nhân viên | Bảng loại phòng × giới tính: sức chứa, booking, đang giữ, đã trả chờ xếp, còn lại |

Mọi endpoint `/me/**` chỉ thao tác trên đơn của chính sinh viên. Đơn của người khác trả **404**, không trả 403, để không lộ việc đơn đó có tồn tại.

## 11. Giao diện

**Sinh viên, trang "Đăng ký phòng":**
- Đầu trang hiện thẻ kỳ và đợt hiện tại, kèm đồng hồ đếm tới lúc đợt đóng.
- **Trong đợt gia hạn:**
  - Nếu được gia hạn: thẻ "Giữ giường hiện tại `DOM_A-101 / B2`" với nút Gia hạn.
  - Nếu giường cũ không gia hạn được: hiện lý do kèm nút "Đăng ký loại phòng khác".
- **Danh sách loại phòng** dạng thẻ, mỗi thẻ có giá, số giường, điều hòa và "còn N suất". Hết suất thì thẻ mờ đi.
- **Bấm "Giữ chỗ":** mở hộp thoại cho chọn nhóm:
  - không nhóm;
  - tạo nhóm, rồi hiện mã kèm nút sao chép;
  - nhập mã nhóm.
- **Khi đã có đơn:**
  - thẻ trạng thái, có đếm ngược hạn giữ chỗ;
  - dòng chữ "Thanh toán sẽ mở ở bước tiếp theo", vì lát 4 mới có thanh toán;
  - danh sách thành viên nhóm;
  - nút Hủy.
- **Ngoài đợt đăng ký:** hiện ngày mở đợt tiếp theo.

**Nhân viên:**
- Trong trang chi tiết kỳ, thêm tab **"Đơn đăng ký"**: bảng có lọc, mở được chi tiết đơn, và nút Hủy kèm lý do cho quản lý.
- Thêm tab **"Suất"**: bảng loại phòng × giới tính, tự làm mới mỗi 10 giây.

## 12. Dữ liệu mẫu (profile `demo`)

- Kỳ `FALL_2026` chuyển sang `ACTIVE`, có khoảng 30 booking `CHECKED_IN` cho sinh viên mẫu.
- Kỳ `SPRING_2027` chuyển sang `OPEN`. Các mốc ngày tính theo ngày chạy migration, để **đợt gia hạn đang mở** ngay khi chạy demo.
- Dùng kỳ `FALL_2026` đang `ACTIVE` để chạy demo phần gia hạn. Muốn thử đăng ký mới thì quản lý sửa mốc ngày, hoặc tua đồng hồ ở lát 5.
- Ghi chú rõ đây là **dữ liệu giả lập**.

## 13. Test bắt buộc (tích hợp, PostgreSQL thật)

1. **Tranh suất:** loại phòng có đúng 5 suất cho nam. 20 luồng, mỗi luồng là một sinh viên nam khác nhau, cùng gửi tạo đơn. Kết quả phải là đúng 5 đơn `PENDING_PAYMENT` và 15 lỗi 409 `QUOTA_EXHAUSTED`. Suất còn lại bằng 0.
2. **Một sinh viên gửi nhiều lần:** cùng một sinh viên gửi 5 yêu cầu song song, chỉ 1 đơn được tạo. Các yêu cầu còn lại nhận 409 `ALREADY_APPLIED`, không có yêu cầu nào ra 500.
3. **Giới tính:** suất của nam và suất của nữ tính riêng. Hết suất nam thì sinh viên nữ vẫn giữ chỗ được.
4. **Hết hạn lười:** đơn quá `hold_expires_at` (tua bằng clock giả) không còn chiếm suất. Cùng sinh viên đó tạo đơn mới thì đơn cũ chuyển sang `EXPIRED`.
5. **Đợt và điều kiện:** gọi ngoài đợt thì `OUTSIDE_WINDOW`. Kỳ chưa `OPEN` thì `TERM_NOT_OPEN`. Sinh viên `RESERVED` thì `NOT_ELIGIBLE`. Loại phòng chưa có giá thì `ROOM_TYPE_UNAVAILABLE`.
6. **Gia hạn trót lọt:** đơn gia hạn giữ đúng giường cũ. `markPaid` tạo booking `ASSIGNED` trên giường đó, có `previous_booking_id`. Suất trong cùng nhóm loại phòng và giới tính giảm đúng 1, không bị đếm 2 lần.
7. **Gia hạn bị chặn:** giường cũ đang `MAINTENANCE` thì 422 `RENEWAL_BED_UNAVAILABLE` kèm lý do, và sinh viên vẫn tạo được đơn mới cùng loại phòng trong đợt gia hạn. Sinh viên không có booking ở kỳ trước thì không gia hạn được.
8. **Đơn mới sau khi trả tiền:** `markPaid` chuyển đơn sang `PAID_WAITING_ALLOCATION`, và đơn vẫn chiếm suất.
9. **Nhóm:**
   - tạo nhóm rồi vào bằng mã thì thành công;
   - nhóm khác loại phòng hoặc khác giới tính thì 422 `GROUP_MISMATCH`;
   - nhóm vượt sức chứa thì 409 `GROUP_FULL`; có cả trường hợp 2 người tranh chỗ cuối cùng một lúc;
   - trưởng nhóm hủy đơn thì quyền trưởng nhóm chuyển cho người khác;
   - người cuối rời nhóm thì nhóm bị xóa.
10. **Hủy đơn:** sinh viên hủy đơn `PENDING_PAYMENT` thì suất được trả lại. Sinh viên tự hủy đơn đã trả tiền thì 422. Quản lý hủy mà không có lý do thì 400.
11. **Đang được dùng:** xóa phòng có booking, đổi giới tính phòng đang có người ở trong kỳ `OPEN`, xóa sinh viên có đơn: cả ba trả 409 `IN_USE`.
12. **Phân quyền và quyền riêng tư:**
    - sinh viên A gọi hủy đơn của B thì 404;
    - người ngoài nhóm không xem được thành viên nhóm;
    - `DORM_STAFF` hủy đơn thì 403.
13. **Bảng suất của quản lý** khớp với số suất còn lại mà sinh viên thấy, sau mỗi thao tác trong các test trên.

## 14. Quyết định senior (BA kiểm tra)

1. Đơn quá hạn thôi chiếm suất ngay khi qua hạn, không chờ tác vụ nền.
2. Giường cũ không gia hạn được thì sinh viên được đăng ký mới ngay trong đợt gia hạn.
3. Không bắt làm khảo sát trước khi đăng ký.
4. Nhóm chỉ là mong muốn ở cùng phòng. Thành viên nhóm thấy họ tên và MSSV của nhau.
5. Sinh viên chỉ tự hủy được đơn khi chưa trả tiền.
6. Gọi tới đơn của người khác thì trả 404, không trả 403.
7. Mã nhóm có 6 ký tự, bỏ các ký tự dễ nhầm, và có giới hạn số lần nhập sai.
