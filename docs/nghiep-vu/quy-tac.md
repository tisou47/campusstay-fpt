# Danh mục quy tắc nghiệp vụ CampusStay FPT

| | |
|---|---|
| Ngày | 13/12/2026 |
| Nền | `v2.0.0` |
| Thiết kế | [Phiên bản 3, giai đoạn 1](../superpowers/specs/2026-12-13-phien-ban-3-giai-doan-1-design.md) |
| Dùng cho | [Bảng xếp loại tồn đọng](xep-loai-ton-dong.md), đặc tả các lát 22–26, Report 3 |

## Mục đích

Đây là thước đo chung để kết luận một hành vi là lỗi hay đúng nghiệp vụ. Mỗi quy tắc có một mã, ghi rõ nguồn, cấu hình liên quan và nơi trong code.

## Cách đọc

- **Mã** dạng `BR-<NHÓM>-<số>`. Mã không đổi khi quy tắc đổi; quy tắc bỏ đi vẫn giữ mã.
- **Nguồn** là một trong ba:
  - `FPT`: quy chế của trường. Ghi văn bản.
  - `BA`: BA chốt. Ghi ngày và mục trong thiết kế giai đoạn 1 (gọi tắt "spec gđ1").
  - `CampusStay`: mở rộng của đồ án, FPT không quy định. Ghi đặc tả lát.
- **Cấu hình**: mã trong `SettingKey` (màn Cấu hình). Mọi con số có cấu hình đều là giả lập cho tới khi KTX đưa số thật.
- **Trạng thái**:
  - `Đang chạy`: quy tắc đang áp dụng và code đã có. Chỗ code còn làm sai ghi là "Lỗi thật" ở [bảng xếp loại](xep-loai-ton-dong.md), kèm mã quy tắc.
  - `Đổi ở lát N`: code hiện tại làm khác. Dòng ghi cả **Hiện tại** và **Sau lát N**.
  - `Thêm ở lát N`: chưa có trong code.
  - `Bỏ ở lát N`: quy tắc sẽ bị xóa.
  - `Đã bỏ (lát N)`: quy tắc đã xóa khỏi code ở lát N, giữ dòng để tra.
- Bảng xếp loại chỉ được kết luận "Đúng quy tắc" với quy tắc `Đang chạy`.

## Nguồn

