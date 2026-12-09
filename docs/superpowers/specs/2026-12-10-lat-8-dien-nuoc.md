# Lát 8 — Điện nước: Đặc tả

- Ngày: 2026-12-10
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), mục 6.9 và 9.2 (thuật toán chia tiền)
- Lát trước: lát 4 (hóa đơn, VietQR), lát 5 (đồng hồ nghiệp vụ, tác vụ), lát 7 (booking theo ngày, quyết toán cọc)
- Trạng thái: BA đã duyệt (2026-12-10) theo đề xuất ở mục 7 (7.1 chọn A, 7.2 giữ công thức theo số đêm), bàn giao để code

## 1. Mục đích

Mỗi tháng, nhân viên nhập chỉ số công tơ điện và nước của từng phòng. Hệ thống tính phần **vượt định mức miễn phí** rồi chia tiền cho các sinh viên theo **số đêm thực tế** mỗi người ở trong phòng, có tính cả người vào, ra hoặc đổi phòng giữa tháng. Mỗi sinh viên nhận một hóa đơn điện nước, trả qua VietQR như các hóa đơn khác.

Lát này cũng thay con số "điện nước chưa trả" đang tạm bằng 0 trong phần quyết toán cọc của lát 7.

**Xong khi** đi trọn được luồng sau trên giao diện (profile demo):
1. Nhân viên nhập chỉ số tháng của các phòng trong một tòa, hoặc tải file CSV.
2. Kế toán xem trước bảng chia: phòng nào vượt, mỗi người bao nhiêu đêm, bao nhiêu tiền. Tổng tiền từng phòng phải khớp đến từng đồng.
3. Kế toán phát hành. Sinh viên nhận email và thấy hóa đơn điện nước, thanh toán qua webhook mô phỏng.
4. Sinh viên trả phòng khi còn nợ hóa đơn điện nước. Khoản nợ được trừ vào cọc.

## 2. Phạm vi

**Có:**
- Kỳ chốt điện nước theo tháng.
- Nhập chỉ số từng phòng, trên màn hình hoặc bằng CSV.
- Ghi nhận thay công tơ.
- Thuật toán chia tiền.
- Xem trước trước khi phát hành.
- Phát hành hóa đơn `UTILITY`.
- Sinh viên xem chi tiết cách tính.
- Trừ nợ điện nước vào cọc khi trả phòng.

**Không:**
- Công tơ riêng từng giường. Mỗi phòng một công tơ điện và một công tơ nước.
- Đọc công tơ tự động (IoT).
- Phạt trả chậm.
- Giá bậc thang. Giá điện và giá nước là đơn giá phẳng trong cấu hình `ELEC_PRICE_PER_KWH` và `WATER_PRICE_PER_M3`, đã có từ lát 1.

## 3. Kỳ chốt và chỉ số

### 3.1 Kỳ chốt — `utility_periods`

| Cột | Ý nghĩa |
|---|---|
| `id`, `month DATE UNIQUE` | ngày 1 của tháng, ví dụ 2026-10-01 |
| `status` | `OPEN` → `PREVIEWED` → `ISSUED` |
| `elec_price`, `water_price` | đơn giá **chụp lại lúc phát hành**, để sửa cấu hình về sau không đổi tiền đã tính |
| `issued_at`, `issued_by` | lúc phát hành |

- Kế toán mở kỳ chốt cho một tháng. Chỉ mở được tháng **đã kết thúc theo giờ nghiệp vụ**; tháng chưa hết trả 422 `MONTH_NOT_ENDED`.
- Mỗi tháng chỉ có một kỳ chốt.
- Kỳ đã phát hành thì khóa: không sửa chỉ số, không phát hành lại.

### 3.2 Chỉ số — `meter_readings`
- **Các cột:** `period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, meter_replaced BOOLEAN, note, entered_by, entered_at`, với `UNIQUE(period_id, room_id)`.
- **Chỉ số đầu (`prev`):**
  - Hệ thống tự điền bằng chỉ số cuối (`curr`) của tháng trước.
  - Lần đầu tiên chưa có tháng trước thì nhân viên nhập tay.
  - Sửa `prev` chỉ được khi đánh dấu `meter_replaced = true` (thay công tơ) và ghi lý do.
- **Ràng buộc:**
  - `curr ≥ prev` với cả điện lẫn nước; vi phạm trả 422.
  - Mức dùng bất thường (lớn hơn 5 lần trung bình 3 tháng trước của phòng) chỉ **cảnh báo**, không chặn.
