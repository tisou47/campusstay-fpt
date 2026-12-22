# Nhân viên theo khu, lịch trực, giao việc — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý gán cán bộ vào tòa và xếp ca; phiếu sửa chữa mới tự giao cho người của tòa đang trực; người nghỉ thì phiếu về hàng chờ.

**Architecture:** Package mới `staffing` giữ tòa và ca. Lớp mới `maintenance/TicketQueue` giữ mọi việc đổi người giữ hàng loạt (tự giao, trả, chuyển); `AccountService` và `staffing` gọi nó. Ai đang trực được tính lúc đọc, không lưu.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query. App Flutter không đổi.

**Spec:** `docs/superpowers/specs/2026-12-23-nhan-vien-theo-khu-design.md` (Leader duyệt 23/12/2026)

**Phân công:** phiên `campusstay-fpt-51` viết mã. Phiên điều phối duyệt từng việc, chạy lại toàn bộ test và thử tay.

## Global Constraints

- Nhánh viết mã `claude/nhan-vien-theo-khu-dev`, tách từ `claude/nhan-vien-theo-khu`. Commit bằng tisou47, không dòng ghi công, không push, không mở PR, không merge, không `git add` cả thư mục gốc.
- Mỗi test thấy đỏ đúng lý do trước khi viết mã. Thay đổi nhỏ nhất đủ đạt yêu cầu; không sửa mã không liên quan.
- Giờ theo `clock.instant()`, ngày và thứ theo giờ Việt Nam (`ClockConfig.ZONE`). Thứ: 1 = Thứ Hai … 7 = Chủ nhật.
- App 1.3.0: chỉ thêm API và thêm tham số không bắt buộc.
- Tòa không bao giờ là quyền: `take`, `assign`, `resolve` không kiểm tra tòa.
- Quyền xem: `DORM_STAFF`, `DORM_MANAGER`, `SUPER_ADMIN`. Quyền sửa: `DORM_MANAGER`, `SUPER_ADMIN` (như `MaintenanceService.manager()`).
- CSDL `campusstay_fpt` của người dùng không được đụng tới. Test dùng Testcontainers.

## Quyết định thêm

1. **Mẫu tuần có ngày bắt đầu.** Lưu mẫu ghi một bản có hiệu lực từ thứ Hai tuần này; tuần W dùng bản mẫu mới nhất có ngày bắt đầu ≤ W. Nhờ vậy tuần đã qua không đổi. Bảng khác mục 6 của đặc tả một chút, xem Việc 1.
2. **Chồng ca:** mẫu tuần kiểm tra vòng (đêm Chủ nhật với sáng thứ Hai của chính mẫu). Tuần sửa riêng kiểm tra trong tuần, với Chủ nhật tuần trước và thứ Hai tuần sau đang có hiệu lực. Sửa mẫu không xét lại các tuần sửa riêng: chồng ở đó vô hại vì chỉ dùng để biết có trực hay không.
3. Ca có giờ bắt đầu bằng giờ kết thúc bị từ chối. Hai ca nối nhau đúng giờ thì được.
4. **Sinh viên không thấy** dòng lịch sử `AUTO_ASSIGNED` và `RELEASED`: app 1.3.0 không có nhãn cho chúng. Khi phiếu còn `OPEN`, phía sinh viên trả `assigneeId`, `assigneeEmail` là null.
5. **Báo "chưa sửa xong"** (`reopen`, `reopenOrOpenByStaff`): người giữ còn làm được nghĩa là tài khoản đang mở và có `DORM_STAFF`, `DORM_MANAGER` hoặc `SUPER_ADMIN`. Không còn thì ghi `REOPENED`, rồi `RELEASED`, phiếu về `OPEN` không người giữ. Đã rời tòa nhưng còn làm việc thì phiếu vẫn về người đó.
6. Khóa tài khoản không xóa tòa và ca, để mở khóa là dùng lại được. Tài khoản bị khóa không hiện ở lịch, không tính vào cảnh báo.
7. Trả phiếu và chuyển việc chỉ xét phiếu `OPEN`, `IN_PROGRESS`. Không báo sinh viên: chuyển người giữ không đổi điều họ cần biết.
8. Trả hết về hàng chờ khi người đó đang trực thì lượt sau có thể giao lại cho họ. Màn hình nói rõ điều này.

## Khóa, để không kẹt và không sót

- Thứ tự luôn là **dòng `users` trước, dòng phiếu sau**.
- `take`, `assign`, `transfer`, `reopen`: `SELECT … FROM users WHERE id = ? AND enabled … FOR SHARE` cho người sẽ giữ phiếu, rồi mới khóa phiếu. Không còn dòng nào nghĩa là người đó không giữ được.
- Tự giao: khóa ứng viên bằng `FOR SHARE SKIP LOCKED`; tài khoản đang bị sửa thì bỏ qua, phút sau xét lại. Phiếu lấy bằng `FOR UPDATE SKIP LOCKED`.
- Gán tòa: `FOR UPDATE` dòng `users`, ghi tòa, rồi trả phiếu. `AccountService.lock` và `update` đã khóa dòng này sẵn.
- **Khóa ở một câu, đọc `staff_buildings` ở câu sau.** Gộp một câu thì PostgreSQL chờ khóa xong vẫn dùng bản cũ của bảng ghép.

