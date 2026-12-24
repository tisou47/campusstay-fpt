# Sơ đồ của hồ sơ SEP490

Nguồn PlantUML của mọi sơ đồ trong hồ sơ. Quy tắc ký pháp và checklist dưới đây chép từ [hướng dẫn môn học](../ho-so/huong-dan-mon-hoc.md) (mục Diagram), bỏ sơ đồ của phần nghiên cứu. Danh sách và số lượng theo [thiết kế lát 20](../superpowers/specs/2026-12-15-lat-20-ho-so-sep490-design.md) mục 5.6.

## Cách render

- `npm run build` trong `docs/ho-so/build` render mọi file `.puml` đã đổi, rồi sinh lại các report. Băm nguồn lưu ở `.render-hash.json`: nguồn không đổi thì không render lại.
- Render một file bằng tay: `java -jar docs/ho-so/build/.tools/plantuml.jar -tpng -charset UTF-8 docs/diagrams/<tên>.puml` (jar cài bằng `npm run tools`, phiên bản 1.2026.10).
- Mọi sơ đồ cần bố cục (use case, state, component, deployment, class, ERD) ghi `!pragma layout smetana` để không cần Graphviz. Activity, sequence, Gantt không cần.
- Mọi sơ đồ `!include style.iuml` (chỉ đặt font và màu).
- Tên file: `r<report>-<loại>-<tên>.puml`, ví dụ `r3-wf-01a-check.puml`, `r3-state-booking.puml`. Ảnh `.png` cùng tên, commit cùng nguồn.
- Mỗi sơ đồ có thêm bản `.drawio` cùng tên, build tự sinh từ PlantUML. Dưới mỗi hình trong Word có dòng "Open this diagram in draw.io" trỏ tới bản này trên nhánh `main`, nên sơ đồ mới chỉ mở được sau khi lên `main`. Sửa sơ đồ thì sửa `.puml`, đừng sửa `.drawio`.
- Chèn vào report: `![Câu kết luận.](../diagrams/r3-wf-01a-check.png)`. Chú thích là một câu kết luận; script thêm "Figure n.".
- Chữ phải đọc được khi in A4 (khoảng 8pt trở lên). Với `skinparam dpi 160` và cỡ chữ 12 của `style.iuml`, ảnh rộng tối đa khoảng 1130px và cao tối đa khoảng 1560px. Luồng dài thì tách thành nhiều phần `r3-wf-01a-…`, `r3-wf-01b-…`; tiêu đề ghi (1/4), (2/4), và bước cuối của mỗi phần chỉ sang phần sau. Không đổi làn bên trong một nhánh rẽ mà nhánh kia rỗng: PlantUML vẽ mũi tên đi xuyên qua ô.

## Danh sách

| Sơ đồ | Report | Số lượng | Câu hỏi phải trả lời |
|---|---|---|---|
| Context diagram | R1 mục 3 | 1 | Hệ thống trao đổi dữ liệu gì với ai? |
| Gantt chart | R2 mục 3 | 1, theo các lát và mốc thật trong git | Mỗi iteration giao gì, mốc nộp nào? |
| UML use case diagram | R3 mục 4.2 | tách theo actor khi quá 15–20 UC | Mỗi actor đạt được gì qua hệ thống? |
| UML activity diagram (luồng nghiệp vụ, có swimlane) | R3 mục 4.1 | 1 cho mỗi WF | Ai làm gì, rẽ nhánh theo BR nào? |
| UML state machine diagram | R3 mục 4.4 | mỗi thực thể chính có cột trạng thái (danh sách chốt ở R3 mục 4.4) | Chuyển trạng thái nào hợp lệ, chuyển nào bị cấm? |
| Screen flow | R3 mục 5 | web nhân viên, web sinh viên, app | Đi từ màn hình nào đến màn hình nào để xong việc? |
| Hình tổng quan kiến trúc (`r4-architecture-overview.png`, cắt từ slide 7 của `docs/ho-so/bao-ve/CampusStay_Defense.pptx`, không có nguồn `.puml`; bản `.drawio` dựng riêng từ slide đó) | R4 mục 1.1 | 1 | Mỗi phần chạy ở đâu, một yêu cầu đi qua những đâu? |
| UML component diagram | R4 mục 1.1 | 1 | Hệ thống gồm thành phần nào, giao tiếp ra sao? |
| UML deployment diagram | R4 mục 1.2 | 1, khớp VPS thật | Thành phần nào chạy ở đâu? |
| ERD | R4 mục 2.1–2.2 | 2 (khái niệm và logic) | Có những thực thể và quan hệ nào, khóa và ràng buộc gì? |
| UML class diagram | R4 mục 3.1 | miền lõi | Business rule nằm ở class nào? |
| UML sequence diagram | R4 mục 3.2 | 3–5 tương tác rủi ro nhất, có nhánh lỗi | Các thành phần phối hợp ra sao, lỗi giữa chừng thì sao? |
| Flowchart (thuật toán) | R4 mục 3.3 | thuật toán xếp phòng | Thuật toán xử lý theo các bước nào? |

