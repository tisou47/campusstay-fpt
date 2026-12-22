# Module kiểm tra phòng định kỳ — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý đặt lịch, hệ thống tự mở đợt kiểm; cán bộ kiểm từng phòng theo sổ tài sản, món hỏng thành phiếu sửa chữa.

**Architecture:** Package mới `roomcheck` sở hữu lịch, đợt và kết quả từng phòng. Nó đổi tình trạng món qua `RoomAssetService.change` và mở phiếu qua một hàm
mới của `MaintenanceService`, không tự ghi vào bảng của hai module đó. Một `DailyJob` mở đợt và báo trước. Kết quả phòng lưu thành jsonb chụp lại, như biên bản.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query (vitest); Flutter (chỉ thêm test).

**Spec:** `docs/superpowers/specs/2026-12-23-kiem-tra-phong-design.md`

## Global Constraints

- Nhánh `claude/kiem-tra-phong`; commit bằng tài khoản git hiện có (tisou47), không thêm dòng ghi công. Không push, không merge.
- Không `git add` cả thư mục gốc: các ảnh `docs/ho-so/anh-so-sanh/r*.png` không thuộc việc này.
- Mã đợt: `KP-` + 6 chữ số của `id`, tính khi đọc, cùng cách với `SC-` và `TS-`.
- "Đang ở" = lượt `CHECKED_IN` hoặc `OVERSTAY`. Phòng vào đợt phải `ACTIVE`.
- Tên lịch 3–100 ký tự, `days` 1–30, ngày bắt đầu ≥ ngày mai; sai → 400 `VALIDATION_ERROR`. Lịch `TERMLY` mà ngày không thuộc kỳ nào → 422 `DATE_NOT_IN_TERM`.
- Lỗi đợt: 409 `ASSETS_CHANGED` "Sổ tài sản của phòng vừa đổi, hãy tải lại"; 409 `RUN_SUBMITTED` "Đợt kiểm đã gửi kết quả"; 409 `ROOMS_LEFT` kèm
  `{pending, unreachable}`; 422 `NOTE_REQUIRED` kèm `{assetId}`; ảnh sai → 422 `INVALID_PHOTO`, quá 10 → 422 `TOO_MANY_PHOTOS`.
- Hạn = ngày mở + `days` − 1. Đợt bù: mở hôm gửi, hạn = hôm đó + 2 ngày.
- Quyền: ghi lịch chỉ `DORM_MANAGER`; mọi đường khác `DORM_STAFF`, `DORM_MANAGER`; kế toán, sinh viên → 403.
- Thứ tự khóa: đợt → phòng của đợt → phiếu → dòng sổ theo `id` tăng dần.
- **Không sửa** `DamageChargeService`, `DamageSplit`, `StayService.plan`, `InspectionService`. Không sửa số trong test tiền đang có.
- App 1.3.0 phải chạy tiếp: `reporterName` không bao giờ null.

## Review Focus

1. Sổ đổi trong lúc cán bộ đang ghi (thợ vừa sửa xong, quản lý vừa thêm món): không ghi đè, không mất phần đã chọn → `registerChangedMeanwhile` (Task 3),
   test ngăn kiểm phòng (Task 4).
2. Lưu lại một phòng hoặc hai cán bộ lưu cùng lúc: mỗi món chỉ một phiếu đang mở → `savingAgainOpensNoSecondTicket`, `twoStaffSaveTheSameRoom` (Task 3).
3. Tác vụ bị lỡ vài ngày, hoặc demo tua nhiều ngày: một đợt, một thông báo, hạn tính từ ngày thật sự mở → `catchingUpOpensOnce` (Task 2).
4. Sinh viên trả phòng hoặc đổi phòng trong lúc đợt đang mở; phòng bị khóa sau khi mở đợt: vẫn kiểm và gửi được → `roomEmptiesDuringTheRun` (Task 3).
5. App cũ và mọi trang đọc phiếu không có người báo: không lỗi → `staffTicketReadsEverywhere` (Task 1), test đọc phiếu của app (Task 5).

---

### Task 1: Bảng dữ liệu, phiếu sửa chữa do cán bộ mở

**Files:**
- Create: `backend/src/main/resources/db/migration/V33__room_checks.sql`
- Modify: `maintenance/MaintenanceService.java`, `MaintenanceViews.java`, `MaintenanceNotifier.java`
- Test: `maintenance/StaffTicketIT.java` (extends `MaintenanceTestBase`)

