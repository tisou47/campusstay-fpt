# Lát 2 — Sinh viên, Đăng nhập OTP & Khảo sát thói quen: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md) (mục 5, 6.1, 8, 9.1, 10.1, 12 lát 2)
- Lát trước: [lát 1](2026-12-09-lat-1-khong-gian-ky-hoc.md) (đã merge)
- Trạng thái: BA đã duyệt (2026-12-09), bàn giao để code

## 1. Mục đích

Đưa sinh viên vào hệ thống. Sinh viên đăng nhập bằng MSSV và mã OTP gửi qua email, rồi làm khảo sát thói quen. Kết quả khảo sát dùng để ghép phòng ở lát 6.

Lát này giữ nguyên nguyên tắc BA đã chốt ở lát 1: **không gắn cứng số liệu nghiệp vụ**. Sinh viên được nhập từ file và sửa được trên giao diện. Câu hỏi khảo sát quản lý được trên giao diện, không viết cứng trong code.

**Xong khi** đi trọn được luồng sau trên giao diện:
1. Quản lý nhập file Excel danh sách sinh viên, xem trước kết quả và báo lỗi từng dòng, rồi xác nhận nhập.
2. Một sinh viên trong danh sách nhập MSSV, nhận mã OTP trong Mailpit và đăng nhập được.
3. Sinh viên làm khảo sát, sau đó sửa lại câu trả lời.
4. Quản lý thêm hoặc sửa câu hỏi khảo sát.

Mọi quy tắc ở mục 8 đều phải có test.

## 2. Phạm vi

**Có:**
- Hồ sơ sinh viên: nhập từ Excel/CSV (xem trước rồi xác nhận), tạo/sửa/xóa từng sinh viên, tìm kiếm.
- Tài khoản sinh viên được tạo tự động khi có hồ sơ.
- Đăng nhập bằng MSSV + OTP qua email.
- Cổng sinh viên: trang chủ, hồ sơ, khảo sát.
- Quản lý câu hỏi khảo sát.

**Không làm ở lát này:**
- Đăng ký phòng (lát 3).
- Bắt check-out khi sinh viên chuyển sang bảo lưu hoặc thôi học (lát 7). Lát này chỉ lưu trạng thái.
- Kết nối FAP/FeID thật. Chỉ chuẩn bị chỗ cắm `AcademicSystemPort`, theo thiết kế tổng thể mục 10.1.
- Quản lý tài khoản nhân viên.

## 3. Quyền

| Chức năng | Xem | Thêm/Sửa/Xóa/Nhập |
|---|---|---|
| Hồ sơ sinh viên | mọi nhân viên | `SUPER_ADMIN`, `DORM_MANAGER` |
| Câu hỏi khảo sát | mọi nhân viên | `DORM_MANAGER` |
| Câu trả lời khảo sát của một sinh viên | `DORM_MANAGER` | không ai (chỉ sinh viên đó sửa) |
| Cổng sinh viên `/api/v1/me/**` | chỉ `STUDENT`, chỉ dữ liệu của mình | |

Đây là lần đầu `SUPER_ADMIN` có quyền nghiệp vụ. Lý do: bảng vai trò trong thiết kế tổng thể giao việc "import sinh viên" cho vai trò này.

## 4. Hồ sơ sinh viên — `students`

Các cột: `id, student_code UNIQUE, email, full_name, gender (MALE|FEMALE), cohort, major, academic_status (ACTIVE|RESERVED|DROPPED), lifestyle JSONB null, lifestyle_updated_at, imported_at, created_at, updated_at`

- **MSSV (`student_code`):**
  - Viết HOA và bỏ khoảng trắng hai đầu.
  - Định dạng `^[A-Z]{2}\d{6}$` (ví dụ `SE180123`). **[BA chốt]** 2 chữ cái đầu là mã ngành, 2 số tiếp theo là khóa: `SE18…` nghĩa là ngành Software Engineering, khóa 18. Biểu thức này nằm trong `SettingKey` `STUDENT_CODE_PATTERN`, sửa được ở màn Cấu hình mà không cần code.
  - Không sửa được sau khi tạo.
- **Email:**
  - Chuẩn hóa như email nhân viên (trim, chữ thường).
  - Duy nhất trên **toàn bộ tài khoản**, tính cả nhân viên.
  - **[Đề xuất]** Không bắt buộc đuôi `@fpt.edu.vn`, để demo gửi được tới email bất kỳ.
