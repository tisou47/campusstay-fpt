# Lát 25: điểm uy tín — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý KTX ghi và hủy vi phạm nội quy; mỗi sinh viên có điểm uy tín = `CREDIT_START` − điểm trừ của vi phạm chưa hủy; điểm dưới `CREDIT_MIN_TO_REGISTER` thì không tạo được đơn gia hạn hay đơn mới, và màn đăng ký báo trước.

**Architecture:** Gói mới `credit`: bảng `credit_violations` (V22), `CreditService` (tính điểm bằng một câu `SUM`, ghi, hủy, nhật ký kiểm toán, thông báo trong app), `CreditController` (API nhân viên và `/me/credit`). `RegistrationService.create` hỏi `CreditService.score` sau kiểm tra `NOT_ELIGIBLE`; `RegistrationView` thêm hai trường ở cuối. Web: một thành phần `CreditCard` dùng chung cho trang chi tiết sinh viên và trang chủ sinh viên.

**Tech Stack:** Spring Boot 4, JdbcClient, Flyway, Testcontainers; React + Ant Design + Vitest; Flutter (chỉ thêm test).

**Spec:** [docs/superpowers/specs/2026-12-14-lat-25-diem-uy-tin.md](../specs/2026-12-14-lat-25-diem-uy-tin.md)

## Global Constraints

- `CREDIT_START` mặc định 100, khoảng 1–1000; `CREDIT_MIN_TO_REGISTER` mặc định 50, khoảng 0–1000; cả hai nhóm `REGISTRATION`.
- Điểm không lưu thành cột; điểm được âm; chặn khi điểm **<** mức tối thiểu (bằng mức thì vẫn đăng ký được).
- Vi phạm: ngày bắt buộc, không sau hôm nay (đồng hồ nghiệp vụ, `LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE)`); nội dung 10–500 ký tự; điểm trừ số nguyên 1–100. Lý do hủy 10–500 ký tự. Độ dài tính sau khi `strip()`.
- Ghi, hủy: chỉ `DORM_MANAGER`. Xem: `DORM_STAFF`, `DORM_MANAGER`, `ACCOUNTANT` (quản trị hệ thống không có, quyết định senior 2). Sinh viên chỉ xem của mình.
- App 1.2.1 không đổi: `RegistrationView` giữ mọi trường cũ, cùng tên, cùng nghĩa (`eligible` vẫn chỉ là "đang học"); hai trường mới thêm ở cuối.
- Không email; thông báo qua `NotificationService.inApp`.
- Thông báo lỗi tiếng Việt, `BusinessException(status, code, message)`.
- Commit bằng `tisou47`, không dòng ghi công.