**Interfaces — Produces:**
- Bảng theo spec §5.1: `check_schedules`, `check_runs`, `check_run_rooms(id, run_id, room_id, …)` duy nhất `(run_id, room_id)`, `check_run_photos(run_room_id,
  file_id UNIQUE)`. Xóa phòng thì xóa dòng phòng của đợt (`ON DELETE CASCADE`), như sổ tài sản. Không có lệnh xóa lịch.
- `maintenance_requests.check_run_id BIGINT REFERENCES check_runs`; `CHECK ((booking_id IS NULL) = (reporter_student_id IS NULL))`.
- `Long MaintenanceService.openByStaff(long roomId, long assetId, long checkRunId, String note)`: trả `id` phiếu mới, hoặc null khi món đã có phiếu `OPEN`,
  `IN_PROGRESS`, `RESOLVED`. Người gọi đã giữ khóa dòng sổ của món. Loại phiếu theo `inspection_items.category`: "Nội thất" → `FURNITURE`; "Thiết bị", "Chiếu sáng" →
  `ELECTRICAL`; "Phòng tắm" → `PLUMBING`; khác → `OTHER`. Mô tả `KP-000012 · Tủ (B2): <ghi chú>`, đồ chung thì bỏ phần giường.
- `RequestView` thêm trường cuối `String checkRunCode`; `reporterName` = họ tên sinh viên hoặc "Cán bộ KTX"; `reporterCode` null được.

**Quyết định của kế hoạch:** `RESOLVED` cũng tính là đang mở, vì phiếu sinh viên còn có thể bị báo lại; mở thêm sẽ thành hai phiếu cho một món. `Row.reporterStudentId`
đổi sang `Long`, mọi chỗ so sánh dùng `Objects.equals`.

- [ ] **Step 1: Viết test hỏng**:
  - `opensOncePerAsset`: lần hai → null; phiếu trước `CLOSED` → mở được; phiếu sinh viên `RESOLVED` → null.
  - `categoryFollowsTheItem`: tủ, điều hòa, đèn trần, vòi nước, cửa.
  - `resolvingClosesAtOnce`: nhận → đánh dấu đã sửa → `CLOSED`, `confirmBy` null, món `OK`, sự kiện `RESOLVED`; tác vụ tự đóng không đụng tới; không thông báo.
  - `staffTicketReadsEverywhere`: danh sách và chi tiết của cán bộ, danh sách và chi tiết của sinh viên trong phòng: `reporterName` "Cán bộ KTX",
    `checkRunCode` đúng; sinh viên không có thao tác nào, gọi hủy, xác nhận, báo lại → 403 `NOT_REPORTER`; sinh viên phòng khác → 404.
  - `takeAssignNoteCancel`: chạy được, không lỗi ở bước thông báo.
- [ ] **Step 2: Chạy, thấy hỏng.** `bash "$TMP/it3.sh" "$TMP/k1.txt" StaffTicketIT` → FAIL.
- [ ] **Step 3: Viết migration và code.** `resolve` của phiếu không có người báo chuyển thẳng `CLOSED` với `resolved_at = closed_at = now`.
- [ ] **Step 4: Chạy lại** cùng `StudentMaintenanceIT,AdminMaintenanceIT,MaintenanceConfirmIT,MaintenanceAssetIT,RoomAssetIT` → PASS.
- [ ] **Step 5: Commit** `feat(kiem-tra): bảng đợt kiểm và phiếu sửa chữa do cán bộ mở`.

### Task 2: Lịch và tác vụ hằng ngày

**Files:**
- Create trong `backend/src/main/java/vn/edu/fpt/campusstay/roomcheck/`: `CheckScheduleService.java`, `CheckViews.java`, `AdminCheckScheduleController.java`,
  `RoomCheckJob.java`, `CheckDates.java`
- Modify: `audit/AuditTarget.java` (`checkSchedule`, `checkRun`)
- Test: `roomcheck/CheckDatesTest.java` (đơn vị), `CheckScheduleIT.java`, `RoomCheckJobIT.java` (extends `OperationsTestBase`)

**Interfaces — Produces:**
- `record ScheduleView(long id, String name, long buildingId, String buildingCode, String scope, String repeat, LocalDate firstOn, LocalDate nextOn, int days,
  String status, Long openRunId, String openRunCode)`; `record ScheduleRequest(String name, Long buildingId, String scope, String repeat, LocalDate startOn, Integer days)`.
- `CheckDates.next(String repeat, LocalDate firstOn, LocalDate after, List<TermDates> terms) → Optional<LocalDate>`: ngày đầu tiên **sau** `after`; `record TermDates(LocalDate
  start, LocalDate end)`. `MONTHLY` = `firstOn.plusMonths(k)`; `TERMLY` = đầu kỳ + khoảng cách của `firstOn` so với đầu kỳ của nó, không quá cuối kỳ; `ONCE` → rỗng.
