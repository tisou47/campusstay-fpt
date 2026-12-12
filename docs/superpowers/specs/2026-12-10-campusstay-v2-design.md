# CampusStay FPT v2 — Thiết kế tổng thể

| | |
|---|---|
| Ngày | 2026-12-10 |
| Nền | v1.0.0 (xem [biên bản bàn giao v1](../../BAN-GIAO-V1.md)) |
| Nguồn ý tưởng | Trao đổi của BA với Gemini "Tự phục vụ ký túc xá" (50 trang), đã lọc theo quyết định của BA |
| Vai trò | BA: chủ dự án · Senior dev: Claude |
| Trạng thái | BA đã duyệt (2026-12-10) |

Ký hiệu: **[BA]** = BA đã chốt trong buổi trao đổi 2026-12-10 · **[Senior]** = senior tự quyết, BA kiểm tra ở mục 13.

---

## 1. Mục đích & lý do

v2 phục vụ **bảo vệ khóa luận tốt nghiệp** trước hội đồng, và phải **triển khai thật được** cho KTX Tân Uyên sau này **[BA]**. Vì vậy:

- Mọi tính năng làm ra phải dùng thật được. Phần nào chỉ để trình diễn thì ghi rõ là giả lập.
- v2 **xây tiếp trên code v1**, không làm lại theo cấu trúc Gemini (gói `vn.edu.dorm`, UUID, Redis, đếm chỗ bằng cột `current_occupancy`, tiền có số lẻ…). Các quyết định kỹ thuật ở mục 7 biên bản v1 vẫn giữ nguyên.

Trọng tâm nghiệp vụ của v2: **sinh viên tự phục vụ trọn vòng đời ở KTX trên app Android**, từ đăng ký tới nhận phòng, trả phòng và nhận lại cọc. Nhân viên chỉ còn kiểm tra phòng, đổi mã cửa và xử lý ngoại lệ.

## 2. Mục tiêu · Không làm · Thất bại nếu

**Mục tiêu**
1. App Flutter (Android trước) cho toàn bộ hành trình sinh viên **[BA]**.
2. Sinh viên tự nhận và trả phòng, tự làm biên bản tài sản bằng camera có chống giả mạo **[BA]**.
3. Hệ thống quản lý mã cửa chung của phòng. Đổi mã khi có người rời đi **[BA]**.
4. Nhân viên kiểm tra phòng trước khi quyết toán cọc; tranh chấp có màn so ảnh **[BA]**.
5. Chia đều tiền bồi thường đồ dùng chung; tính tiền ở quá hạn **[BA]**.
6. Sinh viên theo dõi hoàn cọc, nhập số tài khoản nhận hoàn **[BA]**.
7. Nhật ký kiểm toán chỉ thêm, nối chuỗi băm, có nút kiểm tra toàn vẹn **[BA]**.
8. Chạy trên VPS có tên miền, HTTPS, sao lưu; k6 chứng minh chịu tải **[BA]**.
9. Sửa các nhóm lỗi đã biết của v1 về tiền và lỗi 500 (biên bản v1 mục 8.3, 8.4).

**Không làm trong v2**
- Mọi phần cứng IoT: khóa thông minh, cấp/thu hồi mã qua API, mã khẩn cấp, mã offline TOTP, nhận biết ai mở cửa **[BA]**.
- Kiểm tra hiện diện bằng Wi-Fi BSSID hoặc GPS **[BA]**. Ghi vào "hướng phát triển" của báo cáo.
- Vai trò mới (tổ vệ sinh, bảo vệ). Việc của họ giao cho `DORM_STAFF` **[BA]**.
- Sổ cái kép, tự chuyển khoản hoàn cọc qua ngân hàng, đối soát sao kê T+1 **[BA]**.
- Mã cửa riêng từng sinh viên **[BA]**.
- Redis, PgBouncer, nhiều bản backend, trừ khi k6 chứng minh là cần (mục 9).
- Prometheus/Grafana, triển khai không gián đoạn, Kubernetes.
- Tự phục vụ trên web sinh viên **[Senior]**: trình duyệt không bắt buộc được việc chụp trực tiếp.
- iOS: là phần cộng nếu còn thời gian **[BA]**.

