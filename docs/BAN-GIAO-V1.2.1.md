# Biên bản bàn giao CampusStay FPT, phiên bản 1 (bản chốt 1.2.1)

| | |
|---|---|
| Phiên bản | **1.2.1**: cùng số với app Android 1.2.1+4 |
| Ngày chốt | 13/12/2026 |
| Mã nguồn | https://github.com/tisou47/campusstay-fpt (riêng tư), nhánh `main`, commit `4d70b43` cộng commit của biên bản này |
| Đồ án | SEP490, mã đề tài FA26SE260 |
| Vai trò | BA: chủ dự án · Senior dev: Claude |

Biên bản này ghi phiên bản 1 **có gì, chưa có gì, lỗi nào chưa sửa, việc nào chưa kiểm**. Người làm phiên bản 2 đọc mục 4 tới 8 trước khi lập kế hoạch.

**Về tên gọi.** Tag `v1.0.0` (10/12) là mốc giữa của phiên bản 1, gồm lát 0–9. Phần mà tài liệu thiết kế gọi là "v2" (lát 10–19) cũng thuộc phiên bản 1 theo quyết định của BA ngày 13/12. Những chỗ ghi "v2.1" trong đặc tả cũ nay hiểu là phiên bản 2. [Biên bản 1.0.0](BAN-GIAO-V1.md) giữ lại để tra cứu; **danh sách lỗi ở đây thay thế danh sách ở đó**.

---

## 1. Tóm tắt

- **Dùng được từ đầu đến cuối:** đăng ký, trả tiền, xếp phòng, nhận phòng, điện nước, trả phòng, khiếu nại, hoàn cọc. Có web cho nhân viên, web và app Android cho sinh viên.
- **Đang là bản demo.** Site chạy profile `demo` với dữ liệu giả lập. Chưa dùng cho KTX thật được; những việc phải làm trước ở mục 6.
- **Chưa xong:** phần còn lại của lát 19 và toàn bộ lát 20 (hồ sơ SEP490), chuyển sang phiên bản 2.
- **Ba việc gấp nhất:** hồ sơ SEP490 (mục 5), tài khoản nhân viên (T1), mốc giờ demo (T2).

## 2. Đã giao

| Lát | Nội dung | PR |
|---|---|---|
| 0–9 | Nền tảng: không gian KTX, sinh viên và OTP, đăng ký, VietQR, đồng hồ demo, xếp phòng, nhận và trả phòng, điện nước, Tổng quan. Chi tiết: [biên bản 1.0.0](BAN-GIAO-V1.md) mục 1 | #1–#9 |
| 10 | Chạy trên VPS tại `campusstay.bid`: HTTPS, email thật, sao lưu hằng đêm lên R2, đã diễn tập phục hồi | #10, #13 |
| 11 | Sửa 11 lỗi của 1.0.0, trong đó 7 lỗi tiền | #11 |
| 12 | Đo tải đợt đăng ký: 3.000 sinh viên ảo tranh 500 suất, không bán vượt ([báo cáo](k6/BAO-CAO-DANG-KY.md)) | #12 |
| 13 | Tự phục vụ: mã cửa, tự nhận và trả phòng, biên bản có ảnh, việc của nhân viên | #14 |
| 14 | Chia tiền đồ dùng chung, khiếu nại và so ảnh, ở quá hạn, số tài khoản và tiến độ hoàn cọc | #15–#18 |
| 15 | Nhật ký kiểm toán có chuỗi băm, phát hiện sửa dòng và sửa ảnh | #19 |
| 16 | App Android 1.0.0: đăng nhập, khảo sát, đăng ký, trả tiền, xem phòng. Gửi email ở nền | #20–#24 |
| 18 | App 1.2.0: thông báo đẩy qua Firebase | #28, #29 |
| 19 (một phần) | Sửa lỗi treo hệ thống khi nhiều người mở phòng cùng lúc; script đo tải ngày nhận phòng; app 1.2.1 có biểu tượng mới và xóa thông báo khi đăng xuất | #30, #31 |

