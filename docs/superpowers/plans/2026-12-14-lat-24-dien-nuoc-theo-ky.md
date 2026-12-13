# Lát 24: điện nước theo kỳ — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Chỉ số vẫn nhập theo tháng; điện nước tính và phát hành một lần cho mỗi kỳ, định mức theo phòng mỗi kỳ, chia theo đêm hoặc chia đều; xóa luồng xem trước và phát hành theo tháng; sửa lỗi 44, 45, 46, 48, 49.

**Architecture:** Cách A của đặc tả: bảng chỉ số, CSV và tháng nhập (`utility_periods`) giữ nguyên. Thêm bảng `utility_runs` (đợt tính của kỳ, một dòng mỗi kỳ). `utility_room_results`, `utility_shares`, `invoices` có thêm cột `run_id`/`utility_run_id`; dòng cũ theo tháng giữ nguyên để chi tiết hóa đơn cũ vẫn đúng. Tháng thuộc kỳ nào do `TermMonths` quyết định (kỳ chứa nhiều ngày nhất của tháng). `UtilityService` xem trước và phát hành theo đợt tính; endpoint mới `/api/v1/admin/utility-runs`.

**Tech Stack:** Spring Boot 4, JdbcClient, Flyway, Testcontainers; React + Ant Design + Vitest.

**Spec:** [docs/superpowers/specs/2026-12-14-lat-24-dien-nuoc-theo-ky.md](../specs/2026-12-14-lat-24-dien-nuoc-theo-ky.md)

## Global Constraints

- API app 1.2.1 đọc (`/api/v1/me/**`): `InvoiceService.UtilityDetail` giữ đủ 13 trường, cùng tên, cùng kiểu. Với hóa đơn theo kỳ, `elecQuota`/`waterQuota` là định mức phòng cả kỳ.
- Hóa đơn điện nước theo tháng đã phát hành giữ nguyên số và chi tiết.
- Áp dụng từ Fall2026. Không giữ hai luồng: xóa `POST /admin/utility-periods/{id}/preview`, `/issue`, `GET /{id}/rooms`, `/{id}/shares`.
- Thông báo lỗi tiếng Việt, dạng `BusinessException(status, code, message[, details])`.
- Tiền `NUMERIC(12,0)` đồng; chỉ số, định mức `NUMERIC(…, 2)`. Làm tròn tiền một lần, `HALF_UP`.
- Ngày so với đồng hồ nghiệp vụ (`Clock`, `ClockConfig.ZONE`).
- Email gửi sau commit; thông báo trong app qua `NotificationService.inApp`.
- Commit bằng `tisou47`, không dòng ghi công.

**Lệnh test:**
- Một IT: `cd backend && ./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
- Một test đơn vị: `cd backend && ./mvnw -q test -Dtest=<Lớp>`
- Toàn bộ: `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`

## Quyết định khi viết kế hoạch (đặc tả để ngỏ)

1. **Tháng hòa số ngày** giữa hai kỳ thì thuộc kỳ bắt đầu sớm hơn.
2. **Chia đều**: mỗi sinh viên một dòng `utility_shares`, `booking_id` là đơn nhỏ nhất của họ trong phòng, `nights` là tổng đêm. Dư đồng: theo phần dư lớn nhất, hòa thì mã đơn nhỏ hơn trước.
3. **Lỗi 45, sửa tháng cũ**: chỉ số đầu tháng sau đổi theo, **trừ** khi dòng tháng sau đánh dấu thay công tơ (chỉ số đầu của công tơ mới độc lập). Chỉ số cuối mới lớn hơn chỉ số cuối tháng sau thì từ chối `422 READING_DECREASED`. Tháng sau đã khóa thì không cho đổi chỉ số cuối (`409 PERIOD_ISSUED`).
4. **Khóa**: một tháng bị khóa khi tháng đó đã phát hành theo cách cũ (`utility_periods.status = 'ISSUED'`) hoặc đợt tính của kỳ chứa tháng đó đã `ISSUED`.
5. **Thứ tự khóa**: xem trước, phát hành khóa dòng `utility_runs` (FOR UPDATE) rồi các tháng của kỳ theo thứ tự tháng (FOR UPDATE). Lưu chỉ số khóa tháng (FOR SHARE) rồi đọc trạng thái đợt tính không khóa. Lưu xen giữa xem trước và phát hành làm đổi mã băm → `409 STALE_PREVIEW`.
6. **Việc hôm nay** chỉ nhắc kỳ đã có ít nhất một đơn từng nhận phòng (kỳ trống không nhắc). Nhãn: `"Điện nước kỳ " + tên các kỳ nối ", " + " chưa phát hành"`; không có kỳ nào thì `"Điện nước kỳ học chưa phát hành"`, số 0.
7. **Demo**: bước mới đặt ngay sau bước 6 (04/01/2027), gọi là bước **6b**. Chỉ số tháng 12 dùng đúng mức dùng tháng 11 của từng phòng.

## Review Focus

1. **Hóa đơn điện nước theo tháng cũ mở trên app 1.2.1 sau khi chạy V21**: chi tiết phòng vẫn đủ trường và đúng số như trước. Test ở Task 2 (`UtilityMigrationIT.legacyIssuedMonth_detailUnchanged`) và Task 4 (`legacyMonthlyInvoice_detailStillShown`).
2. **Đơn giá quản lý đã tự sửa** (ví dụ 4.000) không bị migration ghi đè; đơn giá còn mặc định cũ thì đổi. Test ở Task 2.
3. **Sửa chỉ số khi đợt tính đang ở trạng thái đã xem trước**: lưu được, rồi phát hành bị từ chối và yêu cầu xem trước lại. Test ở Task 5.
4. **Ở quá hạn sang tháng 1**: đêm tháng 1 thuộc đợt tính kỳ Spring, không vào kỳ Fall, dù đơn ở thuộc kỳ Fall. Test ở Task 3.
5. **Phòng ngừng dùng giữa kỳ còn đêm ở**: hiện ở màn nhập chỉ số, và xem trước đòi chỉ số tháng đó. Test ở Task 5.

---

### Task 1: Tháng của kỳ và phép chia (`TermMonths`, `UtilitySplit`)

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/utility/TermMonths.java`
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/utility/UtilitySplit.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/utility/TermMonthsTest.java` (mới), `UtilitySplitTest.java` (viết lại)

**Interfaces:**
- `final class TermMonths { record Span(long id, LocalDate start, LocalDate end) {} static List<YearMonth> of(Span term, List<Span> all); static Optional<Long> termOf(YearMonth m, List<Span> all); }` — `all` gồm cả `term`. Ngày trong kỳ tính cả ngày đầu và ngày cuối.
- `UtilitySplit`:
  - `enum Mode { NIGHTS, EQUAL }`
  - `record Stay(long bookingId, long studentId, long nights)` (giữ)
  - `record Room(BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuota, BigDecimal waterQuota, BigDecimal elecPrice, BigDecimal waterPrice, List<Stay> stays)` — định mức là của cả phòng cả kỳ.
  - `record Share(long bookingId, long studentId, long nights, long amount)` (giữ)
  - `record Result(long totalNights, BigDecimal elecExcess, BigDecimal waterExcess, long elecAmount, long waterAmount, long total, List<Share> shares)`
  - `static Result split(Room room, Mode mode)`; `static long nights(LocalDate in, LocalDate out, YearMonth m)` và `largestRemainder` giữ nguyên.

- [ ] **Step 1: Viết test hỏng**

```java
class TermMonthsTest {
    Span fall = new Span(1, LocalDate.of(2026, 9, 7), LocalDate.of(2026, 12, 31));
    Span spring = new Span(2, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 4, 30));
    @Test void fall_septToDec()            // of(fall, [fall, spring]) → 2026-09..2026-12 (tháng 9: 24/30 ngày)
    @Test void fallEnding30Dec_sameMonths()// end 30/12 → vẫn 9..12 (lát 26 đổi ngày, kết quả không đổi)
    @Test void spring_janToApr()           // → 2027-01..2027-04
    @Test void monthOfNoTerm_empty()       // termOf(2026-08, [fall, spring]) → empty
    @Test void majorityWins()              // A 01/01–10/01, B 11/01–30/04: termOf(2027-01) → B (21 ngày > 10)
    @Test void tie_earlierStartWins()      // A 01/02–14/02, B 15/02–30/04 (14/14 ngày tháng 2/2027) → A
}

