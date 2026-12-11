# Lát 13 — Tự phục vụ: backend + web nhân viên: Kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên tự nhận phòng → ở → tự trả phòng → nhân viên kiểm tra → sinh viên đồng ý → quyết toán một lần, chạy trọn qua API; nhân viên có màn "Việc cần làm", mã cửa, kiểm tra biên bản trên web.

**Architecture:** Gói mới `selfservice` (mã cửa, mã chụp + ảnh, nhận/trả phòng của sinh viên, việc nhân viên, thông báo) và `audit` (bảng `audit_log`, chưa băm). Quyết toán dùng lại `StayService`: tách `settle` thành **tính** (`plan`, không ghi, có thể khóa dòng) và **ghi** (`apply`), thêm tham số ngày rời phòng. Một migration `V12__self_service.sql`, các task lần lượt thêm vào (Testcontainers luôn chạy trên database sạch).

**Tech Stack:** Spring Boot 3 / Java 21, PostgreSQL 16, Flyway, JdbcClient, Testcontainers, React + Ant Design.

**Spec:** [docs/superpowers/specs/2026-12-11-lat-13-tu-phuc-vu.md](../specs/2026-12-11-lat-13-tu-phuc-vu.md) (BA duyệt 2026-12-11, quyết định ở mục 9), thiết kế [2026-12-10-campusstay-v2-design.md](../specs/2026-12-10-campusstay-v2-design.md) §6.1–6.4, 6.9, 8, 11.

## Global Constraints

- Giờ nghiệp vụ qua `Clock` (BusinessClock): `check_in_date`, `check_out_date`, mọi hạn (24 giờ, 72 giờ, 5 phút, hạn việc). Nhật ký kiểm toán dùng giờ thật: cột `occurred_at DEFAULT clock_timestamp()`, Java không đọc giờ (giữ `RealTimeGuardTest` không đổi).
- Thứ tự khóa: đơn → hóa đơn → nhóm → suất. Mọi luồng mới khóa dòng `bookings` trước (`StayService.lock`), rồi mới khóa hóa đơn/cọc (trong `plan(lock=true)`), rồi `staff_tasks`, `rooms`.
- Tiền `NUMERIC(12,0)`, làm tròn xuống hàng nghìn (`MoneyPolicy`). Không thêm quy tắc tiền mới: mọi số tiền đến từ `StayService.plan`.
- Lỗi: `BusinessException` → `ApiError {code,message,details}`. Mã lỗi mới: `DOOR_CODE_HIDDEN` (403), `INVALID_DOOR_CODE` (422), `CAPTURE_TOKEN_INVALID` (422), `PHOTO_HASH_MISMATCH` (422), `BED_STILL_OCCUPIED` (409), `RECORD_ALREADY_SUBMITTED` (409), `NOTE_REQUIRED` (422), `PHOTO_REQUIRED` (422), `NOT_ENOUGH_OVERVIEW_PHOTOS` (422), `INVALID_STATE` (409, có sẵn).
- Tài liệu, thông báo, giao diện tiếng Việt; tên trong code tiếng Anh.
- Đơn của sinh viên khác → 404 (như `StudentStayController` v1), trừ mã cửa ở phòng không còn ở → 403 `DOOR_CODE_HIDDEN`.
- Commit bằng tài khoản git `tisou47`, không dòng attribution. Mỗi task một commit trở lên.
- Lệnh chạy một test IT (trong `backend/`): `./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`. Test đơn vị: `./mvnw -q test -Dtest=<Lớp>`.

## Quyết định khi lập kế hoạch (senior, BA kiểm tra)

1. **Biên bản xác nhận của nhân viên** lưu ở bảng mới `checkout_reviews` (một dòng mỗi đơn), không sửa biên bản sinh viên đã nộp (bằng chứng giữ nguyên, `inspection_records` vẫn `UNIQUE (booking_id, kind)`). Dòng này giữ danh sách mục cuối cùng, ảnh nhân viên thêm, số tiền hư hỏng sửa tay + lý do, **bảng kê đã gửi** (`statement` JSONB) và hạn sinh viên xác nhận.
2. **API trả phòng tức thì của v1 đổi nghĩa** (BA 9.3): `POST /admin/bookings/{id}/check-out` với đơn `CHECKED_IN` = nhân viên trả phòng hộ: lập biên bản `CHECK_OUT` (`STAFF`) + xác nhận trong một bước → `CHECKOUT_REVIEW`, chưa ghi bút toán nào. Đơn `ASSIGNED` của sinh viên bảo lưu/thôi học (buộc rời trước khi nhận phòng) **giữ quyết toán ngay** như v1: không có ai ở, không có biên bản để kiểm tra. Màn hình xem trước (`/check-out/preview`) giữ nguyên.
3. **Không có API nhân viên quyết toán thay sinh viên.** Chỉ có sinh viên đồng ý hoặc tác vụ hết hạn 72 giờ. Test v1 cần đơn đã quyết toán gọi helper `checkOutAndSettle` = nhân viên trả phòng hộ + sinh viên đồng ý (Task 10).
4. **`DOOR_CODE_KEY` luôn bắt buộc** (không có cờ bật/tắt tính năng, YAGNI): thiếu hoặc không đúng 32 byte base64 thì backend không khởi động, như `JWT_SECRET`. Test đặt một khóa cố định trong `IntegrationTest`. Xoay khóa = mọi mã cửa đã lưu không đọc được nữa, nhân viên nhập lại (ghi trong TRIEN-KHAI mục 5).
5. **Nhân viên không xem lại mã cửa** trên web (chỉ thấy "đã có mã, cập nhật lúc …, bởi …"). Người đổi mã là người vừa đổi trên khóa; bớt một chỗ lộ mã.
6. **Ảnh tự phục vụ**: `photo_paths` của biên bản vẫn chứa **mọi** ảnh (toàn cảnh + theo mục) để kiểm tra "chưa thuộc biên bản khác" và quyền xem ảnh của v1 dùng được nguyên; `item_photos` JSONB `{mã mục: [id ảnh]}` chỉ là cách gắn. Giới hạn 10 ảnh/biên bản của v1 giữ nguyên. Sinh viên xem được ảnh mình vừa tải dù chưa nộp biên bản (`uploaded_by` = chính mình).
7. **Hạn mã chụp theo giờ nghiệp vụ** (thiết kế §7: mọi hạn mới theo `BusinessClock`).
8. **Đơn ở kỳ sau cùng giường của chính sinh viên** cũng tính là "đơn khác đang chiếm giường" khi tự nhận phòng (đặc tả 5.1 nói "đơn khác"); sinh viên liên hệ nhân viên. Hiếm, không xử lý riêng.
9. **Nhật ký kiểm toán lát này ghi:** xem mã cửa, nhập/đổi mã cửa, nộp biên bản (sinh viên/nhân viên), tự chốt biên bản, nhân viên xác nhận kiểm tra, trả phòng hộ, quyết toán cọc (đồng ý hoặc hết hạn), kế toán đánh dấu đã chuyển, sửa cấu hình. Khiếu nại và sửa cách chia: lát 14.
10. **Hư hỏng đồ dùng chung ở lát 13 tính như v1** (người trả chịu cả giá mục). Chia đều là lát 14; `SelfServiceFlowIT` chỉ dùng mục `PERSONAL` để số tiền không đổi nghĩa ở lát 14.

## Rà soát các chỗ lọc theo trạng thái đơn (đặc tả 6.1)

`HOLD` = danh sách trạng thái giữ giường, hằng mới `BookingStatuses.HOLDING_BED_SQL = "'ASSIGNED', 'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'"` (gói `registration`, public). `STAYING_SQL = "'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'"`. "Có" = thêm hai trạng thái mới.

