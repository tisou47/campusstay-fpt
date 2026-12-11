# Lát 15 — Nhật ký kiểm toán chống sửa: Đặc tả

- Ngày: 2026-12-12
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 5, 6.3 (băm ảnh), 6.8, 8, 10 (lát 15), 11
- Lát trước: lát 13 tạo bảng `audit_log` và `AuditService.record` (chưa có băm); lát 14 thêm các điểm ghi về bồi thường, khiếu nại, quá hạn, hoàn cọc.
- Trạng thái: BA đã duyệt (2026-12-12), chọn A cho cả 3 câu hỏi ở mục 8

## 1. Mục đích

Khi có tranh chấp về tiền hoặc tài sản, nhật ký phải trả lời được "ai làm gì, lúc nào, vì sao", và chứng minh được là nội dung chưa bị sửa sau đó.

**Xong khi:**
- `UPDATE`, `DELETE`, `TRUNCATE` trên `audit_log` bị database từ chối.
- Test vượt trigger (tắt trigger bằng quyền quản trị) rồi làm từng việc sau, và nút kiểm tra chỉ ra đúng dòng hỏng:
  - sửa một dòng
  - xóa một dòng ở giữa
  - chèn một dòng giả
  - xóa các dòng cuối đã từng được kiểm tra
- Sửa một file ảnh trên đĩa thì bị phát hiện, kể cả khi sửa luôn mã băm trong `uploaded_files`.
- Nhiều giao dịch ghi nhật ký cùng lúc: chuỗi không rẽ nhánh, không có khóa chết (deadlock).
- Có tác vụ kiểm tra mỗi ngày, màn "Nhật ký kiểm toán" và nút "Kiểm tra toàn vẹn" trên web.
- Dữ liệu nhật ký đang có trên VPS vẫn giữ nguyên và được đưa vào chuỗi.
- Các luồng của lát 13, 14 và `DemoScriptIT` vẫn chạy.

## 2. Phạm vi

**Có:** mục 3–6.

**Không:**
- Gửi mã băm ra ngoài hệ thống: hướng phát triển (thiết kế §6.8).
- Ghi lại mọi thao tác hoặc mọi lần đọc dữ liệu. Chỉ ghi các hành động ở mục 4.
- Xóa hoặc lưu trữ nhật ký cũ.
- Xuất nhật ký ra file.

## 3. Chuỗi băm

### 3.1 Cột mới (migration V16)
- Thêm `prev_hash CHAR(64) NOT NULL` và `hash CHAR(64) NOT NULL UNIQUE` vào `audit_log`.
- Dòng đầu tiên có `prev_hash` là 64 số 0.
- `hash` = SHA-256 của nội dung chuẩn hóa nối với `prev_hash`.
- Nội dung chuẩn hóa gồm mọi cột nghiệp vụ: id, thời điểm, người làm, vai trò, hành động, loại và mã đối tượng, trạng thái trước, trạng thái sau, lý do.

### 3.2 Tính băm ở một chỗ
- Một hàm SQL tính băm, dùng chung cho ghi, kiểm tra và đưa dữ liệu cũ vào chuỗi. Không viết thêm bản thứ hai bằng Java, để hai bản không bao giờ lệch nhau **[Senior]**.
- Nội dung chuẩn hóa là chữ của một mảng `jsonb`. Thời điểm đổi ra số micro giây, vì chữ của `timestamptz` phụ thuộc múi giờ của phiên kết nối.
- Dùng `sha256()` có sẵn của PostgreSQL, không cần cài thêm extension.

### 3.3 Dữ liệu cũ
- V16 tính băm cho các dòng đang có theo thứ tự `id`, rồi mới đặt `NOT NULL` và tạo trigger.
- Ghi trung thực trong báo cáo: các dòng có trước V16 chỉ được bảo vệ kể từ lúc chạy V16.

