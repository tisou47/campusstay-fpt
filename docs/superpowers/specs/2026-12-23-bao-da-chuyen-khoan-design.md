# Sinh viên báo đã chuyển khoản — thiết kế

Ngày: 23/12/2026. Module 8 trong kế hoạch ráp hai bản. Bản nháp chỉ là nguồn tham khảo quy tắc.

## 1. Vấn đề

Tiền vào qua webhook SePay và tự khớp theo mã hóa đơn. Khi sinh viên ghi sai nội dung hoặc SePay không báo, tiền đã rời tài khoản sinh viên mà hóa đơn vẫn "chưa thanh toán". Sinh viên không có chỗ báo, và đơn giữ chỗ vẫn hết hạn. Kế toán ghép tay được giao dịch chưa khớp, nhưng không biết ai đang chờ, và không ghi được giao dịch SePay không gửi tới.

## 2. Mục tiêu và ngoài phạm vi

Mục tiêu:

- Sinh viên báo đã chuyển cho một hóa đơn, thấy đang chờ, thấy kết quả.
- Suất phòng không mất trong lúc chờ kế toán xem.
- Kế toán có một danh sách việc, với giao dịch chưa khớp được gợi ý sẵn.
- Báo cáo của sinh viên không bao giờ tự làm hóa đơn thành "đã trả". Chỉ có giao dịch thật mới làm việc đó.

Ngoài phạm vi: xác nhận hàng loạt, tệp sao kê (module 13), ảnh biên lai, hủy đơn vì báo sai nhiều lần, cảnh báo nợ điện nước.

## 3. Các cách làm

| Cách | Nội dung | Được | Mất |
|---|---|---|---|
| **A (đề nghị)** | Báo cáo là một phiếu chờ. Đóng khi có giao dịch gắn vào hóa đơn: SePay tới muộn, kế toán ghép tay, hoặc kế toán ghi giao dịch thấy trên sao kê | Mọi đồng tiền đi qua một đường (`PaymentService.apply`); trả thiếu, thừa, muộn chạy đúng quy tắc cũ | Kế toán phải nhập mã giao dịch khi SePay không gửi |
| B (bản nháp) | Bấm "Xác nhận" là hóa đơn thành đã trả | Ít thao tác | Không có giao dịch để đối chiếu; SePay tới sau thì thành trả hai lần; phải viết lại quy tắc trả thiếu, thừa, muộn |
| C | Chỉ gửi thông báo cho kế toán | Rất ít mã | Đơn giữ chỗ vẫn hết hạn, sinh viên không biết kết quả |

## 4. Quy tắc

### 4.1 Sinh viên báo

- Áp dụng cho hóa đơn của chính mình, mọi loại, đang chưa trả hoặc trả một phần. Cả hóa đơn đăng ký vừa bị hủy vì hết hạn giữ chỗ và chưa nhận đồng nào, để người chuyển tiền sát giờ không bị bỏ quên.
- Nhập: số tiền đã chuyển, ngày chuyển (không sau hôm nay), mã giao dịch ngân hàng (không bắt buộc, tối đa 60 ký tự).
- Mỗi hóa đơn có một phiếu đang chờ. Bị từ chối thì báo lại được, tối đa 3 lần từ chối; sau đó mời tới văn phòng.

### 4.2 Giữ suất trong lúc chờ

- Lần báo đầu tiên của hóa đơn đăng ký còn trong hạn: hạn giữ chỗ thành thời điểm muộn hơn giữa hạn cũ và *lúc báo + `PAYMENT_REPORT_HOLD_HOURS`* (cấu hình mới, mặc định 24 giờ). Các lần sau không được thêm giờ.
- Bị từ chối: hạn trở về hạn cũ, nhưng còn ít nhất 2 giờ kể từ lúc từ chối. Không dài hơn hạn đang có.
- Đơn đã hết hạn thì báo không lấy lại suất. Khi tiền được ghi nhận, quy tắc trả muộn đang có quyết định (BR-TT-07).
- Vẫn dùng cột `hold_expires_at`, nên suất, nhóm, xếp phòng và tác vụ hết hạn không phải sửa.

### 4.3 Kế toán xử lý

