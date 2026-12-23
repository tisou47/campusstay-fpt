# Kịch bản demo CampusStay FPT (~19 phút)

> **Các bước và mã sinh viên trong file này là của dữ liệu mẫu cũ** (trước 24/12/2026). Kịch bản đang dùng: [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md).
> Phần câu hỏi phản biện kèm test vẫn dùng được.

> **Buổi bảo vệ dùng [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md)**: 13 cảnh theo 8 luồng, vừa 40 phút cả slide. File này giữ số liệu
> chi tiết, cách cứu khi lỗi và câu hỏi phản biện; `DemoScriptIT` dùng số bước ở đây.

Kịch bản đi được **từ dữ liệu mẫu mới nạp**, không phải sửa ngày bằng tay. Toàn bộ các bước 2–10 cũng được chạy tự động
bằng API trong test `DemoScriptIT` (mỗi lần build), nên nếu test xanh thì kịch bản đi được. Lần chạy thử bằng tay gần
nhất trên màn hình thật: `docs/demo/chay-thu-lat-31.md` (lát 31, 15/12/2026).

## Chuẩn bị (trước giờ demo, ~5 phút)

1. Đặt lại dữ liệu: `.\scripts\demo-reset.ps1` (Windows) hoặc `./scripts/demo-reset.sh`. Script hỏi lại trước khi xóa
   database; gõ `xoa` để đồng ý. Trên VPS: `deploy/demo-reset.sh` (`docs/TRIEN-KHAI.md` mục 4).
2. Chạy backend với profile `demo` (script in sẵn lệnh), rồi `cd frontend && npm run dev`.
3. Mở 3 tab: http://localhost:5173 (quản lý), http://[::1]:5173 (sinh viên) và http://localhost:8025 (Mailpit, xem mã OTP).
   Một trình duyệt chỉ giữ một phiên đăng nhập cho mỗi địa chỉ, nên tab sinh viên dùng địa chỉ khác (hoặc cửa sổ ẩn danh,
   trình duyệt khác) để không đăng xuất quản lý. Demo trên VPS: tab sinh viên mở `https://campusstay.bid` ở trình duyệt
   thứ hai; mã OTP đi qua email thật, nên đổi email của các sinh viên dưới đây sang hộp thư thật trước (`dien-tap-vps.md`
   việc 5).
4. Đăng nhập quản lý: `manager.tanuyen@fpt.edu.vn` / mật khẩu đã đặt khi chạy backend. Tài khoản này có đủ vai trò
   quản trị, quản lý và nhân viên quầy, nên một người demo được cả kịch bản. Dữ liệu mẫu còn bốn tài khoản
   **theo vai trò**: `quanly@campusstay.test` và `quanly2@campusstay.test` (Quản lý KTX), `quay@campusstay.test` và `quay2@campusstay.test` (Nhân viên KTX, trực ca sáng tòa A và ca chiều tòa B, xem
   **Vận hành → Nhân viên và lịch trực**), chưa có mật khẩu. Muốn cho hội đồng thấy phân quyền: menu **Hệ thống → Tài khoản** → dòng tài khoản →
   **Đặt lại mật khẩu** → **Đồng ý** → lấy mật khẩu tạm trong email "Tài khoản CampusStay của bạn" ở Mailpit → đăng nhập
   ở một trình duyệt khác (lần đầu phải đổi mật khẩu). Nhân viên KTX vẫn mở được trang Thanh toán nhưng không thấy doanh thu, công nợ và không thao tác được với tiền. Trên VPS email `.test` không tới
   được: tạo tài khoản bằng email thật ở **Tạo tài khoản**.
5. Kiểm tra thanh giờ demo (dải xanh nhạt) trên cùng ghi **"Giờ demo: 03/11/2026 08:0x"**. Chữ "lệch -N ngày" là bình thường: dữ liệu mẫu
   ghim giờ demo về ngày 03/11/2026 dù hôm nay là ngày nào.
   Theo cẩm nang, đợt gia hạn đóng ngày 20 tháng cuối kỳ. Dữ liệu mẫu rút ngắn đợt gia hạn còn 01/11–05/11 để trình diễn
   gia hạn, đăng ký mới và xếp phòng liền nhau trong một buổi.
   **Đặt lại từ hôm trước** thì giờ demo đã trôi theo giờ thật (đặt lại trước 2 ngày thì thanh giờ ghi 05/11). Chưa ai bấm
   Tua và giờ demo chưa quá 2 ngày sau mốc thì đưa giờ về mốc mà không xóa dữ liệu, rồi chờ khoảng 30 giây cho backend bật lại:
   - VPS, trong `/opt/campusstay`: `deploy/demo-mark.sh` (mốc khác, chỉ được lùi: `deploy/demo-mark.sh --moc "2026-11-04 08:00"`).
   - Máy dev (PowerShell, thư mục gốc repo): tắt backend trước, rồi `docker compose cp deploy/dat-moc-gio-demo.sql postgres:/tmp/; docker compose exec postgres psql -v ON_ERROR_STOP=1 -U campusstay -d campusstay_fpt -f /tmp/dat-moc-gio-demo.sql`, rồi chạy lại backend.

   Lệnh từ chối ("dùng demo-reset") khi đã có người bấm Tua, hoặc khi giờ demo đã quá 2 ngày sau mốc (tác vụ tự chạy mỗi
   phút theo giờ demo, quá xa thì có thể đã đổi dữ liệu): khi đó phải đặt lại demo. An toàn nhất là đặt lại demo trong
   vòng 2 ngày trước buổi demo.
