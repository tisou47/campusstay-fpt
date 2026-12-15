# Lát 32: AI giải thích ghép phòng, và sửa B1

**Trạng thái:** BA duyệt 15/12/2026, gồm K1–K4.

**Nguồn:** [đặc tả giai đoạn 3](2026-12-15-phien-ban-3-giai-doan-3-design.md) mục 3 (BA duyệt 15/12/2026); dòng B1 của [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md); `docs/demo/kich-ban-demo.md` bước 5; các chỗ `[[PENDING lát 32]]` trong `docs/ho-so`.

## 1. Xong khi

- Quản lý mở một phòng trong bản xem trước xếp phòng, bấm **Giải thích bằng AI**, và đọc được lời giải thích tiếng Việt: vì sao những người này hợp nhau, điểm nào nên để ý.
- Dữ liệu gửi sang Claude không có tên, MSSV, email, số phòng hay id nào. Có test chứng minh.
- AI lỗi, chậm hoặc chưa có khóa thì màn chỉ báo "Chưa có giải thích của AI". Xem trước, xác nhận và xếp tay vẫn chạy như cũ. Có test.
- Lời giải thích đã có thì dùng lại, kể cả sau khi bấm **Xem trước** lần nữa hoặc đặt lại demo.
- Sinh viên chỉ giả lập chuyển khoản được cho hóa đơn của chính mình (B1).
- Hồ sơ, hướng dẫn triển khai và kịch bản demo đã điền phần AI. Toàn bộ test đạt.

## 2. Ngoài phạm vi

- AI không tham gia xếp phòng. Không sửa `Allocator`, `Compatibility` và mã băm bản xem trước.
- Không có màn xem chi phí, không có chỗ hỏi đáp tự do, không tự giải thích hàng loạt mọi phòng.
- Không thay đổi app Android. Không thêm mục vào màn Cấu hình.
- Đo tải (lát 33).

## 3. Khác với thiết kế đã duyệt

Đọc code xong, bốn chỗ phải làm khác hoặc nói rõ hơn:

| # | Đã duyệt | Đề xuất | Vì sao |
|---|---|---|---|
| K1 | Lưu theo phòng trong **một bản xem trước** | Lưu theo **nội dung gửi đi**. Cùng những câu trả lời và điểm đó thì dùng lại lời cũ, ở bản xem trước nào cũng được | Kịch bản bấm **Xem trước** ngay lúc demo, nên luôn ra một bản mới. Lưu theo bản thì phần bấm sẵn trước buổi bảo vệ không bao giờ dùng được |
| K2 | Bấm sẵn một lượt trước buổi bảo vệ | `deploy/demo-reset.sh` **giữ lại** các lời giải thích đã lưu | Chỉ xem trước được sau khi tua qua ngày đóng gia hạn (05/11), mà tua rồi thì phải đặt lại demo. Đặt lại hiện đang xóa cả database |
| K3 | Chỉ gửi câu trả lời khảo sát | Gửi thêm **điểm từng cặp** và **cùng khóa / cùng ngành: có hay không**. Không gửi tên khóa, tên ngành | Khóa và ngành chiếm 40% điểm. Thiếu chúng, AI sẽ giải thích sai lý do điểm cao hay thấp |
| K4 | B1: chỉ quản lý được giả lập chuyển khoản | Nhân viên giả lập được mọi hóa đơn. **Sinh viên chỉ giả lập được hóa đơn của mình**, hóa đơn khác thì 404 | Bước 2 và 3 của kịch bản demo cho sinh viên tự bấm nút này trên web. Khóa hẳn với sinh viên sẽ làm hỏng kịch bản, `DemoScriptIT` và `DemoSeedIT` |

## 4. Thiết kế

### 4.1 Luồng

1. Trong ngăn chi tiết phòng, quản lý bấm **Giải thích bằng AI**.
2. Web gọi `POST /api/v1/admin/allocation-batches/{id}/rooms/{roomId}/explanation`. Chỉ `DORM_MANAGER`, vì mỗi lời gọi mới tốn tiền.
3. Backend lấy phòng từ kết quả đã lưu của bản xem trước, đọc câu trả lời khảo sát hiện tại của những người trong phòng, rồi dựng nội dung gửi đi.
4. Tính SHA-256 của nội dung, model và câu lệnh. Có trong bảng thì trả luôn. Chưa có thì gọi Claude, kiểm kết quả, lưu, rồi trả.

