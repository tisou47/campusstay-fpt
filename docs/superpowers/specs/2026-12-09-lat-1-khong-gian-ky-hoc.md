# Lát 1 — Không gian, Kỳ học & Cấu hình: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md) (mục 6, 8, 12 lát 1)
- Trạng thái: BA đã chốt hướng, bàn giao để code

## 1. Mục đích

Số liệu thật của KTX Tân Uyên (tòa, phòng, loại phòng, giá, mức cọc, đơn giá điện nước) **chưa có**. Vì vậy, **[BA chốt]** không có giá trị nào được gắn cứng trong code: mọi danh mục và tham số đều được tạo, sửa, xóa trên giao diện quản lý. Dữ liệu mẫu chỉ dùng cho dev/demo, không phải số liệu thật.

**Xong khi** quản lý có thể tự dựng toàn bộ KTX từ đầu trên giao diện: tạo tòa → loại phòng → phòng (kể cả tạo hàng loạt) → xem sơ đồ theo tầng → tạo kỳ học → đặt giá theo kỳ → chỉnh mức cọc và đơn giá điện nước. Ngoài ra, mọi quy tắc toàn vẹn dưới đây đều có test.

## 2. Phạm vi

**Có:** CRUD tòa nhà, loại phòng, phòng, giường; tạo phòng hàng loạt; sơ đồ phòng theo tầng; CRUD kỳ học; giá loại phòng theo kỳ (kèm nhân bản từ kỳ khác); cấu hình hệ thống (cọc, đơn giá điện nước…); dữ liệu mẫu cho dev/demo; 2 việc dọn dẹp còn lại từ lát 0 (mục 9).

**Không:** sinh viên, đăng ký, booking (lát 2–3); tự động chuyển trạng thái kỳ theo ngày (lát 5); lịch sử thay đổi chi tiết (audit log).

## 3. Quyền

| Chức năng | Xem | Thêm/Sửa/Xóa |
|---|---|---|
| Tòa, loại phòng, phòng, giường, sơ đồ | mọi nhân viên | `DORM_MANAGER` |
| Kỳ học, giá theo kỳ | mọi nhân viên | `DORM_MANAGER` |
| Cấu hình hệ thống | mọi nhân viên | `DORM_MANAGER`, `ACCOUNTANT` |

"Nhân viên" = có ít nhất một trong `DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN`. `SUPER_ADMIN` **không** tự động có quyền sửa nghiệp vụ (tài khoản demo đã có đủ vai trò).

## 4. Danh mục & quy tắc

Quy tắc chung:
- Mọi bảng có `created_at`, `updated_at`; bảng danh mục có `updated_by` (user id).
- **Xóa hay vô hiệu hóa:** chỉ xóa cứng khi chưa có bản ghi nào tham chiếu tới; đã bị tham chiếu → 409 `IN_USE` với thông báo gợi ý chuyển sang vô hiệu hóa. Ở lát này chưa có booking, nhưng các truy vấn kiểm tra "đang được dùng" phải viết sao cho lát 3 chỉ cần thêm điều kiện booking vào.
- Mã (`code`) viết HOA, không dấu, chỉ gồm `A–Z 0–9 _ -`, duy nhất, sửa được.
- Tiền là số nguyên VNĐ `NUMERIC(12,0)`, ≥ 0.
- Lỗi nghiệp vụ trả theo định dạng `ApiError` đã có (409 hoặc 422).

### 4.1 Tòa nhà — `buildings`
`id, code (UNIQUE, vd DOM_A), name, note, active, …`
- Không xóa được nếu còn phòng → 409 `IN_USE`.
- Vô hiệu hóa tòa → toàn bộ phòng của tòa coi như không hoạt động khi tính sức chứa, không cần sửa từng phòng.

### 4.2 Loại phòng — `room_types`
`id, code UNIQUE, name, capacity (1–20), has_air_conditioner, description, elec_quota_kwh_per_bed_month NUMERIC(8,2) ≥ 0, water_quota_m3_per_bed_month NUMERIC(8,2) ≥ 0, active`
- Sinh viên chọn theo loại phòng, nên `name` và `description` là thứ sinh viên nhìn thấy.
- **Sửa `capacity`:** chỉ được khi chưa có phòng nào thuộc loại này. Nếu đã có → 409 `CAPACITY_LOCKED` (muốn đổi thì tạo loại mới rồi chuyển phòng sang). Định mức và tên sửa thoải mái.
- Không xóa được nếu còn phòng hoặc còn giá theo kỳ → 409 `IN_USE`.

