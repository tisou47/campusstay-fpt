package vn.edu.fpt.campusstay.roomchange;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Tells the students of a room-change request what happened to it (spec 2026-12-22 doi-phong §4.4). */
@Component
public class RoomChangeNotifier {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private record Request(long studentId, Long partnerStudentId, String code, String studentName, String studentCode,
                           String partnerCode, Instant respondBy, String decisionNote, Long newBookingId, Long partnerNewBookingId) {}

    private record NewBed(String label, Instant reportDueAt) {}

    private final JdbcClient jdbc;
    private final NotificationService notifications;

    RoomChangeNotifier(JdbcClient jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    public void invited(long id) {
        Request r = request(id);
        notifications.notify(r.partnerStudentId(), "Lời mời hoán đổi giường " + r.code(), r.studentName() + " (" + r.studentCode()
                + ") muốn hoán đổi giường với bạn. Hãy trả lời trước " + TIME.format(r.respondBy()) + " trong mục Đổi phòng.");
    }

    public void accepted(long id) {
        Request r = request(id);
        notifications.notify(r.studentId(), "Đơn " + r.code() + " đang chờ duyệt",
                r.partnerCode() + " đã đồng ý hoán đổi giường. Quản lý KTX sẽ duyệt đơn.");
    }

    public void declined(long id) {
        Request r = request(id);
        notifications.notify(r.studentId(), "Lời mời " + r.code() + " bị từ chối",
                r.partnerCode() + " không đồng ý hoán đổi giường.");
    }

    public void expired(long id) {
        Request r = request(id);
        notifications.notify(r.studentId(), "Lời mời " + r.code() + " đã hết hạn",
                r.partnerCode() + " chưa trả lời lời mời hoán đổi giường.");
    }

    public void cancelled(long id, long toStudentId) {
        notifications.notify(toStudentId, "Đơn " + request(id).code() + " đã bị hủy",
                "Bạn cùng hoán đổi đã hủy đơn. Bạn vẫn ở giường hiện tại.");
    }

    public void stale(long id) {
        both(request(id), "đã tự hủy", "Lượt ở của một bên đã thay đổi nên đơn đổi phòng không còn hiệu lực.");
    }

    public void rejected(long id) {
        Request r = request(id);
        both(r, "bị từ chối", "Quản lý KTX từ chối đơn đổi phòng. Lý do: " + r.decisionNote());
    }

    /** {@code diff} as in {@code StayService.TransferResult}; {@code damage}: billed for the old room. Both zero for a swap. */
    public void approved(long id, BigDecimal diff, BigDecimal damage) {
        Request r = request(id);
        moved(r, r.studentId(), r.newBookingId(), diff, damage);
        if (r.partnerStudentId() != null) {
            moved(r, r.partnerStudentId(), r.partnerNewBookingId(), BigDecimal.ZERO, BigDecimal.ZERO);
        }
    }

    private void moved(Request r, long studentId, long bookingId, BigDecimal diff, BigDecimal damage) {
        NewBed bed = jdbc.sql("""
                        SELECT bu.code || '-' || r.room_number || ' / ' || bs.label AS label,
                               CASE WHEN NOT EXISTS (SELECT 1 FROM inspection_records i WHERE i.booking_id = b.id AND i.kind = 'CHECK_IN')
                                    THEN b.checkin_report_due_at END AS report_due_at
                        FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
                        JOIN buildings bu ON bu.id = r.building_id WHERE b.id = ?""")
                .param(bookingId).query(NewBed.class).single();
        String money = switch (diff.signum()) {
            case 1 -> " Bạn cần trả thêm " + vnd(diff) + "; hóa đơn có hạn 7 ngày.";
            case -1 -> " Bạn được hoàn " + vnd(diff.negate()) + " (trừ trước vào hóa đơn chênh lệch còn nợ, nếu có).";
            default -> "";
        };
        String broken = damage.signum() == 0 ? "" : " Hóa đơn bồi thường hư hỏng phòng cũ: " + vnd(damage) + ", hạn 14 ngày.";
        String report = bed.reportDueAt() == null ? ""
                : " Hãy khai biên bản nhận phòng mới trước " + TIME.format(bed.reportDueAt()) + ".";
        notifications.notify(studentId, "Đơn " + r.code() + " đã được duyệt", "Giường mới của bạn: " + bed.label() + "." + money + broken + report);
    }

    private void both(Request r, String title, String body) {
        notifications.notify(r.studentId(), "Đơn " + r.code() + " " + title, body);
        if (r.partnerStudentId() != null) {
            notifications.notify(r.partnerStudentId(), "Đơn " + r.code() + " " + title, body);
        }
    }

    private static String vnd(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " đ";
    }

    private Request request(long id) {
        return jdbc.sql("""
                        SELECT c.student_id, c.partner_student_id, %s AS code, s.full_name AS student_name, s.student_code,
                               p.student_code AS partner_code, c.respond_by, c.decision_note, c.new_booking_id,
                               c.partner_new_booking_id
                        FROM room_change_requests c JOIN students s ON s.id = c.student_id
                        LEFT JOIN students p ON p.id = c.partner_student_id WHERE c.id = ?""".formatted(RoomChangeService.CODE))
                .param(id).query(Request.class).single();
    }
}
