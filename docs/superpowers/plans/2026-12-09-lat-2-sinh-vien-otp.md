# Lát 2 — Sinh viên, Đăng nhập OTP & Khảo sát thói quen: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đưa sinh viên vào hệ thống (nhập file, sửa trên giao diện), cho sinh viên đăng nhập bằng MSSV + OTP email và làm khảo sát thói quen có câu hỏi quản lý trên giao diện.

**Architecture:** Module mới `student` (hồ sơ, nhập file, `AcademicSystemPort`, khảo sát, cổng `/me`) dưới `vn.edu.fpt.campusstay`; OTP nằm trong `auth`. Entity JPA cho `students` và `survey_questions` (khóa ngoại dạng `Long`); cột `students.lifestyle` (JSONB) **không** map vào entity mà đọc/ghi bằng `JdbcClient` + Jackson để khỏi phụ thuộc format mapper của Hibernate. Mail đi qua `JavaMailSender` (Spring Mail → Mailpit).

**Tech Stack:** như lát 1, thêm `spring-boot-starter-mail` và Apache POI (`poi-ooxml`) để đọc/ghi `.xlsx`. CSV tự đọc (bộ tách CSV nhỏ có unit test), không thêm thư viện.

**Spec:** `docs/superpowers/specs/2026-12-09-lat-2-sinh-vien-otp.md` (đọc cùng thiết kế tổng thể mục 5, 6.1, 8, 9.1, 10.1, 10.3).

## Global Constraints

- Lỗi luôn là `ApiError {code, message, details}`. Bean Validation → 400 `VALIDATION_ERROR`; quy tắc nghiệp vụ → 409/422; id không có → 404 `NOT_FOUND`.
- Giờ nghiệp vụ (`lifestyle_updated_at`, `imported_at`) lấy từ bean `Clock`. OTP (hạn, giới hạn xin mã) dùng **giờ thật** (`Clock.systemUTC()` riêng trong `OtpService`, test thay được).
- MSSV: `trim().toUpperCase()`, khớp toàn bộ với `SettingKey.STUDENT_CODE_PATTERN` (mặc định `^[A-Z]{2}\d{6}$`), không sửa sau khi tạo.
- Email: `UserAccount.normalizeEmail`, duy nhất trên toàn bộ `users` (index `lower(email)` đã có).
- Quyền: đọc `/admin/**` mọi nhân viên (luật URL sẵn có); ghi sinh viên `hasAnyRole('SUPER_ADMIN','DORM_MANAGER')`; ghi câu hỏi `hasRole('DORM_MANAGER')`; `/api/v1/me/**` chỉ `STUDENT`.
- Thông số OTP ở `application.yml`: `app.otp.ttl=PT5M`, `max-attempts=5`, `resend-interval=PT60S`, `max-per-hour=5`.
- Nhập file: `.xlsx` hoặc `.csv` UTF-8 (BOM hoặc không), ≤ 5 MB, ≤ 5.000 dòng dữ liệu; tiêu đề đúng thứ tự `MSSV, Họ tên, Email, Giới tính, Khóa, Ngành, Trạng thái`.
- Text giao diện, thông báo lỗi: tiếng Việt. Định danh code: tiếng Anh.

## Quyết định khi đặc tả im lặng (ghi vào PR)

1. Suy ra khóa/ngành **theo từng MSSV**: nếu MSSV bắt đầu bằng `^[A-Z]{2}\d{2}` thì suy ra (`SE18…` → `SE`/`K18`), không thì hai trường bắt buộc nhập. Đổi `STUDENT_CODE_PATTERN` sang dạng khác tự động rơi vào nhánh "bắt buộc nhập".
2. MSSV (hoặc email) trùng trong file: **mọi** dòng trùng đều báo lỗi, không dòng nào được nhập (không đoán dòng nào đúng).
3. Mã câu hỏi khảo sát không sửa được sau khi tạo (câu trả lời lưu theo mã).
4. Gửi câu trả lời: chỉ nhận mã của câu **đang active**; câu trả lời cũ cho câu đã vô hiệu hóa được giữ (gộp, không xóa) để bật lại không mất dữ liệu.
5. Kéo-thả sắp xếp câu hỏi dùng `PUT /{id}` cho từng câu đổi thứ tự, không thêm endpoint.
6. `GET /admin/students/{id}` chỉ trả `lifestyle` khi người gọi có `DORM_MANAGER`; người khác nhận `null`.
7. Mã OTP lưu hash BCrypt (dùng `PasswordEncoder` có sẵn).

