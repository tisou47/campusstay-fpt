# Lát 5 — Đồng hồ demo & tác vụ theo ngày: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đồng hồ nghiệp vụ tua được (chỉ profile demo, lưu DB), bộ chạy tác vụ (hết hạn giữ chỗ theo thời điểm, chuyển trạng thái kỳ theo ngày), thanh công cụ tua trên giao diện, và 2 lỗi nhỏ còn lại của lát 3.

**Architecture:** Bean `Clock` trở thành `BusinessClock` (giờ thật + độ lệch trong bộ nhớ). Ở profile demo, `DemoClockService` đọc/ghi độ lệch ở bảng `demo_clock`. Gói `jobs/` có `JobRunner.tick()` giữ một pg advisory lock (session) trên một kết nối riêng, chạy `InstantJob` một lần và `DailyJob` từng ngày, mỗi ngày một transaction cùng với dòng `job_runs`.

**Tech Stack:** Spring Boot 4.2 / Java 21, JdbcClient, Flyway, PostgreSQL 16, Testcontainers; React 19 + antd 6 + TanStack Query; vitest.

**Spec:** `docs/superpowers/specs/2026-12-09-lat-5-demo-clock-tac-vu.md` (thiết kế tổng thể mục 10.3).

## Global Constraints

- Lỗi trả `ApiError {code, message, details}`; nghiệp vụ sai → 409/422, không 500.
- Giờ nghiệp vụ chỉ lấy từ bean `Clock`. JWT, OTP, giới hạn tần suất dùng giờ thật.
- Tài liệu, thông báo, giao diện: tiếng Việt. Định danh code: tiếng Anh.
- API demo (`/api/v1/demo/**`) chỉ tồn tại ở profile `demo` (bean `@Profile("demo")`, nơi khác 404).
- Tua: `DORM_MANAGER`, `SUPER_ADMIN`; `{hours?, days?}` ≥ 0, tổng > 0, tối đa 400 ngày → sai thì 422.
- Chỉ tua tới; không có nút "về giờ thật".

## Review Focus

1. Tiền về đúng lúc tác vụ hết hạn đang chạy trên cùng đơn → một trạng thái nhất quán, không deadlock/500 (Task 4, test song song thật).
2. Tiền về sau khi tác vụ đã hủy hóa đơn (chưa trả đồng nào) → phải đi luồng trả trễ (khôi phục / `LATE_PAYMENT_HOLD`), không phải "hoàn toàn bộ" như hóa đơn bị người hủy (Task 3, `lateMoney_afterJobCancelledInvoice_*`).
3. Hai lượt `tick` chồng nhau (scheduler + nút tua) → một lượt bị bỏ qua, không chạy ngày hai lần (Task 4).
4. Tác vụ ngày ném lỗi → ngày đó được làm lại trọn vẹn lượt sau, các ngày trước không bị lặp (Task 4).
5. Tua xong người dùng vẫn đăng nhập (JWT, OTP giờ thật) (Task 5).

---

## Quyết định khi spec không nói (ghi vào PR)

