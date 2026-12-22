# Module chấm dứt ở giữa kỳ — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý ra quyết định buộc một sinh viên đang ở phải rời trước một ngày; sinh viên thấy và trả phòng theo luồng có sẵn; ai quá hạn
thì được nhắc và vào danh sách buộc rời.

**Architecture:** Bảng `terminations` gắn với lượt ở, trạng thái tính ra khi đọc. Package mới `termination` lo ra, hủy, liệt kê, nhắc. Hai câu
hỏi "sinh viên này có quyết định còn hiệu lực không" và "lý do rời của lượt ở này là gì" nằm trong `StayService`, mọi luồng khác hỏi ở đó.
Đơn kỳ sau bị hủy ngay lúc ra quyết định, nên các việc chuyển kỳ, quá hạn không phải sửa.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query (vitest); Flutter.

**Spec:** `docs/superpowers/specs/2026-12-22-cham-dut-giua-ky-design.md`

## Global Constraints

- Nhánh `claude/cham-dut-giua-ky`; commit bằng tài khoản git hiện có (tisou47), không thêm dòng ghi công. Không push, không merge.
- Không `git add` cả thư mục gốc: các ảnh `docs/ho-so/anh-so-sanh/r*.png` không thuộc việc này.
- Lý do: `DISCIPLINE` "Kỷ luật", `SCHOOL` "Từ phía nhà trường". Không nhận `VOLUNTARY`.
- Trạng thái: `OPEN` "Chờ rời", `OVERDUE` "Quá hạn", `LEAVING` "Đang quyết toán", `LEFT` "Đã rời", `CANCELLED` "Đã hủy".
- Còn hiệu lực = `cancelled_at IS NULL` và lượt ở thuộc `BookingStatuses.STAYING_SQL`. Quá hạn = `leave_by < stays.today()` và lượt ở
  `CHECKED_IN` hoặc `OVERSTAY`. Mọi giờ dùng đồng hồ nghiệp vụ (`clock`, `stays.today()`).
- Ghi chú và lý do hủy 10–500 ký tự sau khi cắt khoảng trắng.
- Lỗi: 409 `INVALID_STATE`; 409 `ALREADY_TERMINATED` "Sinh viên này đang có quyết định rời ký túc xá"; 422 `LEAVE_BY_INVALID` "Hạn rời phải
  từ hôm nay đến ngày kết thúc kỳ"; 409 `TERMINATION_OPEN` "Sinh viên đang có quyết định phải rời ký túc xá"; 409 `TERMINATION_CLOSED`
  "Quyết định đã hủy hoặc sinh viên đã trả phòng, hãy tải lại".
- Thứ tự khóa: sinh viên (`FOR UPDATE`) → đơn kỳ sau theo `id`, kể cả `EXPIRED` → lượt ở hiện tại → lượt ở kỳ sau.
- Tiền kỳ sau hoàn 100% của phần đã trả, đúng một lần. App 1.3.0 phải chạy tiếp: chỉ thêm trường vào phản hồi.

## Review Focus

1. Tiền kỳ sau về đúng lúc hoặc sau khi ra quyết định: đơn đã hết hạn không sống lại, tiền vào chờ hoàn
   → `latePaymentDoesNotRestoreTheApplication` (Task 2).
2. Kỳ sau đã xếp giường rồi quản lý đổi sang phòng đắt hơn, chưa trả chênh lệch: chỉ hoàn phần đã trả
   → `assignedNextTermRefundsOnlyWhatWasPaid` (Task 2).
3. Hai quản lý bấm cùng lúc, hoặc bấm hai lần: một quyết định, tiền hoàn một lần → `twoManagersAtOnce` (Task 2).
4. Nhân viên KTX (không có quyền chọn lý do nhà trường) trả phòng hộ cho quyết định `SCHOOL`; màn hình cũ gửi lý do khác hoặc không gửi
   → `staffCheckOutUsesTheDecisionsReason` (Task 3).
5. Sinh viên trả phòng đúng ngày hạn, và hạn trùng ngày kết thúc kỳ: không bị báo quá hạn, không bị nhắc, hoàn 0 đồng, không lỗi
   → `leavingOnTheLastDayIsNotOverdue` (Task 4).

