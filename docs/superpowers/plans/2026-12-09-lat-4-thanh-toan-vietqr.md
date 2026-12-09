# Lát 4 — Thanh toán VietQR: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đơn giữ chỗ sinh ra một hóa đơn nhiều dòng có mã QR; tiền về qua webhook SePay (hoặc nút giả lập ở profile demo) được khớp tự động, xử lý trả thiếu / thừa / trễ / sai nội dung; kế toán ghép tay và ghi nhận hoàn tiền.

**Architecture:** Module mới `payment` (`vn.edu.fpt.campusstay.payment`), SQL thuần bằng `JdbcClient` như lát 3. `InvoiceService` (lập / hủy / đọc hóa đơn) được `RegistrationService` gọi trong cùng transaction. `PaymentService.receive(...)` là lõi duy nhất cho webhook, giả lập và ghép tay; nó gọi `RegistrationService` cho phần trạng thái đơn (`lockForPayment`, `markPaid`, `settleLate`). Không có vòng phụ thuộc bean: registration → InvoiceService; PaymentService → registration + InvoiceService. Thứ tự khóa luôn là **đơn → hóa đơn** (giống hủy đơn), rồi advisory lock suất khi trả trễ.

**Tech Stack:** như lát 3. Không thêm thư viện.

**Spec:** `docs/superpowers/specs/2026-12-09-lat-4-thanh-toan-vietqr.md` (cùng thiết kế tổng thể 6.4, 6.5, 8, 10.2).

## Global Constraints

- Lỗi luôn là `ApiError {code, message, details}`. Tiền `NUMERIC(12,0)` VND. Giờ nghiệp vụ từ bean `Clock`.
- Mã hóa đơn `CS` + 8 chữ số theo `id` (`CS00000842`), cột generated, UNIQUE; đồng thời là nội dung chuyển khoản.
- QR: `https://img.vietqr.io/image/{BANK_BIN}-{BANK_ACCOUNT_NO}-compact2.png?amount={còn lại}&addInfo={code}&accountName={BANK_ACCOUNT_NAME}`.
- Khóa cấu hình TEXT nhóm FINANCE: `BANK_BIN` (`970422`, `^\d{6}$`), `BANK_ACCOUNT_NO` (`0000000000`, `^\d{6,19}$`), `BANK_ACCOUNT_NAME` (`KTX DAI HOC FPT`, `^[A-Z ]+$`).
- Webhook `POST /api/v1/payments/webhook/sepay`: `Authorization: Apikey <key>` so với `app.payment.sepay.webhook-key` (`${SEPAY_WEBHOOK_KEY:}`) bằng `MessageDigest.isEqual`; sai/thiếu/không cấu hình → 401 không ghi gì; thành công → `200 {"success": true}`.
- Chống trùng: `UNIQUE (gateway, gateway_tx_id)` + `INSERT … ON CONFLICT DO NOTHING`.
- Mẫu mã trong nội dung: `(?i)CS\d{8}`; 0 hoặc ≥2 mã khác nhau, hoặc mã không tồn tại → `UNMATCHED`.
- Giả lập `POST /api/v1/demo/payments/simulate {invoiceCode, amount}` chỉ có bean ở `@Profile("demo")`; `gateway = DEMO`, `gateway_tx_id` = UUID.
- Ghép tay, ghi nhận hoàn: `hasAnyRole('ACCOUNTANT','DORM_MANAGER')`; nhân viên khác chỉ đọc.

## Quyết định khi đặc tả im lặng (ghi vào PR)

1. `paid_amount` = tổng tiền đã nhận về hóa đơn (kể cả phần thừa / phần sẽ hoàn); `refund_due` theo từng giao dịch.
2. Trễ hay không xét theo giờ nghiệp vụ lúc **xử lý** giao dịch, không theo `transactionDate` của ngân hàng.
3. Trả đủ khi trễ mà sinh viên đã có đơn khác đang hoạt động trong kỳ → đơn cũ giữ `EXPIRED` (unique index không cho thêm đơn thứ hai), hoàn toàn bộ.
4. Hết suất khi trễ / bị hủy: hoàn **toàn bộ tiền của hóa đơn** — mọi giao dịch của hóa đơn có `refund_due = amount`.
5. Hủy đơn khi hóa đơn `PARTIALLY_PAID` → hóa đơn `CANCELLED`, các giao dịch đã trả vào danh sách cần hoàn.
6. Đơn hết hạn bị dọn lười trong `create` → hóa đơn `UNPAID` của nó chuyển `CANCELLED`.
7. `deposits.invoice_id` cho phép trống (cọc có sẵn, dữ liệu demo). Demo seed tạo cọc `HELD` cho 30 sinh viên đang ở Fall2026.
8. Trả trễ chưa đủ: hóa đơn đã `CANCELLED` giữ nguyên trạng thái, chỉ cộng `paid_amount`.
9. Thêm cột `room_applications.note` cho ghi chú "Giường cũ không còn dùng được lúc thanh toán".
10. Nút giả lập: mọi người đã đăng nhập gọi được (chỉ có ở demo); giao diện biết có demo qua cờ `simulateEnabled` trong hóa đơn.
11. Ghi nhận hoàn: mã tham chiếu và ghi chú gộp vào `refund_note`.