**Thất bại nếu** (dù chạy đúng kỹ thuật)
- Sinh viên đã trả phòng vẫn được app hiện mã cửa, hoặc hệ thống "quên" giao việc đổi mã.
- Cọc được quyết toán trước khi nhân viên kiểm tra phòng.
- App cho chọn ảnh từ thư viện máy, ảnh cũ gửi lại được, hoặc ảnh bị sửa sau khi tải lên mà không phát hiện được.
- Bán vượt suất dưới tải k6.
- Demo trên VPS lỗi giữa buổi bảo vệ vì chứng chỉ, dung lượng đĩa hoặc dữ liệu demo lệch.

## 3. Ràng buộc

- Giữ ngăn xếp v1: Spring Boot 3 / Java 21, PostgreSQL, Flyway, React + Ant Design cho web nhân viên, JdbcClient, Testcontainers.
- Giữ các quy tắc v1: giờ nghiệp vụ qua `BusinessClock`; mọi luồng chiếm giường qua `QuotaService`; thứ tự khóa đơn → hóa đơn → nhóm → suất; tiền `NUMERIC(12,0)`; lỗi dạng `ApiError {code, message, details}`; tài liệu và giao diện tiếng Việt, tên trong code tiếng Anh.
- Quy trình mỗi lát như v1: đặc tả lát → BA duyệt → TDD → review → PR → BA đồng ý mới merge.
- Mọi số nghiệp vụ mới (ân hạn, hệ số phạt quá hạn, hạn chốt biên bản, hạn việc của nhân viên…) là **cấu hình sửa được trên màn Cấu hình**, không cố định trong code.
- Chưa có thông tin khóa cửa thật ở Tân Uyên. Thiết kế giả định khóa nhập mã độc lập, một mã chung cho cả phòng.
- Không có hợp đồng chi hộ với ngân hàng. SePay chỉ báo tiền vào.

## 4. Các cách đã cân nhắc

**Xây v2 thế nào**
| Cách | Đánh đổi | Kết quả |
|---|---|---|
| Làm theo cấu trúc Gemini (hệ thống mới) | Đụng mọi quyết định v1, phải viết lại phần đã chạy | Loại |
| **Xây tiếp trên v1** | Phải ánh xạ ý tưởng Gemini vào mô hình v1 | **Chọn** |

**Thứ tự làm** **[BA chọn A]**
| Cách | Đánh đổi |
|---|---|
| **A. Nền móng trước, app sau** | Mỗi lát đứng trên nền đã chạy thật. Rủi ro: app làm cuối, thiếu thời gian thì phần demo ấn tượng nhất bị ép |
| B. App song song từ sớm | App có sớm, nhưng BA phải duyệt hai luồng cùng lúc; API tự phục vụ có thể đổi sau khi app đã viết |
| C. Tự phục vụ trước, hạ tầng sau | Demo sớm trên laptop, nhưng VPS/k6, ưu tiên số 1 của v1, bị dồn về cuối |

**Các lựa chọn nghiệp vụ** (chi tiết ở mục 6)
| Chủ đề | Các phương án | BA chọn |
|---|---|---|
| Mã cửa | Chung một mã / mỗi người một mã | Chung một mã |
| Ảnh biên bản | Mọi tài sản / chỉ mục hỏng + ảnh toàn cảnh | Chỉ mục hỏng + 2–3 ảnh toàn cảnh |
| Quyết toán khi nhân viên chậm | Tự quyết toán sau hạn / luôn chờ nhân viên | Luôn chờ nhân viên |
| Hỏng đồ dùng chung | Chia đều người đang ở / ghi nợ cả phòng / người trả chịu hết | Chia đều người đang ở |
| Ở quá hạn | Tính tiền / chỉ nhắc | Tính tiền theo đơn giá ngày |
| Tiền hoàn cọc | Vừa phải / sổ cái kép / tự chuyển khoản giả lập | Vừa phải |
| Nhật ký kiểm toán | Chỉ thêm / + chuỗi băm + kiểm tra / + gửi mã băm ra ngoài | Chỉ thêm + chuỗi băm + kiểm tra |
| Nơi chạy demo | Laptop / VPS | VPS có tên miền và HTTPS |
| Phạm vi app | Chỉ tự phục vụ / toàn bộ hành trình | Toàn bộ hành trình, Flutter |

