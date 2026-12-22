package vn.edu.fpt.campusstay.selfservice;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.asset.AssetViews.RecordItem;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.operations.FileStorage;
import vn.edu.fpt.campusstay.operations.LateCheckInService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Slice 17 spec 6.1: every stay of a student, with what they may do now and each deadline, so the app copies no rule. */
@Service
public class MyStaysService {

    /**
     * {@code checkInFrom}: the first day of check-in. {@code rollsOver}: the rollover job checks this booking in by
     * itself; {@code renewedSameBed} is the same renewal seen from the current booking. Deadlines are null when there
     * is nothing to answer. {@code disputedAt}: anyone's dispute, which holds the statement until the manager decides;
     * {@code disputed}: this student's own. {@code sharedDamages}: this student's shares of a roommate's check-out still
     * open to dispute. {@code termination}: null unless a decision to leave is in force. {@code checkInDeadline}: null
     * unless the student still has to check in. {@code lateCheckIn}: null unless ASSIGNED.
     */
    public record StayView(long bookingId, long termId, String termName, LocalDate startDate, LocalDate endDate, String room,
                           String bedLabel, String status, LocalDate checkInDate, LocalDate checkOutDate,
                           LocalDate checkInFrom, boolean checkInAllowed, boolean rollsOver, boolean renewedSameBed,
                           Instant reportDueAt, Instant reviewDueAt, Instant disputedAt, boolean disputed,
                           List<SharedDamage> sharedDamages, Termination termination, LocalDate moveInOn,
                           LocalDate checkInDeadline, LateCheckInService.LateCheckIn lateCheckIn) {}

    /** The student must leave the dorm by the end of {@code leaveBy}; {@code overdue}: that day has passed and they have not. */
    public record Termination(String reason, String note, LocalDate leaveBy, boolean overdue) {}

    public record SharedDamage(String itemName, BigDecimal total, BigDecimal amount, Instant dueAt, boolean disputed) {}

    public record Catalog(int minOverviewPhotos, int maxPhotos, List<RecordItem> items) {}

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final StayService stays;
    private final RoomAssetService assets;
    private final LateCheckInService late;