## Review Focus

1. Hai webhook khác nhau cho cùng hóa đơn tới cùng lúc → cộng dồn đúng (khóa đơn → hóa đơn). → Task 3 `parallelDifferentTx_accumulate`.
2. Hủy đơn đồng thời với tiền về → không deadlock (cùng thứ tự khóa). → bảo đảm bằng thiết kế, ghi trong Javadoc.
3. Nội dung chứa cùng một mã hai lần (`CS00000001 CS00000001`) → vẫn khớp (đếm mã **khác nhau**). → Task 3 `sameCodeTwice_matches`.
4. Webhook `transferType = out` → 200, không ghi. → Task 3.
5. Payload thiếu `id` / `transferAmount` ≤ 0 → 400, không ghi. → Task 3.

---

### Task 1: Bảng, cấu hình ngân hàng, lập / hủy hóa đơn

**Files:**
- Create: `backend/src/main/resources/db/migration/V5__payments.sql` (`invoices`, `invoice_lines`, `deposits`, `payment_transactions`, `room_applications.note`)
- Modify: `settings/SettingKey.java` (3 khóa + `textPattern`), `settings/SettingsService.java` (kiểm tra theo `textPattern`)
- Create: `payment/InvoiceService.java`
- Modify: `registration/RegistrationService.java` (gọi `createForApplication` sau insert; `cancelForApplication` trong `cancel` và khi dọn đơn hết hạn), `registration/RegistrationTestBase.java` (TRUNCATE thêm bảng mới)
- Test: `registration/InvoiceIT.java`, `settings/SettingsIT.java`

**Interfaces — Produces:**
- `InvoiceService.createForApplication(long applicationId, long studentId, long termId, long roomTypeId, Instant dueAt, Instant now)`
- `InvoiceService.cancelForApplication(long applicationId)` → `boolean refund` (có tiền đã trả)
- `InvoiceService.refundAll(long invoiceId)`; `InvoiceView view(long id)`; `List<InvoiceView> mine(long studentId)`; `InvoiceView mine(long studentId, long id)` (404 nếu không phải của mình)
- `InvoiceView(id, code, studentId, studentCode, fullName, termId, termName, applicationId, kind, amount, paidAmount, remaining, status, dueAt, paidAt, createdAt, lines, payment{bankBin, accountNo, accountName, qrUrl} | null, transactions, simulateEnabled)`