Không giữ transaction hay kết nối database trong lúc chờ Claude. Đây là đúng loại lỗi đã gặp ở lát 19.

### 4.2 Nội dung gửi đi

- Câu hỏi khảo sát đang dùng: câu hỏi, nhãn mức 1 và mức 5, trọng số.
- Mỗi người: nhãn "Bạn 1", "Bạn 2"…, đang ở sẵn hay mới, các câu trả lời 1–5 hoặc "chưa làm khảo sát".
- Mỗi cặp có trong kết quả: điểm lối sống, tổng điểm, cùng khóa có/không, cùng ngành có/không.

Thứ tự "Bạn 1, Bạn 2" xếp theo nội dung, không theo id, để sau khi đặt lại demo mã băm vẫn giống. Web tự đổi "Bạn 1" sang tên thật bằng một dòng chú giải; backend trả kèm thứ tự sinh viên.

Phòng có dưới 2 người đã làm khảo sát thì không gọi AI. Nút bị mờ, kèm lý do.

### 4.3 Gọi Claude

| Mục | Chọn |
|---|---|
| Thư viện | SDK Java chính thức `com.anthropic:anthropic-java`, không tự viết HTTP |
| Model | `claude-haiku-5-5`, theo ý "nhanh và rẻ" BA đã duyệt. Đổi được bằng biến `AI_MODEL` |
| Mức suy nghĩ | `effort: low`. Không gửi `temperature` (model này từ chối) |
| Dạng trả lời | Structured output: `tomTat` (1–2 câu), `diemHop` (tối đa 3 ý), `canLuuY` (tối đa 3 ý) |
| Thời gian chờ | 20 giây, không tự gọi lại. Người dùng có nút **Thử lại** |
| `max_tokens` | Đủ chỗ cho cả phần suy nghĩ (khoảng 4.000), vì phần này tính chung |

Câu lệnh cho AI yêu cầu: chỉ dựa trên dữ liệu đã cho; không đoán giới tính, tính cách hay hoàn cảnh; không khuyên đổi người hay đổi phòng; viết tiếng Việt dễ hiểu. Nội dung câu hỏi khảo sát do quản lý sửa được nên đặt trong phần dữ liệu, không đặt trong phần chỉ dẫn.

**Coi là lỗi, không lưu:** hết giờ, mã lỗi HTTP, `stop_reason` khác `end_turn` (gồm `refusal`, `max_tokens`), kết quả rỗng hoặc quá dài, hay nhắc tới "Bạn N" không có trong phòng.

**Chi phí ước tính:** khoảng 1.500 token vào và 1.000 token ra, tức dưới 0,001 USD một phòng với Haiku 5.5 (0,10 / 0,50 USD mỗi triệu token). Với Opus 5.5 (4 / 20 USD) là khoảng 0,03 USD một phòng.

### 4.4 Lưu và cấu hình

- Migration V27: bảng `ai_explanations` gồm mã băm (khóa chính), model, kết quả JSON, số token vào và ra, thời điểm tạo. Không có id sinh viên. Hai người bấm cùng lúc thì giữ dòng ghi trước.
- `.env`: `ANTHROPIC_API_KEY` (để trống là **tắt hẳn** phần AI, như cách `FIREBASE_KEY` đang làm) và `AI_MODEL`. Thêm vào `application.yml`, `docker-compose.prod.yml`, `deploy/.env.example`.
- Khóa không được xuất hiện trong log. Log mỗi lần gọi: model, số token, số mili giây, kết quả hoặc loại lỗi. Không log nội dung.
- `demo-reset.sh`: xuất bảng `ai_explanations` trước khi xóa, nạp lại khi backend đã sẵn sàng. Xuất hoặc nạp lỗi thì cảnh báo và đặt lại demo vẫn chạy tiếp. Lần đặt lại đầu tiên sau khi nâng cấp, bảng có thể chưa tồn tại. Cập nhật `deploy/test/demo-reset-test.sh`.

### 4.5 Trên màn hình

Ngăn chi tiết phòng thêm một khối dưới bảng "Điểm từng cặp":

```
[Giải thích bằng AI]

Giải thích của AI                          [nhãn: AI viết]
Bạn 1: Nguyễn Văn A · Bạn 2: Trần Văn B · Bạn 3: Lê Văn C
<tóm tắt>
Hợp nhau:    • …
Cần lưu ý:   • …
Do AI viết, chỉ để tham khảo, không quyết định việc xếp phòng.
```

