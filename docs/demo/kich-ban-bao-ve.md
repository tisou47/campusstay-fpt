# Kịch bản demo buổi bảo vệ: 8 luồng trong 40 phút

Hội đồng cấp Trường cho tối đa **40 phút cho cả slide và demo** (nhóm hiểu là chưa tính phần hỏi đáp). Chia như sau:

| Phần | Phút |
|---|---|
| Slide 1 tới 11 của [`CampusStay_Defense.pptx`](../ho-so/bao-ve/CampusStay_Defense.pptx) | 7,5 |
| Demo 13 cảnh | 25 |
| Slide 12, kết luận | 0,5 |
| Dự phòng | 7 |

Tám luồng là WF-01 tới WF-08 trong Report 3. Mỗi luồng có một ca suôn sẻ và ít nhất một ca lỗi (dòng ⚠ trong bảng). Các con số
trong file lấy từ lần chạy thử tự động ngày 23/12 trên dữ liệu mới tạo. **Số phút là dự kiến, nhóm chưa bấm giờ với người trình bày.**

| Tài liệu | Dùng khi nào |
|---|---|
| File này | Tập và chuẩn bị |
| [`kich-ban-a4.pdf`](kich-ban-a4.pdf) | In ra cầm tay khi trình bày, một trang |
| [`kich-ban-demo.md`](kich-ban-demo.md) | Tra số liệu, cách cứu khi một bước lỗi, câu hỏi phản biện kèm test |
| [`tom-tat-13-module.md`](tom-tat-13-module.md) | Trả lời câu hỏi về 13 module |
| Slide 14 tới 21 | Bị hỏi về thuật toán: slide 14 là mục lục, gõ số slide rồi **Enter** để nhảy tới |