## Checklist chung cho mọi sơ đồ

- [ ] Viết được một câu: diagram trả lời câu hỏi gì, cho ai.
- [ ] Mọi phần tử có trong dữ liệu đầu vào hoặc mã nguồn; tên trùng với code.
- [ ] Có nhánh lỗi, nhánh BR, hoặc chuyển bị cấm khi loại diagram yêu cầu.
- [ ] Đã đối chiếu với các cặp nhất quán trong danh mục diagram.
- [ ] Chú thích dưới hình là một câu kết luận.
- [ ] File nguồn nằm trong /docs/diagrams và đã qua review pull request.
- [ ] Việc dùng AI đã ghi vào Report 2 mục 8.

## Context diagram

- **Ký pháp:** context diagram kiểu Wiegers (hệ thống là một hình duy nhất ở giữa, hình tròn hoặc hình chữ nhật; thực thể ngoài đặt xung quanh).
- **Phải có:** mọi actor người dùng, hệ thống ngoài và thiết bị; mũi tên ghi loại dữ liệu và chiều trao đổi.
- **Tránh:** vẽ module bên trong hệ thống; ghi thao tác ("click", "login") thay cho dữ liệu; bỏ sót cổng thanh toán, dịch vụ email, dịch vụ AI bên ngoài.
- **Nhất quán với:** bảng actor (Report 3 mục 2), External Interfaces (Report 3 mục 6), UML component diagram (Report 4 mục 1.1). Mỗi mũi tên phải có một dòng trong External Interfaces.

**Ký pháp cần đúng:**

- Hệ thống là một hình duy nhất (hình tròn hoặc elip) ở giữa; không vẽ gì bên trong.
- Mỗi thực thể ngoài (người dùng, hệ thống, thiết bị) là một hình chữ nhật và chỉ xuất hiện một lần.
- Mỗi mũi tên là một luồng dữ liệu một chiều, nhãn là danh từ chỉ dữ liệu; trao đổi hai chiều thì vẽ hai mũi tên.
- Không có mũi tên nối trực tiếp hai thực thể ngoài.
- Tác nhân thời gian (Scheduler) không phải thực thể ngoài vì không trao đổi dữ liệu với hệ thống; nó xuất hiện ở use case diagram.

**Cách vẽ:**

1. Đặt hệ thống ở giữa như một hộp đen duy nhất.
2. Liệt kê mọi actor người dùng, hệ thống ngoài và thiết bị trao đổi dữ liệu với hệ thống; đặt xung quanh.
3. Vẽ mũi tên theo chiều dữ liệu và ghi loại dữ liệu trên mũi tên, không ghi thao tác.
4. Đối chiếu: mỗi mũi tên có một dòng trong External Interfaces (Report 3 mục 6).

**Checklist riêng:**

