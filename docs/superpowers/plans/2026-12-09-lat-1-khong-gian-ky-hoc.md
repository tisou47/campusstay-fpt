# Lát 1 — Không gian, Kỳ học & Cấu hình: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý tự dựng toàn bộ KTX trên giao diện (tòa → loại phòng → phòng/hàng loạt → sơ đồ → kỳ → giá theo kỳ → cấu hình), mọi quy tắc toàn vẹn có test.

**Architecture:** Module `inventory` (tòa, loại phòng, phòng, giường, kỳ, giá theo kỳ) và module `settings`, dưới `vn.edu.fpt.campusstay`. Entity JPA lưu khóa ngoại dạng `Long` (không quan hệ JPA). Bảng giá theo kỳ và bảng cấu hình dùng `JdbcClient` (upsert `ON CONFLICT`), không entity. API dưới `/api/v1/admin`, đọc cho mọi nhân viên (luật URL), ghi chặn bằng `@PreAuthorize` trên từng method.

**Tech Stack:** như lát 0 (Spring Boot 4.2, Java 21, Flyway, PostgreSQL 16, Testcontainers; React 19 + AntD 6 + TanStack Query + React Router; dayjs có sẵn qua antd).

**Spec:** `docs/superpowers/specs/2026-12-09-lat-1-khong-gian-ky-hoc.md` (đọc cùng thiết kế tổng thể mục 6–8).

## Global Constraints

- Tiền tố API `/api/v1/admin`. Lỗi luôn là `ApiError {code, message, details}`; nghiệp vụ → 409/422; dữ liệu sai dạng (Bean Validation) → 400 `VALIDATION_ERROR` như lát 0; id không tồn tại → 404 `NOT_FOUND`.
- "Nhân viên" = `DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN`. `SUPER_ADMIN` không tự có quyền sửa nghiệp vụ.
- Mã: `^[A-Z0-9_-]{1,30}$`, duy nhất, sửa được.
- Tiền `NUMERIC(12,0)` / `BigDecimal`, ≥ 0. Định mức `NUMERIC(8,2)` ≥ 0.
- Mọi bảng mới có `created_at`, `updated_at` (`TIMESTAMPTZ`, giờ thật như audit, không phải giờ nghiệp vụ); bảng danh mục có `updated_by BIGINT` (id người dùng từ `sub` của JWT).
- Kiểm tra "đang được dùng" của giường đi qua **một** chỗ (`InventoryUsage.referencedBedIds`) để lát 3 chỉ thêm điều kiện booking.
- Không hard-code số liệu KTX ngoài seed `db/demo` (profile `demo`) và mặc định của `SettingKey`.
- Text giao diện, thông báo lỗi: tiếng Việt. Định danh code: tiếng Anh.

## Review Focus

1. Token `STUDENT` gọi `/api/v1/admin/**` (kể cả GET) → 403 `FORBIDDEN`. → test Task 7.
2. Tạo hàng loạt `from > to` hoặc > 200 phòng → 422 `INVALID_RANGE`, không phòng nào được tạo. → test Task 2.
3. Cấu hình gửi giá trị không phải số (`"abc"`) hoặc số lẻ cho khóa tiền/số nguyên → 422 `INVALID_SETTINGS`, không 400/500. → test Task 5.
4. Sửa giá / chép giá vào kỳ `CLOSED` → 409 `TERM_NOT_EDITABLE`; chép từ chính nó → 422. → test Task 4.
5. Đổi phòng sang loại khác **cùng sức chứa** → giữ nguyên giường và trạng thái giường (không xóa/tạo lại). → test Task 2.

---

