# Chi tiết kỹ thuật bảy thuật toán của CampusStay

Tài liệu ôn hỏi đáp, đi kèm slide 14–21. Nội dung lấy từ mã nguồn. Đường dẫn mã tính từ
`backend/src/main/java/vn/edu/fpt/campusstay/`.

| # | Thuật toán | Loại | Độ phức tạp | Slide |
|---|---|---|---|---|
| 1 | Giữ suất không bán vượt | Khóa bi quan theo nhóm, đếm lại | Một truy vấn đếm trong lúc giữ khóa | 15 |
| 2 | Điểm hợp nhau | Khoảng cách Euclid có trọng số | O(Q) mỗi cặp | 16 |
| 3 | Xếp phòng | Best-fit giảm dần, rồi tham lam | O(G·R + S·B·Q) | 17 |
| 4 | Chia điện nước | Số dư lớn nhất | O(n log n) mỗi phòng | 18 |
| 5 | Dự báo kỳ tới | Cùng mùa năm trước hoặc trung bình 3 kỳ | O(T·C) | 19 |
| 6 | Đối soát ngân hàng | Ghép ba lượt theo khóa | Xấu nhất O(n²) | 20 |
| 7 | Nhật ký chống sửa | Chuỗi băm SHA-256 | Ghi O(1) mỗi dòng, kiểm tra O(n) | 21 |

Ký hiệu: Q số câu khảo sát, G số nhóm, R số phòng, S số người lẻ, B số giường được lấp, T số kỳ cũ,
C số cặp (loại phòng, giới tính), n số phần tử đầu vào. Các mức O(·) là phân tích từ mã, không phải số đo.

**AI không nằm trong bảy thuật toán này.** Claude chỉ viết lời giải thích ghép phòng và nhận xét dự báo.

---

## 1. Giữ suất không bán vượt

**Bài toán.** Hai người cùng thấy "còn 1 suất" và cùng bấm. Nếu chỉ đếm rồi ghi, cả hai đều đếm được 1 và cả hai cùng ghi.

**Công thức suất còn lại**, tính riêng cho từng bộ ba (kỳ, loại phòng, giới tính):

```
còn lại = giường dùng được
        − giường đã có người
        − đơn đang giữ chỗ, chưa quá hạn
        − đơn đã trả tiền, chờ xếp phòng
```

Số này được đếm từ dữ liệu mỗi lần hỏi, không lưu thành cột, nên không bị lệch theo thời gian.

**Các bước, trong cùng một giao dịch cơ sở dữ liệu**

```
1. Khóa dòng của sinh viên                 // hai lần bấm của cùng một người phải xếp hàng
2. Kiểm tra điều kiện: đang học, đủ điểm uy tín, chưa có đơn
3. pg_advisory_xact_lock(kỳ, loại_phòng × 2 + giới_tính)
4. Đếm lại số suất còn lại
5. Nếu bằng 0  → báo QUOTA_EXHAUSTED, không ghi gì
   Nếu còn     → ghi đơn giữ chỗ và hóa đơn
6. Kết thúc giao dịch → khóa tự nhả
```

**Vì sao đúng**

- Mỗi bộ ba có một khóa riêng. Tại một thời điểm chỉ một giao dịch được đếm và ghi cho bộ ba đó.
- Câu đếm chạy **sau** khi có khóa. Ở mức cô lập mặc định READ COMMITTED của PostgreSQL, câu lệnh này nhìn thấy những gì người trước vừa ghi xong.
- Khóa nhả khi giao dịch kết thúc, kể cả khi lỗi, nên không bị kẹt khóa.
- Mã khóa gồm hai số nguyên, không băm, nên hai bộ ba khác nhau không trùng khóa.

**Lớp chặn thứ hai.** Chỉ mục duy nhất trong cơ sở dữ liệu: một giường chỉ có một lượt ở còn hiệu lực trong một kỳ
(`ux_bookings_bed_term`), một sinh viên chỉ có một đơn còn hiệu lực trong một kỳ (`ux_applications_student_term`).

**Vì sao không chọn cách khác**

- *Khóa lạc quan (cột version):* nhiều người tranh một chỗ thì đa số thất bại và phải thử lại, đúng lúc máy bận nhất.
- *Lưu sẵn cột "còn lại" rồi trừ dần:* nhanh hơn, nhưng mọi luồng hủy, hết hạn, bảo trì đều phải cộng trừ đúng; sót một chỗ là lệch.
- *Khóa cả bảng:* đúng, nhưng người đăng ký loại phòng khác cũng phải chờ.

