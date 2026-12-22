# Module sổ tài sản từng phòng — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mỗi phòng có sổ tài sản riêng; biên bản nhận, trả phòng và phiếu sửa chữa nói về đúng món đang có trong phòng đó.

**Architecture:** Bảng `room_assets` giữ từng món theo vị trí (giường hoặc phòng), `room_type_items` là bộ món chuẩn của loại phòng,
`room_asset_events` là lịch sử. Package mới `asset` sở hữu ba bảng này. `InspectionService` hỏi sổ thay cho danh mục khi kiểm biên bản, nhưng biên
bản vẫn lưu theo mã mục nên tính tiền đền, chia tiền, khiếu nại không sửa.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query (vitest); Flutter.

**Spec:** `docs/superpowers/specs/2026-12-22-tai-san-phong-design.md`

## Global Constraints

- Nhánh `claude/tai-san-phong`; commit bằng tài khoản git hiện có (tisou47), không thêm dòng ghi công. Không push, không merge.
- Không `git add` cả thư mục gốc: các ảnh `docs/ho-so/anh-so-sanh/r*.png` không thuộc việc này.
- Tình trạng: `OK` "Tốt", `DAMAGED` "Hỏng", `MISSING` "Mất" (đúng `InspectionService.Condition`). Mã món: `TS-` + 6 chữ số của `id`, tính khi đọc.
- Món đang có = `room_assets.removed_at IS NULL` và mục danh mục `active`. Món của một giường = đồ riêng của giường đó + đồ chung của phòng.
- Lý do đổi tình trạng, bỏ món: 5–500 ký tự sau khi cắt khoảng trắng, sai → 400 (quy ước `CreditService`).
- Lỗi: 409 `IN_USE` (xóa hoặc đổi riêng/chung mục đang có trong sổ); 409 `ASSET_EXISTS` "Vị trí này đã có món đó"; 409 `ASSET_REMOVED` "Món này đã
  bỏ khỏi phòng, hãy tải lại"; 422 `INVALID_POSITION` "Đồ riêng phải chọn giường của phòng, đồ chung thì không"; 422 `ASSET_NOT_YOURS` "Món này
  không thuộc giường hoặc phòng của bạn".
- Mã lỗi biên bản giữ nguyên: 422 `UNKNOWN_ITEM`, `MISSING_ITEMS`.
- Thứ tự khóa: lượt ở hoặc phiếu sửa chữa → phòng → dòng sổ theo `id`.
- **Không sửa** `DamageChargeService`, `DamageSplit`, phần tiền của `StayService.plan`. Không sửa số trong test tiền đang có.
- App 1.3.0 phải chạy tiếp: tham số và trường mới đều không bắt buộc.

## Review Focus

1. Sinh viên quá hạn nộp biên bản, món đã hỏng từ trước: tự chốt đúng là hỏng, lúc trả không phải đền; số xem trước và số ghi thật bằng nhau
   → `autoAcceptKeepsWhatTheRegisterSays` (Task 3).
2. Quản lý thêm hoặc bỏ món trong lúc sinh viên đang điền biên bản: báo lỗi rõ, tải lại thì điền tiếp được, không mất phần đã chọn
   → `registerChangedWhileFillingIn` (Task 3), test biên bản web (Task 5).
3. Chuyển phòng: biên bản nhận phòng mới theo giường **mới**, đổi giường trong hộp thì danh sách đổi theo
   → `transferRecordFollowsTheNewBed` (Task 3), test hộp chuyển phòng (Task 5).
4. Sinh viên có cả lượt đang ở và lượt kỳ sau, app cũ không gửi `bookingId`: lấy lượt đang ở → `withoutBookingIdTheCurrentStayWins` (Task 3).
5. Hai người cùng thêm một món, hoặc bấm "Bổ sung" hai lần: không trùng → `addingTwiceAtOnce`, `applyTwice` (Task 2).

---

### Task 1: Bảng dữ liệu và chuyển dữ liệu đang có