class UtilitySplitTest {
    // Đặc tả §4.4: dùng 260 kWh, 15 m³; định mức 200, 12; giá 2.500, 10.000.
    // A(1) 116 đêm, B(2) 116, C(3) 55, D(4) 116; tổng 403 đêm.
    @Test void spec44_nights()      // total 180.000 (điện 150.000, nước 30.000); amounts theo thứ tự A,B,C,D = 51.812, 51.811, 24.566, 51.811
                                    // elecExcess 60, waterExcess 3, totalNights 403
    @Test void spec44_equal()       // EQUAL → 45.000 ×4
    @Test void equal_threePeople()  // total 100.000, 3 người → 33.334 (mã đơn nhỏ nhất), 33.333, 33.333
    @Test void equal_studentWithTwoBookings_countsOnce()
                                    // đơn 1 (sv 10, 30 đêm), đơn 2 (sv 10, 20 đêm), đơn 3 (sv 11, 50 đêm), total 90.000
                                    // → 2 share: (đơn 1, sv 10, 50 đêm, 45.000), (đơn 3, sv 11, 50 đêm, 45.000)
    @Test void elecAndWaterSeparate()    // dùng 150 kWh, 20 m³ → elec 0 (không âm, không bù nước), water 80.000, total 80.000
    @Test void underQuota_zero()         // 199 kWh, 11.9 m³ → total 0, shares đều 0
    @Test void oddPrice_roundsHalfUpOnce() // dùng 200.5 kWh, giá 3.333 → elecAmount 1.667 (0,5 × 3.333 = 1.666,5)
    @Test void noNights_noShares()       // stays rỗng, dùng 300 kWh → total 250.000, shares rỗng
    @Test void nights_spec44_C()         // nights(07/09, 01/11, m) cộng qua 9..12/2026 = 24 + 31 + 0 + 0 = 55
    @Test void property_1000runs_seed42() // cả hai mode: tổng shares == total, không share âm
    // Giữ: largestRemainder_threeEqual, largestRemainder_tieSmallerIdFirst, nights_in10_out20,
    //      nights_transferDay15, nights_neverCheckedIn, nights_spanAcrossMonths
}
```

Số tay của `spec44_nights`: 180.000 × 116 / 403 = 51.811 dư 167/403 (0,414); 180.000 × 55 / 403 = 24.565 dư 305/403 (0,757). Phần nguyên cộng lại 3 × 51.811 + 24.565 = 179.998, còn 2 đồng: C (dư lớn nhất), rồi A (dư 0,414 bằng B, D, mã đơn nhỏ nhất).

- [ ] **Step 2: Chạy, thấy hỏng** — `./mvnw -q test -Dtest='TermMonthsTest,UtilitySplitTest'`: không biên dịch được.
- [ ] **Step 3: Cài đặt** — `excess = max(0, used − quota)`; `amount = excess × price` làm tròn 0 chữ số `HALF_UP`. NIGHTS: `largestRemainder(total, nights, bookingIds)` khi tổng đêm > 0. EQUAL: gộp theo `studentId` (thứ tự theo mã đơn nhỏ nhất), trọng số 1. Xóa các trường theo giường, `days` khỏi `Room`.
- [ ] **Step 4: Chạy lại.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): tháng thuộc kỳ và phép chia điện nước theo kỳ`

### Task 2: V21, định mức theo phòng mỗi kỳ, cấu hình

**Files:**
- Create: `backend/src/main/resources/db/migration/V21__utility_by_term.sql`
- Modify: `inventory/RoomType.java`, `RoomTypeController.java` (`RoomTypeRequest`), `RoomTypeService.java` (`RoomTypeView`), `settings/SettingKey.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/operations/UtilityMigrationIT.java` (mới, theo mẫu `DepositMigrationIT`: schema riêng, migrate tới 20, đổ dữ liệu, chạy V21); `inventory/CatalogIT.java`, `DuplicateRaceIT.java`, `InventoryTestBase.java` (JSON loại phòng); `settings/SettingsIT.java`