- [ ] Không có hình nào bên trong hệ thống.
- [ ] Mỗi mũi tên là danh từ chỉ dữ liệu, không phải động từ chỉ thao tác.
- [ ] Đủ các bên trao đổi dữ liệu, kể cả dịch vụ hay bị sót (email, SMS, thanh toán, bản đồ, dịch vụ AI).
- [ ] Nhất quán với: bảng actor (Report 3 mục 2), External Interfaces (Report 3 mục 6), UML component diagram (Report 4 mục 1.1). Mỗi mũi tên phải có một dòng trong External Interfaces.

## Gantt chart

- **Ký pháp:** Gantt hoặc roadmap theo iteration, mốc là hình thoi.
- **Phải có:** trục thời gian theo tuần; mỗi iteration có mục tiêu demo; các mốc nộp report; mốc GVHD xác nhận phần 1–4 của Research Component Report khi nhóm có phần nghiên cứu.
- **Tránh:** chia theo pha (Analysis, Design, Coding, Testing) thay cho chia theo thứ demo được; Gantt chi tiết tới từng task.
- **Nhất quán với:** bảng iteration (Report 2 mục 3), Work Packages (Report 1 mục 8), Progress Status Records (Report 2 mục 11).

**Ký pháp cần đúng:**

- Trục ngang là thời gian, chia theo tuần.
- Mỗi thanh là một iteration có ngày bắt đầu và kết thúc; thanh sau nối vào thanh trước khi phụ thuộc.
- Mốc (milestone) là hình thoi, không có độ dài: demo, hạn nộp report, mốc xác nhận.
- Tên thanh nêu thứ demo được và mã workflow, không nêu tên pha.

**Cách vẽ:**

1. Chia trục thời gian theo tuần của học kỳ.
2. Mỗi dòng là một iteration, đặt tên theo thứ demo được (ví dụ "Approve / reject"), không theo pha.
3. Đánh dấu các mốc nộp report và mốc demo bằng hình thoi.
4. Giữ ở mức iteration; task chi tiết nằm trong công cụ quản lý dự án.

**Checklist riêng:**

- [ ] Mỗi workflow lõi chạy được ở một iteration cụ thể.
- [ ] Không có iteration tên là một pha.
- [ ] Có mốc nộp report và mốc GVHD xác nhận phần nghiên cứu.
- [ ] Nhất quán với: bảng iteration (Report 2 mục 3), Work Packages (Report 1 mục 8), Progress Status Records (Report 2 mục 11).

## UML use case diagram

- **Ký pháp:** UML use case diagram.
- **Phải có:** ranh giới hệ thống; tên UC là động từ cộng tân ngữ theo góc nhìn actor; mã UC-xx; actor hệ thống ngoài và tác nhân thời gian nếu có.
- **Tránh:** tách UC theo thao tác CRUD (Add, Edit, Delete thành 3 UC); lạm dụng include và extend; một sơ đồ có trên 20 UC.
- **Nhất quán với:** bảng actor (Report 3 mục 2), bảng FR (mỗi FR mức Must thuộc một UC), ma trận truy vết.

**Ký pháp cần đúng:**

- Actor là hình người, đặt ngoài ranh giới hệ thống; hệ thống ngoài và tác nhân thời gian cũng là actor, ghi thêm stereotype.
- Use case là hình elip nằm trong ranh giới hệ thống, tên dạng động từ + tân ngữ, có mã UC-xx.
- Association giữa actor và use case là đường liền, không có mũi tên và không có nhãn.
- «include»: mũi tên nét đứt từ use case cơ sở tới use case được include (phần luôn xảy ra).
- «extend»: mũi tên nét đứt từ use case mở rộng tới use case cơ sở (phần chỉ xảy ra khi có điều kiện).
- Không nối actor với actor; không nối hai use case bằng đường liền.

**Cách vẽ:**

1. Vẽ ranh giới hệ thống và đặt actor ở ngoài.
2. Với mỗi actor, viết các mục tiêu dạng động từ + tân ngữ (Submit request, Approve request) và gắn mã UC-xx.
3. Nối actor với use case; chỉ dùng include/extend khi thật cần.
4. Đối chiếu: mỗi FR mức Must thuộc một use case.

