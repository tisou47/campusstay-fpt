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
| BR-KY-02 | Ngày kết thúc kỳ là ngày 30 tháng cuối kỳ: Spring 30/4, Summer 30/8, Fall 30/12. **Hiện tại:** ngày do nhân viên nhập, dữ liệu mẫu chưa theo mốc này. **Sau lát 26:** dữ liệu mẫu và hướng dẫn mở kỳ theo mốc này. Code không đổi. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.4 | — | `backend/src/main/resources/db/demo/R__demo_data.sql`, hướng dẫn mở kỳ | Đổi ở lát 26 |
| BR-KY-03 | Đợt gia hạn và hạn hủy đơn kỳ sau đóng ngày 20 tháng cuối kỳ. **Hiện tại:** mốc do nhân viên nhập. **Sau lát 26:** dữ liệu mẫu và hướng dẫn theo ngày 20. | BA 13/12/2026: spec gđ1 §4.4 | — | `AcademicTerm.renewalCloseAt` | Đổi ở lát 26 |
| BR-KY-04 | Mỗi kỳ có bốn mốc: mở và đóng gia hạn, mở và đóng đăng ký mới. Đợt gia hạn đi trước đợt đăng ký mới. Kỳ chỉ mở đăng ký khi đủ bốn mốc. | CampusStay: đặc tả lát 1, lát 3 | — | `TermService`, `RegistrationService.phase` | Đang chạy |
| BR-KY-05 | Trạng thái kỳ chỉ đi tiến: Nháp → Mở → Đang diễn ra (từ ngày bắt đầu) → Đã đóng (sau ngày kết thúc). Mở kỳ là việc của quản lý; hai bước sau do tác vụ hằng ngày. | CampusStay: đặc tả lát 1, lát 5 §5.2 | — | `jobs/TermStatusJob` | Đang chạy |
| BR-KY-06 | Giờ nghiệp vụ (giờ demo) tách khỏi giờ thật. Đăng nhập, OTP, nhật ký kiểm toán luôn dùng giờ thật. | CampusStay: đặc tả lát 5 | — | `common/BusinessClock`, `jobs/DemoClockService` | Đang chạy |

## Đăng ký, gia hạn, nhóm bạn, giữ chỗ (`DK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-DK-01 | Chỉ sinh viên đang học (theo hệ thống đào tạo) được đăng ký hoặc gia hạn. | FPT: Cẩm nang | — | `RegistrationService.eligible` | Đang chạy |
| BR-DK-02 | Mỗi sinh viên có tối đa một đơn đang hoạt động trong một kỳ. Sau lát 26: đơn trả trễ đã hoàn toàn bộ tiền không còn tính là đang hoạt động. | CampusStay: đặc tả lát 3; BA 13/12/2026: mục 65 | — | `RegistrationService.create`, chỉ mục duy nhất ở `V4__registration.sql` | Đổi ở lát 26 |
| BR-DK-03 | Gia hạn chỉ dành cho người có phòng ở kỳ liền trước, và giữ đúng giường cũ. Giường cũ không còn dùng được (bảo trì, đổi giới tính, loại phòng không mở…) thì báo rõ lý do; người đó được đăng ký mới cùng loại phòng ngay trong đợt gia hạn. | FPT: Cẩm nang (gia hạn trước kỳ mới) · CampusStay: đặc tả lát 3 | — | `RegistrationService.createRenewal`, `renewalInfo` | Đang chạy |
| BR-DK-04 | Suất theo từng loại phòng và giới tính = giường đang dùng − giường đã có người − đơn đang giữ chỗ − đơn đã trả chờ xếp. Không bán vượt suất. | CampusStay: đặc tả lát 3 | — | `registration/QuotaService` | Đang chạy |
| BR-DK-05 | Đăng ký xong thì đơn giữ chỗ trong `HOLD_HOURS` giờ chờ thanh toán. Quá hạn thì đơn hết hạn và trả suất. | CampusStay: đặc tả lát 3, lát 5 §5.1 | `HOLD_HOURS` | `RegistrationService.expireLapsed`, `jobs/ExpireHoldsJob` | Đang chạy |
| BR-DK-06 | Sinh viên tự hủy được đơn chưa thanh toán. Đơn đã thanh toán chờ xếp phòng chỉ quản lý hủy, phải ghi lý do, và tiền đã trả vào Cần hoàn. | CampusStay: đặc tả lát 3, lát 4 | — | `RegistrationService.cancelByStudent`, `cancelByManager` | Đang chạy |
| BR-DK-07 | Sinh viên đăng ký mới có thể lập nhóm bạn cùng phòng bằng mã 6 ký tự. Nhóm cùng kỳ, cùng loại phòng, cùng giới tính, không quá số giường của phòng. Sai mã quá 10 lần một giờ thì bị chặn. | CampusStay: đặc tả lát 3 | — | `registration/GroupService`, `GroupCodeGuard` | Đang chạy |
| BR-DK-08 | Sinh viên làm khảo sát thói quen sinh hoạt để ghép phòng. | CampusStay: đặc tả lát 2, lát 6 | — | `student/SurveyService` | Đang chạy |

