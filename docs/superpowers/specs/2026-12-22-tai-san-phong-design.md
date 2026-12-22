# Module sổ tài sản từng phòng — thiết kế

Ngày 22/12/2026. Nhánh `claude/tai-san-phong`.

## 1. Mục đích

Hiện mọi phòng dùng chung một danh mục tài sản, nên hệ thống không biết phòng nào có gì. Phòng 8 người chỉ có quạt vẫn phải
tick "Điều hòa" trong biên bản, và đánh nhầm "Mất" là bị tính 8.000.000 ₫. Phiếu sửa chữa cũng không biết món nào hỏng.
Module này cho mỗi phòng một sổ tài sản, để biên bản, trả phòng và sửa chữa cùng nói về đúng món đồ trong phòng đó. Đây là
module 5, đầu đợt 2 của kế hoạch ráp với bản draft (`FurnitureService`), và là nền cho module 6 (kiểm tra phòng định kỳ).

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý đặt mỗi loại phòng có những món nào; phòng mới tự có đủ các món đó.
- Mỗi món trong phòng có mã, vị trí (giường hoặc phòng), tình trạng và lịch sử.
- Biên bản nhận, trả phòng chỉ hiện món của giường mình và đồ chung của phòng mình.
- Phiếu sửa chữa chọn được món; sửa xong thì món về Tốt.

**Ngoài phạm vi**: kho từng tòa, điều chuyển đồ, giá trị tồn kho, thanh lý; đền theo mức hư 75/50/0%; in nhãn mã; nhập sổ từ
file; ảnh của từng món trong sổ; trang riêng để sinh viên xem sổ. Hai món cùng loại ở cùng vị trí (hai đèn trần) tính là một
mục như hiện nay; muốn tách thì quản lý thêm mục danh mục "Đèn trần 2".

**Không được**: biên bản đã lập bị đổi; cách tính và chia tiền đền (BR-BT-01 đến 03) bị đổi; sinh viên bị tính tiền món mà
phòng không có hoặc đã hỏng từ trước khi họ vào.

## 3. Cách làm đã chọn

| Hướng | Nội dung | Kết luận |
|---|---|---|
| A. Theo loại phòng | Chỉ lọc danh mục theo loại phòng | Không làm: không biết từng món hỏng hay tốt, module 6 phải làm lại |
| **B. Sổ từng phòng** | Mỗi món một dòng trong phòng | **Chọn** (chốt 22/12) |
| C. Như draft | Thêm kho, điều chuyển, mức hư | Không làm: đổi cách tính tiền đang chạy, chưa luồng nào cần |

## 4. Nghiệp vụ

### 4.1 Ai làm gì

| Vai trò | Quyền |
|---|---|
| `DORM_MANAGER` | Đặt món cho loại phòng; thêm, bỏ món của phòng; đổi tình trạng; xem |
| `DORM_STAFF` | Đổi tình trạng; xem |
| `STUDENT` | Thấy món của mình trong biên bản và khi báo sửa chữa |

### 4.2 Quy tắc

1. **Danh mục** giữ nguyên: tên, giá đền, đồ riêng (`PERSONAL`) hoặc chung (`SHARED`). Mục đang có trong sổ của phòng nào thì
   không xóa và không đổi riêng/chung được → 409 `IN_USE`. Mục bị tắt thì không hiện trong biên bản ở mọi phòng, như hiện nay.
2. **Món của loại phòng**: danh sách mục danh mục. Đổi danh sách không tự sửa phòng đang có. Nút "Bổ sung vào phòng đang có" thêm
   món còn thiếu vào mọi phòng thuộc loại đó, không bỏ món nào, và báo đã thêm bao nhiêu.
3. **Sổ phòng**: đồ riêng một dòng cho mỗi giường, đồ chung một dòng cho cả phòng; mỗi mục chỉ một dòng ở một vị trí. Mã là
   `TS-` và 6 chữ số. Tạo phòng, hoặc đổi phòng sang loại khác, thì thêm món còn thiếu của loại; đổi loại không bỏ món cũ.