**Checklist riêng:**

- [ ] Mũi tên include chỉ từ UC cơ sở tới UC được include; extend chỉ từ UC mở rộng tới UC cơ sở.
- [ ] Không có UC "Login" đứng riêng trừ khi đăng nhập là mục tiêu nghiệp vụ.
- [ ] Không tách UC theo thao tác CRUD; tách sơ đồ theo phân hệ khi trên 15–20 UC.
- [ ] Nhất quán với: bảng actor (Report 3 mục 2), bảng FR (mỗi FR mức Must thuộc một UC), ma trận truy vết.

## UML activity diagram (luồng nghiệp vụ, có swimlane)

- **Ký pháp:** UML activity diagram có partition (swimlane).
- **Phải có:** trigger bắt đầu và kết quả kết thúc; mã BR tại mọi điểm rẽ; nhánh ngoại lệ quan trọng; chỗ chuyển giao giữa các actor.
- **Tránh:** vẽ các cú click thay cho việc nghiệp vụ; vẽ riêng một luồng cho mỗi màn hình; chỉ có happy path.
- **Nhất quán với:** use case (Report 3 mục 4.2), state machine (các bước làm đổi trạng thái thực thể), workflow WF-xx (Report 1, Report 6).

**Ký pháp cần đúng:**

- Mỗi partition (swimlane) là một actor hoặc hệ thống; action nằm trong lane của bên thực hiện.
- Có một initial node (chấm đen đặc); mỗi luồng kết thúc ở một activity final node (chấm đen trong vòng tròn).
- Action là hình chữ nhật bo góc, tên dạng động từ + tân ngữ; trạng thái của thực thể không phải là action.
- Decision node là hình thoi có một luồng vào và nhiều luồng ra; mỗi luồng ra có guard trong ngoặc vuông, các guard không chồng nhau và phủ hết trường hợp.
- Các nhánh nhập lại bằng merge node (hình thoi), không nối thẳng nhiều luồng vào một action.
- Việc làm song song dùng fork và join (thanh đậm), không dùng hình thoi.

**Cách vẽ:**

1. Chọn một workflow WF-xx; tạo một swimlane cho mỗi actor và một lane cho hệ thống.
2. Vẽ từ trigger bắt đầu tới kết quả kết thúc; mỗi hành động là việc nghiệp vụ, không phải cú click.
3. Ghi mã BR tại mỗi điểm rẽ nhánh; thêm nhánh ngoại lệ quan trọng.
4. Đối chiếu với use case và state machine của thực thể liên quan.

**Checklist riêng:**

- [ ] Mỗi gateway có mã BR và đủ nhánh ra.
- [ ] Mọi luồng đều tới được một điểm kết thúc.
- [ ] Không có bước là thao tác giao diện.
- [ ] Nhất quán với: use case (Report 3 mục 4.2), state machine (các bước làm đổi trạng thái thực thể), workflow WF-xx (Report 1, Report 6).

## UML state machine diagram

- **Ký pháp:** UML state machine (event [guard] / action).
- **Phải có:** trạng thái đầu và trạng thái kết thúc; mọi trạng thái có trong code; bảng các chuyển bị cấm quan trọng đi kèm.
- **Tránh:** trạng thái giao diện (loading, editing); vẽ cho mỗi màn hình; dùng nhiều cờ boolean thay cho một trường trạng thái.
- **Nhất quán với:** BR (guard), trường status trong ERD (mức logic) (Report 4 mục 2.2), phương thức của entity trong class diagram, test case state transition (Report 5).

**Ký pháp cần đúng:**

