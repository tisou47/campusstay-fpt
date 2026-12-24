# Lời nói cho từng slide

Bản đầy đủ để nhóm chọn lọc, **không phải để đọc hết**. Slide 1 tới 12 chỉ có khoảng 8 phút, nên mỗi slide có ba phần:

- **Nói đầy đủ**: mọi ý đáng nói, viết đúng như lời nói.
- **Bản rút gọn**: khung tối thiểu của slide.
- **Nếu bị hỏi**: không tự nói ra, chỉ dùng khi hội đồng hỏi.

Ước lượng theo số chữ, ở tốc độ 150 tới 180 tiếng một phút: đọc hết bản đầy đủ của slide 1 tới 13 mất khoảng 14 tới 17 phút, riêng bản rút gọn
khoảng 5 phút. Vậy nên lấy bản rút gọn làm khung rồi thêm khoảng 2 phút từ bản đầy đủ. Đáng thêm nhất: slide 7, slide 10 và slide 12.
Đọc to và bấm giờ một lần để biết số thật.

Hội đồng gặp nhóm lần đầu và không biết quá trình làm đồ án. Vì vậy phần nói không nhắc tới lần duyệt trước, số phiên bản hay phần nào làm trước, làm sau.
Những ý đó chỉ nằm trong mục **Nếu bị hỏi**.

Chữ trong [ngoặc vuông] là việc cần làm, không đọc. Slide 14 tới 21 là slide dự phòng, chỉ mở khi được hỏi về thuật toán.

---

## Slide 1. Bìa (20 giây)

**Nói đầy đủ**

> Em xin chào quý thầy cô trong hội đồng.
>
> Nhóm em xin trình bày đồ án tốt nghiệp mã số FA26SE260: CampusStay FPT. Đây là hệ thống đăng ký và xếp phòng ký túc xá cho cơ sở Đại học FPT Tân Uyên, Bình Dương.
>
> Nói ngắn gọn, sinh viên dùng CampusStay để giữ chỗ, trả tiền, nhận phòng và báo hỏng. Ban quản lý ký túc xá dùng nó để xếp phòng, thu tiền và theo dõi cả kỳ ở.
>
> Nhóm có bốn thành viên: em là [tên người nói], cùng với [tên ba bạn còn lại].
>
> Sản phẩm gồm một trang web cho cả sinh viên và nhân viên, và một ứng dụng Android cho sinh viên. Trang web đang chạy tại địa chỉ campusstay.bid, và lát nữa nhóm em sẽ trình diễn trực tiếp trên đó.

**Bản rút gọn**

> Em xin chào quý thầy cô. Nhóm em xin trình bày CampusStay FPT, hệ thống đăng ký và xếp phòng ký túc xá cho cơ sở Tân Uyên. Hệ thống có web cho nhân viên và sinh viên, có app Android cho sinh viên, và đang chạy tại campusstay.bid.

[Tên giảng viên hướng dẫn đã có trên slide, không cần đọc.]

---

## Slide 2. Nội dung (15 giây)

**Nói đầy đủ**

> Phần trình bày của nhóm em có hai phần. Phần đầu là slide, khoảng tám phút: bối cảnh, vấn đề, giải pháp, tính năng chính, kiến trúc, công nghệ, vai trò người dùng và luồng nghiệp vụ quan trọng nhất.
>
> Phần thứ hai là trình diễn trực tiếp, khoảng hai mươi tám phút. Nhóm em dành phần lớn thời gian cho phần này, vì muốn thầy cô thấy hệ thống chạy thật, kể cả những lúc có chuyện sai.
>
> Sau đó là kết luận và phần hỏi đáp.

**Bản rút gọn**

> Nhóm em nói slide khoảng tám phút, trình diễn trực tiếp khoảng hai mươi tám phút, rồi tới phần hỏi đáp.

---

## Slide 3. Bối cảnh (30 giây)

**Nói đầy đủ**

> Trường đang xây khu giáo dục tại Tân Uyên, Bình Dương, dự kiến phục vụ tới bốn nghìn người học và có ký túc xá trong khuôn viên.
>
> Điểm đặc biệt là đây là cơ sở mới. Trường đã có quy tắc nội trú, nằm trong Cẩm nang nội trú, tức là cuốn quy định dành cho sinh viên ở ký túc xá của Đại học FPT. Nhưng chưa có hệ thống nào để vận hành các quy tắc đó tại đây. Vì vậy nhóm em không thay thế một phần mềm cũ, mà xây mới từ quy tắc.
>
> Một kỳ ở ký túc xá đi qua bốn giai đoạn, và hệ thống đi theo đúng bốn giai đoạn này.
>
> Trước kỳ, sinh viên đăng ký mới hoặc gia hạn, rồi trả tiền phòng của cả kỳ.
>
> Khi đóng đăng ký, mỗi bạn đã trả tiền được xếp một giường.
>
> Trong kỳ là việc hằng ngày: nhận phòng, báo sửa chữa, đổi phòng, trả phòng.
>
> Và sau kỳ là tính tiền điện nước, theo dõi những khoản còn nợ.
>
> Nhóm em muốn thầy cô nhớ hình ảnh bốn giai đoạn này, vì phần demo cũng đi đúng theo nó.

**Bản rút gọn**

> Cơ sở Tân Uyên là cơ sở mới, dự kiến tới bốn nghìn người học. Quy tắc đã có trong Cẩm nang nội trú của trường, nhưng chưa có hệ thống nào để vận hành. Một kỳ ở đi qua bốn giai đoạn: đăng ký và trả tiền, xếp giường, sinh hoạt trong kỳ, rồi tính điện nước và công nợ. CampusStay đi trọn cả bốn.

**Nếu bị hỏi**

- *Con số 4.000 lấy ở đâu?* Từ phần bối cảnh của đề tài. Đó là quy mô người học dự kiến của cơ sở, không phải số giường ký túc xá.
- *Sao không dùng hệ thống sẵn có của trường?* Nhóm không có quyền truy cập hệ thống sinh viên của trường. Danh sách sinh viên được nhập bằng tệp CSV hoặc Excel, đặt sau một lớp giao tiếp để sau này thay bằng kết nối trực tiếp.

