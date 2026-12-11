# Lát 15 — Nhật ký kiểm toán chống sửa: Kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Nhật ký kiểm toán thành chuỗi băm chỉ thêm, sửa hoặc xóa lén thì bị chỉ ra đúng dòng, phủ cả file ảnh trên đĩa.

**Architecture:** V16 thêm `prev_hash`, `hash`, hàm SQL `audit_log_hash` (nơi duy nhất tính băm) và trigger chặn sửa. `AuditService.record` chỉ gom dòng vào một `TransactionSynchronization`; `beforeCommit` mới lấy khóa nhật ký rồi ghi. `AuditCheckService` kiểm tra chuỗi, phần đuôi và file ảnh, lưu vào `audit_checks`; tác vụ ngày, API và Tổng quan đều dùng nó.

**Tech Stack:** Spring Boot 3 / Java 21, PostgreSQL 16, Flyway, JdbcClient, Testcontainers, React + Ant Design. Không thêm thư viện.

**Spec:** [docs/superpowers/specs/2026-12-12-lat-15-nhat-ky-kiem-toan.md](../specs/2026-12-12-lat-15-nhat-ky-kiem-toan.md) (BA duyệt, chọn A cả 3 câu mục 8), thiết kế [2026-12-10-campusstay-v2-design.md](../specs/2026-12-10-campusstay-v2-design.md) §5, §6.3, §6.8, §11.

## Global Constraints

- Nhật ký và `audit_checks` dùng giờ thật của database (`clock_timestamp()`), không dùng `BusinessClock`. Mọi thứ khác giữ `Clock`.
- Thứ tự khóa: đơn → hóa đơn → nhóm → suất → `staff_tasks`, `rooms` → **khóa nhật ký sau cùng**.
- Chữ ký `AuditService.record(String, AuditTarget, Object, Object, String)` không đổi.
- Không ghi mã cửa hoặc số tài khoản đầy đủ vào nhật ký.
- Phát hiện lỗi chỉ cảnh báo, không chặn nghiệp vụ nào.
- Không sửa V1–V15. Giao diện, tài liệu tiếng Việt; tên trong code tiếng Anh. Commit bằng `tisou47`, không dòng attribution.
- Lệnh chạy một IT (trong `backend/`): `./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`. Frontend (trong `frontend/`): `npx vitest run`, `npm run build`.

## Quyết định khi lập kế hoạch (senior, BA kiểm tra)

1. **Tua đồng hồ nhiều ngày chỉ kiểm tra một lần.** `JobRunner` chạy bù từng ngày; tua 34 ngày sẽ băm lại toàn bộ ảnh 34 lần mà kết quả giống hệt nhau. `AUDIT_CHECK` bỏ qua các ngày chạy bù, chỉ kiểm tra ở ngày nghiệp vụ hiện tại.
2. **"Dòng đầu tiên bị đứt" khi xóa hoặc chèn ở giữa** là dòng **liền sau** chỗ bị xóa/chèn: dòng đã xóa không còn để chỉ ra, và mối nối hỏng nằm ở dòng kế tiếp. Dòng giả có băm sai thì chỉ đúng dòng giả. Xóa phần đuôi thì báo `id` của dòng cuối đã từng kiểm tra đạt.
3. **Bốn loại lỗi**: `CONTENT` (nội dung), `LINK` (mối nối), `TAIL` (mất phần đuôi), `PHOTO` (ảnh). Chuỗi và ảnh cùng hỏng thì ghi loại lỗi của chuỗi, danh sách ảnh hỏng vẫn đầy đủ.
4. **Lần kiểm tra không đạt không dời mốc phần đuôi.** Mốc luôn là lần **đạt** gần nhất, nên bấm kiểm tra lại không làm lỗi tự biến mất.
5. **Tài khoản chỉ có `SUPER_ADMIN` không thấy mục cảnh báo trên Tổng quan**, vì hiện họ không xem được Tổng quan (API và web đều chặn). Họ vẫn thấy dải đỏ trên màn "Nhật ký kiểm toán". Tài khoản quản trị tạo sẵn có đủ vai trò nên không bị ảnh hưởng. Lát này không mở Tổng quan cho thêm vai trò.
6. **Giá trị "trước" khi sửa danh mục và giá phòng được đọc sau khi khóa dòng** (`FOR UPDATE` mục tài sản, `FOR NO KEY UPDATE` kỳ học), để hai người sửa cùng lúc vẫn ghi đúng giá trị trước. Lưu giá mà không đổi số nào thì không ghi nhật ký.
7. **Kịch bản sửa lén đổi cột `reason`** của dòng `REFUND_MARKED` đầu tiên. Cột này luôn trống ở hành động đó, nên lệnh khôi phục đặt lại `NULL` là đúng giá trị cũ và chạy lại nhiều lần vẫn đúng. Hai lệnh nằm trong hai file `.sql`; test chạy chính hai file này.
8. **Giao dịch có ghi nhật ký không được để lại thực thể JPA chưa flush**, vì JPA flush sau `beforeCommit`, tức là khóa dòng sau khóa nhật ký. Đã rà: mọi luồng đang ghi nhật ký chỉ ghi bằng `JdbcClient`. Ghi quy tắc này vào Javadoc của `AuditService`.

