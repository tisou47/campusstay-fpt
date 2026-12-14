# Mẫu màn Tổng quan, lát 27

Mở `tong-quan.html` qua cấu hình `mau-thiet-ke` trong `.claude/launch.json` (cổng 5180), rồi bấm A, B, C ở thanh trên cùng hoặc thêm `?huong=a|b|c`. Ảnh chụp 1366px nằm trong `anh/`.

**Phần chung của ba hướng**
- Cam `#F37021` dùng cho dải nhấn, thanh tiến độ, số đếm việc cần làm, viền mục đang chọn. Chữ trắng trên nền cam này chỉ đạt 2,9:1, chưa đủ WCAG AA. Vì vậy chữ cam và nền nút có chữ trắng dùng cam đậm `#C2500A` (4,7:1).
- Màu trạng thái, chữ trên nền nhạt, đều đạt AA: thành công `#1E7A3C`/`#E8F5EC`, cảnh báo `#9A5B00`/`#FFF4DB`, lỗi `#B42318`/`#FDECEA`, thông tin `#1D5FA8`/`#E8F1FB`.
- Chữ chính `#1F2328`, chữ phụ `#5B636E` (5,4:1).

**Khác nhau**

| | A. Sáng, thoáng | B. Gọn, thanh bên tối | C. Ấm, số lớn |
|---|---|---|---|
| Font | Be Vietnam Pro 14px | Inter 13px | Plus Jakarta Sans 14px |
| Nền | trắng xám `#FAFAFA` | xám `#F3F4F6` | ấm `#FAF7F4` |
| Thanh bên | trắng, mục chọn nền cam nhạt | than chì `#1C1F24` | trắng ấm, mục chọn hình viên thuốc |
| Bo góc, khoảng cách | 10px, 20px | 6px, 12–14px | 14px, 20–22px |
| Nút chính | cam đậm, chữ trắng | cam `#F37021`, chữ đen (5,6:1) | cam đậm, chữ trắng |

**Số liệu:** lấy từ backend chạy bản demo trên máy lúc 14/12/2026, giờ demo 08/01/2027, kỳ Fall2026 (`so-lieu/*.json`). API tiền thu khi đó trả lỗi 500, nên thẻ tiền thu để ở trạng thái lỗi và biểu đồ tiền thu ở trạng thái đang tải.

**Font:** chép từ gói `@fontsource` (chỉ các bộ latin, latin-ext, vietnamese), không tải từ CDN.

**Hướng BA chọn:** A (14/12/2026), không kèm góp ý. Ghi chi tiết ở `DESIGN.md`.