**Lệnh test:**
- Một IT: `cd backend && ./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
- Toàn bộ: `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`

## Quyết định khi viết kế hoạch (đặc tả để ngỏ)

1. **API:** `GET /api/v1/admin/students/{id}/credit`; `POST /api/v1/admin/students/{id}/violations` (201); `POST /api/v1/admin/students/{id}/violations/{violationId}/cancel`; `GET /api/v1/me/credit`. Ghi và hủy trả về `CreditView` mới (màn hình vẽ lại không cần gọi thêm).
2. **Nhật ký kiểm toán** dùng đích `AuditTarget.student(id)` có sẵn (lọc nhật ký theo sinh viên được ngay), hành động `CREDIT_VIOLATION_RECORD` và `CREDIT_VIOLATION_CANCEL`. Không thêm loại đích mới.
3. **Khóa:** ghi và hủy khóa dòng sinh viên `FOR NO KEY UPDATE` (cùng khóa `RegistrationService.create` dùng), nên điểm trong thông báo luôn đúng và `create` không chen giữa. Hủy khóa thêm dòng vi phạm `FOR UPDATE`; hủy lần hai → `409 VIOLATION_CANCELLED`.
4. **Xóa sinh viên:** sinh viên có vi phạm (kể cả đã hủy) không xóa được, qua `StudentUsage.isReferenced` (giữ lịch sử kỷ luật). Khóa ngoại `ON DELETE CASCADE` chỉ để các test đang `DELETE FROM students` khỏi phải sửa.
5. **Màn đăng ký web:** câu báo điểm thấp chỉ hiện khi sinh viên **chưa có đơn** trong kỳ (đơn đã tạo vẫn đi tiếp, đặc tả §4.3); nút **Gia hạn** và **Giữ chỗ** bị khóa như khi `!eligible`.
6. **Thứ tự lỗi khi tạo đơn:** `ALREADY_APPLIED` → `NOT_ELIGIBLE` → `CREDIT_TOO_LOW` → lỗi riêng của gia hạn hay đăng ký mới.
7. **Demo:** bước mới **2b**, ngay sau bước 2, giờ demo 03/11/2026 (đợt gia hạn). Quản lý ghi vi phạm 10 điểm cho `IA190002` (sv002, đang ở DOM_B-101) → 90. Sinh viên có điểm thấp là `IA170012` (sv012, đang ở DOM_B-102, dữ liệu mẫu có 2 vi phạm 30 + 25 → **45**). Cả hai không tạo đơn nào trong kịch bản, vi phạm không ảnh hưởng xếp phòng, chuyển kỳ, điện nước, công nợ, nên không bước nào đổi số.

## Review Focus

1. **App 1.2.1 đọc `/me/registration` có thêm trường, rồi bấm Gia hạn khi điểm thấp:** app không vỡ và hiện câu báo của máy chủ. Test ở Task 5 (`mobile/test/registration_test.dart`).
2. **Điểm đúng bằng mức tối thiểu (50)**: vẫn đăng ký được; 49 thì bị chặn. Test ở Task 2.
3. **Nội dung hay lý do toàn khoảng trắng, hoặc 9 ký tự thật kèm khoảng trắng hai đầu**: 400, không ghi gì. Test ở Task 1.
4. **Đơn tạo trước khi bị trừ điểm** vẫn thanh toán được (webhook đổi sang `PAID_WAITING_ALLOCATION`). Test ở Task 2.
5. **Hủy vi phạm của sinh viên khác qua đường dẫn của sinh viên này** (`/students/{A}/violations/{id của B}/cancel`): 404, vi phạm của B không đổi. Test ở Task 1.

---

### Task 1: V22, cấu hình, `CreditService`, API

**Files:**
- Create: `backend/src/main/resources/db/migration/V22__credit_violations.sql`, `backend/src/main/java/vn/edu/fpt/campusstay/credit/CreditService.java`, `credit/CreditController.java`
- Modify: `settings/SettingKey.java`, `student/StudentUsage.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/credit/CreditIT.java` (mới, kế thừa `registration.RegistrationTestBase` để có `student`, `token`, `call`, `clock`), `settings/SettingsIT.java`, `student/StudentIT.java`

**Interfaces:**
- Bảng `credit_violations(id BIGSERIAL PK, student_id BIGINT NOT NULL REFERENCES students ON DELETE CASCADE, occurred_on DATE NOT NULL, content VARCHAR(500) NOT NULL CHECK (char_length(content) BETWEEN 10 AND 500), points INT NOT NULL CHECK (points BETWEEN 1 AND 100), recorded_by BIGINT NOT NULL REFERENCES users, recorded_at TIMESTAMPTZ NOT NULL, cancelled_by BIGINT REFERENCES users, cancelled_at TIMESTAMPTZ, cancel_reason VARCHAR(500))`, CHECK ba cột hủy cùng null hoặc cùng có; index `(student_id)`. `recorded_at`, `cancelled_at` theo đồng hồ nghiệp vụ.
- `SettingKey` (sau `CHECKIN_EARLY_DAYS`):
  - `CREDIT_START(SettingType.INTEGER, "REGISTRATION", "100", 1, 1000, "Điểm uy tín ban đầu của mọi sinh viên. Điểm hiện tại = điểm này trừ tổng điểm trừ của các vi phạm chưa hủy; đổi giá trị thì điểm của mọi sinh viên đổi theo ngay.")`
  - `CREDIT_MIN_TO_REGISTER(SettingType.INTEGER, "REGISTRATION", "50", 0, 1000, "Điểm uy tín tối thiểu để tạo đơn gia hạn hoặc đơn đăng ký mới. Điểm thấp hơn thì không đăng ký được; đơn đã tạo trước đó không bị ảnh hưởng.")`
- `CreditService`:
  - `public record ViolationView(long id, LocalDate occurredOn, String content, int points, String recordedBy, Instant recordedAt, boolean cancelled, String cancelledBy, Instant cancelledAt, String cancelReason)` — `recordedBy`/`cancelledBy` = `coalesce(users.full_name, users.email)`.
  - `public record CreditView(int score, int start, int minToRegister, List<ViolationView> violations)` — vi phạm mới nhất trước (`occurred_on DESC, id DESC`).
  - `public record RecordRequest(@NotNull LocalDate occurredOn, @NotNull String content, @NotNull @Min(1) @Max(100) Integer points)`, `public record CancelRequest(@NotNull String reason)`.
  - `int score(long studentId)`; `CreditView view(long studentId)` (404 `NOT_FOUND` khi không có sinh viên); `CreditView record(long studentId, RecordRequest r)`; `CreditView cancel(long studentId, long violationId, String reason)`.
- Lỗi: `400 VALIDATION_ERROR` "Nội dung vi phạm phải dài 10–500 ký tự" / "Lý do hủy phải dài 10–500 ký tự"; `422 VIOLATION_DATE_IN_FUTURE` "Ngày vi phạm không được sau hôm nay (03/11/2026)"; `404 NOT_FOUND` khi vi phạm không thuộc sinh viên; `409 VIOLATION_CANCELLED` "Vi phạm này đã được hủy".
- Nhật ký: ghi → `audit.record("CREDIT_VIOLATION_RECORD", AuditTarget.student(id), null, Map{id, occurredOn, content, points}, null)`; hủy → `audit.record("CREDIT_VIOLATION_CANCEL", AuditTarget.student(id), Map{id, occurredOn, content, points}, Map{…, cancelReason}, reason)`.
- Thông báo (`NotificationService.inApp`, ngày dạng `dd/MM/yyyy`):
  - ghi: tiêu đề "Bạn bị ghi vi phạm nội quy KTX", nội dung "Ngày 02/11/2026: {content}. Trừ 10 điểm, điểm uy tín còn 90."
  - hủy: tiêu đề "Vi phạm nội quy đã được hủy", nội dung "Vi phạm ngày 02/11/2026 (trừ 10 điểm) đã được hủy. Lý do: {reason}. Điểm uy tín hiện là 100."
- `CreditController` (không có `@RequestMapping` ở lớp): xem `@PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')")`; ghi, hủy `@PreAuthorize("hasRole('DORM_MANAGER')")`; `/me/credit` dùng `SurveyService.currentStudentId()` như `NotificationController`.
- `StudentUsage.isReferenced`: thêm `OR EXISTS (SELECT 1 FROM credit_violations WHERE student_id = :id)`.