**Kiểm thử lúc chốt:** 67 test đơn vị và 595 test tích hợp backend, 50 test web, 277 test app. CI trên `main` xanh ở `4d70b43`.

**Đã đi thử trên điện thoại thật** (Samsung A12, Android 10, nối với VPS): đăng nhập bằng email thật; giữ chỗ và trả tiền giả lập; quét QR bằng app ngân hàng tới màn xác nhận; xem mã cửa; chụp biên bản; trả phòng; đồng ý bảng kê; theo dõi hoàn tiền; nhận thông báo khi app mở, chạy nền, đã tắt. Một giao dịch SePay thật 2.000 ₫ đã đi trọn vòng ngày 11/12.

## 3. Trạng thái hệ thống lúc chốt

| Hạng mục | Trạng thái |
|---|---|
| `https://campusstay.bid` | Chạy commit `5e616fb` (lát 18). **Chưa có bản sửa lỗi treo của #30** |
| App tải từ web | 1.2.0. **1.2.1 chưa build bản ký, chưa phát hành** |
| Database | Migration V17, 36 phòng, **chưa phòng nào có mã cửa** |
| Giờ demo | Khoảng 08:40 ngày 04/11/2026, trôi theo giờ thật |
| Mốc demo | Bản sao lưu `20261212-2230`. VPS chỉ giữ 7 bản gần nhất, R2 giữ 30 ngày |
| Tài khoản nhận tiền | **Tài khoản thật.** Quét QR rồi xác nhận là chuyển tiền thật |

**Để VPS khớp với bản chốt:** sao lưu, cập nhật theo [TRIEN-KHAI.md](TRIEN-KHAI.md) mục 2 (lần này không có migration mới), rồi phát hành app theo mục 8.2.

**Bí mật nằm ngoài mã nguồn, phải bàn giao riêng và không gửi qua chat hay email:**
- File `.env` trên VPS: khóa JWT, khóa mã cửa, khóa SePay, khóa Firebase, mật khẩu email, database và tài khoản quản trị.
- Khóa SSH của người dùng `deploy`.
- **Khóa ký app** (`.jks`) và mật khẩu. Mất khóa này thì không phát hành được bản cập nhật cài đè.
- Quyền vào Cloudflare (tên miền, Tunnel, R2), Cloudzone, SePay, Firebase, Gmail `noreply.campusstay@gmail.com`, GitHub `tisou47`.

## 4. Tồn đọng quan trọng, làm trước

| Mã | Vấn đề | Hậu quả | Hướng xử lý |
|---|---|---|---|
| **T1** | **Không có màn hay API tạo tài khoản nhân viên và đổi mật khẩu.** Cả hệ thống có một tài khoản `manager.tanuyen`, gộp đủ 4 vai trò. Phân quyền theo vai trò đã có và có test, nhưng chưa có ai để gán riêng | Nhật ký ghi mọi việc dưới một tên. Không demo được "kế toán khác nhân viên quầy". Lộ mật khẩu thì phải sửa thẳng trong database | Màn Tài khoản cho `SUPER_ADMIN`: tạo, gán vai trò, khóa, đặt lại mật khẩu; mỗi người tự đổi mật khẩu |
| **T2** | **Giờ demo trôi theo ngày thật, kể cả khi phục hồi bản sao lưu.** Đợt gia hạn đóng lúc 17:00 ngày 05/11 giờ demo, tức khoảng **08:30 sáng 14/12/2026** giờ thật | Sau lúc đó, phục hồi mốc `20261212-2230` không demo được gia hạn nữa | Lệnh `demo-mark.sh`: lưu giờ demo cùng mốc, phục hồi thì tính lại độ lệch (đặc tả lát 19 mục 6). Cách tạm: `deploy/demo-reset.sh` đưa giờ về 08:00 ngày 03/11, nhưng phải đổi lại email và mã cửa |
| **T3** | **VPS còn lỗi treo.** Khoảng 10 lượt mở phòng trùng nhau làm cả hệ thống đứng 30 giây | Dễ gặp khi nhiều người cùng cài app thử | Đã sửa ở #30, chỉ cần cập nhật VPS |
| **T4** | **Chưa kiểm thử bảo mật trên site thật.** Danh sách đã soạn ở đặc tả lát 19 mục 4, chưa chạy | Chưa có bằng chứng cho báo cáo; lỗi quyền nếu có thì chưa biết | Chạy danh sách, lỗi nghiêm trọng sửa ngay |
| **T5** | **Chưa đo tải ngày nhận phòng trên VPS.** `loadtest/run-checkin.sh` mới thử từng phần trên máy dev. Ở đó 300 người bấm cùng một khoảnh khắc thì chỉ 90 người xong, vì máy từ chối kết nối | Chưa có số liệu kịch bản 2 | Cập nhật VPS, hẹn giờ, chạy khoảng 20 phút ([TRIEN-KHAI.md](TRIEN-KHAI.md) mục 7) |

