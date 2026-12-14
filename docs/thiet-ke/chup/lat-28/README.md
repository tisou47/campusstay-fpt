# Ảnh chụp lát 28 (PR 1)

Chụp trên dữ liệu demo, tài khoản quản lý, ở hai khổ 1366px và 375px. Ảnh `-1366` và `-375` chụp cả trang. `menu-375.png` là menu dạng ngăn kéo đang mở. `quay-ktx-tra-cuu-1366.png` là Quầy KTX sau khi tra "Nguyễn".

## Kiểm tràn ngang

Script: `docs/thiet-ke/kiem-tran-ngang.js`. Mở web nhân viên, đăng nhập, dán script vào console rồi chạy:

```js
await kiemTranNgang(['/', '/students', '/front-desk'])
```

Script mở từng màn trong khung ẩn ở 1366px và 375px. Ở 1366px, màn đạt khi không bảng nào phải cuộn ngang. Ở 375px, màn đạt khi trang không rộng quá màn hình (bảng được cuộn trong khung của nó).

Kết quả PR 1 (14/12/2026, 20 màn): các màn của PR 1 đều đạt cả hai khổ. 7 màn khi đó chưa đạt đều thuộc PR 2: Tòa nhà, Loại phòng, Phòng, Kỳ học, Câu hỏi khảo sát, Danh mục tài sản (tràn ở 375px) và Chỉ số điện nước (bảng cuộn ở 1366px).

Kết quả PR 2 (14/12/2026, 25 màn gồm 5 tab của chi tiết kỳ): **mọi màn đạt cả hai khổ**. Tab Sơ đồ ở màn Phòng không dùng bảng nên được đo riêng: ở 375px trang không tràn.

## Ảnh của PR 2

Tòa nhà, Loại phòng, Phòng, Kỳ học, chi tiết kỳ, Chỉ số điện nước, Chốt điện nước, Câu hỏi khảo sát, Danh mục tài sản, Cấu hình, Công nợ, Nhật ký, Đổi mật khẩu và Đăng nhập, mỗi màn ở hai khổ. `tai-khoan-*.png` và `quay-ktx-tra-cuu-1366.png` được chụp lại sau khi sửa độ rộng cột theo review PR 1.