---

### Task 1: Ra, liệt kê và hủy quyết định

**Files:**
- Create: `backend/src/main/resources/db/migration/V31__terminations.sql`
- Create trong `backend/src/main/java/vn/edu/fpt/campusstay/termination/`: `TerminationService.java`, `AdminTerminationController.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/termination/TerminationIT.java` (extends `OperationsTestBase`; bảng mới bị xóa theo
  `bookings ... CASCADE` nên không sửa lớp nền)

**Interfaces — Produces:**
- Bảng theo spec §5.1: `reason VARCHAR(20)` có CHECK, `note VARCHAR(500)`, `cancel_reason VARCHAR(500)`; chỉ mục
  `ux_terminations_booking` duy nhất trên `booking_id WHERE cancelled_at IS NULL`.
- `record CreateRequest(@NotNull Long bookingId, @NotNull @Pattern(regexp = "DISCIPLINE|SCHOOL") String reason, @NotNull String note,
  @NotNull LocalDate leaveBy)`; `record CancelRequest(@NotNull String reason)`
- `record TerminationView(long id, long bookingId, String studentCode, String fullName, String termName, String room, String bedLabel,
  String reason, String note, LocalDate leaveBy, String status, String createdBy, Instant createdAt, String cancelledBy, Instant cancelledAt,
  String cancelReason)`; tên người = họ tên, không có thì email (như `AnnouncementService`).
- `TerminationView create(CreateRequest)`, `TerminationView cancel(long id, String reason)`,
  `PageResult<TerminationView> list(String status, int page, int size)`; `status` là một trong năm trạng thái hoặc null; quá hạn trước, rồi chờ
  rời theo hạn gần nhất, rồi còn lại mới nhất trước.
- Lớp controller `hasAnyRole('DORM_STAFF', 'DORM_MANAGER')`, `POST` chỉ `hasRole('DORM_MANAGER')`. Tạo → 201.

- [ ] **Step 1: Viết test hỏng** `TerminationIT`:
  - `managerDecides`: 201, `status == "OPEN"`, ghi chú đã cắt khoảng trắng; một dòng `notifications` tiêu đề "Quyết định rời ký túc xá", nội
    dung có hạn `dd/MM/yyyy`, lý do, ghi chú; audit `TERMINATION_CREATE` trên lượt ở.
  - `rejectsBadInput`: `VOLUNTARY` → 400; ghi chú 9 và 501 ký tự → 422; hạn hôm qua và sau ngày kết thúc kỳ một ngày → 422
    `LEAVE_BY_INVALID`; hạn hôm nay và đúng ngày kết thúc kỳ → 201.
  - `onlyACheckedInStay`: `ASSIGNED`, `OVERSTAY`, `CHECKOUT_PENDING`, `CHECKED_OUT` → 409 `INVALID_STATE`; lượt không có → 404.
  - `oneOpenDecisionPerStay`: lần hai → 409 `ALREADY_TERMINATED`; hủy rồi ra lại → 201.
  - `statusFollowsTheStay`: `OPEN` → qua ngày hạn `OVERDUE` → `CHECKOUT_PENDING` `LEAVING` → `CHECKED_OUT` `LEFT`; lọc theo từng trạng thái.
  - `cancelOnlyBeforeCheckOut`: `CHECKED_IN`, `OVERSTAY` → 200 `CANCELLED`, có thông báo, audit `TERMINATION_CANCEL`; `CHECKOUT_PENDING` hoặc đã
    hủy → 409 `TERMINATION_CLOSED`.
  - `roles`: nhân viên xem được, tạo và hủy → 403; kế toán, sinh viên → 403 mọi đường.
- [ ] **Step 2: Chạy, thấy hỏng.** `bash "$TMP/it.sh" t1 TerminationIT` → FAIL (404 mọi đường).
- [ ] **Step 3: Viết migration, dịch vụ, controller.** `create` khóa theo thứ tự ở Global Constraints; bước kỳ sau để Task 2.
- [ ] **Step 4: Chạy lại** → PASS.
- [ ] **Step 5: Commit** `feat(cham-dut): ra, liệt kê và hủy quyết định rời ký túc xá`.