6. File chỉ số điện nước tháng 11 để nhập ở bước 9: `docs/demo/du-lieu-14-canh/chi-so-dien-nuoc-thang-11-2026.csv`; file tháng 12 để
   nhập ở bước 6b: `docs/demo/du-lieu-14-canh/chi-so-dien-nuoc-thang-12-2026.csv`.
7. Muốn làm bước 2, 3 và 10 bằng điện thoại: cài app **1.3.0** (mục "Làm bước 2 và 3 bằng app Android" bên dưới). App
   1.2.1 vẫn chạy được nhưng không hiện điểm uy tín.
8. **Bấm sẵn lời giải thích của AI** (bước 5), để lúc demo hiện ngay và không phụ thuộc mạng. Cần `ANTHROPIC_API_KEY` trong
   `.env` (`docs/TRIEN-KHAI.md` mục 9). Trên VPS, trước buổi demo:
   1. Từ dữ liệu mới đặt lại, làm đúng bước 2, 2b và 3.
   2. Làm bước 5 tới chỗ **Xem trước** lần đầu → mở DOM_A-102 → **Giải thích bằng AI** → đọc kỹ xem lời có đúng không.
   3. Đặt lại demo bằng `deploy/demo-reset.sh`. Lệnh này giữ lời giải thích, nên buổi demo dùng lại đúng lời đã đọc.
      Lệnh ghi "CẢNH BÁO" về lời giải thích thì làm theo `docs/TRIEN-KHAI.md` mục 4.

   Lời giải thích lưu theo nội dung: đổi câu hỏi khảo sát, trọng số ghép phòng, câu trả lời của người trong phòng hay
   `AI_MODEL` thì phải bấm sẵn lại. Trên máy dev, `scripts/demo-reset` xóa cả lời giải thích.

Sinh viên dùng trong kịch bản (đều là dữ liệu **giả lập**):

| Vai | MSSV | Email (Mailpit) | Ghi chú |
|---|---|---|---|
| Sinh viên A | `AI180001` | `sv001@demo.campusstay.local` | Đang ở DOM_A-101/B2 kỳ Fall2026, gia hạn giường cũ |
| Sinh viên B | `SE200035` | `sv035@demo.campusstay.local` | Sinh viên mới, đăng ký phòng 6 người |
| Sinh viên C | `MC170004` | `sv004@demo.campusstay.local` | Ở DOM_B-101 kỳ Fall2026, dùng điện nước vượt định mức; Fall kết thúc 30/12 mà chưa trả phòng nên từ 01/01 thành "Quá hạn trả phòng", trả phòng ở bước 10 |
| Sinh viên D | `IA170012` | `sv012@demo.campusstay.local` | Ở DOM_B-102 kỳ Fall2026, điểm uy tín 45 (2 vi phạm), dưới mức 50 nên không gia hạn được (bước 2b) |
| Sinh viên E | `IA190002` | `sv002@demo.campusstay.local` | Ở DOM_B-101 kỳ Fall2026 cùng phòng với C, điểm 100; bị ghi vi phạm ở bước 2b |

## Các bước

Thứ tự đã chỉnh so với khung trong đặc tả: bước 9 (nhập chỉ số tháng 11) làm **trước** bước 6, vào ngày 01/12, vì lúc
đó sinh viên kỳ Fall vẫn đang ở. Điện nước tính **một lần cho cả kỳ** (lát 24): tháng 12 hết thì làm bước 6b, ngay sau
bước 6.