| # | Chỗ | Điều kiện hiện tại | Tính trạng thái mới? | Lý do |
|---|---|---|---|---|
| 1 | `V4` chỉ mục `ux_bookings_bed_term` | `IN ('ASSIGNED','CHECKED_IN')` | **Có** (tạo lại ở V12) | Hai đơn không được giữ cùng giường cùng kỳ |
| 2 | `V4` ràng buộc `bookings.status` | 6 giá trị | **Có** (thêm 2 giá trị) | |
| 3 | `AllocationLoader.TAKEN` (dòng 52), cũng là `AllocationService.BED_TAKEN` | `HOLD` cũ | **Có** | Giường chưa giải phóng: xếp phòng, xếp tay, đổi phòng đều không được lấy |
| 4 | `AllocationLoader` người đang ở để ghép thói quen (dòng 172) | `HOLD` cũ | **Không** | Người đã bấm trả phòng sắp rời đi; giường của họ đã bị chặn ở #3 |
| 5 | `AllocationService` đếm người ở phòng khi xếp tay (dòng 238) | `HOLD` cũ | **Có** | Họ vẫn đang trong phòng |
| 6 | `MyRoomService.PLACED` (dòng 39) | `HOLD` cũ | **Có** | Web sinh viên vẫn hiện phòng, kèm trạng thái mới |
| 7 | `MyRoomService` chọn kỳ mới nhất (dòng 52) | `HOLD` cũ | **Có** | Như #6 |
| 8 | `MyRoomService.roommates` (dòng 101) | `HOLD` cũ | **Không** | Bạn cùng phòng đã trả phòng không còn là bạn cùng phòng |
| 9 | `DashboardService` lấp đầy, đếm `checked_in` (dòng 87) | `= 'CHECKED_IN'` | **Có** (`IN STAYING`) | Đặc tả 6.1: lấp đầy tính cả trạng thái mới, gộp vào "Đang ở" |
| 10 | `DashboardService` lấp đầy, phép nối (dòng 94) | `HOLD` cũ | **Có** | |
| 11 | `DashboardService` công nợ, cờ "đang ở" (dòng 289) | `= 'CHECKED_IN'` | **Có** (`IN STAYING`) | Chưa quyết toán, cọc còn giữ |
| 12 | `InventoryUsage.roomOccupied` (dòng 45) | `HOLD` cũ | **Có** | Không cho đổi giới tính/loại phòng khi còn người chưa trả xong |
| 13 | `NoShowJob` (dòng 50, 63) | `= 'ASSIGNED'` | **Không** | Chỉ đơn chưa nhận phòng |
| 14 | `RolloverJob` đơn cũ (dòng 37) | `ob.status = 'CHECKED_IN'` | **Không** | Đã bấm trả phòng thì không chuyển kỳ tự động |
| 15 | `StayService.NOT_ROLLING_OVER` (dòng 56) | `ob.status = 'CHECKED_IN'` | **Không** | Giống #14 |
| 16 | `StayService.frontDesk` (dòng 109) | `CHECKED_IN` hoặc `ASSIGNED` kỳ mở | **Có** | Quầy vẫn tìm được để xem trạng thái |
| 17 | `StayService.upcomingNoShows` (dòng 129) | `= 'ASSIGNED'` | **Không** | |
| 18 | `StayService.settle` `requireStatus(CHECKED_IN)` (dòng 199) | | **Không** | Trả phòng hộ chỉ từ `CHECKED_IN`; đơn đang chờ kiểm tra đi qua màn việc |
| 19 | `StayService.leaveUnused` "còn đơn khác" (dòng 274) | `HOLD` cũ | **Có** | Đơn đang chờ quyết toán còn cần cọc |
| 20 | `StayService.forcedCheckouts` (dòng 309) | `HOLD` cũ | **Không** | Đã vào luồng trả phòng, hiện ở "Việc cần làm" |
| 21 | `StayService.continuing` (dòng 317) | `HOLD` cũ | **Có** | Đơn kỳ sau còn sống thì cọc chuyển sang kỳ sau |
| 22 | `StayService.transfer` `requireStatus` (dòng 477) | `ASSIGNED, CHECKED_IN` | **Không** | Không đổi phòng đơn đang trả |
| 23 | `StayService.transferTargets` đếm người (dòng 538) | `HOLD` cũ | **Có** | Như #5 |
| 24 | `QuotaService.ROWS` `booked` (dòng 34) | `HOLD` cũ | **Có** | Giường giữ thì suất giữ |
| 25 | `RegistrationService.renewalBedUsable` (dòng 418) | `HOLD` cũ | **Có** | Giường gia hạn chưa dùng được |
| 26 | `RegistrationService.renewalInfo` đơn kỳ trước (dòng 553) | `HOLD` cũ | **Không** | Đã trả phòng thì không được giữ giường cũ (như `CHECKED_OUT` ở v1) |
| 27 | `RegistrationService.renewalInfo` giường bị người khác giữ (dòng 570) | `HOLD` cũ | **Có** | |
| 28 | `UtilityLoader.stays` (dòng 48) | `IN ('CHECKED_IN','CHECKED_OUT','TRANSFERRED')` | **Có** | Số đêm tính tới `check_out_date` (đặc tả 6.1) |
| 29 | `R__demo_data.sql` dòng 172, 297 | `HOLD` cũ | **Có** | Cùng nghĩa với #1 |

Chỗ ghi trạng thái (`AllocationService` 154/220, `RegistrationService` 400, `RolloverJob` 43/47, `StayService` 154/242/498) không phải bộ lọc, không đổi. Frontend: `types.ts`, `OccupancyTab`, `FrontDeskPage`, `student/MyRoomPage` thêm nhãn "Chờ kiểm tra trả phòng" / "Chờ sinh viên xác nhận" (Task 13).

## Số tiền tính tay cho `SelfServiceFlowIT` (Task 11)

Dữ liệu nền `OperationsTestBase`: kỳ FALL 07/09/2026 → 31/12/2026 (`ACTIVE`), loại R4 giá 3.000.000, cọc 500.000 (`HELD`), `REFUND_PERCENT_LEAVE` = 50, giờ ghim 09/12/2026 10:00.

- Số ngày kỳ = 115 (23 + 31 + 30 + 31). Sinh viên nhận phòng 09/12, bấm trả phòng **11/12** → còn 20 ngày.
- Hoàn tiền phòng = 3.000.000 × 20 × 50% / 115 = 260.869,56 → **260.000**. (Nếu tính sai theo ngày quyết toán 12/12: 19 ngày → 247.000; test khẳng định 260.000.)
- Biên bản sinh viên: `WARDROBE_KEY` mất (100.000). Nhân viên thêm `DESK` hỏng (600.000), sửa tổng hư hỏng còn **300.000** kèm lý do. Mặc định hệ thống = 700.000.
- Bảng kê gửi lúc nhân viên xác nhận (11/12): cọc 500.000 − hư hỏng 300.000 = 200.000; nợ điện nước 0; **hoàn cọc 200.000**; hóa đơn bồi thường 0.
- Trong lúc chờ, hóa đơn `UTILITY` 80.000 phát hành. Quyết toán (sinh viên đồng ý 12/12): nợ điện nước **80.000**, **hoàn cọc 120.000**, hoàn tiền phòng 260.000; `checkout_settlements.note` chứa "Bảng kê thay đổi" và "80.000".

---

### Task 1: Trạng thái đơn mới giữ giường + rà 29 chỗ

**Files:**
- Create: `backend/src/main/resources/db/migration/V12__self_service.sql`
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/registration/BookingStatuses.java`
- Modify: các file ở bảng rà soát (#3–#29), `R__demo_data.sql`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/operations/CheckoutHoldsBedIT.java`

**Interfaces:**
- Produces: `BookingStatuses.HOLDING_BED_SQL`, `BookingStatuses.STAYING_SQL` (chuỗi SQL ở trên); trạng thái `CHECKOUT_PENDING`, `CHECKOUT_REVIEW` hợp lệ trong DB.

- [ ] **Step 1: Viết test đỏ `CheckoutHoldsBedIT`** (extends `OperationsTestBase`), mỗi test đặt một đơn `CHECKOUT_PENDING` (và lặp lại với `CHECKOUT_REVIEW` bằng `@ParameterizedTest`) bằng SQL trên giường B1 phòng R4:
  - `quotaCountsIt`: `QuotaService` hàng R4/MALE có `booked = 1`.
  - `allocationSkipsBed`: `GET /admin/bookings/{other}/transfer-targets` không có B1; `occupants` của phòng = 1.
  - `secondBookingSameBedRejected`: chèn đơn `ASSIGNED` cùng giường cùng kỳ → `DuplicateKeyException`.
  - `roomEditBlocked`: `InventoryUsage.roomOccupied(room)` = true.
  - `dashboardCountsStaying`: `GET /dashboard/occupancy?termId=fall` → `total.checkedIn = 1`, `vacant` giảm 1.
  - `renewalBedTaken`: đơn gia hạn kỳ SPRING của sinh viên khác trỏ B1 → `renewalBedUsable` false (gọi qua API đăng ký gia hạn như `RenewalIT`, kỳ SPRING có đơn `CHECKOUT_PENDING` trên B1).
  - `utilityNightsUntilCheckOut`: đơn `CHECKOUT_PENDING` có `check_in_date` 01/11, `check_out_date` 11/11 → `UtilityLoader.nightsByRoom(2026-11)` = 10.
  - `notRolledOver`: đơn FALL `CHECKOUT_PENDING` + đơn SPRING `ASSIGNED` cùng giường `previous_booking_id` → `RolloverJob.run(2027-01-04)` không đổi gì.
