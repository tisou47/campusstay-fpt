# Lát 29: web sinh viên

**Trạng thái:** BA duyệt 14/12/2026.

**Nguồn:** [đặc tả giai đoạn 2](2026-12-14-phien-ban-3-giai-doan-2-design.md) mục 5, 5.1, 5.2; `DESIGN.md` (lát 27); [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) dòng 19, 20, 31; góp ý còn để lại từ PR #44 của lát 28.

## 1. Xong khi

- 6 màn sinh viên dùng bộ thiết kế và các thành phần dùng chung của lát 27–28. Đó là: trang chủ, đăng ký, phòng của tôi, hóa đơn, hồ sơ, khảo sát.
- Mỗi màn có đủ ba trạng thái: đang tải, trống, lỗi.
- Web sinh viên dùng tốt trên điện thoại. Ở khổ 375px không màn nào cuộn ngang cả trang. Nút và ô bấm cao tối thiểu 44px. Ở khổ 1366px nội dung không bị kéo giãn khó đọc.
- Dòng 19, 20, 31 đã xử lý, mỗi dòng có test hoặc có lý do ghi trong bảng xếp loại.
- Toàn bộ test đạt. Kịch bản demo khớp với màn hình.

## 2. Ngoài phạm vi

- Màn nhân viên (đã xong ở lát 28) và app (lát 30).
- Thêm màn mới cho sinh viên. Ví dụ: tài khoản nhận hoàn tiền hiện chỉ có trên app, lát này không thêm lên web.
- Đổi route, quyền, quy tắc nghiệp vụ hay API, trừ khi một dòng ở mục 3 cần.

## 3. Các việc

1. **Khung sinh viên trên điện thoại.** Lát 27 đã làm khung sinh viên. Lát này kiểm và hoàn thiện cách điều hướng ở khổ 375px. Ví dụ: menu gọn, mục đang chọn nhìn rõ, đến được mọi màn bằng một tay.
2. **Trang chủ:**
   - Thẻ điểm uy tín đã có từ lát 25. Lát này làm lại thẻ đó cho hợp với sinh viên: số điểm, mức tối thiểu để đăng ký, danh sách vi phạm dễ đọc.
   - Xem lại nhãn "Đủ điểm đăng ký" (góp ý từ PR #44). Thẻ này dùng chung với trang chi tiết sinh viên của nhân viên, nên câu chữ phải hợp với người đang xem. Sửa ở phía sinh viên không được làm đổi phía nhân viên.
   - Phần "việc tiếp theo" và khảo sát: sinh viên nhìn vào là biết phải làm gì.
3. **Đăng ký:**
   - Đây là màn dài nhất (khoảng 310 dòng). Sắp xếp lại bố cục cho dễ theo dõi, nhưng giữ nguyên thứ tự bước và tên nút mà kịch bản demo dùng.
   - Dòng 19: trong đợt gia hạn, nếu loại phòng cũ không có giá ở kỳ mới thì ẩn nút "Đăng ký loại phòng khác" và ghi ngày mở đăng ký mới. Không hiện danh sách rỗng.
   - Dòng 20: sau khi hủy giữ chỗ, hộp giữ chỗ trở về trống và ngăn chi tiết tự cập nhật.
4. **Phòng của tôi, Hóa đơn, Hồ sơ, Khảo sát:**
   - Áp thiết kế.
   - Hóa đơn: số tiền và hạn trả là thứ nổi bật nhất.
   - Trên điện thoại, bảng hóa đơn chuyển thành dạng thẻ hoặc danh sách nếu bảng chật.
5. **Dòng 31:** xác định trên web sinh viên có chỗ nào hiện thời điểm lấy từ cột `updated_at` (giờ thật) không. Ứng viên là dòng "Đã làm khảo sát, cập nhật lúc …" ở trang chủ.
   - Nếu có: ghi rõ "giờ thật" ngay tại chỗ đó, hoặc đổi sang giờ nghiệp vụ nếu API đã có sẵn giá trị đó.
   - Nếu không có chỗ nào: ghi vào bảng xếp loại là dòng 31 không còn màn web nào mắc, kèm chỗ đã kiểm. Phần app xem tiếp ở lát 30.

## 4. Kiểm tra

- Dòng nào cũng có test viết trước, thấy test hỏng rồi mới sửa.
- Chạy script kiểm tràn ngang của lát 28 trên 6 màn sinh viên, ở khổ 375px và 1366px.
- Chụp màn ở hai khổ, lưu vào `docs/thiet-ke/chup/lat-29/`.
- Đăng nhập sinh viên trên máy bằng OTP chỉ gửi được 5 mã mỗi giờ (lát 27 đã chạm giới hạn này). Kế hoạch phải tính trước cách chụp màn sao cho không cần đăng nhập lại nhiều lần.
- Một người review mới, không tham gia viết code, rà theo `web-design-guidelines`, `impeccable audit` và `impeccable adapt`. Nội dung rà gồm: vùng chạm, đọc được trên điện thoại, tương phản.
- Chạy đủ test backend, web (test, lint, build) và app.

## 5. Để người làm tự quyết

- Cách điều hướng trên điện thoại: thanh dưới, ngăn kéo, hay giữ cách lát 27 nếu đã ổn.
- Bảng nào chuyển thành thẻ trên điện thoại.
- Chọn sửa luôn những góp ý nhỏ lát 28 để lại nếu chạm tới thành phần dùng chung. Ví dụ: ảnh tải lỗi có ô thay thế; danh sách trống không gợi ý nút mà vai trò đang xem không có.
