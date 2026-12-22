# Ngày gia đình — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý công bố ngày gia đình theo tòa và khung giờ; sinh viên đăng ký người thân; quầy ghi khách vào, ra; tên khách tự xóa.

**Architecture:** Package `familyday` ở máy chủ. Mọi thay đổi khóa dòng `family_days` trước rồi mới đếm và ghi. Trạng thái ngày và khách tính lúc đọc.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query; Flutter.

**Spec:** `docs/superpowers/specs/2026-12-23-ngay-gia-dinh-design.md` (Leader duyệt 23/12/2026)

## Global Constraints

- Nhánh `claude/ngay-gia-dinh`, giao diện ở `claude/ngay-gia-dinh-giao-dien`. Commit bằng tisou47, không dòng ghi công, không push, không `git add` cả thư mục gốc.
- Mỗi test thấy đỏ đúng lý do trước khi viết mã. Giờ theo `clock.instant()`, ngày theo giờ Việt Nam.
- App 1.3.0: chỉ thêm API.
- Không ghi tên khách vào nhật ký hay thông báo.
- `GUEST_KEEP_DAYS`: INTEGER, REGISTRATION, 90, 30–365. Nhãn "Số ngày giữ tên người thân sau ngày gia đình".
- Phiên bản thông báo dữ liệu đổi từ `2026-12` thành `2026-12-2`.

## Quyết định thêm

- Khóa dòng ngày là đủ cho số chỗ, đăng ký trùng, hủy và ghi vào; không khóa sinh viên hay khung giờ như đặc tả 6.2 viết.
- Giờ của khung gửi lên dạng `HH:mm`, máy chủ ghép với ngày, nên khung không thể sang ngày khác.
- Sinh viên thấy ngày từ hôm nay trở đi, và ngày đã qua nếu người thân còn ở trong.
- "Còn ở KTX" tại quầy tính cả lượt đang chờ trả phòng. Đăng ký mới thì chỉ `CHECKED_IN`, `OVERSTAY`.
- Tại đúng giờ kết thúc: khách trong thành "Quá giờ", khách chưa tới thành "Không đến", không ghi vào được nữa.

## Hợp đồng API

Thời điểm là chuỗi ISO UTC, ngày là `YYYY-MM-DD`.

- `GET /me/family-days` → `[StudentDay]`, ngày gần nhất trước.
  `StudentDay = {id, title, area, note|null, heldOn, buildingCodes: [string], registrationClosesAt, maxGuests, cancelReason|null, canRegister, slots: [{id, startsAt, endsAt, remaining}], registration: {slotId, startsAt, endsAt, canCancel, guests: [{id, fullName|null, relationship|null, birthYear|null, status}]} | null}`.
  Ngày đã hủy chỉ hiện với người đã đăng ký, `cancelReason` khác null.
- `POST /me/family-days/{id}/registration` `{slotId, guests: [{fullName, relationship, birthYear}]}` → 201 `StudentDay`.
- `DELETE /me/family-days/{id}/registration` → 200 `StudentDay`.
- `GET /admin/family-days?page=0&size=20` → `PageResult<Day>`, ngày mới nhất trước. `GET /admin/family-days/{id}` → `Day`.
  `Day = {id, title, area, note|null, heldOn, buildingCodes, registrationClosesAt, maxGuests, status: UPCOMING|ENDED|CANCELLED, cancelReason|null, createdBy, createdAt, canCancel, slots: [{id, startsAt, endsAt, capacity, registered, arrived, inside, overdue, noShow}]}`. `UPCOMING` gồm cả ngày đang diễn ra; `inside` gồm cả `overdue`; `arrived` gồm cả người đã ra.
- `POST /admin/family-days` `{title, area, note?, buildingIds, heldOn, registrationClosesAt, maxGuests, slots: [{startsAt: "09:00", endsAt: "11:00", capacity}]}` → 201 `Day`.
- `POST /admin/family-days/{id}/cancel` `{reason}` (10–500) → `Day`.
- `GET /admin/family-days/{id}/guests?q=&slotId=&status=&page=0&size=50` → `PageResult<Guest>`.
  `Guest = {id, fullName|null, relationship|null, birthYear|null, studentCode, studentName, room|null, slotId, startsAt, endsAt, status, checkedInAt|null, checkedOutAt|null, canCheckIn}`. `status`: `NOT_ARRIVED`, `INSIDE`, `OVERDUE`, `LEFT`, `NO_SHOW`. `room` dạng `DOM_A-101`.
- `POST /admin/family-day-guests/{id}/check-in` `{identityChecked: true}`, `/check-out`, `/undo-check-in` → `Guest`.
- Lỗi: 409 `SLOT_FULL` (`details.remaining`), `ALREADY_REGISTERED`, `REGISTRATION_CLOSED`, `FAMILY_DAY_CANCELLED`, `FAMILY_DAY_STARTED`, `FAMILY_DAY_ENDED`, `NOT_IN_SLOT_TIME`, `STUDENT_LEFT`, `GUEST_STATE_CHANGED`; 422 `ADULT_REQUIRED`, `TOO_MANY_GUESTS`, `BIRTH_YEAR_INVALID`, `SLOTS_INVALID`, `REGISTRATION_CLOSES_INVALID`. `message` luôn là câu tiếng Việt hiện được ngay.

## Chữ thông báo dữ liệu (web và app)

Thêm vào cuối đoạn "KTX giữ gì", trước dấu chấm: `; họ tên, quan hệ và năm sinh của người thân bạn đăng ký ngày gia đình (tự xóa sau 90 ngày)`.

## Review Focus

- Hai sinh viên giành chỗ cuối; hủy rồi đăng ký lại khi khung vừa đầy.
- Hai quầy ghi cùng một khách; ghi vào đua với hủy ngày.
- Đúng từng mốc giờ, và khách ở lại qua nửa đêm.
- Tên khách lọt vào nhật ký, thông báo hoặc còn lại sau khi ẩn danh.
- Sinh viên tòa khác hay đã rời thấy hoặc đăng ký được; nhân viên công bố được.

## Việc 1: Máy chủ

**Files:** tạo `V37__family_days.sql`, `familyday/{FamilyDayService,StudentFamilyDayService,FamilyDayGuests,AdminFamilyDayController,StudentFamilyDayController,GuestOverdueJob,GuestPurgeJob}.java`; sửa `SettingKey`, `AuditTarget`, `PersonalDataExport`, `PrivacyService`, `StudentUsage`; test `familyday/{FamilyDayIT,StudentFamilyDayIT,GuestDeskIT,FamilyDayRaceIT,GuestJobsIT}`.

- [ ] Test đỏ cho từng mục 5.1–5.6 của đặc tả, rồi viết mã tới xanh. Commit.

## Việc 2: Web và app (chạy song song, theo hợp đồng API)

**Files:** `FamilyDaysPage.tsx`, `FamilyDayDeskTab.tsx`, `student/FamilyDayCard.tsx`, `lib/{auditLabels,settingLabels}.ts`, `PrivacyCard.tsx`, menu và đường dẫn; `mobile/lib/screens/{family_day,privacy}.dart`.

- [ ] Test đỏ, viết mã, `tsc`, `vitest`, `build`, `flutter analyze`, `flutter test` đạt. Commit.

## Việc 3: Ghép, tài liệu, thử tay

- [ ] Ghép nhánh giao diện; `quy-tac.md` nhóm BR-GD, README, kịch bản demo; thử tay trên CSDL tạm. Commit.

## Việc 4: Người duyệt mới, sửa, chạy đủ test, nâng cấp bản sao CSDL
