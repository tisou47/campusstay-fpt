# Lát 17 — App Flutter, tự phục vụ: Đặc tả

- Ngày: 2026-12-12
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 6.1–6.7, 7, 10 (lát 17), 11
- Nền: API của lát [13](2026-12-11-lat-13-tu-phuc-vu.md) và [14](2026-12-11-lat-14-boi-thuong-qua-han-hoan-coc.md), khung app của lát [16](2026-12-12-lat-16-app-hanh-trinh-cu.md)
- Trạng thái: BA đã duyệt (2026-12-12): 9.1 B, 9.2 A, 9.3 A, 9.4 A

## 1. Mục đích

Sinh viên tự nhận phòng, xem mã cửa, lập biên bản có ảnh, trả phòng và theo dõi tiền hoàn bằng điện thoại, không phải ra quầy.

**Xong khi** cả vòng sau chạy được trên **điện thoại Android thật** với `https://campusstay.bid`, bằng bản release đã ký:
1. Bấm "Nhận phòng", thấy mã cửa.
2. Lập biên bản nhận phòng: 2 ảnh toàn cảnh, một mục hỏng có ảnh và ghi chú. Ảnh có dấu in, web nhân viên xem được.
3. Lập biên bản trả phòng và bấm "Trả phòng". Mã cửa biến mất ngay.
4. Nhân viên kiểm tra trên web. App hiện bảng kê, sinh viên bấm "Đồng ý" (và một lần khác là "Khiếu nại").
5. Nhập số tài khoản, xem tiến độ hoàn đi tới "Kế toán đã chuyển".

Thêm vào đó:
- App không có cách nào chọn ảnh từ thư viện.
- Mất mạng hoặc mã chụp hết hạn giữa lúc làm biên bản thì có thông báo rõ và làm tiếp được.
- CI vẫn xanh cả ba phần: backend, web, mobile.

## 2. Phạm vi

**Có:**
- Các màn app ở mục 4.
- Bổ sung backend ở mục 6.1. Không làm thì app thiếu dữ liệu để chạy.
- Phát bản app mới, cập nhật `docs/TRIEN-KHAI.md`, sửa bước 10 của kịch bản demo.

**Không:**
- Mọi phần tự phục vụ trên web sinh viên, kể cả bảng kê, khiếu nại, số tài khoản và tiến độ (BA chọn 9.1 B). Web giữ như v1.
- Thông báo đẩy, iOS, Google Play Integrity, quay video.
- Dùng khi không có mạng.
- k6 ngày nhận phòng và kịch bản demo v2: lát 18.
- Đổi quy tắc tính tiền, thời hạn, quyền của nhân viên.

## 3. Hiện trạng (đã kiểm tra)

| Việc | Kết quả | Hệ quả |
|---|---|---|
| API hành động (nhận phòng, mã chụp, tải ảnh, biên bản, trả phòng, đồng ý, khiếu nại, số tài khoản, tiến độ, thông báo) | Đã đủ | Dùng nguyên |
| Danh mục tài sản | Chỉ nhân viên đọc được (`/admin/inspection-items`) | Sinh viên không có danh sách để lập biên bản. **Phải thêm API** |
| `GET /me/room` chỉ trả **kỳ mới nhất** có giường | Người đang ở Fall mà đã có giường Spring chỉ thấy Spring | Không trả được phòng Fall. **Phải thêm API** |
| Đơn đã trả xong | `/me/room` không trả về nữa | Không mở được tiến độ hoàn. Giải quyết cùng API trên |
| Hạn nộp biên bản, ngày được nhận phòng | Không API sinh viên nào trả | Giải quyết cùng API trên |
| Bạn cùng phòng bị chia tiền đồ dùng chung | Chỉ biết qua câu chữ trong thông báo | App không biết khi nào hiện nút "Khiếu nại". Giải quyết cùng API trên |
| Ảnh và mục hỏng do **nhân viên thêm** lúc kiểm tra | Sinh viên không xem được | Cho người trả phòng xem (9.2 A), mục 6.1 |
| Web sinh viên | **Không có** bảng kê, "Đồng ý", "Khiếu nại", số tài khoản, tiến độ. Trong khi đó bước 10 của kịch bản demo ghi "Đăng nhập `MC170004` → Đồng ý bảng kê" | Bước đó không bấm được trên web. Sửa kịch bản: làm bằng app, hoặc tua 72 giờ để hệ thống tự quyết toán |
| Tối đa 10 ảnh mỗi biên bản | Danh mục có 17 mục, mỗi mục hỏng bắt buộc một ảnh, cộng 2 ảnh toàn cảnh | Từ 9 mục hỏng trở lên là **không nộp được**. Mục 6.1 |
| Giới hạn tải lên | 5 MB mỗi ảnh, nginx 6 MB | Đủ: ảnh app dự kiến dưới 1 MB |
| Gói `camera` 0.12.2 | Cần Android 6 trở lên. Tự thêm quyền **ghi âm** và quyền ghi bộ nhớ | App phải gỡ quyền ghi âm. Khai báo quyền ghi bộ nhớ phải khớp với gói `gal` đang dùng |
| Mã cửa trên VPS | **0/36 phòng có mã**; khóa mã hóa `DOOR_CODE_KEY` đã đặt | Phải nhập mã cho phòng thử trước khi test (mục 8) |

