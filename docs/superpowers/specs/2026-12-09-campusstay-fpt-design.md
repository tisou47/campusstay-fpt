# CampusStay FPT — Thiết kế tổng thể

- Ngày: 2026-12-09
- Vai trò: BA (chủ dự án, duyệt nghiệp vụ) · Senior dev (Claude, thiết kế kỹ thuật & code)
- Trạng thái: **Bản nháp chờ BA duyệt**
- Nguồn: trao đổi với Gemini ("Nghiên cứu StarRez", 36 trang) — tài liệu này kế thừa ý tưởng, **sửa các lỗi đã phát hiện** và cắt phạm vi cho đồ án solo.

Quy ước: mục nào ghi **[BA chốt]** là BA đã quyết; **[Đề xuất]** là senior tự quyết, BA có thể sửa; **[Cần BA]** là câu hỏi mở, sẽ hỏi khi làm tới lát liên quan.

---

## 1. Mục đích & lý do

Đồ án tốt nghiệp (làm một mình, không có hạn cố định). Xây hệ thống quản lý KTX cho FPTU cơ sở Tân Uyên, lấy cảm hứng từ StarRez (quản lý theo **từng giường**, vòng đời cư dân khép kín), nhưng theo đặc thù FPT.

**Thành công nghĩa là:** trước hội đồng, chạy trọn **một vòng đời học kỳ** trên web — mở kỳ → gia hạn → đăng ký theo loại phòng → thanh toán VietQR → xếp phòng tự động → check-in → đổi phòng → chốt & chia điện nước → check-out & hoàn cọc — trong ~15 phút nhờ tua thời gian (DemoClock); và trả lời được câu hỏi phản biện bằng **test chứng minh** (không bán vượt chỉ tiêu, tiền chia khớp từng đồng).

## 2. Mục tiêu · Không làm · Thất bại nếu

**Mục tiêu**
- Web app 2 khu: Cổng Sinh viên và Cổng Quản lý/Nhân viên.
- Lõi nghiệp vụ đúng và có test: chống overbooking, xếp phòng 2 vòng, chia điện nước theo ngày ở, đối soát thanh toán idempotent.
- Mỗi lát (slice) xong là demo được.

**Không làm (giai đoạn này)** [BA chốt: web trước]
- Mobile Flutter, dịch vụ AI/ML Python, Kubernetes, Nginx production, k6 — để cuối, làm nếu còn sức (k6 ưu tiên nhất vì chứng minh chống overbooking).
- Tích hợp thật FAP/FeID (chỉ thiết kế sẵn cổng Adapter).
- Hợp đồng ký điện tử, sự kiện cộng đồng, cho thuê hội nghị mùa hè (có ở StarRez).
- Kỷ luật/điểm rèn luyện KTX — để sau lõi, tùy sức.

**Thất bại nếu** (dù chạy được)
- Demo phải sửa dữ liệu tay trong DB, hoặc chỉ chạy đúng với dữ liệu mẫu cố định.
- Có kẽ hở để 2 sinh viên cùng một giường cùng kỳ, hoặc tổng tiền chia ≠ hóa đơn phòng.
- Ai cũng gọi được webhook để "đánh dấu đã trả tiền".
- Ôm quá nhiều phần phụ khiến lõi dang dở.

## 3. Ràng buộc

- [BA chốt] Backend Spring Boot REST · Frontend ReactJS · PostgreSQL · Docker.
- [BA chốt] Sinh viên **chỉ chọn loại phòng**, không xem/chọn giường cụ thể.
- [BA chốt] Năm nhất **không bắt buộc** ở KTX. 3 kỳ/năm: Spring, Summer, Fall.
- [BA chốt] Chưa tích hợp FAP/FeID: đăng nhập MSSV + OTP email `@fpt.edu.vn`, import sinh viên từ Excel/CSV.
- Làm một mình → ưu tiên đơn giản, ít thành phần hạ tầng.

## 4. Các cách đã cân nhắc

| Cách | Mô tả | Đánh đổi |
|---|---|---|
| **1. Modular monolith + lát dọc** ✅ | 1 Spring Boot chia package theo nghiệp vụ, 1 React app; làm từng luồng trọn DB→API→UI | Không có "mác" microservices, nhưng một người quản lý được, luôn có bản demo được |
| 2. Microservices | Mỗi phân hệ 1 service + gateway | Công sức đổ vào hạ tầng; khóa chống overbooking bằng Postgres khó khi tách DB |
| 3. Monolith làm theo tầng | Xong hết DB → hết API → hết UI | Đến cuối mới thấy luồng chạy, phát hiện sai nghiệp vụ muộn |

