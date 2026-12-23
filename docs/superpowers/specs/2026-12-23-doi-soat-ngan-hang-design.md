# Đối soát ngân hàng — thiết kế

**Module 13, tự làm mới:** bản nháp không có phần này (lớp `Reconciliation` ở đó là đối chiếu danh sách sinh viên còn học). Leader chọn cách "Tải tệp sao kê" ngày 23/12/2026. **Leader đã duyệt ngày 23/12/2026.**

## 1. Vì sao

Tiền vào hệ thống qua SePay hoặc do kế toán ghi tay. Chưa có gì so lại với ngân hàng, nên có hai chỗ hở:

- SePay bỏ sót một khoản thì chỉ biết khi sinh viên khiếu nại.
- Kế toán ghi tay một khoản không có thật thì hệ thống không phát hiện được.

## 2. Mục tiêu và phạm vi

**Làm:** kế toán tải tệp sao kê của một khoảng ngày, hệ thống so tiền vào với các giao dịch đã ghi, chỉ ra chỗ lệch, ghi bù khoản thiếu, lưu lại kết quả từng lần.

**Không làm:** so khoản hoàn (tiền ra), tự lấy từ SePay, tự sửa hay xóa giao dịch, app điện thoại, đọc sao kê PDF.

## 3. Các cách đã cân nhắc

| Cách | Được | Mất | |
|---|---|---|---|
| A. Tải tệp sao kê | Nguồn độc lập, bắt được cả hai chỗ hở | Phải tải tay | **Chọn** |
| B. Tự lấy từ SePay | Không phải làm gì | Khoản SePay không thấy thì vẫn không thấy | |
| C. Cả hai | Đủ nhất | Gấp đôi công | |

## 4. Quy tắc

### 4.1 Đọc tệp

- Nhận `.xlsx`, `.xls`, `.csv` (dấu phẩy hoặc chấm phẩy), tối đa 5 MB và 5.000 dòng. Tệp đọc xong thì bỏ, không lưu.
- Tự tìm dòng tiêu đề theo tên cột, không phân biệt dấu và hoa thường: ngày giao dịch, số tiền ghi có, mã giao dịch, nội dung. Thiếu cột nào thì từ chối và nêu tên cột đó.
- Dòng tiền ra và dòng ngoài khoảng ngày được bỏ qua, có đếm và hiện số đếm. Dòng không đọc được ngày hay số tiền thì **từ chối cả tệp** kèm số dòng, vì bỏ sót một dòng sẽ cho kết quả sai.
- Có nút tải tệp mẫu để kế toán chép vào khi tệp ngân hàng có dạng lạ.

### 4.2 So

1. Cùng mã giao dịch (bỏ dấu cách, không phân biệt hoa thường) và cùng số tiền: **khớp**.
2. Cùng mã giao dịch, khác số tiền: **lệch số tiền**.
3. Còn lại, cùng số tiền, cùng mã hóa đơn trong nội dung, lệch nhau không quá 1 ngày, và mỗi bên chỉ có đúng một ứng viên: **khớp**. Cần bước này vì mã SePay gửi có thể khác cột mã trên sao kê.
4. Còn trên sao kê: **ngân hàng có, hệ thống thiếu**.
5. Còn trong hệ thống, ngày nhận nằm trong khoảng: **hệ thống có, ngân hàng không có**. Tính cả khoản "chưa khớp hóa đơn".

Có nhiều ứng viên thì không đoán: để ở nhóm lệch cho người xem.

### 4.3 Xử lý chỗ lệch

| Nhóm | Làm được gì |
|---|---|
| Ngân hàng có, hệ thống thiếu | **Ghi vào hóa đơn**: gợi ý sẵn hóa đơn theo mã trong nội dung, kế toán xác nhận. Dùng lại phần ghi tay của module "Sinh viên báo đã chuyển", nên mọi luật trả thiếu, trả thừa, trả muộn giữ nguyên |
| Hệ thống có, ngân hàng không có | Xem giao dịch và người ghi, đóng kèm ghi chú |
| Lệch số tiền | Xem hai số cạnh nhau, đóng kèm ghi chú |