- [ ] **Step 2: Chạy** → FAIL (ràng buộc CHECK từ chối trạng thái mới).
- [ ] **Step 3: Migration V12 phần 1**: thay `bookings_status_check` bằng 8 giá trị; `DROP INDEX ux_bookings_bed_term` rồi tạo lại `WHERE status IN (HOLD mới)`; thêm cột `bookings.checkin_report_due_at TIMESTAMPTZ`, `bookings.review_due_at TIMESTAMPTZ`.
- [ ] **Step 4: Sửa từng chỗ ở bảng rà soát** đúng cột "Tính trạng thái mới?", dùng hằng `BookingStatuses` trong Java (nối chuỗi trong text block bằng `.formatted` hoặc `+`).
- [ ] **Step 5: Chạy** `CheckoutHoldsBedIT` → PASS; chạy cả `AllocationIT`, `RenewalIT`, `TransferIT`, `DashboardOccupancyIT`, `UtilityReadingIT`, `JobsIT` → PASS.
- [ ] **Step 6: Commit** `feat(selfservice): trạng thái CHECKOUT_PENDING/CHECKOUT_REVIEW giữ giường; rà 29 chỗ lọc trạng thái`

### Task 2: Danh mục tài sản mới (phạm vi, nhóm)

**Files:**
- Modify: `V12__self_service.sql`, `operations/InspectionItemService.java`, `operations/InspectionItemController.java`, `R__demo_data.sql`, `frontend/src/pages/InspectionItemsPage.tsx`, `frontend/src/api/types.ts`
- Modify (đổi mã cũ): `OperationsTestBase`, `CheckInIT`, `CheckOutIT`, `InspectionItemIT`, `SettlementMinorsIT`, `StudentViewIT`, `DemoScriptIT`, `frontend/src/lib/inspection.test.ts`
- Test: `InspectionItemIT`, `CatalogMigrationIT` (mới, trong `operations/`)

**Interfaces:**
- Produces: `InspectionItemService.ItemView` thêm `String scope` (`PERSONAL`|`SHARED`), `String category`; `InspectionService.Item` **không đổi** (biên bản cũ đọc được nguyên).

- [ ] **Step 1: Test đỏ**:
  - `CatalogMigrationIT.catalogMatchesSpec` (không truncate danh mục; đọc thẳng bảng sau Flyway): mục `active` = đúng 17 mã ở đặc tả 8.2, đúng `scope`, `category`, `damage_price` (bảng 8.2); `MATTRESS, CHAIR, FAN, KEY, LAMP` còn dòng, `active = false`; `BED/DESK/WARDROBE/AIR_CON` giữ id cũ.
  - `InspectionItemIT.updatesScopeAndCategory`: `PUT /admin/inspection-items/{id}` với `scope: "SHARED", category: "Nội thất"` → 200, đọc lại đúng; `scope: "X"` → 400/422 `VALIDATION_ERROR`; `category` rỗng → 422.
- [ ] **Step 2: Chạy** → FAIL.
- [ ] **Step 3: V12 phần 2**: `inspection_items` thêm `scope VARCHAR(10) NOT NULL DEFAULT 'PERSONAL' CHECK (scope IN ('PERSONAL','SHARED'))`, `category VARCHAR(50) NOT NULL DEFAULT 'Khác'`; tắt 5 mục cũ; `UPDATE` 4 mục giữ mã (tên "Bàn học" cho `DESK`, nhóm, phạm vi, `sort_order`); `INSERT` 13 mục mới theo bảng 8.2, `sort_order` theo thứ tự bảng (1–17). Mở rộng service/controller (`@Pattern("PERSONAL|SHARED")`, `@NotBlank @Size(max=50) category`).
- [ ] **Step 4: Đổi mã trong test và dữ liệu mẫu**: `OperationsTestBase` chèn 17 mục mới (cùng giá/phạm vi/nhóm như V12); `FAN` → `CURTAIN`, `MATTRESS` → `WARDROBE`, `KEY` → `WARDROBE_KEY`, `LAMP` → `CEILING_LIGHT`, cập nhật số tiền kỳ vọng tương ứng (ví dụ quạt 400.000 → rèm 500.000; đèn 150.000 → đèn trần 300.000). `R__demo_data.sql`: hỏng sẵn đổi từ `FAN` sang `DESK`. `DemoScriptIT` bước 10: `CEILING_LIGHT` mất, `damageAmount` 300.000 và hoàn cọc tính lại.
- [ ] **Step 5: Màn "Danh mục tài sản"**: thêm cột Phạm vi (Select Cá nhân/Dùng chung) và Nhóm (Input) vào bảng sửa.
- [ ] **Step 6: Chạy** toàn bộ test gói `operations` + `DemoScriptIT` + `npm test` (frontend) → PASS.
- [ ] **Step 7: Commit** `feat(inventory): danh mục tài sản theo phạm vi và nhóm (đặc tả 8.2); tắt mục v1`

### Task 3: Nhật ký kiểm toán (bản đầu)

**Files:**
- Create: `audit/AuditService.java`, `audit/AuditTarget.java`
- Modify: `V12__self_service.sql`, `settings/SettingsService.java` (hàm cập nhật), `operations/RefundService.markRefunded`
- Test: `audit/AuditIT.java`

**Interfaces:**
- Produces: `record AuditTarget(String type, String id)` với `static AuditTarget booking(long)`, `room(long)`, `refund(long)`, `setting(String key)`, `inspection(long)`; `void AuditService.record(String action, AuditTarget target, Object before, Object after, String reason)` — `@Transactional(propagation = MANDATORY)`, ghi người làm (`CurrentUser.id()`, null = hệ thống) và vai trò (các authority `ROLE_*` của người gọi, nối bằng dấu phẩy; null cho tác vụ).

- [ ] **Step 1: Test đỏ `AuditIT`**:
  - `settingChangeAudited`: quản lý `PUT /admin/settings` đổi `HOLD_HOURS` 24 → 12 → một dòng `action = 'SETTING_UPDATE'`, `target_type = 'SETTING'`, `target_id = 'HOLD_HOURS'`, `before_state->>'value' = '24'`, `after_state->>'value' = '12'`, `actor_id` = id người gọi, `actor_roles` chứa `DORM_MANAGER`.
  - `refundMarkAudited`: kế toán đánh dấu khoản hoàn → `REFUND_MARKED`.
  - `rolledBackWithBusiness`: lời gọi `record` trong giao dịch bị rollback → không còn dòng.
  - `occurredAtIsRealTime`: tua giờ nghiệp vụ +30 ngày, ghi một dòng → `occurred_at` cách giờ thật < 1 phút.
- [ ] **Step 2: Chạy** → FAIL.
- [ ] **Step 3: V12 phần 3**: bảng `audit_log (id BIGSERIAL PK, occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(), actor_id BIGINT, actor_roles VARCHAR(200), action VARCHAR(40) NOT NULL, target_type VARCHAR(20) NOT NULL, target_id VARCHAR(50) NOT NULL, before_state JSONB, after_state JSONB, reason TEXT)`, chỉ mục `(target_type, target_id)`. Chú thích SQL: `prev_hash`/`hash` + trigger là lát 15. Viết `AuditService` (JSON bằng `JsonMapper` có sẵn), gọi ở hai chỗ v1.
- [ ] **Step 4: Chạy** `AuditIT`, `SettingsIT`, `RefundIT` → PASS.
- [ ] **Step 5: Commit** `feat(audit): bảng audit_log và AuditService (chưa băm, lát 15)`

### Task 4: Thông báo trong app + email

**Files:**
- Create: `selfservice/NotificationService.java`, `selfservice/NotificationController.java`
- Modify: `V12__self_service.sql`
- Test: `selfservice/NotificationIT.java` (+ `selfservice/SelfServiceTestBase.java` extends `OperationsTestBase`; chuyển `OperationsTestBase` và các helper cần dùng sang `public`/`protected` nếu khác gói)

**Interfaces:**
- Produces: `void NotificationService.notify(long studentId, String title, String body)` — chèn dòng `notifications` (giờ nghiệp vụ) và gửi email tới `students.email`; lỗi gửi mail chỉ ghi log (như `StayMailer`). `record NotificationView(long id, String title, String body, boolean read, Instant createdAt)`.

- [ ] **Step 1: Test đỏ `NotificationIT`**: `notify` hai lần → `GET /api/v1/me/notifications` trả 2 mục mới nhất trước, `read = false`; `mailSender.send` được gọi với đúng địa chỉ; `POST /me/notifications/{id}/read` → 204, đọc lại `read = true`; id của sinh viên khác → 404; mail ném lỗi → `notify` vẫn thành công, dòng vẫn được chèn.
- [ ] **Step 2: Chạy** → FAIL.
- [ ] **Step 3: V12 phần 4**: `notifications (id BIGSERIAL PK, student_id BIGINT NOT NULL REFERENCES students, title VARCHAR(200) NOT NULL, body TEXT NOT NULL, read_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL)`, chỉ mục `(student_id, created_at DESC)`. Viết service + controller (`/api/v1/me/notifications`, tối đa 100 mục).
- [ ] **Step 4: Chạy** → PASS. **Step 5: Commit** `feat(selfservice): thông báo trong app kèm email`

### Task 5: Việc của nhân viên

**Files:**
- Create: `selfservice/StaffTaskService.java`, `selfservice/StaffTaskController.java`
- Modify: `V12__self_service.sql`
- Test: `selfservice/StaffTaskIT.java`

