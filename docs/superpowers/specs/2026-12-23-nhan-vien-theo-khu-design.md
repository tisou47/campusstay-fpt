# Module nhân viên theo khu, lịch trực, giao việc — thiết kế

Ngày 23/12/2026. Nhánh `claude/nhan-vien-theo-khu`. Leader đã chọn hướng A (bản gọn). **Leader đã duyệt bản thiết kế này ngày 23/12/2026.** Quyết định thêm nằm ở kế hoạch cùng ngày.

## 1. Mục đích

Quản lý KTX biết ai phụ trách tòa nào, hôm nay ai trực, và phiếu sửa chữa mới có người chịu trách nhiệm ngay mà không phải giao tay.

Đây là module 11 của kế hoạch ráp với bản draft (`tisou47/CampusStay-FPT-draft`: `StaffBlocks`, `StaffShifts`, `WeekScheduleService`,
`RoutingService`, `V92`, `V93`, `V95`). Bản draft chỉ dùng để tham khảo nghiệp vụ, không chép mã.

## 2. Mục tiêu, ngoài phạm vi

**Mục tiêu**
- Quản lý gán cán bộ vào một hoặc nhiều tòa.
- Quản lý xếp ca trực theo mẫu lặp hằng tuần và sửa riêng từng tuần. Cán bộ xem được lịch.
- Phiếu sửa chữa chưa ai giữ tự giao cho người của tòa đang trong ca, ít việc nhất.
- Cán bộ mở màn hình là thấy sẵn việc của tòa mình và số phiếu được giao.
- Người nghỉ, bị khóa tài khoản hoặc rời tòa thì phiếu đang giữ không bị bỏ quên.

**Ngoài phạm vi**: chặn quyền theo tòa; hỏi lại hoặc ghi sổ khi làm ngoài ca; chấm công; luật giao riêng theo loại hỏng; báo việc quá hạn
lên quản lý; gửi lịch qua thư hoặc app; tự giao các việc khác phiếu sửa chữa (kiểm phòng, đổi mã cửa, khiếu nại, kiểm tra định kỳ).

**Không được**
- Làm người trực thay bị chặn việc: tòa chỉ để lọc và giao, không phải quyền.
- Nói với sinh viên "đang được xử lý" khi chưa ai bắt đầu làm.
- Đổi cách chạy của tòa chưa gán ai, hoặc làm app 1.3.0 hỏng.

## 3. Hiện trạng (đọc mã ngày 23/12)

| Có sẵn | Liên quan |
|---|---|
| `users` có vai trò `DORM_STAFF`, `DORM_MANAGER`; quản trị hệ thống tạo, khóa, đổi vai trò (`AccountService`) | Chưa có bảng nối người với tòa |
| `maintenance_requests.assignee_id`; `take`, `assign` chuyển phiếu sang Đang xử lý và báo sinh viên | Phiếu mới luôn chờ có người bấm |
| Sinh viên chỉ hủy được phiếu khi còn Chờ xử lý (`OPEN`) | Tự giao không được đổi trạng thái |
| Trang Sửa chữa, Việc cần làm lọc được theo một tòa, mặc định là mọi tòa | Thêm lựa chọn "Tòa của tôi" |
| Bảng `notifications` chỉ dành cho sinh viên | Cán bộ biết việc mới qua số đếm trên màn hình |
| `InstantJob` chạy mỗi phút, và chạy khi tua giờ demo | Dùng để giao phiếu |

## 4. Cách làm

| Hướng | Nội dung | Được, mất |
|---|---|---|
| **A. Bản gọn (đã chọn)** | Gán tòa, lịch trực tuần, tự giao phiếu sửa chữa, chuyển việc | Có người chịu trách nhiệm ngay; không có luật riêng theo loại hỏng |
| B. Như draft | A, thêm luật giao tay, hỏi lại khi ngoài ca, sổ hoạt động, gửi lịch Chủ nhật, báo quá hạn | Chặt nhất; gấp khoảng ba lần việc, chạm mọi thao tác của cán bộ |
| C. Chỉ theo khu | Gán tòa, lọc việc | Nhanh nhất; không có lịch trực, phiếu vẫn chờ |

Điểm người viết tự quyết, Leader xem khi duyệt, được đánh dấu (*).

## 5. Quy tắc

### 5.1 Gán tòa
1. Quản lý KTX gán tòa cho tài khoản đang hoạt động có vai trò cán bộ hoặc quản lý KTX. Một người nhiều tòa, một tòa nhiều người.
2. Bỏ một tòa khỏi một người: phiếu của tòa đó mà người ấy đang giữ và chưa sửa xong trở về hàng chờ (5.4).
3. Tài khoản vẫn do quản trị hệ thống tạo và khóa như hiện nay.

### 5.2 Lịch trực
1. Mỗi người có một **mẫu tuần**: các ca gồm thứ, giờ bắt đầu, giờ kết thúc. Giờ kết thúc nhỏ hơn giờ bắt đầu là ca qua nửa đêm.
2. Quản lý sửa riêng được từng tuần; tuần không sửa thì theo mẫu. Để trống một tuần nghĩa là nghỉ cả tuần. Có nút trở về mẫu.
3. Các ca của một người không chồng nhau, kể cả ca đêm Chủ nhật với ca sáng thứ Hai. Tối đa 21 ca một tuần. (*)
4. Tuần đã qua không sửa được. Đổi mẫu không làm đổi tuần đã qua. (*)
5. Cán bộ và quản lý cùng xem lịch của mọi người, để biết ai đang trực. Chỉ quản lý sửa. (*)
6. **Đang trực** nghĩa là giờ máy chủ nằm trong một ca: tính từ đúng giờ bắt đầu, hết ở đúng giờ kết thúc, theo giờ Việt Nam.