## 5. Việc chuyển sang phiên bản 2

### 5.1 Lát 20: bộ hồ sơ SEP490

Chưa bắt đầu. Bảng đối chiếu đầy đủ ở [đặc tả lát 19](superpowers/specs/2026-12-12-lat-19-k6-tai-lieu-demo.md) mục 10.

**Phải nộp:** 7 report Word, 2 workbook Excel (Test Cases, Unit Test), slide bảo vệ, 13 loại sơ đồ trừ sơ đồ nghiên cứu. BA đã chốt bỏ phần nghiên cứu.

**Chưa quyết:**
1. **Bộ mẫu nào?** Trang môn học cho chọn một trong hai:
   - Mẫu theo syllabus. BA đã có `1_SEP490.rar` và `2_SEP490.rar`, nhiều khả năng là bộ này; mới xem tên file, hầu hết từ năm 2021.
   - Mẫu mới trên trang f-caps, theo ISO/IEC 29110. Chưa tải được: mỗi file cần người dùng bấm lưu. Senior nghiêng về bộ này vì khớp yêu cầu trên trang, nhưng ý kiến giảng viên hướng dẫn được ưu tiên.
2. Hạn nộp từng report.
3. Các workflow lõi. Quyết định này kéo theo kịch bản demo.

**Chỉ nhóm làm được, không ai viết thay:**
1. **Đóng góp từng người.** Toàn bộ commit đứng tên một tài khoản, trong khi phiếu có 4 thành viên. Hội đồng yêu cầu mỗi người mở repo và giải thích phần mình làm. Từ phiên bản 2, mỗi người nên commit bằng tài khoản của mình. Không sửa lại lịch sử cũ.
2. **Khai báo dùng AI** ở Report 2 và Report 7, đúng mức đã dùng, mỗi dòng có người kiểm chứng.
3. **Bản ghi thật:** biên bản họp, ngày giảng viên đồng ý các thay đổi so với phiếu, người tham gia UAT.

### 5.2 Phần còn lại của lát 19

| Việc | Trạng thái |
|---|---|
| Đo tải ngày nhận phòng và viết báo cáo | Có script, chưa chạy trên VPS (T5) |
| Kiểm thử bảo mật | Có danh sách, chưa chạy (T4) |
| Hướng dẫn cho nhân viên quầy, quản lý, kế toán | Chưa viết. Dạng Markdown có ảnh, dùng lại cho Report 6 |
| Lệnh đặt mốc demo | Chưa viết (T2) |
| Kịch bản demo có app | Chờ BA chốt. [Kịch bản hiện tại](demo/kich-ban-demo.md) 12 bước, khoảng 17 phút, chưa có tự nhận phòng, mã cửa, khiếu nại, thông báo đẩy |

