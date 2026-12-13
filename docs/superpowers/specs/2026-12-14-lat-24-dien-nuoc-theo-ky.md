# Lát 24: điện nước theo kỳ

**Trạng thái:** BA duyệt 14/12/2026.

**Nguồn:** [đặc tả giai đoạn 1](2026-12-13-phien-ban-3-giai-doan-1-design.md) mục 4.2 (BA đã duyệt); [quy tắc](../../nghiep-vu/quy-tac.md) BR-DN-01 tới 07; [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) các dòng gán lát 24 (44, 45, 46, 48, 49).

## 1. Vì sao

Ở FPT, định mức điện nước tính cho cả phòng trong một kỳ, và tiền phần vượt được thu theo kỳ. CampusStay đang tính theo giường, mỗi tháng phát hành một lần. Lát này đổi sang cách tính theo kỳ, để khớp quy chế mà hội đồng sẽ đối chiếu.

## 2. Xong khi

- Chỉ số vẫn được nhập hằng tháng. Hóa đơn điện nước phát hành một lần cho mỗi kỳ, sau khi kỳ kết thúc.
- Định mức tính cho cả phòng trong một kỳ, đặt theo loại phòng, mặc định 200 số điện và 12 khối nước. Đơn giá phần vượt mặc định là 2.500 ₫ một số điện và 10.000 ₫ một khối nước.
- Phần vượt chia theo số đêm ở. Một cấu hình chuyển được sang chia đều.
- Người rời giữa kỳ không trả điện nước lúc trả phòng. Họ nhận hóa đơn cùng mọi người khi kỳ được tính tiền. Bảng kê trả phòng trên web ghi "Điện nước tính sau khi kết thúc kỳ".
- Cách tính theo kỳ áp dụng **từ Fall2026** (BA 14/12/2026, thay mục "Chuyển đổi" của đặc tả giai đoạn 1 §4.2). Luồng phát hành theo tháng bị xóa.
- Năm dòng 44, 45, 46, 48, 49 đã xử lý, mỗi dòng có test. Bảng xếp loại và quy tắc được cập nhật trạng thái.
- App 1.2.1 vẫn chạy: không đổi hay xóa trường API nào app đang đọc.
- Kịch bản demo cho hội đồng thấy được một lần tính tiền theo kỳ.

## 3. Ngoài phạm vi

- Sửa app Android. App đọc chi tiết hóa đơn điện nước (`UtilityDetail`) với hình dạng cũ; lát này giữ nguyên hình dạng đó.
- Tính lại các hóa đơn điện nước theo tháng đã phát hành. Chúng giữ nguyên.
- Giảm định mức cho phòng chỉ dùng một phần kỳ (mở hoặc ngừng giữa kỳ, kỳ hè ngắn hơn). Phòng nào có đêm ở trong kỳ đều nhận đủ định mức.
- Đổi ngày kết thúc kỳ trong dữ liệu mẫu (mục 4.4 giai đoạn 1). Việc này thuộc lát 26; cách gán tháng ở mục 4.1 dưới đây đúng với cả hai ngày 30/12 và 31/12.
- Thiết kế lại màn hình. Màn mới tối giản theo Ant Design hiện có; giai đoạn 2 thiết kế lại.

## 4. Quy tắc tính

### 4.1 Tháng nào thuộc kỳ nào

Chỉ số nhập theo tháng, còn kỳ học không bắt đầu và kết thúc đúng đầu tháng. Vì vậy mỗi tháng được gán cho **kỳ chứa phần lớn số ngày của tháng đó**. Tháng không có ngày nào trong kỳ học thì không thuộc kỳ nào.

| Kỳ (dữ liệu mẫu) | Ngày | Các tháng của kỳ |
|---|---|---|
| Fall2026 | 07/09 – 31/12 | 9, 10, 11, 12 (tháng 9 có 24/30 ngày trong kỳ) |
| Spring2027 | 04/01 – 30/04 | 1, 2, 3, 4 |

Cả lượng dùng lẫn số đêm ở đều tính trên đúng các tháng đó, nên hai con số luôn cùng một khoảng thời gian. Hệ quả là đêm ở quá hạn sang tháng 1 được tính vào điện nước kỳ Spring, dù đơn ở thuộc kỳ Fall.

### 4.2 Số tiền của một phòng

- Lượng dùng của kỳ là tổng (chỉ số cuối − chỉ số đầu) của các tháng thuộc kỳ.
- Phần vượt = max(0, lượng dùng − định mức của phòng). Điện và nước tính riêng (BR-DN-03).
- Tiền điện = phần vượt điện × đơn giá điện, làm tròn tới đồng. Tiền nước tính tương tự.
- Phòng có điện nước dùng mà không có đêm ở nào thì không ai trả. Màn xem trước liệt kê các phòng này để nhân viên kiểm tra, như hiện nay.

### 4.3 Chia cho người ở

