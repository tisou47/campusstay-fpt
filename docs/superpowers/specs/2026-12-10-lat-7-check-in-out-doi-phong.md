# Lát 7 — Check-in/out, Đổi phòng & No-show: Đặc tả

- Ngày: 2026-12-10
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), các mục 6.5, 6.7, 8 (Vận hành) và 12 (lát 7)
- Lát trước: lát 3–6 (đã merge)
- Trạng thái: BA đã duyệt (2026-12-10) với các mặc định đề xuất ở mục 7, bàn giao để code

## 1. Mục đích

Quản lý những gì xảy ra **sau khi sinh viên có giường**:
- nhận phòng, có biên bản tài sản kèm ảnh;
- đổi phòng giữa kỳ;
- trả phòng, có biên bản và tính hư hỏng, rồi hoàn cọc;
- xử lý sinh viên không đến nhận phòng (no-show);
- xử lý sinh viên buộc phải rời (bảo lưu, thôi học).

Mọi khoản tiền phát sinh đều đi qua hệ thống hóa đơn và danh sách "Cần hoàn" đã có ở lát 4.

**Xong khi** đi trọn được luồng sau trên giao diện (profile demo):
1. Nhân viên check-in một sinh viên, tick danh mục tài sản và chụp/tải 2 ảnh.
2. Quản lý đổi phòng cho sinh viên đó sang loại phòng khác. Chênh lệch giá được xử lý theo chính sách.
3. Tua thời gian qua hạn no-show. Một booking chưa nhận phòng tự thành `NO_SHOW` và giường được trả lại.
4. Nhân viên check-out sinh viên có hư hỏng. Hệ thống tính số tiền hoàn cọc; nếu hư hỏng lớn hơn cọc thì sinh hóa đơn bồi thường.
5. Kế toán thấy khoản cần hoàn và ghi nhận "đã hoàn".

Mọi quy tắc ở mục 10 phải có test.

## 2. Phạm vi

**Có:**
- Danh mục tài sản quản lý được trên giao diện.
- Biên bản check-in và check-out có ảnh.
- Đổi phòng.
- Chuyển kỳ tự động cho người gia hạn đúng giường cũ.
- No-show.
- Danh sách "buộc rời".
- Check-out và quyết toán cọc.
- Hóa đơn bồi thường.
- Khoản hoàn không gắn với giao dịch cụ thể.
- Chính sách hoàn tiền phòng và chênh lệch giá, cả hai cấu hình được.

**Không:**
- Tiền điện nước (lát 8). Quyết toán cọc chừa sẵn chỗ: `unpaid_utility_amount = 0` cho tới lát 8.
- Kỷ luật (phần cộng).
- Sinh viên tự xin đổi phòng. Lát này chỉ quản lý thực hiện; sinh viên liên hệ ngoài hệ thống.

## 3. Danh mục tài sản & biên bản

### 3.1 Danh mục tài sản — `inspection_items`
Quản lý trên giao diện bởi `DORM_MANAGER`, giống các danh mục ở lát 1.

| Cột | Ý nghĩa |
|---|---|
| `id`, `code UNIQUE`, `name`, `sort_order`, `active` | như các danh mục khác |
| `damage_price NUMERIC(12,0)` | giá bồi thường mặc định khi hỏng hoặc mất |

- Migration chèn sẵn danh mục mẫu: giường, nệm, tủ, bàn, ghế, quạt, điều hòa, chìa khóa, đèn.
- **Quy tắc:**
  - Không xóa được mục đã có biên bản dùng tới, trả 409 `IN_USE`. Muốn bỏ thì vô hiệu hóa.
  - Sửa giá bồi thường không đổi các biên bản cũ, vì biên bản lưu lại giá tại thời điểm lập.

### 3.2 Biên bản — `inspection_records`
- **Các cột:** `id, booking_id, kind CHECK_IN|CHECK_OUT, items JSONB, photo_paths TEXT[], note, created_by, created_at`.
- **Mỗi phần tử trong `items`:** `{ code, name, condition: OK|DAMAGED|MISSING, note?, damagePrice? }`. Khi lập biên bản, hệ thống chép sẵn `name` và giá bồi thường hiện tại vào từng mục.
- **Biên bản check-in:** mọi mục đang active đều phải được tick. Nếu thiếu mục nào → 422 kèm danh sách các mục thiếu. Mục `DAMAGED` hoặc `MISSING` lúc check-in nghĩa là **có sẵn từ trước**, không tính lỗi cho sinh viên.
- **Ảnh:**
  - Tối đa 10 ảnh mỗi biên bản, mỗi ảnh ≤ 5 MB, định dạng JPEG/PNG/WebP.
  - Kiểm tra theo **byte đầu file**, không tin phần đuôi tên file.
  - Lưu ở thư mục `app.upload-dir` (mặc định `./data/uploads`) với tên ngẫu nhiên (UUID). Không bao giờ dùng tên file người dùng gửi.
  - Ảnh chỉ tải được qua `GET /api/v1/files/{id}` có kiểm tra quyền: nhân viên, hoặc chính sinh viên của booking đó.
  - **[Đề xuất]** Lưu trên đĩa, không lưu trong cơ sở dữ liệu. Ảnh tải lên có thể đã được thu nhỏ ở trình duyệt.