### 5.3 Tính năng chưa làm

| Nhóm | Hạng mục |
|---|---|
| Sinh viên | App iPhone. Trên web, sinh viên chưa tự nhận hoặc trả phòng, xem bảng kê, khiếu nại, nhập số tài khoản: **người dùng iPhone bị tự quyết toán sau 72 giờ**. Tự xin đổi phòng. Màn theo dõi tiền hoàn do đổi phòng hoặc không đến nhận phòng |
| Thông báo | Báo trên trình duyệt cho nhân viên. Nhắc hạn hóa đơn |
| Vận hành KTX | Quy trình bảo trì phòng (hiện chỉ có trạng thái giường). Kỷ luật, điểm rèn luyện. Hợp đồng điện tử. Cho thuê hè |
| Tiền | Phạt trả chậm. Giá điện bậc thang. Công tơ từng giường. Sổ cái kép. Tự chuyển khoản hoàn cọc. Đối soát sao kê. Xuất PDF |
| Tích hợp | FAP và FeID: mới có cổng chờ, sinh viên vẫn nhập bằng file. Khóa cửa thông minh. SMS |
| Chống gian lận | Google Play Integrity. Xác nhận có mặt bằng Wi-Fi hoặc GPS. Gửi mã băm nhật ký ra nơi khác |
| Hạ tầng | Giám sát (Prometheus, Grafana). Nhiều bản backend. Tự động triển khai. Quét lỗ hổng tự động |
| AI | Ghép phòng bằng học máy. Hiện dùng điểm có trọng số |

Một số mục trên có trong phiếu đề tài ban đầu. Khi viết Report 1 mục 10, ghi rõ từng thay đổi và lý do.

## 6. Trước khi dùng cho KTX thật

1. Làm xong T1 tới T5.
2. **Tắt profile `demo`** và bắt đầu từ database trống. Profile này có nút giả lập chuyển khoản và tua giờ.
3. Nhập số liệu thật: loại phòng, giá, cọc, đơn giá và định mức điện nước, giá đền tài sản. **Mọi con số hiện tại là giả lập.**
4. Đổi tài khoản nhận tiền sang tài khoản của trường.
5. Nhập mã cửa cho mọi phòng.
6. Đổi nơi gửi email. Gmail giới hạn khoảng 500 thư một ngày và thư đầu hay vào Spam; nên dùng tên miền riêng có SPF và DKIM.
7. Có nơi báo động khi sao lưu lỗi (H2).
8. Xem lại việc lưu dữ liệu cá nhân: số tài khoản, email, ảnh phòng. Chưa có quy định thời gian giữ và xóa.

## 7. Lỗi đã biết, chưa sửa

Không lỗi nào dưới đây làm mất dữ liệu hay bán vượt suất trong các lần thử đã làm. **Số 1–57 giữ nguyên từ biên bản 1.0.0**, số từ 58 là mới.

Cột **Nguồn**: "Code" nghĩa là đã đọc lại mã ngày 13/12 và lỗi vẫn còn. "PR" nghĩa là chép từ mô tả PR, chưa kiểm lại.

**Đã hết so với biên bản cũ:** 17 (thanh toán đơn gia hạn luôn kiểm lại giường cũ), 18 (trang đăng ký tự tải lại khi hết giờ giữ chỗ), 52 (CSV chặn ký tự tab), cùng 11 lỗi sửa ở lát 11.

### 7.1 Nên sửa trước