- Khoản không phải tiền KTX cũng đóng bằng ghi chú. Ghi chú bắt buộc, 10 đến 500 ký tự.
- **Người đã ghi tay một giao dịch không được tự đóng chỗ lệch của chính giao dịch đó.** Người khác (kế toán khác hoặc quản lý) phải đóng.
- Dòng sao kê không có mã giao dịch thì không ghi bù được, chỉ đóng bằng ghi chú.
- Hệ thống không tự sửa, không tự xóa khoản tiền nào.

### 4.4 Lưu và chạy lại

- Mỗi lần đối soát lưu: khoảng ngày, tên tệp, người làm, giờ làm, số dòng từng nhóm. Chỉ lưu chi tiết các dòng lệch; dòng khớp chỉ lưu số đếm.
- Đối soát lại khoảng ngày trùng: chỗ lệch còn mở của lần cũ nằm trong khoảng mới được thay bằng kết quả mới. Chỗ đã đóng kèm ghi chú thì lần sau hiện là đã đóng, không bắt làm lại.
- Tải tệp, ghi bù và đóng chỗ lệch đều ghi nhật ký kiểm toán.

### 4.5 Quyền

Kế toán và quản lý KTX: tải tệp, xem, đóng chỗ lệch. Chỉ kế toán: ghi bù vào hóa đơn, như luật ghi tay hiện có. Cán bộ quầy và sinh viên: không thấy.

## 5. Màn hình

Thẻ mới **Đối soát** trong trang **Thanh toán**:

```
[Từ ngày] [Đến ngày] [Chọn tệp sao kê] [Đối soát]        Tải tệp mẫu
Khớp 42 · Thiếu trong hệ thống 2 · Không có ở ngân hàng 1 · Lệch tiền 1
Bỏ qua: 5 dòng tiền ra, 3 dòng ngoài khoảng ngày
---------------------------------------------------------------------
Nhóm            Ngày   Mã GD    Ngân hàng   Hệ thống   Hóa đơn     Việc
Thiếu           12/11  FT2631…  2.500.000   —          CS00000123  [Ghi vào hóa đơn] [Đóng]
Không có ở NH   13/11  ABC123   —           1.200.000  CS00000119  [Đóng]
---------------------------------------------------------------------
Các lần đối soát trước: khoảng ngày · người làm · còn mở mấy chỗ
```

**Tổng quan → Việc hôm nay** có dòng "N chỗ lệch đối soát chưa xử lý". Xem được ở 1366 và 375 px.

## 6. Dữ liệu và API

- Bản chuyển đổi mới, chỉ thêm bảng: `bank_reconciliations`, `bank_reconciliation_items`.
- `POST /api/v1/admin/reconciliations` (tệp, từ ngày, đến ngày), `GET` danh sách, `GET /{id}`, `POST /items/{id}/record`, `POST /items/{id}/close`, `GET /template`.
- API cũ không đổi: app 1.3.0 đang dùng.

## 7. Demo

Tệp sao kê **giả lập** trong `docs/demo/`, khớp phần lớn giao dịch mẫu và có đủ ba nhóm lệch. Kịch bản demo thêm một bước tùy chọn.

## 8. Kiểm thử

- Đọc tệp: ba định dạng, dòng tiêu đề không ở đầu tệp, số tiền `1.250.000` và `1,250,000`, ngày kèm giờ, thiếu cột, dòng hỏng, tệp giả đuôi.
- So: từng quy tắc ở 4.2; hai khoản giống hệt nhau; mã trùng trong tệp; giao dịch lúc gần nửa đêm ở hai đầu khoảng ngày.
- Ghi bù: hai người bấm cùng lúc chỉ ghi một lần; SePay gửi muộn sau khi ghi bù không cộng tiền hai lần.
- Quyền; người ghi tay không tự đóng được; chạy lại giữ các chỗ đã đóng.

## 9. Rủi ro

- **Chưa có tệp sao kê thật.** Tên cột đang dựa trên dạng phổ biến. Cần một tệp mẫu của ngân hàng KTX (che tên người) trước khi dùng thật; chưa có thì vẫn làm được với tệp mẫu của hệ thống.
- Nội dung chuyển khoản có thể có tên người chuyển. Chỉ lưu nội dung của các dòng lệch.
- Báo cáo SEP490 cập nhật sau, cùng các module khác.
