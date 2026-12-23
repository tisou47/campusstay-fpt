# Kịch bản 14 cảnh (bản trước, chỉ dùng làm đường lùi)

> **Không dùng cho buổi bảo vệ.** Kịch bản chính là [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md). File này chỉ chạy đúng với mã `54cd9bd` và dữ liệu mẫu cũ (sv001 là `AI180001`).

Hội đồng cấp Trường cho tối đa **40 phút cho cả slide và demo** (nhóm hiểu là chưa tính phần hỏi đáp). Chia như sau:

| Phần | Phút |
|---|---|
| Slide 1 tới 11 của [`CampusStay_Defense.pptx`](../ho-so/bao-ve/CampusStay_Defense.pptx) | 7,5 |
| Demo 14 cảnh | 28,1 (ước tính) |
| Slide 12, kết luận | 0,5 |
| Dự phòng | 3,9 |

Tám luồng là WF-01 tới WF-08 trong Report 3. 14 cảnh đi qua đủ 37 chức năng (use case) của tám luồng, xem [bảng đối chiếu](#37-chức-năng-nằm-ở-cảnh-nào).
Các con số trong file lấy từ lần chạy thử tự động ngày 23/12 trên dữ liệu mới tạo, bằng đúng mã đang chạy trên máy chủ (commit `54cd9bd`).

> **Số phút là ước tính, nhóm chưa bấm giờ với người trình bày.** Cách tính: mỗi lần bấm 3 giây, mỗi chữ gõ 0,25 giây, mỗi cảnh 25 giây lời nói, mỗi lần
> tua 10 giây, chờ ngân hàng báo có 60 giây, đọc lời AI 20 giây. Cả demo có khoảng 350 lần bấm, nên chỉ cần chậm thêm 1 giây mỗi lần bấm là dài thêm gần 6 phút, vượt
> phần dự phòng. Phải tập có bấm giờ, và nhớ [thứ tự cắt](#bị-chậm-giờ-thì-cắt-theo-thứ-tự-này).

| Tài liệu | Dùng khi nào |
|---|---|
| File này | Tập và chuẩn bị |
| [`kich-ban-14-canh-a4.pdf`](kich-ban-14-canh-a4.pdf) | In ra cầm tay khi trình bày, một trang |
| [`kich-ban-demo.md`](kich-ban-demo.md) | Câu hỏi phản biện kèm test. Kịch bản 12 bước trong đó là bản cũ, số liệu khác file này |
| [`tom-tat-13-module.md`](tom-tat-13-module.md) | Trả lời câu hỏi về 13 module |
| Slide 14 tới 21 | Bị hỏi về thuật toán: slide 14 là mục lục, gõ số slide rồi **Enter** để nhảy tới |

**Demo trên https://campusstay.bid.** Từ 23/12 máy chủ chạy bản `main`, đủ 13 module (cơ sở dữ liệu V43). Hồ sơ đã nộp mô tả bản 3.0,
nên bị hỏi thì nói: bản demo là bản 3.0 cộng các module làm thêm. Dự phòng: chạy cùng bản này trên máy cá nhân, xem
[phần cuối file](#dự-phòng-chạy-trên-máy-cá-nhân).

> **Chuyển khoản thật đúng một lần, ở cảnh 7, tab 6 (bạn B): 2.000.000 ₫.** Tiền vào thẳng tài khoản VietinBank của nhóm. Các mã QR khác (A ở cảnh 4 và 13,
> E ở cảnh 7) cũng trỏ tới tài khoản thật nhưng **không quét**: A dùng nút **Giả lập đã chuyển khoản**, E cố ý để hết hạn.

## Tập trên máy chủ (23/12)

Làm phần chuẩn bị bên dưới rồi đi hết 14 cảnh một lượt, có bấm giờ. Bốn điều chỉ thử được trên máy chủ thật:

- Mã OTP có về hộp thư của nhóm không.
- **Chuyển khoản thật** ở cảnh 7. Muốn tập ít tốn tiền: ở tab 6, giả lập `1998000` trước, mã QR đổi thành phần còn lại 2.000 ₫, rồi quét và chuyển
  2.000 ₫. Đơn phải tự đổi sang "Đã thanh toán". Bấm giờ từ lúc chuyển tới lúc màn hình đổi. Không thấy đổi thì mở lịch sử webhook trên my.sepay.vn.
- **Giải thích bằng AI** ở cảnh 8, phòng DOM_A-102. Lần chạy thử không có khóa AI nên chưa thử được. Lời đã lưu có thể không khớp bản này, khi đó lần bấm đầu
  phải gọi Claude. Đọc xem lời có đúng không; lời được giữ sau khi đặt lại demo, nên hôm sau hiện ngay nếu làm đúng các bước trước cảnh 8.
- **App 1.3.0 trên điện thoại** ở cảnh 12 (trả phòng, khiếu nại, số tài khoản nhận hoàn). **Chưa ai thử app trên máy thật với bản máy chủ này**: lần chạy thử gọi
  thẳng máy chủ bằng đúng địa chỉ và dữ liệu mà app gửi. Tập mà hỏng thì hôm sau dùng [đường lùi tại quầy](#điện-thoại-hỏng-ở-cảnh-12).

## Chuẩn bị (24/12, bắt đầu lúc 12:30, khoảng 40 phút)

1. Báo cả nhóm ngừng dùng campusstay.bid (web và app). Từ lúc này tới hết buổi, chỉ người bấm demo được thao tác.
2. Đặt lại dữ liệu demo (PowerShell). Lệnh **xóa mọi dữ liệu và ảnh** trên máy chủ rồi nạp lại dữ liệu mẫu, giữ lời giải thích của AI. Gõ `xoa`
   để xác nhận, chờ khoảng 30 giây sau khi lệnh xong:

   ```powershell
   ssh -t -i $env:USERPROFILE\.ssh\campusstay_vps deploy@103.178.233.76 "cd /opt/campusstay && deploy/demo-reset.sh"
   ```

3. Đăng nhập quản lý `manager.tanuyen@fpt.edu.vn`, mật khẩu của máy chủ. Quên thì xem trên máy chủ: `grep ADMIN_PASSWORD /opt/campusstay/.env`.
4. Mã OTP gửi qua email thật, còn sinh viên mẫu có email giả. Vào **Vận hành → Sinh viên**, tìm từng bạn `AI180001`, `IA170012`, `IA200027`,
   `IA180037`, `SE200035` → mở → **Sửa** → đổi ô Email sang hộp thư thật của nhóm. Mỗi bạn một địa chỉ khác nhau; Gmail nhận cả dạng `ten+a@gmail.com`,
   `ten+b@gmail.com`, thư đều về `ten@gmail.com`. Đặt lại demo lần nữa thì phải đổi lại bước này.
5. Mở **một cửa sổ trình duyệt, 7 tab** theo đúng thứ tự dưới đây. Mỗi tab giữ một lần đăng nhập riêng trong 8 giờ, nên giữa buổi
   không phải đăng xuất hay chờ mã OTP. Đừng nhân đôi tab đã đăng nhập, hãy mở tab mới rồi gõ địa chỉ.

   | Tab | Mở trang | Đăng nhập | Dùng ở cảnh |
   |---|---|---|---|
   | 1 | https://campusstay.bid | Quản lý (bước 3) | Mọi cảnh |
   | 2 | https://campusstay.bid | A: `AI180001` | 1, 2, 4, 5, 11, 13 |
   | 3 | https://campusstay.bid | D: `IA170012` | 4, 6 |
   | 4 | https://campusstay.bid | F: `IA200027` | 6 |
   | 5 | https://campusstay.bid | E: `IA180037` | 7 |
   | 6 | https://campusstay.bid | B: `SE200035` | 7 |
   | 7 | Hộp thư của nhóm | Để lấy mã OTP lúc chuẩn bị | Dự phòng, không chiếu |

   Mỗi sinh viên xin tối đa 5 mã mỗi giờ, nên đăng nhập một lần rồi để yên tab.

   **Điện thoại**: cài app **1.3.0**, đăng nhập B (`SE200035`, cách lần xin mã ở tab 6 ít nhất 60 giây), mở sẵn phần chiếu màn hình điện thoại lên máy chiếu.

6. Thanh giờ demo phải ghi **03/11/2026**. Giờ demo bắt đầu ở 08:00 lúc đặt lại rồi trôi theo giờ thật, còn người trực hết ca lúc
   14:00. Vì vậy phải **báo hỏng (đầu cảnh 1)** trước mốc đó, tức trong vòng 6 tiếng kể từ bước 2.
7. Để sẵn: một ảnh bất kỳ cho biên bản; ba tệp **của dữ liệu cũ** trong `docs/demo/du-lieu-14-canh/` (đừng lấy tệp cùng tên ở `docs/demo/`: `sao-ke-gia-lap.csv`, `chi-so-dien-nuoc-thang-11-2026.csv`,
   `chi-so-dien-nuoc-thang-12-2026.csv`); cửa sổ PowerShell đã đăng nhập SSH và có sẵn hai lệnh của cảnh 14; video dự phòng; điện thoại phát
   4G phòng khi mạng của trường chặn trang hoặc chặn SSH.
   Thêm **điện thoại để chuyển khoản**: app ngân hàng đã đăng nhập thử, đủ 2.000.000 ₫, hạn mức còn đủ, có 4G riêng. Dùng tài khoản **khác** tài khoản nhận
   của nhóm, vì không chuyển được cho chính nó. Tắt thông báo hiện số dư và đừng chiếu màn hình điện thoại này.
8. Chia việc: **một người bấm, một người nói**. Người nói cầm trang A4 và nhìn đồng hồ.

## 14 cảnh

**Tua** nghĩa là: thanh giờ demo → **Tùy chọn…** → gõ số ngày → **Tua** → đọc báo cáo → **OK**. Tua xong thì bấm **F5** ở tab sinh viên trước khi dùng tab đó.
Không tua lùi được. ⚠ là ca lỗi hoặc ca bị chặn.

### 03/11: ngày làm việc bình thường, 11,8 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 1 | Mở đầu | 2 → 1 | Tab 2 (A), **làm trước tiên**: **Phòng của tôi** → **Báo hư hỏng** → Điện, Khẩn, "Quạt trần kêu to" → **Gửi phiếu**. Tab 1: **Tổng quan**, ô Kỳ: Fall2026 | "Đã gửi phiếu" (`SC-000006`). Lấp đầy 15,0% | "Sinh viên vừa báo hỏng quạt. Trong lúc hệ thống tìm người, xem tổng quan." | 1 |
| 2 | WF-05 Sửa chữa | 1 | **Vận hành → Sửa chữa**: chỉ vào cột người giữ của `SC-000006`. **Vận hành → Nhân viên và lịch trực** → mở `quay@campusstay.test` → **Chuyển cho** `manager.tanuyen` → **Chuyển phiếu**. Cùng ngăn đó: **Tòa phụ trách** thêm DOM_B → **Lưu tòa**; giờ kết thúc ca cuối `15:00` → **Lưu ca tuần này** | Phiếu tự giao cho `quay@campusstay.test` đang trực; "Đã chuyển 4 phiếu"; "Đã lưu tòa"; "Đã lưu ca tuần này" | "Phiếu tự tới người đang trực tòa đó. Người đó bận thì chuyển hết phiếu cho người khác." | 1,2 |
| | ⚠ Chưa sửa xong | 1 → 2 → 1 → 2 | **Sửa chữa** → `SC-000006` → **Nhận việc** → **Đã sửa xong** → ghi kết quả → **Lưu**. Tab 2: mở phiếu → **Chưa sửa xong** → ghi điều chưa ổn → **Gửi**. Tab 1 (F5): **Đã sửa xong** lần hai. Tab 2: **Đã sửa xong** | Phiếu mở lại cho đúng người cũ; cuối cùng "Sinh viên xác nhận đã sửa" | "Sinh viên nói chưa xong thì phiếu mở lại." | 1,2 |
| 3 | WF-06 Kiểm phòng | 1 | **Phòng và kỳ → Tài sản phòng** → Tình trạng: Hỏng → mở món đầu → **Đổi tình trạng** → Tốt, lý do → **Lưu**. **Vận hành → Kiểm tra phòng** → tab **Lịch** → **Tạo lịch**: "Kiểm tra trước Tết", DOM_B, 05/11/2026 → **Lưu** | Sổ tài sản từng món; "Đã tạo lịch" | "Mỗi món đồ có mã và lịch sử riêng." | 1 |
| | ⚠ Kiểm chưa hết | 1 | Tab **Đợt kiểm** → `KP-000001` → DOM_A-102 **Kiểm** → **Rèm** chọn **Hỏng**, ghi chú → **Lưu phòng** → **Gửi kết quả** → **Vẫn gửi** | "mở 1 phiếu sửa chữa"; hỏi lại rồi "mở đợt kiểm bù" | "Món hỏng tự thành phiếu sửa. Phòng bị sót không mất dấu." | 1 |
| 4 | WF-01 Mở kỳ | 1 | **Phòng và kỳ → Kỳ học** → **Thêm kỳ**: Summer 2027, 10/05/2027 tới 31/08/2027 → **Lưu** → mở Summer2027 → tab **Giá** → kỳ nguồn Spring2027 → **Chép giá từ kỳ…** → đồng ý | "Đã chép 3 mức giá" | "Mở kỳ mới chỉ cần ngày và giá." | 0,9 |
| | ⚠ Điểm thấp, rồi gia hạn | 3 → 2 | Tab 3 (D): **Đăng ký phòng**. Tab 2 (A): **Đăng ký phòng** → **Gia hạn**, **chưa trả tiền** | D: "dưới mức tối thiểu 50". A: mã QR, nội dung chuyển khoản | "Vi phạm nhiều thì không đăng ký được. Bạn A thì được giữ giường cũ." | 0,6 |
| 5 | WF-07 Tiền chưa thấy | 2 → 1 | Tab 2 (A): **Tôi đã chuyển khoản** → `1200000`, 02/11/2026, mã `DEMO26306002` → **Gửi báo cáo**. Tab 1: **Tiền → Thanh toán** → tab **Đối soát** → 31/10/2026 đến 02/11/2026 → chọn `sao-ke-gia-lap.csv` → **Đối soát** | "Đã báo cho quản lý KTX". Khớp 39 · Thiếu trong hệ thống 1 · Không có ở ngân hàng 1 · Lệch tiền 1 | "Sinh viên chuyển rồi mà hệ thống chưa thấy. So với sao kê thì lộ ra ngay." | 0,9 |
| | ⚠ Xử lý chỗ lệch | 1 | **Ghi vào hóa đơn** → **Ghi**. Dòng "Không có ở ngân hàng" → **Đóng** → ghi chú → **Đóng chỗ lệch** | "Đã ghi khoản tiền vào hóa đơn" | "Hệ thống gợi ý, người quyết định, chỗ nào đóng cũng có ghi chú." | 0,5 |
| | WF-01 Ghép tiền | 1 → 2 | Tab **Sinh viên báo đã chuyển** → dòng `AI180001` **Ghép** → đồng ý. Tab 2 (F5): sửa số tiền giả lập thành `1400000` → **Giả lập đã chuyển khoản** | ⚠ "Đã trả một phần", chưa có giường; trả thêm thì "Bạn giữ giường DOM_A-101 / B2" (thừa 100.000 ₫, hoàn ở cảnh 12) | "Trả thiếu thì chưa có giường. Đủ tiền thì tự xác nhận." | 0,7 |
| 6 | WF-08 Đổi chỗ ở | 4 → 3 → 1 | Tab 4 (F): **Phòng của tôi** → **Đồng ý** → **Đồng ý hoán đổi**. Tab 3 (D): **Phòng của tôi** → **Xin đổi phòng** → lý do → **Gửi đơn**. Tab 1: **Vận hành → Đổi phòng** → đơn của `IA200027` → **Duyệt** → **Duyệt và hoán đổi**. Đơn `GD190018` → **Duyệt** → Giường mới **DOM_B-104** → **Duyệt và chuyển** | "Đã duyệt đơn và đổi giường" hai lần; "Không chênh lệch" | "Hai bạn đồng ý với nhau, quản lý duyệt một lần là xong cả hai." | 1,3 |
| | ⚠ Từ chối | 1 | Đơn `IA170012` → **Từ chối** → lý do → **Gửi từ chối** | "Đã từ chối đơn" | "Từ chối thì phải ghi lý do." | 0,4 |
| | WF-08 Buộc rời | 1 → 3 | **Vận hành → Buộc rời** → mở `MC170024` → **Hủy quyết định** → lý do → **Đồng ý hủy**. **Ra quyết định** → `IA170012`, Kỷ luật, ghi chú, hạn 10/11/2026 → **Tiếp tục** → **Đồng ý ra quyết định**. Tab 3 (F5) | "Đã hủy quyết định"; "Đã ra quyết định"; D thấy phải trả phòng | "Người quyết định, hệ thống chỉ nhắc. Quyết sai thì hủy được." | 1,1 |

> **Các chỗ dễ sai trước khi tua:**
>
> - Cảnh 2: hệ thống giao phiếu **mỗi phút một lần** (BR-NV-05), lần chạy thử chờ từ 9 tới 45 giây. Vì vậy báo hỏng ngay đầu cảnh 1, rồi mới chiếu Tổng quan. Phiếu
>   còn ghi "—" thì nói thêm một câu và bấm **F5**; chỉ chuyển phiếu khi `SC-000006` đã có người giữ.
> - Cảnh 2: phiếu đã nhận có thêm nút **Không hỏng**. Đừng bấm: phiếu sẽ bị hủy, không làm tiếp được ca "Chưa sửa xong".
> - Cảnh 1 phải làm **trước** cảnh 5: gia hạn xong thì trang của A có thể chuyển sang kỳ sau.
> - Cảnh 6: `GD190018` phải sang **DOM_B-104**, phòng đang có người. Chọn phòng trống thì tệp chỉ số không có phòng đó, và **cảnh 11 không xem trước được hóa đơn**.

### 06/11: sinh viên mới và xếp phòng, 4,3 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 7 | WF-01 Đăng ký theo nhóm | 1 → 5 | **Tua 3**. Tab 5 (E): **Đăng ký phòng** → Phòng 6 người có điều hòa → **Giữ chỗ** → **Tạo nhóm mới** → **Giữ chỗ**. Đọc **mã nhóm** 6 ký tự, rồi **để đó không trả** | Báo cáo tua: lịch vừa tạo tự mở đợt kiểm 18 phòng. E: mã nhóm, mã QR, đồng hồ đếm ngược | "Bạn này rủ bạn cùng phòng nhưng không trả tiền. Lát nữa xem chuyện gì xảy ra." | 0,8 |
| | **Chuyển khoản thật** | 6 | Tab 6 (B): **Khảo sát** → trả lời 6 câu → **Lưu câu trả lời**. **Đăng ký phòng** → cùng loại phòng → **Giữ chỗ** → **Vào nhóm bằng mã** → gõ mã của E → **Giữ chỗ** → lấy điện thoại **quét mã QR ở tab 6** → xem đúng **2.000.000 ₫** và nội dung `SEVQR CS…`, giữ nguyên cả hai → chuyển. **Để yên tab 6**, không tua, không bấm giả lập | Trang tự đổi sang "Đã thanh toán", "chờ xếp phòng" sau khi ngân hàng báo có | "Đây là tiền thật. Ngân hàng báo có thì đơn tự xác nhận." Trong lúc chờ: "20 người giành 5 chỗ cùng lúc thì đúng 5 người được, có kiểm thử tự động." | 2 |
| 8 | WF-02 Xếp phòng | 1 | **Kỳ học → Spring2027 → Xếp phòng** → **Xem trước** → DOM_A-102 → **Giải thích bằng AI** → Esc | ⚠ 34 sẽ xếp · 7 ngoại lệ: nhóm 7 người không vừa phòng nào. Phòng DOM_A-102 điểm trung bình 46,5 | "Thuật toán báo rõ ai chưa xếp được và vì sao. AI chỉ giải thích." | 0,8 |
| | | 1 | Dòng ngoại lệ đầu → **Xếp tay** → chọn giường đầu → **Xếp vào giường này**. Bật **Cho phép tách nhóm quá lớn** → **Chạy lại** → **Xác nhận xếp phòng** → **Xác nhận** | ⚠ "Dữ liệu đã thay đổi kể từ lúc xem trước", rồi 0 ngoại lệ. "Đã xác nhận: tạo 40 booking" | "Người quản lý quyết định. Dữ liệu đổi thì bản cũ không xác nhận được nữa." | 0,7 |

> Mã nhóm sinh ngẫu nhiên mỗi lần, người nói ghi ra giấy ngay khi thấy.

### 01/12 và 04/01: cuối kỳ cũ, đầu kỳ mới, 5,9 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 9 | WF-04 Chỉ số | 1 | **Tua 25**. **Tiền → Chốt điện nước** → `11/2026` → **Mở tháng**. **Chỉ số điện nước** → Tháng 11/2026, Tòa A. ⚠ Phòng 101: điện cuối `10`, nước cuối `500`. Rồi **Tải file CSV** (tháng 11) | ⚠ Báo cáo tua: "1 đơn hết hạn, 1 hóa đơn bị hủy" (bạn E); 1 sinh viên quá hạn rời được nhắc (bạn D). "Chỉ số cuối điện nhỏ hơn chỉ số đầu". "Đã ghi 8/8 phòng" | "Chỗ của bạn không trả tiền đã tự quay về. Công tơ không chạy lùi, gõ nhầm là bị chặn." | 1,2 |
| | WF-08 Buộc trả phòng | 1 | **Quầy KTX** → tab **Cần check-out bắt buộc** → `IA170012` **Check-out** → **Tất cả Tốt** → **Đèn trần** chọn **Mất**, ghi chú → **Tính quyết toán** → **Lập biên bản và gửi bảng kê** | Lý do "Kỷ luật, chấm dứt dịch vụ"; hư hỏng 75.000 ₫; hoàn tiền phòng 0 ₫ | "Hệ thống không tự đuổi ai, quầy làm thủ tục." | 0,8 |
| | WF-03 Đổi mã cửa | 1 | **Việc cần làm** → Loại việc: **Nhập/đổi mã cửa** → `IA170012` → mã `482615` → **Lưu mã** | "Đã đổi mã" | "Có người rời là có việc đổi mã cửa." | 0,5 |
| 10 | WF-03 Nhận phòng | 1 | **Tua 34**. **Quầy KTX** → `SE200035` → **Check-in** → **Tất cả Tốt** → thêm ảnh → **Xác nhận nhận phòng** | ⚠ 28 đơn quá hạn trả phòng; Fall2026 đóng, Spring2027 mở; 1 sinh viên ở lại giường cũ được chuyển kỳ. "Đã nhận phòng" | "Sang kỳ mới, hệ thống tự làm hết các việc này." | 1 |
| | WF-03 Đổi phòng tại quầy | 1 | **Kỳ học → Spring2027 → Đang ở** → lọc trạng thái **Đang ở** → `SE200035` **Đổi phòng** → Giường mới gõ `A-202`, chọn dòng đầu → lý do → **tick "Lập biên bản nhận phòng ở phòng mới"** → **Tất cả Tốt** → **Đổi phòng** | "Thu thêm 500.000 ₫ (hóa đơn hạn 7 ngày)" | "Sang phòng đắt hơn thì tự tính phần chênh." | 0,9 |
| 11 | WF-04 Hóa đơn | 1 → 2 | **Chốt điện nước** → `12/2026` → **Mở tháng** → **Chỉ số điện nước** → tải CSV tháng 12. **Chốt điện nước** → tab **Điện nước theo kỳ** → Fall2026 → **Mở đợt tính** → **Xem trước** → DOM_A-101 → Esc → **Phát hành** → đồng ý. Tab 2 (F5): **Hóa đơn** | 12.382.000 ₫, 8 phòng vượt định mức, 30 hóa đơn; `GD200003` ở 38/270 đêm trả 92.044 ₫. A phải trả 280.978 ₫ | "Chia theo số đêm ở, tổng khớp từng đồng." | 1,5 |

> Cảnh 10: **đừng quên tick lập biên bản ở phòng mới**. Quên thì lúc trả phòng không có mốc để so, cảnh 12 ra tiền hư hỏng 0 ₫ và không có gì để khiếu nại.

### 19/01: hai tuần sau, 6,1 phút

| # | Luồng | Tab | Bấm gì | Hội đồng thấy | Nói một câu | Phút |
|---|---|---|---|---|---|---|
| 12 | WF-03 Trả phòng trên app | 1 → điện thoại | **Tua 15**. Điện thoại (B): tab **Phòng** → **Trả phòng** → **Lập biên bản trả phòng** → **Tất cả Tốt** → **Đèn trần** chọn **Mất**, ghi chú, chụp ảnh → 2 ảnh toàn cảnh → **Nộp biên bản và trả phòng** → **Nộp** | ⚠ 44 người không đến nhận phòng, giường được trả lại. App: "Đã trả phòng" | "Sinh viên tự lập biên bản, có ảnh chụp tại chỗ." | 1,1 |
| | Kiểm phòng, bảng kê | 1 | **Việc cần làm** → Loại việc: **Kiểm tra phòng và đổi mã cửa** → `SE200035` → lý do rời: **Lý do khách quan từ nhà trường** → **Tính bảng kê** → **Xác nhận kiểm tra** | Hư hỏng 300.000 ₫; hoàn tiền phòng 1.676.000 ₫. "Đã gửi bảng kê" | "Mất một đèn 300.000 đồng, phần tiền phòng chưa ở thì trả lại." | 0,7 |
| | ⚠ Khiếu nại | điện thoại → 1 | Điện thoại: **Xem bảng kê** → **Khiếu nại** → lý do từ 20 ký tự → **Gửi khiếu nại**. Tab 1 (F5): **Việc cần làm** → Loại việc: **Khiếu nại bảng kê** → `SE200035` → **Miễn**, lý do → **Quyết định và quyết toán** → **Quyết định** | "Đã quyết định khiếu nại và quyết toán" | "Sinh viên có quyền không đồng ý, quản lý xem lại từng món." | 0,8 |
| | Hoàn tiền | điện thoại → 1 | Điện thoại: hồ sơ → **Số tài khoản nhận tiền hoàn** → nhập **số giả** `0000000000` → **Lưu**. Tab 1: **Thanh toán** → tab **Cần hoàn** → **Xuất CSV** → F5 → dòng `SE200035` ⚠ **Ngân hàng trả lại** → lý do → **Ghi nhận**. Dòng `AI180001` → **Đã hoàn** → mã `FT27019001` → **Lưu** | Tệp danh sách chuyển khoản; "Đã ghi ngân hàng trả lại"; "Đã ghi nhận hoàn tiền" (100.000 ₫) | "Hệ thống không tự chuyển tiền. Ngân hàng trả lại thì khoản đó quay về hàng chờ." | 1 |
| 13 | WF-04 Công nợ | 2 → 1 | Tab 2 (A): **Hóa đơn** → **Xem chi tiết và cách trả** → **Giả lập đã chuyển khoản**. Tab 1: **Tiền → Công nợ** → **Đã rời / chưa ở** → **Xuất CSV**. **Thanh toán** → **Hóa đơn** → tìm `IA170012` → mở dòng đầu → ⚠ **Xóa nợ** → lý do → **Xóa nợ**. **Tổng quan** → Spring2027 | Nợ của người đã rời 360.035 ₫ (2 hóa đơn của `IA170012`). "Đã xóa nợ". Tổng quan: đã thu 87.124.000 ₫, công nợ 12.115.987 ₫, cần hoàn 2.676.000 ₫ | "Xóa nợ phải có lý do, và nằm lại trong nhật ký." | 1,5 |
| 14 | Nhật ký | 1 | **Hệ thống → Nhật ký kiểm toán** → **Kiểm tra toàn vẹn**. ⚠ Chạy lệnh sửa lén → kiểm tra → **Xem dòng**. Chạy lệnh khôi phục → kiểm tra | Xanh "Đạt" → đỏ, chỉ đúng dòng bị sửa → xanh lại | "Sửa thẳng trong cơ sở dữ liệu vẫn bị phát hiện." | 1 |

> - Cảnh 12: thông báo "Đã gửi bảng kê" nằm trên đầu màn hình khoảng 8 giây và che nút **Tùy chọn…** của thanh giờ demo.
> - Cảnh 12: ở màn hình 1366 px, nút **Ngân hàng trả lại** bị cắt mép phải; thu nhỏ trang còn 90% (**Ctrl** và **-**) thì dễ bấm hơn. Nút này chỉ hiện **sau khi xuất CSV và F5**.
> - Cảnh 12: app 1.3.0 vẫn ghi "Kế toán chuyển tiền hoàn", dù hệ thống nay giao việc đó cho quản lý KTX. Bị hỏi thì nói app chưa phát hành bản mới.

> Ở cảnh 14, bấm **Kiểm tra toàn vẹn** xong thì chờ giờ trong dòng "Kiểm tra lúc" đổi mới rồi hãy nói. Dải xanh của lần trước vẫn nằm đó
> trong lúc lần mới đang chạy.

Trước buổi, mở PowerShell và đăng nhập máy chủ:

```powershell
ssh -t -i $env:USERPROFILE\.ssh\campusstay_vps deploy@103.178.233.76 "cd /opt/campusstay && exec bash -l"
```

Tới cảnh 14, gõ trong cửa sổ đó lệnh sửa lén, rồi lệnh khôi phục. Mỗi lệnh phải in `UPDATE 1`:

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/sua-len-nhat-ky.sql
```

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/khoi-phuc-nhat-ky.sql
```

## Bị chậm giờ thì cắt theo thứ tự này

Cắt phần phụ trước, không bỏ hẳn luồng nào. Số phút bớt được cũng là ước tính.

| Cắt | Bớt (phút) | Mất chức năng | Nói thay |
|---|---|---|---|
| 1. Cảnh 6, D xin đổi rồi bị từ chối | 0,6 | Không | "Quản lý cũng có thể từ chối, bắt buộc ghi lý do." |
| 2. Cảnh 2, sửa lần hai | 0,6 | Không | "Chưa xong thì sinh viên bấm mở lại phiếu." Khi đó tab 2 bấm luôn **Đã sửa xong** |
| 3. Cảnh 6, hủy quyết định của `MC170024` | 0,3 | Nửa UC-38 | "Quyết định ra rồi vẫn hủy được." Báo cáo tua 25 sẽ ghi 2 người quá hạn rời thay vì 1 |
| 4. Cảnh 12, ngân hàng trả lại | 0,3 | Nửa UC-25 | "Ngân hàng trả lại thì khoản đó quay về hàng chờ." |
| 5. Cảnh 5, đóng chỗ lệch | 0,3 | Không | "Chỗ lệch còn lại thì đóng, bắt buộc ghi chú." |
| 6. Cảnh 2, gán tòa và ca trực | 0,3 | UC-54 | "Tòa và ca trực xếp ngay ở ngăn này." |
| 7. Cảnh 8, xếp tay | 0,2 | UC-15 | "Quản lý xếp tay được từng người." Không xếp tay thì phải bấm **Bỏ bản này** rồi **Xem trước**, vì không có nút **Chạy lại** |
| 8. Cảnh 3, tạo lịch | 0,5 | UC-40 | "Đợt kiểm mở theo lịch đặt trước." |
| 9. Cảnh 4, thêm kỳ | 0,7 | UC-12 | "Mở kỳ mới chỉ cần ngày và giá." |

Cắt hết là bớt khoảng 3,8 phút. Các đường cắt này **chưa chạy thử**; số tiền ở các cảnh sau không phụ thuộc vào chúng, trừ chỗ đã ghi. **Không cắt**: báo hỏng ở cảnh 1, A gia hạn, `GD190018` sang DOM_B-104,
đổi phòng ở cảnh 10 (cảnh 12 dùng số tiền của phòng mới).

**Mốc nhìn đồng hồ** (tính từ lúc bắt đầu slide):

| Xong cảnh | 3 | 6 | 8 | 11 | 12 | 14 |
|---|---|---|---|---|---|---|
| Phút thứ | 13 | 19 | 24 | 30 | 33 | 36 |

Trễ hơn 2 phút ở mốc nào thì cắt ngay các mục còn ở phía trước. Quá phút 36 mà chưa xong cảnh 12 thì bỏ cảnh 13, làm cảnh 14 rồi kết luận.

## 37 chức năng nằm ở cảnh nào

| Luồng | Chức năng (use case trong Report 3) và cảnh |
|---|---|
| WF-01 | UC-01 đăng nhập OTP: **lúc chuẩn bị**, chỉ nói, mở lại được nếu hội đồng muốn xem · UC-03 gia hạn: 4 · UC-04 đăng ký mới: 7 · UC-05 lập nhóm: 7 · UC-06 trả bằng VietQR: 5, 7, 13 · UC-12 mở kỳ và giá: 4 · UC-24 ghép khoản chuyển bằng tay: 5 · UC-31 việc tự chạy: báo cáo tua ở 7, 9, 10, 12 |
| WF-02 | UC-02 khảo sát: 7 · UC-14 xếp phòng: 8 · UC-15 xếp tay: 8 |
| WF-03 | UC-08 tự nhận và trả phòng có biên bản: 12, **chỉ phần trả phòng, trên app** · UC-09 xem bảng kê và khiếu nại: 12, app · UC-10 số tài khoản nhận hoàn: 12, app · UC-16 nhận phòng tại quầy: 10 · UC-17 chuyển giường: 10 · UC-18 trả phòng và quyết toán: 9, 12 · UC-20 xử lý khiếu nại: 12 · UC-25 ghi đã hoàn hoặc bị trả lại: 12 · UC-30 kiểm phòng và đổi mã cửa: 9, 12 |
| WF-04 | UC-06: 13 · UC-22 nhập chỉ số: 9, 11 · UC-23 phát hành hóa đơn: 11 · UC-26 theo dõi và xóa nợ: 13 |
| WF-05 | UC-32 báo hỏng: 1, 2 · UC-33 xử lý phiếu: 2 · UC-54 gán tòa và ca: 2 · UC-55 chuyển phiếu: 2 |
| WF-06 | UC-39 sổ tài sản: 3 · UC-40 đặt lịch kiểm: 3 · UC-41 làm đợt kiểm: 3 |
| WF-07 | UC-46 báo đã chuyển khoản: 5 · UC-47 xử lý báo cáo: 5 (bằng cách ghép) · UC-58 đối soát sao kê: 5 · UC-59 xử lý chỗ lệch: 5 |
| WF-08 | UC-34 xin đổi hoặc đồng ý hoán đổi: 6 · UC-35 duyệt đơn: 6 · UC-38 ra và hủy quyết định buộc rời: 6, 9 |

## Khi có sự cố

### Điện thoại hỏng ở cảnh 12

App không mở được, không nộp được hoặc không chiếu được màn hình thì quay về tab 1 sau khi **Tua 15**:

1. **Quầy KTX** → `SE200035` → **Check-out** → **Tất cả Tốt** → **Đèn trần** chọn **Mất** → lý do rời **Lý do khách quan từ nhà trường** → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**.
   Bảng kê vẫn là 300.000 ₫ và 1.676.000 ₫.
2. Chờ thông báo trên đầu màn hình biến mất (8 giây), rồi **Tua 3** → "1 lượt trả phòng được tự quyết toán".
3. **Thanh toán → Cần hoàn** → dòng `SE200035` (ghi "Thiếu số tài khoản") → **Đã hoàn** → mã tham chiếu → **Lưu**.

Đường này đã chạy thử, các cảnh sau vẫn đi được; lần thử đó chưa có bước hủy quyết định của `MC170024` ở cảnh 6, nên số tiền bên dưới chưa được kiểm lại. Khi đó **không chiếu được UC-08, UC-09, UC-10 và UC-20**, nói thay: "Sinh viên có 72 giờ để khiếu nại trong app; không trả lời thì hệ thống tự quyết toán."
Số ở cảnh 13 đổi theo: nợ của người đã rời 660.035 ₫, công nợ 12.415.987 ₫, cần hoàn 1.100.000 ₫.

Điện thoại đã nộp biên bản rồi mới hỏng thì **không** làm bước 1 nữa: làm tiếp phần kiểm phòng ở tab 1, rồi **Tua 3** thay cho khiếu nại (chưa chạy thử).

### Các sự cố khác

- **Cảnh 7, chuyển khoản thật mà quá 1 phút trang chưa đổi**: nói "Ngân hàng báo có chậm" rồi bấm **Giả lập đã chuyển khoản** ở tab 6 để đi tiếp. Khoản
  thật tới sau sẽ hiện ở **Tiền → Thanh toán** là trả thừa, cần hoàn 2.000.000 ₫ (số "Cần hoàn" ở cảnh 13 tăng theo). Đó là cách xử lý đúng, có thể chiếu luôn. **Đừng tua** khi B chưa được ghi nhận đã trả.
- **Ngân hàng từ chối hoặc app lỗi**: bấm **Giả lập đã chuyển khoản**, đừng thử lại nhiều lần.
- **Quá một phút mà phiếu ở cảnh 2 vẫn không có người giữ (ghi "—")**: giờ demo đã qua 14:00. Bỏ bước chuyển phiếu, quản lý bấm **Nhận việc** ngay và nói: "Ngoài ca trực thì phiếu chờ quản lý giao."
- **AI không trả lời ở cảnh 8**: nói "AI hỏng thì xếp phòng vẫn chạy như thường" rồi đi tiếp.
- **Một tab sinh viên bị đăng xuất**: đăng nhập lại, lấy mã trong hộp thư ở tab 7 (đừng chiếu tab này). Hai lần gửi mã cho cùng một người phải cách nhau 60 giây.
- **Bước khác lỗi**: xem mục "Dự phòng" trong [`kich-ban-demo.md`](kich-ban-demo.md).
- **Mạng của trường hỏng**: chuyển sang 4G của điện thoại. Vẫn không được thì chạy bản trên máy cá nhân, hoặc chiếu video ngày 20/12.
  Video đó quay bản 3.0 nên không có cảnh 2, 3, 5, 6.
- **Cảnh 11 báo thiếu chỉ số, không xem trước được**: đã chuyển `GD190018` vào phòng trống ở cảnh 6. Nhập tay chỉ số tháng 11 và 12 của phòng đó bằng đúng chỉ số đầu, rồi xem trước lại (chưa chạy thử).

## Phần không chiếu, bị hỏi thì nói

- **Không chiếu được mọi ca lỗi**: Report 3 có 59 use case, demo đi qua 37 use case của tám luồng. Các ca còn lại có test tự động (Report 5).
- **Dự báo kỳ tới**: không thuộc tám luồng. Còn giờ thì mở **Tiền → Dự báo kỳ tới**; số do công thức tính, số các kỳ cũ là giả lập.
- **Sinh viên tự nhận phòng bằng app** (nửa đầu UC-08): demo nhận phòng tại quầy.
- **Ghi tay hoặc từ chối báo cáo chuyển khoản** (nhánh khác của UC-47): nằm cùng tab **Sinh viên báo đã chuyển**.
- **Ảnh khi báo hỏng**: demo báo hỏng trên web, chỗ này không gắn được ảnh. App 1.3.0 chưa có màn hình sửa chữa, **đừng nói app gửi được ảnh**.
- **Chọn món bị hỏng thì loại hư hỏng tự điền** (có trên máy chủ từ tối 23/12): cảnh 1 báo hỏng không chọn món nên không thấy. Bị hỏi thì mở lại **Báo hư hỏng**, chọn một món để chiếu, không cần gửi.

## So với kịch bản cũ

`kich-ban-demo.md` và `DemoScriptIT` vẫn dùng số bước cũ của bản 3.0.

| Cảnh mới | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Bước cũ | 1 | — | — | 2, 2b | — | — | 3, 4 | 5 | 9 | 6, 7 | 6b | 8, 10 | 11 | 12 |

Chạy thử tự động cả 14 cảnh: xem `chay-thu-bao-ve.mjs` trong [`scripts/demo-video/README.md`](../../scripts/demo-video/README.md).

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

Mở 7 tab như trên, thay địa chỉ bằng `http://localhost:5173`; tab 7 là `http://localhost:8025` (Mailpit, xem mã OTP). Không cần đổi email sinh viên.
App 1.3.0 chỉ nối tới campusstay.bid, nên cảnh 12 đi theo [đường lùi tại quầy](#điện-thoại-hỏng-ở-cảnh-12).
Hai lệnh của cảnh 14, ở thư mục gốc repo:

```powershell
docker compose cp docs/demo/sua-len-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/sua-len-nhat-ky.sql
```

```powershell
docker compose cp docs/demo/khoi-phuc-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_baove -f /tmp/khoi-phuc-nhat-ky.sql
```