4. **Tình trạng**: Tốt, Hỏng, Mất, trùng với biên bản. Cán bộ đổi tay phải ghi lý do 5–500 ký tự. Bỏ món phải ghi lý do; dòng
   được giữ lại với ngày bỏ để còn lịch sử, thêm lại thì có dòng và mã mới.
5. **Biên bản** gồm đúng các món đang có của giường và phòng. Món được thêm sau khi sinh viên nhận phòng thì không tính tiền họ, vì
   biên bản nhận phòng không có món đó. Món đã bỏ thì biên bản trả phòng không hỏi nữa.
6. **Biên bản cập nhật sổ**:
   - Cán bộ lập, hoặc cán bộ xác nhận bảng kê trả phòng: tình trạng trong sổ theo biên bản.
   - Sinh viên tự lập lúc nhận phòng: báo Hỏng hoặc Mất thì sổ đổi theo; báo Tốt cho món sổ đang ghi hỏng thì sổ giữ nguyên,
     và biên bản ghi theo sổ kèm ghi chú "Sinh viên chọn Tốt; sổ tài sản đã ghi hỏng từ trước", để lúc trả phòng không tính tiền họ.
   - Sinh viên tự lập lúc trả phòng: chưa đổi sổ, chờ cán bộ xác nhận.
7. **Biên bản tự chốt** khi sinh viên quá hạn nộp (BR-NP-04): món sổ đang ghi Hỏng hoặc Mất thì chốt đúng như vậy, còn lại Tốt.
   Hiện nay mọi món đều chốt Tốt, nên sinh viên có thể phải đền món hỏng từ trước.
8. **Phiếu sửa chữa** chọn thêm được một món, không bắt buộc: đồ của giường mình hoặc đồ chung. Báo phiếu chỉ gắn phiếu vào món,
   chưa đổi tình trạng. Cán bộ đánh dấu đã sửa → món về Tốt. Sinh viên báo chưa sửa được → món thành Hỏng. Hủy phiếu không đổi gì.
9. **Lịch sử món**: thêm, đổi tình trạng, bỏ; mỗi dòng có thời điểm, người làm, từ đâu (tay, biên bản, phiếu sửa chữa), lý do.
   Biên bản xác nhận tình trạng không đổi thì không thêm dòng.

### 4.3 Dữ liệu đang có

- Mỗi loại phòng nhận mọi mục đang bật, trừ "Điều hòa" ở loại không có điều hòa. Mọi phòng có sổ theo loại của mình, tình trạng Tốt.
- Biên bản trả phòng gần nhất không được dùng để suy ra tình trạng: sổ bắt đầu từ Tốt, cán bộ sửa khi kiểm phòng.
- Dữ liệu demo bật lại mục "Quạt" (đồ chung) cho loại phòng 8 người và có một món hỏng gắn phiếu sửa chữa.
- Sinh viên đang ở phòng quạt đã có biên bản ghi "Điều hòa: Tốt": lúc trả phòng không còn bị hỏi món này nên không bị tính tiền.

## 5. Kỹ thuật

### 5.1 Dữ liệu (`V32__room_assets.sql`)

- `room_type_items` (`room_type_id`, `item_id`), khóa chính cả hai.
- `room_assets`: `id`, `room_id`, `bed_space_id` (null = đồ chung), `item_id`, `condition`, `created_at`, `removed_at`. Chỉ mục duy
  nhất theo vị trí và mục khi `removed_at IS NULL`.
- `room_asset_events`: `id`, `asset_id`, `at`, `actor_id` (null = hệ thống), `kind` (`ADDED`, `CONDITION`, `REMOVED`), `from_condition`,
  `to_condition`, `source` (`MANUAL`, `INSPECTION`, `MAINTENANCE`), `source_id`, `note`.
- `maintenance_requests` thêm `asset_id`, null được.

### 5.2 Backend

- Package mới `asset`: dịch vụ sổ, controller. `InspectionService` nhận mã lượt ở khi kiểm biên bản và hỏi sổ thay cho danh mục.
  Chuyển phòng kiểm theo giường mới.
