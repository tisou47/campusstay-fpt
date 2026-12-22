package vn.edu.fpt.campusstay.roomchange;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.dashboard.DashboardService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.Options;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.RequestView;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.SendRequest;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.StudentItem;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.LongStream;

/**
 * Đơn đổi phòng (spec 2026-12-22-doi-phong-design §4): a student checked in this term asks for another bed (MOVE) or
 * invites another to trade beds (SWAP); the manager's approval moves them. Locks go request → students (ascending) →
 * whatever {@link StayService} takes, so two of these operations never wait on each other in a circle.
 */
@Service
public class RoomChangeService {

    /** Of {@code room_change_requests c}. */
    static final String CODE = "'DP-' || lpad(c.id::text, greatest(6, length(c.id::text)), '0')";

    static final String SELECT = """
            SELECT c.id, %s AS code, c.kind, c.status, s.student_code, s.full_name AS student_name,
                   bu.code || '-' || r.room_number || ' / ' || bs.label AS bed_label, rt.name AS room_type_name,
                   p.student_code AS partner_code, p.full_name AS partner_name,
                   pbu.code || '-' || pr.room_number || ' / ' || pbs.label AS partner_bed_label,
                   c.wanted_room_type_id, w.name AS wanted_room_type_name, c.reason, c.respond_by, c.decision_note,
                   c.created_at, c.decided_at
            FROM room_change_requests c JOIN students s ON s.id = c.student_id
            JOIN bed_spaces bs ON bs.id = c.bed_space_id JOIN rooms r ON r.id = bs.room_id
            JOIN buildings bu ON bu.id = r.building_id JOIN room_types rt ON rt.id = r.room_type_id
            LEFT JOIN students p ON p.id = c.partner_student_id LEFT JOIN bed_spaces pbs ON pbs.id = c.partner_bed_space_id
            LEFT JOIN rooms pr ON pr.id = pbs.room_id LEFT JOIN buildings pbu ON pbu.id = pr.building_id
            LEFT JOIN room_types w ON w.id = c.wanted_room_type_id""".formatted(CODE);

    /** Where a student sleeps now: CHECKED_IN in an open or running term. */
    record Living(long bookingId, long studentId, long termId, long bedSpaceId, long roomId, long roomTypeId, String gender) {}

    record Row(long id, String kind, String status, long studentId, long bookingId, long bedSpaceId, Long partnerStudentId,
               Long partnerBookingId, Long partnerBedSpaceId, Long wantedRoomTypeId, String reason, Instant respondBy) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final StayService stays;
    private final SettingsService settings;
    private final AuditService audit;
    private final RoomChangeNotifier notifier;

