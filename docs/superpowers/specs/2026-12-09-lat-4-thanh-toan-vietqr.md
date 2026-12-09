# Lát 4 — Thanh toán VietQR: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md) — các mục 6.4, 6.5, 8 (Tài chính), 10.2 và 12 (lát 4)
- Lát trước: [lát 3](2026-12-09-lat-3-dang-ky-phong.md) (đã merge)
- Trạng thái: BA đã duyệt (2026-12-09), bàn giao để code

## 1. Mục đích

Khi sinh viên giữ chỗ, hệ thống lập hóa đơn và hiện mã QR chuyển khoản. Sinh viên quét mã bằng app ngân hàng. Khi tiền vào tài khoản KTX, dịch vụ trung gian gọi webhook báo cho hệ thống. Hệ thống tự khớp khoản tiền với hóa đơn, ghi nhận đơn đã thanh toán, rồi chuyển đơn sang bước kế tiếp:
- đơn gia hạn có ngay giường;
- đơn mới chuyển sang chờ xếp phòng.

Các trường hợp trả thiếu, trả thừa, trả trễ, chuyển khoản sai nội dung đều được xử lý rõ ràng. Kế toán có màn hình để đối soát.

**Xong khi** đi trọn được luồng sau trên giao diện, với profile demo:
1. Sinh viên giữ chỗ, thấy hóa đơn và mã QR.
2. Sinh viên bấm **"Giả lập đã chuyển khoản"**, và trạng thái tự đổi thành "Đã thanh toán".
3. Kế toán xem được giao dịch, ghép tay một giao dịch không khớp vào hóa đơn, và ghi nhận đã hoàn tiền một khoản trả thừa.

Ngoài ra, mọi quy tắc ở mục 9 đều phải có test.

## 2. Phạm vi

**Có:**
- Hóa đơn nhiều dòng (tiền phòng + tiền cọc), mã thanh toán, ảnh QR, webhook có xác thực và chống xử lý trùng.
- Trả thiếu, trả thừa, trả trễ; giao dịch không khớp; ghép tay; ghi nhận hoàn tiền.
- Tiền cọc giữ một lần qua các kỳ.
- Nút giả lập chuyển khoản.
- Thông tin tài khoản nhận tiền nằm trong Cấu hình.

**Không:**
- Kết nối ngân hàng thật để chuyển tiền hoàn. Kế toán chuyển tay ngoài hệ thống, hệ thống chỉ **ghi nhận**.
- Hóa đơn điện nước (lát 8) và hóa đơn hư hỏng (lát 7). Bảng dữ liệu đã chừa sẵn loại cho hai lát này.
- Tác vụ tự hủy hóa đơn khi hết hạn (lát 5).

## 3. Hóa đơn

### 3.1 Bảng
- `invoices (id, code UNIQUE, student_id, term_id, application_id null, kind, amount, paid_amount, status, due_at, paid_at, created_at)`
  - `kind`: `REGISTRATION | UTILITY | DAMAGE | ROOM_DIFF`. Lát này chỉ dùng `REGISTRATION`.
  - `status`: `UNPAID | PARTIALLY_PAID | PAID | CANCELLED`
- `invoice_lines (id, invoice_id, line_type ROOM_FEE|DEPOSIT, description, amount)`
- `deposits (id, student_id, invoice_id, amount, status HELD|SETTLED, created_at, settled_at)`. Thêm `UNIQUE (student_id) WHERE status = 'HELD'`: mỗi sinh viên chỉ có một khoản cọc đang giữ.
- `code` là `CS` + 8 chữ số tăng dần theo `id` (ví dụ `CS00000842`). Mã này **đồng thời là nội dung chuyển khoản**: chỉ có chữ và số, nên ngân hàng nào cũng giữ nguyên.

**[Đề xuất, sửa thiết kế tổng thể]** Mỗi lần đăng ký chỉ có **một hóa đơn gồm nhiều dòng**, không tách thành hai hóa đơn tiền phòng và tiền cọc. Như vậy sinh viên chỉ quét **một mã QR, chuyển một lần**. Tiền cọc vẫn được theo dõi riêng qua dòng `DEPOSIT` và bảng `deposits`.