**Đã thử (2026-12-12):** gói `camera` build được cùng khung app sau khi sửa khai báo quyền. **Chưa đo:** tốc độ in dấu ảnh trên A12; đây là việc đầu tiên của phần camera trong kế hoạch.

## 4. Các màn

Giữ 4 tab của lát 16. Phần lớn lát này nằm ở tab **Phòng**. Góc trên thêm **chuông thông báo**.

### 4.1 Trang chủ: "Việc tiếp theo"
Lấy trường hợp đầu tiên khớp. Dòng **đậm** là mới.
1. Đơn đang chờ thanh toán.
2. **Có bảng kê trả phòng, hoặc phần bồi thường dùng chung, đang chờ bạn xem** → "Xem và xác nhận trước …".
3. **Đang ở quá hạn** → "Bạn đang ở quá hạn, hãy trả phòng".
4. **Chưa nộp biên bản nhận phòng** → "Nộp biên bản nhận phòng trước …".
5. Còn hóa đơn chưa trả.
6. **Đã tới ngày nhận phòng** → "Nhận phòng".
7. Đang chờ xếp phòng.
8. Gia hạn hoặc đăng ký phòng.
9. **Có tiền hoàn đang chờ mà chưa có số tài khoản** → "Nhập số tài khoản nhận tiền hoàn".
10. Đã có giường → "Phòng của bạn: …".
11. Không có việc cần làm.

Mục 2–4 đứng trước hóa đơn vì chúng có hạn ngắn, quá hạn thì hệ thống tự chốt hoặc tính thêm tiền.

### 4.2 Tab Phòng
Mỗi đơn còn hiệu lực là một thẻ, kỳ đang ở đứng trước. Có hai đơn (đang ở Fall, đã có giường Spring) thì thấy cả hai. Cuối màn có mục **"Các lần ở trước"**, bấm vào xem biên bản và tiến độ hoàn.

| Trạng thái đơn | Thẻ hiện |
|---|---|
| Đã xếp giường, chưa tới ngày | "Được nhận phòng từ dd/MM/yyyy" |
| Đã xếp giường, tới ngày | Nút **Nhận phòng**. Dòng nhỏ: "Không tự làm được? Mang CCCD/thẻ sinh viên tới quầy KTX" |
| Đã xếp giường, gia hạn đúng giường đang ở | "Bạn ở lại giường này, hệ thống tự chuyển kỳ". Không có nút |
| Đang ở | **Mã cửa**, biên bản nhận phòng, nút **Trả phòng** |
| Ở quá hạn | Dải đỏ báo đang bị tính tiền, nút **Trả phòng**. Không có mã cửa |
| Chờ kiểm tra | "Nhân viên sẽ kiểm tra phòng", tiến độ hoàn |
| Chờ xác nhận | Bảng kê, hạn trả lời, **Đồng ý** / **Khiếu nại** |
| Đã trả phòng | Bảng kê cuối, tiến độ hoàn |

