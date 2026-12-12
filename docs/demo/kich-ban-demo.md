# Kịch bản demo CampusStay FPT (~17 phút)

Kịch bản đi được **từ dữ liệu mẫu mới nạp**, không phải sửa ngày bằng tay. Toàn bộ các bước 2–10 cũng được chạy tự động
bằng API trong test `DemoScriptIT` (mỗi lần build), nên nếu test xanh thì kịch bản đi được.

## Chuẩn bị (trước giờ demo, ~5 phút)

1. Đặt lại dữ liệu: `.\scripts\demo-reset.ps1` (Windows) hoặc `./scripts/demo-reset.sh`. Script hỏi lại trước khi xóa
   database; gõ `xoa` để đồng ý.
2. Chạy backend với profile `demo` (script in sẵn lệnh), rồi `cd frontend && npm run dev`.
3. Mở 2 tab: http://localhost:5173 (ứng dụng) và http://localhost:8025 (Mailpit, xem mã OTP).
4. Đăng nhập quản lý: `manager.tanuyen@fpt.edu.vn` / mật khẩu đã đặt khi chạy backend. Tài khoản này có đủ vai trò
   quản lý, nhân viên quầy và kế toán, nên một người demo được cả kịch bản.
5. Kiểm tra thanh cam trên cùng ghi **"Giờ demo: 03/11/2026 08:0x"**. Chữ "lệch -N ngày" là bình thường: dữ liệu mẫu
   ghim giờ demo về ngày 03/11/2026 dù hôm nay là ngày nào.
6. File chỉ số điện nước tháng 11 để nhập ở bước 9: `docs/demo/chi-so-dien-nuoc-thang-11-2026.csv`.

Sinh viên dùng trong kịch bản (đều là dữ liệu **giả lập**):

| Vai | MSSV | Email (Mailpit) | Ghi chú |
|---|---|---|---|
| Sinh viên A | `AI180001` | `sv001@demo.campusstay.local` | Đang ở DOM_A-101/B2 kỳ Fall2026, gia hạn giường cũ |
| Sinh viên B | `SE200035` | `sv035@demo.campusstay.local` | Sinh viên mới, đăng ký phòng 6 người |
| Sinh viên C | `MC170004` | `sv004@demo.campusstay.local` | Ở DOM_B-101 kỳ Fall2026, dùng điện nước vượt định mức; Fall kết thúc 31/12 mà chưa trả phòng nên từ 02/01 thành "Quá hạn trả phòng", trả phòng ở bước 10 |

## Các bước

Thứ tự đã chỉnh so với khung trong đặc tả: bước 9 (điện nước tháng 11) làm **trước** bước 6, vào ngày 01/12, vì lúc đó
sinh viên kỳ Fall vẫn đang ở. Sau ngày 04/01 Fall đã đóng.