## 5. Vai trò

Không thêm vai trò **[BA]**. Ánh xạ việc theo Gemini:

| Vai trò v1 | Việc mới trong v2 |
|---|---|
| `STUDENT` | Dùng app: nhận/trả phòng, xem mã cửa, làm biên bản, khiếu nại bồi thường, nhập số tài khoản, theo dõi hoàn cọc |
| `DORM_STAFF` | Việc của tổ vệ sinh và bảo vệ theo Gemini: kiểm tra phòng sau trả, đổi mã cửa, liên hệ sinh viên quá hạn, trả phòng hộ |
| `DORM_MANAGER` | Xử lý khiếu nại (màn so ảnh), sửa cách chia tiền đồ dùng chung, xem nhật ký kiểm toán |
| `ACCOUNTANT` | Như v1, thêm xuất danh sách chuyển khoản hoàn cọc kèm số tài khoản |
| `SUPER_ADMIN` | Như v1, thêm kiểm tra toàn vẹn nhật ký |

## 6. Quy tắc nghiệp vụ mới

### 6.1 Mã cửa phòng **[BA]**
- Mỗi phòng có **một mã cửa hiện hành**, nhân viên nhập vào hệ thống. Lưu **mã hóa** trong database (không lưu dạng thô) **[Senior]**.
- Sinh viên chỉ thấy mã khi đơn của họ ở phòng đó đang ở trạng thái "Đang ở" (hoặc trạng thái tương đương sau khi nhận phòng). Mỗi lần xem mã đều ghi vào nhật ký kiểm toán.
- Hệ thống **không điều khiển khóa**. Mã cũ còn mở được cửa cho tới khi nhân viên đổi trên khóa. Vì thế mỗi lần có người rời phòng (trả phòng, trả phòng hộ, đổi phòng) phải tạo **việc "Đổi mã cửa"**.
- Nhân viên đổi mã trên khóa, rồi nhập mã mới. Hệ thống báo cho những người còn ở phòng qua **email + danh sách thông báo trong app** (lát 18 thêm thông báo đẩy FCM) **[Senior]**.
- Phòng chưa có mã thì sinh viên vẫn nhận phòng được nhưng app báo "Liên hệ nhân viên để nhận mã". Việc "Nhập mã cửa" hiện trên Tổng quan **[Senior]**.

### 6.2 Tự nhận phòng **[BA]**
- Điều kiện: đơn đã xếp giường (`ASSIGNED`), đã thanh toán, và **đang trong cửa sổ nhận phòng** của kỳ (dùng lại quy tắc v1).
- Không kiểm tra Wi-Fi hay GPS. Ảnh chụp trực tiếp trong biên bản là bằng chứng có mặt.
- Bấm "Nhận phòng" → đơn chuyển "Đang ở", app hiện mã cửa, mở biên bản nhận phòng.
- Luồng nhận phòng do nhân viên làm của v1 vẫn giữ (sinh viên không có điện thoại, app lỗi).

### 6.3 Biên bản tài sản của sinh viên **[BA]**
- Danh sách tài sản điền sẵn theo danh mục. Sinh viên **xác nhận từng mục** "Tốt", hoặc đánh dấu "Hỏng/Mất".
- Mục hỏng/mất **bắt buộc có ảnh và ghi chú**. Mỗi biên bản bắt buộc **2–3 ảnh toàn cảnh phòng** (số lượng tối thiểu là cấu hình).
- Ảnh **chụp trực tiếp bằng camera trong app**, không cho chọn từ thư viện. Khi sinh viên mở camera, server cấp một **mã dùng một lần** (gắn với đơn và biên bản, hiệu lực 5 phút, cấu hình) **[BA]**. App in lên ảnh: MSSV, mã phòng, mã tài sản (nếu có), giờ chụp, mã dùng một lần. App tính **SHA-256** của file đã in dấu và gửi kèm mã. Server từ chối nếu mã sai, hết hạn hoặc đã dùng, hoặc nếu băm không khớp. Mã băm lưu lại và được nhật ký kiểm toán phủ, nên ảnh bị sửa sau khi tải lên sẽ bị phát hiện.
- **Giới hạn ghi trung thực trong báo cáo:** app bị chỉnh sửa hoặc gọi API trực tiếp vẫn có thể gửi ảnh không chụp trực tiếp (nhưng phải chụp/gửi trong 5 phút làm biên bản). **Hướng phát triển:** dùng Google Play Integrity để chứng minh app không bị chỉnh sửa **[BA]**.
- Biên bản nhận phòng: sinh viên có **24 giờ** (cấu hình) để nộp. Hết hạn mà chưa nộp thì **tự chốt "mọi tài sản Tốt"**, kèm ghi chú "tự chốt".
- Sinh viên nộp rồi thì không sửa được nữa.
- Mỗi tài sản trong danh mục thêm thuộc tính **phạm vi: Cá nhân / Dùng chung**. Tài sản dùng chung chỉ có một bản theo phòng, không nhân theo giường **[Senior, cần BA xem: mục 12]**.