**[BA chốt] Cách 1.**

## 5. Tác nhân & vai trò

| Vai trò | Việc chính |
|---|---|
| `STUDENT` | Khảo sát thói quen, gia hạn, đăng ký loại phòng, nhóm bạn, thanh toán, xem phòng/hóa đơn |
| `DORM_STAFF` | Check-in, check-out, biên bản tài sản |
| `DORM_MANAGER` | Tòa/phòng/giường, mở kỳ & giá, xếp phòng, đổi phòng, xử lý ngoại lệ |
| `ACCOUNTANT` | Nhập chỉ số điện nước, chạy chia tiền, đối soát giao dịch, hoàn cọc |
| `SUPER_ADMIN` | Tài khoản nhân viên, import sinh viên |

[Đề xuất] Một người có thể có nhiều vai trò (demo dùng 1 tài khoản quản lý có cả MANAGER + ACCOUNTANT + STAFF cho gọn).

## 6. Quy tắc nghiệp vụ

### 6.1 Điều kiện đăng ký
- Sinh viên phải có trong danh sách import với `academic_status = ACTIVE`, giới tính đã xác định.
- Mỗi sinh viên tối đa **1 đơn đang hoạt động / kỳ**.

### 6.2 Các đợt trong một kỳ [Đề xuất, theo Gemini]
1. **Đợt gia hạn (Renewal):** chỉ sinh viên đang có booking ở kỳ liền trước. Giữ **đúng giường cũ** nếu giường đó còn hoạt động ở kỳ mới. Phải thanh toán trong hạn giữ chỗ như đơn mới.
2. **Đợt đăng ký mới:** mọi sinh viên đủ điều kiện (kể cả năm nhất). Chọn **loại phòng**, tùy chọn mã nhóm bạn. Ai giữ chỗ trước được trước, trong giới hạn chỉ tiêu.
3. **Xếp phòng:** quản lý chạy trước ngày check-in; sinh viên thấy số phòng/giường sau khi công bố.

### 6.3 Chỉ tiêu (Quota) — tính động, không lưu
```
Sức chứa(kỳ, loại phòng, giới tính) = số giường ACTIVE trong phòng ACTIVE đúng loại & giới tính
Đã dùng = booking đang hiệu lực của kỳ đó (gia hạn + đã xếp)
        + đơn chưa xếp đang giữ suất (PENDING_PAYMENT, PAID_WAITING_ALLOCATION)
Còn lại = Sức chứa − Đã dùng
```
- [Đề xuất] Giường `MAINTENANCE` / `STAFF_ONLY` tự động không tính → quản lý "giữ lại" giường bằng cách đổi trạng thái giường, không cần bảng chỉ tiêu riêng.
- Đơn gia hạn chiếm giường cụ thể; đơn mới chỉ chiếm "suất". Đơn gia hạn được thanh toán → tạo ngay booking `ASSIGNED` trên giường cũ (không qua xếp phòng).
- Chống bán vượt: khi tạo đơn, khóa `pg_advisory_xact_lock(term_id, room_type_id * 2 + gender)` (dạng 2 tham số int, không dùng hash → không va chạm khóa), đếm lại "Còn lại" trong khóa, rồi mới insert.

### 6.4 Giữ chỗ & thanh toán
- Tạo đơn → sinh hóa đơn tiền phòng (+ tiền cọc nếu sinh viên chưa có cọc đang giữ) → trạng thái `PENDING_PAYMENT`, hạn **24h** [Đề xuất; Gemini ghi 24–48h].
- Hết hạn chưa trả → `EXPIRED`, hóa đơn `CANCELLED`, trả suất.
- Trả **thiếu** → giao dịch ghi nhận, hóa đơn vẫn `UNPAID`, kế toán xử lý tay. Trả **thừa** → coi như đủ, ghi chú số dư để kế toán hoàn.
- Trả **sau khi đã EXPIRED**: nếu còn suất → khôi phục đơn sang `PAID_WAITING_ALLOCATION`; hết suất → `LATE_PAYMENT_HOLD`, kế toán hoàn tiền. [Đề xuất — Gemini luôn cho vào HOLD, như vậy bất lợi cho sinh viên khi vẫn còn chỗ]

