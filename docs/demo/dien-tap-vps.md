# Diễn tập demo trên VPS với điện thoại thật

Làm sau khi PR lát 31 đã merge và đã deploy lên VPS. Mục này khép dòng **C1** ở
[bảng xếp loại](../nghiep-vu/xep-loai-ton-dong.md): tự nhận phòng và khiếu nại bằng app trên VPS. Đi kèm
[kịch bản demo](kich-ban-demo.md); số trên màn phải khớp kịch bản và [lần chạy thử trên máy dev](chay-thu-lat-31.md).

**Hai người:**

- **Người điều phối**: SSH vào VPS, chạy lệnh, cập nhật tài liệu.
- **BA**: cầm điện thoại, bấm web vai quản lý, trình bày, bấm đồng hồ.

**Cần chuẩn bị:**

- Một điện thoại Android 7.0 trở lên, có máy ảnh; tốt hơn là hai máy (bớt đăng xuất, đăng nhập).
- Một hộp thư thật nhận được mã OTP. Gmail nhận cả địa chỉ có dấu `+`, ví dụ `ten+a@gmail.com`, `ten+b@gmail.com`: mỗi
  sinh viên một địa chỉ, cùng về một hộp thư. Hệ thống không cho hai sinh viên trùng email.
- Mật khẩu quản lý `manager.tanuyen@fpt.edu.vn` trên VPS.
- Máy tính mở `https://campusstay.bid`, cửa sổ đăng nhập SSH vào VPS.

**Giới hạn OTP:** mỗi sinh viên xin tối đa 5 mã mỗi giờ. Mỗi lần đăng nhập lại là một mã. Kế hoạch dưới đây dùng 1 mã
cho A, B, C, D mỗi người, 2 mã cho `IA190002`, 1 mã cho sinh viên tự nhận phòng. Gõ sai mã nhiều lần thì chờ, đừng xin
mã liên tục. Có hai điện thoại thì để `IA190002` đăng nhập sẵn trên máy thứ hai từ việc 7, khỏi xin mã lần hai.

## Danh sách việc

Ghi kết quả vào cột cuối: Đạt, Lỗi (kèm ảnh chụp và mô tả) hoặc "Chưa làm được" (kèm lý do).

