# Module ngày gia đình — thiết kế

Ngày 23/12/2026. Nhánh `claude/ngay-gia-dinh`. Leader đã chọn hướng A (bản gọn) kèm ba điểm ở mục 4. **Leader đã duyệt bản thiết kế này ngày 23/12/2026.** Quyết định thêm nằm ở kế hoạch cùng ngày.

## 1. Mục đích

Quản lý KTX tổ chức ngày cho người thân tới thăm khu sinh hoạt chung của một hoặc nhiều tòa. Sinh viên đăng ký trước người thân
theo khung giờ, quầy biết ai sắp tới, ai đang ở trong và ai quá giờ chưa ra.

Đây là module 10 của kế hoạch ráp với bản draft (`tisou47/CampusStay-FPT-draft`: `service/visitor/*`, `V70__vis_family_day.sql`,
`V74__vis_overdue_reminders.sql`).

**Đổi quyết định cũ:** đặc tả phiên bản 3 giai đoạn 1 (`2026-12-13-phien-ban-3-giai-doan-1-design.md`) ghi "Không làm: giới nghiêm,
khách thăm, vắng mặt, gửi xe". Module này bỏ chữ "khách thăm" ở đó, chỉ trong phạm vi ngày gia đình. Ba việc còn lại vẫn không làm.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý công bố một ngày gia đình cho một hoặc nhiều tòa, chia khung giờ có giới hạn số khách; hủy được kèm lý do.
- Sinh viên đang ở các tòa đó đăng ký và hủy đăng ký người thân trên web và app.
- Quầy tìm khách theo tên khách, tên hoặc MSSV sinh viên, rồi ghi khách vào và ra.
- Hệ thống nhắc sinh viên một lần khi người thân quá giờ chưa ra.
- Quản lý xem số liệu của từng ngày.
- Tên khách tự xóa sau 90 ngày.

**Ngoài phạm vi**: khách thăm hằng ngày; khách ngủ lại hoặc lên phòng; mã QR; bước sinh viên xác nhận người thân an toàn; trang
thống kê riêng và biểu đồ; bản nháp và sửa ngày đã công bố; quản lý hủy đăng ký của một sinh viên; khách ra rồi vào lại.

**Không được**
- Nhận quá số khách của một khung giờ, kể cả khi nhiều sinh viên đăng ký cùng lúc.
- Giữ số giấy tờ, số điện thoại hay địa chỉ của khách.
- Để tên khách lọt vào nhật ký kiểm toán: nhật ký không xóa được.
- Làm app 1.3.0 hỏng: chỉ thêm API mới.

## 3. Hiện trạng (đọc mã ngày 23/12)

| Có sẵn | Dùng cho |
|---|---|
| `AnnouncementService.AUDIENCE`: sinh viên `CHECKED_IN` hoặc `OVERSTAY` ở tòa được chọn | Ai thấy và đăng ký được |
| `NotificationService.pushOnly` và `notify` | Báo khi công bố; báo khi hủy và khi quá giờ |
| `InstantJob`, `DailyJob` | Nhắc quá giờ; xóa tên khách |
| `PersonalDataExport`, `PrivacyService.approve` | Tệp dữ liệu của sinh viên; ẩn danh |
| Quầy KTX (`FrontDeskPage`) có các thẻ | Thêm thẻ "Ngày gia đình" |
| Trang Phòng của tôi (web, app) có thẻ sửa chữa, đổi phòng | Thêm thẻ "Ngày gia đình" |

## 4. Cách làm

| Hướng | Nội dung | Được, mất |
|---|---|---|
| **A. Bản gọn (đã chọn)** | Công bố, đăng ký, quầy tìm theo tên, nhắc quá giờ, số liệu tổng | Đủ luồng chính, ít việc nhất; quầy phải gõ tìm |
| B. Như draft | A + mã QR từng khách, xác nhận an toàn, trang thống kê | Phải thêm phần quét mã mà web chưa có |
| C. A + khách thăm hằng ngày | Đăng ký khách ngày bất kỳ | Chưa có quy định giờ thăm để dựa vào |

