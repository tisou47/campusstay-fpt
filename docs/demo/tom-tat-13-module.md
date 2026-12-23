# Tóm tắt 13 module làm sau bản nộp v3.0.0

Dùng cho buổi bảo vệ 24/12/2026. 13 module dưới đây nằm trên nhánh `main`, làm sau bản nộp `v3.0.0`, chưa đưa lên máy chủ.
Kịch bản mới [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md) chạy bản `main` trên máy cá nhân và chiếu trực tiếp sáu module: sửa chữa (1),
đổi phòng (2), kiểm tra phòng (6), nhân viên theo khu (11), dự báo (12), đối soát (13). Module tài sản phòng (5) hiện trong biên bản nhận và trả phòng. Bản `v3.0.0` trên máy chủ là phương án dự phòng.

## Nói trong 30 giây

> Sau khi nộp bản 3.0, nhóm làm tiếp 13 module để hệ thống dùng được trọn một kỳ ở thật: sửa chữa, đổi phòng, bảng tin,
> kiểm tra phòng, nhân viên theo khu, đối soát ngân hàng và dự báo kỳ tới. Phần này đã có kiểm thử tự động nhưng
> chưa đưa lên máy chủ, nên hôm nay nhóm trình diễn trên máy cá nhân.

## 13 module

| # | Module | Ai dùng | Làm được gì |
|---|---|---|---|
| 1 | Sửa chữa | Sinh viên, cán bộ | Báo hỏng kèm ảnh, cán bộ nhận và sửa, sinh viên xác nhận; quá hạn thì tự đóng |
| 2 | Đổi phòng, hoán đổi giường | Sinh viên, quản lý | Xin chuyển phòng, hoặc hai người cùng giá đổi giường cho nhau; quản lý duyệt |
| 3 | Bảng tin | Quản lý, sinh viên | Đăng tin cho cả KTX hoặc từng tòa, đẩy tới điện thoại, đếm số người đã đọc |
| 4 | Chấm dứt giữa kỳ | Quản lý | Quyết định buộc rời có lý do và hạn; hệ thống nhắc, không tự trả phòng thay |
| 5 | Tài sản phòng | Quản lý, cán bộ | Mỗi món có mã riêng; biên bản nhận và trả phòng hỏi đúng món của phòng đó |
| 6 | Kiểm tra phòng định kỳ | Quản lý, cán bộ | Đặt lịch, kiểm theo sổ tài sản, món hỏng tự thành phiếu sửa chữa |
| 7 | Đăng ký đợt 2, nhận phòng muộn | Sinh viên, quản lý | Vào giường còn trống giữa kỳ, tiền tính theo số ngày còn lại; xin đến muộn |
| 8 | Báo đã chuyển khoản | Sinh viên, kế toán | Sinh viên báo khi tiền chưa được ghi nhận; kế toán ghép, ghi tay hoặc từ chối |
| 9 | Quyền riêng tư | Sinh viên, quản lý | Đọc thông báo, tải dữ liệu của mình, xin xóa; duyệt xóa là ẩn danh |
| 10 | Ngày gia đình | Sinh viên, quầy | Đăng ký người thân theo khung giờ, quầy ghi khách vào ra |
| 11 | Nhân viên theo khu | Quản lý, cán bộ | Gán tòa, xếp ca trực; phiếu sửa chữa tự giao cho người đang trực ít việc nhất |
| 12 | Dự báo kỳ tới | Quản lý, kế toán | Dự báo số người ở và tiền phòng từ các kỳ trước, tự chấm độ lệch; AI viết nhận xét |
| 13 | Đối soát ngân hàng | Kế toán, quản lý | Tải tệp sao kê, chỉ ra khoản thiếu, khoản không có ở ngân hàng, khoản lệch tiền |

## Câu hỏi hội đồng có thể hỏi