**Interfaces:**
- Produces:
  - `long StaffTaskService.openRoomCheck(long roomId, long bookingId)` — hạn = bây giờ + `CHECKOUT_TASK_HOURS`.
  - `void openDoorCode(long roomId, Long bookingId)` — không tạo nếu phòng đã có việc `DOOR_CODE` đang mở (chỉ mục duy nhất một phần); hạn = bây giờ + `CHECKOUT_TASK_HOURS`.
  - `void markInspected(long bookingId)` — đặt `inspected_at` cho việc `ROOM_CHECK` mở của đơn; đóng nếu đã đổi mã.
  - `void markDoorCodeChanged(long roomId)` — đóng mọi `DOOR_CODE` mở của phòng; đặt `door_code_changed_at` cho mọi `ROOM_CHECK` mở của phòng, đóng việc nào đã `inspected_at`.
  - `record TaskView(long id, String type, long roomId, String roomLabel, long buildingId, String buildingCode, Long bookingId, String studentCode, String fullName, Instant dueAt, boolean overdue, String status, Instant inspectedAt, Instant doorCodeChangedAt, Instant doneAt, Long doneBy)`; `List<TaskView> list(Long buildingId, String type, String status, Boolean overdue)`; `long overdueCount()`.
  - API: `GET /api/v1/admin/tasks?buildingId&type&status=OPEN&overdue` (mọi nhân viên đọc), `GET /api/v1/admin/tasks/{id}`.
  - Cấu hình mới trong `SettingKey` (nhóm `SELF_SERVICE`, mô tả tiếng Việt): `CHECKIN_REPORT_HOURS` 24 (1–168), `MIN_OVERVIEW_PHOTOS` 2 (0–10), `CAPTURE_TOKEN_MINUTES` 5 (1–60), `CHECKOUT_TASK_HOURS` 24 (1–168), `DISPUTE_HOURS` 72 (1–720).

- [ ] **Step 1: Test đỏ `StaffTaskIT`**: `openDoorCode` hai lần cùng phòng → 1 việc; `openRoomCheck` rồi `markInspected` → còn `OPEN`; thêm `markDoorCodeChanged` → `DONE`, `done_by` = người gọi; thứ tự ngược lại cũng `DONE`; tua giờ quá hạn → `overdue = true`, `overdueCount() = 1`; lọc `buildingId`/`type` đúng; sinh viên gọi `/admin/tasks` → 403; `GET /admin/settings` có 5 khóa mới đúng mặc định.
- [ ] **Step 2: Chạy** → FAIL.
- [ ] **Step 3: V12 phần 5**: `staff_tasks (id BIGSERIAL PK, type VARCHAR(20) NOT NULL CHECK (type IN ('ROOM_CHECK','DOOR_CODE')), room_id BIGINT NOT NULL REFERENCES rooms, booking_id BIGINT REFERENCES bookings, due_at TIMESTAMPTZ NOT NULL, status VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','DONE')), inspected_at TIMESTAMPTZ, door_code_changed_at TIMESTAMPTZ, done_at TIMESTAMPTZ, done_by BIGINT, created_at TIMESTAMPTZ NOT NULL)`; `CREATE UNIQUE INDEX ux_staff_tasks_door_code_open ON staff_tasks (room_id) WHERE type = 'DOOR_CODE' AND status = 'OPEN'`; chỉ mục `(status, due_at)`. Lát 14 sẽ thêm `OVERSTAY_CONTACT` vào CHECK.
- [ ] **Step 4: Chạy** → PASS. **Step 5: Commit** `feat(selfservice): việc của nhân viên và cấu hình tự phục vụ`

### Task 6: Mã cửa

**Files:**
- Create: `selfservice/DoorCodeCipher.java`, `selfservice/DoorCodeService.java`, `selfservice/DoorCodeController.java`
- Modify: `V12__self_service.sql`, `application.yml` (`app.door-code.key: ${DOOR_CODE_KEY:}`), `IntegrationTest` (thuộc tính `app.door-code.key=<32 byte base64 cố định>`), `docker-compose.prod.yml` (`DOOR_CODE_KEY: ${DOOR_CODE_KEY:?}`), `deploy/.env.example`, `docs/TRIEN-KHAI.md` (mục 1.5 và bảng xoay khóa mục 5), `README.md` nếu có hướng dẫn chạy dev đặt biến môi trường
- Test: `selfservice/DoorCodeCipherTest.java`, `selfservice/DoorCodeIT.java`

**Interfaces:**
- Produces:
  - `DoorCodeCipher(@Value("${app.door-code.key:}") String base64Key)` — ném `IllegalStateException("DOOR_CODE_KEY phải là 32 byte mã hóa base64")` khi thiếu/sai. `String encrypt(String code)` (AES/GCM/NoPadding, IV 12 byte ngẫu nhiên, thẻ 128 bit, kết quả `base64(iv ‖ ciphertext)`), `String decrypt(String stored)`.
  - `DoorCodeService.set(long roomId, String code)` — `code` khớp `^\d{4,8}$` (sai → 422 `INVALID_DOOR_CODE`); khóa dòng `rooms`; lưu `door_code_enc`, `door_code_updated_at` (giờ nghiệp vụ), `door_code_updated_by`; `AuditService.record("DOOR_CODE_SET", room, {hadCode}, {changed: true}, null)` — không bao giờ có mã; `StaffTaskService.markDoorCodeChanged(roomId)`; `notify` mọi sinh viên có đơn `CHECKED_IN` ở phòng ("Mã cửa phòng đã đổi", nội dung không chứa mã).
  - `record DoorCodeView(String code, String message)`; `DoorCodeView forStudent(long studentId)` — đơn `CHECKED_IN` của sinh viên (nếu nhiều, đơn có kỳ bắt đầu muộn nhất); không có → 403 `DOOR_CODE_HIDDEN` "Bạn không còn ở phòng nào nên không xem được mã cửa"; phòng chưa có mã → `{code: null, message: "Liên hệ nhân viên để nhận mã"}`; mỗi lần trả mã (kể cả null) ghi `DOOR_CODE_VIEW`.
  - `record DoorCodeStatus(boolean hasCode, Instant updatedAt, String updatedByName)`; `DoorCodeStatus status(long roomId)`.
  - API: `PUT /api/v1/admin/rooms/{id}/door-code` `{code}` (`DORM_STAFF`, `DORM_MANAGER`) → 204; `GET /api/v1/admin/rooms/{id}/door-code` → `DoorCodeStatus` (mọi nhân viên); `GET /api/v1/me/door-code`.

- [ ] **Step 1: Test đơn vị đỏ `DoorCodeCipherTest`**: mã hóa rồi giải mã ra đúng `"123456"`; hai lần mã hóa cùng mã cho chuỗi khác nhau; sửa một byte → giải mã ném lỗi; khóa rỗng, khóa 16 byte, khóa không phải base64 → `IllegalStateException`.
- [ ] **Step 2: Test đỏ `DoorCodeIT`**:
  - `staffSetsCode`: `PUT` `"4821"` → 204; cột `door_code_enc` khác `"4821"` và không chứa nó; dòng `audit_log` `DOOR_CODE_SET` mà `before_state`/`after_state`/`reason` đều không chứa `"4821"`; sinh viên `CHECKED_IN` ở phòng nhận 1 thông báo + 1 email; sinh viên `ASSIGNED` không nhận.
  - `invalidCode`: `"12a4"`, `"123"`, `"123456789"` → 422 `INVALID_DOOR_CODE`; `ACCOUNTANT` → 403.
  - `studentSeesCode`: sinh viên `CHECKED_IN` → `{code: "4821"}`, thêm một dòng `DOOR_CODE_VIEW`; phòng chưa có mã → `code` null + thông điệp.
  - `hiddenUnlessCheckedIn` (bắt buộc §11): với đơn `ASSIGNED`, `CHECKOUT_PENDING`, `CHECKOUT_REVIEW`, `CHECKED_OUT` → 403 `DOOR_CODE_HIDDEN`.
  - `otherRoomNeverShown` (bắt buộc §11): sinh viên ở phòng 101 xem mã chỉ ra mã phòng 101, không bao giờ mã phòng 102.
  - `changeClosesTasks`: có việc `DOOR_CODE` mở ở phòng → `PUT` mã → việc `DONE`.
- [ ] **Step 3: Chạy** → FAIL. **Step 4: V12 phần 6** (`rooms` thêm `door_code_enc TEXT`, `door_code_updated_at TIMESTAMPTZ`, `door_code_updated_by BIGINT`) và code.
- [ ] **Step 5: Chạy** hai test + `ApplicationStartsIT` → PASS. **Step 6: Commit** `feat(selfservice): mã cửa mã hóa AES-GCM, sinh viên chỉ xem khi đang ở`

### Task 7: Mã chụp và tải ảnh có băm

**Files:**
- Create: `selfservice/CaptureService.java`, `selfservice/CaptureController.java`
- Modify: `V12__self_service.sql`, `operations/FileStorage.java`
- Test: `selfservice/CapturePhotoIT.java`

