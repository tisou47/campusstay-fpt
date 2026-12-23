# Đưa bản demo bốn sinh viên lên production

Từ `54cd9bd` (bản cũ) lên bản của [`kich-ban-bao-ve.md`](kich-ban-bao-ve.md). Đã tập dượt ngày 24/12/2026 trên máy dev bằng stack `docker-compose.prod.yml` và đúng script
`deploy/demo-reset.sh`, cả chiều lên lẫn chiều lùi.

**Đã làm thật trên campusstay.bid ngày 24/12/2026:**

| Lúc | Commit | Đặt lại dữ liệu | Dựng | Gián đoạn | Sao lưu ngay trước đó |
|---|---|---|---|---|---|
| 02:50 | `a9777aa` (PR 103) | Có | 46 giây | Khoảng 30 giây | `20261224-0246` |
| 04:00 | `79103ca` (PR 104) | Không, số liệu trước và sau giống hệt | 45 giây | Khoảng 13 giây | `20261224-0358` |

Máy chủ đang chạy `79103ca`. Các bước dưới đây là lần 02:50, từ `54cd9bd`. Hôm bảo vệ **chỉ cần làm lại bước 6 và 7** lúc 12:30.

> **Bắt buộc đặt lại dữ liệu.** Không có migration mới (vẫn V43), chỉ file dữ liệu mẫu đổi nội dung, nên Flyway chạy lại file đó **đè lên dữ liệu cũ**. Quên đặt lại thì web vẫn mở,
> không báo lỗi, giờ vẫn có thể là 03/11, nhưng dữ liệu bị trộn: 290 sinh viên, bốn sinh viên của kịch bản có tên mà **không có phòng**, demo hỏng ngay cảnh 1.

## Trước khi bắt đầu

- Người phụ trách đồng ý xóa dữ liệu trên campusstay.bid. Đặt lại xóa **toàn bộ** dữ liệu và ảnh, gồm email sinh viên và cấu hình đã sửa tay, mật khẩu của `quanly@`, `quay@`…
- Bản mới đã lên `main` trên GitHub và CI xanh.
- Cả nhóm ngừng dùng web và app.

## Các bước

Vào VPS (`<IP>` xem ở `kich-ban-bao-ve.md`), mọi lệnh sau chạy trong `/opt/campusstay`:

```bash
ssh -i ~/.ssh/campusstay_vps deploy@<IP>
cd /opt/campusstay
alias dc='docker compose -f docker-compose.prod.yml'
```

| # | Lệnh | Kiểm | Thời gian đo được |
|---|---|---|---|
| 1 | `git status -sb; git log -1 --oneline` | Không có file bị sửa (`.env.bak-ai` chưa theo dõi thì bỏ qua), commit `54cd9bd`. Ghi `HEAD (no branch)` là bình thường. Khác thì **dừng lại hỏi**, đường lùi bên dưới viết cho `54cd9bd` | |
| 2 | `deploy/backup.sh` | Không báo lỗi, `ls -t backups \| head -2` có hai file vừa tạo | 5 giây |
| 3 | `for i in backend nginx; do docker tag campusstay-$i:latest campusstay-$i:truoc-nang-cap; done` | `docker images \| grep truoc-nang-cap` có 2 dòng. Đây là đường lùi nhanh | |
| 4 | `git fetch origin && git checkout <commit>` | `git log -1 --oneline` là commit mới. `git pull` không dùng được vì máy đang ở detached HEAD | |
| 5 | `dc build` | Thoát không lỗi. **Chưa** `up -d`: web cũ vẫn chạy trong lúc dựng | Máy dev 23 giây (có cache). VPS 46 giây (có cache) |
| 6 | `deploy/demo-reset.sh`, gõ `xoa` | In "Đã đặt lại demo" | Script 13–14 giây, web mở lại sau **27–28 giây** |
| 7 | Lệnh kiểm dữ liệu bên dưới | `190 \| 120` | |

```bash
dc exec -T postgres psql -U campusstay -d campusstay_fpt -c "SELECT (SELECT count(*) FROM students) AS sinh_vien, (SELECT count(*) FROM bookings WHERE status = 'CHECKED_IN') AS dang_o"
```

Kết quả khác thì đọc thế này:

| Thấy | Nghĩa là | Làm |
|---|---|---|
| 190, 120 | Đúng bộ mới | Đi tiếp |
| 290 | Bản mới chạy trên dữ liệu cũ, chưa đặt lại | Chạy lại bước 6 |
| 100, 30 | Vẫn là image cũ | Chạy lại bước 5 rồi 6 |