### Task 2: Xử lý kỳ sau và chặn các luồng khác

**Files:**
- Modify: `operations/StayService.java`, `registration/RegistrationService.java`, `roomchange/RoomChangeService.java`,
  `termination/TerminationService.java`, `AdminTerminationController.java`
- Test: `termination/TerminationNextTermIT.java` và `termination/TerminationBlocksIT.java`, đều extends `OperationsTestBase`
  (`PaymentTestBase` chỉ dùng được trong package `registration`; đơn và hóa đơn kỳ sau dựng bằng SQL, tiền về qua webhook như `PaymentIT`)

**Interfaces — Produces:**
- `StayService`: `public boolean terminationOpen(long studentId)`; `public void requireNoTermination(long studentId)` (409);
  `public Settlement releaseUnused(long bookingId, String reason, boolean write)`: lượt `ASSIGNED` → `CANCELLED`, hoàn 100%.
  `leaveUnused` nhận thẳng `int percent` thay cho tự tra, hai chỗ gọi cũ truyền tỷ lệ như hiện nay.
- `RegistrationService`: `record NextTerm(long applicationId, String termName, String status, Long bookingId, BigDecimal refund)`;
  `List<NextTerm> laterTerms(long studentId, LocalDate afterStart)` (chỉ đọc);
  `List<NextTerm> cancelLaterTerms(long studentId, LocalDate afterStart, String reason)`.
- `GET /admin/terminations/preview?bookingId` → `{nextTerms: [NextTerm]}`, chỉ quản lý.

**Cách làm:** khóa mọi đơn có kỳ bắt đầu sau `afterStart`. `PENDING_PAYMENT` còn hạn và `PAID_WAITING_ALLOCATION` đi qua `cancel(app, …)` có sẵn
(tiền về qua `refund_due`). `ALLOCATED`: `releaseUnused` (tiền về qua bảng `refunds`), rồi đặt đơn `CANCELLED` **mà không** gọi
`cancelForApplication`, nếu không tiền hoàn hai lần. Đơn quá hạn giữ chỗ bỏ qua: việc dọn có sẵn chuyển nó sang hết hạn. Lượt kỳ sau không còn
`ASSIGNED` → 409 `INVALID_STATE` "Sinh viên đã nhận phòng kỳ sau, hãy ra quyết định cho lượt ở đó", không ghi gì.

- [ ] **Step 1: Viết test hỏng** `TerminationNextTermIT`:
  - `pendingAndPaidApplicationsAreCancelled`: đơn chưa trả → hủy, không khoản hoàn; đơn đã trả 3.000.000 → hủy, chờ hoàn 3.000.000.
  - `assignedNextTermIsReleased`: lượt và đơn kỳ sau `CANCELLED`, tổng tiền hoàn (`refund_due` + `refunds`) đúng 3.000.000 với cả hai lý do.
  - `assignedNextTermRefundsOnlyWhatWasPaid`: kỳ sau đổi R4 → R2, hóa đơn `ROOM_DIFF` 1.200.000 chưa trả → hoàn 3.000.000, hóa đơn đó
    `CANCELLED`.
  - `sameBedRenewalNeverRollsOver`: gia hạn đúng giường, ra quyết định, chạy việc hằng ngày tới 05/01/2027 → lượt cũ `OVERSTAY`, không lượt mới.
  - `latePaymentDoesNotRestoreTheApplication`: đơn hết hạn, ra quyết định, tiền về → `LATE_PAYMENT_HOLD`.
  - `previewChangesNothing`: cùng số tiền với lúc ghi thật, và trạng thái mọi bảng không đổi.
  - `cancelKeepsNextTermCancelled`: hủy quyết định → đơn kỳ sau vẫn hủy, sinh viên đăng ký lại được.
  - `twoManagersAtOnce`: hai luồng cùng `POST` → một 201, một 409; một khoản hoàn.
  - `alreadyMovedIntoTheNextTerm`: → 409, không ghi gì.
