# Module đổi phòng (sinh viên xin chuyển phòng, hoán đổi giường) — thiết kế

Ngày 22/12/2026. Nhánh `claude/doi-phong`.

## 1. Mục đích

Hiện chỉ quản lý chủ động đổi phòng cho sinh viên (`StayService.transfer`, nút "Đổi phòng" ở tab Đang ở).
Sinh viên muốn đổi thì phải đi nói miệng. Module này cho sinh viên **tự gửi đơn** ngay trong kỳ đang ở:
xin chuyển sang giường khác, hoặc rủ một bạn để **hoán đổi giường** với nhau. Quản lý duyệt trên một trang chung.
Đây là module 2 của đợt 1 trong kế hoạch ráp với bản draft (`tisou47/CampusStay-FPT-draft`,
`RoomChangeService`, `SwapService`); bản draft chỉ làm đổi cho **kỳ sau**, ở đây làm cho **kỳ đang ở**.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Sinh viên đang ở gửi đơn chuyển phòng (lý do, loại phòng mong muốn nếu có), hủy khi chưa duyệt.
- Sinh viên gửi lời mời hoán đổi cho một bạn (theo MSSV); bạn đó đồng ý hoặc từ chối; lời mời tự hết hạn.
- Quản lý xem mọi đơn, duyệt đơn chuyển phòng bằng cách chọn giường, duyệt hoặc từ chối đơn hoán đổi.
- Duyệt xong thì giường đổi thật: dùng đúng luồng đổi phòng đã có (chênh lệch giá, mã cửa, biên bản).

**Ngoài phạm vi**: đổi cho kỳ sau; hoán đổi giữa hai phòng khác giá; hoán đổi ba người trở lên; sinh viên tự chọn giường;
danh mục lý do cố định; cán bộ KTX (`DORM_STAFF`) duyệt; xuất báo cáo; số liệu trên dashboard.

**Không được**: sinh viên bị kẹt giữa hai giường (một nửa hoán đổi chạy, nửa kia không); hoán đổi làm phát sinh tiền;
một sinh viên có hai đơn đang chờ cùng lúc; đơn duyệt dựa trên điều kiện đã cũ (ví dụ bạn kia đã trả phòng).

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| Thời điểm: **đổi ngay trong kỳ** | Dùng lại `StayService.transfer` | **Chọn** (Leader chọn 22/12) |
| Thời điểm: đổi cho kỳ sau (như draft) | Gắn vào khung ở tiếp kỳ sau và xếp phòng | Không làm: đụng luồng xếp phòng đang chạy tốt |
| Hoán đổi: **chỉ cùng giá** | Không có tiền thu/hoàn | **Chọn** (Leader chọn 22/12) |
| Hoán đổi: cho cả khác giá | Hai khoản tiền ngược chiều mỗi lần duyệt | Không làm |
| Đã gia hạn kỳ sau: **chặn đổi phòng** | Gia hạn gắn với giường và lượt ở hiện tại (`RolloverJob` đòi đúng giường); đổi giường thì cuối kỳ bị tính ở quá hạn | **Chọn** (Leader chọn 22/12) |
| Đã gia hạn kỳ sau: chuyển cả gia hạn sang giường mới | Phải đổi chéo booking kỳ sau, hai chỉ mục duy nhất, giá kỳ sau có thể khác | Không làm: nhiều việc, dễ sai |
| Giá khi duyệt chuyển phòng: **không đắt hơn loại đã xin** | Sinh viên thấy tiền chênh ước tính lúc gửi | **Chọn** (Leader chọn 22/12) |
| Giá khi duyệt chuyển phòng: quản lý toàn quyền | Sinh viên nhận hóa đơn chưa từng đồng ý | Không làm |
| Dữ liệu: **một loại đơn chung** | Một bảng, một trang duyệt, cột `kind` = `MOVE` / `SWAP` | **Chọn** (Leader chọn 22/12) |
| Dữ liệu: hai loại đơn riêng (như draft) | Hai bảng, hai trang, hai màn app | Không làm: gấp đôi giao diện, nghiệp vụ không hơn |

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `STUDENT` | Có lượt ở `CHECKED_IN` trong kỳ `OPEN` hoặc `ACTIVE`: gửi đơn chuyển phòng hoặc lời mời hoán đổi; hủy đơn mình gửi khi chưa duyệt; trả lời lời mời gửi tới mình; rút đồng ý (hủy) đơn hoán đổi mình đã đồng ý khi chưa duyệt. Xem mọi đơn mình gửi hoặc được mời, kể cả đơn cũ đã đóng |
| `DORM_MANAGER` | Xem mọi đơn; duyệt / từ chối đơn đang chờ duyệt (`PENDING`). Cùng quyền với nút đổi phòng hiện có (`hasRole('DORM_MANAGER')`) |
| Vai trò khác | Không vào được |

