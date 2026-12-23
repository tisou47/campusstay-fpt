# Module dự báo kỳ tới — thiết kế

Ngày 23/12/2026. Nhánh `claude/du-bao-ky-toi`. Leader chọn làm module này **thay cho chatbot** (23/12/2026), theo cách "công thức tính số,
AI viết nhận xét". **Leader đã duyệt bản thiết kế này ngày 23/12/2026.** Quyết định thêm nằm ở kế hoạch cùng ngày.

## 1. Mục đích

Trước khi kỳ mới bắt đầu, quản lý KTX biết khoảng bao nhiêu sinh viên sẽ ở, loại phòng nào thiếu hay thừa chỗ và tiền phòng dự kiến,
kèm lý do và mức tin cậy của con số.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Dự báo cho kỳ gần nhất chưa bắt đầu: số người ở, tỉ lệ lấp đầy, tỉ lệ gia hạn, số người mới, tiền phòng, tỉ lệ trả chậm điện nước.
- Dùng được từ 1 kỳ cũ; nhiều kỳ hơn thì tốt hơn, và màn hình nói rõ đang dựa trên mấy kỳ.
- Tự chấm: đem công thức dự báo lại các kỳ đã qua rồi so với số thật.
- AI viết nhận xét ngắn từ bảng số. Không có AI thì phần số vẫn đủ.

**Ngoài phạm vi**: huấn luyện mô hình học máy; dự báo theo tòa (sinh viên đăng ký theo loại phòng, không chọn tòa); dự báo điện nước, bồi
thường, tổng nợ; tự đổi giá, chỉ tiêu hay mở phòng; nhập lịch sử bằng tệp; app sinh viên.

**Không được**
- Để AI tự nghĩ ra con số, hoặc trình bày dự báo như số chắc chắn.
- Gửi dữ liệu của từng sinh viên cho AI.
- Trộn số giả lập với số thật mà không ghi rõ.

## 3. Hiện trạng (đọc mã ngày 23/12)

| Có sẵn | Liên quan |
|---|---|
| `DashboardService.occupancy` đếm người **đang** giữ giường | Kỳ đã đóng, mọi người trả phòng thì về gần 0. Không dùng làm lịch sử được |
| Số giường chỉ có trạng thái hiện tại | Kỳ cũ có bao nhiêu giường thì không còn biết. Phải chụp lại lúc đóng kỳ |
| `room_applications.type` là `RENEWAL` hoặc `NEW` | Tách được người gia hạn và người mới |
| `TermService.changeStatus` là chỗ duy nhất đóng kỳ, cả tự động lẫn bấm tay | Chỗ chụp số giường |
| `ExplanationClient`, bảng `ai_explanations` (lát 32) | Dùng lại kết nối, cách lưu theo nội dung và cách tắt khi thiếu khóa |
| Dữ liệu demo có 2 kỳ: Fall 2026 đang ở, Spring 2027 đang mở | Chưa đủ để thấy mùa |

## 4. Cách làm

| Hướng | Được, mất |
|---|---|
| **A. Công thức tính số, AI viết nhận xét (đã chọn)** | Giải thích được từng con số, chạy cả khi không có AI; nhận xét AI chỉ để tham khảo |
| B. AI đọc lịch sử rồi tự đưa ra con số | Ít mã; mỗi lần hỏi có thể ra số khác, không trả lời được "vì sao" |
| C. Huấn luyện mô hình học máy | Mỗi năm có 3 kỳ, quá ít dữ liệu |

**Chọn công thức bằng thử nghiệm.** So bốn quy tắc trên số mô phỏng: KTX khoảng 40 và 800 người, mùa rõ và mùa nhẹ, 600 lượt cho mỗi số
kỳ. Sai số trung bình của tổng số người (% so với số thật):

| Tình huống | Số kỳ cũ | Kỳ gần nhất | Trung bình 3 kỳ gần nhất | Cùng mùa năm trước | Cùng mùa × hệ số tăng |
|---|---|---|---|---|---|
| 800 người, mùa rõ | 2 | 40 | **38** | — | — |
| 800 người, mùa rõ | 6 | 40 | 26 | **11** | 13 |
| 800 người, mùa nhẹ | 6 | 14 | **11** | **11** | 13 |
| 40 người, mùa rõ | 6 | 44 | 31 | **24** | 30 |
| 40 người, mùa nhẹ | 6 | 24 | **19** | 23 | 29 |

Kết luận: chưa có cùng mùa năm trước thì lấy trung bình, có rồi thì lấy cùng mùa; không nhân hệ số tăng. Dự báo tổng rồi chia theo loại
phòng tốt bằng hoặc hơn dự báo riêng từng loại. KTX nhỏ thì số theo loại phòng vẫn sai nhiều (khoảng 40%), nên màn hình ghi là ước lượng
thô. Đây là số mô phỏng, không phải độ chính xác trên dữ liệu của KTX.

