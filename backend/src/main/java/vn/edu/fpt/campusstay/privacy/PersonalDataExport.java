package vn.edu.fpt.campusstay.privacy;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Everything the system keeps about one student, as they may see it (spec quyen-rieng-tu 5.2). Columns are listed one
 * by one on purpose: no staff names, nothing about another student, photos only as an id and a date.
 */
@Component
class PersonalDataExport {

    private static final Map<String, String> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put("Hồ sơ", """
                SELECT student_code, full_name, email, gender, cohort, major, academic_status, lifestyle, lifestyle_updated_at,
                       imported_at, created_at FROM students WHERE id = :id""");
        SECTIONS.put("Số tài khoản nhận hoàn", """
                SELECT bank_bin, account_no, holder_name, updated_at FROM refund_accounts WHERE student_id = :id""");
        SECTIONS.put("Đơn đăng ký", """
                SELECT a.id, t.name AS term, rt.name AS room_type, a.type, a.status, a.group_id IS NOT NULL AS in_group, a.created_at,
                       a.hold_expires_at, a.paid_at, a.cancelled_at, a.cancel_reason, a.move_in_on
                FROM room_applications a JOIN academic_terms t ON t.id = a.term_id JOIN room_types rt ON rt.id = a.room_type_id
                WHERE a.student_id = :id ORDER BY a.id""");
        SECTIONS.put("Lượt ở", """
                SELECT b.id, t.name AS term, bu.code AS building, r.room_number, bs.label AS bed, b.status, b.check_in_date, b.check_out_date,
                       b.created_at
                FROM bookings b JOIN academic_terms t ON t.id = b.term_id JOIN bed_spaces bs ON bs.id = b.bed_space_id
                JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                WHERE b.student_id = :id ORDER BY b.id""");
        SECTIONS.put("Biên bản nhận, trả phòng", """
                SELECT i.id, i.booking_id, i.kind, i.items, i.note, i.created_at FROM inspection_records i JOIN bookings b ON b.id = i.booking_id
                WHERE b.student_id = :id ORDER BY i.id""");
        SECTIONS.put("Hóa đơn", """
                SELECT i.code, t.name AS term, i.kind, i.amount, i.paid_amount, i.status, i.due_at, i.paid_at, i.created_at,
                       (SELECT json_agg(json_build_object('description', l.description, 'amount', l.amount) ORDER BY l.id)
                        FROM invoice_lines l WHERE l.invoice_id = i.id) AS lines
                FROM invoices i JOIN academic_terms t ON t.id = i.term_id WHERE i.student_id = :id ORDER BY i.id""");
        SECTIONS.put("Giao dịch chuyển khoản", """
                SELECT p.gateway_tx_id, i.code AS invoice, p.amount, p.content, p.received_at, p.result, p.refund_due, p.refunded_amount,
                       p.refunded_at
                FROM payment_transactions p JOIN invoices i ON i.id = p.invoice_id WHERE i.student_id = :id ORDER BY p.id""");
        SECTIONS.put("Báo đã chuyển khoản", """
                SELECT i.code AS invoice, p.amount, p.transferred_on, p.reference, p.status, p.reject_reason, p.created_at, p.decided_at
                FROM payment_reports p JOIN invoices i ON i.id = p.invoice_id WHERE p.student_id = :id ORDER BY p.id""");
        SECTIONS.put("Tiền cọc", """
                SELECT amount, status, created_at, settled_at FROM deposits WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Khoản hoàn", """
                SELECT kind, amount, reason, created_at, refunded_at, refund_ref, bounced_at FROM refunds WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Biên bản cán bộ kiểm lúc trả phòng", """
                SELECT v.booking_id, v.items, v.damage_amount, v.damage_reason, v.note, v.reviewed_at, v.disputed_at
                FROM checkout_reviews v JOIN bookings b ON b.id = v.booking_id WHERE b.student_id = :id ORDER BY v.booking_id""");
        SECTIONS.put("Quyết toán trả phòng", """
                SELECT s.booking_id, s.deposit_amount, s.damage_amount, s.unpaid_utility_amount, s.room_refund_amount, s.refund_amount,
                       s.leave_reason, s.created_at
                FROM checkout_settlements s JOIN bookings b ON b.id = s.booking_id WHERE b.student_id = :id ORDER BY s.id""");
        SECTIONS.put("Bồi thường", """
                SELECT c.item_name, sh.amount, c.status, c.decision_reason, c.created_at, c.decided_at
                FROM damage_charge_shares sh JOIN damage_charges c ON c.id = sh.charge_id WHERE sh.student_id = :id ORDER BY sh.id""");
        SECTIONS.put("Khiếu nại quyết toán", """
                SELECT reason, created_at, decided_at FROM settlement_disputes WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Phần điện nước", """
                SELECT booking_id, nights, amount FROM utility_shares WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Vi phạm", """
                SELECT occurred_on, content, points, recorded_at, cancelled_at, cancel_reason FROM credit_violations
                WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Chấm dứt giữa kỳ", """
                SELECT x.booking_id, x.reason, x.note, x.leave_by, x.created_at, x.cancelled_at, x.cancel_reason
                FROM terminations x JOIN bookings b ON b.id = x.booking_id WHERE b.student_id = :id ORDER BY x.id""");
        SECTIONS.put("Yêu cầu sửa chữa", """
                SELECT id, category, urgency, description, staff_may_enter, status, cancel_reason, created_at, resolved_at, closed_at,
                       (SELECT json_agg(json_build_object('at', e.at, 'kind', e.kind, 'note', e.note) ORDER BY e.id)
                        FROM maintenance_request_events e WHERE e.request_id = maintenance_requests.id) AS events
                FROM maintenance_requests WHERE reporter_student_id = :id ORDER BY id""");
        // Of a swap the partner proposed: only that it happened, not who or why.
        SECTIONS.put("Yêu cầu đổi phòng", """
                SELECT id, kind, student_id = :id AS sent_by_me, status, created_at, decided_at,
                       CASE WHEN student_id = :id THEN reason END AS reason,
                       CASE WHEN student_id = :id THEN decision_note END AS decision_note
                FROM room_change_requests WHERE student_id = :id OR partner_student_id = :id ORDER BY id""");
        SECTIONS.put("Xin nhận phòng muộn", """
                SELECT t.name AS term, l.reason, l.requested_on, l.status, l.approved_on, l.decision_note, l.created_at, l.decided_at
                FROM late_checkin_requests l JOIN academic_terms t ON t.id = l.term_id WHERE l.student_id = :id ORDER BY l.id""");
        SECTIONS.put("Đăng ký người thân", """
                SELECT d.title, d.held_on, r.created_at, r.cancelled_at, g.full_name, g.relationship, g.birth_year,
                       g.checked_in_at, g.checked_out_at
                FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id
                JOIN family_days d ON d.id = r.family_day_id WHERE r.student_id = :id ORDER BY g.id""");
        SECTIONS.put("Ảnh", """
                SELECT f.id, p.source, f.captured_at, f.created_at
                FROM (SELECT unnest(i.photo_paths) AS file_id, i.kind AS source
                      FROM inspection_records i JOIN bookings b ON b.id = i.booking_id WHERE b.student_id = :id
                      UNION
                      SELECT unnest(v.photo_paths), 'CHECK_OUT' FROM checkout_reviews v JOIN bookings b ON b.id = v.booking_id
                      WHERE b.student_id = :id
                      UNION
                      SELECT m.file_id::text, 'MAINTENANCE' FROM maintenance_request_photos m
                      JOIN maintenance_requests q ON q.id = m.request_id WHERE q.reporter_student_id = :id) p
                JOIN uploaded_files f ON f.id::text = p.file_id ORDER BY f.created_at, f.id""");
        // A swap's notifications name the other student (RoomChangeNotifier).
        SECTIONS.put("Thông báo", """
                SELECT title, regexp_replace(regexp_replace(body, '^.+ \\([^()]+\\) muốn hoán đổi', 'Một bạn muốn hoán đổi'),
                                             '^\\S+ (đã đồng ý|không đồng ý|chưa trả lời lời mời) ', 'Bạn được mời \\1 ') AS body,
                       created_at, read_at FROM notifications WHERE student_id = :id ORDER BY id""");
        SECTIONS.put("Lần đọc thông báo về dữ liệu", """
                SELECT version, read_at FROM privacy_notice_reads WHERE student_id = :id ORDER BY read_at""");
        SECTIONS.put("Yêu cầu xóa dữ liệu", """
                SELECT reason, status, requested_at, decided_at, note FROM erasure_requests WHERE student_id = :id ORDER BY id""");
    }

    private final JdbcClient jdbc;
    private final JsonMapper json;

    PersonalDataExport(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    byte[] of(long studentId) {
        Map<String, JsonNode> file = new LinkedHashMap<>();
        SECTIONS.forEach((title, sql) -> file.put(title, json.readTree(
                jdbc.sql("SELECT coalesce(json_agg(row_to_json(q)), '[]')::text FROM (" + sql + ") q")
                        .param("id", studentId).query(String.class).single())));
        return json.writerWithDefaultPrettyPrinter().writeValueAsBytes(file);
    }
}