---

## Slide 4. Vấn đề (40 giây)

**Nói đầy đủ**

> Nếu quản lý giường, tiền và thời hạn bằng tay, nhóm em thấy có ba chỗ dễ sai.
>
> Thứ nhất, một giường hứa cho hai người. Khi mở đăng ký, nhiều bạn cùng bấm một lúc trong khi số chỗ có hạn. Nếu không có một nơi đếm duy nhất thì rất dễ nhận quá số giường. Còn việc xếp giường bằng tay thì mất nhiều ngày.
>
> Thứ hai, tiền khó truy vết. Sinh viên chuyển khoản với nội dung tự gõ. Người thu tiền phải dò từng dòng để biết ai đã trả, trả đủ chưa, và khoản nào phải hoàn lại.
>
> Thứ ba, tranh chấp và trễ hạn. Hư hỏng đồ đạc, chia tiền điện nước, hạn trả phòng nếu chỉ nằm trên giấy thì tới lúc có khiếu nại sẽ không có gì để đối chiếu.
>
> Trong ba vấn đề này, vấn đề đầu gây hậu quả nặng nhất: chỉ cần đếm sai một lần là có một sinh viên đã trả tiền mà không có giường.
>
> Vì vậy nhóm em chọn một tình huống cao điểm để thiết kế và để đo: một nghìn sinh viên cùng giành năm trăm chỗ trong mười giây. Em xin nói rõ, đây là mức tải nhóm tự đặt ra để thử hệ thống, không phải số liệu khảo sát. Kết quả đo em sẽ trình bày ở phần kết luận.

**Bản rút gọn**

> Quản lý bằng tay dễ sai ở ba chỗ: một giường hứa cho hai người, tiền chuyển khoản không biết của ai, và tranh chấp không có gì để đối chiếu. Nặng nhất là chỗ đầu tiên. Nên nhóm em chọn một tình huống cao điểm để thiết kế và đo: một nghìn sinh viên giành năm trăm chỗ trong mười giây.

**Nếu bị hỏi**

- *Nhóm có khảo sát không?* Không. Vấn đề được rút ra từ yêu cầu của đề tài và Cẩm nang nội trú. Vì vậy bước tiếp theo nhóm đề nghị là cho ban quản lý ký túc xá và sinh viên dùng thử.

---

## Slide 5. Giải pháp (40 giây)

**Nói đầy đủ**

> Giải pháp của nhóm em là một hệ thống duy nhất chạy trọn một kỳ ký túc xá, từ lúc đăng ký tới lúc trả phòng và theo dõi nợ.
>
> Hệ thống chạy theo ba nguyên tắc.
>
> Một, trả tiền mới có giường. Đăng ký chỉ giữ chỗ tạm trong một thời hạn. Hết hạn mà chưa trả thì chỗ tự quay về cho người khác.
>
> Hai, điện nước tính một lần vào cuối kỳ, và chia theo số đêm mỗi người thật sự ở. Ai chuyển đi sớm thì trả ít hơn.
>
> Ba, không thu tiền cọc, vì Cẩm nang nội trú của trường không thu cọc riêng. Hư hỏng hay ở quá hạn thì lập hóa đơn riêng, có biên bản và ảnh làm chứng cứ.
>
> Cột giữa là phạm vi hệ thống: đăng ký, trả tiền và xếp phòng; nhận, đổi và trả phòng; điện nước, công nợ và hoàn tiền; sửa chữa, ca trực và kiểm tra phòng; đối soát ngân hàng, dự báo và nhật ký.
>
> Cột bên phải là những gì nhóm em chưa làm: dùng thử với ký túc xá thật, kết nối trực tiếp với hệ thống sinh viên của trường, app iOS, hợp đồng điện tử, và cho sinh viên tự chọn đúng một giường.

**Bản rút gọn**

> CampusStay là một hệ thống chạy trọn một kỳ ký túc xá, theo ba nguyên tắc: trả tiền mới có giường; điện nước tính một lần cuối kỳ, chia theo số đêm ở; và không thu cọc, đúng như Cẩm nang nội trú. Nhóm em chưa dùng thử với ký túc xá thật và chưa kết nối trực tiếp với hệ thống sinh viên của trường.

**Nếu bị hỏi**

- *Sao demo có chức năng không thấy trong hồ sơ?* Hồ sơ mô tả bản lúc nộp, là bản 3.0. Sau đó nhóm làm thêm phần vận hành hằng ngày, như sửa chữa, đổi phòng, kiểm tra phòng, đối soát và dự báo. Các luồng trong hồ sơ vẫn giữ nguyên và được kiểm thử lại tự động.
- *Sao không cho chọn giường?* Ở đây hệ thống xếp theo nhóm bạn và mức hợp nhau. Cho chọn giường thì bạn bấm nhanh nhất chiếm chỗ tốt và nhóm dễ bị tách.

---

## Slide 6. Tính năng chính (50 giây)

**Nói đầy đủ**

> Nhóm em gom chức năng thành sáu nhóm. Cả sáu đều đã xong. Phần demo đi qua năm nhóm đầu; nhóm thứ sáu nhóm em mở ngay nếu thầy cô muốn xem.
>
> Nhóm một, đăng ký và thanh toán. Hệ thống không bán vượt số chỗ. Mỗi hóa đơn có mã QR riêng, sinh viên quét và chuyển khoản thì hóa đơn tự xác nhận, không ai phải duyệt tay.
>
> Nhóm hai, xếp phòng. Bạn bè đăng ký cùng nhau được ở cùng nhau. Người còn lại được ghép theo thói quen sinh hoạt, và AI viết lời giải thích vì sao phòng này hợp nhau.
>
> Nhóm ba, nhận phòng tới trả phòng. Biên bản hỏi đúng danh sách tài sản của chính phòng đó, có ảnh kèm theo. Nhờ vậy khoản bồi thường nào cũng có chứng cứ.
>
> Nhóm bốn, điện nước và công nợ. Mỗi người một hóa đơn cho cả kỳ, chia theo số đêm ở và cộng lại khớp từng đồng.
>
> Nhóm năm, sửa chữa. Sinh viên báo hỏng thì phiếu tới thẳng người đang trực ở tòa đó, và chỉ khi sinh viên xác nhận đã xong thì phiếu mới đóng.
>
> Nhóm sáu, kiểm soát tài chính. Gồm đối soát với sao kê ngân hàng, dự báo kỳ tới, và một nhật ký mà ai sửa lén cũng bị phát hiện.