Sinh viên `OVERSTAY` không gửi được: kỳ đã kết thúc và `transfer` cũng chặn (`TERM_NOT_OPEN`).

### 4.2 Trạng thái

```
MOVE:  PENDING ──► APPROVED | REJECTED | CANCELLED
SWAP:  INVITED ──► PENDING (bạn được mời đồng ý) | DECLINED | EXPIRED | CANCELLED
       PENDING ──► APPROVED | REJECTED | CANCELLED
```

Nhãn: `INVITED` "Chờ người được mời đồng ý", `PENDING` "Chờ duyệt", `APPROVED` "Đã đổi", `REJECTED` "Bị từ chối",
`DECLINED` "Lời mời bị từ chối", `EXPIRED` "Hết hạn", `CANCELLED` "Đã hủy". "Đang mở" = `INVITED` hoặc `PENDING`.

### 4.3 Quy tắc

1. **Điều kiện gửi** (cả hai loại): người gửi có lượt ở `CHECKED_IN`, kỳ `OPEN`/`ACTIVE`; không có hóa đơn nợ quá hạn
   (cùng định nghĩa nợ của dashboard: `DEBT_INVOICE` và `due_at < now`) → nếu có: 409 `OVERDUE_INVOICE`
   "Hãy thanh toán hóa đơn quá hạn trước khi xin đổi phòng"; không đang có đơn mở nào (gửi hay đã đồng ý)
   → 409 `ALREADY_OPEN` "Bạn đang có một đơn đổi phòng chưa xong"; chưa gia hạn kỳ sau từ
   lượt ở này → 409 `RENEWED` "Bạn đã gia hạn kỳ sau với giường này nên không đổi phòng được". "Đã gia hạn" = có đơn
   `RENEWAL` với `renewal_from_booking_id` là lượt ở này, trạng thái `PENDING_PAYMENT`, `PAID_WAITING_ALLOCATION`
   hoặc `ALLOCATED`. Đơn gia hạn đã hủy, hết hạn hoặc trả trễ đã hoàn tiền (`LATE_PAYMENT_HOLD`, BR-DK-02) thì không chặn.
   Đơn gia hạn hết hạn mà tiền về sau khi sinh viên đã đổi giường thì không khôi phục, tiền đi đường hoàn trả.
2. **Đơn chuyển phòng**: lý do bắt buộc, tối đa 500 ký tự; loại phòng mong muốn không bắt buộc (một `room_type_id`
   đang hoạt động). Sinh viên không chọn giường. Hộp gửi đơn hiện tiền chênh ước tính của từng loại phòng (cùng phép
   tính `diff` của `transfer`, tính đến hôm nay) và ghi rõ: phải trả thêm thì có hóa đơn hạn 7 ngày khi được duyệt.
3. **Lời mời hoán đổi**: nhập MSSV của bạn kia và lý do (bắt buộc, ≤ 500). Bạn kia phải: khác người gửi; có lượt ở
   `CHECKED_IN` cùng kỳ; khác phòng; cùng giá phòng kỳ đó (cùng loại phòng, hoặc cả hai loại có giá trong
   `term_room_prices` và bằng nhau); chưa gia hạn kỳ sau. Phòng theo giới tính nên cùng phòng-khác-giới không xảy ra, nhưng vẫn kiểm.
   Sai bất kỳ điều nào → 422 `SWAP_NOT_ALLOWED` với **một** câu chung "Không gửi được lời mời hoán đổi cho MSSV này"
   (không lộ bạn kia có ở KTX hay không). Tối đa 5 lời mời trong 24 giờ → 429 `TOO_MANY_ATTEMPTS`. Hạn trả lời = lúc gửi + `ROOM_SWAP_INVITE_DAYS` ngày (mặc định 3, 1–14).