| # | Vai trò | Màn hình | Bấm gì | Khán giả cần thấy | ~phút |
|---|---|---|---|---|---|
| 1 | Quản lý | **Tổng quan** (trang chủ) | Chọn kỳ Fall2026 rồi Spring2027 ở ô "Kỳ". Lướt nhóm menu **Phòng và kỳ** → **Tòa nhà**, **Loại phòng**, **Kỳ học → Spring2027 → tab Giá** | Fall2026: lấp đầy **15,0%** (30 đang ở / 200 giường), 14 giường bảo trì. Việc hôm nay có số và nút "Mở". Spring2027: thẻ **Tiền thu kỳ Spring2027** **84.300.000 ₫**, ghi "Chỉ tính kỳ đang chọn"; biểu đồ ghi "của cả KTX (mọi kỳ)" | 1,5 |
| 2 | Sinh viên A | Tab **sinh viên** (Chuẩn bị 3) → **Đăng nhập**, thẻ **Sinh viên** → **Đăng ký phòng** | Nhập `AI180001` → **Gửi mã** → lấy mã ở Mailpit (VPS: hộp thư thật) → nhập mã → **Đăng nhập** → **Đăng ký phòng** → **Gia hạn** → **Giả lập đã chuyển khoản** | Đợt gia hạn đóng 17:00 05/11. Sau khi trả: "Đã thanh toán — Bạn giữ giường DOM_A-101 / B2" | 1 |
| 2b | Quản lý (ghi vi phạm cho E) → Sinh viên D | **Sinh viên** (hồ sơ `IA190002`), rồi **Đăng ký phòng** của sinh viên | Tab quản lý: menu **Vận hành → Sinh viên** → tìm `IA190002` → mở → khung **Điểm uy tín** → **Ghi vi phạm**: ngày 02/11/2026 (bấm ô ngày, chọn ngày 2 trên lịch), nội dung "Phơi quần áo ở hành lang sau khi đã được nhắc", 10 điểm → **Ghi**. Tab sinh viên: đăng xuất A, đăng nhập `IA170012` (mã ở Mailpit) → bấm **Trang chủ** (web mở lại trang lần trước) → **Đăng ký phòng** | Giờ demo vẫn 03/11. Điểm `IA190002`: **100 / 100** → **90 / 100**, nhãn xanh "Đủ điểm đăng ký (tối thiểu 50)", một dòng "Đang tính"; sinh viên có app thì nhận thông báo trong app (chỉ thấy khi có điện thoại cài app, xem `dien-tap-vps.md`). `IA170012`: trang chủ **45 / 100**, nhãn "Điểm của bạn dưới mức tối thiểu 50 nên chưa đăng ký được KTX", 2 vi phạm; màn đăng ký có dải đỏ "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX.", nút **Gia hạn** mờ | 1 |
| 3 | Quản lý → Sinh viên B | Thanh giờ demo, rồi **Đăng ký phòng** của sinh viên | Tab quản lý: thanh giờ demo → **Tùy chọn…** → ô Số ngày gõ `3` → **Tua** → **OK**. Tab sinh viên: đăng xuất D, đăng nhập `SE200035` → **Đăng ký phòng** → Phòng 6 người có điều hòa → **Giữ chỗ** → chọn **Không theo nhóm** → **Giữ chỗ** → xem QR → **Giả lập đã chuyển khoản** | Báo cáo tua có ba dòng tự chạy: đóng 1 phiếu sửa chữa quá hạn xác nhận, đóng 1 đơn đổi phòng, mở đợt kiểm phòng tuần ở tòa B. Giờ demo 06/11, "Đợt đăng ký mới". Có mã QR, nội dung chuyển khoản, đếm ngược hạn giữ chỗ. Trả xong: "Đã thanh toán, chờ xếp phòng" | 2 |
| 4 | Người trình bày | (nói) | — | Chống bán vượt suất: 20 sinh viên giành 5 suất cùng lúc thì đúng 5 người được. Test `ConcurrencyIT.twentyStudents_fiveSlots_exactlyFiveWin` | 0,5 |
| 5 | Quản lý | **Kỳ học → Spring2027 → tab Xếp phòng** | **Xem trước** → bấm vào một phòng (vd. DOM_A-102) xem điểm hợp nhau → kéo xuống dưới bảng → **Giải thích bằng AI** → đóng ngăn chi tiết (nút X hoặc Esc) → **Bỏ bản này** → bật **Cho phép tách nhóm quá lớn** → **Xem trước** → **Xác nhận xếp phòng** → **Xác nhận** | Lần 1: 34 sẽ xếp, **7 ngoại lệ** (nhóm 7 nam GRP7MX không vừa phòng nào). Ngăn chi tiết ghi "Phòng DOM_A-102 · điểm TB 46.5" và bảng "Điểm từng cặp". Khối **Giải thích của AI** (nhãn "AI viết") có dòng đổi "Bạn 1", "Bạn 2"… sang tên thật, một câu tóm tắt, mục "Hợp nhau", có thể có "Cần lưu ý", và câu "Do AI viết, chỉ để tham khảo, không quyết định việc xếp phòng." Đã bấm sẵn (Chuẩn bị 8) thì hiện ngay. Lần 2: **41 sẽ xếp, 0 ngoại lệ**. Sau xác nhận: "Đã xác nhận: tạo 41 booking, đã gửi email cho sinh viên" | 2,5 |
| 9 | Quản lý | **Chốt điện nước**, **Chỉ số điện nước** | Thanh giờ demo → **Tùy chọn…** → ô Số ngày gõ `25` → **Tua** → **OK**. **Chốt điện nước** → thẻ **Tháng nhập chỉ số** → chọn tháng `11/2026` → **Mở tháng**. **Chỉ số điện nước** → **Tải file CSV** (file tháng 11) | Giờ demo 01/12, báo cáo tua có hai dòng: bỏ một lượt kiểm phòng vì đợt trước chưa gửi kết quả, và nhắc 1 sinh viên quá hạn rời KTX. Nhập CSV: hộp kết quả "Đã ghi 8/8 phòng"; mỗi tòa ghi "Đã nhập 4/4 phòng có người ở". Chưa tính tiền: điện nước tính khi hết kỳ (bước 6b) | 1 |
| 6 | Quản lý | **Quầy KTX** | Thanh giờ demo → **Tùy chọn…** → ô Số ngày gõ `34` → **Tua**, đọc báo cáo → **OK**. **Quầy KTX** → tìm `SE200035` (DOM_A-303 / B4, "Đã xếp, chưa nhận phòng") → **Check-in** → biên bản **Tất cả Tốt** → thêm 1 ảnh → **Xác nhận nhận phòng** | Báo cáo tác vụ: Fall2026 **CLOSED**, Spring2027 **ACTIVE** (trạng thái kỳ, nói "đã đóng" / "đang diễn ra"), "1 sinh viên ở lại đúng giường cũ được chuyển kỳ tự động" (sinh viên A), và "OVERSTAY: 29 đơn quá hạn trả phòng" (sinh viên Fall chưa trả phòng, gồm C). Sau khi nhận phòng: thông báo "Đã nhận phòng", trạng thái "Đang ở" | 1,5 |
| 6b | Quản lý | **Chốt điện nước** | **Tổng quan** → Việc hôm nay "Điện nước kỳ Fall2026 chưa phát hành" → **Mở**. Thẻ **Tháng nhập chỉ số** → `12/2026` → **Mở tháng** → **Chỉ số điện nước** → **Tải file CSV** (file tháng 12). Thẻ **Điện nước theo kỳ** → chọn **Fall2026** → **Mở đợt tính** → **Xem trước** → bấm phòng DOM_A-101 → đóng hộp chia tiền → **Phát hành** → **Đồng ý** | Giờ demo 04/01. Nhập 8 phòng. Xem trước: tổng **12.382.000 ₫**, **8 phòng vượt định mức**, 30 hóa đơn; hộp chia tiền DOM_A-101: sinh viên đổi phòng giữa kỳ `GD200003` **38 đêm**, **92.044 ₫**. Phát hành: "Đã phát hành 30 hóa đơn", email "Hóa đơn điện nước kỳ Fall2026" | 2 |
| 7 | Quản lý | **Kỳ học → Spring2027 → tab Đang ở** | Lọc "Đang ở" → dòng `SE200035` → **Đổi phòng**. Chọn giường phòng 4 người: gõ `A-202` để lọc, chọn **DOM_A-202 / B1** (gõ "4 người" thì ra lẫn phòng 8 người "đang có 4 người"). Nhập lý do, tick **Lập biên bản nhận phòng ở phòng mới**, **Tất cả Tốt**, **Đổi phòng** | Chọn giường xong hiện "**Chênh lệch giá: Thu thêm 500.000 ₫** (hóa đơn hạn 7 ngày)". Đổi xong: "Đã chuyển sang DOM_A-202 / B1" | 1 |
| 8 | Quản lý | Thanh giờ demo | Thanh giờ demo → **Tùy chọn…** → ô Số ngày gõ `15` → **Tua** | Báo cáo: "Kỳ Spring2027: **44 booking không đến nhận phòng**, giường được trả lại" (4 sinh viên có giường sẵn trong dữ liệu mẫu + 40 sinh viên vừa xếp ở bước 5 mà chưa ai đến). Không đến nhận phòng hoàn 0% tiền phòng (`REFUND_PERCENT_NO_SHOW`), KTX không thu cọc (lát 23), nên **Cần hoàn** không có khoản mới | 1 |
| 10 | Quản lý (quầy) → Sinh viên C | **Quầy KTX** | **Quầy KTX** → tìm `MC170004` (trạng thái "Quá hạn trả phòng") → **Check-out** → **Tất cả Tốt** → dòng **Đèn trần** chọn **Mất** → tải **một ảnh** và ghi **lý do** ≥ 20 ký tự (bắt buộc vì đơn quá hạn) → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**. Sinh viên trả lời bằng **một trong hai cách**. **(a)** Trên app Android: đăng nhập `MC170004` → **Việc tiếp theo** → **Mở** → **Xem bảng kê** → **Đồng ý** (web của sinh viên không có nút này). **(b)** Không có app: thanh giờ demo → **Tùy chọn…** → gõ `3` → **Tua** | Bảng kê: hư hỏng 75.000 ₫, ở quá hạn 18 ngày 567.000 ₫, "Điện nước tính sau khi kết thúc kỳ", hoàn 0. Cách (b): báo cáo ghi "1 lượt trả phòng được tự quyết toán". Cả hai cách ra cùng số tiền, không còn cọc (lát 23): **hóa đơn bồi thường đèn 75.000 ₫** (đèn trần là đồ dùng chung, 300.000 chia 4 người; 3 bạn cùng phòng nhận hóa đơn phần mình) và **hóa đơn quá hạn 567.000 ₫** (18 ngày 01/01–18/01 × 21.000 × 1,5); hóa đơn điện nước kỳ Fall2026 **691.500 ₫** vẫn còn nợ | 2 |
| 11 | Quản lý | **Tổng quan**, kỳ Spring2027 | — | Lấp đầy **2 đang ở**. Tiền thu **88.800.000 ₫** (= 84.300.000 + 2.000.000 của B + 2.500.000 gia hạn của A). Công nợ có **SE200035 500.000 ₫ quá hạn 8 ngày** (chênh lệch đổi phòng chưa trả); bước 10 làm theo cách b thì là **11 ngày**, các số khác ở dòng này không đổi. Việc hôm nay: không còn dòng điện nước; **31 hóa đơn quá hạn** (30 điện nước kỳ Fall2026 hạn 14/01, quá hạn 5 ngày; 1 của SE200035); làm theo cách b thì điện nước quá hạn 8 ngày. **Xem tất cả** → trang Công nợ → **Xuất CSV** mở được bằng Excel, đúng tiếng Việt | 0,5 |
| 12 | Quản lý + người trình bày | **Nhật ký kiểm toán** | Menu **Hệ thống → Nhật ký kiểm toán** → **Kiểm tra toàn vẹn**. Chạy lệnh sửa lén (mục dưới) → **Kiểm tra toàn vẹn** → **Xem dòng …**. Chạy lệnh khôi phục → **Kiểm tra toàn vẹn** | Lần 1 dải xanh "Đạt". Sau khi sửa lén: dải đỏ "nội dung bị sửa ở dòng …", đúng dòng "Tải ảnh lên" đầu tiên; **Tổng quan** có việc "Nhật ký kiểm toán bị sửa". Sau khi khôi phục: xanh lại | 1,5 |

