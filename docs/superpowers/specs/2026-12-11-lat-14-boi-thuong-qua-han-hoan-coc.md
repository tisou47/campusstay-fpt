# Lát 14 — Bồi thường dùng chung, khiếu nại, ở quá hạn, hoàn cọc: Đặc tả

- Ngày: 2026-12-11
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 6.5, 6.6, 6.7, 8, 10 (lát 14), 11
- Lát trước: lát 13 (tự phục vụ, PR #14). Lát này mở rộng `StayService.plan/apply`, `CheckoutReviewService` và `staff_tasks` của lát 13.
- Trạng thái: BA đã duyệt (2026-12-11), chọn A cho cả 4 câu hỏi ở mục 8; bàn giao để code

## 1. Mục đích

Hoàn chỉnh phần tiền của vòng trả phòng tự phục vụ:
- Hỏng đồ dùng chung thì ai trả, trả bao nhiêu.
- Sinh viên không đồng ý thì khiếu nại ra sao.
- Ở quá hạn thì tính tiền thế nào.
- Hoàn cọc về tài khoản nào, và sinh viên theo dõi tiến độ ở đâu.

**Xong khi:**
- Các test bắt buộc ở thiết kế §11 thuộc lát này đều đạt:
  - Chia đồ dùng chung khớp từng đồng, theo phần dư lớn nhất.
  - Tiền quá hạn đúng ở biên ngày: hết ân hạn đúng phút, ngày rời phòng là ngày đầu hay ngày cuối.
- `SelfServiceFlowIT` có thêm hai biến thể, mỗi biến thể có số tiền tính tay:
  - (a) Hỏng điều hòa ở phòng 3 người, rồi một người khiếu nại, quản lý giảm.
  - (b) Ở quá 3 ngày, cọc không đủ nên phát sinh hóa đơn nợ.
- Mỗi đơn vẫn quyết toán đúng một lần, kể cả khi có khiếu nại. Đơn đang khiếu nại không bị tác vụ 72 giờ tự quyết toán.
- Số tài khoản bị che ở mọi nơi trừ kế toán và chính sinh viên. Có test cho từng vai trò.
- Web có:
  - Màn so ảnh và quyết định khiếu nại cho quản lý.
  - Màn sửa cách chia.
  - Thẻ "Quá hạn trả phòng" trên Tổng quan.
  - Xuất CSV chuyển khoản hoàn cọc cho kế toán.
- Luồng v1, các luồng của lát 13 và `DemoScriptIT` vẫn chạy.

## 2. Phạm vi

**Có:** mục 3–6.

**Không:**
- Giao diện sinh viên cho khiếu nại, số tài khoản và tiến độ hoàn: lát 17 (app). Lát này chỉ làm API.
- Chuỗi băm nhật ký: lát 15. Lát này chỉ gọi `AuditService.record` ở các điểm mới.
- Tự chuyển khoản hoàn cọc, sổ cái kép: hướng phát triển (thiết kế §10, "+").

## 3. Bồi thường đồ dùng chung

### 3.1 Khi nào một mục dùng chung bị tính tiền
Lúc nhân viên xác nhận kiểm tra (lát 13, 6.3), mỗi mục `SHARED` đang "Hỏng/Mất" bị tính tiền khi thỏa cả ba điều kiện:
1. Mục đó "Tốt" trong biên bản nhận phòng của người trả.
2. **Hư hỏng đó chưa bị tính tiền.** Nếu (phòng, mục) đã có khoản bồi thường, mục được coi là vẫn hỏng cho tới khi có một biên bản nhận phòng lập sau khoản đó ghi mục là "Tốt", tức là đồ đã được thay. Hỏng một lần chỉ tính một lần, dù về sau có thêm người trả phòng khi đồ chưa được thay **[Senior]**.
3. Mục `PERSONAL` giữ quy tắc v1: người trả chịu toàn bộ.

### 3.2 Ai chịu
- Theo thiết kế §6.5: mọi người đang ở phòng lúc nhân viên xác nhận, tức các đơn có trạng thái trong `STAYING_SQL` (tính cả `OVERSTAY`, mục 5), **kể cả người trả**.
- **Trừ ra** người mà biên bản nhận phòng của chính họ đã ghi mục đó hỏng. Họ vào phòng khi đồ đã hỏng nên không chịu **[Senior]**.

### 3.3 Chia
- Chia đều theo phương pháp phần dư lớn nhất, khớp từng đồng: tổng các phần bằng đúng giá bồi thường. Dùng lại cách chia của điện nước v1, đơn vị nghìn đồng.
- Phần của người trả vào bảng kê, trừ vào cọc như bồi thường cá nhân.
- Phần của người còn ở được ghi là **khoản chờ**. Lúc quyết toán đơn của người trả, mỗi khoản thành một hóa đơn `DAMAGE` cho người đó, kèm ghi chú phòng, mục và ngày.

### 3.4 Dữ liệu
Bảng `damage_charges`:
- Đơn trả phòng gốc, phòng, mã mục, phạm vi, tổng tiền.
- Trạng thái: `PENDING` → `DISPUTED` → `DECIDED` → `ISSUED`, hoặc `WAIVED`.
- Lý do quyết định, người quyết định.

Bảng con `damage_charge_shares`: sinh viên, đơn, số tiền, hóa đơn đã phát hành.

Bồi thường cá nhân cũng ghi vào bảng này, phạm vi `PERSONAL`, một phần duy nhất. Nhờ vậy khiếu nại và màn quyết định dùng chung một mô hình **[Senior]**.

### 3.5 Quản lý sửa cách chia
- `DORM_MANAGER` sửa được khi đơn còn `CHECKOUT_REVIEW`: bỏ bớt người, dồn cho một người, hoặc đổi số tiền từng phần. Tổng các phần không vượt tổng tiền; giảm tổng thì tính là miễn một phần.
- Bắt buộc ghi lý do, và ghi nhật ký.
- Sau khi sửa:
  - Gửi lại bảng kê (email + thông báo) cho mọi người có phần thay đổi.
  - **Hạn xác nhận của người trả được tính lại từ đầu (72 giờ)** **[Senior]**.

### 3.6 Báo cho bạn cùng phòng
Khi nhân viên xác nhận, những người còn ở nhận email và thông báo gồm: mục, tổng tiền, phần của mình, hạn khiếu nại. Theo câu 8.1 (BA chọn A), họ được khiếu nại trong cùng hạn 72 giờ.

## 4. Khiếu nại

### 4.1 Gửi khiếu nại
- API: `POST /api/v1/me/bookings/{id}/settlement/dispute` với `{reason}`, lý do tối thiểu 20 ký tự.
- Chỉ gửi được khi đơn đang `CHECKOUT_REVIEW` và chưa quá hạn.
- Một đơn chỉ có một khiếu nại đang mở.

Khi đã khiếu nại:
- `checkout_reviews` thêm `disputed_at`, `dispute_reason`.
- Các khoản bồi thường của đơn chuyển `DISPUTED`.
- `SettlementDueJob` bỏ qua đơn đang khiếu nại.
- Tạo việc cho `DORM_MANAGER`: thêm loại `DISPUTE` vào `staff_tasks`.

### 4.2 Màn so ảnh (web, `DORM_MANAGER`)
- Ảnh nhận phòng và ảnh trả phòng của cùng mục đặt cạnh nhau, cùng ảnh toàn cảnh.
- Phóng to và kéo đồng bộ hai bên.
- Có kèm ghi chú của sinh viên và nhân viên, lý do khiếu nại, và mã băm, giờ chụp của từng ảnh.

### 4.3 Quyết định
- Với từng khoản: giữ, giảm (nhập số mới), hoặc miễn. Bắt buộc lý do. Quyết định là cuối cùng (thiết kế §6.5).
- Quyết định xong thì **quyết toán ngay một lần** bằng `finalizeSettlement`, trigger `DISPUTE_DECIDED`. Không chờ sinh viên đồng ý lại.
- Gửi thông báo kết quả cho mọi người có phần.
- Ghi nhật ký: khiếu nại, quyết định, quyết toán.

## 5. Ở quá hạn

### 5.1 Đánh dấu
Tác vụ ngày tìm các đơn thỏa cả ba điều kiện:
- Đang `CHECKED_IN`.
- Đã qua (ngày kết thúc kỳ + `OVERSTAY_GRACE_HOURS`, mặc định 24) theo giờ nghiệp vụ.
- Không được chuyển kỳ đúng giường (`RolloverJob`).

Đơn thỏa thì chuyển `OVERSTAY` và ghi nhật ký. Thêm `OVERSTAY` vào `HOLDING_BED_SQL` và `STAYING_SQL`, rồi **rà lại mọi chỗ dùng hai hằng này** như lát 13 đã làm.

Mỗi ngày còn quá hạn:
- Gửi email nhắc, tối đa một lần/ngày.
- Mở việc `OVERSTAY_CONTACT` cho `DORM_STAFF`, tối đa một việc đang mở cho mỗi đơn.

Trường hợp có đơn kỳ sau ở **giường khác** đã xếp: thiết kế §6.6 chỉ cho ân hạn. Hết ân hạn thì xử lý như quá hạn thường.

### 5.2 Mã cửa và trả phòng khi quá hạn
- Đơn `OVERSTAY` **không xem được mã cửa** qua API: chỉ `CHECKED_IN` mới xem được, theo lát 13 §3.3. Mã thật trên khóa vẫn mở cửa cho tới khi nhân viên đổi (thiết kế §6.6).
- Sinh viên quá hạn vẫn tự trả phòng được (luồng lát 13). Nhân viên trả phòng hộ đơn `OVERSTAY` thì **bắt buộc**:
  - Ít nhất một ảnh hiện trạng.
  - Lý do tối thiểu 20 ký tự.
  - Ghi nhật ký.
- Người được xếp vào giường đó ở kỳ sau không tự nhận phòng được (`BED_STILL_OCCUPIED`, đã có ở lát 13). Tổng quan hiện cảnh báo "giường còn người quá hạn".

### 5.3 Tiền quá hạn
- Đơn giá ngày = giá phòng kỳ đó ÷ số ngày của kỳ, **làm tròn xuống tới nghìn**.
- Số ngày quá hạn = số ngày nghiệp vụ từ ngày hết ân hạn tới **ngày rời phòng** (ngày bấm trả phòng, lát 13). Tính ngày bắt đầu, không tính ngày rời.
- Tiền quá hạn = số ngày × đơn giá ngày × `OVERSTAY_RATE`, làm tròn xuống tới nghìn. Hệ số mặc định 1,5 (câu 8.2, BA chọn A).
- Thứ tự trừ vào cọc trong `plan`: bồi thường (cá nhân + phần dùng chung của người trả) → tiền quá hạn → nợ điện nước/chênh lệch (v1). Thiếu thì phần thiếu thành hóa đơn nợ.
- Thêm loại hóa đơn mới `OVERSTAY` (migration đổi CHECK của `invoices.kind`). Tổng quan đưa loại này vào tiền thu và công nợ.
- Cọc đang giữ sang kỳ sau (`continuing`): tiền quá hạn thành hóa đơn `OVERSTAY` (thiết kế §6.6).
- Tiền quá hạn khiếu nại được và quản lý giảm/miễn được, như một khoản bồi thường (mục 4).

## 6. Hoàn cọc

### 6.1 Số tài khoản
- Bảng `refund_accounts`: sinh viên (duy nhất), mã ngân hàng (BIN), số tài khoản, tên chủ tài khoản, cập nhật lúc.
- API:
  - `GET /api/v1/me/refund-account`
  - `PUT /api/v1/me/refund-account`: kiểm tra số tài khoản 6–20 chữ số, tên chủ tài khoản không trống.
- Sửa được **cho tới khi kế toán đánh dấu đã chuyển** khoản hoàn đang chờ đầu tiên của sinh viên. Sau đó trả 409 `REFUND_ACCOUNT_LOCKED` cho tới khi không còn khoản nào đang chuyển dở.
- Che số tài khoản: chỉ `ACCOUNTANT` và chính sinh viên thấy đầy đủ, nơi khác hiện `••••1234`. Che ngay ở tầng API, không để giao diện tự che. Ghi nhật ký khi sửa, không ghi số đầy đủ vào nhật ký.

### 6.2 Tiến độ (API cho app)
- API: `GET /api/v1/me/bookings/{id}/refund-progress`.
- Các bước: Đã trả phòng → Nhân viên đã kiểm tra → Chờ bạn xác nhận / Đang khiếu nại → Đã quyết toán → Kế toán đã chuyển. Mỗi bước có thời điểm.
- Kèm bảng kê: cọc, trừ bồi thường, trừ quá hạn, trừ điện nước, thực nhận. Có cảnh báo "Chưa có số tài khoản" nếu thiếu.

### 6.3 Kế toán
- Màn "Cần hoàn" (v1) thêm cột số tài khoản, đầy đủ vì là kế toán, và lọc "thiếu số tài khoản".
- Xuất CSV các khoản đang chờ hoàn: họ tên, MSSV, số tiền, ngân hàng, số tài khoản, tên chủ tài khoản, nội dung chuyển khoản gợi ý.
  - Chặn công thức trong ô bằng `CsvCells`, kể cả tab và xuống dòng: sửa luôn lỗi 52 của biên bản v1 vì dùng chung code.
- Đánh dấu đã chuyển (v1) ghi nhật ký kiểm toán.

## 7. Cấu hình mới

| Khóa | Mặc định |
|---|---|
| `OVERSTAY_GRACE_HOURS` | 24 |
| `OVERSTAY_RATE` | 1,5 (câu 8.2, BA chọn A) |

(`DISPUTE_HOURS` đã có từ lát 13.)

## 8. Câu hỏi cho BA

**8.1 Bạn cùng phòng bị chia tiền đồ dùng chung có được khiếu nại không?**
- **A (đề xuất):** có. Họ được khiếu nại trong cùng hạn 72 giờ của đơn người trả, qua cùng API khiếu nại (theo đơn của họ, gắn vào khoản đang chờ). Một quyết định của quản lý xử lý mọi khiếu nại của khoản đó. Công bằng: ai bị tính tiền cũng có quyền phản đối.
- B: không. Chỉ người trả phòng khiếu nại; bạn cùng phòng nhận hóa đơn khi quyết toán. Đơn giản hơn, nhưng người còn ở bị tính tiền mà không có tiếng nói.

**8.2 Hệ số tiền quá hạn (`OVERSTAY_RATE`) mặc định?**
- **A (đề xuất):** 1,5 (ở quá hạn trả 150% đơn giá ngày). Đủ răn đe nhưng không quá nặng. Quản lý đổi được trên màn cấu hình.
- B: 1,0 (chỉ trả đúng tiền những ngày ở thêm).

**8.3 Sinh viên chưa nhập số tài khoản thì sao?**
- **A (đề xuất):** vẫn quyết toán bình thường. Khoản hoàn vào "Cần hoàn" với cờ "thiếu số tài khoản"; sinh viên nhận nhắc qua email và thông báo. Kế toán chờ có số rồi mới chuyển.
- B: bắt buộc nhập số tài khoản trước khi bấm "Trả phòng". Chắc chắn có số, nhưng thêm một bước chặn khi trả phòng (và nhân viên trả phòng hộ không nhập thay được).

**8.4 Lát này lớn. Giao làm một lát hay tách đôi?**
- **A (đề xuất):** tách thành hai PR nối tiếp trong cùng một session, mỗi PR được review và merge riêng, dễ kiểm tra hơn:
  - 14a: bồi thường dùng chung và khiếu nại (mục 3–4).
  - 14b: quá hạn và hoàn cọc (mục 5–6).
- B: một PR duy nhất.

## 9. Quyết định senior (BA kiểm tra)
- Một hư hỏng dùng chung chỉ tính một lần cho tới khi có người nhận phòng ghi lại là "Tốt" (đồ đã thay).
- Người vào phòng khi đồ đã hỏng (có ghi trong biên bản nhận) không bị chia tiền.
- Bồi thường cá nhân và dùng chung chung một mô hình `damage_charges`, để khiếu nại xử lý một kiểu.
- Quản lý sửa cách chia thì hạn 72 giờ của người trả tính lại từ đầu.
- Quyết định khiếu nại là cuối cùng và quyết toán ngay, không chờ sinh viên đồng ý lại.
- Đơn `OVERSTAY` không xem được mã cửa qua API; trả phòng hộ đơn quá hạn bắt buộc ảnh và lý do ≥ 20 ký tự.
- Tiền quá hạn có loại hóa đơn riêng `OVERSTAY` để Tổng quan tách được.
- Che số tài khoản ở tầng API.