- **Sinh viên** xem được biên bản của mình, gồm ảnh, nhưng không sửa được.

## 4. Check-in

- **Ai làm:** `DORM_STAFF` hoặc `DORM_MANAGER`.
- **Với booking nào:** booking ở trạng thái `ASSIGNED`.
- **Khi nào:** từ `start_date − CHECKIN_EARLY_DAYS` (cấu hình mới, mặc định 3 ngày, cho phép 0–14).
  - Nếu kỳ chưa tới khoảng đó → 422 `TOO_EARLY`.
  - Nếu booking đã `NO_SHOW` → 409.
- **Kết quả:** booking thành `CHECKED_IN`, `check_in_date` = ngày nghiệp vụ hôm nay, kèm một biên bản `CHECK_IN`. Tất cả trong một transaction.
- **Tìm nhanh trên màn quầy:** nhân viên gõ MSSV hoặc tên, hệ thống hiện booking của kỳ đang diễn ra, kèm tòa/phòng/giường.

## 5. Chuyển kỳ cho người ở lại đúng giường

**Tình huống:** sinh viên gia hạn **đúng giường cũ** có hai booking trên cùng một giường: booking kỳ trước (`CHECKED_IN`) và booking kỳ mới (`ASSIGNED`, có `previous_booking_id`).

**Tác vụ theo ngày (lát 5) tự xử lý vào ngày `start_date` của kỳ mới:**
- booking kỳ trước thành `CHECKED_OUT`, `check_out_date` = `end_date` của kỳ trước;
- booking kỳ mới thành `CHECKED_IN`, `check_in_date` = `start_date`;
- không cần biên bản, không quyết toán cọc, vì sinh viên không rời phòng.

Gia hạn mà **khác giường** thì không thuộc trường hợp này: sinh viên check-out rồi check-in như bình thường. Trường hợp này xảy ra khi giường cũ hỏng và đơn được xếp lại ở lát 6.

## 6. No-show

**Tác vụ theo ngày** (lát 5), với ngày `d`:
- **Đánh dấu no-show:** booking `ASSIGNED` của kỳ `ACTIVE` mà `d > start_date + NO_SHOW_DAYS` thì thành `NO_SHOW`. Giường được trả lại. Đơn đăng ký giữ trạng thái `ALLOCATED`.
- **Nhắc trước:** vào đúng ngày `start_date + NO_SHOW_DAYS − 3`, hệ thống ghi cảnh báo vào báo cáo và gửi email nhắc sinh viên.
- **Tiền:**
  - Hoàn tiền phòng theo chính sách ở mục 7.1.
  - Tiền cọc **hoàn toàn bộ**, nếu sinh viên không còn booking nào khác đang hiệu lực. Lý do: sinh viên chưa vào ở nên không có hư hỏng.

## 7. Chính sách tiền — [BA chốt mặc định đề xuất]

Cả hai câu hỏi dưới đây đều làm thành **cấu hình**, nhóm `FINANCE`. BA chỉ cần chọn giá trị mặc định; quản lý sửa được về sau.

### 7.1 Hoàn tiền phòng khi rời sớm
Áp dụng khi rời giữa kỳ (buộc rời hoặc tự xin) và khi no-show.

**Đề xuất:** hoàn theo **số ngày còn lại**, nhân với một tỷ lệ phần trăm:
```
số tiền hoàn = làm tròn xuống tới nghìn ( giá phòng đã trả × ngày còn lại / tổng số ngày của kỳ × tỷ lệ )
ngày còn lại = end_date − ngày rời   (no-show: tính từ start_date, tức trọn kỳ)
```