**Bằng chứng.** `ConcurrencyIT`: 20 người, 5 chỗ, đúng 5 người được. Đo tải 11/12/2026: 1.000 người ảo, 500 chỗ, bán đúng 500.

**Giới hạn.** Người cùng bộ ba phải chờ nhau. Ở 1.000 người, p95 là 1,66 giây, chưa đạt mục tiêu 1 giây.

**Mã:** `registration/QuotaService`, `registration/RegistrationService.create`.

---

## 2. Điểm hợp nhau giữa hai sinh viên

**Đầu vào.** Câu trả lời khảo sát từ 1 đến 5, khóa, ngành. Mỗi câu có trọng số wᵢ từ 1 đến 5.

**Công thức**

```
thói quen L = 100 × ( 1 − √Σ wᵢ(uᵢ − vᵢ)²  ÷  √Σ 16·wᵢ )

điểm S = 60% × L  +  25 nếu cùng khóa  +  15 nếu cùng ngành
```

- uᵢ, vᵢ là câu trả lời của hai người. Số 16 = (5 − 1)² là độ lệch lớn nhất của một câu.
- Chỉ tính câu **cả hai** cùng trả lời. Không có câu chung thì L = 50, tức mức trung tính.
- Khóa hoặc ngành chưa biết thì không bao giờ được coi là "giống nhau".
- Ba mức 60/25/15 chỉnh được trong Cấu hình, tổng phải bằng 100.

**Ví dụ (slide 16).** Sáu câu, trọng số 1. Tổng bình phương lệch là 5, lớn nhất là 6 × 16 = 96.

```
L = 100 × (1 − √5/√96) = 77,2
S = 0,6 × 77,2 + 25 (cùng khóa) + 0 (khác ngành) = 71,3
```

**Tính chất.** S nằm trong 0–100 và đối xứng: S(An, Bình) = S(Bình, An).

**Vì sao dùng bình phương.** Một câu lệch nhiều bị phạt nặng hơn nhiều câu lệch ít. Lệch 4 ở một câu góp 16; lệch 1 ở bốn câu chỉ góp 4.

**Giới hạn.** 60/25/15 là mức nhóm tự chọn, chưa kiểm chứng với sinh viên ở thật. Công thức coi "giống nhau là hợp nhau".

**Mã:** `allocation/Compatibility`.

---

## 3. Xếp phòng tự động

**Đầu vào.** Các đơn đã trả tiền và giường trống. Mỗi cặp (loại phòng, giới tính) là một cụm, chạy riêng.

**Mục tiêu theo thứ tự ưu tiên:** không trùng giường, giữ nhóm bạn đi cùng nhau, rồi mới tới điểm hợp nhau cao.

```
Sắp đơn theo giờ trả tiền, bằng nhau thì theo mã nội bộ của sinh viên
Tách thành nhóm (từ 2 người) và người lẻ; nhóm chỉ còn 1 người coi như người lẻ

Bước 1 – Nhóm, đông trước (best-fit giảm dần)
  với mỗi nhóm g:
    chọn phòng đủ chỗ mà sau khi vào còn thừa ít giường nhất
      bằng nhau: ưu tiên phòng trống hoàn toàn, rồi theo thứ tự phòng
    không có phòng nào đủ:
      không cho tách → cả nhóm vào danh sách ngoại lệ GROUP_TOO_LARGE
      cho tách       → xếp phần lớn nhất vừa một phòng, lặp lại với phần còn lại

Bước 2 – Phòng đã có người
  mỗi giường trống nhận người lẻ có điểm S trung bình với cả phòng cao nhất

Bước 3 – Phòng trống hoàn toàn
  người trả tiền sớm nhất vào trước, sau đó làm như bước 2; đầy phòng này mới mở phòng khác

Bước 4 – Người còn lại → ngoại lệ NO_BED
```

**Mẹo tăng tốc.** Mỗi người chờ có một tổng điểm với phòng đang xét. Khi thêm một người vào phòng, chỉ cộng thêm điểm với
người mới đó, không tính lại từ đầu. Nhờ vậy mỗi giường chỉ tốn một lượt quét người chờ: O(S·Q).

