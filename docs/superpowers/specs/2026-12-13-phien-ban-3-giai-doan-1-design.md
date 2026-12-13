# Phiên bản 3, giai đoạn 1: nghiệp vụ đúng quy chế FPT và sửa triệt để tồn đọng

| | |
|---|---|
| Ngày | 13/12/2026 |
| Nền | `v2.0.0` (xem [biên bản phiên bản 2](../../BAN-GIAO-V2.md)) |
| Vai trò | BA: chủ dự án · Senior dev: Claude |
| Trạng thái | **BA duyệt 13/12/2026** |

Ký hiệu: **[BA]** là BA đã chốt trong buổi trao đổi 13/12/2026. **[Senior]** là senior tự quyết, BA kiểm ở mục 9.

---

## 1. Vì sao có giai đoạn này

Phiên bản 3 phục vụ **bảo vệ SEP490** và đi theo ba giai đoạn **[BA]**:

1. **Giai đoạn 1 (tài liệu này):** phân tích lại nghiệp vụ, đối chiếu với quy chế KTX thật của FPT, rồi rà và sửa triệt để mọi tồn đọng. Mỗi mục phải được kết luận là lỗi thật hay đúng quy tắc nghiệp vụ.
2. Giai đoạn 2: thiết kế lại UX/UI toàn bộ web và app.
3. Giai đoạn 3: hồ sơ, demo và bằng chứng cho hội đồng (phần dở của lát 19, toàn bộ lát 20).

Lý do: đặc tả hiện tại do chính nhóm viết, nên dùng nó làm thước đo thì lỗi nào cũng dễ bị coi là "đúng thiết kế". Đối chiếu với quy chế thật đã cho thấy một số quy tắc trong đặc tả sai (mục 3). Giao diện và tài liệu chỉ làm sau khi nền nghiệp vụ đã vững.

## 2. Mục tiêu, không làm, thất bại nếu

**Mục tiêu**
1. Có **danh mục quy tắc nghiệp vụ** mã BR, mỗi quy tắc ghi nguồn: quy chế FPT, BA chốt, hoặc mở rộng của CampusStay.
2. **Mọi mục tồn đọng** ở biên bản phiên bản 2 (T1–T5, lỗi 2–80, H1–H13, các mục "chưa kiểm" ở mục 8) có kết luận và hướng xử lý, BA duyệt một lần.
3. Hệ thống theo đúng các quy tắc BA chốt ở mục 4: bỏ cọc, điện nước theo kỳ, hoàn tiền theo lý do, mốc cuối kỳ, điểm uy tín.
4. Có tài khoản riêng cho từng nhân viên (T1) và đã chạy kiểm thử bảo mật trên `campusstay.bid` (T4).
5. Mọi lỗi thuộc backend, nghiệp vụ và hạ tầng được xếp loại "lỗi thật" đều đã sửa, có test.

**Không làm trong giai đoạn 1**
- Lỗi chỉ thuộc giao diện. Ghi đủ trong bảng xếp loại, sửa ở giai đoạn 2 khi thiết kế lại **[Senior]**.
- Lệnh đặt mốc demo (T2), đo tải ngày nhận phòng (T5), kịch bản demo, hồ sơ SEP490: để giai đoạn 3 **[BA]**.
- App iPhone, tự phục vụ trên web sinh viên **[Senior]**.
- Cấp "block" và phòng L/R trong mô hình dữ liệu. Tên phòng ghi luôn L/R nếu cần, ví dụ `A-101L` **[Senior]**, BA không phản đối.
- Báo hỏng và bảo trì: FPT dùng hệ thống riêng CIM. Không làm quy trình bảo trì.
- Giới nghiêm, khách thăm, vắng mặt, gửi xe.
- Những thứ bản Gemini mô tả mà CampusStay không có: sổ cái kép, PgBouncer, khóa thông minh, thẻ cư dân offline.