Bạn cùng phòng hiện như lát 16.

### 4.3 Nhận phòng và mã cửa
- Bấm "Nhận phòng" → hỏi lại một lần → thành công thì mở màn mã cửa, kèm nhắc "Nộp biên bản trước HH:mm dd/MM, quá hạn coi như mọi đồ đều tốt".
- Sinh viên vào phòng trước, làm biên bản sau, miễn là trong hạn (mặc định 24 giờ).
- Mã cửa **ẩn mặc định**. Bấm "Xem mã cửa" mới gọi máy chủ, vì mỗi lần xem được ghi nhật ký. Mã tự ẩn sau 30 giây hoặc khi rời màn, không lưu trên máy.
- Phòng chưa có mã → "Liên hệ nhân viên để nhận mã".
- Giường còn người cũ → hiện câu của máy chủ, không cho nhận.

### 4.4 Biên bản (dùng chung cho nhận và trả)
- Tài sản xếp theo nhóm (Nội thất, Thiết bị, Chiếu sáng, Phòng tắm, Hoàn thiện), ghi rõ "Cá nhân" hay "Dùng chung". Mỗi nhóm có nút **"Tất cả Tốt"**.
- Chọn "Hỏng" hoặc "Mất" thì hiện ô ghi chú và nút chụp ảnh. Cả hai đều bắt buộc.
- Phần **"Ảnh toàn cảnh phòng"** hiện số đã chụp trên số cần.
- Nút "Nộp" chỉ bật khi đủ. Khi chưa đủ, app ghi rõ còn thiếu gì.
- Trước khi nộp, app hỏi lại: "Nộp rồi không sửa được".
- Biên bản trả phòng hiện thêm tình trạng lúc nhận ở từng mục để sinh viên đối chiếu.
- Biên bản đã nộp thì chỉ xem, kèm ảnh. Biên bản tự chốt ghi "Tự chốt".

### 4.5 Chụp ảnh
1. Mở camera sau trong app. Không có nút thư viện. App xin một mã chụp từ máy chủ.
2. Bấm chụp → app in dấu → xem lại: "Dùng ảnh này" hoặc "Chụp lại".
3. "Dùng ảnh này" → tải lên → quay về biên bản với ảnh nhỏ.

**Dấu in** là dải nền đen ở cạnh dưới, chữ trắng, nằm hẳn trong file ảnh:

```
MSSV AI170016   PHONG B-105   CEILING_LIGHT
03/11/2026 20:15   NHAN PHONG
3f9c…(đủ 32 ký tự mã chụp)
```

- Ảnh toàn cảnh ghi `TOAN CANH` thay cho mã tài sản. Dấu dùng chữ không dấu, vì phông dựng sẵn của gói `image` không có chữ Việt. Tên đầy đủ của mục hiện cạnh ảnh trên app và web.
- Giờ in là giờ nghiệp vụ do máy chủ trả về, không lấy đồng hồ điện thoại.
- Dấu in trước, băm SHA-256 sau, gửi đúng các byte đã băm.
- Ảnh chỉ nằm trong bộ nhớ tạm của app, không vào thư viện ảnh, xóa sau khi tải lên hoặc bỏ.

### 4.6 Trả phòng
- Bấm "Trả phòng" → nói rõ hậu quả: ngày rời phòng là hôm nay, mã cửa bị ẩn ngay, không quay lại được → lập biên bản trả phòng → nộp. Nộp biên bản và trả phòng là **một** lần gửi.
- Đã gia hạn đúng giường này sang kỳ sau thì app cảnh báo: "Bạn đã gia hạn giường này, ở tiếp thì không cần trả phòng".
- Chưa nộp biên bản nhận phòng mà trả phòng: app cảnh báo rằng biên bản nhận sẽ tự chốt "mọi đồ đều tốt", và mời nộp biên bản nhận trước.
- Xong thì mời nhập số tài khoản nếu chưa có.