| Khóa | Áp dụng | Mặc định đề xuất |
|---|---|---|
| `REFUND_PERCENT_LEAVE` | rời giữa kỳ (bảo lưu, thôi học, tự xin rời) | **50%** |
| `REFUND_PERCENT_NO_SHOW` | không đến nhận phòng | **0%** |

Đặt tỷ lệ bằng 0% nghĩa là không hoàn. Đặt 100% nghĩa là hoàn đủ phần ngày còn lại.

### 7.2 Chênh lệch giá khi đổi sang loại phòng khác

Khóa `ROOM_DIFF_MODE`, kiểu TEXT, nhận một trong hai giá trị:
- `NONE`: không tính chênh lệch.
- `PRORATA` **(đề xuất mặc định)**: tính theo số ngày còn lại.
  - Đổi sang phòng **đắt hơn**: tạo hóa đơn `ROOM_DIFF` = (giá mới − giá cũ) × ngày còn lại / tổng số ngày.
  - Đổi sang phòng **rẻ hơn**: tạo một khoản hoàn với cùng công thức.
  - Làm tròn tới nghìn.
  - Hóa đơn `ROOM_DIFF` có hạn trả 7 ngày và đi qua đúng quy trình thanh toán VietQR của lát 4. Không trả đúng hạn **không** bị đuổi khỏi phòng; khoản nợ hiện trong công nợ.

## 8. Đổi phòng, check-out, buộc rời

### 8.1 Đổi phòng

- **Ai làm:** `DORM_MANAGER`.
- **Áp dụng cho:** booking `ASSIGNED` hoặc `CHECKED_IN` của kỳ `OPEN` hoặc `ACTIVE`.
- **Điều kiện giường đích:** giường trống trong kỳ đó (cùng định nghĩa "giường trống" với lát 6), và phòng đúng giới tính của sinh viên. Loại phòng được phép khác.
- **Khi thực hiện:**
  - Booking cũ thành `TRANSFERRED`, `check_out_date` = hôm nay.
  - Tạo booking mới trên giường đích, có `previous_booking_id` trỏ về booking cũ. Trạng thái của booking mới giữ đúng trạng thái của booking cũ: cũ `CHECKED_IN` thì mới `CHECKED_IN` với `check_in_date` = hôm nay; cũ `ASSIGNED` thì mới `ASSIGNED`.
  - Không sửa đè giường trên booking cũ (thiết kế tổng thể mục 6.7).
  - Bắt buộc ghi lý do. Biên bản là tùy chọn.
  - Áp dụng chênh lệch giá theo mục 7.2, cùng transaction.
  - Lấy khóa suất (lát 3) của cả cụm nguồn lẫn cụm đích, theo thứ tự tăng dần.
- **Đổi trong cùng một ngày nhiều lần:** được phép. Booking chỉ tồn tại trong ngày đó có số ngày ở bằng 0, nên không tính tiền điện nước.

### 8.2 Check-out

- **Ai làm:** `DORM_STAFF` hoặc `DORM_MANAGER`.
- **Áp dụng cho:** booking `CHECKED_IN`.
- **Các bước, trong một transaction:**
  1. Lập biên bản `CHECK_OUT`: tick đủ các mục như lúc check-in, kèm ảnh. Hệ thống tô đậm những mục **đổi từ OK sang DAMAGED hoặc MISSING** so với biên bản check-in.
  2. **Tiền hư hỏng** mặc định là tổng `damagePrice` của những mục vừa đổi. Nhân viên sửa được số này nhưng phải ghi lý do.
  3. Booking thành `CHECKED_OUT`, `check_out_date` = hôm nay.
  4. Nếu rời **trước `end_date`**, tạo khoản hoàn tiền phòng theo mục 7.1. Rời đúng hoặc sau `end_date` thì không hoàn.
  5. Quyết toán cọc. **Sinh viên còn ở tiếp** nghĩa là có booking `ASSIGNED` hoặc `CHECKED_IN` ở kỳ sau, hoặc có đơn đang hoạt động ở kỳ sau.
     - **Còn ở tiếp:** giữ cọc. Nếu có hư hỏng thì tạo hóa đơn `DAMAGE` bằng toàn bộ tiền hư hỏng.
     - **Không ở tiếp:** quyết toán theo công thức dưới đây, và cọc chuyển thành `SETTLED`.
       ```
       hoàn = cọc − hư hỏng − điện nước chưa trả (lát 8: tạm = 0)
       hoàn > 0  → tạo khoản hoàn bằng số đó
       hoàn < 0  → tạo hóa đơn DAMAGE bằng phần thiếu
       ```
  6. Ghi `checkout_settlements (booking_id, deposit_id null, deposit_amount, damage_amount, unpaid_utility_amount, room_refund_amount, refund_amount, damage_invoice_id null, note)`.