### 4.3 Phòng — `rooms`
`id, building_id, room_type_id, floor (0–50), room_number, gender (MALE|FEMALE), status (ACTIVE|INACTIVE), note`
- `UNIQUE (building_id, room_number)`. Số phòng do người dùng nhập (vd `101`); khi hiển thị ghép thành `<tên ngắn tòa>-<số phòng>`.
- **Tạo phòng → tự sinh giường** `B1..Bn` với n = `capacity` của loại phòng, trạng thái `ACTIVE`.
- **Đổi loại phòng:** tăng sức chứa thì thêm giường nhãn tiếp theo; giảm thì xóa các giường có nhãn số lớn nhất, và chỉ khi những giường đó chưa bị tham chiếu (sau này: chưa có booking), nếu không → 409.
- **Đổi giới tính:** được phép ở lát này. Lát 3 sẽ chặn khi phòng có người ở trong kỳ đang mở.
- Không xóa được nếu có giường đang bị tham chiếu.

**Tạo hàng loạt:** `POST /rooms/bulk` với `{ buildingId, floor, from, to, roomTypeId, gender, prefix? }` tạo phòng từ số `from` đến `to` (vd tầng 1, 101 → 120). Cả lô chạy trong **một transaction**: nếu trùng bất kỳ số phòng nào thì không tạo phòng nào và trả 409 kèm danh sách số bị trùng. Tối đa 200 phòng mỗi lần.

### 4.4 Giường — `bed_spaces`
`id, room_id, label, status (ACTIVE|MAINTENANCE|STAFF_ONLY), note` · `UNIQUE (room_id, label)`
- Chỉ lưu trạng thái **vật lý**. "Có người ở" suy ra từ booking (thiết kế tổng thể mục 8).
- Quản lý đổi trạng thái từng giường (bảo trì, dành cho cán bộ), kèm ghi chú.
- Không thêm/xóa giường lẻ: số giường luôn bằng sức chứa loại phòng (mục 4.3).

### 4.5 Sơ đồ phòng
`GET /buildings/{id}/floor-plan` trả về danh sách tầng, mỗi tầng gồm các phòng, mỗi phòng có loại, giới tính, trạng thái và các giường kèm trạng thái. Kèm số tổng hợp: tổng giường, giường ACTIVE, giường MAINTENANCE, giường STAFF_ONLY. Giao diện vẽ dạng lưới theo tầng, màu theo trạng thái giường; bấm vào phòng để sửa phòng hoặc đổi trạng thái giường.

### 4.6 Kỳ học — `academic_terms`
`id, season (SPRING|SUMMER|FALL), year (2020–2100), code (sinh tự động), name, start_date, end_date, renewal_open_at, renewal_close_at, registration_open_at, registration_close_at, status (DRAFT|OPEN|ACTIVE|CLOSED)`
- **[BA chốt]** mỗi năm có 3 kỳ, đặt tên theo mùa + năm. `code` = `FALL_2026` (dùng cho máy, UNIQUE theo `(season, year)`); `name` hiển thị = `Fall2026` (sửa được).
- Thứ tự kỳ là `(year, season)` với Spring < Summer < Fall. **Kỳ liền trước** (dùng cho gia hạn) được suy ra theo thứ tự này, **không lưu** `previous_term_id` (bỏ cột này so với thiết kế tổng thể).
- **Ràng buộc ngày** (422 `INVALID_DATES`): `start_date < end_date`; `renewal_open_at < renewal_close_at ≤ registration_open_at < registration_close_at ≤ start_date`. Các mốc mở/đóng được để trống khi còn `DRAFT`, nhưng phải đủ trước khi chuyển sang `OPEN`.
- Khoảng `[start_date, end_date]` của các kỳ **không được chồng nhau** → 409 `TERM_OVERLAP`.
- **Trạng thái** chỉ đi tiến: `DRAFT → OPEN → ACTIVE → CLOSED` qua `POST /terms/{id}/status`. Lát này quản lý tự bấm chuyển; lát 5 sẽ tự động hóa theo ngày.
  - Sang `OPEN` cần: đủ các mốc ngày, và **mọi loại phòng đang active có phòng** đều đã có giá trong kỳ → nếu thiếu thì 422 `MISSING_PRICES` kèm danh sách loại phòng.
- Chỉ sửa ngày khi `DRAFT` hoặc `OPEN`. Chỉ xóa khi `DRAFT`.

