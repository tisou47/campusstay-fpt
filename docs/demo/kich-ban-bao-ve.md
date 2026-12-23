# Kịch bản demo buổi bảo vệ (bản `main`, đủ 13 module)

Dùng cùng bộ slide [`docs/ho-so/bao-ve/CampusStay_Defense.pptx`](../ho-so/bao-ve/CampusStay_Defense.pptx): nói slide khoảng 9 phút, demo khoảng
20 phút, vừa khung 30 phút của mẫu. Kịch bản đi trọn một kỳ ở KTX, từ 03/11/2026 tới 22/01/2027 theo giờ demo.

| Tài liệu | Dùng khi nào |
|---|---|
| File này | Cầm khi trình bày: 16 bước, mỗi bước bấm gì, nói gì |
| [`kich-ban-demo.md`](kich-ban-demo.md) | Tra số liệu chi tiết, cách cứu khi một bước lỗi, câu hỏi phản biện kèm test |
| [`tom-tat-13-module.md`](tom-tat-13-module.md) | Trả lời câu hỏi về 13 module |

**Chọn bản demo trước, vì hai bản khác nhau:**

- **Bản `main` trên máy cá nhân**: đủ 13 module, theo file này. Bản này chưa đưa lên máy chủ, và hồ sơ đã nộp mô tả bản 3.0.
- **Bản `v3.0.0` trên https://campusstay.bid**: khớp hồ sơ đã nộp, không có các bước 2, 3 và 6. Dùng làm dự phòng, theo
  [kịch bản của bản v3.0.0](https://github.com/tisou47/campusstay-fpt/blob/v3.0.0/docs/demo/kich-ban-demo.md).
  Khi đó bỏ câu "all six appear in the live demo" ở slide 6 và sửa lời nói ở slide 11, 12.

## Chuẩn bị (trưa 24/12, sau 11 giờ, khoảng 15 phút)

Kịch bản dùng cơ sở dữ liệu riêng `campusstay_baove`, nên dữ liệu `campusstay_fpt` đang có trên máy không bị đụng tới.
**Đừng dùng `scripts/demo-reset.ps1` cho kịch bản này**: lệnh đó xóa mọi cơ sở dữ liệu của dự án trên máy.

1. Lấy mã `main` mới nhất. Tắt backend đang chạy ở cổng 8080, nếu có.
2. Tạo cơ sở dữ liệu trống, ở thư mục gốc repo (PowerShell). Muốn làm lại từ đầu thì tắt backend rồi chạy lại đúng hai lệnh sau:

   ```powershell
   docker compose up -d postgres mailpit
   ```

   ```powershell
   docker compose exec postgres psql -U campusstay -d postgres -c "DROP DATABASE IF EXISTS campusstay_baove WITH (FORCE)" -c "CREATE DATABASE campusstay_baove"
   ```

3. Chạy backend, trong thư mục `backend`. Muốn có lời giải thích của AI ở bước 8 thì đặt biến `ANTHROPIC_API_KEY` trong cùng
   cửa sổ trước khi chạy. `DOOR_CODE_KEY` là khóa bắt buộc phải có; giá trị trong lệnh chỉ dùng cho máy demo:

   ```powershell
   $env:DATABASE_URL = 'jdbc:postgresql://localhost:5432/campusstay_baove'; $env:DOOR_CODE_KEY = [Convert]::ToBase64String([byte[]](1..32)); .\mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"
   ```

4. Chạy web, trong thư mục `frontend`:

   ```powershell
   npm run dev
   ```

5. Mở ba tab: **quản lý** http://localhost:5173, **sinh viên** http://[::1]:5173, **Mailpit** http://localhost:8025. Hai địa chỉ khác
   nhau để giữ hai phiên đăng nhập cùng lúc.
6. Đăng nhập tab quản lý: `manager.tanuyen@fpt.edu.vn`, mật khẩu ở bước 3. Tài khoản này giữ mọi vai trò nên một người demo được hết.
7. Thanh giờ demo phải ghi **03/11/2026**. Giờ demo bắt đầu ở 08:00 lúc tạo dữ liệu rồi trôi theo giờ thật,
   còn người trực ở bước 3 hết ca lúc 14:00. Vì vậy phải tới bước 3 trong vòng 6 tiếng kể từ bước 3 của phần chuẩn bị.
8. Để sẵn: ảnh bất kỳ cho biên bản, ba tệp trong `docs/demo/` (`sao-ke-gia-lap.csv`, `chi-so-dien-nuoc-thang-11-2026.csv`,
   `chi-so-dien-nuoc-thang-12-2026.csv`), cửa sổ PowerShell có sẵn hai lệnh của bước 16, video dự phòng.

## Bốn sinh viên trong kịch bản

Dữ liệu giả lập. Mã đăng nhập (OTP) xem ở Mailpit.

| Vai | MSSV | Bước | Để làm gì |
|---|---|---|---|
| A | `AI180001` | 3, 4 | Báo hỏng, gia hạn giường cũ |
| D | `IA170012` | 5 | Điểm uy tín 45, bị chặn |
| B | `SE200035` | 7, 10, 12 | Đăng ký mới, nhận phòng, đổi phòng |
| C | `MC170004` | 14 | Trả phòng quá hạn |

## 16 bước

Cột "Slide 6" là số của tính năng trên slide Key Features. **Tua** nghĩa là: thanh giờ demo → **Tùy chọn…** → gõ số ngày → **Tua** → **OK**.

### Hồi 1: mở đợt gia hạn (03/11), khoảng 6 phút

| # | Vai | Bấm gì | Hội đồng thấy | Nói một câu | Slide 6 | Phút |
|---|---|---|---|---|---|---|
| 1 | Quản lý | **Tổng quan**, ô Kỳ: Fall2026 rồi Spring2027 | Lấp đầy 15,0% (30/200 giường); Spring2027 đã thu 84.300.000 ₫ | "Mở máy là thấy hôm nay phải làm gì." | 6 | 0,7 |
| 2 | Quản lý | **Tiền → Dự báo kỳ tới**, kéo tới **Chấm lại các kỳ cũ** | 65 người/200 giường (32,5%), 131.300.000 ₫, lệch trung bình 2,9 điểm | "Số do công thức tính và tự chấm lại; AI chỉ viết nhận xét. Số các kỳ cũ là giả lập." | 6 | 0,8 |
| 3 | Sinh viên A → Quản lý → A | Tab sinh viên: đăng nhập `AI180001` → **Phòng của tôi** → **Báo hư hỏng** → Điện, mô tả, cho phép vào phòng → **Gửi phiếu**. Tab quản lý: **Vận hành → Sửa chữa** → mở phiếu → **Nhận việc** → **Đã sửa xong** → ghi kết quả → **Lưu**. Tab sinh viên: mở phiếu → **Đã sửa xong** | Phiếu tự giao cho `quay@campusstay.test`; dòng thời gian đủ bốn mốc; nhãn "Hoàn tất" | "Phiếu tự tới người đang trực tòa đó. Sinh viên xác nhận thì mới đóng." | 5 | 1,5 |
| 4 | Sinh viên A | **Đăng ký phòng** → **Gia hạn** → **Giả lập đã chuyển khoản** | "Bạn giữ giường DOM_A-101 / B2" | "Tiền vào thì hệ thống tự xác nhận, không ai phải duyệt tay." | 1 | 0,8 |
| 5 | Sinh viên D | **Đăng xuất**, đăng nhập `IA170012` → **Đăng ký phòng** | Dải đỏ: điểm 45, dưới mức 50; nút **Gia hạn** mờ | "Đây là trường hợp ngoại lệ: vi phạm nhiều thì không đăng ký được." | 1 | 0,7 |
| 6 | Quản lý | **Tiền → Thanh toán** → tab **Đối soát** → 31/10/2026 đến 02/11/2026 → chọn `sao-ke-gia-lap.csv` → **Đối soát** | Khớp 39 · Thiếu trong hệ thống 1 · Không có ở ngân hàng 1 · Lệch tiền 1 | "Khoản không có ở ngân hàng là khoản ghi tay khống; người ghi không tự đóng được." | 6 | 1 |

> Nên làm bước 3 **trước** bước 4. Ở bản `v3.0.0` và các bản trước khi sửa ngày 23/12, gia hạn xong thì "Phòng của tôi" chuyển sang kỳ sau
> và mất nút **Báo hư hỏng**.

### Hồi 2: sinh viên mới và xếp phòng (06/11), khoảng 4,5 phút

| # | Vai | Bấm gì | Hội đồng thấy | Nói một câu | Slide 6 | Phút |
|---|---|---|---|---|---|---|
| 7 | Quản lý → Sinh viên B | **Tua 3**. Tab sinh viên: **Đăng xuất**, đăng nhập `SE200035` → **Đăng ký phòng** → Phòng 6 người có điều hòa → **Giữ chỗ** → **Không theo nhóm** → **Giữ chỗ** → **Giả lập đã chuyển khoản** | Mã QR, đồng hồ đếm ngược, rồi "Đã thanh toán, chờ xếp phòng" | "20 người giành 5 chỗ cùng lúc thì đúng 5 người được, có kiểm thử tự động." | 1 | 2 |
| 8 | Quản lý | **Kỳ học → Spring2027 → Xếp phòng** → **Xem trước** → DOM_A-102 → **Giải thích bằng AI** → Esc → **Bỏ bản này** → bật **Cho phép tách nhóm quá lớn** → **Xem trước** → **Xác nhận xếp phòng** → **Xác nhận** | Lần 1: 34 sẽ xếp, 7 ngoại lệ. Lần 2: 41 sẽ xếp, 0 ngoại lệ. "Đã xác nhận: tạo 41 booking" | "Thuật toán xếp, AI chỉ giải thích, người quản lý quyết định." | 2 | 2,5 |

### Hồi 3: cuối kỳ cũ, đầu kỳ mới (01/12 và 04/01), khoảng 5,5 phút

| # | Vai | Bấm gì | Hội đồng thấy | Nói một câu | Slide 6 | Phút |
|---|---|---|---|---|---|---|
| 9 | Quản lý | **Tua 25**. **Chốt điện nước** → tháng `11/2026` → **Mở tháng**. **Chỉ số điện nước** → **Tải file CSV** (tháng 11) | "Đã ghi 8/8 phòng" | "Chỉ số nhập hằng tháng, tiền tính một lần cuối kỳ." | 4 | 1 |
| 10 | Quản lý | **Tua 34**. **Quầy KTX** → `SE200035` → **Check-in** → **Tất cả Tốt** → thêm ảnh → **Xác nhận nhận phòng** | Báo cáo tua: kỳ cũ đóng, kỳ mới mở, 29 người quá hạn trả phòng. Sau đó "Đang ở" | "Biên bản hỏi đúng tài sản của phòng này." | 3 | 1,5 |
| 11 | Quản lý | **Chốt điện nước** → `12/2026` → **Mở tháng** → tải CSV tháng 12. Thẻ **Điện nước theo kỳ** → Fall2026 → **Mở đợt tính** → **Xem trước** → DOM_A-101 → Esc → **Phát hành** → **Đồng ý** | Tổng 12.382.000 ₫, 30 hóa đơn; `GD200003` ở 38 đêm trả 92.044 ₫ | "Chia theo số đêm ở, tổng khớp từng đồng." | 4 | 2 |
| 12 | Quản lý | **Kỳ học → Spring2027 → Đang ở** → lọc "Đang ở" → `SE200035` → **Đổi phòng** → gõ `A-202`, chọn DOM_A-202 / B1 → lý do → tick biên bản → **Tất cả Tốt** → **Đổi phòng** | "Thu thêm 500.000 ₫", rồi "Đã chuyển sang DOM_A-202 / B1" | "Chênh lệch giá tự thành hóa đơn." | 3 | 1 |

### Hồi 4: hai tuần sau (19/01), khoảng 4 phút

| # | Vai | Bấm gì | Hội đồng thấy | Nói một câu | Slide 6 | Phút |
|---|---|---|---|---|---|---|
| 13 | Quản lý | **Tua 15** | 44 booking không đến nhận phòng, giường được trả lại | "Tới hạn thì hệ thống tự làm, không cần nhớ." | 3 | 0,5 |
| 14 | Quản lý | **Quầy KTX** → `MC170004` → **Check-out** → **Tất cả Tốt** → **Đèn trần** chọn **Mất** → ảnh, lý do từ 20 ký tự → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**. **Tua 3** | Đèn 75.000 ₫ (300.000 chia 4 người), quá hạn 18 ngày 567.000 ₫; "1 lượt trả phòng được tự quyết toán" | "Sinh viên có 3 ngày để đồng ý hoặc khiếu nại." | 3 | 1,5 |
| 15 | Quản lý | **Tổng quan** → Spring2027 → **Xem tất cả** ở phần công nợ | Đã thu 88.800.000 ₫; 31 hóa đơn quá hạn | "Số trên màn hình bằng đúng những gì vừa làm." | 4 | 0,5 |
| 16 | Quản lý | **Hệ thống → Nhật ký kiểm toán** → **Kiểm tra toàn vẹn**. Chạy lệnh sửa lén → kiểm tra → **Xem dòng**. Chạy lệnh khôi phục → kiểm tra | Xanh "Đạt" → đỏ, chỉ đúng dòng bị sửa → xanh lại | "Sửa thẳng trong cơ sở dữ liệu vẫn bị phát hiện." | 6 | 1,5 |

Tổng cột phút: 19,5. Đây là số dự kiến; nhóm chưa bấm giờ với người trình bày.

Hai lệnh của bước 16, ở thư mục gốc repo. Mỗi lệnh phải in `UPDATE 1`:

```powershell
docker compose cp docs/demo/sua-len-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/sua-len-nhat-ky.sql
```

```powershell
docker compose cp docs/demo/khoi-phuc-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/khoi-phuc-nhat-ky.sql
```

## Bị giục giờ thì cắt theo thứ tự này

1. Bước 12 (đổi phòng), bớt 1 phút. Bước 15 khi đó còn 30 hóa đơn quá hạn.
2. Bước 5 (điểm uy tín), bớt 0,7 phút.
3. Bước 2 (dự báo), bớt 0,8 phút. Chỉ vào ảnh trên slide rồi nói một câu.
4. Bước 9 và 11 (điện nước), bớt 3 phút. Bước 10 phải **Tua 59** thay cho 34; bước 15 không còn hóa đơn điện nước.

Không cắt bước 7, 8, 10: đó là luồng chính trên slide 10.

## Khi có sự cố

- **Phiếu ở bước 3 không có người giữ (cột "Người giữ" ghi "—")**: giờ demo đã qua 14:00, hết ca sáng. Quản lý bấm **Nhận việc** như thường và nói: "Ngoài ca trực thì phiếu chờ quản lý giao."
- **AI không trả lời ở bước 8**: nói "AI hỏng thì xếp phòng vẫn chạy như thường" rồi đi tiếp.
- **Bước khác lỗi**: xem mục "Dự phòng" trong [`kich-ban-demo.md`](kich-ban-demo.md).
- **Máy hoặc mạng hỏng**: mở bản `v3.0.0` trên máy chủ, hoặc chiếu video ngày 20/12. Video đó quay bản 3.0 nên không có bước 2, 3 và 6.

## Số bước cũ và mới

`kich-ban-demo.md` và `DemoScriptIT` dùng số cũ.

| Mới | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 | 16 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Cũ | 1 | tùy chọn | — | 2 | 2b | — | 3, 4 | 5 | 9 | 6 | 6b | 7 | 8 | 10 | 11 | 12 |

Chạy thử tự động cả 16 bước: xem `KICH_BAN=bao-ve` trong [`scripts/demo-video/README.md`](../../scripts/demo-video/README.md).