| # | Vai trò | Màn hình | Bấm gì | Khán giả cần thấy | ~phút |
|---|---|---|---|---|---|
| 1 | Quản lý | **Tổng quan** (trang chủ) | Chọn kỳ Fall2026 rồi Spring2027 ở ô "Kỳ". Lướt menu **Tòa nhà**, **Loại phòng**, **Kỳ học → Spring2027 → tab Giá** | Fall2026: lấp đầy **15,0%** (30 đang ở / 200 giường), 14 giường bảo trì. Việc hôm nay có số và nút "Mở". Spring2027: tiền thu **84.300.000 ₫**, cọc tách riêng 37.000.000 ₫ | 1,5 |
| 2 | Sinh viên A | Đăng nhập tab **Sinh viên** → **Đăng ký phòng** | Nhập `AI180001` → **Gửi mã** → lấy mã ở Mailpit → **Gia hạn** → **Giả lập đã chuyển khoản** | Đợt gia hạn đóng 17:00 05/11. Sau khi trả: "Đã thanh toán — Bạn giữ giường DOM_A-101 / B2" | 1 |
| 3 | Quản lý → Sinh viên B | Thanh cam → **Tùy chọn…** 3 ngày → **Tua**. Rồi đăng nhập `SE200035` → **Đăng ký phòng** | Phòng 6 người có điều hòa → **Giữ chỗ** → **Giữ chỗ** (không theo nhóm) → xem QR → **Giả lập đã chuyển khoản** | Giờ demo 06/11, "Đợt đăng ký mới". Có mã QR, nội dung chuyển khoản, đếm ngược hạn giữ chỗ. Trả xong: "Đã thanh toán, chờ xếp phòng" | 1,5 |
| 4 | Người trình bày | (nói) | — | Chống bán vượt suất: 20 sinh viên giành 5 suất cùng lúc thì đúng 5 người được. Test `ConcurrencyIT.twentyStudents_fiveSlots_exactlyFiveWin` | 1 |
| 5 | Quản lý | **Kỳ học → Spring2027 → tab Xếp phòng** | **Xem trước** → bấm vào một phòng xem điểm hợp nhau → **Bỏ bản này** → bật **Cho phép tách nhóm quá lớn** → **Xem trước** → **Xác nhận xếp phòng** → **Xác nhận** | Lần 1: 34 sẽ xếp, **7 ngoại lệ** (nhóm 7 nam GRP7MX không vừa phòng nào). Lần 2: **41 sẽ xếp, 0 ngoại lệ**. Sau xác nhận: "Đã xác nhận", sinh viên nhận email | 2,5 |
| 9 | Quản lý | Thanh cam → **Tùy chọn…** 25 ngày. **Chốt điện nước** → chọn tháng `11/2026` → **Mở kỳ chốt**. **Chỉ số điện nước** → **Tải file CSV** (file ở trên). **Chốt điện nước** → **Xem trước** → **Phát hành** → **Đồng ý** | Giờ demo 01/12. Nhập CSV: "Đã nhập 4/4 phòng" mỗi tòa. Xem trước: tổng **728.000 ₫**, **3 phòng vượt định mức**, từng phòng có đêm-người, điện/nước dùng và định mức. Phát hành: 9 hóa đơn | 2 |
| 6 | Quản lý | Thanh cam → **Tùy chọn…** 34 ngày. **Quầy KTX** → tìm `SE200035` → **Check-in** | Báo cáo tác vụ: Fall2026 **CLOSED**, Spring2027 **ACTIVE**, "1 sinh viên ở lại đúng giường cũ được chuyển kỳ tự động" (sinh viên A). Biên bản: **Tất cả OK**, thêm 1 ảnh, **Xác nhận nhận phòng** → "Đang ở" | 1,5 |
| 7 | Quản lý | **Kỳ học → Spring2027 → tab Đang ở** → lọc "Đang ở" → dòng `SE200035` → **Đổi phòng** | Chọn giường phòng 4 người (gõ "4 người" để lọc, vd. DOM_A-202 / B1). Hiện "**Chênh lệch giá: Thu thêm 500.000 ₫** (hóa đơn hạn 7 ngày)". Nhập lý do, tick **Lập biên bản nhận phòng ở phòng mới**, **Tất cả OK**, **Đổi phòng** | 1 |
| 8 | Quản lý | Thanh cam → **Tùy chọn…** 15 ngày | Báo cáo: "Spring2027: **44 booking không đến nhận phòng**, giường được trả lại" (4 sinh viên có giường sẵn trong dữ liệu mẫu + 40 sinh viên vừa xếp ở bước 5 mà chưa ai đến). **Thanh toán → Cần hoàn**: mỗi người một khoản hoàn cọc 500.000 ₫ | 1 |
| 10 | Quản lý (quầy) → Sinh viên C → Kế toán | **Quầy KTX** → tìm `MC170004` (trạng thái "Quá hạn trả phòng") → **Check-out** | **Tất cả Tốt**, dòng **Đèn trần** chọn **Mất**; vì đơn quá hạn nên bắt buộc tải **một ảnh** và ghi **lý do** (≥ 20 ký tự) → **Tính quyết toán** → **Lập biên bản và gửi bảng kê**. Bản xem trước ghi hư hỏng 300.000 và hóa đơn 335.000 vì chưa chia cho bạn cùng phòng; bảng kê gửi đi mới là số đúng. Sinh viên trả lời bằng **một trong hai cách**. **(a)** Trên app Android: đăng nhập `MC170004` → **Việc tiếp theo** → **Mở** → **Xem bảng kê** → **Đồng ý** (web của sinh viên không có nút này). **(b)** Không có app: thanh cam → **Tùy chọn…** 3 ngày → **Tua**, báo cáo ghi "1 lượt trả phòng được tự quyết toán". Cả hai cách ra cùng số tiền: cọc 500.000 trả phần bồi thường đèn 75.000 (đèn trần là đồ dùng chung, 300.000 chia 4 người; 3 bạn cùng phòng nhận hóa đơn phần mình) rồi tiền ở quá hạn 17 ngày (02/01–18/01) × 21.000 × 1,5 = 535.000: cọc còn 425.000 trả một phần, **hóa đơn quá hạn 110.000 ₫**; hoàn cọc 0, hóa đơn điện nước tháng 11 vẫn còn nợ. Rồi **Thanh toán → Cần hoàn** → dòng cọc của `AI200031` (không đến, bước 8) → **Đã hoàn**: ngày mặc định là ngày demo (19/01/2027 với cách a, 22/01/2027 với cách b), nhập mã tham chiếu → **Lưu** | 1,5 |
| 11 | Quản lý | **Tổng quan**, kỳ Spring2027 | — | Lấp đầy **2 đang ở**. Tiền thu **88.800.000 ₫** (= 84.300.000 + 2.000.000 của B + 2.500.000 gia hạn của A). Cọc đã hoàn 500.000 ₫ (của `AI200031`). Công nợ có **SE200035 500.000 ₫ quá hạn 8 ngày** (chênh lệch đổi phòng chưa trả); bước 10 làm theo cách b thì là **11 ngày**, các số khác ở dòng này không đổi. Việc hôm nay: kỳ điện nước 12/2026 chưa phát hành, 10 hóa đơn quá hạn (9 điện nước tháng 11 và 1 của SE200035). **Xem tất cả** → trang Công nợ → **Xuất CSV** mở được bằng Excel, đúng tiếng Việt | 0,5 |
| 12 | Quản lý + người trình bày | Menu **Nhật ký kiểm toán** → **Kiểm tra toàn vẹn**. Chạy lệnh sửa lén (mục dưới) → **Kiểm tra toàn vẹn** → **Xem dòng …**. Chạy lệnh khôi phục → **Kiểm tra toàn vẹn** | Lần 1 dải xanh "Đạt". Sau khi sửa lén: dải đỏ "nội dung bị sửa ở dòng …", đúng dòng "Đánh dấu đã hoàn tiền" của bước 10; **Tổng quan** có việc "Nhật ký kiểm toán bị sửa". Sau khi khôi phục: xanh lại | 1,5 |