## Thanh toán, hóa đơn, webhook (`TT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TT-01 | Đơn đăng ký sinh ra một hóa đơn tiền phòng trọn kỳ, theo giá của kỳ tại lúc đăng ký. | FPT: Cẩm nang (thu trọn gói theo kỳ) | — | `InvoiceService.createForApplication` | Đang chạy |
| BR-TT-02 | **Bỏ ở lát 23.** Hóa đơn đăng ký đầu tiên có thêm dòng cọc `DEPOSIT_AMOUNT`, thu một lần, giữ qua các kỳ, quyết toán khi rời KTX. | CampusStay: đặc tả lát 4, lát 7 §7 | `DEPOSIT_AMOUNT` | `InvoiceService.createForApplication`, `PaymentService.holdDeposit`, `StayService.settleDeposit` | Bỏ ở lát 23 |
| BR-TT-03 | Không thu tiền cọc. **Hiện tại:** có thu (BR-TT-02). **Sau lát 23:** hóa đơn đăng ký chỉ có tiền phòng. Cọc đã thu chuyển thành khoản Cần hoàn nguyên số. Các trường cọc trong API vẫn trả về, luôn bằng 0. | FPT: Cẩm nang (không thu cọc riêng) · BA 13/12/2026: spec gđ1 §4.1 | — | `InvoiceService`, migration lát 23 | Đổi ở lát 23 |
| BR-TT-04 | Sinh viên trả bằng chuyển khoản VietQR vào tài khoản của KTX. Nội dung chuyển khoản chứa mã hóa đơn. | CampusStay: đặc tả lát 4 | `BANK_BIN`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME` | `payment/PaymentService`, `SepayAdapter` | Đang chạy |
| BR-TT-05 | Ngân hàng báo qua webhook SePay có khóa bí mật. Một giao dịch chỉ được ghi một lần. Không khớp được hóa đơn thì kế toán ghép tay. | CampusStay: đặc tả lát 4 | — | `payment/WebhookController`, `PaymentService.match` | Đang chạy |
| BR-TT-06 | Trả thiếu: hóa đơn "trả một phần", chờ phần còn lại. Trả thừa: phần thừa vào Cần hoàn. Trả cho hóa đơn đã đủ hoặc đã hủy: hoàn toàn bộ. | CampusStay: đặc tả lát 4 §5 | — | `PaymentService.apply` | Đang chạy |
| BR-TT-07 | Trả đủ sau hạn giữ chỗ: còn suất (gia hạn thì giường cũ còn trống) thì khôi phục đơn như trả đúng hạn; hết suất thì hủy hóa đơn và hoàn toàn bộ. | CampusStay: đặc tả lát 4 §5, lát 11 (BA 5.1 A) | — | `RegistrationService.settleLate` | Đang chạy |
| BR-TT-08 | Khoản phải hoàn nằm ở danh sách **Cần hoàn**. Kế toán chuyển tiền ngoài hệ thống rồi ghi "Đã hoàn" kèm ngày và mã tham chiếu. Hệ thống không tự chuyển tiền. | CampusStay: đặc tả lát 4, lát 14 §6 | — | `operations/RefundService`, `payment/AdminPaymentController` | Đang chạy |
| BR-TT-09 | Hóa đơn phát sinh khi ở (bồi thường, ở quá hạn, chênh lệch giá) có hạn trả 14 ngày. Hóa đơn điện nước có hạn `UTILITY_DUE_DAYS` ngày. | CampusStay: đặc tả lát 7, lát 8, lát 14 | `UTILITY_DUE_DAYS` | `InvoiceService.createCharge`, `createUtility` | Đang chạy |
| BR-TT-10 | Bản demo có nút giả lập chuyển khoản. Bản thật không có. | CampusStay: đặc tả lát 4 | — | `payment/DemoPaymentController` | Đang chạy |

## Xếp phòng, đổi phòng (`XP`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-XP-01 | Xếp phòng theo từng cụm loại phòng × giới tính. Ai trả tiền trước được xếp trước. Nhóm bạn vào chung một phòng; nhóm lớn hơn phòng thì không xếp. | CampusStay: đặc tả lát 6 §4 | — | `allocation/Allocator` | Đang chạy |
| BR-XP-02 | Người lẻ được ghép theo điểm hợp nhau: thói quen sinh hoạt, cùng khóa, cùng ngành, theo ba trọng số có tổng 100. | CampusStay: đặc tả lát 6 | `MATCH_WEIGHT_LIFESTYLE`, `MATCH_WEIGHT_COHORT`, `MATCH_WEIGHT_MAJOR` | `allocation/Compatibility`, `Weights` | Đang chạy |
| BR-XP-03 | Xếp phòng đi hai bước: xem trước rồi chốt. Dữ liệu đổi sau lúc xem trước thì bản xem trước hết hiệu lực, phải chạy lại. | CampusStay: đặc tả lát 6 §5 | — | `allocation/AllocationService` | Đang chạy |
| BR-XP-04 | Nhân viên xếp tay được một đơn chờ vào một giường trống cùng cụm. | CampusStay: đặc tả lát 6 | — | `AllocationService.assign` | Đang chạy |
| BR-XP-05 | Đổi phòng do nhân viên làm, phải ghi lý do, chỉ trong kỳ đang mở hoặc đang diễn ra. Giường mới phải cùng giới tính và còn trống. | CampusStay: đặc tả lát 7 §8.1 | — | `StayService.transfer` | Đang chạy |
| BR-XP-06 | Đổi sang loại phòng khác giá: `PRORATA` thì thu thêm hoặc hoàn phần chênh theo số ngày còn lại; `NONE` thì không tính. Tiền trường nợ sinh viên trước hết trừ vào hóa đơn chênh lệch sinh viên còn nợ. | CampusStay: đặc tả lát 7 §7.2, lát 11 (BA 5.2 A) | `ROOM_DIFF_MODE` | `MoneyPolicy.roomDiff`, `StayService.offsetRoomDiff` | Đang chạy |
| BR-XP-07 | Trạng thái đơn còn giữ giường lấy từ một danh sách chung. | CampusStay: đặc tả lát 13 | — | `registration/BookingStatuses` | Đang chạy |

## Nhận phòng, trả phòng, biên bản, mã cửa, ở quá hạn (`NP`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-NP-01 | Được nhận phòng từ `CHECKIN_EARLY_DAYS` ngày trước ngày bắt đầu kỳ, khi kỳ đang mở hoặc đang diễn ra. | FPT: Cẩm nang (nhận phòng theo lịch) · CampusStay: đặc tả lát 7 | `CHECKIN_EARLY_DAYS` | `StayService.requireCheckInAllowed` | Đang chạy |
| BR-NP-02 | Quá `NO_SHOW_DAYS` ngày từ ngày bắt đầu kỳ mà chưa nhận phòng thì là không đến; giường được trả lại. | CampusStay: đặc tả lát 7 §6 | `NO_SHOW_DAYS` | `operations/NoShowJob`, `StayService.noShow` | Đang chạy |
| BR-NP-03 | Nhận phòng và trả phòng đều có biên bản tình trạng tài sản. Tự lập thì cần ít nhất `MIN_OVERVIEW_PHOTOS` ảnh toàn cảnh. Ảnh chụp trong app bằng mã chụp dùng một lần, hết hạn sau `CAPTURE_TOKEN_MINUTES` phút. | FPT: Cẩm nang (bàn giao tài sản) · CampusStay: đặc tả lát 13, lát 17 | `MIN_OVERVIEW_PHOTOS`, `CAPTURE_TOKEN_MINUTES` | `operations/InspectionService`, `selfservice/CaptureService` | Đang chạy |
| BR-NP-04 | Sinh viên tự nhận phòng thì có `CHECKIN_REPORT_HOURS` giờ để nộp biên bản; quá hạn thì biên bản tự chốt với mọi mục Tốt. | CampusStay: đặc tả lát 13 §5.3 | `CHECKIN_REPORT_HOURS` | `selfservice/CheckInReportJob` | Đang chạy |
| BR-NP-05 | Mỗi phòng có mã cửa, lưu mã hóa. Chỉ người đang ở phòng thấy mã. Mã không bao giờ vào nhật ký, log hay thông báo đẩy. | CampusStay: đặc tả lát 13 §3 | — | `selfservice/DoorCodeService`, `DoorCodeCipher` | Đang chạy |
| BR-NP-06 | Sau mỗi lượt trả phòng, hoặc nhận phòng khi phòng chưa có mã, nhân viên có việc kiểm phòng và đổi mã cửa, hạn `CHECKOUT_TASK_HOURS` giờ. | CampusStay: đặc tả lát 13 | `CHECKOUT_TASK_HOURS` | `selfservice/StaffTaskService` | Đang chạy |
| BR-NP-07 | Trả phòng: nhân viên kiểm phòng, gửi bảng kê. Sinh viên có `DISPUTE_HOURS` giờ để đồng ý hoặc khiếu nại; hết hạn không phản hồi thì tự quyết toán theo bảng kê. | CampusStay: đặc tả lát 13 §6, lát 14 §4 | `DISPUTE_HOURS` | `selfservice/CheckoutReviewService`, `SettlementDueJob` | Đang chạy |
| BR-NP-08 | Quá `OVERSTAY_GRACE_HOURS` giờ sau ngày kết thúc kỳ mà chưa trả phòng (và không gia hạn đúng giường) thì đơn thành "Quá hạn trả phòng", được nhắc mỗi ngày. | FPT: Cẩm nang (trả phòng khi hết kỳ) · CampusStay: đặc tả lát 14 §5 | `OVERSTAY_GRACE_HOURS` | `selfservice/OverstayJob`, `MoneyPolicy.graceDay` | Đang chạy |
| BR-NP-09 | Tiền ở quá hạn mỗi ngày = giá phòng kỳ ÷ số ngày của kỳ × `OVERSTAY_RATE`, làm tròn xuống tới nghìn. | CampusStay: đặc tả lát 14 §5.3 | `OVERSTAY_RATE` | `MoneyPolicy.overstay` | Đang chạy |
| BR-NP-10 | Gia hạn đúng giường thì không phải trả phòng: từ ngày bắt đầu kỳ mới, đơn cũ tự trả và đơn mới tự nhận, không biên bản, không quyết toán. | CampusStay: đặc tả lát 7 §5 | — | `operations/RolloverJob` | Đang chạy |
| BR-NP-11 | Sinh viên chuyển sang bảo lưu hoặc thôi học mà còn giữ giường thì phải rời; nhân viên thấy họ trong danh sách buộc trả phòng. | FPT: Cẩm nang | — | `StayService.forcedLeave`, `forcedCheckouts` | Đang chạy |
| BR-NP-12 | Khi trả phòng, nợ của sinh viên thành **hóa đơn**, tiền trường nợ vào **Cần hoàn**; hai chiều không bù trừ. **Hiện tại:** cọc trả trước hư hỏng, rồi ở quá hạn, rồi nợ điện nước và chênh lệch giá; phần thiếu mới thành hóa đơn, phần dư hoàn lại. **Sau lát 23:** không còn cọc, mọi khoản nợ thành hóa đơn. Điện nước không tính lúc trả phòng từ lát 24 (BR-DN-06). | BA 13/12/2026: spec gđ1 §4.1 | — | `StayService.plan`, `apply`, `payUtility` | Đổi ở lát 23 |

## Bồi thường, chia tiền đồ dùng chung, khiếu nại (`BT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-BT-01 | Tài sản tốt lúc nhận mà hỏng hoặc mất lúc trả thì bồi thường theo giá đền trong danh mục tài sản. | FPT: Cẩm nang (hư hỏng lập biên bản bồi thường) | — | `StayService.plan`, `InspectionItemService` | Đang chạy |
| BR-BT-02 | Nhân viên sửa tiền bồi thường khác mức hệ thống tính thì bắt buộc ghi lý do, và sinh viên thấy lý do trên bảng kê. **Hiện tại:** bắt buộc ghi, nhưng sinh viên chỉ thấy trong ghi chú sau khi quyết toán (lỗi 59). **Sau lát 23:** lý do có trên bảng kê. | CampusStay: đặc tả lát 7 §8.2 · biên bản phiên bản 2 lỗi 59 | — | `StayService.plan` (`DAMAGE_REASON_REQUIRED`), `CheckoutReviewService.forStudent` | Đổi ở lát 23 |
| BR-BT-03 | Đồ dùng chung của phòng hỏng thì chia cho những người cùng ở, theo phần dư lớn nhất tới nghìn đồng. Người cùng phòng được báo phần của mình và hạn khiếu nại. | CampusStay: đặc tả lát 14 §3 | — | `selfservice/DamageChargeService`, `DamageSplit` | Đang chạy |
| BR-BT-04 | Sinh viên khiếu nại bảng kê hoặc phần chia của mình. Quản lý quyết từng khoản: giữ, giảm, miễn; lý do ít nhất 20 ký tự; quyết định là cuối cùng. | CampusStay: đặc tả lát 14 §4 | — | `selfservice/DisputeService` | Đang chạy |
| BR-BT-05 | Khiếu nại có so ảnh biên bản nhận và trả, kèm mã băm và giờ chụp của từng ảnh. | CampusStay: đặc tả lát 14 §4.2 | — | `DisputeService` | Đang chạy |
| BR-BT-06 | Sinh viên đã rời KTX mà còn nợ: mỗi tháng gửi một thông báo đẩy và một email nhắc, tới khi trả xong hoặc kế toán xóa nợ có ghi lý do. | BA 13/12/2026: spec gđ1 §4.1 | — | Chưa có. Lát 23 | Thêm ở lát 23 |

