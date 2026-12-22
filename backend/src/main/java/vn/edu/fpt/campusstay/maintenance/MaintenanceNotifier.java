package vn.edu.fpt.campusstay.maintenance;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** What the reporter of a ticket hears (spec 2026-12-22 §4.4): in the app, by push and by email. */
@Component
public class MaintenanceNotifier {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private record Ticket(Long reporterStudentId, String code, String roomLabel, Instant confirmBy, String cancelReason) {}

    private final JdbcClient jdbc;
    private final NotificationService notifications;

    MaintenanceNotifier(JdbcClient jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    public void taken(long requestId) {
        Ticket t = ticket(requestId);
        send(t, "Phiếu " + t.code() + " đang được xử lý", "Cán bộ KTX đã nhận phiếu sửa chữa phòng " + t.roomLabel() + ".");
    }

    public void resolved(long requestId) {
        Ticket t = ticket(requestId);
        send(t, "Phiếu " + t.code() + " đã sửa xong", "Hãy kiểm tra và xác nhận trước ngày " + DATE.format(t.confirmBy())
                + ". Nếu chưa sửa xong, hãy báo lại trong phiếu; quá hạn phiếu sẽ tự đóng.");
    }

    public void cancelled(long requestId) {
        Ticket t = ticket(requestId);
        send(t, "Phiếu " + t.code() + " đã bị hủy", "Ban quản lý KTX hủy phiếu sửa chữa phòng " + t.roomLabel()
                + ". Lý do: " + t.cancelReason());
    }

    public void autoClosed(long requestId) {
        Ticket t = ticket(requestId);
        send(t, "Phiếu " + t.code() + " đã đóng", "Phiếu sửa chữa phòng " + t.roomLabel()
                + " tự đóng vì quá hạn xác nhận. Nếu còn hư hỏng, hãy tạo phiếu mới.");
    }

    private void send(Ticket t, String title, String body) {
        if (t.reporterStudentId() != null) { // a room check's ticket has no reporter
            notifications.notify(t.reporterStudentId(), title, body);
        }
    }

    private Ticket ticket(long id) {
        return jdbc.sql("""
                        SELECT m.reporter_student_id, 'SC-' || lpad(m.id::text, greatest(6, length(m.id::text)), '0') AS code,
                               bu.code || '-' || r.room_number AS room_label, m.confirm_by, m.cancel_reason
                        FROM maintenance_requests m JOIN rooms r ON r.id = m.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE m.id = ?""")
                .param(id).query(Ticket.class).single();
    }
}
