# Lát 9 — Bảng điều khiển & hoàn thiện demo Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Role-scoped dashboard APIs + "Tổng quan" landing page + "Công nợ" page, a demo that runs from a fresh seed (proved by `DemoScriptIT`), demo reset scripts, and the six demo-visible minors of spec §6.

**Architecture:** New package `vn.edu.fpt.campusstay.dashboard` (JdbcClient, set queries computed on each call, no summary table — spec §10.1). One `DashboardService` per concern is overkill: one service, one controller, one method per spec §8 endpoint, `@PreAuthorize` per method. Reuses `QuotaService.rows`, `StayService.upcomingNoShows/forcedCheckouts`, `RefundService.queue` for the numbers that must match existing screens (spec §9.7). The demo seed pins the demo clock to a fixed business time (possibly a negative offset) so every seeded date is a fixed calendar date and the demo works whatever the real date is.

**Tech Stack:** Spring Boot 4.2 / Java 21, PostgreSQL 16 + Flyway, Testcontainers; React 19 + antd 6 + TanStack Query. No new dependency: the 6-month bar chart is antd `Progress` bars in a flex row (spec §4 forbids hand-drawn SVG, allows antd; antd has no chart, so vertical antd `Progress` per month is the "antd" option — ruling 8).

**Spec:** `docs/superpowers/specs/2026-12-10-lat-9-dashboard-demo.md` (BA: 7.1 A, 7.2 A). Design: `docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md` §1, §2, §12.

## Global Constraints

- Errors: `ApiError {code, message, details}` via `BusinessException`.
- Business time only from the injected `Clock`; months/days in `Asia/Ho_Chi_Minh` (`ClockConfig.ZONE`).
- Money `NUMERIC(12,0)` VND → `BigDecimal` in Java, number in JSON; UI `1.234.567 ₫` (`formatVnd`); percent one decimal (`66,7%`).
- UI/docs text Vietnamese, identifiers English. Nothing business-related hard-coded (settings via `SettingsService`).
- Roles (spec §3.7): occupancy/applications/todo → `DORM_STAFF, DORM_MANAGER, ACCOUNTANT`; revenue/debts/CSV → `DORM_MANAGER, ACCOUNTANT`; `STUDENT` → 403 everywhere.
- CSV: UTF-8 with BOM; a cell starting with `= + - @` gets a leading `'`.
- Commit only as `tisou47`; no attribution lines.

## Rulings (spec silent; each goes in the PR with its cost)

1. **Demo clock pinned by the seed.** `R__demo_data.sql` sets `demo_clock.offset_seconds` so business time = `2026-11-03 08:00 +07` when the DB is fresh (only when `updated_by IS NULL`, i.e. never advanced). V10 drops the `offset_seconds >= 0` CHECK. All seeded relative dates (`now()`) become fixed dates. Cost: rows' DB-default `updated_at` show real time; the bar shows "lùi N ngày".
2. **Demo calendar:** Spring2027 renewal `2026-11-01 08:00 → 2026-11-05 17:00`, registration `2026-11-05 18:00 → 2026-12-20 17:00`. Demo order moves spec step 9 (utility) right after step 5, on 01/12, so it bills November, not a month two months back; steps 6–8 follow in January. Cost: order differs from the proposed frame (all steps still covered).
3. **Seeded money:** the 44 seeded PAID Spring invoices get a matching `payment_transactions` row (gateway `DEMO`, `received_at = paid_at`), so revenue is not empty. October meter readings use deterministic values per building/room number (not `rooms.id`), so `docs/demo/chi-so-dien-nuoc-thang-11-2026.csv` is valid on any fresh seed.
4. **Revenue (7.1 A):** cash = Σ matched transactions (`invoice_id` set) by `received_at`, minus refunded overpayments (`payment_transactions.refunded_at`), minus done refunds of kind `ROOM_FEE`/`ROOM_DIFF` (`refunds.refunded_at`), minus the deposit collected through a REGISTRATION invoice (`deposits.invoice_id`, dated `deposits.created_at`). Kinds: `ROOM_FEE` (REGISTRATION net of deposit), `UTILITY`, `DAMAGE`, `ROOM_DIFF`. Term filter = invoice's term (refund → booking's term). Deposit section is global (deposits belong to students, not terms): held, settled, refunded (done `DEPOSIT` refunds). Deposit taken at check-out into UTILITY/ROOM_DIFF invoices is not cash, so not revenue. Cost: an underpaid REGISTRATION invoice counts fully as room fee until the deposit row exists.
5. **Occupancy** counts only bookings on usable beds (rate never > 100%); usable = QuotaService's beds + `room_types.active`; maintenance and staff-only beds of active rooms are counted apart.
6. **Debts:** `staying` = student has a `CHECKED_IN` booking now; oldest overdue = days since the earliest overdue `due_at`; `termId` optional (none = all terms). Overdue = `due_at < now`.
7. **Todo "chờ nhận phòng hôm nay"** = ASSIGNED, not rolling over, term OPEN/ACTIVE, `today ≥ start − CHECKIN_EARLY_DAYS` (can be checked in today). "Kỳ chốt tháng trước chưa phát hành" = 1 when last month's period is missing or not ISSUED. "Đơn chờ xếp" = PAID_WAITING_ALLOCATION of terms whose `renewal_close_at < now`.
8. **Chart:** antd `Progress` vertical bars, no new library (none installed).
9. **Minor 2:** ROOM_DIFF invoices join UTILITY in the deposit deduction, oldest invoice first; the settlement field `unpaidUtilityAmount` keeps its name and the UI label becomes "Nợ điện nước / chênh lệch chưa trả". Cost: no separate number for room-diff debt.
10. **Default term** (spec §3): ACTIVE, else the OPEN term with the earliest start; 404-free: no term → empty sections.
11. `SUPER_ADMIN` without staff roles keeps the old greeting page; the bootstrap admin has all staff roles.