| # | Lỗi | Nguồn |
|---|---|---|
| 58 | Nhân viên sửa bảng kê đúng lúc sinh viên đang mở mà app chưa tải lại: "Đồng ý" chốt theo số mới sinh viên chưa thấy. Phải đổi API mới chặn hẳn | PR #26 |
| 59 | Nhân viên sửa tay tiền bồi thường: sinh viên không thấy lý do | PR #26 |
| 60 | Số tài khoản nhận hoàn chỉ khóa trong phạm vi một đơn. Có khoản chờ ở đơn khác thì vẫn đổi được | PR #17 |
| 61 | Không thu hồi được một phiên riêng. Mất điện thoại, khóa rồi mở lại tài khoản trong 30 ngày thì máy cũ vào lại được | PR #20 |
| 17 | Giường chuyển sang bảo trì sau khi có đơn gia hạn. Nhánh trả trễ đã kiểm tra lại giường; nhánh trả đúng hạn chưa xác minh | PR #3 |
| 56 | Tải số liệu lỗi thì Tổng quan và Công nợ hiện 0 ₫ thay vì báo lỗi | Code |
| 62 | Tương tự: không tải được kết quả kiểm tra thì Nhật ký kiểm toán ghi "Chưa kiểm tra lần nào" | Code |
| 25 | Ngày hoàn tiền nhận cả ngày trong tương lai | Code |
| 63 | Ghi "Đã hoàn" lần hai trên cùng giao dịch thì mất mã tham chiếu lần đầu | Code |
| 45 | Nhập nhầm chỉ số tháng trước sau khi tháng sau đã nhập: không sửa được trên giao diện | Code |

### 7.2 Không gian, kỳ học, sinh viên

| # | Lỗi | Nguồn |
|---|---|---|
| 2 | `a101` và `A101` cùng tồn tại được trong một tòa | Code |
| 3 | Bấm "Thêm phòng" sau khi sửa một phòng: form còn giá trị cũ. Hộp tạo hàng loạt cũng vậy | Code |
| 4 | Xóa trắng ô giá: báo "Đã lưu" nhưng giá cũ vẫn còn | Code |
| 5 | Gửi danh sách giá có phần tử `null` gây lỗi 500 | Code |
| 6 | Lỗi cấu hình hiện tên khóa gốc (`HOLD_HOURS`). Nhãn ở form đã là tiếng Việt | Code |
| 7 | CI chưa chạy lint của web | Code |
| 8 | Số phòng sắp theo chữ: 101, 1001, 102 | Code |
| 9 | Chưa đo thời gian nhập 5.000 sinh viên | PR #2 |
| 10 | File Excel nhiều dòng trống đã định dạng có thể bị báo vượt 5.000 dòng | Code |
| 11 | CSV không phải UTF-8 hoặc dùng dấu chấm phẩy chỉ nhận thông báo chung | PR #2 |
| 13 | Xóa sinh viên từ trang chi tiết: trang vẫn hiện người vừa xóa | Code |
| 14 | Ô tìm kiếm hiểu `%` và `_` là ký tự đại diện | Code |
| 15 | Bảng sinh viên phải cuộn ngang trên màn hẹp | PR #2 |
| 16 | Thời gian trả lời khi xin OTP khác nhau giữa MSSV có thật và không có | PR #2 |

### 7.3 Đăng ký, thanh toán, xếp phòng

| # | Lỗi | Nguồn |
|---|---|---|
| 19 | "Đăng ký loại phòng khác" hiện danh sách rỗng nếu loại cũ không có giá ở kỳ mới | PR #3 |
| 20 | Hộp giữ chỗ còn lựa chọn cũ sau khi hủy; ngăn chi tiết đơn không tự cập nhật sau khi hủy | PR #3 |
| 23 | Xác nhận thanh toán đúng giây hết hạn có thể báo hết hạn. SePay gửi lại thì đi luồng trả trễ | PR #4 |
| 24 | Giao dịch SePay không đọc được ngày thì dùng giờ nghiệp vụ hiện tại | Code, cố ý để không mất tiền |
| 64 | Giao dịch đã hoàn một phần: danh sách "Cần hoàn" chưa nói rõ phần còn lại | PR #11 |
| 65 | Hủy đơn trả trễ đã bị hủy hóa đơn: báo "không có gì để hoàn". Tiền vẫn nằm ở "Cần hoàn" | PR #11 |
| 33 | Hai bản xem trước xếp phòng cùng mở được nếu bấm đồng thời | PR #6 |
| 34 | Tỷ lệ lấp đầy tính giường giữ cho đơn gia hạn là trống | PR #6 |
| 35 | Đơn thuộc loại phòng đã ngừng dùng bị bỏ qua lặng lẽ | Code |
| 37 | Sinh viên sửa khảo sát sau khi xem trước không làm bản xem trước hết hiệu lực | Code |
| 66 | Hàng đợi email và thông báo đẩy nằm trong bộ nhớ: khởi động lại thì mất phần chưa gửi. Sau khi xếp phòng nên chờ vài phút rồi mới cập nhật VPS | Code, chấp nhận |

