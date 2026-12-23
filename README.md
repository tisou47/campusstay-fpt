# CampusStay FPT

Hệ thống quản lý Ký túc xá Đại học FPT cơ sở Tân Uyên (đồ án tốt nghiệp).
Thiết kế tổng thể: [docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md](docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md).
Phiên bản hiện tại: **2.0.0** (app Android 1.2.1). Đã có gì, chưa làm gì, lỗi đã biết: [docs/BAN-GIAO-V2.md](docs/BAN-GIAO-V2.md).

## Yêu cầu

- JDK 21
- Node.js 22 trở lên
- Docker Desktop (đang chạy) — cho PostgreSQL, Mailpit và test

## Chạy trên máy

1. Tạo file cấu hình: copy `.env.example` thành `.env` (sửa mật khẩu nếu muốn).
2. Bật cơ sở dữ liệu và hộp thư giả:
   ```bash
   docker compose up -d
   ```
3. Chạy backend (cổng 8080). Lần đầu chạy, nếu database chưa có tài khoản nào, hệ thống tạo sẵn
   tài khoản quản trị từ `ADMIN_EMAIL` / `ADMIN_PASSWORD`:
   ```bash
   cd backend
   ./mvnw spring-boot:run "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"
   ```
   Khóa ký JWT lấy từ biến môi trường `JWT_SECRET` (≥ 32 ký tự). Không đặt thì backend tự sinh khóa
   ngẫu nhiên mỗi lần khởi động — tiện khi dev, nhưng mọi người bị đăng xuất khi server khởi động lại.
   Khi triển khai thật **bắt buộc** đặt `JWT_SECRET`.
   Biến `DOOR_CODE_KEY` (khóa mã hóa mã cửa phòng, 32 byte base64) **luôn bắt buộc**, kể cả khi dev; thiếu thì
   backend không khởi động. Dev có thể đặt một khóa bất kỳ, ví dụ `export DOOR_CODE_KEY=$(openssl rand -base64 32)`.
4. Chạy frontend (cổng 5173):
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
5. Mở http://localhost:5173 và đăng nhập bằng tài khoản quản trị ở bước 3.

### Dữ liệu mẫu (tùy chọn, chỉ cho dev/demo)

Mặc định database trống: quản lý tự tạo tòa, loại phòng, phòng, kỳ học, giá trên giao diện. Muốn có sẵn
dữ liệu **giả lập** (2 tòa, 3 loại phòng, 36 phòng, kỳ Fall2026 và Spring2027), thêm profile `demo` khi chạy backend:

```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"
```