## Hành động mới

| Mã | Đối tượng | Trước → sau | Nơi ghi |
|---|---|---|---|
| `PHOTO_STORE` | `PHOTO`, id ảnh | → `{sha256}` | `FileStorage.store` |
| `TRANSACTION_REFUND_MARKED` | `TRANSACTION` | → `{amount, refundedOn, reference}` (`amount` là số vừa hoàn) | `PaymentService.markRefunded` |
| `TRANSACTION_MATCH` | `TRANSACTION` | `{result: UNMATCHED}` → `{invoiceId, result}` | `PaymentService.match` |
| `INSPECTION_ITEM_CREATE` / `_UPDATE` / `_DELETE` | `INSPECTION_ITEM` | `ItemView` trước → sau | `InspectionItemService` |
| `TERM_PRICE_UPDATE` | `TERM` | `{mã loại phòng: giá}` của các loại có giá đổi; chép giá thì lý do `Chép giá từ kỳ <tên>` | `TermPriceService.put`, `copy` |
| `STAFF_CHECKIN` | `BOOKING` | `{status: ASSIGNED}` → `{status: CHECKED_IN, inspectionId, photos}` | `StayService.checkIn` |
| `ROOM_TRANSFER` | `BOOKING` (đơn cũ) | `{bedSpaceId, status}` → `{bookingId, bedSpaceId, diff}`, lý do người dùng nhập | `StayService.transfer` |

Sinh viên tự nhận phòng đi qua `SelfStayService.checkIn`, không ghi `STAFF_CHECKIN`.

---

## Task 1: Chuỗi băm, trigger, ghi trước commit

**Files:**
- Create: `backend/src/main/resources/db/migration/V16__audit_hash_chain.sql`
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/audit/AuditService.java`
- Modify: `backend/src/test/java/vn/edu/fpt/campusstay/operations/OperationsTestBase.java` (dọn nhật ký)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditChainIT.java`

**Interfaces:**
- Produces (SQL): `audit_log_hash(p_id BIGINT, p_at TIMESTAMPTZ, p_actor BIGINT, p_roles TEXT, p_action TEXT, p_type TEXT, p_target TEXT, p_before JSONB, p_after JSONB, p_reason TEXT, p_prev TEXT) RETURNS TEXT`:

```sql
SELECT encode(sha256(convert_to(
    jsonb_build_array(p_id, (extract(epoch FROM p_at) * 1000000)::bigint, p_actor, p_roles, p_action, p_type, p_target,
                      p_before, p_after, p_reason)::text || p_prev, 'UTF8')), 'hex')
```