### 5.3 Tự giao phiếu
1. Mỗi phút, mỗi phiếu Chờ xử lý chưa có người giữ được giao cho một người của tòa đó đang trực. Phiếu khẩn trước, rồi phiếu cũ trước.
2. Chọn người giữ ít phiếu chưa sửa xong nhất; bằng nhau thì theo mã tài khoản.
3. Không ai trực thì phiếu chờ, và được giao khi ca kế tiếp bắt đầu. (*)
4. Phiếu được giao **vẫn ở Chờ xử lý**, có tên người giữ. Người đó bấm Nhận thì mới sang Đang xử lý và sinh viên mới được báo. (*)
5. Người khác vẫn bấm Nhận được phiếu Chờ xử lý, và trở thành người giữ. Quản lý vẫn giao tay như cũ.
6. Phiếu do đợt kiểm tra phòng mở cũng được giao như vậy.
7. Phiếu đã giao mà người giữ hết ca thì vẫn của người đó; không tự chuyển qua lại giữa các ca. (*)

### 5.4 Trả phiếu và chuyển việc
1. Khi người giữ bị khóa tài khoản, mất cả hai vai trò KTX, hoặc bị bỏ khỏi tòa: phiếu chưa sửa xong về Chờ xử lý, không người giữ, và
   lịch sử phiếu ghi "Trả về hàng chờ". Lượt chạy sau giao cho người khác đang trực.
2. Quản lý chuyển một lần tất cả phiếu chưa sửa xong của một người sang người khác, hoặc trả hết về hàng chờ. Đổi hết hoặc không đổi gì.
   Phiếu giữ nguyên trạng thái khi chuyển sang người khác.
3. Sinh viên báo "chưa sửa xong" mà người giữ cũ không còn làm được thì phiếu về hàng chờ, không quay lại người đã nghỉ. (*)

### 5.5 Màn hình
1. Trang **Nhân viên và lịch trực** (Vận hành): chọn tuần; mỗi người một dòng với tòa, bảy ngày, số phiếu đang giữ, và nhãn Đang trực.
   Có dòng cảnh báo tòa chưa có ai phụ trách hoặc không có ai trực trong tuần. Quản lý bấm vào một người để sửa tòa, ca và chuyển việc.
2. Trang Sửa chữa và Việc cần làm có thêm "Tòa của tôi" trong ô Tòa; người đã được gán tòa thì mở sẵn lựa chọn này, vẫn đổi được sang
   mọi tòa. Trang Sửa chữa thêm ô "Phiếu của tôi".
3. Trang tổng quan thêm dòng "Phiếu sửa chữa giao cho bạn" dẫn tới trang đã lọc.
4. App sinh viên không đổi.

### 5.6 Nhật ký
Gán tòa, sửa ca, giao tự động, trả phiếu và chuyển việc đều ghi nhật ký. Giao tự động ghi người làm là hệ thống.

## 6. Dữ liệu

Migration `V38`, chỉ thêm bảng và nới một ràng buộc:
- `staff_buildings` (người, tòa).
- `staff_schedules` (người, ngày thứ Hai, là mẫu hay không). Bản mẫu có ngày bắt đầu: lưu mẫu ghi một bản từ thứ Hai tuần
  này, tuần W dùng bản mẫu mới nhất bắt đầu từ W trở về trước, nên tuần đã qua không đổi (kế hoạch, quyết định 1). Bản
  không phải mẫu là tuần đã sửa riêng; có bản mà không ca nào là nghỉ cả tuần.
- `staff_shifts` (bản lịch, thứ, giờ bắt đầu, giờ kết thúc).
- `maintenance_request_events.kind` thêm `AUTO_ASSIGNED`, `RELEASED`.

Dữ liệu demo: hai cán bộ, mỗi người một tòa, ca sáng và ca chiều.

## 7. Kiểm tra

- Ca thường, ca qua nửa đêm, đúng giờ bắt đầu và kết thúc, ca đêm Chủ nhật sang thứ Hai, tuần sửa riêng, tuần nghỉ.
- Giao đúng tòa, đúng người đang trực, người ít việc nhất; ngoài ca thì chờ, vào ca thì giao; tòa chưa gán ai thì như cũ.
- Phiếu tự giao: sinh viên vẫn hủy được và chưa nhận thông báo; bấm Nhận thì có thông báo một lần.
- Chạy đua: tự giao với người khác bấm Nhận, với sinh viên hủy, và với khóa tài khoản: không có phiếu nằm ở người đã bị khóa.
- Khóa, đổi vai trò, bỏ tòa, chuyển hết việc; báo "chưa sửa xong" khi người giữ đã nghỉ.
- Quyền: cán bộ xem được lịch, không sửa được; kế toán và sinh viên không vào được.
- Web ở 1366 và 375 px; nâng cấp bản sao DB từ V28.

## 8. Rủi ro và chỗ chưa biết

- KTX Tân Uyên chưa có văn bản về ca trực. Phần chữ trích được từ Cẩm nang Hòa Lạc không có quy định này, nên các quy tắc ở đây là của đồ án.
- Khi quản lý xếp ca lần đầu, mọi phiếu cũ đang chờ của tòa đó được giao trong vòng một phút.
- Cán bộ không nhận thông báo đẩy hay thư: phải mở web mới thấy phiếu mới. Phiếu khẩn ngoài giờ vẫn cần gọi điện.
- Phiếu khẩn giao sát giờ hết ca có thể chờ tới ca sau của người đó, trừ khi người khác bấm Nhận hoặc quản lý chuyển.
