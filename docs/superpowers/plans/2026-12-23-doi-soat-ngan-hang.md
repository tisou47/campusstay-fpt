# Đối soát ngân hàng — kế hoạch

> Làm tuần tự theo superpowers:executing-plans, kiểm thử trước rồi mới viết mã. Người làm: phiên này (Leader: "Duyệt, làm luôn").

**Mục tiêu:** kế toán tải tệp sao kê, hệ thống chỉ ra khoản lệch với các giao dịch đã ghi và cho ghi bù.

**Cách làm:** hai lớp thuần `BankStatement` (đọc tệp) và `StatementMatcher` (so); `ReconciliationService` lưu, ghi bù qua `PaymentService.recordByHand`; một thẻ web mới.

**Đặc tả:** `docs/superpowers/specs/2026-12-23-doi-soat-ngan-hang-design.md`

## Ràng buộc chung

- Chỉ thêm bảng (V40, sau V39 của module 12). API cũ không đổi. Không thêm thư viện.
- Tệp ≤ 5 MB, ≤ 5.000 dòng, không lưu tệp. Ghi chú 10–500 ký tự.
- Kế toán và quản lý: tải, xem, đóng. Chỉ kế toán: ghi bù.

## Quyết định thêm

1. So cả các dòng lệch 1 ngày ngoài khoảng, nhưng chỉ báo dòng trong khoảng: khoản lúc 23:59 có thể sang ngày hôm sau trên sao kê. Khớp theo mã thì không xét ngày.
2. Dòng tổng cộng, số dư, chữ ký cuối tệp (không có ngày) được bỏ qua. Dòng có tiền ghi có mà không đọc được ngày, và không phải dòng tổng, thì từ chối cả tệp.
3. Lưu ngày đầu và ngày cuối thấy trong tệp; web cảnh báo khi tệp không phủ hết khoảng đã chọn, vì khi đó nhóm "ngân hàng không có" báo nhầm.
4. Chạy lại: chỗ đã đóng được mang sang khi dòng mới giống hệt. Hai dòng giống hệt nhau trong cùng một lần thì không mang, để không che mất một khoản.
5. "Người ghi tay" = giao dịch còn `gateway = 'MANUAL'` và `matched_by` là người đang bấm. SePay đã xác nhận thì hết ràng buộc này.
6. `to` không sau hôm nay; khoảng tối đa 366 ngày. Hai lần tải cùng lúc xếp hàng bằng khóa tư vấn.

## Điểm cần soi kỹ

- Số tiền `1.250.000`, `1,250,000`, `1,250,000.00`, `1.250.000,00`; `1.250` là 1250. Có phần lẻ khác 0 thì từ chối.
- Ô ngày kiểu ngày của Excel không được đảo ngày và tháng.
- Hai khoản giống hệt nhau: không đoán.
- Hai người ghi bù cùng lúc: chỉ một lần; SePay tới sau không cộng thêm.
- Cột "Tài khoản ghi có" không được nhận nhầm là số tiền.

## Việc 1. Đọc tệp

`payment/BankStatement.java`, `student/SimpleCsv.java` (thêm dấu ngăn), test `BankStatementTest`.

```java
record BankStatement(List<Line> lines, int outgoing) {
    record Line(int row, LocalDate day, String reference /* chuẩn hóa, null khi trống */, BigDecimal amount, String content) {}
    static BankStatement read(String fileName, byte[] bytes);   // 422 INVALID_FILE
    static byte[] template();
}
```

## Việc 2. So

`payment/StatementMatcher.java`, test `StatementMatcherTest`.

```java
record Recorded(long id, LocalDate day, String reference, BigDecimal amount, Set<String> codes) {}
record Difference(Kind kind, BankStatement.Line line, Recorded recorded) {}
enum Kind { MISSING, NOT_IN_BANK, AMOUNT_DIFFERS }
record Result(int matched, int outside, List<Difference> differences) {}
static Result match(List<BankStatement.Line> lines, List<Recorded> recorded, LocalDate from, LocalDate to);
```

## Việc 3. Lưu, xử lý, API

`V40__bank_reconciliation.sql`, `payment/ReconciliationService.java`, `payment/ReconciliationController.java`, `AuditTarget.reconciliation`, `DashboardService.todo`; test `ReconciliationIT`.

- `POST /api/v1/admin/reconciliations` (multipart `file`, `from`, `to`) → 201 `Detail`; `GET` → `List<Run>`; `GET /{id}`; `GET /template`; `POST /items/{id}/record {invoiceId}`; `POST /items/{id}/close {note}` → `Item`.
- Trạng thái chỗ lệch: `OPEN`, `RECORDED`, `CLOSED`, `REPLACED`. Lỗi: `ALREADY_DECIDED` 409, `NO_REFERENCE` 422, `NOT_MISSING` 422, `OWN_RECORD` 403, `TRANSACTION_EXISTS` 409.
- Nhật ký: `RECONCILIATION_UPLOAD`, `RECONCILIATION_CLOSE`, `TRANSACTION_RECORD`.

## Việc 4. Web

`pages/ReconciliationTab.tsx` (và test), `api/types.ts`, `PaymentsPage.tsx`, `lib/auditLabels.ts`. Dùng lại `MatchModal`: cho nhận đường dẫn thay vì chỉ giao dịch.

## Việc 5. Demo, tài liệu, kiểm tra cuối

`docs/demo/sao-ke-gia-lap.csv`, `docs/demo/kich-ban-demo.md`, BR-TT-15…18 trong `quy-tac.md`, README. Toàn bộ kiểm thử, thử tay trên bản sao dữ liệu, xem 1366 và 375 px.