- R1. Late payment **trả đủ một lần** vào hóa đơn `CANCELLED` **của đơn `EXPIRED` và chưa nhận đồng nào** (`paid_amount = 0`) → luồng trả trễ của lát 4 (spec lát 4 dòng 109: "hóa đơn đã CANCELLED vì hết hạn"). Hóa đơn `CANCELLED` có tiền trước đó, hoặc của đơn `CANCELLED` → vẫn hoàn toàn bộ như lát 4.
- R2. Test 4 kết thúc ở một trong hai trạng thái nhất quán: (a) webhook trước → hóa đơn `PAID`, đơn đã trả; (b) tác vụ trước → đơn `EXPIRED`, hóa đơn `CANCELLED`, rồi tiền về đi luồng trễ → khôi phục/`LATE_PAYMENT_HOLD`, giao dịch `LATE`. Test dựng hết suất nên (b) cho `LATE_PAYMENT_HOLD` + `LATE`.
- R3. Thứ tự khóa của tác vụ hết hạn: đơn → hóa đơn → nhóm (đúng thứ tự của `PaymentService.apply`).
- R4. Cảnh báo "đã tới ngày mở gia hạn nhưng chưa mở" ghi đúng một lần, vào ngày `d` = ngày (giờ VN) của `renewal_open_at`.
- R5. Báo cáo chỉ ghi mục khi có thay đổi; `from` = giờ nghiệp vụ trước khi tua (lượt thường: `from = to`).
- R6. `TermPriceService.updated_at = now()` và mọi `updated_at` khác giữ giờ DB (cột kỹ thuật). `AuditedEntity` cũng vậy.
- R7. Chuyển nhóm trưởng khi không còn ai "đang hoạt động và còn hạn": tạm giao cho thành viên quá hạn sớm nhất; tác vụ hết hạn gỡ từng người, người cuối rời thì nhóm bị xóa (không khóa dòng người khác, tránh deadlock — sửa sau review).
- R8. `HOLD_EXPIRED` (409) áp dụng cả quản lý hủy đơn `PENDING_PAYMENT` đã quá hạn.
- R9. Bảng `demo_clock` tạo ở mọi profile (migration chung), chỉ profile demo đọc/ghi.
- R10. Scheduler tắt trong test (`app.jobs.scheduler-enabled=false`), test gọi `tick` trực tiếp.

## File Structure

Backend (`backend/src/main/java/vn/edu/fpt/campusstay/`):
- `common/BusinessClock.java` (mới) — Clock có độ lệch.
- `common/ClockConfig.java` — bean `BusinessClock`.
- `common/ClockController.java` (mới) — `GET /api/v1/clock`.
- `jobs/JobReport.java`, `jobs/InstantJob.java`, `jobs/DailyJob.java`, `jobs/JobRunner.java`, `jobs/JobScheduler.java`, `jobs/ExpireHoldsJob.java`, `jobs/TermStatusJob.java`, `jobs/DemoClockService.java`, `jobs/DemoController.java` (mới).
- `registration/RegistrationService.java` — `expireLapsed`, `HOLD_EXPIRED` khi hủy, `expired_at`.
- `registration/GroupService.java` — `leave(app, now)` bỏ qua thành viên quá hạn.
- `payment/InvoiceService.java` — `settled_at` theo Clock. `payment/PaymentService.java` — R1. `payment/SepayAdapter.java` — Clock.
- `resources/db/migration/V6__jobs_demo_clock.sql` (mới), `resources/application.yml`.

Test (`backend/src/test/java/vn/edu/fpt/campusstay/`): `MutableClock` (kế thừa `BusinessClock`), `TestcontainersConfiguration` (bean `CountingDailyJob`), `IntegrationTest` (tắt scheduler), `registration/ExpiryJobIT`, `registration/JobConcurrencyIT`, `registration/DailyJobIT`, `jobs/DemoClockIT`, `common/RealTimeGuardTest`, `registration/Slice3MinorsIT`.

Frontend: `src/api/types.ts` (`ClockInfo`, `TickReport`), `src/lib/format.ts` (`formatOffset`), `src/components/DemoClockBar.tsx` (mới), `src/layouts/StaffLayout.tsx`, `src/layouts/StudentLayout.tsx`, `src/lib/countdown.ts` (`onExpire`), các trang dùng `useCountdown`.

---

### Task 1: BusinessClock, bảng mới, audit giờ thật, test canh gác

**Files:** Create `common/BusinessClock.java`, `V6__jobs_demo_clock.sql`, test `common/RealTimeGuardTest.java`. Modify `ClockConfig`, `MutableClock`, `TestcontainersConfiguration`, `InvoiceService`, `SepayAdapter`, `SepayAdapterTest`.