## 5. Thiết kế

### 5.1 Lịch sử từng kỳ

Mỗi kỳ cũ có, theo loại phòng và giới tính: số giường, số người đã ở, trong đó bao nhiêu người gia hạn. Mỗi kỳ có thêm tỉ lệ hóa đơn điện
nước trả chậm.

- **Kỳ có trong hệ thống** (đang ở hoặc đã đóng): tính từ dữ liệu. Người đã ở là sinh viên đã nhận phòng trong kỳ, đếm một lần dù có đổi
  phòng, tính vào loại phòng cuối cùng. Kỳ không có đơn đăng ký nào thì số gia hạn là "không rõ", không phải 0.
- **Số giường** được chụp lúc kỳ chuyển sang Đã đóng. Kỳ đóng từ trước khi có module này thì dùng số giường hiện tại và ghi chú như vậy.
- **Kỳ trước khi có hệ thống**: quản lý nhập tay số tổng hợp. Chỉ nhập được kỳ đã kết thúc và chưa có trong hệ thống. Sửa, xóa được; có ghi
  nhật ký. Mỗi kỳ có ô ghi nguồn số liệu.
- Kiểm tra khi nhập: số nguyên không âm; người gia hạn không quá số người ở; số người ở không quá 2 lần số giường (chặn gõ nhầm).

### 5.2 Công thức

Kỳ cần dự báo là kỳ Nháp hoặc Đang mở có ngày bắt đầu gần nhất sau hôm nay. Chưa tạo kỳ thì màn hình bảo tạo kỳ trước.

Quy tắc chung `Q` cho một chuỗi số theo kỳ: có từ 3 kỳ cũ và có đúng mùa đó của năm trước thì lấy số của kỳ ấy; còn lại lấy trung bình của
tối đa 3 kỳ gần nhất. Giá trị "không rõ" bị bỏ qua.

1. **Tỉ lệ gia hạn** = `Q`(người gia hạn kỳ này ÷ người ở kỳ liền trước).
2. **Người gia hạn** = người đang ở × tỉ lệ gia hạn.
3. **Người mới** = `Q`(người ở − người gia hạn).
4. **Dùng số thật khi đã có:** đang trong đợt thì lấy số lớn hơn giữa dự báo và số đơn đã trả tiền; hết đợt thì lấy đúng số đơn đã trả tiền.
   Áp dụng riêng cho đợt gia hạn và đợt đăng ký mới. Đợt 2 không dự báo.
5. **Chia theo loại phòng và giới tính** theo tỉ trọng của 3 kỳ gần nhất; ô nào đã có nhiều đơn trả tiền hơn thì lấy số đơn.
6. **Số người ở** của mỗi ô không quá số giường đang dùng được; phần vượt hiện là "thiếu N chỗ".
7. **Tỉ lệ lấp đầy** = tổng số người ÷ tổng số giường.
8. **Tiền phòng dự kiến** = số người từng loại × giá của kỳ đó. Loại chưa có giá thì không cộng và báo rõ.
9. **Tỉ lệ trả chậm điện nước** = `Q`(hóa đơn điện nước trả sau hạn hoặc quá hạn chưa trả ÷ mọi hóa đơn điện nước). Chưa có thì hiện "—".

**Tin cậy**
- 1–2 kỳ cũ: "Thấp". Từ 3 kỳ và có cùng mùa: "Trung bình". Không có mức "Cao".
- **Tự chấm:** với mỗi kỳ cũ có ít nhất một kỳ trước nó, chạy lại công thức chỉ với dữ liệu trước kỳ đó, rồi so tỉ lệ lấp đầy với số thật.
- Từ 3 lần chấm trở lên thì hiện khoảng: dự báo ± sai lệch trung bình. Ít hơn thì ghi "chưa đủ kỳ để tính khoảng".
- Kỳ cũ đã đầy chỗ thì số người muốn ở có thể cao hơn số ghi được; màn hình ghi chú điều này.

### 5.3 AI viết nhận xét

- Quản lý hoặc kế toán bấm **Nhận xét bằng AI**. Gửi đi: bảng số tổng hợp của các kỳ và kết quả dự báo. Không có sinh viên nào.
- Trả về: một câu tóm tắt, tối đa 3 điều đáng chú ý, tối đa 3 việc nên chuẩn bị.
- **Chặn số bịa:** mọi con số trong nhận xét phải có trong dữ liệu đã gửi, sai một số thì bỏ cả nhận xét.
- Lưu theo nội dung đã gửi như lát 32, nên số không đổi thì không gọi lại, và đặt lại demo vẫn giữ.
- Thiếu khóa, lỗi hay chậm: hiện "Chưa có nhận xét của AI", phần số không ảnh hưởng.
- Model theo `AI_MODEL` đang dùng. Mỗi lần gọi tốn cỡ như một lần giải thích ghép phòng.