### 6.4 Tự trả phòng & kiểm tra phòng **[BA]**
- Sinh viên làm biên bản trả phòng (quy tắc như 6.3, không có tự chốt) rồi bấm "Trả phòng".
- Ngay khi bấm: app **không còn hiện mã cửa**. Đơn chuyển sang trạng thái mới **"Chờ kiểm tra"**. Giường chưa được giải phóng cho tới khi kiểm tra xong **[Senior]**.
- Hệ thống tạo **một việc "Kiểm tra phòng và đổi mã cửa"** cho `DORM_STAFF`, hạn mặc định 24 giờ (cấu hình).
- Nhân viên vào phòng: xác nhận biên bản của sinh viên, hoặc thêm hư hỏng (bắt buộc ảnh), rồi nhập mã cửa mới. Có thể làm hai bước này tách nhau.
- **Ngày rời phòng** là ngày sinh viên bấm "Trả phòng" (hoặc ngày nhân viên trả phòng hộ), không phải ngày nhân viên xác nhận. Ngày này dùng cho hoàn tiền phòng theo tỷ lệ, số đêm điện nước, và là ngày dừng tính tiền quá hạn **[Senior]**.
- **Cọc chỉ được quyết toán sau khi nhân viên xác nhận** **[BA]**. Quá hạn thì không tự quyết toán, chỉ hiện "quá hạn" trên Tổng quan.
- Sau xác nhận: hệ thống tính **bảng kê dự kiến** (bồi thường 6.5, quá hạn 6.6, nợ điện nước như v1) và gửi cho sinh viên. Đơn ở trạng thái **"Chờ sinh viên xác nhận"**.
- Sinh viên có **72 giờ** (cấu hình) để bấm "Đồng ý" hoặc "Khiếu nại" **[BA]**. Đồng ý, hoặc hết hạn không phản hồi → **quyết toán một lần**: tạo khoản hoàn, phát hành hóa đơn bồi thường cho bạn cùng phòng, đơn "Đã trả phòng". Khiếu nại → chờ `DORM_MANAGER` quyết định (6.5), xong mới quyết toán một lần.
- Mỗi đơn chỉ quyết toán **một lần** **[BA]**.

### 6.5 Bồi thường, chia đồ dùng chung, khiếu nại **[BA]**
- Giá bồi thường lấy từ danh mục tài sản (đã có ở v1), chép vào biên bản lúc lập.
- So sánh biên bản trả với biên bản nhận cùng đơn: chỉ tính mục "Tốt lúc nhận → Hỏng/Mất lúc trả" (giữ quy tắc v1).
- **Tài sản cá nhân:** người trả phòng chịu.
- **Tài sản dùng chung:** chia đều cho **mọi người đang ở phòng lúc phát hiện, tính cả người vừa trả**. Chia theo phần dư lớn nhất, khớp từng đồng (như điện nước v1). Người trả phòng bị trừ vào cọc. Người còn ở nhận **hóa đơn `DAMAGE`** (loại đã có ở v1).
- `DORM_MANAGER` sửa được cách chia (bỏ bớt người, dồn cho một người) trong thời gian chờ sinh viên xác nhận, tức **trước khi quyết toán và phát hành hóa đơn**. Bắt buộc ghi lý do. Sửa cách chia thì sinh viên nhận lại bảng kê mới.
- **Khiếu nại:** trong 72 giờ (6.4), sinh viên bấm "Khiếu nại" kèm lý do. Chưa có gì bị trừ cho tới khi quyết toán. `DORM_MANAGER` mở **màn so ảnh** (ảnh nhận phòng và trả phòng đặt cạnh nhau, phóng to và kéo cùng lúc), quyết định giữ, giảm hay miễn, bắt buộc ghi lý do. Quyết định là cuối cùng.

