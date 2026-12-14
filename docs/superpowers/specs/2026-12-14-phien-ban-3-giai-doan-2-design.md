# Phiên bản 3, giai đoạn 2: thiết kế lại giao diện web và app

**Trạng thái:** BA duyệt 14/12/2026.

**Nguồn:** [đặc tả giai đoạn 1](2026-12-13-phien-ban-3-giai-doan-1-design.md) mục 6 (những gì để dành cho giai đoạn 2); [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) 20 dòng gán `GĐ2`; định hướng BA gửi ngày 14/12/2026 (soạn cùng Gemini, đã rà lại).

## 1. Vì sao làm

Backend đã vững sau giai đoạn 1. Giao diện thì chưa trông như một sản phẩm thật. Web nhân viên mang nguyên vẻ mặc định của Ant Design 6. Các màn làm ở lát 22 và 25 sơ sài hơn hẳn phần còn lại. Có những lỗi hiển thị nguy hiểm khi demo, ví dụ tải số liệu lỗi mà Tổng quan vẫn hiện `0 ₫`.

**Xong giai đoạn 2 thì:**
- **Hội đồng** thấy một sản phẩm nhất quán: web nhân viên, web sinh viên và app trông cùng một nhà, có bản sắc CampusStay. Khi demo trực tiếp không gặp lỗi hiển thị nào.
- **Nhân viên** nhìn lướt là biết việc nào cần làm trước: nhãn trạng thái rõ, bảng gọn, không vỡ khung trên laptop 13–14 inch.
- **Sinh viên** thấy rõ tiền và điểm uy tín của mình trên cả web và app. Hóa đơn không còn dòng cọc.

## 2. Mục tiêu, không làm, và điều coi là thất bại

**Mục tiêu**
- Một bộ thiết kế chung (màu, chữ, khoảng cách, bo góc, nhãn trạng thái) dùng cho cả web và app.
- Mọi màn có đủ ba trạng thái đang tải, trống và lỗi. Không màn nào hiện số giả khi tải lỗi.
- Xử lý đủ 20 dòng `GĐ2` trong bảng xếp loại.
- App 1.3.0 hiện điểm uy tín và bỏ dòng cọc.

**Không làm**
- Không sắp xếp lại luồng nghiệp vụ, không đổi route, không đổi quy tắc. Lỗi nghiệp vụ phát hiện thêm thì ghi vào bảng xếp loại, không sửa ở đây.
- Không thay Ant Design. Không thêm Tailwind hay thư viện giao diện khác.
- Không làm chế độ tối. Không làm app iPhone.
- Không làm web nhân viên thành giao diện điện thoại. Xem mục 5.3.

**Điều coi là thất bại, dù chạy được**
- Kịch bản demo không còn khớp với màn hình.
- App 1.2.1 đang cài bị lỗi vì backend đổi.
- Giao diện mới nhưng mỗi màn một kiểu. Đó chính là thứ giai đoạn này phải chữa.
- Trông như trang chính thức của Trường ĐH FPT, không phải sản phẩm CampusStay.

## 3. Ràng buộc

- **App 1.2.1:** API chỉ được thêm trường, không đổi hay xóa trường app đang đọc. Giữ đến hết bảo vệ, vì máy đã cài không tự cập nhật.
- **Test hiện có:** web 80 test, app 278 test, backend toàn bộ. Tất cả phải đạt sau mỗi lát. Test được phép sửa khi chữ hiển thị đổi có chủ ý. Test vẫn phải kiểm đúng hành vi cũ: không xóa phép kiểm nào để cho qua.
- **Kịch bản demo** (`docs/demo/kich-ban-demo.md`): lát nào đổi tên nút, nhãn hay vị trí thao tác thì sửa kịch bản trong cùng PR. Thứ tự các bước demo giữ nguyên.
- **Chữ tiếng Việt:** font chọn phải có đủ dấu tiếng Việt. Font đóng gói cùng web và app, không tải từ CDN bên ngoài.
- **Chuẩn tối thiểu:** tương phản chữ đạt WCAG AA. Vùng chạm trên app tối thiểu 44×44. Mọi thao tác trên web dùng được bằng bàn phím.

## 4. Cách làm đã chọn

**Các cách đã cân nhắc**

| Cách | Được | Mất |
|---|---|---|
| **A. Giữ Ant Design, đổi bộ biến giao diện ở một chỗ, thêm vài thành phần dùng chung của CampusStay** | Mọi màn đổi cùng lúc, đồng bộ; test ít phải sửa; luồng giữ nguyên | Khung vẫn là Ant Design, nét riêng phải nằm ở thành phần dùng chung |
| B. Thay bằng Tailwind/shadcn | Tự do về hình thức | Thực chất viết lại khoảng 36 màn, vỡ gần hết test web, lệch kịch bản demo |
| C. Giữ Ant Design, đè CSS lên từng màn | Nhanh lúc đầu | Khó giữ đồng bộ, dễ vỡ mỗi lần nâng Ant Design |

**BA chọn A** (14/12/2026). App Flutter làm theo cùng tinh thần: một `ThemeData` chung dùng cùng màu và chữ với web.

