package vn.edu.fpt.campusstay.roomchange;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.dashboard.DashboardService;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.payment.InvoiceService;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.AdminDetail;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.ApproveInput;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.Options;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.RequestView;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.SendRequest;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.StudentItem;
import vn.edu.fpt.campusstay.selfservice.DamageChargeService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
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

    static final int MAX_INVITATIONS_PER_DAY = 5;

    /** Where a student sleeps now: CHECKED_IN in an open or running term. */
    record Living(long bookingId, long studentId, long termId, long bedSpaceId, long roomId, long roomTypeId, String gender) {}

    record Row(long id, String kind, String status, long studentId, long bookingId, long bedSpaceId, Long partnerStudentId,
               Long partnerBookingId, Long partnerBedSpaceId, Long wantedRoomTypeId, String reason, Instant respondBy) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final StayService stays;
    private final InspectionService inspections;
    private final DamageChargeService charges;
    private final InvoiceService invoices;
    private final SettingsService settings;
    private final AuditService audit;
    private final RoomChangeNotifier notifier;

    public RoomChangeService(JdbcClient jdbc, Clock clock, StayService stays, InspectionService inspections,
                             DamageChargeService charges, InvoiceService invoices, SettingsService settings,
                             AuditService audit, RoomChangeNotifier notifier) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.stays = stays;
        this.inspections = inspections;
        this.charges = charges;
        this.invoices = invoices;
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
            requireInvitationsLeft(studentId);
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

    /** Each invitation sends a notice and an email, and says that the MSSV lives here at the same price. */
    private void requireInvitationsLeft(long studentId) {
        int sent = jdbc.sql("SELECT count(*) FROM room_change_requests WHERE student_id = ? AND kind = 'SWAP' AND created_at > ?")
                .params(studentId, Timestamp.from(clock.instant().minus(Duration.ofDays(1)))).query(Integer.class).single();
        if (sent >= MAX_INVITATIONS_PER_DAY) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Bạn đã gửi " + MAX_INVITATIONS_PER_DAY + " lời mời hoán đổi trong 24 giờ qua. Hãy thử lại sau.");
        }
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

    // ---- manager ----

    @Transactional(readOnly = true)
    public PageResult<RequestView> list(Long buildingId, String status, String kind, int page, int size) {
        String from = SELECT + "\n" + """
                WHERE (CAST(:building AS bigint) IS NULL OR bu.id = :building)
                   AND (CAST(:status AS text) IS NULL OR c.status = :status)
                   AND (CAST(:kind AS text) IS NULL OR c.kind = :kind)""";
        Map<String, Object> params = new HashMap<>(); // filters may be null
        params.put("building", buildingId);
        params.put("status", status);
        params.put("kind", kind);
        params.put("size", size);
        params.put("offset", (long) page * size);
        long total = jdbc.sql("SELECT count(*) FROM (" + from + ") x").params(params).query(Long.class).single();
        return new PageResult<>(jdbc.sql(from + " ORDER BY c.status = 'PENDING' DESC, c.id DESC LIMIT :size OFFSET :offset")
                .params(params).query(RequestView.class).list(), total, page, size);
    }

    @Transactional(readOnly = true)
    public AdminDetail get(long id) {
        Row r = row(id, "");
        return new AdminDetail(view(id), r.bookingId(), r.kind().equals("MOVE") && r.status().equals("PENDING") ? targets(r) : List.of());
    }

    /** The move and the decision commit together: if the stay cannot move, the request keeps waiting. */
    @Transactional
    public AdminDetail approve(long id, ApproveInput body) {
        Row r = lockPending(id);
        String reason = "Đơn " + view(id).code() + ": " + r.reason();
        BigDecimal diff = BigDecimal.ZERO;
        BigDecimal damage = BigDecimal.ZERO;
        long newBooking;
        Long partnerNewBooking = null;
        if (r.kind().equals("SWAP")) {
            lockStudents(r.studentId(), r.partnerStudentId());
            stays.requireNoTermination(r.studentId());
            stays.requireNoTermination(r.partnerStudentId());
            Living sender = living(r.studentId()).orElse(null);
            Living partner = living(r.partnerStudentId()).orElse(null);
            if (sender == null || partner == null || !holdsRequestBeds(r, sender, partner) || renewed(sender.bookingId())
                    || !mayTrade(sender, partner)) {
                throw stale();
            }
            StayService.SwapResult swapped = stays.swap(r.bookingId(), r.partnerBookingId(), reason);
            if (renewed(r.bookingId()) || renewed(r.partnerBookingId())) {
                throw stale(); // see below: a late payment restored a renewal while swap waited for the stays
            }
            newBooking = swapped.first().id();
            partnerNewBooking = swapped.second().id();
        } else {
            if (body.bedSpaceId() == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "BED_REQUIRED", "Hãy chọn giường mới");
            }
            if (body.oldRoom() == null) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "OLD_ROOM_RECORD_REQUIRED",
                        "Hãy lập biên bản phòng cũ trước khi duyệt chuyển phòng");
            }
            lockStudents(r.studentId());
            if (renewed(r.bookingId())) {
                throw renewedByStudent();
            }
            BigDecimal max = maxDiff(r);
            // A bed that is no longer free is not "too expensive": transfer says what is wrong with it.
            if (stays.transferTargets(r.bookingId()).stream()
                    .anyMatch(t -> t.bedSpaceId() == body.bedSpaceId() && t.diff().compareTo(max) > 0)) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "BED_TOO_EXPENSIVE",
                        "Giường này đắt hơn mức sinh viên đã xin");
            }
            // Not locked yet: transfer takes the quota locks before the stay's.
            StayService.Locked old = stays.find(r.bookingId());
            StayService.requireStatus(old, "CHECKED_IN");
            List<InspectionService.Item> left = inspections.items(old.bedSpaceId(), body.oldRoom());
            // Before the move: a shared thing is split among those staying in the room, the mover included.
            List<DamageChargeService.ChargeDraft> drafts = charges.draft(old, left);
            StayService.TransferResult moved = stays.transfer(r.bookingId(),
                    new StayService.TransferInput(body.bedSpaceId(), reason, body.inspection()));
            // Again now that transfer holds the stay's lock: settleLate restores a renewal under the same lock.
            if (renewed(r.bookingId())) {
                throw renewedByStudent();
            }
            newBooking = moved.booking().id();
            diff = moved.diff();
            damage = leaveOldRoom(old, left, body.oldRoom(), drafts);
            stays.requireCheckInReport(newBooking);
        }
        decide(r, "APPROVED", "new_booking_id = ?, partner_new_booking_id = ?", newBooking, partnerNewBooking);
        audit.record("ROOM_CHANGE_APPROVED", AuditTarget.roomChange(id), Map.of("status", "PENDING"),
                Map.of("status", "APPROVED", "bookingId", newBooking, "oldRoomDamage", damage), null);
        notifier.approved(id, diff, damage);
        return get(id);
    }

    /**
     * The record of the room just left and what it costs; returns the mover's part. shortcut: roommates are invoiced
     * their share of a shared thing at once and cannot dispute it in the app, which needs a check-out under review.
     */
    private BigDecimal leaveOldRoom(StayService.Locked old, List<InspectionService.Item> left,
                                    InspectionService.RecordInput record, List<DamageChargeService.ChargeDraft> drafts) {
        inspections.closeDueCheckIn(old.id()); // before the register changes: it is the baseline of a record still due
        BigDecimal damage = DamageChargeService.own(old, charges.create(old, drafts));
        inspections.insert(old.id(), "CHECK_OUT", left, record);
        Long invoiceId = damage.signum() == 0 ? null : invoices.createCharge(old.studentId(), old.termId(), old.id(), "DAMAGE",
                "Bồi thường hư hỏng tài sản phòng cũ khi đổi phòng", damage, clock.instant().plus(Duration.ofDays(14)));
        charges.issue(old, invoiceId);
        return damage;
    }

    private static BusinessException stale() {
        return new BusinessException(HttpStatus.CONFLICT, "REQUEST_STALE", "Lượt ở của một bên đã thay đổi, hãy từ chối đơn này");
    }

    private static BusinessException renewedByStudent() {
        return renewedError("Sinh viên đã gia hạn kỳ sau với giường này, hãy từ chối đơn");
    }

    @Transactional
    public AdminDetail reject(long id, String note) {
        Row r = lockPending(id);
        decide(r, "REJECTED", "decision_note = ?", note.strip());
        audit.record("ROOM_CHANGE_REJECTED", AuditTarget.roomChange(id), Map.of("status", "PENDING"),
                Map.of("status", "REJECTED"), note.strip());
        notifier.rejected(id);
        return get(id);
    }

    private Row lockPending(long id) {
        Row r = lockRow(id);
        if (!r.status().equals("PENDING")) {
            throw closed();
        }
        return r;
    }

    private void decide(Row r, String status, String set, Object... values) {
        List<Object> params = new ArrayList<>(Arrays.asList(values)); // a MOVE has no partner booking
        Timestamp now = Timestamp.from(clock.instant());
        params.addAll(Arrays.asList(status, CurrentUser.id(), now, now, r.id()));
        jdbc.sql("UPDATE room_change_requests SET " + set
                        + ", status = ?, decided_by = ?, decided_at = ?, updated_at = ? WHERE id = ?")
                .params(params).update();
    }

    private List<StayService.TransferTarget> targets(Row r) {
        BigDecimal max = maxDiff(r);
        return stays.transferTargets(r.bookingId()).stream().filter(t -> t.diff().compareTo(max) <= 0).toList();
    }

    /** What the student agreed to pay by naming a room type; without one, nothing. */
    private BigDecimal maxDiff(Row r) {
        return stays.typeDiffs(r.bookingId()).stream().filter(t -> Objects.equals(t.roomTypeId(), r.wantedRoomTypeId()))
                .map(StayService.TypeDiff::diff).findFirst().orElse(BigDecimal.ZERO);
    }

    // ---- job ----

    /** Closes what can no longer happen at {@code now}; returns how many. Runs again harmlessly. */
    @Transactional
    public int expire(Instant now) {
        Timestamp at = Timestamp.from(now);
        List<Long> late = jdbc.sql("""
                        UPDATE room_change_requests SET status = 'EXPIRED', updated_at = ?
                        WHERE status = 'INVITED' AND respond_by <= ? RETURNING id""")
                .params(at, at).query(Long.class).list();
        for (long id : late) {
            audit.record("ROOM_CHANGE_EXPIRED", AuditTarget.roomChange(id), Map.of("status", "INVITED"),
                    Map.of("status", "EXPIRED"), "Quá hạn trả lời");
            notifier.expired(id);
        }
        List<Long> stale = jdbc.sql("""
                        UPDATE room_change_requests c SET status = 'CANCELLED', decision_note = 'Lượt ở đã thay đổi', updated_at = ?
                        WHERE c.status IN ('INVITED', 'PENDING') AND EXISTS
                            (SELECT 1 FROM bookings b WHERE b.id IN (c.booking_id, c.partner_booking_id) AND (b.status <> 'CHECKED_IN'
                                OR EXISTS (SELECT 1 FROM terminations d WHERE d.booking_id = b.id AND d.cancelled_at IS NULL)))
                        RETURNING c.id""")
                .param(at).query(Long.class).list();
        for (long id : stale) {
            audit.record("ROOM_CHANGE_CANCELLED", AuditTarget.roomChange(id), null, Map.of("status", "CANCELLED"),
                    "Lượt ở đã thay đổi");
            notifier.stale(id);
        }
        return late.size() + stale.size();
    }

    // ---- rules ----

    /** Spec §4.3 rule 1, in the order a student can act on. */
    private Living requireEligible(long studentId) {
        Living me = living(studentId).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "NOT_LIVING",
                "Bạn không đang ở phòng nào trong kỳ này"));
        stays.requireNoTermination(studentId);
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

    /**
     * Two present stays that may trade, their renewals aside for {@code a}. A side who must leave the dorm may not; the
     * other one is not told why.
     */
    private boolean mayTrade(Living a, Living b) {
        return a.studentId() != b.studentId() && a.termId() == b.termId() && a.roomId() != b.roomId()
                && a.gender().equals(b.gender()) && stays.samePrice(a.termId(), a.roomTypeId(), b.roomTypeId())
                && !renewed(b.bookingId()) && !stays.terminationOpen(a.studentId()) && !stays.terminationOpen(b.studentId());
    }

    private static boolean holdsRequestBeds(Row r, Living sender, Living partner) {
        return sender.bookingId() == r.bookingId() && sender.bedSpaceId() == r.bedSpaceId()
                && partner.bookingId() == r.partnerBookingId() && partner.bedSpaceId() == r.partnerBedSpaceId();
    }

    /** The stay is renewed for next term, paid or still payable: rollover needs it to end on this very bed. */
    boolean renewed(long bookingId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE renewal_from_booking_id = ? AND type = 'RENEWAL'
                            AND status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED'))""")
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