Bước 6 tự khởi động image mới, không cần `up -d` riêng.

## Kiểm trên web

1. Mở `https://campusstay.bid`, đăng nhập lại bằng `ADMIN_EMAIL`. Thanh giờ demo ghi **03/11/2026 08:0x**.
2. **Tổng quan**, kỳ Fall2026: **60,0%**, 120 đang ở.
3. **Sinh viên** → `IA190012`: Trần Ngọc Bích, 45 / 100 điểm.
4. **Đổi phòng** có trong menu Vận hành. **Không** bấm Tua để thử: tua rồi thì phải đặt lại từ đầu.
5. Dùng `quanly@campusstay.test` thì phải cấp lại mật khẩu (tài khoản vừa được tạo mới).
6. Muốn chiếu **Giải thích bằng AI** thì bấm thử trước một phòng khi diễn tập: lời giải thích lưu theo dữ liệu, lời cũ không khớp sinh viên mới.
7. Làm tiếp mục "Chuẩn bị" của `kich-ban-bao-ve.md`: đổi email bốn sinh viên, mở sáu tab.

Đặt lại xong thì giờ demo trôi theo giờ thật. Chưa ai bấm Tua mà muốn về lại 08:00: `deploy/demo-mark.sh`.

**Điện thoại:** cài app 1.3.0 (build 6) bản production. Máy Samsung A12 đã cài bản này lúc 02:20 ngày 24/12, chỉ cần đăng nhập. Muốn người khác tải được từ web thì đưa file lên theo `docs/TRIEN-KHAI.md` mục 8.2.

## Đường lùi

**Lùi một bước, từ `79103ca` về `a9777aa`**: chung bộ dữ liệu, không đặt lại. Chỉ mất câu ghi phép tính trên hóa đơn đổi phòng. Chưa tập dượt.

```bash
git checkout a9777aa
for i in backend nginx; do docker tag campusstay-$i:v43-a9777aa campusstay-$i:latest; done
docker compose -f docker-compose.prod.yml up -d
```

**Lùi hẳn về bản cũ `54cd9bd`:**

Lùi mã **và** đặt lại dữ liệu. Chỉ lùi mã thì backend cũ vẫn chạy nhưng dữ liệu bị trộn (290 sinh viên). Kịch bản đi cùng bản cũ là [`kich-ban-14-canh.md`](kich-ban-14-canh.md).

```bash
git checkout 54cd9bd
for i in backend nginx; do docker tag campusstay-$i:truoc-nang-cap campusstay-$i:latest; done
deploy/demo-reset.sh        # gõ xoa
```

Kiểm bằng lệnh ở bước 7: phải ra `100 | 30`. Đo được **28 giây** từ lúc gõ `xoa`. Mất image đã gắn thẻ thì thay dòng `docker tag` bằng `dc build`.
App build 6 không quay về build 5 được nếu không gỡ app.

Muốn lấy lại đúng dữ liệu trước khi nâng cấp (không phải dữ liệu mẫu): lùi mã như trên rồi `deploy/restore.sh <bản ở bước 2>`. Cách này không nằm trong buổi tập dượt.

Lên lại bản mới sau khi lùi: `git checkout 79103ca`, rồi bước 5, 6, 7.

## Kết quả tập dượt 24/12/2026

| Trường hợp | Sinh viên / đang ở | Giờ demo |
|---|---|---|
| Bản cũ, dữ liệu vừa nạp | 100 / 30 | 03/11/2026 08:00 |
| Lên bản mới, **không** đặt lại | 290 / 30, bốn sinh viên không có phòng | 03/11/2026 08:00 |
| Như trên, bản cũ đã tua tới 04/01 | 290 / 0 | **04/01/2027** |
| Lên bản mới, đặt lại (kể cả khi bản cũ đã tua) | **190 / 120** | 03/11/2026 08:00 |
| Lùi về bản cũ, **không** đặt lại | 290 / 120 | 03/11/2026 08:00 |
| Lùi về bản cũ, đặt lại | 100 / 30 | 03/11/2026 08:00 |

Mọi trường hợp Flyway đều chấp nhận, backend trả lời sau 11–14 giây. `backup.sh`, Cloudflare Tunnel và thời gian dựng đã kiểm khi làm thật. Chưa tập: `restore.sh`, webhook SePay.