Ba điểm Leader đã duyệt:
1. Chỉ giữ họ tên, quan hệ, năm sinh của khách. Tự xóa sau 90 ngày kể từ ngày gia đình, và xóa khi sinh viên được ẩn danh.
2. Khách quá giờ: nhắc sinh viên một lần, quầy vẫn ghi khách ra được ngay.
3. Một ngày áp dụng cho một hoặc nhiều tòa. Sinh viên dùng web và app; quản lý và quầy dùng web.

Người viết tự quyết thêm (đánh dấu (*) ở dưới), Leader xem khi duyệt.

## 5. Nghiệp vụ

### 5.1 Quản lý công bố

1. Nhập: tên (tối đa 120 ký tự), nơi tiếp (200), ghi chú (2.000, không bắt buộc), các tòa, ngày, hạn đăng ký, số khách tối đa mỗi
   sinh viên (1–10), và 1–12 khung giờ, mỗi khung có giờ bắt đầu, giờ kết thúc và số khách tối đa (1–5.000).
2. Mọi khung giờ nằm trong cùng ngày đó và không chồng nhau(*). Hạn đăng ký ở tương lai và không muộn hơn lúc khung đầu tiên bắt đầu.
3. **Tạo là công bố luôn**(*), như bảng tin; màn hình hỏi lại trước khi gửi. Không sửa sau khi công bố: sai thì hủy rồi tạo lại.
4. Công bố thì gửi thông báo đẩy tới sinh viên đang ở các tòa đó, và đăng ký mở ngay.
5. Hủy phải có lý do (10–500 ký tự). Không hủy được khi đã có khách vào, hoặc khi khung cuối đã qua. Sinh viên đã đăng ký được báo kèm lý do.
6. Hệ thống chưa giới hạn giờ thăm, vì chưa có quy định thật của KTX FPT để dựa vào.

### 5.2 Sinh viên đăng ký

1. Thấy các ngày chưa qua của tòa mình đang ở, và những ngày mình đã đăng ký.
2. Chọn một khung giờ, nhập từng người thân: họ tên (2–100 ký tự), quan hệ (tối đa 40), năm sinh.
3. Điều kiện: đang ở một trong các tòa đó; còn hạn; chưa có đăng ký nào khác cho ngày đó; không quá số khách mỗi sinh viên; khung còn
   đủ chỗ; **có ít nhất một người từ 18 tuổi** (tính theo năm: năm của ngày gia đình trừ năm sinh). Đủ thì được nhận ngay, không cần duyệt.
4. Hủy được trước khi khung của mình bắt đầu, nếu chưa có người thân nào vào; chỗ được trả lại. Muốn đổi thì hủy rồi đăng ký lại khi còn hạn.
5. Sinh viên chuyển sang tòa khác vẫn giữ đăng ký(*). Sinh viên đã rời KTX thì quầy không cho khách vào(*).

### 5.3 Quầy

1. Thẻ "Ngày gia đình" mở sẵn ngày hôm nay, có ô tìm và lọc theo khung giờ. Mỗi khách một dòng, một trong các trạng thái:
   **Chưa tới**, **Đang ở trong**, **Quá giờ** (còn ở trong sau giờ kết thúc), **Đã ra**, **Không đến** (chưa tới mà khung đã hết).
2. **Ghi vào**: phải đánh dấu "Đã kiểm giấy tờ". Chỉ được từ 15 phút trước khi khung bắt đầu(*) tới khi khung kết thúc.
3. **Ghi ra**: bất cứ lúc nào khi khách đang ở trong, kể cả quá giờ và kể cả sang ngày hôm sau.
4. **Hoàn tác ghi vào**(*): bấm nhầm người thì trả về "Chưa tới", khi khách chưa ra.
5. Hai quầy bấm cùng lúc thì chỉ một lần được ghi; người sau thấy trạng thái mới.