- **Theo đêm** (mặc định): trọng số là số đêm ở trong phòng đó, trong các tháng thuộc kỳ. Đêm d tính khi ngày nhận ≤ d < ngày trả, như hiện nay. Chia theo phần dư lớn nhất (`UtilitySplit.largestRemainder`), tổng khớp từng đồng.
- **Chia đều**: mỗi sinh viên có ít nhất một đêm ở trong phòng nhận một phần bằng nhau, cũng chia theo phần dư lớn nhất. Một sinh viên có hai đơn ở cùng phòng chỉ tính là một người.
- Cấu hình mới `UTILITY_SPLIT_MODE` (`NIGHTS` hoặc `EQUAL`) nằm trong nhóm Tài chính của màn Cấu hình.
- Đổi phòng giữa kỳ: phần của mỗi phòng tính riêng, như hiện nay.

### 4.4 Ví dụ tính tay (dùng làm test)

Phòng 4 giường ở kỳ Fall2026. Lượng dùng cả kỳ là 260 số điện và 15 khối nước. Định mức 200 và 12, đơn giá 2.500 và 10.000.

- Tiền điện: 60 × 2.500 = 150.000. Tiền nước: 3 × 10.000 = 30.000. Tổng 180.000.
- A, B, D ở từ 07/09 tới hết kỳ, mỗi người 116 đêm. C trả phòng ngày 01/11, có 55 đêm. Tổng 403 đêm.
- **Theo đêm:** A 51.812, B 51.811, C 24.566, D 51.811. Tổng 180.000. Hai đồng dư thuộc về C (phần dư 0,756), rồi A (phần dư 0,414 bằng B và D, nhưng mã đơn nhỏ nhất).
- **Chia đều:** mỗi người 45.000.

## 5. Luồng làm việc

1. **Hằng tháng:** nhân viên mở tháng nhập chỉ số rồi nhập trên màn hoặc bằng CSV, như hiện nay. Tháng không còn bước xem trước và phát hành riêng.
2. **Sau khi tháng cuối của kỳ kết thúc:** nhân viên mở **đợt tính điện nước của kỳ**, bấm **Xem trước**, rồi bấm **Phát hành**. Xem trước bị từ chối nếu còn phòng có đêm ở trong một tháng của kỳ mà chưa có chỉ số tháng đó; màn báo rõ phòng nào, tháng nào.
3. **Phát hành:** mỗi sinh viên có tiền phải trả nhận một hóa đơn `UTILITY` cho kỳ, mỗi phòng một dòng: "Điện nước kỳ Fall2026 — phòng DOM_A-101 (55/403 đêm)". Hạn trả theo `UTILITY_DUE_DAYS`. Email và thông báo trong app gửi như hiện nay.
4. **Thay đổi sau khi xem trước:** nếu chỉ số, đơn ở, đơn giá, định mức hay cách chia thay đổi sau khi xem trước, phát hành bị từ chối và yêu cầu xem trước lại (cơ chế băm hiện có).
5. **Sinh viên đã rời:** cũng nhận hóa đơn như trên. Tác vụ nhắc nợ của lát 23 tự nhắc vì nó nhắc mọi hóa đơn chưa trả (trừ hóa đơn đăng ký) của sinh viên không còn giữ giường.
6. **Tổng quan, Việc hôm nay:** thay dòng "Kỳ chốt điện nước tháng … chưa phát hành" bằng "Điện nước kỳ … chưa phát hành". Dòng này hiện khi tháng cuối của kỳ đã kết thúc mà kỳ chưa có đợt tính đã phát hành.

## 6. Sửa lỗi gán lát 24

| Lỗi | Sửa |
|---|---|
| 44 | Màn nhập chỉ số lấy thêm các phòng đã ngừng dùng nhưng vẫn có đêm ở trong tháng (BR-DN-07). |
| 45 | Cho sửa chỉ số của một tháng khi kỳ chứa tháng đó chưa phát hành, kể cả khi tháng sau đã nhập. Chỉ số cuối của tháng được sửa sẽ ghi đè chỉ số đầu của tháng sau. Khi kỳ đã phát hành, mọi tháng của kỳ bị khóa. Quy tắc này thay cho mã lỗi `READING_USED_LATER`, áp dụng ở cả màn lẫn CSV. |
| 46, 48 | Hết lý do, vì luồng xem trước và phát hành theo tháng bị xóa. Ghi "Đã xử lý (code bị xóa)" trong bảng xếp loại. |
| 49 | Viết hai test cho luồng mới: chuyển thừa tiền cho hóa đơn điện nước của kỳ thì phần thừa vào Cần hoàn (BR-TT-06); hai người lưu chỉ số cùng một phòng cùng lúc thì không mất dữ liệu và không lỗi 500. |

## 7. Dữ liệu và chuyển đổi