## Hợp đồng API

Gốc `/api/v1/admin/staffing`. Giờ là `HH:mm`, tuần là ngày thứ Hai `YYYY-MM-DD`.

- `Shift = {weekday: 1..7, startsAt: "22:00", endsAt: "06:00"}`
- `GET ?week=2026-11-05` → `Board`. Ngày bất kỳ được đưa về thứ Hai của tuần đó; bỏ trống là tuần này.
  `Board = {week, editable, people: [Person], gaps: [{buildingId, buildingCode, kind: "NO_STAFF"|"NO_SHIFT"}]}`.
  `editable` = tuần chưa qua **và** người gọi có quyền sửa. `gaps` chỉ xét tòa `active`; `NO_SHIFT` là có người nhưng cả tuần không ca nào.
  `Person = {id, fullName|null, email, onDuty, heldTickets, buildings: [{id, code}], custom, shifts: [Shift], template: [Shift]}`.
  `onDuty` theo giờ hiện tại, không theo tuần đang xem. `shifts` là ca có hiệu lực của tuần đang xem; `custom` = tuần sửa riêng; `template` = mẫu đang dùng tuần này. Sắp theo tên rồi email.
- `GET /me` → `{buildings: [{id, code}]}`
- `PUT /{userId}/buildings` `{buildingIds: [..]}` → 204
- `PUT /{userId}/template` `{shifts: [Shift]}` → 204
- `PUT /{userId}/weeks/{monday}` `{shifts: [Shift]}` → 204 (danh sách rỗng = nghỉ cả tuần)
- `DELETE /{userId}/weeks/{monday}` → 204 (về mẫu)
- `POST /{userId}/tickets/transfer` `{toUserId: number|null}` → `{moved}`; null = trả về hàng chờ. Được cả khi `userId` đã bị khóa.
- Lỗi: 403 `FORBIDDEN`; 404 người không tồn tại hoặc không phải cán bộ, quản lý KTX; 409 `WEEK_PASSED`; 422 `SHIFTS_OVERLAP`, `SHIFT_INVALID` (thứ ngoài 1–7, giờ bằng nhau), `TOO_MANY_SHIFTS` (trên 21), `WEEK_NOT_MONDAY`, `BUILDING_INVALID` (không có hoặc ngừng dùng), `INVALID_ASSIGNEE` (chuyển cho người không giữ được, hoặc chính người đó). `message` là câu tiếng Việt hiện được ngay.

Tham số thêm, không bắt buộc:
- `GET /admin/maintenance-requests?myBuildings=true&mine=true`; `GET /admin/tasks?myBuildings=true`.
- `myBuildings`: chỉ tòa của người gọi; chưa gán tòa nào thì không lọc. `mine`: `assignee_id` là người gọi.
- Trang tổng quan: mục `MY_TICKETS` "Phiếu sửa chữa giao cho bạn", đếm `OPEN` và `IN_PROGRESS` của người gọi, đường dẫn `/maintenance?mine=true`, chỉ cho ba vai trò xem ở trên.

## Review Focus

- Khóa tài khoản, bỏ tòa đua với tự giao, bấm Nhận, giao tay: không phiếu nào nằm lại ở người đã bị khóa.
- Biên ca: đúng giờ bắt đầu là trực, đúng giờ kết thúc là hết; ca đêm Chủ nhật sang thứ Hai khi hai tuần dùng hai lịch khác nhau.
- Phiếu tự giao còn `OPEN`: sinh viên hủy được, không nhận thông báo, không thấy người giữ hay dòng lịch sử lạ.
- Tòa chưa gán ai: mọi test cũ của phiếu sửa chữa vẫn xanh mà không phải sửa.
- Đổi mẫu không làm đổi tuần đã qua.

## Việc 1: Máy chủ — tòa, ca, lịch

**Files:** tạo `V38__staffing.sql`, `staffing/{StaffingService,Shifts,AdminStaffingController}.java`; sửa `AuditTarget` nếu cần; test `staffing/{StaffingIT,ShiftsTest}`.

`V38`:
- `staff_buildings(user_id → users, building_id → buildings ON DELETE CASCADE, PRIMARY KEY (user_id, building_id))`
- `staff_schedules(id, user_id → users, week_start DATE CHECK thứ Hai, is_template BOOLEAN, UNIQUE (user_id, week_start, is_template))`
- `staff_shifts(id, schedule_id → staff_schedules ON DELETE CASCADE, weekday 1–7, starts_at TIME, ends_at TIME, CHECK khác nhau)`
- `maintenance_request_events.kind`: nới thành `VARCHAR(20)` (`AUTO_ASSIGNED` dài 13 ký tự, cột đang là 12) và thêm `AUTO_ASSIGNED`, `RELEASED` vào ràng buộc.