    public MyStaysService(JdbcClient jdbc, SettingsService settings, StayService stays, RoomAssetService assets,
                         LateCheckInService late) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.stays = stays;
        this.assets = assets;
        this.late = late;
    }

    @Transactional(readOnly = true)
    public List<StayView> list(long studentId) {
        record Row(long bookingId, long termId, String termName, String termStatus, LocalDate startDate, LocalDate endDate,
                   String room, String bedLabel, String status, LocalDate checkInDate, LocalDate checkOutDate,
                   boolean rollsOver, boolean renewedSameBed, Instant reportDueAt, Instant reviewDueAt, Instant disputedAt,
                   boolean disputed, String leaveReason, String leaveNote, LocalDate leaveBy, LocalDate moveInOn, LocalDate deadline) {}
        int early = settings.getInt(SettingKey.CHECKIN_EARLY_DAYS);
        LocalDate today = stays.today();
        Map<Long, List<SharedDamage>> shared = sharedDamages(studentId);
        List<Row> rows = jdbc.sql("""
                        SELECT bk.id AS booking_id, t.id AS term_id, t.name AS term_name, t.status AS term_status, t.start_date,
                               t.end_date, bu.code || '-' || r.room_number AS room, bs.label AS bed_label, bk.status,
                               bk.check_in_date, bk.check_out_date,
                               bk.status = 'ASSIGNED' AND NOT (""" + StayService.NOT_ROLLING_OVER + """
                               ) AS rolls_over,
                               bk.status = 'CHECKED_IN' AND EXISTS (SELECT 1 FROM bookings nb WHERE nb.previous_booking_id = bk.id
                                   AND nb.status = 'ASSIGNED' AND nb.bed_space_id = bk.bed_space_id) AS renewed_same_bed,
                               CASE WHEN bk.status = 'CHECKED_IN' AND NOT EXISTS (SELECT 1 FROM inspection_records ir
                                   WHERE ir.booking_id = bk.id AND ir.kind = 'CHECK_IN') THEN bk.checkin_report_due_at END
                                   AS report_due_at,
                               CASE WHEN bk.status = 'CHECKOUT_REVIEW' THEN bk.review_due_at END AS review_due_at,
                               CASE WHEN bk.status = 'CHECKOUT_REVIEW' THEN cr.disputed_at END AS disputed_at,
                               bk.status = 'CHECKOUT_REVIEW' AND EXISTS (SELECT 1 FROM settlement_disputes d
                                   WHERE d.review_booking_id = bk.id AND d.student_id = bk.student_id) AS disputed,
                               tm.reason AS leave_reason, tm.note AS leave_note, tm.leave_by,
                               """ + StayService.MOVE_IN_SQL + " AS move_in_on, " + StayService.DEADLINE_SQL + """
                                AS deadline
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        """ + StayService.JOIN_APPLICATION + """
                        LEFT JOIN checkout_reviews cr ON cr.booking_id = bk.id
                        LEFT JOIN terminations tm ON tm.booking_id = bk.id AND tm.cancelled_at IS NULL
                            AND bk.status IN (""" + BookingStatuses.STAYING_SQL + """
                            )
                        WHERE bk.student_id = ? ORDER BY t.start_date DESC, bk.id DESC""")
                .param(studentId).query(Row.class).list();
        Map<Long, LateCheckInService.LateCheckIn> asked = late.forBookings(rows.stream().map(Row::bookingId).toList());
        return rows.stream().map(r -> {
                    LocalDate from = r.moveInOn().minusDays(early);
                    // The same rule as StayService.requireCheckInAllowed.
                    boolean allowed = r.status().equals("ASSIGNED") && !r.rollsOver()
                            && (r.termStatus().equals("OPEN") || r.termStatus().equals("ACTIVE")) && !today.isBefore(from);
                    return new StayView(r.bookingId(), r.termId(), r.termName(), r.startDate(), r.endDate(), r.room(),
                            r.bedLabel(), r.status(), r.checkInDate(), r.checkOutDate(), from, allowed, r.rollsOver(),
                            r.renewedSameBed(), r.reportDueAt(), r.reviewDueAt(), r.disputedAt(), r.disputed(),
                            shared.getOrDefault(r.bookingId(), List.of()),
                            r.leaveBy() == null ? null : new Termination(r.leaveReason(), r.leaveNote(), r.leaveBy(),
                                    r.leaveBy().isBefore(today) && (r.status().equals("CHECKED_IN") || r.status().equals("OVERSTAY"))),
                            r.moveInOn(), r.status().equals("ASSIGNED") && !r.rollsOver() ? r.deadline() : null,
                            asked.get(r.bookingId()));
                }).toList();
    }

    /** By the student's own booking: what {@link DisputeService#dispute} would accept a dispute about. */
    private Map<Long, List<SharedDamage>> sharedDamages(long studentId) {
        Map<Long, List<SharedDamage>> out = new HashMap<>();
        jdbc.sql("""
                        SELECT s.booking_id, c.item_name, c.total_amount, s.amount, rb.review_due_at,
                               EXISTS (SELECT 1 FROM settlement_disputes d WHERE d.review_booking_id = rb.id
                                           AND d.student_id = s.student_id)
                        FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        JOIN bookings rb ON rb.id = c.booking_id
                        WHERE s.student_id = ? AND s.booking_id <> c.booking_id AND s.amount > 0
                          AND c.status IN ('PENDING', 'DISPUTED') AND rb.status = 'CHECKOUT_REVIEW'
                        ORDER BY rb.review_due_at, c.id""")
                .param(studentId).query((rs, i) -> out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new SharedDamage(rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                                rs.getTimestamp(5).toInstant(), rs.getBoolean(6))))
                .list();
        return out;
    }

    /** App 1.3.0 sends no {@code bookingId}: then it is the stay they are in, else the next one they will check in to. */
    @Transactional(readOnly = true)
    public Catalog catalog(long studentId, Long bookingId) {
        List<Long> beds = bookingId != null
                ? jdbc.sql("SELECT bed_space_id FROM bookings WHERE id = ? AND student_id = ?").params(bookingId, studentId)
                        .query(Long.class).list()
                : jdbc.sql("""
                        SELECT b.bed_space_id FROM bookings b JOIN academic_terms t ON t.id = b.term_id
                        WHERE b.student_id = ? AND b.status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY')
                        ORDER BY b.status = 'ASSIGNED', t.start_date, b.id LIMIT 1""").param(studentId).query(Long.class).list();
        if (bookingId != null && beds.isEmpty()) {
            throw BusinessException.notFound();
        }
        return new Catalog(settings.getInt(SettingKey.MIN_OVERVIEW_PHOTOS), FileStorage.MAX_STUDENT_PHOTOS,
                beds.isEmpty() ? List.of() : assets.recordItems(beds.getFirst()));
    }
}
