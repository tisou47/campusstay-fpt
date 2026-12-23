package vn.edu.fpt.campusstay.selfservice;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The student's own stay (slice 13 spec 5, 6): check-in and the check-in record, check-out and its settlement. Someone else's booking answers 404.
 * Every write locks the booking row first ({@link StayService#lock}).
 */
@Service
public class SelfStayService {

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final StayService stays;
    private final InspectionService inspections;
    private final StaffTaskService tasks;
    private final CheckoutReviewService reviews;
    private final AuditService audit;

    public SelfStayService(JdbcClient jdbc, Clock clock, SettingsService settings, StayService stays,
                           InspectionService inspections, StaffTaskService tasks, CheckoutReviewService reviews,
                           AuditService audit) {
        this.reviews = reviews;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.stays = stays;
        this.inspections = inspections;
        this.tasks = tasks;
    }

    @Transactional
    public StayService.BookingView checkIn(long studentId, long bookingId) {
        StayService.Locked b = own(studentId, bookingId);
        stays.requireCheckInAllowed(b);
        boolean occupied = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings WHERE bed_space_id = ? AND id <> ? AND status IN (""" + BookingStatuses.STAYING_SQL + """
                        ))""")
                .params(b.bedSpaceId(), bookingId).query(Boolean.class).single();
        if (occupied) {
            throw new BusinessException(HttpStatus.CONFLICT, "BED_STILL_OCCUPIED",
                    "Người ở trước chưa trả xong giường này. Liên hệ nhân viên ký túc xá để được hỗ trợ");
        }
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN', check_in_date = ?, checkin_report_due_at = ? WHERE id = ?")
                .params(stays.today(), Timestamp.from(clock.instant()
                        .plus(Duration.ofHours(settings.getInt(SettingKey.CHECKIN_REPORT_HOURS)))), bookingId)
                .update();
        record Room(long id, boolean hasCode) {}
        Room room = jdbc.sql("""
                        SELECT r.id, r.door_code_enc IS NOT NULL AS has_code FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id
                        WHERE bs.id = ?""").param(b.bedSpaceId()).query(Room.class).single();
        if (!room.hasCode()) {
            tasks.openDoorCode(room.id(), bookingId);
        }
        return stays.get(bookingId);
    }

    @Transactional
    public InspectionService.RecordView submitCheckIn(long studentId, long bookingId, InspectionService.StudentRecordInput in) {
        StayService.Locked b = own(studentId, bookingId);
        StayService.requireStatus(b, "CHECKED_IN");
        long id = inspections.insertStudentRecord(bookingId, "CHECK_IN", in);
        return inspections.forBooking(bookingId).stream().filter(r -> r.id() == id).findFirst().orElseThrow();
    }

    /** Spec 6.2: the student leaves today with their check-out record; the door code hides and a room check opens. */
    @Transactional
    public StayService.BookingView checkOut(long studentId, long bookingId, InspectionService.StudentRecordInput record) {
        StayService.Locked b = own(studentId, bookingId);
        StayService.requireStatus(b, "CHECKED_IN", "OVERSTAY");
        inspections.closeDueCheckIn(bookingId);
        inspections.insertStudentRecord(bookingId, "CHECK_OUT", record);
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING', check_out_date = ? WHERE id = ?")
                .params(stays.today(), bookingId).update();
        long room = jdbc.sql("SELECT room_id FROM bed_spaces WHERE id = ?").param(b.bedSpaceId()).query(Long.class).single();
        tasks.openRoomCheck(room, bookingId);
        tasks.closeOverstay(bookingId);
        audit.record("SELF_CHECKOUT", AuditTarget.booking(bookingId), Map.of("status", b.status()),
                Map.of("status", "CHECKOUT_PENDING", "checkOutDate", stays.today().toString()), null);
        return stays.get(bookingId);
    }

    @Transactional(readOnly = true)
    public CheckoutReviewService.StudentSettlement settlement(long studentId, long bookingId) {
        requireOwner(studentId, bookingId);
        return reviews.forStudent(bookingId);
    }

    public record Step(String code, String label, Instant at) {}

    public record RefundProgress(List<Step> steps, StayService.Settlement statement, boolean missingAccount) {}

    private record Times(Instant leftAt, Instant reviewedAt, Instant disputedAt, Instant settledAt, Instant refundedAt) {}

    /** Slice 14 spec 6.2: where the student's money is, each step with its time (null while not reached). */
    @Transactional(readOnly = true)
    public RefundProgress refundProgress(long studentId, long bookingId) {
        requireOwner(studentId, bookingId);
        Times t = jdbc.sql("""
                        SELECT (SELECT created_at FROM inspection_records WHERE booking_id = :b AND kind = 'CHECK_OUT') AS left_at,
                               r.reviewed_at, r.disputed_at,
                               (SELECT created_at FROM checkout_settlements WHERE booking_id = :b) AS settled_at,
                               (SELECT max(refunded_at) FROM refunds WHERE booking_id = :b
                                HAVING count(*) > 0 AND bool_and(refunded_at IS NOT NULL)) AS refunded_at
                        FROM (SELECT 1) one LEFT JOIN checkout_reviews r ON r.booking_id = :b""")
                .param("b", bookingId).query(Times.class).single();
        StayService.Settlement statement = null;
        if (t.reviewedAt() != null) {
            CheckoutReviewService.StudentSettlement s = reviews.forStudent(bookingId);
            statement = s.finalSettlement() != null ? s.finalSettlement() : s.statement();
        }
        // Lát 23, lỗi 73: ask for an account only while there is money to send, or a statement yet to settle shows some.
        boolean toSend = (t.settledAt() == null && statement != null && statement.roomRefundAmount().signum() > 0)
                || jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM refunds WHERE student_id = :s AND refunded_at IS NULL)
                            OR EXISTS (SELECT 1 FROM payment_transactions p JOIN invoices i ON i.id = p.invoice_id
                                       WHERE i.student_id = :s AND p.refund_due > p.refunded_amount)""")
                .param("s", studentId).query(Boolean.class).single();
        boolean missing = toSend && !jdbc.sql("SELECT EXISTS (SELECT 1 FROM refund_accounts WHERE student_id = ?)")
                .param(studentId).query(Boolean.class).single();
        return new RefundProgress(List.of(
                new Step("CHECKED_OUT", "Đã trả phòng", t.leftAt()),
                new Step("REVIEWED", "Nhân viên đã kiểm tra", t.reviewedAt()),
                t.disputedAt() != null ? new Step("DISPUTED", "Đang khiếu nại", t.disputedAt())
                        : new Step("WAITING", "Chờ bạn xác nhận", t.reviewedAt()),
                new Step("SETTLED", "Đã quyết toán", t.settledAt()),
                new Step("REFUNDED", "Quản lý KTX đã chuyển", t.refundedAt())), statement, missing);
    }

    @Transactional
    public StayService.Settlement accept(long studentId, long bookingId, Instant reviewedAt) {
        requireOwner(studentId, bookingId);
        return reviews.finalizeSettlement(bookingId, "STUDENT_ACCEPT", reviewedAt);
    }

    @Transactional(readOnly = true)
    public List<InspectionService.RecordView> records(long studentId, long bookingId) {
        requireOwner(studentId, bookingId);
        return inspections.forBooking(bookingId);
    }

    /** The booking, locked, if it is the student's; 404 otherwise. */
    StayService.Locked own(long studentId, long bookingId) {
        StayService.Locked b = stays.lock(bookingId);
        if (b.studentId() != studentId) {
            throw BusinessException.notFound();
        }
        return b;
    }

    void requireOwner(long studentId, long bookingId) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM bookings WHERE id = ? AND student_id = ?)").params(bookingId, studentId)
                .query(Boolean.class).single()) {
            throw BusinessException.notFound();
        }
    }
}