- **Phòng cần nhập:** mọi phòng có ít nhất 1 đêm có người ở trong tháng. Phòng trống cả tháng được bỏ qua.
- **CSV:**
  - Các cột: `building_code, room_number, elec_curr, water_curr`. Có thể thêm `elec_prev` và `water_prev`, nhưng chỉ khi có `meter_replaced`.
  - Tải lên sẽ báo lỗi theo từng dòng giống phần nhập sinh viên ở lát 2.
  - Mọi dòng đều hợp lệ mới ghi; có một dòng lỗi thì không dòng nào được ghi.
- **Ai làm:** nhân viên (`DORM_STAFF`, `DORM_MANAGER`) nhập; kế toán (`ACCOUNTANT`) xem trước và phát hành.

## 4. Thuật toán chia (thiết kế tổng thể mục 9.2)

Với mỗi phòng, trong tháng có `D` ngày:

```
Đêm ở của booking i:  d_i = số ngày d trong tháng mà check_in_date ≤ d < check_out_date
                       (chưa check-out thì tính tới hết tháng; chỉ các booking đã từng CHECKED_IN)
Σd = tổng d_i của phòng

Định mức phòng:  Q_e = định_mức_điện_giường × Σd / D      Q_w tương tự với nước
                 (định mức lấy theo loại phòng của PHÒNG ĐÓ)
Vượt:            E = max(0, (elec_curr − elec_prev) − Q_e)   W tương tự
Tiền phòng:      T = round(E × giá_điện) + round(W × giá_nước)       (đồng, làm tròn nửa lên)
Chia:            T_i = T × d_i / Σd theo "phần dư lớn nhất":
                 lấy phần nguyên trước, số đồng còn thiếu cộng lần lượt 1 đồng cho người có phần lẻ lớn nhất
                 (hòa thì người có booking id nhỏ hơn được cộng trước)
```

- **Gộp theo sinh viên:** một sinh viên có thể có hai booking trong cùng phòng, hoặc ở hai phòng trong tháng vì đổi phòng. Mỗi sinh viên nhận **một hóa đơn mỗi tháng**, gồm một dòng cho mỗi phòng.
- **Kết quả bảo đảm:**
  - `Σ T_i = T` của từng phòng, chính xác tới đồng.
  - Ngày đổi phòng chỉ tính cho phòng mới.
  - Ngày trả phòng không tính.
- **Trường hợp đặc biệt:**
  - Phòng có người ở nhưng `T = 0` thì không sinh dòng hóa đơn nào.
  - Phòng có tiêu thụ nhưng `Σd = 0` (không ai ở) thì không chia cho ai, và hiện trong báo cáo dưới mục "Phòng trống có tiêu thụ" để ký túc xá kiểm tra.
- **Đổi đơn vị:** hóa đơn tính theo đồng. Mỗi dòng ghi đủ số kWh, số m³, định mức, phần vượt, số đêm ở và tổng số đêm của phòng, để sinh viên tự kiểm tra lại.

## 5. Xem trước và phát hành

- **Xem trước** (`PREVIEWED`):
  - Chạy thuật toán và lưu kết quả vào `utility_shares (period_id, room_id, booking_id, student_id, nights, amount)` cùng tổng của từng phòng.
  - Có thể xem trước lại nhiều lần; kết quả mới thay kết quả cũ.
  - Thiếu chỉ số của phòng cần nhập thì trả 422 kèm danh sách phòng thiếu.
- **Phát hành** (`ISSUED`), trong một transaction:
  - Với mỗi sinh viên có tổng > 0, tạo **một** hóa đơn `UTILITY` gồm các dòng `UTILITY` (một dòng cho mỗi phòng).
    - Hóa đơn gắn với kỳ học chứa ngày cuối tháng; nếu ngày đó không thuộc kỳ nào thì lấy kỳ của booking.
    - Hạn trả = lúc phát hành + `UTILITY_DUE_DAYS` (cấu hình mới, mặc định 10 ngày, cho phép 1–60).
  - Chụp lại đơn giá điện và nước vào kỳ chốt.
  - Nếu từ lúc xem trước tới lúc phát hành chỉ số hoặc booking đã thay đổi (so bằng mã băm như lát 6), trả 409 `STALE_PREVIEW`.
- **Sau khi phát hành:** gửi email "Hóa đơn điện nước tháng MM/YYYY" cho từng sinh viên, kể cả sinh viên đã trả phòng. Gửi lỗi thì chỉ ghi log.

## 6. Nợ điện nước khi trả phòng

Khi quyết toán cọc (lát 7 mục 8.2):
```
điện nước chưa trả = tổng (amount − paid_amount) các hóa đơn UTILITY UNPAID/PARTIALLY_PAID của sinh viên
```