**Thất bại nếu** (dù chạy đúng kỹ thuật)
- App Android 1.2.1 đã cài bị lỗi sau khi cập nhật backend.
- Có khoản tiền sinh viên đã trả mà không còn đường hoàn hoặc đối soát được, nhất là cọc đã thu trước khi bỏ cọc.
- Bảng xếp loại kết luận "đúng thiết kế" mà không chỉ ra được quy tắc BR nào.
- Sửa lỗi trong đoạn code mà cũng chính giai đoạn này xóa đi.

## 3. Nguồn quy tắc thật

| Nguồn | Độ tin cậy |
|---|---|
| [Cẩm nang KTX ĐH FPT](https://cdn.fpt.edu.vn/api/cdn/1996_HEuHPZksrToqmM9Gnby-qPWNPwHp7QnMQdBof-zHQm8.pdf), cơ sở Hòa Lạc, không ghi năm | Chính thức. Dùng làm thước đo chính |
| [Trang OCD](https://ocd.fpt.edu.vn/), mục hỏi đáp ghi "(FPTU HN)" | Chính thức |
| Quy định tài chính năm học 2022–2023 của ĐH FPT | Chính thức nhưng cũ |
| Hai cuộc trò chuyện của BA với Gemini | **Không dùng làm nguồn.** Nhiều điều không kiểm được và mô tả sai đặc tả của nhóm |

Tân Uyên chưa có quy chế riêng được công bố. Quy tắc của tài liệu này theo khung chung của FPT; khi Ban quản lý KTX Tân Uyên có văn bản thì đối chiếu lại. Mọi con số dưới đây là **cấu hình**, không cố định trong code.

## 4. Quy tắc BA đã chốt

### 4.1 Bỏ tiền cọc **[BA]**

FPT thu trọn gói tiền phòng theo kỳ, không thu cọc riêng; hư hỏng lập biên bản bồi thường riêng.

- Không thu cọc nữa. Bỏ dòng `DEPOSIT` khỏi hóa đơn đăng ký, bỏ cấu hình `DEPOSIT_AMOUNT`.
- Khi trả phòng, các khoản sinh viên nợ (bồi thường, ở quá hạn, điện nước) thành **hóa đơn**. Các khoản trường nợ sinh viên (tiền phòng hoàn theo 4.3) vào danh sách **Cần hoàn**. Hai chiều không còn bù trừ qua cọc.
- **Sinh viên đã rời mà còn nợ:** mỗi tháng gửi một thông báo đẩy và một email nhắc, tới khi trả xong hoặc kế toán xóa nợ có ghi lý do **[BA]**. Dùng chung tác vụ với "nhắc hạn hóa đơn" ở mục 5.3 biên bản phiên bản 2.
- Bảng kê trả phòng, khiếu nại, so ảnh, chia tiền đồ dùng chung **giữ nguyên**: chúng quyết định số tiền bồi thường, không phụ thuộc cọc.
- Số tài khoản nhận hoàn và màn theo dõi tiến độ hoàn **giữ nguyên**, dùng cho mọi khoản hoàn.
- **Cọc đã thu trước giai đoạn này** **[Senior]**: một migration chuyển mọi cọc đang giữ thành một khoản Cần hoàn, ghi rõ nguồn gốc, rồi xóa nhánh code cọc. Không giữ song song hai luồng. Cụ thể:
  - Hoàn **nguyên số cọc**, không trừ các hóa đơn sinh viên còn nợ. Hai chiều tiền tách nhau như mọi khoản khác sau giai đoạn này; nợ còn thì đi luồng nhắc nợ.
  - Hoàn cho cả sinh viên đang ở hoặc đã có đơn kỳ sau. Hư hỏng của họ khi trả phòng sẽ thành hóa đơn như mọi người.
  - Hóa đơn đăng ký chưa trả đủ mà có dòng `DEPOSIT`: bỏ dòng, giảm số tiền hóa đơn. Ai đã chuyển theo số cũ thì phần dư đi luồng trả thừa hiện có, vào Cần hoàn.
  - Database trên VPS là dữ liệu demo, nên rủi ro thấp; vẫn sao lưu trước khi chạy migration.
- **API:** các trường về cọc mà app 1.2.1 đang đọc (`depositAmount`…) vẫn trả về, luôn là 0. Không xóa trường.

### 4.2 Điện nước theo kỳ, chia theo đêm ở **[BA chọn B]**

| | FPT | CampusStay sau giai đoạn 1 |
|---|---|---|
| Định mức | 200 số điện và 12 khối nước **mỗi phòng mỗi kỳ** | Giống FPT, cấu hình theo loại phòng |
| Bù trừ điện với nước | Không | Không |
| Chia phần vượt | Chia đều cho cả phòng | **Theo đêm ở thực tế** (thuật toán hiện có). Có cấu hình để chuyển về chia đều |
| Đơn giá vượt | 2.500 ₫ một số điện, 10.000 ₫ một khối nước | Giống FPT, là cấu hình |
| Nhập chỉ số | Không rõ | Vẫn nhập hằng tháng để sinh viên theo dõi |
| Thu tiền | Hóa đơn theo kỳ | **Một lần sau khi kỳ kết thúc** |

- Định mức tính cho cả phòng, không phụ thuộc số người ở.
- **Người rời giữa kỳ** **[Senior]**: không tính tiền lúc trả phòng, vì lúc đó chưa biết cả kỳ phòng có vượt định mức không. Họ nhận hóa đơn cùng mọi người sau khi kỳ kết thúc, phần của họ theo số đêm đã ở. Không còn cọc nên khoản này đi theo luồng nhắc nợ ở 4.1. Bảng kê trả phòng ghi "Điện nước tính sau khi kết thúc kỳ".
- Phòng ngừng dùng giữa kỳ vẫn phải nhập được chỉ số (lỗi 44).
- **Chuyển đổi** **[Senior]**: cách tính theo kỳ áp dụng từ **kỳ bắt đầu sau khi triển khai**. Kỳ đang chạy lúc triển khai giữ cách tính theo tháng tới hết kỳ, hóa đơn cũ giữ nguyên, không tính lại.

### 4.3 Hoàn tiền phòng theo lý do rời **[BA]**

Thay cấu hình `REFUND_PERCENT_LEAVE` (một mức 50% cho mọi lý do) bằng cấu hình theo lý do:

| Lý do rời trước khi hết kỳ | Mặc định | Căn cứ |
|---|---|---|
| Sinh viên tự xin rời, kể cả bảo lưu hoặc thôi học **[BA]** | 0% | Cẩm nang: hủy giữa kỳ không hoàn phí. Quy định 2022–2023 chỉ hoàn khi lý do khách quan từ phía nhà trường |
| Bị kỷ luật, chấm dứt dịch vụ KTX | 0% | Cẩm nang |
| Lý do khách quan từ phía nhà trường (đóng phòng, sửa chữa…) | 100% số ngày chưa ở | Quy định tài chính 2022–2023 |
| Không đến nhận phòng | 0% (giữ như hiện tại) | — |

Nhân viên chọn lý do khi cho rời; lý do được ghi vào nhật ký kiểm toán. Luồng tự động khi sinh viên chuyển sang bảo lưu hoặc thôi học (`forcedLeave`) dùng dòng "tự xin rời". Công thức tính theo ngày còn lại ở `MoneyPolicy` giữ nguyên.

### 4.4 Mốc cuối kỳ **[BA]**, chỉ đổi số liệu

- Ngày kết thúc kỳ là ngày 30 tháng cuối kỳ (Spring 30/4, Summer 30/8, Fall 30/12). Riêng tháng 12 cẩm nang cũng ghi "trước ngày 30".
- Đợt gia hạn và hạn hủy đơn kỳ sau đóng vào ngày 20 tháng cuối kỳ.
- Dữ liệu mẫu và hướng dẫn mở kỳ theo các mốc này. Không đổi code.

### 4.5 Điểm uy tín, bản tối thiểu **[BA chọn A]**

Ở FPT, mỗi lần vi phạm bị trừ "điểm uy tín", và điểm này là một tiêu chí xét cho ở kỳ sau.

- Mỗi sinh viên có một điểm, bắt đầu bằng `CREDIT_START`.
- Quản lý KTX ghi **vi phạm**: ngày, nội dung, số điểm trừ. Có thể hủy một vi phạm, bắt buộc ghi lý do. Mọi lần ghi và hủy đi qua `AuditService`.
- Sinh viên xem điểm và danh sách vi phạm của mình trên web và app (chỉ thêm API mới).
- Khi tạo đơn gia hạn hoặc đơn đăng ký mới, điểm dưới `CREDIT_MIN_TO_REGISTER` thì bị từ chối, báo rõ lý do. Đơn đã tạo trước đó không bị hủy.
- Ngoài phạm vi: bảng điểm trừ chuẩn theo loại lỗi, cộng điểm, sinh viên khiếu nại vi phạm.

## 5. Cách làm: chốt quy tắc trước, rồi làm theo từng mảng **[BA chọn A]**

Các cách đã cân nhắc:

| Cách | Đánh đổi | Kết quả |
|---|---|---|
| **A. Danh mục quy tắc và bảng xếp loại trước, rồi làm từng mảng** | Mất khoảng một buổi làm tài liệu trước khi viết code. Đổi lại có thước đo chung, không sửa lỗi trong code sắp xóa, và danh mục dùng lại cho Report 3 | **Chọn** |
| B. Mỗi mảng tự rà quy tắc và lỗi của mình | Code bắt đầu sớm hơn, nhưng BA duyệt rời rạc, quy tắc dễ vênh giữa các mảng | Loại |
| C. Sửa lỗi nặng trước, đổi quy tắc sau | Lỗi rủi ro được xử lý ngay, nhưng phải sửa hai lần ở phần tiền cọc và điện nước | Loại |

Đánh số tiếp từ lát 20 (lát 20 vẫn là hồ sơ SEP490, làm ở giai đoạn 3). Mỗi lát một đặc tả ngắn và một PR, theo quy trình cũ: đặc tả, BA duyệt, viết test trước, review, PR, BA merge, hỏi trước khi triển khai lên VPS.

| Lát | Nội dung | Phụ thuộc |
|---|---|---|
| **21** | Danh mục quy tắc BR và bảng xếp loại toàn bộ tồn đọng. Chỉ có tài liệu | — |
| **22** | Tài khoản nhân viên (T1) và kiểm thử bảo mật (T4), kèm sửa lỗi bảo mật tìm được. Phạm vi T4 đúng như đặc tả lát 19 mục 4: script chạy lại được, không làm sập, không quét lỗ hổng tự động. Phép thử có ghi dữ liệu chỉ dùng tài khoản `LT…` riêng; sao lưu trước khi chạy và phục hồi sau đó | 21 |
| **23** | Tiền: bỏ cọc (4.1), hoàn theo lý do (4.3), nhắc nợ hằng tháng, các lỗi tiền xếp loại "lỗi thật" | 21 |
| **24** | Điện nước theo kỳ (4.2) và các lỗi điện nước | 23 |
| **25** | Điểm uy tín (4.5) | 21 |
| **26** | Các lỗi nghiệp vụ còn lại và hạ tầng H1–H13, mốc cuối kỳ trong dữ liệu mẫu (4.4) | 21 |

Lát 22, 25, 26 không phụ thuộc nhau, làm được song song nếu tách nhánh. Lát 24 sau lát 23 vì cùng sửa phần quyết toán khi trả phòng.

### 5.1 Lát 21: hai sản phẩm

**Danh mục quy tắc** `docs/nghiep-vu/quy-tac.md`: mỗi quy tắc có mã `BR-<nhóm>-<số>`, nội dung một hai câu, nguồn (FPT, BA, CampusStay), cấu hình liên quan và nơi trong code. Nhóm gợi ý: kỳ học, đăng ký và gia hạn, thanh toán, xếp phòng, nhận và trả phòng, bồi thường, hoàn tiền, điện nước, điểm uy tín, tài khoản và quyền, nhật ký.

**Bảng xếp loại** `docs/nghiep-vu/xep-loai-ton-dong.md`: mỗi mục tồn đọng một dòng.

| Cột | Nội dung |
|---|---|
| Mã | T1…, 2…80, H1…H13, C1… (mục "chưa kiểm") |
| Kết luận | **Lỗi thật** · **Đúng quy tắc** (phải ghi mã BR) · **Hết lý do** (quy tắc mục 4 đã thay) · **Giao diện, giai đoạn 2** · **Chấp nhận** (giới hạn đã biết, ghi lý do) · **Cần BA** |
| Đã kiểm | Đọc lại code, chạy thử, hay chỉ chép từ PR |
| Hướng xử lý | Một câu |
| Lát | 22–26, hoặc giai đoạn 2, 3 |

Với lỗi ghi nguồn "PR" ở biên bản, phải đọc lại code hoặc dựng lại lỗi trước khi kết luận. Mục "Cần BA" gom thành một lần hỏi.

## 6. Ràng buộc

- Giữ ngăn xếp và quy tắc kỹ thuật ở biên bản phiên bản 1 mục 7 và biên bản phiên bản 2 mục 9: một kết nối database mỗi yêu cầu, ghi nhật ký qua `AuditService`, gửi email và thông báo ở nền, trạng thái đơn giữ giường lấy từ `BookingStatuses`.
- **API đang có app dùng chỉ thêm trường, không đổi hay xóa.** App 1.2.1 không tự cập nhật. Thay đổi trên app (hiển thị điểm uy tín, bỏ dòng cọc) để giai đoạn 2 khi thiết kế lại app.
- Database trên VPS đang là dữ liệu demo. Migration vẫn phải chạy đúng trên dữ liệu đó, không đòi xóa trắng.
- Mỗi lát có test cho quy tắc nó đổi. CI phải xanh trước khi merge.
- Commit chỉ bằng tài khoản `tisou47`. Từ phiên bản 3, thành viên nhóm nên commit bằng tài khoản của mình (biên bản phiên bản 2 mục 5.1).

## 7. Phần để người làm tự quyết

- Tên bảng, cột, mã cấu hình mới (`CREDIT_START`, `CREDIT_MIN_TO_REGISTER`, các mức hoàn theo lý do, chế độ chia điện nước), miễn là tiếng Anh như code hiện có và có nhãn tiếng Việt trên màn Cấu hình.
- Cách dời phát hành điện nước từ tháng sang kỳ trong `UtilityPeriodService`, miễn là chỉ số vẫn nhập theo tháng.
- Gom lỗi nào vào lát nào trong 22–26, theo bảng xếp loại.
- Màn web cho nhân viên ở lát 22, 25: tối giản theo kiểu Ant Design hiện có. Giai đoạn 2 sẽ thiết kế lại.

## 8. Chỗ còn mở

Không còn câu hỏi chặn kế hoạch. Các mục "Cần BA" phát sinh khi xếp loại tồn đọng sẽ được gom ở cuối lát 21.

## 9. Các quyết định senior tự đưa ra (BA kiểm tra)

- Lỗi chỉ thuộc giao diện để giai đoạn 2.
- Cọc đã thu trước giai đoạn này chuyển hết thành khoản Cần hoàn, hoàn nguyên số, kể cả người đang ở, rồi xóa nhánh cọc.
- Điện nước theo kỳ áp dụng từ kỳ sau khi triển khai; kỳ đang chạy giữ cách tính theo tháng.
- Kiểm thử bảo mật theo đúng phạm vi đặc tả lát 19, sao lưu trước và phục hồi sau.
- Người rời giữa kỳ trả điện nước sau khi kỳ kết thúc, cùng lúc với cả phòng.
- Không thêm cấp "block".
- Thay đổi trên app để giai đoạn 2; giai đoạn 1 chỉ thêm API.
