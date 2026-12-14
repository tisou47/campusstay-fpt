# Phiên bản 3, giai đoạn 3: demo, AI giải thích ghép phòng, đo tải, hồ sơ

**Trạng thái:** BA duyệt 15/12/2026.

**Nguồn:** [đặc tả giai đoạn 1](2026-12-13-phien-ban-3-giai-doan-1-design.md) mục 5 (giai đoạn 3 gồm hồ sơ, demo, bằng chứng); [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) 7 dòng `GĐ3`; `BAN-GIAO-V1.md` mục 6 và `BAN-GIAO-V2.md` mục 5 (hướng phát triển AI: "Ghép phòng bằng học máy"); trao đổi với BA ngày 15/12/2026.

## 1. Vì sao làm

Đích cuối của phiên bản 3 là bảo vệ SEP490. Nghiệp vụ (giai đoạn 1) và giao diện (giai đoạn 2) đã xong và đã chạy trên VPS. Giai đoạn 3 chuẩn bị những thứ hội đồng sẽ xem: một buổi demo chạy trơn, một điểm ứng dụng AI, số đo tải thật và bộ hồ sơ.

BA thêm phần AI vào giai đoạn này. Trước đây AI chỉ được ghi là hướng phát triển, nay làm thật nhưng theo cách đơn giản hơn: gọi API của một dịch vụ AI có sẵn thay vì tự huấn luyện mô hình. Theo yêu cầu của BA, kịch bản demo làm trước, phần AI làm sau, vì AI không làm đổi kịch bản đáng kể (mục 3).

## 2. Mục tiêu, không làm, và điều coi là thất bại

**Mục tiêu**
- Kịch bản demo đúng với hệ thống hiện tại, từng con số đã được chạy thử, và đã diễn tập trên VPS có điện thoại thật.
- Quản lý xem được lời giải thích do AI viết cho từng phòng trong bản xem trước xếp phòng.
- Có số đo tải ngày nhận phòng và số đo thời gian nhập 5.000 sinh viên, đo trên VPS.
- Bộ hồ sơ SEP490 đủ theo trang yêu cầu, trừ phần nghiên cứu (BA chốt 12/12/2026).
- Xử lý đủ 7 dòng `GĐ3`.

**Không làm**
- AI không quyết định ai ở với ai. Thuật toán xếp phòng, mã băm bản xem trước và các test hiện có giữ nguyên.
- Không tự huấn luyện mô hình. Không thêm AI vào chỗ nào khác.
- Không thêm tính năng nghiệp vụ mới.

**Điều coi là thất bại, dù chạy được**
- AI lỗi hoặc mất mạng mà xếp phòng cũng hỏng theo.
- Gửi tên, MSSV hay email của sinh viên ra dịch vụ AI.
- Kịch bản demo có con số không khớp khi chạy thật.
- Hồ sơ bịa biên bản họp, ngày giảng viên đồng ý hay đóng góp của từng người. Khai báo dùng AI sai thực tế.

## 3. Phần AI: hướng A, AI giải thích kết quả ghép

**Các hướng đã cân nhắc**

| Hướng | Được | Mất |
|---|---|---|
| **A. AI giải thích kết quả ghép** | Thuật toán giữ nguyên. AI hỏng thì hệ thống vẫn chạy. Kịch bản chỉ thêm một cú bấm | AI không quyết định việc ghép |
| B. AI chấm điểm hợp nhau thay công thức trọng số | Đúng nghĩa "AI ghép phòng" | Hàng trăm cặp phải chấm, tốn và chậm; phải lưu điểm để bản xem trước khớp lúc xếp thật; kết quả demo đổi |
| C. AI hỗ trợ sinh viên (trợ lý nội quy) | Dễ thấy | Ra khỏi ghi chú gốc về ghép phòng |

**BA chọn A** (15/12/2026).

**Thiết kế đã chốt**
- **Gọi Claude API (Anthropic) từ backend.** Khóa API chỉ nằm trong `.env` trên máy chủ, trình duyệt không bao giờ thấy. Model cụ thể chọn lúc làm, ưu tiên loại nhanh và rẻ.
- **Dữ liệu gửi đi:** chỉ câu trả lời khảo sát của những người trong phòng, gắn nhãn "Bạn 1, Bạn 2…". Không gửi tên, MSSV, email hay bất cứ gì định danh được.
- **Lưu lại:** mỗi lời giải thích gắn với một phòng trong một bản xem trước. Bấm lại thì dùng bản đã lưu, không gọi lại. Lời giải thích không đi vào mã băm của bản xem trước.
- **Khi AI lỗi, hết thời gian chờ, hoặc chưa có khóa:** màn báo "Chưa có giải thích của AI", mọi phần khác chạy như cũ. Có một cấu hình để tắt hẳn phần AI.
- **Ghi rõ trên màn** là lời giải thích do AI viết, chỉ để tham khảo, không quyết định việc xếp phòng.
- **Trước buổi bảo vệ:** bấm qua một lượt các phòng sẽ trình bày để lời giải thích được lưu sẵn, phòng khi mất mạng.
- **BA tự làm:** tạo tài khoản Anthropic, nạp tiền, tạo khóa API, dán khóa vào `.env` trên VPS. Claude không nhập khóa hộ.

**Ảnh hưởng tới kịch bản demo.** Ở bước 5, các con số (34 xếp được, 7 ngoại lệ, rồi 41 xếp được, 0 ngoại lệ) phụ thuộc vào nhóm và số giường, không phụ thuộc điểm hợp nhau. AI chỉ thêm một cú bấm "Giải thích" ở đó. Vì vậy làm kịch bản trước, chừa chỗ ở bước 5.

## 4. Các lát

Mỗi lát một đặc tả ngắn do người điều phối viết, BA duyệt, rồi một session làm và mở PR. BA merge. Triển khai lên VPS khi BA đồng ý.

| Lát | Nội dung | Tồn đọng |
|---|---|---|
| **31. Kịch bản demo** | Rà và chạy thử toàn bộ kịch bản trên hệ thống hiện tại, sửa mọi chỗ lệch. Thêm lệnh đặt mốc giờ demo. Chừa chỗ cho AI ở bước 5. Sau khi merge thì diễn tập trên VPS với điện thoại thật | T2, 32, C1 |
| **32. AI giải thích ghép phòng** | Như mục 3. Điền bước 5 của kịch bản | — |
| **33. Đo tải** | Đo tải ngày nhận phòng và thời gian nhập 5.000 sinh viên trên VPS. Sửa các lỗi nhỏ của script đo tải | T5, 9, H12 |
| **20. Hồ sơ SEP490** | Làm cuối, khi hệ thống đã chốt. Gồm thử dựng hệ thống từ đầu trên máy sạch cho Report 6, và khai báo dùng AI đúng thực tế (cả Claude Code khi làm dự án, cả Claude API trong sản phẩm) | C6 |

Thứ tự: 31 → 32 → 33 → 20.

## 5. Để người làm tự quyết

- Model Claude cụ thể, câu lệnh gửi cho AI, độ dài lời giải thích.
- Nơi lưu lời giải thích: bảng mới hay cột mới, miễn không đụng mã băm của bản xem trước.
- Cách chia việc trong từng lát.