### Task 1: Nền chung — migration, chi tiết lỗi, phân trang, người dùng hiện tại, helper test

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__inventory_terms_settings.sql`
- Modify: `common/BusinessException.java`, `common/GlobalExceptionHandler.java`
- Create: `common/PageResult.java`, `auth/CurrentUser.java`
- Modify: `auth/SecurityConfig.java` (luật `/api/v1/admin/**`)
- Modify test: `IntegrationTest.java`

**Interfaces — Produces:**
- Bảng (tất cả có `created_at, updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`):
  - `buildings(id BIGSERIAL PK, code VARCHAR(30) UNIQUE NOT NULL, name VARCHAR(100) NOT NULL, note TEXT, active BOOL NOT NULL DEFAULT TRUE, updated_by BIGINT)`
  - `room_types(id, code UNIQUE, name, capacity INT CHECK 1..20, has_air_conditioner BOOL, description TEXT, elec_quota_kwh_per_bed_month NUMERIC(8,2) ≥0, water_quota_m3_per_bed_month NUMERIC(8,2) ≥0, active, updated_by)`
  - `rooms(id, building_id FK, room_type_id FK, floor INT CHECK 0..50, room_number VARCHAR(20), gender VARCHAR(10) CHECK MALE|FEMALE, status VARCHAR(10) CHECK ACTIVE|INACTIVE, note, updated_by, UNIQUE(building_id, room_number))`
  - `bed_spaces(id, room_id FK ON DELETE CASCADE, label VARCHAR(10), status CHECK ACTIVE|MAINTENANCE|STAFF_ONLY, note, updated_by, UNIQUE(room_id, label))`
  - `academic_terms(id, season CHECK SPRING|SUMMER|FALL, year INT CHECK 2020..2100, code VARCHAR(20) UNIQUE, name VARCHAR(50), start_date DATE, end_date DATE, renewal_open_at/renewal_close_at/registration_open_at/registration_close_at TIMESTAMPTZ NULL, status CHECK DRAFT|OPEN|ACTIVE|CLOSED, updated_by, UNIQUE(season, year))`
  - `term_room_prices(term_id FK ON DELETE CASCADE, room_type_id FK, price NUMERIC(12,0) CHECK ≥0, updated_by, PK(term_id, room_type_id))`
  - `system_settings(key VARCHAR(50) PK, value TEXT NOT NULL, value_type VARCHAR(10), description TEXT, updated_at, updated_by)`
- `BusinessException(HttpStatus, String code, String message, Map<String,Object> details)` (constructor cũ giữ nguyên, details = null); handler trả `details`.
- `record PageResult<T>(List<T> items, long total, int page, int size)` + `static <T> PageResult<T> of(Page<T>)`.
- `CurrentUser.id(): Long` — `sub` của JWT trong `SecurityContextHolder`, `null` nếu không có.
- Security: `/api/v1/admin/**` → `hasAnyRole("DORM_STAFF","DORM_MANAGER","ACCOUNTANT","SUPER_ADMIN")`.
- Test: `IntegrationTest.bearer(Role... roles): String` — tạo user email ngẫu nhiên, trả `"Bearer <token>"`.

- [ ] **Step 1:** Viết migration + các lớp trên; `./mvnw verify` → toàn bộ test lát 0 vẫn PASS (Hibernate validate chưa có entity mới).
- [ ] **Step 2: Commit** `feat(common): migration lát 1, chi tiết lỗi, phân trang, người dùng hiện tại`

### Task 2: Kho phòng — tòa, loại phòng, phòng, giường, tạo hàng loạt, sơ đồ

**Files:**
- Create (package `inventory`): `Building`, `BuildingRepository`, `BuildingService`, `BuildingController`; `RoomType`, `RoomTypeRepository`, `RoomTypeService`, `RoomTypeController`; `Room`, `RoomRepository`, `BedSpace`, `BedSpaceRepository`, `RoomService`, `RoomController`; `Gender`, `RoomStatus`, `BedStatus`; `InventoryUsage`
- Test: `inventory/InventoryTestBase.java` (truncate các bảng lát 1 + helper tạo qua API, trả id), `inventory/CatalogIT.java`, `inventory/RoomIT.java`

**Interfaces — Produces:**
- `GET/POST /buildings`, `GET/PUT/DELETE /buildings/{id}`; body `{code, name, note, active}`. Trùng mã → 409 `DUPLICATE_CODE`. Xóa khi còn phòng → 409 `IN_USE` ("…hãy chuyển sang vô hiệu hóa").
- `GET/POST /room-types`, `GET/PUT/DELETE /room-types/{id}`; body `{code, name, capacity, hasAirConditioner, description, elecQuotaKwhPerBedMonth, waterQuotaM3PerBedMonth, active}`; view thêm `roomCount`. Đổi `capacity` khi `roomCount > 0` → 409 `CAPACITY_LOCKED`. Xóa khi còn phòng hoặc giá → 409 `IN_USE`.
- `GET /rooms?buildingId&floor&roomTypeId&gender&status&page=0&size=50` → `PageResult<RoomView>`; `RoomView(id, buildingId, buildingCode, roomTypeId, roomTypeCode, roomTypeName, floor, roomNumber, displayName, gender, status, note, beds: List<BedView>)`; `displayName = buildingCode + "-" + roomNumber`. `BedView(id, label, status, note)`.
- `POST /rooms` `{buildingId, roomTypeId, floor, roomNumber, gender, status?, note}` → tạo giường `B1..Bn`. Trùng số → 409 `DUPLICATE_ROOM_NUMBER`, `details.roomNumbers`.
- `POST /rooms/bulk` `{buildingId, floor, from, to, roomTypeId, gender, prefix?}` → `{created: n}`; số phòng = `(prefix ?? "") + i`. `from > to` hoặc `to - from + 1 > 200` → 422 `INVALID_RANGE`. Trùng bất kỳ → 409 `DUPLICATE_ROOM_NUMBER` liệt kê, không tạo gì (một transaction, kiểm tra trước khi insert).
- `PUT /rooms/{id}` (cùng body như POST trừ buildingId không đổi được): đổi loại → thêm `B(n+1)..` hoặc xóa nhãn số lớn nhất; giường bị tham chiếu → 409 `BED_IN_USE`. Cùng sức chứa → không đụng giường.
- `DELETE /rooms/{id}`: giường bị tham chiếu → 409 `IN_USE`.
- `PATCH /beds/{id}` `{status, note}`.
- `GET /buildings/{id}/floor-plan` → `FloorPlan(buildingId, buildingCode, totalBeds, activeBeds, maintenanceBeds, staffOnlyBeds, floors: List<Floor(floor, rooms: List<RoomView>)>)`, tầng tăng dần, phòng theo số.
- `InventoryUsage.referencedBedIds(Collection<Long> bedIds): Set<Long>` — hiện trả rỗng; lát 3 thêm `EXISTS bookings`.
- Ghi: `@PreAuthorize("hasRole('DORM_MANAGER')")`.

- [ ] **Step 1: Viết test fail** — `RoomIT`:
  - `createRoom_generatesBedsB1toBn` (spec #1): loại capacity 4 → GET phòng có nhãn `B1,B2,B3,B4`, đều `ACTIVE`.
  - `changeRoomType_growsAndShrinksBeds` (spec #2): 4 → 6 giường nhãn `B1..B6`; 6 → 2 còn `B1,B2`.
  - `changeRoomType_sameCapacity_keepsBedsAndStatuses` (RF5): đặt B2 `MAINTENANCE`, đổi sang loại khác capacity 4 → id và trạng thái giường giữ nguyên.
  - `bulkCreate_withOneDuplicate_createsNothing` (spec #3): có sẵn `105`; bulk 101→110 → 409 `DUPLICATE_ROOM_NUMBER`, `details.roomNumbers == ["105"]`, tổng phòng vẫn 1.
  - `bulkCreate_invalidRange_returns422` (RF2): `from=110,to=101` và `from=1,to=201` → 422 `INVALID_RANGE`, tổng phòng 0.
  - `floorPlan_groupsByFloorWithBedCounts`: 2 tầng, 1 giường `STAFF_ONLY` → `floors.length==2`, `staffOnlyBeds==1`, `totalBeds` đúng.
- `CatalogIT`:
  - `editCapacity_whenRoomsExist_returns409CapacityLocked` (spec #4); sửa tên/định mức vẫn 200.
  - `deleteBuildingOrRoomType_inUse_returns409InUse` (spec #5); xóa khi trống → 204.
  - `duplicateBuildingCode_returns409`.
- [ ] **Step 2:** `./mvnw verify -Dit.test='RoomIT,CatalogIT'` → FAIL (404).
- [ ] **Step 3:** Cài các lớp theo Interfaces.
- [ ] **Step 4:** Chạy lại → PASS.
- [ ] **Step 5: Commit** `feat(inventory): tòa, loại phòng, phòng, giường, tạo hàng loạt, sơ đồ`

### Task 3: Kỳ học — thứ tự, ràng buộc ngày, trạng thái

**Files:**
- Create (package `inventory`): `Season`, `TermStatus`, `AcademicTerm`, `AcademicTermRepository`, `TermOrder`, `TermService`, `TermController`
- Test: `inventory/TermOrderTest.java` (unit), `inventory/TermIT.java`

**Interfaces — Produces:**
- `enum Season { SPRING, SUMMER, FALL }` (thứ tự khai báo = thứ tự trong năm); `displayName(year)` → `"Fall2026"`; `code(year)` → `"FALL_2026"`.
- `TermOrder.previous(Season, int year): TermOrder.Key` với `record Key(Season season, int year)`: SPRING y → FALL y−1, SUMMER y → SPRING y, FALL y → SUMMER y.
- `TermService.previousTerm(long termId): Optional<TermView>` — tìm kỳ đúng `TermOrder.previous`, không lấy kỳ cũ hơn nếu kỳ liền trước chưa tạo.
- `GET /terms` sắp `(year, season)`; `POST /terms` `{season, year, name?, startDate, endDate, renewalOpenAt?, renewalCloseAt?, registrationOpenAt?, registrationCloseAt?}`; `PUT /terms/{id}` (không đổi season/year, chỉ khi DRAFT|OPEN, khác → 409 `TERM_NOT_EDITABLE`); `DELETE` chỉ DRAFT → 409 `TERM_NOT_DELETABLE`.
- Lỗi: trùng `(season, year)` → 409 `TERM_EXISTS`; ngày sai → 422 `INVALID_DATES`; chồng `[start,end]` (bao gồm hai đầu) với kỳ khác → 409 `TERM_OVERLAP`.
- Kiểm tra ngày: `start < end`; chuỗi `renewalOpen < renewalClose ≤ registrationOpen < registrationClose ≤ start(00:00 giờ VN)` kiểm trên các mốc **không null** liên tiếp (nghiêm ngặt nếu đoạn giữa có quan hệ `<`); trạng thái khác DRAFT thì mốc nào null cũng là `INVALID_DATES`.
- `POST /terms/{id}/status {status}`: chỉ bước kế tiếp, khác → 422 `INVALID_TRANSITION`. Sang OPEN: thiếu mốc → 422 `INVALID_DATES`; loại phòng active có ≥1 phòng mà chưa có giá → 422 `MISSING_PRICES`, `details.roomTypes = [{id, code, name}]`.

- [ ] **Step 1: Viết test fail** — `TermOrderTest.previous_crossesYearBoundary` (spec #11): `previous(SPRING,2027) == Key(FALL,2026)`, `previous(SUMMER,2027) == Key(SPRING,2027)`, `previous(FALL,2026) == Key(SUMMER,2026)`. `TermIT`:
  - `previousTerm_spring2027_isFall2026` (spec #11, qua service).
  - `duplicateSeasonYear_returns409` / `datesOutOfOrder_returns422InvalidDates` / `overlappingTerm_returns409TermOverlap` (spec #6); tạo kỳ trả `code=FALL_2026`, `name=Fall2026`.
  - `statusBackwardOrSkip_returns422` (spec #7): DRAFT→ACTIVE và OPEN→DRAFT → 422 `INVALID_TRANSITION`.
  - `openWithoutPrices_returns422MissingPricesWithList` (spec #7): loại `R4` có phòng, chưa giá → `details.roomTypes[0].code == "R4"`; loại không có phòng không bị liệt kê.
- [ ] **Step 2:** chạy → FAIL. **Step 3:** cài. **Step 4:** chạy → PASS (test giá ở Task 4).
- [ ] **Step 5: Commit** `feat(inventory): kỳ học, thứ tự kỳ, ràng buộc ngày và trạng thái`

### Task 4: Giá theo kỳ

**Files:**
- Create: `inventory/TermPriceService.java` (JdbcClient); endpoints trong `TermController`
- Test: `inventory/TermPriceIT.java`

**Interfaces — Produces:**
- `GET /terms/{id}/prices` → `List<PriceView(roomTypeId, roomTypeCode, roomTypeName, roomTypeActive, price|null)>` cho mọi loại phòng.
- `PUT /terms/{id}/prices` body `[{roomTypeId, price}]` (price `0..999_999_999_999`, số nguyên): upsert; dòng không gửi giữ nguyên. Loại phòng không tồn tại → 404.
- `POST /terms/{id}/prices/copy-from/{sourceTermId}` → `{copied: n}`; upsert toàn bộ giá nguồn vào đích (giá chỉ có ở đích giữ nguyên). Nguồn = đích → 422 `SAME_TERM`.
- Kỳ đích không phải DRAFT|OPEN → 409 `TERM_NOT_EDITABLE`.
- `TermPriceService.missingPriceRoomTypes(long termId)` dùng cho Task 3 (OPEN).

- [ ] **Step 1: Viết test fail** —
  - `copyPrices_overwritesTargetAndLeavesSourceUntouched` (spec #8): nguồn R4=1.000.000, R6=800.000; đích R4=5 → copy → `copied==2`, đích R4=1000000, R6=800000; nguồn không đổi.
  - `putPrices_thenOpen_succeeds` (đủ giá → OPEN 200).
  - `pricesOnClosedTerm_returns409` (RF4): đưa kỳ tới CLOSED → PUT và copy → 409 `TERM_NOT_EDITABLE`; copy từ chính nó → 422 `SAME_TERM`.
- [ ] **Step 2–4:** FAIL → cài → PASS.
- [ ] **Step 5: Commit** `feat(inventory): giá loại phòng theo kỳ, chép giá từ kỳ khác`

### Task 5: Cấu hình hệ thống

**Files:**
- Create (package `settings`): `SettingType`, `SettingKey`, `SettingsService`, `SettingsController`, `SettingsInitializer`
- Test: `settings/SettingsIT.java`

**Interfaces — Produces:**
- `enum SettingType { MONEY, DECIMAL, INTEGER, PERCENT }` — chỉ `DECIMAL` cho phép số lẻ.
- `enum SettingKey(SettingType type, String group, String defaultValue, BigDecimal min, BigDecimal max, String description)` đúng bảng spec 4.8; `group ∈ {FINANCE, REGISTRATION, MATCHING}`; mô tả các khóa tiền ghi rõ "đổi giá trị không ảnh hưởng hóa đơn/chỉ số đã ghi (giá được chụp lại)".
- `SettingsInitializer` (ApplicationRunner): `INSERT … ON CONFLICT (key) DO UPDATE SET value_type, description` (giữ `value`).
- `GET /settings` → `List<SettingView(key, type, group, value: BigDecimal, min, max, description, updatedAt)>` theo thứ tự enum.
- `PUT /settings` body `Map<String, Object>` → trả như GET. Lỗi gộp: 422 `INVALID_SETTINGS`, `details = {KEY: "lý do"}`; tổng ba `MATCH_WEIGHT_*` (sau cập nhật) ≠ 100 → `details.MATCH_WEIGHT_TOTAL`. Quyền ghi: `hasAnyRole('DORM_MANAGER','ACCOUNTANT')`.
- `SettingsService.getMoney(SettingKey): BigDecimal`, `getInt(SettingKey): int`, `getDecimal(SettingKey): BigDecimal`.

- [ ] **Step 1: Viết test fail** (`@BeforeEach` đặt lại mặc định qua JdbcClient):
  - `defaultsInsertedOnStartup`: GET có 8 khóa, `DEPOSIT_AMOUNT == 500000`; `getMoney(DEPOSIT_AMOUNT) == 500000`.
  - `update_valid_persistsAndServiceReadsIt`: đặt `DEPOSIT_AMOUNT=600000` → `getMoney == 600000`.
  - `outOfRange_returns422` / `weightsNotSumming100_returns422` / `unknownKey_returns422` (spec #9) — đều `INVALID_SETTINGS`, `details` có khóa tương ứng.
  - `nonNumericOrFraction_returns422` (RF3): `"abc"` và `HOLD_HOURS=1.5` → 422.
- [ ] **Step 2–4:** FAIL → cài → PASS.
- [ ] **Step 5: Commit** `feat(settings): cấu hình hệ thống khai báo trong code, sửa giá trị qua API`

### Task 6: Dọn dẹp từ lát 0 (spec mục 9)

**Files:**
- Modify: `auth/UserAccountRepository.java` (`boolean existsByIdAndEnabledTrue(Long id)`), `auth/SecurityConfig.java` (converter kiểm tra `enabled`, sai → `DisabledException` → 401 `UNAUTHORIZED`)
- Modify: `frontend/src/auth/AuthContext.tsx`, `frontend/src/auth/RequireAuth.tsx`; Create `frontend/src/auth/sessionErrors.ts`
- Test: `auth/AuthIT.java` (thêm), `frontend/src/auth/sessionErrors.test.ts`

**Interfaces — Produces:**
- `isSessionInvalid(err: unknown): boolean` — `true` chỉ khi `ApiErrorResponse` có `status === 401`.
- `AuthContext` thêm `error: boolean`; `/me` lỗi khác 401 → giữ phiên, `RequireAuth` hiện "Không kết nối được máy chủ" + nút thử lại (tải lại trang).

- [ ] **Step 1: Viết test fail** — `AuthIT.disabledUser_withOldToken_returns401`: lấy token, `disable()` user, GET `/me` → 401 `UNAUTHORIZED`. Vitest: 401 → true; 500 → false; `TypeError('Failed to fetch')` → false.
- [ ] **Step 2–4:** FAIL → cài → PASS.
- [ ] **Step 5: Commit** `fix(auth): chặn token của tài khoản bị khóa; không đăng xuất khi lỗi mạng`

### Task 7: Phân quyền (spec #10)

**Files:** Test: `inventory/PermissionIT.java` (chỉ test — quyền đã cài ở Task 1–5)

- [ ] **Step 1:** test `staffReads_butCannotWrite` (DORM_STAFF: GET buildings/settings 200; POST building, PUT settings → 403), `accountantEditsSettings_butNotRooms` (ACCOUNTANT: PUT settings 200, POST rooms/buildings 403), `superAdminAloneCannotWrite` (POST building 403), `studentCannotRead` (RF1: GET buildings → 403).
- [ ] **Step 2:** chạy → PASS (nếu FAIL thì sửa cấu hình quyền).
- [ ] **Step 3: Commit** `test: phân quyền danh mục và cấu hình`

### Task 8: Dữ liệu mẫu `db/demo`

**Files:**
- Create: `backend/src/main/resources/application-demo.yml` (`spring.flyway.locations: classpath:db/migration,classpath:db/demo`), `db/demo/R__demo_data.sql`
- Test: `DemoSeedIT.java` (`@ActiveProfiles("demo")`)
- Modify: `README.md` (cách bật profile demo), `.claude/launch.json` không đổi

Seed là **repeatable** migration (chạy sau mọi migration có số, không chặn migration lát sau), idempotent (`ON CONFLICT DO NOTHING`), đầu file ghi "SỐ LIỆU GIẢ LẬP". Nội dung đúng spec mục 7: `DOM_A` (phòng nam), `DOM_B` (phòng nữ); `R4_AC`, `R6_AC`, `R8_FAN`; mỗi tòa tầng 1–3 × 6 phòng (`101..106`…), loại xoay vòng; vài giường MAINTENANCE/STAFF_ONLY; `FALL_2026` CLOSED, `SPRING_2027` DRAFT đủ giá cho cả 3 loại.

- [ ] **Step 1:** test `demoSeed_loads`: floor-plan DOM_A có 3 tầng × 6 phòng, `maintenanceBeds > 0`; chuyển `SPRING_2027` → OPEN thành công (đủ giá, đủ mốc).
- [ ] **Step 2–4:** FAIL → viết seed → PASS.
- [ ] **Step 5: Commit** `feat: dữ liệu mẫu dev/demo (profile demo)`

### Task 9: Giao diện quản lý

**Files (frontend/src):**
- Create: `lib/format.ts` (`formatVnd(n: number | string): string` → `"1.000.000 ₫"`; `termName(season, year)` → `"Fall2026"`), `lib/format.test.ts`
- Create: `api/inventory.ts` (kiểu TS cho các view ở Task 2–5), `lib/useApiError.ts` (hiện `message` + `details` bằng `notification`), `auth/useHasRole.ts`
- Create: `pages/BuildingsPage.tsx`, `pages/RoomTypesPage.tsx`, `pages/RoomsPage.tsx` (tab "Danh sách" + "Sơ đồ"), `pages/FloorPlan.tsx`, `pages/TermsPage.tsx`, `pages/TermDetailPage.tsx`, `pages/SettingsPage.tsx`
- Modify: `App.tsx` (routes `/buildings`, `/room-types`, `/rooms`, `/terms`, `/terms/:id`, `/settings`), `layouts/StaffLayout.tsx` (NAV; chọn menu theo tiền tố đường dẫn)

Yêu cầu theo spec mục 6: ô sức chứa khóa khi `roomCount > 0`; ô mã tự viết HOA; form kỳ hiện tên `Fall2026` khi chọn mùa+năm; tab Giá có nút "Chép giá từ kỳ…"; nút chuyển trạng thái hiện danh sách loại phòng thiếu giá từ `details.roomTypes`; cấu hình chia nhóm Tài chính/Đăng ký/Ghép phòng, ô tiền định dạng `1.000.000 ₫`, mô tả từng khóa; sơ đồ màu ACTIVE xanh lá, MAINTENANCE cam, STAFF_ONLY xanh dương, bấm giường → đổi trạng thái/ghi chú, bấm tên phòng → sửa phòng. Ẩn nút ghi khi không có quyền (`DORM_MANAGER`; cấu hình: thêm `ACCOUNTANT`).

- [ ] **Step 1:** test `format.test.ts`: `formatVnd(1000000)` khớp `/^1\.000\.000\s₫$/`; `termName('FALL', 2026) === 'Fall2026'` → FAIL → cài → PASS.
- [ ] **Step 2:** các trang; `npm test && npm run build` → PASS.
- [ ] **Step 3: Commit** `feat(frontend): màn hình tòa, loại phòng, phòng, sơ đồ, kỳ học, giá, cấu hình`

### Task 10: Kiểm tra cuối

- [ ] `docker compose up -d`; chạy backend + frontend (`.claude/launch.json`); trên trình duyệt, đăng nhập admin bootstrap và dựng: tòa → loại phòng → tạo hàng loạt → sơ đồ (đổi 1 giường sang bảo trì) → kỳ → giá → OPEN → sửa cấu hình (thử tổng trọng số ≠ 100 thấy lỗi).
- [ ] `cd backend && ./mvnw verify`; `cd frontend && npm test && npm run build` → PASS.
- [ ] Review toàn nhánh, sửa Critical/Important bằng test RED→GREEN; push, mở PR.

## Quyết định khi spec im lặng (ghi vào PR)

- Mã sai định dạng → 400 `VALIDATION_ERROR` (giao diện tự viết HOA).
- Tên hiển thị phòng `<mã tòa>-<số phòng>`.
- Cho tạo phòng trong tòa/loại phòng đang vô hiệu hóa (tòa vô hiệu thì không tính sức chứa).
- Không đổi tòa của phòng; không đổi mùa/năm của kỳ (xóa kỳ DRAFT rồi tạo lại).
- Kỳ `ACTIVE`/`CLOSED` khóa toàn bộ PUT (cả tên).
- `PUT /prices` và chép giá là upsert: giá chỉ có ở kỳ đích được giữ lại.
- "Kỳ liền trước" là đúng kỳ lịch trước (Spring2027 → Fall2026); chưa tạo thì không có, không lùi xa hơn.
- `MISSING_PRICES` xét loại phòng active có ít nhất một phòng (bất kể trạng thái phòng/tòa).
- Mốc mở/đóng lưu `TIMESTAMPTZ`; "≤ start_date" so với 00:00 ngày bắt đầu giờ VN.
- Khóa `PERCENT/INTEGER/MONEY` chỉ nhận số nguyên.
- Seed demo là migration repeatable `R__`.