## Hoàn tiền, số tài khoản nhận hoàn (`HOAN`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-HOAN-01 | Tiền phòng hoàn khi rời trước hạn tính theo số ngày còn lại của kỳ: giá × ngày còn lại ÷ tổng ngày × tỷ lệ, làm tròn xuống tới nghìn. | CampusStay: đặc tả lát 7 §7 | — | `MoneyPolicy.prorata`, `remaining` | Đang chạy |
| BR-HOAN-02 | **Bỏ ở lát 23.** Một tỷ lệ `REFUND_PERCENT_LEAVE` (mặc định 50%) cho mọi lý do rời giữa kỳ, kể cả buộc rời vì bảo lưu, thôi học. | CampusStay: đặc tả lát 7 §7 | `REFUND_PERCENT_LEAVE` | `StayService.plan`, `forcedLeave` | Bỏ ở lát 23 |
| BR-HOAN-03 | Sinh viên tự xin rời, kể cả bảo lưu hoặc thôi học: hoàn 0%. **Hiện tại:** 50% (BR-HOAN-02). **Sau lát 23:** 0%, là cấu hình. Luồng tự động khi chuyển sang bảo lưu, thôi học dùng dòng này. | FPT: Cẩm nang (hủy giữa kỳ không hoàn phí) · BA 13/12/2026: spec gđ1 §4.3 | `REFUND_PERCENT_LEAVE` (thay ở lát 23) | `StayService.plan`, `forcedLeave` | Đổi ở lát 23 |
| BR-HOAN-04 | Bị kỷ luật, chấm dứt dịch vụ KTX: hoàn 0%. **Hiện tại:** không có lý do này, dùng 50%. **Sau lát 23:** 0%, là cấu hình. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.3 | — (thêm ở lát 23) | `StayService.plan` | Đổi ở lát 23 |
| BR-HOAN-05 | Lý do khách quan từ phía nhà trường (đóng phòng, sửa chữa…): hoàn 100% số ngày chưa ở. **Hiện tại:** không có lý do này, dùng 50%. **Sau lát 23:** 100%, là cấu hình. | FPT: QĐ tài chính 2022–2023 · BA 13/12/2026: spec gđ1 §4.3 | — (thêm ở lát 23) | `StayService.plan` | Đổi ở lát 23 |
| BR-HOAN-06 | Không đến nhận phòng: hoàn 0% tiền phòng. | BA 13/12/2026: spec gđ1 §4.3 · CampusStay: đặc tả lát 7 §6 | `REFUND_PERCENT_NO_SHOW` | `StayService.noShow`, `leaveUnused` | Đang chạy |
| BR-HOAN-07 | Nhân viên chọn lý do rời khi cho rời; lý do ghi vào nhật ký kiểm toán. **Hiện tại:** không chọn lý do. **Sau lát 23:** bắt buộc chọn một trong các lý do BR-HOAN-03 tới 05. | BA 13/12/2026: spec gđ1 §4.3 | — | `StayService`, `AuditService` | Đổi ở lát 23 |
| BR-HOAN-08 | **Bỏ ở lát 23.** Cọc được hoàn khi rời KTX sau khi trừ hư hỏng, ở quá hạn và nợ điện nước; hủy đơn hoặc không đến nhận phòng thì cọc hoàn đủ nếu không còn đơn nào khác cần. | CampusStay: đặc tả lát 7, lát 9 §6, lát 14 | `DEPOSIT_AMOUNT` | `StayService.apply`, `leaveUnused`, `depositReason` | Bỏ ở lát 23 |
| BR-HOAN-09 | Sinh viên tự nhập số tài khoản nhận hoàn. Nhật ký chỉ giữ số đã che. Số tài khoản khóa không sửa được khi kế toán đang chuyển tiền hoàn. **Hiện tại:** chỉ khóa khi một lượt trả phòng có khoản đã chuyển và khoản còn chờ; bỏ cọc thì hiếm khi xảy ra (lỗi 60). **Sau lát 23:** khóa khi có khoản đã nằm trong file chuyển tiền kế toán xuất mà chưa ghi "Đã hoàn". | CampusStay: đặc tả lát 14 §6.1 | — | `refund/RefundAccountService`, `AccountMask`, `RefundService.queueCsv` | Đổi ở lát 23 |
| BR-HOAN-10 | Sinh viên theo dõi được tiến độ từng khoản hoàn: tạo lúc nào, đã chuyển lúc nào, mã tham chiếu. | CampusStay: đặc tả lát 14 §6.2 | — | `SelfStayService`, `RefundService.forStudent` | Đang chạy |
| BR-HOAN-11 | Hoàn tiền là ghi nhận việc đã chuyển ngoài hệ thống. Mỗi khoản chỉ ghi "Đã hoàn" một lần, với ngày và mã tham chiếu. | CampusStay: đặc tả lát 4, lát 7 | — | `RefundService.markRefunded`, `AdminPaymentController` | Đang chạy |
| BR-HOAN-12 | Ngày hoàn không được sau ngày hôm nay. **Hiện tại:** nhận cả ngày tương lai (lỗi 25). **Sau lát 23:** từ chối. | CampusStay: biên bản phiên bản 2 lỗi 25, senior đề xuất | — | `RefundService.markRefunded`, `PaymentService.markRefunded` | Thêm ở lát 23 |