### 6.5 Tiền cọc [Đề xuất]
- Thu **một lần** khi sinh viên vào ở lần đầu; giữ nguyên qua các kỳ liên tiếp (gia hạn không thu lại).
- Hoàn khi check-out mà **không gia hạn kỳ sau**: cọc − hư hỏng − điện nước chưa trả.

### 6.6 Nhóm bạn cùng phòng
- Một sinh viên tạo nhóm (sinh mã), người khác nhập mã khi đăng ký.
- Ràng buộc: cùng kỳ, cùng giới tính, cùng loại phòng; số thành viên ≤ sức chứa loại phòng.
- [Đề xuất] Lúc xếp phòng, chỉ xếp các thành viên **đã thanh toán**; thành viên chưa trả bị bỏ ra khỏi nhóm khi đơn hết hạn.
- Không tìm được phòng đủ chỗ cho cả nhóm → **không tự tách**, đưa vào danh sách ngoại lệ để quản lý xử lý.

### 6.7 Vận hành giữa kỳ
- **Đổi phòng:** đóng booking cũ (`TRANSFERRED`, ngày ra = ngày chuyển), mở booking mới (ngày vào = ngày chuyển). Không sửa đè giường trên booking cũ.
- **Chênh lệch giá khi đổi loại phòng:** [Cần BA] thu/hoàn theo số ngày còn lại, hay không tính?
- **Bảo lưu/thôi học/kỷ luật buộc rời:** tạo yêu cầu check-out bắt buộc. Chính sách hoàn tiền phòng: [Cần BA].
- **Không đến nhận phòng (No-show):** [Đề xuất] sau 14 ngày kể từ ngày bắt đầu kỳ chưa check-in → booking `NO_SHOW`, giường trả lại. Hoàn tiền: [Cần BA].

### 6.8 Kỳ Summer [Cần BA]
Nhiều sinh viên về quê kỳ Summer. Câu hỏi: sinh viên không ở Summer có được giữ giường để gia hạn sang Fall không? Đề xuất tạm: **không** — gia hạn chỉ tính từ kỳ liền trước; ai nghỉ Summer thì Fall đăng ký mới.

### 6.9 Điện nước
- Mỗi loại phòng có định mức miễn phí **điện (kWh) và nước (m³) / giường / tháng**.
- Cuối tháng nhập chỉ số công tơ theo phòng → chia phần vượt định mức theo **ngày-người thực tế** (xem 9.2).

## 7. Kiến trúc

```
campusstay-fpt/
├── backend/                 Spring Boot (Java 21, Maven)
│   └── src/main/java/vn/edu/fpt/campusstay/
│       ├── common/          lỗi, Clock, phân trang, audit cột thời gian
│       ├── auth/            JWT, OTP, tài khoản, phân quyền
│       ├── student/         hồ sơ, import, khảo sát thói quen, AcademicSystemPort
│       ├── inventory/       tòa, phòng, giường, loại phòng, kỳ, giá theo kỳ
│       ├── booking/         đơn đăng ký, gia hạn, nhóm bạn, chỉ tiêu
│       ├── payment/         hóa đơn, VietQR, webhook, giao dịch
│       ├── allocation/      thuật toán xếp phòng, bản nháp, commit
│       ├── operations/      check-in/out, đổi phòng, biên bản, cọc
│       ├── utility/         chỉ số công tơ, chia tiền
│       └── jobs/            tác vụ theo ngày (hết hạn giữ chỗ, no-show…)
├── frontend/                React 18 + TypeScript + Vite
├── docker-compose.yml       postgres + backend + frontend (+ mailpit khi dev)
└── docs/
```

**Công nghệ** [Đề xuất]
- Backend: Spring Boot 3, Spring Web, Spring Data JPA, Spring Security (JWT), Flyway, springdoc (Swagger), Testcontainers + JUnit 5.
- Frontend: React + TypeScript + Vite, **Ant Design** (một thư viện UI duy nhất, bỏ Tailwind cho gọn), TanStack Query, React Router.
- Email OTP: gửi qua SMTP; khi dev/demo dùng **Mailpit** (hộp thư giả xem trên web) — không cần email thật.
- **Bỏ** so với Gemini: Spring Batch, Redis, Zustand — không cần ở quy mô này.

