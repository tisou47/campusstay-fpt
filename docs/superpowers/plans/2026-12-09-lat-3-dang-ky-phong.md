# Lát 3 — Đăng ký theo loại phòng: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên giữ chỗ cho một kỳ (gia hạn đúng giường cũ, hoặc giữ một suất của loại phòng, có nhóm bạn), không bao giờ bán vượt suất; quản lý xem đơn, bảng suất và hủy đơn.

**Architecture:** Module mới `registration` (`vn.edu.fpt.campusstay.registration`). Mọi truy vấn suất, đơn, nhóm, booking viết bằng `JdbcClient` (SQL thuần, giống `TermPriceService`): logic nằm trong các câu SQL đếm và khóa, entity JPA không giúp gì. Một hàm `QuotaService.rows(termId)` là nguồn duy nhất cho cả bảng suất của quản lý lẫn "còn N suất" của sinh viên. Chống bán vượt: khóa dòng sinh viên (`FOR UPDATE`) → `pg_advisory_xact_lock(term_id, room_type_id*2+gender_ordinal)` → đếm lại → insert; partial unique index là chốt chặn cuối, vi phạm được dịch sang 409 trong `GlobalExceptionHandler`.

**Tech Stack:** như lát 2. Không thêm thư viện.

**Spec:** `docs/superpowers/specs/2026-12-09-lat-3-dang-ky-phong.md` (đọc cùng thiết kế tổng thể mục 6.1–6.6, 6.8, 8).

## Global Constraints

- Lỗi luôn là `ApiError {code, message, details}`; 422 cho điều kiện nghiệp vụ, 409 cho tranh chấp/trùng, 404 cho đơn của người khác.
- Giờ nghiệp vụ (`hold_expires_at`, cửa sổ đợt, `created_at`, `paid_at` của đơn) lấy từ bean `Clock`. Giới hạn dò mã nhóm dùng **giờ thật** như OTP.
- `hold_expires_at = now + HOLD_HOURS` (`SettingsService.getInt(SettingKey.HOLD_HOURS)`).
- Đơn `PENDING_PAYMENT` chỉ chiếm suất khi `hold_expires_at > now`.
- Mã nhóm: 6 ký tự từ `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`; tối đa 10 lần nhập mã không tồn tại mỗi giờ mỗi sinh viên.
- `/me/**`: sinh viên lấy từ token (`SurveyService.currentStudentId()`); đơn của người khác → 404.
- Hủy đơn của quản lý: `hasRole('DORM_MANAGER')`.
- Text giao diện, thông báo lỗi: tiếng Việt. Định danh code: tiếng Anh.

## Quyết định khi đặc tả im lặng (ghi vào PR)

1. `POST /me/applications` nhận thêm `termId` tùy chọn; bỏ trống thì lấy kỳ `OPEN` sớm nhất. Kỳ được chỉ định mà không `OPEN` → `TERM_NOT_OPEN`.
2. Đơn lưu `gender` (chụp từ sinh viên lúc tạo) và `renewal_from_booking_id`; đếm suất theo giới tính của đơn.
3. Không có booking ở kỳ liền trước mà gửi `RENEWAL` → 422 `NO_PREVIOUS_BOOKING`.
4. Trong đợt gia hạn, đơn mới chỉ được tạo khi giường cũ bị chặn **và** đúng loại phòng hiện tại của giường cũ; ngoài ra → `OUTSIDE_WINDOW`.
5. `markPaid` chỉ nhận đơn `PENDING_PAYMENT` còn hạn; đơn quá hạn → 409 `HOLD_EXPIRED` (trả muộn là việc của lát 4).
6. Chỉ lỗi "mã không tồn tại" mới tính là một lần dò; quá 10 lần/giờ → 429 `TOO_MANY_ATTEMPTS`.
7. Thành viên nhóm (để đếm `GROUP_FULL` và hiển thị) = đơn đang chiếm suất có `group_id` trỏ tới nhóm. Đơn gia hạn không vào nhóm được (422 `GROUP_NOT_ALLOWED`).
8. Lỗi `BED_IN_USE` khi giảm sức chứa đổi thành `IN_USE` cho khớp mục 9.
9. Vi phạm khóa ngoại/unique khác chưa có mã riêng → 409 `CONFLICT` thay vì 500.

## Review Focus

