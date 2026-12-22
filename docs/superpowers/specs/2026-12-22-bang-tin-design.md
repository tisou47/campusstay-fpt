# Module bảng tin (quản lý đăng tin chung cho sinh viên) — thiết kế

Ngày 22/12/2026. Nhánh `claude/bang-tin`.

## 1. Mục đích

Hiện hệ thống chỉ tự gửi thông báo cho từng sinh viên (nhắc nợ, đổi phòng, sửa chữa…). Quản lý không có chỗ nào để
nhắn chung, ví dụ "Tòa A cúp nước sáng thứ Bảy". Web sinh viên cũng chưa có chỗ xem thông báo; chỉ app có.
Module này cho quản lý **đăng tin** tới một nhóm sinh viên, và cho sinh viên đọc tin ở cả web lẫn app.
Đây là module 3 của đợt 1 trong kế hoạch ráp với bản draft (`tisou47/CampusStay-FPT-draft`, `AnnouncementService`).

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý đăng tin, chọn loại tin, nhóm nhận, ngày hết hạn, ghim; ghim/bỏ ghim và gỡ tin đã đăng; thấy số người đã đọc.
- Sinh viên thuộc nhóm nhận đọc tin trên web và app, có dấu chưa đọc, và được đẩy thông báo tới điện thoại khi có tin mới.
- Web sinh viên có trang Thông báo, gồm cả thông báo cá nhân.

**Ngoài phạm vi**: sửa câu chữ của thông báo tự động (mẫu thông báo); gửi email; hẹn giờ đăng; sửa nội dung tin đã
đăng (đăng sai thì gỡ rồi đăng lại); ảnh, tệp đính kèm, chữ có định dạng; tin do hệ thống tự đăng; nhóm nhận theo kỳ
đăng ký; nhân viên KTX đăng tin; tiếng Anh.

**Không được**: sinh viên ngoài nhóm nhận đọc được tin; tin đã gỡ hoặc hết hạn còn hiện; đăng một tin mà điện thoại
nhận hai lần.

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| Phạm vi: **chỉ bảng tin** | Câu chữ thông báo tự động giữ trong code | **Chọn** (Leader chọn 22/12) |
| Phạm vi: thêm sửa mẫu thông báo | Viết lại khoảng 30 chỗ gửi đang chạy | Không làm: dễ sai, ít dùng |
| Lưu: **mỗi tin một lần**, kèm bảng ai đã đọc | Xét nhóm nhận lúc sinh viên mở | **Chọn** (Leader chọn 22/12): người vào ở sau vẫn thấy, gỡ và ghim có tác dụng ngay |
| Lưu: chép thành thông báo cá nhân | Dùng lại bảng `notifications` | Không làm: người vào ở sau không thấy, gỡ phải sửa hàng nghìn dòng |

Hệ quả đã báo: app 1.3.0 đang cài nhận được thông báo đẩy nhưng phải cập nhật mới mở được tin trong app.

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `DORM_MANAGER` | Đăng tin, xem mọi tin, ghim/bỏ ghim, gỡ |
| `STUDENT` | Xem và đánh dấu đã đọc các tin đang hiện mà mình thuộc nhóm nhận |
| Vai trò khác | Không vào được |

### 4.2 Quy tắc

1. **Tin gồm**: loại (`REGISTRATION` "Đăng ký", `FINANCE` "Tài chính", `RULES` "Nội quy", `OPERATIONS` "Vận hành"),
   tiêu đề (bắt buộc, ≤ 200 ký tự), nội dung chữ thường (bắt buộc, ≤ 4000 ký tự, giữ xuống dòng), nhóm nhận, ghim
   (mặc định không), ngày hết hạn (không bắt buộc).
2. **Nhóm nhận**: `ALL` "Mọi sinh viên"; `RESIDENTS` "Sinh viên đang ở"; `BUILDINGS` "Sinh viên đang ở các tòa đã chọn"
   (ít nhất một tòa). "Đang ở" = có lượt ở `CHECKED_IN` hoặc `OVERSTAY`, như module sửa chữa.
   Đã nộp trả phòng (`CHECKOUT_PENDING`, `CHECKOUT_REVIEW`) thì không tính là đang ở.
3. **Xét nhóm nhận lúc xem**, không lúc đăng: sinh viên nhận phòng sau vẫn thấy tin còn hạn; sinh viên trả phòng hoặc
   chuyển sang tòa khác thì không còn thấy tin của tòa cũ.
4. **Ngày hết hạn**: tin hiện đến hết ngày đó theo giờ Việt Nam. Phải từ hôm nay trở đi, sai → 422 `EXPIRY_IN_PAST`
   "Ngày hết hạn phải từ hôm nay trở đi". Không ghi thì hiện tới khi gỡ.
5. **Đang hiện** = chưa gỡ và chưa hết hạn. Dùng giờ nghiệp vụ, tua giờ demo được.
6. **Thứ tự**: tin ghim trước, rồi mới nhất trước. Sinh viên thấy tối đa 50 tin.
7. **Ghim/bỏ ghim, gỡ** chỉ với tin đang hiện, tin đã gỡ hoặc hết hạn → 409 `ANNOUNCEMENT_CLOSED` "Tin này đã gỡ hoặc
   hết hạn, hãy tải lại". Gỡ thì sinh viên hết thấy ngay; quản lý vẫn thấy tin trong danh sách. Không đăng lại tin đã gỡ.