**Bản sắc:** BA chọn dựa trên màu cam FPT. Cam là màu nhấn (nút chính, mục đang chọn, điểm nhấn số liệu). Nền và chữ dùng màu trung tính, để không trông như trang của trường. Hiện cả web lẫn app đã dùng cam `#F37021` làm màu chính (`App.tsx`, `mobile/lib/main.dart`). Giai đoạn 2 giữ màu này làm gốc, rồi dựng thang màu, màu trạng thái và màu trung tính quanh nó.

## 5. Các lát

Mỗi lát một session riêng, như giai đoạn 1. Khi bắt đầu mỗi lát, người điều phối viết đặc tả ngắn của lát đó và BA duyệt. Session của lát lập kế hoạch, làm, mở PR. BA merge. Triển khai lên VPS khi BA đồng ý.

| Lát | Nội dung | Dòng tồn đọng |
|---|---|---|
| **27. Nền thiết kế** | (1) Làm trước tiên: thêm trường số đã hoàn vào API hàng chờ hoàn tiền, chỉ thêm, có test. (2) Chốt bộ thiết kế: ghi vào `DESIGN.md`, làm 2–3 mẫu màn Tổng quan để **BA duyệt bằng mắt** trước khi áp rộng. (3) Áp bộ biến vào Ant Design. Dựng khung trang nhân viên và sinh viên, thẻ số liệu, nhãn trạng thái, ba trạng thái đang tải, trống, lỗi. (4) Áp ba trạng thái vào Tổng quan, Công nợ, Nhật ký | 64 (phần API), 56, 62 |
| **28. Web nhân viên** | Áp thiết kế lên toàn bộ màn nhân viên. Làm lại bố cục các màn lát 22 (tài khoản), lát 25 (điểm uy tín trong chi tiết sinh viên) và bảng sinh viên. Màn hoàn tiền ghi "còn lại" | 64 (phần màn), 3, 6, 13, 15, 41, 71, 72, 51, 31, C5 |
| **29. Web sinh viên** | 6 màn sinh viên. Thêm chỗ sinh viên xem điểm uy tín và danh sách vi phạm của mình (API `/api/v1/me/credit` đã có) | 19, 20 |
| **30. App 1.3.0** | Theme mới, hiện điểm uy tín, bỏ dòng cọc (màn quyết toán, câu chữ ở màn tài khoản hoàn tiền). Làm lại biểu tượng. Danh sách thử trên máy thật để BA cắm máy Android chạy một lượt | 74, 77, C2, C3, C4; 19, 20 nếu app cũng mắc |

Thứ tự: 27 → 28 → 29 → 30. Lát 28 và 29 cùng dựa trên khung của lát 27, nên không chạy song song với 27.

### 5.1 Quy trình skill thiết kế trong mỗi lát

Theo file quy trình BA gửi, có chỉnh cho hợp dự án:

1. **Bộ thiết kế và luồng:** `ui-ux-pro-max` hoặc `impeccable` (init, shape). Chạy ở lát 27. Các lát sau đọc `DESIGN.md`, không chốt lại.
2. **Bố cục trang:** `frontend-design`. Không dùng `taste-skill`, vì skill đó dành cho trang giới thiệu và marketing.
3. **Thành phần tương tác:** `lucian-uxui` chỉ dùng khi Ant Design không có sẵn thứ cần. Mỗi lần dùng phải map biến `--ux-*` sang bộ biến CampusStay.
4. **Điện thoại:** `mobile-app-ui-design` cho app (lát 30). `impeccable adapt` cho web sinh viên ở khổ 375px.
5. **Rà soát:** `web-design-guidelines`, `impeccable audit` và `polish`. Do **một người review mới** làm: một subagent không tham gia viết code. Cách này thay cho việc nhắc BA gõ `/clear`.
6. **Kiểm bằng trình duyệt:** Playwright hoặc trình duyệt có sẵn, ở hai khổ: 1366px và 375px. App kiểm bằng test Flutter (có `small_screen_test`) và danh sách thử trên máy thật.

### 5.2 Ba trạng thái

- **Đang tải:** khung xám (skeleton) đúng hình nội dung sắp hiện.
- **Trống:** một câu nói vì sao trống và việc nên làm tiếp, nếu có.
- **Lỗi:** báo không tải được và có nút thử lại. Không bao giờ hiện số `0`, "chưa có" hay "chưa kiểm tra" thay cho lỗi. Đây là gốc của các dòng 56 và 62.

### 5.3 Web nhân viên trên điện thoại (dòng C5)

Web nhân viên nhắm laptop 1366px. Ở 375px, các màn quầy và chi tiết sinh viên không được vỡ khung hay cuộn ngang cả trang. Không thiết kế riêng cho điện thoại. *(Người điều phối quyết, BA có thể đổi.)*

## 6. Để người làm tự quyết

- Font cụ thể, thang khoảng cách và bo góc. Lát 27 đề xuất trong các mẫu màn để BA chọn.
- `DESIGN.md` đặt ở đâu trong repo, và cách chia sẻ bộ biến giữa web và app (một file nguồn hay hai bản ghi tay khớp nhau).
- Tên và vị trí các thành phần dùng chung.
- Cách sửa từng dòng tồn đọng, miễn có test hoặc bước kiểm ghi lại được.

## 7. Câu hỏi còn mở

Không có. Bộ màu chi tiết và font sẽ do BA duyệt bằng mẫu màn ở lát 27.