4. **Trả lời lời mời**: chỉ người được mời, khi `INVITED` và chưa hết hạn. Đồng ý → kiểm lại toàn bộ điều kiện ở mục 1
   cho **người được mời** và mục 3 cho cả cặp; qua thì `PENDING`. Một người được nhận nhiều lời mời; đồng ý một cái
   thì những cái khác đến lượt họ không đồng ý được nữa (vì quy tắc "một đơn mở"), vẫn từ chối được.
5. **Hủy**: người gửi hủy khi `INVITED`/`PENDING`; người được mời hủy (rút đồng ý) khi `PENDING`. Lý do không bắt buộc.
6. **Duyệt đơn chuyển phòng**: quản lý chọn giường từ đúng danh sách `transferTargets` (có cột chênh lệch giá),
   nhưng chỉ giường có `diff` **không lớn hơn** `diff` của loại phòng đã xin (đơn không ghi loại: không lớn hơn 0, tức
   không đắt hơn phòng hiện tại). Danh sách chỉ đưa các giường này; gửi giường khác → 422 `BED_TOO_EXPENSIVE`
   "Giường này đắt hơn mức sinh viên đã xin". Kiểm lại "đã gia hạn" (409 `RENEWED`). Quản lý
   có thể kèm biên bản nhận phòng như nút đổi phòng hiện có. Hệ thống gọi `StayService.transfer` với lý do
   `"Đơn DP-000001: <lý do sinh viên>"`, trong **cùng giao dịch** đặt đơn `APPROVED`. `transfer` lỗi thì đơn giữ
   `PENDING` và quản lý thấy lỗi của `transfer`.
7. **Duyệt đơn hoán đổi**: kiểm lại cả hai lượt ở vẫn `CHECKED_IN`, đúng giường lúc gửi, cùng giá, chưa gia hạn
   → sai thì 409 `REQUEST_STALE` "Lượt ở của một bên đã thay đổi, hãy từ chối đơn này". Qua thì gọi
   `StayService.swap` (mục 5.2) và đặt `APPROVED`, cùng giao dịch.
8. **Từ chối**: bắt buộc lý do (≤ 500), sinh viên đọc được.
9. **Tự đóng** (tác vụ `ROOM_CHANGE_EXPIRE`, `InstantJob`, chạy theo giờ nghiệp vụ nên tua giờ demo được):
   `INVITED` quá hạn → `EXPIRED`; đơn mở mà lượt ở của một bên không còn `CHECKED_IN` (trả phòng, quản lý đã đổi
   phòng bằng nút cũ...) → `CANCELLED` với ghi chú "Lượt ở đã thay đổi".
10. Mọi thao tác đổi trạng thái khóa dòng đơn trước (`SELECT … FOR UPDATE`); hai người bấm cùng lúc thì người sau
    nhận 409 `REQUEST_CLOSED` "Đơn này đã thay đổi, hãy tải lại".

11. **Biên bản giường mới**: sau khi duyệt, lượt ở mới nào chưa có biên bản nhận phòng thì có hạn tự khai mới =
    lúc duyệt + `CHECKIN_REPORT_HOURS` giờ (`bookings.checkin_report_due_at`). Từ đó luồng tự khai và
    `CheckInReportJob` hiện có lo phần còn lại. Hoán đổi: cả hai người. Chuyển phòng: khi quản lý không kèm biên bản.
    Không làm vậy thì lúc trả phòng không có mốc để tính hư hỏng (`InspectionService.baseline` rỗng).
    **Hạn chế đã biết**: tình trạng giường cũ lúc rời đi không được tự kiểm tra, như nút đổi phòng hiện nay.
    Nút đổi phòng cũ của quản lý giữ nguyên cách chạy.