### 8.3 Buộc rời
- Danh sách **"Cần check-out bắt buộc"**: sinh viên có `academic_status` là `RESERVED` hoặc `DROPPED`, đồng thời đang có booking `ASSIGNED` hoặc `CHECKED_IN`. Danh sách là một truy vấn, không cần bảng riêng.
- Từ danh sách này, nhân viên bấm check-out như mục 8.2.
  - Nếu booking còn `ASSIGNED` (chưa vào ở), hệ thống **hủy booking**: booking thành `CANCELLED`, tiền phòng được hoàn theo `REFUND_PERCENT_LEAVE` tính từ `start_date`, cọc được hoàn toàn bộ.
- Sinh viên **thôi học** (`DROPPED`) bị khóa đăng nhập từ lát 2, nhưng biên bản và các khoản hoàn vẫn được tạo bình thường.

## 9. Khoản hoàn & hóa đơn mới

**Bảng `refunds`** dùng cho các khoản hoàn **không gắn với một giao dịch cụ thể**: hoàn tiền phòng, hoàn cọc, chênh lệch giá.
- Các cột: `id, student_id, booking_id, kind ROOM_FEE|DEPOSIT|ROOM_DIFF, amount, reason, created_at, refunded_at, refund_ref, refund_note, refunded_by`.
- Tab **"Cần hoàn"** ở lát 4 gộp hai nguồn: `refund_due` trên giao dịch (lát 4) và bảng `refunds`. Cả hai dùng cùng nút "Đã hoàn".

**Hóa đơn `DAMAGE` và `ROOM_DIFF`:** dùng lại `InvoiceService` của lát 4, gồm mã `CS…`, mã QR và webhook.
- Đây là các hóa đơn **không gắn với đơn đăng ký**. Khi được trả đủ, hóa đơn chuyển sang `PAID` và không làm gì thêm.
- Hóa đơn hư hỏng có hạn trả 14 ngày.
- Sinh viên thấy các hóa đơn này trong trang "Hóa đơn" của mình.

## 10. Test bắt buộc

Test tích hợp chạy trên PostgreSQL thật, trừ chỗ ghi "đơn vị".

1. **Check-in:**
   - Thành công: booking thành `CHECKED_IN`, có biên bản.
   - Thiếu mục trong biên bản → 422. Check-in sớm hơn khoảng cho phép → 422 `TOO_EARLY`.
   - Hai nhân viên check-in cùng một booking cùng lúc → chỉ 1 biên bản, không lỗi 500.
2. **Ảnh:**
   - File không phải ảnh nhưng đặt đuôi `.jpg` → 422.
   - File > 5 MB → 413/422. Quá 10 ảnh → 422.
   - Sinh viên khác tải ảnh của người khác → 404.
   - Tên file người dùng gửi không bao giờ xuất hiện trong đường dẫn lưu.
3. **Chuyển kỳ cho người ở lại đúng giường:** tua qua `start_date`. Booking kỳ cũ thành `CHECKED_OUT` với ngày = `end_date` cũ, booking kỳ mới thành `CHECKED_IN`. Không có biên bản, không có khoản hoàn.
4. **No-show:**
   - Tua qua `start_date + NO_SHOW_DAYS` → `NO_SHOW`, giường trống trở lại (số suất ở lát 3 tăng).
   - Có email nhắc 3 ngày trước.
   - Khoản hoàn tiền phòng theo `REFUND_PERCENT_NO_SHOW` (đặt 0 thì không có khoản hoàn). Cọc được hoàn đủ.
5. **Đổi phòng:**
   - Booking cũ thành `TRANSFERRED` có ngày ra; booking mới có `previous_booking_id`.
   - Giường đích sai giới tính hoặc đã có người → 422/409.
   - Hai quản lý cùng đổi hai người vào cùng một giường đích, chạy song song → chỉ 1 người thành công.
6. **Chênh lệch giá (đơn vị và tích hợp):**
   - `PRORATA`: lên phòng đắt hơn → hóa đơn `ROOM_DIFF` đúng số tiền (kiểm tra bằng ví dụ tính tay, làm tròn tới nghìn); xuống phòng rẻ hơn → khoản hoàn.
   - `NONE` → không có hóa đơn hay khoản hoàn nào.