**Interfaces:**
- Consumes: `StayService.lock`, quyền sở hữu đơn.
- Produces:
  - `record CaptureToken(String token, Instant expiresAt)`; `CaptureToken issue(long studentId, long bookingId, String recordKind)` — đơn của chính sinh viên (khác → 404); `CHECK_IN` chỉ khi đơn `CHECKED_IN` chưa có biên bản `CHECK_IN`; `CHECK_OUT` chỉ khi đơn `CHECKED_IN` (sai → 409 `INVALID_STATE`). Mã = 16 byte `SecureRandom`, hex 32 ký tự; hạn = bây giờ + `CAPTURE_TOKEN_MINUTES`.
  - `UUID upload(long studentId, MultipartFile file, String token, String sha256)` — khóa dòng token `FOR UPDATE`; token không có / của sinh viên khác / hết hạn / đã dùng → 422 `CAPTURE_TOKEN_INVALID`; SHA-256 của `file.getBytes()` (hex chữ thường) khác `sha256.toLowerCase()` → 422 `PHOTO_HASH_MISMATCH`; cả hai kiểm tra chạy **trước** khi ghi file. Rồi `FileStorage.store(file, sha256, tokenId)` và `UPDATE capture_tokens SET used_at` cùng giao dịch.
  - `FileStorage.store(MultipartFile, String sha256, Long captureTokenId)` (bản cũ `store(file)` gọi với null); `uploaded_files` thêm `sha256 CHAR(64)`, `captured_at TIMESTAMPTZ` (giờ server nhận), `capture_token_id BIGINT REFERENCES capture_tokens`. `FileStorage.load` cho sinh viên xem thêm ảnh có `uploaded_by` = tài khoản của chính họ.
  - `List<String> FileStorage.requireCapturedPhotos(List<UUID> ids, long bookingId, String recordKind)` — như `requirePhotos`, thêm: mỗi ảnh có `capture_token_id` của đúng đơn và đúng loại biên bản, sai → 422 `INVALID_PHOTO`.
  - API: `POST /api/v1/me/capture-tokens` `{bookingId, recordKind}` → 201; `POST /api/v1/me/photos` multipart `file`, `token`, `sha256` → 201 `{id}`.

- [ ] **Step 1: Test đỏ `CapturePhotoIT`** (bắt buộc §11 về băm ảnh):
  - `happyPath`: lấy mã, tải ảnh JPEG với băm đúng → 201; `uploaded_files.sha256` = băm, `captured_at` = giờ nghiệp vụ, `capture_tokens.used_at` có giá trị.
  - `wrongHash`: băm của byte khác → 422 `PHOTO_HASH_MISMATCH`; không thêm dòng `uploaded_files`, thư mục ảnh không thêm file, mã **chưa** bị đánh dấu dùng.
  - `expiredToken`: tua giờ 6 phút → 422 `CAPTURE_TOKEN_INVALID`.
  - `reusedToken`: tải ảnh thứ hai cùng mã → 422 `CAPTURE_TOKEN_INVALID`.
  - `otherStudentsToken`: sinh viên B dùng mã của A → 422 `CAPTURE_TOKEN_INVALID`.
  - `tokenRules`: đơn của người khác → 404; `CHECK_IN` cho đơn `ASSIGNED` → 409; `CHECK_OUT` cho đơn `CHECKOUT_PENDING` → 409.
  - `notAnImage`: băm đúng nhưng file không phải ảnh → 422 `INVALID_FILE`, mã không bị đánh dấu dùng.
- [ ] **Step 2: Chạy** → FAIL. **Step 3: V12 phần 7**: `capture_tokens (id BIGSERIAL PK, token CHAR(32) NOT NULL UNIQUE, student_id BIGINT NOT NULL REFERENCES students, booking_id BIGINT NOT NULL REFERENCES bookings, record_kind VARCHAR(10) NOT NULL CHECK (record_kind IN ('CHECK_IN','CHECK_OUT')), expires_at TIMESTAMPTZ NOT NULL, used_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL)` + cột `uploaded_files`. Code.
- [ ] **Step 4: Chạy** `CapturePhotoIT`, `FileIT` → PASS. **Step 5: Commit** `feat(selfservice): mã chụp dùng một lần và kiểm tra SHA-256 ảnh`

### Task 8: Tự nhận phòng, biên bản nhận phòng, tự chốt 24 giờ

**Files:**
- Create: `selfservice/SelfStayService.java`, `selfservice/SelfStayController.java`, `selfservice/CheckInReportJob.java`
- Modify: `V12__self_service.sql`, `operations/StayService.java` (tách `requireCheckInAllowed`), `operations/InspectionService.java`
- Test: `selfservice/SelfCheckInIT.java`

**Interfaces:**
- Consumes: `StayService.lock`, `CaptureService`/`FileStorage.requireCapturedPhotos`, `StaffTaskService.openDoorCode`, `AuditService`.
- Produces:
  - `StayService.requireCheckInAllowed(Locked b)` (package → `public` cùng `Locked`): đúng các kiểm tra v1 (`NO_SHOW`, `ASSIGNED`, `TERM_NOT_OPEN`, `TOO_EARLY`); `StayService.checkIn` v1 gọi lại nó.
  - `record StudentItemInput(@NotBlank String code, @NotNull Condition condition, @Size(max=500) String note, List<UUID> photoIds)`; `record StudentRecordInput(@NotNull List<@Valid StudentItemInput> items, List<UUID> overviewPhotoIds, @Size(max=1000) String note)`.
  - `InspectionService.insert(long bookingId, String kind, List<Item> items, RecordInput input, String submittedByRole, boolean autoAccepted, Map<String, List<UUID>> itemPhotos)` (bản cũ gọi với `"STAFF", false, Map.of()`); `RecordView` thêm `submittedByRole`, `autoAccepted`, `itemPhotos`.
  - `long InspectionService.insertStudentRecord(long bookingId, String kind, StudentRecordInput in)` — dùng `items(...)` của v1 (đủ mọi mục đang hoạt động = mọi `PERSONAL` + `SHARED`); mục `DAMAGED`/`MISSING` thiếu ghi chú → 422 `NOTE_REQUIRED`, thiếu ảnh → 422 `PHOTO_REQUIRED` (`details.code`); `overviewPhotoIds` < `MIN_OVERVIEW_PHOTOS` → 422 `NOT_ENOUGH_OVERVIEW_PHOTOS`; mọi ảnh (toàn cảnh + theo mục) qua `requireCapturedPhotos(.., bookingId, kind)`; đã có biên bản loại đó → 409 `RECORD_ALREADY_SUBMITTED`; ghi `INSPECTION_SUBMIT`.
  - `BookingView SelfStayService.checkIn(long studentId, long bookingId)`; `RecordView submitCheckIn(long studentId, long bookingId, StudentRecordInput)` (đơn phải `CHECKED_IN`).
  - API: `POST /api/v1/me/bookings/{id}/check-in` → 200 `BookingView`; `POST /api/v1/me/bookings/{id}/inspections` `{kind: "CHECK_IN", ...StudentRecordInput}` → 201 `RecordView`; `GET /api/v1/me/bookings/{id}/inspections` (đơn của mình, khác → 404).
  - `CheckInReportJob implements InstantJob` tên `CHECKIN_REPORT_AUTO`: mỗi đơn `CHECKED_IN` có `checkin_report_due_at <= now` và chưa có biên bản `CHECK_IN`, trong giao dịch riêng: khóa đơn, kiểm lại, chèn biên bản mọi mục `OK`, `submitted_by_role = 'AUTO'`, `auto_accepted = true`, ghi chú "Tự chốt sau " + `CHECKIN_REPORT_HOURS` + " giờ", ghi `INSPECTION_AUTO`.

- [ ] **Step 1: Test đỏ `SelfCheckInIT`**:
  - `checksIn`: đơn `ASSIGNED` kỳ FALL → 200, `CHECKED_IN`, `check_in_date` = 09/12/2026, `checkin_report_due_at` = giờ ghim + 24 giờ; phòng chưa có mã → 1 việc `DOOR_CODE`; sinh viên thứ hai cùng phòng nhận phòng → vẫn 1 việc.
  - `v1Rules`: kỳ `CLOSED` → 422 `TERM_NOT_OPEN`; trước `CHECKIN_EARLY_DAYS` → 422 `TOO_EARLY`; `NO_SHOW` → 409; đơn người khác → 404.
  - `bedStillOccupied`: đơn kỳ trước cùng giường `CHECKOUT_PENDING` → 409 `BED_STILL_OCCUPIED`, thông điệp chứa "Liên hệ nhân viên"; lặp với `CHECKED_IN`, `CHECKOUT_REVIEW`.
  - `submitsRecord`: 2 ảnh toàn cảnh + `CURTAIN` `DAMAGED` có ghi chú và 1 ảnh → 201; `submitted_by_role = 'STUDENT'`, `item_photos.CURTAIN` = id ảnh đó; nộp lần hai → 409 `RECORD_ALREADY_SUBMITTED`.
  - `recordRules`: mục hỏng không ghi chú → `NOTE_REQUIRED`; không ảnh → `PHOTO_REQUIRED`; 1 ảnh toàn cảnh → `NOT_ENOUGH_OVERVIEW_PHOTOS`; ảnh chụp bằng mã `CHECK_OUT` hoặc mã đơn khác → `INVALID_PHOTO`; ảnh tải qua API nhân viên (không mã chụp) → `INVALID_PHOTO`.
  - `autoAccept`: tua 24 giờ 1 phút, `jobRunner.tick` → biên bản `AUTO`, mọi mục `OK`, `auto_accepted`, ghi chú "Tự chốt sau 24 giờ", một dòng `INSPECTION_AUTO`; tick lần hai không thêm gì; đơn đã nộp trước hạn không bị tự chốt.
  - `staffCheckInIsStaff`: luồng nhân viên v1 → `submitted_by_role = 'STAFF'`.
  - `noOtherRecords` (bắt buộc §11): sinh viên A `GET /me/bookings/{đơn của B}/inspections` → 404; `GET /files/{ảnh của B}` → 404.