**Files:**
- Create: `backend/src/main/resources/db/migration/V32__room_assets.sql`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/asset/RoomAssetsMigrationIT.java` (theo mẫu `RoomNumberMigrationIT`: schema riêng, lên V31, chèn
  dữ liệu, lên V32)
- Modify test: `operations/OperationsTestBase.java`

**Interfaces — Produces:**
- `room_type_items(room_type_id, item_id)`, khóa chính cả hai, `ON DELETE CASCADE` theo loại phòng và theo mục.
- `room_assets(id, room_id, bed_space_id, item_id, condition, created_at, removed_at)`: `ON DELETE CASCADE` theo phòng và giường (xóa phòng, giảm giường
  như hiện nay), **không** cascade theo mục. Hai chỉ mục duy nhất khi `removed_at IS NULL`: `(bed_space_id, item_id)` với đồ riêng,
  `(room_id, item_id) WHERE bed_space_id IS NULL` với đồ chung.
- `room_asset_events(id, asset_id ON DELETE CASCADE, at, actor_id, kind, from_condition, to_condition, source, source_id, note)`, CHECK theo spec §5.1.
- `maintenance_requests.asset_id BIGINT REFERENCES room_assets ON DELETE SET NULL`.
- Dữ liệu: loại phòng nhận mọi mục `active`, bỏ `AIR_CON` khi `has_air_conditioner = FALSE`; mỗi phòng có món theo loại, `OK`, một sự kiện `ADDED`
  nguồn `MANUAL`, không người làm, ghi chú "Lập sổ ban đầu".
- `OperationsTestBase`: `TRUNCATE inspection_items … CASCADE`; `room(...)` chèn luôn mọi mục `active` vào sổ, để mọi test cũ giữ nguyên nghĩa. Hàm mới
  `protected long asset(long roomId, String bedLabel, String code)` trả `id` của món (nhãn giường null = đồ chung).

- [ ] **Step 1: Viết test hỏng**: `fanRoomsHaveNoAirConditioner`; `personalPerBedSharedPerRoom` (4 giường × 4 đồ riêng + 13 đồ chung = 29 dòng);
  `inactiveItemsAreLeftOut`; `eachAssetHasOneAddedEvent`; `noDuplicatePlace` (chèn trùng → lỗi duy nhất; bỏ rồi chèn lại → được).
- [ ] **Step 2: Chạy, thấy hỏng.** `bash "$TMP/it.sh" "$TMP/n1.txt" RoomAssetsMigrationIT` → FAIL (chưa có bảng).
- [ ] **Step 3: Viết migration, sửa lớp nền test.**
- [ ] **Step 4: Chạy lại** cùng `CatalogMigrationIT,RoomNumberMigrationIT,InspectionItemIT,CheckInIT,RoomIT` → PASS.
- [ ] **Step 5: Commit** `feat(tai-san): bảng sổ tài sản phòng và dữ liệu ban đầu`.

### Task 2: Dịch vụ sổ, món của loại phòng

**Files:**
- Create trong `backend/src/main/java/vn/edu/fpt/campusstay/asset/`: `RoomAssetService.java`, `AssetViews.java`, `AdminAssetController.java`
- Modify: `inventory/RoomService.java`, `inventory/RoomTypeService.java`, `operations/InspectionItemService.java`, `audit/AuditTarget.java`
- Test: `asset/RoomAssetIT.java`, `asset/RoomTypeItemsIT.java` (extends `OperationsTestBase`)

**Interfaces — Produces:**
- `record AssetView(long id, String code, long roomId, String roomLabel, String bedLabel, long itemId, String itemCode, String itemName, String category,
  String scope, String condition, Long openRequestId, String openRequestCode, Instant createdAt)`; phiếu đang mở = `OPEN`, `IN_PROGRESS` mới nhất.
- `record AssetEvent(Instant at, String actorLabel, String kind, String fromCondition, String toCondition, String source, Long sourceId, String note)`.
- `RoomAssetService`: `void fill(Collection<Long> roomIds, String note)` (thêm món còn thiếu theo loại phòng, bỏ qua chỗ đã có);
  `List<AssetView> ofBed(long bedSpaceId)` (đồ riêng rồi đồ chung theo `sort_order`); `PageResult<AssetView> search(Long buildingId, Long itemId,
  String condition, int page, int size)`; `List<AssetView> ofRoom(long)`; `AssetView add(long roomId, long itemId, Long bedSpaceId)`;
  `AssetView setCondition(long id, Condition, String reason)`; `void remove(long id, String reason)`; `List<AssetEvent> events(long id)`;
  `List<Long> typeItems(long typeId)`; `void setTypeItems(long typeId, List<Long> itemIds)`; `int applyType(long typeId)`.
- `void change(long id, Condition to, String source, Long sourceId, String note)`: đường duy nhất đổi tình trạng; không đổi gì thì không ghi sự kiện.
- API theo spec §5.3. Đọc: `DORM_STAFF`, `DORM_MANAGER`; đổi tình trạng: cả hai; còn lại chỉ `DORM_MANAGER`.
- `AuditTarget.roomType(long)`; thao tác món dùng `AuditTarget.room(roomId)`, có mã món trong giá trị.

**Quyết định của kế hoạch:** loại phòng mới tạo có sẵn mọi mục đang bật, quản lý bỏ bớt (Task 5 mở luôn hộp chọn sau khi tạo). `RoomService.update` gọi
`fill` khi đổi loại hoặc khi số giường tăng; sửa ghi chú thì không, để không thêm lại món quản lý đã bỏ. Dùng `EntityManager.flush` hoặc `saveAllAndFlush`
trước khi gọi `fill`, vì phòng ghi qua JPA còn sổ ghi qua `JdbcClient`.

- [ ] **Step 1: Viết test hỏng** `RoomAssetIT`:
  - `newRoomsAreFilled`: tạo một và tạo hàng loạt 3 phòng → đủ món theo loại.
  - `changingTheTypeAddsWhatIsMissing`: đổi loại → thêm món thiếu, món cũ còn; sửa ghi chú → món đã bỏ không quay lại; giảm giường, xóa phòng vẫn được.
  - `addChecksThePlace`: đồ riêng thiếu giường, giường của phòng khác, đồ chung có giường → 422 `INVALID_POSITION`; trùng → 409 `ASSET_EXISTS`.
  - `addingTwiceAtOnce`: hai luồng → một 201, một 409.
  - `conditionNeedsAReason`: 4 và 501 ký tự → 400; hợp lệ → đổi, một sự kiện có người làm, audit `ROOM_ASSET_CONDITION`; đặt đúng tình trạng cũ → 200,
    không sự kiện.
  - `removedAssetsKeepTheirHistory`: bỏ → không trong `ofRoom`, `events` còn; đổi tình trạng món đã bỏ → 409 `ASSET_REMOVED`; thêm lại → `id` mới.
  - `searchFilters`: tòa, mục, tình trạng, phân trang. `roles`: nhân viên thêm, bỏ → 403; kế toán, sinh viên → 403 mọi đường.
- [ ] **Step 2: Viết test hỏng** `RoomTypeItemsIT`: `changingTheListLeavesRoomsAlone`; `applyAddsOnlyWhatIsMissing` (trả đúng số đã thêm); `applyTwice`
  → lần hai 0; `unknownItem` → 404; `itemInUse`: xóa hoặc đổi `scope` mục có trong sổ → 409 `IN_USE`, đổi tên và giá → 200.
- [ ] **Step 3: Chạy, thấy hỏng** → **Step 4: Viết code** → **Step 5: Chạy lại** cùng `RoomIT,CatalogIT,DuplicateRaceIT,PermissionIT,InspectionItemIT,
  AuditPointsIT` → PASS.
- [ ] **Step 6: Commit** `feat(tai-san): quản lý sổ tài sản phòng và món của loại phòng`.

### Task 3: Biên bản theo sổ

**Files:**
- Modify: `operations/InspectionService.java`, `StayService.java`, `StayController.java`, `selfservice/CheckoutReviewService.java`, `MyStaysService.java`,
  `MyStaysController.java`, `SelfStayService.java`
- Test: `asset/RecordFromRegisterIT.java` (extends `SelfServiceTestBase`); bổ sung `selfservice/MyStaysIT.java`

**Interfaces — Produces:**
- `InspectionService.items(long bedSpaceId, RecordInput)` thay `items(RecordInput)` ở cả sáu chỗ gọi; `transfer` truyền giường mới.
- `RoomAssetService.applyRecord(long bedSpaceId, List<InspectionService.Item> items, boolean byStaff, long recordId)` theo spec §4.2 mục 6.
- `GET /admin/bookings/{id}/inspection-items?bedSpaceId` → danh sách `{code, name, category, scope, damagePrice, condition}`; `CatalogItem` thêm trường
  cuối `String condition`. `GET /me/inspection-items?bookingId`: lượt không phải của mình → 404.

**Cách làm:** sổ được ghi ở: nhận phòng do cán bộ, chuyển phòng có biên bản, `StayService.checkOut`, `staffCheckOut`, lúc cán bộ xác nhận bảng kê (danh sách
cuối cùng), và biên bản **nhận** phòng do sinh viên. Trong `staffCheckOut`, `closeDueCheckIn` chạy trước khi ghi sổ như thứ tự hiện nay. `allOk()` thành
`fromRegister(bookingId)`, dùng chung cho tự chốt và cho `baseline` khi biên bản còn hạn, để số xem trước khớp số ghi thật. Khiếu nại không đổi sổ.

- [ ] **Step 1: Viết test hỏng** `RecordFromRegisterIT`:
  - `fanRoomHasNoAirConditioner`: bỏ `AIR_CON` khỏi phòng → danh sách không có; biên bản thiếu nó → 200; gửi kèm → 422 `UNKNOWN_ITEM`.
  - `eachBedSeesItsOwnThings`: bỏ `DESK` của B1 → B1 không bị hỏi bàn, B2 vẫn bị hỏi.
  - `staffRecordSetsTheRegister`: hỏng → sổ `DAMAGED`; biên bản sau ghi `OK` → sổ `OK`; sự kiện nguồn `INSPECTION`, đúng mã biên bản.
  - `studentCheckInOnlyMakesThingsWorse`: báo hỏng → sổ đổi; báo `OK` cho món sổ ghi hỏng → sổ giữ nguyên, biên bản vẫn ghi `OK`.
  - `selfCheckOutWaitsForStaff`: sinh viên nộp → sổ chưa đổi; cán bộ xác nhận với tình trạng khác → sổ theo cán bộ.
  - `autoAcceptKeepsWhatTheRegisterSays`: `DESK` ghi hỏng, quá hạn nộp → biên bản tự chốt `DESK` hỏng, còn lại Tốt; trả phòng `DESK` hỏng → 0 đồng; xem
    trước khi còn hạn ra cùng số.
  - `addedDuringTheStayIsNotCharged`, `removedDuringTheStayIsNotAsked`: tiền đền 0.
  - `registerChangedWhileFillingIn`: thêm món rồi mới nộp → 422 `MISSING_ITEMS` có mã món; nộp lại đủ → 200.
  - `transferRecordFollowsTheNewBed`: phòng cũ có `AIR_CON`, phòng mới không → biên bản không có `AIR_CON` → 200.
  - `MyStaysIT.withoutBookingIdTheCurrentStayWins`; `aNextStayByItsId`; `someoneElsesBooking` → 404.
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4: Chạy lại** cùng `CheckInIT,CheckOutIT,TransferIT,SwapIT,LeaveReasonIT,CheckoutReviewIT,
  SelfCheckInIT,SelfCheckOutIT,SelfServiceFlowIT,DamageChargeIT,DamageSplitEditIT,DisputeIT,OverstaySettlementIT,JobsIT,TerminationCheckOutIT,
  AdminRoomChangeIT` → PASS, không sửa số tiền nào.
- [ ] **Step 5: Commit** `feat(tai-san): biên bản nhận, trả phòng theo sổ của phòng`.

### Task 4: Phiếu sửa chữa gắn món

**Files:**
- Modify: `maintenance/MaintenanceService.java`, `MaintenanceViews.java`, `StudentMaintenanceController.java`, `selfservice/MyStaysController.java`
- Test: `maintenance/MaintenanceAssetIT.java` (extends `MaintenanceTestBase`)

**Interfaces — Produces:**
- `CreateRequest` thêm trường cuối `Long assetId` (null được); `RequestView` thêm `Long assetId, String assetCode, String assetName` ở cuối.
- `GET /me/assets` → `[{id, code, name, scope, condition}]` của giường và phòng đang ở; không đang ở → danh sách rỗng.

- [ ] **Step 1: Viết test hỏng**: `reportNamesAnAsset` (sổ chưa đổi, `ofRoom` có mã phiếu đang mở); `notYours`: đồ của giường khác, phòng khác, món đã bỏ →
  422 `ASSET_NOT_YOURS`; `resolvedMakesItGood` (kể cả món đang ghi Mất); `reopenedMakesItDamaged`; `cancelChangesNothing`, `autoCloseChangesNothing`;
  `assetRemovedMeanwhile`: bỏ món rồi đánh dấu đã sửa → 200, sổ không đổi; `oldAppSendsNoAsset` → 201.
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4: Chạy lại** cùng `StudentMaintenanceIT,AdminMaintenanceIT,MaintenanceConfirmIT` → PASS.
- [ ] **Step 5: Commit** `feat(tai-san): phiếu sửa chữa gắn món trong sổ`.

### Task 5: Web nội bộ

**Files:**
- Create: `frontend/src/lib/asset.ts`, `components/AssetDrawer.tsx` (chi tiết, lịch sử, đổi tình trạng, bỏ), `components/RoomAssetsDrawer.tsx` (món của một
  phòng, thêm món), `components/RoomTypeItemsModal.tsx`, `pages/AssetsPage.tsx`; test `pages/AssetsPage.test.tsx`, `components/RoomAssetsDrawer.test.tsx`,
  `components/RoomTypeItemsModal.test.tsx`, `components/InspectionForm.test.tsx`
- Modify: `api/types.ts`, `App.tsx`, `layouts/StaffLayout.tsx` (Phòng và kỳ, sau "Phòng": `/assets` "Tài sản phòng", `DORM_STAFF`, `DORM_MANAGER`),
  `pages/RoomsPage.tsx`, `RoomTypesPage.tsx`, `OccupancyTab.tsx`, `components/InspectionForm.tsx`, `StayModals.tsx`, `RoomCheckDrawer.tsx`,
  `RoomChangeDrawer.tsx`, `MaintenanceDrawer.tsx`, `lib/auditLabels.ts`

**Interfaces — Produces:** `InspectionForm` nhận thêm `bookingId: number` và `bedSpaceId?: number`, tải `/admin/bookings/{id}/inspection-items`.

- [ ] **Step 1: Viết test hỏng**:
  - Trang: ba bộ lọc đưa vào truy vấn; bấm dòng mở lịch sử; nhân viên đổi được tình trạng, không thấy "Bỏ món"; nút gửi khóa khi lý do dưới 5 ký tự; lỗi
    máy chủ hiện và giữ nội dung đã nhập.
  - Món của phòng: chọn đồ riêng thì hiện ô giường, đồ chung thì ẩn; chỉ quản lý thấy "Thêm món".
  - Món của loại phòng: tick sẵn món đang có; "Bổ sung vào phòng đang có" hỏi lại, báo "Đã thêm N món"; tạo loại phòng xong thì hộp này mở.
  - Biên bản: chỉ hiện món máy chủ trả; món `condition` khác `OK` có nhãn "Sổ: Hỏng" hoặc "Sổ: Mất"; gặp `MISSING_ITEMS` thì tải lại danh sách và giữ phần đã
    chọn; thân gửi đi chỉ có món trong danh sách hiện tại.
  - Hộp chuyển phòng: chưa chọn giường thì chưa hiện biên bản; đổi giường → tải theo `bedSpaceId` mới.
  - Chi tiết phiếu sửa chữa: hiện "Tủ · TS-000123", không có món thì không hiện dòng.
- [ ] **Step 2: Chạy, thấy hỏng** (`npx vitest run` các file trên) → **Step 3: Viết code** → **Step 4:** `npm test`, `npm run build` → PASS.
- [ ] **Step 5: Commit** `feat(tai-san): trang Tài sản phòng, biên bản trên web theo sổ`.

### Task 6: Web và app sinh viên

**Files:**
- Modify web: `pages/student/MaintenanceCard.tsx`, `api/types.ts`; app: `mobile/lib/models.dart`, `student_store.dart`, `screens/record.dart`,
  `screens/maintenance.dart`
- Test: `StudentPages.test.tsx`; `mobile/test/maintenance_test.dart`, `record_test.dart`, `models_test.dart`

- [ ] **Step 1: Viết test hỏng**:
  - Ô "Món bị hỏng (không bắt buộc)" liệt kê `/me/assets`; không chọn thì thân gửi đi không có `assetId`; chọn thì có; tải danh sách lỗi vẫn gửi được phiếu.
  - Chi tiết phiếu hiện tên và mã món khi có.
  - App: `catalog(bookingId)` gửi `?bookingId=`; đọc được phản hồi thiếu `condition`, `assetId` (máy chủ cũ).
  - Màn 320 px, tên món 100 ký tự: không tràn (`small_screen_test.dart`).
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4:** `npx vitest run src/pages/student`, `flutter test`, `flutter analyze` → PASS.
- [ ] **Step 5: Commit** `feat(tai-san): sinh viên chọn món khi báo sửa chữa`.

### Task 7: Demo, tài liệu, soát và thử tay

**Files:**
- Modify: `R__demo_data.sql`, `DemoSeedIT.java`, `docs/nghiep-vu/quy-tac.md`, `README.md`

- [ ] **Step 1: Viết test hỏng** `DemoSeedIT`: `fanRoomsHaveAFan` (có `FAN`, không `AIR_CON`; phòng điều hòa ngược lại); `everyDemoRoomHasARegister`;
  `demoRecordsMatchTheRoom` (biên bản mẫu đúng bằng món của giường); `brokenDesksAreInTheRegister` (bàn hỏng sẵn trong biên bản mẫu cũng hỏng trong sổ);
  `demoRepairHasAnAsset` (phiếu đèn trần của `sv007` gắn `CEILING_LIGHT` của phòng, sổ ghi `DAMAGED`); nạp lại không nhân đôi.
- [ ] **Step 2: Viết dữ liệu demo.** Phòng và loại phòng mẫu chèn sau V32 nên phải tự điền sổ, đặt **trước** hai chỗ chèn `inspection_records` và sửa hai chỗ
  đó lấy món từ sổ thay cho danh mục. Bật `FAN` (`SHARED`, "Thiết bị"). Chỉ thêm món chưa từng có dòng ở vị trí đó, để nạp lại không đưa món đã bỏ
  trở về → PASS.
- [ ] **Step 3: Tài liệu.** `quy-tac.md` mục "Tài sản phòng (`TS`)", BR-TS-01 đến BR-TS-05 (món của loại phòng; sổ và vị trí; biên bản theo sổ; biên bản cập
  nhật sổ; phiếu sửa chữa), nguồn "Leader 22/12/2026"; sửa BR-NP-03, BR-NP-04, BR-BT-01 cho khớp. README: một đoạn demo.
- [ ] **Step 4: Chạy cả ba bộ.** Backend một mình: `./mvnw -o verify -DforkCount=3 -DreuseForks=true`; xong mới chạy web và app cùng lúc → PASS hết. Commit
  `docs(tai-san): dữ liệu demo, quy tắc nghiệp vụ và ghi chú demo`.
- [ ] **Step 5: Một người đọc mới soát cả nhánh**, kèm mục Review Focus; sửa lỗi nặng một lượt, mỗi lỗi có test hỏng trước.
- [ ] **Step 6: Thử tay** trên database riêng, web và điện thoại thật nếu còn cắm: phòng quạt nhận phòng → báo hỏng quạt → sửa xong → trả phòng; thêm một
  lần nâng cấp từ bản sao cấu trúc V31 có dữ liệu demo. Dọn mọi thứ tạo ra để thử.