**Interfaces — Produces:**
- `public class BusinessClock extends Clock { BusinessClock(Clock base); Duration offset(); void setOffset(Duration); }` — `instant() = base.instant() + offset`, zone `ClockConfig.ZONE`.
- `ClockConfig`: `@Bean BusinessClock clock()`.
- `MutableClock extends BusinessClock` (set/reset giữ nguyên; `reset()` cũng đưa offset về 0).
- V6: `demo_clock(id INT PK CHECK id=1, offset_seconds BIGINT NOT NULL DEFAULT 0 CHECK ≥ 0, updated_at, updated_by)` + dòng id 1; `job_runs(job_name VARCHAR PK, last_run_date DATE, last_run_at TIMESTAMPTZ, last_result JSONB)`; `room_applications.expired_at TIMESTAMPTZ`.
- `InvoiceService(JdbcClient, SettingsService, Environment, Clock)`; `SepayAdapter(String key, JsonMapper, Clock)`.

- [ ] Step 1: `RealTimeGuardTest.noRealTimeReadsOutsideAllowList` — quét mọi `.java` trong `src/main/java`, regex `\b(Instant|LocalDate|LocalDateTime|OffsetDateTime|ZonedDateTime|LocalTime|Year|YearMonth)\.now\(\s*\)` và `\bClock\.system(UTC|DefaultZone)?\(`; allow-list có chú thích: `JwtService` (hạn token giờ thật), `OtpService` (OTP), `GroupCodeGuard` (giới hạn tần suất), `ClockConfig` (nguồn giờ thật của BusinessClock). Assert danh sách vi phạm rỗng. Chạy → FAIL vì `SepayAdapter`.
- [ ] Step 2: `BusinessClockTest.offsetAddsToBase` (unit, base `Clock.fixed`): offset 5 ngày → `instant()` = base + 5 ngày; `LocalDate.now(clock)` theo `ZONE`. FAIL (chưa có lớp).
- [ ] Step 3: implement `BusinessClock`, `ClockConfig`, `MutableClock`, V6; `SepayAdapter` fallback `clock.instant()`; `InvoiceService.cancelForApplication` ghi `settled_at = clock.instant()`.
- [ ] Step 4: chạy hai test + `SepayAdapterTest` + `PaymentIT` → PASS. Commit `feat(clock): BusinessClock, bảng job_runs/demo_clock, test canh gác giờ thật`.

### Task 2: Lỗi nhỏ lát 3 (trưởng nhóm, HOLD_EXPIRED)

**Files:** Modify `GroupService.leave`, `RegistrationService` (mọi lời gọi `leave`, `cancelByStudent`, `cancelByManager`). Test `registration/Slice3MinorsIT`.

**Interfaces — Produces:** `void GroupService.leave(RegistrationService.App app, Instant now)`.

- [ ] Step 1: tests (extends `RegistrationTestBase`):
  - `leaderLeaves_skipsLapsedMember_handsToLiveOne`: A tạo nhóm, B vào, C vào; đặt `hold_expires_at` của B về quá khứ bằng SQL; A rời nhóm → `leader_student_id` = C.
  - `leaderLeaves_onlyLapsedLeft_groupDeleted`: A, B; B quá hạn; A rời → nhóm bị xóa, `group_id` của B = NULL.
  - `cancel_lapsedHold_409HoldExpired`: sinh viên giữ chỗ, clock +25h, `DELETE /me/applications/{id}` → 409 `HOLD_EXPIRED`, trạng thái lưu vẫn `PENDING_PAYMENT`. Tương tự quản lý hủy → 409 `HOLD_EXPIRED`.
- [ ] Step 2: chạy → FAIL.
- [ ] Step 3: implement (R7, R8). Ứng viên trưởng nhóm: `status IN ('PAID_WAITING_ALLOCATION','ALLOCATED') OR (status='PENDING_PAYMENT' AND hold_expires_at > now)`, sắp theo `group_joined_at, id`.
- [ ] Step 4: chạy `Slice3MinorsIT`, `GroupIT`, `ApplicationIT`, `AdminApplicationIT` → PASS. Commit.

