# Lát 20a: công cụ sinh hồ sơ và Report 3 (SRS)

| | |
|---|---|
| Ngày | 15/12/2026 |
| Trạng thái | BA duyệt 15/12/2026 |
| Thiết kế | [Lát 20: bộ hồ sơ SEP490](2026-12-15-lat-20-ho-so-sep490-design.md), BA duyệt 15/12. Đặc tả này chỉ ghi phần riêng của 20a |

## 1. Làm gì

1. **Lưu yêu cầu của trang môn học** vào `docs/ho-so/huong-dan-mon-hoc.md`, theo thiết kế mục 5.0. Bỏ phần nghiên cứu.
   - Đây là việc đầu tiên.
   - Mọi phần sau của lát chỉ đọc file này, không mở lại trang.
2. **Chép mẫu v2** vào `docs/ho-so/mau/`:
   - 7 file report `_v2.docx`;
   - 2 file `_v2.xlsx`;
   - file `SEP490_Presentation_Template.pptx`.

   Không chép phiếu, Sample, Guideline. Thêm `docs/SEP490_template/` vào `.gitignore`.
3. **Công cụ sinh file**, theo thiết kế mục 5.1–5.3. Chạy cho mọi report, không chỉ R3:
   - **Pandoc và PlantUML ghim phiên bản.** Cách cài ghi trong `docs/ho-so/build/README.md`. Nếu cần tải công cụ thì tải từ trang phát hành chính thức và ghi checksum.
   - **Đánh dấu `[[TEAM: …]]` và `[[PENDING lát N]]`:**
     - cả hai hiện nền vàng trong Word;
     - script đếm và in riêng từng loại;
     - có `[[TEAM]]` mà không có dòng trong `CAN-NHOM-DIEN.md` thì build lỗi.
   - **Ghép R7:** viết sẵn hàm ghép, chạy được khi mới có R3. Các report chưa viết thì bỏ qua và in cảnh báo.
   - **Sinh lại giống hệt:** build hai lần liên tiếp thì `git status` không đổi.
   - **Một test nhỏ cho script**, ít nhất các trường hợp:
     - `[[TEAM]]` không có trong danh sách thì build lỗi;
     - build hai lần cho ra file giống nhau.
4. **`docs/diagrams/README.md`:** ký pháp, quy tắc và checklist của từng loại sơ đồ, chép từ file ở bước 1. Thêm cách render.
5. **Report 3 đầy đủ 9 mục** theo mẫu v2 và checklist R3 trong `huong-dan-mon-hoc.md`. Viết bằng tiếng Anh.
   - **Mục 1:**
     - Phạm vi dẫn tới Report 1 mục 5.
     - Bảng thuật ngữ chỉ gồm thuật ngữ nghiệp vụ, kèm từ tiếng Việt trên màn hình khi khác nghĩa.
     - Context diagram do lát 20d vẽ. Ở đây ghi `[[PENDING lát 20d]]`.
   - **Mục 2: actor lấy từ code**, gồm:
     - vai trò trong `Role` và phân quyền thật;
     - hệ thống ngoài: email, thông báo đẩy, cổng thanh toán, dịch vụ AI;
     - tác nhân thời gian: `JobScheduler`.
   - **Mục 3:**
     - 85 BR của `quy-tac.md`, dịch sang tiếng Anh, giữ mã;
     - quy tắc "Đã bỏ" ghi Withdrawn;
     - quy tắc chỉ là yêu cầu giao diện thì đưa sang mục 5, giữ mã và ghi Moved to UI.
   - **Mục 4.1:** chốt danh sách WF lõi (đề xuất ở thiết kế mục 5.4). Mỗi WF một activity diagram có swimlane, mã BR ở mọi điểm rẽ.
   - **Mục 4.2:**
     - use case diagram;
     - đặc tả đầy đủ cho các UC thuộc WF lõi;
     - phải có ít nhất 20 UC mức trung bình, vì đây là điều kiện của syllabus;
     - không tách UC theo CRUD.
   - **Mục 4.3:**
     - FR có mã, UC, BR;
     - FR mức Must có tiêu chí Given/When/Then;
     - ma trận phân quyền khớp code.
   - **Mục 4.4:**
     - state machine cho mọi thực thể chính có cột trạng thái;
     - tên trạng thái trùng enum trong code;
     - bảng chuyển trạng thái có guard là mã BR;
     - bảng các chuyển bị cấm.
   - **Mục 4.5:** các tác vụ chạy nền (`jobs/`), ghi trigger của từng tác vụ.
   - **Mục 4.6:** `[[PENDING lát 32]]`.
   - **Mục 5:**
     - mã UI-xx cho màn hình web nhân viên, web sinh viên và app;
     - screen flow cho từng nhóm;
     - mỗi UI gắn ít nhất một FR;
     - ảnh chụp trên máy dev với dữ liệu demo, theo thiết kế mục 5.6.
   - **Mục 6:** mỗi dòng ứng với một mũi tên của Context diagram (lát 20d vẽ theo bảng này).
   - **Mục 7:**
     - 4–8 NFR, mỗi NFR có chỉ số, ngưỡng, điều kiện đo và cách đo;
     - ngưỡng lấy từ thứ đã đo hoặc đã cam kết (k6, kiểm thử bảo mật, nhật ký kiểm toán), không đặt ngưỡng chưa từng đo.
   - **Mục 8:** ràng buộc có nguồn: quy chế FPT, phiếu, app 1.2.1 chỉ được thêm trường API.
   - **Mục 9:** ma trận BR → UC → FR, có giải thích ô trống.
6. **`CAN-NHOM-DIEN.md`** bằng tiếng Việt. Gồm các dòng biết trước ở thiết kế mục 7, cộng những chỗ R3 cần nhóm điền.

## 2. Ràng buộc

- Mọi BR, enum, phân quyền, tên màn hình phải đối chiếu với code. Thấy code làm khác `quy-tac.md`:
  - ghi vào `docs/nghiep-vu/xep-loai-ton-dong.md`;
  - báo trong PR;
  - không sửa code.
- Không sửa code sản phẩm.
- Không bịa số liệu. Con số nào cũng có lệnh đếm, ghi ở ghi chú nguồn trong Markdown.
- Commit bằng tài khoản `tisou47`. PR vào `main`, không tự merge.

## 3. Xong khi

- `npm run build` sinh ra `docs/ho-so/xuat/` có R3 (.docx) và R7 (.docx, mới có chương III).
- Build không lỗi, test của script đạt.
- PR có:
  - ảnh chụp trang bìa, Record of Changes và vài trang R3 đặt cạnh mẫu;
  - bảng checklist chung và checklist R3, mỗi dòng ghi Đạt hoặc lý do;
  - số đếm: BR, UC, FR, UI, NFR, số chỗ `[[TEAM]]`, số chỗ `[[PENDING]]`;
  - danh sách chỗ code làm khác quy tắc, nếu có.