### 3.2 Lập hóa đơn
Hóa đơn được lập **trong cùng transaction tạo đơn đăng ký** (sửa `RegistrationService` của lát 3).
- Dòng `ROOM_FEE` lấy giá loại phòng của kỳ tại thời điểm lập. Giá được **chụp lại** vào hóa đơn, nên sửa giá sau đó không làm đổi hóa đơn đã lập.
- Dòng `DEPOSIT` lấy `DEPOSIT_AMOUNT` tại thời điểm lập, **chỉ khi** sinh viên chưa có khoản cọc `HELD` **và** chưa có hóa đơn `REGISTRATION` nào khác còn mở (`UNPAID` hoặc `PARTIALLY_PAID`) có dòng cọc. Điều kiện sau để không thu cọc hai lần.
- Hạn trả `due_at` = `hold_expires_at` của đơn.
- Đơn bị hủy (sinh viên hoặc quản lý hủy) khi hóa đơn còn `UNPAID` thì hóa đơn chuyển sang `CANCELLED`, trong cùng transaction.

### 3.3 Mã QR
- Ảnh QR là URL của `img.vietqr.io`, không cần API key:
  `https://img.vietqr.io/image/{BANK_BIN}-{BANK_ACCOUNT_NO}-compact2.png?amount={còn phải trả}&addInfo={code}&accountName={BANK_ACCOUNT_NAME}`
- Các khóa cấu hình mới, kiểu `TEXT`, nhóm `FINANCE`, do `DORM_MANAGER` và `ACCOUNTANT` sửa:

  | Khóa | Mặc định (giả lập) | Kiểm tra |
  |---|---|---|
  | `BANK_BIN` | `970422` (MB) | 6 chữ số |
  | `BANK_ACCOUNT_NO` | `0000000000` | 6–19 chữ số |
  | `BANK_ACCOUNT_NAME` | `KTX DAI HOC FPT` | chữ in hoa không dấu và khoảng trắng |

- `amount` trong URL là số tiền **còn phải trả** (`amount − paid_amount`). Nhờ vậy, sau khi trả thiếu, mã QR mới tự đúng số tiền còn lại.

## 4. Nhận tiền: webhook

### 4.1 Cổng nhận
- `POST /api/v1/payments/webhook/sepay`, công khai về JWT nhưng **bắt buộc khóa bí mật**.
- **[Đề xuất]** Dùng **SePay**: có gói miễn phí, và webhook gửi mỗi giao dịch tiền vào kèm nội dung chuyển khoản. Phần xử lý nằm sau một interface `PaymentGatewayAdapter`. Muốn thêm Casso sau này thì viết thêm một adapter, không phải sửa lõi.
- **Xác thực:**
  - Header `Authorization: Apikey <key>` phải bằng biến môi trường `SEPAY_WEBHOOK_KEY`.
  - So sánh bằng `MessageDigest.isEqual` để không lộ thông tin qua thời gian phản hồi.
  - Sai khóa → 401, không ghi gì.
  - Biến môi trường chưa đặt → mọi lời gọi bị 401. Lúc khởi động ghi một dòng cảnh báo.
- **Dữ liệu SePay cần đọc:** `id`, `transferType`, `transferAmount`, `content`, `transactionDate`, `referenceCode`.
  - Giao dịch `transferType = "out"` thì bỏ qua và trả 200.
  - Session code **phải đối chiếu lại tài liệu SePay hiện hành** trước khi viết, và ghi vào PR chỗ nào khác với đặc tả này.
- **Phản hồi:** trả `200 {"success": true}` cho mọi giao dịch đã được ghi nhận, **kể cả giao dịch không khớp hóa đơn nào**. Nếu trả lỗi, SePay sẽ gửi lại mãi. Chỉ trả 5xx khi lỗi hệ thống, để SePay gửi lại sau.