7. **Check-out không ở tiếp:**
   - Hư hỏng < cọc → khoản hoàn = cọc − hư hỏng, cọc thành `SETTLED`.
   - Hư hỏng > cọc → hóa đơn `DAMAGE` bằng phần thiếu.
   - Rời trước `end_date` → có thêm khoản hoàn tiền phòng theo `REFUND_PERCENT_LEAVE`.
8. **Check-out còn ở tiếp** (có booking kỳ sau): cọc vẫn `HELD`. Có hư hỏng → hóa đơn `DAMAGE` bằng toàn bộ.
9. **Tiền hư hỏng mặc định:** chỉ tính những mục đổi từ OK sang DAMAGED/MISSING. Mục đã hỏng từ lúc check-in không bị tính. Sửa số tiền mà không ghi lý do → 422.
10. **Buộc rời:**
    - Sinh viên chuyển sang `RESERVED` khi đang ở → xuất hiện trong danh sách. Check-out → biến mất khỏi danh sách.
    - Booking còn `ASSIGNED` → thành `CANCELLED`, cọc hoàn đủ.
11. **Khoản hoàn:** tab "Cần hoàn" hiện cả hai nguồn. Bấm "Đã hoàn" một khoản trong `refunds` → khoản đó biến mất khỏi danh sách.
12. **Hóa đơn `DAMAGE` được trả qua webhook mô phỏng** → `PAID`, không ảnh hưởng tới đơn đăng ký nào.
13. **Danh mục tài sản:** xóa mục đã được dùng → 409 `IN_USE`. Sửa giá bồi thường → biên bản cũ giữ nguyên giá cũ.
14. **Phân quyền:**
    - `ACCOUNTANT` check-in → 403.
    - `DORM_STAFF` đổi phòng → 403.
    - Sinh viên xem biên bản của mình được; xem biên bản của người khác → 404.

## 11. Giao diện

- **Nhân viên — trang "Quầy KTX":**
  - Ô tìm MSSV hoặc tên, hiện booking kèm hai nút **Check-in** và **Check-out**.
  - Biên bản là một form dạng danh sách mục (ba nút OK / Hỏng / Mất), có ô tải nhiều ảnh, và hiện ảnh xem trước.
  - Khi check-out, form hiện so sánh với biên bản check-in và bảng quyết toán tiền trước khi xác nhận.
- **Nhân viên — tab "Đang ở"** trong chi tiết kỳ:
  - Danh sách booking, lọc được theo trạng thái.
  - Nút **Đổi phòng** (quản lý) mở hộp chọn giường trống. Chọn xong, hộp hiện trước số tiền chênh lệch.
- **Nhân viên — danh sách "Cần check-out bắt buộc"** và **"Sắp no-show"**.
- **Nhân viên — trang "Danh mục tài sản"** (quản lý).
- **Kế toán — tab "Cần hoàn":** gộp hai nguồn như mục 9.
- **Sinh viên — trang "Phòng của tôi":** thêm trạng thái nhận phòng, lịch sử đổi phòng, các biên bản (xem ảnh được) và các khoản hoàn.

## 12. Dữ liệu mẫu (profile `demo`)

- Kỳ Spring2027 có vài booking `ASSIGNED`, dùng để demo check-in và no-show.
- Kỳ Fall2026 có booking `CHECKED_IN` kèm biên bản check-in, dùng để demo check-out.
- Danh mục tài sản mẫu có giá bồi thường giả lập.

Ghi chú rõ trong dữ liệu: **giả lập**.

## 13. Quyết định senior (BA kiểm tra)

1. Danh mục tài sản quản lý được trên giao diện. Biên bản lưu lại giá bồi thường tại thời điểm lập.
2. Ảnh lưu trên đĩa với tên ngẫu nhiên. Hệ thống kiểm tra định dạng thật của file và kiểm tra quyền khi tải ảnh.
3. Người gia hạn đúng giường cũ được tự chuyển kỳ, không phải check-out rồi check-in lại.
4. Sinh viên no-show được hoàn đủ cọc. Tiền phòng hoàn theo tỷ lệ cấu hình.
5. Chỉ quản lý được đổi phòng. Sinh viên tự xin đổi phòng chưa làm trong lát này.
6. Còn ở tiếp kỳ sau thì giữ cọc và lập hóa đơn hư hỏng riêng. Không ở tiếp thì trừ hư hỏng vào cọc.
7. Khoản hoàn không gắn với giao dịch nằm ở bảng riêng, nhưng hiện chung một danh sách "Cần hoàn".
8. Check-in được phép sớm 3 ngày trước ngày bắt đầu kỳ (cấu hình được).