- [ ] **Step 2: Viết test hỏng** `TerminationBlocksIT`: đăng ký mới, gia hạn → 409 `TERMINATION_OPEN`; xin đổi phòng, mời, nhận lời mời, duyệt đơn,
  chuyển giường → 409 `TERMINATION_OPEN` (với người gửi và người được mời); việc dọn đổi phòng hủy đơn đang mở; hủy quyết định rồi thì mọi
  đường mở lại; người đã `CHECKED_OUT` đăng ký được.
- [ ] **Step 3: Chạy, thấy hỏng.** `bash "$TMP/it.sh" t2 TerminationNextTermIT,TerminationBlocksIT` → FAIL.
- [ ] **Step 4: Viết code.** Chặn ở: `RegistrationService.create` (sau `ALREADY_APPLIED`), `settleLate` (có quyết định thì coi như hết suất),
  `RoomChangeService.requireEligible`, `StayService.transfer` và `swap` (sau khi khóa), điều kiện dọn trong `RoomChangeService.expire`. Thông báo cho
  sinh viên thêm câu kể các đơn kỳ sau bị hủy; giá trị sau của `TERMINATION_CREATE` có `nextTerms`.
- [ ] **Step 5: Chạy lại** cùng các lớp cũ dễ vỡ: `RenewalIT,PaymentIT,ReviewFixesIT,SwapIT,TransferIT,StudentRoomChangeIT,AdminRoomChangeIT,
  RoomChangeExpireIT,CheckOutIT,JobsIT` → PASS.
- [ ] **Step 6: Commit** `feat(cham-dut): hủy đơn kỳ sau và chặn đăng ký, đổi phòng khi có quyết định`.

### Task 3: Lý do rời theo quyết định

**Files:**
- Modify: `operations/StayService.java`, `selfservice/CheckoutReviewService.java`
- Test: `termination/TerminationCheckOutIT.java` (extends `SelfServiceTestBase`)

**Interfaces — Produces:**
- `StayService.leaveReason(Locked b, LocalDate leaveDate, LeaveReason given)` trả lý do phải dùng, **thay** `requireLeaveReason` ở cả năm chỗ gọi:
  còn ngày và lượt ở có quyết định → lý do của quyết định, không xét quyền; còn lại như cũ. Giá trị trả về đi vào `basis(...)`.
- `BookingView` thêm hai trường cuối `String terminationReason, LocalDate leaveBy` (LEFT JOIN trong `BOOKING_SELECT`).

- [ ] **Step 1: Viết test hỏng**:
  - `staffCheckOutUsesTheDecisionsReason`: quyết định `SCHOOL`, nhân viên trả hộ, gửi `VOLUNTARY` hoặc không gửi lý do → 200, bảng kê
    `leaveReason == "SCHOOL"`, hoàn 100% số ngày còn lại; xem trước ra cùng số.
  - `reviewAfterSelfCheckOutUsesIt`: sinh viên tự trả, nhân viên xem trước và xác nhận, sinh viên đồng ý → quyết toán `DISCIPLINE`, hoàn 0.
  - `lockedAfterTheReviewToo`: đổi `REFUND_PERCENT_DISCIPLINE` = 20 → quyết toán theo 20%.
  - `withoutADecisionNothingChanges`: nhân viên chọn `SCHOOL` → 403; không gửi lý do → 422.
- [ ] **Step 2: Chạy, thấy hỏng.** `bash "$TMP/it.sh" t3 TerminationCheckOutIT` → FAIL.
- [ ] **Step 3: Viết code.**
- [ ] **Step 4: Chạy lại** cùng `LeaveReasonIT,CheckOutIT,CheckoutReviewIT,SelfCheckOutIT,DisputeIT,OverstaySettlementIT` → PASS.
- [ ] **Step 5: Commit** `feat(cham-dut): trả phòng dùng lý do của quyết định`.

### Task 4: Quá hạn và phần sinh viên đọc