### 7.4 Nhận và trả phòng, bồi thường, quá hạn

| # | Lỗi | Nguồn |
|---|---|---|
| 39 | Nhận phòng sớm cho đơn gia hạn đúng giường khi đơn kỳ cũ còn "Đang ở": phải trả phòng kỳ cũ bằng tay | Code |
| 40 | Đổi mã một tài sản đã có trong biên bản làm hỏng mốc so hư hỏng | PR #7 |
| 41 | Ảnh xem trước có thể chiếm bộ nhớ nếu đóng trang trước khi tải xong | PR #7 |
| 42 | Hai biên bản của nhân viên tạo cùng lúc có thể dùng chung ảnh. Ảnh sinh viên thì không | PR #7 |
| 67 | Nhân viên thêm nhiều món hỏng chỉ cần một ảnh cho cả lần | PR #14 |
| 68 | Sinh viên nhận phòng trong 24 giờ cuối kỳ rồi tự chuyển kỳ: hạn nộp biên bản không đi theo. Rất hiếm | PR #14 |
| 69 | Phần chia đã miễn của người trả phòng vẫn trỏ tới hóa đơn bồi thường | PR #15 |
| 70 | Sửa cách chia: gửi trùng một người không báo lỗi; phần dưới 1.000 ₫ bị tính là 0 | PR #15 |
| 71 | Đổi mã cửa xong thì mất nút "Bồi thường" ở việc đó. Muốn mở lại phải xem danh sách việc đã xong | PR #15 |
| 72 | Nhân viên quầy thấy việc khiếu nại nhưng chỉ xem được | PR #15 |
| 73 | Đơn trả phòng từ trước lát 13 không có bảng kê mà vẫn mời nhập số tài khoản | PR #26 |

### 7.5 Điện nước, Tổng quan, tác vụ

| # | Lỗi | Nguồn |
|---|---|---|
| 44 | Phòng đã ngừng dùng nhưng còn đêm ở không hiện ở màn nhập chỉ số. Nhập bằng CSV thì được | Code |
| 46 | Một lượt trả phòng ở tháng sau cũng buộc xem trước lại tháng đang chờ phát hành | PR #8 |
| 48 | Phát hành điện nước chạy thừa một truy vấn | PR #8 |
| 49 | Thiếu test trả thừa hóa đơn điện nước và hai người lưu chỉ số cùng lúc | PR #8 |
| 50 | Trường `unpaidUtilityAmount` gồm cả nợ chênh lệch giá, tên dễ hiểu nhầm | Code |
| 51 | Biểu đồ tiền thu theo tháng tính mọi kỳ, còn thẻ tiền thu chỉ tính kỳ đang chọn | Code |
| 53 | Hóa đơn quá hạn chưa đủ 24 giờ ghi "0 ngày" | Code |
| 54 | Thẻ "Cọc" tính cả KTX, không theo kỳ | Code |
| 28 | Bấm "Chạy tác vụ" dồn nhiều lần: mỗi lần giữ một kết nối database. Chỉ có ở bản demo | Code |
| 29 | Database mới tua một bước lớn trước lượt chạy đầu có thể lỡ cảnh báo mở gia hạn | PR #5 |
| 30 | Tua giờ xong mà tác vụ lỗi: báo 500 nhưng giờ đã tiến | PR #5 |
| 31 | Cột "cập nhật lúc" theo giờ thật, không theo giờ demo | PR #5 |
| 32 | Giờ demo trôi theo giờ thật (xem T2) | Code |
| 36 | Nạp lại dữ liệu mẫu đặt lại trạng thái bảo trì của một số giường | Code |