**Demo trên https://campusstay.bid.** Từ 23/12 máy chủ chạy bản `main`, đủ 13 module (cơ sở dữ liệu V41). Hồ sơ đã nộp mô tả bản 3.0,
nên bị hỏi thì nói: bản demo là bản 3.0 cộng các module làm thêm. Dự phòng: chạy cùng bản này trên máy cá nhân, xem
[phần cuối file](#dự-phòng-chạy-trên-máy-cá-nhân).

> **Chuyển khoản thật đúng một lần, ở cảnh 7, tab 5 (bạn B): 2.000.000 ₫.** Tiền vào thẳng tài khoản VietinBank của nhóm. Các mã QR khác (cảnh 4
> và tab 4) cũng trỏ tới tài khoản thật nhưng **không quét**: cảnh 4 dùng nút **Giả lập đã chuyển khoản**, tab 4 cố ý để hết hạn.

## Tập trên máy chủ (23/12)

Làm phần chuẩn bị bên dưới rồi đi hết 13 cảnh một lượt, có bấm giờ. Ba điều chỉ thử được trên máy chủ thật:

- Mã OTP có về hộp thư của nhóm không.
- **Chuyển khoản thật** ở cảnh 7. Muốn tập ít tốn tiền: ở tab 5, giả lập `1998000` trước, mã QR đổi thành phần còn lại 2.000 ₫, rồi quét và chuyển
  2.000 ₫. Đơn phải tự đổi sang "Đã thanh toán". Bấm giờ từ lúc chuyển tới lúc màn hình đổi. Không thấy đổi thì mở lịch sử webhook trên my.sepay.vn.
- **Giải thích bằng AI** ở cảnh 8, phòng DOM_A-102. Lời đã lưu từ bản 3.0 không khớp bản này, nên lần bấm đầu phải gọi Claude. Đọc xem lời
  có đúng không; lời được lưu lại và còn nguyên sau khi đặt lại demo, nên hôm sau hiện ngay nếu làm đúng các bước trước cảnh 8.

## Chuẩn bị (24/12, bắt đầu lúc 12:30, khoảng 30 phút)

1. Báo cả nhóm ngừng dùng campusstay.bid (web và app). Từ lúc này tới hết buổi, chỉ người bấm demo được thao tác.
2. Đặt lại dữ liệu demo (PowerShell). Lệnh **xóa mọi dữ liệu và ảnh** trên máy chủ rồi nạp lại dữ liệu mẫu, giữ lời giải thích của AI. Gõ `xoa`
   để xác nhận, chờ khoảng 30 giây sau khi lệnh xong:

   ```powershell
   ssh -t -i $env:USERPROFILE\.ssh\campusstay_vps deploy@103.178.233.76 "cd /opt/campusstay && deploy/demo-reset.sh"
   ```

3. Đăng nhập quản lý `manager.tanuyen@fpt.edu.vn`, mật khẩu của máy chủ. Quên thì xem trên máy chủ: `grep ADMIN_PASSWORD /opt/campusstay/.env`.
4. Mã OTP gửi qua email thật, còn sinh viên mẫu có email giả. Vào **Vận hành → Sinh viên**, tìm từng bạn `AI180001`, `IA170012`, `AI170036`,
   `SE200035` → mở → **Sửa** → đổi ô Email sang hộp thư thật của nhóm. Mỗi bạn một địa chỉ khác nhau; Gmail nhận cả dạng `ten+a@gmail.com`,
   `ten+b@gmail.com`, thư đều về `ten@gmail.com`. Đặt lại demo lần nữa thì phải đổi lại bước này.
5. Mở **một cửa sổ trình duyệt, 6 tab** theo đúng thứ tự dưới đây. Mỗi tab giữ một lần đăng nhập riêng trong 8 giờ, nên giữa buổi
   không phải đăng xuất hay chờ mã OTP. Đừng nhân đôi tab đã đăng nhập, hãy mở tab mới rồi gõ địa chỉ.

   | Tab | Mở trang | Đăng nhập | Dùng ở cảnh |
   |---|---|---|---|
   | 1 | https://campusstay.bid | Quản lý (bước 3) | Mọi cảnh |
   | 2 | https://campusstay.bid | A: `AI180001` | 2, 4 |
   | 3 | https://campusstay.bid | D: `IA170012` | 4 |
   | 4 | https://campusstay.bid | E: `AI170036` | 7 |
   | 5 | https://campusstay.bid | B: `SE200035` | 7 |
   | 6 | Hộp thư của nhóm | Để lấy mã OTP lúc chuẩn bị | Dự phòng, không chiếu |

   Mỗi sinh viên xin tối đa 5 mã mỗi giờ, nên đăng nhập một lần rồi để yên tab.

6. Thanh giờ demo phải ghi **03/11/2026**. Giờ demo bắt đầu ở 08:00 lúc đặt lại rồi trôi theo giờ thật, còn người trực hết ca lúc
   14:00. Vì vậy phải tới cảnh 2 trong vòng 6 tiếng kể từ bước 2.
7. Để sẵn: một ảnh bất kỳ cho biên bản; ba tệp trong `docs/demo/` (`sao-ke-gia-lap.csv`, `chi-so-dien-nuoc-thang-11-2026.csv`,
   `chi-so-dien-nuoc-thang-12-2026.csv`); cửa sổ PowerShell đã đăng nhập SSH và có sẵn hai lệnh của cảnh 13; video dự phòng; điện thoại phát
   4G phòng khi mạng của trường chặn trang hoặc chặn SSH.
   Thêm **điện thoại để chuyển khoản**: app ngân hàng đã đăng nhập thử, đủ 2.000.000 ₫, hạn mức còn đủ, có 4G riêng. Dùng tài khoản **khác** tài khoản nhận
   của nhóm, vì không chuyển được cho chính nó. Tắt thông báo hiện số dư và đừng chiếu màn hình điện thoại này.
8. Chia việc: **một người bấm, một người nói**. Người nói cầm trang A4 và nhìn đồng hồ.

## 13 cảnh

**Tua** nghĩa là: thanh giờ demo → **Tùy chọn…** → gõ số ngày → **Tua** → đọc báo cáo → **OK**. Tua xong thì bấm **F5** ở tab sinh viên trước khi dùng tab đó.

### 03/11: ngày làm việc bình thường, 9,1 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 1 | Mở đầu | 1 | **Tổng quan**, ô Kỳ: Fall2026 rồi Spring2027. **Tiền → Dự báo kỳ tới** | Lấp đầy 15,0% (30/200 giường); Spring2027 đã thu 84.300.000 ₫. Dự báo 65 người, 131.300.000 ₫ | "Mở máy là thấy việc hôm nay. Số dự báo do công thức tính; số các kỳ cũ là giả lập." | 1 |
| 2 | WF-05 Sửa chữa | 2 → 1 | **Phòng của tôi** → **Báo hư hỏng** → Điện, mô tả, cho phép vào phòng → **Gửi phiếu**. Tab 1: **Vận hành → Sửa chữa** → mở phiếu → **Nhận việc** → **Đã sửa xong** → ghi kết quả → **Lưu** | Phiếu tự giao cho `quay@campusstay.test` đang trực | "Phiếu tự tới người đang trực tòa đó." | 1,2 |
| | ⚠ Chưa sửa xong | 2 → 1 → 2 | Tab 2: mở phiếu → **Chưa sửa xong** → ghi điều chưa ổn → **Gửi**. Tab 1: **Đã sửa xong** lần hai. Tab 2: **Đã sửa xong** | Phiếu mở lại cho đúng người cũ; dòng thời gian ghi đủ hai lần sửa; cuối cùng "Hoàn tất" | "Chỉ sinh viên xác nhận thì phiếu mới đóng." | 0,8 |
| 3 | WF-06 Kiểm phòng | 1 | **Vận hành → Kiểm tra phòng** → `KP-000001` → DOM_A-102 **Kiểm** → **Rèm** chọn **Hỏng**, ghi chú → **Lưu phòng** | "Đã lưu phòng DOM_A-102, mở 1 phiếu sửa chữa" | "Danh sách kiểm là đúng đồ của phòng này. Món hỏng tự thành phiếu sửa." | 0,9 |
| | ⚠ Kiểm chưa hết | 1 | **Gửi kết quả** → **Vẫn gửi** | Hỏi lại, rồi "Đã gửi kết quả và mở đợt kiểm bù" | "Phòng bị sót không mất dấu, hệ thống tự mở đợt bù." | 0,4 |
| 4 | WF-01 Gia hạn | 2 | **Đăng ký phòng** → **Gia hạn**. ⚠ Sửa số tiền giả lập thành `1000000` → **Giả lập đã chuyển khoản**. Rồi bấm lần nữa với số còn lại | "Đã trả một phần", giường chưa được giữ; trả nốt thì "Bạn giữ giường DOM_A-101 / B2" | "Trả thiếu thì chưa có giường. Đủ tiền thì tự xác nhận, không ai duyệt tay." | 1,5 |
| | ⚠ Điểm thấp | 3 | **Đăng ký phòng** | Dải đỏ: điểm 45, dưới mức 50; nút **Gia hạn** mờ | "Vi phạm nhiều thì không đăng ký được; máy chủ chặn, không chỉ màn hình." | 0,4 |
| 5 | WF-07 Đối soát | 1 | **Tiền → Thanh toán** → tab **Đối soát** → 31/10/2026 đến 02/11/2026 → chọn `sao-ke-gia-lap.csv` → **Đối soát** | Khớp 39 · Thiếu trong hệ thống 1 · Không có ở ngân hàng 1 · Lệch tiền 1 | "Khoản không có ở ngân hàng là khoản ghi tay khống; người ghi không tự đóng được." | 1,2 |
| | ⚠ Khoản bị sót | 1 | Dòng "Thiếu trong hệ thống" → **Ghi vào hóa đơn** → **Ghi** | "Đã ghi khoản tiền vào hóa đơn" | "Hệ thống gợi ý hóa đơn theo mã trong nội dung, người quyết định." | 0,4 |
| 6 | WF-08 Đổi phòng | 1 | **Vận hành → Đổi phòng** → đơn của `SE170020` → **Duyệt** → **Duyệt và hoán đổi** | "Đã duyệt đơn và đổi giường" | "Hai bạn đã đồng ý với nhau, quản lý duyệt một lần là xong cả hai." | 0,9 |
| | ⚠ Từ chối | 1 | Đơn của `GD190018` → **Từ chối** → lý do → **Gửi từ chối** | "Đã từ chối đơn" | "Từ chối thì phải ghi lý do, sinh viên đọc được." | 0,4 |

> Làm cảnh 2 **trước** cảnh 4. Ở bản `v3.0.0`, gia hạn xong thì "Phòng của tôi" chuyển sang kỳ sau và không còn nút **Báo hư hỏng**.

### 06/11: sinh viên mới và xếp phòng, 5,5 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 7 | WF-01 Đăng ký mới | 1 → 4 | **Tua 3**. ⚠ Tab 4 (E): **Đăng ký phòng** → Phòng 6 người có điều hòa → **Giữ chỗ** → **Không theo nhóm** → **Giữ chỗ**, rồi **để đó không trả** | Mã QR và đồng hồ đếm ngược | "Bạn này giữ chỗ mà không trả tiền. Lát nữa xem chuyện gì xảy ra." | 0,9 |
| | **Chuyển khoản thật** | 5 | Tab 5 (B): làm y như trên → lấy điện thoại **quét mã QR ở tab 5** → xem đúng **2.000.000 ₫** và nội dung `SEVQR CS…`, giữ nguyên cả hai → chuyển. **Để yên tab 5 trên màn hình**, không tua, không bấm giả lập | Trang tự đổi sang "Đã thanh toán", "Chờ xếp phòng" sau khi ngân hàng báo có | "Đây là tiền thật. Ngân hàng báo có thì đơn tự xác nhận, không ai bấm gì." Trong lúc chờ: "20 người giành 5 chỗ cùng lúc thì đúng 5 người được, có kiểm thử tự động." | 1,6 |
| 8 | WF-02 Xếp phòng | 1 | **Kỳ học → Spring2027 → Xếp phòng** → **Xem trước** → DOM_A-102 → **Giải thích bằng AI** → Esc | ⚠ 34 sẽ xếp, 7 ngoại lệ: nhóm 7 người không vừa phòng nào | "Thuật toán báo rõ ai chưa xếp được và vì sao. AI chỉ giải thích." | 1,5 |
| | | 1 | **Bỏ bản này** → bật **Cho phép tách nhóm quá lớn** → **Xem trước** → **Xác nhận xếp phòng** → **Xác nhận** | 41 sẽ xếp, 0 ngoại lệ. "Đã xác nhận: tạo 41 booking" | "Người quản lý quyết định, không phải máy." | 1,5 |

### 01/12 và 04/01: cuối kỳ cũ, đầu kỳ mới, 5,5 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 9 | WF-01, WF-04 | 1 | **Tua 25** | ⚠ Báo cáo tua: "1 đơn hết hạn, 1 hóa đơn bị hủy" | "Đó là bạn giữ chỗ lúc nãy. Chỗ đã tự quay về." | 0,4 |
| | WF-04 Chỉ số | 1 | **Chốt điện nước** → `11/2026` → **Mở tháng**. **Chỉ số điện nước** → Tháng 11/2026, Tòa A. ⚠ Phòng 101: điện cuối `10`, nước cuối `500` | "Chỉ số cuối điện nhỏ hơn chỉ số đầu", nút **Lưu** bị khóa | "Công tơ không chạy lùi, gõ nhầm là bị chặn ngay." | 0,8 |
| | | 1 | **Tải file CSV** (tháng 11) | "Đã ghi 8/8 phòng" | "Bình thường thì nhập một tệp cho cả tòa." | 0,4 |
| 10 | WF-03 Nhận phòng | 1 | **Tua 34**. **Quầy KTX** → `SE200035` → **Check-in** → **Tất cả Tốt** → thêm ảnh → **Xác nhận nhận phòng** | Kỳ mới mở, 29 người quá hạn trả phòng. Sau đó "Đang ở" | "Biên bản hỏi đúng tài sản của phòng này." | 1,7 |
| 11 | WF-04 Hóa đơn | 1 | **Chốt điện nước** → `12/2026` → **Mở tháng** → tải CSV tháng 12. Thẻ **Điện nước theo kỳ** → Fall2026 → **Mở đợt tính** → **Xem trước** → DOM_A-101 → Esc → **Phát hành** → **Đồng ý** | 12.382.000 ₫, 30 hóa đơn; `GD200003` ở 38 đêm trả 92.044 ₫ | "Chia theo số đêm ở, tổng khớp từng đồng." | 2,2 |

### 19/01: hai tuần sau, 4,8 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 12 | WF-03 Không đến | 1 | **Tua 15** | ⚠ 44 người không đến nhận phòng, giường được trả lại | "Tới hạn thì hệ thống tự làm, không cần ai nhớ." | 0,5 |
| | WF-03 Trả phòng | 1 | **Quầy KTX** → `MC170004` → **Check-out** → **Tất cả Tốt** → ⚠ **Đèn trần** chọn **Mất** → ảnh, lý do từ 20 ký tự → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**. **Tua 3** | Đèn 75.000 ₫ (300.000 chia 4 người), quá hạn 18 ngày 567.000 ₫; "1 lượt trả phòng được tự quyết toán" | "Sinh viên có 3 ngày để đồng ý hoặc khiếu nại trong app; không trả lời thì tự quyết toán." | 2 |
| | ⚠ WF-04 Nợ quá hạn | 1 | **Tổng quan** → Spring2027 → **Xem tất cả** ở phần công nợ | Đã thu 88.800.000 ₫; 30 hóa đơn quá hạn | "Số trên màn hình bằng đúng những gì vừa làm." | 0,6 |
| 13 | Nhật ký | 1 | **Hệ thống → Nhật ký kiểm toán** → **Kiểm tra toàn vẹn**. ⚠ Chạy lệnh sửa lén → kiểm tra → **Xem dòng**. Chạy lệnh khôi phục → kiểm tra | Xanh "Đạt" → đỏ, chỉ đúng dòng bị sửa → xanh lại | "Sửa thẳng trong cơ sở dữ liệu vẫn bị phát hiện." | 1,7 |

> Ở cảnh 13, bấm **Kiểm tra toàn vẹn** xong thì chờ giờ trong dòng "Kiểm tra lúc" đổi mới rồi hãy nói. Dải xanh của lần trước vẫn nằm đó
> trong lúc lần mới đang chạy.

Trước buổi, mở PowerShell và đăng nhập máy chủ:

```powershell
ssh -t -i $env:USERPROFILE\.ssh\campusstay_vps deploy@103.178.233.76 "cd /opt/campusstay && exec bash -l"
```

Tới cảnh 13, gõ trong cửa sổ đó lệnh sửa lén, rồi lệnh khôi phục. Mỗi lệnh phải in `UPDATE 1`:

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/sua-len-nhat-ky.sql
```

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/khoi-phuc-nhat-ky.sql
```

## Bị chậm giờ thì cắt theo thứ tự này

Cắt ca lỗi phụ trước, không bỏ hẳn luồng nào.

| Cắt | Bớt (phút) | Nói thay |
|---|---|---|
| 1. Cảnh 6, từ chối đơn | 0,4 | "Quản lý cũng có thể từ chối, bắt buộc ghi lý do." |
| 2. Cảnh 5, ghi khoản bị sót | 0,4 | "Khoản thiếu thì bấm Ghi vào hóa đơn." |
| 3. Cảnh 4, điểm thấp | 0,4 | "Điểm dưới 50 thì không đăng ký được." |
| 4. Cảnh 9, gõ chỉ số thấp | 0,8 | "Chỉ số thấp hơn tháng trước thì bị chặn." |
| 5. Cảnh 2, chưa sửa xong | 0,8 | "Chưa xong thì sinh viên bấm mở lại phiếu." |

**Hai mốc nhìn đồng hồ** (tính từ lúc bắt đầu slide): xong cảnh 6 ở khoảng phút 17, xong cảnh 8 ở khoảng phút 22. Trễ hơn 3 phút thì bắt đầu cắt.

## Khi có sự cố

- **Cảnh 7, chuyển khoản thật mà quá 1 phút trang chưa đổi**: nói "Ngân hàng báo có chậm" rồi bấm **Giả lập đã chuyển khoản** ở tab 5 để đi tiếp. Khoản
  thật tới sau sẽ hiện ở **Tiền → Thanh toán** là trả thừa, cần hoàn 2.000.000 ₫. Đó là cách xử lý đúng, có thể chiếu luôn. **Đừng tua** khi B chưa được ghi nhận đã trả.
- **Ngân hàng từ chối hoặc app lỗi**: bấm **Giả lập đã chuyển khoản**, đừng thử lại nhiều lần.
- **Phiếu ở cảnh 2 không có người giữ (ghi "—")**: giờ demo đã qua 14:00. Quản lý bấm **Nhận việc** như thường và nói: "Ngoài ca trực thì phiếu chờ quản lý giao."
- **AI không trả lời ở cảnh 8**: nói "AI hỏng thì xếp phòng vẫn chạy như thường" rồi đi tiếp.
- **Một tab sinh viên bị đăng xuất**: đăng nhập lại, lấy mã trong hộp thư ở tab 6 (đừng chiếu tab này). Hai lần gửi mã cho cùng một người phải cách nhau 60 giây.
- **Bước khác lỗi**: xem mục "Dự phòng" trong [`kich-ban-demo.md`](kich-ban-demo.md).
- **Mạng của trường hỏng**: chuyển sang 4G của điện thoại. Vẫn không được thì chạy bản trên máy cá nhân, hoặc chiếu video ngày 20/12.
  Video đó quay bản 3.0 nên không có cảnh 2, 3, 5, 6.

## Phần không chiếu, bị hỏi thì nói

- **Không chiếu được mọi ca lỗi**: Report 3 có 59 use case. Demo chọn ca lỗi dễ thấy nhất của mỗi luồng; các ca còn lại có test tự động (Report 5).
- **Khiếu nại bảng kê trả phòng** làm trong app của sinh viên. App 1.3.0 nối tới cùng máy chủ demo, nhưng
  nhóm chưa thử app với bản vừa cập nhật, nên chỉ nói, không chiếu.
- **Buộc rời giữa kỳ** (nửa sau của WF-08) và **báo đã chuyển khoản** (nửa đầu của WF-07): có trong bản `main`, mở menu tương ứng nếu được hỏi.

## So với kịch bản cũ

`kich-ban-demo.md` và `DemoScriptIT` vẫn dùng số bước cũ của bản 3.0.

| Cảnh mới | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Bước cũ | 1 | — | — | 2, 2b | — | — | 3, 4 | 5 | 9 | 6 | 6b | 8, 10, 11 | 12 |

Bước 7 cũ (đổi phòng tại quầy) đã bỏ, vì cảnh 6 chiếu đơn đổi phòng.

Chạy thử tự động cả 13 cảnh: xem `KICH_BAN=bao-ve` trong [`scripts/demo-video/README.md`](../../scripts/demo-video/README.md).

## Dự phòng: chạy trên máy cá nhân

Nên chuẩn bị sẵn trước giờ bảo vệ. Kịch bản dùng cơ sở dữ liệu riêng `campusstay_baove`, nên dữ liệu `campusstay_fpt` đang có trên máy không bị đụng tới.
**Đừng dùng `scripts/demo-reset.ps1` cho kịch bản này**: lệnh đó xóa mọi cơ sở dữ liệu của dự án trên máy.

1. Lấy mã `main` mới nhất. Tắt backend đang chạy ở cổng 8080, nếu có.
2. Tạo cơ sở dữ liệu trống, ở thư mục gốc repo (PowerShell). Muốn làm lại từ đầu thì tắt backend rồi chạy lại đúng hai lệnh sau:

   ```powershell
   docker compose up -d postgres mailpit
   ```

   ```powershell
   docker compose exec postgres psql -U campusstay -d postgres -c "DROP DATABASE IF EXISTS campusstay_baove WITH (FORCE)" -c "CREATE DATABASE campusstay_baove"
   ```

3. Chạy backend, trong thư mục `backend`. Muốn có lời giải thích của AI ở cảnh 8 thì đặt biến `ANTHROPIC_API_KEY` trong cùng
   cửa sổ trước khi chạy. `DOOR_CODE_KEY` là khóa bắt buộc phải có; giá trị trong lệnh chỉ dùng cho máy demo:

   ```powershell
   $env:DATABASE_URL = 'jdbc:postgresql://localhost:5432/campusstay_baove'; $env:DOOR_CODE_KEY = [Convert]::ToBase64String([byte[]](1..32)); .\mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"
   ```

4. Chạy web, trong thư mục `frontend`:

   ```powershell
   npm run dev
   ```

**Ở bản này đừng quét mã QR nào**: SePay báo tiền về campusstay.bid, máy cá nhân không nhận được. Cảnh 7 dùng nút **Giả lập đã chuyển khoản**.

Mở 6 tab như trên, thay địa chỉ bằng `http://localhost:5173`; tab 6 là `http://localhost:8025` (Mailpit, xem mã OTP). Không cần đổi email sinh viên.
Hai lệnh của cảnh 13, ở thư mục gốc repo:

```powershell
docker compose cp docs/demo/sua-len-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/sua-len-nhat-ky.sql
```

```powershell
docker compose cp docs/demo/khoi-phuc-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/khoi-phuc-nhat-ky.sql
```