### 4.7 Bảng kê, đồng ý, khiếu nại
- Bảng kê: cọc, trừ bồi thường, trừ quá hạn, trừ điện nước, hoàn tiền phòng, **số thực nhận**. Phần thiếu ghi "sẽ thành hóa đơn".
- Danh sách mục bị tính là hỏng. Kèm ảnh và ghi chú nhân viên đã xác nhận.
- **Đồng ý** (hỏi lại) → quyết toán ngay. Không trả lời trước hạn thì hệ thống tự quyết toán, app ghi rõ điều này.
- **Khiếu nại**: nhập lý do ít nhất 20 ký tự, có đếm ký tự. Gửi xong hiện "Đang khiếu nại, chờ quản lý quyết định", hai nút ẩn đi.
- Bạn cùng phòng bị chia tiền đồ dùng chung: thẻ **"Bồi thường đồ dùng chung"** ở tab Phòng, gồm tên đồ, tổng tiền, phần của bạn, hạn khiếu nại, nút Khiếu nại. Không cần bấm đồng ý, hết hạn thì thành hóa đơn. Một lần khiếu nại gửi cho **mọi** khoản đang chờ của bạn (theo API lát 14), app nói rõ.

### 4.8 Số tài khoản và tiến độ hoàn
- **Số tài khoản nhận hoàn:** chọn ngân hàng (danh sách có ô tìm), số tài khoản 6–20 chữ số, tên chủ tài khoản. Vào từ Hồ sơ và từ tiến độ hoàn. Kế toán đang chuyển dở thì hiện câu khóa của máy chủ.
- **Tiến độ:** 5 bước dọc, mỗi bước có giờ: Đã trả phòng → Nhân viên đã kiểm tra → Chờ bạn xác nhận / Đang khiếu nại → Đã quyết toán → Kế toán đã chuyển. Thiếu số tài khoản thì có cảnh báo kèm nút nhập.

### 4.9 Thông báo
- Chuông có số chưa đọc. Danh sách mới nhất trước, bấm vào là đánh dấu đã đọc.
- Tải lại khi mở app, quay lại app và kéo xuống. Không hỏi máy chủ liên tục.

## 5. Quy tắc chung

Giữ nguyên mục 5 của lát 16 (giờ máy chủ, không tự gửi lại yêu cầu ghi, bảng lỗi, bảo mật). Thêm:

| Tình huống | App làm |
|---|---|
| Từ chối quyền camera | Giải thích vì sao cần, chỉ cách bật trong Cài đặt của máy, nhắc có thể làm ở quầy |
| Mã chụp hết hạn trước khi bấm chụp | Tự xin mã mới |
| Mã chụp hết hạn sau khi đã chụp (kể cả vì tua giờ demo) | "Ảnh để quá lâu, hãy chụp lại" |
| Mất mạng lúc tải ảnh | Giữ ảnh, nút "Thử lại". Nếu máy chủ báo mã đã dùng thì mời chụp lại |
| `PHOTO_HASH_MISMATCH` | Hiện câu của máy chủ, mời chụp lại |
| Mất mạng lúc nhận phòng, nộp biên bản, trả phòng, đồng ý | Tải lại trạng thái rồi mới cho bấm tiếp, như lát 16 |
| Biên bản tự chốt trong lúc đang làm | Hiện câu của máy chủ, chuyển sang xem biên bản tự chốt |

- Tải ảnh chờ tối đa 60 giây (các yêu cầu khác vẫn 15 giây).
- Ảnh xem qua API có đăng nhập, không có link công khai.

## 6. Kỹ thuật

### 6.1 Backend
1. **`GET /api/v1/me/stays`** (mới): mọi đơn của sinh viên, kỳ mới nhất trước. Mỗi đơn có:
   - mã đơn, kỳ, phòng, giường, trạng thái, ngày vào, ngày ra;
   - ngày sớm nhất được nhận phòng, có phải gia hạn đúng giường đang ở không;
   - hạn nộp biên bản nhận (trống nếu không phải nộp hoặc đã nộp);
   - hạn trả lời bảng kê, đã khiếu nại chưa;
   - các phần bồi thường dùng chung đang chờ: tên đồ, tổng, phần của mình, hạn, đã khiếu nại chưa.