## Điện nước (`DN`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-DN-01 | Nhân viên nhập chỉ số công tơ mỗi phòng mỗi tháng, trên màn hoặc bằng CSV. Một file lỗi một dòng thì không ghi dòng nào. Chỉ số tháng trước tự điền từ lần nhập trước. | CampusStay: đặc tả lát 8 §3 | — | `utility/ReadingService` | Đang chạy |
| BR-DN-02 | Định mức tính cho cả phòng mỗi kỳ: 200 số điện và 12 khối nước, là cấu hình theo loại phòng, không phụ thuộc số người ở. **Hiện tại:** định mức theo giường mỗi tháng. **Sau lát 24:** theo phòng mỗi kỳ. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | — (định mức nằm ở loại phòng) | `utility/UtilitySplit`, `UtilityService` | Đổi ở lát 24 |
| BR-DN-03 | Điện và nước tính riêng, phần dư của điện không bù cho nước và ngược lại. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | — | `UtilitySplit` | Đang chạy |
| BR-DN-04 | Đơn giá phần vượt: 2.500 ₫ một số điện, 10.000 ₫ một khối nước. **Hiện tại:** mặc định 3.500 ₫ và 15.000 ₫. **Sau lát 24:** mặc định theo FPT. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.2 | `ELEC_PRICE_PER_KWH`, `WATER_PRICE_PER_M3` | `UtilityService` | Đổi ở lát 24 |
| BR-DN-05 | Phần vượt chia theo số đêm ở thực tế của từng người; có cấu hình để chuyển về chia đều như FPT. **Hiện tại:** chỉ chia theo đêm, theo tháng. **Sau lát 24:** theo đêm trong cả kỳ, thêm chế độ chia đều. | BA 13/12/2026: spec gđ1 §4.2 (chọn B) | — (thêm ở lát 24) | `UtilitySplit` | Đổi ở lát 24 |
| BR-DN-06 | Thu điện nước một lần sau khi kỳ kết thúc. Người rời giữa kỳ cũng nhận hóa đơn lúc đó, theo số đêm đã ở; bảng kê trả phòng ghi "Điện nước tính sau khi kết thúc kỳ". **Hiện tại:** phát hành theo tháng (xem trước rồi phát hành), người trả phòng phải trả nợ điện nước bằng cọc. **Sau lát 24:** theo kỳ. Kỳ đang chạy lúc triển khai giữ cách tính theo tháng. | BA 13/12/2026: spec gđ1 §4.2 | `UTILITY_DUE_DAYS` | `utility/UtilityPeriodService`, `UtilityService` | Đổi ở lát 24 |
| BR-DN-07 | Phòng đã ngừng dùng giữa kỳ mà còn đêm ở vẫn phải nhập được chỉ số. | BA 13/12/2026: spec gđ1 §4.2 | — | `ReadingService` | Thêm ở lát 24 |
| BR-DN-08 | Chỉ số mới nhỏ hơn chỉ số cũ thì từ chối. Mức dùng gấp 5 lần trung bình ba tháng trước thì cảnh báo. | CampusStay: đặc tả lát 8 §3.2 | — | `ReadingService` (`ANOMALY_FACTOR`) | Đang chạy |