**Bản rút gọn**

> Có sáu nhóm tính năng, đều đã xong, và phần chính chiếu trực tiếp ngay sau đây. Đăng ký không bán vượt chỗ và tiền vào tự xác nhận. Xếp phòng giữ nhóm bạn ở cùng nhau. Nhận, trả phòng có biên bản theo tài sản của từng phòng. Điện nước chia theo đêm, khớp từng đồng. Phiếu sửa chữa tới thẳng người đang trực. Và phần tài chính có đối soát, dự báo và nhật ký chống sửa lén.

**Nếu bị hỏi**

- *Phiếu sửa chữa giao cho ai nếu có nhiều người trực?* Người đang trực tòa đó và đang giữ ít việc nhất. Không ai trực thì phiếu chờ quản lý giao.
- *Sinh viên không xác nhận thì sao?* Quá 3 ngày (chỉnh được trong Cấu hình) thì phiếu tự đóng.

---

## Slide 7. Kiến trúc (75 giây)

[Chỉ tay theo hình, đi từ trái sang phải. Nên nói chậm ở slide này.]

**Nói đầy đủ**

> Đây là kiến trúc tổng quan. Em xin đi từ trái sang phải.
>
> Bên trái là người dùng. Sinh viên dùng app Android viết bằng Flutter, hoặc dùng web. Nhân viên, quản lý và quản trị dùng web viết bằng React.
>
> Mọi yêu cầu đi qua Cloudflare bằng HTTPS, theo một đường hầm vào máy chủ. Nhờ vậy ngoài cổng SSH để quản trị, máy chủ không mở cổng nào ra Internet.
>
> Vào trong máy chủ, mọi thứ chạy bằng Docker Compose. nginx nhận yêu cầu, trả tệp của trang web và chuyển phần còn lại cho backend.
>
> Backend là khối ở giữa. Nhóm em chọn một ứng dụng duy nhất, bên trong chia theo từng mảng nghiệp vụ: đăng ký và xếp phòng, nhận và trả phòng, thanh toán và điện nước, sửa chữa và kiểm tra phòng, đối soát và dự báo. Mọi quy tắc nằm ở backend. Web và app chỉ hiển thị, nên không thể lách quy tắc bằng cách sửa giao diện.
>
> Dữ liệu nằm trong PostgreSQL. Ảnh biên bản nằm trong thư mục riêng trên máy chủ. Cả hai được sao lưu lên Cloudflare R2 lúc hai giờ sáng mỗi ngày.
>
> Bên phải là các dịch vụ ngoài. VietQR tạo ảnh mã QR. SePay báo cho hệ thống khi có tiền vào tài khoản ngân hàng. Firebase gửi thông báo tới điện thoại. Gmail gửi thư. Và Claude viết lời giải thích.
>
> Trên hình có ba loại đường. Đường đen là yêu cầu mà người gọi phải chờ kết quả, đường xám nét đứt là trả lời. Đường màu cam là việc chạy nền, như gửi email, gửi thông báo và sao lưu. Tách như vậy thì khi hộp thư chậm, sinh viên vẫn thanh toán bình thường.
>
> Riêng với AI, em muốn nhấn mạnh một điểm: Claude chỉ viết lời giải thích, không quyết định ai ở phòng nào hay ai trả bao nhiêu tiền. Tắt AI đi, hệ thống vẫn xếp phòng và thu tiền như thường.

**Bản rút gọn**

> Từ trái sang phải: sinh viên dùng app hoặc web, nhân viên dùng web. Mọi yêu cầu đi qua Cloudflare vào nginx rồi tới backend. Ngoài SSH, máy chủ không mở cổng nào.
>
> Backend là một ứng dụng duy nhất chia theo mảng nghiệp vụ, và giữ mọi quy tắc. PostgreSQL giữ dữ liệu, sao lưu mỗi đêm.
>
> Bên phải là dịch vụ ngoài: VietQR tạo mã, SePay báo tiền vào, Firebase và Gmail gửi thông báo. Đường màu cam là việc chạy nền, nên thư chậm không làm nghẽn thanh toán. Còn Claude chỉ viết lời giải thích, không quyết định gì.

**Nếu bị hỏi**

- *Sao không dùng microservices?* Nhóm nhỏ, thời gian một học kỳ, chạy trên một máy chủ. Quan trọng hơn, khóa chống bán vượt cần nằm trong cùng một cơ sở dữ liệu; tách ra nhiều dịch vụ thì khó giữ đúng.
- *Máy chủ hỏng thì sao?* Hệ thống ngừng, vì chỉ có một máy. Có bản sao lưu mỗi đêm và hướng dẫn dựng lại trên máy khác. Mất nhiều nhất là dữ liệu từ lần sao lưu gần nhất.
- *SePay báo giả thì sao?* Lời gọi phải kèm khóa bí mật, sai khóa là bị từ chối. Cùng một giao dịch gửi lại nhiều lần thì chỉ tính một lần.
- *Gửi gì cho AI?* Câu trả lời khảo sát và điểm của "Bạn 1", "Bạn 2". Không gửi tên, mã số sinh viên, email hay số phòng.

---

## Slide 8. Công nghệ (60 giây)

**Nói đầy đủ**