Tổng ≈ 16–17 phút. Khi chạy thử, các bước bấm đều không phải chờ quá 3 giây.

### Làm bước 2 và 3 bằng app Android

Thay tab Sinh viên trên web bằng app CampusStay; các bước khác giữ nguyên. Cài app trước giờ demo (cách tải ở
`docs/TRIEN-KHAI.md` mục 8) và kiểm tra dải vàng đầu màn hình ghi đúng giờ demo.

App **không có** nút giả lập chuyển khoản. Quản lý bấm thay trên web: **Thanh toán** → tab **Hóa đơn** → mở hóa đơn của
sinh viên → **Giả lập đã chuyển khoản**. App đang mở thì tự đổi sang "Đã thanh toán" trong khoảng 5 giây.

1. **Bước 2, sinh viên A**: nhập `AI180001` → **Gửi mã** → lấy mã ở Mailpit → **Đăng nhập** → tab **Đăng ký** →
   **Gia hạn** → mã QR hiện ngay dưới đơn. Quản lý giả lập trên web → app hiện "Đã thanh toán / Bạn giữ giường DOM_A-101 / B2".
2. Nút hình người → **Đăng xuất**. Quản lý tua 3 ngày trên web như bước 3.
3. **Bước 3, sinh viên B**: đăng nhập `SE200035` → tab **Đăng ký** → **Phòng 6 người có điều hòa** → **Giữ chỗ** →
   **Không theo nhóm** → **Giữ chỗ**. Quản lý giả lập trên web → app hiện "Đã thanh toán / Chờ xếp phòng".
4. Sau bước 5 (xếp phòng), mở tab **Phòng** rồi kéo xuống để tải lại: thấy tòa, phòng, giường và bạn cùng phòng.

### Lệnh của bước 12 (sửa lén nhật ký)