**Quy tắc kiến trúc**
- Module gọi nhau qua service công khai, không truy cập repository của module khác.
- Tiền: `NUMERIC(12,0)` (VNĐ) / `BigDecimal` — không dùng `double` cho tiền.
- Thời gian nghiệp vụ lấy từ một bean `java.time.Clock` duy nhất (xem 10.3). Cấm `LocalDate.now()` trực tiếp trong code nghiệp vụ.

## 8. Mô hình dữ liệu (đã sửa lỗi bản Gemini)

### Sửa lỗi chính
1. **Trạng thái giường chỉ là trạng thái vật lý** (`ACTIVE`, `MAINTENANCE`, `STAFF_ONLY`). "Có người ở" **không lưu trên giường** mà suy ra từ `bookings` theo từng kỳ — vì một giường có booking ở nhiều kỳ, lưu `OCCUPIED` trên giường sẽ sai ngay khi mở kỳ sau.
2. Trạng thái booking bổ sung `TRANSFERRED`, `CANCELLED`, `NO_SHOW` (Gemini dùng `TRANSFERRED` trong index nhưng không khai báo).
3. Giới tính đặt ở **phòng** (nguồn sự thật duy nhất), không lặp ở tòa.
4. Giá theo **kỳ** (Summer có thể khác) — tách bảng `term_room_prices`.
5. Tài khoản đăng nhập tách khỏi hồ sơ sinh viên (nhân viên không phải sinh viên).
6. Bản nháp xếp phòng lưu trong DB (JSONB) thay vì Redis.

### Bảng

**Không gian & kỳ**
- `buildings` (id, code, name)
- `room_types` (id, code, name, capacity, elec_quota_kwh_per_bed_month, water_quota_m3_per_bed_month)
- `rooms` (id, building_id, room_type_id, floor, room_number UNIQUE, gender `MALE|FEMALE`, status `ACTIVE|INACTIVE`)
- `bed_spaces` (id, room_id, label, status `ACTIVE|MAINTENANCE|STAFF_ONLY`) — UNIQUE(room_id, label)
- `academic_terms` (id, code UNIQUE `SPRING_2027`…, season `SPRING|SUMMER|FALL`, start_date, end_date, renewal_open_at, renewal_close_at, registration_open_at, registration_close_at, status `DRAFT|OPEN|ACTIVE|CLOSED`, previous_term_id)
- `term_room_prices` (term_id, room_type_id, price) — PK(term_id, room_type_id)
- `system_settings` (key, value) — mức cọc, đơn giá điện/nước, giờ giữ chỗ, trọng số ghép phòng

**Người dùng & sinh viên**
- `students` (id, student_code UNIQUE, email, full_name, gender, cohort, major, academic_status `ACTIVE|RESERVED|DROPPED`, lifestyle JSONB nullable, imported_at)
- `users` (id, email UNIQUE, password_hash nullable, student_id nullable UNIQUE, roles text[], enabled)
- `otp_codes` (id, user_id, code_hash, expires_at, used_at)

**Đăng ký & phân bổ**
- `roommate_groups` (id, code UNIQUE, term_id, room_type_id, gender, leader_student_id)
- `room_applications` (id, student_id, term_id, room_type_id, type `RENEWAL|NEW`, renewal_bed_space_id nullable, group_id nullable, status, hold_expires_at, paid_at, created_at)
  - UNIQUE partial (student_id, term_id) WHERE status IN (`PENDING_PAYMENT`,`PAID_WAITING_ALLOCATION`,`ALLOCATED`,`LATE_PAYMENT_HOLD`)
- `bookings` (id, application_id, student_id, bed_space_id, term_id, check_in_date nullable, check_out_date nullable, status, previous_booking_id nullable)
  - **UNIQUE partial (bed_space_id, term_id) WHERE status IN (`ASSIGNED`,`CHECKED_IN`)** — chốt chặn cuối chống trùng giường
  - `check_in_date` / `check_out_date` = ngày thực tế; điện nước tính theo hai cột này
- `allocation_batches` (id, term_id, room_type_id, gender, status `PREVIEW|COMMITTED|DISCARDED`, result JSONB, created_at, based_on_snapshot)