> Về công nghệ, nhóm em chọn mỗi tầng một ngôn ngữ chính để dễ bảo trì.
>
> Phía giao diện, web dùng React với Ant Design, vì màn hình của nhân viên có nhiều bảng và biểu mẫu mà bộ thư viện này đã có sẵn. App dùng Flutter.
>
> Phía backend là Java 21 và Spring Boot, là hướng chính của nhóm. Phần gọi AI dùng thư viện Java chính thức của Claude.
>
> Cơ sở dữ liệu là PostgreSQL. Lý do chính là tính năng khóa của nó: nhóm em dùng khóa này để bảo đảm không bán vượt chỗ. Cấu trúc bảng được quản lý bằng Flyway, nên mỗi lần thay đổi đều có đánh số và chạy lại được trên máy khác.
>
> Phần triển khai gọn trong một máy chủ với Docker Compose. Mỗi lần đẩy mã lên GitHub, GitHub Actions tự chạy kiểm thử.
>
> Về kiểm thử, có một điểm nhóm em chọn kỹ: các kiểm thử backend chạy trên PostgreSQL thật, bật lên trong Docker bằng Testcontainers, chứ không dùng cơ sở dữ liệu giả. Vì phần dễ sai nhất của hệ thống là khóa và giao dịch, mà cơ sở dữ liệu giả thì không thử được. Còn kiểm thử tải dùng k6.
>
> Cuối cùng là bốn tích hợp ngoài: SePay, VietQR, Firebase và Gmail.

**Bản rút gọn**

> Web dùng React và Ant Design, app dùng Flutter. Backend là Java 21 với Spring Boot, hướng chính của nhóm. Nhóm chọn PostgreSQL vì cần khóa của nó để không bán vượt chỗ. Tất cả chạy bằng Docker trên một máy chủ, và mỗi lần đẩy mã thì GitHub Actions tự kiểm thử. Kiểm thử chạy trên PostgreSQL thật, không dùng cơ sở dữ liệu giả.

**Nếu bị hỏi**

- *Sao chưa có app iOS?* Để phạm vi vừa một học kỳ. Flutter dùng lại được phần lớn mã, nhưng nhóm chưa dựng và chưa thử trên iPhone.
- *Có dùng AI để viết mã không?* **Có, và nên trả lời thẳng.** Report 7 đã khai: phần lớn mã và tài liệu được viết bằng Claude Code dưới sự chỉ đạo của nhóm. Nhóm cung cấp nguồn, chọn phương án, duyệt đặc tả, kiểm tra màn hình. Nói thêm một ví dụ do chính nhóm quyết định, như bỏ tiền cọc sau khi đọc Cẩm nang.

---

## Slide 9. Vai trò người dùng (40 giây)

**Nói đầy đủ**

> Hệ thống có bốn vai trò, và mỗi vai trò chỉ thấy phần việc của mình.
>
> Sinh viên đăng ký hoặc gia hạn, trả tiền bằng mã QR, báo hỏng, xin đổi phòng, và làm thủ tục nhận, trả phòng.
>
> Nhân viên ký túc xá đứng quầy: cho nhận và trả phòng, sửa chữa theo phiếu, kiểm tra phòng, ghi chỉ số điện nước.
>
> Quản lý ký túc xá đặt kỳ học và giá, xếp phòng, duyệt đơn, xử lý khiếu nại và chia ca trực.
>
> Quản lý cũng ghép các khoản tiền chưa rõ, đối soát với sao kê, hoàn tiền và theo dõi nợ.
>
> Quản trị hệ thống tạo tài khoản, phân quyền, khóa tài khoản và kiểm tra nhật ký.
>
> Quyền được kiểm tra ở máy chủ, không chỉ ẩn nút trên màn hình. Ví dụ, nhân viên quầy không xem được số liệu tiền, dù có biết địa chỉ của trang đó.
>
> Trong phần demo, để đỡ mất thời gian đăng nhập qua lại, nhóm em dùng một tài khoản giữ đủ các quyền của nhân viên. Ngoài thực tế, mỗi người một tài khoản với đúng vai trò của mình.

**Bản rút gọn**

> Có bốn vai trò: sinh viên, nhân viên quầy, quản lý và quản trị. Mỗi người chỉ thấy phần việc của mình, và quyền được kiểm tra ở máy chủ chứ không chỉ ẩn nút. Trong demo, nhóm em dùng một tài khoản giữ đủ quyền để đỡ phải đăng nhập lại; thực tế thì mỗi người một tài khoản.

**Nếu bị hỏi**

- *Đổi quyền thì bao lâu có hiệu lực?* Ngay lập tức. Khóa tài khoản cũng vậy.
- *Sinh viên đăng nhập bằng gì?* Mã số sinh viên và mã dùng một lần gửi qua email, không có mật khẩu.

---

## Slide 10. Luồng chính (45 giây)

**Nói đầy đủ**

> Nếu chỉ nhớ một luồng, xin thầy cô nhớ luồng này: từ đơn đăng ký tới một chiếc giường. Nguyên tắc là trả tiền mới có giường, chứ không phải đăng ký là có.
>
> Bước một, sinh viên chọn loại phòng, đi một mình hoặc theo nhóm.
>
> Bước hai, hệ thống giữ chỗ. Nó khóa đúng loại phòng đó lại, đếm số chỗ còn, rồi mới giữ. Chỗ được giữ có thời hạn, mặc định hai mươi bốn giờ.
>
> Bước ba, sinh viên quét mã QR và chuyển khoản. SePay báo có tiền, hóa đơn tự chuyển thành đã trả. Lát nữa nhóm em sẽ chuyển một khoản tiền thật để thầy cô thấy bước này.
>
> Bước bốn, khi đóng đăng ký, quản lý xem trước kết quả xếp phòng, xem ai chưa xếp được và vì sao, rồi mới bấm xác nhận.
>
> Bước năm, sinh viên tới nhận phòng, xác nhận biên bản theo danh sách tài sản của phòng, có ảnh.
>
> Phần dưới là khi có chuyện sai. Hết chỗ thì đơn bị từ chối ngay, không bao giờ nhận vượt. Không trả tiền đúng hạn thì chỗ tự quay về cho người khác. Còn nếu tiền tới trễ: còn chỗ thì đơn được khôi phục, hết chỗ thì khoản tiền vào danh sách phải hoàn, không bị thất lạc.