**Interfaces:**
- Cột `room_types.elec_quota_kwh_per_room_term NUMERIC(8,2) NOT NULL DEFAULT 200 CHECK (>= 0)`, `water_quota_m3_per_room_term NUMERIC(8,2) NOT NULL DEFAULT 12 CHECK (>= 0)`. Hai cột theo giường giữ trong DB, entity không ánh xạ nữa.
- `RoomTypeRequest` và `RoomTypeView`: thay `elecQuotaKwhPerBedMonth`, `waterQuotaM3PerBedMonth` bằng `elecQuotaKwhPerRoomTerm`, `waterQuotaM3PerRoomTerm` (cùng ràng buộc `@NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 2)`).
- Bảng `utility_runs(id BIGSERIAL PK, term_id BIGINT NOT NULL UNIQUE REFERENCES academic_terms, status VARCHAR(10) NOT NULL CHECK IN ('OPEN','PREVIEWED','ISSUED'), split_mode VARCHAR(10) CHECK IN ('NIGHTS','EQUAL'), elec_price NUMERIC(12,0), water_price NUMERIC(12,0), preview_hash VARCHAR(64), previewed_at, issued_at TIMESTAMPTZ, issued_by, created_by BIGINT, created_at TIMESTAMPTZ NOT NULL)`.
- `utility_room_results`: bỏ khóa chính cũ, thêm `id BIGSERIAL PRIMARY KEY`, `run_id BIGINT REFERENCES utility_runs`, `period_id` cho phép null, `CHECK ((period_id IS NULL) <> (run_id IS NULL))`, unique `(period_id, room_id) WHERE period_id IS NOT NULL` và `(run_id, room_id) WHERE run_id IS NOT NULL`.
- `utility_shares`: `run_id` như trên, `period_id` cho phép null, cùng CHECK; index `(run_id, room_id)`.
- `invoices.utility_run_id BIGINT REFERENCES utility_runs`; unique `(student_id, utility_run_id) WHERE kind = 'UTILITY' AND utility_run_id IS NOT NULL`.
- Tháng đang xem trước: xóa `utility_shares`, `utility_room_results` của tháng chưa `ISSUED`; `status = 'OPEN'`, `preview_hash`, `previewed_at` = null; CHECK trạng thái tháng còn `('OPEN', 'ISSUED')`.
- Đơn giá: `ELEC_PRICE_PER_KWH` 3.500 → 2.500 và `WATER_PRICE_PER_M3` 15.000 → 10.000 chỉ khi giá trị là số bằng mặc định cũ (`value ~ '^[0-9]+(\.0+)?$' AND value::numeric = 3500`).
- `SettingKey`: mặc định `ELEC_PRICE_PER_KWH` "2500", `WATER_PRICE_PER_M3` "10000" (mô tả: "…đợt tính điện nước của kỳ đã phát hành giữ đơn giá cũ"); thêm `UTILITY_SPLIT_MODE("FINANCE", "NIGHTS", "^(NIGHTS|EQUAL)$", "Chỉ nhận NIGHTS hoặc EQUAL", "Cách chia tiền điện nước vượt định mức cho người ở trong phòng: NIGHTS = theo số đêm ở trong kỳ; EQUAL = chia đều cho mọi người có ít nhất một đêm ở. Áp dụng cho lần xem trước sau đó.")`.

- [ ] **Step 1: Viết test hỏng**

```java
class UtilityMigrationIT extends IntegrationTest {   // migrate schema "utility_check" tới V20, đổ dữ liệu, chạy V21
    @Test void defaultPrices_changed()           // value '3500', '15000' → '2500', '10000'
    @Test void editedPrices_kept()               // value '4000', '12000' → giữ nguyên
    @Test void previewedMonth_backToOpen_readingsKept()
                                                  // tháng 11 PREVIEWED có 1 meter_reading, 1 result, 1 share → OPEN, hash null,
                                                  // 0 result, 0 share, reading còn nguyên
    @Test void legacyIssuedMonth_detailUnchanged() // tháng 10 ISSUED: result, share có invoice_id → còn nguyên; status ISSUED
    @Test void roomTypes_getTermQuotaDefaults()  // loại phòng cũ → 200 và 12; cột theo giường giữ giá trị cũ
}
// CatalogIT: tạo loại phòng với "elecQuotaKwhPerRoomTerm":250.5,"waterQuotaM3PerRoomTerm":15 → đọc lại 250.5 và 15
// SettingsIT: defaults → ELEC 2500, WATER 10000, UTILITY_SPLIT_MODE "NIGHTS"; PUT UTILITY_SPLIT_MODE "EQUAL" → 200;
//             "HALF" → 422 với thông báo "Chỉ nhận NIGHTS hoặc EQUAL"
```

- [ ] **Step 2: Chạy, thấy hỏng** (`UtilityMigrationIT`, `CatalogIT`, `SettingsIT`).
- [ ] **Step 3: Cài đặt** V21, entity, DTO, `SettingKey`. Sửa JSON loại phòng ở `CatalogIT`, `DuplicateRaceIT`, `InventoryTestBase`. Code utility cũ còn đọc cột theo giường thì vẫn biên dịch (Task 3 thay).
- [ ] **Step 4: Chạy lại ba lớp test và `DepositMigrationIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): V21 đợt tính theo kỳ, định mức theo phòng, đơn giá FPT`

### Task 3: Đợt tính của kỳ: mở, xem trước

**Files:**
- Create: `utility/UtilityRunService.java`, `utility/UtilityRunController.java`
- Modify: `utility/UtilityLoader.java`, `utility/UtilityService.java`, `utility/UtilityPeriodService.java`, `utility/UtilityController.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/operations/UtilityRunIT.java` (mới; thay `UtilityPreviewIT`, xóa file cũ), `UtilityTestBase.java`

**Interfaces:**
- `UtilityRunService`:
  - `record Run(long id, long termId, String termName, List<YearMonth> months, String status, String previewHash)`
  - `public record RunView(long id, long termId, String termName, List<LocalDate> months, String status, String splitMode, BigDecimal elecPrice, BigDecimal waterPrice, Instant previewedAt, Instant issuedAt, BigDecimal totalAmount, long roomsOver, long invoiceCount, List<UtilityPeriodService.RoomRef> emptyRoomsWithUsage)` — `months` là ngày 1 của từng tháng.
  - `RunView create(long termId)`, `List<RunView> list()` (mới nhất trước), `RunView get(long id)`, `Run lock(long id)` (FOR UPDATE), `RunView view(long id)`.
  - `List<YearMonth> months(long termId)` (qua `TermMonths`, đọc mọi `academic_terms`); `Optional<String> lockedBy(YearMonth m)` — tên kỳ khi tháng đã khóa (quyết định 4), `"cũ"` khi tháng `ISSUED` theo cách cũ; `List<String> unissuedTerms(LocalDate today)` (Task 6).
