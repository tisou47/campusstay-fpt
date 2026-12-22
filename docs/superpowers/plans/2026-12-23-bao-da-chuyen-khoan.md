# Sinh viên báo đã chuyển khoản — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên báo đã chuyển khoản và giữ được suất trong lúc chờ; kế toán ghép, ghi tay hoặc từ chối, không khoản nào cộng hai lần.

**Architecture:** Bảng `payment_reports` và `PaymentReportService`. Tiền vẫn chỉ vào qua `PaymentService.apply`, nơi duy nhất đóng phiếu thành `RECEIVED`. Giữ suất bằng `room_applications.hold_expires_at` đang có.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query; Flutter.

**Spec:** `docs/superpowers/specs/2026-12-23-bao-da-chuyen-khoan-design.md`

## Global Constraints

- Nhánh `claude/bao-da-chuyen-khoan`; commit bằng tisou47, không dòng ghi công, không push, không `git add` cả thư mục gốc.
- Giờ theo `clock.instant()`, ngày theo giờ Việt Nam. Mỗi test thấy đỏ đúng lý do trước khi viết mã.
- `PAYMENT_REPORT_HOLD_HOURS`: INTEGER, REGISTRATION, mặc định 24, 1–168. Nhãn "Số giờ giữ chỗ khi sinh viên báo đã chuyển khoản".
- Mã lỗi: đang chờ → 409 `REPORT_WAITING`; đủ 3 lần từ chối → 409 `CONTACT_OFFICE`; hóa đơn không báo được → 422 `NOT_PAYABLE`; ngày sau hôm nay → 422 `INVALID_DATE`;
  phiếu đã quyết định → 409 `ALREADY_DECIDED`; mã giao dịch đã có → 409 `TRANSACTION_EXISTS`; không phải của mình → 404.
- Kiểm toán: `PAYMENT_REPORT_REJECT`, `TRANSACTION_RECORD`. App 1.3.0: chỉ thêm trường `report`, `canReport`.
- Thứ tự khóa: khóa mã giao dịch (advisory) → đơn → hóa đơn → phiếu. Webhook có `referenceCode` cũng lấy khóa mã trước tiên.

## Quyết định thêm

- "Vừa bị hủy vì hết hạn" (spec §4.1) = trong 7 ngày kể từ `expired_at`, để hóa đơn cũ không mời báo mãi.
- `invoices.due_at` của hóa đơn đăng ký đổi cùng hạn giữ chỗ, vì đó là hạn sinh viên nhìn thấy.
- Gợi ý ghép: trùng mã giao dịch thì không xét ngày; trùng số tiền thì trong 3 ngày quanh ngày chuyển. Tối đa 5.

## Review Focus

1. Tiền vào (SePay) đúng lúc kế toán ghi tay cùng mã → một giao dịch, cộng một lần → Task 2.
2. Tiền đã vào sau khi kế toán mở form: bấm Ghi giao dịch phải bị chặn, không cộng thêm → Task 2.
3. Từ chối khi hạn cũ đã qua → còn đúng 2 giờ, tác vụ hết hạn không hủy ngay → Task 1.
4. Báo khi hạn vừa qua nhưng tác vụ chưa chạy → nhận phiếu, không lấy lại suất → Task 1.
5. Đơn hết hạn trong lúc phiếu còn chờ, rồi tiền được ghi → khôi phục hoặc hoàn theo quy tắc trả muộn → Task 2.

### Task 1: Báo, giữ suất, từ chối

**Files:** `V35__payment_reports.sql`, `payment/PaymentReportService.java`, `payment/PaymentReportController.java`, `InvoiceService` (`report`, `canReport`), `RegistrationService.moveHold(long applicationId, Instant until)`, `SettingKey`, `AuditTarget.paymentReport`, `DashboardService`; test `registration/PaymentReportIT.java`.

**Produces:** `InvoiceService.Report(status, amount, transferredOn, reference, rejectReason, createdAt, decidedAt)`; `PaymentReportService.report(studentId, invoiceId, amount, transferredOn, reference)`, `reject(id, reason)`, `list(waiting)`, `waitingCount()`; việc hôm nay `PAYMENT_REPORT` → `/payments?tab=reports` cho kế toán và quản lý.

- [ ] Test đỏ → mã → xanh → commit

### Task 2: Đóng phiếu, ghi tay, chống trùng

**Files:** `PaymentService` (`receive`, `apply`, `recordManual`), `PaymentReportService.record(id, reference, amount, receivedOn)`; test `PaymentReportIT`, `PaymentReportConcurrencyIT`.

- [ ] Test đỏ → mã → xanh → commit

### Task 3: Web

**Files:** `api/types.ts`, `components/PaymentReportBox.tsx` (trong `InvoiceDetail`, chỉ `viewer="student"`), `pages/PaymentReportsTab.tsx`, `PaymentsPage` (thẻ theo `?tab=`), `settingLabels`, `auditLabels`.

- [ ] Test đỏ → mã → xanh → commit

### Task 4: App

**Files:** `models.dart`, `student_store.dart`, `screens/payment_report.dart`, `invoice_detail.dart` (`InvoiceBody`); test `payment_report_test.dart`, gồm phản hồi máy chủ cũ thiếu trường.

- [ ] Test đỏ → mã → xanh → commit

### Task 5: Quy tắc, demo, thử tay, kiểm tra cuối

`docs/nghiep-vu/quy-tac.md`, README/kịch bản demo, chạy đủ ba bộ test, thử tay trên bản dữ liệu tạm, một người duyệt mới đọc cả nhánh.