### 3.4 Chặn sửa, xóa
- Trigger chặn `UPDATE`, `DELETE` theo dòng và `TRUNCATE` theo câu lệnh, báo lỗi tiếng Việt. Thiết kế chỉ nêu hai lệnh đầu; `TRUNCATE` không kích hoạt trigger theo dòng nên phải chặn riêng.
- `OperationsTestBase` đang `TRUNCATE audit_log` giữa các test, phải đổi sang tắt trigger trong lúc dọn. Việc này chỉ nằm trong code test.

### 3.5 Ghi tuần tự mà không gây khóa chết
Thiết kế yêu cầu ghi tuần tự bằng `pg_advisory_xact_lock`. Nếu lấy khóa ngay khi gọi `record(...)` như hiện nay thì có khóa chết:
- Giao dịch A ghi nhật ký (giữ khóa nhật ký), rồi chờ khóa của đơn X.
- Giao dịch B đang giữ đơn X, rồi chờ khóa nhật ký.

Nhiều luồng hiện tại ghi nhật ký giữa chừng rồi mới khóa thêm bảng khác, ví dụ quyết định khiếu nại ghi `DISPUTE_DECISION` xong mới quyết toán.

Cách làm **[Senior]**:
- `record(...)` chỉ chụp lại nội dung (người làm, vai trò, trạng thái) vào bộ nhớ của giao dịch.
- Ngay trước khi commit (`beforeCommit`), hệ thống lấy khóa nhật ký **một lần, sau mọi khóa khác**, rồi ghi các dòng theo đúng thứ tự đã gọi.
- Ghi nhật ký lỗi thì cả giao dịch nghiệp vụ bị hủy. Giao dịch bị hủy thì không có dòng nhật ký nào. Giữ đúng cam kết của lát 13.
- Đọc `hash` cuối bằng câu lệnh riêng **sau khi** đã có khóa, để thấy dòng mà giao dịch trước vừa commit.
- `occurred_at` vẫn là giờ thật của database, lấy lúc ghi (ngay trước commit).
- Chữ ký `record(...)` không đổi, nên các điểm gọi hiện có không phải sửa.

## 4. Hành động được ghi

### 4.1 Đã có từ lát 13–14
Xem và đổi mã cửa, nộp và tự chốt biên bản, xác nhận kiểm tra, lập khoản bồi thường, sửa cách chia, khiếu nại, quyết định khiếu nại, đánh dấu quá hạn, tự trả phòng, trả phòng hộ, quyết toán, đánh dấu đã hoàn, sửa số tài khoản, sửa cấu hình.

### 4.2 Hai chỗ còn thiếu so với thiết kế, lát này bổ sung
- **Mã băm ảnh.** Thiết kế §6.3 nói mã băm ảnh được nhật ký phủ. Hiện `INSPECTION_SUBMIT` chỉ ghi số lượng ảnh, ảnh do nhân viên tải lên không có mã băm, và không có chỗ nào so lại file trên đĩa.
  - Server tính SHA-256 cho **mọi** ảnh lúc tải lên, gồm cả ảnh của nhân viên.
  - Ghi một dòng `PHOTO_STORE` (đối tượng là ảnh, kèm mã băm) tại một điểm duy nhất là `FileStorage.store`.
- **Hoàn tiền thừa của giao dịch.** "Cần hoàn" có hai nguồn: bảng `refunds` và giao dịch chuyển khoản thừa. Chỉ nguồn đầu đang được ghi. Thêm `TRANSACTION_REFUND_MARKED` cho nguồn thứ hai.

### 4.3 Hành động bổ sung về tiền và biên bản
BA chọn A ở câu 8.1: ghi thêm ghép giao dịch tay, thêm/sửa/xóa mục danh mục tài sản, sửa giá phòng của kỳ, nhân viên nhận phòng tại quầy, đổi phòng.

## 5. Kiểm tra toàn vẹn