- `UtilityLoader`:
  - `List<StayRow> stays(LocalDate from, LocalDate to)` (thay `stays(YearMonth)`; khoảng `[from, to)`); `nightsByRoom(YearMonth)` giữ.
  - `record Missing(long roomId, String buildingCode, String roomNumber, LocalDate month)`
  - `record Inputs(SortedMap<Long, UtilitySplit.Room> rooms, List<Missing> missing, int days, String hash)`
  - `Inputs load(UtilityRunService.Run run, BigDecimal elecPrice, BigDecimal waterPrice, UtilitySplit.Mode mode)` — lượng dùng = Σ(curr − prev) các tháng của kỳ; định mức từ cột theo phòng mỗi kỳ; đêm = Σ `nights(…, m)` theo tháng; thiếu = phòng có đêm trong tháng m mà không có chỉ số tháng m (kể cả khi tháng m chưa được mở). `days` = tổng số ngày các tháng (Fall2026: 122). Mã băm gồm term, tháng, giá, mode, định mức, từng chỉ số (tháng, phòng), từng đơn ở có đêm.
- `UtilityService`: `RunView preview(long runId)`, `RunView issue(long runId)` (Task 4), `List<RoomResultView> rooms(long runId)`, `List<ShareView> shares(long runId, long roomId)` — hai record view giữ hình dạng. Xóa `preview/issue/rooms/shares` theo tháng.
- `UtilityPeriodService.PeriodView` rút gọn: `PeriodView(long id, LocalDate month, String status, String termName, boolean locked)` (`termName` null khi tháng không thuộc kỳ nào). Bỏ `Period.previewHash`.
- `UtilityRunController` `@RequestMapping("/api/v1/admin/utility-runs")`: `POST` `{termId}` (ACCOUNTANT, DORM_MANAGER), `GET`, `GET /{id}`, `POST /{id}/preview` và `/{id}/issue` (ACCOUNTANT), `GET /{id}/rooms`, `GET /{id}/shares?roomId=`.
- Lỗi: `422 TERM_NOT_ENDED` "Tháng cuối của kỳ Fall2026 (12/2026) chưa kết thúc, chưa tính điện nước được"; `422 TERM_HAS_NO_MONTH` "Kỳ … không có tháng nào để tính điện nước"; `409 RUN_EXISTS` "Kỳ … đã có đợt tính điện nước"; `422 MISSING_READINGS` "Còn N phòng chưa có chỉ số: DOM_A-101 tháng 10/2026, …", details `{rooms: [Missing…]}`; `409 ALREADY_ISSUED` "Đợt tính điện nước này đã phát hành".
- `UtilityTestBase`: thêm `long run(long termId)` (chèn thẳng), `void readings(long roomId, String fromMonth, double elecStart, double[] elecUsed, double waterStart, double[] waterUsed)` (mở tháng nếu chưa có, chỉ số nối tiếp), `void termQuota(long roomTypeId, double elec, double water)`; `quota(...)` theo giường bị xóa; `preview/issue` trỏ `/admin/utility-runs`.

- [ ] **Step 1: Viết test hỏng**

```java
/** Đặc tả lát 24 §4–5. Đồng hồ 02/01/2027. Giá 2.500/10.000, định mức R4 200/12 (đặt trong @BeforeEach).
 *  Tên kỳ trong IT là "FALL2026" (OperationsTestBase.term), tòa DOM_A. */
class UtilityRunIT extends UtilityTestBase {
    // Phòng 101 (R4): A, B, D nhận 07/09, chưa trả; C nhận 07/09, trả 01/11. Chỉ số điện 1000→1060→1130→1195→1260,
    // nước 100→104→108→111.5→115 (tháng 9..12): dùng 260 kWh, 15 m³.
    @Test void spec44_preview_nights()     // POST run {fall} → 201, months [2026-09-01..2026-12-01]; preview → status PREVIEWED,
                                           // totalAmount 180000, roomsOver 1, invoiceCount 4, splitMode "NIGHTS";
                                           // rooms[0]: days 122, totalNights 403, elecUsed 260, elecQuota 200, elecExcess 60,
                                           //   waterExcess 3, elecAmount 150000, waterAmount 30000, total 180000;
                                           // shares: amount [51812, 51811, 24566, 51811], nights [116, 116, 55, 116]
    @Test void spec44_preview_equal()      // UTILITY_SPLIT_MODE = EQUAL → shares [45000 ×4], splitMode "EQUAL"
    @Test void beforeLastMonthEnds_422()   // đồng hồ 31/12/2026 → TERM_NOT_ENDED, message có "12/2026"
    @Test void openTwice_409()             // RUN_EXISTS
    @Test void missingReading_422ListsRoomAndMonth() // xóa chỉ số tháng 10 của phòng 101 → MISSING_READINGS,
                                           // details.rooms[0] = {roomNumber "101", month "2026-10-01"}
    @Test void monthNeverOpened_422()      // không có utility_periods tháng 12 → MISSING_READINGS tháng 12 cho phòng 101
    @Test void transferMidTerm_sharePerRoom() // S ở 101 07/09→15/10 rồi 102 15/10→; nights 38 ở 101, 78 ở 102 (24+14; 17+30+31)
    @Test void overstayIntoJanuary_countsInSpring() // X nhận Fall 07/09, OVERSTAY, trả 19/01/2027; Y nhận Spring 04/01.
                                           // Đồng hồ 01/05/2027. Fall: X 116 đêm. Spring: X 18 đêm, Y 117 đêm (28+28+31+30)
    @Test void emptyRoomWithUsage_reportedNoShare() // phòng 102 có chỉ số dùng 50 kWh, không ai ở → emptyRoomsWithUsage [102], 0 share
    @Test void previewTwice_replacesResults() // xem trước 2 lần → vẫn 1 result, 4 share của phòng 101
    @Test void staffPreview_403()
    @Test void perf_300rooms4months_under3s() // 300 phòng × 6 người × 4 tháng → preview < 3 giây
}
```

Số tay `transferMidTerm`: phòng 101 từ 07/09 đến 15/10 = 24 (tháng 9) + 14 = 38 đêm; phòng 102 từ 15/10 = 17 + 30 + 31 = 78; tổng 116.
Số tay `overstayIntoJanuary`: đêm d tính khi 01/01 ≤ d < 19/01 → 18 đêm tháng 1; Y: 04/01–31/01 = 28, tháng 2/2027 = 28, 3 = 31, 4 = 30 → 117.

- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Cài đặt.** `preview`: `lock(run)` → `periods.lock` FOR UPDATE các tháng đã mở theo thứ tự tháng → `inputs` → xóa result/share cũ của đợt → chèn mới (`run_id`, `period_id` null, `days` = `Inputs.days`) → `status PREVIEWED`, `split_mode`, `preview_hash`, `previewed_at`. Mode đọc `UTILITY_SPLIT_MODE`.
- [ ] **Step 4: Chạy `UtilityRunIT`, `UtilitySplitTest`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): mở đợt tính điện nước của kỳ và xem trước`

### Task 4: Phát hành theo kỳ, hóa đơn, email; lỗi 49 (trả thừa)

**Files:**
- Modify: `utility/UtilityService.java` (`issue`), `utility/UtilityMailer.java`, `payment/InvoiceService.java` (`createUtility`, `utility`)
- Test: `UtilityRunIT.java` (thêm), xóa `operations/UtilityIssueIT.java` sau khi chuyển các test còn nghĩa

**Interfaces:**
- `InvoiceService.createUtility(long studentId, long termId, long runId, List<Line> lines, Instant dueAt)` ghi `utility_run_id`. `utility(invoiceId)` nối `rr.room_id = sh.room_id AND rr.period_id IS NOT DISTINCT FROM sh.period_id AND rr.run_id IS NOT DISTINCT FROM sh.run_id`, `GROUP BY rr.id, r.id, bu.id`. `UtilityDetail` không đổi.
- Dòng hóa đơn: `"Điện nước kỳ " + termName + " — phòng " + room + " (" + nights + "/" + roomNights + " đêm)"`, mỗi phòng một dòng; `termId` của hóa đơn = kỳ của đợt tính.
- `UtilityMailer.Notice(String to, String fullName, String termName, String invoiceCode, BigDecimal amount, LocalDate due)`; tiêu đề "Hóa đơn điện nước kỳ Fall2026"; thân "…phát hành hóa đơn điện nước kỳ %s của bạn." Thông báo trong app: tiêu đề "Hóa đơn điện nước kỳ Fall2026", nội dung như cũ.
- `issue`: khóa như preview; `422 PREVIEW_REQUIRED`; `409 STALE_PREVIEW` "Chỉ số, đơn ở, đơn giá, định mức hoặc cách chia đã thay đổi kể từ lúc xem trước, hãy xem trước lại"; ghi `ISSUED`, giá, `issued_at`, `issued_by`.

- [ ] **Step 1: Viết test hỏng** (cùng dữ liệu §4.4 của Task 3)

```java
@Test void issue_oneInvoicePerStudent()    // 4 hóa đơn UTILITY, utility_run_id = run, term = fall, hạn = đồng hồ + 10 ngày;
                                           // hóa đơn của C: amount 24566, 1 dòng "Điện nước kỳ FALL2026 — phòng DOM_A-101 (55/403 đêm)"
@Test void issue_leaverGetsInvoice()       // C đã CHECKED_OUT 01/11 vẫn có hóa đơn (BR-DN-06)
@Test void issue_transferStudent_twoLines() // dữ liệu transferMidTerm: S một hóa đơn, 2 dòng (101, 102)
@Test void issue_sendsMailAndInApp()       // Mailpit/mock: tiêu đề "Hóa đơn điện nước kỳ FALL2026"; notification cùng tiêu đề
@Test void issueTwice_409()                // ALREADY_ISSUED
@Test void issueWithoutPreview_422()       // PREVIEW_REQUIRED
@Test void editReadingAfterPreview_409()   // PUT chỉ số tháng 11 phòng 101 sau xem trước → issue 409 STALE_PREVIEW
@Test void changeSplitModeAfterPreview_409()
@Test void changeQuotaAfterPreview_409()   // PUT loại phòng đổi elecQuotaKwhPerRoomTerm 250
@Test void checkOutAfterPreview_409()      // đổi check_out_date của D → STALE_PREVIEW
@Test void priceChangeAfterIssue_invoicesUnchanged()
@Test void studentSeesBreakdown_appShape() // GET /me/invoices/{id} của C: utility[0] có đủ 13 trường: room "DOM_A-101",
                                           // elecUsed 260, elecQuota 200, elecExcess 60, elecPrice 2500, waterUsed 15, waterQuota 12,
                                           // waterExcess 3, waterPrice 10000, roomTotal 180000, nights 55, roomNights 403, amount 24566
@Test void legacyMonthlyInvoice_detailStillShown() // chèn tháng 10 ISSUED với result (period_id), share, hóa đơn cũ
                                           // → GET /me/invoices/{id}: utility[0] đúng số đã chèn
@Test void overpay_excessToRefundQueue()   // lỗi 49: webhook 30.000 cho hóa đơn 24.566 của C → PAID, giao dịch refund_due 5.434,
                                           // hiện trong /admin/refund-queue (BR-TT-06)
@Test void utilityPaidByWebhook_inTwoParts_paid()
@Test void staffIssues_403()
```

- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Cài đặt** như Interfaces. Chỉ một truy vấn đọc phần chia khi phát hành (lỗi 48 hết lý do).
- [ ] **Step 4: Chạy `UtilityRunIT`, `PaymentIT` (hoặc lớp webhook hiện có), `SelfServiceFlowIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): phát hành hóa đơn điện nước theo kỳ (lỗi 46, 48, 49)`

### Task 5: Nhập chỉ số: khóa theo kỳ, sửa tháng cũ, phòng ngừng dùng (lỗi 44, 45, 49)

**Files:**
- Modify: `utility/ReadingService.java`, `utility/UtilityPeriodService.java` (`create`, `list`, `view`)
- Test: `operations/UtilityReadingIT.java`

**Interfaces:**
- Bỏ `READING_USED_LATER` và `usedLater`. `writable(periodId)`: khóa tháng FOR SHARE; tháng khóa (quyết định 4) → `409 PERIOD_ISSUED` "Điện nước kỳ Fall2026 đã phát hành, không sửa chỉ số tháng 11/2026 được" (tháng phát hành theo cách cũ: "Tháng 10/2026 đã phát hành, không sửa chỉ số được").
- Sau khi ghi chỉ số tháng m của phòng: chỉ số kế tiếp của phòng (tháng nhỏ nhất > m) không đánh dấu thay công tơ thì `elec_prev, water_prev = elec_curr, water_curr` mới. Kế tiếp có `elec_curr < elec_prev mới` hoặc nước tương tự → `422 READING_DECREASED` "Chỉ số cuối mới lớn hơn chỉ số cuối tháng 11/2026 (1614 kWh)". Tháng kế tiếp bị khóa mà chỉ số cuối đổi → `409 PERIOD_ISSUED`. CSV báo cùng các lỗi đó theo dòng và không ghi gì.
- `rows(...)`: điều kiện phòng `r.status = 'ACTIVE' OR m.id IS NOT NULL OR r.id IN (:withNights)` (lỗi 44).
- `PeriodView.locked`, `termName` như Task 3.

- [ ] **Step 1: Viết test hỏng**

```java
@Test void editOldMonth_rewritesNextMonthPrev()     // tháng 10 phòng 101: 1000→1100; tháng 11: 1100→1180. Sửa tháng 10 curr 1120
                                                    // → 200; tháng 11 prev 1120, curr 1180
