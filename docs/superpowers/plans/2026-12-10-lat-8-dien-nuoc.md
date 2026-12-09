# Lát 8 — Điện nước: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Monthly utility periods: per-room meter readings (form + all-or-nothing CSV), night-based split with largest-remainder rounding, preview → issue one UTILITY invoice per student per month, student breakdown, unpaid utility deducted from the deposit at check-out.

**Architecture:** New package `vn.edu.fpt.campusstay.utility` (JdbcClient, like slices 3–7). The money math is a pure `UtilitySplit` (unit-tested, no DB). `UtilityLoader` reads one period's inputs (readings, stays with their nights, quotas, prices) in a few set queries and hashes exactly what it read (slice-6 pattern); preview stores `utility_room_results` + `utility_shares`; issue recomputes the hash (409 `STALE_PREVIEW`) and creates invoices through a new `InvoiceService.createUtility`. The existing webhook pays them (application_id null → plain PAID). Check-out settlement in `StayService` deducts open UTILITY invoices oldest first.

**Tech Stack:** Spring Boot 4.2 / Java 21, Flyway, PostgreSQL 16 + Testcontainers, React 19 + antd 6 + react-query, vitest.

**Spec:** `docs/superpowers/specs/2026-12-10-lat-8-dien-nuoc.md` (BA approved: §7.1 option A, §7.2 keep `Q = quota_per_bed × Σd / D`). Design §6.9, §9.2.

## Global Constraints

- Errors are `ApiError {code, message, details}` via `BusinessException`; business errors 409/422.
- Business time only from the injected `Clock` (`LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE)`).
- Money NUMERIC(12,0) VND as `BigDecimal`/`long` đồng; readings NUMERIC(12,2).
- UI/doc text Vietnamese; identifiers English.
- New setting `UTILITY_DUE_DAYS` INTEGER, group FINANCE, default 10, range 1–60.
- `ELEC_PRICE_PER_KWH`, `WATER_PRICE_PER_M3` already exist; their description changes to "kỳ chốt đã phát hành giữ đơn giá cũ".
- Rounding: `T = round(E × giá_điện) + round(W × giá_nước)` half-up to the đồng; split by largest remainder, tie → smaller booking id first.
- Roles: readings write `DORM_STAFF`, `DORM_MANAGER`; open period `ACCOUNTANT`, `DORM_MANAGER`; preview/issue `ACCOUNTANT`; reads any staff role; students 403.

## Rulings (spec silent; each goes in the PR with its cost)

1. **Paths** under `/api/v1/admin/utility-periods` (every staff API lives under `/admin`, which the security chain already restricts to staff). Cost: none, paths only.
2. **Exact quota math:** `E × price = (used × D − quota × Σd) × price / D`, computed in BigDecimal then rounded half-up once; `E` shown rounded to 2 decimals. No intermediate rounding of Q. Cost: none (more exact than rounding Q first).
3. **Nights of a same-bed rollover** run on until the successor's `check_in_date` (the break between terms counts, on the old booking), so a renewer's nights never break. Cost if wrong: the break days (e.g. 01–03/01) billed to renewers who maybe went home.
4. **Stays counted:** bookings with `check_in_date IS NOT NULL` and status `CHECKED_IN`, `CHECKED_OUT`, `TRANSFERRED`; open-ended → end of month.
5. **Readings list** = every ACTIVE room of the building, flagged `required` when it has ≥1 night; staff may also enter an empty room (that is how "Phòng trống có tiêu thụ" gets data). Progress counts required rooms only.
6. **`prev` auto-fill** = `curr` of the room's latest reading in an earlier period. Without one, `prev` is required (422 `PREV_REQUIRED`). Given `prev` ≠ auto and `meterReplaced=false` → 422 `PREV_LOCKED`; `meterReplaced=true` needs a note → 422 `NOTE_REQUIRED`. Consumption of a replaced month = `curr − prev` of the new meter only. Cost: the old meter's last days are not billed.
7. **Anomaly warning:** usage > 5 × average of the room's readings in up to 3 earlier periods (only when ≥1 exists), electricity and water separately; warnings never block.
8. **CSV** errors → 200 with `{total, saved: 0, errors[], warnings[]}`; no errors → all rows saved in one transaction. A CSV row whose `elec_prev`/`water_prev` are given without `meter_replaced=true` → row error.
9. **Issue without preview** → 422 `PREVIEW_REQUIRED`; second issue → 409 `ALREADY_ISSUED`; reading edit on an ISSUED period → 409 `PERIOD_ISSUED`; open existing month → 409 `PERIOD_EXISTS`.
10. **Stale hash** covers prices, every reading, every counted stay (id, student, room, in, effective out), room-type quotas of rooms with readings. Editing a reading leaves the status PREVIEWED; issue catches it.
11. **Invoice term:** term containing the month's last day, else the term of the student's latest booking in the shares.
12. **Deposit order at check-out:** damage first (its shortfall still becomes the DAMAGE invoice as in slice 7), then what is left pays UTILITY invoices oldest first (by id). A partly covered invoice becomes `PARTIALLY_PAID`, so the shortfall sits on the newest invoices. `unpaidUtilityAmount` in the settlement = what the deposit paid. New `invoices.note` holds "Trừ vào cọc khi trả phòng". Continuing student: nothing deducted. Cost if wrong: order of damage vs utility.
13. **No-show / forced leave** deposit refunds also deduct open UTILITY invoices (same helper). Cost: none for students with no debt.
14. **Emails** go after commit (`TransactionSynchronization.afterCommit`); failure only logged.

