# Ảnh chụp lát 29 (web sinh viên)

Chụp ngày 14/12/2026 trên dữ liệu demo, chạy trên máy với database riêng (không phải database của BA). Mỗi màn có hai khổ: `-1366` và `-375`, chụp cả trang.

## Người và trạng thái

Đăng nhập OTP chỉ gửi được 5 mã mỗi giờ, nên mỗi sinh viên chỉ đăng nhập **một lần**, tổng cộng 3 mã. Sau khi vào, mình lưu token của phiên lại và dùng lại cho mọi lần chụp và kiểm.

| Sinh viên | Giờ demo | Ảnh |
|---|---|---|
| `AI180001` (A): đang ở kỳ Fall, có biên bản nhận phòng | 03/11, đợt gia hạn; đã bấm **Gia hạn**, đơn chờ thanh toán | `trang-chu`, `dang-ky-gia-han`, `phong`, `hoa-don`, `ho-so`, `khao-sat` |
| `IA170012` (C): điểm uy tín 45, 2 vi phạm | 03/11, đợt gia hạn | `trang-chu-diem-thap`, `dang-ky-diem-thap` |
| `SE200035` (B) | 06/11 (tua 3 ngày như bước 3 kịch bản demo), đợt đăng ký mới; sau đó giữ chỗ phòng 6 người | `dang-ky`, `dang-ky-giu-cho-375` (hộp giữ chỗ), `trang-chu-loi-375`, rồi `hoa-don-cho-tra` và `trang-chu-cho-tra` (hóa đơn chờ trả, việc tiếp theo "Thanh toán") |

Riêng A: các ảnh khác chụp sau khi tua giờ, khi đơn gia hạn đã hết hạn giữ chỗ. Vì vậy `hoa-don` hiện hóa đơn đã hủy, còn `trang-chu` không còn việc "Thanh toán". `dang-ky-gia-han` chụp lúc đơn còn chờ thanh toán, trước lần sửa cuối về chiều cao 44px của nút nhỏ (nút "Làm khảo sát" trong dải xanh), nên nút đó trong ảnh còn thấp hơn bản hiện tại.

`trang-chu-loi-375.png`: chặn hai API `/me/survey` và `/me/registration` để hiện trạng thái lỗi. Mỗi phần báo lỗi riêng kèm nút "Thử lại". Không phần nào hiện "chưa làm khảo sát" hay "không có việc gì" thay cho lỗi.

## Cách chụp

Môi trường này không có Chrome cho Playwright, nên mình chụp bằng Edge có sẵn trên máy, chạy ẩn và điều khiển qua DevTools protocol. Trình tự: ghi token vào `sessionStorage`, đặt khung nhìn đúng khổ, chờ hết khung xám, rồi kéo khung nhìn cao bằng trang để chụp cả trang (nhờ vậy thanh điều hướng dưới nằm đúng chỗ). Script để ngoài repo vì chỉ dùng một lần.

## Kiểm tràn ngang

Dùng nguyên script của lát 28, `docs/thiet-ke/kiem-tran-ngang.js`, chạy trong phiên từng sinh viên:

```js
await kiemTranNgang(['/student', '/student/registration', '/student/room', '/student/invoices', '/student/profile', '/student/survey'])
```

Kết quả trên code cuối: **cả 6 màn đạt ở cả hai khổ, với cả ba sinh viên** (36/36 lượt đo).

## Kiểm vùng chạm 44px

Ở 375px, mình đo chiều cao của mọi `button`, ô nhập, nút chọn, ô chọn, dòng mở rộng, liên kết và nút sao chép đang hiện trên 6 màn. Riêng hộp giữ chỗ đo sau khi mở. Kết quả trên code cuối: **không còn chỗ nào thấp hơn 44px** trên 6 màn của cả ba sinh viên và trong hộp giữ chỗ. Nút sao chép và ô số tiền giả lập chỉ hiện khi có hóa đơn chờ trả, nên mình đo riêng lúc A còn đơn chờ thanh toán: ô số tiền cao 44px, và chạm cách tâm biểu tượng sao chép 21px theo cả bốn hướng vẫn trúng nút.

Cách đạt 44px:
- Khung sinh viên đặt `controlHeight` và `controlHeightSM` = 44 cho Ant Design khi màn hẹp hơn 768px. Theme này áp luôn cho các hộp thoại nằm ngoài khung.
- CSS lo những phần token không phủ: dòng mở rộng "Xem chi tiết" và vùng chạm 44px vô hình quanh biểu tượng sao chép 16px.
- Các lựa chọn trong hộp giữ chỗ là hàng cao 44px.
- Thanh điều hướng dưới: mỗi mục cao 60px.

## Ghi chú

- Ảnh chụp trước PR sửa góp ý nhỏ của review: ngày giờ trong ảnh còn kiểu cũ ("08:01 4/11/26"), bản hiện tại ghi "04/11/2026 08:01".
- `dang-ky-giu-cho-375` chụp trước lần sửa chiều cao 44px của hộp thoại, nên nút và hàng lựa chọn trong ảnh thấp hơn bản hiện tại. Số đo ở mục trên lấy từ code sau khi sửa.
- Ảnh `trang-chu-diem-thap` có dòng "Đã làm khảo sát, cập nhật lúc 20:00 20/11/26" trong khi giờ demo là 03/11. Ngày này cố định trong dữ liệu mẫu `R__demo_data.sql` (`TIMESTAMPTZ '2026-11-20 20:00+07'`), không phải giờ thật (xem dòng 31 trong bảng xếp loại). Sửa dữ liệu mẫu nằm ngoài lát này.
