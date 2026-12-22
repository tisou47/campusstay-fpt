# Module quyền riêng tư (dữ liệu của tôi, yêu cầu xóa, hạn giữ) — thiết kế

Ngày 23/12/2026. Nhánh `claude/quyen-rieng-tu`. **Leader đã duyệt hướng B ngày 23/12/2026**, gồm: giữ MSSV, giới tính, khóa, ngành sau khi ẩn danh; giữ ảnh; hạn 90 ngày; nhật ký `REFUND_ACCOUNT_UPDATE` thôi ghi tên chủ tài khoản. Quyết định thêm nằm ở kế hoạch cùng ngày.

## 1. Mục đích

CampusStay giữ dữ liệu cá nhân của sinh viên (họ tên, email, số tài khoản nhận hoàn, câu trả lời khảo sát, ảnh phòng, các lý do
sinh viên tự viết) nhưng chưa có chỗ nào nói giữ gì, giữ bao lâu, sinh viên xem hay xin xóa thế nào. Biên bản bàn giao 2.0
(`docs/BAN-GIAO-V2.md`, mục 6, việc 8) đã ghi: "Chưa có quy định thời gian giữ và xóa." Module này làm theo tinh thần Nghị định
13/2023/NĐ-CP: sinh viên được biết, được xem, được xin xóa, và hệ thống không giữ số tài khoản lâu hơn cần.

Đây là module 9 của kế hoạch ráp với bản draft (`tisou47/CampusStay-FPT-draft`: `PrivacyService`, `PrivacyController`,
`V122__auth_privacy.sql`, `mobile/lib/screens/privacy.dart`).

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Sinh viên đọc **thông báo về dữ liệu cá nhân** trên web và app mới, bấm "Tôi đã đọc"; hệ thống ghi phiên bản và thời điểm.
- Sinh viên **tải dữ liệu của mình** (một tệp JSON) trên web.
- Sinh viên **gửi yêu cầu xóa dữ liệu**; quản lý KTX duyệt hoặc từ chối. Duyệt thì tài khoản bị **ẩn danh**, không xóa dòng nào.
- **Hạn giữ số tài khoản nhận hoàn**: tự xóa sau một số ngày kể từ khoản hoàn cuối, khi không còn gì cần chuyển.

**Ngoài phạm vi**: xin sửa dữ liệu (họ tên, email do trường cấp qua lệnh nhập; sinh viên báo phòng đào tạo như hiện nay); xóa
hay che ảnh phòng; tự ẩn danh sinh viên đã ra trường sau N năm; xóa bản sao lưu cơ sở dữ liệu; nhật ký "ai đã xem hồ sơ"; cho
nhân viên, kế toán xin xóa dữ liệu của chính họ; trang thông báo bằng tiếng Anh; sửa nội dung thông báo trên màn quản trị.

**Không được**:
- Xóa hay sửa dòng nào của `audit_log`: chuỗi băm sẽ đứt và trigger `audit_log_no_change` chặn.
- Xóa hóa đơn, giao dịch, khoản hoàn, quyết toán, bồi thường: kế toán phải giữ.
- Xóa file ảnh đã có dòng `PHOTO_STORE`: lần kiểm tra toàn vẹn sẽ báo `MISSING`.
- Làm app 1.3.0 hỏng: mọi API cũ giữ nguyên, không API nào đòi "đã đọc thông báo" mới cho chạy.
- Lộ dữ liệu của người này cho người khác qua tệp tải về.

## 3. Hiện trạng (đọc mã ngày 23/12)