### 4.2 Ghi nhận giao dịch
- Bảng `payment_transactions (id, gateway, gateway_tx_id, amount, content, received_at, invoice_id null, result, note, refund_due NUMERIC(12,0) default 0, refunded_at, refund_note, refunded_by, matched_by, matched_at, raw JSONB, created_at)`, với `UNIQUE (gateway, gateway_tx_id)`.
- **Chống xử lý trùng:** cùng `gateway_tx_id` gửi lần 2 thì trả 200 và không làm gì thêm. Ràng buộc UNIQUE là chốt chặn cuối khi hai lần gửi tới cùng lúc.
- **Tìm hóa đơn:** tìm mẫu `CS\d{8}` trong `content`, không phân biệt hoa thường. Ngân hàng thường chèn thêm chữ trước và sau, nên chỉ cần có mẫu ở đâu đó. Có mẫu và hóa đơn tồn tại → khóa hóa đơn bằng `SELECT … FOR UPDATE`, rồi xử lý theo mục 5. Nếu không:

  | Tình huống | `result` |
  |---|---|
  | Không có mã, hoặc mã không tồn tại | `UNMATCHED` |
  | Có nhiều mã khác nhau trong nội dung | `UNMATCHED` |

## 5. Xử lý một khoản tiền vào hóa đơn

Khi tiền về một hóa đơn, cộng số tiền vào `paid_amount` rồi xử lý theo các trường hợp dưới đây.

**Hóa đơn `UNPAID` hoặc `PARTIALLY_PAID`, đơn còn trong hạn giữ chỗ:**

| Tình huống | Hóa đơn | Giao dịch `result` | Đơn đăng ký |
|---|---|---|---|
| `paid_amount < amount` | `PARTIALLY_PAID` | `UNDERPAID` | giữ nguyên `PENDING_PAYMENT`, **hạn giữ chỗ không đổi** |
| `paid_amount = amount` | `PAID` | `MATCHED` | gọi `markPaid` (mục 6) |
| `paid_amount > amount` | `PAID` | `OVERPAID` | gọi `markPaid` (mục 6) |

- **[Đề xuất, sửa thiết kế tổng thể]** Trả thiếu thì **cộng dồn** các lần trả. Sinh viên chuyển thêm phần còn thiếu với cùng nội dung là đủ, kế toán không phải xử lý tay. Thiết kế cũ để hóa đơn `UNPAID` và giao kế toán.
- Trả thừa thì ghi `refund_due` = phần thừa vào giao dịch, và đưa vào danh sách "Cần hoàn" của kế toán.

**Trả trễ:** đơn đã quá `hold_expires_at`, hoặc đã `EXPIRED`, hoặc hóa đơn đã `CANCELLED` vì hết hạn.
- **Chưa trả đủ:** tiền được giữ lại, `result = LATE`. Khi tổng tiền đủ thì xử lý như dòng dưới. Kế toán thấy giao dịch này trong danh sách cần xử lý.
- **Đã trả đủ:** lấy khóa suất (advisory lock của lát 3) và đếm lại số suất còn lại.
  - **Còn suất** (với đơn gia hạn: giường cũ vẫn trống và dùng được): khôi phục đơn. Hóa đơn chuyển sang `PAID`, rồi gọi `markPaid`. Giao dịch `result = LATE`.
  - **Hết suất:** đơn chuyển sang `LATE_PAYMENT_HOLD`, hóa đơn `PAID`, giao dịch `result = LATE` và `refund_due` = toàn bộ số tiền. Kế toán hoàn tiền tay. Theo thiết kế tổng thể mục 6.4.

**Hóa đơn đã `PAID` mà vẫn có tiền chuyển tới** (sinh viên chuyển 2 lần): ghi nhận `OVERPAID`, `refund_due` = toàn bộ khoản này.

**Đơn đã bị hủy bởi sinh viên hoặc quản lý** (không phải do hết hạn): **không** khôi phục đơn. Giao dịch ghi `result = LATE` và `refund_due` = toàn bộ số tiền.

## 6. `markPaid` khi đã có thanh toán (sửa hàm của lát 3)