Quy tắc 1 chỉ kiểm nợ quá hạn lúc gửi và lúc đồng ý, không kiểm lại lúc duyệt.
Sinh viên gia hạn trong lúc đơn đổi phòng đang mở vẫn được; khi đó đơn không duyệt được nữa và quản lý từ chối đơn.

### 4.4 Thông báo (gửi sau khi giao dịch xong, như `MaintenanceNotifier`)

| Khi | Gửi cho |
|---|---|
| Có lời mời hoán đổi | người được mời |
| Lời mời được đồng ý / bị từ chối / hết hạn | người gửi |
| Một bên hủy đơn hoán đổi `PENDING` | bên kia |
| Đơn được duyệt / bị từ chối | người gửi, và người được mời nếu là hoán đổi. Thông báo duyệt ghi phòng mới, tiền chênh nếu có, và nhắc khai biên bản nếu cần |
| Đơn tự hủy vì lượt ở thay đổi | các bên |

### 4.5 Kiểm toán

Gửi, đồng ý, từ chối lời mời, hủy, duyệt, từ chối đơn ghi `AuditService` với đích mới `AuditTarget.roomChange(id)`.
`transfer` và `swap` tự ghi `ROOM_TRANSFER` / `ROOM_SWAP` của chúng.

## 5. Kỹ thuật

### 5.1 Dữ liệu (`V29__room_change_requests.sql`)

`room_change_requests`: `id`, `code` (`DP-` + số đệm như phiếu sửa chữa, `lpad(id, greatest(6, len))`), `kind`
(`MOVE`/`SWAP`), `term_id`, `student_id`, `booking_id`, `bed_space_id` (giường lúc gửi), `partner_student_id`,
`partner_booking_id`, `partner_bed_space_id` (ba cột này chỉ có với `SWAP`), `wanted_room_type_id` (chỉ `MOVE`),
`reason`, `status`, `respond_by` (chỉ `SWAP`), `decided_by`, `decided_at`, `decision_note`, `new_booking_id`,
`partner_new_booking_id`, `created_at`, `updated_at`. CHECK ràng `kind` với các cột của nó.
Chặn hai đơn mở bằng chỉ mục duy nhất một phần `(student_id) WHERE status IN ('INVITED','PENDING')`; phía người được
mời kiểm trong code (khóa dòng sinh viên trước khi kiểm, như cách quota khóa).

### 5.2 Hoán đổi giường — `StayService.swap(long bookingA, long bookingB, String reason)`

Trong một giao dịch: khóa hai lượt ở theo thứ tự `id` tăng (tránh khóa chéo); kiểm cả hai `CHECKED_IN`, cùng kỳ,
kỳ `OPEN`/`ACTIVE`, khác phòng, cùng giá; đặt cả hai `TRANSFERRED`, `check_out_date = hôm nay` **trước**, rồi chèn
hai lượt ở mới `CHECKED_IN` chéo giường (`previous_booking_id`, `check_in_date = hôm nay`,
`checkin_report_due_at` mới theo quy tắc 11). Thứ tự này cần vì chỉ mục `ux_bookings_bed_term` chỉ tính lượt còn giữ giường.
Mở việc đổi mã cửa (`tasks.openDoorCode`) cho **cả hai phòng**. Không hóa đơn, không hoàn tiền. Ghi `ROOM_SWAP`.
Trả về hai `BookingView` mới. Phần dùng chung với `transfer` (chèn lượt ở mới) tách thành hàm riêng nếu gọn hơn.

### 5.3 API

Sinh viên (`/api/v1/me/room-changes`):
- `GET` — đơn mình gửi hoặc được mời, mới nhất trước, kèm `actions` mình làm được (`CANCEL`, `ACCEPT`, `DECLINE`).
- `GET /options` — có gửi được không (và vì sao không), danh sách loại phòng để chọn kèm `diff` ước tính.
- `POST` `{kind, reason, wantedRoomTypeId?, partnerStudentCode?}`.
- `POST /{id}/cancel`, `/{id}/accept`, `/{id}/decline`.