2. **`GET /api/v1/me/inspection-items`** (mới): danh mục đang dùng (mã, tên, nhóm, phạm vi, giá) và số ảnh toàn cảnh tối thiểu.
3. **Biên bản của sinh viên tối đa 25 ảnh** thay vì 10 (17 mục cộng ảnh toàn cảnh). Ảnh của nhân viên vẫn 10.
4. Bảng kê của sinh viên kèm các mục và ảnh nhân viên đã xác nhận, và cho người trả phòng đọc những ảnh đó.

`/me/room` giữ nguyên cho web. Không có migration, không đổi API đang có.

### 6.2 App
- **Thư viện thêm:** `camera`, `image` (in dấu, nén JPEG), `crypto` (SHA-256). Cả ba tương thích Dart/Flutter đang dùng.
- In dấu và băm chạy trong isolate nền để màn hình không đứng.
- Ảnh cạnh dài khoảng 1.920 điểm, JPEG 85%. Xoay đúng chiều trước khi in dấu, bỏ dữ liệu EXIF.
- Quyền: thêm `CAMERA`. Gỡ `RECORD_AUDIO` mà gói `camera` tự thêm.
- Danh sách ngân hàng nằm sẵn trong app, lấy từ danh mục công khai của VietQR (hiện có 50 ngân hàng nhận chuyển khoản).
- Bản phát hành **1.1.0+2**, cài đè lên bản cũ. Bản 1.0.0 vẫn chạy được với backend mới.

## 7. Kiểm thử

**Backend (viết test trước):**
- `/me/stays`: hai kỳ cùng lúc; đơn đã trả; gia hạn đúng giường; từng loại hạn; phần bồi thường dùng chung; không lộ đơn của người khác.
- `/me/inspection-items`: sinh viên đọc được, mục đã tắt không có.
- Biên bản 17 mục đều hỏng nộp được; 26 ảnh bị từ chối.
- Người trả phòng đọc được ảnh nhân viên thêm, sinh viên khác nhận 404.

**App (`flutter test`):**
- In dấu: ảnh ra có dải dấu, đúng chiều, không còn EXIF. Mã băm khớp với các byte gửi đi (so với giá trị tính sẵn).
- "Việc tiếp theo" đủ 11 trường hợp.
- Thẻ phòng đủ 8 dòng ở bảng 4.2.
- Biên bản: thiếu mục, thiếu ghi chú, thiếu ảnh thì không nộp được; "Tất cả Tốt".
- Nhận phòng, trả phòng, đồng ý, khiếu nại, số tài khoản: thành công, bị từ chối, mất mạng.
- Mã cửa tự ẩn sau 30 giây; không gọi API khi chưa bấm xem.
- Màn hình rộng 360 và cỡ chữ 1,3 không tràn.

**Chạy tay, ghi kết quả vào PR:**
1. Máy dev với profile `demo`: cả vòng ở mục 1, thêm khiếu nại của người trả phòng và của bạn cùng phòng, ở quá hạn, giường còn người cũ.
2. Máy A12 với VPS: cả vòng ở mục 1. Đo thời gian từ lúc bấm chụp tới lúc xem lại được ảnh (mục tiêu dưới 3 giây).
3. Trên web: ảnh từ app hiện đúng ở màn kiểm tra phòng và màn so ảnh; "Kiểm tra toàn vẹn" của nhật ký vẫn đạt.

**Giới hạn ghi vào báo cáo:** Sinh viên không có điện thoại Android không tự xem bảng kê, khiếu nại hay nhập số tài khoản được; sau hạn 72 giờ hệ thống tự quyết toán (BA chọn 9.1 B). App bị chỉnh sửa vẫn gửi được ảnh không chụp trực tiếp (thiết kế §6.3). Chụp lại một tấm ảnh in hoặc màn hình khác thì app không phát hiện được.

