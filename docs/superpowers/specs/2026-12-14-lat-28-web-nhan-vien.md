# Lát 28: web nhân viên

**Trạng thái:** BA duyệt 14/12/2026.

**Nguồn:** [đặc tả giai đoạn 2](2026-12-14-phien-ban-3-giai-doan-2-design.md) mục 5, 5.1, 5.3; `DESIGN.md` (lát 27); [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) dòng 64 (phần màn), 3, 6, 13, 15, 41, 71, 72, 51, 31, C5.

## 1. Xong khi

- Mọi màn nhân viên dùng các thành phần dùng chung của lát 27: tiêu đề trang, thẻ số liệu, nhãn trạng thái, ba trạng thái đang tải, trống, lỗi.
- Ở khổ 1366px, không bảng nào phải cuộn ngang. Riêng sơ đồ tầng được phép cuộn ngang nếu thật cần.
- Ở khổ 375px, không màn nào cuộn ngang cả trang. Bảng được phép cuộn ngang bên trong khung của nó (dòng C5, đặc tả giai đoạn 2 mục 5.3).
- 11 dòng tồn đọng ở mục 4 đã xử lý, mỗi dòng có test. Bảng xếp loại ghi "Đã sửa ở lát 28".
- Toàn bộ test đạt. Kịch bản demo khớp với màn hình.

## 2. Ngoài phạm vi

- Web sinh viên (lát 29) và app (lát 30).
- Đổi route, quyền, quy tắc nghiệp vụ. Thêm API mới, trừ khi một dòng tồn đọng ở mục 4 cần.

## 3. Những gì mình thấy trên site sau lát 27 (đăng nhập quản lý, khổ 1280px)

- **Tổng quan:** bảng lấp đầy theo tòa và loại phòng phải cuộn ngang, cột "Lấp đầy" bị cắt.
- **Sinh viên:** bảng chật. Họ tên xuống hai dòng, tiêu đề "Giới tính" bị gãy (dòng 15).
- **Menu trái:** 17 mục xếp thành một cột dài, không chia nhóm. Ở màn thấp phải cuộn mới thấy mục cuối.
- **Công nợ, Nhật ký:** ba trạng thái của lát 27 hoạt động đúng. Hai màn hiện 0 ₫ và "không có dòng nào" là đúng với dữ liệu demo lúc 03/11.

## 4. Các việc, chia hai PR nối tiếp trong một session

### PR 1: khung, menu và các màn dùng nhiều nhất khi demo

1. **Menu chia nhóm.** Ví dụ: Tổng quan · Vận hành (Quầy KTX, Việc cần làm, Sinh viên) · Phòng và kỳ (Tòa nhà, Loại phòng, Phòng, Kỳ học) · Tiền (Thanh toán, Công nợ, Chỉ số điện nước, Chốt điện nước) · Hệ thống (Câu hỏi khảo sát, Danh mục tài sản, Cấu hình, Nhật ký, Tài khoản). Tên mục, route và quyền giữ nguyên. Người làm có thể đổi cách chia nếu có lý do. Kịch bản demo ghi theo nhóm mới.
2. **Một cách hiển thị bảng chung** cho bảng rộng, để vừa khổ 1366px:
   - cột ít quan trọng chuyển vào trang chi tiết hoặc dòng mở rộng;
   - chữ dài cắt bằng dấu ba chấm, có chú thích khi rê chuột;
   - ở 375px, bảng cuộn trong khung của nó.
3. **Tổng quan:** bảng lấp đầy vừa khung. Biểu đồ và thẻ tiền thu ghi rõ phạm vi của từng cái (dòng 51): biểu đồ là dòng tiền theo tháng của cả KTX, thẻ là tiền của kỳ đang chọn.
4. **Sinh viên** (danh sách, dòng 15) và **chi tiết sinh viên**:
   - Phần điểm uy tín của lát 25 làm lại cho cân với phần còn lại.
   - Xóa sinh viên từ trang chi tiết thì quay về danh sách (dòng 13).
5. **Quầy KTX và Việc cần làm:**
   - Việc khiếu nại hiện nhãn "Chờ quản lý" với nhân viên quầy (dòng 72).
   - Đổi mã cửa xong vẫn mở được bồi thường từ chỗ khác (dòng 71).
6. **Thanh toán:** hàng chờ hoàn tiền ghi "còn lại", dùng hai trường `refundDue` và `refundedAmount` lát 27 đã thêm (dòng 64).
7. **Tài khoản** (lát 22): làm lại cho cân với phần còn lại.

### PR 2: các màn còn lại

Gồm các màn: Tòa nhà; Loại phòng; Phòng (dòng 3: "Thêm phòng" sau khi sửa phải ra form trống); Kỳ học và các tab chi tiết; Chỉ số điện nước; Chốt điện nước; Câu hỏi khảo sát; Danh mục tài sản; Cấu hình (dòng 6: lỗi hiện nhãn, không hiện tên khóa gốc; dòng 31: cột thời gian ghi rõ "giờ thật"); Nhật ký; Đổi mật khẩu; Đăng nhập.

`PhotoThumbs` thu hồi mọi URL ảnh khi đóng, kể cả ảnh chưa tải xong (dòng 41).

Biên bản trên 10 ảnh xem được trên web (phần đầu của dòng C5).

## 5. Kiểm tra (mỗi PR)

- Dòng tồn đọng nào cũng có test viết trước, thấy test hỏng rồi mới sửa.
- Chụp màn mọi màn đã làm ở 1366px và 375px, lưu vào `docs/thiet-ke/chup/lat-28/`.
- Kiểm tự động trên mọi màn nhân viên: ở 1366px không bảng nào cuộn ngang, ở 375px trang không cuộn ngang.
- Một người review mới, không tham gia viết code, rà theo `web-design-guidelines` và `impeccable audit`.
- Chạy đủ test backend, web (test, lint, build) và app.

## 6. Để người làm tự quyết

- Cột nào của từng bảng thì chuyển vào chi tiết.
- Cách chia nhóm menu, trong khuôn khổ mục 4.1.
- Chọn những lỗi nhỏ lát 27 để lại để sửa luôn khi chạm tới đúng màn đó. Ví dụ: Esc trả focus về nút menu, tôn trọng chế độ giảm chuyển động, tên kỳ trên thẻ tiền thu khi đang tải.