## Review Focus

1. Term with no beds / no bookings → rate 0, not division by zero (`OccupancyIT.noBeds_rateZero`).
2. Transaction 23:30 VN on the last day of a month lands in that month, not the next (UTC bucketing bug) — `RevenueIT.vnMonthBoundary`.
3. A student name or code starting with `=`/`+`/`-`/`@` in the CSV — `DebtIT.csv_formulaGuardAndBom`.
4. A deposit deduction on an invoice that already has a note keeps the old note — `SettlementMinorsIT.deductionAppendsNote`.
5. Fresh demo seed re-run (file changed) after the demo advanced does not move the clock back — `DemoSeedIT.clockPinnedOnlyWhenNeverAdvanced`.

---

### Task 1: Demo clock pin + seed calendar

**Files:** Create `backend/src/main/resources/db/migration/V10__dashboard_demo.sql`; modify `db/demo/R__demo_data.sql`, `test/.../DemoSeedIT.java`, `test/.../jobs/DemoClockIT.java`, `frontend/src/lib/format.ts` (+test), `components/DemoClockBar.tsx`.

- [ ] Test `DemoSeedIT.clockPinnedAtSeedAnchor`: fresh context, `GET /api/v1/clock` `now` within 5 min after `2026-11-03T01:00:00Z`; Spring2027 `renewalCloseAt = 2026-11-05T10:00:00Z`, `registrationOpenAt = 2026-11-05T11:00:00Z`; 40 PAID_WAITING applications. Test `clockPinnedOnlyWhenNeverAdvanced`: set `updated_by=1, offset=0` then run the seed's pin UPDATE text → offset stays 0. Run → FAIL.
- [ ] V10: `ALTER TABLE demo_clock DROP CONSTRAINT demo_clock_offset_seconds_check;` (+ index `payment_transactions (received_at) WHERE invoice_id IS NOT NULL`, `invoices (status) WHERE status IN ('UNPAID','PARTIALLY_PAID')`).
- [ ] Seed: replace every `now()` with the fixed dates of ruling 2 (applications `created = '2026-10-31 08:00+07' + i*7 min`); pin `UPDATE demo_clock SET offset_seconds = floor(extract(epoch FROM TIMESTAMPTZ '2026-11-03 08:00+07' - now())) WHERE id = 1 AND updated_by IS NULL`; transactions for PAID seeded invoices (ruling 3); deterministic October readings; delete the "sửa mốc" comment.
- [ ] DemoSeedIT/DemoClockIT: `@BeforeEach` pin `clock.set(2026-11-03T01:00Z)` + offset 0 (DemoSeedIT), reset offset 0 (DemoClockIT); replace `clock.reset()` accordingly.
- [ ] `formatOffset(-86400)` → `"-1 ngày"`; bar shows "lệch" when ≠ 0. Vitest first.
- [ ] Run DemoSeedIT, DemoClockIT, `npm test` → PASS. Commit.

### Task 2: Dashboard occupancy + applications + todo

**Files:** Create `dashboard/DashboardService.java`, `dashboard/DashboardController.java`; test `test/.../dashboard/DashboardTestBase.java`, `OccupancyIT.java`, `TodoIT.java`, `DashboardPermissionIT.java`.

