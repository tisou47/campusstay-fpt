# Ảnh chụp lát 28 (PR 1)

Chụp trên dữ liệu demo, tài khoản quản lý, ở hai khổ 1366px và 375px. Ảnh `-1366` và `-375` chụp cả trang. `menu-375.png` là menu dạng ngăn kéo đang mở. `quay-ktx-tra-cuu-1366.png` là Quầy KTX sau khi tra "Nguyễn".

## Kiểm tràn ngang

Script: `docs/thiet-ke/kiem-tran-ngang.js`. Mở web nhân viên, đăng nhập, dán script vào console rồi chạy:

```js
await kiemTranNgang(['/', '/students', '/front-desk'])
```

Script mở từng màn trong khung ẩn ở 1366px và 375px. Ở 1366px, màn đạt khi không bảng nào phải cuộn ngang. Ở 375px, màn đạt khi trang không rộng quá màn hình (bảng được cuộn trong khung của nó).

Kết quả ngày 14/12/2026, 20 màn:

- Các màn của PR 1 đạt cả hai khổ: Tổng quan, Quầy KTX, Việc cần làm, Sinh viên, chi tiết sinh viên, Thanh toán, Tài khoản. Công nợ, Nhật ký kiểm toán, chi tiết kỳ, Chốt điện nước, Cấu hình và Đổi mật khẩu cũng đạt.
- Các màn chưa đạt đều thuộc PR 2:

| Màn | Khổ | Lỗi |
|---|---|---|
| Tòa nhà `/buildings` | 375 | Trang rộng quá màn hình |
| Loại phòng `/room-types` | 375 | Trang rộng quá màn hình |
| Phòng `/rooms` | 375 | Trang rộng quá màn hình |
| Kỳ học `/terms` | 375 | Trang rộng quá màn hình |
| Chỉ số điện nước `/utility-readings` | 1366 | Bảng "Chỉ số điện nước" phải cuộn ngang |
| Câu hỏi khảo sát `/survey-questions` | 375 | Trang rộng quá màn hình |
| Danh mục tài sản `/inspection-items` | 375 | Trang rộng quá màn hình |

Sơ đồ tầng ở màn Phòng không dùng bảng của Ant Design nên script không đo nó.