- [ ] **Step 2: Chạy** → FAIL. **Step 3: V12 phần 8**: `inspection_records` thêm `submitted_by_role VARCHAR(10) NOT NULL DEFAULT 'STAFF' CHECK (IN ('STUDENT','STAFF','AUTO'))`, `auto_accepted BOOLEAN NOT NULL DEFAULT FALSE`, `item_photos JSONB NOT NULL DEFAULT '{}'`. Code.
- [ ] **Step 4: Chạy** `SelfCheckInIT`, `CheckInIT`, `JobsIT` → PASS. **Step 5: Commit** `feat(selfservice): sinh viên tự nhận phòng, biên bản nhận phòng có ảnh, tự chốt 24 giờ`

### Task 9: Tách tính toán quyết toán khỏi phần ghi (refactor, không đổi số)

**Files:**
- Modify: `operations/StayService.java`
- Test: (không thêm) `CheckOutIT`, `UtilityCheckOutIT`, `SettlementMinorsIT`, `RoomDiffOffsetIT`, `RefundIT`, `DashboardMoneyIT`, `UtilityPreviewIT`, `JobsIT`, `DemoScriptIT` phải xanh trước và sau.

**Interfaces:**
- Produces (trong `StayService`, `public` để gói `selfservice` dùng):
  - `record CheckoutBasis(List<InspectionService.Item> items, BigDecimal damageOverride, String damageReason, String note)`.
  - `record SettlementPlan(Locked booking, LocalDate leaveDate, Settlement settlement, Deposit deposit, List<RoomDiffOffset> offsets, List<UtilityTake> utilityTakes, String note)` với `record RoomDiffOffset(long invoiceId, BigDecimal take, BigDecimal newAmount, String status, String note)`, `record UtilityTake(long invoiceId, BigDecimal take, BigDecimal newPaid, boolean full)`.
  - `SettlementPlan plan(Locked b, CheckoutBasis basis, LocalDate leaveDate, boolean lock)` — chỉ đọc (khóa hóa đơn/cọc khi `lock`); toàn bộ phép tính v1 (baseline, hư hỏng, lý do sửa tiền, hoàn tiền phòng theo `leaveDate`, bù trừ `ROOM_DIFF`, `continuing`, cọc trả nợ điện nước/chênh lệch, hoàn cọc, số hóa đơn `DAMAGE`).
  - `Settlement apply(SettlementPlan p, String finalStatus)` — mọi lệnh ghi v1 (bù trừ, trả nợ bằng cọc + giao dịch `DEPOSIT`, `refunds` `ROOM_FEE`/`DEPOSIT`, hóa đơn `DAMAGE`, `deposits` `SETTLED`, `checkout_settlements`, `UPDATE bookings SET status = finalStatus`); **không** chèn biên bản, **không** đổi `check_out_date`.
  - `leaveUnused` dùng cùng `plan`/`apply` cho phần bù trừ và trả nợ.

- [ ] **Step 1: Chạy** bộ test ở trên → ghi lại tất cả PASS (mốc).
- [ ] **Step 2: Tách** `settle(..)` thành `plan` + `apply`; `offsetRoomDiff`/`payUtility` thành phần tính (trả danh sách) + phần ghi (lặp danh sách). `checkOut` v1 tạm thời = `lock` → `plan(.., today, true)` → chèn biên bản → `UPDATE check_out_date` → `apply(.., "CHECKED_OUT")`; `previewCheckOut` = `plan(.., today, false).settlement()`.
- [ ] **Step 3: Chạy lại** cùng bộ test → PASS, không sửa test nào.
- [ ] **Step 4: Commit** `refactor(operations): tách tính quyết toán (plan) khỏi ghi (apply), ngày rời phòng là tham số`

### Task 10: Tự trả phòng → kiểm tra → đồng ý / hết hạn → quyết toán; trả phòng hộ; đổi phòng tạo việc

**Files:**
- Create: `selfservice/CheckoutReviewService.java`, `selfservice/CheckoutReviewController.java`, `selfservice/SettlementDueJob.java`
- Modify: `V12__self_service.sql`, `selfservice/SelfStayService.java`, `selfservice/SelfStayController.java`, `operations/StayService.java` (`checkOut`, `transfer`), `operations/StayController.java`, `OperationsTestBase` (helper `checkOutAndSettle`), các test v1 dùng `check-out` và cần đơn đã quyết toán (`CheckOutIT`, `UtilityCheckOutIT`, `SettlementMinorsIT`, `RoomDiffOffsetIT`, `RefundIT`, `DashboardMoneyIT`, `JobsIT`, `UtilityPreviewIT`, `DemoScriptIT`)
- Test: `selfservice/SelfCheckOutIT.java`, `selfservice/CheckoutReviewIT.java`

**Interfaces:**
- Consumes: `StayService.plan/apply/lock`, `InspectionService.insertStudentRecord`, `StaffTaskService`, `NotificationService`, `AuditService`.
- Produces:
  - Bảng `checkout_reviews (booking_id BIGINT PK REFERENCES bookings, items JSONB NOT NULL, photo_paths TEXT[] NOT NULL DEFAULT '{}', damage_amount NUMERIC(12,0), damage_reason TEXT, note TEXT, statement JSONB NOT NULL, reviewed_by BIGINT, reviewed_at TIMESTAMPTZ NOT NULL)`; hạn ở `bookings.review_due_at`.
  - `SelfStayService.checkOut(long studentId, long bookingId, StudentRecordInput record)` — đơn của mình (khác → 404), `CHECKED_IN` (khác → 409 `INVALID_STATE`); biên bản `CHECK_OUT` qua `insertStudentRecord`; `CHECKOUT_PENDING`, `check_out_date` = hôm nay; `openRoomCheck(room, booking)`; ghi `SELF_CHECKOUT`.
  - `record ReviewInput(@NotNull List<@Valid ItemInput> items, List<UUID> photoIds, @PositiveOrZero @Digits(integer=12, fraction=0) BigDecimal damageAmount, @Size(max=500) String damageReason, @Size(max=1000) String note)` — `items` là danh sách mục đầy đủ sau khi nhân viên sửa; mục nào khác biên bản sinh viên mà thành `DAMAGED`/`MISSING` thì phải có ảnh trong `photoIds` (ảnh nhân viên tải bằng `POST /admin/files` v1), thiếu → 422 `PHOTO_REQUIRED`.
  - `record ReviewDetail(BookingView booking, RecordView checkIn, RecordView checkOut, ReviewView review)`; `record ReviewView(List<Item> items, List<String> photoIds, BigDecimal damageAmount, String damageReason, Settlement statement, Instant dueAt, Instant reviewedAt)`.
  - `CheckoutReviewService.detail(long bookingId)`; `confirm(long bookingId, ReviewInput in)` — đơn `CHECKOUT_PENDING` (khác → 409); `plan(b, basis, check_out_date, false)`; chèn `checkout_reviews` với `statement` = `plan.settlement()`; `CHECKOUT_REVIEW`, `review_due_at` = bây giờ + `DISPUTE_HOURS`; `markInspected`; `notify` "Bảng kê trả phòng đã sẵn sàng" (số hoàn cọc, hạn); ghi `CHECKOUT_REVIEW_CONFIRM`.
  - `CheckoutReviewService.staffCheckOut(long bookingId, StayService.CheckOutInput in)` (BA 9.3) — đơn `CHECKED_IN`: chèn biên bản `CHECK_OUT` (`STAFF`), `check_out_date` = hôm nay, `checkout_reviews` (items = biên bản), `CHECKOUT_REVIEW` + hạn, `openDoorCode(room, booking)`, `notify`, ghi `STAFF_CHECKOUT`; trả `Settlement` dự kiến với `bookingStatus = "CHECKOUT_REVIEW"`. Đơn `ASSIGNED` (buộc rời) → `StayService.checkOut` như v1 (quyết toán ngay). `StayController` `POST /bookings/{id}/check-out` gọi hàm này.
  - `record StudentSettlement(String bookingStatus, Settlement statement, Instant dueAt, Settlement finalSettlement)`; `SelfStayService.settlement(long studentId, long bookingId)` (khác → 404; chưa có `checkout_reviews` → 409 `INVALID_STATE`).
  - `Settlement CheckoutReviewService.finalizeSettlement(long bookingId, String trigger)` (`trigger` = `STUDENT_ACCEPT` | `TIMEOUT`) — `lock` đơn, phải `CHECKOUT_REVIEW` (khác → 409 `INVALID_STATE`, lần hai cũng vậy); `plan(b, basis từ checkout_reviews, check_out_date, true)`; khác `statement` ở bất kỳ số nào (hư hỏng, nợ điện nước, hoàn tiền phòng, hoàn cọc, hóa đơn bồi thường) → nối vào `note` câu "Bảng kê thay đổi so với bản đã gửi: <tên khoản> <cũ> → <mới> (tính lại lúc quyết toán)" (số định dạng vi-VN, ví dụ "80.000"); `apply(.., "CHECKED_OUT")`; `notify` "Đã quyết toán trả phòng"; ghi `SETTLEMENT` (`after_state` = số quyết toán, `reason` = trigger).
  - API sinh viên: `POST /api/v1/me/bookings/{id}/check-out` (body `StudentRecordInput`) → 200 `BookingView`; `GET /me/bookings/{id}/settlement`; `POST /me/bookings/{id}/settlement/accept` → 200 `Settlement` (đơn của người khác → 404).
  - API nhân viên (`DORM_STAFF`, `DORM_MANAGER` ghi; mọi nhân viên đọc): `GET /api/v1/admin/bookings/{id}/checkout-review` → `ReviewDetail`; `POST /admin/bookings/{id}/checkout-review/preview` (body `ReviewInput`) → `Settlement`; `POST /admin/bookings/{id}/checkout-review` → `ReviewDetail`.
  - `SettlementDueJob implements InstantJob` tên `SETTLEMENT_AUTO`: đơn `CHECKOUT_REVIEW` có `review_due_at <= now` → `finalizeSettlement(id, "TIMEOUT")`, mỗi đơn một giao dịch.
  - `StayService.transfer`: đơn cũ `CHECKED_IN` → `StaffTaskService.openDoorCode(phòng cũ, đơn cũ)` (đặc tả 6.5).
  - `OperationsTestBase.checkOutAndSettle(long bookingId, String body)` → `ResultActions` của bước đồng ý (gọi `POST /admin/bookings/{id}/check-out` bằng `staff`, rồi `POST /me/bookings/{id}/settlement/accept` bằng `token(studentId)`).