- [ ] Test `newStudent_twoLines_priceSnapshot`: đơn mới → 2 dòng (`ROOM_FEE` = giá kỳ, `DEPOSIT` = 500000), `amount` = tổng; sửa `term_room_prices` sau đó → hóa đơn không đổi; `code` khớp `CS\d{8}`; `dueAt == holdExpiresAt`.
- [ ] Test `heldDeposit_roomLineOnly`; `secondTermWithOpenDepositInvoice_roomLineOnly` (#12a); `cancelUnpaid_invoiceCancelled` (#13).
- [ ] Test settings: `BANK_BIN = "12AB"` → 422 `INVALID_SETTINGS`; QR URL đổi theo khi sửa `BANK_ACCOUNT_NO` (#15).
- [ ] Chạy, thấy đỏ. Viết migration + service. Chạy lại toàn bộ `registration` + `settings` IT, xanh. Commit.

### Task 2: Lõi thanh toán + markPaid mới

**Files:**
- Create: `payment/PaymentService.java`, `payment/TransactionResult.java`
- Modify: `registration/RegistrationService.java`: `PaymentApp lockForPayment(long applicationId)`; `markPaid` kiểm tra lại giường gia hạn (mục 6); `LateOutcome settleLate(long applicationId)` (khóa suất, đếm lại; `RESTORED | HOLD | NONE`)
- Test: `registration/PaymentIT.java`, sửa `RenewalIT`

**Interfaces — Produces:**
- `PaymentService.receive(String gateway, String txId, BigDecimal amount, String content, Instant receivedAt, String rawJson)` → `Optional<Long>` (id giao dịch; rỗng nếu trùng)
- `PaymentService.match(long txId, long invoiceId)` (ghép tay; chỉ `UNMATCHED`, sai → 422 `NOT_UNMATCHED`)
- `PaymentService.markRefunded(long txId, LocalDate refundedOn, String reference, String note)`
- Thuật toán áp tiền (dưới khóa đơn → hóa đơn): hóa đơn đã `PAID` → `OVERPAID`, hoàn toàn bộ; đơn `CANCELLED` → `LATE`, hoàn toàn bộ; trong hạn → `UNDERPAID` / `MATCHED` / `OVERPAID` (+ `markPaid` + cọc); trễ chưa đủ → `LATE`; trễ đủ → `settleLate`: `RESTORED` (+ cọc, hoàn phần thừa) hoặc `HOLD`/`NONE` (hóa đơn `PAID`, `refundAll`).
- Cọc: `INSERT … ON CONFLICT (student_id) WHERE status = 'HELD' DO NOTHING`; không chèn được → `refund_due += dòng cọc`.

- [ ] Test #4, #5, #6, #7 (3 ca, clock giả), #8, #9, #11, #12b (song song), cọc thứ hai vào `refund_due`. Đỏ → làm → xanh. Commit.

### Task 3: Webhook SePay, API kế toán, giả lập

**Files:**
- Create: `payment/PaymentGatewayAdapter.java`, `payment/SepayAdapter.java`, `payment/WebhookController.java`, `payment/AdminPaymentController.java`, `payment/StudentInvoiceController.java`, `payment/DemoPaymentController.java` (`@Profile("demo")`)
- Modify: `auth/SecurityConfig.java` (permitAll webhook), `application.yml` (`app.payment.sepay.webhook-key`), `IntegrationTest.java` (property khóa test)
- Test: `registration/WebhookIT.java`, `payment/SepayAdapterTest.java`, `DemoSeedIT.java`

**Interfaces:**
- `PaymentGatewayAdapter { String gateway(); boolean verify(HttpHeaders); Optional<Incoming> parse(String body) }`; `Incoming(txId, amount, content, receivedAt, incoming)`
- Admin: `GET /admin/payments/transactions?result&from&to&minAmount&maxAmount&q&refundPending&page&size`, `POST /admin/payments/transactions/{id}/match {invoiceId}`, `POST /admin/payments/transactions/{id}/refund {refundedOn, reference, note}`, `GET /admin/invoices?termId&status&q&page&size`, `GET /admin/invoices/{id}`
- Student: `GET /me/invoices`, `GET /me/invoices/{id}`

- [ ] Test #2 (thiếu/sai khóa 401 không ghi; đúng 200; khóa rỗng → `verify` false), #3 tuần tự + song song (không 500), #10 (3 kiểu UNMATCHED + ghép tay), `transferType=out`, payload hỏng 400, #14 (404 hóa đơn người khác, `DORM_STAFF` ghép → 403, giả lập 404 ngoài demo; giả lập chạy ở demo). Đỏ → làm → xanh. Commit.

### Task 4: Giao diện

**Files:**
- Modify: `frontend/src/api/types.ts`, `pages/student/RegistrationPage.tsx` (thẻ hóa đơn + QR + sao chép + đếm ngược + giả lập + hỏi lại 5 giây), `layouts/StudentLayout.tsx`, `layouts/StaffLayout.tsx`, `App.tsx`
- Create: `pages/student/InvoicesPage.tsx`, `pages/PaymentsPage.tsx` (tab Giao dịch / Cần hoàn / Hóa đơn; ghép tay; đã hoàn; chi tiết + giả lập), `components/InvoiceDetail.tsx`
- Test: `lib/format.test.ts` nếu thêm hàm thuần.

- [ ] `npm test && npm run build` xanh. Commit.

### Task 5: Demo seed, review, kiểm thử giao diện, PR

- [ ] `R__demo_data.sql`: cọc `HELD` cho sinh viên đang ở Fall2026.
- [ ] Review toàn nhánh (model mạnh nhất); sửa Critical/Important, mỗi lỗi một test đỏ → xanh.
- [ ] Chạy luồng ở Browser pane với profile demo (sinh viên + kế toán).
- [ ] `./mvnw verify`, `npm test && npm run build`; push; PR tiếng Việt; chờ CI.
