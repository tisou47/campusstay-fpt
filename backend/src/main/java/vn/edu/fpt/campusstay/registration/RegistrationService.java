package vn.edu.fpt.campusstay.registration;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.credit.CreditService;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.inventory.TermService;
import vn.edu.fpt.campusstay.inventory.TermService.TermView;
import vn.edu.fpt.campusstay.inventory.TermStatus;
import vn.edu.fpt.campusstay.operations.MoneyPolicy;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.payment.InvoiceService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;
import vn.edu.fpt.campusstay.student.AcademicStatus;
import vn.edu.fpt.campusstay.student.AcademicSystemPort;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Students hold a place for a term (spec slice 3): renew their bed, or hold a slot of a room type, optionally with a
 * roommate group. Holds stop at "waiting for payment"; slice 4 calls {@link #markPaid}.
 *
 * <p>Locks: create takes the student's row (NO KEY UPDATE) → the student's own stale application rows → the quota
 * bucket (advisory) → the group's row. Cancel, group change and markPaid take an application row → the group's row.
 * Foreign-key checks only take KEY SHARE on student rows, which NO KEY UPDATE does not block.
 */
@Service
public class RegistrationService {

    public enum Phase { RENEWAL, REGISTRATION, CLOSED }

    public record GroupRequest(Boolean create, String code) {
        boolean hasCode() { return StringUtils.hasText(code); }
        boolean wantsCreate() { return Boolean.TRUE.equals(create); }
    }

    public record CreateRequest(@NotNull ApplicationType type, Long roomTypeId, Long termId, GroupRequest group) {}

    /** status is the effective one: a PENDING_PAYMENT past its hold reads EXPIRED. */
    public record ApplicationView(long id, long studentId, String studentCode, String fullName, Gender gender,
                                  long termId, String termName, ApplicationType type, long roomTypeId,
                                  String roomTypeCode, String roomTypeName, BigDecimal price, String bedLabel,
                                  ApplicationStatus status, Instant holdExpiresAt, Instant paidAt, Instant createdAt,
                                  @JsonIgnore Long groupId, String groupCode, String cancelReason, Instant cancelledAt,
                                  String note, LocalDate moveInOn, GroupService.GroupView group) {
        ApplicationView withGroup(GroupService.GroupView g) {
            return new ApplicationView(id, studentId, studentCode, fullName, gender, termId, termName, type, roomTypeId,
                    roomTypeCode, roomTypeName, price, bedLabel, status, holdExpiresAt, paidAt, createdAt, groupId,
                    groupCode, cancelReason, cancelledAt, note, moveInOn, g);
        }
    }

    public record RenewalInfo(boolean eligible, String bedLabel, long roomTypeId, String roomTypeName, BigDecimal price,
                              String reason, @JsonIgnore long bedSpaceId, @JsonIgnore long previousBookingId) {}

    public record RoomTypeOption(long id, String code, String name, int capacity, boolean hasAirConditioner,
                                 String description, BigDecimal price, long remaining) {}

    /**
     * {@code now} lets the page count down with the server's (business) clock. {@code moveInOn}: the second round is open
     * (BR-DK-10) and its stays start that day; prices already count from it.
     */
    public record RegistrationView(Instant now, TermView term, Phase phase, Instant phaseClosesAt, Instant nextOpensAt,
                                   boolean eligible, RenewalInfo renewal, List<RoomTypeOption> roomTypes,
                                   ApplicationView current, boolean surveyDone, int creditScore,
                                   int creditMinToRegister, LocalDate moveInOn) {}

    public record CancelResult(ApplicationView application, boolean refundRequired) {}

    /** A room_applications row as stored (raw status). */
    record App(long id, long studentId, long termId, long roomTypeId, Gender gender, ApplicationType type,
               Long renewalBedSpaceId, Long renewalFromBookingId, Long groupId, ApplicationStatus status,
               Instant holdExpiresAt) {
        boolean holding(Instant now) {
            return status == ApplicationStatus.PAID_WAITING_ALLOCATION
                    || status == ApplicationStatus.PENDING_PAYMENT && holdExpiresAt.isAfter(now);
        }
    }

    private record StudentRow(long id, String studentCode, Gender gender, boolean surveyDone) {}

    private record PreviousBooking(long id, long bedSpaceId) {}

    private record OldBed(String bedStatus, String roomStatus, boolean buildingActive, Gender gender, long roomTypeId,
                          String roomTypeName, boolean typeActive, BigDecimal price, String label) {}

    // NO KEY UPDATE: queues the same student's requests without blocking foreign-key checks that reference the
    // student (KEY SHARE), e.g. a leader hand-over or a booking insert running in another transaction.
    static final String STUDENT_ROW_LOCK = "FOR NO KEY UPDATE";

    private static final String APP_COLUMNS = """
            id, student_id, term_id, room_type_id, gender, type, renewal_bed_space_id, renewal_from_booking_id,
            group_id, status, hold_expires_at""";

    private static final String EFFECTIVE_STATUS =
            "CASE WHEN a.status = 'PENDING_PAYMENT' AND a.hold_expires_at <= :now THEN 'EXPIRED' ELSE a.status END";

    private static final String VIEW_SELECT = """
            SELECT a.id, a.student_id, s.student_code, s.full_name, a.gender, a.term_id, t.name AS term_name, a.type,
                   t.start_date, t.end_date, a.move_in_on,
                   a.room_type_id, rt.code AS room_type_code, rt.name AS room_type_name, p.price,
                   CASE WHEN bs.id IS NULL THEN NULL ELSE b.code || '-' || r.room_number || ' / ' || bs.label END AS bed_label,
                   %s AS status, a.hold_expires_at, a.paid_at, a.created_at, a.group_id, g.code AS group_code,
                   a.cancel_reason, a.cancelled_at, a.note
            FROM room_applications a
            JOIN students s ON s.id = a.student_id
            JOIN academic_terms t ON t.id = a.term_id
            JOIN room_types rt ON rt.id = a.room_type_id
            LEFT JOIN term_room_prices p ON p.term_id = a.term_id AND p.room_type_id = a.room_type_id
            LEFT JOIN bed_spaces bs ON bs.id = a.renewal_bed_space_id
            LEFT JOIN rooms r ON r.id = bs.room_id
            LEFT JOIN buildings b ON b.id = r.building_id
            LEFT JOIN roommate_groups g ON g.id = a.group_id
            """.formatted(EFFECTIVE_STATUS);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final TermService terms;
    private final QuotaService quota;
    private final GroupService groups;
    private final SettingsService settings;
    private final AcademicSystemPort academicSystem;
    private final InvoiceService invoices;
    private final CreditService credit;
    private final StayService stays;

    public RegistrationService(JdbcClient jdbc, Clock clock, TermService terms, QuotaService quota, GroupService groups,
                               SettingsService settings, AcademicSystemPort academicSystem, InvoiceService invoices,
                               CreditService credit, StayService stays) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.terms = terms;
        this.quota = quota;
        this.groups = groups;
        this.settings = settings;
        this.academicSystem = academicSystem;
        this.invoices = invoices;
        this.credit = credit;
        this.stays = stays;
    }

    // ---------------------------------------------------------------- student

    @Transactional(readOnly = true)
    public RegistrationView registration(long studentId) {
        StudentRow s = student(studentId, false);
        Instant now = clock.instant();
        boolean eligible = eligible(s);
        Optional<TermView> open = termFor(studentId, now);
        if (open.isEmpty()) {
            return new RegistrationView(now, null, Phase.CLOSED, null, null, eligible, null, List.of(), null, s.surveyDone(),
                    credit.score(studentId), creditMin(), null);
        }
        TermView t = open.get();
        Phase phase = phase(t, now);
        boolean round2 = inRound2(t, now);
        Instant closesAt = switch (phase) {
            case RENEWAL -> t.renewalCloseAt();
            case REGISTRATION -> round2 ? t.round2CloseAt() : t.registrationCloseAt();
            case CLOSED -> null;
        };
        Instant nextOpensAt = Stream.of(t.renewalOpenAt(), t.registrationOpenAt(), t.round2OpenAt())
                .filter(i -> i != null && i.isAfter(now)).findFirst().orElse(null);
        Map<Long, Long> left = new HashMap<>();
        quota.rows(t.id()).stream().filter(r -> r.gender() == s.gender())
                .forEach(r -> left.put(r.roomTypeId(), r.remaining()));
        List<RoomTypeOption> roomTypes = jdbc.sql("""
                        SELECT rt.id, rt.code, rt.name, rt.capacity, rt.has_air_conditioner, rt.description, p.price
                        FROM room_types rt JOIN term_room_prices p ON p.room_type_id = rt.id AND p.term_id = ?
                        WHERE rt.active ORDER BY rt.capacity, rt.code""")
                .param(t.id())
                .query((rs, i) -> new RoomTypeOption(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getInt("capacity"), rs.getBoolean("has_air_conditioner"), rs.getString("description"),
                        MoneyPolicy.priceFrom(rs.getBigDecimal("price"), t.startDate(), t.endDate(), round2 ? t.round2MoveInOn() : null),
                        left.getOrDefault(rs.getLong("id"), 0L)))
                .list();
        // In round 2 an application whose stay ended does not count: the student may apply again.
        String allocated = round2 && !holdsBed(studentId, t.id()) ? "" : ", 'ALLOCATED'";
        ApplicationView current = views("a.student_id = :student AND a.term_id = :term AND " + EFFECTIVE_STATUS
                        + " IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION'" + allocated + ")",
                Map.of("student", studentId, "term", t.id()), now).stream().findFirst()
                .map(v -> withGroup(v, studentId, now)).orElse(null);
        return new RegistrationView(now, t, phase, closesAt, nextOpensAt, eligible, renewalInfo(s, t, now), roomTypes,
                current, s.surveyDone(), credit.score(studentId), creditMin(), round2 ? t.round2MoveInOn() : null);
    }

    /** All of the student's applications, newest first, past terms included. */
    @Transactional(readOnly = true)
    public List<ApplicationView> mine(long studentId) {
        Instant now = clock.instant();
        return views("a.student_id = :student", Map.of("student", studentId), now).stream()
                .map(v -> withGroup(v, studentId, now)).toList();
    }

    /**
     * Turns a typed group code into a group id. Call it before {@link #create} / {@link #joinGroup} and outside any
     * transaction: a wrong code is recorded in a transaction of its own, which must neither wait on the registration
     * locks nor hold a second pooled connection while the first one waits.
     */
    public Long resolveGroup(long studentId, GroupRequest g) {
        return g != null && g.hasCode() ? groups.findByCode(studentId, g.code()) : null;
    }

    /** {@code joinGroupId}: what {@link #resolveGroup} returned for {@code r.group()}, or null. */
    @Transactional
    public ApplicationView create(long studentId, CreateRequest r, Long joinGroupId) {
        GroupRequest group = r.type() == ApplicationType.NEW ? r.group() : null;
        StudentRow s = student(studentId, true); // same-student requests queue here
        Instant now = clock.instant();
        // Before the terms are read: a manager changing the round waits, so the price and the move-in day belong together.
        jdbc.sql("SELECT id FROM academic_terms WHERE status IN ('OPEN', 'ACTIVE') ORDER BY id FOR SHARE").query(Long.class).list();
        TermView term = openTerm(studentId, r.termId(), now);
        boolean round2 = inRound2(term, now);
        boolean holdsBed = holdsBed(studentId, term.id());
        if (round2 && !holdsBed) {
            closeEndedStay(studentId, term.id(), now);
        }
        for (App stale : jdbc.sql("""
                        UPDATE room_applications SET status = 'EXPIRED', expired_at = ?, updated_at = now()
                        WHERE student_id = ? AND term_id = ? AND status = 'PENDING_PAYMENT' AND hold_expires_at <= ?
                        RETURNING""" + " " + APP_COLUMNS)
                .params(Timestamp.from(now), studentId, term.id(), Timestamp.from(now)).query(RegistrationService::app).list()) {
            groups.leave(stale, now);
            invoices.cancelForApplication(stale.id()); // replaced by a new application: no late restore any more
        }
        if (round2 && holdsBed || jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE student_id = ? AND term_id = ?
                            AND status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED'))""")
                .params(studentId, term.id()).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_APPLIED", "Bạn đã có đơn đăng ký đang hoạt động trong kỳ này");
        }
        stays.requireNoTermination(studentId);
        if (!eligible(s)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_ELIGIBLE",
                    "Chỉ sinh viên đang học mới được đăng ký ở ký túc xá");
        }
        int score = credit.score(studentId);
        int min = creditMin();
        if (score < min) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "CREDIT_TOO_LOW",
                    "Điểm uy tín của bạn là " + score + ", dưới mức tối thiểu " + min + " để đăng ký ở KTX");
        }
        App app = r.type() == ApplicationType.RENEWAL ? createRenewal(s, term, now) : createNew(s, term, r.roomTypeId(), now);
        invoices.createForApplication(app.id(), s.id(), term.id(), app.roomTypeId(), app.holdExpiresAt(), now);
        if (group != null && joinGroupId != null) {
            groups.join(app, joinGroupId, now);
        } else if (group != null && group.wantsCreate()) {
            groups.create(app, now);
        }
        return view(app.id(), studentId, now);
    }

    @Transactional
    public ApplicationView cancelByStudent(long studentId, long applicationId) {
        App app = lockOwn(studentId, applicationId);
        if (app.status() != ApplicationStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "CANNOT_CANCEL",
                    "Chỉ hủy được đơn chưa thanh toán. Đơn đã thanh toán hãy liên hệ ban quản lý ký túc xá.");
        }
        Instant now = clock.instant();
        cancel(app, null, now);
        return view(applicationId, studentId, now);
    }

    /** For an existing application: create a group, or join {@code target} (from {@link #resolveGroup}). */
    @Transactional
    public ApplicationView joinGroup(long studentId, long applicationId, GroupRequest r, Long target) {
        if (r == null || !r.hasCode() && !r.wantsCreate()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Hãy chọn tạo nhóm hoặc nhập mã nhóm");
        }
        App app = lockOwn(studentId, applicationId);
        Instant now = clock.instant();
        if (app.type() == ApplicationType.RENEWAL) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "GROUP_NOT_ALLOWED", "Đơn gia hạn giữ giường cũ nên không vào nhóm được");
        }
        requireHolding(app, now);
        if (app.groupId() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_IN_GROUP", "Bạn đã ở trong một nhóm; hãy rời nhóm trước");
        }
        if (target == null) {
            groups.create(app, now);
        } else {
            groups.join(app, target, now);
        }
        return view(applicationId, studentId, now);
    }

    @Transactional
    public ApplicationView leaveGroup(long studentId, long applicationId) {
        App app = lockOwn(studentId, applicationId);
        Instant now = clock.instant();
        requireHolding(app, now);
        if (app.groupId() == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_IN_GROUP", "Đơn này không ở trong nhóm nào");
        }
        groups.leave(app, now);
        return view(applicationId, studentId, now);
    }

    // ---------------------------------------------------------------- internal (slice 4)

    /** An application as the payment module sees it. */
    public record PaymentApp(long id, long studentId, ApplicationType type, ApplicationStatus status, Instant holdExpiresAt) {
        /** Past its hold: expired lazily (still PENDING_PAYMENT) or already marked EXPIRED. */
        public boolean late(Instant now) {
            return status == ApplicationStatus.EXPIRED
                    || status == ApplicationStatus.PENDING_PAYMENT && !holdExpiresAt.isAfter(now);
        }
    }

    /** What a late payment in full did to its application (spec slice 4 §5). */
    public enum LateOutcome { RESTORED, HOLD, NONE }

    static final String UNUSABLE_BED_NOTE = "Giường cũ không còn dùng được lúc thanh toán";

    /** Takes the application's row lock first: payments lock application → invoice, like cancelling does. */
    @Transactional
    public PaymentApp lockForPayment(long applicationId) {
        App a = lock(applicationId);
        return new PaymentApp(a.id(), a.studentId(), a.type(), a.status(), a.holdExpiresAt());
    }

    /** The place is kept until then; the invoice shows the same deadline. The caller holds both rows' locks. */
    @Transactional
    public void moveHold(long applicationId, Instant until) {
        jdbc.sql("UPDATE room_applications SET hold_expires_at = ?, updated_at = now() WHERE id = ?")
                .params(Timestamp.from(until), applicationId).update();
        jdbc.sql("UPDATE invoices SET due_at = ? WHERE application_id = ? AND kind = 'REGISTRATION'")
                .params(Timestamp.from(until), applicationId).update();
    }

    /**
     * Paid in time. A renewal whose old bed is still usable gets its booking at once (ALLOCATED); otherwise the
     * application waits for allocation (PAID_WAITING_ALLOCATION) and keeps its slot.
     */
    @Transactional
    public void markPaid(long applicationId) {
        App app = lock(applicationId);
        Instant now = clock.instant();
        if (app.status() != ApplicationStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Đơn không ở trạng thái chờ thanh toán");
        }
        if (!app.holdExpiresAt().isAfter(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "HOLD_EXPIRED", "Đơn đã quá hạn giữ chỗ");
        }
        paid(app, now);
    }

    /**
     * Paid in full after the hold ran out. Under the bucket lock: if a slot is left (and, for a renewal, the old bed is
     * still free and usable) the application is restored as if paid in time; otherwise it waits on LATE_PAYMENT_HOLD
     * for a refund, and so it does when the student must leave the dorm or had
     * their data erased. NONE: the student meanwhile holds another application in the term, so this one stays EXPIRED.
     */
    @Transactional
    public LateOutcome settleLate(long applicationId) {
        App app = lock(applicationId);
        Instant now = clock.instant();
        if (app.status() != ApplicationStatus.EXPIRED && app.status() != ApplicationStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Đơn không ở trạng thái chờ thanh toán");
        }
        groups.lockOf(app); // group row before the quota bucket: the order create's stale loop takes them in
        quota.lock(app.termId(), app.roomTypeId(), app.gender());
        boolean otherActive = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE student_id = ? AND term_id = ? AND id <> ?
                            AND status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED'))""")
                .params(app.studentId(), app.termId(), app.id()).query(Boolean.class).single();
        if (otherActive) {
            jdbc.sql("UPDATE room_applications SET status = 'EXPIRED', expired_at = coalesce(expired_at, ?), updated_at = now() WHERE id = ?")
                    .params(Timestamp.from(now), app.id()).update();
            groups.leave(app, now);
            return LateOutcome.NONE;
        }
        boolean erased = jdbc.sql("SELECT erased_at IS NOT NULL FROM students WHERE id = ?").param(app.studentId())
                .query(Boolean.class).single();
        boolean slot = !erased && !stays.terminationOpen(app.studentId())
                && quota.remaining(app.termId(), app.roomTypeId(), app.gender()) > 0
                && (app.type() != ApplicationType.RENEWAL || renewalBedUsable(app));
        if (slot) {
            paid(app, now);
            return LateOutcome.RESTORED;
        }
        jdbc.sql("UPDATE room_applications SET status = 'LATE_PAYMENT_HOLD', paid_at = ?, updated_at = now() WHERE id = ?")
                .params(Timestamp.from(now), app.id()).update();
        groups.leave(app, now);
        return LateOutcome.HOLD;
    }

    /** expired: the application was flipped to EXPIRED; invoiceCancelled: its open invoice was cancelled with it. */
    public record ExpireResult(boolean expired, boolean invoiceCancelled) {}

    /**
     * The expiry job (spec slice 5 §5.1), for one application in its own transaction. Locks in a payment's order:
     * application → invoice → group. Does nothing unless the row is still PENDING_PAYMENT and past its hold, so a
     * payment that won the row lock first leaves it alone, and a payment arriving after takes the late path.
     */
    @Transactional
    public ExpireResult expireLapsed(long applicationId) {
        App app = lock(applicationId);
        Instant now = clock.instant();
        if (app.status() != ApplicationStatus.PENDING_PAYMENT || app.holdExpiresAt().isAfter(now)) {
            return new ExpireResult(false, false);
        }
        boolean open = jdbc.sql("""
                        SELECT id FROM invoices WHERE application_id = ? AND kind = 'REGISTRATION'
                            AND status IN ('UNPAID', 'PARTIALLY_PAID') FOR UPDATE""")
                .param(applicationId).query(Long.class).optional().isPresent();
        jdbc.sql("""
                        UPDATE room_applications SET status = 'EXPIRED', expired_at = ?, updated_at = now()
                        WHERE id = ? AND status = 'PENDING_PAYMENT'""")
                .params(Timestamp.from(now), applicationId).update();
        invoices.cancelForApplication(applicationId); // partial payments go to refund_due (slice 4)
        groups.leave(app, now);
        return new ExpireResult(true, open);
    }

    private void paid(App app, Instant now) {
        ApplicationStatus next = ApplicationStatus.PAID_WAITING_ALLOCATION;
        String note = null;
        if (app.type() == ApplicationType.RENEWAL) {
            if (renewalBedUsable(app)) {
                stays.startHold(jdbc.sql("""
                                INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status, previous_booking_id)
                                VALUES (?, ?, ?, ?, 'ASSIGNED', ?) RETURNING id""")
                        .params(app.id(), app.studentId(), app.renewalBedSpaceId(), app.termId(), app.renewalFromBookingId())
                        .query(Long.class).single());
                next = ApplicationStatus.ALLOCATED;
            } else {
                note = UNUSABLE_BED_NOTE; // slice 6 allocates another bed of the same room type
            }
        }
        jdbc.sql("UPDATE room_applications SET status = ?, paid_at = ?, note = coalesce(?, note), updated_at = now() WHERE id = ?")
                .params(next.name(), Timestamp.from(now), note, app.id()).update();
    }

    /**
     * The renewal's old bed can still take it: active bed, room and building, same gender and room type, no booking,
     * and the student has not moved out of it.
     */
    private boolean renewalBedUsable(App app) {
        // The lock waits for a room change being approved right now, and makes the next one wait for this payment.
        String oldStay = jdbc.sql("SELECT status FROM bookings WHERE id = ? FOR SHARE").param(app.renewalFromBookingId())
                .query(String.class).single();
        if (oldStay.equals("TRANSFERRED")) {
            return false;
        }
        return jdbc.sql("""
                        SELECT bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND b.active AND r.gender = :gender
                               AND r.room_type_id = :type
                               AND NOT EXISTS (SELECT 1 FROM bookings WHERE bed_space_id = bs.id AND term_id = :term
                                                   AND status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                                   ))
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
                        WHERE bs.id = :bed""")
                .param("gender", app.gender().name()).param("type", app.roomTypeId()).param("term", app.termId())
                .param("bed", app.renewalBedSpaceId()).query(Boolean.class).single();
    }

    private App lock(long applicationId) {
        return jdbc.sql("SELECT " + APP_COLUMNS + " FROM room_applications WHERE id = ? FOR UPDATE")
                .param(applicationId).query(RegistrationService::app).optional().orElseThrow(BusinessException::notFound);
    }

    // ---------------------------------------------------------------- staff

    @Transactional(readOnly = true)
    public PageResult<ApplicationView> search(long termId, ApplicationStatus status, ApplicationType type,
                                              Long roomTypeId, Gender gender, String q, int page, int size) {
        terms.get(termId);
        StringBuilder where = new StringBuilder("a.term_id = :term");
        Map<String, Object> params = new HashMap<>(Map.of("term", termId));
        if (status != null) {
            where.append(" AND ").append(EFFECTIVE_STATUS).append(" = :status");
            params.put("status", status.name());
        }
        if (type != null) {
            where.append(" AND a.type = :type");
            params.put("type", type.name());
        }
        if (roomTypeId != null) {
            where.append(" AND a.room_type_id = :roomType");
            params.put("roomType", roomTypeId);
        }
        if (gender != null) {
            where.append(" AND a.gender = :gender");
            params.put("gender", gender.name());
        }
        if (StringUtils.hasText(q)) {
            where.append(" AND (lower(s.student_code) LIKE :q OR lower(s.full_name) LIKE :q)");
            params.put("q", LikePattern.contains(q));
        }
        Instant now = clock.instant();
        params.put("now", Timestamp.from(now));
        long total = jdbc.sql("SELECT count(*) FROM (" + VIEW_SELECT + " WHERE " + where + ") AS x")
                .params(params).query(Long.class).single();
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 500);
        List<ApplicationView> items = views(where + " LIMIT " + s + " OFFSET " + (long) p * s, params, now);
        return new PageResult<>(items, total, p, s);
    }

    @Transactional
    public CancelResult cancelByManager(long applicationId, String reason) {
        App app = jdbc.sql("SELECT " + APP_COLUMNS + " FROM room_applications WHERE id = ? FOR UPDATE")
                .param(applicationId).query(RegistrationService::app).optional().orElseThrow(BusinessException::notFound);
        if (app.status() != ApplicationStatus.PENDING_PAYMENT && app.status() != ApplicationStatus.PAID_WAITING_ALLOCATION) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_STATE",
                    "Chỉ hủy được đơn đang chờ thanh toán hoặc đã thanh toán chờ xếp phòng");
        }
        Instant now = clock.instant();
        boolean refund = cancel(app, reason.trim(), now);
        return new CancelResult(views("a.id = :id", Map.of("id", applicationId), now).getFirst(),
                refund || app.status() == ApplicationStatus.PAID_WAITING_ALLOCATION);
    }

    /** An application for a later term that a decision to leave cancels; {@code refund} is what goes back to the student. */
    public record NextTerm(long applicationId, String termName, ApplicationStatus status, BigDecimal refund) {}

    /** What {@link #cancelLaterTerms} would do now. */
    @Transactional(readOnly = true)
    public List<NextTerm> laterTerms(long studentId, LocalDate afterStart) {
        return laterTerms(studentId, afterStart, null, false);
    }

    /**
     * The student must leave the dorm: every live application for a term starting after {@code afterStart} is cancelled and
     * paid back in full, its booking released. The caller locked the student; all their later applications are locked here,
     * EXPIRED ones too, so that a late payment cannot restore one meanwhile. Lapsed ones are left to the expiry job.
     */
    @Transactional
    public List<NextTerm> cancelLaterTerms(long studentId, LocalDate afterStart, String reason) {
        return laterTerms(studentId, afterStart, reason, true);
    }

    private List<NextTerm> laterTerms(long studentId, LocalDate afterStart, String reason, boolean write) {
        Instant now = clock.instant();
        List<NextTerm> out = new ArrayList<>();
        for (App app : jdbc.sql("SELECT " + APP_COLUMNS + "\n" + """
                        FROM room_applications WHERE student_id = ?
                            AND term_id IN (SELECT id FROM academic_terms WHERE start_date > ?) ORDER BY id""" + (write ? " FOR UPDATE" : ""))
                .params(studentId, afterStart).query(RegistrationService::app).list()) {
            BigDecimal refund;
            if (app.status() == ApplicationStatus.ALLOCATED) {
                // The stay's refund covers the whole term, so cancelForApplication must not send the invoice back as well.
                Long booking = jdbc.sql("SELECT id FROM bookings WHERE application_id = ? AND status IN ("
                                + BookingStatuses.HOLDING_BED_SQL + ")").param(app.id()).query(Long.class).optional().orElse(null);
                if (booking == null) {
                    continue; // a no-show or an earlier check-out: already settled
                }
                refund = stays.releaseUnused(booking, "Phải rời ký túc xá trước kỳ sau", write).roomRefundAmount();
                if (write) {
                    markCancelled(app, reason, now);
                    groups.leave(app, now);
                }
            } else if (app.holding(now)) {
                refund = jdbc.sql("""
                                SELECT greatest(0, i.paid_amount - coalesce((SELECT sum(l.amount) FROM invoice_lines l
                                    WHERE l.invoice_id = i.id AND l.line_type = 'DEPOSIT'), 0))
                                FROM invoices i WHERE i.application_id = ? AND i.kind = 'REGISTRATION'""")
                        .param(app.id()).query(BigDecimal.class).optional().orElse(BigDecimal.ZERO);
                if (write) {
                    cancel(app, reason, now);
                }
            } else {
                continue;
            }
            out.add(new NextTerm(app.id(), terms.get(app.termId()).name(), app.status(), refund));
        }
        return out;
    }

    // ---------------------------------------------------------------- rules

    private App createNew(StudentRow s, TermView term, Long roomTypeId, Instant now) {
        if (roomTypeId == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "ROOM_TYPE_UNAVAILABLE", "Hãy chọn loại phòng");
        }
        Phase phase = phase(term, now);
        if (phase == Phase.RENEWAL) {
            // A renewer whose old bed cannot be kept may take the same room type now, so they keep their head start.
            RenewalInfo info = renewalInfo(s, term, now);
            if (info == null || info.eligible() || info.roomTypeId() != roomTypeId) {
                throw outsideWindow("Đang trong đợt gia hạn; đăng ký mới mở từ " + term.registrationOpenAt());
            }
        } else if (phase != Phase.REGISTRATION) {
            throw outsideWindow("Hiện không trong đợt đăng ký mới");
        }
        if (!jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_types rt JOIN term_room_prices p ON p.room_type_id = rt.id
                            WHERE rt.id = ? AND rt.active AND p.term_id = ?)""")
                .params(roomTypeId, term.id()).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "ROOM_TYPE_UNAVAILABLE",
                    "Loại phòng này không mở đăng ký trong kỳ " + term.name());
        }
        return insertHolding(s, term, roomTypeId, null, null, inRound2(term, now) ? term.round2MoveInOn() : null, now);
    }

    private App createRenewal(StudentRow s, TermView term, Instant now) {
        if (phase(term, now) != Phase.RENEWAL) {
            throw outsideWindow("Hiện không trong đợt gia hạn");
        }
        RenewalInfo info = renewalInfo(s, term, now);
        if (info == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_PREVIOUS_BOOKING",
                    "Bạn không ở ký túc xá trong kỳ liền trước nên không gia hạn được; hãy đăng ký mới");
        }
        if (!info.eligible()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "RENEWAL_BED_UNAVAILABLE",
                    "Không gia hạn được giường cũ: " + info.reason(), Map.of("reason", info.reason()));
        }
        return insertHolding(s, term, info.roomTypeId(), info.bedSpaceId(), info.previousBookingId(), null, now);
    }

    /** Takes the bucket lock, recounts inside it, then inserts: no two holders can both see the last slot. */
    private App insertHolding(StudentRow s, TermView term, long roomTypeId, Long bedId, Long previousBookingId, LocalDate moveInOn,
                              Instant now) {
        quota.lock(term.id(), roomTypeId, s.gender());
        if (quota.remaining(term.id(), roomTypeId, s.gender()) <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "QUOTA_EXHAUSTED", "Loại phòng này đã hết suất cho "
                    + (s.gender() == Gender.MALE ? "nam" : "nữ") + " trong kỳ " + term.name());
        }
        Instant hold = now.plus(Duration.ofHours(settings.getInt(SettingKey.HOLD_HOURS)));
        return jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, renewal_bed_space_id,
                            renewal_from_booking_id, move_in_on, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_PAYMENT', ?, ?) RETURNING""" + " " + APP_COLUMNS)
                .params(s.id(), term.id(), roomTypeId, s.gender().name(),
                        (bedId == null ? ApplicationType.NEW : ApplicationType.RENEWAL).name(), bedId, previousBookingId, moveInOn,
                        Timestamp.from(hold), Timestamp.from(now))
                .query(RegistrationService::app).single();
    }

    /**
     * Null when the student had no ASSIGNED/CHECKED_IN booking in the immediately previous term (no summer skip);
     * otherwise whether that bed can be kept, and why not.
     */
    private RenewalInfo renewalInfo(StudentRow s, TermView term, Instant now) {
        Optional<TermView> previous = terms.previousTerm(term.id());
        if (previous.isEmpty()) {
            return null;
        }
        Optional<PreviousBooking> booking = jdbc.sql("""
                        SELECT id, bed_space_id FROM bookings
                        WHERE student_id = ? AND term_id = ? AND status IN ('ASSIGNED', 'CHECKED_IN') ORDER BY id DESC LIMIT 1""")
                .params(s.id(), previous.get().id()).query(PreviousBooking.class).optional();
        if (booking.isEmpty()) {
            return null;
        }
        long bedId = booking.get().bedSpaceId();
        OldBed bed = jdbc.sql("""
                        SELECT bs.status AS bed_status, r.status AS room_status, b.active AS building_active, r.gender,
                               r.room_type_id, rt.name AS room_type_name, rt.active AS type_active, p.price,
                               b.code || '-' || r.room_number || ' / ' || bs.label AS label
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
                        JOIN room_types rt ON rt.id = r.room_type_id
                        LEFT JOIN term_room_prices p ON p.room_type_id = r.room_type_id AND p.term_id = ?
                        WHERE bs.id = ?""")
                .params(term.id(), bedId).query(OldBed.class).single();
        boolean taken = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings WHERE bed_space_id = :bed AND term_id = :term
                                          AND status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                          ) AND student_id <> :student)
                            OR EXISTS (SELECT 1 FROM room_applications WHERE renewal_bed_space_id = :bed AND term_id = :term
                                          AND student_id <> :student AND (status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')
                                              OR status = 'PENDING_PAYMENT' AND hold_expires_at > :now))""")
                .param("bed", bedId).param("term", term.id()).param("student", s.id()).param("now", Timestamp.from(now))
                .query(Boolean.class).single();
        String reason = null;
        if (!"ACTIVE".equals(bed.bedStatus())) {
            reason = "giường cũ đang " + ("MAINTENANCE".equals(bed.bedStatus()) ? "bảo trì" : "dành cho cán bộ");
        } else if (!"ACTIVE".equals(bed.roomStatus())) {
            reason = "phòng cũ đã ngừng hoạt động";
        } else if (!bed.buildingActive()) {
            reason = "tòa của phòng cũ đã ngừng hoạt động";
        } else if (bed.gender() != s.gender()) {
            reason = "phòng cũ đã chuyển sang dành cho sinh viên " + (bed.gender() == Gender.MALE ? "nam" : "nữ");
        } else if (!bed.typeActive() || bed.price() == null) {
            reason = "loại phòng hiện tại của phòng cũ không mở đăng ký trong kỳ " + term.name();
        } else if (taken) {
            reason = "giường cũ đã có người khác giữ trong kỳ " + term.name();
        }
        return new RenewalInfo(reason == null, bed.label(), bed.roomTypeId(), bed.roomTypeName(), bed.price(), reason,
                bedId, booking.get().id());
    }

    /** Returns true when money already paid on its invoice must go back. */
    private boolean cancel(App app, String reason, Instant now) {
        if (app.status() == ApplicationStatus.PENDING_PAYMENT && !app.holdExpiresAt().isAfter(now)) {
            // Lapsed but not yet flipped: the expiry job turns it EXPIRED (spec slice 5 §6.3).
            throw new BusinessException(HttpStatus.CONFLICT, "HOLD_EXPIRED", "Đơn đã quá hạn giữ chỗ, hệ thống sẽ tự chuyển sang hết hạn");
        }
        markCancelled(app, reason, now);
        groups.leave(app, now);
        return invoices.cancelForApplication(app.id());
    }

    private void markCancelled(App app, String reason, Instant now) {
        jdbc.sql("""
                        UPDATE room_applications SET status = 'CANCELLED', cancelled_at = ?, cancelled_by = ?,
                            cancel_reason = ?, updated_at = now() WHERE id = ?""")
                .params(Timestamp.from(now), CurrentUser.id(), reason, app.id()).update();
    }

    private static void requireHolding(App app, Instant now) {
        if (!app.holding(now)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_STATE",
                    "Chỉ đổi nhóm được khi đơn đang giữ chỗ hoặc đã thanh toán chờ xếp phòng");
        }
    }

    private int creditMin() {
        return settings.getInt(SettingKey.CREDIT_MIN_TO_REGISTER);
    }

    private boolean eligible(StudentRow s) {
        return academicSystem.findByStudentCode(s.studentCode())
                .map(p -> p.academicStatus() == AcademicStatus.ACTIVE).orElse(false);
    }

    private static Phase phase(TermView t, Instant now) {
        if (within(now, t.renewalOpenAt(), t.renewalCloseAt())) {
            return Phase.RENEWAL;
        }
        return within(now, t.registrationOpenAt(), t.registrationCloseAt()) || inRound2(t, now) ? Phase.REGISTRATION : Phase.CLOSED;
    }

    private static boolean inRound2(TermView t, Instant now) {
        return within(now, t.round2OpenAt(), t.round2CloseAt());
    }

    private boolean holdsBed(long studentId, long termId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM bookings WHERE student_id = ? AND term_id = ? AND status IN ("
                        + BookingStatuses.HOLDING_BED_SQL + "))")
                .params(studentId, termId).query(Boolean.class).single();
    }

    /** The student's stay of this term is over (no-show, cancelled, left): its application makes room, its money stays settled. */
    private void closeEndedStay(long studentId, long termId, Instant now) {
        jdbc.sql("SELECT " + APP_COLUMNS + " FROM room_applications WHERE student_id = ? AND term_id = ? AND status = 'ALLOCATED' FOR UPDATE")
                .params(studentId, termId).query(RegistrationService::app).list().forEach(old -> {
                    markCancelled(old, "Đăng ký lại ở đợt 2", now);
                    groups.leave(old, now);
                });
    }

    /**
     * The term a student sees: the running one while its second round concerns them (it is open and they have no bed there,
     * or their round-2 application still waits), else the earliest OPEN one. Renewals of the next term may be open meanwhile.
     */
    private Optional<TermView> termFor(long studentId, Instant now) {
        return terms.list().stream()
                .filter(t -> t.status() == TermStatus.ACTIVE && t.round2MoveInOn() != null)
                .filter(t -> inRound2(t, now) && !holdsBed(studentId, t.id()) || jdbc.sql("""
                                SELECT EXISTS (SELECT 1 FROM room_applications WHERE student_id = ? AND term_id = ?
                                    AND move_in_on IS NOT NULL AND (status = 'PAID_WAITING_ALLOCATION'
                                        OR status = 'PENDING_PAYMENT' AND hold_expires_at > ?))""")
                        .params(studentId, t.id(), Timestamp.from(now)).query(Boolean.class).single())
                .findFirst().or(this::firstOpenTerm);
    }

    private static boolean within(Instant now, Instant open, Instant close) {
        return open != null && close != null && !now.isBefore(open) && now.isBefore(close);
    }

    private Optional<TermView> firstOpenTerm() {
        return terms.list().stream().filter(t -> t.status() == TermStatus.OPEN).findFirst();
    }

    /** The given term (404 if unknown), or the one the student sees; it must be OPEN, or running with its second round open. */
    private TermView openTerm(long studentId, Long termId, Instant now) {
        Optional<TermView> t = termId == null ? termFor(studentId, now) : Optional.of(terms.get(termId));
        if (t.isEmpty() || t.get().status() != TermStatus.OPEN
                && !(t.get().status() == TermStatus.ACTIVE && inRound2(t.get(), now))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN", "Hiện chưa có kỳ nào mở đăng ký");
        }
        return t.get();
    }

    private StudentRow student(long studentId, boolean lock) {
        return jdbc.sql("SELECT id, student_code, gender, lifestyle_updated_at IS NOT NULL AS survey_done FROM students WHERE id = ? AND erased_at IS NULL"
                        + (lock ? " " + STUDENT_ROW_LOCK : ""))
                .param(studentId).query(StudentRow.class).optional().orElseThrow(BusinessException::notFound);
    }

    /** Someone else's application answers 404, as if it did not exist. */
    private App lockOwn(long studentId, long applicationId) {
        return jdbc.sql("SELECT " + APP_COLUMNS + " FROM room_applications WHERE id = ? AND student_id = ? FOR UPDATE")
                .params(applicationId, studentId).query(RegistrationService::app).optional()
                .orElseThrow(BusinessException::notFound);
    }

    private ApplicationView view(long applicationId, long studentId, Instant now) {
        return withGroup(views("a.id = :id", Map.of("id", applicationId), now).getFirst(), studentId, now);
    }

    private ApplicationView withGroup(ApplicationView v, long studentId, Instant now) {
        return v.groupId() == null ? v : v.withGroup(groups.view(v.groupId(), studentId, now));
    }

    /** {@code where} may end with LIMIT/OFFSET; newest first. */
    private List<ApplicationView> views(String where, Map<String, Object> params, Instant now) {
        String sql = VIEW_SELECT + " WHERE " + where;
        int limit = sql.indexOf(" LIMIT ");
        String order = " ORDER BY a.created_at DESC, a.id DESC";
        sql = limit < 0 ? sql + order : sql.substring(0, limit) + order + sql.substring(limit);
        Map<String, Object> all = new HashMap<>(params);
        all.put("now", Timestamp.from(now));
        return jdbc.sql(sql).params(all).query(RegistrationService::view).list();
    }

    private static BusinessException outsideWindow(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "OUTSIDE_WINDOW", message);
    }

    private static App app(ResultSet rs, int i) throws SQLException {
        return new App(rs.getLong("id"), rs.getLong("student_id"), rs.getLong("term_id"), rs.getLong("room_type_id"),
                Gender.valueOf(rs.getString("gender")), ApplicationType.valueOf(rs.getString("type")),
                (Long) rs.getObject("renewal_bed_space_id"), (Long) rs.getObject("renewal_from_booking_id"),
                (Long) rs.getObject("group_id"), ApplicationStatus.valueOf(rs.getString("status")),
                instant(rs, "hold_expires_at"));
    }

    private static ApplicationView view(ResultSet rs, int i) throws SQLException {
        return new ApplicationView(rs.getLong("id"), rs.getLong("student_id"), rs.getString("student_code"),
                rs.getString("full_name"), Gender.valueOf(rs.getString("gender")), rs.getLong("term_id"),
                rs.getString("term_name"), ApplicationType.valueOf(rs.getString("type")), rs.getLong("room_type_id"),
                rs.getString("room_type_code"), rs.getString("room_type_name"), price(rs),
                rs.getString("bed_label"), ApplicationStatus.valueOf(rs.getString("status")),
                instant(rs, "hold_expires_at"), instant(rs, "paid_at"), instant(rs, "created_at"),
                (Long) rs.getObject("group_id"), rs.getString("group_code"), rs.getString("cancel_reason"),
                instant(rs, "cancelled_at"), rs.getString("note"), rs.getObject("move_in_on", LocalDate.class), null);
    }

    private static BigDecimal price(ResultSet rs) throws SQLException {
        BigDecimal price = rs.getBigDecimal("price");
        return price == null ? null : MoneyPolicy.priceFrom(price, rs.getObject("start_date", LocalDate.class),
                rs.getObject("end_date", LocalDate.class), rs.getObject("move_in_on", LocalDate.class));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }
}