- Produces (bảng): `audit_checks(id BIGSERIAL PK, checked_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(), checked_by BIGINT, row_count BIGINT NOT NULL, last_id BIGINT, last_hash CHAR(64), photo_count BIGINT NOT NULL, old_photo_count BIGINT NOT NULL, passed BOOLEAN NOT NULL, broken_id BIGINT, error_kind VARCHAR(10) CHECK CONTENT|LINK|TAIL|PHOTO, bad_photos JSONB NOT NULL DEFAULT '[]')`.
- Produces (test): `OperationsTestBase.clearAudit()` (`protected`): `ALTER TABLE audit_log DISABLE TRIGGER USER`, `TRUNCATE audit_log, audit_checks RESTART IDENTITY`, `ENABLE TRIGGER USER`. Gọi trong cả `@BeforeEach` và `@AfterEach`, để test sửa lén không để lại chuỗi hỏng cho lớp chạy sau.

V16 theo thứ tự: thêm hai cột (còn cho NULL) → hàm băm → khối `DO` duyệt `ORDER BY id` tính băm dòng cũ, bắt đầu từ `repeat('0', 64)` → `NOT NULL`, `UNIQUE (hash)` → hàm trigger báo `Nhật ký kiểm toán chỉ được thêm, không được sửa hoặc xóa` → trigger `BEFORE UPDATE OR DELETE … FOR EACH ROW` và `BEFORE TRUNCATE … FOR EACH STATEMENT` → bảng `audit_checks`.

`AuditService`: một lớp con `Pending implements TransactionSynchronization` giữ danh sách dòng. `record` tìm `Pending` trong `TransactionSynchronizationManager.getSynchronizations()`, chưa có thì đăng ký; người làm, vai trò và JSON trước/sau được chụp ngay lúc gọi. `beforeCommit`: `pg_advisory_xact_lock(15000001)` bằng một câu riêng, rồi mỗi dòng một câu `INSERT … SELECT` lấy `nextval`, `clock_timestamp()` và `hash` của dòng có `id` lớn nhất.

- [ ] **Step 1: Viết `AuditChainIT`** (kế thừa `OperationsTestBase`):
  - `updateDeleteTruncateRejected`: ba lệnh trên `audit_log` có một dòng đều ném `DataAccessException` chứa "chỉ được thêm"; dòng còn nguyên.
  - `rowsLinked`: ba lần `record` ở hai giao dịch; dòng đầu `prev_hash` là 64 số 0, mỗi dòng sau có `prev_hash` bằng `hash` dòng trước, `hash` bằng `audit_log_hash(...)`, thứ tự đúng thứ tự gọi.
  - `actorCapturedAtCall`: đổi `SecurityContext` sau `record`, trước commit; dòng vẫn ghi người và vai trò lúc gọi. Sửa `Map` đã truyền sau khi gọi cũng không đổi nội dung ghi.
  - `rolledBackLeavesNothing`: hủy giao dịch, rồi ghi một dòng khác; chỉ có một dòng, `prev_hash` là 64 số 0.
  - `auditFailureRollsBackBusiness`: `record` với `action` dài 41 ký tự cùng một `UPDATE system_settings`; giao dịch ném lỗi và cấu hình không đổi.
  - `twentyWritersOneChain`: 20 luồng, mỗi luồng một giao dịch 2 dòng; đủ 40 dòng, không dòng nào có `prev_hash` trùng, chuỗi thẳng.
  - `auditThenRowLockDoesNotDeadlock`: A `record` → báo hiệu → chờ B giữ dòng X → `SELECT … FOR UPDATE` X. B khóa X → báo hiệu → `record` → commit. Cả hai xong trong 10 giây, không lỗi. X là một dòng `rooms`.
  - `upgradeFromV15KeepsRows`: schema riêng như `CatalogMigrationIT`, Flyway `target("15")`, chèn 3 dòng (có dòng `actor_id` và `before_state` NULL, có chữ tiếng Việt), migrate tiếp lên mới nhất; 3 dòng giữ nguyên nội dung và nối đúng chuỗi.