1. Cùng một sinh viên bấm 2 lần (2 tab): lần hai nhận 409 `ALREADY_APPLIED`, không 500 dù cả hai lọt qua bước kiểm tra. → Task 3 test 2.
2. Nhập sai mã nhóm: lần sai phải được **lưu** dù request trả 404 (transaction chính rollback). → Task 4 `wrongCodes_areLimited`.
3. Sinh viên có đơn quá hạn (chưa đổi trạng thái) gia hạn lại → đơn cũ thành `EXPIRED`, không đụng unique index. → Task 3 test 4.
4. Đơn đã gia hạn và trả tiền không bị đếm hai lần (đơn `ALLOCATED` + booking). → Task 5 test 6.
5. Quản lý hủy đơn đã trả → phản hồi có `refundRequired: true` để giao diện cảnh báo. → Task 6.

---

### Task 1: Schema, test clock, IN_USE

**Files:**
- Create: `backend/src/main/resources/db/migration/V4__registration.sql`
- Modify: `inventory/InventoryUsage.java`, `inventory/RoomService.java` (update/resize), `inventory/TermService.java` (delete), `student/StudentUsage.java`, `common/GlobalExceptionHandler.java`
- Create (test): `MutableClock.java`, register `@Primary Clock` in `TestcontainersConfiguration`
- Modify (test): `StudentTestBase` (xóa bảng đăng ký trước `students`)
- Test: `registration/InUseIT.java`

**Interfaces — Produces:**
- Bảng `roommate_groups(id, code UNIQUE, term_id, room_type_id, gender, leader_student_id, created_at)`; `room_applications(id, student_id, term_id, room_type_id, gender, type, renewal_bed_space_id, renewal_from_booking_id, group_id, group_joined_at, status, hold_expires_at, paid_at, cancelled_at, cancelled_by, cancel_reason, created_at, updated_at)`; `bookings(id, application_id NULL, student_id, bed_space_id, term_id, check_in_date, check_out_date, status, previous_booking_id, created_at)`; `group_code_failures(id, student_id, created_at)` (không FK, để transaction riêng không chờ khóa dòng sinh viên).
- Index: `ux_applications_student_term`, `ux_applications_renewal_bed`, `ux_bookings_bed_term` (điều kiện đúng như spec mục 4).
- `InventoryUsage.referencedBedIds` = giường có booking bất kỳ hoặc đơn gia hạn; `roomOccupied(long roomId)` = booking `ASSIGNED|CHECKED_IN` thuộc kỳ `OPEN|ACTIVE`; `termHasApplications(long termId)`.
- `GlobalExceptionHandler` bắt `DataIntegrityViolationException`: `ux_applications_student_term` → 409 `ALREADY_APPLIED`; `ux_applications_renewal_bed` → 409 `RENEWAL_BED_UNAVAILABLE`; `ux_bookings_bed_term` → 409 `BED_TAKEN`; khác → 409 `CONFLICT`.
- Test: `MutableClock` (`set(Instant)`, `reset()`), dùng chung toàn suite, mặc định giờ hệ thống.

- [ ] Test `InUseIT` (đỏ trước): xóa phòng có booking → 409 `IN_USE`; đổi giới tính phòng có booking `ASSIGNED` của kỳ `OPEN` → 409 `IN_USE`; xóa sinh viên có đơn → 409 `IN_USE` (test 11).
- [ ] Migration + các kiểm tra trên; chạy lại `InUseIT`, `RoomIT`, `StudentIT` xanh. Commit.

### Task 2: QuotaService

**Files:** Create `registration/QuotaService.java`; Test `registration/RegistrationTestBase.java` (dựng tòa/loại phòng/phòng/kỳ OPEN/giá/sinh viên bằng SQL, mặc định đồng hồ trong đợt đăng ký mới).

**Interfaces — Produces:**
- `record QuotaRow(long roomTypeId, String roomTypeCode, String roomTypeName, Gender gender, long capacity, long booked, long holding, long paidWaiting, long remaining)`
- `List<QuotaRow> rows(long termId)` (loại phòng active × 2 giới tính), `long remaining(long termId, long roomTypeId, Gender g)`.
- `void lock(long termId, long roomTypeId, Gender g)` — `SELECT pg_advisory_xact_lock(:term, :type*2+:gender_ordinal)`.

### Task 3: Tạo đơn mới, hủy của sinh viên

**Files:** Create `registration/RegistrationService.java`, `registration/RegistrationController.java` (`/api/v1/me`), `registration/ApplicationStatus.java`, `ApplicationType.java`; Test `ApplicationIT.java`, `ConcurrencyIT.java`.

**Interfaces — Produces:**
- `ApplicationView create(long studentId, CreateRequest r)` với `record CreateRequest(@NotNull ApplicationType type, Long roomTypeId, Long termId, GroupRequest group)`, `record GroupRequest(Boolean create, String code)`.
- `ApplicationView cancelByStudent(long studentId, long appId)`; `List<ApplicationView> mine(long studentId)`.
- Thứ tự trong `create`: kiểm tra mã nhóm (nếu có, không ghi gì) → `FOR UPDATE` dòng sinh viên → chuyển đơn quá hạn sang `EXPIRED` (+ rời nhóm) → `ALREADY_APPLIED` → điều kiện mục 5 → khóa advisory → `QUOTA_EXHAUSTED` → insert → nhóm.