## Review Focus

1. File `.csv` lưu từ Excel có BOM và dấu tiếng Việt dạng tổ hợp (NFD) ở tiêu đề → vẫn nhận đúng tiêu đề. → test Task 3 (`csv_withBomAndVietnamese`).
2. File > 5 MB bị Spring chặn trước khi vào controller → phải là 422 `INVALID_FILE`, không 500. → test Task 3 (`tooLarge_returns422`).
3. Sai mã OTP phải **lưu** số lần sai dù request trả 401 (transaction không được rollback). → test 7 Task 4.
4. Đổi email sinh viên sang email trùng (khác hoa thường) với nhân viên → 409 `DUPLICATE_EMAIL`, không 500 vì vi phạm index. → test 13 Task 2.
5. Gửi `3.5` cho một câu khảo sát → 422, không bị Jackson cắt thành 3. → test 10 Task 5.

---

### Task 1: Nền — migration, cấu hình chuỗi, phụ thuộc, mail giả trong test

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__students_otp_survey.sql`
- Modify: `backend/pom.xml` (`spring-boot-starter-mail`, `org.apache.poi:poi-ooxml:5.4.1`)
- Modify: `application.yml` (`spring.mail.host/port` = `localhost`/`1025`, `spring.servlet.multipart.max-file-size=5MB`, `max-request-size=6MB`, `app.otp.*`)
- Modify: `settings/SettingType.java` (+`TEXT`), `settings/SettingKey.java` (+`STUDENT_CODE_PATTERN`, group `STUDENTS`), `settings/SettingsService.java`
- Modify test: `IntegrationTest.java` (`@MockitoBean JavaMailSender mailSender` dùng chung → một context), `settings/SettingsIT.java`

**Interfaces — Produces:**
- Bảng: `students(id, student_code VARCHAR(20) UNIQUE, email, full_name, gender CHECK MALE|FEMALE, cohort VARCHAR(10), major VARCHAR(10), academic_status CHECK ACTIVE|RESERVED|DROPPED, lifestyle JSONB, lifestyle_updated_at, imported_at, created_at, updated_at, updated_by)`; FK `users.student_id → students(id)`; `otp_codes(id, user_id FK ON DELETE CASCADE, code_hash, expires_at, used_at, attempts INT DEFAULT 0, created_at)` + index `(user_id, created_at)`; `survey_questions(id, code UNIQUE, text, low_label, high_label, weight CHECK 1..5, sort_order, active, created_at, updated_at, updated_by)` + 6 câu mặc định của spec mục 6.1 (sort_order 10..60, weight 1).
- `SettingsService.getString(SettingKey): String`. `SettingView.value` thành `Object` (số → `BigDecimal`, `TEXT` → `String`); `min/max` = `null` với `TEXT`. Giá trị `TEXT`: phải là chuỗi không rỗng, ≤ 200 ký tự, biên dịch được thành regex, không thì 422 `INVALID_SETTINGS`.

- [ ] **Step 1:** Test trong `SettingsIT`: `studentCodePattern_isText` (GET có key `STUDENT_CODE_PATTERN`, `type=TEXT`, `value="^[A-Z]{2}\\d{6}$"`), `studentCodePattern_invalidRegex_returns422` (`"[A-Z"` → 422). Sửa `hasSize(8)` → 9. Chạy → FAIL.
- [ ] **Step 2:** Migration + cấu hình + thay đổi settings. `./mvnw verify` → PASS toàn bộ.
- [ ] **Step 3: Commit** `feat(settings): cấu hình chuỗi STUDENT_CODE_PATTERN, migration lát 2`

### Task 2: Hồ sơ sinh viên — CRUD, tài khoản đi kèm, trạng thái

**Files:**
- Create (package `student`): `Student`, `StudentRepository`, `AcademicStatus`, `StudentCodes` (chuẩn hóa, kiểm tra pattern, suy ra khóa/ngành), `StudentService`, `StudentController`, `StudentUsage`, `AcademicSystemPort`, `StudentProfile`, `ImportedStudentAdapter`
- Modify: `auth/UserAccount.java` (`static UserAccount student(String email, long studentId)`, `setEmail`, `setEnabled`, `getStudentId`), `auth/UserAccountRepository.java` (`findByStudentId`)
- Test: `student/StudentTestBase.java` (truncate `students, otp_codes` + xóa user `STUDENT`), `student/StudentIT.java`, `student/StudentCodesTest.java` (unit)

**Interfaces — Produces:**
- `StudentCodes.normalize(String): String`; `StudentCodes.derive(String code): Optional<Derived(String major, String cohort)>` theo regex `^([A-Z]{2})(\d{2})`.
- `GET /admin/students?q&cohort&major&gender&status&page=0&size=50` → `PageResult<StudentView>`; `StudentView(id, studentCode, email, fullName, gender, cohort, major, academicStatus, surveyDone, lifestyle (Map<String,Integer>|null), lifestyleUpdatedAt, importedAt)`; danh sách luôn `lifestyle=null`.
- `POST /admin/students` `{studentCode, fullName, email, gender, cohort?, major?, academicStatus?}` → 201; `PUT /admin/students/{id}` cùng body (`studentCode` bỏ qua); `DELETE` → 204.
- Lỗi: MSSV sai dạng → 422 `INVALID_STUDENT_CODE`; thiếu khóa/ngành khi không suy ra được → 422 `COHORT_MAJOR_REQUIRED`; MSSV trùng → 409 `DUPLICATE_STUDENT_CODE`; email trùng tài khoản khác → 409 `DUPLICATE_EMAIL`; `StudentUsage.isReferenced(id)` true → 409 `IN_USE`.
- `StudentService.applyAccount(Student)`: email tài khoản = email hồ sơ; `enabled = status != DROPPED`.
- `AcademicSystemPort.findByStudentCode(String): Optional<StudentProfile>`.

- [ ] **Step 1: Test fail** — `StudentIT`: `create_derivesCohortMajor_andCreatesStudentAccount`; test 13 `updateEmail_changesAccountEmail` và `updateEmail_takenByStaff_returns409` (email `" Boss@FPT.edu.vn "` khi nhân viên `boss@fpt.edu.vn`); test 4 phần hồ sơ `dropped_disablesAccount_andOldTokenGets401_activeReenables` (token phát cho tài khoản sinh viên → `/auth/me` 200; PUT `DROPPED` → 401; PUT `ACTIVE` → 200); `delete_removesAccount`; `badCode_returns422`; `portFindsImportedStudent`. `StudentCodesTest`: `SE180123` → `SE`/`K18`; `12345678` → rỗng.
- [ ] **Step 2:** Chạy → FAIL. **Step 3:** Cài đặt. **Step 4:** Chạy → PASS.
- [ ] **Step 5: Commit** `feat(student): hồ sơ sinh viên và tài khoản đi kèm`

### Task 3: Nhập file Excel/CSV

**Files:**
- Create: `student/StudentImportService.java`, `student/ImportReport.java`, `student/SimpleCsv.java`; endpoint trong `StudentController`
- Modify: `common/GlobalExceptionHandler.java` (`MaxUploadSizeExceededException` → 422 `INVALID_FILE`)
- Test: `student/StudentImportIT.java`, `student/SimpleCsvTest.java`, helper tạo `.xlsx` bằng POI trong test

**Interfaces — Produces:**
- `POST /admin/students/import?dryRun=true|false` (multipart `file`) → `ImportReport(int total, int created, int updated, int unchanged, List<Issue> errors, List<Issue> warnings)`; `Issue(int row, String column, String value, String message)`; `row` = số dòng trong file (tiêu đề = 1).
- `GET /admin/students/import-template` → `.xlsx` chỉ có dòng tiêu đề.
- Lỗi cấp file → 422 `INVALID_FILE` (đuôi không phải `.xlsx/.csv`, POI không đọc được, tiêu đề sai, > 5.000 dòng, > 5 MB). Dòng trống hoàn toàn bỏ qua, không tính.
- Tiêu đề so sánh sau `trim`, NFC, không phân biệt hoa thường. Giới tính `Nam|Nữ|MALE|FEMALE`; trạng thái `ACTIVE|RESERVED|DROPPED|Đang học|Bảo lưu|Thôi học`, trống = `ACTIVE`.
- Một `@Transactional`; `dryRun=true` chỉ tính, không ghi.

- [ ] **Step 1: Test fail** — test 1 `dryRun_reportsRowErrors_andWritesNothing` (dòng 2 đúng; dòng 3 giới tính `X` → lỗi `row=3, column="Giới tính"`; dòng 4 và 5 cùng MSSV → 2 lỗi cột `MSSV`; dòng 6 email nhân viên → lỗi cột `Email`; `total=5, created=1`; `students` vẫn rỗng). Test 1b `derivesCohortMajor_andWarnsOnMismatch` (`SE180123` trống → `SE/K18`; `SE180124` ngành `AI` → lưu `AI`, 1 cảnh báo cột `Ngành`). Test 2 `commit_createsStudentsWithAccounts_thenReimportCountsUnchangedAndUpdated`. Test 3 `wrongHeader_returns422`, `tooManyRows_returns422` (5.001 dòng), `tooLarge_returns422`, `csv_withBomAndVietnamese` (tên `Nguyễn Thị Ánh`, giới tính `Nữ`, trạng thái `Bảo lưu`, tiêu đề NFD).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5: Commit** `feat(student): nhập sinh viên từ Excel/CSV có xem trước`

### Task 4: Đăng nhập OTP

**Files:**
- Create: `auth/OtpService.java`, `auth/OtpController.java` (hoặc thêm vào `AuthController`)
- Modify: `auth/SecurityConfig.java` (`permitAll` `/api/v1/auth/otp/**`; `/api/v1/me/**` → `hasRole("STUDENT")`)
- Test: `auth/OtpIT.java`

**Interfaces — Produces:**
- `POST /auth/otp/request {studentCode}` → luôn 202 `{"message":"Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn."}`.
- `POST /auth/otp/verify {studentCode, code}` → 200 `AuthService.LoginResult`; sai/hết hạn/đã dùng/bị hủy → 401 `INVALID_OTP` (`@Transactional(noRollbackFor = BusinessException.class)` để lưu `attempts`).
- Chỉ mã mới nhất của user được xét. Giới hạn đếm trên `otp_codes.created_at` (ghi bằng clock của OTP). Khóa dòng `users` `FOR UPDATE` khi xin mã.
- Mail: `SimpleMailMessage`, tiêu đề `"Mã đăng nhập CampusStay: " + code`, nội dung ghi hạn 5 phút; lỗi gửi → log error.
- `OtpService.clock` (package-private, mặc định `Clock.systemUTC()`) để test tua.

- [ ] **Step 1: Test fail** — test 5 `requestThenVerify_issuesStudentToken_codeSingleUse` (bắt mail bằng `ArgumentCaptor<SimpleMailMessage>`, đọc 6 số trong tiêu đề); test 6 `unknownCode_same202_noMail`; test 7 `fiveWrongAttempts_killCode`, `expiredAfterFiveMinutes`; test 8 `rateLimited_twiceIn60s_oneMail_sixthInHour_noMail`; test 9 `newCode_invalidatesOld`; test 4 phần OTP `droppedStudent_noMail`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5: Commit** `feat(auth): đăng nhập sinh viên bằng MSSV + OTP email`

### Task 5: Khảo sát — câu hỏi, câu trả lời, cổng `/me`

**Files:**
- Create: `student/SurveyQuestion.java`, `SurveyQuestionRepository`, `SurveyService`, `SurveyQuestionController`, `MeController`
- Test: `student/SurveyIT.java`, `student/StudentPermissionIT.java`

**Interfaces — Produces:**
- `GET/POST /admin/survey-questions`, `PUT/DELETE /admin/survey-questions/{id}`; body `{code, text, lowLabel, highLabel, weight 1..5, sortOrder, active}`; mã `^[A-Z0-9_]{1,30}$`, trùng → 409 `DUPLICATE_CODE`; xóa câu đã có người trả lời (`lifestyle -> code IS NOT NULL`) → 409 `IN_USE` ("…hãy vô hiệu hóa").
- `GET /me/profile` → `StudentView` của mình (có `lifestyle`). `GET /me/survey` → `SurveyView(List<QuestionView> questions /*active, theo sortOrder*/, Map<String,Integer> answers, Instant updatedAt, List<String> missing)`. `PUT /me/survey {answers: {code: 1..5}}` → `SurveyView`; lỗi 422 `INVALID_SURVEY` với `details {missing?, unknown?, invalid?}`. Lưu gộp vào `lifestyle`, `lifestyle_updated_at = clock`.

- [ ] **Step 1: Test fail** — test 10 `submit_missing_unknown_outOfRange_thenValid` (thiếu → `details.missing`; `0`, `6`, `3.5` → 422; mã lạ → 422; đủ → GET trả lại đúng); test 11 `deleteAnswered_returns409InUse`, `deactivated_hiddenFromForm`; test 12 `student_admin403`, `staff_me403`, `dormStaffEditStudent403`, `superAdminCanImport`, `lifestyleOnlyForManager`; `/me` không có endpoint nào nhận id (kiểm tra bằng reflection trên `MeController`: không method nào có `@PathVariable`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5: Commit** `feat(student): khảo sát thói quen và cổng sinh viên`

### Task 6: Dữ liệu mẫu + tài liệu

**Files:** `db/demo/R__demo_data.sql` (60 sinh viên `sv001..sv060@demo.campusstay.local`, nam/nữ xen kẽ, K17–K20, ngành SE/AI/IA/GD/MC; 1/3 có `lifestyle` giả ngẫu nhiên tất định; `sv058,sv059` `RESERVED`, `sv060` `DROPPED` + `enabled=false`; mỗi sinh viên có user `STUDENT`), `DemoSeedIT` (60 sinh viên), thiết kế tổng thể mục 9.1 (công thức tổng quát), README (đăng nhập sinh viên demo).

- [ ] **Step 1:** Sửa `DemoSeedIT` → FAIL; thêm seed → PASS. **Commit** `feat(demo): sinh viên mẫu; docs: công thức lifestyle tổng quát`

### Task 7: Frontend

**Files:**
- Modify: `api/client.ts` (không đặt `Content-Type` khi body là `FormData`; 401 của `/auth/otp/verify` không đăng xuất; `download(path, filename)`), `api/types.ts`, `auth/AuthContext.tsx` (`requestOtp`, `verifyOtp`), `auth/RequireAuth.tsx` (prop `area: 'staff' | 'student'` → chuyển hướng chéo), `App.tsx`, `layouts/StaffLayout.tsx` (NAV `Sinh viên`, `Câu hỏi khảo sát`), `pages/LoginPage.tsx` (2 tab, đếm ngược 60 s), `pages/SettingsPage.tsx` (`TEXT` → `Input`, nhóm `STUDENTS`)
- Create: `layouts/StudentLayout.tsx`, `pages/student/{StudentHomePage,StudentProfilePage,SurveyPage}.tsx`, `pages/{StudentsPage,StudentImportModal,StudentDetailPage,SurveyQuestionsPage}.tsx`, `lib/area.ts` (`homeOf(user)`), test `lib/area.test.ts`, `lib/reorder.ts` + test

- [ ] **Step 1:** Test `homeOf` (STUDENT → `/student`, còn lại `/`) và `reorder(list, from, to)` → FAIL → cài đặt → PASS.
- [ ] **Step 2:** Màn hình; `npm test && npm run build` → PASS.
- [ ] **Step 3: Commit** `feat(frontend): đăng nhập OTP, cổng sinh viên, quản lý sinh viên và câu hỏi khảo sát`