- Đang gọi: nút xoay, phần còn lại của ngăn vẫn dùng được.
- Lỗi: "Chưa có giải thích của AI" và nút **Thử lại**. Không hiện thông báo đỏ.
- Đổi phòng thì không hiện lời giải thích của phòng trước.
- Hiện chữ thuần, không hiển thị HTML. Theo `DESIGN.md`, kiểm ở 1366 và 375 điểm ảnh.

### 4.6 Sửa B1

- `DemoPaymentController.simulate`: người gọi là sinh viên thì hóa đơn phải của chính họ, nếu không trả 404 như khi không tìm thấy hóa đơn.
- Sửa FR-47 ở R3, BR-TT-10 ở `quy-tac.md` và R3, dòng B1 ở bảng xếp loại, bảng endpoint và đoạn "Difference from Report 3" ở R4 mục 3.4.

## 5. Test

Mọi test chạy với máy chủ Claude giả, không gọi mạng thật và không cần khóa.

- **Không lộ dữ liệu:** bắt nội dung gửi đi và kiểm không chứa tên, MSSV, email, khóa, ngành, số phòng của bất kỳ ai trong phòng.
- **Dùng lại:** hai bản xem trước giống nhau chỉ gọi Claude một lần; đổi một câu trả lời thì gọi lại.
- **Lỗi:** hết giờ, 500, 429, `refusal`, `max_tokens`, JSON hỏng, khóa trống. Tất cả trả "chưa có giải thích", không lưu, và sau đó vẫn xác nhận xếp phòng được.
- **Quyền:** chỉ quản lý KTX gọi được.
- **Không đổi xếp phòng:** test xếp phòng hiện có đạt, không sửa.
- **Web:** có kết quả, đang tải, lỗi rồi thử lại, đổi phòng, dưới 2 người làm khảo sát.
- **B1:** sinh viên trả hóa đơn của mình được, hóa đơn của người khác thì 404, quản lý và kế toán được.

## 6. Tài liệu

- Điền mọi chỗ `[[PENDING lát 32]]` ở R1, R2, R3 (actor, mục 4.6 AI-01, EI-10), R4 (component diagram, mục 3.6), R6 và mũi tên EI-10 ở `r1-context.puml`. Sửa các câu đang nói sản phẩm chưa có AI.
- R3 mục 4.6 cần ngưỡng chất lượng. Đề xuất: trên 10 phòng của dữ liệu mẫu, **10/10** không sai so với câu trả lời khảo sát, và ít nhất **9/10** trả lời trong 20 giây. Ghi là ngưỡng **chưa đo**; kết quả thật điền ở lát 20e.
- Thêm yêu cầu, test case và dòng truy vết cho AI vào R3, R4, R5. Số liệu R5 chỉ đổi khi có lần chạy thật, ghi thành một lần chạy mới.
- Phần ước lượng mức dùng AI của nhóm không làm ở đây (lát 20e).
- `docs/TRIEN-KHAI.md`: cách BA tạo khóa, đặt hạn mức chi tiêu, dán khóa, kiểm tra và đổi khóa.
- `docs/demo/kich-ban-demo.md`: điền bước 5, cách bấm sẵn trước buổi bảo vệ, cách nói khi AI không trả lời.
- Chạy `npm run build` và `npm test` trong `docs/ho-so/build`, commit file sinh ra.

## 7. Sau khi merge

1. **BA:** tạo tài khoản ở Claude Console, nạp tiền, đặt hạn mức chi tiêu, tạo khóa và tự dán vào `.env` trên VPS.
2. **Người điều phối, khi BA đồng ý:** sao lưu, cập nhật VPS, kiểm log.
3. **Cùng làm:** chạy 10 phòng thật để đo ngưỡng ở mục 6. Nếu Haiku viết chưa tốt thì đổi `AI_MODEL` và đo lại.

## 8. Để người làm tự quyết

- Câu chữ cụ thể của câu lệnh gửi AI, tên lớp, cách chia file.
- Cách xuất và nạp bảng trong `demo-reset.sh`, miễn giữ đúng mục 4.4.
- Giới hạn độ dài từng ý, miễn khối giải thích không dài quá một màn hình ở 1366 điểm ảnh.