| # | Ai | Làm gì | Đạt khi | Kết quả |
|---|---|---|---|---|
| 1 | Người điều phối | Kiểm app trên VPS là 1.3.0: `sha256sum /opt/campusstay/deploy/app/campusstay.apk` trên VPS so với file APK 1.3.0 trên máy build, và `curl -I https://campusstay.bid/app/campusstay.apk` (`TRIEN-KHAI.md` mục 8.2). Chưa có thì đưa lên theo mục 8.2 | Mã băm trùng nhau, `curl` ra `200` | |
| 2 | BA | Cài app 1.3.0 trên điện thoại bằng mã QR (`TRIEN-KHAI.md` mục 8.3) | Mở app thấy màn đăng nhập, giao diện cam | |
| 3 | Người điều phối, hỏi BA trước | Hôm trước buổi diễn tập: `deploy/demo-reset.sh` (gõ `xoa`) | Script in xong, đăng nhập quản lý được | |
| 4 | Người điều phối | Ngày diễn tập, trước khi bắt đầu: `deploy/demo-mark.sh` | In "Giờ demo đã về 2026-11-03 08:00". Khoảng 30 giây sau thanh giờ trên web ghi **03/11/2026 08:0x**, Tổng quan Fall2026 15,0%. Lệnh báo "dùng demo-reset" (đã có người bấm Tua, hoặc đặt lại quá 2 ngày trước): chạy `demo-reset.sh`, bỏ qua việc 4 | |
| 5 | BA (web, quản lý) | Đổi email sang hộp thư thật cho `AI180001` (A), `SE200035` (B), `MC170004` (C), `IA170012` (D), `IA190002`: menu **Vận hành → Sinh viên** → tìm MSSV → mở → **Sửa** → ô Email → lưu | Năm sinh viên có email thật. Không đổi gì khác | |
| 6 | BA (điện thoại) | **Bước 2 bằng app**, sinh viên A: làm theo mục "Làm bước 2 và 3 bằng app Android" trong kịch bản. Quản lý bấm **Giả lập đã chuyển khoản** trên web | Mã OTP tới hộp thư thật. App hiện "Đã thanh toán / Bạn giữ giường DOM_A-101 / B2" trong khoảng 5 giây | |
| 7 | BA | Đăng xuất A trên app, đăng nhập `IA190002`. Trên web làm bước 2b (ghi vi phạm 10 điểm cho `IA190002`) | Điện thoại nhận thông báo vi phạm (cần `FIREBASE_KEY` trên VPS, `TRIEN-KHAI.md` mục 8.4; thiếu thì chuông trong app vẫn có). Trang chủ app ghi **90 / 100**. Sinh viên D (`IA170012`) làm trên web hoặc app: **45 / 100**, nút Gia hạn khóa | |
| 8 | BA | Đăng xuất, đăng nhập `SE200035`. **Bước 3 bằng app** (quản lý tua 3 ngày trước, giả lập chuyển khoản trên web) | App hiện "Đã thanh toán / Chờ xếp phòng". Sau bước 5, tab **Phòng** kéo xuống tải lại thấy phòng, giường, bạn cùng phòng | |
| 9 | BA (web) | Làm bước 5 và 9 như kịch bản. Trước bước 6: ở tab **Đang ở** của Spring2027 chọn một sinh viên "Đã xếp, chưa nhận phòng" khác `SE200035` (lần chạy thử có `AI180081`, DOM_A-101 / B3), đổi email sang hộp thư thật, rồi **Phòng** → dòng phòng của bạn đó → **Mã cửa** → nhập mã → **Lưu mã** | Có một sinh viên để tự nhận phòng, phòng đã có mã cửa | |
| 10 | BA (điện thoại) | Ngay sau bước 6 (check-in `SE200035`, để dòng "Tải ảnh lên" đầu tiên của bước 12 vẫn là ảnh bước 6): đăng xuất, đăng nhập sinh viên ở việc 9 → **Việc tiếp theo** "Nhận phòng" → làm biên bản, chụp ảnh → **Nhận phòng** | **Tự nhận phòng**: trạng thái "Đang ở" trên app và trên web; app hiện mã cửa. Phải làm trước bước 8, vì bước 8 hủy mọi booking chưa nhận phòng. Việc này đổi số của kịch bản: bước 7 lọc "Đang ở" ra 3 dòng, bước 8 ra **43** booking không đến, bước 11 lấp đầy **3 đang ở**; các số tiền không đổi | |
| 11 | BA | Bước 6b, 7, 8 như kịch bản. **Bước 10 cách (a)**: đăng xuất, đăng nhập `MC170004` → **Việc tiếp theo** → **Mở** → **Xem bảng kê** → **Đồng ý** | Bảng kê không có chữ "cọc"; bồi thường 75.000 ₫ và ở quá hạn 567.000 ₫ là hai hóa đơn riêng; điện nước 691.500 ₫ vẫn còn nợ. Ở bước 11 công nợ `SE200035` quá hạn **8 ngày** | |
| 12 | BA | Bước 11 và 12 như kịch bản. Người điều phối chạy hai lệnh SQL của bước 12 theo mục "Trên VPS demo" trong kịch bản | Số bước 11 khớp kịch bản (cách a), trừ "3 đang ở" do việc 10. Mỗi lệnh SQL in `UPDATE 1`; dải đỏ đúng dòng "Tải ảnh lên" đầu tiên; khôi phục xong xanh lại | |
| 13 | BA | Bấm đồng hồ việc 6 tới 12 (bỏ thời gian đổi email, đăng nhập lại và việc 9, 10 vì không có trong buổi demo) | Tổng **≤ 20 phút**. Ghi số phút từng bước vào cột kết quả | |
| 14 | BA | **Khiếu nại bằng app**, làm sau khi kịch bản đã xong vì khiếu nại đang mở sẽ chặn quyết toán. Web: **Quầy KTX** → `AI190006` (bạn cùng phòng DOM_B-101 với C, "Quá hạn trả phòng") → **Check-out** → **Tất cả Tốt**, **Đèn tường** (đồ dùng chung, chưa đánh dấu ở bước 10) chọn **Hỏng**, một ảnh, lý do ≥ 20 ký tự → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**. Điện thoại: đăng xuất, đăng nhập `IA190002` (cùng phòng) → tab **Phòng** → khung đèn tường, dòng "Phần của bạn" → **Khiếu nại** → lý do ≥ 20 ký tự → gửi | App ghi "Đang khiếu nại, chờ quản lý quyết định". Web: **Việc cần làm** có dòng khiếu nại của phòng DOM_B-101, mở ra thấy lý do và ảnh | |
| 15 | Người điều phối | Sau buổi diễn tập: hỏi BA rồi `deploy/demo-reset.sh` để trả email giả cho sinh viên mẫu; ghi kết quả vào dòng **C1** của bảng xếp loại và vào mục "Diễn tập" cuối file này | Bảng xếp loại có kết quả C1; dữ liệu VPS về lại mẫu | |

## Diễn tập

| Ngày | Người | Điện thoại / Android | Kết quả |
|---|---|---|---|
| | | | |