**Ví dụ best-fit.** Nhóm 3 người, các phòng còn 6, 4 và 3 chỗ: chọn phòng còn 3 chỗ. Phòng 6 chỗ được giữ cho nhóm lớn hơn.

**Trong demo.** Lần 1 xếp 33 người, 7 ngoại lệ vì nhóm 7 người không vừa phòng nào. Cho tách nhóm thì xếp đủ 40.

**Xem trước rồi mới chốt.** Lúc xem trước, hệ thống lưu mã băm của dữ liệu đầu vào. Lúc chốt, hệ thống lấy khóa suất,
đọc lại dữ liệu và so mã băm. Khác nhau thì bản xem trước hết hiệu lực, phải chạy lại. Chỉ mục duy nhất trên giường là lớp chặn cuối.

**Vì sao tham lam.** Chia sinh viên vào phòng nhiều người sao cho tổng điểm cao nhất là bài toán tối ưu tổ hợp khó khi số người lớn.
Tham lam chạy nhanh, cùng đầu vào luôn ra cùng kết quả, và mỗi giường có một lý do đọc được.

**Bằng chứng.** `AllocatorTest`: 1.000 lượt dữ liệu ngẫu nhiên không vượt sức chứa, không ai được xếp hai lần;
2.000 sinh viên vào 500 phòng dưới 2 giây.

**Giới hạn.** Không bảo đảm tổng điểm cao nhất. Những người vào phòng cuối có ít lựa chọn hơn.

**Mã:** `allocation/Allocator`, `allocation/AllocationService`.

---

## 4. Chia tiền điện nước

**Bước 1: tiền của cả phòng.** Điện và nước tính riêng, dư điện không bù cho nước.

```
tiền điện  = max(0, dùng − định mức điện) × đơn giá điện
tiền nước  = max(0, dùng − định mức nước) × đơn giá nước
tổng       = tiền điện + tiền nước            // từng khoản làm tròn tới đồng
```

**Bước 2: số đêm của mỗi người.** Đêm d được tính khi `ngày nhận ≤ d < ngày trả`. Ngày đổi phòng vì vậy chỉ thuộc phòng mới,
không ai bị tính hai lần cho một đêm.

**Bước 3: phương pháp số dư lớn nhất**

```
với mỗi người i:
    tích   = tổng × số_đêm_i
    phần_i = tích chia lấy nguyên cho tổng_số_đêm
    dư_i   = tích chia lấy dư cho tổng_số_đêm
thiếu = tổng − Σ phần_i
sắp theo dư giảm dần, bằng nhau thì mã lượt ở nhỏ trước
"thiếu" người đầu tiên, mỗi người thêm 1 đồng
```

**Ví dụ: phòng DOM_B-102 (phòng của sinh viên B, cảnh 8).** Vượt 272 kWh và 8,8 m³: 272 × 2.500 + 8,8 × 10.000 = 768.000 đ, tổng 462 đêm.

| Sinh viên | Đêm | Phần đúng | Phần nguyên | Thêm | Trả |
|---|---:|---:|---:|---:|---:|
| IA190012 (B) | 116 | 192.831,17 | 192.831 | 0 | 192.831 |
| AI190016 | 116 | 192.831,17 | 192.831 | 0 | 192.831 |
| MC210014 | 116 | 192.831,17 | 192.831 | 0 | 192.831 |
| SE210010 | 114 | 189.506,49 | 189.506 | 1 | 189.507 |
| Tổng | 462 | 768.000 | 767.999 | 1 | **768.000** |

**Vì sao đúng.** Tổng các phần dư luôn là bội của tổng số đêm và nhỏ hơn (số người × tổng số đêm), nên số đồng thiếu là số nguyên
nhỏ hơn số người. Mỗi người được thêm nhiều nhất 1 đồng, và tổng luôn khớp. Phép chia dùng số nguyên nên không có sai số dấu phẩy động.

**Vì sao không làm tròn thường.** Làm tròn từng người thì tổng có thể lệch vài đồng so với tiền phòng.

**Lựa chọn khác.** Cấu hình `EQUAL` chia đều cho mọi người có ít nhất một đêm ở; vẫn dùng cùng cách chia phần lẻ.