- `long CheckScheduleService.open(long scheduleId, LocalDate day)`: tạo đợt cùng danh sách phòng; Task 3 dùng `insertRun(...)` chung cho đợt bù.

**Cách làm:** `PUT` đổi được mọi trường trừ tòa; đổi `startOn` hoặc `repeat` thì `first_on = next_on = startOn`, không đổi thì giữ nguyên và không đòi `startOn` ≥ ngày mai.
`resume` khi `next_on` null hoặc trước ngày mai mà không gửi ngày → 400. Lịch `DONE` không sửa, không chạy lại → 409 `INVALID_STATE`.
Tác vụ `ROOM_CHECK` với ngày `d`: (1) lịch `TERMLY` đang chạy có `next_on` null → tính lại; (2) lịch có `next_on ≤ d`: đợt trước còn `OPEN` → bỏ lượt, ngược lại mở đợt với
ngày mở là ngày thật hôm nay; rồi đặt `next_on` kế tiếp sau `d`, hoặc `DONE`; (3) chỉ khi `d` là hôm nay: lịch có `next_on = d + 1`, `notified_on` khác ngày đó và không
có đợt `OPEN` → báo. Mở đợt mà chưa báo cho ngày đó thì báo ngay lúc mở. Báo bằng `NotificationService.inApp`, mỗi sinh viên một lần.

- [ ] **Step 1: Viết test hỏng** `CheckDatesTest`: tuần; tháng từ 31/01 → 28/02 → 31/03; tháng 12 sang tháng 1; kỳ sau cùng khoảng cách; khoảng cách dài hơn kỳ
  sau → ngày cuối kỳ; chưa có kỳ sau → rỗng; `after` cách nhiều lượt → lượt gần nhất.
- [ ] **Step 2: Viết test hỏng** `CheckScheduleIT`: `roles`; `validation` (tên, `days` 0 và 31, hôm nay, `TERMLY` ngoài kỳ); `editKeepsTheOpenRun`; `editWithoutNewDate`;
  `pauseAndResume`; `finishedCannotResume`; `auditRows`.
- [ ] **Step 3: Viết test hỏng** `RoomCheckJobIT`:
  - `threeScopes`: phòng có người, trống, chỉ có lượt `CHECKOUT_PENDING` (= trống), phòng `INACTIVE` bị bỏ, phòng tòa khác bị bỏ.
  - `noticeTheDayBefore`: đúng sinh viên trong nhóm phòng, một lần dù chạy lại; nhóm trống → không ai; lịch tạm dừng → không ai.
  - `opensOnTheDay`: hạn đúng; `ONCE` → `DONE`; không có phòng → không đợt, có dòng báo cáo.
  - `skipsWhileTheLastIsOpen`: bỏ lượt, có dòng báo cáo, `nextOn` sang lượt sau.
  - `catchingUpOpensOnce`: lịch tuần, tua 15 ngày → một đợt, hạn tính từ hôm nay, mỗi sinh viên một thông báo.
  - `termlyWaitsForTheNextTerm`: hết kỳ → `nextOn` null, vẫn `ACTIVE`; thêm kỳ mới rồi chạy → có ngày.
- [ ] **Step 4: Chạy, thấy hỏng** → **Step 5: Viết code** → **Step 6: Chạy lại** cùng `DemoClockIT,NotificationIT` → PASS.
- [ ] **Step 7: Commit** `feat(kiem-tra): lịch kiểm tra phòng, tự mở đợt và báo trước`.

### Task 3: Kiểm từng phòng, gửi kết quả

**Files:**
- Create: `roomcheck/CheckRunService.java`, `AdminCheckRunController.java`; bổ sung `CheckViews.java`
- Modify: `operations/FileStorage.java` (hàm công khai `requireCheckPhotos`), `asset/RoomAssetService.java` (chỉ khi cần đọc và khóa món của phòng)
- Test: `roomcheck/CheckRunIT.java` (extends `SelfServiceTestBase`)

**Interfaces — Produces:**
- `record RunView(long id, String code, Long scheduleId, String scheduleName, String buildingCode, LocalDate startsOn, LocalDate dueOn, String status, boolean overdue,
  String followUpOfCode, int rooms, int done, int unreachable, int broken)`; `broken` = số món Hỏng hoặc Mất ghi trong đợt.