## Điểm uy tín (`UT`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-UT-01 | Mỗi sinh viên có một điểm uy tín, bắt đầu bằng `CREDIT_START`. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.5 | `CREDIT_START` (thêm ở lát 25) | Chưa có | Thêm ở lát 25 |
| BR-UT-02 | Quản lý KTX ghi vi phạm: ngày, nội dung, số điểm trừ. | FPT: Cẩm nang · BA 13/12/2026: spec gđ1 §4.5 | — | Chưa có | Thêm ở lát 25 |
| BR-UT-03 | Hủy một vi phạm thì bắt buộc ghi lý do. Mọi lần ghi và hủy đi qua nhật ký kiểm toán. | BA 13/12/2026: spec gđ1 §4.5 | — | Chưa có | Thêm ở lát 25 |
| BR-UT-04 | Sinh viên xem điểm và danh sách vi phạm của mình trên web và app. | BA 13/12/2026: spec gđ1 §4.5 | — | Chưa có (chỉ thêm API) | Thêm ở lát 25 |
| BR-UT-05 | Tạo đơn gia hạn hoặc đơn mới mà điểm dưới `CREDIT_MIN_TO_REGISTER` thì bị từ chối, báo rõ lý do. Đơn đã tạo trước đó không bị hủy. | FPT: Cẩm nang (điểm uy tín là tiêu chí xét ở kỳ sau) · BA 13/12/2026: spec gđ1 §4.5 | `CREDIT_MIN_TO_REGISTER` (thêm ở lát 25) | `RegistrationService.create` | Thêm ở lát 25 |