- [ ] **Step 1: Viết test hỏng**

```java
/** Đặc tả lát 25 §4.1–4.2. Đồng hồ 09/12/2026 (RegistrationTestBase.NOW). @AfterEach TRUNCATE credit_violations. */
class CreditIT extends RegistrationTestBase {
    @Test void noViolation_scoreIsStart()          // GET credit → score 100, start 100, minToRegister 50, violations []
    @Test void record_subtractsAndAudits()         // manager POST {occurredOn 2026-12-08, content "Nấu ăn bằng bếp điện trong phòng", points 30}
                                                   // → 201, score 70, violations[0].recordedBy = tên/email người ghi, cancelled false;
                                                   // audit_log có 1 dòng action CREDIT_VIOLATION_RECORD, target_type STUDENT, target_id = id sv
    @Test void record_notifiesStudent()            // notifications của sv: 1 dòng, title "Bạn bị ghi vi phạm nội quy KTX",
                                                   // body "Ngày 08/12/2026: Nấu ăn bằng bếp điện trong phòng. Trừ 30 điểm, điểm uy tín còn 70."
    @Test void cancel_restoresScore_keepsRow()     // 60 điểm → 40; cancel {reason "Ghi nhầm sinh viên cùng phòng"} → 200, score 100,
                                                   // violations[0].cancelled true, cancelledBy, cancelledAt, cancelReason đúng;
                                                   // audit CREDIT_VIOLATION_CANCEL có reason; thông báo thứ hai
                                                   // "Vi phạm ngày 08/12/2026 (trừ 60 điểm) đã được hủy. Lý do: Ghi nhầm sinh viên cùng phòng. Điểm uy tín hiện là 100."
    @Test void cancelTwice_409()                   // VIOLATION_CANCELLED
    @Test void cancelOtherStudentsViolation_404()  // Review Focus 5: vi phạm của B qua đường dẫn của A → 404; B vẫn chưa hủy
    @Test void scoreCanGoNegative()                // 100 + 100 + 20 điểm → score -120
    @Test void changeStart_changesScoreAtOnce()    // 30 điểm; PUT /admin/settings {"CREDIT_START":80} → score 50
    @Test void futureDate_422()                    // occurredOn 2026-12-10 → VIOLATION_DATE_IN_FUTURE, message có "09/12/2026"; today 2026-12-09 → 201
    @Test void contentBlankOrShort_400()           // Review Focus 3: "          " và "  123456789  " → 400 VALIDATION_ERROR; 0 dòng
    @Test void contentTrimmed_storedStripped()     // "  Hút thuốc trong phòng  " → content "Hút thuốc trong phòng"
    @Test void points_outOfRange_400()             // 0 và 101 → 400; 1 và 100 → 201
    @Test void cancelReasonShort_400()             // "ngắn" → 400; vi phạm vẫn chưa hủy
    @Test void staffAndAccountant_readOnly()       // DORM_STAFF, ACCOUNTANT: GET 200; POST ghi, hủy 403
    @Test void superAdmin_403()                    // SUPER_ADMIN: GET, POST đều 403
    @Test void student_seesOwnOnly()               // token sv: GET /me/credit → của mình; GET /admin/students/{id}/credit → 403
    @Test void unknownStudent_404()
}
// SettingsIT: mặc định CREDIT_START 100, CREDIT_MIN_TO_REGISTER 50, nhóm REGISTRATION; CREDIT_START 0 và 1001 bị từ chối,
//             CREDIT_MIN_TO_REGISTER 0 nhận được
// StudentIT:  sinh viên có một vi phạm đã hủy → DELETE bị từ chối như sinh viên có đơn (cùng mã lỗi hiện có)
```