- [ ] **Step 2:** Chạy `AuditChainIT` → đỏ (chưa có cột `hash`).
- [ ] **Step 3:** Viết V16, `clearAudit`, và bản `AuditService` **lấy khóa rồi ghi ngay trong `record`**. Chạy lại: `auditThenRowLockDoesNotDeadlock` phải **đỏ với lỗi deadlock**. Ghi lại kết quả này cho báo cáo.
- [ ] **Step 4:** Đổi sang ghi ở `beforeCommit`. `AuditChainIT` xanh hết.
- [ ] **Step 5:** Chạy các lớp đọc `audit_log`: `AuditIT`, `RefundAccountIT`, và các IT trong `selfservice` → xanh.
- [ ] **Step 6:** Commit `feat(audit): chuỗi băm chống sửa, ghi trước commit để không khóa chết`.

## Task 2: Băm mọi ảnh và ghi `PHOTO_STORE`

**Files:**
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/operations/FileStorage.java`, `audit/AuditTarget.java`, `selfservice/CaptureService.java`, `frontend/src/components/DamageDrawer.tsx`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/operations/FileIT.java`, `selfservice/SelfServiceFlowIT.java`

**Interfaces:**
- `AuditTarget.photo(UUID id)` → loại `PHOTO`.
- `FileStorage.store(MultipartFile)` và `store(MultipartFile, Long captureTokenId)`, cả hai `@Transactional` (API tải ảnh của nhân viên hiện không có giao dịch, mà `record` bắt buộc có). Bỏ tham số `sha256`: `store` luôn tự tính.
- `FileStorage.sha256(byte[]): String` (tĩnh, hex thường); `CaptureService` dùng lại để so với mã app gửi.
- `FileStorage.storedSha256(UUID id): Optional<String>`, rỗng khi file không còn (Task 4 dùng).

- [ ] **Step 1: Viết test.** `FileIT.staffPhotoHashedAndAudited`: nhân viên tải ảnh → `uploaded_files.sha256` và `after_state->>'sha256'` của dòng `PHOTO_STORE` đều bằng SHA-256 tính trong test, `actor_id` là nhân viên. `FileIT.rejectedPhotoLeavesNoAudit`: file không phải ảnh → 422, không có dòng `PHOTO_STORE`. `SelfServiceFlowIT`: hai chỗ kiểm danh sách hành động thêm `WHERE action <> 'PHOTO_STORE'`, và thêm khẳng định mọi dòng `uploaded_files` có đúng một dòng `PHOTO_STORE` cùng mã băm. Câu quét mã cửa `4821`/`9930` cũng bỏ qua `PHOTO_STORE`, vì chuỗi hex có thể tình cờ chứa bốn số đó.
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. Nhãn trong `DamageDrawer` đổi từ `ảnh nhân viên (không băm)` thành `ảnh cũ (không băm)`.
- [ ] **Step 4:** `FileIT`, `CapturePhotoIT`, `DisputeIT`, `SelfServiceFlowIT` xanh.
- [ ] **Step 5:** Commit `feat(audit): băm mọi ảnh lúc tải lên và ghi vào nhật ký`.

## Task 3: Các điểm ghi về tiền, danh mục, quầy

**Files:**
- Modify: `audit/AuditTarget.java`, `payment/PaymentService.java`, `operations/InspectionItemService.java`, `inventory/TermPriceService.java`, `operations/StayService.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditPointsIT.java`

**Interfaces:** `AuditTarget.transaction(long)`, `inspectionItem(long)`, `term(long)` → `TRANSACTION`, `INSPECTION_ITEM`, `TERM`. Nội dung từng hành động theo bảng "Hành động mới".