### Task 3: Tác vụ hết hạn giữ chỗ + JobRunner + late payment trên hóa đơn đã hủy

**Files:** Create `jobs/JobReport.java`, `jobs/InstantJob.java`, `jobs/DailyJob.java`, `jobs/JobRunner.java`, `jobs/JobScheduler.java`, `jobs/ExpireHoldsJob.java`. Modify `RegistrationService` (`expireLapsed`), `PaymentService.apply` (R1), `application.yml`, `IntegrationTest` (property tắt scheduler), `RegistrationTestBase` (TRUNCATE `job_runs`). Test `registration/ExpiryJobIT`.

**Interfaces — Produces:**
- `public record JobReport(Instant from, Instant to, boolean skipped, List<Item> items) { public record Item(String job, LocalDate date, String summary) {} }`
- `public interface InstantJob { String name(); Optional<String> run(Instant now); }` (gọi ngoài transaction; tự lo transaction).
- `public interface DailyJob { String name(); List<String> run(LocalDate day); }` (gọi trong transaction của ngày).
- `JobRunner.tick(Instant from, boolean wait): JobReport` — `wait=false` dùng `pg_try_advisory_lock`, bận → `skipped=true`; `wait=true` dùng `pg_advisory_lock`. Khóa: hằng `JOB_LOCK_KEY`.
- `RegistrationService.ExpireResult expireLapsed(long applicationId)` (`@Transactional`) — `record ExpireResult(boolean expired, boolean invoiceCancelled)`.
- `JobScheduler`: `@Configuration @EnableScheduling @ConditionalOnProperty(app.jobs.scheduler-enabled, matchIfMissing=true)`, `@Scheduled(fixedDelay 60s, initialDelay 60s)` gọi `tick(now, false)` và log báo cáo.

- [ ] Step 1: tests (extends `PaymentTestBase`, autowire `JobRunner`):
  - `expiry_after25h_expiresCancelsInvoiceFreesSlotLeavesGroup` (spec 7.1): A giữ chỗ tạo nhóm, B vào nhóm; B giữ chỗ sau A 1 giờ… clock +25h kể từ A (B còn hạn) → tick: đơn A `EXPIRED` có `expired_at`, hóa đơn A `CANCELLED`, `remaining` tăng đúng 1, A không còn `group_id`, trưởng nhóm = B; báo cáo có mục "1 đơn hết hạn, 1 hóa đơn bị hủy".
  - `partialThenExpired_invoiceCancelled_refundDueEqualsPaid` (7.2): trả 1.000.000 rồi +25h, tick → hóa đơn `CANCELLED`, tổng `refund_due` = 1.000.000.
  - `lateMoney_afterJobCancelledInvoice_slotLeft_restored` (7.3): +25h, tick, rồi `payments.receive` đủ tiền → đơn `PAID_WAITING_ALLOCATION`, hóa đơn `PAID`, giao dịch `LATE`.
  - `lateMoney_afterJobCancelledInvoice_noSlot_lateHold` (7.3): loại phòng sức chứa 1 phòng; sau khi đơn hết hạn, sinh viên khác giữ suất; tiền về → `LATE_PAYMENT_HOLD`, `refund_due` = toàn bộ.
  - `tickTwice_secondChangesNothing` (7.7): tick, chụp bảng `room_applications/invoices/payment_transactions/job_runs.last_run_date`, tick lần 2 → báo cáo không có mục, dữ liệu như cũ.
  - `cancelledByStudent_thenMoney_stillFullRefund` (giữ quy tắc lát 4): hủy đơn rồi tiền về → `LATE`, refund toàn bộ, đơn vẫn `CANCELLED`.