### 5.4 Màn hình

Trang **Dự báo kỳ tới** trong nhóm Tiền, cho quản lý KTX và kế toán. Chỉ quản lý nhập được kỳ cũ.

```
Dự báo kỳ tới: Spring 2027                 Dựa trên 6 kỳ · Tin cậy: Trung bình
[Số người ở]  [Tỉ lệ lấp đầy]  [Tiền phòng]  [Tỉ lệ gia hạn]  [Trả chậm điện nước]

Tỉ lệ lấp đầy các kỳ   ▂ ▃ ▁ ▄ ▅ ▒   (cột cuối là dự báo)
Theo loại phòng        Loại · Giới tính · Giường · Dự báo · Đã trả tiền · Thừa/thiếu
Cách tính              từng bước, kèm số của các kỳ đã dùng
Chấm lại kỳ cũ         Kỳ · Dự báo · Thật · Lệch
Nhận xét của AI        [Nhận xét bằng AI]
Số liệu kỳ cũ          [Thêm kỳ cũ]  mỗi dòng ghi "Hệ thống" hoặc "Nhập tay" và nguồn
```

Số trên trang là số nguyên, tỉ lệ một chữ số thập phân. Màn 375 px xếp dọc, bảng cuộn ngang.

### 5.5 Dữ liệu và API

`V39` chỉ thêm bảng: `term_beds` (số giường chụp lúc đóng kỳ), `past_terms` và `past_term_rooms` (kỳ nhập tay).

| API | Vai trò |
|---|---|
| `GET /api/v1/forecast` | Quản lý, kế toán |
| `POST /api/v1/forecast/comment` | Quản lý, kế toán |
| `GET/POST/PUT/DELETE /api/v1/admin/past-terms` | Xem: quản lý, kế toán; ghi: quản lý |

Dự báo tính lại mỗi lần mở, không lưu. API cũ không đổi, app 1.3.0 không ảnh hưởng.

### 5.6 Dữ liệu demo

Thêm 5 kỳ nhập tay, từ Spring 2025 tới Summer 2026, nguồn ghi "Giả lập", quy mô khớp với 30 người đang ở. Cộng Fall 2026 đang ở là 6 kỳ,
đủ để dùng quy tắc cùng mùa và có ít nhất 3 lần tự chấm. Không tạo sinh viên hay hóa đơn giả cho các kỳ này.

## 6. Quyết định của tôi, Leader sửa được

1. Bỏ dự báo theo tòa và tổng nợ, khác với bảng tôi nêu lúc đầu: đăng ký không theo tòa, còn nợ phụ thuộc nhiều thứ ngoài số kỳ trước.
2. Trang nằm ở nhóm Tiền vì hai vai trò xem được trùng với Công nợ.
3. Nhân viên quầy không xem được dự báo.
4. Không có mức tin cậy "Cao".

## 7. Kiểm thử

- Công thức là hàm thuần, thử với 1, 2, 3 và 6 kỳ; kỳ thiếu cùng mùa; số gia hạn không rõ; kỳ trước không có người ở (không chia cho 0).
- Trước đợt, đang đợt, hết đợt; vượt số giường; loại phòng chưa có giá; chưa tạo kỳ tới; không có kỳ cũ nào.
- Kỳ đã đóng, mọi người trả phòng: số người ở vẫn đúng. Sinh viên đổi phòng chỉ đếm một lần. Thêm giường sau khi đóng kỳ không đổi lịch sử.
- Tự chấm không được nhìn thấy số của kỳ đang chấm hay kỳ sau.
- Quyền từng API; nhập trùng kỳ; nhập kỳ chưa kết thúc.
- AI: nội dung gửi đi không có thông tin sinh viên; nhận xét có số lạ bị bỏ; thiếu khóa vẫn xem được số.
- Thử tay ở 1366 px và 375 px trên bản sao cơ sở dữ liệu, gồm tua giờ qua từng đợt.

## 8. Rủi ro

- Có 2 kỳ thật thì dự báo chỉ để tham khảo. Độ chính xác thật chỉ biết khi có số của KTX.
- Số demo do ta tạo, nên kết quả tự chấm trên demo chỉ chứng minh cách tính chạy đúng.
- Hồ sơ SEP490 (Report 3, 4, 5) phải thêm module này; làm chung khi cập nhật hồ sơ cho các module ráp.