Cảnh này đóng vai người có quyền quản trị database: tắt trigger chặn sửa, đổi lý do của dòng "Đánh dấu đã hoàn tiền" đầu
tiên, rồi bật lại trigger. Cần có dòng đó trước, nên làm **sau bước 10**. Mỗi lệnh phải in `UPDATE 1`; in `UPDATE 0`
là chưa có khoản nào được đánh dấu đã hoàn.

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

- **Bước 12 quên khôi phục**: chạy lại lệnh khôi phục rồi bấm **Kiểm tra toàn vẹn**. Cả hai lệnh chạy lại nhiều lần vẫn
  đúng. Nhật ký báo đỏ không chặn nghiệp vụ nào, các bước khác vẫn đi được.

- **Quên mật khẩu quản lý / không đăng nhập được**: chạy lại backend với `--app.bootstrap-admin.password=...` chỉ có tác
  dụng khi database trống. Cách nhanh nhất: đặt lại demo (script) rồi chạy lại.
- **Không thấy email OTP**: kiểm tra Mailpit chạy (`docker compose ps`). Mã có hạn 5 phút, bấm **Gửi mã** lại.
- **Tua nhầm quá xa**: giờ demo không lùi được. Bước đã qua thì bỏ, đi tiếp bước sau và nói kết quả bằng lời; hoặc đặt lại
  demo (~2 phút, chuẩn bị sẵn một máy thứ hai đã đặt lại là chắc nhất).
- **Bước 3 (sinh viên B) lỗi**: bỏ qua; ở bước 6 chọn một sinh viên khác trong danh sách "Đã xếp, chưa nhận phòng" để
  check-in và đổi phòng ở bước 7. Bước 11 khi đó tiền thu ít hơn 2.000.000 ₫.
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
| Xếp phòng dựa vào đâu, có tách nhóm bạn không? | Điểm hợp nhau từ khảo sát; nhóm được giữ nguyên, quá lớn thì báo ngoại lệ hoặc tách khi được cho phép | `allocation/AllocatorTest`, `allocation/AllocationIT` |
| Tiền điện nước chia thế nào, có lệch đồng nào không? | Chia theo số đêm ở, phần dư chia theo phần dư lớn nhất, tổng khớp từng đồng | `operations/UtilityPreviewIT`, `operations/UtilityIssueIT` |
| Đổi phòng giữa tháng thì điện nước tính sao? | Đêm ở chia theo từng phòng | `operations/UtilityPreviewIT.transferOn15_nightsSplitBetweenRooms` |
| Trả phòng trừ cọc thế nào? | Cọc − hư hỏng − nợ điện nước và chênh lệch giá chưa trả; âm thì lập hóa đơn bồi thường | `operations/CheckOutIT`, `operations/UtilityCheckOutIT`, `operations/SettlementMinorsIT` |
| Không đến nhận phòng thì sao? | Quá hạn thì tự hủy, giường trả lại; cọc vào hàng chờ hoàn, tiền phòng hoàn theo tỉ lệ cấu hình | `operations/JobsIT` |
| "Tiền thu" trên Tổng quan có tính cọc không? | Không. Là tiền thực nhận trừ khoản đã hoàn; cọc hiện riêng | `operations/DashboardMoneyIT.revenue_depositApart` |
| Chuyển khoản lúc 23:30 ngày 31/10 tính vào tháng nào? | Tháng 10, vì tính theo giờ Việt Nam | `operations/DashboardMoneyIT.revenue_monthByVietnamTime` |
| Tỷ lệ lấp đầy tính thế nào? | Đang ở + đã xếp trên số giường dùng được (không tính giường bảo trì, dành cho nhân viên) | `operations/DashboardOccupancyIT.handComputed` |
| File CSV công nợ có an toàn khi mở bằng Excel? | Có BOM để Excel đọc đúng tiếng Việt; ô bắt đầu bằng `= + - @` được chặn thành chữ | `operations/DashboardMoneyIT.csv_bomHeaderVietnameseAndFormulaGuard`, `dashboard/CsvCellsTest` |
| Tổng quan có chậm khi dữ liệu lớn? | 2.000 sinh viên, 5.000 hóa đơn: mỗi API dưới 1 giây | `operations/DashboardPerfIT` |
| Sinh viên giữ chỗ mà chưa trả có tính là nợ không? | Không. Chưa trả chỉ mất chỗ giữ; hóa đơn đăng ký chỉ tính là nợ khi đơn đã được nhận (chờ xếp phòng hoặc đã xếp) | `operations/DashboardMoneyIT.debts_registrationHolds_notDebt` |
| Ai xem được tiền? | Quản lý và kế toán; nhân viên quầy chỉ xem lấp đầy, đơn và việc hôm nay | `operations/DashboardPermissionIT` |
| Nhật ký có chống được người sửa thẳng database không? | Phát hiện được việc sửa, xóa, chèn dòng và sửa file ảnh, chỉ đúng chỗ hỏng. Không chống được người có quyền quản trị tính lại cả chuỗi và sửa cả kết quả kiểm tra cũ | `audit/AuditCheckIT`, `audit/AuditChainIT`, `audit/AuditDemoSqlIT` |
| Nhiều người thao tác cùng lúc thì chuỗi có bị rẽ nhánh? | Không: 20 giao dịch ghi cùng lúc cho một chuỗi thẳng, không khóa chết | `audit/AuditChainIT.twentyWritersOneChain`, `auditThenRowLockDoesNotDeadlock` |
| Tua giờ có làm sai hạn đăng nhập/OTP? | Không, hạn đăng nhập và OTP theo giờ thật | `jobs/DemoClockIT`, `common/RealTimeGuardTest` |
| Kịch bản này có chắc chạy được? | Có, cả kịch bản được chạy tự động bằng API mỗi lần build | `DemoScriptIT` |