### 4.7 Giá theo kỳ — `term_room_prices`
`term_id, room_type_id, price NUMERIC(12,0)` · PK `(term_id, room_type_id)`
- Đặt/sửa giá: `PUT /terms/{id}/prices` với danh sách `{ roomTypeId, price }`. Chỉ được khi kỳ `DRAFT` hoặc `OPEN` (khi `OPEN` có thể đã có người đăng ký: [Đề xuất] vẫn cho sửa, nhưng hóa đơn đã sinh giữ giá cũ vì giá được chụp vào hóa đơn ở lát 4).
- **Nhân bản giá:** `POST /terms/{id}/prices/copy-from/{sourceTermId}` chép toàn bộ giá từ kỳ khác, ghi đè giá đang có trong kỳ đích, và trả về số dòng đã chép.

### 4.8 Cấu hình hệ thống — `system_settings`
`key (PK), value (text), value_type (MONEY|DECIMAL|INTEGER|PERCENT), description, updated_at, updated_by`

Các khóa được **khai báo trong code** (enum `SettingKey` gồm kiểu, giá trị mặc định, giới hạn min/max, mô tả). Giao diện chỉ sửa **giá trị**, không thêm hay xóa khóa: thêm một tham số mới nghĩa là có logic mới dùng nó, mà logic thì phải viết code. Lần khởi động đầu, khóa nào chưa có trong bảng thì được chèn kèm giá trị mặc định.

| Khóa | Kiểu | Mặc định (giả lập) | Giới hạn | Dùng ở |
|---|---|---|---|---|
| `DEPOSIT_AMOUNT` | MONEY | 500000 | 0–50.000.000 | lát 4 |
| `ELEC_PRICE_PER_KWH` | MONEY | 3500 | 0–100.000 | lát 8 |
| `WATER_PRICE_PER_M3` | MONEY | 15000 | 0–1.000.000 | lát 8 |
| `HOLD_HOURS` | INTEGER | 24 | 1–168 | lát 3 |
| `NO_SHOW_DAYS` | INTEGER | 14 | 1–60 | lát 7 |
| `MATCH_WEIGHT_LIFESTYLE` | PERCENT | 60 | 0–100 | lát 6 |
| `MATCH_WEIGHT_COHORT` | PERCENT | 25 | 0–100 | lát 6 |
| `MATCH_WEIGHT_MAJOR` | PERCENT | 15 | 0–100 | lát 6 |

- `PUT /settings` nhận nhiều khóa cùng lúc, kiểm tra kiểu và giới hạn từng khóa → 422 kèm chi tiết. Ba khóa `MATCH_WEIGHT_*` phải có tổng = 100 (kiểm tra trên trạng thái sau khi cập nhật).
- Có service `SettingsService.getMoney(key)` / `getInt(key)` / `getDecimal(key)` để các lát sau đọc giá trị.
- **Sửa giá không ảnh hưởng dữ liệu cũ:** đơn giá điện nước được chụp vào bản ghi chỉ số công tơ (lát 8), mức cọc được chụp vào hóa đơn (lát 4). Cần ghi rõ quy tắc này trong mô tả khóa.

## 5. API (tóm tắt)

Tiền tố `/api/v1/admin`. Có phân trang `?page=&size=` khi trả về danh sách lớn (phòng).

| Method | Đường dẫn | Ghi chú |
|---|---|---|
| GET/POST | `/buildings` | |
| GET/PUT/DELETE | `/buildings/{id}` | |
| GET | `/buildings/{id}/floor-plan` | 4.5 |
| GET/POST | `/room-types` | |
| GET/PUT/DELETE | `/room-types/{id}` | |
| GET | `/rooms?buildingId=&floor=&roomTypeId=&gender=&status=` | |
| POST | `/rooms` · `/rooms/bulk` | |
| GET/PUT/DELETE | `/rooms/{id}` | |
| PATCH | `/beds/{id}` | `{ status, note }` |
| GET/POST | `/terms` | |
| GET/PUT/DELETE | `/terms/{id}` | |
| POST | `/terms/{id}/status` | `{ status }` |
| GET/PUT | `/terms/{id}/prices` | |
| POST | `/terms/{id}/prices/copy-from/{sourceTermId}` | |
| GET/PUT | `/settings` | |

## 6. Giao diện (thêm vào menu trái của cổng nhân viên)