- Trạng thái là hình chữ nhật bo góc; tên trùng giá trị enum trong code.
- Initial pseudostate là chấm đen đặc và có đúng một chuyển đi ra; final state là chấm đen trong vòng tròn.
- Nhãn của chuyển trạng thái: event [guard] / action. Guard nằm trong ngoặc vuông, action nằm sau dấu gạch chéo.
- Hai chuyển cùng event đi ra từ một trạng thái phải có guard loại trừ nhau.
- Mọi trạng thái tới được từ trạng thái đầu; chỉ final state không có chuyển đi ra.

**Cách vẽ:**

1. Chọn 1–3 thực thể có vòng đời (ví dụ PurchaseRequest).
2. Liệt kê trạng thái có trong code, thêm trạng thái đầu và kết thúc.
3. Vẽ chuyển trạng thái dạng event [guard] / action; guard ghi mã BR.
4. Kèm bảng các chuyển bị cấm quan trọng; đối chiếu cột status trong ERD.

**Checklist riêng:**

- [ ] Mọi trạng thái đều tới được từ trạng thái đầu.
- [ ] Không có trạng thái "kẹt" ngoài trạng thái kết thúc.
- [ ] Tên trạng thái trùng giá trị enum trong code; guard ghi mã BR.
- [ ] Nhất quán với: BR (guard), trường status trong ERD (mức logic) (Report 4 mục 2.2), phương thức của entity trong class diagram, test case state transition (Report 5).

## Screen flow

- **Ký pháp:** dialog map của Wiegers hoặc sitemap dạng cây.
- **Phải có:** mã UI-xx; popup hoặc dialog phân biệt với màn hình; điểm vào (login, deep link).
- **Tránh:** dán ảnh từng màn hình thay cho sơ đồ; màn hình không gắn FR nào.
- **Nhất quán với:** danh sách UI-xx (Report 3 mục 5), ma trận phân quyền (Report 3 mục 4.3), UI Design (Report 4 mục 3.5), prototype Figma.

**Ký pháp cần đúng:**

- Mỗi hộp là một màn hình có mã UI-xx; dialog hoặc popup vẽ khác màn hình (viền nét đứt).
- Mỗi mũi tên là một điều hướng; nhãn là hành động của người dùng gây ra điều hướng đó.
- Điều kiện theo vai trò ghi trong ngoặc vuông trên mũi tên.
- Điểm vào (mở ứng dụng, link trong email) là chấm đen đặc.

**Cách vẽ:**

1. Liệt kê màn hình theo mã UI-xx và điểm vào (login, link trong email).
2. Vẽ đường đi giữa các màn hình theo từng vai trò; popup và dialog vẽ khác màn hình.
3. Gắn mỗi màn hình với ít nhất một FR.
4. Đối chiếu với ma trận phân quyền và prototype.

**Checklist riêng:**

- [ ] Mỗi màn hình gắn ít nhất một FR.
- [ ] Vai trò không có quyền thì không có đường tới màn hình đó (khớp ma trận phân quyền).
- [ ] Mọi màn hình tới được từ điểm vào; popup phân biệt với màn hình.
- [ ] Nhất quán với: danh sách UI-xx (Report 3 mục 5), ma trận phân quyền (Report 3 mục 4.3), UI Design (Report 4 mục 3.5), prototype Figma.

## UML component diagram

- **Ký pháp:** UML component diagram (component, interface, dependency).
- **Phải có:** ứng dụng, dịch vụ, CSDL, hàng đợi, hệ thống ngoài; mỗi khối ghi tên, công nghệ, trách nhiệm một dòng; mũi tên ghi giao thức và đồng bộ hay bất đồng bộ; ranh giới hệ thống.
- **Tránh:** vẽ thư mục code như khối; bức tường logo công nghệ; hình hạ tầng chằng chịt (để dành cho deployment).
- **Nhất quán với:** Context diagram (Report 1), Deployment (Report 4 mục 1.2), ADR (Report 4 mục 1.3), lifeline trong sequence diagram.

**Ký pháp cần đúng:**

