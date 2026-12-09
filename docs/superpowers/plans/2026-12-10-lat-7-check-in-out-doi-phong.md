# Lát 7 — Check-in/out, Đổi phòng & No-show: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Everything after a student gets a bed: check-in/out with photo inspections, manager transfers, same-bed term rollover, no-show, forced leave, deposit settlement, a `refunds` table merged into "Cần hoàn".

**Architecture:** New package `vn.edu.fpt.campusstay.operations` (JdbcClient, like slices 3–6). Money rules live in a pure `MoneyPolicy` (unit-tested). Writes lock the booking row (`FOR UPDATE`); transfers also take the slice-3 quota advisory locks of both clusters in ascending key order; the partial unique index on bookings stays the last guard. Charges reuse `InvoiceService` (new `createCharge`), so the existing webhook pays them (application_id null → plain PAID). Two new `DailyJob`s: `TERM_ROLLOVER`, `NO_SHOW`. Photos on disk under `app.upload-dir`, UUID names, magic-byte check, served by `GET /api/v1/files/{id}` with an ownership check.

**Tech Stack:** Spring Boot 4.2 / Java 21, Flyway, PostgreSQL 16 + Testcontainers, React 19 + antd 6 + react-query.

**Spec:** `docs/superpowers/specs/2026-12-10-lat-7-check-in-out-doi-phong.md` (BA approved, §7 defaults: REFUND_PERCENT_LEAVE 50, REFUND_PERCENT_NO_SHOW 0, ROOM_DIFF_MODE PRORATA).

## Global Constraints

- Errors are `ApiError {code, message, details}` via `BusinessException`.
- Business time only from the injected `Clock` (`LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE)` = "hôm nay").
- Money NUMERIC(12,0) VND, `BigDecimal`.
- UI/doc text Vietnamese; identifiers English.
- Policies are settings: `CHECKIN_EARLY_DAYS` INTEGER default 3, 0–14; `REFUND_PERCENT_LEAVE` PERCENT 50; `REFUND_PERCENT_NO_SHOW` PERCENT 0; `ROOM_DIFF_MODE` TEXT `^(NONE|PRORATA)$` default `PRORATA`. Group `FINANCE` for the three money keys, `REGISTRATION` for CHECKIN_EARLY_DAYS (next to NO_SHOW_DAYS).
- Photos: ≤10 per record, ≤5 MB each, JPEG/PNG/WebP by magic bytes; ROOM_DIFF due +7 days, DAMAGE due +14 days.

## Rulings (spec silent; each goes in the PR with its cost)

1. **Day counts:** `total = end_date − start_date` (days between), `remaining = clamp(end_date − leaveDay, 0, total)`; no-show and forced-cancel use `leaveDay = start_date` → ratio 1. Cost if wrong: refunds off by one day's worth.
2. **"Giá phòng đã trả"** = `term_room_prices` of the booking's current room type in its term (0 if none). Cost: after a transfer with an unpaid ROOM_DIFF, a refund is based on the new price.
3. **Rounding:** every amount (refund and ROOM_DIFF) rounds *down* to the thousand.
4. **Damage baseline:** the latest `CHECK_IN` record of the booking, else of its predecessors through `previous_booking_id` while the bed stays the same (rollover). A transfer may carry an optional inspection, stored as the new booking's `CHECK_IN` record. No baseline → default damage 0 (staff override with reason). Only items OK at baseline and DAMAGED/MISSING now count, priced at the check-out record's copied `damagePrice`.
5. **Required items at check-out** = active catalog items (same rule as check-in).
6. **Photos are uploaded one by one** (`POST /admin/files`, ≤5 MB per request) and referenced by id in the record; a record checks ≤10 distinct, existing ids. Unattached files are visible to staff only.
7. **Exits write a `checkout_settlements` row** for check-out, forced cancel and no-show (not rollover). Deposit refund on no-show/forced cancel only when no other ASSIGNED/CHECKED_IN booking exists.
8. **Forced cancel** = the same check-out endpoint on an `ASSIGNED` booking whose student is RESERVED/DROPPED; an ASSIGNED booking of an ACTIVE student → 409 `INVALID_STATE`.
9. **Rollover** handles `start_date <= d` (idempotent; survives a missed day).
10. **"Còn ở tiếp"** = an ASSIGNED/CHECKED_IN booking or an active application (`PENDING_PAYMENT`, `PAID_WAITING_ALLOCATION`, `ALLOCATED`, `LATE_PAYMENT_HOLD`) in a term whose start_date is after this booking's term start_date.
11. Transfer copies `application_id` to the new booking; reason stored in new `bookings.note`.

## Review Focus

1. Check-out twice / check-in after check-out → 409 `INVALID_STATE`, never a second settlement (test in Task 5).
2. Photo id that belongs to another record or does not exist → 422 `INVALID_PHOTO` (Task 3).
3. Transfer to the booking's own bed or a bed of a MAINTENANCE/inactive room → 409 `BED_TAKEN`/`BED_UNAVAILABLE` (Task 6).
4. No-show job run twice for the same day → no second refund (DailyJob idempotency; Task 7).
5. Check-out of a booking whose term has no price → refund 0, no crash (Task 5 via MoneyPolicy unit).