- [ ] Step 2: chạy → FAIL (chưa có `JobRunner`).
- [ ] Step 3: implement. `ExpireHoldsJob.run`: lấy id `PENDING_PAYMENT AND hold_expires_at <= now`, gọi `expireLapsed` từng đơn (try/catch log, đếm). `expireLapsed`: khóa đơn (`FOR UPDATE`) → nếu không còn `PENDING_PAYMENT` quá hạn thì `(false,false)`; khóa hóa đơn `UNPAID/PARTIALLY_PAID FOR UPDATE`; `UPDATE … SET status='EXPIRED', expired_at=? WHERE id=? AND status='PENDING_PAYMENT'`; `invoices.cancelForApplication`; `groups.leave(app, now)` (R3). Các chỗ đặt `EXPIRED` khác cũng ghi `expired_at`. `PaymentService.apply`: nhánh CANCELLED chỉ khi không thỏa R1.
- [ ] Step 4: chạy `ExpiryJobIT` + `PaymentIT` + `WebhookIT` + `InvoiceIT` → PASS. Commit.

### Task 4: Tác vụ theo ngày (kỳ học) + chạy song song

**Files:** Create `jobs/TermStatusJob.java`. Test helper `CountingDailyJob` (test, bean trong `TestcontainersConfiguration`). Tests `registration/DailyJobIT`, `registration/JobConcurrencyIT`.

**Interfaces:**
- Consumes `TermService.list()`, `TermService.changeStatus(id, target)`.
- `CountingDailyJob implements DailyJob` (name `test-counter`): `Map<LocalDate,Integer> runs`, `failOn(LocalDate)`, `blockOn(CountDownLatch entered, CountDownLatch release)`, `reset()`. Mặc định không làm gì.
- `TermStatusJob.run(day)`: `OPEN` và `day ≥ start_date` → `ACTIVE` (+ cảnh báo N đơn `PAID_WAITING_ALLOCATION`); `ACTIVE` và `day > end_date` → `CLOSED`; `DRAFT` có ngày `renewal_open_at` = `day` → cảnh báo (R4).

- [ ] Step 1: tests:
  - `DailyJobIT.advance10Days_acrossStart_activeOnStartDay` (7.5): sửa `spring.start_date = NOW+5 ngày` và `fall.end_date` trước đó; tick tại NOW (khởi tạo), clock +10 ngày, tick → báo cáo có mục kỳ Spring ACTIVE với `date` = `start_date`; `job_runs.last_run_date` của mọi job = hôm nay; `counter.runs` có đúng 10 ngày, mỗi ngày 1.
  - `advance200Days_openActiveClosedInOrder` (7.6): báo cáo có ACTIVE (ngày start) trước CLOSED (ngày end+1), trạng thái cuối `CLOSED`.
  - `failOnDay3_lastRunStopsAtDay2_nextTickResumes` (7.8).
  - `noRow_startsToday_noBackfill`: tick lần đầu chỉ chạy đúng hôm nay.
  - `JobConcurrencyIT.expiryJobVsWebhook_realParallel_consistent` (7.4a, R2): hết suất, đơn quá hạn; 2 luồng, mỗi luồng một transaction thật, cùng đợi `CyclicBarrier`, một luồng `jobRunner.tick`, một luồng `payments.receive` đủ tiền; lặp 10 lần với dữ liệu mới; mỗi lần: không exception, trạng thái là (`LATE_PAYMENT_HOLD`, hóa đơn PAID, giao dịch LATE refund toàn bộ) — vì luồng trễ chạy dù ai trước — và không bao giờ đơn `EXPIRED` + hóa đơn `PAID`.
  - `twoTicksAtOnce_oneSkipped_noDoubleEffect` (7.4b): `counter.blockOn` giữ lượt 1; lượt 2 (`wait=false`) trả `skipped=true`; thả lượt 1; mỗi ngày chạy 1 lần.
- [ ] Step 2: chạy → FAIL.
- [ ] Step 3: implement `TermStatusJob`, bean test.
- [ ] Step 4: chạy cả 2 IT + `TermIT` → PASS. Commit.

### Task 5: API đồng hồ + tua thời gian (demo)

**Files:** Create `jobs/DemoClockService.java`, `jobs/DemoController.java`, `common/ClockController.java`. Test `jobs/DemoClockIT` (`@ActiveProfiles("demo")`, property riêng để có context riêng), thêm vào IT thường: `clockApi_nonDemo_demoFalse`, `advance_nonDemo_404`.