Tổng ≈ 19 phút (cộng cột phút), dưới giới hạn 20 phút. Quá giờ thì bước 1 chỉ xem Fall2026 và bước 4 nói một câu. Khi chạy thử, các bước bấm đều không phải chờ quá 3 giây. Đo lại
bằng đồng hồ ở buổi diễn tập trên VPS (`dien-tap-vps.md`).

### Tùy chọn, nếu còn 1 phút: dự báo kỳ tới

Làm ngay sau bước 1, lúc giờ demo còn 03/11/2026. Quản lý mở **Tiền → Dự báo kỳ tới**: Spring2027 dự kiến **65 người trên 200 giường (32,5%)**,
khoảng 29,6 đến 35,4%, tiền phòng **131.300.000 ₫**. Nói: "Số do công thức tính từ các kỳ trước, AI chỉ viết nhận xét. Năm kỳ đầu là số giả lập."
Chỉ vào phần chấm lại các kỳ cũ: lệch trung bình 2,9 điểm phần trăm. Nút **Nhận xét bằng AI** chỉ bấm khi máy chủ có `ANTHROPIC_API_KEY`.

### Làm bước 2 và 3 bằng app Android

Thay tab Sinh viên trên web bằng app CampusStay **1.3.0**; các bước khác giữ nguyên. Cài app trước giờ demo (cách tải ở
`docs/TRIEN-KHAI.md` mục 8) và kiểm tra dải vàng đầu màn hình ghi đúng giờ demo. App gọi tới VPS, nên mã OTP đi qua email
thật: sinh viên mẫu có email giả, phải đổi email của A, B, C, D sang hộp thư thật trước (cách làm ở `dien-tap-vps.md`).