- **Khóa (`cohort`)** và **ngành (`major`)** suy ra từ MSSV. Ví dụ `SE180123` cho ngành `SE`, khóa `K18`.
  - Khi tạo hoặc nhập mà để trống hai trường này thì tự điền theo MSSV.
  - Nhập khác MSSV thì giữ giá trị đã nhập, vì sinh viên có thể chuyển ngành. Bản xem trước khi nhập file hiện **cảnh báo** cho các dòng này, nhưng không tính là lỗi.
  - Nếu quản lý đổi `STUDENT_CODE_PATTERN` sang dạng không còn theo quy ước trên thì bỏ phần suy ra, hai trường này thành bắt buộc nhập.
  - **[Đề xuất]** Chưa làm danh mục ngành riêng. Ghép phòng chỉ cần so "cùng ngành hay không".
- **Tài khoản đi kèm:**
  - Tạo sinh viên thì tạo luôn một dòng `users`: `role = STUDENT`, `student_id` trỏ về hồ sơ, không có mật khẩu, email lấy từ hồ sơ.
  - Sửa email trong hồ sơ thì email tài khoản đổi theo, trong cùng transaction.
- **Xóa:** chỉ xóa cứng được khi sinh viên chưa có dữ liệu nghiệp vụ nào tham chiếu tới. Lát này chưa có đơn đăng ký nên luôn xóa được, nhưng câu truy vấn phải viết sẵn chỗ để lát 3 thêm điều kiện. Xóa hồ sơ thì xóa luôn tài khoản và các mã OTP.
- **Trạng thái học tập:**
  - Sinh viên `DROPPED` **không đăng nhập được**: tài khoản bị khóa (`enabled = false`), token đang dùng bị từ chối ngay (cơ chế đã có từ lát 1).
  - `ACTIVE` và `RESERVED` đăng nhập được.
  - Điều kiện được đăng ký phòng (phải `ACTIVE`) kiểm tra ở lát 3.
  - Đổi về `ACTIVE` hoặc `RESERVED` thì mở khóa tài khoản.

### 4.1 Nhập từ file

- **Định dạng file:** `.xlsx` (Apache POI) hoặc `.csv` (UTF-8, có BOM hoặc không). Tối đa 5 MB và 5.000 dòng dữ liệu.
- **Cột cố định, theo thứ tự**, với dòng 1 là tiêu đề: `MSSV, Họ tên, Email, Giới tính, Khóa, Ngành, Trạng thái`. Hai cột Khóa và Ngành được để trống; khi trống thì suy ra từ MSSV. Báo cáo có thêm `warnings: [{ row, column, value, message }]`.
  - Có nút **tải file mẫu** (`GET /admin/students/import-template`).
  - Giới tính nhận `Nam/Nữ/MALE/FEMALE`, không phân biệt hoa thường.
  - Trạng thái nhận `ACTIVE/RESERVED/DROPPED` hoặc `Đang học/Bảo lưu/Thôi học`. Để trống: sinh viên mới thì là `ACTIVE`; sinh viên đã có thì **giữ nguyên trạng thái hiện tại** và tài khoản giữ nguyên khóa/mở (sinh viên `DROPPED` không bị mở lại). *(BA chốt 2026-12-09)*
- **Hai bước:**
  1. `POST /admin/students/import?dryRun=true`: không ghi gì vào DB, trả về báo cáo.
  2. `POST /admin/students/import?dryRun=false` với **cùng file**: ghi vào DB và trả về báo cáo cùng định dạng.
- **Báo cáo:** gồm `{ total, created, updated, unchanged, errors: [{ row, column, value, message }] }`.
- **Quy tắc mỗi dòng:**
  - Ghép bản ghi cũ theo MSSV (upsert).
  - Dòng lỗi thì bỏ qua, các dòng đúng vẫn được nhập. **[Đề xuất]** Cách này hợp với file vài nghìn dòng hơn là cả file thất bại vì một dòng.
  - Báo lỗi nếu MSSV trùng ngay trong file.
  - Báo lỗi nếu email đã thuộc về một tài khoản khác.
  - Báo lỗi nếu thiếu cột bắt buộc.