- [ ] **Step 1: Test đỏ `SelfCheckOutIT`**:
  - `checkOut`: tua tới 11/12 → 200, `CHECKOUT_PENDING`, `check_out_date` = 11/12; 1 việc `ROOM_CHECK` hạn = +24 giờ; `GET /me/door-code` → 403 ngay sau đó.
  - `rules`: đơn `ASSIGNED` → 409; biên bản thiếu ảnh toàn cảnh → 422 và đơn vẫn `CHECKED_IN`; đơn người khác → 404.
  - `noSettlementBeforeReview` (bắt buộc §11): `POST .../settlement/accept` khi `CHECKOUT_PENDING` → 409; tua 100 giờ + tick → vẫn `CHECKOUT_PENDING`, không có `checkout_settlements`, `refunds`, cọc vẫn `HELD`.
- [ ] **Step 2: Test đỏ `CheckoutReviewIT`**:
  - `confirmProducesStatement`: nhân viên xác nhận → `CHECKOUT_REVIEW`, `review_due_at` = +72 giờ, `statement` đúng số; sinh viên nhận thông báo; chưa có bút toán (`refunds` rỗng, cọc `HELD`); `ROOM_CHECK` còn mở tới khi đổi mã cửa, rồi `DONE`.
  - `addedDamageNeedsPhoto`: thêm mục hỏng không ảnh → 422 `PHOTO_REQUIRED`; sửa tiền khác mặc định không lý do → 422 `DAMAGE_REASON_REQUIRED`.
  - `acceptOnce`: sinh viên đồng ý → 200, `CHECKED_OUT`; lần hai → 409; dòng `SETTLEMENT` trong `audit_log`.
  - `concurrentAccept`: job hết hạn và sinh viên đồng ý chạy song song (hai luồng, như `ConcurrencyIT.race`) → đúng một `checkout_settlements`, một khoản hoàn cọc.
  - `timeout`: tua 72 giờ + tick → `CHECKED_OUT`, `reason = 'TIMEOUT'`.
  - `staffCheckOut`: `POST /admin/bookings/{id}/check-out` với đơn `CHECKED_IN` → 200, `bookingStatus = "CHECKOUT_REVIEW"`, biên bản `STAFF`, 1 việc `DOOR_CODE`, chưa có bút toán; đơn `ASSIGNED` của sinh viên `DROPPED` → quyết toán ngay như v1.
  - `transferOpensDoorCodeTask`: đổi phòng đơn `CHECKED_IN` → 1 việc `DOOR_CODE` ở phòng cũ.
- [ ] **Step 3: Chạy** → FAIL. **Step 4: V12 phần 9** + code. **Step 5: Đổi test v1** sang `checkOutAndSettle` ở những chỗ kiểm tra bút toán; các chỗ chỉ kiểm tra số trong phản hồi giữ `check-out` (giờ là bảng kê dự kiến, cùng số).
- [ ] **Step 6: Chạy** hai test mới + toàn bộ test `operations`, `DemoScriptIT` → PASS. **Step 7: Commit** `feat(selfservice): tự trả phòng, nhân viên kiểm tra, quyết toán một lần sau khi sinh viên đồng ý hoặc hết hạn`

### Task 11: `SelfServiceFlowIT` — trọn vòng với số tiền tính tay

**Files:**
- Test: `selfservice/SelfServiceFlowIT.java`

- [ ] **Step 1: Viết test** theo đúng mục "Số tiền tính tay" ở trên, chỉ qua HTTP (trừ dữ liệu nền và hóa đơn điện nước 80.000 chèn bằng SQL):
  1. Nhân viên nhập mã cửa phòng 101 `"4821"`; sinh viên A (`ASSIGNED`, cọc `HELD`) và bạn B (`CHECKED_IN`) cùng phòng.
  2. A tự nhận phòng 09/12 → `GET /me/door-code` = `"4821"`. A lấy 2 mã chụp, tải 2 ảnh toàn cảnh, nộp biên bản nhận phòng mọi mục Tốt.
  3. Tua tới 11/12 10:00. A lấy 3 mã chụp `CHECK_OUT`, tải 2 ảnh toàn cảnh + 1 ảnh chìa khóa tủ, trả phòng với `WARDROBE_KEY` `MISSING` → `CHECKOUT_PENDING`; mã cửa → 403.
  4. Nhân viên mở `GET /admin/tasks` thấy `ROOM_CHECK`; tải ảnh bàn, xác nhận với `DESK` `DAMAGED`, `damageAmount` 300.000, lý do → `statement`: hư hỏng 300.000, hoàn tiền phòng 260.000, nợ điện nước 0, hoàn cọc 200.000, hóa đơn bồi thường 0.
  5. Nhân viên đổi mã cửa `"9930"` → B nhận thông báo, A không; việc `ROOM_CHECK` `DONE`.
  6. Chèn hóa đơn `UTILITY` 80.000 `UNPAID` cho A. Tua tới 12/12. A `GET .../settlement` thấy bảng kê 200.000; A đồng ý → `checkout_settlements`: cọc 500.000, hư hỏng 300.000, nợ điện nước 80.000, hoàn tiền phòng **260.000**, hoàn cọc **120.000**, không hóa đơn bồi thường; `note` chứa "Bảng kê thay đổi" và "80.000"; `refunds` = [`ROOM_FEE` 260.000, `DEPOSIT` 120.000]; hóa đơn điện nước `PAID`; cọc `SETTLED`; `check_out_date` vẫn 11/12; `GET /me/notifications` của A có "Bảng kê" và "Đã quyết toán".
  7. A đồng ý lần hai → 409. `audit_log` có theo thứ tự: `DOOR_CODE_SET`, `DOOR_CODE_VIEW`, `INSPECTION_SUBMIT` ×2, `SELF_CHECKOUT`, `CHECKOUT_REVIEW_CONFIRM`, `DOOR_CODE_SET`, `SETTLEMENT`; không dòng nào chứa `"4821"` hay `"9930"`.
- [ ] **Step 2: Chạy** → PASS (nếu đỏ, sửa code ở task gốc, không sửa số tính tay). **Step 3: Commit** `test(selfservice): SelfServiceFlowIT trọn vòng với số tiền tính tay`

### Task 12: Tổng quan — thẻ "Việc quá hạn"