@Test void editOldMonth_nextCurrBelow_422()         // sửa tháng 10 curr 1200 (> 1180) → 422 READING_DECREASED; không đổi gì
@Test void editOldMonth_nextMeterReplaced_prevKept() // tháng 11 meter_replaced, prev 0 → sửa tháng 10, tháng 11 prev vẫn 0
@Test void csvOldMonth_rewritesNextPrev()           // như trên qua CSV: saved 1, tháng 11 prev đổi
@Test void runPreviewed_editAllowed()               // đợt Fall PREVIEWED → PUT tháng 11 → 200 (Review Focus 3, phát hành 409 ở Task 4)
@Test void runIssued_monthLocked_409_screenAndCsv() // đợt Fall ISSUED → PUT tháng 9 → 409 PERIOD_ISSUED; CSV → 409, saved 0
@Test void legacyIssuedMonth_locked_409()
@Test void inactiveRoomWithNights_listed()          // phòng 102 INACTIVE, có đêm ở tháng 11, chưa có chỉ số → có trong list, required true
@Test void inactiveRoomWithNights_requiredByPreview() // thiếu chỉ số phòng 102 → preview đợt 422 MISSING_READINGS có 102
@Test void concurrentSaves_sameRoom_noLossNo500()   // lỗi 49: 2 luồng PUT cùng phòng cùng tháng (curr 1100 và 1110) cùng lúc
                                                    // → cả hai 200, còn 1 dòng, curr ∈ {1100, 1110}
@Test void periodList_showsTermAndLock()            // GET /admin/utility-periods: tháng 11 termName "FALL2026", locked false
// Giữ các test còn lại; xóa editMonthAfterNextMonthHasReadings_409_andCsvRowError, readingsOnIssuedPeriod_409 (thay bằng hai test khóa ở trên)
```

- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Cài đặt.**
- [ ] **Step 4: Chạy `UtilityReadingIT`, `UtilityRunIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `fix(lat-24): sửa chỉ số tháng cũ tới khi kỳ phát hành, phòng ngừng dùng có đêm ở (lỗi 44, 45, 49)`

### Task 6: Việc hôm nay

**Files:**
- Modify: `dashboard/DashboardService.java:162-192`
- Test: `operations/DashboardTodoIT.java`

**Interfaces:** `UtilityRunService.unissuedTerms(LocalDate today)`: tên các kỳ có tháng cuối (theo `TermMonths`) đã kết thúc (`today ≥` ngày 1 tháng sau), có ít nhất một đơn có `check_in_date`, và chưa có đợt `ISSUED`; theo ngày bắt đầu. Mục `UTILITY_UNISSUED`: nhãn theo quyết định 6, số = số kỳ, đường dẫn `/utility-periods`.

- [ ] **Step 1: Viết test hỏng**

```java
@Test void utility_lastMonthNotEnded_zero()   // đồng hồ 09/12/2026, Fall có người ở → count 0
@Test void utility_termEnded_one()            // đồng hồ 01/01/2027 → count 1, label "Điện nước kỳ FALL2026 chưa phát hành"
@Test void utility_runIssued_zero()           // chèn utility_runs Fall ISSUED → 0
@Test void utility_emptyTerm_notListed()      // Spring không ai nhận phòng, đồng hồ 01/05/2027, Fall đã phát hành → 0
// Xóa hai assertion theo tháng cũ (dòng 52, 60–65).
```

- [ ] **Step 2–4: Chạy, cài đặt, chạy lại.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): Việc hôm nay nhắc điện nước kỳ chưa phát hành`

### Task 7: Web

**Files:**
- Modify: `frontend/src/api/types.ts`, `pages/UtilityPeriodsPage.tsx`, `pages/UtilityReadingsPage.tsx`, `pages/RoomTypesPage.tsx`, `lib/settingLabels.ts`, `components/StayModals.tsx`
- Test: `components/StayModals.test.tsx`, `pages/UtilityPeriodsPage.test.tsx` (mới), `lib/settingLabels.test.ts`

**Interfaces:**
- `types.ts`: `RoomType` thay hai trường theo giường bằng `elecQuotaKwhPerRoomTerm`, `waterQuotaM3PerRoomTerm`; `UtilityPeriod = { id, month, status: 'OPEN' | 'ISSUED', termName: string | null, locked: boolean }`; `UtilityRun` theo `RunView`; `UTILITY_RUN_STATUS` (`OPEN` "Chưa xem trước", `PREVIEWED` "Đã xem trước", `ISSUED` "Đã phát hành"); `UTILITY_PERIOD_STATUS` bỏ `PREVIEWED`. `UtilityDetail` không đổi.
- `UtilityPeriodsPage` (menu giữ "Chốt điện nước"), hai thẻ:
  1. **Tháng nhập chỉ số**: chọn tháng → **Mở tháng**; bảng tháng, kỳ, trạng thái ("Đang nhập" / "Đã khóa").
  2. **Điện nước theo kỳ**: chọn kỳ → **Mở đợt tính**; bảng đợt (kỳ, các tháng, trạng thái, tổng tiền, số phòng vượt, số hóa đơn); **Xem trước**, **Phát hành** (Popconfirm "Phát hành N hóa đơn điện nước kỳ …?"); bảng phòng như cũ; bấm phòng mở bảng chia. Lỗi `MISSING_READINGS` hiện danh sách "DOM_A-101 tháng 10/2026" trong `Alert`.
- `UtilityReadingsPage`: sửa được khi `!period.locked`; nhãn tháng "Tháng 11/2026 — Fall 2026 — Đang nhập".
- `RoomTypesPage`: cột và ô "Định mức điện (kWh/phòng/kỳ)", "Định mức nước (m³/phòng/kỳ)", mặc định 200 và 12.
- `settingLabels`: `UTILITY_SPLIT_MODE: 'Cách chia tiền điện nước'`.
- `SettlementTable`: luôn có dòng "Điện nước" = "Điện nước tính sau khi kết thúc kỳ"; dòng `unpaidUtilityAmount` cũ giữ cho quyết toán trước lát 23.

- [ ] **Step 1: Viết test hỏng**

```tsx
// StayModals.test.tsx
it('bảng kê ghi điện nước tính sau khi kết thúc kỳ')   // render SettlementTable statement → có "Điện nước tính sau khi kết thúc kỳ"
// UtilityPeriodsPage.test.tsx (mock api)
it('xem trước thiếu chỉ số thì liệt kê phòng và tháng') // preview trả 422 MISSING_READINGS {rooms:[{buildingCode:'DOM_A',roomNumber:'101',month:'2026-10-01'}]}
                                                       // → thấy "DOM_A-101 tháng 10/2026"
