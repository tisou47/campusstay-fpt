# Thử app 1.3.0 trên máy thật

**Cần:** máy Android đang có app 1.2.1 đã đăng nhập, file cài 1.3.0, tài khoản sinh viên có email thật.
**Cách ghi:** cột "Kết quả" ghi Đạt, Lỗi (kèm mô tả) hoặc "Chưa thử được" khi không có máy đúng phiên bản. Không ghi Đạt thay cho người khác.

App luôn nối tới `https://campusstay.bid`. Nếu máy chủ chưa lên phiên bản 3 thì dòng 4 và 5 chưa thử được.

| # | Việc làm | Phải thấy | Nguồn | Kết quả |
|---|---|---|---|---|
| 1 | Cài 1.3.0 đè lên 1.2.1 | Cài được, mở ra không phải đăng nhập lại | Phát hành | |
| 2 | Xem biểu tượng ở màn hình chính và danh sách ứng dụng | Rõ hình tòa nhà, không có chữ trong hình, không bị cắt | Dòng 74 | |
| 3 | Mở lần lượt bốn tab, hồ sơ, thông báo, một hóa đơn | Nút cam đậm, chữ đọc rõ, dấu tiếng Việt đúng, không chữ nào bị cắt | Giao diện | |
| 4 | Xem trang chủ | Thẻ "Điểm uy tín" có điểm, câu đủ điểm hay chưa, danh sách vi phạm | Điểm uy tín | |
| 5 | Vào đăng ký bằng sinh viên dưới 50 điểm | Câu báo đỏ nói rõ điểm, nút "Giữ chỗ" hoặc "Gia hạn" bị khóa | Điểm uy tín | |
| 6 | Cài đặt máy → tăng cỡ chữ lớn nhất, mở lại bốn tab | Vẫn đọc và bấm được | Truy cập | |
| 7 | Bật chế độ máy bay, mở app rồi bấm "Thử lại" sau khi có mạng | Câu "Không tải được …", có mạng thì hiện lại đủ | Ba trạng thái | |
| 8 | Giữ một chỗ, ghi lại giờ đếm ngược. Bật chế độ máy bay, khóa máy ít nhất 30 phút, mở lại khi chưa có mạng | Đếm ngược đã trừ đủ thời gian khóa máy (lệch không quá vài giây) | Dòng 77 | |
| 9 | **Android 13 trở lên:** gỡ app, cài mới, đăng nhập | Máy hỏi quyền thông báo. Cho phép thì nhận được thông báo; từ chối thì app vẫn chạy, chuông vẫn có thông báo | C2 | |
| 10 | **Android 9 trở xuống:** mở hóa đơn chưa trả → "Lưu mã QR vào máy" | Máy hỏi quyền lưu. Cho phép thì ảnh nằm trong thư viện; từ chối thì app nói cách cấp quyền | C2 | |
| 11 | Đăng xuất, đăng nhập sinh viên khác trên cùng máy | Không còn dữ liệu, thông báo hay biên bản nháp của người trước | C3 | |
| 12 | Quản lý miễn một món hỏng, sinh viên mở bảng kê | Món đó có dòng "Được miễn, không tính tiền" | C3 | |
| 13 | **Samsung A12:** đang chụp ảnh biên bản thì khóa máy, mở lại | Camera chạy lại, chụp được | C4 | |
| 14 | **Samsung A12:** cầm máy xoay ngang rồi chụp | Ảnh đúng chiều, dòng giờ đóng dấu đọc được | C4 | |
| 15 | Nhận phòng, trả phòng, xem bảng kê, bấm "Đồng ý" | Không có chữ "cọc"; tiền bồi thường và tiền hoàn là hai khoản riêng | Bỏ tiền cọc | |

Có dòng nào Lỗi thì gửi ảnh chụp màn hình, tên máy và phiên bản Android. Chưa đưa bản này lên VPS khi còn dòng Lỗi.
