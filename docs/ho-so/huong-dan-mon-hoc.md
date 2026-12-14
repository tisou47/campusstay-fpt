# Hướng dẫn môn học SEP490 (bản lưu trong repo)

> Nguồn: trang *Tài liệu môn học* `https://ongoing.f-caps.net/#/guide/sep490`, đọc ngày 15/12/2026 (lát 20a).
> Lấy từ biến `DATA` (REPORTS, DG, DGD, FAQ, CHECK_COMMON, DG_COMMON, STD) và các mục của `<template id="tpl">`.
> Đã bỏ phần nghiên cứu (mục `nghiencuu`, biến `RC`, Research Component Report, chương IV của R7, nhóm slide Research, sơ đồ thiết kế đánh giá) vì BA chốt không làm phần nghiên cứu.
> Ảnh minh họa của trang không chép. Nội dung giữ nguyên tiếng Việt như trang. Từ nay các lát chỉ đọc file này, không mở lại trang.

<!-- mục tongquan -->
## Hướng dẫn bộ tài liệu SEP490 · SET490

**Lựa chọn template report (SEP490 và SET490)**
Nhóm chọn **một** trong hai cách:

- **Template theo syllabus của môn** trên [flm.fpt.edu.vn](https://flm.fpt.edu.vn): - SET490: đề tài thuần nghiên cứu (thiên về lý thuyết). - SEP490: đề tài hướng ứng dụng, theo mẫu truyền thống.
- **Bộ template trên trang này**: mẫu mới, cập nhật theo các chuẩn ISO/IEC hiện hành (ISO/IEC 29110, ISO/IEC/IEEE 29148, 42010, 29119-3…). Gồm 7 reports và Research Component Report, dùng được cho cả SEP490 và SET490; phù hợp đề tài ứng dụng và đề tài kết hợp nghiên cứu – ứng dụng.

Bộ tài liệu trên trang này gồm 7 reports, tham chiếu ISO/IEC 29110. Mỗi mục nêu rõ mục tiêu, nội dung, sơ đồ và minh chứng cần cung cấp, kèm hướng dẫn sử dụng AI có kiểm chứng.

Đây là tài liệu được tạo ra với mục tiêu tham khảo, để sinh viên, giảng viên hướng dẫn và giảng viên phản biện hình thành cách làm việc chung. Các nhóm có thể tham khảo và điều chỉnh cho phù hợp với đề tài của mình; khi có khác biệt, quy định của học phần và hướng dẫn của giảng viên hướng dẫn được ưu tiên.

Nguyên tắc chungXem cấu trúc 7 reports

Bộ 7 reports SEP490 · SET490

ISO/IEC 29110

R1

Project Introduction

29110: Statement of Work

R2

Project Management Plan

29110: Project Plan

R3

Software Requirement Specification

29110: Requirements Specification

R4

Software Design Document

29110: Software Design

R5

Test Documentation

29110: Test Cases, Test Report

R6

Software User Guides

29110: User Documentation

R7

Final Report

Tổng hợp học thuật; nghiệm thu khi phù hợp

<!-- mục dexuat -->
### Nguyên tắc chung

Nguyên tắc chung là đánh giá quyết định, kết quả đo và minh chứng có thể truy vết tới kho mã nguồn của nhóm. Nội dung có thể tạo từ mã nguồn hoặc lược đồ dữ liệu được phép sinh tự động; trọng tâm đánh giá là tính chính xác, nhất quán và khả năng giải thích.

Khung bộ tài liệu

7 reports theo tên, thứ tự và mốc nộp của học phần

Chấm theo phiếu 2017-FPTU-L-01

File template Word của học phần: trang bìa, logo, font, style

Kiến thức môn học: Wiegers, ISTQB, UML, ERD

Yêu cầu chung

Diagram quy định theo câu hỏi và người đọc

Bản ghi quản lý nộp bằng link từ repo, issue tracker

Khai báo và kiểm chứng việc dùng AI

Phần nghiên cứu viết trong một Research Component Report

<!-- mục cancu -->
## Căn cứ

Bộ tài liệu dựa trên một khung tham chiếu có cơ sở chuyên môn, phù hợp với quy mô nhóm sinh viên và thời lượng một học kỳ.

Khung tham chiếu cho tổ chức quy mô nhỏ

Profile Basic dành cho nhóm dưới 25 người, chỉ gồm hai quy trình: Project Management và Software Implementation. Phạm vi này là cơ sở lựa chọn đầu ra, kết hợp các tiêu chuẩn chuyên ngành khi cần làm rõ nội dung.

Đầu ra tương ứng 7 reports

Statement of Work, Project Plan, Requirements Specification, Software Design, Test Report, User Documentation tương ứng với Report 1–6.

Dùng được với cách làm lặp

Bản 2025 ghi rõ áp dụng được cho mọi vòng đời, kể cả iterative, incremental và agile, và có tác vụ có điều kiện cho đầu ra tùy chọn.

Các tiêu chuẩn chuyên ngành được dùng để tham chiếu nội dung từng mục: ISO/IEC/IEEE 29148 cho yêu cầu và Business Rules, 25010 cho thuộc tính chất lượng, 42010 cho cách mô tả kiến trúc theo view, 29119-3 cho tài liệu kiểm thử, 26514 cho hướng dẫn người dùng. Danh sách đầy đủ có ở cuối trang.

## Checklist chung cho mọi report (CHECK_COMMON)

- [ ] Đã xóa toàn bộ hướng dẫn màu xanh và các dòng <<Sample>> của template.
- [ ] Record of Changes ghi lại thay đổi của lần nộp này.
- [ ] Mã định danh (PB, OBJ, WF, BR, UC, FR, NFR, UI, ADR, TC) khớp với các reports trước.
- [ ] Mỗi hình và bảng có số, chú thích; diagram dùng đúng ký pháp đã học và nguồn lưu trong repo.
- [ ] Việc dùng AI đã khai báo theo chính sách ở Report 2 mục 8.

## 7 reports

### R1 · Project Introduction

- **Đầu ra 29110:** Statement of Work
- **Ghi chú:** Xây từ phiếu đăng ký đề tài đã duyệt; mục 10 ghi mọi thay đổi so với phiếu.
- **Trọng tâm:** Chuyển nội dung phiếu đăng ký đã duyệt vào đúng section; mục 10 ghi mọi thay đổi so với phiếu.

Report 1 là Statement of Work của dự án, xây từ phiếu đăng ký đề tài đã duyệt. Sau khi đọc Report 1, hội đồng phải trả lời được: làm gì, cho ai, vì sao, đến đâu, và đo thành công bằng gì. Không viết lại phiếu từ đầu: chuyển từng mục của phiếu vào đúng section, làm rõ hơn, và ghi lại thay đổi ở mục 10.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1 | Project Information | Bắt buộc | Định danh dự án để mọi tài liệu và bằng chứng trỏ về cùng một chỗ. |
| 2 | Project Team | Bắt buộc | Cho biết ai chịu trách nhiệm chính mảng nào, để hội đồng biết hỏi ai. |
| 3 | Context & Problem Statement | Bắt buộc | Chứng minh vấn đề có thật và đáng giải quyết, trước khi nói tới giải pháp. |
| 4 | Proposed Solution | Bắt buộc | Cho thấy giải pháp trúng từng vấn đề đã nêu. |
| 5.1 | Functional Scope | Bắt buộc | Chốt ranh giới làm gì, không làm gì; đánh dấu MVP và 2–4 workflow lõi sẽ demo. |
| 5.2 | Quality Requirements Summary | Bắt buộc | Nêu 3–5 thuộc tính chất lượng quan trọng nhất và lý do; ngưỡng cụ thể viết ở R3 mục 7. |
| 5.3 | Limitations & Exclusions | Bắt buộc | Ghi những gì người đọc có thể nghĩ là có nhưng không làm, kèm lý do. |
| 6 | Project Objectives | Bắt buộc | Đặt thước đo thành công ngay từ đầu. Final Report mục VIII.1 sẽ đối chiếu từng mục tiêu này với kết quả. |
| 7 | Deliverables | Bắt buộc | Liệt kê những gì nhóm cam kết bàn giao, để cuối kỳ đối chiếu. |
| 8 | Work Packages | Bắt buộc | Chia công việc thành các gói lớn để R2 lập kế hoạch chi tiết. |
| 9 | Applied Theory & Practice | O | Giữ phần lý thuyết và thực hành đã khai trong phiếu. |
| 10 | Changes from Approved Register | Bắt buộc | Minh bạch mọi khác biệt giữa R1 và phiếu đăng ký đã duyệt. |

**Sơ đồ:** Context diagram (mục 0)

**Checklist trước khi nộp:**

- [ ] Mục 1: tên đề tài giữ đúng phiếu đã duyệt; link repo, bản chạy và thư mục tài liệu mở được với tài khoản GVHD.
- [ ] Mục 2: mỗi thành viên có một mảng phụ trách chính.
- [ ] Mục 3: 2–4 vấn đề PB-xx, mỗi vấn đề có nguyên nhân, hậu quả và minh chứng; mục này chưa mô tả giải pháp.
- [ ] Context diagram: hệ thống là một hộp đen duy nhất; mỗi mũi tên ghi dữ liệu trao đổi, không ghi thao tác.
- [ ] Mục 4: mỗi PB-xx có ít nhất một dòng giải pháp và giá trị kỳ vọng.
- [ ] Mục 5: phạm vi đánh dấu MVP và 2–4 workflow lõi WF-xx; phần không làm ghi cụ thể, có lý do; ngưỡng chất lượng để ở Report 3 mục 7.
- [ ] Mục 6: 3–5 mục tiêu OBJ-xx gắn với PB-xx, có chỉ số, giá trị mục tiêu và cách đo kiểm chứng được trong học kỳ.
- [ ] Mục 7: bảng Deliverable · Format · Location · Due chỉ gồm thứ thật sự bàn giao.
- [ ] Mục 8: 4–6 gói công việc chia theo phần sản phẩm hoặc workflow, không theo pha; mỗi gói có người phụ trách chính.
- [ ] Mục 10: mọi khác biệt với phiếu đã duyệt có lý do và ngày GVHD đồng ý, hoặc ghi "No changes from the approved register".

### R2 · Project Management Plan

- **Đầu ra 29110:** Project Plan; Progress Status, Meeting Record, Change Request, Correction Register (dạng link)
- **Ghi chú:** Mô tả quy trình nhóm thực tế áp dụng, bao gồm cách sử dụng và kiểm chứng AI. Bảng WBS man-day là tùy chọn.
- **Trọng tâm:** Ước lượng theo feature và iteration, chính sách dùng AI, bản ghi quản lý nộp bằng link.

Report 2 là Project Plan theo 29110: nhóm sẽ làm gì, khi nào, ai làm, với nguồn lực nào, và kiểm soát chất lượng ra sao. Report 2 mô tả quy trình nhóm thực tế áp dụng; các bản ghi quản lý (tiến độ, biên bản họp, thay đổi, lỗi) nộp dưới dạng link, không sao chép thủ công vào report.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1 | Project Objectives | Bắt buộc | Biến mục tiêu dự án ở R1 thành mục tiêu quản lý và mục tiêu chất lượng mà nhóm tự theo dõi. |
| 2 | Tasks & Estimation | Bắt buộc | Cho thấy khối lượng công việc vừa với nhóm trong một học kỳ. |
| 3 | Schedule & Iterations | Bắt buộc | Cho thấy khi nào có gì chạy được, và mốc nào là cổng. |
| 4 | Team & Responsibilities | Bắt buộc | Ai chịu trách nhiệm, ai kiểm tra, cho từng sản phẩm và từng report. |
| 5 | Resources, Tools & Infrastructure | Bắt buộc | Cho biết nhóm cần gì để làm và đã có chưa. |
| 6 | Risks | Bắt buộc | Nhận diện sớm những gì có thể làm dự án trễ hoặc hỏng, và cách ứng phó. |
| 7 | Verification & Validation | Bắt buộc | Mô tả cách nhóm biết một việc đã làm xong và làm đúng: Definition of Done, review, cổng CI. |
| 8 | AI Usage & Verification Policy | Bắt buộc | Minh bạch việc dùng AI ngay từ đầu và cam kết cách kiểm chứng đầu ra. |
| 9 | Version Control Strategy | Bắt buộc | Cho biết mã nguồn và tài liệu được quản lý phiên bản ra sao, để có thể lấy lại đúng bản đã nộp. |
| 10 | Deliverables & Delivery Instructions | Bắt buộc | Cho biết bàn giao cái gì, khi nào, bằng cách nào. |
| 11 | Project Records | G | Link tới bản ghi tiến độ, biên bản họp, change request và sổ lỗi lấy từ repo và issue tracker, không điền tay. |

**Sơ đồ:** Gantt chart (mục 1)

**Checklist trước khi nộp:**

- [ ] Mục 1: dẫn lại OBJ-xx của Report 1; mỗi mục tiêu chất lượng có ngưỡng và nguồn số liệu (CI, issue tracker).
- [ ] Mục 2: task lấy từ Work Packages của Report 1, có phương pháp ước lượng và tổng so với năng lực nhóm.
- [ ] Mục 3: mỗi iteration có ngày bắt đầu, kết thúc và mục tiêu demo được, không phải một pha; Gantt chart có các mốc nộp report.
- [ ] Mục 4: mỗi dòng có đúng một người chịu trách nhiệm chính; người review khác người làm.
- [ ] Mục 5: chỉ ghi công cụ và tài nguyên dùng thật; công cụ AI ghi tên và mục đích.
- [ ] Mục 6: tối đa 8 rủi ro đặc thù của đề tài, mỗi rủi ro có khả năng xảy ra, tác động, cách giảm và dấu hiệu nhận biết; có ít nhất một rủi ro do dùng AI.
- [ ] Mục 7: Definition of Done, quy tắc review và cổng CI mô tả cách nhóm đang làm thật.
- [ ] Mục 8: bảng dùng AI theo từng hoạt động, mỗi dòng có người kiểm chứng và cách kiểm chứng để lại dấu vết; có danh sách việc không dùng AI.
- [ ] Mục 9: tên nhánh, quy tắc bảo vệ nhánh chính và tag cho mỗi lần nộp là tên thật trong repo.
- [ ] Mục 10 khớp Report 1 mục 7 và mốc trong Student Guide; mục 11 là link tới bản ghi do công cụ sinh, không điền tay.

### R3 · Software Requirement Specification

- **Đầu ra 29110:** Requirements Specification; Traceability Record (bắt đầu)
- **Ghi chú:** Đi từ nghiệp vụ đến chức năng: actor và business rule trước, màn hình sau. ERD nằm ở Report 4.
- **Trọng tâm:** Actor và business rule trước, màn hình sau; có state machine; ERD nằm ở Report 4.

Report 3 là Requirements Specification theo 29110, bổ sung Business Rules theo 29148. Thứ tự viết đi từ nghiệp vụ đến chức năng: actor và quy tắc trước, luồng nghiệp vụ và use case sau, màn hình cuối cùng. Mỗi yêu cầu có mã, kiểm chứng được, và truy vết được tới test ở Report 5.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1 | Introduction | Bắt buộc | Cho người đọc biết tài liệu này mô tả hệ thống nào, đến đâu, và dùng thuật ngữ gì. |
| 2 | Actors & User Classes | Bắt buộc | Xác định ai và cái gì tương tác với hệ thống, phân biệt với stakeholder chỉ có quyền lợi nhưng không dùng hệ thống. |
| 3 | Business Rules | Bắt buộc | Tách các quy tắc nghiệp vụ ra khỏi mô tả chức năng, để mỗi quy tắc được viết một lần, dẫn chiếu nhiều lần, và kiểm thử được. Đây là nơi nối yêu cầu với state machine ở mục 4.4 và test ở R5. |
| 4.1 | Business Flows | Bắt buộc | Cho thấy nghiệp vụ vận hành thế nào từ đầu đến cuối: ai làm gì, theo thứ tự nào, rẽ nhánh theo quy tắc nào. Đây là bức tranh đầu tiên hội đồng xem ở phần Design. |
| 4.2 | Use Cases | Bắt buộc | Mô tả mỗi actor đạt được mục tiêu gì qua hệ thống, và đặc tả đủ chi tiết cho các use case quan trọng nhất. |
| 4.3 | Functional Requirements | Bắt buộc | Chuyển use case thành các yêu cầu có mã, kiểm chứng được, làm đầu vào trực tiếp cho thiết kế và test. |
| 4.4 | Entity Lifecycle | Bắt buộc | Xác định các trạng thái hợp lệ của thực thể nghiệp vụ quan trọng và quy tắc chuyển giữa chúng. Mỗi chuyển hợp lệ và mỗi chuyển bị cấm đều phải có test ở R5. |
| 4.5 | Non-Screen Functions | Có điều kiện | Không bỏ sót chức năng không có màn hình. |
| 4.6 | AI Feature Requirements | Có điều kiện | Đặc tả hành vi của phần AI như một yêu cầu kiểm chứng được, kể cả khi AI sai. |
| 5 | User Interface Requirements | Bắt buộc | Cho thấy người dùng mỗi vai trò đi qua những màn hình nào để hoàn thành việc, và các yêu cầu chung về giao diện. |
| 6 | External Interfaces | Bắt buộc | Liệt kê mọi thứ bên ngoài mà hệ thống phụ thuộc hoặc phục vụ. |
| 7 | Quality Requirements | Bắt buộc | Biến các thuộc tính chất lượng thành yêu cầu đo được, để R5 có thể kiểm tra đạt hay không. |
| 8 | Constraints | Bắt buộc | Ghi những giới hạn nhóm không được tự chọn. |
| 9 | Requirements Traceability | Bắt buộc | Khởi đầu ma trận truy vết, phát hiện yêu cầu thiếu hoặc thừa ngay từ R3. |

**Sơ đồ:** UML use case diagram (mục 2); UML activity diagram (luồng nghiệp vụ) (mục 3); UML state machine diagram (mục 4); Screen flow (mục 5)

**Checklist trước khi nộp:**

- [ ] Mục 1: phạm vi dẫn Report 1 mục 5; bảng thuật ngữ chỉ gồm thuật ngữ nghiệp vụ; dẫn lại Context diagram của Report 1.
- [ ] Mục 2: actor là vai trò, gồm cả hệ thống ngoài và tác nhân thời gian; stakeholder không phải actor ghi riêng.
- [ ] Mục 3: mỗi BR-xx một câu, có con số khi có ngưỡng, có nguồn và loại; không có yêu cầu giao diện viết thành BR.
- [ ] Mục 4.1: activity diagram có swimlane cho từng actor và hệ thống; mã BR ở mọi điểm rẽ; có nhánh ngoại lệ quan trọng.
- [ ] Mục 4.2: tên UC là động từ cộng tân ngữ; UC thuộc workflow lõi có đặc tả đầy đủ; exception flow dẫn tới BR; không tách UC theo CRUD.
- [ ] Mục 4.3: mỗi FR một ý, có UC và BR liên quan; FR độ ưu tiên Must có tiêu chí chấp nhận Given/When/Then; có ma trận phân quyền.
- [ ] Mục 4.4: trạng thái là trạng thái nghiệp vụ; bảng chuyển trạng thái có guard là mã BR; có danh sách chuyển bị cấm.
- [ ] Mục 4.5 và 4.6 (khi có): chức năng không có màn hình ghi trigger; yêu cầu AI có ngưỡng đo và cách xử lý khi AI sai hoặc không phản hồi.
- [ ] Mục 5: mỗi màn hình UI-xx gắn ít nhất một FR; screen flow khớp ma trận phân quyền.
- [ ] Mục 6: mỗi dòng External Interfaces khớp một mũi tên trên Context diagram.
- [ ] Mục 7: 4–8 NFR-xx, mỗi NFR có chỉ số, ngưỡng, điều kiện đo và cách đo.
- [ ] Mục 8: mỗi ràng buộc có nguồn; lựa chọn công nghệ nhóm tự quyết không ghi ở đây.
- [ ] Mục 9: mỗi BR xuất hiện ít nhất một lần; mỗi FR độ ưu tiên Must có UC; ô trống được giải thích.

### R4 · Software Design Document

- **Đầu ra 29110:** Software Design; Traceability Record; trình bày theo view của ISO/IEC/IEEE 42010
- **Ghi chú:** Thiết kế cho toàn hệ thống và 3–5 tương tác rủi ro nhất, không lặp class và sequence cho từng feature.
- **Trọng tâm:** UML component diagram, ADR, sequence diagram cho 3–5 tương tác rủi ro nhất; phần sinh được thì sinh tự động.

Report 4 là Software Design theo 29110, trình bày theo các view của ISO/IEC/IEEE 42010: mỗi view phục vụ một nhóm người đọc. Thiết kế mô tả cho toàn hệ thống và cho các tương tác rủi ro nhất, không lặp class và sequence diagram cho từng feature. Phần sinh được từ mã nguồn (G) thì sinh tự động và ghi công cụ.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1.1 | System Architecture | Bắt buộc | Cho thấy hệ thống gồm những khối nào, mỗi khối làm gì, giao tiếp với nhau và với bên ngoài ra sao. |
| 1.2 | Deployment View | Bắt buộc | Cho biết thứ gì chạy ở đâu, để người khác triển khai lại được. |
| 1.3 | Architecture Decisions | Bắt buộc | Giải thích vì sao hệ thống được thiết kế như vậy, để hội đồng đánh giá lập luận chứ không chỉ kết quả. |
| 1.4 | Technology Stack | Bắt buộc | Cho biết hệ thống dùng công nghệ nào và mỗi công nghệ để làm gì. |
| 1.5 | Package / Module Structure | G | Cho lập trình viên mới biết code được tổ chức thế nào. |
| 2.1 | Conceptual Data Model | Bắt buộc | Mô tả nghiệp vụ quản lý những thực thể nào và chúng liên hệ ra sao, bằng ngôn ngữ nghiệp vụ, chưa phụ thuộc CSDL. |
| 2.2 | Logical Data Model | Bắt buộc | Cho thấy mô hình khái niệm được hiện thực thành cấu trúc dữ liệu nào, với ràng buộc bảo vệ tính đúng của dữ liệu. |
| 2.3 | Physical Schema | G | Chứng minh CSDL đang chạy khớp với thiết kế. |
| 3.1 | Core Class Design | Bắt buộc | Cho thấy code chia trách nhiệm ra sao và business rule nằm ở đâu. |
| 3.2 | Key Interactions | Bắt buộc | Cho thấy các thành phần phối hợp thế nào ở những chỗ dễ hỏng nhất, và điều gì xảy ra khi có lỗi giữa chừng. |
| 3.3 | Algorithm Design | Có điều kiện | Mô tả thuật toán một lần, đủ rõ để người khác cài đặt lại và để phần nghiên cứu dẫn chiếu. |
| 3.4 | Interface / API Contract | G | Mô tả giao diện giữa các khối một cách chính xác và luôn khớp code. |
| 3.5 | UI Design | Bắt buộc | Cho thấy giao diện nhất quán và xử lý đủ các trạng thái, không chỉ màn hình đẹp. |
| 3.6 | AI Component Design | Có điều kiện | Thiết kế phần AI như một thành phần có thể hỏng, được giám sát và có phương án dự phòng. |
| 4 | Design Traceability | Bắt buộc | Cho thấy các bản thiết kế nhất quán với nhau và với phần triển khai. |

**Sơ đồ:** UML component diagram (mục 6); UML deployment diagram (mục 7); ERD (mục 8); UML class diagram (mục 9); UML sequence diagram (mục 10); Flowchart (thuật toán, khi có) (mục 11)

**Checklist trước khi nộp:**

- [ ] Mục 1.1: mỗi khối trong component diagram là thứ chạy riêng, có trách nhiệm, công nghệ, giao thức và đồng bộ hay bất đồng bộ; người dùng và hệ thống ngoài khớp Context diagram.
- [ ] Mục 1.2: deployment diagram khớp cách triển khai thật và hướng dẫn cài đặt ở Report 6 mục 2.
- [ ] Mục 1.4 và 1.5: công nghệ và phiên bản khớp mã nguồn; cấu trúc package sinh từ mã nguồn, ghi công cụ và ngày sinh.
- [ ] Mục 2.1: ERD khái niệm không có kiểu dữ liệu, khóa vật lý hay bảng trung gian; bản số đọc được thành câu nghiệp vụ.
- [ ] Mục 2.2 và 2.3: mỗi thực thể khái niệm có bảng; có PK, FK, UNIQUE và ràng buộc từ BR; khác biệt giữa schema thật và ERD logic được giải thích.
- [ ] Mục 3.1: class diagram cho miền nghiệp vụ lõi, tên khớp code, ghi BR được hiện thực ở class nào; không phải bản sao ERD.
- [ ] Mục 3.2: 3–5 sequence diagram cho tương tác rủi ro nhất; message là tên hàm hoặc API thật; có nhánh alt cho BR và lỗi.
- [ ] Mục 3.3 (khi có): có bài toán, pseudocode đánh số dòng, độ phức tạp và cách xử lý khi đầu vào xấu hoặc thuật toán thất bại; flowchart khớp pseudocode.
- [ ] Mục 3.4–3.6: bảng endpoint có FR và quyền, kèm link đặc tả sinh tự động; màn hình có mã UI-xx khớp Report 3 và có trạng thái empty, loading, error; phần AI có guardrail và fallback.
- [ ] Mục 4: ma trận mở rộng từ Report 3 mục 9 với cột Class/Service và Entity; ô trống được giải thích.

### R5 · Test Documentation

- **Đầu ra 29110:** Test Cases and Test Procedures; Test Report; Validation Results; Traceability Record (hoàn thiện)
- **Ghi chú:** Không còn chương Test Strategy và Test Plan riêng; test level và kỹ thuật ISTQB ghi trên từng test case. Test case gắn với từng mục của Review 2 Commitment và nằm trong hai workbook Excel nộp kèm.
- **Trọng tâm:** Test case gắn với mục cam kết, có level và kỹ thuật ISTQB; số liệu lấy từ lần chạy có phiên bản và link; bảng ngưỡng Hội đồng 1.1; ma trận truy vết hoàn chỉnh.

Report 5 gồm Test Cases and Test Procedures, Test Report và Validation Results theo 29110. Không có chương Test Strategy hay Test Plan riêng; kiến thức ISTQB được áp dụng trực tiếp trên từng test case qua hai cột bắt buộc: test level và kỹ thuật thiết kế. Test case và kết quả từng lần chạy ghi trong hai workbook Excel nộp kèm: Test Cases là sổ đăng ký mọi test case đã cam kết trong Review 2 Commitment, Unit Test là thiết kế test mức component; report Word trình bày test case trọng tâm và bảng tổng hợp. Số test case tối thiểu, các loại kiểm thử bắt buộc và ngưỡng dùng tại Hội đồng 1.1 nằm ở trang Testing. Số liệu test tự động lấy từ CI hoặc công cụ; kết quả test thủ công ghi theo từng vòng trong workbook, có ngày chạy và người chạy.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1 | Test Environment & Test Data | Bắt buộc | Cho người khác chạy lại được các test trong cùng điều kiện; nêu level và loại kiểm thử áp dụng. |
| 2 | Test Cases & Test Procedures | Bắt buộc | Chứng minh các yêu cầu và business rule quan trọng được kiểm tra có hệ thống, bằng kỹ thuật phù hợp. |
| 3 | Test Report | Bắt buộc | Cho biết kết quả kiểm thử thật so với các ngưỡng đã cam kết và mức sẵn sàng phát hành. |
| 4 | Defect Summary | Bắt buộc | Minh bạch về lỗi đã tìm thấy, đã sửa và còn mở. |
| 5 | Non-Functional Test Results | Có điều kiện | Chứng minh từng NFR đạt hay không đạt, bằng đúng cách đo đã cam kết. |
| 6 | Validation Results | Bắt buộc | Chứng minh sản phẩm dùng được với người dùng thật hoặc đại diện, và đối chiếu với mục tiêu dự án. |
| 7 | Coverage & Traceability Matrix | Bắt buộc | Hoàn thiện ma trận truy vết: mọi BR, mọi chuyển trạng thái và mọi FR mức Must đều có test và có kết quả. |

**Checklist trước khi nộp:**

- [ ] Mục 1: môi trường, công cụ và phiên bản; level và loại kiểm thử áp dụng; lệnh chạy toàn bộ test; cách tạo và reset dữ liệu test; không dùng dữ liệu cá nhân thật; phạm vi không test có lý do.
- [ ] Mục 2: mỗi test case có TC ID, một mục cam kết (Covers), loại, test level, kỹ thuật thiết kế và một owner; TC ID trong report khớp workbook Test Cases.
- [ ] Mục 2: kỹ thuật thiết kế đúng loại điều kiện (boundary value, equivalence partitioning, decision table, state transition, use case testing); test do AI sinh đã rà soát.
- [ ] Mục 2: sheet Commitment cho thấy mục nào đã đủ test: mỗi tính năng bắt buộc có 7 test (3 unit test cho quy tắc, 2 API test cho dữ liệu sai và phân quyền, 2 system test cho luồng chính và một luồng thay thế), mỗi main workflow có test end-to-end, mỗi chuyển trạng thái (kể cả không hợp lệ) và mỗi NFR có test; mục còn thiếu test được nêu lý do.
- [ ] Mục 2: workbook Unit Test có một sheet cho mỗi hàm hiện thực BR, chuyển trạng thái hoặc thuật toán, đủ case normal, boundary và abnormal; vòng chạy cũ trong workbook được giữ lại, không ghi đè.
- [ ] Hai workbook nộp kèm report và lưu trong repo; sheet Cover ghi phiên bản phần mềm được test và ngày phát hành tài liệu.
- [ ] Mục 3: bảng ngưỡng lấy từ sheet Test Statistics và nêu lần chạy (sheet Test Runs) có ngày, phiên bản và link CI; số liệu khớp Completion Report; test fail còn lại có lý do; kết luận so với mục tiêu chất lượng ở Report 2 mục 1.
- [ ] Mục 3: số test case không thấp hơn con số cam kết; ít nhất 75% test case đạt; ít nhất 75% tính năng bắt buộc có test luồng chính đạt; từ 50% test case chạy tự động trong CI; số use case hoàn thành đạt điều kiện của syllabus (từ 75% use case đã nộp ở Report 3 và từ 20 use case).
- [ ] Mục 4: mức nghiêm trọng định nghĩa một lần (Critical là lỗi show-stopper khiến người dùng không hoàn thành được use case; Major là lỗi logic rõ ràng; Minor; Cosmetic); defect còn mở có tác động và lý do chấp nhận; không quá 1 defect Critical và không quá 3 defect Major đang mở.
- [ ] Mục 5: mọi NFR có ngưỡng ở Report 3 mục 7 đều có kết quả; điều kiện đo khớp Report 3 hoặc nêu rõ khác biệt; không đạt thì ghi không đạt.
- [ ] Mục 6: kết quả từng kịch bản demo chính và ngoại lệ trên staging, kèm minh chứng; người tham gia, kịch bản và kết quả so với OBJ-xx của Report 1, có số liệu hoặc trích dẫn phản hồi.
- [ ] Mục 7: ma trận có cột TC và kết quả, khớp sheet Commitment; bao phủ tính theo số điều kiện được kiểm, không theo số test; ô trống được giải thích.

### R6 · Software User Guides

- **Đầu ra 29110:** Software Configuration; Product Operation Guide; Software User Documentation
- **Ghi chú:** Người ngoài nhóm chỉ với Report 6 và repo phải dựng lại và chạy được các workflow lõi.
- **Trọng tâm:** Hướng dẫn theo workflow; người ngoài nhóm dựng lại được sản phẩm chỉ với Report 6 và repo.

Report 6 gồm Software Configuration, Product Operation Guide và Software User Documentation theo 29110. Tiêu chuẩn đạt: một người ngoài nhóm, chỉ với Report 6 và repo, dựng lại được sản phẩm và chạy được các workflow lõi. Report 6 không có diagram bắt buộc.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| 1 | Deliverable Package | Bắt buộc | Liệt kê chính xác những gì được bàn giao trong bản phát hành cuối. |
| 2 | Installation & Configuration | Bắt buộc | Giúp người khác cài đặt và cấu hình hệ thống từ đầu dựa trên tài liệu bàn giao. |
| 3 | User Documentation by Workflow | Bắt buộc | Hướng dẫn người dùng hoàn thành công việc, không phải mô tả từng menu. |
| 4 | Operation & Maintenance | Có điều kiện | Giúp người vận hành giữ hệ thống chạy ổn sau khi nhóm bàn giao. |
| 5 | Troubleshooting | O | Ghi các lỗi thường gặp và cách xử lý. |

**Checklist trước khi nộp:**

- [ ] Mục 1: mọi artefact có phiên bản hoặc tag và link mở được với tài khoản GVHD và hội đồng; tag trùng với bản dùng khi bảo vệ.
- [ ] Mục 2: có yêu cầu hệ thống và các bước cài đặt đánh số kèm lệnh chạy được; không dùng ảnh chụp terminal thay cho lệnh.
- [ ] Mục 2: biến môi trường có giải thích, không ghi giá trị bí mật; có tài khoản demo theo actor, seed data và script reset.
- [ ] Mục 2: có cách kiểm tra cài đặt thành công; đã thử trên máy sạch và ghi ngày thử.
- [ ] Mục 2 khớp deployment diagram ở Report 4 mục 1.2.
- [ ] Mục 3: mỗi workflow lõi WF-xx có một mục: ai dùng, khi nào dùng, các bước, kết quả mong đợi, lỗi thường gặp và cách xử lý.
- [ ] Mục 3: viết bằng ngôn ngữ người dùng; ảnh màn hình dùng dữ liệu demo.
- [ ] Mục 4 (khi có): giám sát, sao lưu và khôi phục, cập nhật phiên bản hoặc model.
- [ ] Mục 5 (khi có): lỗi lấy từ lỗi thật nhóm đã gặp khi cài đặt và demo.

### R7 · Final Report và Software Product

- **Đầu ra 29110:** Không có trong 29110; Acceptance Record khi có khách hàng tham gia nghiệm thu
- **Ghi chú:** Tổng hợp phiên bản cuối Report 1–6, thêm Abstract và chương tổng kết; không vẽ diagram mới.
- **Trọng tâm:** Abstract có số đo, chương IV nghiên cứu, chương VIII đối chiếu mục tiêu và khai báo AI.

Final Report tổng hợp phiên bản cuối của Report 1–6 và thêm phần tổng kết; không viết lại nội dung. 29110 không có Final Report; đây là yêu cầu học thuật của học phần. Software Product được chấm trực tiếp trên repo, bản chạy và demo, chiếm 35% điểm.

| Mục | Tên mục | Bắt buộc | Mục tiêu |
|---|---|---|---|
| – | Abstract | Bắt buộc | Cho người đọc nắm toàn bộ dự án trong nửa trang. |
| – | Definitions & Acronyms | Bắt buộc | Hợp nhất bảng thuật ngữ và viết tắt từ R3 mục 1. |
| – | Acknowledgement | O | Tùy nhóm. |
| I–III | Bản cuối R1, R2, R3 | Bắt buộc | Đưa bản đã cập nhật cuối cùng của từng report vào đúng thứ tự: I Introduction, II PMP, III SRS, V SDD, VI Testing, VII User Guides. |
| V–VII | Bản cuối R4, R5, R6 | Bắt buộc | Đưa bản đã cập nhật cuối cùng của từng report vào đúng thứ tự: I Introduction, II PMP, III SRS, V SDD, VI Testing, VII User Guides. |
| VIII.1 | Achievements vs Objectives | Bắt buộc | Đối chiếu từng cam kết ở đầu dự án với kết quả thực tế. |
| VIII.2 | Limitations & Future Work | Bắt buộc | Ghi rõ những gì chưa đạt, vì sao, và hướng phát triển. |
| VIII.3 | AI Usage Statement | Bắt buộc | Khai báo cuối cùng về việc dùng AI, đối chiếu với chính sách ở R2 mục 8. |
| VIII.4 | Individual Contribution | G | Đóng góp của từng thành viên, lấy từ lịch sử commit, PR và issue. |
| VIII.5 | Acceptance Record | Có điều kiện | Biên bản nghiệm thu khi có khách hàng tham gia nghiệm thu. |
| – | References | Bắt buộc | Danh mục tài liệu tham khảo của toàn report. |

**Checklist trước khi nộp:**

- [ ] Mọi mục đã cập nhật theo sản phẩm cuối; nội dung của tính năng đã bỏ đã xóa.
- [ ] Record of Changes của từng report đã bỏ; hình và bảng đánh số lại xuyên suốt; mọi tham chiếu chéo trỏ đúng chỗ.
- [ ] Chương IV: phần 6 trả lời đúng câu hỏi ở phần 1, kể cả khi kết quả không tốt hơn baseline; không phóng đại phạm vi áp dụng.
- [ ] VIII.1: mỗi OBJ-xx có kết quả đo, đánh giá Đạt / Một phần / Không đạt và link minh chứng; mục tiêu không đạt có lý do.
- [ ] VIII.2: 2–3 giới hạn có tác động thật, mỗi giới hạn nối với kết quả test hoặc VIII.1, có bước tiếp theo cụ thể.
- [ ] VIII.3: khai báo AI theo phần việc, có người kiểm chứng và điểm khác với chính sách ban đầu.
- [ ] VIII.4: bảng đóng góp sinh từ repo và issue tracker, ghi công cụ và ngày lấy số liệu.
- [ ] References: chỉ gồm tài liệu đã trích, theo một kiểu trích dẫn thống nhất.
- [ ] Software Product: tag trùng bản bảo vệ; bản chạy dùng đúng dữ liệu demo mô tả ở chương VII.

**14 điểm nhất quán của R7:**

1. Mỗi mã định danh (PB, OBJ, WF, BR, UC, FR, NFR, UI, ADR, TC) giữ một nghĩa, không trùng và không đổi tên giữa các chương.
2. Bảng thuật ngữ hợp nhất khớp chương III mục 1; mỗi thuật ngữ dùng một nghĩa trong toàn report.
3. Phạm vi và workflow lõi ở chương I khớp use case và FR ở chương III, hướng dẫn theo workflow ở chương VII và kịch bản demo.
4. Deliverables ở chương I mục 7 và chương II mục 10 khớp gói bàn giao ở chương VII mục 1.
5. Mọi OBJ-xx ở chương I có mặt trong VIII.1; kết quả ở VIII.1 khớp Validation Results ở chương VI và số liệu trong Abstract.
6. Ngưỡng và điều kiện đo của NFR ở chương III khớp kết quả đo ở chương VI.
7. External Interfaces ở chương III khớp Context diagram ở chương I và hệ thống ngoài trong component diagram ở chương V.
8. State machine ở chương III khớp cột status trong ERD logic, phương thức chuyển trạng thái trong class diagram ở chương V và test chuyển trạng thái ở chương VI.
9. Screen flow và danh sách UI-xx ở chương III khớp UI Design ở chương V và ảnh màn hình ở chương VII.
10. Mỗi nhánh alt trong sequence diagram ở chương V có test case ở chương VI.
11. Deployment diagram ở chương V khớp hướng dẫn cài đặt ở chương VII; technology stack ở chương V khớp công cụ ở chương II và mã nguồn.
12. Kết luận ở chương IV khớp ADR ở chương V và test case của phương án được chọn ở chương VI. *(phần dính chương IV nghiên cứu: không áp dụng, đề tài không làm nghiên cứu)*
13. Khai báo AI ở VIII.3 khớp chính sách ở chương II mục 8 và rủi ro do AI ở chương II mục 6.
14. Ma trận truy vết ở chương VI đi đủ BR → UC → FR → UI → Class/Service → Entity → TC; ô trống đều được giải thích.

## Diagram

Bộ tài liệu vận dụng cách tiếp cận theo góc nhìn kiến trúc của ISO/IEC/IEEE 42010 để xác định người đọc và mục đích của các sơ đồ kiến trúc. Template quy định câu hỏi diagram phải trả lời và giới hạn số lượng, để mỗi sơ đồ có mục đích rõ ràng và tránh trùng lặp. Chỉ dùng ký pháp đã học: UML, ERD và flowchart; mặc định vẽ bằng Mermaid hoặc PlantUML, nguồn lưu trong repo.

Hội đồng chấm diagram theo 6 tiêu chí, mỗi tiêu chí 0–2 điểm: đúng câu hỏi và vai trò, đúng ký pháp, đầy đủ, nhất quán với code, dễ đọc, minh bạch và giải thích được. Dưới 8/12 hoặc có tiêu chí 0 điểm thì phải sửa. Thang này hỗ trợ GVHD, không thay phiếu chấm chính thức.

### Danh mục diagram

| Diagram | Vẽ cho ai | Câu hỏi phải trả lời | Vị trí sử dụng | Report (T = tạo, D = dẫn lại, G = gộp vào R7) |
|---|---|---|---|---|
| Context diagram | Stakeholder, hệ thống ngoài | Hệ thống trao đổi dữ liệu gì với ai? | R1 mục 3; dẫn lại ở R3 mục 1 | R1:T, R3:D, R7:G |
| Gantt chart | Trưởng nhóm, GVHD | Mỗi iteration giao gì, mốc nộp nào? | R2 mục 3 | R2:T, R7:G |
| UML use case diagram | Actor và mục tiêu | Mỗi actor đạt được gì qua hệ thống? | R3 mục 4.2 | R3:T, R7:G |
| UML activity diagram (luồng nghiệp vụ, có swimlane) | Actor nghiệp vụ | Ai làm gì, rẽ nhánh theo BR nào? | R3 mục 4.1 | R3:T, R7:G |
| UML state machine diagram | Thực thể nghiệp vụ | Chuyển trạng thái nào hợp lệ, chuyển nào bị cấm? | R3 mục 4.4; dẫn lại ở R4 và R5 | R3:T, R4:D, R5:D, R7:G |
| Screen flow | Người dùng theo vai trò | Đi từ màn hình nào đến màn hình nào để xong việc? | R3 mục 5 | R3:T, R4:D, R7:G |
| UML component diagram | Người thiết kế kiến trúc | Hệ thống gồm thành phần nào, giao tiếp ra sao? | R4 mục 1.1 | R4:T, R7:G |
| UML deployment diagram | Người vận hành | Thành phần nào chạy ở đâu? | R4 mục 1.2; dẫn lại ở R6 | R4:T, R6:D, R7:G |
| ERD | Người thiết kế dữ liệu | Có những thực thể và quan hệ nào, khóa và ràng buộc gì? | R4 mục 2.1–2.2 | R4:T, R7:G |
| UML class diagram | Lập trình viên | Business rule nằm ở class nào? | R4 mục 3.1 | R4:T, R7:G |
| UML sequence diagram | Lập trình viên, tester tích hợp | Các thành phần phối hợp ra sao, lỗi giữa chừng thì sao? | R4 mục 3.2; dẫn lại ở R5 | R4:T, R5:D, R7:G |
| Flowchart (thuật toán) | Lập trình viên | Thuật toán xử lý theo các bước nào? | R4 mục 3.3, khi có thuật toán | R4:T, R7:G |

### Checklist chung cho mọi diagram (DG_COMMON)

- [ ] Viết được một câu: diagram trả lời câu hỏi gì, cho ai.
- [ ] Mọi phần tử có trong dữ liệu đầu vào hoặc mã nguồn; tên trùng với code.
- [ ] Có nhánh lỗi, nhánh BR, hoặc chuyển bị cấm khi loại diagram yêu cầu.
- [ ] Đã đối chiếu với các cặp nhất quán trong danh mục diagram.
- [ ] Chú thích dưới hình là một câu kết luận.
- [ ] File nguồn nằm trong /docs/diagrams và đã qua review pull request.
- [ ] Việc dùng AI đã ghi vào Report 2 mục 8.

### Chi tiết từng diagram

#### Context diagram

- **Câu hỏi:** Hệ thống trao đổi dữ liệu gì với ai?
- **Vị trí:** R1 mục 3; dẫn lại ở R3 mục 1
- **Vẽ cho ai:** Stakeholder, hệ thống ngoài
- **Ký pháp:** context diagram kiểu Wiegers (hệ thống là một hình duy nhất ở giữa, hình tròn hoặc hình chữ nhật; thực thể ngoài đặt xung quanh).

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

- **Phải có:** mọi actor người dùng, hệ thống ngoài và thiết bị; mũi tên ghi loại dữ liệu và chiều trao đổi.
- **Tránh:** vẽ module bên trong hệ thống; ghi thao tác ("click", "login") thay cho dữ liệu; bỏ sót cổng thanh toán, dịch vụ email, dịch vụ AI bên ngoài.
- **Nhất quán với:** bảng actor (Report 3 mục 2), External Interfaces (Report 3 mục 6), UML component diagram (Report 4 mục 1.1). Mỗi mũi tên phải có một dòng trong External Interfaces.
- **Công cụ:** PlantUML (hình mẫu dưới đây), Mermaid flowchart, draw.io.
- **Tham khảo:** Wiegers, Software Requirements, chương về business requirements (context diagram, ecosystem map); ISO/IEC/IEEE 29148.

**Checklist riêng:**

- [ ] Không có hình nào bên trong hệ thống.
- [ ] Mỗi mũi tên là danh từ chỉ dữ liệu, không phải động từ chỉ thao tác.
- [ ] Đủ các bên trao đổi dữ liệu, kể cả dịch vụ hay bị sót (email, SMS, thanh toán, bản đồ, dịch vụ AI).
- [ ] Nhất quán với: bảng actor (Report 3 mục 2), External Interfaces (Report 3 mục 6), UML component diagram (Report 4 mục 1.1). Mỗi mũi tên phải có một dòng trong External Interfaces.

**Chú thích hình mẫu (PRMS):** PRMS trao đổi dữ liệu với bốn vai trò người dùng, nhận danh tính từ SSO và gửi thông báo qua dịch vụ email; mỗi chiều dữ liệu là một mũi tên.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' Context diagram (Wiegers): the system is one bubble, external entities are rectangles,
' every arrow is a data flow named with a noun. No internal part of PRMS appears.
!pragma layout smetana
!include style.iuml
left to right direction
title Context diagram – PRMS

rectangle "Employee" as E
rectangle "Manager" as M
rectangle "Company SSO\n(external system)" as SSO
usecase "**PRMS**\nPurchase Request\nManagement System" as S
rectangle "Accountant" as A
rectangle "System Admin" as AD
rectangle "Email Service\n(external system)" as MAIL

E --> S : purchase request, cancellation
E <-- S : request status, duplicate warning
M --> S : approval decision, rejection reason
M <-- S : requests awaiting approval
SSO --> S : user identity, department
S --> A : requests awaiting budget check, spending report
S <-- A : budget decision
S --> AD : user and budget lists
S <-- AD : user roles, department budgets
S --> MAIL : notification messages
@enduml
```

#### Gantt chart

- **Câu hỏi:** Mỗi iteration giao gì, mốc nộp nào?
- **Vị trí:** R2 mục 3
- **Vẽ cho ai:** Trưởng nhóm, GVHD
- **Ký pháp:** Gantt hoặc roadmap theo iteration, mốc là hình thoi.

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

- **Phải có:** trục thời gian theo tuần; mỗi iteration có mục tiêu demo; các mốc nộp report; mốc GVHD xác nhận phần 1–4 của Research Component Report khi nhóm có phần nghiên cứu.
- **Tránh:** chia theo pha (Analysis, Design, Coding, Testing) thay cho chia theo thứ demo được; Gantt chi tiết tới từng task.
- **Nhất quán với:** bảng iteration (Report 2 mục 3), Work Packages (Report 1 mục 8), Progress Status Records (Report 2 mục 11).
- **Công cụ:** PlantUML gantt (hình mẫu dưới đây), Mermaid gantt, công cụ quản lý dự án (GitHub Projects, Jira).
- **Tham khảo:** ISO/IEC 29110 (Project Plan, lịch); ISO/IEC/IEEE 16326; Student Guide (mốc nộp).

**Checklist riêng:**

- [ ] Mỗi workflow lõi chạy được ở một iteration cụ thể.
- [ ] Không có iteration tên là một pha.
- [ ] Có mốc nộp report và mốc GVHD xác nhận phần nghiên cứu.
- [ ] Nhất quán với: bảng iteration (Report 2 mục 3), Work Packages (Report 1 mục 8), Progress Status Records (Report 2 mục 11).

**Chú thích hình mẫu (PRMS):** Bốn iteration, mỗi iteration kết thúc bằng một demo; các mốc nộp Report 1–7 và mốc GVHD xác nhận phần nghiên cứu.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startgantt
' Gantt chart by iteration. Each bar is an iteration named after what can be demonstrated;
' each diamond is a milestone (a demo, a report deadline, a supervisor confirmation).
!include style.iuml
title Gantt chart – PRMS iterations and milestones (14 weeks)
printscale weekly
Project starts 2026-09-07

[It1 – Employee submits a request (WF-01)] as [I1] lasts 3 weeks
[It2 – Manager approves or rejects (WF-02)] as [I2] lasts 3 weeks
[It3 – Budget check and reminders (WF-02)] as [I3] lasts 3 weeks
[It4 – Spending report (WF-03)] as [I4] lasts 3 weeks
[Stabilise, acceptance test, release] as [I5] lasts 2 weeks
[I2] starts at [I1]'s end
[I3] starts at [I2]'s end
[I4] starts at [I3]'s end
[I5] starts at [I4]'s end

-- Demos --
[Demo 1: WF-01] happens at [I1]'s end
[Demo 2: WF-02 approval] happens at [I2]'s end
[Demo 3: WF-02 budget check] happens at [I3]'s end
[Demo 4: WF-03] happens at [I4]'s end

-- Report deadlines --
[Report 1] happens 2026-09-18
[Report 2] happens 2026-09-25
[Report 3] happens 2026-10-09
[Research parts 1–4 confirmed by supervisor] happens 2026-10-09
[Report 4] happens 2026-10-16
[Report 5] happens 2026-11-20
[Report 6] happens 2026-12-04
[Report 7] happens 2026-12-11
@endgantt
```

#### UML use case diagram

- **Câu hỏi:** Mỗi actor đạt được gì qua hệ thống?
- **Vị trí:** R3 mục 4.2
- **Vẽ cho ai:** Actor và mục tiêu
- **Ký pháp:** UML use case diagram.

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

- **Phải có:** ranh giới hệ thống; tên UC là động từ cộng tân ngữ theo góc nhìn actor; mã UC-xx; actor hệ thống ngoài và tác nhân thời gian nếu có.
- **Tránh:** tách UC theo thao tác CRUD (Add, Edit, Delete thành 3 UC); lạm dụng include và extend; một sơ đồ có trên 20 UC.
- **Nhất quán với:** bảng actor (Report 3 mục 2), bảng FR (mỗi FR mức Must thuộc một UC), ma trận truy vết.
- **Công cụ:** PlantUML (hình mẫu dưới đây; Mermaid chưa hỗ trợ use case diagram), StarUML, draw.io.
- **Tham khảo:** UML 2.5.1, phần UseCases; Wiegers, chương về user requirements (use cases).

**Checklist riêng:**

- [ ] Mũi tên include chỉ từ UC cơ sở tới UC được include; extend chỉ từ UC mở rộng tới UC cơ sở.
- [ ] Không có UC "Login" đứng riêng trừ khi đăng nhập là mục tiêu nghiệp vụ.
- [ ] Không tách UC theo thao tác CRUD; tách sơ đồ theo phân hệ khi trên 15–20 UC.
- [ ] Nhất quán với: bảng actor (Report 3 mục 2), bảng FR (mỗi FR mức Must thuộc một UC), ma trận truy vết.

**Chú thích hình mẫu (PRMS):** Use case của PRMS theo từng actor, có một ví dụ «include» (Notify requester) và một ví dụ «extend» (Warn about possible duplicate).

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML use case diagram. Actors are outside the system boundary; an association is a plain line.
' <<include>> points from the base use case to the included one;
' <<extend>> points from the extending use case to the base one.
!pragma layout smetana
!include style.iuml
left to right direction
title UML use case diagram – PRMS release 1.0

actor Employee
actor Manager
actor Accountant
actor "System Admin" as Admin
actor "Scheduler\n<<time>>" as Scheduler
actor "Email Service\n<<system>>" as Mail

rectangle PRMS {
  usecase "UC-01 Submit purchase request" as UC1
  usecase "UC-05 Track own requests" as UC5
  usecase "UC-02 Approve or reject request" as UC2
  usecase "UC-03 Check budget" as UC3
  usecase "UC-04 View spending report" as UC4
  usecase "UC-06 Manage users and budgets" as UC6
  usecase "UC-07 Remind overdue approvals" as UC7
  usecase "UC-08 Notify requester" as UC8
  usecase "UC-09 Warn about possible duplicate" as UC9
}

Employee -- UC1
Employee -- UC5
Manager -- UC2
Accountant -- UC3
Accountant -- UC4
Admin -- UC6
Scheduler -- UC7
UC8 -- Mail
UC7 -- Mail

UC2 ..> UC8 : <<include>>
UC3 ..> UC8 : <<include>>
UC9 ..> UC1 : <<extend>>
@enduml
```

#### UML activity diagram (luồng nghiệp vụ, có swimlane)

- **Câu hỏi:** Ai làm gì, rẽ nhánh theo BR nào?
- **Vị trí:** R3 mục 4.1
- **Vẽ cho ai:** Actor nghiệp vụ
- **Ký pháp:** UML activity diagram có partition (swimlane).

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

- **Phải có:** trigger bắt đầu và kết quả kết thúc; mã BR tại mọi điểm rẽ; nhánh ngoại lệ quan trọng; chỗ chuyển giao giữa các actor.
- **Tránh:** vẽ các cú click thay cho việc nghiệp vụ; vẽ riêng một luồng cho mỗi màn hình; chỉ có happy path.
- **Nhất quán với:** use case (Report 3 mục 4.2), state machine (các bước làm đổi trạng thái thực thể), workflow WF-xx (Report 1, Report 6).
- **Công cụ:** PlantUML activity (hình mẫu dưới đây), draw.io, Mermaid flowchart với subgraph.
- **Tham khảo:** UML 2.5.1, phần Activities; Wiegers, chương về analysis models (swimlane diagram).

**Checklist riêng:**

- [ ] Mỗi gateway có mã BR và đủ nhánh ra.
- [ ] Mọi luồng đều tới được một điểm kết thúc.
- [ ] Không có bước là thao tác giao diện.
- [ ] Nhất quán với: use case (Report 3 mục 4.2), state machine (các bước làm đổi trạng thái thực thể), workflow WF-xx (Report 1, Report 6).

**Chú thích hình mẫu (PRMS):** WF-02: quản lý duyệt hoặc từ chối; yêu cầu từ 50 triệu đồng chuyển kế toán kiểm tra ngân sách; mọi nhánh đều tới một điểm kết thúc.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML activity diagram with partitions (swimlanes). One lane per actor and one for the system.
' A decision node is a diamond; guards are written in square brackets on its outgoing flows.
' Every flow reaches an activity final node.
!include style.iuml
title UML activity diagram – WF-02 Approve or reject request

|Manager|
start
:Open a submitted request\nfrom the approval queue;
:Review items and total;
if (Decision?) then ([reject])
  :Give a rejection reason of\nat least 10 characters (BR-03);
  |PRMS|
  :Set status to Rejected;
  :Notify the requester;
  stop
else ([approve])
endif
|Manager|
:Confirm the approval;
|PRMS|
if (Approver is the requester? (BR-01)) then ([yes])
  :Refuse the approval\nwith message MSG-07;
  stop
else ([no])
endif
if (Total >= 50,000,000 VND? (BR-02)) then ([yes])
  :Set status to PendingBudgetCheck;
  :Notify the accountant;
  |Accountant|
  :Check the department budget;
  if (Budget covers the request?) then ([no])
    |PRMS|
    :Set status to Rejected;
    :Notify the requester;
    stop
  else ([yes])
  endif
else ([no])
endif
|PRMS|
:Set status to Approved;
:Notify the requester;
stop
@enduml
```

#### UML state machine diagram

- **Câu hỏi:** Chuyển trạng thái nào hợp lệ, chuyển nào bị cấm?
- **Vị trí:** R3 mục 4.4; dẫn lại ở R4 và R5
- **Vẽ cho ai:** Thực thể nghiệp vụ
- **Ký pháp:** UML state machine (event [guard] / action).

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

- **Phải có:** trạng thái đầu và trạng thái kết thúc; mọi trạng thái có trong code; bảng các chuyển bị cấm quan trọng đi kèm.
- **Tránh:** trạng thái giao diện (loading, editing); vẽ cho mỗi màn hình; dùng nhiều cờ boolean thay cho một trường trạng thái.
- **Nhất quán với:** BR (guard), trường status trong ERD (mức logic) (Report 4 mục 2.2), phương thức của entity trong class diagram, test case state transition (Report 5).
- **Công cụ:** PlantUML (hình mẫu dưới đây), Mermaid stateDiagram-v2.
- **Tham khảo:** UML 2.5.1, phần StateMachines; Wiegers, chương về analysis models (state-transition diagram); ISTQB CTFL, state transition testing.

**Checklist riêng:**

- [ ] Mọi trạng thái đều tới được từ trạng thái đầu.
- [ ] Không có trạng thái "kẹt" ngoài trạng thái kết thúc.
- [ ] Tên trạng thái trùng giá trị enum trong code; guard ghi mã BR.
- [ ] Nhất quán với: BR (guard), trường status trong ERD (mức logic) (Report 4 mục 2.2), phương thức của entity trong class diagram, test case state transition (Report 5).

**Chú thích hình mẫu (PRMS):** Vòng đời của PurchaseRequest; guard ghi BR-01, BR-02, BR-03; Rejected, Cancelled và Closed đều dẫn tới trạng thái kết thúc.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML state machine diagram. Transition label: event [guard] / action.
' State names are the values of the enum RequestStatus in the code.
!pragma layout smetana
!include style.iuml
hide empty description
title UML state machine diagram – PurchaseRequest

[*] --> Draft : create
Draft --> Submitted : submit [at least one item]
Draft --> Cancelled : cancel
Submitted --> Cancelled : cancel
Submitted --> Approved : approve [not own request (BR-01)\nand total < 50,000,000]\n/ notify requester
Submitted --> PendingBudgetCheck : approve [not own request (BR-01)\nand total >= 50,000,000 (BR-02)]\n/ notify accountant
Submitted --> Rejected : reject [reason has at least\n10 characters (BR-03)]\n/ notify requester
PendingBudgetCheck --> Approved : confirmBudget\n[budget covers total]\n/ notify requester
PendingBudgetCheck --> Rejected : rejectBudget\n[budget does not cover total]\n/ notify requester
Approved --> Closed : close [goods received]
Rejected --> [*]
Cancelled --> [*]
Closed --> [*]
@enduml
```

#### Screen flow

- **Câu hỏi:** Đi từ màn hình nào đến màn hình nào để xong việc?
- **Vị trí:** R3 mục 5
- **Vẽ cho ai:** Người dùng theo vai trò
- **Ký pháp:** dialog map của Wiegers hoặc sitemap dạng cây.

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

- **Phải có:** mã UI-xx; popup hoặc dialog phân biệt với màn hình; điểm vào (login, deep link).
- **Tránh:** dán ảnh từng màn hình thay cho sơ đồ; màn hình không gắn FR nào.
- **Nhất quán với:** danh sách UI-xx (Report 3 mục 5), ma trận phân quyền (Report 3 mục 4.3), UI Design (Report 4 mục 3.5), prototype Figma.
- **Công cụ:** PlantUML state diagram dùng làm dialog map (hình mẫu dưới đây), Mermaid flowchart, Figma (user flow), draw.io.
- **Tham khảo:** Wiegers, chương về analysis models (dialog map) và chương về prototyping.

**Checklist riêng:**

- [ ] Mỗi màn hình gắn ít nhất một FR.
- [ ] Vai trò không có quyền thì không có đường tới màn hình đó (khớp ma trận phân quyền).
- [ ] Mọi màn hình tới được từ điểm vào; popup phân biệt với màn hình.
- [ ] Nhất quán với: danh sách UI-xx (Report 3 mục 5), ma trận phân quyền (Report 3 mục 4.3), UI Design (Report 4 mục 3.5), prototype Figma.

**Chú thích hình mẫu (PRMS):** Luồng màn hình của PRMS theo mã UI: điểm vào, điều hướng theo vai trò và dialog nhập lý do từ chối.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' Screen flow as a dialog map (Wiegers): each box is a screen, each arrow is a navigation
' named after the user action. A dialog has a dashed border and the stereotype <<dialog>>.
' Guards in square brackets show the role.
!pragma layout smetana
!include style.iuml
hide empty description
title Screen flow – PRMS (dialog map with UI codes)

state "UI-00 Login" as UI00
state "UI-01 My requests" as UI01
state "UI-02 New request" as UI02
state "UI-03 Request detail (own)" as UI03
state "UI-04 Approval queue" as UI04
state "UI-05 Request detail (approval)" as UI05
state "UI-05a Reject reason (dialog)" as UI05a #line.dashed
state "UI-06 Budget check" as UI06
state "UI-07 Spending report" as UI07
state "UI-08 Users and budgets" as UI08

[*] --> UI00 : open application
[*] --> UI05 : link in notification email\n[signed in as Manager]
UI00 --> UI01 : sign in [Employee]
UI00 --> UI04 : sign in [Manager]
UI00 --> UI06 : sign in [Accountant]
UI00 --> UI08 : sign in [System Admin]
UI01 --> UI02 : New request
UI02 --> UI01 : Submit / Save draft
UI01 --> UI03 : open a request
UI03 --> UI01 : Back
UI04 --> UI05 : open a request
UI05 --> UI04 : Approve
UI05 --> UI05a : Reject
UI05a --> UI04 : Confirm
UI05a --> UI05 : Cancel
UI06 --> UI07 : Spending report
UI07 --> UI06 : Budget check
@enduml
```

#### UML component diagram

- **Câu hỏi:** Hệ thống gồm thành phần nào, giao tiếp ra sao?
- **Vị trí:** R4 mục 1.1
- **Vẽ cho ai:** Người thiết kế kiến trúc
- **Ký pháp:** UML component diagram (component, interface, dependency).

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

- **Phải có:** ứng dụng, dịch vụ, CSDL, hàng đợi, hệ thống ngoài; mỗi khối ghi tên, công nghệ, trách nhiệm một dòng; mũi tên ghi giao thức và đồng bộ hay bất đồng bộ; ranh giới hệ thống.
- **Tránh:** vẽ thư mục code như khối; bức tường logo công nghệ; hình hạ tầng chằng chịt (để dành cho deployment).
- **Nhất quán với:** Context diagram (Report 1), Deployment (Report 4 mục 1.2), ADR (Report 4 mục 1.3), lifeline trong sequence diagram.
- **Công cụ:** PlantUML component (hình mẫu dưới đây), draw.io (bộ hình UML).
- **Tham khảo:** UML 2.5.1, phần Components; ISO/IEC/IEEE 42010:2022; ISO/IEC 29110 (Software Design, kiến trúc).

**Checklist riêng:**

- [ ] Người dùng và hệ thống ngoài khớp Context diagram.
- [ ] Mỗi component có trong repo hoặc cấu hình triển khai.
- [ ] Mũi tên ghi giao thức và đồng bộ hay bất đồng bộ.
- [ ] Nhất quán với: Context diagram (Report 1), Deployment (Report 4 mục 1.2), ADR (Report 4 mục 1.3), lifeline trong sequence diagram.

**Chú thích hình mẫu (PRMS):** Các thành phần của PRMS, interface mỗi thành phần cung cấp và giao thức giữa chúng; hàng đợi thông báo là một bảng trong cơ sở dữ liệu.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML component diagram. A component is a unit that runs on its own. A provided interface is a
' lollipop; a dashed arrow is a dependency on that interface, labelled with protocol and sync/async.
!pragma layout smetana
!include style.iuml
title UML component diagram – PRMS

actor "Employee, Manager,\nAccountant, System Admin" as User
component "Company SSO" <<external system>> as SSO
component "Email Service" <<external system>> as Mail

package "PRMS" {
  component "Web client\n(React 18)\nrequest and approval screens" as Web
  component "API service\n(Spring Boot 3)\nbusiness rules BR-01 to BR-04" as API
  component "Notification worker\n(Spring Boot 3)\nemails, reminders (BR-05)" as Worker
  database "Database\n(PostgreSQL 16)\nrequests, users, job queue table" as DB
  interface "REST API" as IRest
  interface "SQL" as ISql
}
interface "OpenID Connect" as IOidc
interface "SMTP" as ISmtp

User --> Web : uses (HTTPS)
API -up- IRest
Web ..> IRest : HTTPS, JSON (sync)
DB -up- ISql
API ..> ISql : JDBC (sync)
Worker ..> ISql : JDBC, polls job queue (async)
SSO -up- IOidc
API ..> IOidc : HTTPS (sync)
Mail -up- ISmtp
Worker ..> ISmtp : SMTP over TLS (async)
@enduml
```

#### UML deployment diagram

- **Câu hỏi:** Thành phần nào chạy ở đâu?
- **Vị trí:** R4 mục 1.2; dẫn lại ở R6
- **Vẽ cho ai:** Người vận hành
- **Ký pháp:** UML deployment diagram.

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

- **Phải có:** node (máy, VM, dịch vụ cloud, thiết bị phần cứng); artefact hoặc container trên mỗi node; cổng và giao thức; môi trường (dev, staging, production) nếu khác nhau.
- **Tránh:** lặp lại UML component diagram; vẽ hạ tầng không dùng thật.
- **Nhất quán với:** hướng dẫn cài đặt (Report 6 mục 2), file docker-compose hoặc cấu hình triển khai trong repo.
- **Công cụ:** PlantUML deployment (hình mẫu dưới đây), draw.io.
- **Tham khảo:** UML 2.5.1, phần Deployments; 42010.

**Checklist riêng:**

- [ ] Làm theo hướng dẫn cài đặt ở Report 6 thì ra đúng hình này.
- [ ] Node ghi cổng và giao thức; tách môi trường khi staging và production khác nhau.
- [ ] Nhất quán với: hướng dẫn cài đặt (Report 6 mục 2), file docker-compose hoặc cấu hình triển khai trong repo.

**Chú thích hình mẫu (PRMS):** PRMS chạy bằng Docker Compose trên một máy chủ Linux của công ty; mỗi đường nối ghi giao thức và cổng.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML deployment diagram. A node is a 3-D box: <<device>> for hardware,
' <<executionEnvironment>> for software that hosts artifacts. Artifacts are the deployed files or images.
' Each communication path is labelled with protocol and port.
!pragma layout smetana
!include style.iuml
left to right direction
title UML deployment diagram – PRMS production

node "User PC" <<device>> as PC {
  node "Web browser" <<executionEnvironment>> as Browser
}
node "Company Linux server (Ubuntu 22.04)" <<device>> as Server {
  node "Docker Compose" <<executionEnvironment>> as Docker {
    artifact "nginx: web client files, TLS" as Nginx
    artifact "api: prms-api.jar" as Api
    artifact "worker: prms-worker.jar" as Worker
    database "postgres:16\n(daily backup 01:00)" as Db
  }
}
node "Company SSO server" <<device>> as Sso
node "Company mail server" <<device>> as Mail

Browser -- Nginx : HTTPS 443
Nginx -- Api : HTTP 8080
Api -- Db : TCP 5432
Worker -- Db : TCP 5432
Api -- Sso : HTTPS 443 (OpenID Connect)
Worker -- Mail : SMTP 587 (TLS)
@enduml
```

#### ERD

- **Câu hỏi:** Có những thực thể và quan hệ nào, khóa và ràng buộc gì?
- **Vị trí:** R4 mục 2.1–2.2
- **Vẽ cho ai:** Người thiết kế dữ liệu
- **Ký pháp:** ERD (crow's foot hoặc Chen), mức khái niệm. · ERD crow's foot mức logic.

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

- **Phải có:** thực thể và quan hệ có tên; bản số và tính bắt buộc đọc được thành câu nghiệp vụ. · bảng, cột, PK, FK, UNIQUE; bảng trung gian cho quan hệ nhiều-nhiều; cột trạng thái khớp state machine.
- **Tránh:** kiểu dữ liệu, khóa vật lý, bảng trung gian; tên bảng kiểu tbl_user. · sót thực thể có ở mô hình khái niệm; một hình khổng lồ không đọc được khi in.
- **Nhất quán với:** bảng thực thể (Report 4 mục 2.1), BR chi phối quan hệ, state machine (thực thể có vòng đời). · ERD (mức khái niệm), lược đồ CSDL thật, entity trong class diagram.
- **Công cụ:** PlantUML (hai hình mẫu dưới đây), Mermaid erDiagram, dbdiagram.io (DBML), MySQL Workbench, pgModeler.
- **Tham khảo:** Wiegers, chương về data requirements; giáo trình môn Cơ sở dữ liệu. · giáo trình môn Cơ sở dữ liệu; ISO/IEC 29110 (Software Design).

**Checklist riêng:**

- [ ] Mỗi thực thể khái niệm có bảng tương ứng.
- [ ] Logical ERD khớp schema thật (so với file migration).
- [ ] ERD khái niệm không có kiểu dữ liệu; bản số đọc được thành câu nghiệp vụ.
- [ ] Nhất quán với: bảng thực thể (Report 4 mục 2.1), BR chi phối quan hệ, state machine (thực thể có vòng đời). · ERD (mức khái niệm), lược đồ CSDL thật, entity trong class diagram.

**Chú thích hình mẫu (PRMS):** Mức khái niệm: một phòng ban có nhiều nhân viên; một nhân viên tạo nhiều yêu cầu; một yêu cầu gồm ít nhất một mặt hàng và có thể có nhiều bản ghi duyệt. / Mức logic: bảng, cột, kiểu dữ liệu, khóa và ràng buộc trên PostgreSQL; cột status giữ các trạng thái của state machine.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' ERD, conceptual level, crow's foot notation. Entities and named relationships only:
' no data types, no keys, no junction tables. Read each line as a business sentence.
!pragma layout smetana
!include style.iuml
hide circle
hide members
title ERD – conceptual level (crow's foot)

entity Department
entity Employee
entity PurchaseRequest
entity RequestItem
entity ApprovalRecord

Department ||--o{ Employee : employs
Employee ||--o{ PurchaseRequest : creates
Department ||--o{ PurchaseRequest : pays for
PurchaseRequest ||--|{ RequestItem : contains
PurchaseRequest ||--o{ ApprovalRecord : receives
Employee ||--o{ ApprovalRecord : decides
@enduml

@startuml
' ERD, logical level, crow's foot notation. One box per table with columns, types and keys.
' The column status holds the states of the state machine.
!pragma layout smetana
!include style.iuml
hide circle
hide methods
title ERD – logical level (PostgreSQL 16)

entity department {
  * id : bigint <<PK>>
  --
  * name : varchar(100) <<UNIQUE>>
  * monthly_budget : numeric(14,2)
}
entity app_user {
  * id : bigint <<PK>>
  --
  * department_id : bigint <<FK>>
  * email : varchar(255) <<UNIQUE>>
  * role : varchar(20)
}
entity purchase_request {
  * id : bigint <<PK>>
  --
  * department_id : bigint <<FK>>
  * created_by : bigint <<FK>>
  * status : varchar(20)
  * total : numeric(14,2)
  submitted_at : timestamptz
}
entity request_item {
  * id : bigint <<PK>>
  --
  * request_id : bigint <<FK>>
  * description : varchar(255)
  * quantity : integer
  * unit_price : numeric(14,2)
}
entity approval_record {
  * id : bigint <<PK>>
  --
  * request_id : bigint <<FK>>
  * approver_id : bigint <<FK>>
  * decision : varchar(20)
  reason : varchar(500)
  * decided_at : timestamptz
}

department ||--o{ app_user
department ||--o{ purchase_request
app_user ||--o{ purchase_request : created_by
purchase_request ||--|{ request_item
purchase_request ||--o{ approval_record
app_user ||--o{ approval_record : approver_id

note bottom of purchase_request
  CHECK total >= 0
  CHECK status IN (Draft, Submitted, PendingBudgetCheck,
  Approved, Rejected, Cancelled, Closed)
  INDEX (status, department_id)
end note
note bottom of approval_record
  Trigger: approver_id <> created_by
  of the request (BR-01)
end note
note bottom of request_item
  CHECK quantity > 0
  CHECK unit_price >= 0
end note
@enduml
```

#### UML class diagram

- **Câu hỏi:** Business rule nằm ở class nào?
- **Vị trí:** R4 mục 3.1
- **Vẽ cho ai:** Lập trình viên
- **Ký pháp:** UML class diagram.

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

- **Phải có:** class của miền nghiệp vụ lõi; thuộc tính và phương thức quan trọng; association, composition, dependency, interface; ghi chú BR được hiện thực tại class nào.
- **Tránh:** chép ERD thành class có getter và setter; vẽ mọi class của hệ thống; vẽ lặp cho từng feature; tên khác mã nguồn.
- **Nhất quán với:** mã nguồn, lifeline trong sequence diagram, ERD (mức logic) (entity), BR và state machine (phương thức chuyển trạng thái).
- **Công cụ:** PlantUML (hình mẫu dưới đây), Mermaid classDiagram, IDE sinh từ code rồi lọc lại.
- **Tham khảo:** UML 2.5.1, phần Classification và Structured Classifiers; giáo trình môn Software Architecture and Design; ISO/IEC 29110 (Software Design, thiết kế chi tiết).

**Checklist riêng:**

- [ ] Tên class, thuộc tính, phương thức có thật trong code.
- [ ] Phương thức chuyển trạng thái khớp state machine.
- [ ] Không phải bản sao ERD; không liệt kê getter, setter.
- [ ] Nhất quán với: mã nguồn, lifeline trong sequence diagram, ERD (mức logic) (entity), BR và state machine (phương thức chuyển trạng thái).

**Chú thích hình mẫu (PRMS):** BR-04 nằm ở PurchaseRequest, BR-01 đến BR-03 ở ApprovalService, BR-05 ở ReminderJob; service phụ thuộc vào interface, không vào lớp hiện thực.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML class diagram of the core domain. Solid diamond = composition, plain line = association,
' dashed arrow = dependency, dashed line with hollow triangle = interface realization.
' Notes say where each business rule is implemented.
' The methods of PurchaseRequest that change its status are the events of the state machine.
!pragma layout smetana
!include style.iuml
hide circle
skinparam classAttributeIconSize 0
title UML class diagram – core domain of PRMS

class PurchaseRequest <<entity>> {
  - status : RequestStatus
  - createdBy : UserId
  + total() : Money
  + submit()
  + cancel()
  + approve(approver : UserId)
  + reject(approver : UserId, reason : String)
  + confirmBudget(accountant : UserId)
  + rejectBudget(accountant : UserId, reason : String)
  + close()
}
class RequestItem <<entity>> {
  - description : String
  - quantity : int
  - unitPrice : Money
  + amount() : Money
}
enum RequestStatus <<enumeration>> {
  Draft
  Submitted
  PendingBudgetCheck
  Approved
  Rejected
  Cancelled
  Closed
}
class ApprovalService <<service>> {
  + approve(requestId : long, managerId : UserId)
  + reject(requestId : long, managerId : UserId, reason : String)
  + confirmBudget(requestId : long, accountantId : UserId)
  + rejectBudget(requestId : long, accountantId : UserId, reason : String)
}
interface BudgetPort <<interface>> {
  + remaining(departmentId : long) : Money
}
interface PurchaseRequestRepository <<interface>> {
  + findById(id : long) : PurchaseRequest
  + save(request : PurchaseRequest)
}
class JdbcBudgetAdapter
class RequestController <<controller>> {
  + approve(id : long) : ResponseEntity
  + reject(id : long, reason : String) : ResponseEntity
}
class ReminderJob <<service>> {
  + run()
}

PurchaseRequest "1" *-- "1..*" RequestItem : items
PurchaseRequest --> "1" RequestStatus : status
RequestController --> "1" ApprovalService
ApprovalService ..> PurchaseRequest
ApprovalService --> "1" PurchaseRequestRepository
ApprovalService --> "1" BudgetPort
BudgetPort <|.. JdbcBudgetAdapter
ReminderJob --> "1" PurchaseRequestRepository

note right of PurchaseRequest : BR-04: total() = sum of item\namounts x 1.1 (VAT)
note right of ApprovalService : BR-01 own request refused\nBR-02 total >= 50,000,000 goes to budget check\nBR-03 rejection reason >= 10 characters
note bottom of ReminderJob : BR-05: remind the manager after\n5 working days in Submitted
@enduml
```

#### UML sequence diagram

- **Câu hỏi:** Các thành phần phối hợp ra sao, lỗi giữa chừng thì sao?
- **Vị trí:** R4 mục 3.2; dẫn lại ở R5
- **Vẽ cho ai:** Lập trình viên, tester tích hợp
- **Ký pháp:** UML sequence diagram.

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

- **Phải có:** lifeline khớp class hoặc component; tên message là tên hàm hoặc API thật; fragment alt cho BR và lỗi; async hoặc timeout nếu có.
- **Tránh:** vẽ cho mọi CRUD; chỉ có happy path; lifeline không có trong code.
- **Nhất quán với:** class diagram, UML component diagram, BR (nhánh alt), test case mức integration (Report 5).
- **Công cụ:** PlantUML (hình mẫu dưới đây), Mermaid sequenceDiagram.
- **Tham khảo:** UML 2.5.1, phần Interactions; ISO/IEC 29110 (Software Design, quan hệ giữa component).

**Checklist riêng:**

- [ ] Mỗi nhánh alt có test case mức integration.
- [ ] Lifeline khớp class diagram hoặc UML component diagram.
- [ ] Có xử lý timeout khi gọi dịch vụ ngoài hoặc AI.
- [ ] Nhất quán với: class diagram, UML component diagram, BR (nhánh alt), test case mức integration (Report 5).

**Chú thích hình mẫu (PRMS):** Quản lý duyệt một yêu cầu: tự duyệt bị từ chối (BR-01), yêu cầu từ 50 triệu đồng chuyển sang chờ kiểm tra ngân sách (BR-02); email được gửi bất đồng bộ và thử lại tối đa ba lần.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' UML sequence diagram. Solid arrow with filled head = synchronous call, dashed arrow = reply,
' open arrow head = asynchronous message. alt has one operand per guard; loop and opt as named.
' Lifelines are classes and components of the class and component diagrams.
!include style.iuml
hide footbox
title UML sequence diagram – Manager approves a request

actor Manager
participant "Web client" as Web
participant ":RequestController" as Ctl
participant ":ApprovalService" as Svc
participant ":PurchaseRequest\nRepository" as Repo
database "Database" as DB
participant "Notification worker" as Worker
participant "Email Service" as Mail

Manager -> Web : choose Approve on request 1024
activate Web
Web -> Ctl : POST /requests/1024/approve
activate Ctl
Ctl -> Svc : approve(1024, managerId)
activate Svc
Svc -> Repo : findById(1024)
activate Repo
Repo -> DB : SELECT purchase_request
DB --> Repo : row
Repo --> Svc : request
deactivate Repo

alt request.createdBy = managerId (BR-01)
  Svc --> Ctl : ApprovalNotAllowed
  Ctl --> Web : 403 Forbidden, MSG-07
  Web --> Manager : show "You cannot approve your own request"
else total >= 50,000,000 (BR-02)
  Svc -> Repo : save(request, job "notify accountant")\nstatus = PendingBudgetCheck
  activate Repo
  Repo -> DB : UPDATE request, INSERT job\n(one transaction)
  DB --> Repo
  Repo --> Svc
  deactivate Repo
  Svc --> Ctl : PendingBudgetCheck
  Ctl --> Web : 200 OK, status PendingBudgetCheck
  Web --> Manager : show status "Pending budget check"
else total < 50,000,000
  Svc -> Repo : save(request, job "notify requester")\nstatus = Approved
  activate Repo
  Repo -> DB : UPDATE request, INSERT job\n(one transaction)
  DB --> Repo
  Repo --> Svc
  deactivate Repo
  Svc --> Ctl : Approved
  deactivate Svc
  Ctl --> Web : 200 OK, status Approved
  deactivate Ctl
  Web --> Manager : show status "Approved"
  deactivate Web
end

== later, asynchronously ==

Worker -> DB : poll pending jobs
activate Worker
DB --> Worker : job "notify accountant"
loop at most 3 attempts, until sent
  Worker ->> Mail : send email (SMTP)
end
alt email sent
  Worker -> DB : mark job done
else all 3 attempts failed
  Worker -> DB : mark job failed
end
deactivate Worker
@enduml
```

#### Flowchart (thuật toán)

- **Câu hỏi:** Thuật toán xử lý theo các bước nào?
- **Vị trí:** R4 mục 3.3, khi có thuật toán
- **Vẽ cho ai:** Lập trình viên
- **Ký pháp:** UML activity hoặc flowchart chuẩn.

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

- **Phải có:** đầu vào, đầu ra; các bước khớp với dòng pseudocode; nhánh xử lý đầu vào xấu hoặc lỗi.
- **Tránh:** vẽ lại pseudocode dòng-theo-dòng khi nó không có nhánh; vẽ cho logic CRUD.
- **Nhất quán với:** pseudocode (Report 4 mục 3.3), vị trí trên UML component diagram; khi có nghiên cứu, RC-3 và RC-4.
- **Công cụ:** PlantUML activity (hình mẫu dưới đây), Mermaid flowchart.
- **Tham khảo:** 42010 (algorithm view).

**Checklist riêng:**

- [ ] Flowchart, pseudocode và code nói cùng một điều.
- [ ] Chỉ vẽ khi pseudocode có nhiều nhánh; có nhánh đầu vào xấu và thất bại.
- [ ] Nhất quán với: pseudocode (Report 4 mục 3.3), vị trí trên UML component diagram; khi có nghiên cứu, RC-3 và RC-4.

**Chú thích hình mẫu (PRMS):** Thuật toán phát hiện yêu cầu trùng lặp (AI-01): số trên mỗi bước trùng số dòng của pseudocode; có nhánh model không tải được.

**Mã nguồn PlantUML mẫu (PRMS, `!include style.iuml` chỉ đặt font và màu):**

```plantuml
@startuml
' Algorithm flowchart drawn as a UML activity diagram. Each action matches a line of the
' pseudocode of Algorithm 1 (Report 4 section 3.3); the bad-input branch is drawn.
!include style.iuml
title Flowchart – Algorithm 1 FindPossibleDuplicates (AI-01)

start
note right
  Input: new request r, open requests D
  of the last 30 days, threshold t = 0.78
end note
if (Embedding model loaded?) then ([no])
  :Return an empty list\n(no warning is shown);
  stop
else ([yes])
endif
:1  q = normalize(text of r.items);
:2  C = requests in D from the\nsame department as r;
while (3  more requests d in C?) is ([yes])
  :s = cosine(embed(q), cachedEmbedding(d));
  if (s >= t?) then ([yes])
    :add (d, s) to result;
  else ([no])
  endif
endwhile ([no])
:4  sort result by s, descending;
:return the first 5 pairs;
note right
  Output: up to 5 pairs (request, score)
  with score >= t, highest first
end note
stop
@enduml
```

<!-- mục congcu -->
### Công cụ vẽ diagram

Chọn công cụ theo loại diagram và lưu nguồn chỉnh sửa được cùng tài liệu dự án.

| Công cụ | Dùng cho | Cách lưu nguồn |
| --- | --- | --- |
| Mermaid | Flowchart, sequence, class, state, ERD, Gantt | Lưu mã nguồn dạng văn bản trong repo. |
| PlantUML | Use case, activity, component, deployment | Lưu mã nguồn cùng các diagram liên quan. |
| DBML | Logical ERD | Lưu mô hình dữ liệu dạng văn bản. |
| draw.io | Diagram cần bố cục tự do | Lưu file editable .drawio, không chỉ ảnh xuất. |
| Công cụ sinh từ code | Package diagram, physical schema | Lưu kết quả cùng công cụ và thời điểm tạo; dùng dependency-cruiser, pydeps, pg_dump hoặc migration phù hợp. |

Lưu nguồn trong repo và xuất ảnh để chèn vào report.

## Kiểm thử

Kết quả kiểm thử là căn cứ để xét nhóm đủ điều kiện vào vòng bảo vệ tiếp theo (Viva) tại Hội đồng 1.1: số test case, tỷ lệ đạt, mức tự động hoá và kịch bản demo được đối chiếu với Review 2 Commitment. Phạm vi kiểm thử theo đúng những gì nhóm đã cam kết: đủ để thẩm định được trên sản phẩm chạy thật, không yêu cầu kiểm thử mọi thứ.

Trong trang này, Review 2 Commitment là hồ sơ cam kết của nhóm (mục “Nội dung cần đạt”), được GVHD và GV Review 2 xác nhận trước Hội đồng 1.1; Completion Report là báo cáo hoàn thành nhóm nộp cho Hội đồng 1.1.

⬇ Test Cases – template (.xlsx)⬇ Test Cases – sample (.xlsx)⬇ Unit Test – template (.xlsx)⬇ Unit Test – sample (.xlsx)

### Kiểm thử bắt buộc theo test level

Số test case tối thiểu tính cho từng test level, trên các mục nhóm đã cam kết: tính năng bắt buộc, main workflow, chuyển trạng thái của thực thể chính và NFR. Con số được ghi cố định trong Review 2 Commitment; Commitment có thể đặt mức cao hơn theo quy mô đề tài, không thấp hơn. Chọn level thấp nhất chứng minh được hành vi; tính năng có quy tắc nằm ở tầng API thì kiểm quy tắc bằng API test thay cho unit test, tổng số không đổi.

| Test level | Kiểm gì | Tối thiểu | Không yêu cầu | Dòng trong Commitment | Chạy và ghi ở đâu |
| --- | --- | --- | --- | --- | --- |
| Unit testlevel Component | Hàm hiện thực quy tắc nghiệp vụ, phép tính hoặc kiểm tra dữ liệu của tính năng, tách khỏi cơ sở dữ liệu và giao diện | 3 cho mỗi tính năng bắt buộc: 1 case normal, 1 boundary, 1 abnormal của quy tắc | CRUD đơn thuần, getter/setter, mã sinh tự động; ngưỡng code coverage cho toàn dự án | Feature tests | Tự động trong CI. Thiết kế ở workbook Unit Test; mỗi test có một dòng level Component ở sheet Test Cases |
| API integration testlevel Integration | API chạy cùng cơ sở dữ liệu của môi trường test: từ chối dữ liệu sai, phân quyền, chuyển trạng thái, tích hợp với dịch vụ ngoài | 2 cho mỗi tính năng bắt buộc: 1 dữ liệu sai hoặc vi phạm quy tắc bị từ chối, 1 không đủ quyền.1 cho mỗi chuyển trạng thái của thực thể chính, kể cả chuyển không hợp lệ bị từ chối | Mọi tổ hợp tham số; gọi dịch vụ bên thứ ba thật (dùng mock hoặc sandbox) | Feature tests; State transition tests | Tự động trong CI. Sheet Test Cases, level Integration |
| System test theo use case / user storylevel System | Tính năng nhìn từ người dùng, qua giao diện, theo use case hoặc user story và tiêu chí chấp nhận của nó; các NFR đã chốt | 2 cho mỗi tính năng bắt buộc: luồng chính và 1 luồng thay thế hoặc ngoại lệ của use case.1 cho mỗi NFR đã chốt, đo đúng chỉ số và ngưỡng | Test cho từng màn hình và cho mọi luồng thay thế; trình duyệt và thiết bị ngoài môi trường đã khai báo; load test và security test ngoài NFR đã chốt | Feature tests; NFR | Tự động hoặc thủ công, ghi kết quả theo vòng. Sheet Test Cases, level System; kết quả NFR ở Report 5 mục 5 |
| E2E workflow testlevel System | Một main workflow trọn vẹn, từ hành động đầu tiên của actor tới kết quả nghiệp vụ, qua nhiều actor và nhiều tính năng | 1 cho mỗi main workflow: kịch bản chính, chạy trên bản triển khai với dữ liệu mẫu | E2E cho kịch bản ngoại lệ (đã có trong UAT) và cho từng tính năng riêng lẻ | End-to-end workflow test | Nên tự động. Sheet Test Cases, Type = E2E workflow |
| UATlevel Acceptance | Kịch bản demo trên staging đã khai báo, dữ liệu mẫu nạp bằng script trong repo; người sở hữu workflow thực hiện, hoặc người dùng đại diện khi đề tài có khách hàng | 2 kịch bản cho mỗi main workflow: 1 chính và 1 ngoại lệ, có minh chứng. Không tính vào số test case | Nghiệm thu chính thức với khách hàng khi đề tài không có khách hàng; khi đó ghi rõ người tham gia và hạn chế | Demo scenarios | Thủ công trên staging. Sheet Demo Scenarios; Report 5 mục 6 |

Tính số test case tối thiểu theo test level

Tính năng bắt buộcMain workflowChuyển trạng tháiNFR đã chốt

15 × 7 + 5 + 12 + 4 = 126 test case

Unit test **45**API integration test **42**System test theo use case **34**E2E workflow test **5**UAT **10** kịch bản, không tính vào tổng

Tính năng × 7 (3 unit + 2 API + 2 system) + workflow + chuyển trạng thái + NFR. Con số trong Commitment không thấp hơn kết quả này.

Unit test và API test chạy tự động trong CI và chiếm phần lớn số test case, nên ngưỡng 50% tự động đạt được mà không cần tự động hoá test qua giao diện. Sheet Commitment của workbook Test Cases kiểm từng mục cam kết có đủ số test từng loại; sheet Test Statistics so số tối thiểu với số thực tế theo từng level.

### Ngưỡng tại Hội đồng 1.1

Bốn dòng đầu là điều kiện của syllabus SEP490 để nhóm được bảo vệ ở vòng đầu; không đạt một trong các điều kiện này thì nhóm chờ vòng bảo vệ thứ hai; riêng trường hợp có report dưới 2 điểm thì nhóm làm lại đồ án. Các dòng còn lại là ngưỡng kiểm thử của bộ hướng dẫn, đặt cùng mức 75% với điều kiện hoàn thành của syllabus; Commitment có thể đặt mức cao hơn. Bảng ngưỡng của sheet Test Statistics tính sẵn cột Đạt cho từng tiêu chí.

| Tiêu chí | Ngưỡng | Cách kiểm tra | Căn cứ trong hồ sơ |
| --- | --- | --- | --- |
| Use case hoàn thànhsyllabus | Ít nhất 75% số use case, chức năng, màn hình đã nộp ở Report 3; và ít nhất 20 use case mức trung bình | Demo; đối chiếu test luồng chính của từng tính năng | Sheet Commitment và Test Statistics |
| Defectsyllabus | Không quá 3 lỗi logic rõ ràng (Major) và không quá 1 lỗi show-stopper (Critical: người dùng không hoàn thành được use case) | Demo; đối chiếu defect list | Report 5 mục 4; issue tracker |
| Tự thực hiệnsyllabus | Nhóm chứng minh được tự làm report và sản phẩm | Mỗi thành viên mở repo, chỉ ra và giải thích phần mình sở hữu | Repo, lịch sử commit |
| Điểm quá trìnhsyllabus | Mỗi report từ 2 điểm; điểm quá trình từ 5 điểm | Giảng viên hướng dẫn chấm bảy report | Phiếu điểm quá trình |
| Kịch bản demo | Ít nhất 75% kịch bản chính đạt; ít nhất 50% kịch bản ngoại lệ đạt | Demo theo kịch bản; dữ liệu đầu vào có thể được thay | Sheet Demo Scenarios; Report 5 mục 6 |
| Số test case | Không thấp hơn con số đã cam kết | Đối chiếu Report 5 với Commitment | Sheet Commitment |
| Tỷ lệ test đạt | Ít nhất 75% tổng số test case; ít nhất 75% tính năng bắt buộc có test luồng chính đạt | Chạy lại bộ test tự động; đối chiếu test report | Sheet Test Statistics và Test Runs; Report 5 mục 3 |
| Tự động hoá | Ít nhất 50% test case chạy tự động trong CI | Chạy CI trên bản nộp | Sheet Test Statistics; lịch sử CI |

Syllabus không quy định cách đếm use case hoàn thành: bộ hướng dẫn dùng test luồng chính đạt trên bản nộp làm căn cứ, hội đồng xác nhận qua demo. Sau buổi bảo vệ, một thành viên không đạt khi không demo được chức năng hay use case nào, hoặc không chứng minh được phần mình tự làm.

### Quy tắc đếm test case

Được đếm

Mỗi test case có một TC ID, kiểm một mục cam kết (cột Covers) và tính cho một thành viên (cột Owner).

Loại test (cột Type) đúng với loại của mục cam kết: bốn loại Feature cho tính năng (luồng chính, luồng thay thế, dữ liệu hoặc quy tắc, ngoại lệ hoặc phân quyền), E2E cho workflow, state transition cho chuyển trạng thái, NFR cho NFR.

Có kết quả mong đợi kiểm được và có kết quả chạy trên bản nộp.

Unit test được đếm khi có một dòng trong workbook Test Cases với level Component.

Không được đếm

Test case không gắn với mục nào trong Commitment, hoặc có Type = Other.

Hai test case chỉ khác dữ liệu trong cùng một lớp tương đương: tính là một.

Test không có kết quả mong đợi kiểm được, hoặc bị bỏ qua khi chạy.

Kịch bản demo: ghi ở sheet Demo Scenarios, có ngưỡng riêng.

Giữ đúng phạm vi

Con số cam kết không thấp hơn kết quả công thức; không cần cam kết cao hơn nhiều so với công thức.

Test thêm để trong repo và chạy trong CI; không cần đưa từng test vào workbook.

Kết quả ghi theo vòng; chạy lại sau khi sửa lỗi thì ghi vòng mới, vòng cũ giữ nguyên.

Mã dùng chung với Commitment: F-xx, WF-xx, DS-xx, NFR-xx; TR-xx cho chuyển trạng thái; cột Related ghi FR, BR, UC của Report 3.

### Test run và test report

Số liệu chỉ có giá trị khi gắn với một lần chạy trên đúng phiên bản nộp. Mỗi lần chạy được ghi lại, và toàn bộ bộ test chạy lại được bằng một lệnh.

| Hồ sơ | Nội dung | Dùng để |
| --- | --- | --- |
| Sheet Commitment | Các mục cam kết với số test tối thiểu, thực tế và đã đạt của từng mục | Đối chiếu số test case; tìm mục chưa có đủ test |
| Sheet Test Cases | Từng test case: mục được kiểm, loại, level, các bước, dữ liệu, kết quả mong đợi, owner, kết quả từng vòng | Chạy lại một test bất kỳ; biết test nào thuộc về ai |
| Sheet Test Runs | Từng lần chạy: ngày, phiên bản (tag hoặc commit), môi trường, tổng số, đạt, không đạt, link CI; lệnh chạy toàn bộ | Chứng minh kết quả là của bản nộp; chạy lại để so sánh |
| Sheet Test Statistics | Bảng ngưỡng và bảng theo loại, level, workflow (đúng các dòng của Completion Report), thành viên | Report 5 mục 3; phần test case của Completion Report |
| Report 5 | Test case trọng tâm (mục 2), kết quả và kết luận (mục 3), defect (mục 4), NFR (mục 5), demo và validation (mục 6), ma trận truy vết (mục 7) | Tài liệu kiểm thử của đề tài; số liệu khớp workbook và Completion Report |

### Ba góc nhìn

Nhóm sinh viên

Khi lập Commitment

Liệt kê tính năng bắt buộc, main workflow, chuyển trạng thái và NFR; tính số test case tối thiểu theo từng test level.

Viết tiêu chí chấp nhận sao cho chuyển được thành test có kết quả đạt hoặc không đạt rõ ràng.

Khi thực hiện

Viết test cùng lúc với tính năng; test tự động chạy trong CI ở mỗi pull request.

Ghi kết quả test thủ công theo vòng, có ngày và người chạy.

Trước Hội đồng 1.1

Chạy toàn bộ test bằng một lệnh trên bản gắn tag; cập nhật Test Runs, Test Statistics, Report 5 và Completion Report với cùng số liệu.

Mọi kịch bản demo chạy được trên staging với dữ liệu mẫu.

Mỗi thành viên chạy và giải thích được test của phần mình sở hữu.

GVHD

Trước khi đồng ý Commitment

Số test case cam kết không thấp hơn kết quả công thức.

Mỗi tính năng bắt buộc có tiêu chí chấp nhận đo được; mỗi main workflow có kịch bản chính và ngoại lệ.

Mỗi test case và mỗi kịch bản demo có một người phụ trách.

Trong quá trình

Xem cột Covered của sheet Commitment và lịch sử CI để biết mục nào chưa có test.

Theo dõi test không đạt kéo dài và các defect Critical (show-stopper), Major (lỗi logic) đang mở.

Trước Hội đồng 1.1

Bảng ngưỡng của sheet Test Statistics không còn dòng chưa đạt.

Số liệu của Report 5, workbook và Completion Report khớp nhau và khớp lần chạy CI mới nhất.

GV phản biện và Hội đồng 1.1

Tại Review 2

Chốt tính năng bắt buộc, main workflow, kịch bản demo, số test case và ngưỡng; có thể đặt mức cao hơn mức tối thiểu theo quy mô đề tài.

Tại Hội đồng 1.1

Nhóm chạy bộ test và CI trên bản nộp; số liệu được đối chiếu với Report 5 và Completion Report.

Ít nhất hai main workflow được chọn ngẫu nhiên để demo kịch bản chính và ngoại lệ trên staging; dữ liệu đầu vào có thể được thay.

Mỗi thành viên mở repo, chỉ ra phần mình sở hữu và chạy test liên quan.

Khi từng workflow được thẩm định theo tiêu chí C1–C8, tiêu chí C8 Testing & Traceability dựa vào bảng theo workflow của sheet Test Statistics, sheet Commitment và ma trận ở Report 5 mục 7.

Kết luận

Từng tiêu chí trong bảng ngưỡng được ghi Đạt hoặc Không đạt, kèm căn cứ.

## Trình bày

Slide là công cụ tổng quan cho buổi bảo vệ: chọn điều hội đồng cần thấy, còn chi tiết nằm trong report và phụ lục. Phần thiết kế trình bày toàn hệ thống; phần demo đi theo từng workflow.

⬇ Template (.pptx)⬇ Sample (.pptx)

Template có đủ các slide, kể cả nhóm slide Research, với chỗ điền và hướng dẫn trong phần ghi chú của từng slide. Sample là bộ slide điền theo ví dụ PRMS; số liệu là giả định.

### Nguyên tắc soạn slide

Một slide, một ý

Tiêu đề là câu kết luận của slide. Mọi thứ còn lại trên slide chỉ để chứng minh câu đó.

Viết ngắn

Dùng cụm từ ngắn, một bảng gọn hoặc một hình. Câu đầy đủ dành cho lời nói, không dành cho slide.

Hạn chế số đếm

Không dựng slide quanh kiểu “ba lý do”, “năm bước”, và không đánh số các ý khi thứ tự không mang nghĩa. Con số chỉ xuất hiện khi là số đo có nguồn.

Hình rút gọn

Sơ đồ trên slide là bản rút gọn của sơ đồ trong report, đọc được từ cuối phòng. Bản đầy đủ để ở phụ lục.

Có minh chứng

Mỗi khẳng định đi kèm số đo, ảnh sản phẩm, link demo hoặc test report.

Thiết kế tổng thể, demo theo workflow

Phần Design nói về toàn hệ thống. Chi tiết từng workflow chỉ xuất hiện khi demo.

### Bốn phần

| Phần | Trả lời câu hỏi | Slide | Thời lượng gợi ý |
| --- | --- | --- | --- |
| Problem | Tại sao làm, làm gì? | 01–06 | Khoảng một phần năm |
| Design | Hệ thống được xây thế nào? | 07–16 | Khoảng một phần ba |
| Demo | Từng workflow chạy thật ra sao? | 17–20 | Khoảng một phần ba, nhiều nhất |
| Proof | Chứng minh được gì? | 21–24 | Phần còn lại |

Khi thiếu thời gian: gộp Context với Problem, gộp hai slide Database, đưa Sequence Diagram vào phụ lục và demo ít workflow hơn. Không cắt phần demo để giữ slide thiết kế.

### Danh mục slide

Tên và thứ tự slide trùng với các dòng “Dùng cho slide” trong guideline của từng report. Mỗi slide trả lời một câu hỏi của hội đồng.

| Slide | Hội đồng muốn biết | Trên slide | Minh chứng, hình | Lấy từ |
| --- | --- | --- | --- | --- |
| 01 Overview | Đây là sản phẩm gì, cho ai, đã chạy được chưa? | Tên sản phẩm; một câu nêu giá trị; nhóm và người hướng dẫn | Ảnh hoặc GIF sản phẩm đang chạy | Report 1 mục 1, 4 |
| 02 Context | Công việc hiện được thực hiện ra sao? | Quy trình hiện tại, người liên quan, công cụ đang dùng | Mô tả hoặc số liệu hiện trạng | Report 1 mục 3 |
| 03 Problem | Vấn đề có thật không, gây hậu quả gì? | Vấn đề PB-xx với nguyên nhân và hậu quả đo được | Số liệu hoặc trích dẫn khảo sát, có nguồn | Report 1 mục 3 |
| 04 Proposed Solution | Giải pháp có trúng vấn đề không, phạm vi tới đâu? | Vấn đề → giải pháp → giá trị; phần trong và ngoài phạm vi | Bảng ánh xạ vấn đề với giải pháp | Report 1 mục 4, 5 |
| 05 Main Actors | Ai dùng hệ thống, mỗi vai trò được làm gì? | Actor, họ là ai, quyền chính | Khớp phân quyền thật và context diagram | Report 3 mục 2 |
| 06 Main Features | Hệ thống làm được gì, workflow nào quan trọng? | Các workflow lõi WF-xx: actor, trigger, kết quả | Chính là các workflow sẽ demo | Report 1 mục 5 |
| 07 Business Flow | Nghiệp vụ vận hành thế nào, ai làm gì? | Luồng rút gọn qua các actor; mã BR tại điểm rẽ | Activity diagram, bản rút gọn | Report 3 mục 4.1 |
| 08 State Machine | Thực thể chính đi qua trạng thái nào, chuyển nào bị cấm? | Trạng thái, event, guard có mã BR | State machine diagram | Report 3 mục 4.4 |
| 09 System Architecture | Hệ thống gồm khối nào, chạy ở đâu, vì sao? | Các component và giao thức; nơi triển khai; một quyết định kiến trúc và đánh đổi của nó | Component diagram, deployment diagram, ADR | Report 4 mục 1.1–1.3 |
| 10 Technology Stack | Dùng công nghệ nào, mỗi thứ để làm gì? | Công nghệ theo nhóm, mỗi công nghệ một vai trò | Khớp mã nguồn và môi trường thật | Report 4 mục 1.4 |
| 11 UI/UX Design | Giao diện được tổ chức thế nào? | Điều hướng theo vai trò; màn hình tiêu biểu; trạng thái empty, loading, error | Screen flow, Figma | Report 3 mục 5; Report 4 mục 3.5 |
| 12 Sequence Diagramtùy chọn | Bên trong hệ thống diễn ra những gì? | Một tương tác tiêu biểu, có nhánh lỗi theo BR | Sequence diagram | Report 4 mục 3.2 |
| 13 Class Design | Business rule nằm ở class nào? | Class lõi và nơi đặt từng BR | Class diagram, tên khớp mã nguồn | Report 4 mục 3.1 |
| 14 Database Design – Conceptualtùy chọn | Dữ liệu nghiệp vụ gồm thực thể nào? | Thực thể và quan hệ, đọc được thành câu | ERD mức khái niệm | Report 4 mục 2.1 |
| 15 Database Design – Logical | Dữ liệu được hiện thực và bảo vệ ra sao? | Một bảng tiêu biểu: cột, kiểu, ràng buộc | File migration hoặc schema thật | Report 4 mục 2.2–2.3 |
| 16 Traceability | Các bản thiết kế có khớp nhau không? | Yêu cầu → màn hình → class → bảng → test | Ma trận truy vết | Report 4 mục 4; Report 5 mục 7 |
| 17 Demo Plan | Sắp xem workflow nào, theo thứ tự nào? | Câu chuyện nối các workflow; dữ liệu và tài khoản demo | Seed data, script reset, video dự phòng | Report 6 mục 2.3 |
| 18–20 Demo WF-xx | Workflow có chạy thật, đúng nghiệp vụ, xử lý lỗi đúng không? | Trigger → các bước → kết quả; trạng thái trước và sau; một ngoại lệ | Chạy trực tiếp; mã bản ghi, trạng thái mới, test case liên quan | Kịch bản demo (sheet Demo Scenarios) |
| 21 Testing | Làm sao biết hệ thống chạy đúng? | Kết quả theo test level; lần chạy; defect còn mở và lý do | Bảng ngưỡng, test report, link CI | Report 5 mục 3–4; trang Testing |
| 22 Achievements | Đã đạt được gì so với cam kết? | Mục tiêu OBJ-xx, kết quả đo, minh chứng | Số đo có nguồn; link repo và bản chạy | Report 7 mục VIII.1 |
| 23 Limitations & Next Steps | Sản phẩm chưa làm được gì, ảnh hưởng thế nào? | Giới hạn, tác động, bước tiếp theo | Nối với kết quả test và mục tiêu | Report 7 mục VIII.2 |
| 24 Conclusion | Nên nhớ điều gì sau buổi bảo vệ? | Vấn đề đã giải quyết; sản phẩm chạy được; kết quả đã kiểm chứng | Link demo, repo, Figma | — |
| 25 Appendixkhông chiếu | Khi bị hỏi sâu, có sẵn minh chứng không? | Slide dự phòng, mỗi slide cho một câu hỏi dự kiến | Sơ đồ đầy đủ, test case, schema, video dự phòng | Report 3–5 |

### Demo

- Chạy trực tiếp trên bản đã triển khai; video chỉ là phương án dự phòng.
- Các workflow nối thành một câu chuyện: kết quả của workflow trước là đầu vào của workflow sau.
- Mỗi workflow đi luồng chính, rồi cố ý làm sai một lần để thấy hệ thống xử lý ngoại lệ.
- Dữ liệu mẫu nạp bằng script và reset được; mỗi vai trò có một tài khoản demo.
- Người sở hữu workflow là người demo workflow đó; người thao tác khác người thuyết minh.
- Mỗi slide demo ghi minh chứng: mã bản ghi, trạng thái mới, test case liên quan.

### Trước buổi bảo vệ

- Mỗi slide có tiêu đề là một câu kết luận và chỉ mang một ý.
- Vấn đề có số liệu và nguồn; mỗi vấn đề có giải pháp tương ứng.
- Luồng nghiệp vụ, state machine, giao diện, class và cơ sở dữ liệu trên slide khớp nhau và khớp mã nguồn.
- Mỗi yêu cầu chính nối được tới màn hình, class, bảng và test.
- Các workflow demo có trigger, kết quả và một nhánh ngoại lệ; đã chạy thử trên bản triển khai.
- Seed data, tài khoản theo vai trò, script reset và video dự phòng đã sẵn sàng.
- Số liệu kiểm thử trên slide khớp Report 5 và workbook Test Cases.
- Kết quả và giới hạn được phát biểu có số đo và minh chứng.
- Slide phụ lục có người phụ trách và mở được ngay khi bị hỏi.

## Tài liệu

Mỗi report có một template để điền, một sample đã điền sẵn theo ví dụ Purchase Request Management System (PRMS), và một guideline hướng dẫn viết từng mục. Report 5 có thêm hai workbook Excel cho test case: Unit Test và Test Cases; cách dùng nằm trong guideline của Report 5 và trang Testing. Số liệu trong sample là giả định, chỉ để tham khảo cách viết.

| Report | Template | Sample | Guideline |
| --- | --- | --- | --- |
| R1 · Project Introduction | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R2 · Project Management Plan | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R3 · Software Requirement Specification | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R4 · Software Design Document | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R5 · Test Documentation | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R5 · Unit Test workbook | Template (.xlsx) | Sample (.xlsx) | Guideline (.docx) |
| R5 · Test Cases workbook | Template (.xlsx) | Sample (.xlsx) | Guideline (.docx) |
| R6 · Software User Guides | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| R7 · Final Report | Template (.docx) | Sample (.docx) | Guideline (.docx) |
| Presentation | Template (.pptx) | Sample (.pptx) | Trang Presentation |

## Hỏi đáp (FAQ)

**Bộ tài liệu gồm những reports nào?**

Bảy reports, từ Report 1 đến Report 7, theo tên, thứ tự và mốc nộp của học phần, chấm theo phiếu 2017-FPTU-L-01.

**Vì sao bộ tài liệu dựa trên ISO/IEC 29110?**

Đây là bộ chuẩn vòng đời phần mềm ISO dành cho tổ chức rất nhỏ (dưới 25 người), có danh sách tài liệu đầu ra tương ứng 7 reports. Bản 29110-5-1-2:2025 dùng được với mọi vòng đời, kể cả agile, và có tác vụ có điều kiện cho đầu ra tùy chọn. Trang ISO ghi giá CHF 0 cho bản này.

**Phần "vì sao làm đề tài" viết ở đâu?**

Lấy từ phiếu đăng ký vào Report 1 mục 3 (Context & Problem Statement) và mục 4 (Proposed Solution).

**Sinh viên có được dùng AI không?**

Có, theo chính sách nhóm tự đặt ở Report 2 mục 8 và khai báo cuối cùng ở Report 7 mục VIII.3. Mọi đầu ra của AI phải có người kiểm chứng và giải thích được khi hội đồng hỏi. Không được dùng AI để tạo số liệu kết quả nghiên cứu.

**Cần vẽ class và sequence diagram cho những phần nào?**

Class diagram cho miền nghiệp vụ lõi và sequence diagram cho 3–5 tương tác rủi ro nhất, có nhánh lỗi. Không vẽ lặp cho từng feature.

**Test Plan và Test Strategy viết ở đâu?**

Không có chương riêng. Mỗi test case ghi test level và kỹ thuật thiết kế theo ISTQB (boundary value, decision table, state transition…). Môi trường và dữ liệu test nằm ở Report 5 mục 1.

**Test case ghi trong report Word hay trong Excel?**

Cả hai, mỗi nơi một vai trò. Workbook Test Cases là sổ đăng ký mọi test case đã cam kết và kết quả từng lần chạy; workbook Unit Test giữ thiết kế test mức component. Report 5 mục 2 chép đầy đủ test case của workflow lõi, mọi BR và mọi chuyển trạng thái; mục 3 lấy bảng ngưỡng và bảng tổng hợp từ sheet Test Statistics. TC ID phải giống nhau ở cả hai nơi.

**Cần bao nhiêu test case?**

Số tối thiểu tính theo test level trên những gì nhóm cam kết. Mỗi tính năng bắt buộc có 7 test: 3 unit test cho quy tắc (normal, boundary, abnormal), 2 API integration test (dữ liệu sai bị từ chối, không đủ quyền) và 2 system test theo use case (luồng chính, một luồng thay thế hoặc ngoại lệ). Thêm 1 E2E test cho mỗi main workflow, 1 API test cho mỗi chuyển trạng thái của thực thể chính (kể cả chuyển không hợp lệ) và 1 test cho mỗi NFR đã chốt. UAT là 2 kịch bản demo cho mỗi workflow, không tính vào tổng. Con số được ghi cố định trong Review 2 Commitment và được đối chiếu tại Hội đồng 1.1. Test thêm để trong repo, không cần đưa vào workbook. Chi tiết ở trang Testing.

**Có cần bảng Record of Changes không?**

Có. Mỗi report giữ bảng Record of Changes ở đầu.

## Tham khảo

### Chuẩn (STD)

| Chuẩn | Phiên bản | Dùng cho | Nguồn | Link |
|---|---|---|---|---|
| ISO/IEC 29110-5-1-2 | 2025, ấn bản 1 | Khung tham chiếu cho bộ reports | Trang ISO | https://www.iso.org/standard/82669.html |
| ISO/IEC/IEEE 29148 | 2018; xác nhận 2024; ấn bản 3 đang soạn | R1, R3, Business Rules | Trang ISO | https://www.iso.org/standard/72089.html |
| ISO/IEC/IEEE 16326 | 2019 | R2 | Danh mục ISO, IEEE | https://www.iso.org/standard/75276.html |
| ISO 21502 | 2020 | R2 (rủi ro) | ISO/TC 258 | https://committee.iso.org/sites/tc258/home/projects/published/iso-21502.html |
| ISO/IEC 25010 | 2023 | R3 mục 7, R5 mục 5 | Danh mục ISO | https://www.iso.org/standard/78176.html |
| ISO/IEC/IEEE 42010 | 2022 | R4, quy định diagram | Danh mục ISO | https://www.iso.org/standard/74393.html |
| ISO/IEC/IEEE 29119-3 | 2021 | R5 | Danh mục ISO | https://www.iso.org/standard/56737.html |
| ISO/IEC/IEEE 26514 | 2022 | R6 | Nhà phân phối | https://iteh.es/catalog/standards/iso/63708794-272a-42ae-be3d-cbdfc0315f7f/iso-iec-ieee-26514-2022 |
| ISO/IEC/IEEE 15289 | 2019; có thể đang sửa đổi | R7 | Danh mục ISO | https://www.iso.org/standard/74909.html |
| ISO/IEC 25040 | 2024 | RC-4, RC-5 | ANSI, VDE | https://webstore.ansi.org/preview-pages/ISO/preview_ISO+IEC+25040-2024.pdf |
| ISO/IEC TS 4213 | 2022; xác nhận 2025 | Mô hình phân loại | Trang ISO | https://www.iso.org/standard/79799.html |
| ISO/IEC 5338 | 2023 | Thành phần AI | IEC webstore | https://webstore.iec.ch/publication/90754 |
| ISO/IEC 25059 | 2023 | Chất lượng hệ thống AI | Nhà phân phối | https://www.singaporestandardseshop.sg/Product/SSPdtDetail/2cbcfee1-16b5-5a36-e0d9-3a0c117a3ae0 |
| ISO/IEC 5259-3 | 2024 | Dữ liệu cho học máy | Nhà phân phối | https://genorma.com/en/standards/iso-iec-5259-3 |
| OMG UML | 2.5.1 (formal/17-12-05) | Ký pháp UML | Trang OMG | https://www.omg.org/spec/UML/2.5.1/About-UML |

Chuẩn ISO được dẫn theo tên và mục liên quan, không chép nội dung. Trừ ISO/IEC 29110-5-1-2, các chuẩn đều là bản trả phí.

#### Chuẩn quốc tế

**Khung tham chiếu:** ISO/IEC 29110-5-1-2:2025. **Theo mục:** ISO/IEC/IEEE 29148:2018, 16326:2019, 42010:2022, 29119-3:2021, 26514:2022, 15289:2019; ISO 21502:2020; ISO/IEC 25010:2023, 25040:2024, 25059:2023, 5338:2023, 5259-3:2024, TS 4213:2022; OMG UML 2.5.1.

#### Tài liệu học thuật và môn học

| Tài liệu | Dùng cho |
| --- | --- |
| K. Wiegers, J. Beatty, Software Requirements, 3rd ed., Microsoft Press | R1, R3: business rules, use case, analysis models, data requirements, traceability |
| ISTQB Certified Tester Foundation Level Syllabus v4.0 | R5: test level, decision table, state transition, defect management |
| Michael Nygard, Documenting Architecture Decisions (2011) | R4 mục 1.3: ADR |
| Student Guide SEP490, phiếu chấm 2017-FPTU-L-01 | Mốc nộp, trọng số |

#### Workflow

Workflow là trục nối cả bộ tài liệu: nhóm tính năng, activity diagram, state machine, demo và test đều đi theo workflow. Chuyên đề dưới đây đưa ra định nghĩa, cách nhận diện và mẫu đặc tả.

⬇ Workflow là gì? Định nghĩa và đặc tả (.pptx)

Định nghĩa

Workflow (luồng nghiệp vụ) là một chuỗi bước có thứ tự, do một hoặc nhiều actor cùng hệ thống thực hiện, bắt đầu bằng một trigger và kết thúc bằng một kết quả nghiệp vụ có giá trị, quan sát được; trên đường đi, dữ liệu hoặc trạng thái của đối tượng nghiệp vụ thay đổi theo business rule.

Thành phần của một workflow

Mã và tên; actor; trigger; precondition; các bước và điểm quyết định theo business rule; kết quả (trạng thái mới, actor nhận được gì); exception.

Kiểm tra nhanh

Có trigger rõ ràng. Kết thúc bằng một kết quả nghiệp vụ có giá trị. Có thay đổi dữ liệu, trạng thái hoặc một quyết định. Có điểm rẽ theo business rule hoặc nhánh ngoại lệ. Diễn đạt được bằng ngôn ngữ nghiệp vụ, không cần tên nút.

Hay bị gọi nhầm là workflow

Một màn hình; thao tác thêm, sửa, xóa; chuỗi click trên giao diện; đăng nhập; cả một module. Chúng vẫn có chỗ trong đồ án (UI, danh sách FR, precondition, nhóm tính năng) nhưng không phải workflow.

Đặt tên và chọn cỡ

Tên theo mẫu động từ + đối tượng nghiệp vụ, ví dụ “Duyệt yêu cầu mua hàng”. Workflow lõi có rẽ nhánh, gắn với một vấn đề ở Report 1, và không rộng tới mức thành cả một module.

Quan hệ với các khái niệm khác

Một workflow dùng nhiều FR, có thể gồm use case của nhiều actor, được hiện thực bằng luồng màn hình, làm đối tượng đổi trạng thái trong state machine; mỗi bước bên trong được mô tả bằng sequence diagram.

Mã business rule và số slide trong file chuyên đề là của ví dụ và bộ khung trình bày dùng khi soạn file; định nghĩa, cách kiểm tra và mẫu đặc tả áp dụng nguyên cho bộ tài liệu này.