- [ ] **Step 1: Viết `AuditPointsIT`**, mỗi test gọi API thật rồi kiểm đúng một dòng, đúng đối tượng, trước/sau, vai trò:
  - `matchAudited`, `transactionRefundAudited` (giao dịch thừa 200.000 → `amount` 200000).
  - `itemCreateUpdateDeleteAudited`: sửa giá `DESK` 600.000 → 700.000 cho `before.damagePrice` 600000, `after.damagePrice` 700000.
  - `itemUpdateRejectedLeavesNothing`: đổi sang mã đã dùng → 409, không có dòng nhật ký.
  - `priceChangeLogsOnlyChangedTypes`: gửi R4 3.000.000 (như cũ) và R2 4.500.000 → `before` `{"R2": 4200000}`, `after` `{"R2": 4500000}`.
  - `samePriceLogsNothing`; `copyPricesAudited` (lý do `Chép giá từ kỳ FALL2026`).
  - `staffCheckInAudited`; `selfCheckInNotStaffCheckIn`; `transferAudited` (lý do, `diff`, đơn mới).
- [ ] **Step 2:** Đỏ. **Step 3:** Cài (khóa trước khi đọc giá trị "trước", quyết định 6).
- [ ] **Step 4:** `AuditPointsIT` và các IT của `payment`, `inventory`, `operations` xanh.
- [ ] **Step 5:** Commit `feat(audit): ghi ghép giao dịch, hoàn tiền thừa, danh mục, giá phòng, quầy`.

## Task 4: Kiểm tra toàn vẹn và tác vụ ngày

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/audit/AuditCheckService.java`, `audit/AuditCheckJob.java`
- Modify: `frontend/src/components/DemoClockBar.tsx` (`JOB_LABEL.AUDIT_CHECK: 'Kiểm tra nhật ký'`)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditCheckIT.java`, `audit/AuditCheckPerfIT.java`

**Interfaces:**
- Consumes: `FileStorage.storedSha256`, `audit_log_hash`, `audit_checks`.
- Produces:
  - `record BadPhoto(String photoId, long auditId, String problem)`, `problem` là `MISSING` hoặc `CHANGED`.
  - `record CheckView(long id, Instant checkedAt, String checkedBy, long rowCount, Long lastId, String lastHash, long photoCount, long oldPhotoCount, boolean passed, Long brokenId, String errorKind, List<BadPhoto> badPhotos)`; `checkedBy` là email, `null` khi là tác vụ.
  - `AuditCheckService.run(): CheckView` (`@Transactional`, người bấm lấy từ `CurrentUser.id()`), `latest(): Optional<CheckView>`.
  - `AuditCheckJob implements DailyJob`, tên `AUDIT_CHECK`: ngày khác ngày nghiệp vụ hiện tại thì trả danh sách rỗng (quyết định 1); đạt thì rỗng; không đạt thì một dòng `Nhật ký kiểm toán không đạt: <loại lỗi>, dòng <id>`.

Nội dung và mối nối kiểm bằng **một** câu SQL (`lag(hash)` theo `id`), để câu này thấy một ảnh chụp nhất quán khi có người đang ghi. Dòng hỏng có `id` nhỏ nhất thắng; cùng dòng thì `CONTENT` trước `LINK`. Không đạt thì `log.error`.