### 5.1 Kiểm tra những gì
1. **Nội dung:** băm tính lại của từng dòng khớp `hash` đã lưu.
2. **Mối nối:** `prev_hash` của mỗi dòng khớp `hash` của dòng liền trước.
3. **Phần đuôi:** dòng cuối của lần kiểm tra đạt gần nhất vẫn còn và `hash` không đổi. Chỉ dựa vào chuỗi thì không phát hiện được việc xóa các dòng cuối.
4. **Ảnh:** băm của file trên đĩa khớp mã băm trong dòng `PHOTO_STORE`. So với nhật ký, không so với `uploaded_files`, vì bảng đó sửa được.

`id` bị nhảy số không phải là lỗi (giao dịch bị hủy vẫn tiêu số).

### 5.2 Kết quả
- Bảng `audit_checks`: lúc kiểm tra, người bấm (trống nếu là tác vụ), số dòng, `id` và `hash` cuối, số ảnh đã kiểm tra, đạt hay không, dòng đầu tiên bị đứt, loại lỗi, danh sách ảnh hỏng hoặc mất.
- Ảnh tải lên trước V16 không có dòng `PHOTO_STORE`: báo riêng số lượng "ảnh cũ chưa được nhật ký phủ", không tính là lỗi.

### 5.3 Khi nào chạy
- **Tác vụ ngày** `AUDIT_CHECK` qua `JobRunner`, chạy ở lượt đầu của mỗi ngày nghiệp vụ. Phát hiện lỗi thì tác vụ vẫn hoàn thành bình thường, lưu kết quả "không đạt" và ghi log mức lỗi.
- **Nút trên web** chạy ngay và trả kết quả.

### 5.4 Giới hạn (ghi trong báo cáo)
- Người có quyền quản trị database có thể tắt trigger, sửa rồi tính lại cả chuỗi.
- Các dòng cuối bị xóa trước khi kịp có lần kiểm tra nào thì không phát hiện được. Khoảng hở tối đa là một ngày.

## 6. API và web

### 6.1 API

| API | Vai trò |
|---|---|
| `GET /api/v1/admin/audit-log` (phân trang; lọc theo hành động, loại và mã đối tượng, người làm, khoảng ngày) | `DORM_MANAGER`, `SUPER_ADMIN` |
| `GET /api/v1/admin/audit-log/check` (kết quả gần nhất) | như trên |
| `POST /api/v1/admin/audit-log/check` (kiểm tra ngay) | như trên |

Không có API sửa hoặc xóa. `DORM_STAFF`, `ACCOUNTANT` và sinh viên nhận 403.

### 6.2 Màn "Nhật ký kiểm toán"
- Mục mới trong menu, chỉ hiện với hai vai trò trên.
- Bảng: thời điểm (giờ thật), người làm (email nhân viên hoặc MSSV, "Hệ thống" nếu là tác vụ), vai trò, hành động bằng tiếng Việt, đối tượng, lý do. Mở rộng dòng để xem trạng thái trước và sau.
- Có ghi chú "Giờ thật, không theo đồng hồ demo", vì cạnh đó là thanh giờ demo.
- Dải kết quả phía trên: lần kiểm tra gần nhất, số dòng, số ảnh, đạt hay không. Không đạt thì nêu dòng đầu tiên bị đứt và có link tới dòng đó.
- Test bắt buộc mọi mã hành động có nhãn tiếng Việt, như màn Cấu hình đã làm.

### 6.3 Tổng quan
Lần kiểm tra gần nhất không đạt thì "Việc hôm nay" có thêm mục "Nhật ký kiểm toán bị sửa", chỉ hiện với `DORM_MANAGER` và `SUPER_ADMIN`.

## 7. Kiểm thử