**Tài chính**
- `invoices` (id, student_id, term_id, application_id nullable, booking_id nullable, type `ROOM_FEE|DEPOSIT|UTILITY|DAMAGE|ROOM_DIFF`, amount, status `UNPAID|PAID|CANCELLED|REFUNDED`, payment_ref UNIQUE, due_at, paid_at)
- `payment_transactions` (id, gateway, gateway_tx_id UNIQUE, amount, content, received_at, invoice_id nullable, result `MATCHED|UNMATCHED|UNDERPAID|LATE`)
- `deposits` (id, student_id, invoice_id, amount, status `HELD|SETTLED`, settled_at)
- `checkout_settlements` (id, booking_id, deposit_id, damage_amount, unpaid_utility_amount, refund_amount, note)

**Vận hành & điện nước**
- `inspection_records` (id, booking_id, kind `CHECK_IN|CHECK_OUT`, items JSONB, photo_paths text[], created_by)
- `utility_readings` (id, room_id, period `YYYY-MM-01`, elec_prev, elec_curr, water_prev, water_curr, elec_price, water_price, status `DRAFT|SPLIT`) — UNIQUE(room_id, period)
- `utility_charges` (id, reading_id, booking_id, days, free_elec, free_water, excess_elec, excess_water, amount, invoice_id)

## 9. Thuật toán

### 9.1 Xếp phòng (chạy theo từng cụm: kỳ × loại phòng × giới tính)

**Đầu vào:** các phòng ACTIVE đúng loại/giới tính, với giường còn trống (giường ACTIVE, chưa có booking hiệu lực kỳ đó, và không bị đơn gia hạn đang chờ thanh toán giữ); các đơn `PAID_WAITING_ALLOCATION` loại `NEW`.

1. **Nhóm bạn trước** — xếp nhóm từ lớn đến nhỏ. Với mỗi nhóm cỡ N, chọn phòng có số giường trống ≥ N và **dư ít nhất** (best-fit), ưu tiên phòng trống hoàn toàn khi dư bằng nhau. Không có phòng → ngoại lệ, không tách nhóm.
2. **Lấp phòng đang có người** (người gia hạn hoặc nhóm vừa xếp) — với mỗi giường trống, chọn sinh viên lẻ có **điểm tương thích trung bình cao nhất** với người đã ở.
3. **Phòng trống còn lại** — [Đề xuất] hạt giống = sinh viên lẻ **thanh toán sớm nhất** (công bằng, có thể giải thích), rồi lấp K−1 chỗ bằng người có điểm trung bình cao nhất với nhóm hiện tại.
4. Còn dư sinh viên (hết giường) → danh sách ngoại lệ.

**Điểm tương thích** (0–100):
```
Q         = các câu hỏi đang active mà CẢ HAI sinh viên đều đã trả lời
lifestyle = 100 × (1 − √(Σ_{q∈Q} w_q·(u_q − v_q)²) / √(Σ_{q∈Q} w_q·4²))   # thang 1–5, w_q = trọng số câu (1–5)
            nếu Q rỗng (một trong hai chưa làm khảo sát, hoặc không có câu chung): lifestyle = 50 (trung tính)
S(u,v)    = W_lifestyle·lifestyle + W_khóa·[cùng khóa]·100 + W_ngành·[cùng ngành]·100     # W tính theo %/100
```
Câu hỏi khảo sát quản lý trên giao diện (lát 2): mọi câu là thang 1–5 có trọng số `w_q`; câu bị vô hiệu hóa bị bỏ qua.
Với 6 câu mặc định, trọng số bằng nhau, công thức trùng với bản cũ `100 × (1 − ‖u − v‖ / √(6 × 4²))`.
Ba trọng số `W` (mặc định 60/25/15) đặt trong `system_settings`.

**Preview → Commit**
- Preview chạy trong bộ nhớ, lưu vào `allocation_batches` kèm báo cáo: tỷ lệ lấp đầy, điểm trung bình, số giường lẻ, danh sách ngoại lệ.
- Commit trong 1 transaction: tạo `bookings` (`ASSIGNED`), đơn → `ALLOCATED`. Nếu dữ liệu đã đổi kể từ preview (đơn mới thanh toán, giường bị khóa…) → từ chối, yêu cầu chạy lại preview. Index unique ở `bookings` là chốt chặn cuối.
- [Đề xuất] Không cho sửa tay trong bản nháp; muốn chỉnh thì sau commit dùng chức năng đổi phòng. (Giảm nhiều độ phức tạp UI.)

Độ phức tạp O(N²) trong mỗi cụm; vài trăm–vài nghìn sinh viên chạy dưới 1 giây.