- Biên bản vẫn lưu theo mã mục, nên biên bản cũ, so sánh lúc trả phòng, tiền đền và khiếu nại không phải sửa.
- Ghi sổ nằm cùng giao dịch với biên bản hoặc phiếu. Thứ tự khóa: lượt ở → phòng → dòng sổ, theo thứ tự `DamageChargeService` đang dùng.
- Kiểm toán: `ROOM_TYPE_ITEMS_UPDATE`, `ROOM_ASSET_ADD`, `ROOM_ASSET_CONDITION`, `ROOM_ASSET_REMOVE` khi làm tay.

### 5.3 API

- `GET`/`PUT /api/v1/admin/room-types/{id}/items`; `POST …/items/apply` trả số món đã thêm.
- `GET /admin/rooms/{id}/assets` (gồm phiếu sửa chữa đang mở của từng món); `POST` cùng đường dẫn để thêm món;
  `POST /admin/assets/{id}/condition`, `POST /admin/assets/{id}/remove`, `GET /admin/assets/{id}/events`.
- `GET /admin/assets?buildingId&itemId&condition&page&size`: tìm món trên mọi phòng.
- `GET /admin/bookings/{id}/inspection-items`: các mục của biên bản cho một lượt ở; khi chuyển phòng thì kèm `bedSpaceId`.
- Sinh viên: `GET /me/inspection-items?bookingId`. Không gửi `bookingId` thì lấy lượt đang ở, không có thì lượt sắp nhận phòng. **App 1.3.0
  vẫn chạy** và tự hiện đúng món. `GET /me/assets` cho ô chọn món; `POST /me/maintenance-requests` nhận thêm `assetId`.

### 5.4 Giao diện

- **Phòng và kỳ → Tài sản phòng** (`/assets`): bảng mã, món, phòng, giường, tình trạng, phiếu đang mở; lọc tòa, món, tình trạng. Bấm
  dòng mở ngăn chi tiết có lịch sử và nút đổi tình trạng, bỏ món.
- **Trang Phòng**: mỗi phòng có nút "Tài sản" mở danh sách món của phòng, quản lý thêm món tại đây.
- **Loại phòng**: nút "Tài sản" mở danh sách chọn món và nút "Bổ sung vào phòng đang có", hỏi lại trước khi thêm.
- **Biên bản ở Quầy KTX, kiểm phòng, chuyển phòng**: chỉ hiện món của lượt ở đó; món sổ đang ghi hỏng có nhãn "Sổ: Hỏng".
- **Báo sửa chữa trên web và app**: thêm ô "Món bị hỏng (không bắt buộc)". Chi tiết phiếu hiện tên và mã món.
- **Biên bản trong app**: không đổi màn hình, chỉ gửi thêm mã lượt ở.

### 5.5 Demo, tài liệu

`quy-tac.md`: mục mới "Tài sản phòng (`TS`)", sửa BR-NP-04. `README.md`: đoạn demo. Nhãn kiểm toán trong `auditLabels.ts`.

## 6. Kiểm thử

- IT backend: migration sinh đúng sổ từng loại phòng; tạo phòng, tạo hàng loạt, đổi loại; bổ sung chạy hai lần không trùng; quyền;
  biên bản phòng quạt không có điều hòa và gửi kèm thì bị từ chối; hai giường cùng phòng thấy đúng đồ riêng; chuyển phòng theo giường
  mới; ba cách cập nhật sổ ở 4.2 mục 6; tự chốt giữ món hỏng và lúc trả không tính tiền; món thêm hoặc bỏ giữa kỳ không tính tiền;
  phiếu sửa chữa gắn món của phòng khác bị từ chối, sửa xong, báo lại, hủy; app cũ không gửi `bookingId`, `assetId`.
- Mọi test tiền đền, chia tiền, khiếu nại đang có phải đạt mà không đổi số.
- Web: vitest trang Tài sản phòng, ngăn chi tiết, chọn món loại phòng, biên bản theo lượt ở, ô chọn món. App: widget test ô chọn món.
- Chạy tay: phòng quạt nhận phòng → báo hỏng quạt → sửa xong → trả phòng, trên web và điện thoại.