- Danh sách phiếu chờ, cũ nhất trước. Mỗi phiếu kèm các giao dịch chưa khớp có cùng số tiền hoặc cùng mã, trong khoảng 3 ngày quanh ngày chuyển.
- **Ghép:** dùng API ghép tay đang có.
- **Ghi giao dịch:** khi thấy trên sao kê mà hệ thống không có. Bắt buộc mã giao dịch, số tiền, ngày nhận. Chỉ kế toán làm, có ghi nhật ký kiểm toán. Nguồn giao dịch là `MANUAL`.
- **Từ chối:** lý do 10–500 ký tự, sinh viên nhận thông báo.
- Bất kỳ giao dịch nào được gắn vào hóa đơn đều đóng phiếu thành "Đã nhận tiền", kể cả trả thiếu; thông báo trả thiếu đang có nói rõ số còn lại.
- Đơn hoặc hóa đơn bị hủy vì lý do khác: phiếu vẫn chờ, để tiền thật nếu có được hoàn.

### 4.4 Không ghi một khoản hai lần

- Ghi tay mã đã có, từ nguồn nào cũng vậy: từ chối, chỉ sang giao dịch đó.
- SePay gửi tới sau với `referenceCode` trùng mã đã ghi tay và cùng số tiền: giao dịch ghi tay nhận định danh SePay, không cộng tiền lần nữa. Khác số tiền: giữ ở "chưa khớp" kèm ghi chú để kế toán xem.

## 5. Dữ liệu (V35)

Bảng `payment_reports`: `id`, `invoice_id`, `student_id`, `amount`, `transferred_on`, `reference`, `status` (`WAITING`, `RECEIVED`, `REJECTED`), `previous_hold` (hạn cũ, chỉ có khi được thêm giờ), `reject_reason`, `decided_by`, `decided_at`, `created_at`. Chỉ mục duy nhất trên `invoice_id` khi `WAITING`. Thêm chỉ mục theo `lower(raw->>'referenceCode')` cho giao dịch SePay.

Khóa theo thứ tự đang có: đơn → hóa đơn → phiếu.

## 6. API

| API | Ai | Việc |
|---|---|---|
| `POST /me/invoices/{id}/payment-report` | sinh viên, chủ hóa đơn | báo |
| `GET /admin/payment-reports?status=` | mọi cán bộ xem được trang Thanh toán | danh sách kèm gợi ý |
| `POST /admin/payment-reports/{id}/record` | kế toán | ghi giao dịch thấy trên sao kê |
| `POST /admin/payment-reports/{id}/reject` | kế toán, quản lý | từ chối |

Hóa đơn trả về cho sinh viên có thêm `report` (phiếu mới nhất) và `canReport`. App 1.3.0 bỏ qua hai trường này.

## 7. Màn hình

- **Web và app sinh viên**, trong chi tiết hóa đơn, dưới mã QR: nút "Tôi đã chuyển khoản" mở form. Sau đó là "Đang chờ kế toán kiểm tra" kèm hạn giữ chỗ mới, hoặc lý do bị từ chối.
- **Web cán bộ**, trang Thanh toán: thẻ "Sinh viên báo đã chuyển", có Ghép, Ghi giao dịch, Từ chối. Việc hôm nay của kế toán và quản lý có số phiếu chờ.

## 8. Kiểm thử

- Báo cáo không đổi số đã trả. Giữ suất đúng một lần; từ chối trả lại hạn cũ hoặc 2 giờ.
- SePay tới trong lúc chờ, ghép tay, ghi tay: phiếu đóng, tiền chỉ cộng một lần, ở cả hai thứ tự SePay trước và ghi tay trước.
- Hai lần báo cùng lúc, báo cùng lúc với tác vụ hết hạn, từ chối cùng lúc với tiền tới.
- Hóa đơn của người khác trả 404; kế toán, quản lý, nhân viên đúng quyền.
- Trả thiếu, trả muộn hết suất.
- App 1.3.0 đọc được hóa đơn mới.

## 9. Rủi ro

- Người báo khống giữ được suất thêm tối đa một lần `PAYMENT_REPORT_HOLD_HOURS`. Chấp nhận, vì sinh viên thật mất tiền và mất suất là tệ hơn.
- Kế toán ghi khống một giao dịch: có mã giao dịch và nhật ký kiểm toán để đối chiếu với sao kê; module 13 sẽ tự đối chiếu.