### 5.4 Nhắc quá giờ

15 phút sau khi khung kết thúc(*), sinh viên còn người thân ở trong nhận một thông báo, chỉ một lần cho mỗi đăng ký, ghi số người chứ không ghi tên. Không trừ điểm uy tín.

### 5.5 Số liệu

Trên trang của quản lý, mỗi ngày và mỗi khung hiện: số chỗ, số khách đã đăng ký, đã tới, đang ở trong, quá giờ, không đến. Số liệu
vẫn còn sau khi tên khách bị xóa. Không có thao tác "đóng ngày"(*): ngày tự kết thúc khi khung cuối qua.

### 5.6 Dữ liệu của khách

1. 90 ngày sau ngày gia đình, kể cả ngày đã hủy, tác vụ hằng ngày xóa họ tên, quan hệ, năm sinh; giữ dòng khách với giờ vào, ra để đếm.
2. Duyệt yêu cầu xóa dữ liệu của sinh viên thì xóa ngay ba trường đó ở mọi khách của họ.
3. Tệp "Tải dữ liệu của tôi" có thêm mục "Đăng ký người thân". Thông báo về dữ liệu cá nhân thêm một câu về dữ liệu người thân, nên
   đổi phiên bản thông báo, và sinh viên thấy lại thẻ "Tôi đã đọc".
4. Màn đăng ký ghi rõ: "Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày)."

| Vai trò | Quyền |
|---|---|
| `STUDENT` | Xem, đăng ký, hủy đăng ký của chính mình |
| `DORM_STAFF` | Xem ngày và danh sách khách; ghi vào, ra, hoàn tác |
| `DORM_MANAGER` | Như trên, thêm công bố và hủy ngày |
| `ACCOUNTANT`, `SUPER_ADMIN` | Không có quyền |

## 6. Kỹ thuật

### 6.1 Dữ liệu (`V37__family_days.sql`)

- `family_days`: `title`, `area`, `note`, `held_on DATE`, `registration_closes_at`, `max_guests`, `created_by`, `created_at`,
  `cancelled_at`, `cancelled_by`, `cancel_reason`; CHECK hủy thì phải có lý do.
- `family_day_buildings`: khóa chính (`family_day_id`, `building_id`).
- `family_day_slots`: `starts_at`, `ends_at`, `capacity`.
- `family_day_registrations`: `family_day_id`, `slot_id`, `student_id`, `created_at`, `cancelled_at`, `reminded_at`; chỉ mục duy nhất
  một đăng ký chưa hủy cho mỗi sinh viên mỗi ngày.
- `family_day_guests`: `registration_id`, `full_name`, `relationship`, `birth_year` (ba trường này null sau khi xóa), `checked_in_at`,
  `checked_in_by`, `checked_out_at`, `checked_out_by`; CHECK ra thì phải đã vào.
- Trạng thái khách và trạng thái ngày tính lúc đọc, không lưu.
- Cài đặt `GUEST_KEEP_DAYS` (90, 30–365). Mốc 15 phút là hằng số trong mã.

### 6.2 Backend

- Package `familyday`: `FamilyDayService` (quản lý), `GuestDeskService`, `StudentFamilyDayService`, hai controller, `GuestOverdueJob` (`InstantJob`),
  `GuestPurgeJob` (`DailyJob`).
- Đăng ký, hủy đăng ký, hủy ngày và mọi thao tác của quầy khóa dòng `family_days` trước, nên không quá số chỗ và không có khách vào
  một ngày vừa bị hủy.
- Nhật ký: `FAMILY_DAY_CREATE`, `FAMILY_DAY_CANCEL`, `FAMILY_DAY_REGISTER`, `FAMILY_DAY_UNREGISTER`, `GUEST_CHECK_IN`,
  `GUEST_CHECK_OUT`, `GUEST_CHECK_IN_UNDO`, `GUEST_PURGE`. Chỉ ghi mã số và số lượng, không ghi tên khách.