it('đợt đã phát hành không còn nút Phát hành')
// settingLabels.test.ts: mọi SettingKey của backend có nhãn (thêm UTILITY_SPLIT_MODE vào danh sách mẫu nếu test liệt kê)
```

- [ ] **Step 2: Chạy `npm test`, thấy hỏng.**
- [ ] **Step 3: Cài đặt.**
- [ ] **Step 4: `npm test && npm run lint && npm run build`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): web đợt tính điện nước theo kỳ, định mức theo phòng`

### Task 8: Dữ liệu mẫu và kịch bản demo

**Files:**
- Modify: `backend/src/main/resources/db/demo/R__demo_data.sql`, `docs/demo/kich-ban-demo.md`
- Create: `docs/demo/chi-so-dien-nuoc-thang-12-2026.csv`
- Test: `DemoSeedIT.java`, `DemoScriptIT.java`, `audit/AuditDemoSqlIT.java` (chạy lại, sửa nếu hỏng)

**Dữ liệu mẫu:** thêm tháng 9/2026 (`OPEN`) với chỉ số cố định theo tòa + phòng (khối `VALUES`, như CSV), cuối tháng 9 bằng đầu tháng 10 đã có. Tháng 10 giữ nguyên.

| Phòng | Ở trong kỳ | Tháng 9 điện | Tháng 9 nước |
|---|---|---|---|
| DOM_A-101 | sv001, sv003 (tới 15/10), sv005 | 941 → 1037 | 97.3 → 105 |
| DOM_A-102 | sv007, 009, 011, 013 | 858 → 1074 | 92.7 → 110 |
| DOM_A-103 | sv015…025 (6) | 957 → 1111 | 99.6 → 115 |
| DOM_A-104 | sv027, sv029, sv003 (từ 15/10) | 1097 → 1148 | 114.9 → 120 |
| DOM_B-101 | sv002, 004, 006, 008 | 1080 → 1296 | 122.7 → 140 |
| DOM_B-102 | sv010…016 (4) | 1205 → 1333 | 134.8 → 145 |
| DOM_B-103 | sv018…028 (6) | 1216 → 1370 | 134.6 → 150 |
| DOM_B-104 | sv030 | 1364 → 1407 | 150.7 → 155 |

**CSV tháng 12** (`building_code,room_number,elec_curr,water_curr`; mức dùng bằng tháng 11):
`DOM_A,101,1327,128.20` · `DOM_A,102,1884,174.80` · `DOM_A,103,1711,175.00` · `DOM_A,104,1448,150.00` · `DOM_B,101,2106,204.80` · `DOM_B,102,1833,185.00` · `DOM_B,103,1970,210.00` · `DOM_B,104,1569,171.20`

**Số tay kỳ Fall2026** (định mức 200/12, giá 2.500/10.000; đêm: 116 mỗi người ở trọn kỳ):

| Phòng | Dùng điện (9+10+11+12) | Dùng nước | Vượt điện × 2.500 | Vượt nước × 10.000 | Tổng phòng | Phần mỗi người |
|---|---|---|---|---|---|---|
| A-101 | 96+120+85+85 = 386 | 7,7+9,6+6,8+6,8 = 30,9 | 186 → 465.000 | 18,9 → 189.000 | 654.000 | sv001 280.978, sv003 92.044, sv005 280.978 (đêm 116/38/116 = 270) |
| A-102 | 216+270+270+270 = 1026 | 17,3+21,6×3 = 82,1 | 826 → 2.065.000 | 70,1 → 701.000 | 2.766.000 | 691.500 ×4 |
| A-103 | 154+192+204+204 = 754 | 15,4+19,2+20,4+20,4 = 75,4 | 554 → 1.385.000 | 63,4 → 634.000 | 2.019.000 | 336.500 ×6 |
| A-104 | 51+96+102+102 = 351 | 5,1+9,6+10,2+10,2 = 35,1 | 151 → 377.500 | 23,1 → 231.000 | 608.500 | sv027 227.697, sv029 227.697, sv003 153.106 (đêm 116/116/78 = 310) |
| B-101 | 1026 | 82,1 | 2.065.000 | 701.000 | 2.766.000 | 691.500 ×4 (sv004 = C) |
| B-102 | 128+160+170+170 = 628 | 10,2+12,8+13,6+13,6 = 50,2 | 428 → 1.070.000 | 38,2 → 382.000 | 1.452.000 | 363.000 ×4 |
| B-103 | 754 | 75,4 | 1.385.000 | 634.000 | 2.019.000 | 336.500 ×6 |
| B-104 | 43+54+54+54 = 205 | 4,3+5,4×3 = 20,5 | 5 → 12.500 | 8,5 → 85.000 | 97.500 | sv030 97.500 |

Tổng **12.382.000 ₫**, **8 phòng vượt định mức**, **30 hóa đơn** (sv003 một hóa đơn 245.150 ₫ = 92.044 + 153.106, hai dòng).
Dư đồng A-101: 654.000 × 116 / 270 = 280.977 dư 210; × 38 / 270 = 92.044 dư 120; còn 2 đồng → sv001, sv005 (dư 210). A-104: 608.500 × 116 / 310 = 227.696 dư 240; × 78 / 310 = 153.106 dư 140; còn 2 đồng → sv027, sv029.

**Kịch bản:**
- Chuẩn bị mục 6: thêm file tháng 12.
- Bước 1: không đổi số. Việc hôm nay không còn dòng điện nước (tháng 12 chưa hết).
- Bước 9 (01/12): **Chốt điện nước** → thẻ "Tháng nhập chỉ số" → chọn `11/2026` → **Mở tháng** → **Chỉ số điện nước** → **Tải file CSV**. Thấy "Đã nhập 4/4 phòng" mỗi tòa. Bỏ xem trước, phát hành. ~1 phút.
- Bước **6b** (ngay sau bước 6, 04/01/2027): **Tổng quan** → Việc hôm nay "Điện nước kỳ Fall2026 chưa phát hành" → **Mở**. Mở tháng `12/2026`, tải `chi-so-dien-nuoc-thang-12-2026.csv` (8 phòng). Thẻ "Điện nước theo kỳ" → chọn Fall2026 → **Mở đợt tính** → **Xem trước**: tổng **12.382.000 ₫**, **8 phòng vượt định mức**, 30 hóa đơn; bấm DOM_A-101: sv003 38 đêm, **92.044 ₫**. **Phát hành** → 30 hóa đơn, email "Hóa đơn điện nước kỳ Fall2026". ~1,5 phút.
- Bước 10: thay "hóa đơn điện nước tháng 11 vẫn còn nợ" bằng "hóa đơn điện nước kỳ Fall2026 **691.500 ₫** vẫn còn nợ".
- Bước 11 (19/01, cách a): Việc hôm nay **không còn** dòng điện nước; **31 hóa đơn quá hạn** (30 điện nước kỳ Fall2026 hạn 14/01, quá hạn 5 ngày; 1 của SE200035). Tiền thu Spring vẫn **88.800.000 ₫**. Cách b (22/01): điện nước quá hạn 8 ngày, các số khác không đổi.
- Câu hỏi phản biện: dòng chia điện nước trỏ `utility/UtilitySplitTest.spec44_nights`, `operations/UtilityRunIT.spec44_preview_nights`; dòng đổi phòng trỏ `UtilityRunIT.transferMidTerm_sharePerRoom`. Thêm câu "Định mức tính thế nào?" → "Theo phòng, cả kỳ: 200 số điện, 12 khối nước; phần vượt chia theo đêm hoặc chia đều" → `UtilitySplitTest.spec44_equal`.
- Hạn chế đã biết: xóa dòng "Phòng bị vô hiệu sau tháng…" (lỗi 44 đã sửa).