- **Định mức:** thêm vào `room_types` hai cột cho định mức mỗi phòng mỗi kỳ, mặc định 200 và 12. Màn Loại phòng thay hai ô định mức theo giường bằng hai ô mới. Hai cột theo giường mỗi tháng giữ lại trong database làm lịch sử, không còn được đọc.
- **Đơn giá:** migration đổi `ELEC_PRICE_PER_KWH` từ 3.500 sang 2.500 và `WATER_PRICE_PER_M3` từ 15.000 sang 10.000, **chỉ khi giá trị đang là mặc định cũ**. Giá quản lý đã tự sửa thì giữ nguyên. Đổi giá mặc định trong code cho database mới.
- **Kết quả tính và phần chia:** `utility_room_results` và `utility_shares` gắn với đợt tính của kỳ. Dòng cũ của các tháng đã phát hành giữ nguyên, để chi tiết các hóa đơn cũ vẫn hiện đúng trên web và app.
- **Hóa đơn:** mỗi sinh viên có tối đa một hóa đơn điện nước cho mỗi đợt tính của kỳ (khóa duy nhất mới). Hóa đơn theo tháng đã có giữ nguyên.
- **Tháng đang xem trước:** tháng nào đang ở trạng thái xem trước mà chưa phát hành thì quay về trạng thái mở. Chỉ số giữ nguyên.
- **API cho app:** `UtilityDetail` giữ đủ các trường. Với hóa đơn theo kỳ, `elecQuota` và `waterQuota` là định mức của phòng cho cả kỳ.
- Sao lưu trước khi triển khai, như các lát trước.

## 8. Kịch bản demo

- Dữ liệu mẫu có thêm chỉ số tháng 9, bên cạnh tháng 10 đã có, để kỳ Fall2026 đủ bốn tháng.
- Bước 9: nhập chỉ số tháng 11 bằng CSV. Bỏ xem trước và phát hành tháng 11.
- Bước mới, sau khi Fall2026 đóng: nhập chỉ số tháng 12 bằng file CSV mới (`chi-so-dien-nuoc-thang-12-2026.csv`), mở đợt tính kỳ Fall2026, xem trước, phát hành.
- Các số ở bước 9, bước 11 và bước mới được tính lại khi viết kế hoạch. `AuditDemoSqlIT` và các test demo sửa theo.
- Sau khi triển khai, cần đặt lại demo trên VPS. Hỏi BA trước khi làm.

## 9. Cách làm đã cân nhắc

| Cách | Đánh đổi | Kết quả |
|---|---|---|
| **A. Chỉ số giữ theo tháng; thêm "đợt tính điện nước của kỳ" cộng dồn các tháng** | Bảng nhập chỉ số, CSV và cách khóa giữ nguyên. Thêm một bảng đợt tính và gắn kết quả, phần chia vào đợt tính đó | **Chọn** (senior) |
| B. Đổi kỳ chốt tháng thành kỳ chốt theo kỳ học, chỉ số gắn theo (kỳ, tháng, phòng) | Một mô hình duy nhất, nhưng phải viết lại bảng chỉ số, CSV, màn nhập và migration dữ liệu cũ | Loại |
| C. Vẫn tính theo tháng, chỉ gộp hóa đơn lại vào cuối kỳ | Ít code nhất, nhưng sai quy tắc: định mức tháng không bù được cho tháng khác, trong khi FPT tính định mức cho cả kỳ | Loại |

## 10. Quyết định senior (BA kiểm tra)

1. **Gán tháng cho kỳ theo số ngày nhiều nhất** (mục 4.1). Nhờ vậy lượng dùng và số đêm luôn tính trên cùng một khoảng thời gian. Hệ quả: đêm ở quá hạn sang tháng 1 thuộc kỳ Spring.
2. **Phòng có đêm ở thì nhận đủ định mức cả kỳ**, kể cả phòng mở hay ngừng giữa kỳ, và cả kỳ hè.
3. **Chia đều tính theo người, không theo đơn**: ai có ít nhất một đêm ở trong phòng đều nhận phần bằng nhau.
4. **Đơn giá mặc định chỉ đổi khi giá đang là mặc định cũ.** Giá quản lý đã sửa thì giữ nguyên.
5. **Sửa chỉ số tháng cũ được tới khi kỳ phát hành** (lỗi 45). Chỉ số đầu của tháng sau đổi theo.
6. **Nhân viên tự mở đợt tính kỳ và bấm phát hành**, không có tác vụ tự động phát hành. Việc hôm nay nhắc khi tới hạn. Lý do: phát hành cần xem trước và kiểm tra các phòng không người ở mà có dùng điện nước.
7. **Hóa đơn theo tháng đã phát hành giữ nguyên.** Dữ liệu mẫu chưa có tháng nào đã phát hành. Nếu VPS đã có (do chạy thử demo), các tháng đó không bị trừ khỏi đợt tính kỳ; đặt lại demo sẽ dọn chúng.