- [ ] `ConcurrencyIT`: test 1 (20 luồng/5 suất → đúng 5 tạo, 15 × 409 `QUOTA_EXHAUSTED`, còn 0), test 2 (5 request cùng sinh viên → 1 tạo, còn lại 409 `ALREADY_APPLIED`, không 500). Chạy bằng `ExecutorService` + `CountDownLatch` qua MockMvc (mỗi request một transaction thật).
- [ ] `ApplicationIT`: test 3, 4, 5, 10, 12 (A hủy đơn của B → 404), 13 (sau mỗi thao tác `GET /admin/terms/{id}/quota` khớp `GET /me/registration`).

### Task 4: Nhóm bạn

**Files:** Create `registration/GroupService.java`, `registration/GroupCodeGuard.java` (`@Transactional(propagation = REQUIRES_NEW)` ghi lần sai); Test `GroupIT.java`.

**Interfaces — Produces:** `void join(app, GroupRequest)`, `void leave(long appId)` (chuyển trưởng nhóm cho `group_joined_at` sớm nhất, xóa nhóm rỗng), `GroupView view(long groupId)` (`code`, `leaderStudentCode`, `members[{studentCode, fullName, status}]`); endpoint `POST/DELETE /me/applications/{id}/group`.

- [ ] Test 9 đủ 5 ý (có `twoStudents_raceForLastSeat`: 2 luồng, đúng 1 vào được, 1 × 409 `GROUP_FULL`), `wrongCodes_areLimited` (10 × 404 `GROUP_NOT_FOUND` rồi 429 `TOO_MANY_ATTEMPTS`), test 12 (người ngoài nhóm không thấy thành viên).

### Task 5: Gia hạn và markPaid

**Files:** Modify `RegistrationService` (`renewalInfo`, nhánh `RENEWAL`, `markPaid(long appId)`); Test `RenewalIT.java`.

**Interfaces — Produces:** `public void markPaid(long applicationId)` (lát 4 gọi); `record RenewalInfo(boolean eligible, Long bedSpaceId, String bedLabel /* "DOM_A-101 / B2" */, Long roomTypeId, String roomTypeName, String reason)`.

- [ ] Test 6, 7, 8.

### Task 6: API quản lý

**Files:** Create `registration/AdminApplicationController.java`; Test `AdminApplicationIT.java`.

**Interfaces — Produces:** `GET /admin/terms/{id}/applications?status&type&roomTypeId&gender&q&page&size` → `PageResult<AdminApplicationView>`; `POST /admin/applications/{id}/cancel {reason}` (`@NotBlank` → 400) → `{application, refundRequired}`; `GET /admin/terms/{id}/quota` → `List<QuotaRow>`.

- [ ] Test 10 (không lý do → 400), 12 (`DORM_STAFF` hủy → 403), lọc theo `status` và `q`, hủy đơn đã trả → `refundRequired=true`.

### Task 7: Dữ liệu demo

**Files:** Modify `db/demo/R__demo_data.sql`, `DemoSeedIT`, `README.md`.

- [ ] `FALL_2026` → `ACTIVE`, 30 booking `CHECKED_IN` (sinh viên 1–30, giường `ACTIVE` đúng giới tính theo thứ tự phòng/giường); `SPRING_2027` → `OPEN`, đợt gia hạn `[now()-1 ngày, now()+5 ngày)`, đăng ký mới `[now()+5 ngày, now()+10 ngày)`. `DemoSeedIT` kiểm tra số booking và trạng thái kỳ.

### Task 8: Giao diện

**Files:** Create `frontend/src/pages/student/RegistrationPage.tsx`, `frontend/src/pages/ApplicationsTab.tsx`, `frontend/src/pages/QuotaTab.tsx`, `frontend/src/lib/countdown.ts` (+ test); Modify `App.tsx`, `StudentLayout.tsx`, `TermDetailPage.tsx`, `api/types.ts`.

- [ ] `formatCountdown(ms)` có unit test ("2 ngày 03:04:05", âm → "đã hết").
- [ ] Trang sinh viên theo spec mục 11; tab "Đơn đăng ký" (lọc, xem chi tiết, hủy kèm lý do), tab "Suất" (`refetchInterval: 10000`).
- [ ] `npm test && npm run build` xanh; kiểm tra luồng trong Browser pane.