App **không có** nút giả lập chuyển khoản. Quản lý bấm thay trên web: **Thanh toán** → tab **Hóa đơn** → mở hóa đơn của
sinh viên → **Giả lập đã chuyển khoản**. App đang mở thì tự đổi sang "Đã thanh toán" trong khoảng 5 giây.

1. **Bước 2, sinh viên A**: nhập `AI180001` → **Gửi mã** → lấy mã trong hộp thư thật (VPS) hoặc Mailpit (máy dev) → **Đăng nhập** → tab **Đăng ký** →
   **Gia hạn** → mã QR hiện ngay dưới đơn. Quản lý giả lập trên web → app hiện "Đã thanh toán / Bạn giữ giường DOM_A-101 / B2".
2. Nút hình người → **Đăng xuất**. Quản lý tua 3 ngày trên web như bước 3.
3. **Bước 3, sinh viên B**: đăng nhập `SE200035` → tab **Đăng ký** → **Phòng 6 người có điều hòa** → **Giữ chỗ** →
   **Không theo nhóm** → **Giữ chỗ**. Quản lý giả lập trên web → app hiện "Đã thanh toán / Chờ xếp phòng".
4. Sau bước 5 (xếp phòng), mở tab **Phòng** rồi kéo xuống để tải lại: thấy tòa, phòng, giường và bạn cùng phòng.

### Lệnh của bước 12 (sửa lén nhật ký)

Cảnh này đóng vai người có quyền quản trị database: tắt trigger chặn sửa, đổi lý do của dòng "Tải ảnh lên" đầu
tiên, rồi bật lại trigger. Cần có dòng đó trước, nên làm **sau bước 6** (ảnh nhận phòng). Mỗi lệnh phải in `UPDATE 1`; in `UPDATE 0`
là chưa có ảnh nào được tải lên.