### 6.6 Ở quá hạn **[BA]**
- Hết ngày kết thúc kỳ + **thời gian ân hạn** (cấu hình, mặc định 24 giờ) mà đơn vẫn "Đang ở", và **không** chuyển kỳ đúng giường (tác vụ chuyển kỳ v1) → đơn được đánh dấu **"Quá hạn trả phòng"**.
- Tác vụ ngày: gửi email nhắc sinh viên, tạo việc "Liên hệ / trả phòng hộ" cho `DORM_STAFF`, hiện trên Tổng quan.
- **Tiền quá hạn** = số ngày quá hạn (tính từ hết ân hạn, theo ngày nghiệp vụ) × đơn giá ngày × hệ số (cấu hình). **Đơn giá ngày** = giá phòng kỳ đó ÷ số ngày của kỳ **[Senior]**, làm tròn xuống tới nghìn như quy tắc v1.
- Tiền quá hạn trừ vào cọc khi quyết toán. Thiếu thì thành hóa đơn nợ (như điện nước v1).
- **Trả phòng hộ** (đã có ở v1) giờ bắt buộc ảnh hiện trạng và lý do tối thiểu 20 ký tự, ghi nhật ký kiểm toán.
- Đổi mã cửa là cách thực tế để "khóa" người ở quá hạn. Hệ thống không làm thay.
- **Có đơn kỳ sau ở giường khác** (đã xếp giường): không tính quá hạn trong ân hạn chuyển giường; hết ân hạn mà chưa chuyển thì tính như quá hạn thường **[Senior]**.
- **Cọc đang giữ sang kỳ sau** (sinh viên còn ở tiếp, v1 không quyết toán cọc): tiền quá hạn và phần bồi thường dùng chung thành **hóa đơn**, như cách v1 xử lý bồi thường hiện nay **[Senior]**.
- **Giường của đơn quá hạn đã được xếp cho người khác ở kỳ sau:** người mới không tự nhận phòng được (app báo liên hệ nhân viên) cho tới khi đơn quá hạn trả xong; Tổng quan hiện cảnh báo **[Senior]**.

### 6.7 Hoàn cọc **[BA]**
- Sinh viên nhập **số tài khoản nhận hoàn** (ngân hàng, số tài khoản, tên chủ tài khoản) trên app, sửa được tới khi kế toán đã chuyển.
- App hiện **tiến độ**: Đã trả phòng → Nhân viên đã kiểm tra → Chờ bạn xác nhận (hoặc Đang khiếu nại) → Đã quyết toán → Kế toán đã chuyển. Kèm bảng kê: cọc, trừ bồi thường, trừ quá hạn, trừ điện nước, số thực nhận.
- Kế toán vẫn chuyển tay như v1. Thêm **xuất danh sách chuyển khoản** (CSV) kèm số tài khoản của những khoản đang chờ.
- Số tài khoản là dữ liệu cá nhân: chỉ `ACCOUNTANT` và chính sinh viên xem đầy đủ, nơi khác hiện che bớt.