    public RoomChangeService(JdbcClient jdbc, Clock clock, StayService stays, SettingsService settings, AuditService audit,
                             RoomChangeNotifier notifier) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.stays = stays;
        this.settings = settings;
        this.audit = audit;
        this.notifier = notifier;
    }

    // ---- student ----

    @Transactional(readOnly = true)
    public Options options(long studentId) {
        List<StayService.TypeDiff> types = living(studentId).map(l -> stays.typeDiffs(l.bookingId())).orElse(List.of());
        try {
            requireEligible(studentId);
            return new Options(true, null, types);
        } catch (BusinessException e) {
            return new Options(false, e.getMessage(), types);
        }
    }

    @Transactional(readOnly = true)
    public List<StudentItem> listForStudent(long studentId) {
        return jdbc.sql("SELECT id FROM room_change_requests WHERE student_id = ? OR partner_student_id = ? ORDER BY id DESC")
                .params(studentId, studentId).query(Long.class).list().stream().map(id -> item(studentId, id)).toList();
    }

    @Transactional
    public StudentItem send(long studentId, SendRequest body) {
        boolean swap = body.kind().equals("SWAP");
        if (swap && !StringUtils.hasText(body.partnerStudentCode())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PARTNER_REQUIRED", "Nhập MSSV của bạn muốn hoán đổi");
        }
        lockStudents(studentId);
        Living me = requireEligible(studentId);
        Living partner = null;
        if (swap) {
            partner = partner(body.partnerStudentCode().strip()).filter(p -> mayTrade(me, p))
                    .orElseThrow(() -> notAllowed("Không gửi được lời mời hoán đổi cho MSSV này"));
        } else if (body.wantedRoomTypeId() != null
                && stays.typeDiffs(me.bookingId()).stream().noneMatch(t -> t.roomTypeId() == body.wantedRoomTypeId())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "ROOM_TYPE_UNAVAILABLE", "Loại phòng này không có cho bạn chọn");
        }
        Instant now = clock.instant();
        long id;
        try {
            id = jdbc.sql("""
                            INSERT INTO room_change_requests (kind, term_id, student_id, booking_id, bed_space_id, partner_student_id,
                                partner_booking_id, partner_bed_space_id, wanted_room_type_id, reason, status, respond_by,
                                created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                    .params(body.kind(), me.termId(), studentId, me.bookingId(), me.bedSpaceId(),
                            swap ? partner.studentId() : null, swap ? partner.bookingId() : null, swap ? partner.bedSpaceId() : null,
                            swap ? null : body.wantedRoomTypeId(), body.reason().strip(), swap ? "INVITED" : "PENDING",
                            swap ? Timestamp.from(now.plus(Duration.ofDays(settings.getInt(SettingKey.ROOM_SWAP_INVITE_DAYS)))) : null,
                            Timestamp.from(now), Timestamp.from(now))
                    .query(Long.class).single();
        } catch (DuplicateKeyException e) {
            throw alreadyOpen();
        }
        Map<String, Object> after = new HashMap<>();
        after.put("kind", body.kind());
        after.put("bookingId", me.bookingId());
        after.put("partnerStudentId", swap ? partner.studentId() : null);
        audit.record("ROOM_CHANGE_SENT", AuditTarget.roomChange(id), null, after, body.reason().strip());
        if (swap) {
            notifier.invited(id);
        }
        return item(studentId, id);
    }

    @Transactional
    public StudentItem accept(long studentId, long id) {
        Row r = requireInvitation(studentId, id);
        if (!clock.instant().isBefore(r.respondBy())) {
            throw closed(); // the expiry job has not run yet
        }
        lockStudents(studentId, r.studentId());
        Living me = requireEligible(studentId);
        Living sender = living(r.studentId()).orElse(null);
        if (sender == null || !holdsRequestBeds(r, sender, me) || renewed(sender.bookingId()) || !mayTrade(sender, me)) {
            throw notAllowed("Không hoán đổi được nữa: phòng hoặc lượt ở của một bên đã thay đổi");
        }
        move(r, "PENDING", "ROOM_CHANGE_ACCEPTED");
        notifier.accepted(id);
        return item(studentId, id);
    }

    @Transactional
    public StudentItem decline(long studentId, long id) {
        move(requireInvitation(studentId, id), "DECLINED", "ROOM_CHANGE_DECLINED");
        notifier.declined(id);
        return item(studentId, id);
    }

    @Transactional
    public StudentItem cancel(long studentId, long id) {
        Row r = lockRow(id);
        boolean sender = r.studentId() == studentId;
        if (!sender && !Objects.equals(r.partnerStudentId(), studentId)) {
            throw BusinessException.notFound();
        }
        if (!r.status().equals("PENDING") && !(sender && r.status().equals("INVITED"))) {
            throw closed();
        }
        move(r, "CANCELLED", "ROOM_CHANGE_CANCELLED");
        if (r.status().equals("PENDING") && r.partnerStudentId() != null) {
            notifier.cancelled(id, sender ? r.partnerStudentId() : r.studentId());
        }
        return item(studentId, id);
    }

    private Row requireInvitation(long studentId, long id) {
        Row r = lockRow(id);
        if (!Objects.equals(r.partnerStudentId(), studentId)) {
            throw BusinessException.notFound();
        }
        if (!r.status().equals("INVITED")) {
            throw closed();
        }
        return r;
    }

    private StudentItem item(long studentId, long id) {
        Row r = row(id, "");
        RequestView view = view(id);
        boolean incoming = r.studentId() != studentId;
        List<String> actions = switch (r.status()) {
            case "INVITED" -> incoming ? List.of("ACCEPT", "DECLINE") : List.of("CANCEL");
            case "PENDING" -> List.of("CANCEL");
            default -> List.of();
        };
        boolean agreed = List.of("PENDING", "APPROVED", "REJECTED").contains(r.status());
        return new StudentItem(incoming || agreed ? view : view.withoutPartner(), incoming, actions);
    }

    // ---- rules ----

    /** Spec §4.3 rule 1, in the order a student can act on. */
    private Living requireEligible(long studentId) {
        Living me = living(studentId).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "NOT_LIVING",
                "Bạn không đang ở phòng nào trong kỳ này"));
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM invoices i WHERE i.student_id = ? AND i.due_at < ? AND "
                        + DashboardService.DEBT_INVOICE + ")")
                .params(studentId, Timestamp.from(clock.instant())).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "OVERDUE_INVOICE",
                    "Hãy thanh toán hóa đơn quá hạn trước khi xin đổi phòng");
        }
        if (jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_change_requests
                            WHERE student_id = :s AND status IN ('INVITED', 'PENDING')
                               OR partner_student_id = :s AND status = 'PENDING')""")
                .param("s", studentId).query(Boolean.class).single()) {
            throw alreadyOpen();
        }
        if (renewed(me.bookingId())) {
            throw renewedError("Bạn đã gia hạn kỳ sau với giường này nên không đổi phòng được");
        }
        return me;
    }

    /** Two present stays that may trade, their renewals aside for {@code a}. */
    private boolean mayTrade(Living a, Living b) {
        return a.studentId() != b.studentId() && a.termId() == b.termId() && a.roomId() != b.roomId()
                && a.gender().equals(b.gender()) && stays.samePrice(a.termId(), a.roomTypeId(), b.roomTypeId())
                && !renewed(b.bookingId());
    }

    private static boolean holdsRequestBeds(Row r, Living sender, Living partner) {
        return sender.bookingId() == r.bookingId() && sender.bedSpaceId() == r.bedSpaceId()
                && partner.bookingId() == r.partnerBookingId() && partner.bedSpaceId() == r.partnerBedSpaceId();
    }

    /** The stay is renewed for next term, paid or still payable: rollover needs it to end on this very bed. */
    boolean renewed(long bookingId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE renewal_from_booking_id = ? AND type = 'RENEWAL'
                            AND status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED', 'LATE_PAYMENT_HOLD'))""")
                .param(bookingId).query(Boolean.class).single();
    }

    private static final String LIVING = """
            SELECT b.id AS booking_id, b.student_id, b.term_id, b.bed_space_id, r.id AS room_id, r.room_type_id, r.gender
            FROM bookings b JOIN academic_terms t ON t.id = b.term_id AND t.status IN ('OPEN', 'ACTIVE')
            JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
            JOIN students s ON s.id = b.student_id
            WHERE b.status = 'CHECKED_IN' AND """;

    private Optional<Living> living(long studentId) {
        return jdbc.sql(LIVING + " b.student_id = ? ORDER BY b.id DESC LIMIT 1").param(studentId).query(Living.class).optional();
    }

    private Optional<Living> partner(String studentCode) {
        return jdbc.sql(LIVING + " upper(s.student_code) = upper(?) ORDER BY b.id DESC LIMIT 1").param(studentCode)
                .query(Living.class).optional();
    }

    // ---- shared ----

    /** NO KEY: rows referencing the student (a new booking, an invoice) may still be inserted by others meanwhile. */
    void lockStudents(long... ids) {
        LongStream.of(ids).sorted().forEach(id -> jdbc.sql("SELECT id FROM students WHERE id = ? FOR NO KEY UPDATE").param(id)
                .query(Long.class).single());
    }

    Row lockRow(long id) {
        return row(id, " FOR UPDATE");
    }

    private Row row(long id, String lock) {
        return jdbc.sql("""
                        SELECT id, kind, status, student_id, booking_id, bed_space_id, partner_student_id, partner_booking_id,
                               partner_bed_space_id, wanted_room_type_id, reason, respond_by
                        FROM room_change_requests WHERE id = ?""" + lock)
                .param(id).query(Row.class).optional().orElseThrow(BusinessException::notFound);
    }

    RequestView view(long id) {
        return jdbc.sql(SELECT + " WHERE c.id = ?").param(id).query(RequestView.class).single();
    }

    /** {@code r} is locked, so its status is still what the caller checked. */
    private void move(Row r, String to, String action) {
        jdbc.sql("UPDATE room_change_requests SET status = ?, updated_at = ? WHERE id = ?")
                .params(to, Timestamp.from(clock.instant()), r.id()).update();
        audit.record(action, AuditTarget.roomChange(r.id()), Map.of("status", r.status()), Map.of("status", to), null);
    }

    static BusinessException closed() {
        return new BusinessException(HttpStatus.CONFLICT, "REQUEST_CLOSED", "Đơn này đã thay đổi, hãy tải lại");
    }

    private static BusinessException alreadyOpen() {
        return new BusinessException(HttpStatus.CONFLICT, "ALREADY_OPEN", "Bạn đang có một đơn đổi phòng chưa xong");
    }

    static BusinessException renewedError(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "RENEWED", message);
    }

    private static BusinessException notAllowed(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SWAP_NOT_ALLOWED", message);
    }
}