| Dữ liệu | Ở đâu | Ghi chú |
|---|---|---|
| MSSV, họ tên, email, giới tính, khóa, ngành, tình trạng học | `students` | Nhập từ trường (`StudentImportService`), sinh viên không tự sửa |
| Câu trả lời khảo sát lối sống | `students.lifestyle` | Gửi cho AI giải thích ghép phòng đã bỏ tên, MSSV (`ExplanationPrompt`) |
| Tài khoản đăng nhập | `users` (email, `enabled`, `token_version`), `otp_codes` | Sinh viên đăng nhập bằng MSSV và mã OTP gửi email |
| Số tài khoản nhận hoàn | `refund_accounts` | Giữ mãi; nhật ký chỉ ghi số đã che và **tên chủ tài khoản** |
| Mã thiết bị nhận thông báo đẩy | `device_tokens` | |
| Thông báo cá nhân | `notifications` | |
| Lý do sinh viên tự viết | sửa chữa, đổi phòng, khiếu nại, xin nhận phòng muộn | Là một phần của hồ sơ quyết định |
| Báo đã chuyển khoản (module 8) | `payment_reports`: số tiền, ngày chuyển, **mã giao dịch ngân hàng** sinh viên nhập, lý do từ chối | Gắn với hóa đơn nên giữ như chứng từ tiền; có trong tệp tải về |
| Ảnh biên bản, sửa chữa, kiểm tra phòng | đĩa (`FileStorage`), `uploaded_files` | Băm trong `audit_log` (`PHOTO_STORE`), kiểm tra hằng đêm |
| Hóa đơn, giao dịch, hoàn tiền, quyết toán | `invoices`, `payment_transactions`, `refunds`, `checkout_settlements` | Phải giữ |
| Nhật ký kiểm toán | `audit_log` | Chỉ thêm. Một số dòng có tên: `REFUND_ACCOUNT_UPDATE` (tên chủ tài khoản), `ACCOUNT_*` (email nhân viên) |

Xóa sinh viên hiện chỉ làm được khi chưa có dữ liệu nghiệp vụ (`StudentService.delete`, 409 `IN_USE`).

## 4. Cách làm

| Hướng | Nội dung | Ưu | Nhược |
|---|---|---|---|
| **A. Chỉ minh bạch** | Thông báo, tải dữ liệu, hạn giữ số tài khoản. Xin xóa thì làm ngoài hệ thống | Ít mã nhất (khoảng 1/2 của B), không đụng tài khoản | Quyền xin xóa không có trong hệ thống; quản lý phải tự sửa CSDL |
| **B. Như draft, ẩn danh khi duyệt** | A + hàng đợi yêu cầu xóa; duyệt thì ẩn danh tài khoản, giữ mọi dòng nghiệp vụ | Đủ các quyền chính; không đụng nhật ký và tiền | Phải chặn lệnh nhập ghi đè, phải chặn khi còn giường hoặc còn tiền |
| C. B + xóa ảnh theo hạn | Thêm hạn giữ ảnh; xóa file và ghi `PHOTO_PURGE`, kiểm tra toàn vẹn bỏ qua ảnh đã xóa có chủ đích | Ảnh có mặt người, đồ riêng không giữ mãi | Sửa phần kiểm tra toàn vẹn (lát 15), mất bằng chứng cho khiếu nại cũ; rủi ro lớn nhất |

**Đề nghị: B.** Lý do: draft đã có, sinh viên thấy được quyền của mình ngay trong hệ thống, và không đụng tới hai thứ khó nhất
(chuỗi băm, ảnh làm bằng chứng). C để sau, khi Leader muốn có hạn giữ ảnh.

Khác draft (người viết đề nghị, cần Leader xem):
- **Không chặn dùng hệ thống khi chưa bấm "Tôi đã đọc".** Draft bắt đồng ý lúc xác thực tài khoản. Ở đây cơ sở xử lý dữ liệu là
  hợp đồng ở KTX, không phải sự đồng ý; chặn thì app 1.3.0 không có màn đọc thông báo sẽ hỏng.
- **Phiên bản thông báo là hằng số trong mã** (`2026-12`), không phải cài đặt: chữ thông báo nằm trong mã web và app, đổi chữ
  thì đổi luôn số phiên bản trong cùng lần phát hành.
- **Từ chối ngay lúc gửi nếu còn ràng buộc** (còn giường, đơn đang chờ, hóa đơn chưa trả, khoản hoàn chưa chuyển, khiếu nại đang mở),
  kèm danh sách lý do. Draft nhận yêu cầu rồi để chờ mãi tới khi hết ràng buộc. Lúc duyệt vẫn kiểm lại.
- **Tải dữ liệu chỉ có trên web.** App chưa có gói chia sẻ tệp; thêm gói chỉ vì việc này thì không đáng.