- `record RunDetail(RunView run, List<RoomLine> rooms)`; `record RoomLine(long roomId, String roomLabel, int floor, String status, int broken, Instant checkedAt, String checkedBy)`.
- `record RoomForm(RoomLine room, List<Line> lines, String note, List<String> photoIds)`; `record Line(long assetId, String assetCode, String itemName, String bedLabel, String before,
  String condition, String note, Long requestId, String requestCode)`. Đợt `OPEN`: món theo sổ hiện tại, `before` = tình trạng trong sổ. Đợt `SUBMITTED`: đọc lại từ jsonb.
- `record SaveRequest(List<Finding> items, String note, List<UUID> photoIds)`; `record Finding(long assetId, Condition before, Condition condition, String note)`.
- Đường dẫn theo spec §5.3. `PUT` và `unreachable` trả `RoomForm`; `submit` trả `{run, followUpId}`.

**Cách làm:** lưu phòng: khóa đợt `FOR SHARE` (gửi kết quả khóa `FOR UPDATE`), khóa dòng phòng, khóa món của phòng theo `id`. Tập `assetId` và `before` phải khớp đúng sổ, lệch
→ 409 `ASSETS_CHANGED`, không ghi gì. Ghi chú bắt buộc khi `condition` khác `before` và là Hỏng hoặc Mất. Đổi tình trạng bằng `change(…, "CHECK", runId, note)`. Sau đó mọi món
khác `OK` gọi `openByStaff`. Mục danh mục đã tắt thì không hỏi, như biên bản. Ảnh: thay cả bộ mỗi lần lưu, giữ được ảnh của chính phòng đó, từ chối ảnh đã thuộc biên bản,
phiếu hay phòng khác. `unreachable` cho phòng `DONE` → 409 `INVALID_STATE`.

- [ ] **Step 1: Viết test hỏng**:
  - `savingTellsTheRegister`: bàn B1 Hỏng, rèm Mất → sổ đổi, sự kiện nguồn `CHECK` đúng mã đợt; hai phiếu; món khác không thêm sự kiện.
  - `alreadyBrokenGetsATicketToo`; `openTicketIsKept`; `foundFixedGoesBackToOk`.
  - `savingAgainOpensNoSecondTicket`; `twoStaffSaveTheSameRoom` (hai luồng: một 200, một 409 hoặc 200 không phiếu thừa).
  - `registerChangedMeanwhile`: đổi tình trạng, thêm món, bỏ món sau khi tải → 409, sổ và phiếu không đổi; tải lại rồi lưu → 200.
  - `noteRequiredForNewDamage`: hỏng mới thiếu ghi chú → 422; hỏng từ trước không cần.
  - `photos`: 11 ảnh → 422; ảnh của biên bản → 422; lưu lại giữ ảnh cũ → 200; sinh viên mở ảnh → 404.
  - `unreachableThenDone`; `roomEmptiesDuringTheRun`.
  - `submitAsksFirst`: còn phòng sót → 409 `ROOMS_LEFT` đúng số; `confirmed` → đợt bù đúng các phòng sót, sinh viên ở đó được báo; kiểm hết → không đợt bù.
  - `followUpHasNoFollowUp`; `submittedIsReadOnly`: lưu, không vào được, gửi lại → 409 `RUN_SUBMITTED`; xem lại vẫn thấy kết quả lúc kiểm dù sổ đã đổi tiếp.
  - `scheduleRunsAgainWhileTheFollowUpIsOpen`: đợt bù còn mở không chặn lượt sau.
  - `moneyStaysAtCheckOut`: kiểm ghi bàn hỏng → không hóa đơn, không `damage_charges`; trả phòng còn hỏng → 600.000; sửa xong rồi trả tốt → 0; kiểm ghi hỏng khi biên bản
    nhận còn hạn chưa nộp → tự chốt hỏng, trả phòng 0.
  - `roles`.
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4: Chạy lại** cùng `StaffTicketIT,RoomCheckJobIT,CapturePhotoIT,DamageChargeIT,RecordFromRegisterIT,
  AuditPointsIT,PermissionIT` → PASS.
- [ ] **Step 5: Commit** `feat(kiem-tra): kiểm từng phòng theo sổ, gửi kết quả và đợt kiểm bù`.

### Task 4: Web

**Files:**
- Create: `frontend/src/lib/roomCheck.ts` (nhãn), `pages/RoomChecksPage.tsx`, `pages/RoomCheckRunPage.tsx`, `components/CheckScheduleModal.tsx`,
  `components/CheckRoomDrawer.tsx`; test cùng tên cho hai trang và ngăn kiểm