## Tài khoản, quyền, đăng nhập (`TK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-TK-01 | Có năm vai trò: sinh viên, nhân viên KTX, quản lý KTX, kế toán, quản trị. Mỗi API chỉ mở cho vai trò cần nó. | CampusStay: thiết kế 1.0 | — | `auth/Role`, `auth/SecurityConfig` | Đang chạy |
| BR-TK-02 | Sinh viên đăng nhập bằng MSSV và mã OTP 6 số gửi email trường. Mã sống 5 phút, sai 5 lần thì hết hiệu lực, gửi lại cách nhau 60 giây, tối đa 5 mã một giờ. Câu trả lời không để lộ MSSV có tồn tại hay không. | CampusStay: đặc tả lát 2 | — (cấu hình kỹ thuật `app.otp`) | `auth/OtpService` | Đang chạy |
| BR-TK-03 | Nhân viên đăng nhập bằng email và mật khẩu. Phiên web sống 8 giờ, phiên app sinh viên 30 ngày. Khóa tài khoản thì có tác dụng ngay. Khóa, mở khóa, đổi vai trò, đổi mật khẩu, đăng xuất mọi máy làm mọi token cũ hết hiệu lực. | CampusStay: thiết kế 1.0, đặc tả lát 16, đặc tả lát 22 | — (cấu hình kỹ thuật `app.jwt`) | `auth/AuthService`, `JwtService`, `SecurityConfig` | Đang chạy |
| BR-TK-04 | Mỗi nhân viên có tài khoản riêng. Quản trị tạo tài khoản, gán vai trò, khóa, đặt lại mật khẩu; mỗi người tự đổi mật khẩu. Mật khẩu tạm gửi email, sống 72 giờ, lần đầu đăng nhập phải đổi. Không xóa tài khoản; luôn còn ít nhất một quản trị đang mở. | BA 13/12/2026: spec gđ1 §2 mục tiêu 4, đặc tả lát 22 | — (cấu hình kỹ thuật `app.accounts`) | `auth/AccountService`, `auth/BootstrapAdmin` | Đang chạy |
| BR-TK-05 | MSSV theo định dạng `STUDENT_CODE_PATTERN`. Khi khớp dạng 2 chữ + 2 số thì tự suy ra ngành và khóa. | FPT: dạng MSSV · CampusStay: đặc tả lát 2 | `STUDENT_CODE_PATTERN` | `student/StudentCodes` | Đang chạy |
| BR-TK-06 | Sinh viên nhập từ file CSV hoặc Excel, tối đa 5.000 dòng một lần. | CampusStay: đặc tả lát 2 | — | `student/StudentImportService` | Đang chạy |
| BR-TK-07 | Mỗi tham số nghiệp vụ là một mục trong `SettingKey`; màn Cấu hình chỉ sửa giá trị trong khoảng cho phép. | CampusStay: thiết kế 1.0 | Mọi mục `SettingKey` | `settings/SettingsService` | Đang chạy |