**Files:**
- Create: `termination/TerminationReminderJob.java` (`DailyJob`, tên `TERMINATION_REMINDER`)
- Modify: `operations/StayService.java` (`forcedCheckouts`), `selfservice/MyStaysService.java`
- Test: `termination/TerminationOverdueIT.java`; bổ sung `selfservice/MyStaysIT.java`

**Interfaces — Produces:**
- `StayView` thêm trường cuối `Termination termination`; `record Termination(String reason, String note, LocalDate leaveBy, boolean overdue)`; null khi
  không có quyết định còn hiệu lực.
- `run(day)`: lượt `CHECKED_IN` có `leave_by < day` → `notifications.notify(…, "Bạn đã quá hạn rời ký túc xá", …)`, trả một dòng báo cáo có số người.

- [ ] **Step 1: Viết test hỏng**:
  - `leavingOnTheLastDayIsNotOverdue`: `leaveBy` = 31/12/2026; ngày 31/12 → không nhắc, `overdue == false`, không trong danh sách buộc rời, trả
    phòng được, hoàn 0.
  - `remindsOncePerDayUntilTheyLeave`: tua ba ngày sau hạn → ba thông báo; chạy lại cùng ngày không thêm; trả phòng → dừng.
  - `overstayTakesOver`: lượt thành `OVERSTAY` → chỉ còn lời nhắc quá hạn trả phòng.
  - `forcedListHasEachStayOnce`: người quá hạn có trong `/admin/forced-checkouts`; người vừa thôi học vừa quá hạn chỉ một dòng; người còn hạn
    không có; số ở Tổng quan khớp.
  - `studentSeesTheDecision` (`MyStaysIT`): đủ bốn trường; hủy hoặc đã `CHECKED_OUT` → null.
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4: Chạy lại** cùng `DashboardTodoIT,OverstayJobIT,JobsIT,MyStaysIT` → PASS.
- [ ] **Step 5: Commit** `feat(cham-dut): nhắc khi quá hạn rời, hiện quyết định cho sinh viên`.

### Task 5: Web quản lý và Quầy KTX

**Files:**
- Create: `frontend/src/lib/termination.ts` (nhãn, màu trạng thái), `components/TerminationFormModal.tsx`, `components/TerminationDrawer.tsx`,
  `pages/TerminationsPage.tsx`, `pages/TerminationsPage.test.tsx`
- Modify: `App.tsx`, `layouts/StaffLayout.tsx` (Vận hành, ngay sau "Đổi phòng": `/terminations` "Buộc rời", `DORM_STAFF` và `DORM_MANAGER`),
  `api/types.ts`, `components/StayModals.tsx`, `components/RoomCheckDrawer.tsx`, `pages/FrontDeskPage.tsx`, nhãn kiểm toán `auditLabels.ts`
- Test: các file test cạnh những file trên

- [ ] **Step 1: Viết test hỏng**:
  - Trang: năm trạng thái và bộ lọc; nhân viên không thấy "Ra quyết định" và "Hủy quyết định".
  - Hộp ra quyết định: tìm qua `/admin/front-desk?q=`, chỉ chọn được lượt `CHECKED_IN`; hiện đơn kỳ sau bị hủy và tiền hoàn; chọn Kỷ luật thì
    hiện câu nhắc ghi vi phạm; hỏi lại rồi mới `POST` đúng thân; lỗi máy chủ hiện và giữ nội dung đã nhập.
  - Hộp hủy: bắt buộc lý do, có câu "Đơn kỳ sau đã hủy không được khôi phục".
  - Trả lời về trễ không mở lại ngăn đã đóng; ghi chú là chuỗi dài không dấu cách thì ngắt dòng (`overflowWrap: 'anywhere'`).
  - Hộp trả phòng và ngăn kiểm phòng: lượt ở có `terminationReason` → ô lý do điền sẵn, khóa, và nút tính quyết toán bấm được ngay, kể cả
    nhân viên với `SCHOOL`; lượt không có thì như cũ.
  - Thẻ buộc rời: cột "Vì sao" hiện Bảo lưu, Thôi học, "Quá hạn rời dd/MM/yyyy"; đổi câu mô tả và câu khi trống cho khớp.