Dữ liệu mẫu nằm ở `backend/src/main/resources/db/demo/` và không phải số liệu thật của KTX.
Profile `demo` còn có 190 sinh viên **giả lập** (`sv001`…`sv190@sv.campusstay.test`, MSSV dạng `SE200005`, khóa K19–K22).
Đăng nhập sinh viên: tab **Sinh viên** → nhập MSSV → mở Mailpit (http://localhost:8025) lấy mã 6 số.
Kỳ Fall2026 đang diễn ra với 120 sinh viên giả lập đang ở (`sv001`…`sv030`, `sv101`…`sv190`), 96 người đã gia hạn; kỳ Spring2027 mở đăng ký. Dữ liệu mẫu
**đặt giờ demo cố định là 08:00 ngày 03/11/2026**, bất kể hôm nay là ngày nào: lúc đó **đợt gia hạn** Spring2027 đang
mở (đến 17:00 05/11), **đợt đăng ký mới** mở từ 18:00 05/11. Ví dụ `AI200001` (sv001) gia hạn được giường cũ; tua
3 ngày là sinh viên mới (vd. `AI190036`, sv036) đăng ký được. Kịch bản demo từng bước: [docs/demo/kich-ban-bao-ve.md](docs/demo/kich-ban-bao-ve.md).
Bấm **Tua** qua 05/11 thì 40 sinh viên khác đăng ký xong; qua 30/12 thì người không gia hạn trả phòng (trừ `sv012`) và có chỉ số điện nước
tháng 11, 12; qua 04/01 thì sinh viên mới nhận phòng. Các việc này nằm trong `R__demo_data.sql`, chỉ chạy khi có người bấm Tua.

**Xếp phòng (lát 6):** `sv061`…`sv100` (40 sinh viên giả lập) thanh toán Spring2027 và chờ xếp sau khi tua qua 05/11, gồm 4 nhóm
bạn cùng phòng; nhóm `GRP7MX` có 7 nam ở loại R8_FAN, cố ý quá lớn (giường B7, B8 của phòng R8_FAN nam bị khóa bảo trì)
để demo ngoại lệ. Quản lý vào **Kỳ → Spring2027 → tab Xếp phòng** → **Xem trước** → **Xác nhận xếp phòng**; ngoại lệ
được **Xếp tay** (cả ở tab **Đơn đăng ký**, cho mọi đơn đang chờ xếp) hoặc chạy lại với "Cho phép tách nhóm quá lớn". Sinh viên xem ở mục **Phòng của tôi**, email ở Mailpit.
Xếp phòng bị chặn khi đợt gia hạn chưa đóng (mã `RENEWAL_WINDOW_OPEN`), nên trước khi xem trước, quản lý **tua thời gian
qua mốc đóng gia hạn** của Spring2027 (khoảng 5–6 ngày, xem mục bên dưới). Xếp tay một sinh viên vẫn làm được bất cứ lúc nào.

**Sửa chữa:** có 4 phiếu sửa chữa **giả lập**, mỗi trạng thái một phiếu, của `sv005` (Mới, khẩn), `sv007` (Đang xử lý),
`sv009` (Chờ xác nhận) và `sv011` (Hoàn tất); ba phiếu sau do `quay@campusstay.test` giữ. Cán bộ quầy và quản lý vào
**Vận hành → Sửa chữa** để nhận, giao, ghi chú, đánh dấu đã sửa hoặc hủy phiếu. Sinh viên báo hỏng và xác nhận ở
**Phòng của tôi** (web không gửi ảnh; app chụp được tối đa 5 ảnh). Phiếu "Chờ xác nhận" của `sv009` hết hạn lúc 16:00
ngày 05/11/2026: tua giờ demo qua mốc đó thì hệ thống tự đóng phiếu (số ngày chờ ở **Cấu hình**, mục
`MAINTENANCE_CONFIRM_DAYS`).

**Nhân viên theo khu:** `quay@campusstay.test` phụ trách tòa A, trực ca sáng 06:00–14:00; `quay2@campusstay.test` phụ trách
tòa B, trực ca chiều 14:00–22:00; cả bảy ngày, theo mẫu từ 05/01/2026 (**giả lập**). Xem và sửa ở **Vận hành → Nhân viên và
lịch trực**. Mỗi phút, phiếu Mới chưa ai giữ được tự giao cho người của tòa đó đang trực; phiếu vẫn ở Mới cho tới khi người
đó bấm **Nhận việc**, sinh viên chưa thấy tên người giữ. Nạp lại dữ liệu mẫu không ghi đè tòa và ca đã sửa trên màn hình.

**Dự báo kỳ tới:** quản lý xem ở **Tiền → Dự báo kỳ tới**: số người ở, tỉ lệ lấp đầy, tiền phòng dự kiến, cách tính và
độ lệch khi chấm lại các kỳ cũ. Năm kỳ Spring 2025 đến Summer 2026 là số **giả lập** nhập tay, sửa được ngay trên trang. Nút
**Nhận xét bằng AI** cần `ANTHROPIC_API_KEY`; không có khóa thì trang vẫn đủ số.

**Đổi phòng:** có 3 đơn **giả lập**. `sv018` xin chuyển sang phòng 4 người có điều hòa, đang chờ duyệt. `sv015` mời `sv027`
hoán đổi giường: đăng nhập `sv027` để đồng ý hoặc từ chối trong **Phòng của tôi**; tua giờ demo qua 20:00 ngày 05/11/2026 thì
lời mời tự hết hạn. `sv020` và `sv030` đã đồng ý hoán đổi, chờ duyệt. Quản lý duyệt hoặc từ chối ở **Vận hành → Đổi phòng**.
Duyệt chuyển phòng thì phải chọn giường, hệ thống lập hóa đơn hoặc khoản hoàn cho tiền chênh; hoán đổi chỉ giữa hai phòng cùng
giá nên không phát sinh tiền. Số ngày chờ trả lời lời mời ở **Cấu hình**, mục `ROOM_SWAP_INVITE_DAYS`.

**Bảng tin:** có 3 tin **giả lập**: một tin ghim cho mọi sinh viên, một tin cho sinh viên đang ở, một tin cho tòa A (hết hạn sau
ngày 07/11/2026). Quản lý đăng, ghim và gỡ tin ở **Vận hành → Bảng tin**. Sinh viên đọc bằng nút chuông trên web và app: `sv027` ở
tòa A thấy cả 3 tin. Đăng tin thì điện thoại đã cài app nhận thông báo đẩy, nếu máy chủ có khóa Firebase.

**Buộc rời:** `sv024` có một quyết định kỷ luật **giả lập**, phải rời trước hết ngày 10/11/2026. Quản lý ra và hủy quyết định ở
**Vận hành → Buộc rời**; sinh viên thấy ở trang chủ và trang phòng trên web, app. Tua giờ demo sang 11/11/2026 thì sinh viên được nhắc và
hiện ở **Quầy KTX → Cần check-out bắt buộc**. Trả phòng cho `sv024` thì lý do đã khóa là kỷ luật.

**Tài sản phòng:** sổ tài sản mẫu là **giả lập**. Phòng quạt (x05, x06) có quạt, không có điều hòa; biên bản nhận, trả phòng chỉ hỏi
các món đang có của giường và phòng. Vài bàn học đã hỏng sẵn, và đèn trần phòng `sv007` đang hỏng, gắn với phiếu sửa chữa đang xử lý:
bấm **Đã sửa xong** ở phiếu đó thì món về Tốt trong sổ. Xem mọi món ở **Phòng và kỳ → Tài sản phòng**, thêm món ở **Phòng → Tài sản**,
chọn món chuẩn ở **Loại phòng → Tài sản**.

**Kiểm tra phòng:** mục **Vận hành → Kiểm tra phòng** có sẵn một đợt **giả lập** của tòa A (02/11 đến 06/11): 3 phòng đã kiểm, 1 phòng
không vào được, một rèm hỏng kèm phiếu sửa chữa do cán bộ mở. Bấm **Kiểm** ở một phòng, chuyển một món sang Hỏng và ghi chú: sổ tài sản
đổi ngay và một phiếu sửa chữa mới được mở. **Gửi kết quả** khi chưa kiểm hết thì mở đợt kiểm bù. Tòa B có lịch mở ngày 04/11: tua
**+1 ngày** thì đợt của tòa B tự mở.

**Đăng ký đợt 2, nhận phòng muộn:** Spring2027 có sẵn đợt 2, mở 06/01 đến 20/01/2027, vào ở từ 25/01, tiền phòng chỉ tính từ ngày đó; xem và
sửa ở **Kỳ học → Spring2027 → Thông tin**. Tua giờ demo tới 10/01/2027: sinh viên chưa có chỗ (vd. `sv036`) đăng ký được đợt 2;
`sv099` (đã được xếp giường ở bước trên) bấm **Xin nhận phòng muộn** ở **Phòng của tôi**, quản lý duyệt ở **Quầy KTX → Nhận phòng muộn**. Tua qua 18/01 thì `sv100`
mất giường, còn `sv099` giữ giường tới ngày được duyệt.

**Báo đã chuyển khoản:** từ 05/11/2026 18:00, `sv036` đăng ký Spring2027 rồi bấm **Tôi đã chuyển khoản** dưới mã QR: hóa đơn chưa thành đã trả,
nhưng suất được giữ ít nhất 24 giờ kể từ lúc báo. Quản lý (`quanly@campusstay.test`) mở **Thanh toán → Sinh viên báo đã chuyển** để ghép,
ghi giao dịch thấy trên sao kê, hoặc từ chối kèm lý do.

**Đối soát ngân hàng:** quản lý mở **Thanh toán → Đối soát**, chọn 31/10/2026 đến 03/11/2026 và tệp **giả lập** `docs/demo/sao-ke-gia-lap.csv`:
95 khoản khớp và ba chỗ lệch, mỗi nhóm một chỗ. Bấm **Ghi vào hóa đơn** ở khoản thiếu, hoặc **Đóng** kèm ghi chú. Không ai đóng được chỗ lệch của khoản mình ghi tay: đăng nhập quản lý thứ hai (`quanly2@campusstay.test`).

**Quyền riêng tư:** `sv036` mở **Hồ sơ → Dữ liệu của tôi** để đọc thông báo, tải dữ liệu của mình và gửi yêu cầu xóa. Quản lý duyệt ở
**Vận hành → Yêu cầu xóa dữ liệu**: tên, email, khảo sát, số tài khoản bị xóa, tài khoản đóng và **không khôi phục được**, nên dùng một sinh viên
không cần cho phần demo khác. `sv007` đang ở nên chưa gửi được yêu cầu, màn hình ghi rõ lý do.

**Ngày gia đình:** quản lý mở **Vận hành → Ngày gia đình**, công bố một ngày cho tòa mà `sv007` đang ở. `sv007` vào **Phòng của tôi → Ngày gia đình**
để đăng ký người thân. Tua giờ tới khung thăm, mở **Quầy KTX → Ngày gia đình** để ghi khách vào và ra; tua quá khung 15 phút thì sinh viên được nhắc.

### Tua thời gian khi demo (chỉ profile `demo`)

Ở profile `demo`, đầu trang có thanh giờ demo (dải xanh nhạt) "Giờ demo: … (lệch …)". Quản lý KTX (và quản trị hệ thống) có các nút
**+1 giờ**, **+1 ngày**, **+7 ngày**, **Tùy chọn…** (tối đa 400 ngày mỗi lần) và **Chạy tác vụ**. Sau mỗi lần bấm,
tác vụ chạy ngay và hiện báo cáo: đơn quá hạn giữ chỗ tự hết hạn (hóa đơn bị hủy, suất được trả lại), kỳ học tự
chuyển *Mở đăng ký → Đang diễn ra → Đã đóng* theo ngày. Sinh viên thấy cùng thanh đó nhưng chỉ đọc.
Tua thời gian không làm ai bị đăng xuất: hạn đăng nhập và mã OTP vẫn tính theo giờ thật.
Ngoài lúc demo, tác vụ tự chạy mỗi phút.

Giờ demo **chỉ tiến, không lùi**, và được lưu trong database nên khởi động lại backend vẫn giữ. Muốn diễn lại
demo từ đầu thì xóa hẳn database rồi chạy lại (mất toàn bộ dữ liệu trong database của máy này; script hỏi lại
trước khi xóa, thêm `-Force` / `--force` để bỏ qua câu hỏi):

```powershell
.\scripts\demo-reset.ps1
```

```bash
./scripts/demo-reset.sh
```

Sau đó chạy lại backend với profile `demo` như trên: dữ liệu mẫu được nạp lại và giờ demo về 08:00 03/11/2026.

### Đăng nhập sinh viên (OTP)

Sinh viên đăng nhập bằng MSSV + mã gửi qua email. Khi dev, mọi email đi vào Mailpit (`docker compose up -d`).
Cấu hình máy chủ mail bằng biến môi trường `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM` (mặc định `localhost:1025`).
Thông số bảo mật OTP (hạn 5 phút, sai tối đa 5 lần, xin lại sau 60 giây, tối đa 5 lần/giờ) nằm ở `app.otp.*`
trong `application.yml`.

| Địa chỉ | Dùng để |
|---|---|
| http://localhost:5173 | Giao diện web |
| http://localhost:8080/swagger-ui.html | Tài liệu API (bấm **Authorize**, dán token từ `/api/v1/auth/login`) |
| http://localhost:8025 | Mailpit — xem email OTP gửi ra khi dev/demo |

### App Android cho sinh viên

Cần Flutter 3.50.2 và Android SDK. Chạy bản debug với backend trên máy dev:

```bash
cd mobile
flutter run --dart-define=API_BASE=http://10.0.2.2:8080     # máy ảo Android
adb reverse tcp:8080 tcp:8080                               # điện thoại cắm cáp, rồi:
flutter run --dart-define=API_BASE=http://localhost:8080
```

Không truyền `API_BASE` thì app gọi `https://campusstay.bid`. App không có nút giả lập chuyển khoản: khi demo, quản lý
bấm giả lập trên web (**Thanh toán** → mở hóa đơn), app tự cập nhật sau khoảng 5 giây.
Phát hành bản cài: [docs/TRIEN-KHAI.md](docs/TRIEN-KHAI.md) mục 8.

## Triển khai lên VPS

Xem [docs/TRIEN-KHAI.md](docs/TRIEN-KHAI.md) (Cloudflare Tunnel, `docker-compose.prod.yml`, sao lưu R2).

## Chạy test

```bash
cd backend && ./mvnw verify      # cần Docker: test chạy trên PostgreSQL thật (Testcontainers)
cd frontend && npm test && npm run build
cd mobile && flutter analyze && flutter test
```

## Cấu trúc

```
backend/    Spring Boot (Java 21), package theo nghiệp vụ: common, auth, ...
frontend/   React + TypeScript + Vite + Ant Design
mobile/     App Android cho sinh viên (Flutter)
docs/       Thiết kế và kế hoạch từng lát
```