- **Ghi nhận cọc:** nếu hóa đơn có dòng `DEPOSIT` thì tạo một dòng `deposits` trạng thái `HELD`. Nếu sinh viên lỡ đã có cọc `HELD` (hai hóa đơn cùng có cọc được trả gần như cùng lúc), thì dòng cọc thứ hai được ghi vào `refund_due` thay vì tạo thêm cọc.
- **Đơn mới:** chuyển sang `PAID_WAITING_ALLOCATION`, như lát 3.
- **Đơn gia hạn:**
  - **Giường cũ vẫn dùng được** (giường `ACTIVE`, phòng và tòa đang hoạt động, đúng giới tính, chưa có booking): tạo booking `ASSIGNED` và chuyển đơn sang `ALLOCATED`, như lát 3.
  - **Giường cũ không dùng được** (sửa lỗi nhỏ còn để lại từ lát 3): **[Đề xuất]** đơn chuyển sang `PAID_WAITING_ALLOCATION` với cùng loại phòng. Đơn tiếp tục chiếm suất, và lát 6 sẽ xếp cho sinh viên một giường khác. Ghi chú vào đơn: "Giường cũ không còn dùng được lúc thanh toán".
- Toàn bộ các bước trên chạy trong **cùng transaction** với việc ghi nhận giao dịch.

## 7. Kế toán

Màn **Thanh toán** (`ACCOUNTANT`, `DORM_MANAGER`; các nhân viên khác chỉ xem):
- **Tab Giao dịch:** lọc theo `result`, ngày và số tiền; tìm theo nội dung. Mỗi dòng hiện hóa đơn đã khớp (nếu có) và `refund_due`.
- **Ghép tay:** áp dụng cho giao dịch `UNMATCHED`. Kế toán chọn một hóa đơn (tìm theo mã, MSSV hoặc tên), bấm "Ghép", và hệ thống chạy đúng logic ở mục 5. Ghi lại ai ghép và lúc nào.
- **Tab Cần hoàn:** các giao dịch có `refund_due > 0` mà chưa hoàn.
  - Nút "Đã hoàn" mở hộp thoại nhập ngày hoàn, mã tham chiếu chuyển khoản hoàn và ghi chú, rồi lưu `refunded_at`, `refund_note`, `refunded_by`.
  - Hệ thống không chuyển tiền thật.
- **Tab Hóa đơn:** lọc theo kỳ, trạng thái và MSSV. Mở chi tiết thấy các dòng hóa đơn và các giao dịch đã khớp.

## 8. Sinh viên & demo

**Trang "Đăng ký phòng" khi đơn đang chờ trả:**
- Hiện thẻ hóa đơn gồm các dòng, tổng tiền, số đã trả, số còn lại, mã QR (ảnh từ URL ở mục 3.3), số tài khoản, tên tài khoản, nội dung chuyển khoản (có nút sao chép) và đếm ngược hạn trả.
- Trang tự hỏi lại trạng thái mỗi 5 giây. Đã trả xong thì hiện "Đã thanh toán" cùng bước tiếp theo:
  - đơn gia hạn: "Bạn giữ giường DOM_A-101 / B2";
  - đơn mới: "Chờ xếp phòng".

**Trang "Hóa đơn" của sinh viên:** danh sách hóa đơn của mình qua các kỳ.

**Giả lập chuyển khoản** — chỉ có ở **profile `demo`**:
- API `POST /api/v1/demo/payments/simulate { invoiceCode, amount }`. Ở các profile khác, API này không tồn tại (404).
- API tạo một giao dịch giả có `gateway = DEMO` và `gateway_tx_id` ngẫu nhiên, rồi gọi **đúng service** mà webhook dùng.
- Trên giao diện, nút này có ở thẻ hóa đơn của sinh viên và ở chi tiết hóa đơn của kế toán. Ô số tiền mặc định là số còn lại và sửa được, để thử trả thiếu hoặc trả thừa.
- Nhân tiện, cách này cho phép test trọn luồng mà không cần SePay.

## 9. Test bắt buộc

1. **Lập hóa đơn:**
   - Đơn mới của sinh viên chưa có cọc → hóa đơn có 2 dòng; giá là giá tại lúc lập. Sửa giá kỳ sau đó thì hóa đơn không đổi.
   - Sinh viên có cọc `HELD` gia hạn → hóa đơn chỉ có dòng tiền phòng.