### 6.8 Nhật ký kiểm toán **[BA]**
- Bảng `audit_log` **chỉ thêm**. Trigger database chặn `UPDATE` và `DELETE`.
- Mỗi dòng: thời điểm (giờ thật), người làm, vai trò, hành động, đối tượng, trạng thái trước/sau (JSON), lý do, `prev_hash`, `hash`. Hash = SHA-256 của nội dung chuẩn hóa + `prev_hash`. Ghi tuần tự bằng `pg_advisory_xact_lock` trong cùng giao dịch với thao tác nghiệp vụ.
- Ghi những hành động: xem mã cửa, nhập/đổi mã cửa, nộp và tự chốt biên bản, nhân viên xác nhận kiểm tra, quyết định bồi thường và sửa cách chia, khiếu nại và kết quả, trả phòng hộ, quyết toán cọc, kế toán đánh dấu đã chuyển, sửa cấu hình **[Senior]**.
- Tác vụ hằng đêm kiểm tra cả chuỗi. Nút "Kiểm tra toàn vẹn" cho `SUPER_ADMIN`/`DORM_MANAGER`, báo dòng đầu tiên bị đứt.
- Giới hạn ghi trong báo cáo: người có quyền quản trị database vẫn tính lại được cả chuỗi. Gửi mã băm ra ngoài là hướng phát triển.

### 6.9 Việc của nhân viên **[Senior]**
- Bảng việc chung (`staff_tasks`): loại (Kiểm tra phòng và đổi mã cửa / Nhập mã cửa / Liên hệ quá hạn), phòng, đơn liên quan, hạn, trạng thái, người làm.
- Màn "Việc cần làm" trên web cho `DORM_STAFF`, lọc theo tòa. Tổng quan thêm thẻ "Việc quá hạn".

## 7. Kiến trúc

```
[App Flutter (Android)] ──HTTPS──┐
[Web React (nhân viên + SV)] ────┤
                                 ▼
                [Nginx: HTTPS, giới hạn tần suất, giới hạn kích thước tải lên]
                                 ▼
                [Spring Boot (1 bản)] ──► [PostgreSQL]
                        │                     ▲ sao lưu hằng ngày
                        ├──► thư mục ảnh (UPLOAD_DIR) ──► sao lưu hằng ngày
                        ├──► SMTP thật (thay Mailpit)
                        └◄── webhook SePay
```

- **Backend:** thêm gói `selfservice` (nhận/trả phòng của sinh viên, mã cửa, việc nhân viên), `audit`. Mở rộng `operations` (bồi thường dùng chung, quá hạn, khiếu nại), `payment` (số tài khoản, xuất danh sách). API sinh viên dùng chung cho web và app.
- **App:** thư mục `mobile/` trong cùng repo. Flutter, ưu tiên Android. Đăng nhập OTP như web, lưu JWT trong `flutter_secure_storage`. Camera bằng gói `camera` (không dùng `image_picker` thư viện). In dấu và băm ảnh trong isolate nền.
- **Ảnh:** giữ lưu file cục bộ như v1 (`FileStorage`). Không dùng S3/MinIO **[Senior]**: một VPS, sao lưu thư mục là đủ.
- **Giờ:** mọi hạn mới (24 giờ, 72 giờ, ân hạn) theo `BusinessClock`, tua được khi demo. Nhật ký kiểm toán dùng giờ thật.
- **Triển khai:** `docker-compose.prod.yml` gồm cloudflared, nginx, backend, postgres. Không container nào mở cổng ra máy chủ; HTTPS do Cloudflare Tunnel đảm nhận (xem đặc tả lát 10).

## 8. Mô hình dữ liệu (thay đổi so với v1)

Tên bảng là gợi ý; người làm chốt khi viết đặc tả lát.

| Thay đổi | Mô tả |
|---|---|
| `rooms` + cột mã cửa | `door_code_enc`, `door_code_updated_at`, `door_code_updated_by` |
| `inspection_items` + `scope` | `PERSONAL` / `SHARED` |
| `inspection_records` | Thêm `submitted_by_role` (SINH VIÊN / NHÂN VIÊN / TỰ CHỐT), `auto_accepted`, liên kết bản xác nhận của nhân viên; ảnh lưu kèm SHA-256 và giờ chụp |
| `uploaded_files` + `sha256`, `captured_at` | Băm do server tính lại |
| `bookings.status` | Thêm `CHECKOUT_PENDING` (chờ kiểm tra), `CHECKOUT_REVIEW` (chờ sinh viên xác nhận / đang khiếu nại), `OVERSTAY` (quá hạn) |
| `capture_tokens` (mới) | Mã dùng một lần khi mở camera: đơn, biên bản, hết hạn, đã dùng |
| `staff_tasks` (mới) | Xem 6.9 |
| `damage_charges` (mới) | Mỗi khoản bồi thường: tài sản, phạm vi, tổng, cách chia, từng người, trạng thái (chờ / khiếu nại / đã quyết / đã phát hành), lý do |
| `refund_accounts` (mới) | Số tài khoản nhận hoàn của sinh viên |
| `audit_log` (mới) | Xem 6.8, có trigger chặn sửa/xóa |
| Cấu hình mới | `CHECKIN_REPORT_HOURS`, `MIN_OVERVIEW_PHOTOS`, `CHECKOUT_TASK_HOURS`, `DISPUTE_HOURS`, `OVERSTAY_GRACE_HOURS`, `OVERSTAY_RATE` |