## 5. Nghiệp vụ

### 5.1 Thông báo về dữ liệu cá nhân

1. Nội dung ngắn: giữ gì (bảng ở mục 3, viết bằng lời thường), để làm gì, ai xem (cán bộ KTX theo vai trò; kế toán thấy số tài
   khoản), giữ bao lâu, phần nào **không xóa được** (nhật ký kiểm toán, chứng từ tiền, ảnh làm bằng chứng), và cách xin xóa.
2. Web sinh viên và app mới hiện thẻ "Thông báo về dữ liệu cá nhân" cho tới khi bấm "Tôi đã đọc" phiên bản hiện tại. Không chặn
   thao tác nào khác.

### 5.2 Tải dữ liệu của tôi

Tệp `du-lieu-cua-toi.json` gồm: hồ sơ, câu trả lời khảo sát, số tài khoản nhận hoàn (đầy đủ, vì là của chính họ), đơn đăng ký,
lượt ở, hóa đơn và giao dịch, báo đã chuyển khoản, khoản hoàn, quyết toán, vi phạm, yêu cầu sửa chữa, đổi phòng, xin nhận phòng muộn, khiếu nại,
thông báo, lần đọc thông báo về dữ liệu, yêu cầu xóa. Ảnh chỉ ghi mã ảnh và ngày chụp, không kèm ảnh. Không có dòng nhật ký
kiểm toán (có tên cán bộ). Mỗi lần tải ghi nhật ký `PERSONAL_DATA_EXPORT`.

### 5.3 Yêu cầu xóa

1. Sinh viên gửi, lý do không bắt buộc (tối đa 500 ký tự). Mỗi lúc chỉ một yêu cầu đang chờ.
2. **Ràng buộc** (kiểm lúc gửi và lúc duyệt): lượt ở `ASSIGNED`, `CHECKED_IN`, `OVERSTAY`, `CHECKOUT_PENDING`, `CHECKOUT_REVIEW`;
   đơn `PENDING_PAYMENT` hoặc `PAID_WAITING_ALLOCATION`; hóa đơn còn nợ; khoản hoàn chưa chuyển; khiếu nại hay bồi thường đang mở.
   Còn ràng buộc → 409 `ERASURE_BLOCKED`, `details.reasons` là danh sách câu tiếng Việt.
3. **Quản lý KTX** duyệt hoặc từ chối. Từ chối phải có lý do (10–500 ký tự). Quyết định là cuối cùng; sinh viên gửi lại được sau khi bị từ chối.
4. **Duyệt = ẩn danh**, trong một giao dịch:
   - `students`: `full_name` = "Sinh viên đã xóa dữ liệu", `email` = `xoa-{id}@xoa.invalid`, `lifestyle` = null, `erased_at` = lúc duyệt.
     **Giữ MSSV, giới tính, khóa, ngành**(*): kế toán và trường đối chiếu chứng từ bằng MSSV.
   - `users`: `enabled` = false, `email` giống trên, tăng `token_version` (phiên đang mở bị đăng xuất).
   - Xóa `refund_accounts`, `device_tokens`, `otp_codes`, `notifications`, `privacy_notice_reads` của người đó.
   - Giữ nguyên: lượt ở, đơn, hóa đơn, giao dịch, hoàn tiền, quyết toán, bồi thường, vi phạm, các lý do tự viết, ảnh, nhật ký.
   - Ghi `PERSONAL_DATA_ERASE`, đích `STUDENT`, `after_state` chỉ có mã yêu cầu, không có tên.
5. **Lệnh nhập sinh viên bỏ qua người đã ẩn danh** (có `erased_at`), báo dòng đó là "đã xóa dữ liệu theo yêu cầu". Thiếu quy tắc này,
   lần nhập sau sẽ ghi lại tên và email.
6. Màn cán bộ hiện tên thay thế và nhãn "Đã xóa dữ liệu". Không mở lại được tài khoản đã ẩn danh.

### 5.4 Hạn giữ số tài khoản nhận hoàn