- [ ] **Step 1: Viết `AuditCheckIT`.** Helper `tamper(String sql, Object... params)` tắt trigger, chạy, bật lại. Nền là 5 dòng thật:
  - `cleanPasses`, `emptyLogPasses`, `idGapPasses` (hủy một giao dịch ở giữa).
  - `editedRow`: sửa lần lượt từng cột nghiệp vụ của dòng 3 → `CONTENT`, `brokenId` dòng 3. Sửa rồi tính lại băm dòng 3 → `LINK` ở dòng 4.
  - `deletedMiddleRow`: xóa dòng 3 → `LINK` ở dòng 4.
  - `insertedRow`: chèn vào khoảng trống `id` dòng giả băm bừa → `CONTENT` ở dòng giả; dòng giả băm đúng → `LINK` ở dòng liền sau.
  - `deletedTail`: `run()` đạt, xóa 2 dòng cuối → `TAIL`, `brokenId` dòng 5. Ghi thêm dòng mới rồi chạy lại vẫn `TAIL`.
  - `rewrittenChain`: `run()` đạt, sửa dòng 3 rồi tính lại băm tới cuối → `TAIL`.
  - `failureStaysUntilRestored`: sửa, chạy hai lần đều không đạt, trả lại giá trị cũ → đạt.
  - `photoByteChanged`, `photoDeleted`, `photoAndUploadedFilesChanged` → `PHOTO`, đúng ảnh, `CHANGED`/`MISSING`/`CHANGED`.
  - `photoTargetNotUuid`: dòng `PHOTO_STORE` có `target_id` là `../x` → ảnh `MISSING`, không ném lỗi.
  - `oldPhotosCountedNotFailed`: một dòng `uploaded_files` không có `PHOTO_STORE` → đạt, `oldPhotoCount` 1.
  - `otherTimeZonePasses`: trong một giao dịch có `SET LOCAL TIME ZONE 'America/New_York'` → đạt.
  - `oddContentPasses`: trạng thái có dấu nháy, emoji, tiếng Việt, `1.0`, đối tượng lồng nhau → đạt.
  - `checkWhileWriting`: 10 luồng ghi trong khi `run()` chạy 20 lần → lần nào cũng đạt.
  - `jobRunsOncePerCatchUp`: tua 5 ngày → thêm đúng một dòng `audit_checks`. `jobReportsFailureButCompletes`: chuỗi hỏng → `job_runs` có ngày hôm nay, báo cáo có một dòng `AUDIT_CHECK`.
  - `businessRunsWhenBroken`: chuỗi hỏng, sinh viên vẫn bấm đồng ý quyết toán được.
- [ ] **Step 2: Viết `AuditCheckPerfIT.fiftyThousandRowsUnderFiveSeconds`**: dựng 50.000 dòng đúng chuỗi bằng một khối `DO`, `run()` đạt và dưới 5 giây.
- [ ] **Step 3:** Đỏ. **Step 4:** Cài. **Step 5:** Hai lớp trên, `JobsIT`, `DailyJobIT`, `DemoClockIT`, `DemoScriptIT` xanh.
- [ ] **Step 6:** Commit `feat(audit): kiểm tra toàn vẹn chuỗi, phần đuôi và ảnh, chạy mỗi ngày`.