### 9.2 Chia tiền điện nước (sửa lỗi bản Gemini)

Bản Gemini chỉ tính điện, bỏ quên nước; và đếm cả ngày vào lẫn ngày ra (+1) nên ngày đổi phòng bị tính **hai lần** (ở cả phòng cũ và mới).

**Quy tắc đếm ngày** [Đề xuất]: sinh viên được tính cho ngày *d* của phòng nếu `check_in_date ≤ d < check_out_date` (chưa check-out thì tính tới hết kỳ chốt). Tính theo **đêm ở** → ngày chuyển phòng chỉ thuộc phòng mới.

Với mỗi phòng, mỗi tháng (số ngày tháng = D):
```
d_i          = số ngày ở của booking i trong tháng
Σd           = tổng ngày-người
Định mức miễn phí phòng   Q_e = q_e_giường × Σd / D       (tương tự nước Q_w)
Vượt          E = max(0, (elec_curr − elec_prev) − Q_e)   (tương tự W)
Tiền phòng    T = round(E × giá_điện) + round(W × giá_nước)   (VNĐ)
Chia          T_i = T × d_i / Σd, làm tròn bằng "phần dư lớn nhất":
              lấy phần nguyên, số đồng còn thiếu cộng lần lượt 1đ cho người có phần lẻ lớn nhất
```
→ Σ T_i = T tuyệt đối. Phòng có người ở nhưng không vượt → không sinh hóa đơn. Mỗi T_i > 0 sinh 1 hóa đơn `UTILITY`.

## 10. Tích hợp

### 10.1 FAP / FeID — cổng Adapter
```java
interface AcademicSystemPort {          // student/
  Optional<StudentProfile> findByStudentCode(String code);
}
interface IdentityProvider { ... }      // auth/ — hiện: OTP email; sau: FeID OIDC
```
Hiện tại: `ImportedStudentAdapter` đọc bảng `students` (từ file import). Sau này thêm adapter FAP/FeID theo Spring profile, không sửa lõi.

**Import:** file Excel/CSV cột cố định (MSSV, họ tên, email, giới tính, khóa, ngành, trạng thái). Upsert theo MSSV; trả báo cáo số dòng thêm/cập nhật/lỗi kèm lý do. Sinh viên đổi sang `RESERVED`/`DROPPED` mà đang ở → tạo yêu cầu check-out bắt buộc.

### 10.2 VietQR & webhook
- Mã nội dung chuyển khoản: `CS` + mã hóa đơn, không ký tự đặc biệt (vd `CSINV000842`).
- Ảnh QR: `img.vietqr.io` với số tài khoản, số tiền, nội dung — chỉ là URL, không cần API key.
- Webhook từ dịch vụ trung gian (SePay hoặc Casso — [Đề xuất] SePay vì có gói miễn phí): **bắt buộc kiểm tra khóa bí mật/chữ ký** trong header; sai → 401.
- Idempotent: `gateway_tx_id` UNIQUE; khóa hóa đơn `SELECT … FOR UPDATE`.
- Demo không có ngân hàng thật: profile `demo` có nút **"Giả lập đã chuyển khoản"** gọi cùng service xử lý webhook (đi qua đúng logic thật).

### 10.3 Thời gian nghiệp vụ & DemoClock
- Mọi code nghiệp vụ lấy thời gian từ bean `Clock`. Prod: `Clock.system(Asia/Ho_Chi_Minh)`. Profile `demo`: clock có thể tua (offset lưu DB để khởi động lại không mất).
- JWT, OTP dùng giờ thật → tua thời gian không làm đăng xuất.
- **Tác vụ theo ngày** (`jobs/`): hết hạn giữ chỗ, mở/đóng kỳ, cảnh báo & xử lý no-show. Mỗi tác vụ ghi lại "đã chạy tới ngày nào". Scheduler thật chạy mỗi phút; tua thời gian thì chạy lần lượt **từng ngày** bị bỏ qua, nên không sự kiện nào bị nhảy cóc.
- Tác vụ hết hạn giữ chỗ chạy theo giờ (so `hold_expires_at` với `clock`).

## 11. API — nguyên tắc
- `/api/v1/...`, JSON, JWT Bearer, phân quyền `@PreAuthorize`.
- Lỗi trả theo một định dạng: `{ code, message, details }`; nghiệp vụ sai → 409/422, không phải 500.
- Danh sách endpoint chi tiết viết trong đặc tả từng lát (không liệt kê trước ở đây để tránh lệch).

