# CampusStay: bộ thiết kế

**Trạng thái:** BA chọn hướng A ("sáng, thoáng") ngày 14/12/2026, qua mẫu `docs/thiet-ke/mau/tong-quan.html`.
Lát 28–30 đọc file này, không chốt lại. Muốn đổi một giá trị thì sửa ở đây trước, rồi sửa `frontend/src/theme.ts` và (từ lát 30) theme Flutter cho khớp.

## 1. Tinh thần

Sản phẩm quản lý cho nhân viên KTX dùng cả ngày trên laptop 1366px. Nền sáng, trung tính, nhiều khoảng thở. Cam là màu nhấn, dùng ít để có sức nặng: chỗ cần bấm, mục đang chọn, con số cần làm. Không dùng mảng cam lớn, không dùng logo hay chữ của Trường ĐH FPT: đây là CampusStay, không phải trang của trường.

## 2. Màu

**Cam.** Có hai sắc, mỗi sắc một việc:

| Tên | Mã | Dùng cho | Không dùng cho |
|---|---|---|---|
| Cam nhấn (`brand`) | `#F37021` | dải nhấn, thanh tiến độ, nền số đếm việc (chữ đen), viền mục menu đang chọn, biểu tượng logo | chữ trên nền trắng, nền có chữ trắng (chỉ 2,94:1) |
| Cam chữ (`primary`) | `#B04709` | nút chính (chữ trắng 5,6:1), liên kết, chữ mục menu đang chọn, viền ô đang nhập | mảng nền lớn |
| Cam nhạt (`primaryBg`) | `#FFF1E8` | nền mục menu đang chọn, nền hàng được chọn | |

Nút chính khi rê chuột đậm hơn (`#9A3D08`), khi bấm đậm nữa (`#83340A`). Không dùng sắc nhạt hơn khi rê chuột vì chữ trắng sẽ mất tương phản.

**Trung tính.**

| Tên | Mã | Dùng cho |
|---|---|---|
| Chữ chính | `#1F2328` | mọi chữ thường (15,8:1 trên trắng) |
| Chữ phụ | `#5B636E` | chú thích, tiêu đề cột, số phụ (6,1:1 trên trắng, 5,8:1 trên nền trang) |
| Đường kẻ | `#E6E8EB` | viền thẻ, kẻ bảng |
| Nền trang | `#FAFAFA` | nền sau các thẻ |
| Nền thẻ, thanh bên, thanh trên | `#FFFFFF` | |
| Nền xám nhạt | `#F1F2F4` | nền nhãn trung tính, khung xám đang tải |

**Trạng thái.** Nhãn dùng chữ đậm trên nền nhạt cùng màu. Cặp nào cũng đạt AA:

| Trạng thái | Chữ | Nền | Tương phản | Ví dụ |
|---|---|---|---|---|
| Thành công | `#1E7A3C` | `#E8F5EC` | 4,79 | Đang ở, Đã thanh toán, Đạt |
| Cảnh báo | `#9A5B00` | `#FFF4DB` | 4,96 | Chờ thanh toán, Sắp hết hạn |
| Lỗi | `#B42318` | `#FDECEA` | 5,75 | Quá hạn, Không tải được, Hỏng |
| Thông tin | `#1D5FA8` | `#E8F1FB` | 5,66 | Đã trả chờ xếp, giờ demo |
| Trung tính | `#4B5563` | `#F1F2F4` | 6,75 | Đã hủy, Hết hạn, Đã rời |

Số tiền quá hạn, số ngày quá hạn: chữ lỗi `#B42318` trên trắng (6,57). Không bao giờ để màu là dấu hiệu duy nhất: nhãn luôn có chữ.

## 3. Chữ

- **Font:** Be Vietnam Pro (thiết kế cho tiếng Việt, dấu đặt đúng), các độ đậm 400, 500, 600, 700. Đóng gói cùng web qua gói `@fontsource/be-vietnam-pro`, không tải từ CDN. Font dự phòng: `system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif`.
- **Cỡ chữ:**

| Vai | Cỡ / dòng | Độ đậm |
|---|---|---|
| Tiêu đề trang | 22px / 1.3 | 700 |
| Số trên thẻ số liệu | 26px / 1.2 | 700, chữ số đều (`tabular-nums`) |
| Tiêu đề thẻ | 15px / 1.4 | 600 |
| Chữ thường, ô nhập, bảng | 14px / 1.5 | 400 |
| Chú thích, tiêu đề cột | 13px / 1.5 | 400–600 |
| Nhỏ nhất | 12px | chỉ cho nhãn số đếm |

Số tiền và số đếm trong bảng căn phải, dùng chữ số đều.

## 4. Khoảng cách, bo góc, bóng