- [ ] **Step 2: Chạy `CreditIT`, `SettingsIT`, `StudentIT`, thấy hỏng.**
- [ ] **Step 3: Cài đặt** như Interfaces. Thứ tự trong `record`: khóa dòng sinh viên → kiểm tra → chèn → `audit.record` → `inApp` với điểm vừa tính.
- [ ] **Step 4: Chạy lại ba lớp và `AuditIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-25): ghi, hủy vi phạm và tính điểm uy tín (V22)`

### Task 2: Chặn đăng ký khi điểm thấp

**Files:**
- Modify: `registration/RegistrationService.java` (`create`, `registration`, `RegistrationView`)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/registration/CreditGateIT.java` (mới, kế thừa `RegistrationTestBase`)

**Interfaces:**
- Consumes: `CreditService.score(long)`.
- `RegistrationView` thêm ở **cuối**: `int creditScore, int creditMinToRegister` (cả nhánh không có kỳ mở).
- Trong `create`, ngay sau kiểm tra `NOT_ELIGIBLE`: `score < settings.getInt(CREDIT_MIN_TO_REGISTER)` → `BusinessException(UNPROCESSABLE_CONTENT, "CREDIT_TOO_LOW", "Điểm uy tín của bạn là " + score + ", dưới mức tối thiểu " + min + " để đăng ký ở KTX")`.

- [ ] **Step 1: Viết test hỏng** (vi phạm chèn thẳng bằng SQL để test gọn)

```java
class CreditGateIT extends RegistrationTestBase {
    @Test void newApplication_scoreBelowMin_422()    // 30 + 25 → 45; applyNew → 422 CREDIT_TOO_LOW,
                                                     // message "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX";
                                                     // không có room_applications, invoices nào; suất còn nguyên (adminRemaining không đổi)
    @Test void renewal_scoreBelowMin_422()           // inRenewalWindow, sv đang ở Fall: RENEWAL → 422 CREDIT_TOO_LOW
    @Test void scoreEqualMin_allowed()               // Review Focus 2: trừ 50 → score 50 → 201; trừ 51 → 49 → 422
    @Test void cancelledViolations_notCounted()      // 60 điểm đã hủy → 201
    @Test void minZero_onlyNegativeBlocked()         // CREDIT_MIN_TO_REGISTER 0: score 0 → 201; sv khác score -20 → 422 "…là -20, dưới mức tối thiểu 0…"
    @Test void notEligible_reportedFirst()           // sv RESERVED và score 45 → NOT_ELIGIBLE
    @Test void existingApplication_unaffected()      // Review Focus 4: tạo đơn (PENDING_PAYMENT), rồi chèn vi phạm 60; webhook trả đủ
                                                     // → PAID_WAITING_ALLOCATION; GET /me/registration current vẫn hiện
    @Test void registrationView_carriesScore()       // GET /me/registration: creditScore 45, creditMinToRegister 50;
                                                     // eligible true (không đổi nghĩa); mọi trường cũ còn đủ
}
```

- [ ] **Step 2: Chạy `CreditGateIT`, thấy hỏng.**
- [ ] **Step 3: Cài đặt.**
- [ ] **Step 4: Chạy `CreditGateIT`, `ApplicationIT`, `RenewalIT`, `ConcurrencyIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-25): chặn tạo đơn khi điểm uy tín dưới mức tối thiểu`

### Task 3: Web

**Files:**
- Create: `frontend/src/components/CreditCard.tsx`, `components/CreditCard.test.tsx`, `pages/student/RegistrationPage.test.tsx`
- Modify: `frontend/src/api/types.ts`, `pages/StudentDetailPage.tsx`, `pages/student/StudentHomePage.tsx`, `pages/student/RegistrationPage.tsx`, `lib/settingLabels.ts`, `lib/auditLabels.ts`

**Interfaces:**
- `types.ts`: `Violation` và `Credit` theo `ViolationView`, `CreditView`; `Registration` thêm `creditScore: number`, `creditMinToRegister: number`.
- `CreditCard({ path, studentId }: { path: string; studentId?: number })` — tải `path` (`/me/credit` hoặc `/admin/students/{id}/credit`), queryKey `['credit', path]`. Tiêu đề "Điểm uy tín"; dòng điểm "{score} / {start}", chữ đỏ khi `score < minToRegister` kèm "dưới mức tối thiểu {min} để đăng ký"; bảng: Ngày, Nội dung, Điểm trừ, Người ghi, Trạng thái (`Tag` "Đang tính" / "Đã hủy" với tooltip "{cancelledBy} hủy lúc …: {cancelReason}"). Không có vi phạm: `Empty` "Chưa có vi phạm nào". Khi có `studentId` và `useHasRole('DORM_MANAGER')`: nút **Ghi vi phạm** (Modal: ngày `DatePicker` không chọn được ngày sau hôm nay, nội dung `TextArea` showCount max 500, điểm trừ `InputNumber` 1–100) và nút **Hủy** trên dòng chưa hủy (Modal lý do). Lỗi máy chủ qua `useApiError`.
- `StudentDetailPage`: thêm `<CreditCard path={`/admin/students/${id}/credit`} studentId={id} />` khi có vai trò `DORM_STAFF`, `DORM_MANAGER` hoặc `ACCOUNTANT`.
- `StudentHomePage`: thêm `<CreditCard path="/me/credit" />` sau thẻ chào.
- `RegistrationPage`: `const lowCredit = reg.creditScore < reg.creditMinToRegister`; khi `lowCredit && !reg.current`: `Alert` đỏ "Điểm uy tín của bạn là {score}, dưới mức tối thiểu {min} để đăng ký ở KTX." Nút **Giữ chỗ** và **Gia hạn** bị khóa khi `lowCredit` (cùng chỗ đang khóa theo `!reg.eligible`).
- `settingLabels`: `CREDIT_START: 'Điểm uy tín ban đầu'`, `CREDIT_MIN_TO_REGISTER: 'Điểm uy tín tối thiểu để đăng ký'`. `auditLabels`: `CREDIT_VIOLATION_RECORD: 'Ghi vi phạm nội quy'`, `CREDIT_VIOLATION_CANCEL: 'Hủy vi phạm nội quy'`.

- [ ] **Step 1: Viết test hỏng** (mẫu mock `api`, `useAuth` như `UtilityPeriodsPage.test.tsx`)

```tsx
// CreditCard.test.tsx
it('hiện điểm, vi phạm đã hủy có nhãn Đã hủy')     // credit {score 45, start 100, min 50, 2 dòng, 1 đã hủy} → "45 / 100",
                                                   // "dưới mức tối thiểu 50 để đăng ký", "Đã hủy", "Đang tính"
