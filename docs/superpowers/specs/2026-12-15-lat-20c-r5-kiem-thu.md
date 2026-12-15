# Lát 20c: Report 5 (Test Documentation) và hai workbook

| | |
|---|---|
| Ngày | 15/12/2026 |
| Trạng thái | BA duyệt 15/12/2026 |
| Thiết kế | [Lát 20: bộ hồ sơ SEP490](2026-12-15-lat-20-ho-so-sep490-design.md) mục 6.1. Nền: lát 20a (công cụ, R3), PR #52 (định dạng), lát 20d (R1, R2, R6, PR #53) |
| Chạy song song | Lát 20b (R4) đang chạy. Lát 20c không sửa file nguồn của 20b. File sinh ra chung (`xuat/SEP490_Report7_Final_Project_Report.docx`, `docs/diagrams/.render-hash.json`): PR merge sau cập nhật từ `main`, chạy lại build, commit bản mới, không sửa tay |

## 1. Làm gì

### Công cụ

Mở rộng `docs/ho-so/build`: `npm run build` sinh thêm hai workbook vào `docs/ho-so/xuat/`, từ mẫu `mau/SEP490_Report5_Test_Cases_v2.xlsx` và `mau/SEP490_Report5_Unit_Test_v2.xlsx`.

- Dữ liệu nằm trong `docs/ho-so/du-lieu/`, dạng CSV hoặc JSON, xem được khác biệt qua PR.
- Giữ sheet, cột, style và công thức của mẫu. Sheet Guideline và Example giữ nguyên.
- Sinh lại giống từng byte, như file Word.
- Có test cho phần sinh workbook.

### Workbook Test Cases

- **Commitment:**
  - mục cam kết tính theo công thức của trang môn học: tính năng bắt buộc × 7 + workflow + chuyển trạng thái + NFR;
  - tính năng bắt buộc (F-xx): mỗi use case của R3 có FR mức Must;
  - WF-01..04 lấy từ R3;
  - TR-xx: mỗi dòng ở các bảng transitions của R3 mục 4.4, kể cả chuyển bị cấm;
  - NFR lấy từ R3 mục 7, chỉ các NFR có kết quả.
- **Test Cases:**
  - test tự động đang có (backend, web, app) được gắn TC ID, Covers, Type, level, kỹ thuật ISTQB;
  - cột vị trí ghi `đường/dẫn/File#tênTest`;
  - mã TC ghi cạnh tên test trong code bằng một dòng chú thích. Chỉ sửa file test, không sửa code sản phẩm;
  - mục cam kết còn thiếu thì viết thêm test tự động nếu ngắn. Không ngắn thì viết test system thủ công.
- **Test thủ công:**
  - chạy trên máy dev, dữ liệu demo (`demo-reset`), qua trình duyệt;
  - ghi kết quả theo vòng, có ngày.
- **Demo Scenarios:** mỗi WF có 1 kịch bản chính và 1 kịch bản ngoại lệ, lấy từ `docs/demo/kich-ban-demo.md`; minh chứng là `docs/demo/chay-thu-lat-31.md` và ảnh chụp.
- **Test Runs, Test Statistics:**
  - một lần chạy toàn bộ trên một commit cố định của `main`: backend `./mvnw verify`, web `npm test`, app `flutter test`;
  - ghi ngày, commit, lệnh, tổng, đạt, không đạt.

### Workbook Unit Test

- Mỗi sheet là một hàm hiện thực BR, chuyển trạng thái hoặc thuật toán, chỉ cho các tính năng bắt buộc.
- Mỗi sheet có case normal, boundary, abnormal, lấy từ test tự động đang có.

### R5 `r5-test-documentation.md`

Viết đủ 7 mục theo checklist R5 trong `huong-dan-mon-hoc.md`.

- **Mục 3:** bảng ngưỡng Hội đồng 1.1 lấy số từ workbook.
- **Mục 4 Defect:** lấy từ `docs/nghiep-vu/xep-loai-ton-dong.md` và các lỗi đã sửa trong lịch sử PR, có mức nghiêm trọng.
- **Mục 5 NFR:** kết quả từ `docs/k6`, `docs/bao-mat/KET-QUA-KIEM-THU.md` và test. NFR-07, NFR-08 chờ lát 33 thì để trong ghi chú.
- **Mục 6 Validation:** đối chiếu các kịch bản demo với OBJ-xx của R1.
- **Mục 7:** ma trận truy vết có cột TC và kết quả.

## 2. Quyết định cần BA duyệt

1. **CI không chạy được** (lỗi thanh toán GitHub): Test Runs ghi lần chạy trên máy dev, cột link CI ghi lý do. Khi CI chạy lại được, lát 20e thay bằng lần chạy CI ghim ID, đúng thiết kế mục 6.1.
2. **Không có người dùng thật** cho UAT (R5 mục 6, T05): ghi kết quả kịch bản demo do nhóm chạy và nêu hạn chế. Không ghi người tham gia.
3. **Người chạy test thủ công** là agent AI qua trình duyệt, nên ghi đúng như vậy. Cột Owner ghi Lê Thành Minh Trung, theo quy tắc ô tên người.
4. **Mã TC trong code:** thêm chú thích vào các file test, như thiết kế mục 6.1. Có thể đụng nhiều file test, nhưng không đổi logic.

## 3. Ràng buộc

- **Định dạng và chỗ đánh dấu (BA 15/12):** như đặc tả 20b, 20d mục 2.
  - Word và Excel không còn `[[`.
  - Phần chờ lát sau để trong ghi chú.
  - Ô tên người ghi "Lê Thành Minh Trung".
  - Thứ không suy ra được thì bỏ, không bịa.
- Không bịa kết quả: mọi số đạt/không đạt lấy từ lần chạy thật, kèm lệnh.
- Không sửa code sản phẩm. Thấy lỗi thì ghi vào bảng tồn đọng và mục 4.
- Database chạy test dùng cổng trống (không 5432; 5433 đang bị chiếm), không động `campusstay_fpt`, dọn container sau khi chạy.
- Commit bằng `tisou47`. Mở PR vào `main`, không tự merge.

## 4. Xong khi

- `npm run build` sinh R5, hai workbook và R7 (có chương VI).
- Test công cụ đạt. Build hai lần không đổi file nào.
- Không còn `[[` trong file sinh ra.
- Đã mở hai workbook bằng Excel và xem bằng mắt.
- PR có:
  - bảng checklist R5 ghi Đạt hoặc lý do;
  - bảng ngưỡng Hội đồng 1.1 với số thật;
  - ảnh sheet Commitment và Test Statistics.