**Produces:**
- `GET /api/v1/dashboard/occupancy?termId=` → `Occupancy(TermRef term, Bucket total, List<Bucket> buildings, List<Bucket> roomTypes)`; `Bucket(String key, String label, String gender, long usableBeds, long checkedIn, long assigned, long vacant, long maintenanceBeds, long staffOnlyBeds, double rate)` (rate 0–100, 1 decimal); `TermRef(long id, String name, String status)` or `term:null`.
- `GET /api/v1/dashboard/applications?termId=` → `Applications(TermRef term, Map<String,Long> byStatus, List<QuotaService.QuotaRow> quota)` (all `ApplicationStatus` keys present, 0 default).
- `GET /api/v1/dashboard/todo` → `List<TodoItem(String key, String label, long count, String link)>` keys `UPCOMING_NO_SHOW, FORCED_CHECKOUT, CHECK_IN_TODAY, UTILITY_UNISSUED, WAITING_ALLOCATION, OVERDUE_INVOICES`.
- `DashboardService.defaultTerm(): Optional<TermRef>` (ruling 10).

- [ ] Test `OccupancyIT.handComputed`: one building/room type, 10 beds: 1 MAINTENANCE, 4 CHECKED_IN, 2 ASSIGNED, 1 NO_SHOW, 1 TRANSFERRED (booking rows inserted directly — test setup may write) → `usableBeds 9, checkedIn 4, assigned 2, vacant 3, maintenanceBeds 1, rate 66.7`; `inactiveRoomBedsExcluded` (room INACTIVE → not in denominator); `noBeds_rateZero`; default term picks ACTIVE.
- [ ] Test `OccupancyIT.applications_matchQuotaService`: counts by status equal seeded rows; `quota` equals `QuotaService.rows(termId)`.
- [ ] Test `TodoIT.eachCountMatchesItsScreen`: counts equal `/admin/upcoming-no-shows` size, `/admin/forced-checkouts` size, etc.; utility missing → 1, ISSUED → 0; overdue moves with the clock.
- [ ] Test `DashboardPermissionIT`: STUDENT → 403 on all 6 paths; DORM_STAFF → 200 on 3, 403 on revenue/debts/debts.csv.
- [ ] Implement; run → PASS. Commit.

### Task 3: Revenue + debts + CSV

**Files:** extend `DashboardService`, `DashboardController`; create `dashboard/CsvCells.java` (+`CsvCellsTest`); tests `RevenueIT.java`, `DebtIT.java`.

**Produces:**
- `GET /dashboard/revenue?termId=&months=6` → `Revenue(TermRef term, BigDecimal total, Map<String,BigDecimal> byKind, DepositSummary deposits, List<MonthAmount> months)`; `DepositSummary(BigDecimal held, BigDecimal settled, BigDecimal refunded)`; `MonthAmount(String month /*YYYY-MM*/, BigDecimal amount)`; months = last N VN months incl. current, all terms; `months` 1–24 else 422 `INVALID_MONTHS`.
- `GET /dashboard/debts?termId=&kind=&overdue=&staying=&page=&size=` → `DebtSummary(BigDecimal total, BigDecimal overdue, BigDecimal notDue, Map<String,BigDecimal> byKind, PageResult<Debtor> debtors)`; `Debtor(long studentId, String studentCode, String fullName, long invoiceCount, BigDecimal amount, Integer oldestOverdueDays, boolean staying)` sorted amount desc, code asc. Filters apply to both totals and list.
- `GET /dashboard/debts.csv` same filters → `text/csv; charset=UTF-8`, attachment `cong-no.csv`, BOM, header `MSSV,Họ tên,Số hóa đơn,Tổng nợ,Quá hạn lâu nhất (ngày),Tình trạng` (`Đang ở`/`Đã rời`).
- `CsvCells.cell(String) → String` (formula guard + quoting), `CsvCells.row(List<String>)`.

- [ ] `RevenueIT.cashMinusRefund`: tx 3.000.000 MATCHED on a room invoice, ROOM_FEE refund 500.000 marked done → `total 2.500.000`, `byKind.ROOM_FEE 2.500.000`; a pending (not done) refund not subtracted. `depositSeparate`: REGISTRATION 2.500.000 + 500.000 deposit paid by one tx → `total 2.500.000`, `deposits.held 500.000`. `unmatchedIgnored`: UNMATCHED tx → total unchanged.
- [ ] `RevenueIT.vnMonthBoundary`: tx at `2026-10-31T16:30:00Z` (23:30 VN) → month `2026-10`.
- [ ] `DebtIT`: PARTIALLY_PAID 1.000.000/400.000 → 600.000; CANCELLED excluded; advance clock past `due_at` → moves from notDue to overdue; `staying=true/false` filters; `csv_formulaGuardAndBom` (bytes start `EF BB BF`, header exact, `=HYPERLINK` name → `'=HYPERLINK`, Vietnamese intact).
- [ ] Implement; run → PASS. Commit.

### Task 4: Minors §6 (backend 2, 4, 5)

**Files:** `operations/StayService.java`; test `operations/SettlementMinorsIT.java`.

