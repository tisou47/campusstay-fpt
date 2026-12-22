# Quyền riêng tư — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên đọc thông báo về dữ liệu, tải dữ liệu của mình, xin xóa; quản lý duyệt thì tài khoản bị ẩn danh; số tài khoản nhận hoàn tự xóa sau hạn giữ.

**Architecture:** Package `privacy` ở máy chủ. Ẩn danh là một giao dịch SQL khóa dòng `students` trước. Mọi nơi ghi vào hồ sơ sinh viên khóa cùng dòng đó và từ chối người đã ẩn danh. Không xóa chứng từ, ảnh hay nhật ký.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query; Flutter.

**Spec:** `docs/superpowers/specs/2026-12-23-quyen-rieng-tu-design.md`

## Global Constraints

- Nhánh `claude/quyen-rieng-tu` (trên module 8). Commit bằng tisou47, không dòng ghi công, không push, không `git add` cả thư mục gốc.
- Mỗi test thấy đỏ đúng lý do trước khi viết mã. Giờ theo `clock.instant()`, ngày theo giờ Việt Nam.
- App 1.3.0: chỉ thêm API và trường, không API cũ nào đòi đã đọc thông báo.
- Phiên bản thông báo: `2026-12`, hằng số ở máy chủ; web và app gửi lại đúng `noticeVersion` nhận được.
- `REFUND_ACCOUNT_KEEP_DAYS`: INTEGER, FINANCE, 90, 30–3650. Nhãn "Số ngày giữ số tài khoản nhận hoàn".
- Mã lỗi: 422 `NOTICE_OUTDATED`; 409 `ERASURE_PENDING`, `ERASURE_BLOCKED` (`details.reasons`: mảng câu), `ALREADY_DECIDED`, `STUDENT_ERASED` (sửa hồ sơ người đã ẩn danh).
- Kiểm toán: `PERSONAL_DATA_EXPORT`, `ERASURE_REQUEST`, `ERASURE_REJECT`, `PERSONAL_DATA_ERASE`, `REFUND_ACCOUNT_PURGE`.

## Quyết định thêm

- **Ràng buộc thêm so với đặc tả:** báo đã chuyển khoản đang chờ; kỳ đã ở mà điện nước chưa phát hành. Cả hai đều có thể sinh ra tiền sau khi đã ẩn danh.
- **Hạn giữ số tài khoản** tính từ mốc muộn hơn giữa lần hoàn cuối và lần sửa số cuối. Người chưa từng được hoàn thì tính từ lần sửa cuối, nếu không số của họ sẽ bị giữ mãi.
- Yêu cầu xóa là hồ sơ quyết định: sinh viên có yêu cầu thì không xóa cứng được (`IN_USE`).
- Sau người duyệt: `LATE_PAYMENT_HOLD` không chặn (trạng thái cuối, tiền đã có ràng buộc hoàn); kỳ không có tháng điện nước không chặn; tên trong kết quả xếp phòng và lời mời hoán đổi cũng bị thay; tiền về muộn của người đã ẩn danh đi nhánh hoàn. `POST /me/privacy/erasure` trả cùng nội dung như `GET /me/privacy`.
- Hồ sơ người đã ẩn danh không sửa được (`PUT /admin/students/{id}` → 409).

## Hợp đồng API

Như đặc tả 6.3. Chi tiết:
- `GET /me/privacy` → `{noticeVersion, readVersion|null, readAt|null, erasure: {id, status, reason|null, requestedAt, decidedAt|null, note|null}|null, blockers: [string]}`. `erasure` là yêu cầu mới nhất; `status`: `PENDING`, `REJECTED`.
- `GET /me/privacy/export` → `application/json`, tên tệp `du-lieu-cua-toi.json`.
- `GET /admin/erasure-requests?status=PENDING|DECIDED` → `[{id, studentId, studentCode, fullName, reason|null, status, requestedAt, decidedAt|null, decidedBy|null, note|null, blockers}]`; `status` của mục đã quyết định: `REJECTED`, `COMPLETED`. PENDING cũ trước, DECIDED mới trước; `blockers` rỗng ở DECIDED; `decidedBy` là tên hoặc email cán bộ.
- `POST /admin/erasure-requests/{id}/approve` `{note?}`, `/reject` `{note}` (10–500 ký tự sau khi cắt) → 204.
- `StudentView.erased: boolean`.

