# Lát 14 — Bồi thường dùng chung, khiếu nại, ở quá hạn, hoàn cọc: Kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Hoàn chỉnh phần tiền của vòng trả phòng tự phục vụ: chia bồi thường đồ dùng chung, khiếu nại và quyết định của quản lý (14a); ở quá hạn, số tài khoản nhận hoàn, tiến độ hoàn, CSV cho kế toán (14b).

**Architecture:** Mọi khoản bồi thường (cá nhân và dùng chung) thành dòng `damage_charges` + các phần `damage_charge_shares`, lập lúc nhân viên xác nhận kiểm tra. `StayService.plan` không tự tính hư hỏng từ biên bản nữa khi được đưa sẵn phần của người trả (`CheckoutBasis.ownDamage`). Khiếu nại, sửa cách chia, quyết định đều sửa các dòng này rồi đi qua đúng một `finalizeSettlement`. 14b thêm trạng thái `OVERSTAY` vào hai hằng `BookingStatuses`, khoản quá hạn vào `plan`, và gói `refund` cho số tài khoản.

**Tech Stack:** Spring Boot 3 / Java 21, PostgreSQL 16, Flyway, JdbcClient, Testcontainers, React + Ant Design.

**Spec:** [docs/superpowers/specs/2026-12-11-lat-14-boi-thuong-qua-han-hoan-coc.md](../specs/2026-12-11-lat-14-boi-thuong-qua-han-hoan-coc.md) (BA duyệt, chọn A cả 4 câu mục 8), thiết kế [2026-12-10-campusstay-v2-design.md](../specs/2026-12-10-campusstay-v2-design.md) §6.5–6.7, §11.

## Global Constraints

- Giờ nghiệp vụ qua `Clock` (BusinessClock) cho mọi hạn, ngày rời phòng, ngày quá hạn. Nhật ký kiểm toán giữ giờ thật (`RealTimeGuardTest` không đổi).
- Thứ tự khóa: đơn → hóa đơn → nhóm → suất; sau cùng `staff_tasks`, `rooms`. Luồng nào động tới nhiều đơn thì khóa các đơn theo id tăng dần.
- Tiền `NUMERIC(12,0)`, làm tròn xuống hàng nghìn (`MoneyPolicy`). Chia theo phần dư lớn nhất bằng `UtilitySplit.largestRemainder` (đổi thành `public`), đơn vị nghìn đồng, hòa thì id đơn nhỏ hơn được trước.
- Lỗi: `BusinessException` → `ApiError`. Mã lỗi mới 14a: `DISPUTE_CLOSED` (409), `DISPUTE_ALREADY_OPEN` (409), `DISPUTE_OPEN` (409, đồng ý khi đang khiếu nại), `REASON_TOO_SHORT` (422), `SHARES_EXCEED_TOTAL` (422), `DECISION_MISSING` (422). 14b: `REFUND_ACCOUNT_LOCKED` (409), `INVALID_ACCOUNT` (422).
- Mỗi đơn quyết toán đúng một lần: chỉ `CheckoutReviewService.finalizeSettlement` ghi quyết toán của đơn `CHECKOUT_REVIEW`, trigger `STUDENT_ACCEPT` | `TIMEOUT` | `DISPUTE_DECIDED`.
- Tài liệu, thông báo, giao diện tiếng Việt; tên trong code tiếng Anh. Commit bằng `tisou47`, không dòng attribution.
- Lệnh chạy một IT (trong `backend/`): `./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`. Test đơn vị: `./mvnw -q test -Dtest=<Lớp>`. Frontend: `npm test`, `npm run build` trong `frontend/`.

## Quyết định khi lập kế hoạch (senior, BA kiểm tra)

