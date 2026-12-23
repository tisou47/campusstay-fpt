package vn.edu.fpt.campusstay.settings;

import java.math.BigDecimal;

/**
 * Every system parameter is declared here: a new parameter means new logic that reads it, which means code.
 * The admin screen edits values only. Defaults are placeholders until the dorm gives real figures.
 */
public enum SettingKey {
    ELEC_PRICE_PER_KWH(SettingType.MONEY, "FINANCE", "2500", 0, 100_000,
            "Đơn giá điện cho phần vượt định mức (VNĐ/kWh). Đổi giá trị áp dụng cho lần xem trước và phát hành sau đó; "
                    + "đợt tính điện nước của kỳ đã phát hành giữ đơn giá cũ."),
    WATER_PRICE_PER_M3(SettingType.MONEY, "FINANCE", "10000", 0, 1_000_000,
            "Đơn giá nước cho phần vượt định mức (VNĐ/m³). Đổi giá trị áp dụng cho lần xem trước và phát hành sau đó; "
                    + "đợt tính điện nước của kỳ đã phát hành giữ đơn giá cũ."),
    UTILITY_SPLIT_MODE("FINANCE", "NIGHTS", "^(NIGHTS|EQUAL)$", "Chỉ nhận NIGHTS hoặc EQUAL",
            "Cách chia tiền điện nước vượt định mức cho người ở trong phòng: NIGHTS = theo số đêm ở trong kỳ; "
                    + "EQUAL = chia đều cho mọi người có ít nhất một đêm ở. Áp dụng cho lần xem trước sau đó."),
    UTILITY_DUE_DAYS(SettingType.INTEGER, "FINANCE", "10", 1, 60,
            "Số ngày sinh viên có để trả hóa đơn điện nước, tính từ lúc quản lý KTX phát hành."),
    HOLD_HOURS(SettingType.INTEGER, "REGISTRATION", "24", 1, 168,
            "Số giờ giữ chỗ chờ thanh toán sau khi sinh viên đăng ký; quá hạn thì đơn bị hủy và trả suất."),
    PAYMENT_REPORT_HOLD_HOURS(SettingType.INTEGER, "REGISTRATION", "24", 1, 168,
            "Số giờ giữ chỗ tối thiểu kể từ lúc sinh viên báo đã chuyển khoản lần đầu, trong lúc chờ quản lý KTX kiểm tra."),
    GUEST_KEEP_DAYS(SettingType.INTEGER, "REGISTRATION", "90", 30, 365,
            "Số ngày giữ họ tên, quan hệ, năm sinh của người thân, tính từ ngày gia đình; quá hạn thì tự xóa."),
    NO_SHOW_DAYS(SettingType.INTEGER, "REGISTRATION", "14", 1, 60,
            "Số ngày kể từ ngày vào ở (đợt 1 là ngày bắt đầu kỳ) mà sinh viên chưa nhận phòng thì bị coi là không đến, "
                    + "giường được trả lại."),
    LATE_CHECKIN_MAX_DAYS(SettingType.INTEGER, "REGISTRATION", "14", 1, 60,
            "Số ngày tối đa sau hạn nhận phòng mà sinh viên được xin nhận phòng muộn; quản lý duyệt từng đơn."),
    CHECKIN_EARLY_DAYS(SettingType.INTEGER, "REGISTRATION", "3", 0, 14,
            "Số ngày trước ngày vào ở (đợt 1 là ngày bắt đầu kỳ) mà sinh viên đã được nhận phòng (check-in)."),
    CREDIT_START(SettingType.INTEGER, "REGISTRATION", "100", 1, 1000,
            "Điểm uy tín ban đầu của mọi sinh viên. Điểm hiện tại = điểm này trừ tổng điểm trừ của các vi phạm chưa hủy; "
                    + "đổi giá trị thì điểm của mọi sinh viên đổi theo ngay."),
    CREDIT_MIN_TO_REGISTER(SettingType.INTEGER, "REGISTRATION", "50", 0, 1000,
            "Điểm uy tín tối thiểu để tạo đơn gia hạn hoặc đơn đăng ký mới. Điểm thấp hơn thì không đăng ký được; "
                    + "đơn đã tạo trước đó không bị ảnh hưởng."),
    CHECKIN_REPORT_HOURS(SettingType.INTEGER, "SELF_SERVICE", "24", 1, 168,
            "Số giờ sinh viên có để nộp biên bản nhận phòng sau khi tự nhận phòng; quá hạn thì hệ thống tự chốt biên bản "
                    + "với mọi mục Tốt."),
    MIN_OVERVIEW_PHOTOS(SettingType.INTEGER, "SELF_SERVICE", "2", 0, 10,
            "Số ảnh toàn cảnh phòng tối thiểu trong biên bản nhận phòng và trả phòng sinh viên tự lập."),
    CAPTURE_TOKEN_MINUTES(SettingType.INTEGER, "SELF_SERVICE", "5", 1, 60,
            "Số phút một mã chụp ảnh còn hiệu lực; mỗi mã chỉ dùng cho một ảnh."),
    CHECKOUT_TASK_HOURS(SettingType.INTEGER, "SELF_SERVICE", "24", 1, 168,
            "Hạn (giờ) để nhân viên kiểm tra phòng và đổi mã cửa sau khi có người trả phòng hoặc nhận phòng chưa có mã."),
    DISPUTE_HOURS(SettingType.INTEGER, "SELF_SERVICE", "72", 1, 720,
            "Số giờ sinh viên có để xem bảng kê trả phòng; hết hạn mà không phản hồi thì hệ thống tự quyết toán."),
    MAINTENANCE_CONFIRM_DAYS(SettingType.INTEGER, "SELF_SERVICE", "3", 1, 30,
            "Số ngày sinh viên có để xác nhận phiếu sửa chữa đã sửa xong; quá hạn thì hệ thống tự đóng phiếu."),
    ROOM_SWAP_INVITE_DAYS(SettingType.INTEGER, "SELF_SERVICE", "3", 1, 14,
            "Số ngày sinh viên có để trả lời lời mời hoán đổi giường; quá hạn thì lời mời tự hết hiệu lực."),
    OVERSTAY_GRACE_HOURS(SettingType.INTEGER, "SELF_SERVICE", "24", 0, 168,
            "Số giờ ân hạn sau ngày kết thúc kỳ; quá giờ này mà sinh viên chưa trả phòng thì đơn thành \"Quá hạn trả phòng\", "
                    + "bị tính tiền quá hạn và được nhắc mỗi ngày."),
    REFUND_ACCOUNT_KEEP_DAYS(SettingType.INTEGER, "FINANCE", "90", 30, 3650,
            "Số ngày giữ số tài khoản nhận hoàn của sinh viên đã rời KTX, tính từ lần hoàn hoặc lần sửa cuối; quá hạn thì tự xóa."),
    OVERSTAY_RATE(SettingType.DECIMAL, "FINANCE", "1.5", 1, 5,
            "Hệ số tiền quá hạn: mỗi ngày ở quá hạn tính bằng đơn giá ngày (giá phòng kỳ chia số ngày của kỳ) nhân hệ số này."),
    REFUND_PERCENT_VOLUNTARY(SettingType.PERCENT, "FINANCE", "0", 0, 100,
            "Tỷ lệ (%) hoàn tiền phòng theo số ngày còn lại khi sinh viên tự xin rời, bảo lưu hoặc thôi học giữa kỳ. "
                    + "0% là không hoàn, 100% là hoàn đủ phần ngày còn lại."),
    REFUND_PERCENT_DISCIPLINE(SettingType.PERCENT, "FINANCE", "0", 0, 100,
            "Tỷ lệ (%) hoàn tiền phòng theo số ngày còn lại khi sinh viên rời giữa kỳ do kỷ luật hoặc chấm dứt dịch vụ."),
    REFUND_PERCENT_SCHOOL(SettingType.PERCENT, "FINANCE", "100", 0, 100,
            "Tỷ lệ (%) hoàn tiền phòng theo số ngày còn lại khi sinh viên phải rời giữa kỳ vì lý do khách quan từ nhà "
                    + "trường. Chỉ quản lý KTX hoặc quản trị chọn được lý do này."),
    REFUND_PERCENT_NO_SHOW(SettingType.PERCENT, "FINANCE", "0", 0, 100,
            "Tỷ lệ (%) hoàn tiền phòng khi sinh viên không đến nhận phòng (tính trọn kỳ)."),
    ROOM_DIFF_MODE("FINANCE", "PRORATA", "^(NONE|PRORATA)$", "Chỉ nhận NONE hoặc PRORATA",
            "Chênh lệch giá khi đổi sang loại phòng khác: PRORATA = thu thêm hoặc hoàn theo số ngày còn lại; "
                    + "NONE = không tính chênh lệch."),
    MATCH_WEIGHT_LIFESTYLE(SettingType.PERCENT, "MATCHING", "60", 0, 100,
            "Trọng số (%) của mức hợp thói quen sinh hoạt khi ghép phòng. Tổng ba trọng số ghép phòng phải bằng 100."),
    MATCH_WEIGHT_COHORT(SettingType.PERCENT, "MATCHING", "25", 0, 100,
            "Trọng số (%) của việc cùng khóa khi ghép phòng. Tổng ba trọng số ghép phòng phải bằng 100."),
    MATCH_WEIGHT_MAJOR(SettingType.PERCENT, "MATCHING", "15", 0, 100,
            "Trọng số (%) của việc cùng ngành khi ghép phòng. Tổng ba trọng số ghép phòng phải bằng 100."),
    BANK_BIN("FINANCE", "970422", "^\\d{6}$", "Phải gồm đúng 6 chữ số",
            "Mã BIN 6 chữ số của ngân hàng nhận tiền, dùng để tạo mã QR chuyển khoản (mặc định 970422 là MB Bank, "
                    + "số giả lập). Đổi giá trị thì mã QR của mọi hóa đơn chưa trả đổi theo."),
    BANK_ACCOUNT_NO("FINANCE", "0000000000", "^\\d{6,19}$", "Phải gồm 6–19 chữ số",
            "Số tài khoản nhận tiền của ký túc xá (6–19 chữ số). Mặc định là số giả lập."),
    BANK_ACCOUNT_NAME("FINANCE", "KTX DAI HOC FPT", "^[A-Z ]+$", "Chỉ gồm chữ in hoa không dấu và khoảng trắng",
            "Tên chủ tài khoản nhận tiền, chữ in hoa không dấu (ví dụ KTX DAI HOC FPT)."),
    STUDENT_CODE_PATTERN("STUDENTS", "^[A-Z]{2}\\d{6}$", null, null,
            "Định dạng MSSV (biểu thức chính quy, khớp toàn bộ mã). Mặc định: 2 chữ cái mã ngành + 2 số khóa + 4 số, "
                    + "ví dụ SE180123. Khi MSSV bắt đầu bằng 2 chữ + 2 số thì ngành và khóa được tự suy ra; "
                    + "nếu đổi sang dạng khác thì phải nhập ngành và khóa. Chỉ áp dụng cho sinh viên thêm hoặc nhập sau đó.");

    private final SettingType type;
    private final String group;
    private final String defaultValue;
    private final BigDecimal min;
    private final BigDecimal max;
    private final String description;
    private final String textPattern;
    private final String textProblem;

    SettingKey(SettingType type, String group, String defaultValue, long min, long max, String description) {
        this.type = type;
        this.group = group;
        this.defaultValue = defaultValue;
        this.min = BigDecimal.valueOf(min);
        this.max = BigDecimal.valueOf(max);
        this.description = description;
        this.textPattern = null;
        this.textProblem = null;
    }

    /** TEXT; {@code textPattern} null means the value is itself a regex and must compile. */
    SettingKey(String group, String defaultValue, String textPattern, String textProblem, String description) {
        this.type = SettingType.TEXT;
        this.group = group;
        this.defaultValue = defaultValue;
        this.min = null;
        this.max = null;
        this.description = description;
        this.textPattern = textPattern;
        this.textProblem = textProblem;
    }

    public SettingType type() { return type; }
    public String group() { return group; }
    public String defaultValue() { return defaultValue; }
    public BigDecimal min() { return min; }
    public BigDecimal max() { return max; }
    public String description() { return description; }
    public String textPattern() { return textPattern; }
    public String textProblem() { return textProblem; }
}