- [ ] **Step 2: Chạy, thấy hỏng** (`npx vitest run` các file trên) → **Step 3: Viết code** → **Step 4:** chạy lại, `npm run build` → PASS.
- [ ] **Step 5: Commit** `feat(cham-dut): trang Buộc rời và lý do khóa ở Quầy KTX`.

### Task 6: Web và app sinh viên

**Files:**
- Modify web: `api/types.ts` (`MyStay.termination`), `pages/student/nextStep.ts`, `pages/student/MyRoomPage.tsx`
- Modify app: `mobile/lib/models.dart`, `next_step.dart`, `screens/room.dart`, `labels.dart`
- Test: `nextStep.test.ts`, `StudentPages.test.tsx`; `mobile/test/next_step_test.dart`, `models_test.dart`, `room_test.dart`

**Quyết định của kế hoạch:** trang chủ dùng thẻ "Việc tiếp theo" sẵn có thay cho một khung mới; quyết định đứng đầu, trước cả quá hạn trả phòng.
Trả phòng chỉ làm được trên app hoặc tại quầy, nên web ghi câu đó thay cho nút.

- [ ] **Step 1: Viết test hỏng**:
  - `nextStep`: "Bạn phải rời ký túc xá trước hết ngày dd/MM/yyyy"; quá hạn: "Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay"; đang
    `CHECKOUT_PENDING` hoặc `CHECKOUT_REVIEW` thì về bước như cũ.
  - Màn phòng: khung cảnh báo (quá hạn thì màu lỗi) có hạn, lý do, ghi chú; app có nút Trả phòng và ẩn nút Đổi phòng.
  - App đọc được phản hồi không có trường `termination` (máy chủ cũ).
  - Màn 320 px, ghi chú 500 ký tự liền: không tràn (`small_screen_test.dart`).
- [ ] **Step 2: Chạy, thấy hỏng** → **Step 3: Viết code** → **Step 4:** `npx vitest run src/pages/student`, `flutter test`, `flutter analyze` → PASS.
- [ ] **Step 5: Commit** `feat(cham-dut): sinh viên thấy quyết định trên web và app`.

### Task 7: Demo, tài liệu, soát và thử tay

**Files:**
- Modify: `R__demo_data.sql`, `DemoSeedIT.java`, `docs/nghiep-vu/quy-tac.md`, `README.md`

- [ ] **Step 1: Viết test hỏng** `DemoSeedIT.demoTermination_oneOpen`: đúng một quyết định, của `sv024`, `DISCIPLINE`, hạn 10/11/2026, trạng thái
  `OPEN` theo giờ demo; nạp lại không nhân đôi. `sv024` chưa dùng trong kịch bản nào.
- [ ] **Step 2: Viết dữ liệu demo**, chỉ chèn khi bảng còn trống và `sv024` còn `CHECKED_IN` Fall2026 → PASS.
- [ ] **Step 3: Tài liệu.** `quy-tac.md` mục "Chấm dứt ở giữa kỳ (`CD`)", BR-CD-01 đến BR-CD-05 (ra quyết định; kỳ sau; các luồng bị chặn; lý do rời;
  quá hạn và hủy), nguồn "Leader 22/12/2026"; sửa BR-HOAN-07 và BR-NP-11 cho khớp. README: một đoạn demo.
- [ ] **Step 4: Chạy cả ba bộ.** Backend một mình: `./mvnw -o verify -DforkCount=3 -DreuseForks=true`; xong mới chạy web (`npm test`, `npm run build`) và app
  (`flutter test`, `flutter analyze`) → PASS hết. Commit `docs(cham-dut): dữ liệu demo, quy tắc nghiệp vụ và ghi chú demo`.
- [ ] **Step 5: Một người đọc mới soát cả nhánh**, kèm mục Review Focus; sửa lỗi nặng một lượt, mỗi lỗi có test hỏng trước.
- [ ] **Step 6: Thử tay** trên database riêng, web và điện thoại thật nếu còn cắm: đủ kịch bản ở spec §6, gồm một sinh viên có đơn kỳ sau đã xếp giường.
  Dọn mọi thứ tạo ra để thử.