- Hệ thống trừ khoản này vào cọc theo công thức đã có ở lát 7.
- Các hóa đơn được trừ chuyển sang `PAID`, kèm ghi chú "Trừ vào cọc khi trả phòng", và `paid_amount = amount`.
- Nếu cọc không đủ thì cọc chỉ trừ tới đủ số còn lại. Phần thiếu **giữ nguyên trên chính các hóa đơn điện nước đó**, tức là không tạo hóa đơn mới, và trừ theo hóa đơn cũ nhất trước.
- **Sinh viên còn ở tiếp kỳ sau:** cọc được giữ, nợ điện nước giữ nguyên như các hóa đơn khác.

## 7. Câu hỏi — [BA chốt theo đề xuất]

### 7.1 Tháng chưa chốt khi sinh viên trả phòng
Ví dụ: sinh viên trả phòng ngày 15/11. Tiền điện nước tháng 11 phải tới đầu tháng 12 mới tính được.

- **A (đề xuất):** quyết toán và hoàn cọc ngay khi trả phòng. Phần điện nước của nửa tháng 11 vẫn được tính khi chốt tháng 11, thành một hóa đơn sinh viên phải tự trả sau, kèm email nhắc.
  - Ưu điểm: sinh viên nhận cọc ngay, hệ thống đơn giản.
  - Rủi ro: ký túc xá có thể không thu được khoản này (thường nhỏ, vài chục nghìn đồng).
- **B:** giữ cọc tới khi chốt tháng có ngày trả phòng, rồi mới quyết toán.
  - Ưu điểm: không mất tiền.
  - Nhược điểm: sinh viên chờ hoàn cọc tới khoảng 1 tháng. Hệ thống cần thêm trạng thái "chờ quyết toán" và một bước quyết toán sau khi chốt tháng.

### 7.2 Định mức của tháng có người ở không trọn
Định mức được chia theo số đêm có người, như công thức `Q = định_mức × Σd / D` ở mục 4. Ví dụ: phòng 4 giường chỉ có 2 người ở cả tháng thì định mức của phòng là 2 phần, không phải 4.

- **Đề xuất: giữ công thức này**, vì nó khớp với thiết kế tổng thể. Nó công bằng: định mức là của người, không phải của giường trống.
- **Phương án khác:** định mức tính đủ theo số giường của phòng. Phòng ở thưa sẽ ít bị vượt hơn.

## 8. API (tóm tắt)

| Phương thức & đường dẫn | Vai trò |
|---|---|
| `POST /api/v1/utility-periods` `{month}` · `GET /api/v1/utility-periods` · `GET /{id}` | ACCOUNTANT, DORM_MANAGER |
| `GET /{id}/readings?buildingId=` (danh sách phòng cần nhập kèm `prev` đã điền sẵn) | STAFF trở lên, ACCOUNTANT |
| `PUT /{id}/readings/{roomId}` · `POST /{id}/readings/import` (CSV) | DORM_STAFF, DORM_MANAGER |
| `POST /{id}/preview` · `GET /{id}/shares?roomId=` · `POST /{id}/issue` | ACCOUNTANT |
| `GET /api/v1/me/invoices/{id}` (đã có) có thêm các dòng chi tiết điện nước | STUDENT |

## 9. Test bắt buộc

Test tích hợp chạy trên PostgreSQL thật, trừ chỗ ghi "đơn vị".

1. **Đơn vị — thuật toán, ví dụ tính tay:**
   - Phòng 4 người ở cả tháng 30 ngày, định mức 50 kWh/giường, dùng 260 kWh, giá 3.500 đ → vượt 60 kWh, T = 210.000, mỗi người 52.500.
   - Thêm nước vượt 2,5 m³ × 15.000 đ.
2. **Đơn vị — làm tròn phần dư lớn nhất:** T = 100.000 chia cho 3 người cùng số đêm → 33.334 / 33.333 / 33.333, tổng đúng 100.000. Hòa thì người có booking id nhỏ hơn được cộng trước.
3. **Đơn vị — thuộc tính (seed cố định, 1000 lần chạy):** với số đêm và số tiền ngẫu nhiên, luôn có `Σ T_i = T`, mọi `T_i ≥ 0`, và hai người hơn kém nhau tối đa 1 đồng so với tỷ lệ số đêm.
4. **Đếm đêm:**
   - Vào ngày 10, ra ngày 20 → 10 đêm.
   - Đổi phòng ngày 15: phòng cũ 14 đêm (ngày 1–14), phòng mới 16 đêm (ngày 15–30). Ngày 15 không bị tính hai lần.
   - Booking `NO_SHOW` hoặc `ASSIGNED` chưa từng check-in → 0 đêm.
   - Booking kéo dài qua hai kỳ học (chuyển kỳ ở lát 7) → đếm liền, không đứt quãng.