1. **Khiếu nại lưu ở bảng `settlement_disputes`**, một dòng cho mỗi (đơn trả phòng, người khiếu nại), không chỉ hai cột trên `checkout_reviews` như đặc tả 4.1 viết: theo câu 8.1 A bạn cùng phòng cũng khiếu nại, nên một đơn có thể có nhiều khiếu nại. `checkout_reviews.disputed_at` vẫn thêm, là giờ khiếu nại đầu tiên, và là cờ để `SettlementDueJob` bỏ qua.
2. **Bạn cùng phòng khiếu nại bằng đơn của chính họ** (`POST /me/bookings/{đơn của họ}/settlement/dispute`): hệ thống tìm các phần của họ trong khoản đang `PENDING`/`DISPUTED` của một đơn `CHECKOUT_REVIEW` chưa quá hạn. Không có phần nào → 409 `INVALID_STATE`. "Một khiếu nại đang mở" tính theo (đơn trả phòng, người khiếu nại).
3. **Đơn đang có khiếu nại thì người trả không bấm đồng ý được** (409 `DISPUTE_OPEN`); quyết định của quản lý quyết toán luôn.
4. **Số tiền hư hỏng nhân viên sửa tay (lát 13) giữ nguyên nghĩa**: là tổng trừ của người trả, ghi ở `checkout_reviews.damage_amount`; các khoản trong `damage_charges` vẫn theo giá danh mục. Khi quản lý sửa cách chia hoặc quyết định khiếu nại **làm đổi phần của chính người trả**, số sửa tay bị xóa (đặt `NULL`), vì từ đó phần đó do quản lý chốt; "Giữ" hoặc chỉ đổi phần của bạn cùng phòng thì số sửa tay giữ nguyên (sửa sau review PR #15: trước đó "Giữ" làm người trả bị trừ nhiều hơn bảng kê). Màn quyết định hiện số sửa tay và lý do để quản lý tính đến. Nhờ vậy `SelfServiceFlowIT` của lát 13 giữ nguyên số.
5. **Khoản đã có (kể cả `WAIVED`) đều tính là "đã xử lý"**: (phòng, mục) đã có khoản thì không tạo khoản mới cho tới khi có biên bản nhận phòng `CHECK_IN` của một đơn ở phòng đó, lập sau khoản, ghi mục là `OK`.
6. **Hai người trả cùng phòng được xác nhận cùng lúc**: `DamageChargeService` khóa dòng `rooms` (sau khóa đơn) trước khi kiểm tra điều kiện 3.1.2, để một hư hỏng không bị tính hai lần.
7. **Quản lý sửa cách chia chỉ khi khoản còn `PENDING`** (chưa ai khiếu nại); khoản đã `DISPUTED` thì đi qua quyết định. Chỉ chia giữa những người đã có phần (bỏ bớt = đặt 0, dồn = đổi số), không thêm người mới.
8. **Giảm khi quyết định**: số mới chia lại cho cùng những người, theo tỉ lệ phần cũ, bằng phần dư lớn nhất (trọng số = phần cũ tính bằng nghìn).
9. **Phần của người trả** cũng ghi `invoice_id` khi thành hóa đơn `DAMAGE` (người trả còn ở tiếp, hoặc cọc không đủ); không đủ cọc thì hóa đơn thiếu hụt gắn vào phần của người trả như v1.
10. **Màn quyết định và màn sửa cách chia nằm trong một ngăn kéo `DamageDrawer`**, mở từ việc `DISPUTE` trên màn "Việc cần làm" và từ việc `ROOM_CHECK` (sau khi đã xác nhận) cho `DORM_MANAGER`.
11. (14b) **Khoản quá hạn không vào `damage_charges`** (không phải hư hỏng). Nó là một dòng tiền riêng trên `checkout_reviews` (`overstay_amount`, `overstay_override`, `overstay_reason`) để quyết định khiếu nại giữ/giảm/miễn được như một khoản (đặc tả 5.3 câu cuối).
12. (14b) **Mốc hết ân hạn** = 00:00 ngày (kết thúc kỳ + 1) theo `ClockConfig.ZONE`, cộng `OVERSTAY_GRACE_HOURS`. Đơn bị đánh dấu khi `now >= mốc`. Ngày đầu tính tiền = ngày (theo `ZONE`) của mốc.

---

# Phần 14a — Bồi thường dùng chung và khiếu nại (đặc tả mục 3–4)

Nhánh: `claude/lat-14a-boi-thuong-khieu-nai-2d66db` (đang đứng). Migration: `V13__damage_disputes.sql`.

## Số tiền tính tay cho `SelfServiceFlowIT` biến thể (a) (Task 7)

Nền như lát 13: kỳ FALL 07/09–31/12/2026 (115 ngày), R4 3.000.000, cọc 500.000, `REFUND_PERCENT_LEAVE` 50, `AIR_CON` (`SHARED`) 8.000.000.

- Phòng 3 người A, B, C (đơn tạo theo thứ tự này, nên id A < B < C). Cả ba có biên bản nhận phòng ghi `AIR_CON` tốt. A bấm trả phòng 11/12, ghi điều hòa hỏng; nhân viên xác nhận.
- Chia 8.000 nghìn cho 3: mỗi người 2.666, dư 2 → A, B thêm 1. **A 2.667.000, B 2.667.000, C 2.666.000** (tổng 8.000.000).
- Bảng kê gửi A: hoàn tiền phòng 260.000 (20 ngày còn lại, 50%), hư hỏng 2.667.000, hoàn cọc 0, hóa đơn bồi thường 2.167.000.
- B khiếu nại (lý do ≥ 20 ký tự). Quản lý giảm còn 6.000.000: trọng số 2.667/2.667/2.666, 6.000 × 2.667 / 8.000 = 2.000,25 → 2.000 (dư 2.000) cho A và B; C: 6.000 × 2.666 / 8.000 = 1.999,5 → 1.999 (dư 4.000). Thiếu 1 → C. **Mỗi người 2.000.000.**
- Quyết toán ngay (trigger `DISPUTE_DECIDED`): A hư hỏng 2.000.000, hoàn cọc 0, hóa đơn `DAMAGE` 1.500.000; hoàn tiền phòng 260.000. B, C mỗi người một hóa đơn `DAMAGE` 2.000.000, ghi chú có "Điều hòa", số phòng, "11/12/2026". Khoản `ISSUED`.

## Task 1: Migration và chia phần dư lớn nhất

**Files:**
- Create: `backend/src/main/resources/db/migration/V13__damage_disputes.sql`
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/utility/UtilitySplit.java` (`largestRemainder` → `public`)
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/selfservice/DamageSplit.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/selfservice/DamageSplitTest.java`

**Interfaces:**
- Produces: `DamageSplit.equal(BigDecimal total, long[] bookingIds): BigDecimal[]`, `DamageSplit.scale(BigDecimal newTotal, BigDecimal[] oldShares, long[] bookingIds): BigDecimal[]`. Cả hai chia theo nghìn bằng `largestRemainder`; phần lẻ dưới nghìn của `total` (nếu giá danh mục lẻ) cộng vào phần đầu tiên có id nhỏ nhất, để tổng khớp từng đồng. `scale` với mọi phần cũ bằng 0 trả về toàn 0.
- Bảng (V13):
  - `damage_charges(id BIGSERIAL, booking_id BIGINT NOT NULL → bookings` (đơn trả phòng gốc)`, room_id → rooms, item_code VARCHAR(50), item_name VARCHAR(200), scope VARCHAR(10) CHECK PERSONAL|SHARED, total_amount NUMERIC(12,0), status VARCHAR(10) CHECK PENDING|DISPUTED|DECIDED|ISSUED|WAIVED DEFAULT 'PENDING', decision_reason TEXT, decided_by BIGINT, decided_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL)`; chỉ mục `(room_id, item_code)`, `(booking_id)`.
  - `damage_charge_shares(id BIGSERIAL, charge_id → damage_charges, student_id → students, booking_id → bookings, amount NUMERIC(12,0) NOT NULL CHECK (amount >= 0), invoice_id → invoices NULL, UNIQUE (charge_id, booking_id))`.
  - `settlement_disputes(id BIGSERIAL, review_booking_id → bookings, booking_id → bookings, student_id → students, reason TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL, decided_at TIMESTAMPTZ, UNIQUE (review_booking_id, booking_id))`.
  - `checkout_reviews ADD disputed_at TIMESTAMPTZ`.
  - `staff_tasks` đổi CHECK `type IN ('ROOM_CHECK','DOOR_CODE','DISPUTE')`; `CREATE UNIQUE INDEX ux_staff_tasks_dispute_open ON staff_tasks (booking_id) WHERE type = 'DISPUTE' AND status = 'OPEN'`.

- [ ] **Step 1: Viết `DamageSplitTest`**: `equal(8_000_000, [1,2,3])` = `[2_667_000, 2_667_000, 2_666_000]`; `equal(8_000_000, [3,1,2])` = `[2_666_000, 2_667_000, 2_667_000]` (theo id, không theo vị trí); `equal(1_000_500, [5,6])` tổng 1.000.500 và phần của id 5 là 500.500; `scale(6_000_000, [2_667_000, 2_667_000, 2_666_000], [1,2,3])` = `[2_000_000 ×3]`; `scale(0, …)` toàn 0; `scale(3_000_000, [0, 1_000_000], [1,2])` = `[0, 3_000_000]`; một người: `equal(500_000,[9])` = `[500_000]`.
- [ ] **Step 2:** `./mvnw -q test -Dtest=DamageSplitTest` → lỗi biên dịch.
- [ ] **Step 3:** Viết migration và `DamageSplit` (lớp `final`, hàm tĩnh, package-private đủ dùng trong `selfservice`).
- [ ] **Step 4:** Test qua; chạy `FlywayMigrationIT` (hoặc IT bất kỳ) để kiểm migration.
- [ ] **Step 5:** Commit `feat(damage): bảng bồi thường, khiếu nại và cách chia phần dư lớn nhất`.

## Task 2: Lập khoản bồi thường lúc nhân viên xác nhận

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/selfservice/DamageChargeService.java`
- Modify: `operations/StayService.java` (`CheckoutBasis` thêm `BigDecimal ownDamage`; `plan` dùng nó khi khác null), `operations/InspectionService.java` (`baseline` → `public`)
- Modify: `selfservice/CheckoutReviewService.java` (`preview`, `confirm`, `staffCheckOut`, `finalizeSettlement`)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/selfservice/DamageChargeIT.java`

**Interfaces:**
- Consumes: `DamageSplit.equal`.
- Produces:
  - `record ShareDraft(long studentId, long bookingId, BigDecimal amount)`, `record ChargeDraft(String itemCode, String itemName, String scope, BigDecimal total, List<ShareDraft> shares)`.
  - `DamageChargeService.draft(StayService.Locked leaver, List<InspectionService.Item> finalItems): List<ChargeDraft>` (chỉ đọc).
  - `DamageChargeService.create(StayService.Locked leaver, List<ChargeDraft> drafts): void` (khóa `rooms` rồi kiểm tra lại điều kiện 3.1.2, ghi bảng).
  - `DamageChargeService.ownDamage(long leaverBookingId): BigDecimal` = tổng phần của người trả trong các khoản của đơn đó, trừ `WAIVED`.
  - `DamageChargeService.charges(long leaverBookingId): List<ChargeView>`, `record ChargeView(long id, String itemCode, String itemName, String scope, BigDecimal total, String status, String decisionReason, List<ShareView> shares)`, `record ShareView(long bookingId, long studentId, String studentCode, String fullName, BigDecimal amount, Long invoiceId, boolean leaver)`.
  - `StayService.CheckoutBasis(List<Item> items, BigDecimal ownDamage, BigDecimal damageOverride, String damageReason, String note)`: `ownDamage == null` → quy tắc v1 (giá cả mục, dùng cho `StayService.checkOut` v1). `Settlement.defaultDamage` = `ownDamage` khi có.

Quy tắc `draft` (đặc tả 3.1–3.3): mỗi mục của `finalItems` không `OK` mà `baseline(leaver)` ghi `OK`:
- `PERSONAL` → một phần cho người trả, đủ giá.
- `SHARED`, bỏ qua nếu (phòng, mục) đã có khoản và chưa có biên bản `CHECK_IN` nào của đơn ở phòng đó lập sau khoản ghi mục `OK` (quyết định 5). Người chịu: các đơn của phòng có trạng thái trong `STAYING_SQL` (tính cả người trả), trừ đơn mà `baseline` của chính họ ghi mục không `OK`. Chia `DamageSplit.equal` theo id đơn.

- [ ] **Step 1: Viết `DamageChargeIT`** (kế thừa `SelfServiceTestBase`, đi qua HTTP như `CheckoutReviewIT`):
  - `sharedItemSplitAmongEveryoneStaying`: phòng 3 người, A trả với `AIR_CON` hỏng → `damage_charges` một dòng `SHARED` 8.000.000 `PENDING`, phần 2.667.000/2.667.000/2.666.000; bảng kê của A `damageAmount` 2.667.000, `defaultDamage` 2.667.000.
  - `personalItemOnlyLeaver`: `DESK` hỏng → một phần 600.000 của A, `scope` `PERSONAL`.
  - `roommateWhoMovedInWithItBrokenIsSpared`: biên bản nhận của C ghi `AIR_CON` `DAMAGED` → chỉ A, B mỗi người 4.000.000.
  - `sameDamageChargedOnce`: sau khoản của A, B trả phòng cũng ghi `AIR_CON` hỏng → không có khoản mới, bảng kê của B hư hỏng 0.
  - `replacedItemChargedAgain`: sau khoản của A, đơn mới D vào phòng, biên bản nhận ghi `AIR_CON` `OK`; B trả ghi hỏng → có khoản mới.
  - `checkedOutRoommateNotCharged`: một đơn `CHECKED_OUT` cùng phòng không có phần.
  - `roommatesNotified`: B, C mỗi người một thông báo tiêu đề "Bồi thường đồ dùng chung", nội dung có "Điều hòa", "8.000.000", phần của mình, hạn khiếu nại.
  - `previewWritesNothing`: `POST …/checkout-review/preview` trả cùng số, `damage_charges` rỗng.
- [ ] **Step 2:** Chạy `DamageChargeIT` → đỏ.
- [ ] **Step 3:** Cài `DamageChargeService`; `preview` dùng `draft` + `ownDamage` = tổng phần người trả; `confirm` và `staffCheckOut` gọi `create` trước khi gửi bảng kê, gửi thông báo cho từng người còn ở có phần; `finalizeSettlement` tính lại bằng `ownDamage(bookingId)` từ bảng (không draft lại). Ghi nhật ký `DAMAGE_CHARGE_CREATE` mỗi khoản dùng chung.
- [ ] **Step 4:** `DamageChargeIT`, `CheckoutReviewIT`, `SelfServiceFlowIT`, `StayServiceIT` (và các IT v1 trả phòng) xanh.
- [ ] **Step 5:** Commit `feat(damage): chia bồi thường đồ dùng chung cho người đang ở`.

## Task 3: Phát hành hóa đơn lúc quyết toán

**Files:**
- Modify: `selfservice/DamageChargeService.java`, `selfservice/CheckoutReviewService.java` (`finalizeSettlement`)
- Test: `selfservice/DamageChargeIT.java`

**Interfaces:**
- Produces: `DamageChargeService.issue(StayService.Locked leaver, StayService.Settlement done): void` — gọi sau `stays.apply` trong `finalizeSettlement`. Mỗi phần > 0 của người khác người trả → `InvoiceService.createCharge(student, termCủaĐơnHọ, bookingHọ, "DAMAGE", "Bồi thường <tên mục> phòng <tòa-số> ngày <dd/MM/yyyy ngày rời>", amount, now + 14 ngày)`, ghi `invoice_id`, thông báo "Hóa đơn bồi thường đồ dùng chung". Phần người trả ghi `invoice_id = done.damageInvoiceId()` (quyết định 9). Khoản không `WAIVED` → `ISSUED`.

- [ ] **Step 1:** Thêm test `settlementIssuesRoommateInvoices` (A đồng ý → B, C mỗi người hóa đơn `DAMAGE` đúng số, ghi chú có "Điều hòa", khoản `ISSUED`; A không có hóa đơn riêng ngoài hóa đơn thiếu hụt 2.167.000) và `timeoutIssuesToo` (qua `SettlementDueJob`).
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. **Step 4:** Xanh.
- [ ] **Step 5:** Commit `feat(damage): phát hành hóa đơn phần chia khi quyết toán`.

## Task 4: Quản lý sửa cách chia

**Files:**
- Create: `selfservice/DamageController.java` (`/api/v1/admin/bookings/{id}/damage-charges`)
- Modify: `selfservice/DamageChargeService.java`, `selfservice/CheckoutReviewService.java` (tách `resend(Locked b, String why)`: tính lại bảng kê, ghi `statement`, `review_due_at = now + DISPUTE_HOURS`, thông báo người trả)
- Test: `selfservice/DamageSplitEditIT.java`

**Interfaces:**
- `GET /api/v1/admin/bookings/{id}/damage-charges` (mọi nhân viên) → `List<ChargeView>`.
- `PUT /api/v1/admin/bookings/{id}/damage-charges/{chargeId}/shares`, chỉ `DORM_MANAGER`, body `record SplitInput(@NotNull List<@Valid ShareInput> shares, @NotBlank @Size(max=500) String reason)`, `record ShareInput(@NotNull Long bookingId, @NotNull @PositiveOrZero @Digits(integer=12, fraction=0) BigDecimal amount)` → `ChargeView`.
- `DamageChargeService.editSplit(long leaverBookingId, long chargeId, SplitInput in): ChargeView`.

Quy tắc: khóa đơn người trả; đơn phải `CHECKOUT_REVIEW` (khác → 409 `INVALID_STATE`); khoản thuộc đơn, `PENDING` (khác → 409 `INVALID_STATE`); mọi `bookingId` phải là người đã có phần (khác → 422 `VALIDATION_ERROR`); tổng > `total_amount` → 422 `SHARES_EXCEED_TOTAL`. Ghi phần mới, xóa số sửa tay của nhân viên (quyết định 4), `resend`, thông báo "Cách chia bồi thường đã thay đổi" cho người khác có phần đổi, nhật ký `DAMAGE_SPLIT_EDIT` (trước/sau là danh sách phần, lý do).

- [ ] **Step 1: Viết `DamageSplitEditIT`**: `managerMovesAllToOne` (dồn 8.000.000 cho A → A bảng kê hư hỏng 8.000.000, `review_due_at` = giờ sửa + 72 giờ, B, C có thông báo, nhật ký có lý do); `managerDropsOne` (C = 0, A 4.000.000, B 4.000.000); `reduceTotalIsPartialWaiver` (tổng 6.000.000 được chấp nhận); `exceedTotalRejected` (422 `SHARES_EXCEED_TOTAL`); `strangerBookingRejected` (422); `staffForbidden` (`DORM_STAFF` → 403); `notInReviewRejected` (đơn đã quyết toán → 409); `blankReasonRejected` (422).
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. **Step 4:** Xanh.
- [ ] **Step 5:** Commit `feat(damage): quản lý sửa cách chia, gửi lại bảng kê`.

## Task 5: Khiếu nại

**Files:**
- Create: `selfservice/DisputeService.java`
- Modify: `selfservice/SelfStayController.java` (`POST /settlement/dispute`), `selfservice/SettlementDueJob.java` (bỏ qua `disputed_at IS NOT NULL`), `selfservice/CheckoutReviewService.java` (đồng ý bị chặn khi có khiếu nại; `StudentSettlement` thêm `Instant disputedAt`), `selfservice/StaffTaskService.java` (`openDispute(long roomId, long reviewBookingId)`, `closeDispute(long reviewBookingId)`)
- Test: `selfservice/DisputeIT.java`

**Interfaces:**
- `POST /api/v1/me/bookings/{id}/settlement/dispute` body `record DisputeInput(@NotBlank @Size(max=2000) String reason)` → 201 `record DisputeView(long reviewBookingId, Instant createdAt)` (một khiếu nại cho mỗi đơn trả phòng bị ảnh hưởng; trả danh sách).
- `DisputeService.dispute(long studentId, long bookingId, String reason): List<DisputeView>`.

Quy tắc: lý do sau `trim` < 20 ký tự → 422 `REASON_TOO_SHORT`. Đơn không phải của sinh viên → 404. Đơn `CHECKOUT_REVIEW` (người trả): `review_due_at <= now` → 409 `DISPUTE_CLOSED`; đã có khiếu nại của chính họ → 409 `DISPUTE_ALREADY_OPEN`. Đơn khác (bạn cùng phòng, quyết định 2): tìm các đơn trả phòng có phần của họ, khóa theo id tăng, áp cùng hai kiểm tra trên từng đơn. Mỗi đơn trả phòng: thêm `settlement_disputes`, `disputed_at = coalesce(disputed_at, now)`, các khoản `PENDING` → `DISPUTED`, mở việc `DISPUTE` (hạn = now + `CHECKOUT_TASK_HOURS`), nhật ký `DISPUTE` (lý do).

- [ ] **Step 1: Viết `DisputeIT`**: `leaverDisputes` (201, khoản `DISPUTED`, việc `DISPUTE` mở, nhật ký); `roommateDisputesSharedCharge` (B gửi bằng đơn của B → khiếu nại gắn với đơn của A); `roommateWithoutShareRejected` (409); `shortReasonRejected` (19 ký tự → 422 `REASON_TOO_SHORT`, đúng 20 ký tự → 201); `afterDeadlineRejected` (giờ = hạn đúng phút → 409 `DISPUTE_CLOSED`); `secondDisputeRejected` (409 `DISPUTE_ALREADY_OPEN`); `otherStudentsBooking404`; `disputedNotAutoSettled` (chạy `SettlementDueJob` sau hạn → đơn vẫn `CHECKOUT_REVIEW`, không có `checkout_settlements`); `acceptBlockedWhileDisputed` (409 `DISPUTE_OPEN`).
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. **Step 4:** Xanh, kể cả `SettlementDueJobIT`/`CheckoutReviewIT`.
- [ ] **Step 5:** Commit `feat(dispute): sinh viên và bạn cùng phòng khiếu nại bảng kê`.

## Task 6: Quyết định khiếu nại và quyết toán ngay

**Files:**
- Modify: `selfservice/DisputeService.java`, `selfservice/DamageController.java`
- Test: `selfservice/DisputeIT.java`

**Interfaces:**
- `GET /api/v1/admin/bookings/{id}/dispute` (nhân viên) → `record DisputeDetail(CheckoutReviewService.ReviewDetail review, List<DamageChargeService.ChargeView> charges, List<DisputeEntry> disputes, Map<String, PhotoMeta> photos)`; `record DisputeEntry(long bookingId, String studentCode, String fullName, String reason, Instant createdAt)`; `record PhotoMeta(String sha256, Instant capturedAt)` cho mọi id ảnh của hai biên bản và của nhân viên.
- `POST /api/v1/admin/bookings/{id}/dispute/decision`, chỉ `DORM_MANAGER`, body `record DecisionInput(@NotNull List<@Valid ChargeDecision> charges)`, `record ChargeDecision(@NotNull Long chargeId, @NotNull Action action, @PositiveOrZero @Digits(integer=12, fraction=0) BigDecimal amount, @NotBlank @Size(max=500) String reason)`, `enum Action { KEEP, REDUCE, WAIVE }` → `StayService.Settlement`.
- `DisputeService.decide(long bookingId, DecisionInput in): StayService.Settlement`.

Quy tắc: khóa đơn; phải `CHECKOUT_REVIEW` và `disputed_at` khác null (khác → 409 `INVALID_STATE`). Mỗi khoản `DISPUTED` của đơn phải có đúng một quyết định (thiếu → 422 `DECISION_MISSING`). `REDUCE`: `amount` bắt buộc và nhỏ hơn tổng phần hiện tại, chia lại bằng `DamageSplit.scale` → `DECIDED`. `KEEP` → `DECIDED`. `WAIVE` → phần = 0, `WAIVED`. Ghi `decision_reason`, `decided_by`, `decided_at`; xóa số sửa tay (quyết định 4); `settlement_disputes.decided_at = now`; đóng việc `DISPUTE`; nhật ký `DISPUTE_DECISION`; rồi `reviews.finalizeSettlement(id, "DISPUTE_DECIDED")` (trong cùng giao dịch, đơn đã khóa); thông báo "Kết quả khiếu nại" cho mọi người có phần.

- [ ] **Step 1:** Thêm test: `waiveSettlesAtOnce` (miễn → A hư hỏng 0, đơn `CHECKED_OUT`, đúng một dòng `checkout_settlements`, nhật ký `DISPUTE_DECISION` rồi `SETTLEMENT` lý do `DISPUTE_DECIDED`); `keepKeepsAmounts`; `reduceResplits` (số của mục tính tay); `missingDecisionRejected`; `decisionWithoutDisputeRejected` (409); `secondDecisionRejected` (409, vẫn một quyết toán); `staffCannotDecide` (403); `detailHasHashes` (`GET …/dispute` có `sha256` và `capturedAt` của ảnh nhận và ảnh trả, lý do khiếu nại).
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. **Step 4:** Xanh.
- [ ] **Step 5:** Commit `feat(dispute): quản lý quyết định, quyết toán một lần`.

## Task 7: `SelfServiceFlowIT` biến thể (a)

**Files:**
- Modify: `backend/src/test/java/vn/edu/fpt/campusstay/selfservice/SelfServiceFlowIT.java` (thêm `@Test void sharedDamageDisputedAndReduced()`; giữ nguyên `wholeLoop`)

- [ ] **Step 1:** Viết test theo mục "Số tiền tính tay" ở trên, chỉ qua HTTP (trừ đọc DB để khẳng định): A, B, C nhận phòng, nộp biên bản nhận tốt; A trả 11/12 ghi `AIR_CON` hỏng có ảnh; nhân viên xác nhận → bảng kê A như trên; B khiếu nại; quản lý xem `GET …/dispute` rồi `REDUCE` 6.000.000; khẳng định quyết toán của A, hóa đơn của B và C, khoản `ISSUED`, đúng một quyết toán, nhật ký theo thứ tự `… CHECKOUT_REVIEW_CONFIRM, DAMAGE_CHARGE_CREATE, DISPUTE, DISPUTE_DECISION, SETTLEMENT`.
- [ ] **Step 2:** Chạy → xanh (nếu đỏ, sửa code chứ không sửa số tính tay).
- [ ] **Step 3:** Commit `test(selfservice): luồng bồi thường dùng chung có khiếu nại`.

## Task 8: Web quản lý — màn so ảnh, quyết định, sửa cách chia

**Files:**
- Create: `frontend/src/components/DamageDrawer.tsx`, `frontend/src/components/SyncedCompare.tsx`, `frontend/src/components/SyncedCompare.test.tsx`
- Modify: `frontend/src/api/types.ts` (kiểu `ChargeView`, `DisputeDetail`…), `frontend/src/pages/TasksPage.tsx` (nhãn và mở ngăn kéo cho việc `DISPUTE`; nút "Bồi thường" trên việc `ROOM_CHECK` đã kiểm tra cho `DORM_MANAGER`)

**Interfaces:**
- `SyncedCompare({ left: {url, caption}, right: {url, caption} })`: hai khung, một trạng thái `{scale, x, y}` dùng chung; lăn chuột phóng (1×–6×), kéo để dời; nút "Đặt lại".
- `DamageDrawer({ bookingId, onClose })`: gọi `GET …/dispute`; theo từng mục: ảnh nhận và ảnh trả cạnh nhau (`SyncedCompare`), ảnh toàn cảnh hai biên bản, ghi chú sinh viên và nhân viên, mã băm (8 ký tự đầu, đủ khi rê chuột) và giờ chụp; bảng phần chia; khối "Khiếu nại" với lý do. Nếu có khiếu nại: mỗi khoản chọn Giữ/Giảm (nhập số)/Miễn + lý do, nút "Quyết định và quyết toán" (xác nhận trước). Nếu chưa: nút "Sửa cách chia" mở form số tiền từng người + lý do, hiện tổng/giá khoản.

- [ ] **Step 1:** `SyncedCompare.test.tsx`: lăn chuột trên khung trái đổi `transform` của cả hai khung giống nhau; "Đặt lại" trả về `scale(1)`.
- [ ] **Step 2:** `npm test` đỏ → cài → xanh; `npm run build` không lỗi.
- [ ] **Step 3:** Chạy app (`preview_start`), dựng dữ liệu bằng API, chụp màn so ảnh và màn sửa cách chia làm bằng chứng.
- [ ] **Step 4:** Commit `feat(web): màn so ảnh, quyết định khiếu nại, sửa cách chia`.

## Task 9: Kết thúc 14a

- [ ] Toàn bộ test backend (`./mvnw -q verify`) và frontend (`npm test`, `npm run build`) xanh, kể cả `DemoScriptIT`.
- [ ] Cập nhật `docs/TRIEN-KHAI.md` nếu có gì vận hành mới (V13; không có khóa cấu hình mới ở 14a).
- [ ] Mở PR 14a vào `main`, chờ CI xanh. Hỏi BA trước khi deploy lên VPS (sao lưu, `git checkout main && git pull`, build, Flyway V13), kiểm `https://campusstay.bid`. Hỏi BA trước khi đặt lại demo.

---

# Phần 14b — Ở quá hạn và hoàn cọc (đặc tả mục 5–6)

Nhánh mới cắt từ `main` sau khi PR 14a merge. Migration: `V14__overstay_refund_accounts.sql`.

## Rà soát các chỗ lọc theo trạng thái đơn (đặc tả 5.1)

Thêm `'OVERSTAY'` vào `HOLDING_BED_SQL` và `STAYING_SQL`, nên mọi chỗ "Có" của bảng rà soát lát 13 tự tính `OVERSTAY`. Những chỗ viết thẳng trạng thái cần quyết định riêng:

| # | Chỗ | Hiện tại | Tính `OVERSTAY`? | Lý do |
|---|---|---|---|---|
| 1 | `V12` chỉ mục `ux_bookings_bed_term`, CHECK `bookings.status` | 8 giá trị | **Có** (tạo lại ở V14) | Đơn quá hạn còn giữ giường |
| 2 | `RolloverJob` (`ob.status = 'CHECKED_IN'`), `StayService.NOT_ROLLING_OVER` | | **Không** | Đơn chuyển kỳ đúng giường không bao giờ thành quá hạn |
| 3 | `MyRoomService.roommates` (`'ASSIGNED','CHECKED_IN'`) | | **Có** | Người quá hạn vẫn đang ở |
| 4 | `DoorCodeService` (xem mã, người nhận thông báo đổi mã) | `= 'CHECKED_IN'` | **Không** xem mã (đặc tả 5.2); **có** nhận thông báo? **Không**, vì không xem được mã | |
| 5 | `CaptureService.allowed`, `SelfStayService` trả phòng (`requireStatus CHECKED_IN`) | | **Có** | Sinh viên quá hạn vẫn tự trả phòng |
| 6 | `CheckoutReviewService.staffCheckOut` | `CHECKED_IN` | **Có**, bắt buộc ảnh + lý do ≥ 20 | Đặc tả 5.2 |
| 7 | `CheckInReportJob` | `= 'CHECKED_IN'` | **Có** | Biên bản nhận còn nợ vẫn phải chốt |
| 8 | `StayService.forcedCheckouts` | `'ASSIGNED','CHECKED_IN'` | **Có** | Bảo lưu/thôi học mà còn ở quá hạn vẫn phải trả |
| 9 | `StayService.transfer` | `ASSIGNED, CHECKED_IN` | **Không** | Không đổi phòng đơn quá hạn |
| 10 | Frontend `types.ts`, `OccupancyTab`, `FrontDeskPage`, `student/MyRoomPage` | | Nhãn "Quá hạn trả phòng" | |

Implementer chạy lại `grep -rn "'CHECKED_IN'" backend/src/main` và ghi thêm vào bảng mọi chỗ chưa có trước khi sửa.

## Số tiền tính tay cho `SelfServiceFlowIT` biến thể (b) (Task 13)

- Kỳ FALL kết thúc 31/12/2026; `OVERSTAY_GRACE_HOURS` 24 → hết ân hạn 00:00 02/01/2027 (giờ VN). Tác vụ ngày chạy 02/01 → `OVERSTAY`.
- Đơn giá ngày = 3.000.000 ÷ 115 = 26.086,9 → **26.000**. Sinh viên bấm trả phòng **05/01/2027** → ngày 02, 03, 04 = **3 ngày**. Tiền quá hạn = 3 × 26.000 × 1,5 = **117.000**.
- Nhân viên sửa hư hỏng thành 450.000 (có lý do). Cọc 500.000 − 450.000 = 50.000 → trả một phần tiền quá hạn 50.000; **hóa đơn `OVERSTAY` 67.000**; hoàn cọc 0; hoàn tiền phòng 0 (trả sau ngày kết thúc kỳ).
- Biên: hết ân hạn đúng phút (01/01/2027 16:59:59Z chưa, 17:00:00Z rồi); rời ngày 02/01 → 0 ngày, rời 03/01 → 1 ngày (26.000 × 1,5 = 39.000).

## Task 10: Trạng thái `OVERSTAY` và tác vụ ngày

**Files:** `V14__overstay_refund_accounts.sql` (CHECK `bookings.status`, chỉ mục giường, `invoices.kind` thêm `OVERSTAY`, `staff_tasks.type` thêm `OVERSTAY_CONTACT` + chỉ mục duy nhất việc mở theo đơn, `bookings.overstay_reminded_on DATE`), `registration/BookingStatuses.java`, các chỗ ở bảng rà soát, `settings/SettingKey.java` (`OVERSTAY_GRACE_HOURS` INTEGER 24, 0–168; `OVERSTAY_RATE` hệ số, mặc định `1.5`, 1–5, kiểu mới hoặc chuỗi có regex — chọn theo `SettingType` sẵn có), `operations/OverstayJob.java` (`DailyJob`), `selfservice/StaffTaskService.openOverstayContact`. Test: `operations/OverstayJobIT.java`.

- [ ] Test: đánh dấu đúng phút; bỏ qua đơn có đơn kỳ sau cùng giường `ASSIGNED`; đơn có đơn kỳ sau giường khác vẫn bị đánh dấu sau ân hạn; nhắc email + thông báo tối đa một lần/ngày; một việc `OVERSTAY_CONTACT` mở mỗi đơn; nhật ký `OVERSTAY_MARK`; đơn `OVERSTAY` không xem được mã cửa (403 `DOOR_CODE_HIDDEN`); người kỳ sau giường đó tự nhận phòng → 409 `BED_STILL_OCCUPIED`.
- [ ] Cài, xanh, commit `feat(overstay): đánh dấu quá hạn trả phòng hằng ngày`.

## Task 11: Tiền quá hạn trong quyết toán, hóa đơn `OVERSTAY`

**Files:** `operations/MoneyPolicy.java` (`overstayDays(LocalDate graceDay, LocalDate leaveDate): long`, `overstay(BigDecimal price, long termDays, long days, BigDecimal rate): BigDecimal`), `operations/StayService.java` (`plan`: trừ cọc theo thứ tự hư hỏng → quá hạn → điện nước; `Settlement` thêm `overstayDays`, `overstayAmount`, `overstayInvoiceAmount`, `overstayInvoiceId` — JSON cũ thiếu trường đọc ra `null`, đọc bằng `coalesce` về 0; `apply` phát hành `OVERSTAY`; `continuing` → toàn bộ tiền quá hạn thành hóa đơn), `selfservice/CheckoutReviewService` (`changes` thêm "quá hạn"; quyết định khiếu nại thêm khoản quá hạn theo quyết định 11), `selfservice/SelfStayService` và `staffCheckOut` (đơn `OVERSTAY` đi luồng trả phòng; nhân viên bắt buộc ≥ 1 ảnh và lý do ≥ 20, 422 `PHOTO_REQUIRED`/`REASON_TOO_SHORT`, nhật ký `STAFF_CHECKOUT_OVERSTAY`), `dashboard/DashboardService.java` (tiền thu và công nợ tính `OVERSTAY`; thẻ "Quá hạn trả phòng": số đơn, số giường đã xếp cho kỳ sau còn người quá hạn). Test: `MoneyPolicyTest` (biên ngày), `OverstaySettlementIT`.

- [ ] Test đơn vị biên ngày như mục số tính tay; IT: thứ tự trừ cọc, hóa đơn `OVERSTAY` khi thiếu, `continuing` → hóa đơn, quản lý giảm/miễn tiền quá hạn khi khiếu nại, trả phòng hộ thiếu ảnh/lý do bị từ chối, Tổng quan đếm đúng.
- [ ] Cài, xanh, commit `feat(overstay): tiền quá hạn trừ cọc, hóa đơn OVERSTAY, trả phòng hộ`.

## Task 12: Số tài khoản, tiến độ hoàn, CSV kế toán

**Files:** `V14` (`refund_accounts(student_id UNIQUE → students, bank_bin CHAR(6), account_no VARCHAR(20), holder_name VARCHAR(100), updated_at)`), gói mới `refund`: `RefundAccountService`, `RefundAccountController` (`GET/PUT /api/v1/me/refund-account`), `AccountMask.mask(String): String` (`••••` + 4 số cuối); `operations/RefundService.queue` thêm số tài khoản (đầy đủ khi người gọi có `ACCOUNTANT`, che nơi khác) và lọc `missingAccount`; `GET /api/v1/admin/refund-queue.csv` (`ACCOUNTANT`); `markRefunded` ghi nhật ký `REFUND_MARK` (kiểm tra đã có ở lát 13 chưa); `GET /api/v1/me/bookings/{id}/refund-progress`; `dashboard/CsvCells` (chặn cả ký tự đầu `\t`, `\r`, và trích dẫn ô có tab — lỗi 52) dời sang `common` để `refund` dùng chung; nhắc "Chưa có số tài khoản" khi quyết toán (đặc tả 8.3 A); `frontend/src/pages/PaymentsPage.tsx` (cột, lọc, nút "Xuất CSV"). Test: `RefundAccountIT` (kiểm tra 6–20 chữ số, tên trống, khóa 409 `REFUND_ACCOUNT_LOCKED` khi có khoản đã chuyển dở rồi mở lại, che theo từng vai trò `ACCOUNTANT`/`DORM_MANAGER`/`DORM_STAFF`/`SUPER_ADMIN`/chính sinh viên, nhật ký không chứa số đầy đủ), `RefundProgressIT` (các bước và thời điểm, cảnh báo thiếu số), `CsvCellsTest` (ô bắt đầu bằng `=`, `+`, `-`, `@`, tab, xuống dòng).

- [ ] Viết test, đỏ, cài, xanh, commit theo từng phần (số tài khoản; tiến độ; CSV + `CsvCells`).

## Task 13: `SelfServiceFlowIT` biến thể (b), web, kết thúc 14b

- [ ] `@Test void overstayWithDebt()` theo số tính tay ở trên, qua HTTP.
- [ ] Web: thẻ "Quá hạn trả phòng" và cảnh báo giường trên `DashboardPage`, nhãn trạng thái mới, loại việc `OVERSTAY_CONTACT` trên `TasksPage`, trả phòng hộ đơn quá hạn bắt buộc ảnh + lý do ở `FrontDeskPage`, cột/lọc/CSV ở "Cần hoàn". Chụp màn hình làm bằng chứng.
- [ ] Toàn bộ test xanh, `docs/TRIEN-KHAI.md` thêm `OVERSTAY_GRACE_HOURS`, `OVERSTAY_RATE`, V14. Mở PR 14b, CI xanh, hỏi BA rồi deploy, hỏi BA trước khi đặt lại demo.

---

## Review Focus

1. **Khoản bồi thường lập hai lần cho cùng hư hỏng** khi hai người trả cùng phòng được xác nhận gần nhau → khóa `rooms` (quyết định 6); test `sameDamageChargedOnce` ở Task 2 chạy tuần tự, thêm test hai luồng song song gọi `confirm` cho hai đơn cùng phòng, khẳng định một khoản.
2. **Khiếu nại đến đúng lúc tác vụ 72 giờ chạy**: tác vụ khóa đơn rồi kiểm tra lại `disputed_at IS NULL` dưới khóa (Task 5, thêm vào câu `DUE` dùng trong cả hai lần kiểm tra); test gọi `dispute` rồi chạy tác vụ với giờ sau hạn.
3. **Bảng kê cũ (JSON lát 13) đọc lại sau khi `Settlement` thêm trường** ở 14b: `finalizeSettlement` của đơn đã gửi bảng kê trước khi deploy không được lỗi; test đọc một `statement` không có các trường quá hạn (Task 11).
4. **Bạn cùng phòng đã trả phòng xong trước khi quyết toán** vẫn nhận hóa đơn phần của mình, gắn đúng đơn cũ của họ (Task 3, thêm test `roommateLeftBeforeSettlement`).
5. **Số tài khoản lộ qua đường phụ**: nhật ký, thông báo, CSV của vai trò khác, trang sinh viên của nhân viên (Task 12, test che theo vai trò quét cả `audit_log`).