**Interfaces — Produces:**
- `GET /api/v1/clock` → `{ now, zone, demo, offsetSeconds }` (mọi người đã đăng nhập).
- `DemoClockService` (`@Profile("demo")`): `@PostConstruct load()` → `load(BusinessClock)` đọc `demo_clock`; `synchronized JobReport advance(Integer hours, Integer days)`: kiểm tra (422 `INVALID_ADVANCE`), `UPDATE demo_clock SET offset_seconds = offset_seconds + ?, updated_at = now(), updated_by = ? WHERE id = 1 RETURNING offset_seconds`, `clock.setOffset`, rồi `runner.tick(oldNow, true)`.
- `POST /api/v1/demo/clock/advance`, `POST /api/v1/demo/jobs/run` — `@PreAuthorize("hasAnyRole('DORM_MANAGER','SUPER_ADMIN')")`.

- [ ] Step 1: `DemoClockIT` tests:
  - `advance_validation` (7.10): `{days:-1}`, `{}`, `{hours:0,days:0}`, `{days:401}` → 422; `DORM_STAFF` → 403; `{hours:1}` → 200 có `from`, `to`.
  - `offsetPersisted_newClockReadsIt` (7.9): +5 ngày; `new BusinessClock(Clock.systemUTC())` + `service.load(newClock)` → offset 5 ngày.
  - `tokenAndOtpSurviveAdvance` (7.11): cấp token trước, xin OTP (đọc mã từ mail mock), +30 ngày, token gọi `GET /api/v1/clock` → 200, `offsetSeconds` = …, xác thực OTP → 200.
  - `jobsRun_returnsReport`.
  - Mỗi test `@AfterEach` đưa `demo_clock` và offset về 0.
- [ ] Step 2: FAIL. Step 3: implement. Step 4: PASS + `DemoSeedIT`. Commit.

### Task 6: Giao diện

**Files:** `src/api/types.ts`, `src/lib/format.ts` (+ test), `src/components/DemoClockBar.tsx`, `StaffLayout`, `StudentLayout`, `src/lib/countdown.ts`, trang dùng `useCountdown`.

- [ ] Step 1: `format.test.ts`: `formatOffset(0)` = `"không lệch"`, `formatOffset(3*86400)` = `"+3 ngày"`, `formatOffset(3600)` = `"+1 giờ"`, `formatOffset(90000)` = `"+1 ngày 1 giờ"`. FAIL → implement → PASS.
- [ ] Step 2: `DemoClockBar({ editable })`: `useQuery(['clock'])` (refetch 30s), ẩn khi `demo=false`; thanh cam "Giờ demo: dd/MM/yyyy HH:mm (lệch …)"; khi `editable`: nút **+1 giờ**, **+1 ngày**, **+7 ngày**, **Tùy chọn…** (modal ngày/giờ), **Chạy tác vụ**; xong → `Modal.info` tóm tắt (`"Không có thay đổi"` nếu rỗng) và `queryClient.invalidateQueries()`. Nhân viên `editable` theo vai trò `DORM_MANAGER|SUPER_ADMIN`; sinh viên `editable=false`.
- [ ] Step 3: `useCountdown(target, server, onExpire?)` gọi `onExpire` một lần khi về 0; trang đăng ký/hóa đơn truyền `refetch`.
- [ ] Step 4: `npm test && npm run build` → PASS. Commit.

### Task 7: Review, E2E, README, PR

- [ ] Review toàn nhánh (model mạnh nhất); sửa Critical/Important, mỗi lỗi một test RED→GREEN.
- [ ] E2E profile demo trên Browser pane theo kịch bản spec mục 1; README thêm mục "Chạy lại demo từ đầu" (`docker compose down -v`).
- [ ] `./mvnw verify`, `npm test && npm run build`; push; PR tiếng Việt; chờ CI.