- Modify: `api/types.ts`, `App.tsx`, `layouts/StaffLayout.tsx` (Vận hành, sau "Sửa chữa": `/room-checks` "Kiểm tra phòng") và test menu, `lib/asset.ts` (nguồn `CHECK` →
  "Kiểm tra định kỳ"), `lib/auditLabels.ts`, `pages/MaintenancePage.tsx`, `components/MaintenanceDrawer.tsx`, `components/InspectionForm.tsx` (xuất `uploadPhoto` để dùng lại)

- [ ] **Step 1: Viết test hỏng**:
  - Trang: tab Đợt kiểm hiện tiến độ "14/20", nhãn "Quá hạn"; tab Lịch: cán bộ không thấy nút tạo, sửa, tạm dừng; tạo lịch gửi đúng thân; ngày hôm nay bị khóa trong ô
    chọn ngày; `nextOn` null → "Chờ kỳ sau"; chạy lại lịch quá ngày thì hỏi ngày.
  - Trang đợt: lọc trạng thái; gửi khi còn phòng sót → hộp xác nhận nói rõ số phòng và "đợt kiểm bù 3 ngày"; đợt đã gửi không có nút.
  - Ngăn kiểm: đồ chung trước rồi từng giường, điền sẵn theo sổ; đổi sang Hỏng mà thiếu ghi chú → khóa nút Lưu; món có phiếu mở hiện `SC-…`; 409 `ASSETS_CHANGED` → tải lại, giữ
    lựa chọn của món không đổi, báo món đã đổi; lưu xong báo "Đã lưu, mở N phiếu sửa chữa" và danh sách phòng cập nhật.
  - Phiếu không có `reporterCode` → "Cán bộ KTX", không có "null —"; chi tiết có mã đợt kiểm.
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4:** `npm test`, `npx tsc -b`, `npm run build` → PASS.
- [ ] **Step 5: Commit** `feat(kiem-tra): trang Kiểm tra phòng, đợt kiểm và ngăn kiểm phòng`.

### Task 5: Demo, tài liệu, soát và thử tay

**Files:**
- Modify: `R__demo_data.sql`, `DemoSeedIT.java`, `docs/nghiep-vu/quy-tac.md`, `README.md`, `mobile/test/models_test.dart` (hoặc `maintenance_test.dart`)

- [ ] **Step 1: Test app**: danh sách có phiếu `reporterName` "Cán bộ KTX", `reporterCode` null, không thao tác → hiện được, không nút. Test này đạt ngay vì app không
  đổi; nó giữ cho app khỏi hỏng về sau.
- [ ] **Step 2: Viết test hỏng** `DemoSeedIT`: `demoRoomChecks_oneOpenRun` (đợt tòa A mở 02/11, hạn 06/11; 3 phòng đã kiểm, 1 không vào được; một món hỏng có phiếu);
  `demoRoomChecks_opensTomorrow` (lịch thứ hai `next_on` 04/11; tua 1 ngày → có đợt); nạp lại không nhân đôi, không đưa lịch về trạng thái cũ. Sửa `demoMaintenance_…` nếu phiếu
  mới làm lệch số đếm.
- [ ] **Step 3: Viết dữ liệu demo** → PASS. Ngày cho lịch thứ hai: 04/11, để ngay khi bắt đầu demo (03/11) sinh viên tòa đó đã có thông báo sau lượt tác vụ đầu.
- [ ] **Step 4: Tài liệu.** `quy-tac.md` mục "Kiểm tra phòng định kỳ (`KT`)", BR-KT-01 đến BR-KT-05 (lịch và báo trước; mở đợt, bỏ lượt; kiểm theo sổ và mở phiếu; gửi kết quả và
  đợt bù; không tính tiền), nguồn "đặc tả 23/12/2026"; sửa dòng sửa chữa cho phiếu cán bộ mở. README: một đoạn demo.
- [ ] **Step 5: Chạy cả ba bộ.** Backend một mình: `./mvnw -o verify -DforkCount=3 -DreuseForks=true`, đọc dòng BUILD; xong mới chạy web và app cùng lúc → PASS hết. Commit
  `docs(kiem-tra): dữ liệu demo, quy tắc nghiệp vụ và ghi chú demo`.
- [ ] **Step 6: Một người đọc mới soát cả nhánh**, kèm mục Review Focus; sửa lỗi nặng một lượt, mỗi lỗi có test hỏng trước, rồi chạy lại cả ba bộ.
- [ ] **Step 7: Thử tay** trên database riêng, web và điện thoại thật nếu còn cắm: tạo lịch → tua 1 ngày → thông báo trên điện thoại → kiểm phòng có món hỏng ở màn hẹp 375 px →
  phiếu trên app sinh viên → sửa xong → gửi kết quả → đợt bù. Thêm một lần nâng cấp bản sao database demo V28. Dọn mọi thứ tạo ra để thử.
