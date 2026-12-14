# Lát 31: kịch bản demo

**Trạng thái:** BA duyệt 15/12/2026.

**Nguồn:** [đặc tả giai đoạn 3](2026-12-15-phien-ban-3-giai-doan-3-design.md) mục 3, 4; `docs/demo/kich-ban-demo.md` (161 dòng, khoảng 18,5 phút, đã sửa dần qua lát 23–30); [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) dòng T2, 32, C1.

## 1. Xong khi

- Người làm đã chạy toàn bộ kịch bản trên một bản hệ thống mới đặt lại, đúng như người trình bày sẽ làm. Mọi con số và mọi câu "khán giả cần thấy" khớp với màn hình. Chỗ nào lệch đã sửa.
- Có lệnh đưa giờ demo về đúng mốc bắt đầu trước buổi demo, không phải xóa dữ liệu. Phục hồi bản sao lưu thì giờ demo đúng như lúc sao lưu (dòng T2, 32).
- Bước 5 có chỗ trống ghi rõ "phần AI, lát 32 điền".
- Các mục "Chuẩn bị", "Dự phòng", "Câu hỏi phản biện" và "Hạn chế đã biết" đúng với phiên bản 3: điểm uy tín, điện nước theo kỳ, không thu cọc, tài khoản theo vai trò, app 1.3.0.
- Tổng thời gian không quá 20 phút.
- Có danh sách diễn tập trên VPS với điện thoại thật (dòng C1), để người điều phối và BA làm sau khi merge.
- Toàn bộ test đạt.

## 2. Ngoài phạm vi

- Phần AI (lát 32) và đo tải (lát 33).
- Thêm tính năng mới để demo đẹp hơn.
- Đổi dữ liệu mẫu, trừ khi chạy thử thấy kịch bản không thể khớp nếu không đổi. Nếu phải đổi thì ghi rõ lý do trong PR.

## 3. Các việc

1. **Chạy thử toàn bộ.**
   - Dựng hệ thống trên máy bằng database riêng, không đụng `campusstay_fpt` của BA, rồi đặt lại demo.
   - Làm từng bước theo kịch bản trên web. Bước nào kịch bản ghi làm bằng app mà không có điện thoại thì đánh dấu để diễn tập ở mục 5.
   - Ghi lại số thật và thời gian thật của từng bước.
2. **Sửa kịch bản theo kết quả chạy thử.**
   - Con số lệch thì tìm nguyên nhân trước.
   - Nếu kịch bản viết sai thì sửa kịch bản.
   - Nếu hệ thống sai thì viết test, sửa, và thêm dòng vào bảng xếp loại.
3. **Mốc giờ demo (T2, 32).** Hiện `demo_clock` chỉ lưu độ lệch so với giờ thật. Đặt lại demo hôm trước thì hôm sau giờ demo đã trôi thêm một ngày. Cần:
   - Một lệnh trên VPS đưa giờ demo về một mốc cho trước, mặc định 03/11/2026 08:00, mà không xóa dữ liệu.
   - Sao lưu rồi phục hồi thì giờ demo đúng như lúc sao lưu.
   - Có test hoặc script kiểm chạy lại được. Ghi cách dùng vào `TRIEN-KHAI.md` và mục "Chuẩn bị" của kịch bản.
4. **Chừa chỗ cho AI ở bước 5.** Chỉ ghi chỗ sẽ bấm và câu "lát 32 điền". Không đổi các con số của bước 5.
5. **Danh sách diễn tập trên VPS** (dòng C1). Gồm: làm bước 2 và 3 bằng app 1.3.0 trên điện thoại thật, tự nhận phòng, khiếu nại bằng app, và đăng nhập OTP qua email thật hay cách lấy mã trên VPS. Danh sách ghi rõ ai làm, cần chuẩn bị gì. Người làm lát này không tự chạy danh sách đó trên VPS.

## 4. Kiểm tra

- PR kèm bảng ghi lại kết quả chạy thử: mỗi bước một dòng, gồm số thật, thời gian thật, đạt hay đã sửa gì.
- Lệnh mốc giờ có test.
- Một người review mới, không tham gia viết, đọc lại kịch bản trong vai người trình bày lần đầu cầm kịch bản. Câu hỏi để rà: có bước nào mơ hồ, thiếu chỗ bấm hay thiếu điều kiện trước không?
- Chạy đủ test backend, web (test, lint, build) và app.

## 5. Sau khi merge (người điều phối làm, cần BA đồng ý)

Triển khai, đặt lại demo trên VPS, rồi cùng BA diễn tập theo danh sách ở mục 3.5. Kết quả ghi vào bảng xếp loại, dòng C1.

## 6. Để người làm tự quyết

- Lệnh mốc giờ là script riêng, hay thêm tùy chọn vào `demo-reset.sh` và các script sao lưu, phục hồi.
- Cách trình bày bảng kết quả chạy thử.