**Bằng chứng.** `UtilitySplitTest`: 1.000 phòng ngẫu nhiên, tổng các phần luôn bằng tiền phòng.

**Mã:** `utility/UtilitySplit`.

---

## 5. Dự báo kỳ tới

**Công thức chính**

```
người ở kỳ tới = người ở kỳ này × tỷ lệ ở lại + số người mới
```

**Ước lượng một đại lượng (tỷ lệ ở lại, người mới, tỷ lệ trả chậm)**

```
bỏ các kỳ chưa biết số
không còn kỳ nào                                → chưa biết
từ 3 kỳ trở lên và có kỳ cùng mùa năm trước     → lấy đúng số của kỳ đó
còn lại                                         → trung bình tối đa 3 kỳ gần nhất
```

Dữ liệu chưa biết giữ nguyên là "chưa biết", không bao giờ thay bằng 0.

**Các bước tiếp theo**

1. Chia tổng ra từng loại phòng và giới tính: người ở lại theo cơ cấu kỳ này, người mới theo cơ cấu ba kỳ gần nhất.
2. Không thấp hơn số đơn **đã trả tiền**. Đợt đăng ký đã đóng thì lấy đúng số đã trả.
3. Làm tròn bằng số dư lớn nhất để các phần cộng lại đúng tổng.
4. Không vượt số giường; phần vượt ghi thành "thiếu chỗ".

Nếu thiếu tỷ lệ ở lại, số người mới hoặc kỳ liền trước, hệ thống ước lượng thẳng tổng số người ở.

**Ví dụ (số minh họa).** Kỳ này 100 người, tỷ lệ ở lại 80%, người mới 30: dự báo 100 × 0,8 + 30 = 110. Chỉ có 105 giường thì
ghi 105 người ở và thiếu 5 chỗ.

**Tự chấm điểm.** Dự báo lại từng kỳ cũ chỉ bằng các kỳ trước nó, rồi so với số thật (backtesting, không nhìn trước kết quả).
Trên dữ liệu demo, sai lệch trung bình là 12,9 điểm phần trăm:

| Kỳ | Dự báo | Thực tế | Lệch |
|---|---:|---:|---:|
| Summer 2025 | 44,4% | 24,1% | +20,4 |
| Fall 2025 | 16,2% | 50,0% | −33,8 |
| Spring 2026 | 46,8% | 52,8% | −6,0 |
| Summer 2026 | 27,3% | 27,8% | −0,5 |
| Fall 2026 | 56,0% | 60,0% | −4,0 |

Hai kỳ đầu lệch nhiều vì mới có một, hai kỳ để dựa vào. Từ khi có ba kỳ trở lên, mức lệch là 0,5 tới 6 điểm.

**Vì sao không dùng học máy.** Mới có vài kỳ dữ liệu. Công thức đơn giản dễ giải thích và ít nguy cơ học vẹt.

**Giới hạn.** Số của các kỳ cũ là giả lập, nên các sai lệch này chưa nói gì về ký túc xá thật. Công thức không biết trước các thay đổi đột ngột,
như tăng giá hay tăng tuyển sinh.

**Mã:** `forecast/Forecaster` (hàm thuần, không đọc cơ sở dữ liệu).

---

## 6. Đối soát ngân hàng

**Đầu vào.** Các dòng tiền vào trên sao kê và các giao dịch hệ thống đã ghi. Đọc rộng thêm một ngày ở mỗi đầu để không sót khoản gần nửa đêm.

```
Lượt 1: cùng mã giao dịch và cùng số tiền                      → khớp
Lượt 2: cùng mã giao dịch, khác số tiền                        → LỆCH TIỀN
Lượt 3: cùng số tiền, cùng một mã hóa đơn, lệch ≤ 1 ngày,
        và mỗi bên chỉ có đúng MỘT ứng viên                    → khớp
Còn dư trên sao kê                                             → THIẾU TRONG HỆ THỐNG
Còn dư trong hệ thống                                          → KHÔNG CÓ Ở NGÂN HÀNG
```

Khoản đã ghép thì bị loại khỏi các lượt sau, nên một khoản không thể khớp hai lần.

**Vì sao đi theo thứ tự này.** Dấu hiệu chắc nhất xét trước. Lượt 3 yếu hơn nên có điều kiện "đúng một ứng viên": hai khoản giống hệt
nhau thì để người xem, hệ thống không đoán.