| Câu hỏi | Trả lời ngắn | Kiểm thử trên `main` |
|---|---|---|
| Sao bản demo khác hồ sơ đã nộp? | Hồ sơ đã nộp mô tả bản 3.0, đang chạy ở campusstay.bid. Bản demo hôm nay là bản 3.0 cộng 13 module làm sau; các luồng cũ vẫn giữ nguyên | `DemoScriptIT` |
| Các module này lấy từ đâu? | Yêu cầu tham khảo bản nháp trước của nhóm; phần mềm viết lại theo kiến trúc hiện tại, không chép mã. Có dùng AI hỗ trợ lập trình, như đã khai trong Report 7 | — |
| Hai người đổi giường, một bên lỗi thì sao? | Không ai bị đổi: cả hai lượt ở đổi cùng lúc hoặc không đổi gì | `operations/SwapIT.swapFailureLeavesBothUntouched` |
| Hai sinh viên giành chỗ cuối của đợt 2? | Đúng một người được | `registration/Round2RegistrationIT.lastSlot_twoStudents_oneWins` |
| Dự báo có phải do AI tính không? | Không. Số do công thức tính từ các kỳ trước. AI chỉ viết nhận xét; nhận xét có con số lạ thì bị bỏ | `forecast/ForecastCommentIT.madeUpNumber_showsAndSavesNothing_thenAskingAgainWorks` |
| Dự báo tin được tới đâu? | Hệ thống chạy lại công thức cho từng kỳ cũ rồi hiện độ lệch. Chưa đủ dữ liệu thì ghi "Thấp", không bao giờ ghi "Cao". Số trong demo là giả lập | `forecast/ForecasterTest` |
| Gửi gì cho AI khi dự báo? | Chỉ số tổng hợp; không có tên, MSSV, email hay số phòng | `forecast/ForecastCommentIT.onlyTotalsAreSent_andTheAnswerIsKept` |
| Kế toán ghi khống một khoản thì sao? | Đối soát với sao kê sẽ báo khoản đó không có ở ngân hàng, và người ghi không tự đóng được. Giới hạn: hệ thống không biết tệp sao kê có bị sửa hay không | `registration/ReconciliationIT.whoRecordedByHand_cannotCloseTheirOwn` |
| Ghi tay rồi SePay báo về nữa, có cộng hai lần không? | Không. Cùng mã thì gộp làm một; khác mã mà giống khoản đã ghi thì chờ người kiểm tra | `registration/ReconciliationIT.sepayLaterUnderAnotherReference_waitsForAPerson` |
| Sinh viên xin xóa dữ liệu thì xóa hết không? | Xóa thông tin nhận dạng như họ tên, email, số tài khoản. Giữ MSSV, chứng từ tiền, ảnh và nhật ký để đối chiếu. Còn nợ hoặc đang ở thì chưa xóa được | `privacy/ErasureIT.approve_anonymises_andKeepsTheBooks` |
| Hệ thống có tự đuổi sinh viên không? | Không. Quản lý ra quyết định, hệ thống chỉ nhắc và đưa vào danh sách; người của quầy làm thủ tục trả phòng | `termination/TerminationIT` |

## Nói thẳng nếu được hỏi về giới hạn

- Chưa đưa lên máy chủ và chưa có người dùng thật thử.
- Nhận xét AI của phần dự báo mới chạy với bản giả, chưa gọi Claude thật.
- Đối soát chưa thử với sao kê thật của ngân hàng nào.
- App tải từ trang web vẫn là 1.3.0. Phần app của các module mới có trong mã nhưng chưa phát hành.
- Cán bộ phải mở web mới thấy phiếu mới được giao.

## Trước giờ bảo vệ

Chuẩn bị bản chính theo [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md). Các việc dưới đây dành cho phương án dự phòng trên máy chủ:

1. Mở kịch bản **của bản v3.0.0**, vì bản trên `main` đã sửa theo module mới:
   <https://github.com/tisou47/campusstay-fpt/blob/v3.0.0/docs/demo/kich-ban-demo.md>
2. Trên máy chủ demo, xem thanh giờ có ghi **03/11/2026** không. Lệch thì chạy `deploy/demo-mark.sh`; lệnh từ chối thì
   chạy `deploy/demo-reset.sh`.
3. Đổi email của các sinh viên A, B, C, D sang hộp thư thật để nhận mã OTP. Đặt lại demo xong thì phải đổi lại.
4. Mở thử lời giải thích AI ở bước 5, phòng DOM_A-102.
5. Chép video dự phòng `campusstay-demo.mp4` vào máy trình chiếu và USB.
6. Đừng chạy mã `main` trên cơ sở dữ liệu `campusstay_fpt` dùng cho bản 3.0, vì nó sẽ bị nâng cấp. Bản `main` có cơ sở dữ liệu
   riêng `campusstay_baove`.