## Nhật ký kiểm toán (`NK`)

| Mã | Quy tắc | Nguồn | Cấu hình | Code | Trạng thái |
|---|---|---|---|---|---|
| BR-NK-01 | Mỗi việc nhạy cảm ghi một dòng nhật ký: ai, lúc nào (giờ thật), trước và sau. Dòng ghi cùng giao dịch với việc đó. | CampusStay: đặc tả lát 13 §3.4, lát 15 §3 | — | `audit/AuditService` | Đang chạy |
| BR-NK-02 | Các dòng nối thành chuỗi băm. Không ai tự thêm hay xóa dòng. | CampusStay: đặc tả lát 15 §3 | — | `AuditService` | Đang chạy |
| BR-NK-03 | Kiểm tra toàn vẹn hằng ngày và khi bấm nút: phát hiện dòng bị sửa, chuỗi bị đứt, ảnh biên bản bị sửa hoặc mất. | CampusStay: đặc tả lát 15 §5 | — | `audit/AuditCheckService`, `AuditCheckJob` | Đang chạy |
| BR-NK-04 | Không đưa mã cửa và số tài khoản đầy đủ vào nhật ký. | CampusStay: đặc tả lát 13, lát 14 | — | `DoorCodeService`, `RefundAccountService.masked` | Đang chạy |