- Component là hình chữ nhật có biểu tượng component ở góc; ghi tên, công nghệ và trách nhiệm.
- Interface được cung cấp vẽ dạng lollipop: một vòng tròn nối với component cung cấp nó.
- Phụ thuộc là mũi tên nét đứt từ component dùng tới interface được dùng; nhãn ghi giao thức và đồng bộ hay bất đồng bộ.
- Ranh giới hệ thống bao các component của nhóm; hệ thống ngoài nằm ngoài ranh giới.
- Cơ sở dữ liệu vẽ bằng hình trụ; không vẽ thư mục code hay class.

**Cách vẽ:**

1. Vẽ ranh giới hệ thống; trong đó là các khối chạy riêng: ứng dụng web, dịch vụ API, worker, CSDL, hàng đợi.
2. Mỗi khối ghi tên và trách nhiệm một dòng; hệ thống ngoài đặt ngoài ranh giới.
3. Nối các khối bằng dependency, ghi giao thức hoặc interface.
4. Đối chiếu với Context diagram và ADR.

**Checklist riêng:**

- [ ] Người dùng và hệ thống ngoài khớp Context diagram.
- [ ] Mỗi component có trong repo hoặc cấu hình triển khai.
- [ ] Mũi tên ghi giao thức và đồng bộ hay bất đồng bộ.
- [ ] Nhất quán với: Context diagram (Report 1), Deployment (Report 4 mục 1.2), ADR (Report 4 mục 1.3), lifeline trong sequence diagram.

## UML deployment diagram

- **Ký pháp:** UML deployment diagram.
- **Phải có:** node (máy, VM, dịch vụ cloud, thiết bị phần cứng); artefact hoặc container trên mỗi node; cổng và giao thức; môi trường (dev, staging, production) nếu khác nhau.
- **Tránh:** lặp lại UML component diagram; vẽ hạ tầng không dùng thật.
- **Nhất quán với:** hướng dẫn cài đặt (Report 6 mục 2), file docker-compose hoặc cấu hình triển khai trong repo.

**Ký pháp cần đúng:**

- Node là hình hộp ba chiều: «device» cho phần cứng, «executionEnvironment» cho phần mềm chứa artifact (Docker, JVM, trình duyệt).
- Artifact (file jar, image, file tĩnh) nằm trong node chạy nó.
- Communication path là đường liền giữa các node; nhãn ghi giao thức và cổng.
- Node lồng nhau cho biết cái nào chạy trên cái nào.

**Cách vẽ:**

1. Vẽ các node: máy chủ, VM, dịch vụ cloud, thiết bị.
2. Đặt artifact hoặc container chạy trên mỗi node.
3. Ghi cổng và giao thức trên mỗi kết nối; tách môi trường nếu khác nhau.
4. Đối chiếu với hướng dẫn cài đặt (Report 6) và file cấu hình triển khai trong repo.

**Checklist riêng:**

- [ ] Làm theo hướng dẫn cài đặt ở Report 6 thì ra đúng hình này.
- [ ] Node ghi cổng và giao thức; tách môi trường khi staging và production khác nhau.
- [ ] Nhất quán với: hướng dẫn cài đặt (Report 6 mục 2), file docker-compose hoặc cấu hình triển khai trong repo.

## ERD

