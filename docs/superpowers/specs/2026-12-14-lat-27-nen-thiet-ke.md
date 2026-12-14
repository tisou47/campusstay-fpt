# Lát 27: nền thiết kế

**Trạng thái:** BA duyệt 14/12/2026.

**Nguồn:** [đặc tả giai đoạn 2](2026-12-14-phien-ban-3-giai-doan-2-design.md) mục 4, 5, 5.1, 5.2; [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) dòng 64, 56, 62.

## 1. Xong khi

- API hàng chờ hoàn tiền có thêm số phải hoàn gốc và số đã hoàn (dòng 64, phần API). Có test.
- BA đã chọn một hướng thiết kế qua mẫu màn. Bộ thiết kế được ghi trong `DESIGN.md`.
- Web chạy trên bộ thiết kế mới: bộ biến Ant Design đặt ở một chỗ, font đóng gói, khung trang nhân viên và sinh viên mới.
- Có các thành phần dùng chung: tiêu đề trang, thẻ số liệu, nhãn trạng thái, và ba trạng thái đang tải, trống, lỗi.
- Tổng quan, Công nợ và Nhật ký dùng ba trạng thái. Tải lỗi thì báo lỗi kèm nút thử lại, không hiện `0 ₫` hay "Chưa kiểm tra lần nào" (dòng 56, 62).
- Toàn bộ test đạt (backend, web 80, app 278). Bảng xếp loại ghi dòng 56, 62 và phần API của 64 là "Đã sửa ở lát 27".

## 2. Ngoài phạm vi

- Làm lại bố cục các màn khác. Các màn đó tự đổi màu và chữ theo bộ biến mới, nhưng bố cục để lát 28, 29.
- Màn hoàn tiền ghi "còn lại" (phần màn của dòng 64) để lát 28.
- App Flutter (lát 30).

## 3. Các việc, theo thứ tự

### 3.1 Dòng 64, phần API (làm trước tiên)

`RefundService.QueueItem` thêm hai trường `refundDue` và `refundedAmount`:
- Dòng từ giao dịch: lấy `t.refund_due` và `t.refunded_amount`.
- Dòng từ bảng `refunds`: `refundDue` = `amount`, `refundedAmount` = 0.

Trường `amount` giữ nguyên nghĩa là số còn phải hoàn. File CSV gửi ngân hàng không đổi. App không đọc API này, nhưng vẫn chỉ thêm trường, không đổi trường cũ.

### 3.2 Chốt hướng thiết kế, có điểm dừng chờ BA

1. Dùng `ui-ux-pro-max` hoặc `impeccable` để đề xuất bộ thiết kế:
   - cam `#F37021` làm màu nhấn, nền và chữ trung tính;
   - màu trạng thái (thành công, cảnh báo, lỗi, thông tin);
   - font có đủ dấu tiếng Việt;
   - thang chữ, khoảng cách, bo góc.
2. Làm **2–3 mẫu màn Tổng quan** theo các hướng khác nhau, ví dụ khác độ đậm nhạt của nền, mật độ thông tin hay font. Mẫu nào cũng dùng số liệu thật của bản demo, không dùng chữ giả.
3. **Dừng lại để BA xem và chọn.** Session gửi mẫu cho BA dưới dạng ảnh chụp hoặc trang mở được trong trình duyệt. BA chọn một hướng, có thể kèm góp ý.
4. Ghi hướng đã chọn vào `DESIGN.md`. Lát 28–30 đọc file này, không chốt lại.

### 3.3 Áp vào web

- Bộ biến Ant Design đặt ở một chỗ, thay cho `colorPrimary` lẻ trong `App.tsx`.
- Font đóng gói cùng web, không tải từ CDN.
- Khung trang nhân viên (`StaffLayout`) và khung sinh viên theo bộ thiết kế mới. Menu và route giữ nguyên.
- Các thành phần dùng chung, theo đặc tả giai đoạn 2 mục 5.2:
  - tiêu đề trang;
  - thẻ số liệu;
  - nhãn trạng thái;
  - đang tải: khung xám đúng hình nội dung;
  - trống: một câu nói vì sao trống;
  - lỗi: báo không tải được, có nút thử lại.

### 3.4 Dòng 56, 62

- `DashboardPage`, `DebtsPage`: bỏ cách điền `?? 0` khi không có dữ liệu. Dùng ba trạng thái thay vào.
- `AuditLogPage.CheckBanner`: phân biệt hai trường hợp. API trả 204 nghĩa là chưa kiểm lần nào. API trả mã lỗi nghĩa là không tải được.
- Mỗi dòng có test viết trước, thấy test hỏng rồi mới sửa.

## 4. Kiểm tra

- Một người review mới, không tham gia viết code, rà theo `web-design-guidelines` và `impeccable audit`. Nội dung rà: tương phản WCAG AA, điều hướng bằng bàn phím, đủ ba trạng thái.
- Chụp màn bằng trình duyệt ở hai khổ, 1366px và 375px: Tổng quan, Công nợ, Nhật ký, trang chủ sinh viên.
- **Đổi bộ biến làm đổi mọi màn**, nên phải mở lướt từng màn nhân viên và sinh viên ở khổ 1366px. Cần thấy không màn nào vỡ khung, mất chữ hay chữ chìm vào nền. Màn nào vỡ thì sửa trong lát này. Màn chỉ "chưa đẹp" thì để lát 28, 29.
- Kịch bản demo: nếu tên nút hay vị trí thao tác đổi thì sửa trong cùng PR.

## 5. Để người làm tự quyết

- Nơi đặt `DESIGN.md` và file bộ biến.
- Cách dựng mẫu màn, miễn BA xem được.
- Tên và cách chia các thành phần dùng chung.