- **Lỗi cấp file** thì trả 422 `INVALID_FILE` và không nhập gì. Gồm: sai định dạng, thiếu hoặc sai thứ tự tiêu đề, vượt giới hạn kích thước hoặc số dòng.
- Toàn bộ lần nhập chạy trong **một transaction**. Sự cố hệ thống giữa chừng thì không dòng nào được nhập.

### 4.2 Chỗ cắm hệ thống học vụ
- `AcademicSystemPort.findByStudentCode(code)` trả về `Optional<StudentProfile>`.
- Bản hiện tại là `ImportedStudentAdapter`, đọc từ bảng `students`.
- Lát 3 sẽ dùng port này để kiểm tra điều kiện đăng ký.

## 5. Đăng nhập OTP

**Luồng:**
1. `POST /api/v1/auth/otp/request { studentCode }`
   - Luôn trả **202** với cùng một nội dung: "Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn." Như vậy không ai dò được MSSV nào tồn tại.
   - Nếu MSSV tồn tại và tài khoản đang mở: tạo mã 6 chữ số ngẫu nhiên (`SecureRandom`), lưu **hash** của mã vào `otp_codes`, rồi gửi email.
2. `POST /api/v1/auth/otp/verify { studentCode, code }`
   - Đúng mã: trả token theo định dạng giống `/auth/login`.
   - Sai mã hoặc mã hết hạn: 401 `INVALID_OTP`.

**Quy tắc:**

| Quy tắc | Giá trị |
|---|---|
| Hạn dùng của mã | 5 phút |
| Số lần dùng | 1 lần |
| Mã còn hiệu lực | chỉ mã mới nhất; xin mã mới thì mã cũ hết hiệu lực |
| Sai mã | tối đa 5 lần cho mỗi mã; đến lần thứ 5 thì mã hủy, phải xin mã mới |
| Xin mã | tối đa 1 lần / 60 giây và 5 lần / giờ cho mỗi MSSV |

- Gọi quá giới hạn xin mã vẫn trả 202 giống hệt, nhưng không gửi email và ghi log cảnh báo. Trả 429 sẽ lộ việc MSSV tồn tại.
- Các thông số này là **tham số bảo mật**, đặt trong `application.yml` (`app.otp.*`), không đưa lên màn Cấu hình nghiệp vụ.
- Hạn dùng của mã tính theo **giờ thật**, không theo đồng hồ nghiệp vụ. Thiết kế tổng thể mục 10.3 quy định như vậy, để tua thời gian khi demo không làm hỏng đăng nhập.
- **Gửi mail:**
  - Dùng Spring Mail tới Mailpit (`localhost:1025`, đã có trong docker-compose).
  - Tiêu đề: "Mã đăng nhập CampusStay: 123456". Nội dung ghi rõ hạn 5 phút.
  - Nếu gửi lỗi: ghi log lỗi nhưng API vẫn trả 202.
- Bảng `otp_codes` dùng các cột `id, user_id, code_hash, expires_at, used_at, attempts, created_at`. Thêm index trên `(user_id, created_at)`.

## 6. Khảo sát thói quen

### 6.1 Câu hỏi — `survey_questions` (quản lý trên giao diện)

**Các cột:** `id, code UNIQUE, text, low_label, high_label, weight (1–5), sort_order, active`

**Dạng câu hỏi:**
- Mọi câu đều là thang **1–5**, với nhãn hai đầu thang. Ví dụ: "Giờ đi ngủ", 1 = "Trước 22h", 5 = "Sau 1h sáng".
- **[Đề xuất]** Chỉ dùng thang 1–5, không có câu chọn nhiều đáp án. Thuật toán ghép phòng (thiết kế tổng thể mục 9.1) đo khoảng cách giữa hai câu trả lời, nên chỉ cần một dạng câu là xử lý chung được.

**Ghép phòng ở lát 6:** công thức lifestyle được tổng quát hóa thành khoảng cách Euclid có trọng số, chuẩn hóa trên **các câu đang active mà cả hai sinh viên đều đã trả lời**. Nếu hai người không có câu chung nào thì điểm là 50 (trung tính). Lát này chỉ cần ghi công thức vào thiết kế tổng thể mục 9.1, chưa phải viết code.

**Dữ liệu ban đầu:** migration chèn sẵn 6 câu mặc định. Quản lý sửa hoặc xóa thoải mái. BA đã duyệt đặc tả; nội dung 6 câu dùng tạm và sửa được trên giao diện:

| code | Câu hỏi | 1 | 5 |
|---|---|---|---|
| `SLEEP_TIME` | Bạn thường đi ngủ lúc nào? | Trước 22h | Sau 1h sáng |
| `WAKE_TIME` | Bạn thường thức dậy lúc nào? | Trước 6h | Sau 9h |
| `CLEANLINESS` | Mức độ gọn gàng của bạn? | Rất bừa bộn | Rất ngăn nắp |
| `NOISE` | Bạn chịu được tiếng ồn trong phòng tới đâu? | Cần yên tĩnh tuyệt đối | Không để ý |
| `GUESTS` | Bạn có hay mời bạn bè tới phòng? | Không bao giờ | Rất thường xuyên |
| `STUDY_IN_ROOM` | Bạn học bài ở phòng nhiều không? | Hầu như không | Gần như mỗi tối |

**Sửa và xóa câu hỏi:**
- Sửa nội dung, nhãn hay trọng số thì câu trả lời cũ vẫn giữ nguyên.
- Câu đã có người trả lời thì không xóa được: trả 409 `IN_USE` và gợi ý vô hiệu hóa.
- Câu bị vô hiệu hóa thì ẩn khỏi form, và bị bỏ qua khi tính điểm.

### 6.2 Câu trả lời
- Lưu trong `students.lifestyle` dạng JSONB, ví dụ `{ "SLEEP_TIME": 4, "CLEANLINESS": 2 }`, kèm `lifestyle_updated_at` lấy từ `Clock`.
- **Gửi câu trả lời:** `PUT /api/v1/me/survey` với `{ answers: { code: 1..5 } }`.
  - Phải trả lời **đủ mọi câu đang active**. Thiếu câu thì 422 kèm danh sách câu thiếu.
  - Code câu hỏi không tồn tại, hoặc giá trị ngoài 1–5, thì 422.
- Sinh viên sửa câu trả lời bất cứ lúc nào. Lát 6 sẽ quyết định có khóa khảo sát khi đã chạy xếp phòng hay không.
- Thêm câu mới sau khi sinh viên đã làm khảo sát: trang chủ sinh viên hiện nhắc "Có câu hỏi mới".

## 7. API & giao diện

### 7.1 API

| Method | Đường dẫn | Ghi chú |
|---|---|---|
| POST | `/auth/otp/request` · `/auth/otp/verify` | công khai |
| GET/POST | `/admin/students?q=&cohort=&major=&gender=&status=&page=&size=` | `q` tìm theo MSSV, tên, email |
| GET/PUT/DELETE | `/admin/students/{id}` | |
| POST | `/admin/students/import?dryRun=` | `multipart/form-data`, field `file` |
| GET | `/admin/students/import-template` | file `.xlsx` |
| GET/POST | `/admin/survey-questions` | |
| PUT/DELETE | `/admin/survey-questions/{id}` | |
| GET | `/me/profile` | hồ sơ của chính mình |
| GET/PUT | `/me/survey` | GET trả câu hỏi đang active kèm câu trả lời hiện có |

Tất cả đường dẫn trên nằm dưới `/api/v1`.

### 7.2 Giao diện

- **Trang đăng nhập** có 2 tab:
  - **Sinh viên:** nhập MSSV → bấm "Gửi mã" → nhập 6 số. Nút "Gửi lại" đếm ngược 60 giây.
  - **Nhân viên:** form email và mật khẩu như hiện có.
- **Cổng sinh viên** dùng layout riêng `/student`, giao diện thân thiện trên điện thoại:
  - Trang chủ: lời chào, trạng thái khảo sát.
  - Hồ sơ: chỉ xem.
  - Khảo sát: mỗi câu là một thanh chọn 1–5, có nhãn hai đầu.
  - Tài khoản `STUDENT` truy cập trang nhân viên thì bị chuyển về `/student`, và ngược lại.
- **Nhân viên — Sinh viên:**
  - Bảng có bộ lọc và form thêm/sửa.
  - Nút **Nhập từ file**: chọn file → bảng xem trước (số tạo mới/cập nhật/không đổi, danh sách lỗi theo dòng) → nút "Xác nhận nhập". Nút này bị khóa khi file không có dòng hợp lệ nào.
  - Trang chi tiết sinh viên hiện câu trả lời khảo sát, chỉ với `DORM_MANAGER`.
- **Nhân viên — Câu hỏi khảo sát:** bảng có thể kéo để sắp xếp thứ tự, kèm form thêm/sửa.