**Files:**
- Modify: `dashboard/DashboardService.java` (`todo`)
- Test: `operations/DashboardTodoIT.java`

- [ ] **Step 1: Test đỏ**: một việc quá hạn + một việc còn hạn → mục `STAFF_TASKS_OVERDUE`, nhãn "Việc quá hạn", `count = 1`, `link = "/tasks?overdue=true"`.
- [ ] **Step 2: Chạy** → FAIL. **Step 3: Thêm** `TodoItem` dùng `StaffTaskService.overdueCount()`. **Step 4: Chạy** `DashboardTodoIT`, `DashboardPerfIT` → PASS. **Step 5: Commit** `feat(dashboard): thẻ việc quá hạn`

### Task 13: Web nhân viên

**Files:**
- Create: `frontend/src/pages/TasksPage.tsx`, `frontend/src/components/RoomCheckDrawer.tsx`, `frontend/src/components/DoorCodeModal.tsx`, `frontend/src/lib/tasks.ts` + `tasks.test.ts`
- Modify: `App.tsx` (route `/tasks`), `layouts/StaffLayout.tsx` (menu "Việc cần làm"), `api/types.ts`, `pages/RoomsPage.tsx` (nút "Mã cửa"), `components/StayModals.tsx` (`CheckOutModal`), `pages/OccupancyTab.tsx`, `pages/FrontDeskPage.tsx`, `pages/student/MyRoomPage.tsx` (nhãn trạng thái)

**Interfaces:**
- Consumes: API của Task 5, 6, 10.
- Produces: `bookingStatusLabel(status: string): string` trong `lib/tasks.ts` (dùng chung cho mọi bảng) — `CHECKOUT_PENDING` → "Chờ kiểm tra trả phòng", `CHECKOUT_REVIEW` → "Chờ sinh viên xác nhận", các trạng thái cũ giữ nhãn hiện có; `taskTypeLabel(type)` — `ROOM_CHECK` → "Kiểm tra phòng và đổi mã cửa", `DOOR_CODE` → "Nhập/đổi mã cửa".

- [ ] **Step 1: Test đỏ `tasks.test.ts`** cho hai hàm nhãn → `npm test` FAIL; viết hàm → PASS.
- [ ] **Step 1b: Trình nhập biên bản theo nhóm** (đặc tả 8.2, dùng ở `CheckInModal`, `CheckOutModal`, `RoomCheckDrawer`): mục xếp theo `category` (thứ tự `sort_order`), mỗi nhóm có nút "Tất cả Tốt"; thêm `groupItems(items)` vào `lib/inspection.ts` kèm test (nhóm giữ thứ tự xuất hiện đầu tiên).
- [ ] **Step 2: "Việc cần làm"** (`/tasks`): bảng việc `OPEN` (cột: loại, phòng, sinh viên, hạn, tiến độ "Đã kiểm tra / Đã đổi mã"), lọc tòa và loại, đọc `?overdue=true`; dòng quá hạn chữ đỏ (`Typography.Text type="danger"`) ; bấm dòng `ROOM_CHECK` mở `RoomCheckDrawer`, dòng `DOOR_CODE` mở `DoorCodeModal`.
- [ ] **Step 3: `RoomCheckDrawer`**: hai cột biên bản nhận phòng / trả phòng của sinh viên (mục, tình trạng, ghi chú, ảnh nhỏ theo mục và ảnh toàn cảnh qua `/files/{id}`); form xác nhận dùng lại trình nhập mục của `CheckOutModal` (điền sẵn từ biên bản trả phòng), tải ảnh qua `/admin/files`, sửa tiền + lý do, nút "Tính bảng kê" (preview) rồi "Xác nhận kiểm tra" (hiện `SettlementTable` và hạn 72 giờ); nút "Đổi mã cửa" mở `DoorCodeModal`. Đơn đã xác nhận: chỉ xem bảng kê.
- [ ] **Step 4: `DoorCodeModal`**: ô nhập 4–8 chữ số (`inputMode="numeric"`, kiểm tra `^\d{4,8}$`), hiện "Đã có mã, cập nhật lúc … bởi …" hoặc "Phòng chưa có mã"; lưu → thông báo "Đã đổi mã, đã báo cho sinh viên đang ở".
- [ ] **Step 5: `CheckOutModal`**: với đơn `CHECKED_IN`, nút xác nhận đổi thành "Lập biên bản và gửi bảng kê", sau khi lưu hiện "Sinh viên có 72 giờ để đồng ý; hệ thống quyết toán sau đó" (lấy giờ từ cấu hình `DISPUTE_HOURS`). Đơn `ASSIGNED` buộc rời giữ như cũ.
- [ ] **Step 6: Kiểm tra trên trình duyệt** (`preview_start` dev server + backend dev): đăng nhập nhân viên, đi một vòng `ROOM_CHECK` trên dữ liệu tạo bằng API, đổi mã ở màn Phòng, thẻ "Việc quá hạn" bấm mở đúng danh sách; `npm run build` và `npm run lint` sạch. Chụp màn hình làm bằng chứng.
- [ ] **Step 7: Commit** `feat(web): màn Việc cần làm, kiểm tra trả phòng, mã cửa`

### Task 14: Tài liệu, dữ liệu demo, chạy toàn bộ

**Files:**
- Modify: `deploy/.env.example` (`DOOR_CODE_KEY=` kèm chú thích `openssl rand -base64 32`, BA tự sinh trên VPS), `docs/TRIEN-KHAI.md` (1.5 thêm dòng sinh khóa; mục 5 thêm `DOOR_CODE_KEY`: "mọi mã cửa đã lưu không đọc được, nhân viên nhập lại"; mục 6 lỗi "DOOR_CODE_KEY phải là 32 byte…"), `R__demo_data.sql` (nếu cần: mã cửa không gieo sẵn vì cần khóa; ghi chú điều đó)

- [ ] **Step 1:** Cập nhật tài liệu như trên.
- [ ] **Step 2: Chạy toàn bộ** `./mvnw -q verify` (trong `backend/`) và `npm test && npm run build && npm run lint` (trong `frontend/`) → tất cả PASS; ghi số test.
- [ ] **Step 3: Commit** `docs(deploy): DOOR_CODE_KEY và vận hành lát 13`

### Task 15: Review, PR, triển khai VPS

- [ ] **Step 1:** Review cả nhánh (một reviewer mới), sửa mục Important.
- [ ] **Step 2:** Push, mở PR vào `main` (mô tả: tiêu chí mục 1 đặc tả kèm tên test làm bằng chứng, bảng rà soát, quyết định senior), chờ CI xanh.
- [ ] **Step 3: Hỏi BA trước khi đụng VPS.** Hướng dẫn BA: `ssh` vào VPS, `openssl rand -base64 32`, dán vào `/opt/campusstay/.env` dòng `DOOR_CODE_KEY=…` (không gửi khóa qua chat).
- [ ] **Step 4:** `deploy/backup.sh`; checkout nhánh PR; `docker compose -f docker-compose.prod.yml up -d --build`; xem log Flyway V12.
- [ ] **Step 5:** Dữ liệu mẫu đổi (danh mục tài sản) → **hỏi BA** rồi mới `deploy/demo-reset.sh`; đặt lại `BANK_BIN`/`BANK_ACCOUNT_NO`/`BANK_ACCOUNT_NAME` như ghi chú lát 10–11.
- [ ] **Step 6:** Kiểm tra `https://campusstay.bid`: 200; đăng nhập nhân viên; màn "Việc cần làm" mở được; đổi mã một phòng → 204. Ghi ghi chú bàn giao vào thư mục ghi chú chung.

## Review Focus

1. **Hai người cùng quyết toán một đơn** (sinh viên bấm đồng ý đúng lúc tác vụ hết hạn chạy): phải ra đúng một quyết toán. Test `CheckoutReviewIT.concurrentAccept` (Task 10).
2. **Ảnh bị từ chối vẫn ghi file hoặc vẫn đốt mã chụp**: băm sai hay không phải ảnh thì không có file, không có dòng, mã còn dùng được để chụp lại. Test `CapturePhotoIT.wrongHash`, `notAnImage` (Task 7).
3. **Mã cửa lọt ra ngoài**: nhật ký, thông báo, email, log lỗi không bao giờ chứa mã. Test `DoorCodeIT.staffSetsCode` và bước 7 của `SelfServiceFlowIT`.
4. **Ngày rời phòng trôi theo ngày quyết toán**: hoàn tiền phòng và số đêm điện nước phải theo `check_out_date`, không theo ngày đồng ý. Test `SelfServiceFlowIT` (260.000, không phải 247.000) và `CheckoutHoldsBedIT.utilityNightsUntilCheckOut`.
5. **Đơn đang trả phòng vẫn bị coi là giường trống ở một chỗ bị sót**: test `CheckoutHoldsBedIT` cho quota, xếp phòng, đổi phòng, gia hạn, chỉ mục duy nhất, tổng quan.