## Task 5: API và mục cảnh báo trên Tổng quan

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/audit/AuditLogController.java`, `audit/AuditLogService.java`
- Modify: `dashboard/DashboardService.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditApiIT.java`

**Interfaces:**
- `@RequestMapping("/api/v1/admin/audit-log")`, cả lớp `@PreAuthorize("hasAnyRole('DORM_MANAGER', 'SUPER_ADMIN')")`:
  - `GET ""` → `PageResult<EntryView>`, mới nhất trước. Tham số đều tùy chọn: `id` (link tới đúng dòng), `action`, `targetType`, `targetId`, `actor` (chứa trong email hoặc MSSV, không phân biệt hoa thường), `from`, `to` (ngày Việt Nam, gồm cả hai đầu), `page` 0, `size` 50 (giới hạn 1–200 như `PaymentService.search`).
  - `GET /check` → `CheckView`, hoặc 204 khi chưa kiểm tra lần nào. `POST /check` → `CheckView`.
- `record EntryView(long id, Instant occurredAt, String actor, String actorRoles, String action, String targetType, String targetId, JsonNode before, JsonNode after, String reason)`; `actor` là MSSV, không có thì email, `null` khi là tác vụ.
- `TodoItem("AUDIT_BROKEN", "Nhật ký kiểm toán bị sửa", 1, "/audit-log")` đứng đầu danh sách, chỉ có khi lần kiểm tra gần nhất không đạt và người gọi là `DORM_MANAGER` hoặc `SUPER_ADMIN`.

- [ ] **Step 1: Viết `AuditApiIT`**: `permissions` (cả ba API: `DORM_MANAGER`, `SUPER_ADMIN` được; `DORM_STAFF`, `ACCOUNTANT`, `STUDENT` 403; không đăng nhập 401); `noWriteEndpoints` (`PUT`, `DELETE` → 405); `filters` (từng bộ lọc và kết hợp; `from`/`to` đúng biên 00:00 giờ Việt Nam; `id` ra đúng một dòng); `pagingClamped` (`page=-1`, `size=9999`); `actorNames` (nhân viên ra email, sinh viên ra MSSV, tác vụ `null`); `checkNow` (204 → `POST` → `GET` trả cùng kết quả, có email người bấm); `todoOnlyWhenBrokenAndAllowed` (quản lý có, nhân viên và kế toán không; khôi phục và kiểm tra lại thì mất); `viewingIsNotAudited`.
- [ ] **Step 2:** Đỏ. **Step 3:** Cài. **Step 4:** `AuditApiIT` và các `Dashboard*IT` xanh.
- [ ] **Step 5:** Commit `feat(audit): API xem nhật ký, kiểm tra ngay, cảnh báo trên Tổng quan`.

## Task 6: Màn "Nhật ký kiểm toán"

**Files:**
- Create: `frontend/src/pages/AuditLogPage.tsx`, `frontend/src/lib/auditLabels.ts`, `frontend/src/lib/auditLabels.test.ts`
- Modify: `frontend/src/api/types.ts`, `frontend/src/App.tsx` (`/audit-log`), `frontend/src/layouts/StaffLayout.tsx` (mục menu, `DORM_MANAGER` và `SUPER_ADMIN`)

**Interfaces:** `AUDIT_ACTION_LABELS`, `AUDIT_TARGET_LABELS`, `ROLE_LABELS`, `AUDIT_ERROR_LABELS: Record<string, string>`; `checkSummary(c: AuditCheck): string`. Mã không có nhãn thì hiện nguyên mã, không để trống.

- [ ] **Step 1: Viết `auditLabels.test.ts`**: đọc mọi file Java bằng `import.meta.glob(…, { query: '?raw', import: 'default', eager: true })`, lấy mọi chuỗi `"[A-Z_]+"` giữa `audit.record(` và `AuditTarget` (bắt cả dạng `a ? "X" : "Y"`), và mọi loại trong `AuditTarget.java`. Khẳng định danh sách có `STAFF_CHECKOUT_OVERSTAY`, `STAFF_CHECKOUT`, `PHOTO_STORE`, rồi mọi mã đều có nhãn. `checkSummary`: đạt → `Đạt: 120 dòng, 14 ảnh`; `CONTENT` dòng 57 → có `dòng 57` và `nội dung bị sửa`; ảnh hỏng → có số ảnh.
- [ ] **Step 2:** `npx vitest run` đỏ.
- [ ] **Step 3: Cài màn hình** theo đặc tả 6.2: dải kết quả (`Alert` xanh/đỏ, hoặc "Chưa kiểm tra lần nào"), nút "Kiểm tra toàn vẹn", số ảnh cũ chưa được phủ; bộ lọc; bảng, mở rộng dòng xem trước/sau; ghi chú "Giờ thật, không theo đồng hồ demo". Link tới dòng hỏng là `/audit-log?id=<id>`; lỗi `TAIL` không có link, chỉ ghi "dòng <id> đã mất hoặc bị đổi". Giờ hiển thị bằng `formatZoned(…, 'Asia/Ho_Chi_Minh')`.
- [ ] **Step 4:** `npx vitest run` xanh, `npm run build` không lỗi.
- [ ] **Step 5:** Chạy app với dữ liệu demo, xem bằng mắt: trạng thái đạt, sửa lén (dải đỏ, link đúng dòng, mục trên Tổng quan), khôi phục. Chụp màn hình. Không chạy được thì ghi rõ trong báo cáo.
- [ ] **Step 6:** Commit `feat(web): màn nhật ký kiểm toán và nút kiểm tra toàn vẹn`.

## Task 7: Kịch bản bảo vệ, tài liệu, kết thúc

**Files:**
- Create: `docs/demo/sua-len-nhat-ky.sql`, `docs/demo/khoi-phuc-nhat-ky.sql`
- Modify: `docs/demo/kich-ban-demo.md`, `docs/TRIEN-KHAI.md`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditDemoSqlIT.java`

Hai file `.sql` là một giao dịch: tắt trigger, `UPDATE audit_log SET reason = 'Nội dung bị sửa lén'` (file kia: `NULL`) `WHERE id = (SELECT min(id) FROM audit_log WHERE action = 'REFUND_MARKED')`, bật lại trigger.

- [ ] **Step 1: Viết `AuditDemoSqlIT`**: tạo một dòng `REFUND_MARKED` qua API, chạy file thứ nhất đọc từ `../docs/demo/` → kiểm tra báo `CONTENT` đúng dòng; chạy lần hai vẫn vậy; chạy file khôi phục → đạt, nội dung dòng y như ban đầu, `UPDATE` thường vẫn bị chặn (trigger đã bật lại).
- [ ] **Step 2:** Đỏ. **Step 3:** Viết hai file. **Step 4:** Xanh.
- [ ] **Step 5: Tài liệu.** `kich-ban-demo.md`: bước 12 sau bước 10 (lúc đó đã có dòng `REFUND_MARKED`), kèm lệnh `psql … < docs/demo/….sql` cho VPS và cho máy dev, cách xử lý khi quên khôi phục, và một dòng ở bảng câu hỏi phản biện. `TRIEN-KHAI.md`: V16; sao lưu trước khi cập nhật; sau deploy và sau mỗi lần phục hồi bấm "Kiểm tra toàn vẹn"; giới hạn ở đặc tả 3.3 và 5.4.
- [ ] **Step 6:** Commit `docs: kịch bản sửa lén nhật ký, hướng dẫn kiểm tra toàn vẹn`.
- [ ] **Step 7:** `./mvnw verify` hai lần: thường, và `-Dfailsafe.runOrder=reversealphabetical`. Frontend `npx vitest run`, `npm run build`. Tất cả xanh.
- [ ] **Step 8:** Review cả nhánh, sửa phát hiện quan trọng, chạy lại phần bị ảnh hưởng.
- [ ] **Step 9:** Push, mở một PR vào `main`. Không merge, không deploy, không đặt lại demo: hỏi BA từng việc.

---

## Review Focus

1. **Kiểm tra đúng lúc có người đang ghi** phải không báo động giả → `checkWhileWriting` (Task 4).
2. **Bấm kiểm tra lại sau khi phát hiện lỗi** không được làm lỗi biến mất khi chưa ai khôi phục → `failureStaysUntilRestored`, `deletedTail` (Task 4).
3. **Nội dung lạ trong lý do hoặc trạng thái** (emoji, dấu nháy, số `1.0`) không được làm chuỗi tự hỏng → `oddContentPasses` (Task 4).
4. **Dòng ảnh bị sửa thành đường dẫn lạ** phải báo hỏng, không đọc file ngoài thư mục ảnh và không trả lỗi 500 → `photoTargetNotUuid` (Task 4).
5. **Thao tác bị từ chối** (trùng mã, file không phải ảnh) không được để lại dòng nhật ký như thể đã xảy ra → `itemUpdateRejectedLeavesNothing` (Task 3), `rejectedPhotoLeavesNoAudit` (Task 2).