## 8. Test bắt buộc

Các test chạy tích hợp trên PostgreSQL thật, trừ chỗ ghi khác.

1. **Nhập file khi xem trước:** file có dòng đúng, dòng sai giới tính, dòng trùng MSSV trong file, dòng email trùng nhân viên. Báo cáo đúng số dòng và đúng vị trí dòng/cột lỗi. DB không thay đổi.
1b. **Suy ra khóa và ngành:** dòng `SE180123` để trống Khóa/Ngành thì lưu `SE`/`K18`. Dòng ghi Ngành `AI` với MSSV `SE…` thì lưu `AI` và có 1 cảnh báo.
2. **Nhập thật cùng file đó:** các dòng đúng được tạo, kèm tài khoản `STUDENT`. Nhập lại lần 2 thì đúng số `unchanged`/`updated`.
3. **Lỗi cấp file:** sai tiêu đề hoặc vượt số dòng trả 422 `INVALID_FILE` và không nhập gì. Test cả file `.csv` UTF-8 có dấu tiếng Việt.
4. **Đổi sang `DROPPED`:** tài khoản bị khóa, token cũ bị 401, xin OTP không gửi mail. Đổi lại `ACTIVE` thì đăng nhập được.
5. **OTP thành công:** xin mã → đọc mã từ mail giả (`GreenMail` hoặc mock `JavaMailSender`) → verify đúng → nhận token có role `STUDENT`. Dùng lại mã đó lần 2 thì 401.
6. **MSSV không tồn tại:** xin mã trả 202 với nội dung giống hệt trường hợp MSSV tồn tại, và không gửi mail nào.
7. **Sai mã 5 lần:** mã hủy, nên nhập đúng mã sau đó vẫn 401. Mã quá 5 phút thì 401 (dùng clock giả cho OTP).
8. **Xin mã quá giới hạn:** xin 2 lần trong 60 giây thì chỉ 1 mail. Lần thứ 6 trong giờ thì không gửi mail.
9. **Sau khi xin mã mới:** mã cũ không dùng được nữa.
10. **Khảo sát:** thiếu câu thì 422 kèm danh sách. Giá trị 0 hoặc 6 thì 422. Code lạ thì 422. Gửi đủ thì lưu được, GET trả lại đúng câu trả lời.
11. **Câu hỏi khảo sát:** xóa câu đã có người trả lời thì 409 `IN_USE`. Câu bị vô hiệu hóa không còn trong GET `/me/survey`.
12. **Phân quyền:**
    - Sinh viên gọi `/admin/**` thì 403.
    - Nhân viên gọi `/me/survey` thì 403.
    - Sinh viên A không đọc được dữ liệu của B: không có endpoint nào nhận id sinh viên ở phía `/me`.
    - `DORM_STAFF` sửa sinh viên thì 403.
13. **Sửa email:** email tài khoản đổi theo. Email trùng với tài khoản khác thì 409.

## 9. Dữ liệu mẫu (profile `demo`)

- Thêm vào `db/demo`: khoảng 60 sinh viên giả, chia nam/nữ, khóa K17–K20, vài ngành.
- Khoảng 1/3 số sinh viên đã làm khảo sát với câu trả lời ngẫu nhiên.
- Có 2 sinh viên `RESERVED` và 1 sinh viên `DROPPED`.
- Email dạng `sv001@demo.campusstay.local`. Mailpit nhận mọi email nên đăng nhập demo được.
- Ghi chú rõ: **dữ liệu giả lập**.

## 10. Quyết định senior (BA kiểm tra)

1. OTP luôn trả 202 với cùng một nội dung, kể cả khi bị giới hạn, để không ai dò được MSSV.
2. Thông số OTP để trong file cấu hình kỹ thuật, không đưa lên màn Cấu hình nghiệp vụ. Định dạng MSSV thì đưa lên, vì đó là quy tắc nghiệp vụ.
3. Nhập file theo cách bỏ qua dòng lỗi, có bước xem trước. Không chọn cách cả file thất bại vì một dòng.
4. Câu hỏi khảo sát chỉ có một dạng thang 1–5, kèm trọng số.
5. Sinh viên `RESERVED` vẫn đăng nhập được, để xem hóa đơn và lịch sử. `DROPPED` bị khóa.
6. Không bắt email phải có đuôi `@fpt.edu.vn`.