**Bản rút gọn**

> Đây là luồng quan trọng nhất, và nguyên tắc là trả tiền mới có giường. Sinh viên đăng ký, hệ thống khóa và đếm lại rồi mới giữ chỗ, có thời hạn. Sinh viên quét QR, tiền vào thì hóa đơn tự xác nhận. Quản lý xem trước rồi mới xác nhận xếp phòng. Hết hạn mà chưa trả thì chỗ quay về; tiền tới trễ mà hết chỗ thì vào danh sách hoàn tiền.

**Nếu bị hỏi**

- *Chuyển thiếu hoặc thừa thì sao?* Thiếu thì ghi nhận một phần và chờ phần còn lại, chưa có giường. Thừa thì đơn vẫn được xác nhận, phần thừa vào danh sách hoàn.
- *Ghi sai nội dung chuyển khoản thì sao?* Khoản đó nằm ở danh sách chưa khớp để quản lý ghép tay. Sinh viên cũng có nút báo đã chuyển khoản.
- *Đã trả tiền mà không đến ở?* Sau 14 ngày hệ thống tự hủy và trả giường. Mức hoàn tiền chỉnh được trong Cấu hình, nhóm để mặc định 0%. Bạn có lý do thì xin nhận phòng muộn trước.

---

## Slide 11. Vào phần demo (20 giây)

**Nói đầy đủ**

> Bây giờ nhóm em xin chuyển sang phần trình diễn trực tiếp trên campusstay.bid.
>
> Nhóm em sẽ đi theo bốn sinh viên, gọi là A, B, C và D, từ đợt gia hạn tới hết kỳ sau. A ở lại rồi xin rời giữa kỳ. B vi phạm và ở lì quá hạn. C xin đổi phòng. D là sinh viên mới, vào đúng chiếc giường B vừa rời. Phần nền cam đậm hơn ở cuối mỗi ô là chỗ có vấn đề.
>
> Để đi hết sáu tháng trong chưa tới ba mươi phút, hệ thống có một đồng hồ demo mà nhóm em tua được, từ đầu tháng mười một tới cuối tháng tư. Khi tua, những việc tới hạn sẽ tự chạy đúng như ngoài thực tế.
>
> Sinh viên và số liệu trong demo là giả lập. [Chỉ nói câu sau nếu chuyển khoản thật] Riêng lúc D đăng ký, nhóm em sẽ quét mã QR và chuyển một khoản tiền thật, hai triệu rưỡi, để thầy cô thấy hệ thống nhận tiền từ ngân hàng thật.

**Bản rút gọn**

> Nhóm em xin chuyển sang demo trực tiếp: bốn sinh viên, một vòng đời từ gia hạn tới tất toán, có cả những chỗ bị chặn và tranh chấp. Dữ liệu là giả lập và đồng hồ demo tua được.

[Chuyển sang trình duyệt. Lời nói từng cảnh nằm trong `docs/demo/kich-ban-bao-ve.md`, cột "Ý nghĩa". Demo xong thì quay lại slide 12.]

---

## Slide 12. Kết luận (30 tới 40 giây)

**Nói đầy đủ**

> Em xin tóm lại ba kết quả.
>
> Thứ nhất, không chỗ nào bị bán vượt. Khi đo tải, một nghìn sinh viên ảo giành năm trăm chỗ trong mười giây, hệ thống nhận đúng năm trăm đơn và từ chối đúng năm trăm.
>
> Thứ hai, hai trăm sáu mươi chín trên hai trăm bảy mươi ca kiểm thử đạt. Ca duy nhất không đạt là thời gian phản hồi lúc cao điểm: chín mươi lăm phần trăm yêu cầu được trả lời trong một phẩy sáu sáu giây, trong khi mục tiêu nhóm đặt ra là một giây. Ở mức sáu trăm người thì đạt, khoảng một phần ba giây. Nguyên nhân là máy chủ hai nhân đã chạy hết công suất. Hệ thống chậm lại chứ không sai và không lỗi.
>
> Thứ ba, cả bốn vai trò cùng làm việc trên một hệ thống đang chạy tại campusstay.bid, đúng như thầy cô vừa xem.
>
> Nhóm em cũng xin nói thẳng những gì chưa có. Chưa có nhân viên hay sinh viên ký túc xá nào dùng thử. Phiếu sửa chữa chưa có ô chi phí, nên tiền sửa do nhân viên nhập lúc tất toán. Và phần đối soát mới thử với sao kê giả lập.
>
> Vì vậy bốn việc tiếp theo là: cho người dùng thật dùng thử, đưa thời gian phản hồi xuống dưới một giây, ghi chi phí ngay trên phiếu sửa chữa, và thử đối soát với sao kê thật.
>
> Điều nhóm em tự tin nhất là phần lõi: chỗ ở, tiền và chứng cứ đều có quy tắc rõ ràng, có kiểm thử và truy lại được.

**Bản rút gọn**

> Ba kết quả: một nghìn sinh viên ảo giành năm trăm chỗ mà không chỗ nào bán vượt; 269 trên 270 ca kiểm thử đạt; và cả bốn vai trò dùng chung một hệ thống đang chạy. Ca không đạt là thời gian phản hồi lúc cao điểm, 1,66 giây so với mục tiêu một giây. Hệ thống chưa có người dùng thật thử, nên đó là bước tiếp theo quan trọng nhất.

**Nếu bị hỏi**

- *Làm sao đạt dưới 1 giây?* Hai việc: rút gọn truy vấn đang chạy trong lúc giữ khóa, và nâng máy chủ từ 2 lên 4 nhân. Chưa làm nên nhóm không hứa con số.
- *Số đo có phải của bản hiện tại không?* Không. Số ở mức 1.000 người đo ngày 11/12 trên bản cũ hơn. Đo lại ngày 15/12 chỉ tới mức 600 người, kết quả tương đương; mức 1.000 chưa đo lại được vì kết nối từ máy đo bị đứt.
- *Ca kiểm thử chạy tự động bao nhiêu?* 230 trên 270, khoảng 85%.