## Chữ của thông báo (web và app dùng y hệt)

Tiêu đề: **Thông báo về dữ liệu cá nhân**. Mỗi dòng là một đoạn:

1. **KTX giữ gì:** họ tên, MSSV, email trường, giới tính, khóa, ngành; câu trả lời khảo sát; đơn đăng ký, lượt ở, hóa đơn, khoản hoàn; số tài khoản nhận hoàn; lý do bạn viết trong các đơn; ảnh phòng khi nhận, trả, kiểm tra và sửa chữa.
2. **Để làm gì:** xếp phòng, thu và hoàn tiền, sửa chữa, giải quyết khiếu nại.
3. **Ai xem được:** cán bộ KTX theo vai trò. Chỉ kế toán thấy đủ số tài khoản của bạn.
4. **Giữ bao lâu:** số tài khoản nhận hoàn tự xóa sau khi không còn khoản nào cần hoàn một thời gian (mặc định 90 ngày). Phần còn lại giữ tới khi bạn xin xóa.
5. **Phần không xóa được:** hóa đơn và chứng từ tiền, lượt ở, các đơn đã gửi, ảnh làm bằng chứng, nhật ký hệ thống. Bản sao lưu cũ tự hết hạn sau 30 ngày.
6. **Quyền của bạn:** xem và tải dữ liệu của mình trên web, gửi yêu cầu xóa dữ liệu.

Hỏi lại khi xin xóa: "Nếu được duyệt, họ tên, email, khảo sát và số tài khoản của bạn bị xóa. Bạn không đăng nhập được nữa và không khôi phục được. Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV."

## Review Focus

1. Đăng ký, sửa khảo sát, lưu số tài khoản hay nhập danh sách chạy đúng lúc đang duyệt xóa → không ghi lại tên, không tạo đơn cho người đã ẩn danh → Task 2.
2. Tệp tải về lẫn tên, MSSV hay dữ liệu của bạn cùng phòng, người hoán đổi → Task 1.
3. Còn tiền chưa rõ (điện nước chưa chốt, báo đã chuyển đang chờ) mà vẫn ẩn danh được → Task 2.
4. Tác vụ xóa số tài khoản khi khoản hoàn đang nằm trong tệp ngân hàng, hoặc bị ngân hàng trả lại → Task 2.
5. Sinh viên đã ẩn danh vẫn dùng phiên cũ, hoặc nhập lại danh sách mở khóa tài khoản → Task 2.

### Task 1: Thông báo, tải dữ liệu
**Files:** `V36__privacy.sql`, `privacy/PrivacyService.java`, `privacy/PersonalDataExport.java`, `privacy/PrivacyController.java`; test `privacy/PrivacyIT.java`.
- [ ] Test đỏ → mã → xanh → commit

### Task 2: Yêu cầu xóa, ẩn danh, hạn giữ
**Files:** `privacy/ErasureService.java`, `privacy/ErasureController.java`, `privacy/RefundAccountPurgeJob.java`; sửa `StudentService`, `StudentImportService`, `StudentUsage`, `Student`, `SurveyService`, `RefundAccountService`, `RegistrationService.student`, `DeviceService`, `SettingKey`, `DashboardService`; test `privacy/ErasureIT.java`, `privacy/RefundAccountPurgeIT.java`.
- [ ] Test đỏ → mã → xanh → commit

### Task 3: Web
**Files:** `api/types.ts`, `components/PrivacyCard.tsx` (trong `StudentProfilePage`), `pages/ErasureRequestsPage.tsx` (tuyến `/students/erasure-requests`, chỉ `DORM_MANAGER`, có mục menu), nhãn "Đã xóa dữ liệu" ở danh sách và chi tiết sinh viên (ẩn nút sửa), `settingLabels`, `auditLabels`; test từng màn.
- [ ] Test đỏ → mã → xanh → commit

### Task 4: App
**Files:** `models.dart`, `student_store.dart`, `screens/privacy.dart` (trong Hồ sơ); test `privacy_test.dart`, `small_screen_test.dart`; máy chủ cũ trả 404 thì ẩn thẻ.
- [ ] Test đỏ → mã → xanh → commit

### Task 5: Demo, tài liệu, thử tay, người duyệt mới
Quy tắc BR-RT-01…, README, kịch bản demo; thử trên CSDL tạm và nâng cấp bản sao V28 → V36.
