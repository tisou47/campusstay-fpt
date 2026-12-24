# Kịch bản demo buổi bảo vệ: một vòng đời, bốn sinh viên

Bảo vệ 24/12/2026 lúc 14:00, nhóm chuẩn bị từ 12:30. Slide và demo cộng lại tối đa **40 phút**.

| Phần | Phút |
|---|---|
| Slide 1 tới 11 của [`CampusStay_Defense.pptx`](../ho-so/bao-ve/CampusStay_Defense.pptx) | 7,5 |
| Demo 12 cảnh | 27,9 (ước tính, **chưa bấm giờ với người trình bày**) |
| Slide 12, kết luận | 0,5 |
| Dự phòng | 4,1 |

Demo đi liền một mạch từ 03/11/2026 tới 30/04/2027, **không đặt lại dữ liệu giữa buổi**. Cầm tay khi trình bày: [`kich-ban-a4.pdf`](kich-ban-a4.pdf).
Cần quay về kịch bản cũ thì xem [đường lùi](#đường-lùi).

## Bốn sinh viên

| | Sinh viên | Đang ở | Câu chuyện | Kết |
|---|---|---|---|---|
| **A** | Nguyễn Hoàng An `AI200001` | DOM_A-101 / B2 | Gia hạn, sang kỳ sau thì tự xin rời giữa kỳ | Trả phòng, hoàn 0% tiền phòng |
| **B** | Trần Ngọc Bích `IA190012` | DOM_B-102 / B2 | Phá tài sản, lãng phí điện, còn 45 điểm uy tín, ở lì quá hạn | Quầy trả phòng hộ, đền Tủ, trả tiền quá hạn và điện nước |
| **C** | Lê Quốc Cường `IA200017` | DOM_A-103 / B2 (6 người) | Xin chuyển sang phòng 4 người, đóng chênh lệch, gia hạn. Kỳ sau bị chia tiền Rèm | Khiếu nại, quản lý quyết định |
| **D** | Phạm Thùy Dung `AI190036` | Chưa có phòng | Sinh viên mới, nhận **đúng giường của B**, khai "Tốt hết" cho nhanh | Không phải đền Tủ, nhưng trả phí sửa Bàn học |

**Điểm đáng nhớ nhất: giường DOM_B-102 / B2 và hai món hỏng.** B để lại hai món hỏng. Nhân viên ghi được một, bỏ sót một. D khai cả hai là Tốt.

| Món | Lúc B rời | D khai lúc nhận | Cuối cùng ai trả |
|---|---|---|---|
| **Tủ** | Nhân viên ghi **Hỏng** | Tốt | **B**. Sổ tài sản đã ghi hỏng từ trước, hệ thống tự sửa biên bản của D |
| **Bàn học** | Nhân viên **bỏ sót** | Tốt | **D**. Biên bản D ký ghi Tốt, nên hai tháng sau báo hỏng thì D chịu phí sửa |

Câu chốt: *"Hệ thống bảo vệ sinh viên bằng những gì đã ghi, và cũng bắt sinh viên chịu trách nhiệm với điều mình ký."*

## Chuẩn bị (từ 12:30)

1. Cả nhóm ngừng dùng campusstay.bid.
2. Đặt lại dữ liệu demo. Lệnh **xóa mọi dữ liệu và ảnh** trên máy chủ rồi nạp dữ liệu mẫu. Gõ `xoa` để xác nhận:

   ```powershell
   ssh -t -i $env:USERPROFILE\.ssh\campusstay_vps deploy@103.178.233.76 "cd /opt/campusstay && deploy/demo-reset.sh"
   ```

3. Thanh giờ demo phải ghi **03/11/2026**. Đăng nhập quản lý ở tab 1.
4. Sinh viên mẫu có email không nhận thư được. **Vận hành → Sinh viên** → mở từng bạn `AI200001`, `IA190012`, `IA200017`, `AI190036` → **Sửa** →
   đổi Email sang hộp thư của nhóm, mỗi bạn một địa chỉ (`ten+a@gmail.com`, `ten+b@gmail.com`… đều về một hộp).
5. Mở một cửa sổ, 6 tab. Mỗi tab giữ một lần đăng nhập. Đừng nhân đôi tab, hãy mở tab mới.

   | Tab | Đăng nhập | Dùng ở cảnh |
   |---|---|---|
   | 1 | Quản lý | Hầu hết |
   | 2 | A `AI200001` | 3 |
   | 3 | B `IA190012` | 3, 8 |
   | 4 | C `IA200017` | 2, 3 |
   | 5 | D `AI190036` | 4 |
   | 6 | Hộp thư, lấy mã OTP | Không chiếu |

6. **Điện thoại**: cài app **1.3.0 (bản 6)**. Bản cũ hơn không có màn Sửa chữa và Đổi phòng. **Buổi này chỉ dùng một máy**: ĐT-D (Samsung A12), đăng nhập sẵn D,
   cảnh 11 theo mục [Chỉ có một điện thoại](#chỉ-có-một-điện-thoại). Nếu được dùng ba máy thì thêm **ĐT-A**, **ĐT-C** và làm đúng bảng 12 cảnh.
   Mở app trước một lần trên từng máy để cho phép **thông báo** và **camera**, tắt tự khóa màn hình.
7. Để sẵn: một ảnh bất kỳ cho biên bản ở quầy; 4G dự phòng. Nếu chuyển khoản thật ở cảnh 4: app ngân hàng đủ 2.500.000 ₫, tài khoản khác tài khoản nhận.
8. **Đừng diễn tập trọn vòng trên campusstay.bid trong ngày bảo vệ.** Mỗi vòng gửi khoảng 117 thư qua Gmail; chạm hạn mức ngày thì mã OTP cũng không gửi được. Đăng nhập sẵn mọi tab và điện thoại trước 14:00.
9. Chia việc: **một người bấm web, một người cầm điện thoại, một người nói**.

**Tua** = thanh giờ demo → **Tùy chọn…** → số ngày → **Tua** → đọc báo cáo → **OK**, rồi **F5** tab sinh viên trước khi dùng. Không tua lùi được.
**Lần đầu tua đúng 3 ngày**, đừng dừng ở tối 05/11: một bạn trong sv062 tới sv100 đăng ký lúc đó thì 40 đơn đăng ký mẫu không được tạo.
**Trên app không có F5**: vuốt từ trên xuống ở tab Phòng, thanh "Giờ demo" đổi ngày là được. Màn chi tiết phiếu sửa chữa không vuốt được, phải quay ra rồi mở lại.

**"Tất cả Tốt"**: trên web bấm nút **trên cùng**, cạnh câu "Đánh dấu tình trạng từng mục" (web ghi OK thay cho Tốt). Trên app không có nút chung,
phải bấm ở **cả ba nhóm** Nội thất, Thiết bị, Chiếu sáng. Bấm thiếu thì app ghi "Còn … mục chưa chọn tình trạng".

## 12 cảnh

⚠ là ca bị chặn hoặc ca có vấn đề. "QL" là quản lý hoặc nhân viên quầy; trong demo một tài khoản quản lý làm cả hai.

### 03/11/2026: đợt gia hạn (6 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 1 | Web, tab 1 | QL | **Tổng quan**, ô Kỳ: Fall2026 | 120 người ở, lấp đầy 60% | "Kỳ này đang chạy. Kỳ sau đang mở gia hạn. Nhóm em đi theo bốn sinh viên tới hết kỳ sau." | 0,7 |
| 2a | Web, tab 4 | C | **Phòng của tôi** → **Xin đổi phòng** → Phòng 4 người có điều hòa → lý do → **Gửi đơn** | "Đã gửi đơn" | Sinh viên chỉ xin được loại phòng, quản lý chọn giường | 0,7 |
| 2b | Web, tab 1 | QL | **Vận hành → Đổi phòng** → đơn `IA200017` → **Duyệt** → kiểm **phòng cũ**: **Tất cả Tốt** → Giường mới **DOM_A-101 / B3** → **Duyệt và chuyển** | "Đã duyệt đơn và đổi giường" | **Kiểm phòng cũ rồi mới cho đi.** Món nào hỏng thì người chuyển đi trả, không đẩy cho người vào sau. Bỏ qua bước này thì hệ thống không cho duyệt | 1,2 |
| 2c | Web, tab 4 | C | **Hóa đơn** → hóa đơn chênh lệch → **Xem chi tiết và cách trả** → **Giả lập đã chuyển khoản** | Hóa đơn chênh lệch **250.000 ₫** thành "Đã thanh toán" | Chỉ thu phần chênh của những đêm còn lại trong kỳ: phòng mới 2.500.000 ₫, phòng cũ 2.000.000 ₫, chênh 500.000 ₫, còn 57 trên 114 đêm nên thu một nửa | 0,8 |
| 3a | Web, tab 4 rồi tab 2 | C, A | **Đăng ký phòng** → **Gia hạn** → **Giả lập đã chuyển khoản** | "Bạn giữ giường DOM_A-101 / B3", rồi "… / B2" | Người đang ở được giữ chỗ trước, đủ tiền thì tự xác nhận. C gia hạn **giường mới** | 1,6 |
| 3b ⚠ | Web, tab 1 rồi tab 3 | QL, B | Tab 1: **Sinh viên** → `IA190012` → điểm uy tín. Tab 3: **Đăng ký phòng** | Hai vi phạm: đá thủng thùng rác và tường (trừ 30), để điều hòa và đèn bật khi không có ai (trừ 25). Chữ trong bảng bị cắt, người nói đọc đủ. "45, dưới mức tối thiểu 50" | Vi phạm có hậu quả: kỳ sau không được đăng ký | 1 |

> C phải **đổi phòng xong rồi mới gia hạn**. Đã gia hạn thì không đổi phòng được nữa.

### 06/11/2026: sinh viên mới (6 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 4a | Web, tab 1 rồi tab 5 | QL, D | Tab 1: **Tua 3**. Tab 5: **Khảo sát** → 6 câu → **Lưu câu trả lời** | "Đã lưu câu trả lời" | Dùng để ghép người hợp nhau | 1 |
| 4b | Web, tab 5 | D | **Đăng ký phòng** → Phòng 4 người có điều hòa → **Giữ chỗ** → **Giữ chỗ** → chuyển khoản thật 2.500.000 ₫ bằng mã QR, hoặc **Giả lập đã chuyển khoản** | "Đã thanh toán", "chờ xếp phòng" | Giữ chỗ 24 giờ, đủ tiền thì tự xác nhận | 1,6 |
| 5a | Web, tab 1 | QL | **Kỳ học → Spring2027** → tab **Đơn đăng ký** → tìm `AI190036` → **Xếp tay** → **DOM_B-102 / B2** → **Xếp vào giường này** | "Đã xếp Phạm Thùy Dung" | Quản lý xếp tay được từng người. **Đây là giường của B** | 1 |
| 5b ⚠ | Web, tab 1 | QL | Tab **Xếp phòng** → **Xem trước** | 7 ngoại lệ: nhóm 7 người không vừa phòng nào | Máy báo rõ ai chưa xếp được và vì sao | 0,8 |
| 5c | Web, tab 1 | QL | Bấm một phòng → **Giải thích bằng AI** → Esc. Bật **Cho phép tách nhóm quá lớn** → **Xem trước** → **Xác nhận xếp phòng** → **Xác nhận** | 0 ngoại lệ, "tạo 40 booking" | Thuật toán xếp, AI chỉ giải thích, người bấm xác nhận | 1,6 |

### 04/01/2027: đầu kỳ mới (4,9 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 6 ⚠ | Web, tab 1; ĐT-D | QL, D | **Tua 59**. ĐT-D: tab **Phòng** → **Nhận phòng** → **Nhận** | Kỳ cũ đóng, kỳ mới mở, B thành **quá hạn trả phòng**. ĐT-D: người ở trước chưa trả xong giường này | B ở lì thì D chưa vào được. Hệ thống không cho hai người chung một giường | 1,2 |
| 7 | Web, tab 1 | QL | **Quầy KTX** → `IA190012` → **Check-out** → **Tất cả Tốt** → **Tủ** chọn **Hỏng** → thêm ảnh → lý do trả phòng hộ (từ 20 ký tự) → **Tính quyết toán** → **Lập biên bản và gửi bảng kê** | Đền Tủ **1.200.000 ₫**, quá hạn 3 ngày **94.000 ₫** | Trả phòng hộ phải có ảnh và lý do. **Nhân viên bỏ sót Bàn học**: nói rõ câu này, cảnh 10 dùng lại | 1,5 |
| 8a | Web, tab 1 | QL | **Tiền → Chỉ số điện nước** → tháng **12/2026**, tòa A → **Tải file CSV** → `docs/demo/chi-so-dien-nuoc-thang-12-2026.csv` → đọc kết quả → **Đóng** | "Đã ghi 23/23 phòng" | Hằng tháng nhân viên nhập từng phòng hoặc tải cả file. Sai một dòng thì không ghi dòng nào | 0,6 |
| 8b | Web, tab 1 rồi tab 3 | QL, B | **Tiền → Chốt điện nước** → tab **Điện nước theo kỳ** → Fall2026 → **Mở đợt tính** → **Xem trước** → **Phát hành** → đồng ý. Tab 3: **Hóa đơn** | 7 phòng vượt định mức, tổng **2.148.000 ₫**. Phần của B **192.831 ₫** | Phòng B lãng phí nhất nên trả nhiều nhất. Tiền điện nước đi cùng lúc tất toán | 1,6 |

### 07/01/2027: B xong, D vào (2,6 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 9a | Web, tab 1 | QL | **Tua 3** | "1 lượt trả phòng được tự quyết toán" | B không trả lời trong 72 giờ thì bảng kê tự chốt. Im lặng không thoát được nợ | 0,6 |
| 9b | ĐT-D | D | Vuốt tải lại → **Nhận phòng** → **Nhận** → **Lập biên bản nhận phòng** → **Chụp ảnh toàn cảnh** 2 lần (**Chụp** → **Dùng ảnh này**) → **Tất cả Tốt** cả ba nhóm → **Nộp biên bản** → **Nộp** | Dưới món Tủ, app đã ghi "Sổ tài sản đang ghi: Hỏng" mà D vẫn bấm Tốt. Nộp xong hiện ngay: "**Tủ: Hỏng**. Sinh viên chọn Tốt; sổ tài sản đã ghi hỏng từ trước". **Bàn học nằm trong 5 mục tốt** | D cẩu thả. Tủ có sổ nên D được bảo vệ, Bàn học thì không | 2 |

### 01/03/2027: giữa kỳ (5,4 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 10a | Web, tab 1; ĐT-D | QL, D | **Tua 53**. ĐT-D: vuốt tải lại → **Sửa chữa** → **Báo hư hỏng** → **Nội thất** → món **Bàn học** → mô tả → **Gửi phiếu** | Phiếu mới | Hai tháng sau D mới thấy bàn hỏng | 0,8 |
| 10b | Web, tab 1; ĐT-D | QL, D | **Vận hành → Sửa chữa** → mở phiếu → **Nhận việc** → **Xác nhận hỏng** → **Đã sửa xong** → ghi kết quả → **Lưu**. ĐT-D: mở phiếu → **Đã sửa xong** | Sổ tài sản: Bàn học Hỏng, rồi về Tốt | Sửa trước cho sinh viên dùng, tiền tính lúc tất toán | 1,2 |
| 11a | ĐT-A | A | **Trả phòng** → **Lập biên bản trả phòng** → **Tất cả Tốt** → **Rèm: Hỏng**, ghi chú, chụp ảnh → 2 ảnh toàn cảnh → **Nộp biên bản và trả phòng** → **Trả phòng** | Chờ nhân viên kiểm tra. Bỏ qua khung vàng hỏi số tài khoản: A không được hoàn tiền | A tự xin rời giữa kỳ | 1,4 |
| 11b | Web, tab 1 | QL | **Việc cần làm** → **Kiểm tra phòng và đổi mã cửa** → `AI200001` → lý do **Tự xin rời…** → **Tính bảng kê** → **Xác nhận kiểm tra** | Hoàn tiền phòng **0 ₫**. Rèm 500.000 ₫ chia 3 người | Tự rời thì hoàn 0%, mức này là cấu hình. Đồ dùng chung thì cả phòng chịu | 0,8 |
| 11c ⚠ | ĐT-C, rồi web tab 1 | C, QL | ĐT-C: vuốt tải lại, kéo xuống thẻ **Bồi thường đồ dùng chung** → **Khiếu nại** → lý do (từ 20 ký tự) → **Gửi khiếu nại**. Tab 1: **Việc cần làm** → **Khiếu nại bảng kê** → `AI200001` → **Giữ** → lý do → **Quyết định và quyết toán** → **Quyết định** | C nhận hóa đơn phần của mình **167.000 ₫** | Bạn cùng phòng cãi được, quản lý quyết một lần là cuối cùng | 1,2 |

### 30/04/2027: hết kỳ (3 phút)

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 12a | Web, tab 1; ĐT-D | QL, D | **Tua 60**. ĐT-D: vuốt tải lại → **Trả phòng** → **Lập biên bản trả phòng** → **Tất cả Tốt** cả ba nhóm → **Tủ: Hỏng**, ghi chú "hỏng từ lúc nhận phòng", chụp ảnh → 2 ảnh toàn cảnh → **Nộp biên bản và trả phòng** → **Trả phòng** | Mỗi món có dòng "Lúc nhận": Bàn học **Tốt**, Tủ **Hỏng** | Dừng ở màn này một nhịp, nó tóm tắt cả câu chuyện | 1,4 |
| 12b | Web, tab 1 | QL | **Việc cần làm** → **Kiểm tra phòng và đổi mã cửa** → `AI190036` → ô tiền hư hỏng `150000`, lý do "Phí sửa bàn học ngày 01/03/2027" → **Tính bảng kê** → **Xác nhận kiểm tra** | Hệ thống tính **0 ₫** cho Tủ. Nhân viên nhập **150.000 ₫** cho Bàn học | Đúng như bảng hai món ở trên | 0,9 |
| 12c | ĐT-D | D | Vuốt tải lại → **Xem bảng kê** → **Đồng ý** → **Đồng ý** | Đã quyết toán | Nói câu chốt, về slide 12 | 0,7 |

## Chiếu màn hình điện thoại lên máy tính

Dùng `scrcpy`, cài một lần: `winget install --id Genymobile.scrcpy --exact`. **Chưa thử trên A12**, phải thử trước 12:30.

1. Điện thoại và máy tính cùng một Wi-Fi. Cắm cáp USB, mở khóa, cho phép gỡ lỗi USB.
2. `scrcpy --tcpip --no-audio --max-size 1280 --max-fps 30 --window-title "DT-D"`. Hiện cửa sổ rồi thì rút cáp.
3. Wi-Fi trường chặn các máy thấy nhau thì bật **Mobile hotspot** của Windows rồi cho điện thoại vào mạng đó.
4. Không dây bị giật thì cắm cáp lại: `scrcpy -d --no-audio --window-title "DT-D"`. **Mang theo cáp.**

Bật **Không làm phiền** trên điện thoại. Xong buổi thì khởi động lại máy để đóng cổng kết nối không dây.

## Chỉ có một điện thoại

Điện thoại **đăng nhập D suốt buổi, không đổi tài khoản**. Cảnh 6, 9, 10, 12 giữ nguyên. Chỉ cảnh 11 đổi, làm hết trên web, và bớt được khoảng 2 phút:

| # | Ở đâu | Ai | Bấm gì | Hội đồng thấy | Ý nghĩa | Phút |
|---|---|---|---|---|---|---|
| 11 (thay 11a, 11b) | Web, tab 1 | QL | **Quầy KTX** → `AI200001` → **Check-out** → **Tất cả Tốt** → **Rèm** chọn **Hỏng** → thêm ảnh → lý do rời **Tự xin rời, bảo lưu, thôi học** → **Tính quyết toán** → **Lập biên bản và gửi bảng kê** | Hoàn tiền phòng **0 ₫**. A chịu **166.000 ₫**, một phần ba của Rèm 500.000 ₫ | "Sinh viên tự trả phòng trên app được, hoặc ra quầy nhờ nhân viên lập biên bản. Bạn A chọn ra quầy." | 1,3 |
| 11c | | | **Bỏ** | | "C có 72 giờ để khiếu nại trên app." C không khiếu nại thì bảng kê của A tự chốt ở lần tua 60 | 0 |
| 12, ngay sau **Tua 60** | Web, tab 4 | C | F5 → **Hóa đơn** | Hóa đơn bồi thường **167.000 ₫** | Đồ dùng chung thì cả phòng chịu | 0,3 |

Ở biên bản của A có khung xanh "Không có biên bản nhận phòng: hệ thống không tự tính hư hỏng…", vì A gia hạn nên không nhận phòng lại. **Để trống ô tiền hư hỏng**: Rèm là đồ dùng chung nên hệ thống vẫn tự chia.

Muốn giữ cảnh khiếu nại: sau cảnh 11, đăng xuất D trên điện thoại, đăng nhập C bằng mã ở tab 6, khiếu nại, rồi đăng nhập lại D. Mất thêm khoảng 1,5 phút đổi tài khoản, nên chỉ làm khi còn dư giờ.

## Kịch bản chạm tới những luồng nào

| Luồng | Suôn sẻ | Có vấn đề |
|---|---|---|
| WF-01 Đăng ký, gia hạn, thanh toán | 3a, 4b | 3b: điểm thấp bị chặn |
| WF-02 Khảo sát, xếp phòng | 4a, 5a, 5c | 5b: nhóm quá lớn |
| WF-03 Nhận, trả phòng, khiếu nại | 9b, 11a, 12 | 6: giường chưa trống. 7: quá hạn. 11c: khiếu nại |
| WF-04 Điện nước, công nợ | 8 | 8: phòng vượt định mức |
| WF-05 Sửa chữa | 10 | |
| WF-06 Tài sản | 9b, 10b | 7: bỏ sót món hỏng |
| WF-08 Đổi phòng | 2 | |

**Không chiếu, bị hỏi mới nói**: đối soát ngân hàng và báo đã chuyển khoản (WF-07), kiểm phòng định kỳ, buộc rời, hoán đổi, đăng ký theo nhóm, dự báo, ngày gia đình.
Cách bấm từng chức năng này ở [`kich-ban-14-canh.md`](kich-ban-14-canh.md), nhưng số liệu và mã sinh viên trong file đó là của dữ liệu cũ. Tóm tắt 13 module: [`tom-tat-13-module.md`](tom-tat-13-module.md).

## Câu hỏi dễ gặp

- **Sao D phải trả tiền món mà B làm hỏng?** Vì biên bản D ký ghi Tốt và D có 24 giờ để khai. Phí do nhân viên nhập kèm lý do, D xem bảng kê và khiếu nại được trong 72 giờ.
- **Nhân viên bỏ sót thì sao?** Hệ thống không biết được món chưa ai ghi. Vì vậy có hai lần ghi: nhân viên lúc người cũ rời, người mới lúc nhận phòng. Hai lần cùng bỏ sót thì mới sai.
- **Phí sửa chữa có tự tính không?** Không. Phiếu sửa chữa chưa có ô chi phí. Nhân viên nhập số tiền và lý do lúc tất toán.
- **Sao không để D vào ngay khi B đã bị trả phòng hộ?** B còn 72 giờ để xem bảng kê, trong lúc đó lượt ở chưa đóng. B đồng ý sớm thì giường trống ngay.
- **Sao đổi phòng lúc nào cũng được mà không theo đợt?** Lý do đổi phòng (ồn, bất đồng, hỏng hóc) xảy ra bất kỳ lúc nào. Chặn bằng điều kiện: có quản lý duyệt, kiểm phòng cũ, chưa gia hạn, giường đích còn trống, trả chênh lệch.
- **Lúc đổi phòng, đồ dùng chung hỏng thì sao?** Chia cho người trong phòng như lúc trả phòng và ra hóa đơn ngay. Phần này bạn cùng phòng **chưa khiếu nại được trên hệ thống**, phải gặp quản lý.
- **Nhập chỉ số điện nước thế nào?** Nhập từng phòng hoặc nhập cả file. Cảnh 8a chiếu cách nhập file, phải làm **trước khi bấm Mở đợt tính** ở 8b. File trùng số đang có (dữ liệu mẫu đã nhập sẵn) nên các số tiền trong kịch bản không đổi. Đừng nhập tháng 12 trước lần **Tua 59**: các việc cuối kỳ của dữ liệu mẫu sẽ không chạy.
- **Đối soát ngân hàng?** Quản lý vào **Tiền → Thanh toán → Đối soát**, file `docs/demo/sao-ke-gia-lap.csv`, chọn 31/10/2026 đến 02/11/2026: khớp 95 khoản, và mỗi loại sai lệch có một khoản.
- **Dữ liệu này có thật không?** Không. Tên, số tiền và lịch sử là dữ liệu mẫu do nhóm tạo, giờ demo là giờ tua được (thanh ở đầu trang). Luật tính và luồng xử lý là thật.

## Bị chậm giờ thì cắt

| Cắt | Bớt (phút) | Nói thay |
|---|---|---|
| 0. Cảnh 8a, tải file chỉ số | 0,6 | "Chỉ số được nhập từng phòng hoặc tải cả file mỗi tháng." Số liệu đã có sẵn, 8b chạy như thường |
| 1. Cảnh 5c, AI giải thích | 0,5 | "Mỗi phòng có lời giải thích vì sao ghép." |
| 2. Cảnh 3b, xem điểm uy tín ở tab 1 | 0,5 | "Bạn B có hai vi phạm." Vẫn chiếu tab 3 bị chặn |
| 3. Cảnh 11c, khiếu nại | 1,2 | "C khiếu nại được trong 72 giờ." Bảng kê của A tự chốt ở lần tua 60 |
| 4. Cảnh 5b, 5c | 2,4 | "Những người còn lại do thuật toán xếp." Báo cáo tua 59 sẽ có dòng "còn 40 đơn đã trả tiền chưa được xếp phòng": nói "nhóm bỏ bước xếp máy cho kịp giờ, hệ thống nhắc đúng" |

**Không cắt**: 2 (C phải ở phòng của A thì mới bị chia tiền), 5a, 7, 9b, 10. Đường cắt 3 và 4 đã chạy thử riêng từng đường, chưa thử cắt cả hai cùng lúc.

Mốc đồng hồ, tính từ lúc bắt đầu slide: xong cảnh 3 phút 13,5; cảnh 5 phút 19,5; cảnh 8 phút 24,5; cảnh 9 phút 27; cảnh 11 phút 32,5; cảnh 12 phút 35,5.

## Đã thử tới đâu

Ngày 24/12 trên máy của nhóm, không phải trên máy chủ thật: toàn bộ phần web chạy tự động bằng một tài khoản quản lý, và cảnh 6, 9 tới 12 bấm tay trên Samsung A12. Số tiền khớp hết.
Phương án một điện thoại: cũng chạy tự động trọn vòng, A trả phòng tại quầy trên web và C không khiếu nại, số tiền giống hệt.
Bản này (`79103ca`) đã chạy trên campusstay.bid từ 04:00 ngày 24/12.
Cảnh 8a thêm sau các lần chạy đó: file đã qua test tự động trên dữ liệu demo (không lỗi, chỉ số không đổi), **chưa bấm tay trên web**.
Chưa thử: cảnh 5c phần AI giải thích, chuyển khoản thật, chiếu màn hình điện thoại, và cả buổi có người nói. Cách đưa lên máy chủ: [`dua-len-production.md`](dua-len-production.md).

## Khi có sự cố

- **Điện thoại hỏng**: nhân viên làm thay tại **Quầy KTX**. Nhận phòng của D (9b): **Check-in** → **Tất cả Tốt** → ảnh. ⚠ Nhân viên lập biên bản thì sổ tài sản đổi theo, Tủ thành Tốt và D mất phần được bảo vệ,
  nên phải chọn **Tủ: Hỏng**. Trả phòng (11a, 12a): **Check-out**. Báo hỏng (10a): làm trên web ở **Phòng của tôi → Báo hư hỏng**. Khiếu nại (11c) thì bỏ.
- **Chuyển khoản thật quá 1 phút chưa thấy**: bấm **Giả lập đã chuyển khoản** rồi đi tiếp. Khoản thật tới sau thành tiền thừa, hiện ở danh sách cần hoàn.
- **AI không trả lời**: "AI hỏng thì xếp phòng vẫn chạy như thường", rồi đi tiếp.
- **Tab sinh viên bị đăng xuất**: đăng nhập lại, lấy mã ở tab 6. Hai lần gửi mã cho một người cách nhau 60 giây.
- **Tua nhầm số ngày**: không lùi được. Tua quá thì tính lại số ngày cho mốc sau (06/11, 04/01, 07/01, 01/03, 30/04).
- **Mạng trường hỏng**: chuyển sang 4G, vẫn không được thì chiếu video dự phòng.

## Đường lùi

Bản mã `54cd9bd` cùng dữ liệu cũ và kịch bản [`kich-ban-14-canh.md`](kich-ban-14-canh.md) đã chạy thử trọn ngày 23/12. Hai kịch bản **không dùng chung dữ liệu**:
chọn bản nào thì máy chủ phải chạy đúng mã và dữ liệu của bản đó.