## 12. Các lát (thứ tự làm) & tiêu chí xong

| # | Lát | Xong khi |
|---|---|---|
| 0 | **Khung dự án** | Repo backend + frontend + docker-compose chạy; đăng nhập nhân viên bằng email/mật khẩu; Flyway; CI chạy test; Swagger |
| 1 | **Không gian & kỳ** | Quản lý CRUD tòa/phòng/giường/loại phòng; sơ đồ phòng theo tầng; tạo kỳ, nhân bản giá từ kỳ trước; dữ liệu mẫu Tân Uyên |
| 2 | **Sinh viên & đăng nhập OTP** | Import Excel có báo cáo lỗi; sinh viên đăng nhập MSSV + OTP (Mailpit); khảo sát thói quen |
| 3 | **Đăng ký theo loại phòng** | Xem loại phòng + suất còn lại; tạo đơn giữ chỗ 24h; nhóm bạn; gia hạn giữ giường cũ; **test 20 luồng tranh 5 suất → đúng 5 thành công** |
| 4 | **Thanh toán VietQR** | Hóa đơn + QR; webhook có xác thực, idempotent; thiếu/thừa/trễ xử lý đúng 6.4; nút giả lập chuyển khoản |
| 5 | **DemoClock & tác vụ ngày** | Tua N ngày; đơn quá hạn tự `EXPIRED`, trả suất; thanh công cụ tua trên giao diện quản lý |
| 6 | **Xếp phòng** | Preview có báo cáo; commit an toàn; sinh viên thấy phòng/giường/bạn cùng phòng; test thuật toán (nhóm không bị tách, không vượt sức chứa) |
| 7 | **Check-in/out & đổi phòng** | Biên bản tài sản có ảnh; đổi phòng tách booking; check-out tính hoàn cọc |
| 8 | **Điện nước** | Nhập chỉ số; chia tiền; hóa đơn; test làm tròn khớp từng đồng, ca đổi phòng giữa tháng |
| 9 | **Dashboard & hoàn thiện demo** | Tỷ lệ lấp đầy, doanh thu, công nợ; kịch bản demo 15 phút chạy trơn |
| + | Phần cộng (tùy sức) | k6 chịu tải → bảo trì → kỷ luật → mobile/AI |

Mỗi lát: senior viết **đặc tả lát** (quy tắc, trạng thái, API, màn hình, ngoại lệ) → **BA duyệt** → code + test → demo cho BA.

## 13. Kiểm thử
- Test tích hợp với PostgreSQL thật (Testcontainers) cho mọi thứ dính khóa, index, tiền.
- Test đơn vị thuần cho thuật toán xếp phòng và chia điện nước (không cần DB).
- Mỗi lát có ít nhất một test cho luồng chính và các ngoại lệ đã nêu trong đặc tả lát.

## 14. Câu hỏi mở cho BA (hỏi khi tới lát liên quan)
1. Kỳ Summer: có giữ giường cho sinh viên nghỉ hè để gia hạn sang Fall? (lát 3)
2. Hoàn tiền phòng khi rời giữa kỳ / no-show / bảo lưu: quy tắc nào? (lát 7)
3. Đổi sang loại phòng khác giá giữa kỳ: có tính chênh lệch? (lát 7)
4. Mức cọc, đơn giá điện nước, định mức theo loại phòng: số liệu thật của Tân Uyên hay số giả lập? (lát 1)
5. Các loại phòng thật ở Tân Uyên (3/4/6/8 giường? có/không điều hòa?) (lát 1)

## 15. Các quyết định senior tự đưa ra (BA kiểm tra)
- Chỉ tiêu tính động từ trạng thái giường, không có bảng chỉ tiêu riêng.
- Giữ chỗ 24h; trả trễ mà còn suất thì khôi phục đơn.
- Cọc thu một lần, giữ qua các kỳ liên tiếp.
- Hạt giống phòng trống = người thanh toán sớm nhất.
- Không sửa tay bản nháp xếp phòng.
- Điện nước tính theo đêm ở (ngày chuyển thuộc phòng mới); làm tròn phần dư lớn nhất.
- Ant Design thay Tailwind; không Redis, không Spring Batch; OTP qua Mailpit khi demo; SePay cho webhook.
