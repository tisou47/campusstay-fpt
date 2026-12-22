package vn.edu.fpt.campusstay.privacy;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.dashboard.DashboardService;
import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.util.List;

/** What must be finished before a student's data can be erased: whatever still needs them, or their money (spec 5.3). */
@Component
class ErasureBlockers {

    private static final String SQL = """
            SELECT text FROM (
                SELECT 1 AS n, 'Còn lượt ở chưa kết thúc' AS text WHERE EXISTS (
                    SELECT 1 FROM bookings WHERE student_id = :id AND status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                    ))
                UNION ALL SELECT 2, 'Còn đơn đăng ký đang xử lý' WHERE EXISTS (
                    SELECT 1 FROM room_applications WHERE student_id = :id
                      AND status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'LATE_PAYMENT_HOLD'))
                UNION ALL SELECT 3, 'Còn hóa đơn chưa trả đủ' WHERE EXISTS (
                    SELECT 1 FROM invoices i WHERE i.student_id = :id AND """ + " " + DashboardService.DEBT_INVOICE + """
                    )
                UNION ALL SELECT 4, 'Còn khoản tiền KTX chưa hoàn xong' WHERE EXISTS (
                    SELECT 1 FROM refunds WHERE student_id = :id AND refunded_at IS NULL)
                    OR EXISTS (SELECT 1 FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id
                               WHERE i.student_id = :id AND t.refund_due > t.refunded_amount)
                UNION ALL SELECT 5, 'Còn lần báo đã chuyển khoản đang chờ kiểm tra' WHERE EXISTS (
                    SELECT 1 FROM payment_reports WHERE student_id = :id AND status = 'WAITING')
                UNION ALL SELECT 6, 'Còn khiếu nại hoặc bồi thường chưa giải quyết' WHERE EXISTS (
                    SELECT 1 FROM settlement_disputes WHERE student_id = :id AND decided_at IS NULL)
                    OR EXISTS (SELECT 1 FROM damage_charges c LEFT JOIN damage_charge_shares sh ON sh.charge_id = c.id
                               LEFT JOIN bookings b ON b.id = c.booking_id
                               WHERE c.status NOT IN ('ISSUED', 'WAIVED') AND :id IN (sh.student_id, b.student_id))
                UNION ALL SELECT 7, 'Kỳ đã ở chưa chốt tiền điện nước' WHERE EXISTS (
                    SELECT 1 FROM bookings b WHERE b.student_id = :id AND b.check_in_date IS NOT NULL
                      AND b.status NOT IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                      ) AND NOT EXISTS (SELECT 1 FROM utility_runs r WHERE r.term_id = b.term_id AND r.status = 'ISSUED'))
            ) blockers ORDER BY n""";

    private final JdbcClient jdbc;

    ErasureBlockers(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<String> of(long studentId) {
        return jdbc.sql(SQL).param("id", studentId).query(String.class).list();
    }
}