## 9. Hạ tầng & chịu tải **[BA]**

- **VPS** Ubuntu 24.04 (Cloudzone, 2 CPU · 4GB RAM), tên miền `campusstay.bid` (Cloudflare), HTTPS qua Cloudflare Tunnel, tường lửa chỉ mở 22, Fail2ban.
- **Sao lưu** hằng ngày: `pg_dump -Fc` + thư mục ảnh, giữ 7 bản trên máy và một bản trên Cloudflare R2. **Diễn tập phục hồi** một lần, ghi lại thời gian.
- **Nginx:** giới hạn tần suất cho đăng nhập OTP theo IP (đóng lỗi bảo mật mục 5.3 biên bản v1), giới hạn kích thước tải lên.
- **Làm cứng** theo mục 5 biên bản v1: `JWT_SECRET`, `SEPAY_WEBHOOK_KEY`, SMTP thật, không bật profile `demo` trên môi trường thật. **Môi trường demo** là một VPS riêng hoặc một bản chạy riêng bật profile `demo` **[Senior, cần BA xem: mục 12]**.
- **k6:**
  - Kịch bản 1, mở đăng ký: nhiều sinh viên tranh ít suất. Chứng minh không bán vượt suất và thời gian phản hồi.
  - Kịch bản 2, ngày nhận phòng: nhiều sinh viên cùng nhận phòng và tải ảnh.
  - Con số mục tiêu đặt sau khi đo thử một bản backend. Chỉ thêm PgBouncer hoặc nhiều bản backend nếu kết quả đo cho thấy cần.
- **CI:** giữ CI v1. Thêm build app Flutter (`flutter test`, `flutter build apk`). Quét lỗ hổng image là tùy chọn.

## 10. Các lát (thứ tự làm, hướng A) & tiêu chí xong

| # | Lát | Xong khi |
|---|---|---|
| 10 | **VPS & làm cứng** | v1 chạy trên tên miền có HTTPS; SMTP thật; biến bí mật đặt đúng; sao lưu chạy và đã diễn tập phục hồi; giới hạn OTP theo IP; tài liệu triển khai |
| 11 | **Sửa lỗi v1** | Lỗi 1, 12, 21, 22 trả 409/400 thay vì 500; lỗi tiền 26, 27, 38, 43, 47, 55, 57 sửa có test |
| 12 | **k6 đăng ký** | Kịch bản 1 chạy trên VPS; báo cáo có số liệu; truy vấn hậu kiểm xác nhận không vượt suất |
| 13 | **Tự phục vụ: backend + web nhân viên** | Mã cửa; nhận/trả phòng của sinh viên qua API; biên bản sinh viên có kiểm tra băm; tự chốt 24 giờ; việc nhân viên; kiểm tra phòng → quyết toán; màn "Việc cần làm" |
| 14 | **Bồi thường, khiếu nại, quá hạn, hoàn cọc** | Phạm vi tài sản; chia đồ dùng chung; khiếu nại + màn so ảnh; quá hạn + tiền quá hạn; số tài khoản + tiến độ hoàn + xuất CSV |
| 15 | **Nhật ký kiểm toán** | Bảng chỉ thêm + trigger; chuỗi băm; ghi đủ hành động ở 6.8; tác vụ đêm; nút kiểm tra; test phát hiện dòng bị sửa |
| 16 | **App Flutter: hành trình cũ** | Đăng nhập OTP, khảo sát, đăng ký, thanh toán QR, xem kết quả xếp phòng chạy trên Android thật với VPS |
| 17 | **App Flutter: tự phục vụ** | Nhận phòng, xem mã cửa, biên bản camera (in dấu, băm), trả phòng, khiếu nại, số tài khoản, tiến độ hoàn |
| 18 | **Thông báo đẩy (FCM)** | App đã đóng vẫn báo trên màn hình khóa; chuông và email vẫn chạy khi đẩy hỏng (đặc tả lát 18) |
| 19 | **k6 nhận phòng, tài liệu, demo v2** | Kịch bản 2; hướng dẫn vận hành 3 vai trò; danh sách kiểm thử bảo mật đã chạy; xử lý sự cố; kịch bản demo v2 và lệnh đặt lại demo |
| + | Phần cộng / hướng phát triển | iOS; Google Play Integrity cho ảnh biên bản; gửi mã băm nhật ký ra ngoài; Prometheus/Grafana; khóa thông minh IoT, mã cửa riêng từng người; kiểm tra hiện diện Wi-Fi/GPS; sổ cái kép, tự chuyển khoản hoàn cọc |