## Review Focus

1. Room with readings but zero nights (empty room with usage) must not divide by Σd = 0 → listed in `emptyRoomsWithUsage`, no shares (Task 4 test `emptyRoomWithUsage_reportedNoInvoice`).
2. Room-type quota 0 or usage below quota → T = 0, no invoice line, no zero-amount invoice (Task 2 unit `usageBelowQuota_zero`, Task 5 `zeroTotalRoom_noLine`).
3. Webhook overpay/underpay on a UTILITY invoice behaves like other charges (Task 5 `utilityPaidByWebhook_paid` + underpay → PARTIALLY_PAID).
4. Two clerks saving the same room twice → one row (UNIQUE upsert), not a 500 (Task 3 `saveTwice_updates`).
5. CSV with unknown building/room, a non-number, duplicate room → row errors, nothing saved (Task 3 `csvOneBadRow_nothingSaved`).

---

### Task 1: `UtilitySplit` — pure algorithm (spec §4, tests 9.1–9.5 unit parts)

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/utility/UtilitySplit.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/utility/UtilitySplitTest.java`

**Interfaces — Produces:**
```java
final class UtilitySplit {
  static long nights(LocalDate checkIn, LocalDate checkOut /*nullable*/, YearMonth month);
  record Stay(long bookingId, long studentId, long nights) {}
  record Room(BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuotaPerBed, BigDecimal waterQuotaPerBed,
              int days, BigDecimal elecPrice, BigDecimal waterPrice, List<Stay> stays) {}
  record Share(long bookingId, long studentId, long nights, long amount) {}
  record Result(long totalNights, BigDecimal elecQuota, BigDecimal waterQuota, BigDecimal elecExcess,
                BigDecimal waterExcess, long elecAmount, long waterAmount, long total, List<Share> shares) {}
  static Result split(Room room);
  static long[] largestRemainder(long total, long[] weights, long[] ids);
}
```
`split`: Σd = 0 → total computed, shares empty. Quota/excess shown at scale 2 half-up; amounts per ruling 2.

- [ ] **Step 1: tests** (all must fail to compile first)
  - `handExample_fourFullMonth`: 4 stays × 30 nights, D=30, quota 50, used 260, price 3500, water used 0 → elecExcess 60.00, elecAmount 210000, every share 52500.
  - `handExample_withWater`: same + water used 16+2.5=18.5 with quota 4/bed → waterExcess 2.50, waterAmount 37500, total 247500, shares 61875 each.
  - `largestRemainder_threeEqual`: total 100000, weights {10,10,10}, ids {7,3,5} → id 3 gets 33334, others 33333, sum 100000.
  - `largestRemainder_tieSmallerIdFirst`: total 2, weights {1,1,1}, ids {9,4,6} → ids 4 and 6 get 1, id 9 gets 0.
  - `property_1000runs_seed42`: `new Random(42)`, 1000 runs, 1–8 stays with nights 0–31 (Σ>0), total 0–5,000,000 → Σ = total, every ≥ 0, `|T_i·Σd − total·d_i| < Σd` for each i.
  - `nights_in10_out20` → 10; `nights_transferDay15`: old (2026-09-07, 2026-11-15) Nov → 14, new (2026-11-15, null) Nov → 16; `nights_neverCheckedIn` (null in) → 0; `nights_spanAcrossMonths` (2026-09-07, null) Nov → 30.
  - `quotaBySumOfNights_twoOfFour`: 2 stays × 30, D 30, quota 50 → elecQuota 100.00.
  - `usageBelowQuota_zero` → total 0, shares all 0; `emptyRoom_noShares`: stays empty, used 100 → total > 0, shares empty, totalNights 0.
- [ ] **Step 2:** `cd backend && ./mvnw -q test -Dtest=UtilitySplitTest` → compile failure.
- [ ] **Step 3:** implement `UtilitySplit`.
- [ ] **Step 4:** same command → PASS.
- [ ] **Step 5:** commit `feat(utility): thuật toán chia tiền điện nước theo đêm ở, làm tròn phần dư lớn nhất`.

### Task 2: Schema, periods, readings, CSV (spec §3, tests 9.6, 9.7, 9.12 readings part)

**Files:**
- Create: `backend/src/main/resources/db/migration/V9__utilities.sql`
- Modify: `settings/SettingKey.java` (UTILITY_DUE_DAYS; price descriptions)
- Modify: `student/SimpleCsv.java` → `public` class and `parse`
- Create: `utility/UtilityPeriodService.java`, `utility/ReadingService.java`, `utility/UtilityController.java`
- Test: `operations/OperationsTestBase.java` (truncate new tables), `operations/UtilityTestBase.java` (helpers), `operations/UtilityReadingIT.java`

(Utility ITs live in the `operations` test package to reuse `OperationsTestBase`'s package-private fixtures.)

V9:
```sql
utility_periods(id, month DATE NOT NULL UNIQUE CHECK (extract(day FROM month) = 1), status OPEN|PREVIEWED|ISSUED,
  elec_price NUMERIC(12,0), water_price NUMERIC(12,0), preview_hash VARCHAR(64), previewed_at, issued_at, issued_by,
  created_by, created_at)