5. **Định mức theo `Σd`:** phòng 4 giường có 2 người ở cả tháng → định mức bằng 2 phần.
6. **Chỉ số:**
   - `curr < prev` → 422.
   - `prev` tự điền từ tháng trước. Sửa `prev` mà không có `meter_replaced` → 422.
   - CSV có một dòng lỗi → không dòng nào được ghi, kèm báo lỗi theo dòng.
   - Phòng chưa nhập chỉ số → xem trước trả 422 kèm danh sách.
7. **Mở kỳ:** tháng chưa kết thúc → 422 `MONTH_NOT_ENDED`. Mở trùng tháng → 409.
8. **Phát hành:**
   - Mỗi sinh viên đúng 1 hóa đơn, gồm một dòng cho mỗi phòng.
   - Tổng hóa đơn của phòng bằng `T`.
   - Có email.
   - Phát hành lại → 409.
   - Sửa chỉ số sau khi xem trước → 409 `STALE_PREVIEW`.
   - Sửa giá điện trong cấu hình sau khi phát hành không đổi các hóa đơn đã phát hành.
9. **Phòng trống có tiêu thụ** → không sinh hóa đơn, có trong báo cáo.
10. **Thanh toán:** hóa đơn `UTILITY` trả qua webhook mô phỏng → `PAID`.
11. **Trả phòng:**
    - Nợ điện nước 120.000, cọc 500.000, không hư hỏng → hoàn 380.000, hóa đơn điện nước thành `PAID`.
    - Nợ lớn hơn cọc → phần thiếu còn lại trên hóa đơn cũ nhất, không có hóa đơn mới.
12. **Phân quyền:**
    - Sinh viên gọi API kỳ chốt → 403.
    - `DORM_STAFF` phát hành → 403.
    - `ACCOUNTANT` nhập chỉ số → 403.
13. **Hiệu năng:** 300 phòng × 6 người, xem trước dưới 3 giây.

## 10. Giao diện

- **Nhân viên — trang "Chỉ số điện nước":**
  - Chọn tháng và tòa, hiện bảng các phòng cần nhập. Ô chỉ số đầu được điền sẵn.
  - Ô nào có lỗi hoặc cảnh báo bất thường thì tô màu ngay khi gõ.
  - Có nút tải CSV.
  - Thanh tiến độ "đã nhập x/y phòng".
- **Kế toán — trang "Chốt điện nước":**
  - Danh sách kỳ chốt.
  - Chi tiết một kỳ gồm: tổng tiền, số phòng vượt, số hóa đơn sẽ phát hành, danh sách "Phòng trống có tiêu thụ".
  - Bảng từng phòng; mở rộng một phòng để thấy từng người với số đêm và số tiền.
  - Nút **Xem trước** và **Phát hành** (có hộp xác nhận).
- **Sinh viên — hóa đơn điện nước:** hiện bảng cách tính của mỗi dòng: số kWh, định mức, phần vượt, số đêm của mình, tổng số đêm của phòng, số tiền.

## 11. Dữ liệu mẫu (profile `demo`)

- Kỳ chốt tháng 10/2026 đã nhập chỉ số cho các phòng có người ở Fall2026, trong đó vài phòng vượt định mức.
- Có một sinh viên đổi phòng giữa tháng, để demo cách đếm đêm.
- Tháng 11/2026 để trống, dùng cho demo nhập tay và nhập CSV.

Ghi chú rõ trong dữ liệu: **giả lập**.

## 12. Quyết định senior (BA kiểm tra)

1. Mỗi phòng một công tơ điện và một công tơ nước. Kỳ chốt theo tháng dương lịch.
2. Đơn giá chụp lại lúc phát hành.
3. Mỗi sinh viên một hóa đơn mỗi tháng, mỗi phòng một dòng.
4. Phát hành phải qua bước xem trước, và báo lỗi nếu dữ liệu đã thay đổi kể từ lúc xem trước.
5. Mức dùng bất thường chỉ cảnh báo, không chặn.
6. Phòng không có người mà vẫn có tiêu thụ thì không chia cho ai, chỉ đưa vào báo cáo.
7. Nợ điện nước trừ vào cọc khi trả phòng. Phần thiếu để lại trên chính hóa đơn cũ.