Lát 13–15 làm backend trước để app (16–17) dùng API đã ổn định.

## 11. Kiểm thử

- Như v1: Testcontainers cho mọi thứ dính khóa, tiền, trạng thái; test đơn vị cho phép chia.
- Test bắt buộc mới: sinh viên đã trả phòng không lấy được mã cửa; nhân viên chưa xác nhận thì không quyết toán; băm ảnh sai bị từ chối; chia đồ dùng chung khớp từng đồng; tiền quá hạn đúng ở biên ngày; sửa một dòng nhật ký (bằng quyền vượt trigger) bị phát hiện; sinh viên không xem được mã/biên bản của phòng khác.
- App: test widget cho luồng chính; test in dấu và băm ảnh. Chạy thử trên ít nhất một điện thoại Android thật.
- Danh sách kiểm thử bảo mật (lát 19) chạy thật trên VPS và ghi kết quả.

## 12. Câu hỏi mở cho BA (hỏi khi tới lát liên quan)

1. Mỗi phòng có những tài sản dùng chung nào, và tài sản dùng chung có cần biên bản riêng theo phòng không, hay chỉ cần nằm trong biên bản của từng người? (lát 13–14)
2. ~~Môi trường demo và thật~~ — **Đã chốt:** một VPS cho demo tới khi bảo vệ (đặc tả lát 10).
3. ~~Tên miền~~ — **Đã chốt:** nhóm tự mua `campusstay.bid` tại Cloudflare.
4. Ngày bảo vệ dự kiến, để cân phạm vi lát 16–19. (trước lát 13)

## 13. Các quyết định senior tự đưa ra (BA kiểm tra)

- Tự phục vụ chỉ trên app, web sinh viên giữ như v1.
- Mã cửa lưu mã hóa; mỗi lần xem mã ghi nhật ký.
- Phòng chưa có mã: vẫn cho nhận phòng, app báo liên hệ nhân viên.
- Đơn "Chờ kiểm tra" vẫn giữ giường cho tới khi nhân viên xác nhận.
- Khoản đang khiếu nại tạm giữ, chưa trừ; hạn khiếu nại 72 giờ (cấu hình).
- Đơn giá ngày quá hạn = giá phòng kỳ ÷ số ngày của kỳ, làm tròn xuống nghìn.
- Ảnh vẫn lưu file cục bộ, không dùng S3/MinIO.
- Một bảng việc chung cho nhân viên, không tách theo loại.
- Không Redis, không PgBouncer trừ khi k6 chứng minh cần.
- App nằm trong cùng repo (`mobile/`).
- Ngày rời phòng = ngày sinh viên bấm "Trả phòng"; tiền quá hạn dừng tính từ ngày đó.
- Có đơn kỳ sau ở giường khác: không tính quá hạn trong ân hạn chuyển giường.
- Cọc đang giữ sang kỳ sau: tiền quá hạn và bồi thường dùng chung thành hóa đơn.
- Giường của đơn quá hạn đã xếp cho người mới: người mới không tự nhận phòng được cho tới khi đơn cũ trả xong.
- Báo mã cửa mới qua email + danh sách thông báo trong app. ~~Không dùng FCM~~: lát 18 thêm thông báo đẩy.