---

## Slide 13. Cảm ơn (10 giây, rồi hỏi đáp)

**Nói đầy đủ**

> Phần trình bày của nhóm em đến đây là hết. Nhóm em cảm ơn quý thầy cô đã lắng nghe.
>
> Hệ thống vẫn đang mở tại campusstay.bid, nên nếu thầy cô muốn xem lại phần nào, nhóm em có thể mở ngay. Nhóm em xin nghe câu hỏi và góp ý của thầy cô.

**Bản rút gọn**

> Nhóm em cảm ơn quý thầy cô đã lắng nghe, và xin nghe câu hỏi của thầy cô.

**Cách trả lời khi hỏi đáp**

1. Trả lời thẳng câu hỏi trong một câu trước, giải thích sau.
2. Có slide dự phòng thì gõ số slide rồi Enter.
3. Không biết thì nói: "Phần này nhóm em chưa làm" hoặc "nhóm em chưa đo", đừng đoán số.

---

# Slide dự phòng: thuật toán

Mỗi slide có câu trả lời ngắn 10 giây để nói trước, rồi mới tới phần giải thích.

## Slide 14. Mục lục bảy thuật toán

> Hệ thống có bảy thuật toán. Cả bảy đều là công thức cố định: cùng dữ liệu vào thì luôn ra cùng kết quả. Không cái nào do AI quyết định.
>
> Ba thuật toán đầu lo chỗ ở: không bán vượt, chấm điểm hợp nhau, và xếp phòng. Ba thuật toán tiếp theo lo tiền: chia điện nước, dự báo kỳ tới và đối soát ngân hàng. Thuật toán cuối bảo vệ nhật ký.
>
> AI chỉ làm hai việc sau khi đã có kết quả: giải thích vì sao một phòng hợp nhau, và viết nhận xét cho bản dự báo. Thầy cô muốn xem thuật toán nào, em xin mở ngay slide đó.

**Nếu bị hỏi**

- *Lời giải thích của AI có đúng không?* Nhóm kiểm tay 10 phòng trong dữ liệu demo ngày 19/12: cả 10 khớp với câu trả lời khảo sát, mỗi lời về trong vòng 9 giây. Đây là mẫu nhỏ, trên dữ liệu giả lập.
- *AI hỏng thì sao?* Không có lời giải thích, còn xếp phòng vẫn xác nhận được bình thường.

---

## Slide 15. Không bán vượt chỗ

**Trả lời ngắn**

> Ai muốn giữ chỗ phải lấy khóa trước, rồi mới đếm. Nên hai người bấm cùng lúc thì vẫn xếp hàng, và người thứ hai luôn thấy số chỗ mới nhất.

**Giải thích**

> Ví dụ còn đúng một chỗ, bạn A và bạn B bấm cùng một lúc.
>
> Nếu làm đơn giản, cả hai cùng đếm thấy còn một chỗ, rồi cả hai cùng giữ. Vậy là bán vượt.
>
> Ở đây, trước khi đếm, mỗi yêu cầu phải lấy một khóa trong cơ sở dữ liệu. Khóa gắn với ba giá trị: kỳ học, loại phòng và giới tính. A lấy được khóa trước, đếm thấy còn một chỗ, ghi đơn, xong thì khóa tự nhả. B đứng chờ. Tới lượt, B đếm lại, thấy không còn, và nhận thông báo hết chỗ.
>
> Điểm thứ hai: số chỗ còn không lưu thành một con số, mà mỗi lần đều đếm từ dữ liệu. Lấy số giường dùng được, trừ giường đã có người, trừ đơn đang giữ còn hạn, trừ đơn đã trả tiền đang chờ xếp. Vì không lưu nên không có con số nào để bị lệch.
>
> Cái giá phải trả là những người cùng muốn một loại phòng, cùng giới tính thì phải chờ nhau. Người chọn loại phòng khác không phải chờ.
>
> Nhóm em kiểm chứng bằng hai cách: kiểm thử tự động cho hai mươi người giành năm chỗ, luôn đúng năm người được; và đo tải một nghìn người giành năm trăm chỗ, không vượt chỗ nào.

**Nếu hỏi sâu hơn**

- *Khóa gì?* `pg_advisory_xact_lock`, khóa theo giao dịch của PostgreSQL. Giao dịch kết thúc hay lỗi giữa chừng thì khóa tự nhả.
- *Sao không khóa cả bảng?* Vì sẽ bắt cả những người không tranh nhau phải chờ.
- *Sao không dùng cột đếm số chỗ?* Mỗi lần hủy, hết hạn hay đổi phòng đều phải nhớ cập nhật; quên một chỗ là lệch.

---

## Slide 16. Điểm hợp nhau

**Trả lời ngắn**

> Mỗi bạn trả lời sáu câu về thói quen. Hệ thống đo hai người khác nhau bao nhiêu, đổi ra điểm từ 0 tới 100, rồi cộng thêm nếu cùng khóa hoặc cùng ngành.

**Giải thích**