## Hạn chế đã biết

Các lỗi nhỏ đã biết, chưa sửa, không gặp trong kịch bản trên:

- Đổi lên phòng đắt hơn (hóa đơn chênh lệch chưa trả) rồi đổi xuống lại: hệ thống vẫn tạo khoản hoàn trong khi hóa đơn
  cũ còn mở.
- Check-in sớm booking gia hạn đúng giường trong khi booking kỳ cũ còn "Đang ở": tác vụ chuyển kỳ bỏ qua, phải trả phòng
  kỳ cũ bằng tay.
- Đổi mã một mục tài sản đã có trong biên bản làm hỏng mốc tính hư hỏng.
- Ảnh xem trước có thể rò bộ nhớ trình duyệt nếu đóng trang trước khi ảnh tải xong.
- Hai biên bản tạo cùng lúc có thể dùng chung một ảnh (chỉ nhân viên làm được).
- Hai bản xem trước xếp phòng có thể cùng "đang mở" nếu bấm xem trước đồng thời.
- Số phòng / nhãn giường sắp theo chuỗi (101, 1001, 102…).
- Đơn thuộc loại phòng đã ngừng hoạt động bị bỏ qua lặng lẽ khi xem trước xếp phòng.
- Chạy lại seed demo đặt lại trạng thái bảo trì cho 2 giường R8.
- Phòng bị vô hiệu sau tháng nhưng vẫn có đêm ở không hiện trên màn hình nhập chỉ số (CSV vẫn nhập được).
- Trường quyết toán vẫn tên `unpaidUtilityAmount` dù đã gồm cả nợ chênh lệch giá; không có số riêng cho chênh lệch giá.
- Biểu đồ tiền thu theo tháng tính mọi kỳ, còn thẻ "Tiền thu kỳ …" chỉ tính kỳ đang chọn; khi hai kỳ chồng tháng thì
  hai số khác nhau.
- Thời điểm "cập nhật lúc" do database tự ghi theo giờ thật, không theo giờ demo.
- File CSV công nợ chặn ô bắt đầu bằng `= + - @`, nhưng chưa chặn ô bắt đầu bằng ký tự tab hoặc xuống dòng.
- Cột "Quá hạn lâu nhất (ngày)" ghi 0 ngày với hóa đơn mới quá hạn chưa đủ 24 giờ.
- Thẻ "Cọc" tính cả KTX, không lọc theo kỳ như "Tiền thu kỳ …" bên cạnh.
- Tiền điện nước trừ vào cọc khi trả phòng không tính là "tiền thu" (không có tiền chuyển vào), mà nằm trong "cọc đã quyết toán".
- Khi tải số liệu lỗi, trang Công nợ và các thẻ Tổng quan hiện 0 ₫ thay vì báo lỗi.
- Đặt lại demo nên làm ngay trước buổi demo: giờ demo chạy theo giờ thật kể từ lúc nạp dữ liệu (nạp trước 2 ngày thì
  bắt đầu ở 05/11, sát giờ đóng gia hạn).