- **Ký pháp:** ERD (crow's foot hoặc Chen), mức khái niệm. · ERD crow's foot mức logic.
- **Phải có:** thực thể và quan hệ có tên; bản số và tính bắt buộc đọc được thành câu nghiệp vụ. · bảng, cột, PK, FK, UNIQUE; bảng trung gian cho quan hệ nhiều-nhiều; cột trạng thái khớp state machine.
- **Tránh:** kiểu dữ liệu, khóa vật lý, bảng trung gian; tên bảng kiểu tbl_user. · sót thực thể có ở mô hình khái niệm; một hình khổng lồ không đọc được khi in.
- **Nhất quán với:** bảng thực thể (Report 4 mục 2.1), BR chi phối quan hệ, state machine (thực thể có vòng đời). · ERD (mức khái niệm), lược đồ CSDL thật, entity trong class diagram.

**Ký pháp cần đúng:**

- Mỗi thực thể là một hình chữ nhật, tên số ít.
- Crow's foot: hai vạch (||) là đúng một; vòng tròn và chân chim (o{) là không hoặc nhiều; vạch và chân chim (|{) là một hoặc nhiều.
- Ký hiệu ở mỗi đầu đường nói về thực thể ở đầu đó; đọc từ đầu này sang đầu kia thành một câu nghiệp vụ.
- Mức khái niệm: quan hệ có tên; không có kiểu dữ liệu, khóa hay bảng trung gian.
- Mức logic: mỗi bảng ghi cột, kiểu, PK, FK, UNIQUE; cột bắt buộc được đánh dấu; CHECK và index ghi ở ghi chú.

**Cách vẽ:**

1. Mức khái niệm (Report 4 mục 2.1): chỉ thực thể và quan hệ có tên, bản số đọc được thành câu nghiệp vụ; chưa có kiểu dữ liệu.
2. Mức logic (Report 4 mục 2.2): mỗi thực thể thành bảng với cột, PK, FK, UNIQUE; quan hệ nhiều-nhiều có bảng trung gian.
3. Chọn một ký pháp (crow's foot hoặc Chen) và dùng nhất quán.
4. Đối chiếu: cột status khớp state machine; ERD mức logic khớp lược đồ CSDL thật.

**Checklist riêng:**

- [ ] Mỗi thực thể khái niệm có bảng tương ứng.
- [ ] Logical ERD khớp schema thật (so với file migration).
- [ ] ERD khái niệm không có kiểu dữ liệu; bản số đọc được thành câu nghiệp vụ.
- [ ] Nhất quán với: bảng thực thể (Report 4 mục 2.1), BR chi phối quan hệ, state machine (thực thể có vòng đời). · ERD (mức khái niệm), lược đồ CSDL thật, entity trong class diagram.

## UML class diagram

- **Ký pháp:** UML class diagram.
- **Phải có:** class của miền nghiệp vụ lõi; thuộc tính và phương thức quan trọng; association, composition, dependency, interface; ghi chú BR được hiện thực tại class nào.
- **Tránh:** chép ERD thành class có getter và setter; vẽ mọi class của hệ thống; vẽ lặp cho từng feature; tên khác mã nguồn.
- **Nhất quán với:** mã nguồn, lifeline trong sequence diagram, ERD (mức logic) (entity), BR và state machine (phương thức chuyển trạng thái).

**Ký pháp cần đúng:**

- Mỗi class có ba ngăn: tên, thuộc tính, phương thức. Thuộc tính ghi tên : kiểu; phương thức ghi tham số và kiểu trả về.
- Dấu + là public, − là private, # là protected.
- Composition là hình thoi đặc ở phía class chứa; aggregation là hình thoi rỗng; association là đường liền, có thể có mũi tên chỉ chiều truy cập và bản số ở hai đầu.
- Dependency là mũi tên nét đứt; realization là nét đứt với tam giác rỗng chỉ vào interface; generalization là nét liền với tam giác rỗng chỉ vào lớp cha.
- Interface và enumeration ghi stereotype «interface», «enumeration».
- Business rule ghi trong note gắn với class hiện thực nó, không ghi bằng stereotype.

**Cách vẽ:**

1. Chọn class của miền nghiệp vụ lõi, không vẽ mọi class.
2. Ghi thuộc tính và phương thức quan trọng; phân biệt Entity, Service, Controller, Repository.
3. Vẽ association, composition, dependency, interface.
4. Ghi chú business rule BR-xx được hiện thực ở class nào; tên khớp mã nguồn.

**Checklist riêng:**

- [ ] Tên class, thuộc tính, phương thức có thật trong code.
- [ ] Phương thức chuyển trạng thái khớp state machine.
- [ ] Không phải bản sao ERD; không liệt kê getter, setter.
- [ ] Nhất quán với: mã nguồn, lifeline trong sequence diagram, ERD (mức logic) (entity), BR và state machine (phương thức chuyển trạng thái).

## UML sequence diagram

- **Ký pháp:** UML sequence diagram.
- **Phải có:** lifeline khớp class hoặc component; tên message là tên hàm hoặc API thật; fragment alt cho BR và lỗi; async hoặc timeout nếu có.
- **Tránh:** vẽ cho mọi CRUD; chỉ có happy path; lifeline không có trong code.
- **Nhất quán với:** class diagram, UML component diagram, BR (nhánh alt), test case mức integration (Report 5).

**Ký pháp cần đúng:**

- Lifeline là hộp tên phía trên và đường nét đứt đi xuống; actor là hình người. Lifeline là class hoặc component có thật.
- Lời gọi đồng bộ là mũi tên nét liền đầu đặc; trả về là mũi tên nét đứt; message bất đồng bộ là mũi tên nét liền đầu hở.
- Thanh activation cho biết lifeline đang xử lý.
- alt có một operand cho mỗi guard, ngăn nhau bằng đường nét đứt; opt dùng cho một nhánh có điều kiện; loop dùng cho lặp. Guard ghi trong ngoặc vuông.
- Thời gian chạy từ trên xuống; message ghi tên hàm hoặc API thật.

**Cách vẽ:**

1. Chọn 3–5 tương tác rủi ro nhất: thanh toán, tích hợp ngoài, chuyển trạng thái quan trọng, xử lý bất đồng bộ, gọi AI.
2. Lifeline là class hoặc component có thật; message là tên hàm hoặc API thật.
3. Dùng fragment alt cho business rule và lỗi; ghi async hoặc timeout nếu có.
4. Đối chiếu với class diagram và test case mức integration (Report 5).

**Checklist riêng:**

- [ ] Mỗi nhánh alt có test case mức integration.
- [ ] Lifeline khớp class diagram hoặc UML component diagram.
- [ ] Có xử lý timeout khi gọi dịch vụ ngoài hoặc AI.
- [ ] Nhất quán với: class diagram, UML component diagram, BR (nhánh alt), test case mức integration (Report 5).

## Flowchart (thuật toán)

- **Ký pháp:** UML activity hoặc flowchart chuẩn.
- **Phải có:** đầu vào, đầu ra; các bước khớp với dòng pseudocode; nhánh xử lý đầu vào xấu hoặc lỗi.
- **Tránh:** vẽ lại pseudocode dòng-theo-dòng khi nó không có nhánh; vẽ cho logic CRUD.
- **Nhất quán với:** pseudocode (Report 4 mục 3.3), vị trí trên UML component diagram; khi có nghiên cứu, RC-3 và RC-4.

**Ký pháp cần đúng:**

- Có một điểm bắt đầu; mỗi nhánh kết thúc ở một điểm kết thúc.
- Mỗi bước xử lý là một hộp; mỗi điểm rẽ là một hình thoi với các nhánh ra có nhãn.
- Vòng lặp vẽ bằng điểm rẽ có nhánh quay lại, không vẽ lặp các hộp.
- Số trên mỗi hộp trùng số dòng của pseudocode.
- Đầu vào và đầu ra ghi rõ ở đầu và cuối.

**Cách vẽ:**

1. Ghi rõ đầu vào và đầu ra của thuật toán.
2. Mỗi bước tương ứng một khối của pseudocode; điểm rẽ dùng hình thoi.
3. Vẽ nhánh xử lý đầu vào xấu hoặc lỗi (ví dụ model không tải được).
4. Chỉ vẽ khi thuật toán có nhiều nhánh; logic CRUD không cần flowchart.

**Checklist riêng:**

- [ ] Flowchart, pseudocode và code nói cùng một điều.
- [ ] Chỉ vẽ khi pseudocode có nhiều nhánh; có nhánh đầu vào xấu và thất bại.
- [ ] Nhất quán với: pseudocode (Report 4 mục 3.3), vị trí trên UML component diagram; khi có nghiên cứu, RC-3 và RC-4.