it('quản lý thấy Ghi vi phạm và Hủy')              // roles ['DORM_MANAGER'], studentId 5 → có hai nút
it('nhân viên quầy chỉ xem')                       // roles ['DORM_STAFF'] → không có "Ghi vi phạm", "Hủy"
it('trang sinh viên không có nút')                 // path '/me/credit', không studentId → không có nút dù roles có DORM_MANAGER
it('hủy gửi lý do')                                // bấm Hủy, nhập lý do, Đồng ý → api POST '/admin/students/5/violations/9/cancel' body {reason}
// RegistrationPage.test.tsx
it('điểm thấp: báo lý do và khóa Gia hạn')         // phase RENEWAL, renewal eligible, creditScore 45, min 50, current null
                                                   // → "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX."; nút Gia hạn disabled
it('đã có đơn thì không báo điểm thấp')            // như trên, current có đơn PAID_WAITING_ALLOCATION → không có câu báo
it('điểm đủ thì không báo')                        // creditScore 50 → không có câu báo, Gia hạn bấm được
// settingLabels.test.ts, auditLabels.test.ts: chạy lại, tự bắt nhãn thiếu
```

- [ ] **Step 2: `npm test`, thấy hỏng.**
- [ ] **Step 3: Cài đặt.**
- [ ] **Step 4: `npm test && npm run lint && npm run build`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-25): web điểm uy tín cho quản lý và sinh viên`