Quản lý (`/api/v1/admin/room-changes`):
- `GET ?status&kind&buildingId&page` — đơn `PENDING` lên trước, rồi mới nhất.
- `GET /{id}` — chi tiết; với `MOVE` đang chờ thì kèm `transferTargets` đã lọc theo giá (quy tắc 6).
- `POST /{id}/approve` `{bedSpaceId?, inspection?}` (`bedSpaceId` bắt buộc với `MOVE`, với `SWAP` thì cả hai trường bị bỏ qua).
- `POST /{id}/reject` `{note}`.

### 5.4 Giao diện

**Web quản lý**: trang **Vận hành → Đổi phòng** (`/room-changes`), cùng kiểu trang Sửa chữa: bảng (mã, loại, sinh viên,
phòng hiện tại → mong muốn / bạn hoán đổi, trạng thái, ngày gửi), lọc trạng thái và loại, ngăn chi tiết. Duyệt
`MOVE` mở hộp chọn giường dùng lại phần chọn giường và biên bản của hộp "Đổi phòng" ở `OccupancyTab`. Menu chỉ hiện
cho `DORM_MANAGER`.

**Web sinh viên**: thẻ **Đổi phòng** trong **Phòng của tôi**: nút "Xin đổi phòng"
(chỉ khi `CHECKED_IN`; hộp: chọn Chuyển phòng / Hoán đổi, lý do, loại phòng mong muốn kèm tiền chênh hoặc MSSV bạn), danh sách đơn, lời mời gửi tới với
nút Đồng ý / Từ chối, hỏi lại trước khi hủy.

**App sinh viên**: màn **Đổi phòng** mở từ thẻ phòng, cùng chức năng như web.

### 5.5 Cài đặt, nhãn

`SettingKey.ROOM_SWAP_INVITE_DAYS` (INTEGER, nhóm `SELF_SERVICE`, mặc định 3, 1–14). Nhãn kiểm toán và cài đặt trong
`auditLabels.ts`, `settingLabels.ts`; nhãn app trong `labels.dart`.

### 5.6 Dữ liệu demo

Trong `R__demo_data.sql`, chỉ với sinh viên có lượt `CHECKED_IN` kỳ Fall2026 (như phiếu sửa chữa mẫu): một đơn chuyển
phòng `PENDING`, một lời mời hoán đổi `INVITED`, một đơn hoán đổi `PENDING` (cặp cùng loại phòng).

### 5.7 Tài liệu

`docs/nghiep-vu/quy-tac.md`: sửa BR-XP-05 (thêm "hoặc duyệt đơn của sinh viên"), thêm dòng cho đơn đổi phòng và
hoán đổi cùng giá. `README.md`: đoạn demo "Đổi phòng".

## 6. Kiểm thử

- IT backend: gửi đơn (đủ điều kiện, nợ quá hạn, đã có đơn mở, `OVERSTAY`), lời mời (sai MSSV, cùng phòng, khác giá
  đều ra cùng một lỗi), đồng ý/từ chối/hết hạn, hủy hai phía, duyệt `MOVE` (gọi `transfer`, đơn `APPROVED`, lỗi
  `transfer` giữ `PENDING`), duyệt `SWAP` (hai lượt mới chéo giường, hai việc đổi mã cửa, không hóa đơn), `REQUEST_STALE`,
  đã gia hạn (gửi, được mời, duyệt; đơn gia hạn đã hủy thì qua), giường đắt hơn mức đã xin, hạn tự khai biên bản mới,
  tự đóng, quyền (cán bộ, kế toán bị chặn), hai thao tác cùng lúc.
- Web: vitest cho trang quản lý và thẻ sinh viên. App: widget test cho màn Đổi phòng.
- Chạy thử demo bằng tay: gửi lời mời → bạn đồng ý → quản lý duyệt → hai bạn thấy phòng mới.

## 7. Để người làm tự quyết

Tên lớp, chia file trong package `roomchange`; câu chữ thông báo; bố cục chi tiết các màn; có tách hàm chung
`transfer`/`swap` hay không.