- [ ] **Step 1: Viết test hỏng**

```java
// DemoSeedIT
@Test void demoUtility_septemberAndOctoberEntered_runNotYet()
    // GET periods: months [2026-10-01, 2026-09-01]; mỗi tòa không còn phòng required mà thiếu chỉ số (cả hai tháng);
    // readings tháng 10 DOM_A-101 nights 76 (31 + 14 + 31), DOM_A-104 nights 79 (31 + 31 + 17);
    // POST /admin/utility-runs {Fall} lúc 03/11 → 422 TERM_NOT_ENDED
// DemoScriptIT
//  Bước 9: saved 8, errors rỗng; KHÔNG preview/issue.
//  Bước 6b (sau bước 6, today 04/01/2027): mở tháng 12, CSV tháng 12 saved 8; POST run {fall} → preview:
//    totalAmount 12382000, roomsOver 8, invoiceCount 30; issue → hóa đơn UTILITY của MC170004 = 691500,
//    của sv003 = 245150 với 2 dòng; todo UTILITY_UNISSUED = 0 ngay sau phát hành.
//  Bước 10: unpaidUtilityAmount 0 (giữ); comment "hóa đơn điện nước kỳ Fall2026 vẫn mở".
//  Bước 11: UTILITY_UNISSUED 0; OVERDUE_INVOICES 31; byKind.UTILITY của Fall = 0.
```

- [ ] **Step 2: Chạy `DemoSeedIT`, `DemoScriptIT`, thấy hỏng.**
- [ ] **Step 3: Sửa dữ liệu mẫu, tạo CSV, sửa kịch bản.** Câu chú thích đầu khối điện nước trong `R__demo_data.sql`: "Tháng 9 và 10 đã nhập chỉ số; tháng 11 nhập ở bước 9, tháng 12 ở bước 6b."
- [ ] **Step 4: Chạy `DemoSeedIT`, `DemoScriptIT`, `AuditDemoSqlIT`.** Expected: PASS.
- [ ] **Step 5: Commit** — `feat(lat-24): dữ liệu mẫu và kịch bản demo tính điện nước theo kỳ`

### Task 9: Tài liệu nghiệp vụ và triển khai

**Files:**
- Modify: `docs/nghiep-vu/quy-tac.md` (BR-DN-01..07, BR-NP-12), `docs/nghiep-vu/xep-loai-ton-dong.md` (dòng 44, 45, 46, 48, 49 và bảng số đếm), `docs/TRIEN-KHAI.md` (đoạn lát 24 sau đoạn lát 23)

- [ ] **Step 1: `quy-tac.md`** — BR-DN-02, 04, 05, 06: bỏ "Hiện tại/Sau lát 24", ghi quy tắc đang chạy, trạng thái `Đang chạy`; cột cấu hình BR-DN-05 `UTILITY_SPLIT_MODE`; BR-DN-02 cấu hình "`room_types.elec_quota_kwh_per_room_term`, `water_quota_m3_per_room_term`"; BR-DN-06 bỏ câu "Kỳ đang chạy lúc triển khai giữ cách tính theo tháng", thêm "áp dụng từ Fall2026 (BA 14/12/2026)", code `utility/UtilityRunService`, `UtilityService`. BR-DN-01 thêm "Sửa được chỉ số tháng cũ tới khi kỳ phát hành; chỉ số đầu tháng sau đổi theo". BR-DN-07 `Đang chạy`.
- [ ] **Step 2: `xep-loai-ton-dong.md`** — 44, 45, 49: "Đã sửa ở lát 24" kèm tên test; 46, 48: "Đã xử lý (code bị xóa)".
- [ ] **Step 3: `TRIEN-KHAI.md`** — đoạn "Lát 24 thêm V21 (đợt tính điện nước theo kỳ). **Sao lưu trước khi cập nhật**", gạch đầu dòng: định mức 200/12 cho mọi loại phòng, kiểm lại ở **Loại phòng**; đơn giá đổi sang 2.500/10.000 chỉ khi đang là mặc định cũ, kiểm ở **Cấu hình**; tháng đang xem trước về "Đang nhập", chỉ số giữ; hóa đơn theo tháng đã phát hành giữ nguyên và không bị trừ khỏi đợt tính kỳ (VPS từng chạy thử demo thì nên đặt lại demo, **hỏi BA trước**); sau cập nhật, tháng cuối kỳ kết thúc thì Việc hôm nay nhắc mở đợt tính.
- [ ] **Step 4: Commit** — `docs(lat-24): quy tắc, xếp loại, hướng dẫn triển khai`

### Task 10: Review toàn nhánh, mở PR

- [ ] **Step 1:** `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`. Expected: tất cả xanh.
- [ ] **Step 2:** Tìm sót: `grep -rn "PerBedMonth\|per_bed_month\|READING_USED_LATER\|PREVIEWED" backend/src/main frontend/src` chỉ còn V2/V9/V21, dữ liệu mẫu và `UTILITY_RUN_STATUS`.
- [ ] **Step 3:** Review toàn nhánh (người review mới, model mạnh nhất), sửa theo review, chạy lại Step 1.
- [ ] **Step 4:** Đẩy nhánh, mở PR "Lát 24: điện nước theo kỳ" vào `main`. Thân PR: tóm tắt, bảng "Xong khi" → test, lưu ý triển khai (sao lưu, V21, đặt lại demo cần BA đồng ý). Không merge, không triển khai.
