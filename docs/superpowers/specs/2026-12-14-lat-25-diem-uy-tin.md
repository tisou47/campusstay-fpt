# Lát 25: điểm uy tín

**Trạng thái:** BA duyệt 14/12/2026, chọn mặc định 100 và 50.

**Nguồn:** [đặc tả giai đoạn 1](2026-12-13-phien-ban-3-giai-doan-1-design.md) mục 4.5 (BA chọn A) và mục 6 (app 1.2.1 không đổi); [quy tắc](../../nghiep-vu/quy-tac.md) BR-UT-01 tới 05. Không có dòng tồn đọng nào gán lát 25.

## 1. Vì sao

Ở FPT, mỗi lần vi phạm nội quy KTX bị trừ điểm uy tín, và điểm này là một tiêu chí xét cho ở kỳ sau. CampusStay chưa có khái niệm này. Lát này thêm bản tối thiểu: ghi vi phạm, tính điểm, chặn đăng ký khi điểm quá thấp.

## 2. Xong khi

- Mỗi sinh viên có một điểm uy tín: `CREDIT_START` trừ tổng điểm của các vi phạm chưa bị hủy.
- Quản lý KTX ghi được vi phạm (ngày, nội dung, số điểm trừ) và hủy được vi phạm (bắt buộc ghi lý do). Mỗi lần ghi và hủy có một dòng nhật ký kiểm toán.
- Sinh viên xem điểm và danh sách vi phạm của mình trên web. App 1.2.1 không đổi; API mới đã sẵn cho app ở giai đoạn 2.
- Sinh viên có điểm dưới `CREDIT_MIN_TO_REGISTER` không tạo được đơn gia hạn hay đơn đăng ký mới, và được báo rõ lý do ngay trên màn đăng ký, trước khi bấm. Đơn đã tạo trước đó không bị ảnh hưởng.
- Bảng quy tắc BR-UT-01 tới 05 chuyển sang "Đang chạy".

## 3. Ngoài phạm vi (BA chọn A, mục 4.5)

- Bảng điểm trừ chuẩn theo loại lỗi. Quản lý tự nhập số điểm mỗi lần.
- Cộng điểm, hay tự khôi phục điểm theo năm học.
- Sinh viên khiếu nại vi phạm.
- Màn hình trên app Android (giai đoạn 2).

## 4. Quy tắc

### 4.1 Điểm

- Điểm = `CREDIT_START` − tổng điểm trừ của các vi phạm **chưa hủy**. Điểm được tính mỗi lần cần, không lưu thành cột riêng, nên luôn khớp danh sách vi phạm.
- Đổi `CREDIT_START` thì điểm của mọi sinh viên đổi theo ngay.
- Điểm có thể xuống dưới 0 và được hiển thị đúng số đó.

### 4.2 Vi phạm

| Trường | Ràng buộc |
|---|---|
| Ngày vi phạm | Bắt buộc, không sau ngày hôm nay (theo đồng hồ nghiệp vụ) |
| Nội dung | Bắt buộc, 10–500 ký tự |
| Số điểm trừ | Số nguyên, 1–100 |

- **Ghi:** người có vai trò Quản lý KTX (`DORM_MANAGER`), trên trang chi tiết sinh viên.
- **Hủy:** cũng Quản lý KTX, bắt buộc ghi lý do (10–500 ký tự). Vi phạm đã hủy vẫn hiện trong danh sách, có ghi đã hủy, ai hủy, lúc nào, vì sao. Không sửa được vi phạm: muốn sửa thì hủy rồi ghi lại.
- **Xem:** nhân viên KTX, quản lý KTX và kế toán thấy điểm và danh sách trên trang chi tiết sinh viên. Sinh viên chỉ thấy của chính mình.
- Mỗi lần ghi và hủy đi qua `AuditService` (BR-UT-03).
- Ghi hay hủy vi phạm thì sinh viên nhận một thông báo trong app (cơ chế `notifications.inApp` đang có), ghi số điểm trừ và điểm còn lại.

### 4.3 Chặn đăng ký