Tác vụ hằng ngày xóa `refund_accounts` của sinh viên khi: không còn lượt ở đang giữ giường, không còn khoản hoàn chưa chuyển hay
đang nằm trong tệp ngân hàng, và khoản hoàn cuối đã chuyển quá `REFUND_ACCOUNT_KEEP_DAYS` ngày (mặc định 90, từ 30 tới 3650). Ghi
`REFUND_ACCOUNT_PURGE` (đích `STUDENT`, không ghi số). Lần sau cần hoàn, hệ thống hỏi lại số tài khoản như với người chưa nhập.

| Vai trò | Quyền |
|---|---|
| `STUDENT` | Đọc thông báo, tải dữ liệu, gửi yêu cầu xóa của chính mình |
| `DORM_MANAGER` | Xem và quyết định yêu cầu xóa |
| `DORM_STAFF`, `ACCOUNTANT`, `SUPER_ADMIN` | Thấy nhãn "Đã xóa dữ liệu"; không xem hàng đợi(*) |

## 6. Kỹ thuật

### 6.1 Dữ liệu (`V36__privacy.sql`)

- `students.erased_at TIMESTAMPTZ`.
- `privacy_notice_reads`: `student_id` (FK, `ON DELETE CASCADE`), `version VARCHAR(20)`, `read_at`; khóa chính `(student_id, version)`.
- `erasure_requests`: `id`, `student_id` (FK), `reason VARCHAR(500)`, `status` (`PENDING`, `REJECTED`, `COMPLETED`), `requested_at`,
  `decided_by`, `decided_at`, `note VARCHAR(500)`; CHECK `REJECTED` thì có `note`; chỉ mục duy nhất một `PENDING` mỗi sinh viên.
- Cài đặt `REFUND_ACCOUNT_KEEP_DAYS` (INTEGER, nhóm FINANCE, 90, 30–3650).

### 6.2 Backend

- Package `privacy`: `PrivacyService`, `PrivacyController`, `ErasureBlockers` (một truy vấn đếm từng ràng buộc), `RefundAccountPurgeJob`.
- Gửi và duyệt khóa dòng `students` `FOR UPDATE` trước, cùng thứ tự với đăng ký và trả tiền, để không có đơn mới chen giữa lúc kiểm và lúc ẩn danh.
- `StudentImportService` bỏ qua dòng có `erased_at`. `OtpService` đã chỉ gửi mã cho tài khoản `enabled`, không phải sửa.
- Nhãn kiểm toán: `PERSONAL_DATA_EXPORT`, `ERASURE_REQUEST`, `ERASURE_REJECT`, `PERSONAL_DATA_ERASE`, `REFUND_ACCOUNT_PURGE`.
- Việc cần làm của quản lý: "Yêu cầu xóa dữ liệu chờ duyệt", dẫn tới `/students/erasure-requests`.

### 6.3 API (thêm mới, API cũ không đổi)

- `GET /api/v1/me/privacy` → `{noticeVersion, readVersion, readAt, erasure: {id, status, reason, requestedAt, decidedAt, note} | null, blockers: [string]}`
- `POST /api/v1/me/privacy/notice` `{version}` → 204; phiên bản cũ → 422 `NOTICE_OUTDATED`.
- `GET /api/v1/me/privacy/export` → JSON, `Content-Disposition: attachment`.
- `POST /api/v1/me/privacy/erasure` `{reason?}` → 201; 409 `ERASURE_PENDING`, 409 `ERASURE_BLOCKED`.
- `GET /api/v1/admin/erasure-requests?status=PENDING|DECIDED` → `[{id, studentId, studentCode, fullName, reason, status, requestedAt, decidedAt, decidedBy, note, blockers}]`
- `POST /api/v1/admin/erasure-requests/{id}/approve` `{note?}`, `…/{id}/reject` `{note}` → 204; 409 `ALREADY_DECIDED`, `ERASURE_BLOCKED`. Chỉ `DORM_MANAGER`.
- `StudentView` thêm `erased` (boolean).

### 6.4 Giao diện