---

### Task 1: Migration, settings, catalog of inspection items

**Files:**
- Create: `backend/src/main/resources/db/migration/V8__operations.sql`
- Modify: `settings/SettingKey.java` (4 keys)
- Create: `operations/InspectionItemService.java`, `operations/InspectionItemController.java`
- Test: `operations/OperationsTestBase.java`, `operations/InspectionItemIT.java`

V8: `inspection_items(id, code UNIQUE, name, sort_order, active, damage_price NUMERIC(12,0) CHECK ≥0)` seeded BED, MATTRESS, WARDROBE, DESK, CHAIR, FAN, AIR_CON, KEY, LAMP (Vietnamese names, prices giả lập); `uploaded_files(id UUID PK, content_type, size_bytes, uploaded_by, created_at)`; `inspection_records(… as spec §3.2, photo_paths TEXT[] of file ids, UNIQUE(booking_id, kind))`; `checkout_settlements` (spec §8.2.6 + created_at); `refunds` (spec §9); `invoices ADD booking_id`; `invoice_lines` CHECK adds `DAMAGE`,`ROOM_DIFF`; `bookings ADD note TEXT`.

API: `GET/POST/PUT/DELETE /api/v1/admin/inspection-items` (read: staff; write: DORM_MANAGER). Delete of a code present in any record's items → 409 `IN_USE`.

- [ ] Test `deleteUsedItem_409InUse`, `editPrice_keepsOldRecordPrice` (record inserted by SQL with damagePrice 100000, price edited to 200000, record JSON unchanged), CRUD happy path → RED, implement, GREEN, commit.

### Task 2: MoneyPolicy (unit)

**Files:** Create `operations/MoneyPolicy.java`; Test `operations/MoneyPolicyTest.java`.

- `static long days(LocalDate start, LocalDate end, LocalDate leave)` → remaining per ruling 1
- `static BigDecimal prorata(BigDecimal amount, long remaining, long total, int percent)` → floor to 1000
- `static BigDecimal roomDiff(BigDecimal oldPrice, BigDecimal newPrice, long remaining, long total)` (signed)
- Test hand example: Spring 2027-01-04..2027-04-30 (116 days), price 3,000,000 → 4,200,000, transfer 2027-03-01 (60 days left): diff = 1,200,000 × 60/116 = 620,689.6 → **620,000**. Leave refund 50%: 3,000,000 × 60/116 × 50% = 775,862 → **775,000**. Total 0 → 0.

### Task 3: Photo storage

**Files:** Create `operations/FileStorage.java`, `operations/FileController.java`; modify `application.yml` (`app.upload-dir: ${UPLOAD_DIR:./data/uploads}`), `.gitignore` (`data/`); test `operations/FileIT.java` (test context sets upload-dir to a temp dir).

- `POST /api/v1/admin/files` (staff, multipart `file`) → `{id}`; `GET /api/v1/files/{id}` → bytes with stored content type; staff any, student only when the id is in a record of their own booking; else 404.
- `FileStorage.requirePhotos(List<UUID>)` used by records: ≤10, distinct, exist, not in another record → else 422.
- Tests: `textFileNamedJpg_422`, `over5MB_422` (real HTTP or MockMvc 6 MB → 422 INVALID_FILE), `elevenPhotos_422` (Task 4 check-in), `otherStudentDownload_404`, `ownStudentDownload_200`, `storedNameNeverUserName` (upload as `../../evil.jpg`; dir contains exactly one file named the UUID; no file named evil anywhere under temp root), png/webp/jpeg accepted.

### Task 4: Check-in + front desk + records

**Files:** Create `operations/InspectionService.java` (validate items, copy name/price, insert record, read records), `operations/StayService.java`, `operations/StayController.java`; test `operations/CheckInIT.java`.

- `GET /api/v1/admin/front-desk?q=` (staff): ASSIGNED/CHECKED_IN bookings of OPEN/ACTIVE terms whose student code/name matches, with building/room/bed.
- `POST /api/v1/admin/bookings/{id}/check-in {items:[{code,condition,note}], photoIds, note}` (DORM_STAFF, DORM_MANAGER). Locks booking; NO_SHOW → 409 `NO_SHOW`; not ASSIGNED → 409 `INVALID_STATE`; today < start − CHECKIN_EARLY_DAYS → 422 `TOO_EARLY`; missing active items → 422 `MISSING_ITEMS` details `{missing:[codes]}`; unknown code → 422.
- `GET /api/v1/admin/bookings/{id}/inspections` (staff).
- Tests: success, missing item 422, TOO_EARLY, NO_SHOW 409, accountant 403, **two parallel check-ins (two threads, CountDownLatch, real HTTP/MockMvc in parallel) → one 200 one 409, exactly 1 record**, 11 photos 422.