### Task 4: Dữ liệu mẫu và kịch bản demo

**Files:**
- Modify: `backend/src/main/resources/db/demo/R__demo_data.sql`, `docs/demo/kich-ban-demo.md`
- Test: `DemoSeedIT.java`, `DemoScriptIT.java`, `audit/AuditDemoSqlIT.java` (chạy lại)

**Dữ liệu mẫu** (khối mới trước khối "đặt giờ nghiệp vụ"): sv012 (`IA170012`, Lê Thị Quỳnh, DOM_B-102) có hai vi phạm do `quanly@campusstay.test` ghi; chỉ chèn khi sinh viên chưa có vi phạm nào (idempotent):

| Ngày | Nội dung | Điểm | Ghi lúc |
|---|---|---|---|
| 25/09/2026 | Nấu ăn bằng bếp điện trong phòng | 30 | 25/09/2026 20:00 |
| 20/10/2026 | Về ký túc xá sau giờ đóng cửa ba lần trong tháng mà không báo trước | 25 | 20/10/2026 23:30 |

Điểm sv012: 100 − 30 − 25 = **45** < 50. Dòng chú thích: "Lát 25 — GIẢ LẬP: sv012 có hai vi phạm, điểm uy tín 45, dưới mức 50: dùng ở bước 2b để thấy màn đăng ký báo không gia hạn được."

**Kịch bản:**
- Tiêu đề "~18,5 phút". Bảng vai: thêm "Sinh viên D | `IA170012` | `sv012@demo.campusstay.local` | Ở DOM_B-102 kỳ Fall2026, điểm uy tín 45 (2 vi phạm)".
- Bước **2b** (sau bước 2, giờ demo 03/11, ~1 phút): Quản lý → **Sinh viên** → tìm `IA190002` → mở → khung **Điểm uy tín** 100 → **Ghi vi phạm**: ngày 02/11/2026, nội dung "Phơi quần áo ở hành lang sau khi đã được nhắc", 10 điểm → **Ghi** → điểm **90 / 100**, một dòng "Đang tính". Tab sinh viên: đăng xuất A, đăng nhập `IA170012` → **Trang chủ**: điểm **45 / 100**, 2 vi phạm → **Đăng ký phòng**: dải đỏ "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX.", nút **Gia hạn** mờ.
- Câu hỏi phản biện: "Điểm uy tín tính thế nào, có lệch không?" → "Không lưu điểm, tính mỗi lần từ danh sách vi phạm chưa hủy; hủy thì điểm trở lại ngay" → `CreditIT.cancel_restoresScore_keepsRow`, `CreditGateIT.scoreEqualMin_allowed`.
- Hạn chế đã biết: thêm "Điểm uy tín chưa có trên app Android (giai đoạn 2); app vẫn báo đúng câu từ chối khi sinh viên điểm thấp bấm gia hạn".

- [ ] **Step 1: Viết test hỏng**