- [ ] `unpaidRoomDiffDeductedFromDeposit`: transfer up → ROOM_DIFF 300.000 unpaid; check-out → deposit 500.000 pays it, refund 200.000, invoice PAID.
- [ ] `refundReasonNamesOnlyWhatWasDeducted`: nothing deducted → reason `Hoàn cọc`; damage only → `Hoàn cọc sau khi trừ hư hỏng`; utility only → `…trừ nợ điện nước/chênh lệch chưa trả`; both → `…trừ hư hỏng và nợ điện nước/chênh lệch chưa trả`. Same for `leaveUnused`.
- [ ] `deductionAppendsNote`: invoice note `X` → `X. Trừ vào cọc khi trả phòng`.
- [ ] Watch RED, fix, GREEN. Commit.

### Task 5: Frontend — Tổng quan + Công nợ + minors 1, 3, 6

**Files:** create `pages/DashboardPage.tsx`, `pages/DebtsPage.tsx`, `lib/dashboard.ts` (+test: `percent(66.666) → "66,7%"`, `monthLabel('2026-10') → 'T10/2026'`, `barHeights`); modify `App.tsx` (`/` → DashboardPage for staff roles, `/debts`), `StaffLayout.tsx` (menu "Công nợ" for MANAGER/ACCOUNTANT), `api/types.ts`, `PaymentsPage.tsx` (refund date default = business day from `/clock`), `components/InvoiceDetail.tsx` (`viewer: 'student' | 'staff'` → "Số đêm" / "Phần của sinh viên"), `pages/OccupancyTab.tsx` (transfer: checkbox "Lập biên bản nhận phòng ở phòng mới" shown for CHECKED_IN, with `InspectionForm`, sent as `inspection`), `components/StayModals.tsx` (label rule 9), `FrontDeskPage.tsx` (tab key from `?tab=`), `TermDetailPage.tsx` (tab from `?tab=`).
- [ ] Vitest for `lib/dashboard.ts` RED → GREEN; `npm test`, `npm run build` PASS. Commit.

### Task 6: DemoScriptIT + performance

**Files:** test `DemoScriptIT.java` (own context `app.test.context=demo-script`, profile demo), `dashboard/DashboardPerfIT.java`; create `docs/demo/chi-so-dien-nuoc-thang-11-2026.csv`.

- [ ] DemoScriptIT, API only (reads via JdbcClient allowed), times via `/api/v1/demo/clock/advance`, students log in by OTP (code from the captured mail):
  2 sv001 renew + simulate pay → ALLOCATED; 3 +3 days, sv035 NEW `R6_AC` + simulate → PAID_WAITING; 5 allocation preview → 7 `GROUP_TOO_LARGE`; preview `allowSplitOversized` → commit → sv035 ASSIGNED; 9 +25 days (01/12): create period 2026-11, import CSV → 0 errors, preview, issue → invoices; 6 +34 days (04/01/2027): Spring ACTIVE, Fall CLOSED, sv001 CHECKED_IN in Spring; check-in sv035 with a 1-photo record; 7 transfer to an R4_AC bed with inspection → ROOM_DIFF invoice > 0; 8 +15 days → sv031–034 NO_SHOW, DEPOSIT refunds 500.000 each; 10 check-out sv004 with `LAMP` MISSING → damage 150.000, utility deducted, refund = 500.000 − 150.000 − utility; accountant marks it refunded; final dashboard: occupancy Spring checkedIn = 2, revenue ROOM_DIFF 0 (unpaid), debts include sv035 ROOM_DIFF, deposits.refunded ≥ 500.000 − …, todo `UTILITY_UNISSUED` = 1 (December).
- [ ] `DashboardPerfIT`: insert 2.000 students, 5.000 invoices (+tx), each dashboard endpoint < 1 s (second call, warm).
- [ ] Run → PASS (fix seed/code as needed). Commit.

### Task 7: Demo docs + reset scripts + README

- [ ] `docs/demo/kich-ban-demo.md` (spec §5.1: step table role/screen/clicks/what to see/minutes ≈ 15, fallback, FAQ → test file, "Hạn chế đã biết" with the remaining deferred minors).
- [ ] `scripts/demo-reset.ps1` (`-Force`), `scripts/demo-reset.sh` (`--force`): confirm, `docker compose down -v`, `up -d postgres mailpit`, print the backend command. Check with `bash -n` and PowerShell parse.
- [ ] README: replace "sửa mốc ngày" and the reset block with the scripts + doc link. Commit.

### Task 8: Review, E2E, suites, PR

- [ ] Fresh whole-branch review (most capable model); Critical/Important fixed RED→GREEN.
- [ ] Browser walk of the demo on a throwaway DB (demo profile), timed.
- [ ] `./mvnw verify`, `npm test && npm run build`.
- [ ] Push, `gh pr create` (Vietnamese: built, tests, rulings + cost, deferred minors), wait for CI.