> Sáu câu hỏi là giờ ngủ, giờ dậy, mức gọn gàng, chịu ồn, tiếp khách và học trong phòng. Mỗi câu trả lời từ một tới năm.
>
> Trong ví dụ, An và Bình chỉ khác nhau ở giờ ngủ, lệch một, và mức chịu ồn, lệch hai. Bình phương lên rồi cộng lại được một cộng bốn bằng năm.
>
> Mức khác nhau lớn nhất có thể là mỗi câu lệch bốn, bình phương là mười sáu, nhân sáu câu là chín mươi sáu.
>
> Điểm thói quen là một trừ căn năm chia căn chín mươi sáu, nhân một trăm, ra 77,2 điểm.
>
> Thói quen chiếm 60%, nên góp 46,3 điểm. Hai bạn cùng khóa K18 nên cộng 25. Khác ngành nên không được 15 điểm cuối. Tổng là 71,3.
>
> Vì sao phải bình phương? Để một câu lệch nhiều bị tính nặng hơn nhiều câu lệch ít. Một bạn ngủ rất sớm ở với một bạn thức rất khuya thì khó hợp hơn là khác nhau chút ít ở nhiều thứ.
>
> Nếu một bạn bỏ trống câu nào thì câu đó không tính. Không có câu chung nào thì phần thói quen lấy mức trung tính là 50, để không ai bị thiệt hay được lợi vì không làm khảo sát.
>
> Giới hạn: tỷ lệ 60, 25, 15 là mức nhóm em chọn để bắt đầu. Quản lý chỉnh được trong phần Cấu hình, nhưng nhóm chưa kiểm chứng với người ở thật.

**Nếu hỏi sâu hơn**

- *Công thức này tên gì?* Khoảng cách Euclid có trọng số, chuẩn hóa về thang 0 tới 100. Mỗi câu có trọng số từ 1 tới 5; ví dụ trên slide để tất cả bằng 1.
- *Kiểm chứng thế nào?* Sau một kỳ, so điểm của phòng với số đơn xin đổi phòng và khiếu nại, rồi chỉnh trọng số.

---

## Slide 17. Xếp phòng

**Trả lời ngắn**

> Nhóm bạn được xếp trước và không bị tách. Sau đó mỗi giường trống nhận người hợp nhất với những người đang ở trong phòng.

**Giải thích**

> Trước hết, sinh viên được chia theo loại phòng và giới tính, mỗi cụm xếp riêng.
>
> Bước một, xếp nhóm. Nhóm đông xếp trước, vào phòng mà sau khi xếp còn dư ít giường nhất. Nhóm nhỏ dễ tìm chỗ hơn nên để sau. Nhóm không bị tách, trừ khi quản lý cho phép.
>
> Bước hai, lấp phòng đang có người. Mỗi giường trống nhận bạn có điểm trung bình cao nhất với những người trong phòng.
>
> Bước ba, mở phòng mới. Bạn trả tiền sớm nhất vào trước, rồi tìm những bạn hợp nhất cho tới khi phòng đầy mới mở phòng tiếp theo.
>
> Bước bốn, ai chưa xếp được thì hệ thống báo rõ lý do cho quản lý quyết định.
>
> Trong demo, lần xem trước thứ nhất xếp được ba mươi ba người, còn bảy người là một nhóm bảy bạn không phòng nào chứa vừa. Quản lý cho phép tách nhóm thì xếp đủ bốn mươi.
>
> Đây là thuật toán tham lam: mỗi bước chọn cái tốt nhất lúc đó. Nó cho kết quả tốt nhưng không bảo đảm là tốt nhất tuyệt đối. Nhóm em chấp nhận, vì đổi lại nó chạy nhanh, hai nghìn sinh viên dưới hai giây, và mỗi giường đều giải thích được vì sao.

**Nếu hỏi sâu hơn**

- *Sao không tìm cách tốt nhất?* Chia người vào phòng nhiều chỗ sao cho tổng điểm cao nhất là bài toán rất khó khi số người lớn. Kết quả lại khó giải thích cho sinh viên.
- *Hai người bằng điểm thì sao?* Ai trả tiền trước được trước. Vẫn bằng thì lấy mã sinh viên nhỏ hơn trong hệ thống. Nhờ vậy chạy lại luôn ra cùng kết quả.
- *Thuật toán có thiên vị ai không?* Người trả tiền sớm có lợi thế khi hòa điểm. Đó là lựa chọn có chủ ý và công khai.

---

## Slide 18. Chia tiền điện nước

**Trả lời ngắn**

> Chỉ thu phần vượt định mức, chia theo số đêm mỗi người ở, và tổng các phần luôn đúng bằng tiền của phòng, không lệch đồng nào.

**Giải thích**

> Lấy đúng phòng của bạn Bích trong demo, phòng DOM_B-102. Mỗi phòng có định mức cho cả kỳ là hai trăm số điện và mười hai khối nước. Phòng này dùng vượt hai trăm bảy mươi hai số điện và tám phẩy tám khối nước. Nhân đơn giá thì được bảy trăm sáu mươi tám nghìn đồng.
>
> Phòng có bốn người. Ba bạn ở một trăm mười sáu đêm, một bạn ở một trăm mười bốn đêm. Tổng là bốn trăm sáu mươi hai đêm.
>
> Mỗi người trả bảy trăm sáu mươi tám nghìn, nhân số đêm của mình, chia bốn trăm sáu mươi hai. Bích trả một trăm chín mươi hai nghìn tám trăm ba mươi mốt đồng, đúng số trên hóa đơn ở cảnh 8.
>
> Kết quả ra số lẻ. Nếu ai cũng làm tròn xuống thì phòng thiếu một đồng. Đồng này trao cho bạn có phần lẻ lớn nhất. Cộng lại vừa đúng bảy trăm sáu mươi tám nghìn.
>
> Một đồng thì nhỏ, nhưng nếu phòng nào cũng lệch một ít thì cuối kỳ sổ thu chi không khớp, và không ai biết lệch ở đâu.

**Nếu hỏi sâu hơn**

- *Phương pháp này tên gì?* Phương pháp số dư lớn nhất, cũng dùng để chia ghế trong bầu cử theo tỷ lệ.
- *Đổi phòng giữa kỳ thì sao?* Đêm đổi phòng tính cho phòng mới, nên không đêm nào bị tính hai lần.
- *Điện còn dư có bù cho nước không?* Không, hai phần tính riêng.
- *Muốn chia đều thì sao?* Có sẵn trong cấu hình.

---

## Slide 19. Dự báo kỳ tới

**Trả lời ngắn**

> Lấy số người đang ở nhân với tỷ lệ gia hạn, cộng số người mới. Hai con số này học từ các kỳ trước bằng công thức, không phải AI.

**Giải thích**