Trên VPS demo, trong `/opt/campusstay`:

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/sua-len-nhat-ky.sql
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < docs/demo/khoi-phuc-nhat-ky.sql
```

Trên máy dev Windows (PowerShell), ở thư mục gốc của repo:

```powershell
docker compose cp docs/demo/sua-len-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_fpt -f /tmp/sua-len-nhat-ky.sql
docker compose cp docs/demo/khoi-phuc-nhat-ky.sql postgres:/tmp/; docker compose exec postgres psql -U campusstay -d campusstay_fpt -f /tmp/khoi-phuc-nhat-ky.sql
```

Nói thẳng với hội đồng giới hạn: người có quyền quản trị database vẫn tính lại được cả chuỗi và sửa luôn kết quả kiểm tra
cũ. Gửi mã băm ra ngoài hệ thống là hướng phát triển.

## Dự phòng: một bước lỗi thì làm gì

- **Hệ thống trên VPS không chạy được, hoặc mạng hỏng**: chiếu video demo dự phòng. Video dài 16,5 phút, đủ 12 bước, có
  chú thích chữ, không tiếng. File `campusstay-demo.mp4` (20 MB) nằm ở `docs/demo/video/` trên máy đã quay; thư mục này
  được gitignore nên không có trong repo, và Leader tải bản sao lên Google Drive. Mục lục từng bước nằm trong
  `muc-luc.txt` cùng thư mục, để tua tới đúng bước đang hỏng. Video quay trên máy dev với dữ liệu mẫu (20/12/2026):
  sinh viên dùng web, không dùng app, nên bước 10 làm theo cách (b). Video khác kịch bản một chỗ: bước 5 không có lời
  giải thích của AI vì máy quay không có khóa API (màn ghi "Chưa có giải thích của AI"). Quay lại: `scripts/demo-video/README.md`
  (đặt lại demo, chạy backend và web, rồi `node quay.mjs`, khoảng 17 phút).
- **Bước 12 quên khôi phục**: chạy lại lệnh khôi phục rồi bấm **Kiểm tra toàn vẹn**. Cả hai lệnh chạy lại nhiều lần vẫn
  đúng. Nhật ký báo đỏ không chặn nghiệp vụ nào, các bước khác vẫn đi được.

- **Thanh giờ demo không ghi 03/11 lúc chuẩn bị** (đặt lại từ hôm trước): chạy lệnh đưa giờ về mốc ở mục Chuẩn bị, bước 5.
  Lệnh báo "dùng demo-reset" thì đặt lại demo.
- **Bước 10 không có điện thoại**: làm theo cách (b), tua 3 ngày. Số tiền giống cách (a); bước 11 dùng số của cách (b).
- **Quên mật khẩu quản lý / không đăng nhập được**: tham số `--app.bootstrap-admin.password` chỉ có tác dụng khi
  database trống, nên cách nhanh nhất là đặt lại demo (script) rồi chạy lại backend.
- **Không thấy email OTP**: kiểm tra Mailpit chạy (`docker compose ps`). Mã có hạn 5 phút, bấm **Gửi mã** lại.
- **Tua nhầm quá xa**: giờ demo không lùi được. Bước đã qua thì bỏ, đi tiếp bước sau và nói kết quả bằng lời; hoặc đặt lại
  demo (~2 phút, chuẩn bị sẵn một máy thứ hai đã đặt lại là chắc nhất).
- **Bước 3 (sinh viên B) lỗi**: bỏ qua; ở bước 6 chọn một sinh viên khác trong danh sách "Đã xếp, chưa nhận phòng" để
  check-in và đổi phòng ở bước 7. Bước 11 khi đó tiền thu ít hơn 2.000.000 ₫.
- **Bước 5 AI không trả lời** (màn ghi "Chưa có giải thích của AI"): bấm **Thử lại** một lần. Vẫn không được thì nói: "AI chỉ
  giải thích thêm, không tham gia xếp phòng, nên AI hỏng thì việc xếp phòng vẫn chạy như thường", rồi đi tiếp.
- **Bước 5 còn ngoại lệ**: bấm vào ngoại lệ → **Xếp tay** vào một giường trống, rồi xác nhận.
- **Bước 9 nhập CSV báo lỗi**: nhập tay chỉ số cuối của 8 phòng có người ở theo file CSV (cột `elec_curr`, `water_curr`).
- **Bước 10 không tìm thấy MC170004 ở Quầy KTX**: đã bị trả phòng trước đó. Chọn sinh viên Fall2026 khác còn "Quá hạn trả phòng"
  (vd. `AI190006`), quyết toán sẽ khác số nhưng cùng công thức.
- **Hai người cùng thao tác trên một máy**: không sao, nhưng đăng xuất trước khi đổi vai trò; một trình duyệt chỉ giữ một
  phiên đăng nhập.

## Câu hỏi phản biện thường gặp

| Câu hỏi | Trả lời ngắn | Test chứng minh |
|---|---|---|
| Nhiều người cùng bấm giữ chỗ thì có bán vượt suất không? | Không: 20 người giành 5 suất, đúng 5 người được; cùng người bấm 5 lần chỉ có 1 đơn | `registration/ConcurrencyIT` |
| Hai nhân viên cùng bấm xếp phòng hay check-in một lúc? | Chỉ một lần có hiệu lực, không lỗi 500 | `allocation/AllocationRaceIT`, `operations/CheckInIT.twoClerksAtOnce_oneRecord_no500` |
| Chuyển khoản thiếu, thừa, trễ, trùng thì sao? | Ghi nhận đúng trạng thái, không trừ suất hai lần; webhook gửi lại không cộng tiền hai lần | `registration/PaymentIT`, `registration/WebhookIT` |
| Sinh viên bấm "Tôi đã chuyển khoản" mà không chuyển thì sao? | Hóa đơn không đổi; chỉ giao dịch thật mới làm hóa đơn thành đã trả. Suất được giữ thêm một lần, quản lý từ chối thì về hạn cũ, ít nhất 2 giờ | `registration/PaymentReportIT` |
| Quản lý ghi tay rồi SePay mới báo, có cộng hai lần không? | Không: cùng mã giao dịch và số tiền thì chỉ là một giao dịch, kể cả khi hai bên tới cùng lúc | `registration/PaymentReportConcurrencyIT` |
| Xếp phòng dựa vào đâu, có tách nhóm bạn không? | Điểm hợp nhau từ khảo sát; nhóm được giữ nguyên, quá lớn thì báo ngoại lệ hoặc tách khi được cho phép | `allocation/AllocatorTest`, `allocation/AllocationIT` |
| AI có quyết định ai ở phòng nào không? | Không. Thuật toán xếp phòng chạy xong rồi AI mới viết lời giải thích cho quản lý đọc; AI hỏng thì vẫn xác nhận xếp phòng được | `allocation/ExplanationIT.failures_saveNothing_andCommitStillWorks` |
| Dữ liệu gì của sinh viên được gửi cho AI? | Câu trả lời khảo sát và điểm từng cặp của "Bạn 1", "Bạn 2"…, kèm cùng khóa / cùng ngành có hay không. Không gửi tên, MSSV, email, tên khóa, tên ngành, số phòng | `allocation/ExplanationIT.nothingIdentifiable_isSent` |
| Sinh viên đòi xóa dữ liệu thì sao? | Xong hết nợ và lượt ở thì gửi yêu cầu, quản lý duyệt thì tài khoản bị ẩn danh. Chứng từ tiền, ảnh và nhật ký giữ lại kèm MSSV | `privacy/ErasureIT` |
| Vì sao không xóa sạch cả nhật ký? | Nhật ký nối thành chuỗi băm để chống sửa, xóa một dòng là đứt chuỗi. Vì vậy dòng nhật ký mới không ghi tên và số tài khoản đầy đủ | `privacy/ErasureIT.approve_anonymises_andKeepsTheBooks` |
| Hai sinh viên cùng giành chỗ cuối của khung giờ thăm? | Chỉ một người được, người kia thấy còn bao nhiêu chỗ | `familyday/FamilyDayRaceIT` |
| Tên người thân giữ bao lâu? | 90 ngày sau ngày gia đình rồi tự xóa; nhật ký không ghi tên, chỉ còn số liệu | `familyday/GuestJobsIT` |
| Tiền điện nước chia thế nào, có lệch đồng nào không? | Chia theo số đêm ở, phần dư chia theo phần dư lớn nhất, tổng khớp từng đồng | `utility/UtilitySplitTest.spec44_nights`, `operations/UtilityRunIT.spec44_preview_nights` |
| Định mức tính thế nào? | Theo phòng, cả kỳ: 200 số điện, 12 khối nước; phần vượt chia theo đêm hoặc chia đều (cài đặt) | `utility/UtilitySplitTest.spec44_equal` |
| Đổi phòng giữa kỳ thì điện nước tính sao? | Đêm ở chia theo từng phòng, một hóa đơn hai dòng | `operations/UtilityRunIT.transferMidTerm_sharePerRoom` |
| Trả phòng có trừ cọc không? | Không, KTX không thu cọc (lát 23). Hư hỏng và ở quá hạn thành hóa đơn đủ số; tiền phòng hoàn theo lý do rời | `operations/CheckOutIT`, `operations/NoDepositIT`, `selfservice/OverstaySettlementIT` |
| Không đến nhận phòng thì sao? | Quá hạn thì tự hủy, giường trả lại; tiền phòng hoàn theo tỉ lệ cấu hình (mặc định 0%) | `operations/JobsIT` |
| Cọc thu trước lát 23 tính vào "Tiền thu" thế nào? | Cọc không phải doanh thu: phần cọc trong hóa đơn đăng ký được trừ khỏi tiền phòng; khoản hoàn cọc không trừ thêm lần nữa | `operations/DashboardMoneyIT.revenue_oldDeposit_notRevenue_refundNotSubtracted` |
| Chuyển khoản lúc 23:30 ngày 31/10 tính vào tháng nào? | Tháng 10, vì tính theo giờ Việt Nam | `operations/DashboardMoneyIT.revenue_monthByVietnamTime` |
| Tỷ lệ lấp đầy tính thế nào? | Đang ở + đã xếp trên số giường dùng được (không tính giường bảo trì, dành cho nhân viên) | `operations/DashboardOccupancyIT.handComputed` |
| File CSV công nợ có an toàn khi mở bằng Excel? | Có BOM để Excel đọc đúng tiếng Việt; ô bắt đầu bằng `= + - @` được chặn thành chữ | `operations/DashboardMoneyIT.csv_bomHeaderVietnameseAndFormulaGuard`, `common/CsvCellsTest` |
| Tổng quan có chậm khi dữ liệu lớn? | 2.000 sinh viên, 5.000 hóa đơn: mỗi API dưới 1 giây | `operations/DashboardPerfIT` |
| Sinh viên giữ chỗ mà chưa trả có tính là nợ không? | Không. Chưa trả chỉ mất chỗ giữ; hóa đơn đăng ký chỉ tính là nợ khi đơn đã được nhận (chờ xếp phòng hoặc đã xếp) | `operations/DashboardMoneyIT.debts_registrationHolds_notDebt` |
| Ai xem được tiền? | Quản lý; nhân viên quầy chỉ xem lấp đầy, đơn và việc hôm nay | `operations/DashboardPermissionIT` |
| Nhật ký có chống được người sửa thẳng database không? | Phát hiện được việc sửa, xóa, chèn dòng và sửa file ảnh, chỉ đúng chỗ hỏng. Không chống được người có quyền quản trị tính lại cả chuỗi và sửa cả kết quả kiểm tra cũ | `audit/AuditCheckIT`, `audit/AuditChainIT`, `audit/AuditDemoSqlIT` |
| Nhiều người thao tác cùng lúc thì chuỗi có bị rẽ nhánh? | Không: 20 giao dịch ghi cùng lúc cho một chuỗi thẳng, không khóa chết | `audit/AuditChainIT.twentyWritersOneChain`, `auditThenRowLockDoesNotDeadlock` |
| Tua giờ có làm sai hạn đăng nhập/OTP? | Không, hạn đăng nhập và OTP theo giờ thật | `jobs/DemoClockIT`, `common/RealTimeGuardTest` |
| Điểm uy tín tính thế nào, có lệch không? | Không lưu điểm: mỗi lần cần thì lấy điểm ban đầu (100) trừ điểm của các vi phạm chưa hủy; hủy vi phạm thì điểm trở lại ngay. Đúng 50 vẫn đăng ký được, 49 thì không | `registration/CreditIT.cancel_restoresScore_keepsRow`, `registration/CreditGateIT.scoreEqualMin_allowed` |
| Mỗi người một tài khoản theo vai trò được không? | Được. Quản trị tạo tài khoản, gán vai trò, khóa, đặt lại mật khẩu; mật khẩu tạm gửi qua email, lần đầu đăng nhập phải đổi. Đổi vai trò hay khóa có hiệu lực ngay | `auth/AccountAdminIT.create_mailsTempPassword_andForcesChange`, `roleChange_takesEffectImmediately`, `lock_revokesTokens_unlock_doesNotReviveThem` |
| Đặt lại demo từ hôm trước thì giờ demo có trôi? | Có trôi theo giờ thật, nhưng một lệnh đưa giờ về 03/11 08:00 mà không xóa dữ liệu; tác vụ đã chạy cho ngày sau sẽ chạy lại đúng. Lệnh từ chối khi đã bấm Tua, khi giờ demo đã quá 2 ngày sau mốc, hay khi mốc nằm sau giờ demo | `jobs/DemoMarkSqlIT`, `deploy/test/demo-mark-test.sh` |
| Phục hồi bản sao lưu thì giờ demo có đổi? | Không: giờ demo về đúng như lúc tạo bản sao lưu. Máy thật (không lệch giờ) không bị đổi gì | `jobs/DemoMarkSqlIT.restore_keepsDemoTime`, `restore_realServer_offsetStaysZero` |
| Kịch bản này có chắc chạy được? | Có, cả kịch bản được chạy tự động bằng API mỗi lần build, và được chạy bằng tay trên màn hình ở lát 31 | `DemoScriptIT`, `docs/demo/chay-thu-lat-31.md` |

## Hạn chế đã biết

Các điểm còn lại, không gặp trong kịch bản trên. Các lỗi từng ghi ở đây đã sửa ở lát 23, 26 và 28 (đổi xuống phòng
rẻ khi còn nợ chênh lệch, nhận phòng sớm đơn gia hạn, đổi mã tài sản đã dùng, ảnh xem trước, hai biên bản dùng chung
ảnh, số phòng sắp theo chữ, đơn của loại phòng đã ngừng, nạp lại dữ liệu mẫu, ô CSV bắt đầu bằng tab hay xuống dòng);
ngày 21/12/2026 sửa thêm nhãn trạng thái đè cột ở Quầy KTX và mốc thời gian sau giờ demo trong dữ liệu mẫu. Danh sách đầy đủ
kèm test ở `docs/nghiep-vu/xep-loai-ton-dong.md`.

- Hai bản xem trước xếp phòng có thể cùng "đang mở" nếu bấm xem trước đồng thời. Bản xác nhận sau luôn bị báo hết
  hiệu lực, nên không xếp trùng (chấp nhận, mục 33 trong file xếp loại).
- Biểu đồ tiền thu theo tháng tính mọi kỳ, còn thẻ "Tiền thu kỳ …" chỉ tính kỳ đang chọn; khi hai kỳ chồng tháng thì
  hai số khác nhau. Đây là cố ý, màn Tổng quan ghi rõ phạm vi ở cả hai chỗ.
- App Android hiện điểm uy tín từ bản 1.3.0. Bản 1.2.1 không hiện; sinh viên điểm thấp bấm gia hạn trên bản đó vẫn
  nhận đúng câu từ chối của máy chủ.
- Giờ demo chạy theo giờ thật kể từ lúc nạp dữ liệu (nạp trước 2 ngày thì bắt đầu ở 05/11, sát giờ đóng gia hạn). Đưa
  về mốc bằng lệnh ở mục Chuẩn bị; lệnh này không làm được sau khi đã bấm Tua hay khi đã trôi quá 2 ngày.