### 7.6 App Android

| # | Lỗi hoặc giới hạn | Nguồn |
|---|---|---|
| 74 | Chữ trên biểu tượng khó đọc ở cỡ nhỏ. Giữ đúng thiết kế của BA | PR #31 |
| 75 | Ghi chú gần 500 ký tự có emoji có thể bị máy chủ từ chối | PR #25 |
| 76 | Máy nằm yên tuyệt đối thì khung ngắm có thể sai chiều. Ảnh lưu vẫn đúng | PR #25 |
| 77 | Máy ngủ lâu, mở lại lúc mất mạng: đếm ngược có thể hiện dư giờ | PR #20 |
| 78 | Giao diện A12 tự khởi động lại một lần lúc 15:57 ngày 12/12 khi thử bản debug. Không gặp lại, chưa rõ nguyên nhân | Báo cáo thử |
| 79 | Google khuyên bỏ token thiết bị, chuyển sang Installation ID. Token vẫn chạy, chưa có ngày ngừng | Code |
| 80 | App không tự cập nhật. Có bản mới phải báo người dùng tải lại | [TRIEN-KHAI.md](TRIEN-KHAI.md) mục 8 |

### 7.7 Hạ tầng và script

| # | Lỗi hoặc giới hạn | Nguồn |
|---|---|---|
| H1 | Log của Docker không xoay vòng, lâu dài có thể đầy đĩa (lúc chốt còn 14 GB) | Code |
| H2 | Sao lưu lỗi chỉ ghi vào file log, không ai được báo | Code |
| H3 | `demo-reset.sh` không chặn khi đang chạy bản thật: **xóa sạch dữ liệu thật nếu gọi nhầm** | Code |
| H4 | `backup.sh` có thể báo lỗi nếu ảnh đang được ghi đúng lúc nén; file `.part` dở dang không được dọn | Code |
| H5 | `nginx:1.27-alpine` đã hết hỗ trợ, nên đổi sang `stable-alpine` | Code |
| H6 | Giới hạn tần suất tính theo từng địa chỉ IPv6, có thể né bằng cách đổi địa chỉ | Code |
| H7 | Thiếu file tĩnh thì trả trang chủ thay vì 404; `index.html` chưa đặt `no-cache` | Code |
| H8 | File trên 6 MB nhận trang lỗi 413 của nginx thay vì thông báo tiếng Việt | Code |
| H9 | Một VPS, không dự phòng. Hỏng thì phục hồi từ R2 sang máy mới | Thiết kế |
| H10 | Hướng dẫn đổi khóa R2 và mật khẩu database để lại bí mật trong lịch sử lệnh | PR #10 |
| H11 | `DemoSeedIT` thỉnh thoảng hỏng vì lệch đồng hồ 0,12 giây; chạy lại thì qua | PR #10, #15 |
| H12 | Vài lỗi nhỏ của script đo tải đăng ký | PR #12 |
| H13 | Nhiều GB ảnh thì nút "Kiểm tra toàn vẹn" có thể báo quá giờ dù kết quả vẫn được lưu | Báo cáo lát 15 |

### 7.8 Giới hạn của thiết kế