meter_readings(id, period_id, room_id, elec_prev, elec_curr, water_prev, water_curr NUMERIC(12,2) NOT NULL,
  meter_replaced BOOLEAN NOT NULL DEFAULT FALSE, note, entered_by, entered_at,
  UNIQUE(period_id, room_id), CHECK (elec_curr >= elec_prev AND water_curr >= water_prev AND elec_prev >= 0 AND water_prev >= 0))
utility_room_results(period_id, room_id, PK(period_id, room_id), days, total_nights, elec_used, water_used,
  elec_quota, water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
utility_shares(id, period_id, room_id, booking_id → bookings, student_id, nights, amount, invoice_id → invoices)
invoices ADD utility_period_id → utility_periods, ADD note TEXT;
  UNIQUE INDEX (student_id, utility_period_id) WHERE kind = 'UTILITY'
invoice_lines CHECK adds 'UTILITY'
```

**Interfaces — Produces:**
- `UtilityPeriodService.create(LocalDate month) → PeriodView`, `list() → List<PeriodView>`, `get(id) → PeriodView`, `lockForUpdate(id) → Period` (package), `PeriodView(id, month, status, elecPrice, waterPrice, issuedAt, …summary fields filled by Task 4)`.
- `ReadingService.list(periodId, buildingId) → List<ReadingRow(roomId, buildingCode, roomNumber, required, autoPrev elec/water (nullable), reading fields (nullable), warnings)>`
- `ReadingService.save(periodId, roomId, ReadingInput(elecPrev?, elecCurr, waterPrev?, waterCurr, meterReplaced, note)) → ReadingRow`
- `ReadingService.importCsv(periodId, MultipartFile) → CsvReport(total, saved, List<ImportReport.Issue> errors, warnings)`
- Codes: `MONTH_NOT_ENDED` 422, `PERIOD_EXISTS` 409, `PERIOD_ISSUED` 409, `READING_DECREASED` 422, `PREV_REQUIRED` 422, `PREV_LOCKED` 422, `NOTE_REQUIRED` 422.
- Endpoints: `POST/GET /admin/utility-periods`, `GET /{id}`, `GET /{id}/readings?buildingId=`, `PUT /{id}/readings/{roomId}`, `POST /{id}/readings/import` (multipart `file`).
- Nights per room for `required` use the stays SQL of Task 3 (`UtilityLoader.stays(month)`); write that query here and reuse it.

- [ ] **Step 1: tests** in `UtilityReadingIT` (clock 2026-12-09):
  - `openNovember_ok_openDecember_422MonthNotEnded`, `openTwice_409PeriodExists`.
  - `currBelowPrev_422`; `prevAutoFilledFromPreviousMonth` (Oct reading curr 1200 → Nov list `autoElecPrev` 1200, save without prev stores 1200); `changePrevWithoutMeterReplaced_422PrevLocked`; `meterReplacedWithNote_acceptsNewPrev`; `firstMonthWithoutPrev_422PrevRequired`.
  - `listRequiredRooms`: room with a CHECKED_IN booking → required, empty room → not required, both listed.
  - `saveTwice_updates` (one row, second value kept).
  - `anomaly_warnsButSaves` (3 previous months of 100 kWh, now 600 → warning, 200).
  - `csvOneBadRow_nothingSaved` (3 rows, row 3 unknown room, row 2 "abc" → errors for rows 3 and 4 by file row number, 0 rows in table) and `csvAllValid_saved`.
  - `readingsOnIssuedPeriod_409` (status set by SQL).
  - Permissions: `accountantSavesReading_403`, `studentListsPeriods_403`.
- [ ] **Step 2:** `./mvnw -q verify -Dit.test=UtilityReadingIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → fail (404/compile).
- [ ] **Step 3:** implement migration, services, controller; add the four new tables to the `OperationsTestBase` truncate lists.
- [ ] **Step 4:** same command → PASS.
- [ ] **Step 5:** commit `feat(utility): kỳ chốt điện nước, nhập chỉ số công tơ, nhập CSV tất cả hoặc không`.

### Task 3: Preview — loader, hash, shares (spec §4–§5 preview, tests 9.4 IT, 9.5, 9.6 missing, 9.9, 9.13)

**Files:**
- Create: `utility/UtilityLoader.java`, `utility/UtilityService.java` (preview/issue/shares)
- Modify: `utility/UtilityController.java`
- Test: `operations/UtilityPreviewIT.java`

**Interfaces:**
- Consumes: `UtilitySplit.split/nights`, `UtilityPeriodService.lockForUpdate`.
- Produces:
  - `UtilityLoader.load(Period p, BigDecimal elecPrice, BigDecimal waterPrice) → Inputs(Map<Long, RoomInput> rooms /*rooms with nights or readings*/, List<Missing> missing, String hash)`
  - `UtilityService.preview(periodId) → PeriodView` (summary: `totalAmount`, `roomsOver`, `invoiceCount`, `emptyRoomsWithUsage: List<RoomRef>`), `rooms(periodId) → List<RoomResultView>`, `shares(periodId, roomId) → List<ShareView(bookingId, studentId, studentCode, fullName, nights, amount)>`
  - Code `MISSING_READINGS` 422 with `details` = list of `{roomId, buildingCode, roomNumber}`.
- Stays SQL: bookings joined to bed → room; `effective_out = CASE WHEN status='CHECKED_OUT' AND successor(previous_booking_id = b.id, same bed, check_in_date NOT NULL).check_in_date > b.check_out_date THEN successor.check_in_date ELSE b.check_out_date END`; filter `check_in_date < next month` and `(effective_out IS NULL OR effective_out > first day)`.
- Writes: delete old results/shares of the period, batch-insert new (`JdbcTemplate.batchUpdate`), status PREVIEWED, `preview_hash`, `previewed_at`.

- [ ] **Step 1: tests** `UtilityPreviewIT` (month Nov 2026, D 30; room types get quota by SQL):
  - `fourFullMonth_handExample` (4 CHECKED_IN, quota 50, prev 1000 curr 1260 → room total 210000, each share 52500).
  - `transferOn15_nightsSplitBetweenRooms` (real transfer via `POST /admin/bookings/{id}/transfer` with clock 2026-11-15 → old room 14 nights, new room 16).
  - `checkIn10_checkOut20_tenNights` (real check-in/check-out endpoints with clock moves).
  - `noShowAndAssigned_zeroNights_roomNotRequired`.
  - `rolloverAcrossTerms_continuousNights` (Dec 2026 period, clock 2027-01-05: Fall booking CHECKED_OUT 2026-12-31, successor same bed CHECKED_IN 2027-01-04 → Dec 31 nights; Jan period: old booking 3 + new 28 = 31 for the student).
  - `twoOfFourBeds_quotaIsTwoShares` (quota 100.00 in room result).
  - `missingReading_422WithList`.
  - `emptyRoomWithUsage_reportedNoInvoice` (room listed in `emptyRoomsWithUsage`, no shares).
  - `previewTwice_replacesShares`.
  - `perf_300rooms6people_under3s` (bulk SQL fixtures, warm-up call, then timed preview < 3000 ms).
- [ ] **Step 2:** run IT → fail. **Step 3:** implement. **Step 4:** PASS.
- [ ] **Step 5:** commit `feat(utility): xem trước bảng chia điện nước theo phòng và sinh viên`.

### Task 4: Issue, invoices, email, breakdown, payment (spec §5 issue, tests 9.8, 9.10, 9.12)

**Files:**
- Modify: `payment/InvoiceService.java` (`createUtility`, `InvoiceView.note`, `InvoiceView.utility`)
- Create: `utility/UtilityMailer.java`
- Modify: `utility/UtilityService.java`, `utility/UtilityController.java`
- Test: `operations/UtilityIssueIT.java`

**Interfaces — Produces:**
- `InvoiceService.createUtility(long studentId, long termId, long periodId, List<Line> lines, Instant dueAt) → long` (kind `UTILITY`, amount = Σ lines).
- `InvoiceService.UtilityDetail(String room, BigDecimal elecUsed, BigDecimal elecQuota, BigDecimal elecExcess, BigDecimal elecPrice, BigDecimal waterUsed, BigDecimal waterQuota, BigDecimal waterExcess, BigDecimal waterPrice, BigDecimal roomTotal, long nights, long roomNights, BigDecimal amount)`; `InvoiceView` gains `String note` and `List<UtilityDetail> utility` (empty unless UTILITY, detail views only).
- `UtilityService.issue(periodId) → PeriodView`: lock period; ISSUED → 409 `ALREADY_ISSUED`; OPEN → 422 `PREVIEW_REQUIRED`; reload with current prices, hash ≠ → 409 `STALE_PREVIEW`; one invoice per student with Σ > 0, one `UTILITY` line per room ("Điện nước tháng MM/YYYY — phòng {building}-{room}: {n}/{Σd} đêm"), shares get `invoice_id`, period gets prices/issued_at/issued_by; due = now + `UTILITY_DUE_DAYS` days; mail after commit, subject "Hóa đơn điện nước tháng MM/YYYY".

- [ ] **Step 1: tests** `UtilityIssueIT`:
  - `issue_oneInvoicePerStudent_lineperRoom` (transfer student → 1 invoice, 2 lines; room sums = T).
  - `issue_sendsMail` (`verify(mailSender, times(n)).send(SimpleMailMessage)` subject contains "Hóa đơn điện nước tháng 11/2026").
  - `issueTwice_409`, `issueWithoutPreview_422`, `editReadingAfterPreview_409StalePreview`, `changePriceAfterPreview_409StalePreview`.
  - `priceChangeAfterIssue_invoicesUnchanged` (period keeps 3500; invoice amount unchanged).
  - `zeroTotalRoom_noLine`.
  - `studentSeesBreakdown` (`GET /me/invoices/{id}` → `utility[0].nights`, `roomNights`, `elecExcess`).
  - `utilityPaidByWebhook_paid` (SePay webhook with code → PAID) and underpay → PARTIALLY_PAID.
  - `staffIssues_403`, `studentPreview_403`.
- [ ] Steps 2–4 RED → implement → GREEN. **Step 5:** commit `feat(utility): phát hành hóa đơn điện nước, email, chi tiết cách tính cho sinh viên`.

### Task 5: Unpaid utility at check-out (spec §6, test 9.11)

**Files:**
- Modify: `operations/StayService.java` (settle, leaveUnused, recordSettlement)
- Test: `operations/UtilityCheckOutIT.java`

**Interfaces:** private `UtilityDeduction deductUtility(long studentId, BigDecimal available, boolean write)` → `(BigDecimal deducted)`: lock `UTILITY` invoices `UNPAID/PARTIALLY_PAID` of the student `ORDER BY id FOR UPDATE`, pay oldest first, set note "Trừ vào cọc khi trả phòng", `paid_at` when PAID. `recordSettlement` stores `unpaid_utility_amount`.

- [ ] **Step 1: tests**:
  - `debt120k_deposit500k_refund380k_invoicePaid` (UTILITY invoice inserted via `createUtility`-shaped SQL; refund 380000; invoice PAID, paid_amount 120000, note set; settlement `unpaidUtilityAmount` 120000).
  - `debtAboveDeposit_shortfallStaysOnInvoices_noNewInvoice` (invoices 400k then 300k: first PAID, second PARTIALLY_PAID paid 100k; refund 0; invoice count unchanged).
  - `damagePlusUtility_damageFirst` (damage 600k, debt 100k → DAMAGE invoice 100k, utility untouched).
  - `continuing_noDeduction`.
  - `preview_showsDeductionWithoutWriting`.
- [ ] Steps 2–4. **Step 5:** commit `feat(operations): trừ nợ điện nước vào cọc khi trả phòng`.

### Task 6: Demo data (spec §11)

**Files:** Modify `backend/src/main/resources/db/demo/R__demo_data.sql`, `DemoSeedIT.java`.

Period 2026-10-01 OPEN; one DOM_A male (sv001) transferred on 2026-10-15 to a free bed of DOM_A 106 (old TRANSFERRED check_out 2026-10-15, new CHECKED_IN check_in 2026-10-15, previous_booking_id, note "Giả lập: đổi phòng giữa tháng"); readings for every room with October nights (prev 1000/100, curr so that ~1/3 of rooms exceed quota); November empty. All idempotent, comment "GIẢ LẬP".

- [ ] Test in `DemoSeedIT`: October period exists, `GET /{id}/readings` shows every required room filled, preview succeeds with `roomsOver > 0` and the transferred student has shares in two rooms; Fall CHECKED_IN count stays 30 (29 original + the new booking). RED → seed → GREEN → commit `feat(demo): kỳ chốt điện nước tháng 10/2026 (giả lập)`.

### Task 7: Frontend

**Files:**
- Modify: `frontend/src/api/types.ts`, `components/InvoiceDetail.tsx` (row key by index, utility breakdown table, note), `layouts/StaffLayout.tsx` (menu), `App.tsx` (routes)
- Create: `pages/UtilityReadingsPage.tsx` (`/utility-readings`), `pages/UtilityPeriodsPage.tsx` (`/utility-periods`), `lib/readings.ts` + `lib/readings.test.ts`

`lib/readings.ts`: `readingProblem(row, draft) → {level: 'error'|'warning', message} | null` — error when curr < prev or prev missing without auto; warning when usage > 5 × `row.avgElec/avgWater` (backend returns the 3-month averages in `ReadingRow`). Tests: curr<prev → error; missing prev → error; anomaly → warning; ok → null.

Readings page: period select (OPEN/PREVIEWED), building select, progress `Đã nhập x/y phòng`, table rows with InputNumber cells coloured by `readingProblem`, prev editable only when no auto prev or "Thay công tơ" ticked (+ note), save per row, CSV upload showing row errors. Periods page: list + "Mở kỳ chốt" (month picker), detail with summary cards, "Phòng trống có tiêu thụ", expandable room table (shares), buttons Xem trước / Phát hành (Popconfirm). Student invoice: breakdown table (kWh, định mức, vượt, m³…, đêm của bạn / tổng đêm phòng, số tiền).

- [ ] `cd frontend && npm test` RED on `readings.test.ts` → implement → `npm test && npm run build` GREEN → commit `feat(frontend): trang chỉ số điện nước, chốt điện nước, chi tiết hóa đơn điện nước`.

### Task 8: Review, E2E, full suite, PR

- [ ] Whole-branch review (most capable model); fix Critical/Important each with RED→GREEN test.
- [ ] E2E in the Browser pane on a throwaway DB (`campusstay_lat8`), demo profile: type readings + CSV for November, preview (room totals to the đồng), issue (Mailpit), student pays via simulator, check-out with unpaid utility.
- [ ] `cd backend && ./mvnw verify`; `cd frontend && npm test && npm run build`.
- [ ] Push, `gh pr create` (Vietnamese body: built, tests, rulings + cost, deferred minors), wait for CI.