- **Thang khoảng cách:** 4, 8, 12, 16, 20, 24, 32px. Khoảng giữa các thẻ 20px. Đệm trong thẻ 20px. Đệm vùng nội dung 24px (16px ở khổ dưới 768px).
- **Bo góc:** thẻ và hộp thoại 10px; nút, ô nhập 8px; nhãn 4px.
- **Bóng:** không dùng bóng cho thẻ, dùng viền `#E6E8EB`. Hộp thoại và menu thả xuống giữ bóng mặc định của Ant Design.
- **Chiều cao dòng menu:** 40px. Thanh trên: 56px.

## 5. Khung trang

- **Nhân viên:** thanh bên trái rộng 220px, nền trắng, viền phải `#E6E8EB`. Trên cùng là logo CampusStay (ô vuông cam nhấn bo 7px kèm chữ). Mục đang chọn: nền cam nhạt, chữ cam chữ đậm 600, vạch cam nhấn 3px ở mép trái. Thanh bên dính theo màn và tự cuộn khi menu dài hơn màn. Thanh trên nền trắng, viền dưới, bên phải là email (mở menu tài khoản) và nút "Đăng xuất". Thanh giờ demo nằm trên thanh trên, kiểu "thông tin" (chữ xanh trên nền xanh nhạt).
- **Sinh viên:** thanh trên ngang, nền trắng, viền dưới; logo, menu ngang, nút "Đăng xuất". Nội dung rộng tối đa 720px, ở giữa. Dưới 768px (lát 29) menu ngang nhường chỗ cho thanh điều hướng dưới cố định: 6 mục chia đều, mỗi mục cao 60px gồm biểu tượng 20px và nhãn 12px (ngoại lệ duy nhất ngoài nhãn số đếm, vì 6 nhãn phải vừa 375px; nhãn dài xuống hai dòng). Mục đang chọn: chữ cam chữ đậm 600, vạch cam nhấn 3px ở mép trên, `aria-current="page"`. Ở khổ này mọi nút và ô nhập cao tối thiểu 44px, chữ trong ô nhập 16px (nhỏ hơn thì iPhone tự phóng to trang khi chạm vào ô).
- Ở 375px, web nhân viên không phải thiết kế riêng, nhưng không được vỡ khung hay cuộn ngang cả trang (đặc tả giai đoạn 2, mục 5.3).

## 6. Thành phần dùng chung (`frontend/src/components/ui/`)

| Thành phần | Dùng khi |
|---|---|
| `PageHeader` | đầu mọi trang: tiêu đề `h1` và nút hay bộ lọc bên phải |
| `StatCard` | thẻ một con số (lấp đầy, công nợ…), tự lo ba trạng thái |
| `StatusTag` | nhãn trạng thái, chọn `tone`: `success`, `warning`, `error`, `info`, `neutral` |
| `QueryState` | bọc phần nội dung lấy từ API: đang tải, trống, lỗi |
| `DataTable` | mọi bảng (lát 28): từ 768px bảng vừa khung, chữ dài cắt bằng "…" và hiện đủ khi rê chuột; dưới 768px bảng cuộn trong khung của nó, không làm trang cuộn ngang. Cột ít quan trọng chuyển vào trang chi tiết hoặc gộp cột |

## 7. Ba trạng thái

- **Đang tải:** khung xám đúng hình nội dung sắp hiện (`Skeleton`). Không để trống trơn, không dùng vòng xoay cho cả trang.
- **Trống:** một câu nói vì sao trống và việc nên làm tiếp nếu có. Ví dụ: "Chưa có sinh viên nào nợ ở kỳ này."
- **Lỗi:** khung lỗi (chữ lỗi trên nền lỗi), câu "Không tải được …" nói rõ phần nào, và nút "Thử lại". **Không bao giờ** hiện `0`, `0 ₫`, "chưa có" hay "chưa kiểm tra" thay cho lỗi.

## 8. Bàn phím và truy cập

- Viền khi chọn bằng bàn phím: 2px cam chữ `#B04709` (5,6:1; cam nhấn `#F37021` chỉ 2,94:1, không đủ 3:1), cách 2px. Không tắt viền này. Ant Design vẽ viền này bằng `colorPrimaryBorder`, nên theme đặt token đó bằng `#B04709`.
- Mọi nút có chữ hoặc `aria-label`. Thanh bên là `nav` có nhãn "Menu chính".
- Hiệu ứng chuyển động tắt khi người dùng đặt `prefers-reduced-motion`.

## 9. Cho app Flutter (lát 30)

Dùng đúng các giá trị trên trong `ThemeData`: `colorScheme.primary` = `#B04709`, `onPrimary` = trắng; màu nhấn `#F37021` cho thanh tiến độ và điểm nhấn; `surface` trắng, nền `#FAFAFA`; `error` = `#B42318`; font Be Vietnam Pro đóng gói trong `assets/fonts`; bo góc thẻ 10, nút 8; vùng chạm tối thiểu 44×44. Các giá trị này nằm ở `mobile/lib/theme.dart`.

App dùng đệm 16px và khoảng giữa thẻ 12px, như web ở khổ hẹp. Nhãn thanh dưới 12px. Biểu tượng app là hình tòa nhà của BA, không có chữ.