Nêu thẳng các điểm này trong báo cáo:
- **Ảnh biên bản:** máy chủ không chứng minh được ảnh chụp trực tiếp nếu app bị chỉnh sửa hoặc gọi thẳng API.
- **Nhật ký kiểm toán:** người có quyền quản trị database tắt được trigger và tính lại cả chuỗi. Các dòng cuối bị xóa trước lần kiểm tra kế tiếp thì không phát hiện được; khoảng hở tối đa một ngày.
- **Mã cửa:** hệ thống không điều khiển khóa. Mã cũ còn mở được cho tới khi nhân viên đổi trên khóa.
- **Tốc độ:** đợt đăng ký 1.000 người bấm trong 10 giây có p95 là 1,66 giây, **không đạt** mục tiêu 1 giây. Nút thắt là CPU của máy 2 nhân.

## 8. Chưa kiểm

- App 1.2.1 trên máy thật: biểu tượng mới, xóa thông báo khi đăng xuất.
- Trên VPS: tự nhận phòng và khiếu nại bằng app (đã đạt ở máy dev).
- Hộp xin quyền thông báo trên Android 13 trở lên; quyền lưu ảnh trên Android 9 trở xuống.
- Đổi sang sinh viên khác trên cùng điện thoại, và dòng "Được miễn, không tính tiền": mới có test tự động.
- Trên A12: mở lại camera sau khi khóa máy, cầm máy xoay ngang.
- Biên bản trên 10 ảnh xem trên web; giao diện web nhân viên trên điện thoại.
- Dựng hệ thống từ đầu trên một máy sạch theo hướng dẫn. Report 6 bắt buộc có.

## 9. Bắt đầu phiên bản 2

**Đọc theo thứ tự:**
1. Biên bản này.
2. [README.md](../README.md): chạy trên máy dev.
3. [Thiết kế 1.0](superpowers/specs/2026-12-09-campusstay-fpt-design.md) và [thiết kế lát 10–19](superpowers/specs/2026-12-10-campusstay-v2-design.md).
4. [TRIEN-KHAI.md](TRIEN-KHAI.md): VPS, sao lưu, đo tải, phát hành app.

**Quy tắc kỹ thuật phải giữ:** [biên bản 1.0.0](BAN-GIAO-V1.md) mục 7 vẫn đúng. Thêm từ lát 10–19:
- **Mỗi yêu cầu chỉ giữ một kết nối database.** Pool có 10 kết nối. Truy vấn lồng trong lúc đọc kết quả phải nằm trong cùng transaction, nếu không cả hệ thống treo khi đông người (lỗi đã sửa ở #30).
- **Ghi nhật ký qua `AuditService`**, được ghi ngay trước khi commit. Không tự thêm hay xóa dòng trong `audit_log`.
- **Không đưa mã cửa và số tài khoản đầy đủ** vào nhật ký, log hay thông báo đẩy.
- **Gửi email và thông báo ở nền.** Không gửi trong lúc xử lý yêu cầu.
- **Trạng thái đơn còn giữ giường** lấy từ `BookingStatuses`, không viết tay danh sách.
- **API đang có app dùng:** chỉ thêm trường, không đổi hay xóa, vì app đã cài không tự cập nhật.

**Thứ tự đề xuất:**
1. Cập nhật VPS và phát hành app 1.2.1 (T3).
2. Chốt bộ mẫu và phân công báo cáo với giảng viên hướng dẫn (mục 5.1).
3. Tài khoản nhân viên (T1).
4. Mốc demo và kịch bản (T2), kiểm thử bảo mật (T4), đo tải (T5).
5. Nhóm lỗi 7.1.
6. Tính năng mới ở mục 5.3, nếu còn thời gian.

Quy trình giữ như cũ: đặc tả → BA duyệt → viết test trước → review → PR → BA merge → hỏi trước khi triển khai.

---

**Xác nhận bàn giao**

| | Họ tên | Ngày | Ký |
|---|---|---|---|
| BA / Chủ dự án | | | |
| Người bàn giao | Claude (senior dev) | 13/12/2026 | |