### 6.3 API (thêm mới, dưới `/api/v1`)

- `GET /me/family-days`; `POST /me/family-days/{id}/registration` `{slotId, guests: [{fullName, relationship, birthYear}]}`;
  `DELETE /me/family-days/{id}/registration`.
- `GET`, `POST /admin/family-days`; `GET /admin/family-days/{id}`; `POST /admin/family-days/{id}/cancel` `{reason}`.
- `GET /admin/family-days/{id}/guests?q=&slotId=&status=&page=&size=`.
- `POST /admin/family-day-guests/{id}/check-in` `{identityChecked: true}`, `/check-out`, `/undo-check-in`.
- Lỗi 409: `SLOT_FULL` (kèm số chỗ còn), `ALREADY_REGISTERED`, `REGISTRATION_CLOSED`, `FAMILY_DAY_CANCELLED`, `FAMILY_DAY_STARTED`,
  `NOT_IN_SLOT_TIME`, `STUDENT_LEFT`, `GUEST_STATE_CHANGED`. Lỗi 422: `ADULT_REQUIRED`, `TOO_MANY_GUESTS`, `SLOTS_INVALID`.

### 6.4 Giao diện

```
Quầy KTX › Ngày gia đình                       [Khung giờ ▾] [Tìm tên khách, MSSV…]
Khách            Quan hệ   Sinh viên              Khung giờ      Trạng thái      
Trần Thị Hoa     Mẹ        SE170001 · A-101       09:00–11:00    Chưa tới        [Ghi vào]
Trần Văn Nam     Bố        SE170001 · A-101       09:00–11:00    Quá giờ         [Ghi ra]
```

- Quản lý: Vận hành → "Ngày gia đình" (`/family-days`): danh sách, nút "Công bố ngày mới", ngăn chi tiết có số liệu từng khung và nút Hủy.
- Sinh viên (web, app): thẻ "Ngày gia đình" ở Phòng của tôi, chỉ hiện khi có ngày để xem. Nút "Đăng ký người thân", rồi danh sách đã
  đăng ký và nút "Hủy đăng ký".
- Dùng các thành phần đang có (`DataTable`, `StatusTag`, `QueryState`), kiểm ở 375 px và 1366 px.

## 7. Kiểm thử

- Hai sinh viên giành chỗ cuối: một người được. Hai quầy ghi cùng một khách: một lần được. Hủy ngày đua với ghi vào: chỉ một bên thắng.
- Ai thấy và đăng ký được: ở tòa khác, chưa nhận phòng, đã rời, đang quá hạn ở.
- Từng mốc giờ: hạn đăng ký, 15 phút trước khung, đúng giờ kết thúc, 15 phút sau khung; nhắc đúng một lần.
- Trẻ em không có người lớn; quá số khách; khung chồng nhau; khung sang ngày khác.
- Xóa tên sau 90 ngày và khi ẩn danh; số liệu không đổi; nhật ký không có tên khách.
- Quyền từng vai trò. Nâng cấp bản sao CSDL. Thử tay trọn luồng trên web; app bằng test.

## 8. Rủi ro và chỗ chưa biết

- Cẩm nang KTX Hòa Lạc (nguồn ở `quy-tac.md`) chỉ ghi: KTX mở cửa 05:00–22:30, và người không có nhiệm vụ không được vào. Không có quy
  định về giờ thăm, giấy tờ, nơi tiếp. Hệ thống chưa chặn khung giờ ngoài 05:00–22:30.
- Tên khách do sinh viên gõ; người thân không trực tiếp đồng ý. Màn đăng ký chỉ nêu mục đích và hạn giữ, chưa có ý kiến pháp lý.
- Sinh viên rời KTX sau khi đăng ký vẫn chiếm chỗ của khung cho tới khi tự hủy, hoặc tới khi được ẩn danh.
- Lý do hủy và ghi chú là chữ tự do: người viết có thể gõ tên khách vào đó.