### Task 5: Check-out, settlement, refunds, DAMAGE invoices, forced leave

**Files:** Modify `payment/InvoiceService.java` (`long createCharge(long studentId, long termId, long bookingId, String kind, String description, BigDecimal amount, Instant dueAt)`), extend `StayService`; create `operations/RefundService.java`, `operations/RefundController.java`; test `operations/CheckOutIT.java`, `operations/RefundIT.java`.

- `POST /api/v1/admin/bookings/{id}/check-out/preview` (same body, no write) and `/check-out {items, photoIds, note, damageAmount?, damageReason?}` per spec §8.2 & rulings 4,5,7,8,10. Response = settlement view (deposit, damage, defaultDamage, changedItems, roomRefund, refund, damageInvoiceId, continuing).
- `GET /api/v1/admin/forced-checkouts` (staff).
- `GET /api/v1/admin/refund-queue` (staff): union of pending transaction refunds and pending `refunds`, `{source: TRANSACTION|REFUND, id, studentCode, fullName, kind, amount, reason, createdAt}`; `POST /api/v1/admin/refunds/{id}/refund {refundedOn, reference, note}` (ACCOUNTANT, DORM_MANAGER) same shape as transactions.
- Tests §10.7–10.12: damage<deposit → DEPOSIT refund + SETTLED; damage>deposit → DAMAGE invoice shortfall; early leave → ROOM_FEE refund 50%; continuing → HELD + DAMAGE full; default damage excludes pre-damaged; override without reason 422; RESERVED appears/disappears; ASSIGNED forced → CANCELLED + full deposit; queue shows both, mark refunded drops it; DAMAGE invoice paid via webhook → PAID, applications untouched; check-out twice 409.

### Task 6: Transfer

**Files:** extend `StayService`/`StayController`; test `operations/TransferIT.java`.

- `GET /api/v1/admin/bookings/{id}/transfer-targets` (DORM_MANAGER): free beds (`AllocationLoader.TAKEN`, `self=-1`) of the student's gender in the booking's term, with room type and `diff` (signed, per current mode).
- `POST /api/v1/admin/bookings/{id}/transfer {bedSpaceId, reason (NotBlank), inspection?}` (DORM_MANAGER). Term OPEN/ACTIVE else 422; booking ASSIGNED/CHECKED_IN else 409; quota locks ascending; wrong gender → 422 `WRONG_GENDER`; taken/same bed → 409 `BED_TAKEN`; unavailable → 409 `BED_UNAVAILABLE`; unique violation → 409 `BED_TAKEN`. ROOM_DIFF invoice (+7d) or ROOM_DIFF refund.
- Tests §10.5–10.6, DORM_STAFF 403, **two parallel transfers to one bed → one 200, one 409**, NONE mode → nothing.

### Task 7: Daily jobs — rollover, no-show, reminder

**Files:** Create `operations/RolloverJob.java` (`TERM_ROLLOVER`), `operations/NoShowJob.java` (`NO_SHOW`), `operations/StayMailer.java`; test `operations/JobsIT.java` (drives `JobRunner.tick` with the pinned clock).

- Tests §10.3, §10.4 (quota remaining +1; mail captured 3 days before; REFUND_PERCENT_NO_SHOW 0 → no ROOM_FEE refund, set 100 → refund; deposit refunded), rerun same day → nothing new.

### Task 8: Student views + permissions

**Files:** Modify `allocation/MyRoomService.java` (add `bookingStatus, checkInDate, history` list of the student's bookings in the term) ; create `operations/StudentStayController.java`: `GET /api/v1/me/inspections`, `GET /api/v1/me/inspections/{id}` (other's → 404), `GET /api/v1/me/refunds`; test `operations/StudentViewIT.java`.

### Task 9: Demo data

Modify `db/demo/R__demo_data.sql`: Spring2027 ASSIGNED bookings stay (slice 6); add Fall2026 CHECKED_IN bookings with a CHECK_IN record (no photos), marked giả lập; update `DemoSeedIT`.

### Task 10: Frontend

`api/types.ts`; pages `FrontDeskPage` (search, check-in/out modal `InspectionForm` with OK/Hỏng/Mất radio, multi-upload with previews, settlement table), `InspectionItemsPage`, `OccupancyTab` in TermDetailPage (status filter, Đổi phòng modal showing diff), `ForcedCheckoutsPage` (two tables: buộc rời, sắp no-show), PaymentsPage "Cần hoàn" uses `/admin/refund-queue`, student MyRoomPage additions. Routes + menu. `npm test`, `npm run build`.

### Task 11: Review, E2E, suites, PR

Fresh whole-branch review (most capable model); fix Critical/Important RED→GREEN; Browser-pane E2E on throwaway DB; `./mvnw verify`, `npm test && npm run build`; push; `gh pr create` (Vietnamese body).