```java
// DemoSeedIT
@Test void demoCredit_sv012Below_others100()  // GET /admin/students/{IA170012}/credit → score 45, 2 vi phạm chưa hủy;
                                              // IA190002 → 100, 0 vi phạm; GET /me/registration (IA170012) → creditScore 45, eligible true
// DemoScriptIT, ngay sau bước 2 (03/11):
//  Bước 2b: manager POST /admin/students/{IA190002}/violations {occurredOn 2026-11-02, content "Phơi quần áo ở hành lang sau khi
//    đã được nhắc", points 10} → 201, score 90; IA170012: GET /me/credit score 45; POST /me/applications {RENEWAL, termId spring}
//    → 422 CREDIT_TOO_LOW "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX".
//  Mọi assertion các bước sau giữ nguyên số (không sửa con số nào).
```

- [ ] **Step 2: Chạy `DemoSeedIT`, `DemoScriptIT`, thấy hỏng.**
- [ ] **Step 3: Sửa dữ liệu mẫu và kịch bản.**
- [ ] **Step 4: Chạy `DemoSeedIT`, `DemoScriptIT`, `AuditDemoSqlIT`.** Expected: PASS, không assertion cũ nào phải đổi số.
- [ ] **Step 5: Commit** — `feat(lat-25): dữ liệu mẫu và bước demo điểm uy tín`

### Task 5: App 1.2.1 không vỡ, tài liệu

**Files:**
- Test: `mobile/test/registration_test.dart` (chỉ thêm test, không sửa `mobile/lib`)
- Modify: `docs/nghiep-vu/quy-tac.md` (BR-UT-01..05), `docs/TRIEN-KHAI.md` (đoạn lát 25 sau đoạn lát 24)

- [ ] **Step 1: Test app**

```dart
testWidgets('lát 25: điểm uy tín thấp, gia hạn bị từ chối thì hiện câu của máy chủ', (tester) async {
  // fixture registration_renewal + 'creditScore': 45, 'creditMinToRegister': 50 (app 1.2.1 bỏ qua trường lạ)
  // onWrite → error(422, 'CREDIT_TOO_LOW', 'Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX')
  // tap 'Gia hạn' → thấy đúng câu đó
});
```

Chạy `cd mobile && flutter test test/registration_test.dart`. Expected: PASS ngay (app không đổi). Nếu hỏng, **dừng và báo**: không sửa app 1.2.1.
- [ ] **Step 2: `quy-tac.md`** — BR-UT-01..05: trạng thái `Đang chạy`; cột code: 01 `credit/CreditService.score`, 02–03 `CreditService.record`, `cancel` (03 thêm "nhật ký `CREDIT_VIOLATION_RECORD`, `CREDIT_VIOLATION_CANCEL`"), 04 "web; API `/api/v1/me/credit` sẵn cho app giai đoạn 2", 05 `RegistrationService.create` (`CREDIT_TOO_LOW`); cấu hình 01, 05 bỏ "(thêm ở lát 25)", ghi mặc định 100 và 50 (BA 14/12/2026).
- [ ] **Step 3: `TRIEN-KHAI.md`** — "Lát 25 thêm V22 (bảng `credit_violations`, chỉ thêm bảng, không đổi dữ liệu cũ). Sau cập nhật, màn **Cấu hình** nhóm Đăng ký có `CREDIT_START` = 100 và `CREDIT_MIN_TO_REGISTER` = 50; mọi sinh viên bắt đầu ở 100. Đặt lại demo để có sinh viên mẫu điểm thấp (**hỏi BA trước**)."
- [ ] **Step 4: Commit** — `docs(lat-25): quy tắc điểm uy tín, hướng dẫn triển khai; test app 1.2.1`

### Task 6: Review toàn nhánh, mở PR

- [ ] **Step 1:** `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`. Expected: tất cả xanh.
- [ ] **Step 2:** `git diff main -- mobile/lib` rỗng; `RegistrationView` giữ thứ tự và tên trường cũ.
- [ ] **Step 3:** Review toàn nhánh (người review mới, model mạnh nhất), sửa theo review, chạy lại Step 1.
- [ ] **Step 4:** Đẩy nhánh, mở PR "Lát 25: điểm uy tín" vào `main`. Thân PR: tóm tắt, bảng "Xong khi" → test (`CreditIT`, `CreditGateIT`, `CreditCard.test.tsx`, `RegistrationPage.test.tsx`, `registration_test.dart`, `DemoScriptIT`), lưu ý triển khai (V22, hai khóa, đặt lại demo cần BA đồng ý). Không merge, không triển khai.