## 8. Việc cần BA chuẩn bị

| Việc | Khi nào |
|---|---|
| Máy A12 và khóa ký như lát 16 | Khi build bản release |
| Nhập mã cửa cho phòng của sinh viên thử (web → Phòng) | Trước bước chạy tay 2 |
| Đồng ý cho tua giờ và đổi dữ liệu trên VPS. Mình sao lưu trước và phục hồi sau | Trước bước chạy tay 2 |

## 9. Câu hỏi cho BA (đã trả lời 2026-12-12)

**BA chọn:** 9.1 **B** · 9.2 A · 9.3 A · 9.4 A

**9.1 Sinh viên dùng iPhone xem bảng kê và nhập số tài khoản ở đâu?**
Nhận và trả phòng thì họ ra quầy được. Nhưng bảng kê, khiếu nại và số tài khoản hiện chưa có trên web, nên sau 72 giờ họ bị tự quyết toán mà không bấm được gì.
- **A (đề xuất):** thêm vào trang "Phòng của tôi" trên web sinh viên: bảng kê, Đồng ý, Khiếu nại, số tài khoản, tiến độ. Không cần camera nên web làm được. Bước 10 của kịch bản demo cũng chạy được trên web. Đổi lại, lát dài thêm khoảng một phần năm, và khác với quyết định "web sinh viên giữ như v1" ở thiết kế §13.
- B: chỉ có trên app. Ít việc hơn. Bước 10 của demo phải dùng app hoặc tua 72 giờ, và hạn chế với iPhone ghi vào báo cáo.

**9.2 Sinh viên có được xem ảnh và mục hỏng nhân viên thêm không?**
- **A (đề xuất):** có, người trả phòng thấy trong bảng kê. Họ biết mình bị trừ vì gì trước khi đồng ý hay khiếu nại, nên ít khiếu nại mù. Bạn cùng phòng bị chia tiền chỉ thấy tên đồ và số tiền.
- B: không, chỉ thấy số tiền và tên đồ. Ít việc hơn.

**9.3 Biên bản đang làm dở có lưu lại trên máy không?**
- **A (đề xuất):** có, lưu các mục đã chọn, ghi chú và mã ảnh đã tải lên. Android đóng app giữa chừng (hay gặp khi mở camera trên máy yếu) thì làm tiếp được. Xóa khi nộp hoặc đăng xuất. Đây là ngoại lệ của quy tắc "không lưu dữ liệu trên máy" ở lát 16; ảnh không nằm trên máy.
- B: không lưu. App bị đóng thì làm lại từ đầu 17 mục và chụp lại.

**9.4 Làm một PR hay hai?**
- **A (đề xuất):** hai PR, phát hành app một lần ở cuối. PR 1: backend bổ sung, tab Phòng, nhận phòng, mã cửa, camera, biên bản, trả phòng, thông báo. PR 2: bảng kê, khiếu nại, số tài khoản, tiến độ. Phần rủi ro nhất là camera được thử sớm.
- B: một PR. BA chỉ duyệt một lần, nhưng PR rất lớn và lỗi camera lộ ra muộn.

## 10. Quyết định senior (BA kiểm tra)

1. Thêm `/me/stays` thay vì sửa `/me/room`, để web đang chạy không bị ảnh hưởng.
2. Nâng giới hạn ảnh biên bản của sinh viên từ 10 lên 25.
3. Mã cửa ẩn mặc định, tự ẩn sau 30 giây. Không chặn chụp màn hình: sinh viên vẫn có thể chép mã ra giấy, nên chặn không thêm an toàn.
4. Dấu in dùng mã tài sản và chữ không dấu.
5. Chỉ dùng camera sau, có đèn flash bật tắt, không phóng to.
6. Ảnh đã tải lên nhưng không dùng trong biên bản vẫn nằm trên máy chủ, như lát 13. Việc dọn ảnh thừa để sau.
7. App không bắt buộc cập nhật. Bản 1.0.0 vẫn dùng được, chỉ thiếu phần tự phục vụ.