- **Tòa nhà:** bảng + form thêm/sửa (modal).
- **Loại phòng:** bảng + form; hiện số phòng đang dùng loại đó; ô sức chứa bị khóa khi đã có phòng.
- **Phòng:** bộ lọc + bảng; nút "Tạo hàng loạt"; tab **Sơ đồ** theo tòa (lưới theo tầng, màu theo trạng thái giường, bấm giường để đổi trạng thái).
- **Kỳ học:** bảng các kỳ, sắp theo thứ tự kỳ; form chọn mùa + năm (tự hiện `Fall2026`) cùng các mốc ngày. Trang chi tiết kỳ có tab **Giá** (bảng loại phòng → ô giá, nút "Chép giá từ kỳ…") và nút chuyển trạng thái (hiện lỗi `MISSING_PRICES` rõ ràng).
- **Cấu hình:** form chia nhóm Tài chính / Đăng ký / Ghép phòng; ô tiền có định dạng `1.000.000 ₫`; hiện mô tả từng khóa.
- Ẩn nút sửa/xóa với người không có quyền (backend vẫn chặn).

## 7. Dữ liệu mẫu (chỉ cho dev/demo)

Flyway location riêng `db/demo`, chỉ bật ở profile `demo` (cấu hình `spring.flyway.locations` theo profile). Gồm:
- Tòa `DOM_A` (nam) và `DOM_B` (nữ).
- Loại phòng `R4_AC` (4 giường, điều hòa), `R6_AC` (6 giường, điều hòa), `R8_FAN` (8 giường, quạt).
- Mỗi tòa 3 tầng × 6 phòng; mỗi tòa có vài giường `MAINTENANCE` / `STAFF_ONLY`.
- Kỳ `FALL_2026` (`CLOSED`) và `SPRING_2027` (`DRAFT`, đủ giá).

Ghi chú rõ trong file seed: **số liệu giả lập**.

## 8. Test bắt buộc (tích hợp, PostgreSQL thật)

1. Tạo phòng → sinh đúng n giường `B1..Bn`.
2. Đổi loại phòng tăng/giảm sức chứa → số giường và nhãn đúng.
3. Tạo hàng loạt có 1 số trùng → không phòng nào được tạo, 409 liệt kê số trùng.
4. Sửa `capacity` của loại phòng đã có phòng → 409 `CAPACITY_LOCKED`.
5. Xóa tòa/loại phòng đang được dùng → 409 `IN_USE`.
6. Kỳ: trùng `(season, year)` → 409; ngày sai thứ tự → 422 `INVALID_DATES`; chồng khoảng ngày với kỳ khác → 409 `TERM_OVERLAP`.
7. Chuyển trạng thái lùi hoặc nhảy cóc → 422; sang `OPEN` khi thiếu giá → 422 `MISSING_PRICES` kèm danh sách.
8. Nhân bản giá ghi đè đúng và không đụng tới kỳ nguồn.
9. Cấu hình: giá trị ngoài giới hạn → 422; tổng trọng số ≠ 100 → 422; khóa không tồn tại → 422.
10. Phân quyền: `DORM_STAFF` xem được nhưng sửa bị 403; `ACCOUNTANT` sửa được cấu hình nhưng không sửa được phòng.
11. Thứ tự kỳ: hàm "kỳ liền trước" trả đúng qua ranh giới năm (Spring2027 → Fall2026).

## 9. Dọn dẹp từ lát 0 (làm trong lát này)

- **Tài khoản bị khóa vẫn dùng token cũ** (deferred minor #5): [Đề xuất] mỗi request kiểm tra `users.enabled` theo `sub` của token (một truy vấn theo khóa chính); bị khóa → 401. Thêm test.
- **Lỗi mạng hay 500 ở `/me` làm đăng xuất** (deferred minor #6): `AuthContext` chỉ xóa phiên khi lỗi là 401.

## 10. Quyết định senior (BA kiểm tra khi review)

- Khóa cấu hình khai báo trong code, giao diện chỉ sửa giá trị.
- Số giường luôn bằng sức chứa loại phòng; muốn khóa bớt giường thì dùng trạng thái `MAINTENANCE` hoặc `STAFF_ONLY`.
- Không cho sửa sức chứa loại phòng đã có phòng.
- Bỏ cột `previous_term_id`, suy ra kỳ liền trước theo (năm, mùa).
- Các kỳ không được chồng ngày nhau.
- Kỳ đang `OPEN` vẫn cho sửa giá; giá được chụp vào hóa đơn.