`Shifts` là mã thuần, không chạm CSDL: kiểm tra chồng ca, và "đang trực lúc này không" từ ca hiệu lực của tuần chứa hôm nay và tuần chứa hôm qua.

- [ ] Test đỏ cho đặc tả 5.1, 5.2, 5.5.1 và mọi mã lỗi ở trên; viết mã tới xanh. Sửa ca, sửa tòa đều ghi nhật ký (`STAFF_BUILDINGS_SET`, `STAFF_SHIFTS_SET`, `STAFF_WEEK_RESET`). Commit.

## Việc 2: Máy chủ — giao, trả, chuyển phiếu

**Files:** tạo `maintenance/{TicketQueue,MaintenanceAssignJob}.java`; sửa `MaintenanceService`, `AdminMaintenanceController`, `AccountService`, `StaffTaskService`, `StaffTaskController`, `DashboardService`, `staffing/*`; test `maintenance/{TicketQueueIT,TicketQueueRaceIT}`, thêm vào test của tài khoản, việc cần làm, tổng quan.

`TicketQueue`: `int assignWaiting(Instant now)`, `int release(long userId, Long buildingId /* null = mọi tòa */)`, `int transfer(long fromUserId, Long toUserId)`. Mỗi phiếu đổi người có một dòng lịch sử và một dòng nhật ký (`MAINTENANCE_AUTO_ASSIGNED`, `MAINTENANCE_RELEASED`, `MAINTENANCE_ASSIGNED`). Tự giao và trả phiếu do hệ thống có `actor_id` null; do quản lý bấm thì là quản lý.

- [ ] Test đỏ cho đặc tả 5.3, 5.4, 5.6, quyết định 4–8, và bốn cuộc đua: tự giao với Nhận, với sinh viên hủy, với khóa tài khoản, và giao tay với khóa tài khoản. Viết mã tới xanh. Commit.

**Dừng ở đây, báo phiên điều phối: mã commit, số test, điều chưa chắc.** Không chờ duyệt, làm tiếp Việc 3.

## Việc 3: Web

**Files:** tạo `pages/StaffingPage.tsx`, `components/StaffingDrawer.tsx`; sửa `StaffLayout` (mục "Nhân viên và lịch trực" ở Vận hành, `/staffing`), `App.tsx`, `MaintenancePage`, `TasksPage`, `api/types.ts`, `lib/{maintenance,auditLabels}.ts`; test đi kèm từng trang.

- Lịch: nút tuần trước, tuần này, tuần sau; mỗi người một dòng; ô mỗi ngày ghi `08:00–16:00`, ca đêm ghi `22:00–06:00 (hôm sau)`; nhãn "Đang trực", "Tuần sửa riêng"; cảnh báo tòa thiếu người ở đầu trang. Ở 375 px bảng cuộn ngang trong khung, cả trang không cuộn ngang.
- Ngăn sửa: tòa; ca của mẫu hoặc của tuần đang xem; "Trở về mẫu"; chuyển việc kèm câu ở quyết định 8. Tuần đã qua hoặc không có quyền thì chỉ xem.
- Lưu một phần không đóng ngăn và không xóa phần khác đang sửa dở. Lỗi giữ nguyên chữ đã nhập.
- Sửa chữa, Việc cần làm: "Tòa của tôi" là lựa chọn đầu trong ô Tòa, chỉ hiện và mở sẵn khi người đó có tòa; tải `/staffing/me` lỗi thì hiện mọi tòa. Sửa chữa có ô chọn "Phiếu của tôi", đọc từ `?mine=true`; đang bật `mine` thì không mở sẵn "Tòa của tôi", để số ở trang tổng quan khớp danh sách.
- Phiếu `OPEN` có người giữ: ngăn chi tiết ghi "Người giữ: … (chưa nhận)". Nhãn lịch sử: "Tự giao theo ca trực", "Trả về hàng chờ".

- [ ] Test đỏ, viết mã, `tsc -b`, `vitest run`, `build` đạt. Commit.

## Việc 4: Dữ liệu demo và tài liệu

**Files:** `R__demo_data.sql`, `docs/nghiep-vu/quy-tac.md` (nhóm BR-NV), `README.md`, `docs/demo/kich-ban-demo.md`, mục 6 của đặc tả theo quyết định 1.

- Demo: `quay@campusstay.test` ca sáng 06:00–14:00 và thêm `quay2@campusstay.test` ca chiều 14:00–22:00, cả bảy ngày, mỗi người một tòa; mẫu bắt đầu `2026-01-05`. Nạp lại không ghi đè tòa, ca đã sửa.

- [ ] `DemoSeedIT`, `DemoScriptIT` xanh. Commit. Chạy đủ test máy chủ một lần, báo phiên điều phối.

## Việc 5: Nghiệm thu (phiên điều phối)

- [ ] Đọc toàn bộ diff theo Review Focus; thử phá mã để chắc test bắt được.
- [ ] Ghép vào `claude/nhan-vien-theo-khu`; chạy đủ test máy chủ, web, app.
- [ ] Nâng cấp bản sao CSDL từ V28; thử tay các luồng chính ở 1366 và 375 px.