- **Chống sửa:** ba lệnh bị chặn; bốn kiểu sửa ở mục 1 đều bị phát hiện, đúng dòng và đúng loại lỗi.
- **Ảnh:** sửa byte của file, xóa file, sửa file kèm sửa `uploaded_files.sha256`.
- **Chạy song song:** 20 giao dịch ghi cùng lúc cho một chuỗi thẳng. Thêm một test dựng đúng kịch bản khóa chết ở 3.5: đỏ với cách lấy khóa ngay, xanh với cách lấy khóa trước commit.
- **Hủy giao dịch:** không để lại dòng nào và chuỗi vẫn đúng.
- **Dữ liệu cũ:** nâng từ V15 có sẵn nhật ký lên V16 thì kiểm tra đạt.
- **Múi giờ:** kiểm tra trong phiên kết nối có múi giờ khác vẫn đạt.
- **Quyền:** đủ năm vai trò.
- **Tốc độ:** chuỗi 50.000 dòng kiểm tra dưới 5 giây trên máy phát triển.
- **Không lộ dữ liệu:** nhật ký không chứa mã cửa và số tài khoản đầy đủ (giữ test của lát 13, 14).

**Trước khi deploy:** sao lưu như thường lệ. Sau deploy bấm "Kiểm tra toàn vẹn" một lần để có mốc đầu tiên. `TRIEN-KHAI.md` thêm: sau khi phục hồi từ bản sao lưu cũng bấm kiểm tra.

## 8. Câu hỏi cho BA

**8.1 Có ghi thêm các hành động ngoài danh sách thiết kế không?**
- **A (đề xuất):** có, thêm 5 hành động ảnh hưởng trực tiếp tới tiền hoặc bằng chứng:
  - kế toán ghép tay giao dịch vào hóa đơn
  - thêm, sửa, xóa mục trong danh mục tài sản (giá bồi thường)
  - sửa giá phòng của kỳ
  - nhân viên lập biên bản nhận phòng tại quầy
  - đổi phòng
- B: không, chỉ ghi đúng danh sách thiết kế và hai chỗ thiếu ở 4.2. Nhanh hơn, nhưng ai đó sửa giá bồi thường thì nhật ký không cho biết.

**8.2 Khi phát hiện nhật ký bị sửa, hệ thống làm gì?**
- **A (đề xuất):** chỉ cảnh báo trên Tổng quan và màn nhật ký, mọi nghiệp vụ vẫn chạy. Con người điều tra.
- B: cảnh báo và khóa quyết toán cọc cho tới khi `SUPER_ADMIN` xác nhận. Chặt hơn, nhưng một file ảnh hỏng cũng làm dừng việc trả cọc của mọi sinh viên.

**8.3 Có đưa cảnh "sửa lén nhật ký" vào kịch bản bảo vệ không?**
- **A (đề xuất):** có. Kèm hai câu lệnh SQL chạy trên VPS demo: một câu tắt trigger và sửa lén một dòng, một câu trả lại đúng giá trị cũ. Hội đồng thấy nút kiểm tra báo đỏ đúng dòng đó, rồi xanh lại sau khi khôi phục.
- B: không, chỉ chứng minh bằng test tự động.

## 9. Quyết định senior (BA kiểm tra)
- Ghi nhật ký ngay trước commit, không ghi ngay lúc gọi, để tránh khóa chết (3.5).
- Băm tính bằng một hàm SQL duy nhất.
- Chặn thêm `TRUNCATE`.
- Dữ liệu cũ được đưa vào chuỗi, không bỏ đi.
- Có bảng `audit_checks` để phát hiện xóa phần đuôi.
- Kiểm tra cả file ảnh, vì thiết kế §2 coi "ảnh bị sửa mà không phát hiện được" là thất bại.
- Tác vụ chạy theo ngày nghiệp vụ như các tác vụ khác, nên tua đồng hồ demo cũng chạy kiểm tra. Thời điểm ghi trong kết quả vẫn là giờ thật.
- Việc xem nhật ký không tự ghi vào nhật ký.
- Làm trong một PR.