8. **Đã đọc**: sinh viên bấm vào tin thì tính là đã đọc, một lần cho mỗi người. Đánh dấu tin mình không được xem → 404.
9. **Đẩy tới điện thoại**: sau khi đăng xong, mỗi điện thoại của sinh viên thuộc nhóm nhận **lúc đăng** được đẩy một lần, trừ tài khoản đang khóa
   (tiêu đề = tiêu đề tin; nội dung cắt ở 500 ký tự như hiện nay). Ghim, gỡ không đẩy. Gỡ không thu hồi được thông báo
   đã đẩy; hộp hỏi lại khi đăng ghi rõ điều này.

### 4.3 Kiểm toán

Đăng, ghim/bỏ ghim, gỡ ghi `AuditService` (`ANNOUNCEMENT_CREATE`, `ANNOUNCEMENT_PIN`, `ANNOUNCEMENT_UNPIN`,
`ANNOUNCEMENT_REMOVE`), đích mới `AuditTarget.announcement(id)`.

## 5. Kỹ thuật

### 5.1 Dữ liệu (`V30__announcements.sql`)

- `announcements`: `id`, `category`, `audience`, `title`, `body`, `pinned`, `expires_on` (DATE), `created_by`,
  `created_at`, `removed_by`, `removed_at`. CHECK cho `category`, `audience`.
- `announcement_buildings` (`announcement_id`, `building_id`), khóa chính cả hai; chỉ có dòng khi `audience = 'BUILDINGS'`.
- `announcement_reads` (`announcement_id`, `student_id`, `read_at`), khóa chính hai cột đầu; xóa sinh viên thì xóa theo
  (`ON DELETE CASCADE`), để dấu đã đọc không chặn việc xóa.
- Xóa tòa đang có tên trong một tin → 409 `IN_USE` như khi tòa còn phòng (`BuildingService.delete`).

### 5.2 Backend

Package mới `announcement`. Điều kiện "sinh viên này thấy tin này" viết **một lần** bằng SQL, dùng cho cả danh sách,
đánh dấu đã đọc. Đẩy dùng lại `DeviceService.push` sau khi giao dịch xong (mở `public`), chỉ gọi cho sinh viên có điện
thoại đã đăng ký. **Hạn chế đã biết**: hàng đợi đẩy gửi lần lượt và chỉ nằm trong bộ nhớ, nên tin gửi rất nhiều người
làm các thông báo sau nó chờ vài phút, và máy chủ khởi động lại thì mất phần chưa đẩy; tin vẫn còn trong Bảng tin.

### 5.3 API

Sinh viên (`/api/v1/me/announcements`): `GET` (danh sách, mỗi tin có `read`); `POST /{id}/read`.
API `/api/v1/me/notifications` giữ nguyên để app 1.3.0 chạy tiếp.

Quản lý (`/api/v1/admin/announcements`): `GET ?status&page&size` (`status` = `ACTIVE` đang hiện / `CLOSED` đã gỡ hoặc
hết hạn; mỗi tin có tên người đăng, `readCount`); `POST` `{category, audience, buildingIds?, title, body, pinned,
expiresOn?}`; `POST /{id}/pin`, `/{id}/unpin`, `/{id}/remove`.

### 5.4 Giao diện

**Web quản lý**: trang **Vận hành → Bảng tin** (`/announcements`), chỉ `DORM_MANAGER`. Bảng: tiêu đề, loại, nhóm nhận,
trạng thái (Đang hiện / Hết hạn / Đã gỡ, nhãn Ghim), ngày đăng, hết hạn, số người đã đọc; lọc trạng thái. Nút "Đăng tin"
mở hộp nhập, hỏi lại trước khi đăng. Bấm một dòng mở ngăn chi tiết có nội dung và nút Ghim/Bỏ ghim, Gỡ (hỏi lại).

**Web sinh viên**: trang **Thông báo** (`/student/notifications`), mở bằng nút chuông trên đầu trang kèm số chưa đọc
(tin và thông báo cá nhân cộng lại), vì thanh dưới trên điện thoại đã đủ 6 mục. Trang có hai phần: Bảng tin, rồi Thông
báo của bạn. Tin chưa đọc hiện tiêu đề và nhãn "Chưa đọc"; bấm vào thì mở nội dung và tính đã đọc. Thông báo cá nhân
như app: hiện đủ nội dung, bấm vào thì tính đã đọc.

**App sinh viên**: màn Thông báo hiện có thêm phần Bảng tin ở trên, cùng cách dùng như web; số trên chuông cộng cả tin.

### 5.5 Demo, tài liệu

- `R__demo_data.sql`: ba tin (một tin ghim cho mọi sinh viên, một tin cho sinh viên đang ở, một tin cho tòa A).
- `docs/nghiep-vu/quy-tac.md`: mục mới "Bảng tin (`TB`)". `README.md`: đoạn demo. Nhãn kiểm toán trong `auditLabels.ts`.

## 6. Kiểm thử

- IT backend: nhóm nhận (mọi người; đang ở gồm cả `OVERSTAY`; đúng tòa, khác tòa; vào ở sau thấy; trả phòng hết thấy);
  hết hạn đúng cuối ngày; ghim lên đầu; gỡ; đã đọc một lần và `readCount`; đọc tin không thuộc nhóm → 404; dữ liệu nhập
  sai; ghim/gỡ tin đã đóng → 409; quyền từng vai trò; đẩy đúng người, mỗi người một lần, bỏ tài khoản khóa, đăng lỗi thì không
  đẩy; xóa sinh viên đã đọc tin được, xóa tòa có trong tin thì 409.
- Web: vitest trang quản lý, trang Thông báo và số trên chuông. App: widget test phần Bảng tin và số trên chuông.
- Chạy tay: quản lý đăng tin cho tòa A → sinh viên tòa A thấy trên web và app, sinh viên tòa khác không thấy → gỡ thì hết thấy.