- `RegistrationService.create` từ chối đơn mới và đơn gia hạn khi điểm < `CREDIT_MIN_TO_REGISTER`, mã lỗi `CREDIT_TOO_LOW`, câu báo nêu điểm hiện tại và mức tối thiểu. Ví dụ: "Điểm uy tín của bạn là 40, dưới mức tối thiểu 50 để đăng ký ở KTX".
- Màn đăng ký của sinh viên (`RegistrationView`) báo trước điều này, để sinh viên không phải bấm rồi mới biết. Thêm trường mới vào `RegistrationView`, không đổi trường cũ (app 1.2.1 đang đọc).
- Đơn đã tạo trước khi bị trừ điểm vẫn đi tiếp bình thường (thanh toán, xếp phòng, chuyển kỳ).
- Sinh viên đang ở mà không gia hạn được thì ở tới hết kỳ như mọi người không gia hạn.

### 4.4 Cấu hình mới (nhóm Đăng ký, màn Cấu hình)

| Khóa | Mặc định (BA chốt) | Khoảng |
|---|---|---|
| `CREDIT_START` | 100 | 1–1000 |
| `CREDIT_MIN_TO_REGISTER` | 50 | 0–1000 |

Đặt `CREDIT_MIN_TO_REGISTER` = 0 thì gần như không chặn ai (trừ khi điểm âm).

## 5. Màn hình (tối giản theo Ant Design hiện có; giai đoạn 2 thiết kế lại)

- **Trang chi tiết sinh viên (nhân viên):** thêm khung "Điểm uy tín": điểm hiện tại, bảng vi phạm (ngày, nội dung, điểm trừ, người ghi, trạng thái). Quản lý thấy nút "Ghi vi phạm" và nút "Hủy" trên từng dòng.
- **Web sinh viên:** trang chủ sinh viên thêm điểm uy tín và danh sách vi phạm. Màn đăng ký hiện câu báo ở mục 4.3 khi điểm thấp.

## 6. Dữ liệu

- Bảng mới `credit_violations`: sinh viên, ngày vi phạm, nội dung, điểm trừ, người ghi, lúc ghi, và các cột hủy (người hủy, lúc hủy, lý do). Migration V22.
- Không có dữ liệu cũ phải chuyển đổi: mọi sinh viên bắt đầu ở `CREDIT_START`.

## 7. Demo

Dữ liệu mẫu có một sinh viên đã có vi phạm, điểm dưới mức tối thiểu. Kịch bản thêm một bước ngắn (khoảng 1 phút): quản lý ghi một vi phạm cho một sinh viên khác trên trang chi tiết sinh viên, rồi đăng nhập sinh viên có điểm thấp để thấy màn đăng ký báo không được đăng ký. Kế hoạch chọn sinh viên và thời điểm sao cho không làm đổi số ở các bước demo khác.

## 8. Quyết định senior (BA kiểm tra)

1. **Điểm tính khi cần, không lưu thành cột.** Không bao giờ lệch với danh sách vi phạm. Hệ quả: đổi `CREDIT_START` là đổi điểm của mọi người ngay.
2. **Chỉ Quản lý KTX ghi và hủy vi phạm.** Nhân viên KTX và kế toán chỉ xem. Quản trị hệ thống không tự có quyền này, như các việc nghiệp vụ khác.
3. **Không sửa vi phạm, chỉ hủy rồi ghi lại.** Nhật ký kiểm toán giữ đủ lịch sử, đơn giản hơn lưu các bản sửa.
4. **Sinh viên nhận thông báo trong app** khi bị ghi hoặc được hủy vi phạm. Không gửi email.
5. **Điểm được phép âm**, để số điểm trừ quản lý nhập luôn được ghi đủ.
6. **Thêm một bước demo ngắn** để hội đồng thấy tính năng.

## 9. Câu hỏi cho BA

1. **Mặc định của hai cấu hình?** Đề xuất `CREDIT_START` = 100 và `CREDIT_MIN_TO_REGISTER` = 50, tức bị trừ quá nửa điểm thì không được đăng ký kỳ sau. Mình chưa tìm được số chính thức của FPT trong cẩm nang; quản lý đổi được trên màn Cấu hình.