**Kiểm soát con người.** Người ghi tay một giao dịch không được tự đóng chỗ lệch của chính giao dịch đó.

**Độ phức tạp.** Tra theo mã dùng bảng băm, nhưng mỗi lần ghép phải xóa khỏi danh sách nên trường hợp xấu nhất là O(n²).
Chấp nhận được với một sao kê của ký túc xá; chưa đo với sao kê rất lớn.

**Trong demo.** 95 khoản khớp và ba chỗ lệch, mỗi loại một chỗ.

**Giới hạn.** Mới chạy trên sao kê giả lập. Quản lý phải tải tệp lên bằng tay.

**Mã:** `payment/StatementMatcher`; test `StatementMatcherTest` (8 ca).

---

## 7. Nhật ký chống sửa

**Công thức**

```
hash(n) = SHA-256( [id, thời điểm, người làm, vai trò, hành động, loại, đối tượng,
                    trước, sau, lý do]  nối với  hash(n−1) )
hash(0) = 64 số 0
```

**Ghi một dòng**

1. Trong lúc xử lý nghiệp vụ, hệ thống chỉ gom các dòng cần ghi.
2. Ngay trước khi giao dịch hoàn tất, lấy một khóa chung cho cả chuỗi.
3. Đọc mã băm của dòng cuối, tính mã băm mới và ghi.

Khóa chung giúp hai giao dịch không cùng nối vào một dòng, nên chuỗi không rẽ nhánh. Lấy khóa sau cùng để giữ khóa thật ngắn và
tránh khóa chéo. Nghiệp vụ thất bại thì dòng nhật ký cũng không được ghi.

**Kiểm tra**

| Kiểm tra | Cách làm | Phát hiện |
|---|---|---|
| Nội dung (CONTENT) | Tính lại mã băm từng dòng | Sửa một dòng |
| Mối nối (LINK) | So `prev_hash` với mã băm dòng trước | Xóa hoặc chèn ở giữa |
| Phần đuôi (TAIL) | Tìm lại dòng cuối của lần kiểm tra đạt gần nhất | Cắt các dòng cuối, hoặc tính lại cả chuỗi |
| Ảnh (PHOTO) | Băm lại tệp ảnh, so với mã đã ghi trong nhật ký | Đổi hoặc mất ảnh |

**Lớp chặn.** Cơ sở dữ liệu có trigger từ chối sửa, xóa và xóa sạch bảng nhật ký. Người có toàn quyền vẫn tắt được trigger;
khi đó chuỗi băm là lớp phát hiện.

**Bằng chứng.** `AuditCheckIT` thử từng kiểu sửa. `AuditCheckPerfIT`: kiểm 50.000 dòng dưới 5 giây.

**Giới hạn**

- Người có toàn quyền trên cơ sở dữ liệu có thể viết lại cả chuỗi **và** lịch sử kiểm tra. Hướng làm tiếp: gửi mã băm cuối ra ngoài hệ thống.
- Dòng có trước khi thêm chuỗi băm (V16) chỉ được bảo vệ từ lúc đó trở đi.
- Đây không phải blockchain: không có nhiều nút, không có đồng thuận.

**Mã:** `audit/AuditService`, `audit/AuditCheckService`, hàm `audit_log_hash` trong `V16__audit_hash_chain.sql`.

---

## Câu hỏi khó thường gặp

- **Thuật toán nào do nhóm nghĩ ra?** Không có thuật toán mới. Nhóm chọn các cách đã biết (khóa, best-fit, tham lam, số dư lớn nhất,
  chuỗi băm) và ghép chúng theo quy tắc của ký túc xá.
- **Vì sao không tìm nghiệm xếp phòng tối ưu?** Trọng số 60/25/15 chưa kiểm chứng, nên tối ưu tuyệt đối theo một thước đo chưa chắc đúng
  không đem lại nhiều. Nhóm ưu tiên nhanh, lặp lại được và giải thích được.
- **Có hai máy chủ backend thì khóa còn đúng không?** Phần giữ suất và ghi nhật ký thì còn, vì khóa nằm trong PostgreSQL. Nhóm chưa
  chạy thử với nhiều backend.
- **AI hỏng thì sao?** Xếp phòng, tính tiền và dự báo vẫn chạy; chỉ mất phần chữ giải thích.