- **Web sinh viên**, trang Hồ sơ: thẻ "Dữ liệu của tôi" gồm thông báo, nút "Tôi đã đọc", "Tải dữ liệu của tôi", "Yêu cầu xóa dữ liệu"
  (hỏi lại, nói rõ hậu quả: không đăng nhập được nữa, phần nào vẫn giữ); trạng thái yêu cầu; nếu bị chặn thì liệt kê lý do.
- **Web cán bộ**: trang "Yêu cầu xóa dữ liệu" (chờ trước, rồi đã quyết định), nút Duyệt (hỏi lại) và Từ chối (lý do). Chi tiết
  sinh viên hiện nhãn "Đã xóa dữ liệu". Cài đặt có nhãn mới.
- **App 1.4.0**, màn Hồ sơ: thẻ thông báo, "Tôi đã đọc", gửi yêu cầu xóa, trạng thái; dòng "Tải dữ liệu trên web".
- **App 1.3.0**: không thấy gì mới. Sau khi bị ẩn danh, lần gọi kế tiếp trả 401 như tài khoản bị khóa, app về màn đăng nhập.

## 7. Kiểm thử

- **Thông báo**: ghi đúng phiên bản; phiên bản cũ → 422; chưa đọc vẫn gọi được mọi API khác.
- **Tải dữ liệu**: đủ các phần ở 5.2; không có dữ liệu của sinh viên khác (hai người cùng phòng, cùng nhóm); không có dòng nhật ký; có dòng `PERSONAL_DATA_EXPORT`.
- **Yêu cầu xóa**: từng ràng buộc ở 5.3.2 → 409 kèm lý do; hai yêu cầu chờ → 409; từ chối thiếu lý do → 400; duyệt hai lần → 409;
  ràng buộc phát sinh giữa lúc gửi và lúc duyệt (đăng ký mới) → 409 lúc duyệt; gửi và đăng ký đồng thời → không có ca đã ẩn danh mà còn đơn.
- **Ẩn danh**: đúng các trường ở 5.3.4; hóa đơn, khoản hoàn, quyết toán, ảnh còn nguyên; tổng tiền các báo cáo không đổi; phiên cũ → 401;
  OTP không gửi; **kiểm tra toàn vẹn nhật ký vẫn Đạt**; lệnh nhập lại cùng MSSV không ghi đè.
- **Hạn giữ số tài khoản**: đúng ngày thứ 90 còn, ngày 91 xóa; còn khoản chưa chuyển hoặc đang trong tệp ngân hàng thì giữ; chạy bù sau nhiều ngày; không ghi số vào nhật ký.
- **Quyền**: nhân viên, kế toán gọi hàng đợi → 403; sinh viên không tải được dữ liệu người khác.
- Web và app: test cho các màn ở 6.4; `small_screen_test` cho thẻ mới; app 1.3.0 thử bằng tay với máy chủ mới.

## 8. Rủi ro

| Rủi ro | Cách giảm |
|---|---|
| Sinh viên hiểu "xóa" là mất hết | Thông báo và hộp hỏi lại nói rõ phần vẫn giữ và vì sao |
| Tên còn trong nhật ký cũ (`REFUND_ACCOUNT_UPDATE` có tên chủ tài khoản) | Ghi rõ trong thông báo; từ nay dòng nhật ký mới của module này không ghi tên. Có thể sửa `REFUND_ACCOUNT_UPDATE` thôi ghi tên chủ tài khoản (hỏi Leader) |
| Lệnh nhập ghi lại tên | Quy tắc 5.3.5 và test |
| Ảnh có mặt người, đồ riêng vẫn giữ | Nói rõ trong thông báo; hướng C để sau |
| Bản sao lưu còn dữ liệu cũ | Nói rõ trong thông báo: bản sao lưu trên R2 tự xóa sau 30 ngày (`TRIEN-KHAI.md` mục 1.8) |
| Ẩn danh nhầm người | Chỉ quản lý duyệt, hỏi lại; không mở lại được, nên màn duyệt hiện MSSV, họ tên và lý do đầy đủ |
| Đường gửi và duyệt tranh chấp với đăng ký | Khóa dòng `students` trước, kiểm ràng buộc sau khi khóa |

Mục có dấu (*) là đề nghị của người viết, chưa hỏi Leader.