| Nguồn | Độ tin cậy |
|---|---|
| [Cẩm nang KTX ĐH FPT](https://cdn.fpt.edu.vn/api/cdn/1996_HEuHPZksrToqmM9Gnby-qPWNPwHp7QnMQdBof-zHQm8.pdf), cơ sở Hòa Lạc (gọi tắt "Cẩm nang") | Chính thức. Thước đo chính |
| [Trang OCD](https://ocd.fpt.edu.vn/), mục hỏi đáp "(FPTU HN)" | Chính thức |
| Quy định tài chính năm học 2022–2023 của ĐH FPT (gọi tắt "QĐ tài chính 2022–2023") | Chính thức nhưng cũ |
| Hai cuộc trò chuyện của BA với Gemini | **Không dùng** |

Tân Uyên chưa có quy chế riêng. Danh mục theo khung chung của FPT; khi có văn bản của Ban quản lý KTX Tân Uyên thì đối chiếu lại.

Đường dẫn code tính từ `backend/src/main/java/vn/edu/fpt/campusstay/`.

---

## Kỳ học, mốc thời gian (`KY`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-KY-01 | Năm học có ba kỳ Spring, Summer, Fall. Mỗi kỳ có ngày bắt đầu, ngày kết thúc và giá từng loại phòng. Đặt phòng tính trọn kỳ. | FPT: Cẩm nang | — | `inventory/TermService`, `TermPriceService` | Đang chạy |
| BR-KY-02 | Ngày kết thúc kỳ là ngày 30 tháng cuối kỳ: Spring 30/4, Summer 30/8, Fall 30/12. Ngày do nhân viên nhập khi tạo kỳ theo hướng dẫn mở kỳ; dữ liệu mẫu theo mốc này (Fall2026 kết thúc 30/12). Code không kiểm. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.4 | — | `backend/src/main/resources/db/demo/R__demo_data.sql`, `docs/TRIEN-KHAI.md` (Mốc ngày khi tạo kỳ mới) | Đang chạy |
| BR-KY-03 | Đợt gia hạn và hạn hủy đơn kỳ sau đóng ngày 20 tháng cuối kỳ. Mốc do nhân viên nhập theo hướng dẫn mở kỳ. Dữ liệu mẫu cố ý rút ngắn đợt gia hạn còn 01/11–05/11 để trình diễn liền một buổi (ghi ở kịch bản demo). | BA 13/12/2026: spec gđ1 §4.4 | — | `AcademicTerm.renewalCloseAt`, `docs/TRIEN-KHAI.md` (Mốc ngày khi tạo kỳ mới) | Đang chạy |
| BR-KY-04 | Mỗi kỳ có bốn mốc: mở và đóng gia hạn, mở và đóng đăng ký mới. Đợt gia hạn đi trước đợt đăng ký mới. Kỳ chỉ mở đăng ký khi đủ bốn mốc. Kỳ đang mở hoặc đang diễn ra đặt thêm được một đợt 2 (BR-DK-09). | CampusStay: đặc tả lát 1, lát 3 | — | `TermService`, `RegistrationService.phase` | Đang chạy |
| BR-KY-05 | Trạng thái kỳ chỉ đi tiến: Nháp → Mở → Đang diễn ra → Đã đóng. Mở kỳ là việc của quản lý. Tác vụ hằng ngày tự chuyển kỳ sang Đang diễn ra từ ngày bắt đầu và sang Đã đóng sau ngày kết thúc; quản lý được chuyển sớm bước kế tiếp bằng tay. | CampusStay: đặc tả lát 1, lát 5 §5.2 · BA 15/12/2026: PR #51 (A4) | — | `jobs/TermStatusJob`, `TermService.changeStatus` | Đang chạy |
| BR-KY-06 | Giờ nghiệp vụ (giờ demo) tách khỏi giờ thật. Đăng nhập, OTP, nhật ký kiểm toán luôn dùng giờ thật. | CampusStay: đặc tả lát 5 | — | `common/BusinessClock`, `jobs/DemoClockService` | Đang chạy |

## Đăng ký, gia hạn, nhóm bạn, giữ chỗ (`DK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-DK-01 | Chỉ sinh viên đang học (theo hệ thống đào tạo) được đăng ký hoặc gia hạn. | FPT: Cẩm nang | — | `RegistrationService.eligible` | Đang chạy |
| BR-DK-02 | Mỗi sinh viên có tối đa một đơn đang hoạt động trong một kỳ. Đơn trả trễ đã hoàn toàn bộ tiền không còn tính là đang hoạt động. Màn đăng ký không hiện đơn trả trễ (không còn dòng "Quản lý KTX sẽ hoàn lại tiền"), sinh viên thấy form đăng ký lại; khoản hoàn xem ở hóa đơn. | CampusStay: đặc tả lát 3; BA 13/12/2026: mục 65; BA 14/12/2026: chấp nhận màn đăng ký | — | `RegistrationService.create`, chỉ mục duy nhất ở `V24__late_hold_not_active.sql` | Đang chạy |
| BR-DK-03 | Gia hạn chỉ dành cho người có phòng ở kỳ liền trước, và giữ đúng giường cũ. Giường cũ không còn dùng được (bảo trì, đổi giới tính, loại phòng không mở…) thì báo rõ lý do; người đó được đăng ký mới cùng loại phòng ngay trong đợt gia hạn. | FPT: Cẩm nang (gia hạn trước kỳ mới) · CampusStay: đặc tả lát 3 | — | `RegistrationService.createRenewal`, `renewalInfo` | Đang chạy |
| BR-DK-04 | Suất theo từng loại phòng và giới tính = giường đang dùng − giường đã có người − đơn đang giữ chỗ − đơn đã trả chờ xếp. Không bán vượt suất. | CampusStay: đặc tả lát 3 | — | `registration/QuotaService` | Đang chạy |
| BR-DK-05 | Đăng ký xong thì đơn giữ chỗ trong `HOLD_HOURS` giờ chờ thanh toán. Quá hạn thì đơn hết hạn và trả suất. | CampusStay: đặc tả lát 3, lát 5 §5.1 | `HOLD_HOURS` | `RegistrationService.expireLapsed`, `jobs/ExpireHoldsJob` | Đang chạy |
| BR-DK-06 | Sinh viên tự hủy được đơn chưa thanh toán. Đơn đã thanh toán chờ xếp phòng chỉ quản lý hủy, phải ghi lý do, và tiền đã trả vào Cần hoàn. | CampusStay: đặc tả lát 3, lát 4 | — | `RegistrationService.cancelByStudent`, `cancelByManager` | Đang chạy |
| BR-DK-07 | Sinh viên đăng ký mới có thể lập nhóm bạn cùng phòng bằng mã 6 ký tự. Nhóm cùng kỳ, cùng loại phòng, cùng giới tính, không quá số giường của phòng. Sai mã quá 10 lần một giờ thì bị chặn. | CampusStay: đặc tả lát 3 | — | `registration/GroupService`, `GroupCodeGuard` | Đang chạy |
| BR-DK-08 | Sinh viên làm khảo sát thói quen sinh hoạt để ghép phòng. | CampusStay: đặc tả lát 2, lát 6 | — | `student/SurveyService` | Đang chạy |
| BR-DK-09 | Mỗi kỳ có tối đa một đợt đăng ký thứ hai, do quản lý đặt: giờ mở, giờ đóng, ngày vào ở. Đợt 2 chỉ nhận đơn đăng ký mới, vào giường còn trống. Đóng đợt 1 ≤ mở < đóng ≤ 00:00 ngày vào ở, và ngày vào ở nằm trong kỳ. Đã có đơn đợt 2 thì chỉ đổi được giờ đóng. | CampusStay: spec 2026-12-23 dang-ky-dot-2 §4.1 | — | `TermService.setRound2`, `clearRound2` | Đang chạy |
| BR-DK-10 | Người không còn giữ giường ở kỳ này (không đến nhận, đã hủy, đã trả phòng) đăng ký lại được ở đợt 2. Đơn cũ thành Đã hủy, tiền của đơn cũ giữ theo quyết toán đã có. Người đang giữ giường thì không. | CampusStay: spec 2026-12-23 dang-ky-dot-2 §4.2 | — | `RegistrationService.create`, `termFor` | Đang chạy |

## Thanh toán, hóa đơn, webhook (`TT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TT-01 | Đơn đăng ký sinh ra một hóa đơn tiền phòng trọn kỳ, theo giá của kỳ tại lúc đăng ký. Đợt 2 chỉ tính số ngày từ ngày vào ở: giá × ngày còn lại ÷ tổng ngày, làm tròn xuống tới nghìn. | FPT: Cẩm nang (thu trọn gói theo kỳ) | — | `InvoiceService.createForApplication` | Đang chạy |
| BR-TT-02 | **Đã bỏ (lát 23).** Hóa đơn đăng ký đầu tiên có thêm dòng cọc `DEPOSIT_AMOUNT`, thu một lần, giữ qua các kỳ, quyết toán khi rời KTX. | CampusStay: đặc tả lát 4, lát 7 §7 | — (đã xóa) | — | Đã bỏ (lát 23) |
| BR-TT-03 | Không thu tiền cọc. Hóa đơn đăng ký chỉ có tiền phòng. Cọc đã thu chuyển thành khoản Cần hoàn nguyên số (V20). Các trường cọc trong API vẫn trả về, luôn bằng 0 với quyết toán mới. | FPT: Cẩm nang (không thu cọc riêng) · BA 13/12/2026: spec gđ1 §4.1 | — | `InvoiceService.createForApplication`, `V20__retire_deposits.sql` | Đang chạy |
| BR-TT-04 | Sinh viên trả bằng chuyển khoản VietQR vào tài khoản của KTX. Nội dung chuyển khoản chứa mã hóa đơn. | CampusStay: đặc tả lát 4 | `BANK_BIN`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME` | `payment/PaymentService`, `SepayAdapter` | Đang chạy |
| BR-TT-05 | Ngân hàng báo qua webhook SePay có khóa bí mật. Một giao dịch chỉ được ghi một lần. Không khớp được hóa đơn thì quản lý KTX ghép tay. | CampusStay: đặc tả lát 4 | — | `payment/WebhookController`, `PaymentService.match` | Đang chạy |
| BR-TT-06 | Trả thiếu: hóa đơn "trả một phần", chờ phần còn lại. Trả thừa: phần thừa vào Cần hoàn. Trả cho hóa đơn đã đủ hoặc đã hủy: hoàn toàn bộ. | CampusStay: đặc tả lát 4 §5 | — | `PaymentService.apply` | Đang chạy |
| BR-TT-07 | Trả đủ sau hạn giữ chỗ: còn suất (gia hạn thì giường cũ còn trống) thì khôi phục đơn như trả đúng hạn; hết suất thì hủy hóa đơn và hoàn toàn bộ. | CampusStay: đặc tả lát 4 §5, lát 11 (BA 5.1 A) | — | `RegistrationService.settleLate` | Đang chạy |
| BR-TT-08 | Khoản phải hoàn nằm ở danh sách **Cần hoàn**. Quản lý KTX chuyển tiền ngoài hệ thống rồi ghi "Đã hoàn" kèm ngày và mã tham chiếu. Hệ thống không tự chuyển tiền. | CampusStay: đặc tả lát 4, lát 14 §6 | — | `operations/RefundService`, `payment/AdminPaymentController` | Đang chạy |
| BR-TT-09 | Hóa đơn bồi thường và ở quá hạn có hạn trả 14 ngày. Hóa đơn chênh lệch giá khi đổi phòng có hạn 7 ngày. Hóa đơn điện nước có hạn `UTILITY_DUE_DAYS` ngày. | CampusStay: đặc tả lát 7 §7.2, lát 8, lát 14 · BA 15/12/2026: PR #51 (A2) | `UTILITY_DUE_DAYS` | `InvoiceService.createCharge`, `createUtility`, `StayService.transfer` | Đang chạy |
| BR-TT-10 | Bản demo có nút giả lập chuyển khoản: nhân viên dùng cho mọi hóa đơn, sinh viên chỉ cho hóa đơn của mình. Bản thật không có. | CampusStay: đặc tả lát 4 | — | `payment/DemoPaymentController` | Đang chạy |
| BR-TT-11 | Sinh viên báo đã chuyển khoản cho hóa đơn của mình còn phải trả, hoặc hóa đơn đăng ký bị hủy vì hết hạn giữ chỗ trong 7 ngày qua. Báo cáo không làm hóa đơn thành đã trả. Mỗi hóa đơn một báo cáo đang chờ; bị từ chối 3 lần thì tới văn phòng KTX. | Leader 23/12/2026: đặc tả bao-da-chuyen-khoan §4.1 | — | `PaymentReportService.report`, `InvoiceService` (`canReport`) | Đang chạy |
| BR-TT-12 | Lần báo đầu khi còn hạn giữ chỗ: suất được giữ ít nhất `PAYMENT_REPORT_HOLD_HOURS` giờ kể từ lúc báo, mỗi hóa đơn một lần. Lần báo đó bị từ chối thì về hạn cũ, nhưng còn ít nhất 2 giờ; các lần báo sau không đổi hạn. | Leader 23/12/2026: đặc tả bao-da-chuyen-khoan §4.2 | `PAYMENT_REPORT_HOLD_HOURS` | `PaymentReportService`, `RegistrationService.moveHold` | Đang chạy |
| BR-TT-13 | Báo cáo đóng khi có giao dịch gắn vào hóa đơn: SePay báo muộn, ghép tay, hoặc quản lý KTX ghi tay giao dịch thấy trên sao kê. Quản lý KTX ghi tay hoặc từ chối kèm lý do; nhân viên KTX chỉ xem. | Leader 23/12/2026: đặc tả bao-da-chuyen-khoan §4.3 | — | `PaymentService.apply`, `PaymentReportService.record`, `reject` | Đang chạy |
| BR-TT-14 | Một mã giao dịch ngân hàng chỉ ghi một lần. SePay gửi tới sau khoản đã ghi tay, cùng mã và số tiền, thì không cộng thêm; khác số tiền, hoặc nội dung ghi mã hóa đơn khác, thì nằm ở "chưa khớp" kèm ghi chú để quản lý KTX xem. | Leader 23/12/2026: đặc tả bao-da-chuyen-khoan §4.4 | — | `PaymentService.receive`, `recordByHand` | Đang chạy |
| BR-TT-15 | Quản lý KTX tải tệp sao kê của một khoảng ngày để so tiền vào với các giao dịch đã ghi. Dòng có tiền mà không đọc được thì cả tệp bị từ chối. Hệ thống không lưu tệp, chỉ lưu các dòng lệch. | Leader 23/12/2026: đặc tả doi-soat-ngan-hang §4.1, §4.4 | — | `BankStatement`, `ReconciliationService.compare` | Đang chạy |
| BR-TT-16 | Khớp khi cùng mã giao dịch và số tiền. Khác mã thì khớp khi cùng số tiền, cùng mã hóa đơn, lệch không quá 1 ngày và mỗi bên chỉ có một khoản như vậy; nhiều khoản giống nhau thì để người xem. Còn lại là một trong ba nhóm lệch: thiếu trong hệ thống, không có ở ngân hàng, lệch số tiền. | Leader 23/12/2026: đặc tả doi-soat-ngan-hang §4.2 | — | `StatementMatcher` | Đang chạy |
| BR-TT-17 | Chỉ quản lý KTX được ghi khoản thiếu vào hóa đơn; khoản đó theo đúng luật trả thiếu, thừa, muộn. Quản lý KTX đóng chỗ lệch kèm ghi chú, nhưng không ai được đóng chỗ lệch của giao dịch do chính mình ghi tay. Hệ thống không tự sửa hay xóa khoản tiền nào. Khoản SePay gửi muộn với mã khác nhưng cùng hóa đơn, cùng số tiền và lệch không quá 1 ngày so với khoản ghi tay thì chờ người kiểm tra, không tự cộng. Nếu SePay báo về một khoản như vậy sau lần đối soát thì phải đối soát lại rồi mới ghi được. | Leader 23/12/2026: đặc tả doi-soat-ngan-hang §4.3 | — | `ReconciliationService.record`, `close` | Đang chạy |
| BR-TT-18 | Đối soát lại một khoảng ngày thì chỗ lệch còn mở được thay bằng kết quả mới, chỗ đã đóng giữ nguyên ghi chú. | Leader 23/12/2026: đặc tả doi-soat-ngan-hang §4.4 | — | `ReconciliationService.save` | Đang chạy |
| BR-TT-19 | Người tải sao kê đã ghi tay khoản nào trong các khoản khớp thì lần đối soát đó hiện cảnh báo, kèm số khoản, cho mọi người xem. Cảnh báo không chặn việc gì; người khác đối soát lại cùng khoảng ngày thì lần mới không còn cảnh báo đó. | Leader 23/12/2026: yêu cầu bổ sung sau đặc tả doi-soat-ngan-hang | — | `ReconciliationService.compare` | Đang chạy |

## Xếp phòng, đổi phòng (`XP`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-XP-01 | Xếp phòng theo từng cụm loại phòng × giới tính. Ai trả tiền trước được xếp trước. Nhóm bạn vào chung một phòng; nhóm lớn hơn phòng thì không xếp, trừ khi quản lý chọn **Cho phép tách nhóm quá lớn** cho lần xem trước đó. | CampusStay: đặc tả lát 6 §4 · BA 15/12/2026: PR #51 (A3) | — | `allocation/Allocator` | Đang chạy |
| BR-XP-02 | Người lẻ được ghép theo điểm hợp nhau: thói quen sinh hoạt, cùng khóa, cùng ngành, theo ba trọng số có tổng 100. | CampusStay: đặc tả lát 6 | `MATCH_WEIGHT_LIFESTYLE`, `MATCH_WEIGHT_COHORT`, `MATCH_WEIGHT_MAJOR` | `allocation/Compatibility`, `Weights` | Đang chạy |
| BR-XP-03 | Xếp phòng đi hai bước: xem trước rồi chốt. Dữ liệu đổi sau lúc xem trước thì bản xem trước hết hiệu lực, phải chạy lại. | CampusStay: đặc tả lát 6 §5 | — | `allocation/AllocationService` | Đang chạy |
| BR-XP-04 | Quản lý KTX xếp tay được từng đơn đã trả tiền đang chờ xếp vào một giường trống cùng cụm, từ tab **Đơn đăng ký** hoặc từ dòng ngoại lệ của bản xem trước. Các bản xem trước của kỳ thành hết hiệu lực. | CampusStay: đặc tả lát 6 | — | `AllocationService.assign` | Đang chạy |
| BR-XP-05 | Đổi phòng do quản lý làm hoặc duyệt đơn của sinh viên, phải ghi lý do, chỉ trong kỳ đang mở hoặc đang diễn ra. Giường mới phải cùng giới tính và còn trống. | CampusStay: đặc tả lát 7 §8.1 | — | `StayService.transfer` | Đang chạy |
| BR-XP-06 | Đổi sang loại phòng khác giá: `PRORATA` thì thu thêm hoặc hoàn phần chênh theo số ngày còn lại: (giá mới − giá cũ) × ngày còn lại ÷ tổng ngày của kỳ, làm tròn xuống tới nghìn; `NONE` thì không tính. Hóa đơn thu thêm ghi rõ phép tính này. Tiền trường nợ sinh viên trước hết trừ vào hóa đơn chênh lệch sinh viên còn nợ. | CampusStay: đặc tả lát 7 §7.2, lát 11 (BA 5.2 A) | `ROOM_DIFF_MODE` | `MoneyPolicy.roomDiff`, `StayService.offsetRoomDiff` | Đang chạy |
| BR-XP-07 | Trạng thái đơn còn giữ giường lấy từ một danh sách chung. | CampusStay: đặc tả lát 13 | — | `registration/BookingStatuses` | Đang chạy |
| BR-XP-08 | Lời giải thích ghép phòng do AI viết chỉ để tham khảo, không quyết định việc xếp phòng; dữ liệu gửi đi không có thông tin định danh sinh viên. | CampusStay: đặc tả lát 32 | — | `allocation/ExplanationService`, `ExplanationPrompt` | Đang chạy |
| BR-XP-09 | Sinh viên đang ở gửi đơn chuyển phòng kèm lý do, có thể ghi loại phòng mong muốn. Không gửi được khi còn hóa đơn quá hạn, đang có đơn chưa xong, hoặc đã gia hạn kỳ sau. Quản lý chỉ xếp được giường không đắt hơn loại đã xin (không ghi loại thì không đắt hơn phòng hiện tại). Quản lý phải lập biên bản phòng cũ ngay khi duyệt: món Tốt lúc nhận phòng mà nay hỏng hoặc mất thì ra hóa đơn bồi thường hạn 14 ngày, sổ tài sản cập nhật theo. Món dùng chung chia đều cho người đang ở phòng cũ và ra hóa đơn ngay; phần này không khiếu nại được trên hệ thống. Sinh viên khai biên bản nhận phòng cho giường mới nếu quản lý chưa lập. Hoán đổi giường và nút Đổi phòng trực tiếp của quản lý chưa có bước kiểm phòng cũ. | CampusStay: đặc tả 22/12/2026 đổi phòng §4, bổ sung kiểm phòng cũ 24/12/2026 | `CHECKIN_REPORT_HOURS` | `roomchange/RoomChangeService`, `selfservice/DamageChargeService` | Đang chạy |
| BR-XP-10 | Hai sinh viên hoán đổi giường khi hai phòng khác nhau, cùng giới tính và cùng giá trong kỳ; bạn được mời phải đồng ý trong hạn, rồi quản lý duyệt. Mỗi người gửi tối đa 5 lời mời trong 24 giờ. Hai lượt ở đổi cùng lúc, không phát sinh tiền. | CampusStay: đặc tả 22/12/2026 đổi phòng §4 | `ROOM_SWAP_INVITE_DAYS` | `RoomChangeService`, `StayService.swap` | Đang chạy |

## Nhận phòng, trả phòng, biên bản, mã cửa, ở quá hạn (`NP`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-NP-01 | Được nhận phòng từ `CHECKIN_EARLY_DAYS` ngày trước ngày vào ở (đợt 1 là ngày bắt đầu kỳ, đợt 2 là ngày vào ở của đợt), khi kỳ đang mở hoặc đang diễn ra. | FPT: Cẩm nang (nhận phòng theo lịch) · CampusStay: đặc tả lát 7 | `CHECKIN_EARLY_DAYS` | `StayService.requireCheckInAllowed` | Đang chạy |
| BR-NP-02 | Quá `NO_SHOW_DAYS` ngày từ ngày vào ở mà chưa nhận phòng thì là không đến; giường được trả lại. Có giường sau ngày vào ở thì đếm từ ngày có giường. Được duyệt nhận phòng muộn thì hạn là ngày được duyệt (BR-NP-13). Hạn luôn trước ngày kết thúc kỳ. | CampusStay: đặc tả lát 7 §6 | `NO_SHOW_DAYS` | `operations/NoShowJob`, `StayService.noShow` | Đang chạy |
| BR-NP-03 | Nhận phòng và trả phòng đều có biên bản tình trạng tài sản, gồm các món trong sổ của giường và phòng đó (BR-TS-03). Tự lập thì cần ít nhất `MIN_OVERVIEW_PHOTOS` ảnh toàn cảnh. Ảnh chụp trong app bằng mã chụp dùng một lần, hết hạn sau `CAPTURE_TOKEN_MINUTES` phút. | FPT: Cẩm nang (bàn giao tài sản) · CampusStay: đặc tả lát 13, lát 17 | `MIN_OVERVIEW_PHOTOS`, `CAPTURE_TOKEN_MINUTES` | `operations/InspectionService`, `selfservice/CaptureService` | Đang chạy |
| BR-NP-04 | Sinh viên tự nhận phòng thì có `CHECKIN_REPORT_HOURS` giờ để nộp biên bản; quá hạn thì biên bản tự chốt theo tình trạng đang ghi trong sổ tài sản: món đã hỏng từ trước vẫn ghi hỏng, sinh viên không phải đền. | CampusStay: đặc tả lát 13 §5.3 | `CHECKIN_REPORT_HOURS` | `selfservice/CheckInReportJob` | Đang chạy |
| BR-NP-05 | Mỗi phòng có mã cửa, lưu mã hóa. Chỉ người đang ở phòng thấy mã. Mã không bao giờ vào nhật ký, log hay thông báo đẩy. | CampusStay: đặc tả lát 13 §3 | — | `selfservice/DoorCodeService`, `DoorCodeCipher` | Đang chạy |
| BR-NP-06 | Sau mỗi lượt trả phòng, hoặc nhận phòng khi phòng chưa có mã, nhân viên có việc kiểm phòng và đổi mã cửa, hạn `CHECKOUT_TASK_HOURS` giờ. | CampusStay: đặc tả lát 13 | `CHECKOUT_TASK_HOURS` | `selfservice/StaffTaskService` | Đang chạy |
| BR-NP-07 | Trả phòng: nhân viên kiểm phòng, gửi bảng kê. Sinh viên có `DISPUTE_HOURS` giờ để đồng ý hoặc khiếu nại; hết hạn không phản hồi thì tự quyết toán theo bảng kê. | CampusStay: đặc tả lát 13 §6, lát 14 §4 | `DISPUTE_HOURS` | `selfservice/CheckoutReviewService`, `SettlementDueJob` | Đang chạy |
| BR-NP-08 | Quá `OVERSTAY_GRACE_HOURS` giờ sau ngày kết thúc kỳ mà chưa trả phòng (và không gia hạn đúng giường) thì đơn thành "Quá hạn trả phòng", được nhắc mỗi ngày. | FPT: Cẩm nang (trả phòng khi hết kỳ) · CampusStay: đặc tả lát 14 §5 | `OVERSTAY_GRACE_HOURS` | `selfservice/OverstayJob`, `MoneyPolicy.graceDay` | Đang chạy |
| BR-NP-09 | Tiền ở quá hạn mỗi ngày = giá phòng kỳ ÷ số ngày của kỳ × `OVERSTAY_RATE`, làm tròn xuống tới nghìn. | CampusStay: đặc tả lát 14 §5.3 | `OVERSTAY_RATE` | `MoneyPolicy.overstay` | Đang chạy |
| BR-NP-10 | Gia hạn đúng giường thì không phải trả phòng: từ ngày bắt đầu kỳ mới, đơn cũ tự trả và đơn mới tự nhận, không biên bản, không quyết toán. | CampusStay: đặc tả lát 7 §5 | — | `operations/RolloverJob` | Đang chạy |
| BR-NP-11 | Sinh viên chuyển sang bảo lưu hoặc thôi học mà còn giữ giường thì phải rời; nhân viên thấy họ trong danh sách buộc trả phòng. Danh sách này còn có người quá hạn rời theo quyết định (BR-CD-05). | FPT: Cẩm nang | — | `StayService.forcedLeave`, `forcedCheckouts` | Đang chạy |
| BR-NP-12 | Khi trả phòng, nợ của sinh viên thành **hóa đơn**, tiền trường nợ vào **Cần hoàn**; hai chiều không bù trừ. Hóa đơn điện nước, chênh lệch giá đang mở giữ nguyên. Điện nước không tính lúc trả phòng từ lát 24 (BR-DN-06). | BA 13/12/2026: spec gđ1 §4.1 | — | `StayService.plan`, `apply` | Đang chạy |
| BR-NP-13 | Sinh viên có giường chưa nhận, còn trong hạn, được xin nhận phòng muộn một lần mỗi kỳ; cán bộ ghi hộ được. Ngày đến không quá `LATE_CHECKIN_MAX_DAYS` ngày sau hạn và trước ngày kết thúc kỳ. Chỉ quản lý duyệt hoặc từ chối (có lý do); quyết định là cuối cùng. Đang chờ duyệt thì giường được giữ tới hết ngày xin. Tiền phòng không giảm. | CampusStay: spec 2026-12-23 dang-ky-dot-2 §5 | `LATE_CHECKIN_MAX_DAYS` | `operations/LateCheckInService`, `StayService.LOST_SQL` | Đang chạy |

## Bồi thường, chia tiền đồ dùng chung, khiếu nại (`BT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-BT-01 | Tài sản tốt lúc nhận mà hỏng hoặc mất lúc trả thì bồi thường theo giá đền trong danh mục tài sản. Chỉ tính các món trong sổ của giường và phòng đó. | FPT: Cẩm nang (hư hỏng lập biên bản bồi thường) | — | `StayService.plan`, `InspectionItemService` | Đang chạy |
| BR-BT-02 | Nhân viên sửa tiền bồi thường khác mức hệ thống tính thì bắt buộc ghi lý do, và sinh viên thấy lý do trên bảng kê. | CampusStay: đặc tả lát 7 §8.2 · biên bản phiên bản 2 lỗi 59 | — | `StayService.plan` (`DAMAGE_REASON_REQUIRED`), `CheckoutReviewService.forStudent` (`damageReason`) | Đang chạy |
| BR-BT-03 | Đồ dùng chung của phòng hỏng thì chia cho những người cùng ở, theo phần dư lớn nhất tới nghìn đồng. Người cùng phòng được báo phần của mình và hạn khiếu nại. | CampusStay: đặc tả lát 14 §3 | — | `selfservice/DamageChargeService`, `DamageSplit` | Đang chạy |
| BR-BT-04 | Sinh viên khiếu nại bảng kê hoặc phần chia của mình, kèm lý do ít nhất 20 ký tự. Quản lý quyết từng khoản: giữ, giảm, miễn, có ghi lý do (không đòi số ký tự tối thiểu); quyết định là cuối cùng. | CampusStay: đặc tả lát 14 §4 · BA 15/12/2026: PR #51 (A1) | — | `selfservice/DisputeService` | Đang chạy |
| BR-BT-05 | Khiếu nại có so ảnh biên bản nhận và trả, kèm mã băm và giờ chụp của từng ảnh. | CampusStay: đặc tả lát 14 §4.2 | — | `DisputeService` | Đang chạy |
| BR-BT-06 | Sinh viên đã rời KTX (không còn đơn giữ giường) mà còn hóa đơn quá hạn: gửi một thông báo đẩy và một email nhắc, rồi 30 ngày một lần, tới khi trả xong hoặc quản lý KTX xóa nợ có ghi lý do (ít nhất 20 ký tự). Xóa nợ: chưa trả thì hủy hóa đơn; trả một phần thì hóa đơn giảm bằng số đã trả, không hoàn. | BA 13/12/2026: spec gđ1 §4.1 | — | `DebtReminderJob`, `InvoiceService.writeOff` | Đang chạy |

## Hoàn tiền, số tài khoản nhận hoàn (`HOAN`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-HOAN-01 | Tiền phòng hoàn khi rời trước hạn tính theo số ngày còn lại của kỳ: giá × ngày còn lại ÷ tổng ngày × tỷ lệ, làm tròn xuống tới nghìn. Người đợt 2 rời trước ngày vào ở thì tính từ ngày vào ở, nên không hoàn quá số đã trả. Chênh lệch giá khi đổi phòng cũng vậy. | CampusStay: đặc tả lát 7 §7 | — | `MoneyPolicy.prorata`, `remaining` | Đang chạy |
| BR-HOAN-02 | **Đã bỏ (lát 23).** Một tỷ lệ `REFUND_PERCENT_LEAVE` (mặc định 50%) cho mọi lý do rời giữa kỳ, kể cả buộc rời vì bảo lưu, thôi học. | CampusStay: đặc tả lát 7 §7 | — (đã xóa) | — | Đã bỏ (lát 23) |
| BR-HOAN-03 | Sinh viên tự xin rời, kể cả bảo lưu hoặc thôi học: hoàn 0% (cấu hình). Luồng tự động khi chuyển sang bảo lưu, thôi học dùng dòng này. | FPT: Cẩm nang (hủy giữa kỳ không hoàn phí) · BA 13/12/2026: spec gđ1 §4.3 | `REFUND_PERCENT_VOLUNTARY` | `StayService.plan`, `forcedLeave`, `LeaveReason` | Đang chạy |
| BR-HOAN-04 | Bị kỷ luật, chấm dứt dịch vụ KTX: hoàn 0% (cấu hình). | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.3 | `REFUND_PERCENT_DISCIPLINE` | `StayService.plan`, `LeaveReason` | Đang chạy |
| BR-HOAN-05 | Lý do khách quan từ phía nhà trường (đóng phòng, sửa chữa…): hoàn 100% số ngày chưa ở (cấu hình). | FPT: QĐ tài chính 2022–2023 · BA 13/12/2026: spec gđ1 §4.3 | `REFUND_PERCENT_SCHOOL` | `StayService.plan`, `LeaveReason` | Đang chạy |
| BR-HOAN-06 | Không đến nhận phòng: hoàn 0% tiền phòng (của đợt 2 là tiền tính từ ngày vào ở). | BA 13/12/2026: spec gđ1 §4.3 · CampusStay: đặc tả lát 7 §6 | `REFUND_PERCENT_NO_SHOW` | `StayService.noShow`, `leaveUnused` | Đang chạy |
| BR-HOAN-07 | Nhân viên bắt buộc chọn lý do rời (BR-HOAN-03 tới 05) khi cho rời; lý do ghi vào bảng kê, quyết toán và nhật ký kiểm toán. Có quyết định buộc rời thì lý do lấy từ quyết định (BR-CD-04). | BA 13/12/2026: spec gđ1 §4.3 | — | `StayService`, `LeaveReason`, `AuditService` | Đang chạy |
| BR-HOAN-08 | **Đã bỏ (lát 23).** Cọc được hoàn khi rời KTX sau khi trừ hư hỏng, ở quá hạn và nợ điện nước; hủy đơn hoặc không đến nhận phòng thì cọc hoàn đủ nếu không còn đơn nào khác cần. | CampusStay: đặc tả lát 7, lát 9 §6, lát 14 | — (đã xóa) | — | Đã bỏ (lát 23) |
| BR-HOAN-09 | Sinh viên tự nhập số tài khoản nhận hoàn. Nhật ký chỉ giữ số đã che. Số tài khoản khóa khi có khoản đã nằm trong file chuyển tiền quản lý KTX xuất mà chưa ghi "Đã hoàn". Màn tiến độ hoàn chỉ hỏi số tài khoản khi còn khoản cần chuyển. Quản lý KTX ghi **Ngân hàng trả lại** thì khoản về chờ chuyển và số tài khoản mở khóa. | CampusStay: đặc tả lát 14 §6.1 · biên bản phiên bản 2 lỗi 60, 73, 82 | — | `refund/RefundAccountService`, `AccountMask`, `RefundService.queueCsv`, `RefundService.bounce`, `SelfStayService.refundProgress` | Đang chạy |
| BR-HOAN-10 | Sinh viên theo dõi được tiến độ từng khoản hoàn: tạo lúc nào, đã chuyển lúc nào, mã tham chiếu. | CampusStay: đặc tả lát 14 §6.2 | — | `SelfStayService`, `RefundService.forStudent` | Đang chạy |
| BR-HOAN-11 | Hoàn tiền là ghi nhận việc đã chuyển ngoài hệ thống. Mỗi khoản chỉ ghi "Đã hoàn" một lần, với ngày và mã tham chiếu. | CampusStay: đặc tả lát 4, lát 7 | — | `RefundService.markRefunded`, `AdminPaymentController` | Đang chạy |
| BR-HOAN-12 | Ngày hoàn không được sau ngày hôm nay. | CampusStay: biên bản phiên bản 2 lỗi 25, senior đề xuất | — | `RefundService.markRefunded`, `PaymentService.markRefunded` | Đang chạy |

## Điện nước (`DN`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-DN-01 | Nhân viên nhập chỉ số công tơ mỗi phòng mỗi tháng, trên màn hoặc bằng CSV. Một file lỗi một dòng thì không ghi dòng nào. Chỉ số tháng trước tự điền từ lần nhập trước. Sửa được chỉ số tháng cũ tới khi kỳ phát hành; chỉ số đầu tháng sau đổi theo. | CampusStay: đặc tả lát 8 §3 · BA 14/12/2026: spec lát 24 | — | `utility/ReadingService` | Đang chạy |
| BR-DN-02 | Định mức tính cho cả phòng mỗi kỳ: 200 số điện và 12 khối nước, là cấu hình theo loại phòng, không phụ thuộc số người ở. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | `room_types.elec_quota_kwh_per_room_term`, `water_quota_m3_per_room_term` | `utility/UtilitySplit`, `UtilityService` | Đang chạy |
| BR-DN-03 | Điện và nước tính riêng, phần dư của điện không bù cho nước và ngược lại. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | — | `UtilitySplit` | Đang chạy |
| BR-DN-04 | Đơn giá phần vượt: 2.500 ₫ một số điện, 10.000 ₫ một khối nước. Đợt tính đã phát hành giữ đơn giá lúc phát hành. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | `ELEC_PRICE_PER_KWH`, `WATER_PRICE_PER_M3` | `UtilityService` | Đang chạy |
| BR-DN-05 | Phần vượt chia theo số đêm ở thực tế của từng người trong cả kỳ; có cấu hình để chuyển về chia đều như FPT. | BA 13/12/2026: spec gđ1 §4.2 (chọn B) | `UTILITY_SPLIT_MODE` (`NIGHTS`, `EQUAL`) | `UtilitySplit` | Đang chạy |
| BR-DN-06 | Thu điện nước một lần sau khi kỳ kết thúc (tháng cuối của kỳ đã hết): mở đợt tính, xem trước, phát hành. Người rời giữa kỳ cũng nhận hóa đơn lúc đó, theo số đêm đã ở; bảng kê trả phòng ghi "Điện nước tính sau khi kết thúc kỳ". Áp dụng từ Fall2026 (BA 14/12/2026). | BA 13/12/2026: spec gđ1 §4.2 · BA 14/12/2026: spec lát 24 | `UTILITY_DUE_DAYS` | `utility/UtilityRunService`, `UtilityService` | Đang chạy |
| BR-DN-07 | Phòng đã ngừng dùng giữa kỳ mà còn đêm ở vẫn phải nhập được chỉ số. | BA 13/12/2026: spec gđ1 §4.2 | — | `ReadingService` | Đang chạy |
| BR-DN-08 | Chỉ số mới nhỏ hơn chỉ số cũ thì từ chối. Mức dùng gấp 5 lần trung bình ba tháng trước thì cảnh báo. | CampusStay: đặc tả lát 8 §3.2 | — | `ReadingService` (`ANOMALY_FACTOR`) | Đang chạy |

## Điểm uy tín (`UT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-UT-01 | Mỗi sinh viên có một điểm uy tín: `CREDIT_START` trừ tổng điểm trừ của các vi phạm chưa hủy. Điểm tính mỗi lần cần, không lưu; được phép âm. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.5 · BA 14/12/2026: spec lát 25 | `CREDIT_START` (mặc định 100, BA 14/12/2026) | `credit/CreditService.score` | Đang chạy |
| BR-UT-02 | Quản lý KTX ghi vi phạm: ngày (không sau hôm nay), nội dung (10–500 ký tự), số điểm trừ (1–100). Nhân viên KTX chỉ xem. Sinh viên nhận thông báo trong app. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.5 · BA 14/12/2026: spec lát 25 | — | `CreditService.record` | Đang chạy |
| BR-UT-03 | Hủy một vi phạm thì bắt buộc ghi lý do; vi phạm đã hủy vẫn hiện, không sửa được. Mọi lần ghi và hủy đi qua nhật ký kiểm toán (`CREDIT_VIOLATION_RECORD`, `CREDIT_VIOLATION_CANCEL`). | BA 13/12/2026: spec gđ1 §4.5 | — | `CreditService.cancel` | Đang chạy |
| BR-UT-04 | Sinh viên xem điểm và danh sách vi phạm của mình trên web và app (từ 1.3.0), qua API `/api/v1/me/credit`. | BA 13/12/2026: spec gđ1 §4.5 | — | `CreditController`, web trang chủ sinh viên | Đang chạy |
| BR-UT-05 | Tạo đơn gia hạn hoặc đơn mới mà điểm dưới `CREDIT_MIN_TO_REGISTER` thì bị từ chối (`CREDIT_TOO_LOW`), báo rõ lý do ngay trên màn đăng ký. Đúng bằng mức tối thiểu thì vẫn đăng ký được. Đơn đã tạo trước đó không bị hủy. | FPT: Cẩm nang (điểm uy tín là tiêu chí xét ở kỳ sau) · BA 13/12/2026: spec gđ1 §4.5 | `CREDIT_MIN_TO_REGISTER` (mặc định 50, BA 14/12/2026) | `RegistrationService.create` | Đang chạy |

## Tài khoản, quyền, đăng nhập (`TK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TK-01 | Có bốn vai trò: sinh viên, nhân viên KTX, quản lý KTX, quản trị. Mỗi API chỉ mở cho vai trò cần nó. | CampusStay: thiết kế 1.0 | — | `auth/Role`, `auth/SecurityConfig` | Đang chạy |
| BR-TK-02 | Sinh viên đăng nhập bằng MSSV và mã OTP 6 số gửi email trường. Mã sống 5 phút, sai 5 lần thì hết hiệu lực, gửi lại cách nhau 60 giây, tối đa 5 mã một giờ. Câu trả lời không để lộ MSSV có tồn tại hay không. | CampusStay: đặc tả lát 2 | — (cấu hình kỹ thuật `app.otp`) | `auth/OtpService` | Đang chạy |
| BR-TK-03 | Nhân viên đăng nhập bằng email và mật khẩu. Phiên web sống 8 giờ, phiên app sinh viên 30 ngày. Khóa tài khoản thì có tác dụng ngay. Khóa, mở khóa, đổi vai trò, đổi mật khẩu, đăng xuất mọi máy làm mọi token cũ hết hiệu lực. | CampusStay: thiết kế 1.0, đặc tả lát 16, đặc tả lát 22 | — (cấu hình kỹ thuật `app.jwt`) | `auth/AuthService`, `JwtService`, `SecurityConfig` | Đang chạy |
| BR-TK-04 | Mỗi nhân viên có tài khoản riêng. Quản trị tạo tài khoản, gán vai trò, khóa, đặt lại mật khẩu; mỗi người tự đổi mật khẩu. Mật khẩu tạm gửi email, sống 72 giờ, lần đầu đăng nhập phải đổi. Không xóa tài khoản; luôn còn ít nhất một quản trị đang mở. | BA 13/12/2026: spec gđ1 §2 mục tiêu 4, đặc tả lát 22 | — (cấu hình kỹ thuật `app.accounts`) | `auth/AccountService`, `auth/BootstrapAdmin` | Đang chạy |
| BR-TK-05 | MSSV theo định dạng `STUDENT_CODE_PATTERN`. Khi khớp dạng 2 chữ + 2 số thì tự suy ra ngành và khóa. | FPT: dạng MSSV · CampusStay: đặc tả lát 2 | `STUDENT_CODE_PATTERN` | `student/StudentCodes` | Đang chạy |
| BR-TK-06 | Sinh viên nhập từ file CSV hoặc Excel, tối đa 5.000 dòng một lần. | CampusStay: đặc tả lát 2 | — | `student/StudentImportService` | Đang chạy |
| BR-TK-07 | Mỗi tham số nghiệp vụ là một mục trong `SettingKey`; màn Cấu hình chỉ sửa giá trị trong khoảng cho phép. | CampusStay: thiết kế 1.0 | Mọi mục `SettingKey` | `settings/SettingsService` | Đang chạy |

## Quyền riêng tư (`RT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-RT-01 | Sinh viên thấy thông báo về dữ liệu cá nhân trong Hồ sơ và bấm "Tôi đã đọc"; hệ thống nhớ phiên bản và lúc đọc. Thông báo có bản mới thì hỏi đọc lại. Chưa đọc không chặn việc gì. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.1 | — | `privacy/PrivacyService` | Đang chạy |
| BR-RT-02 | Sinh viên tải được dữ liệu của chính mình thành một tệp. Tệp không có tên cán bộ và không có dữ liệu của sinh viên khác; ảnh chỉ ghi mã và ngày. Mỗi lần tải ghi nhật ký. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.2 | — | `privacy/PersonalDataExport` | Đang chạy |
| BR-RT-03 | Sinh viên xin xóa dữ liệu; mỗi lúc một yêu cầu. Chỉ quản lý KTX duyệt hoặc từ chối (từ chối phải có lý do), đã quyết định thì không đổi. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.3 | — | `PrivacyService.request`, `approve`, `reject` | Đang chạy |
| BR-RT-04 | Chưa gửi và chưa duyệt được khi còn: lượt ở, đơn đang xử lý, hóa đơn nợ, khoản KTX chưa hoàn, báo đã chuyển khoản đang chờ, khiếu nại hoặc bồi thường chưa xong, kỳ đã ở chưa chốt điện nước. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.3 và kế hoạch | — | `privacy/ErasureBlockers` | Đang chạy |
| BR-RT-05 | Duyệt là ẩn danh, không hoàn tác: xóa họ tên, email, khảo sát, số tài khoản, thông báo, thiết bị, tên người thân đã đăng ký; khóa tài khoản. Giữ MSSV, giới tính, khóa, ngành, chứng từ tiền, lượt ở, các đơn, ảnh và nhật ký. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.3 | — | `PrivacyService.approve` | Đang chạy |
| BR-RT-06 | Hồ sơ đã ẩn danh không sửa được, và lệnh nhập danh sách bỏ qua dòng của người đó. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.3 | — | `StudentService.update`, `StudentImportService` | Đang chạy |
| BR-RT-07 | Số tài khoản nhận hoàn tự xóa sau `REFUND_ACCOUNT_KEEP_DAYS` ngày kể từ lần hoàn cuối hoặc lần sửa cuối, khi sinh viên không còn ở và không còn khoản nào chờ hoàn. | Leader 23/12/2026: đặc tả quyen-rieng-tu §5.4 | `REFUND_ACCOUNT_KEEP_DAYS` | `privacy/RefundAccountPurgeJob` | Đang chạy |

## Bảng tin (`TB`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TB-01 | Quản lý KTX đăng tin cho mọi sinh viên, sinh viên đang ở, hoặc sinh viên đang ở các tòa được chọn; có thể ghim và đặt ngày hết hạn. Tin đã đăng không sửa được: muốn sửa thì gỡ và đăng tin mới. | CampusStay: đặc tả 22/12/2026 bảng tin §4 | — | `announcement/AnnouncementService` | Đang chạy |
| BR-TB-02 | Sinh viên thấy tin nào là xét lúc xem, theo lượt ở hiện tại (đang ở hoặc quá hạn trả phòng). Tin hiện đến hết ngày hết hạn, giờ Việt Nam. Gỡ tin thì sinh viên không còn thấy ngay. | CampusStay: đặc tả 22/12/2026 bảng tin §4 | — | `AnnouncementService.AUDIENCE` | Đang chạy |
| BR-TB-03 | Lúc đăng, tin được đẩy tới điện thoại của sinh viên trong nhóm nhận có tài khoản còn mở. Ghim và gỡ không đẩy; gỡ không thu hồi được thông báo đã đẩy. Sinh viên mở tin thì tính là đã đọc, quản lý chỉ thấy số người đã đọc. | CampusStay: đặc tả 22/12/2026 bảng tin §4 | — | `AnnouncementService.phoneOwners`, `NotificationService.pushOnly` | Đang chạy |

## Chấm dứt ở giữa kỳ (`CD`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-CD-01 | Quản lý KTX ra quyết định buộc rời với sinh viên đang ở, chọn lý do kỷ luật hoặc từ phía nhà trường, ghi chú 10–500 ký tự và hạn rời từ hôm nay tới ngày kết thúc kỳ. Mỗi lượt ở có tối đa một quyết định đang hiệu lực. Sinh viên được báo ngay. Quyết định không tự trừ điểm uy tín. | CampusStay: đặc tả 22/12/2026 chấm dứt giữa kỳ §4 (Leader chốt 22/12/2026) | — | `termination/TerminationService.create` | Đang chạy |
| BR-CD-02 | Ra quyết định thì mọi đơn kỳ sau của sinh viên bị hủy: trả giường, hủy hóa đơn, tiền đã trả vào danh sách hoàn. Hủy quyết định không khôi phục đơn. Tiền về trễ cho đơn kỳ sau thì hoàn, không giữ chỗ lại. | CampusStay: đặc tả 22/12/2026 chấm dứt giữa kỳ §4 (Leader chốt 22/12/2026) | — | `RegistrationService.cancelLaterTerms`, `settleLate` | Đang chạy |
| BR-CD-03 | Khi quyết định còn hiệu lực, sinh viên không đăng ký, gia hạn, đổi phòng, hoán đổi giường, và nhân viên không chuyển giường cho sinh viên đó. | CampusStay: đặc tả 22/12/2026 chấm dứt giữa kỳ §4 (Leader chốt 22/12/2026) | — | `StayService.requireNoTermination` | Đang chạy |
| BR-CD-04 | Trả phòng khi có quyết định thì lý do rời lấy từ quyết định, không ai chọn lý do khác được. Tiền hoàn theo BR-HOAN-03 tới 05. | CampusStay: đặc tả 22/12/2026 chấm dứt giữa kỳ §4 (Leader chốt 22/12/2026) | — | `StayService.leaveReason` | Đang chạy |
| BR-CD-05 | Qua hạn rời mà chưa trả phòng thì sinh viên được nhắc mỗi ngày một lần và vào danh sách buộc trả phòng ở Quầy KTX; hệ thống không tự trả phòng. Quản lý hủy được quyết định, kèm lý do, tới trước khi sinh viên trả phòng. | CampusStay: đặc tả 22/12/2026 chấm dứt giữa kỳ §4 (Leader chốt 22/12/2026) | — | `TerminationReminderJob`, `StayService.forcedCheckouts`, `TerminationService.cancel` | Đang chạy |

## Tài sản phòng (`TS`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TS-01 | Mỗi loại phòng có danh sách món chuẩn do Quản lý KTX chọn từ danh mục tài sản. Phòng và giường tạo mới có sẵn các món này. Đổi danh sách không đổi phòng đang có; muốn áp dụng thì bấm bổ sung, chỉ thêm món còn thiếu, không bỏ món nào. | CampusStay: đặc tả 22/12/2026 tài sản phòng §4 (Leader chốt 22/12/2026) | — | `asset/RoomAssetService.setTypeItems`, `applyType`, `fill` | Đang chạy |
| BR-TS-02 | Mỗi món trong phòng là một dòng có mã `TS-000000`: đồ cá nhân theo giường, đồ dùng chung theo phòng. Quản lý KTX thêm và bỏ món; nhân viên đổi tình trạng kèm lý do. Bỏ món vẫn giữ lịch sử. | CampusStay: đặc tả 22/12/2026 tài sản phòng §4 (Leader chốt 22/12/2026) | — | `asset/RoomAssetService` | Đang chạy |
| BR-TS-03 | Biên bản nhận và trả phòng hỏi đúng các món đang có của giường và phòng đó, không hỏi cả danh mục. | CampusStay: đặc tả 22/12/2026 tài sản phòng §4 (Leader chốt 22/12/2026) | — | `RoomAssetService.recordItems`, `InspectionService.items` | Đang chạy |
| BR-TS-04 | Biên bản nhân viên lập hoặc xác nhận thì cập nhật tình trạng món trong sổ. Biên bản nhận phòng sinh viên tự nộp chỉ ghi thêm hư hỏng, không đưa món đang hỏng về Tốt: món đó được ghi hỏng từ trước trong biên bản nên không phải đền. Biên bản trả phòng sinh viên tự nộp chưa đổi sổ, chờ nhân viên xác nhận. | CampusStay: đặc tả 22/12/2026 tài sản phòng §4 (Leader chốt 22/12/2026) | — | `RoomAssetService.applyRecord` | Đang chạy |
| BR-TS-05 | Sinh viên báo sửa chữa có thể chọn món bị hỏng của giường hoặc phòng mình, không bắt buộc. Chọn món thì loại hư hỏng tự điền theo nhóm của món, sinh viên vẫn đổi được. Gửi phiếu và nhận việc chưa đổi sổ. Người giữ phiếu hoặc quản lý tới xem rồi bấm Xác nhận hỏng thì món đang Tốt thành Hỏng; bấm Không hỏng kèm lý do thì phiếu bị hủy, sổ giữ nguyên. Hai việc này không bắt buộc, sửa được ngay thì đánh dấu đã sửa xong. Đánh dấu đã sửa xong thì món về Tốt; sinh viên báo chưa xong thì món về Hỏng. Hủy hoặc tự đóng phiếu không đổi sổ. | CampusStay: đặc tả 22/12/2026 tài sản phòng §4 (Leader chốt 22/12/2026) | — | `maintenance/MaintenanceService.tellRegister`, `confirmDamage`, `notDamaged`, `categoryOf` | Đang chạy |

## Kiểm tra phòng định kỳ (`KT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-KT-01 | Quản lý KTX lập lịch kiểm tra theo tòa và nhóm phòng (tất cả, đang có người, trống), một lần hoặc lặp hằng tuần, hằng tháng, mỗi kỳ. Tới ngày thì đợt kiểm tự mở, chốt danh sách phòng lúc mở. Đợt trước của lịch chưa gửi kết quả thì bỏ qua lượt đó; lịch một lần thì lùi tới khi đợt trước gửi xong. | CampusStay: đặc tả 23/12/2026 kiểm tra phòng §4 (Leader chốt 23/12/2026) | — | `roomcheck/CheckScheduleService`, `CheckDates`, `RoomCheckJob` | Đang chạy |
| BR-KT-02 | Sinh viên trong các phòng sắp kiểm được báo trước 1 ngày. Lịch lập, sửa hoặc chạy lại để bắt đầu ngay ngày mai thì báo ngay khi lưu. Đổi nhóm phòng, số ngày, hoặc đợt mở trễ hơn ngày đã báo thì báo lại. | CampusStay: đặc tả 23/12/2026 kiểm tra phòng §4 (Leader chốt 23/12/2026) | — | `CheckScheduleService`, `RoomCheckJob` | Đang chạy |
| BR-KT-03 | Cán bộ kiểm từng phòng theo sổ tài sản, chỉ sửa món khác sổ. Món mới hỏng hoặc mất phải có ghi chú. Sổ đổi, hoặc người khác vừa lưu phòng đó, thì không lưu đè, phải xem lại. | CampusStay: đặc tả 23/12/2026 kiểm tra phòng §4 (Leader chốt 23/12/2026) | — | `CheckRunService.save` | Đang chạy |
| BR-KT-04 | Lưu phòng thì tình trạng món được ghi ngay vào sổ, và món hỏng, mất chưa có phiếu đang mở thì hệ thống mở một phiếu sửa chữa không có người báo. Món có phiếu đang chờ sinh viên xác nhận mà vẫn hỏng thì phiếu đó quay lại Đang xử lý. Phiếu này đóng ngay khi đánh dấu đã sửa xong, không chờ sinh viên xác nhận. | CampusStay: đặc tả 23/12/2026 kiểm tra phòng §4 (Leader chốt 23/12/2026) | — | `CheckRunService.save`, `maintenance/MaintenanceService.openByStaff` | Đang chạy |
| BR-KT-05 | Gửi kết quả khi còn phòng chưa kiểm hoặc không vào được thì phải xác nhận; các phòng đó sang một đợt kiểm bù 3 ngày. Đợt kiểm bù không sinh thêm đợt bù. Đợt đã gửi không sửa được. Đợt kiểm không tính tiền ai; bồi thường vẫn theo biên bản trả phòng. | CampusStay: đặc tả 23/12/2026 kiểm tra phòng §4 (Leader chốt 23/12/2026) | — | `CheckRunService.submit` | Đang chạy |

## Ngày gia đình (`GD`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-GD-01 | Chỉ quản lý KTX công bố ngày gia đình, cho một hoặc nhiều tòa, chia khung giờ có số khách tối đa. Tạo là công bố, không sửa được; hủy phải có lý do, và không hủy được khi đã có khách vào hoặc khung cuối đã qua. | Leader 23/12/2026: đặc tả ngay-gia-dinh §5.1 | — | `FamilyDayService` | Đang chạy |
| BR-GD-02 | Sinh viên đang ở các tòa đó đăng ký người thân cho một khung giờ, trong hạn và trong số chỗ còn lại, được nhận ngay. Phải có ít nhất một người từ 18 tuổi, tính theo năm sinh. Hủy được trước khi khung bắt đầu và khi chưa có ai vào. | Leader 23/12/2026: đặc tả ngay-gia-dinh §5.2 | — | `StudentFamilyDayService` | Đang chạy |
| BR-GD-03 | Quầy kiểm giấy tờ rồi mới ghi khách vào, từ 15 phút trước khung giờ tới khi khung kết thúc. Mỗi khách vào một lần; ghi nhầm thì hoàn tác. Ghi ra được bất cứ lúc nào. Sinh viên đã rời KTX thì không nhận khách. | Leader 23/12/2026: đặc tả ngay-gia-dinh §5.3 | — | `GuestDeskService` | Đang chạy |
| BR-GD-04 | Khách còn ở trong 15 phút sau khi khung kết thúc thì sinh viên được nhắc một lần. Không trừ điểm uy tín. | Leader 23/12/2026: đặc tả ngay-gia-dinh §5.4 | — | `GuestOverdueJob` | Đang chạy |
| BR-GD-05 | Chỉ giữ họ tên, quan hệ, năm sinh của khách; tự xóa sau `GUEST_KEEP_DAYS` ngày kể từ ngày gia đình, và xóa ngay khi sinh viên được ẩn danh. Tên khách không vào nhật ký hay thông báo. Giờ vào, ra được giữ để đếm. | Leader 23/12/2026: đặc tả ngay-gia-dinh §5.6 | `GUEST_KEEP_DAYS` (90) | `GuestPurgeJob`, `PrivacyService.approve` | Đang chạy |

## Nhân viên theo khu, lịch trực (`NV`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-NV-01 | Quản lý KTX gán tòa cho cán bộ hoặc quản lý KTX; một người nhiều tòa, một tòa nhiều người. Tòa không phải là quyền: ai cũng nhận, giao, sửa được phiếu của mọi tòa như trước. Tòa ngừng dùng thì không gán thêm được, người đã có thì giữ. | Leader 23/12/2026: đặc tả nhan-vien-theo-khu §5.1 | — | `staffing/StaffingService.setBuildings` | Đang chạy |
| BR-NV-02 | Mỗi người có một mẫu tuần gồm các ca (thứ, giờ bắt đầu, giờ kết thúc; kết thúc sớm hơn bắt đầu là ca qua đêm). Lưu mẫu có hiệu lực từ thứ Hai tuần này, tuần đã qua giữ nguyên. Quản lý sửa riêng được từng tuần chưa qua, để trống là nghỉ cả tuần, có thể trở về mẫu. | Leader 23/12/2026: đặc tả §5.2, kế hoạch quyết định 1 | — | `StaffingService`, `staffing/StaffRoster.effective` | Đang chạy |
| BR-NV-03 | Ca của một người không chồng giờ nhau, kể cả đêm Chủ nhật với sáng thứ Hai, và tuần sửa riêng với tuần trước, tuần sau. Ca có giờ bắt đầu bằng giờ kết thúc bị từ chối; tối đa 21 ca một tuần. | Leader 23/12/2026: đặc tả §5.2, kế hoạch quyết định 2, 3 | — | `staffing/Shifts` | Đang chạy |
| BR-NV-04 | Đang trực là giờ máy chủ (giờ Việt Nam) nằm trong một ca, từ đúng giờ bắt đầu tới trước giờ kết thúc; ca qua đêm của tuần trước vẫn tính sang thứ Hai. | Leader 23/12/2026: đặc tả §5.2.6 | — | `Shifts.onDuty`, `StaffRoster.onDuty` | Đang chạy |
| BR-NV-05 | Mỗi phút, phiếu sửa chữa Chờ xử lý chưa ai giữ được giao cho người của tòa đó đang trực và giữ ít phiếu chưa xong nhất (bằng nhau thì theo mã tài khoản); khẩn trước, cũ trước. Phiếu vẫn ở Chờ xử lý, sinh viên không được báo và không thấy người giữ cho tới khi có người bấm Nhận. Không ai trực thì phiếu chờ ca sau. Phiếu đã giao không tự chuyển giữa các ca. | Leader 23/12/2026: đặc tả §5.3, kế hoạch quyết định 4 | — | `maintenance/TicketQueue.assignWaiting`, `MaintenanceAssignJob` | Đang chạy |
| BR-NV-06 | Người giữ bị khóa tài khoản, mất cả hai vai trò KTX, hoặc bị bỏ khỏi tòa: phiếu chưa sửa xong của họ (ở tòa đó) về Chờ xử lý, không người giữ, không báo sinh viên. Khóa tài khoản không xóa tòa và ca. | Leader 23/12/2026: đặc tả §5.4.1, kế hoạch quyết định 6, 7 | — | `TicketQueue.release`, `auth/AccountService` | Đang chạy |
| BR-NV-07 | Quản lý chuyển một lần mọi phiếu chưa sửa xong của một người sang người khác đang hoạt động, giữ nguyên trạng thái, hoặc trả hết về hàng chờ; hết hoặc không gì. Được cả khi người đó đã bị khóa. | Leader 23/12/2026: đặc tả §5.4.2, kế hoạch quyết định 7, 8 | — | `TicketQueue.transfer` | Đang chạy |
| BR-NV-08 | Sinh viên hoặc đợt kiểm tra phòng báo "chưa sửa xong" mà người giữ không còn làm được (bị khóa, hoặc không còn vai trò cán bộ, quản lý KTX, quản trị) thì phiếu về hàng chờ. Đã rời tòa nhưng còn làm thì phiếu vẫn về người đó. | Leader 23/12/2026: đặc tả §5.4.3, kế hoạch quyết định 5 | — | `MaintenanceService.reopen`, `reopenOrOpenByStaff` | Đang chạy |
| BR-NV-09 | Gán tòa, sửa ca, đưa tuần về mẫu, tự giao, trả phiếu và chuyển việc đều ghi nhật ký; tự giao ghi người làm là hệ thống. | Leader 23/12/2026: đặc tả §5.6 | — | `StaffingService`, `TicketQueue` | Đang chạy |

## Dự báo kỳ tới (`DB`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-DB-01 | Lịch sử một kỳ là số giường, số người đã ở và số người gia hạn theo loại phòng và giới tính. Người đã ở là sinh viên có ngày nhận phòng trong kỳ, đếm một lần ở phòng cuối; trạng thái booking không tính. Kỳ không có đơn đăng ký nào thì gia hạn là "không rõ", không phải 0. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.1, kế hoạch quyết định 1, 2 | — | `forecast/TermHistory` | Đang chạy |
| BR-DB-02 | Số giường của kỳ được chụp lại lúc kỳ sang CLOSED. Kỳ đóng trước khi có bản chụp thì dùng số giường hiện tại và màn hình ghi rõ. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.1, kế hoạch quyết định 9, 10 | — | `TermHistory.snapshotBeds`, `inventory/TermService.changeStatus` | Đang chạy |
| BR-DB-03 | Quản lý KTX nhập tay số tổng hợp của kỳ đã kết thúc và chưa có trong hệ thống, bắt buộc ghi nguồn. Gia hạn không lớn hơn người ở, người ở không quá 2 lần số giường. Thêm, sửa, xóa đều ghi nhật ký. Kỳ đó về sau có trong hệ thống thì số của hệ thống được dùng. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.1, kế hoạch quyết định 14 | — | `forecast/PastTermService` | Đang chạy |
| BR-DB-04 | Kỳ được dự báo là kỳ Nháp hoặc Mở gần nhất bắt đầu sau hôm nay. Dự báo tính lại mỗi lần xem, không lưu. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.2 | — | `forecast/ForecastService` | Đang chạy |
| BR-DB-05 | Một chỉ số lấy theo kỳ cùng mùa năm trước khi có từ 3 kỳ có số liệu và có đúng kỳ đó; còn lại lấy trung bình tối đa 3 kỳ gần nhất. Không nhân hệ số tăng trưởng. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.2, kế hoạch quyết định 4 | — | `forecast/Forecaster` | Đang chạy |
| BR-DB-06 | Số người ở = người đã ở kỳ liền trước × tỉ lệ gia hạn + người mới. Chưa hết đợt thì lấy số lớn hơn giữa dự báo và số đơn đã trả tiền của từng loại phòng; hết đợt thì lấy đúng số đơn đã trả tiền. Không vượt số giường, phần vượt ghi "Thiếu N chỗ". | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.2, kế hoạch quyết định 5 đến 8 | — | `Forecaster` | Đang chạy |
| BR-DB-07 | Tin cậy "Trung bình" khi cả gia hạn và người mới lấy theo cùng mùa, còn lại "Thấp"; không có mức "Cao". Công thức tự chấm từng kỳ cũ chỉ bằng số liệu trước kỳ đó. Khoảng dự báo chỉ hiện khi chấm được từ 3 kỳ. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.2, kế hoạch quyết định 11 | — | `Forecaster.check`, `ForecastService` | Đang chạy |
| BR-DB-08 | Tiền phòng dự kiến = số người ở dự báo × giá phòng của kỳ đó. Loại phòng chưa có giá không được tính và được nêu tên. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.2 | — | `ForecastService` | Đang chạy |
| BR-DB-09 | AI chỉ viết nhận xét từ số tổng hợp, không tính số. Không gửi tên, MSSV, email, mã, số phòng hay ghi chú nguồn. Nhận xét có một con số không nằm trong dữ liệu gửi đi thì bỏ cả nhận xét. Cùng số liệu thì dùng lại lời đã lưu. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.3 | — | `forecast/ForecastComment`, `ai/SavedAnswers` | Đang chạy |
| BR-DB-10 | Chỉ quản lý KTX xem dự báo và sửa số liệu kỳ cũ. | Leader 23/12/2026: đặc tả du-bao-ky-toi §5.4 | — | `ForecastController`, `AdminPastTermController` | Đang chạy |

## Nhật ký kiểm toán (`NK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-NK-01 | Mỗi việc nhạy cảm ghi một dòng nhật ký: ai, lúc nào (giờ thật), trước và sau. Dòng ghi cùng giao dịch với việc đó. | CampusStay: đặc tả lát 13 §3.4, lát 15 §3 | — | `audit/AuditService` | Đang chạy |
| BR-NK-02 | Các dòng nối thành chuỗi băm. Không ai tự thêm hay xóa dòng. | CampusStay: đặc tả lát 15 §3 | — | `AuditService` | Đang chạy |
| BR-NK-03 | Kiểm tra toàn vẹn hằng ngày và khi bấm nút: phát hiện dòng bị sửa, chuỗi bị đứt, ảnh biên bản bị sửa hoặc mất. | CampusStay: đặc tả lát 15 §5 | — | `audit/AuditCheckService`, `AuditCheckJob` | Đang chạy |
| BR-NK-04 | Không đưa mã cửa, số tài khoản đầy đủ và tên chủ tài khoản vào nhật ký. Dòng cũ trước 23/12/2026 có thể còn tên chủ tài khoản. | CampusStay: đặc tả lát 13, lát 14 · Leader 23/12/2026 | — | `DoorCodeService`, `RefundAccountService.masked` | Đang chạy |