2. **Webhook xác thực:**
   - Thiếu khóa hoặc sai khóa → 401 và không ghi dòng nào.
   - Đúng khóa → 200.
   - Biến môi trường chưa đặt → 401.
3. **Không xử lý trùng:**
   - Cùng `gateway_tx_id` gửi 2 lần tuần tự → chỉ 1 giao dịch, `paid_amount` cộng 1 lần.
   - Gửi 2 lần **song song** → kết quả như trên, không lỗi 500.
4. **Trả đủ:** đơn mới thành `PAID_WAITING_ALLOCATION`, tạo cọc `HELD`. Đơn gia hạn thành `ALLOCATED`, có booking trên giường cũ.
5. **Trả thiếu rồi trả bù:** lần 1 thiếu → `PARTIALLY_PAID`, đơn vẫn chờ, QR còn đúng số tiền còn lại. Lần 2 trả đủ phần còn lại → `PAID`.
6. **Trả thừa:** hóa đơn `PAID`, `refund_due` đúng bằng phần thừa. Chuyển thêm khi hóa đơn đã `PAID` → `refund_due` bằng toàn bộ khoản đó.
7. **Trả trễ:**
   - Còn suất → đơn được khôi phục.
   - Hết suất → `LATE_PAYMENT_HOLD`, `refund_due` = toàn bộ.
   - Đơn gia hạn trả trễ khi giường cũ đã bị người khác giữ → `LATE_PAYMENT_HOLD`.
   - Dùng clock giả cho các ca này.
8. **Giường cũ bị bảo trì trước khi đơn gia hạn được trả** → đơn thành `PAID_WAITING_ALLOCATION`, không tạo booking.
9. **Đơn bị hủy rồi mới có tiền:** không khôi phục đơn; `refund_due` = toàn bộ.
10. **Không khớp:** nội dung không có mã, mã lạ, hoặc có 2 mã khác nhau → `UNMATCHED`, trả 200. Ghép tay vào hóa đơn → chạy đúng mục 5.
11. **Tìm mã trong nội dung:** `"MBVCB.123 cs00000842 chuyen tien"` khớp hóa đơn `CS00000842`.
12. **Cọc không thu hai lần:**
    - Hai đơn ở hai kỳ khác nhau tạo khi chưa có cọc `HELD` → chỉ hóa đơn đầu có dòng cọc.
    - Trường hợp cả hai hóa đơn đều có cọc và được trả gần như cùng lúc → chỉ 1 cọc `HELD`; dòng cọc còn lại vào `refund_due`.
13. **Hủy đơn chưa trả** → hóa đơn `CANCELLED`.
14. **Phân quyền:**
    - Sinh viên chỉ xem hóa đơn của mình (gọi hóa đơn của người khác → 404).
    - `DORM_STAFF` ghép tay → 403.
    - API giả lập trả 404 khi không ở profile demo.
15. **Cấu hình ngân hàng:** `BANK_BIN` sai định dạng → 422. URL QR đổi theo khi sửa cấu hình.

## 10. Quyết định senior (BA kiểm tra)

1. Mỗi lần đăng ký chỉ có một hóa đơn nhiều dòng, nên sinh viên chỉ quét một mã QR.
2. Trả thiếu được cộng dồn, không giao kế toán xử lý tay. Trả thiếu **không gia hạn** thời gian giữ chỗ.
3. Trả trễ: còn suất thì khôi phục đơn, hết suất thì `LATE_PAYMENT_HOLD` và hoàn tiền (theo thiết kế tổng thể).
4. Đơn gia hạn mà giường cũ hỏng lúc thanh toán thì chuyển sang chờ xếp phòng cùng loại phòng.
5. Dùng SePay, đặt sau một adapter. Khóa webhook nằm trong biến môi trường, không đưa lên màn Cấu hình.
6. Hệ thống chỉ ghi nhận việc hoàn tiền, không chuyển tiền thật.
7. Thông tin tài khoản nhận tiền sửa được trên màn Cấu hình. Số mặc định là số giả lập.