> Có hai thứ phải ước lượng: bao nhiêu phần trăm ở lại, và bao nhiêu người mới vào.
>
> Nếu đã biết từ ba kỳ trở lên, và có số của cùng mùa năm trước, thì lấy số của kỳ đó. Vì kỳ mùa thu thường giống mùa thu năm trước hơn là giống mùa hè vừa qua. Không có thì lấy trung bình ba kỳ gần nhất.
>
> Số nào chưa biết thì để là chưa biết, không coi là số không. Coi là số không thì dự báo sẽ bị kéo xuống sai.
>
> Hệ thống còn tự chấm mình: giả vờ quay về từng kỳ cũ, dự báo kỳ đó chỉ bằng những kỳ trước nó, rồi so với thực tế. Biểu đồ trên slide là kết quả, lệch trung bình 12,9 điểm phần trăm.
>
> Hai kỳ đầu lệch nhiều, 20 và 34 điểm, vì lúc đó mới có một, hai kỳ để dựa vào. Từ khi có ba kỳ trở lên, mức lệch chỉ còn từ 0,5 tới 6 điểm.
>
> Em xin nói rõ: số các kỳ cũ trong demo là giả lập. Nên các con số này chỉ cho thấy cách tự chấm hoạt động, chưa nói gì về độ chính xác ở ký túc xá thật.

**Nếu hỏi sâu hơn**

- *Sao không dùng học máy?* Mới có vài kỳ dữ liệu. Quá ít để học, mà kết quả lại khó giải thích.
- *AI làm gì ở đây?* Chỉ viết vài câu nhận xét dựa trên số đã tính. Nhận xét có con số lạ thì bị bỏ. Phần này nhóm mới thử với bản giả lập AI, chưa có số đo chất lượng khi gọi Claude thật.
- *Dự báo vượt số giường thì sao?* Số người ở được chặn ở số giường, phần dư hiện riêng là số người thiếu chỗ.

---

## Slide 20. Đối soát ngân hàng

**Trả lời ngắn**

> So sao kê ngân hàng với sổ của hệ thống qua ba lượt, từ chắc chắn nhất tới ít chắc hơn. Chỗ nào không rõ thì để người quyết định, hệ thống không đoán.

**Giải thích**

> Lượt một, cùng mã giao dịch và cùng số tiền: khớp.
>
> Lượt hai, cùng mã giao dịch nhưng khác số tiền: báo lệch tiền.
>
> Lượt ba, dành cho khoản không khớp được bằng mã. Hệ thống tìm khoản có cùng mã hóa đơn, cùng số tiền, cách nhau không quá một ngày, và mỗi bên chỉ có đúng một ứng viên. Có hai ứng viên giống nhau thì không ghép, để người xem.
>
> Còn dư ở phía ngân hàng nghĩa là tiền đã vào mà hệ thống chưa ghi. Quản lý ghi vào đúng hóa đơn.
>
> Còn dư ở phía hệ thống nghĩa là có người ghi tay một khoản mà ngân hàng không có. Đây là trường hợp đáng chú ý nhất, vì có thể là ghi khống. Người đã ghi khoản đó không tự đóng được, phải có người khác giải trình.
>
> Trong demo, kết quả là chín mươi lăm khoản khớp và mỗi loại sai lệch một khoản.

**Nếu hỏi sâu hơn**

- *Chuyển khoản sát nửa đêm thì sao?* Hệ thống đọc thêm một ngày ở mỗi đầu khoảng thời gian.
- *Đã thử với sao kê thật chưa?* Chưa. Mới thử với tệp giả lập, nên tệp của từng ngân hàng có thể cần chỉnh cách đọc cột.
- *Quản lý sửa tệp sao kê trước khi tải lên thì sao?* Hệ thống không biết được. Đây là giới hạn; cách xử lý là lấy sao kê thẳng từ ngân hàng.

---

## Slide 21. Nhật ký chống sửa lén

**Trả lời ngắn**

> Mỗi dòng nhật ký mang dấu niêm phong tính từ nội dung của nó và dấu của dòng trước. Sửa một dòng thì dấu không còn khớp, và hệ thống chỉ ra đúng dòng đó.

**Giải thích**

> Có thể hình dung như một cuốn sổ mà mỗi trang chép lại con dấu của trang trước.
>
> Trên slide, dòng 42 bị sửa thẳng trong cơ sở dữ liệu. Khi kiểm tra, hệ thống tính lại dấu từ nội dung hiện tại và thấy không khớp với dấu đã lưu.
>
> Xóa hoặc chèn một dòng ở giữa thì mối nối giữa hai dòng bị đứt. Xóa những dòng cuối thì phát hiện nhờ so với lần kiểm tra đạt gần nhất. Ảnh biên bản cũng có dấu riêng, thay ảnh là biết.
>
> Khi thử, nhóm em đã sửa lén một dòng ngay trên máy chủ, và hệ thống báo đỏ đúng dòng đó.
>
> Giới hạn em xin nói thẳng: cách này phát hiện được, chứ không ngăn được. Người có toàn quyền trên cơ sở dữ liệu vẫn có thể viết lại cả chuỗi và cả lịch sử kiểm tra. Hướng làm tiếp là định kỳ gửi con dấu cuối cùng ra một nơi bên ngoài mà người đó không sửa được.

**Nếu hỏi sâu hơn**

- *Dấu tính bằng gì?* Hàm băm SHA-256.
- *Đây có phải blockchain không?* Cùng ý tưởng nối bằng mã băm, nhưng chỉ có một nơi giữ, không có nhiều bên cùng xác nhận. Nhóm không gọi là blockchain.
- *Nhiều người ghi cùng lúc có rẽ nhánh không?* Không. Có một khóa lúc ghi dòng cuối, nên chuỗi luôn thẳng.
- *Sinh viên xin xóa dữ liệu thì nhật ký tính sao?* Thông tin nhận dạng trong hồ sơ được ẩn, còn dòng nhật ký giữ lại kèm mã số sinh viên để chuỗi không đứt.
