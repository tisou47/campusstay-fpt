package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.allocation.AllocationService;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.payment.InvoiceService;
import vn.edu.fpt.campusstay.registration.QuotaService;
import vn.edu.fpt.campusstay.selfservice.StaffTaskService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/**
 * A student's stay on a bed (spec slice 7 §4, §8): check-in, check-out, transfer. Every write locks the booking row
 * first ({@code FOR UPDATE}), so two clerks acting on one booking run one after the other.
 */
@Service
public class StayService {

    /**
     * {@code terminationReason}, {@code leaveBy}: of the decision to leave the dorm not cancelled on this stay, or null.
     * {@code moveInOn}: the day the stay may be used from; {@code checkInDeadline}: null unless ASSIGNED.
     */
    public record BookingView(long id, long studentId, String studentCode, String fullName, Gender gender,
                              String academicStatus, long termId, String termName, String termStatus, LocalDate startDate,
                              LocalDate endDate, String status, LocalDate checkInDate, LocalDate checkOutDate,
                              long bedSpaceId, String buildingCode, String roomNumber, String bedLabel, long roomTypeId,
                              String roomTypeName, Long previousBookingId, String note, String terminationReason,
                              LocalDate leaveBy, LocalDate moveInOn, LocalDate checkInDeadline) {}

    /** A same-bed renewal the rollover job will check in (§5): never a no-show, whatever order the jobs run in. */
    public static final String NOT_ROLLING_OVER = " " + """
             NOT EXISTS (SELECT 1 FROM bookings ob WHERE ob.id = bk.previous_booking_id AND ob.status = 'CHECKED_IN'
                         AND ob.bed_space_id = bk.bed_space_id)""";

    /** The day a stay counts from: its round's move-in day, else the start of the term. Needs {@link #JOIN_APPLICATION}. */
    public static final String MOVE_IN_SQL = "coalesce(ra.move_in_on, t.start_date)";

    public static final String JOIN_APPLICATION = " LEFT JOIN room_applications ra ON ra.id = bk.application_id ";

    /** The last day an ASSIGNED booking keeps its bed (đợt 2 spec §4.3), always before the term ends. */
    public static final String DEADLINE_SQL = "least(t.end_date - 1, coalesce(bk.hold_until, " + MOVE_IN_SQL + " + coalesce((SELECT CAST(value AS integer)"
            + " FROM system_settings WHERE key = 'NO_SHOW_DAYS'), " + SettingKey.NO_SHOW_DAYS.defaultValue() + ")))";

    /** The request {@code l} is about the stay {@code bk}: not left from a stay the student lost earlier in the term. */
    static final String LATE_REQUEST_OF_STAY = "(ra.id IS NULL OR l.created_at >= ra.created_at)";

    /** On day {@code :day} the bed goes back: the last day is past, and no waiting late request asks for a day still to come. */
    static final String LOST_SQL = DEADLINE_SQL + " < :day AND NOT EXISTS (SELECT 1 FROM late_checkin_requests l"
            + " WHERE l.student_id = bk.student_id AND l.term_id = bk.term_id AND l.status = 'PENDING' AND l.requested_on >= :day AND "
            + LATE_REQUEST_OF_STAY + ")";

    static final String BOOKING_SELECT = """
            SELECT bk.id, bk.student_id, s.student_code, s.full_name, s.gender, s.academic_status, bk.term_id,
                   t.name AS term_name, t.status AS term_status, t.start_date, t.end_date, bk.status, bk.check_in_date,
                   bk.check_out_date, bk.bed_space_id, bu.code AS building_code, r.room_number, bs.label AS bed_label,
                   r.room_type_id, rt.name AS room_type_name, bk.previous_booking_id, bk.note,
                   d.reason AS termination_reason, d.leave_by, %s AS move_in_on,
                   CASE WHEN bk.status = 'ASSIGNED' THEN %s END AS check_in_deadline
            FROM bookings bk JOIN students s ON s.id = bk.student_id JOIN academic_terms t ON t.id = bk.term_id
            JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN rooms r ON r.id = bs.room_id
            JOIN buildings bu ON bu.id = r.building_id JOIN room_types rt ON rt.id = r.room_type_id
            LEFT JOIN terminations d ON d.booking_id = bk.id AND d.cancelled_at IS NULL""".formatted(MOVE_IN_SQL, DEADLINE_SQL)
            + JOIN_APPLICATION;

    /** The locked booking with its term. */
    public record Locked(long id, long studentId, long termId, String status, long bedSpaceId, Long applicationId,
                  LocalDate startDate, LocalDate endDate, String termStatus, LocalDate moveInOn) {

        /** Days left to pay back or charge for on {@code day}: none before the move-in day were ever paid for. */
        long remaining(LocalDate day) {
            return MoneyPolicy.remaining(startDate, endDate, day.isBefore(moveInOn) ? moveInOn : day);
        }
    }

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final InspectionService inspections;
    private final InvoiceService invoices;
    private final RefundService refunds;
    private final QuotaService quota;
    private final StaffTaskService tasks;
    private final AuditService audit;

    public StayService(JdbcClient jdbc, Clock clock, SettingsService settings, InspectionService inspections,
                       InvoiceService invoices, RefundService refunds, QuotaService quota, StaffTaskService tasks,
                       AuditService audit) {
        this.audit = audit;
        this.tasks = tasks;
        this.quota = quota;
        this.invoices = invoices;
        this.refunds = refunds;
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.inspections = inspections;
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public BookingView get(long bookingId) {
        return jdbc.sql(BOOKING_SELECT + " WHERE bk.id = ?").param(bookingId).query(BookingView.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    /**
     * Front desk: ASSIGNED bookings of open or running terms, and CHECKED_IN bookings of any term (a student still
     * in a closed term must be found to be checked out), whose student code or name matches.
     */
    @Transactional(readOnly = true)
    public List<BookingView> frontDesk(String q) {
        if (!StringUtils.hasText(q)) {
            return List.of();
        }
        return jdbc.sql(BOOKING_SELECT + " " + """
                         WHERE (bk.status IN (""" + BookingStatuses.STAYING_SQL + """
                         ) OR (bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE')))
                           AND (lower(s.student_code) LIKE :q OR lower(s.full_name) LIKE :q)
                         ORDER BY s.student_code, t.start_date LIMIT 50""")
                .param("q", LikePattern.contains(q)).query(BookingView.class).list();
    }

    /** Tab "Đang ở": every booking of the term, optionally of one status. */
    @Transactional(readOnly = true)
    public List<BookingView> termBookings(long termId, String status) {
        return jdbc.sql(BOOKING_SELECT + " WHERE bk.term_id = :term AND (CAST(:status AS text) IS NULL OR bk.status = :status)"
                        + " ORDER BY bu.code, length(r.room_number), r.room_number, bs.label, bk.id")
                .param("term", termId).param("status", status).query(BookingView.class).list();
    }

    public record UpcomingNoShow(BookingView booking, LocalDate deadline) {}

    /** "Sắp no-show": ASSIGNED bookings of open or running terms, with the last day to check in, soonest first. */
    @Transactional(readOnly = true)
    public List<UpcomingNoShow> upcomingNoShows() {
        return jdbc.sql(BOOKING_SELECT + " WHERE bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE') AND" + NOT_ROLLING_OVER
                        + " ORDER BY check_in_deadline, s.student_code")
                .query(BookingView.class).list().stream()
                .map(b -> new UpcomingNoShow(b, b.checkInDeadline())).toList();
    }

    // ---------------------------------------------------------------- check-in (§4)

    /** A bed given after the move-in day is kept NO_SHOW_DAYS from today: the usual last day may be past already. */
    @Transactional
    public void startHold(long bookingId) {
        jdbc.sql("""
                        UPDATE bookings SET hold_until = :until WHERE id = :id AND :today >
                            (SELECT %s FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id %s WHERE bk.id = :id)"""
                        .formatted(MOVE_IN_SQL, JOIN_APPLICATION))
                .param("until", today().plusDays(settings.getInt(SettingKey.NO_SHOW_DAYS))).param("id", bookingId)
                .param("today", today()).update();
    }

    @Transactional
    public BookingView checkIn(long bookingId, InspectionService.RecordInput input) {
        Locked b = lock(bookingId);
        requireCheckInAllowed(b);
        long record = inspections.insert(bookingId, "CHECK_IN", inspections.items(b.bedSpaceId(), input), input);
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN', check_in_date = ? WHERE id = ?").params(today(), bookingId).update();
        audit.record("STAFF_CHECKIN", AuditTarget.booking(bookingId), Map.of("status", b.status()), Map.of("status", "CHECKED_IN",
                "inspectionId", record, "photos", input.photoIds() == null ? 0 : input.photoIds().size()), null);
        closeEarlyRollover(bookingId);
        return get(bookingId);
    }

    /**
     * Lát 26 dòng 39 (BR-NP-10): checking in a same-bed renewal early ends the old booking today, as RolloverJob would
     * on the start date; otherwise the old one would turn OVERSTAY. No record, no settlement.
     */
    private void closeEarlyRollover(long bookingId) {
        Long old = jdbc.sql("""
                        SELECT ob.id FROM bookings nb JOIN bookings ob ON ob.id = nb.previous_booking_id
                        WHERE nb.id = ? AND ob.status = 'CHECKED_IN' AND ob.bed_space_id = nb.bed_space_id
                        FOR NO KEY UPDATE OF ob""").param(bookingId).query(Long.class).optional().orElse(null);
        if (old == null) {
            return;
        }
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = ? WHERE id = ?").params(today(), old).update();
        audit.record("ROLLOVER_EARLY", AuditTarget.booking(old), Map.of("status", "CHECKED_IN"),
                Map.of("status", "CHECKED_OUT", "nextBookingId", bookingId), null);
    }

    /** The v1 check-in rules, shared with the student's own check-in (slice 13 spec 5.1). */
    public void requireCheckInAllowed(Locked b) {
        if (b.status().equals("NO_SHOW")) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_SHOW", "Booking đã bị đánh dấu không đến nhận phòng");
        }
        requireStatus(b, "ASSIGNED");
        if (!b.termStatus().equals("OPEN") && !b.termStatus().equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN", "Kỳ của booking này đã đóng");
        }
        LocalDate from = b.moveInOn().minusDays(settings.getInt(SettingKey.CHECKIN_EARLY_DAYS));
        if (today().isBefore(from)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_EARLY",
                    "Chưa tới ngày nhận phòng: được nhận từ " + from.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
    }

    // ---------------------------------------------------------------- check-out (§8.2, §8.3)

    public record CheckOutInput(List<InspectionService.@Valid @NotNull ItemInput> items, List<UUID> photoIds,
                                @Size(max = 1000) String note,
                                @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal damageAmount,
                                @Size(max = 500) String damageReason, LeaveReason leaveReason) {

        public InspectionService.RecordInput record() {
            return new InspectionService.RecordInput(items == null ? List.of() : items, photoIds, note);
        }
    }

    /**
     * What a check-out settles. Ids are null in a preview. {@code leaveReason}: why the student left before the term
     * ended (lát 23), null when no day was left to refund. {@code depositAmount}, {@code unpaidUtilityAmount},
     * {@code refundAmount}: always 0 since lát 23 dropped the deposit (BR-TT-03); kept for app 1.2.1 and old statements.
     */
    public record Settlement(long bookingId, String bookingStatus, BigDecimal depositAmount, BigDecimal defaultDamage,
                             BigDecimal damageAmount, BigDecimal unpaidUtilityAmount, BigDecimal roomRefundAmount,
                             BigDecimal refundAmount, BigDecimal damageInvoiceAmount, Long damageInvoiceId,
                             boolean continuing, List<String> changedItems, Long overstayDays, BigDecimal overstayAmount,
                             BigDecimal overstayInvoiceAmount, Long overstayInvoiceId, String leaveReason) {

        /** Slice 14: a statement sent before 14b has no overstay fields; read them as 0. */
        public BigDecimal overstay() {
            return overstayAmount == null ? BigDecimal.ZERO : overstayAmount;
        }

        public BigDecimal overstayInvoice() {
            return overstayInvoiceAmount == null ? BigDecimal.ZERO : overstayInvoiceAmount;
        }
    }

    /**
     * What a check-out is settled on: the final item list, the leaver's share of the damage charges (slice 14; null =
     * the v1 rule, every changed item at catalog price), an optional damage amount by hand with its reason, a note, and
     * the manager's overstay amount after a dispute (slice 14 plan ruling 11; null = computed), the leave reason (lát 23; null
     * = VOLUNTARY, a statement sent before it).
     */
    public record CheckoutBasis(List<InspectionService.Item> items, BigDecimal ownDamage, BigDecimal damageOverride,
                                String damageReason, String note, BigDecimal overstayOverride,
                                LeaveReason leaveReason) {}

    /** A ROOM_DIFF invoice cut by money owed back (BA 5.2 A, slice 11): its new amount, status and note. */
    public record RoomDiffOffset(long invoiceId, BigDecimal take, BigDecimal newAmount, String status, String note) {}

    /** Every number of a check-out and every write it needs, computed without writing ({@link #apply} writes it). */
    public record SettlementPlan(Locked booking, LocalDate leaveDate, Settlement settlement, List<RoomDiffOffset> offsets,
                                 String note) {}

    /**
     * v1 staff check-out of a CHECKED_IN booking, settled at once; an ASSIGNED booking of a RESERVED/DROPPED student
     * leaves unused. Slice 13 sends staff check-outs of CHECKED_IN bookings through the review instead.
     */
    @Transactional
    public Settlement checkOut(long bookingId, CheckOutInput input) {
        Locked b = lock(bookingId);
        Settlement forced = forcedLeave(b, true);
        if (forced != null) {
            return forced;
        }
        requireStatus(b, "CHECKED_IN");
        LeaveReason leaveReason = leaveReason(b, today(), input.leaveReason());
        List<InspectionService.Item> items = inspections.items(b.bedSpaceId(), input.record());
        SettlementPlan p = plan(b, basis(items, input, leaveReason), today(), true);
        inspections.insert(bookingId, "CHECK_OUT", items, input.record());
        jdbc.sql("UPDATE bookings SET check_out_date = ? WHERE id = ?").params(p.leaveDate(), bookingId).update();
        return apply(p, "CHECKED_OUT");
    }

    /**
     * A next-term booking given up because the student must leave the dorm now (spec 2026-12-22 cham-dut-giua-ky §4.2): the
     * term was never used, so everything paid for it goes back whatever the reason. {@code write} false only computes.
     */
    @Transactional
    public Settlement releaseUnused(long bookingId, String reason, boolean write) {
        Locked b = write ? lock(bookingId) : find(bookingId);
        if (!b.status().equals("ASSIGNED")) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Sinh viên đã nhận phòng kỳ sau, hãy ra quyết định cho lượt ở đó");
        }
        // What came in for the term, not today's price: a difference written off or never invoiced (ROOM_DIFF_MODE NONE)
        // was not paid, and a cheaper room's refund already went back.
        BigDecimal received = jdbc.sql("""
                        SELECT greatest(0,
                            coalesce((SELECT sum(i.paid_amount) FROM invoices i WHERE i.kind = 'REGISTRATION' AND i.application_id = o.application_id), 0)
                          - coalesce((SELECT sum(l.amount) FROM invoice_lines l JOIN invoices i ON i.id = l.invoice_id
                                      WHERE l.line_type = 'DEPOSIT' AND i.kind = 'REGISTRATION' AND i.application_id = o.application_id), 0)
                          + coalesce((SELECT sum(i.paid_amount) FROM invoices i JOIN bookings x ON x.id = i.booking_id
                                      WHERE i.kind = 'ROOM_DIFF' AND x.application_id = o.application_id), 0)
                          - coalesce((SELECT sum(f.amount) FROM refunds f JOIN bookings x ON x.id = f.booking_id
                                      WHERE f.kind = 'ROOM_DIFF' AND x.application_id = o.application_id), 0))
                        FROM bookings o WHERE o.id = ?""").param(bookingId).query(BigDecimal.class).single();
        return leaveUnused(b, "CANCELLED", 100, received, null, reason, write);
    }

    /** A decision to leave the dorm is in force: not cancelled, and the student has not left yet. */
    @Transactional(readOnly = true)
    public boolean terminationOpen(long studentId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM terminations d JOIN bookings b ON b.id = d.booking_id
                            WHERE b.student_id = ? AND d.cancelled_at IS NULL AND b.status IN (""" + BookingStatuses.STAYING_SQL + """
                            ))""")
                .param(studentId).query(Boolean.class).single();
    }

    /** Not @Transactional: a caller may catch this, and a throw through the proxy would doom its transaction. */
    public void requireNoTermination(long studentId) {
        if (terminationOpen(studentId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERMINATION_OPEN", "Sinh viên đang có quyết định phải rời ký túc xá");
        }
    }

    /** An ASSIGNED booking of a RESERVED/DROPPED student leaves before moving in; null for any other booking. */
    public Settlement forcedLeave(Locked b, boolean write) {
        if (b.status().equals("ASSIGNED")) {
            String academic = jdbc.sql("SELECT academic_status FROM students WHERE id = ?").param(b.studentId())
                    .query(String.class).single();
            if (academic.equals("RESERVED") || academic.equals("DROPPED")) {
                return leaveUnused(b, "CANCELLED", settings.getInt(LeaveReason.VOLUNTARY.percentKey()), null, LeaveReason.VOLUNTARY,
                        "Buộc rời trước khi nhận phòng", write);
            }
        }
        return null;
    }

    /**
     * Lát 23: leaving before the term ends needs a reason (422), and only a dorm manager or an admin may give the school's
     * own reason, the one that refunds in full (403, BA 13/12/2026). Checked when staff send the input, preview included.
     * A decision to leave the dorm has settled the reason already: whatever staff send, it is the one returned.
     */
    public LeaveReason leaveReason(Locked b, LocalDate leaveDate, LeaveReason reason) {
        if (b.remaining(leaveDate) == 0) {
            return reason;
        }
        LeaveReason decided = jdbc.sql("SELECT reason FROM terminations WHERE booking_id = ? AND cancelled_at IS NULL")
                .param(b.id()).query(LeaveReason.class).optional().orElse(null);
        if (decided != null) {
            return decided;
        }
        if (reason == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "LEAVE_REASON_REQUIRED", "Chọn lý do rời trước hạn");
        }
        if (reason == LeaveReason.SCHOOL && !CurrentUser.hasRole(Role.DORM_MANAGER) && !CurrentUser.hasRole(Role.SUPER_ADMIN)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "LEAVE_REASON_FORBIDDEN",
                    "Chỉ quản lý KTX chọn được lý do từ phía nhà trường");
        }
        return reason;
    }

    private static CheckoutBasis basis(List<InspectionService.Item> items, CheckOutInput input, LeaveReason leaveReason) {
        return new CheckoutBasis(items, null, input.damageAmount(), input.damageReason(), input.note(), null,
                leaveReason);
    }

    /**
     * Spec slice 7 §8.2 and slices 8–11: what leaving on {@code leaveDate} settles. Reads only; {@code lock} locks the
     * invoices it will write ({@code FOR UPDATE}, after the booking the caller locked).
     */
    public SettlementPlan plan(Locked b, CheckoutBasis basis, LocalDate leaveDate, boolean lock) {
        Set<String> okBefore = inspections.baseline(b.id()).stream()
                .filter(i -> i.condition() == InspectionService.Condition.OK).map(InspectionService.Item::code)
                .collect(Collectors.toSet());
        List<InspectionService.Item> changed = basis.items().stream()
                .filter(i -> i.condition() != InspectionService.Condition.OK && okBefore.contains(i.code())).toList();
        BigDecimal defaultDamage = basis.ownDamage() != null ? basis.ownDamage() : changed.stream().map(InspectionService.Item::damagePrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal damage = basis.damageOverride() == null ? defaultDamage : basis.damageOverride();
        String reason = basis.damageReason() == null ? "" : basis.damageReason().trim();
        if (damage.compareTo(defaultDamage) != 0 && reason.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "DAMAGE_REASON_REQUIRED",
                    "Sửa tiền hư hỏng khác mức hệ thống tính thì phải ghi lý do");
        }
        long remaining = b.remaining(leaveDate);
        // Lát 23: no day left, no reason; a statement sent before lát 23 has none and settles as VOLUNTARY.
        LeaveReason leaveReason = remaining == 0 ? null : basis.leaveReason() == null ? LeaveReason.VOLUNTARY : basis.leaveReason();
        BigDecimal roomRefund = leaveReason == null ? BigDecimal.ZERO : MoneyPolicy.prorata(price(b), remaining,
                MoneyPolicy.total(b.startDate(), b.endDate()), settings.getInt(leaveReason.percentKey()));
        // What the student never paid of a room difference is not paid back (BA 5.2 A, slice 11).
        List<RoomDiffOffset> offsets = offsetRoomDiff(b.studentId(), b.termId(), roomRefund, "trả phòng trước hạn", lock);
        roomRefund = roomRefund.subtract(sum(offsets.stream().map(RoomDiffOffset::take)));
        boolean continuing = continuing(b);
        // A same-bed renewal never overstays (slice 14 spec 5.1), so leaving during the break costs nothing extra.
        long overstayDays = renewingSameBed(b) ? 0 : MoneyPolicy.overstayDays(MoneyPolicy.graceDay(b.endDate(),
                settings.getInt(SettingKey.OVERSTAY_GRACE_HOURS)), leaveDate);
        BigDecimal overstay = basis.overstayOverride() != null ? basis.overstayOverride()
                : MoneyPolicy.overstay(price(b), MoneyPolicy.total(b.startDate(), b.endDate()), overstayDays,
                settings.getDecimal(SettingKey.OVERSTAY_RATE));
        // Lát 23 (BR-TT-03): no deposit, so damage and overstay are invoiced in full and open invoices stay open.
        String note = Stream.of(reason.isEmpty() ? null : "Lý do sửa tiền hư hỏng: " + reason,
                        basis.note() == null || basis.note().isBlank() ? null : basis.note().trim())
                .filter(Objects::nonNull).collect(Collectors.joining(". "));
        Settlement s = new Settlement(b.id(), "CHECKED_OUT", BigDecimal.ZERO, defaultDamage, damage, BigDecimal.ZERO,
                roomRefund, BigDecimal.ZERO, damage, null, continuing, changed.stream().map(InspectionService.Item::code).toList(),
                overstayDays, overstay, overstay, null, leaveReason == null ? null : leaveReason.name());
        return new SettlementPlan(b, leaveDate, s, offsets, note);
    }

    /**
     * Writes a plan: offsets, the room refund, the DAMAGE and OVERSTAY invoices, the settlement row, and the booking's
     * {@code finalStatus}. Never the inspection record nor {@code check_out_date}.
     */
    public Settlement apply(SettlementPlan p, String finalStatus) {
        Locked b = p.booking();
        Settlement s = p.settlement();
        writeOffsets(p.offsets());
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(finalStatus, b.id()).update();
        refunds.create(b.studentId(), b.id(), "ROOM_FEE", s.roomRefundAmount(), "Hoàn tiền phòng khi trả phòng trước ngày kết thúc kỳ");
        Long invoiceId = null;
        if (s.damageInvoiceAmount().signum() > 0) {
            invoiceId = invoices.createCharge(b.studentId(), b.termId(), b.id(), "DAMAGE",
                    "Bồi thường hư hỏng tài sản khi trả phòng", s.damageInvoiceAmount(), clock.instant().plus(Duration.ofDays(14)));
        }
        Long overstayInvoiceId = null;
        if (s.overstayInvoice().signum() > 0) {
            overstayInvoiceId = invoices.createCharge(b.studentId(), b.termId(), b.id(), "OVERSTAY",
                    "Tiền ở quá hạn " + s.overstayDays() + " ngày sau khi kết thúc kỳ",
                    s.overstayInvoice(), clock.instant().plus(Duration.ofDays(14)));
        }
        recordSettlement(b.id(), s.depositAmount(), s.damageAmount(),
                s.unpaidUtilityAmount(), s.roomRefundAmount(), s.refundAmount(), invoiceId, p.note(), s.leaveReason());
        return new Settlement(s.bookingId(), finalStatus, s.depositAmount(), s.defaultDamage(), s.damageAmount(),
                s.unpaidUtilityAmount(), s.roomRefundAmount(), s.refundAmount(), s.damageInvoiceAmount(), invoiceId,
                s.continuing(), s.changedItems(), s.overstayDays(), s.overstayAmount(), s.overstayInvoiceAmount(),
                overstayInvoiceId, s.leaveReason());
    }

    private static BigDecimal sum(Stream<BigDecimal> values) {
        return values.reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * A booking that ends before the student ever moved in: forced leave (CANCELLED) or no-show (NO_SHOW). Room fee
     * back for the days it was paid for, from the move-in day, at {@code percent}.
     */
    /** {@code received}: pay back exactly this instead of the price less open differences; the open ones are still closed. */
    Settlement leaveUnused(Locked b, String newStatus, int percent, BigDecimal received, LeaveReason leaveReason, String reason,
                           boolean write) {
        BigDecimal roomRefund = MoneyPolicy.prorata(price(b), b.remaining(b.moveInOn()), MoneyPolicy.total(b.startDate(), b.endDate()), percent);
        List<RoomDiffOffset> offsets = offsetRoomDiff(b.studentId(), b.termId(), roomRefund, reason.toLowerCase(Locale.ROOT), write);
        roomRefund = received != null ? received : roomRefund.subtract(sum(offsets.stream().map(RoomDiffOffset::take)));
        boolean otherBooking = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings WHERE student_id = ? AND id <> ? AND status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                        ))""")
                .params(b.studentId(), b.id()).query(Boolean.class).single();
        if (write) {
            writeOffsets(offsets);
            jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(newStatus, b.id()).update();
            refunds.create(b.studentId(), b.id(), "ROOM_FEE", roomRefund, reason + ": hoàn tiền phòng");
            recordSettlement(b.id(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    roomRefund, BigDecimal.ZERO, null, reason, leaveReason == null ? null : leaveReason.name());
        }
        return new Settlement(b.id(), newStatus, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                roomRefund, BigDecimal.ZERO, BigDecimal.ZERO, null, otherBooking, List.of(), 0L, BigDecimal.ZERO, BigDecimal.ZERO, null,
                leaveReason == null ? null : leaveReason.name());
    }

    /**
     * Spec §6, from the daily job for {@code day} (inside its day's transaction): skipped when the booking moved on or its
     * last day changed meanwhile.
     */
    @Transactional
    public void noShow(long bookingId, LocalDate day) {
        Locked b = lock(bookingId);
        boolean lost = jdbc.sql("SELECT EXISTS (SELECT 1 FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id "
                        + JOIN_APPLICATION + " WHERE bk.id = :id AND bk.status = 'ASSIGNED' AND " + LOST_SQL + ")")
                .param("id", bookingId).param("day", day).query(Boolean.class).single();
        if (lost) {
            leaveUnused(b, "NO_SHOW", settings.getInt(SettingKey.REFUND_PERCENT_NO_SHOW), null, null, "Không đến nhận phòng", true);
        }
    }

    /** Spec §8.3: RESERVED/DROPPED students who still hold a bed, and students past the day they had to leave by. */
    @Transactional(readOnly = true)
    public List<BookingView> forcedCheckouts() {
        return jdbc.sql(BOOKING_SELECT + " WHERE (s.academic_status IN ('RESERVED', 'DROPPED')"
                        + " AND bk.status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY')"
                        + " OR d.leave_by < ? AND bk.status IN ('CHECKED_IN', 'OVERSTAY')) ORDER BY s.student_code, t.start_date")
                .param(today())
                .query(BookingView.class).list();
    }

    // "Còn ở tiếp" (plan ruling 10): a live booking or an active application in a later term.
    private boolean continuing(Locked b) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings x JOIN academic_terms t ON t.id = x.term_id
                                       WHERE x.student_id = :s AND x.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                       ) AND t.start_date > :start)
                            OR EXISTS (SELECT 1 FROM room_applications a JOIN academic_terms t ON t.id = a.term_id
                                       WHERE a.student_id = :s AND t.start_date > :start AND a.status IN
                                           ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION'))""")
                .param("s", b.studentId()).param("start", b.startDate()).query(Boolean.class).single();
    }

    /** The same condition OverstayJob skips on: a next-term booking waiting to roll over on this bed. */
    private boolean renewingSameBed(Locked b) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings nb WHERE nb.previous_booking_id = ? AND nb.status = 'ASSIGNED'
                                       AND nb.bed_space_id = ?)""")
                .params(b.id(), b.bedSpaceId()).query(Boolean.class).single();
    }

    /** Price of the booking's room type in its term (plan ruling 2); 0 when the term has none. */
    BigDecimal price(Locked b) {
        return jdbc.sql("""
                        SELECT p.price FROM term_room_prices p JOIN rooms r ON r.room_type_id = p.room_type_id
                        JOIN bed_spaces bs ON bs.room_id = r.id WHERE bs.id = ? AND p.term_id = ?""")
                .params(b.bedSpaceId(), b.termId()).query(BigDecimal.class).optional().orElse(BigDecimal.ZERO);
    }

    private record OpenDiff(long id, BigDecimal amount, BigDecimal paidAmount) {}

    /**
     * BA 5.2 A (slice 11): money owed back to the student first cancels what they still owe on their open ROOM_DIFF
     * invoices of the term, oldest first; only the rest is paid back in cash. Each invoice loses at most its unpaid
     * part (amount and line both), with a note why: nothing left owed makes it PAID, nothing at all CANCELLED.
     * Reads only ({@link #writeOffsets} writes); {@code lock} locks the invoices.
     */
    private List<RoomDiffOffset> offsetRoomDiff(long studentId, long termId, BigDecimal owedBack, String why, boolean lock) {
        if (owedBack.signum() <= 0) {
            return List.of();
        }
        List<OpenDiff> open = jdbc.sql("""
                        SELECT id, amount, paid_amount FROM invoices WHERE student_id = ? AND term_id = ? AND kind = 'ROOM_DIFF'
                          AND status IN ('UNPAID', 'PARTIALLY_PAID') ORDER BY id""" + (lock ? " FOR UPDATE" : ""))
                .params(studentId, termId).query(OpenDiff.class).list();
        List<RoomDiffOffset> out = new ArrayList<>();
        BigDecimal used = BigDecimal.ZERO;
        for (OpenDiff inv : open) {
            BigDecimal take = inv.amount().subtract(inv.paidAmount()).min(owedBack.subtract(used));
            if (take.signum() <= 0) {
                continue;
            }
            used = used.add(take);
            BigDecimal amount = inv.amount().subtract(take);
            String status = amount.signum() == 0 ? "CANCELLED" : amount.compareTo(inv.paidAmount()) <= 0 ? "PAID"
                    : inv.paidAmount().signum() > 0 ? "PARTIALLY_PAID" : "UNPAID";
            String note = "Giảm " + vnd(take)
                    + " ₫ do bù trừ khi " + why;
            out.add(new RoomDiffOffset(inv.id(), take, amount, status, note));
        }
        return out;
    }

    private void writeOffsets(List<RoomDiffOffset> offsets) {
        for (RoomDiffOffset o : offsets) {
            jdbc.sql("""
                            UPDATE invoices SET amount = ?, status = ?, paid_at = CASE WHEN ? THEN CAST(? AS timestamptz) END,
                                note = CASE WHEN coalesce(note, '') = '' THEN ? ELSE note || '. ' || ? END WHERE id = ?""")
                    .params(o.newAmount(), o.status(), o.status().equals("PAID"), Timestamp.from(clock.instant()), o.note(),
                            o.note(), o.invoiceId())
                    .update();
            jdbc.sql("UPDATE invoice_lines SET amount = amount - ? WHERE invoice_id = ?").params(o.take(), o.invoiceId()).update();
        }
    }

    private void recordSettlement(long bookingId, BigDecimal depositAmount, BigDecimal damage, BigDecimal utility,
                                  BigDecimal roomRefund, BigDecimal refund, Long invoiceId, String note,
                                  String leaveReason) {
        jdbc.sql("""
                        INSERT INTO checkout_settlements (booking_id, deposit_amount, damage_amount,
                            unpaid_utility_amount, room_refund_amount, refund_amount, damage_invoice_id, note, created_at, leave_reason)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(bookingId, depositAmount, damage, utility, roomRefund, refund,
                        invoiceId, note == null || note.isBlank() ? null : note, Timestamp.from(clock.instant()), leaveReason)
                .update();
    }

    // ---------------------------------------------------------------- transfer (§8.1, §7.2)

    public record TransferInput(@NotNull Long bedSpaceId, @NotBlank @Size(max = 500) String reason,
                                @Valid InspectionService.RecordInput inspection) {}

    /** {@code diff}: positive = ROOM_DIFF invoice, negative = ROOM_DIFF refund, 0 = nothing (or mode NONE). */
    public record TransferResult(BookingView booking, BigDecimal diff, Long roomDiffInvoiceId) {}

    public record TransferTarget(long bedSpaceId, String label, long roomTypeId, String roomTypeName, BigDecimal price,
                                 int occupants, BigDecimal diff) {}

    private record Bed(long id, long roomTypeId, String gender, boolean usable, boolean taken) {}

    @Transactional
    public TransferResult transfer(long bookingId, TransferInput input) {
        Locked current = find(bookingId);
        Gender gender = Gender.valueOf(jdbc.sql("SELECT gender FROM students WHERE id = ?").param(current.studentId())
                .query(String.class).single());
        long sourceType = roomTypeOfBed(current.bedSpaceId());
        long targetType = jdbc.sql("SELECT r.room_type_id FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id WHERE bs.id = ?")
                .param(input.bedSpaceId()).query(Long.class).optional().orElseThrow(BusinessException::notFound);
        // Slice-3 quota locks of both clusters, ascending (same key order as QuotaService), before any row lock.
        LongStream.of(sourceType, targetType).distinct().sorted()
                .forEach(t -> quota.lock(current.termId(), t, gender));
        Locked b = lock(bookingId);
        requireStatus(b, "ASSIGNED", "CHECKED_IN");
        requireNoTermination(b.studentId());
        if (!b.termStatus().equals("OPEN") && !b.termStatus().equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN",
                    "Chỉ đổi phòng được trong kỳ đang mở hoặc đang diễn ra");
        }
        Bed bed = bed(input.bedSpaceId(), b.termId());
        if (!bed.gender().equals(gender.name())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "WRONG_GENDER", "Giường đích thuộc phòng khác giới tính");
        }
        if (!bed.usable()) {
            throw new BusinessException(HttpStatus.CONFLICT, "BED_UNAVAILABLE", "Giường đích đang bảo trì hoặc không sử dụng");
        }
        if (bed.taken()) {
            throw bedTaken();
        }
        if (sourceType != targetType && quota.remaining(b.termId(), targetType, gender) <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "QUOTA_FULL",
                    "Loại phòng đích đã hết suất (các giường trống đã dành cho sinh viên đã đóng tiền)");
        }
        LocalDate today = today();
        boolean checkedIn = b.status().equals("CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED', check_out_date = ? WHERE id = ?").params(today, bookingId).update();
        long newId;
        try {
            newId = jdbc.sql("""
                            INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status, check_in_date,
                                previous_booking_id, note, hold_until, checkin_report_due_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, (SELECT o.hold_until FROM bookings o WHERE o.id = ?),
                                -- a self check-in record still due follows the student (slice 13 spec 5.3)
                                (SELECT o.checkin_report_due_at FROM bookings o WHERE o.id = ? AND NOT EXISTS
                                    (SELECT 1 FROM inspection_records r WHERE r.booking_id = o.id AND r.kind = 'CHECK_IN')))
                            RETURNING id""")
                    .params(b.applicationId(), b.studentId(), bed.id(), b.termId(), b.status(), checkedIn ? today : null,
                            bookingId, input.reason().trim(), bookingId, bookingId)
                    .query(Long.class).single();
        } catch (DuplicateKeyException e) {
            throw bedTaken();
        }
        if (checkedIn && input.inspection() != null) {
            inspections.insert(newId, "CHECK_IN", inspections.items(bed.id(), input.inspection()), input.inspection());
        }
        if (checkedIn) {
            // Slice 13 spec 6.5: someone left the old room, so its door code must change.
            tasks.openDoorCode(roomOf(b.bedSpaceId()), bookingId);
        }
        BigDecimal oldPrice = termPrice(b.termId(), sourceType);
        BigDecimal newPrice = termPrice(b.termId(), bed.roomTypeId());
        BigDecimal diff = diff(b, oldPrice, newPrice, today);
        Long invoiceId = null;
        if (diff.signum() > 0) {
            invoiceId = invoices.createCharge(b.studentId(), b.termId(), newId, "ROOM_DIFF",
                    "Chênh lệch giá khi đổi sang phòng đắt hơn: (%s đ − %s đ) × %d/%d đêm còn lại của kỳ, làm tròn xuống nghìn đồng"
                            .formatted(vnd(newPrice), vnd(oldPrice), b.remaining(today), MoneyPolicy.total(b.startDate(), b.endDate())),
                    diff, clock.instant().plus(Duration.ofDays(7)));
        } else {
            BigDecimal owed = diff.negate();
            List<RoomDiffOffset> offsets = offsetRoomDiff(b.studentId(), b.termId(), owed, "đổi sang phòng rẻ hơn", true);
            writeOffsets(offsets);
            owed = owed.subtract(sum(offsets.stream().map(RoomDiffOffset::take)));
            refunds.create(b.studentId(), newId, "ROOM_DIFF", owed, "Chênh lệch giá khi đổi sang phòng rẻ hơn");
        }
        audit.record("ROOM_TRANSFER", AuditTarget.booking(bookingId), Map.of("bedSpaceId", b.bedSpaceId(), "status", b.status()),
                Map.of("bookingId", newId, "bedSpaceId", bed.id(), "diff", diff), input.reason().trim());
        return new TransferResult(get(newId), diff, invoiceId);
    }

    /** Free beds of the student's gender in the booking's term (slice-6 definition), with the price difference. */
    @Transactional(readOnly = true)
    public List<TransferTarget> transferTargets(long bookingId) {
        Locked b = find(bookingId);
        BigDecimal oldPrice = termPrice(b.termId(), roomTypeOfBed(b.bedSpaceId()));
        LocalDate today = today();
        return jdbc.sql("""
                        SELECT bs.id, bu.code || '-' || r.room_number || ' / ' || bs.label AS label, r.room_type_id,
                               rt.name AS room_type_name, coalesce(p.price, 0) AS price, p.price AS priced,
                               (SELECT count(*) FROM bookings x JOIN bed_spaces y ON y.id = x.bed_space_id
                                WHERE y.room_id = r.id AND x.term_id = :term AND x.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                )) AS occupants
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        JOIN room_types rt ON rt.id = r.room_type_id
                        LEFT JOIN term_room_prices p ON p.term_id = :term AND p.room_type_id = r.room_type_id
                        WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND bu.active
                          AND r.gender = (SELECT gender FROM students WHERE id = :student) AND NOT %s
                        ORDER BY bu.code, r.floor, length(r.room_number), r.room_number, bs.label, bs.id""".formatted(AllocationService.BED_TAKEN))
                .param("term", b.termId()).param("student", b.studentId()).param("now", Timestamp.from(clock.instant()))
                .param("self", -1L)
                .query((rs, i) -> new TransferTarget(rs.getLong("id"), rs.getString("label"), rs.getLong("room_type_id"),
                        rs.getString("room_type_name"), rs.getBigDecimal("price"), rs.getInt("occupants"),
                        diff(b, oldPrice, rs.getBigDecimal("priced"), today)))
                .list();
    }

    public record SwapResult(BookingView first, BookingView second) {}

    /**
     * Two students trade beds (spec 2026-12-22 doi-phong §5.2). Equal prices only, so no money moves; nor does any
     * cluster's head count, so no quota lock. Both leave before either arrives: ux_bookings_bed_term counts holders.
     */
    @Transactional
    public SwapResult swap(long bookingA, long bookingB, String reason) {
        LongStream.of(bookingA, bookingB).sorted().forEach(this::lock);
        Locked a = find(bookingA);
        Locked b = find(bookingB);
        requireStatus(a, "CHECKED_IN");
        requireStatus(b, "CHECKED_IN");
        requireNoTermination(a.studentId());
        requireNoTermination(b.studentId());
        if (a.termId() != b.termId() || roomOf(a.bedSpaceId()) == roomOf(b.bedSpaceId())
                || !bed(a.bedSpaceId(), a.termId()).gender().equals(bed(b.bedSpaceId(), b.termId()).gender())
                || !samePrice(a.termId(), roomTypeOfBed(a.bedSpaceId()), roomTypeOfBed(b.bedSpaceId()))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SWAP_NOT_ALLOWED",
                    "Chỉ hoán đổi được giữa hai phòng khác nhau, cùng giới tính và cùng giá trong một kỳ");
        }
        if (!a.termStatus().equals("OPEN") && !a.termStatus().equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN",
                    "Chỉ đổi phòng được trong kỳ đang mở hoặc đang diễn ra");
        }
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED', check_out_date = ? WHERE id IN (?, ?)")
                .params(today(), bookingA, bookingB).update();
        return new SwapResult(takeBed(a, b.bedSpaceId(), reason), takeBed(b, a.bedSpaceId(), reason));
    }

    private BookingView takeBed(Locked old, long bedId, String reason) {
        long id = jdbc.sql("""
                        INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status, check_in_date,
                            previous_booking_id, note)
                        VALUES (?, ?, ?, ?, 'CHECKED_IN', ?, ?, ?) RETURNING id""")
                .params(old.applicationId(), old.studentId(), bedId, old.termId(), today(), old.id(), reason)
                .query(Long.class).single();
        requireCheckInReport(id);
        tasks.openDoorCode(roomOf(old.bedSpaceId()), old.id());
        audit.record("ROOM_SWAP", AuditTarget.booking(old.id()), Map.of("bedSpaceId", old.bedSpaceId()),
                Map.of("bookingId", id, "bedSpaceId", bedId), reason);
        return get(id);
    }

    /** A new bed without a check-in record has no baseline for damage: its student reports it within CHECKIN_REPORT_HOURS. */
    @Transactional
    public void requireCheckInReport(long bookingId) {
        jdbc.sql("""
                        UPDATE bookings SET checkin_report_due_at = ? WHERE id = ? AND NOT EXISTS
                            (SELECT 1 FROM inspection_records r WHERE r.booking_id = bookings.id AND r.kind = 'CHECK_IN')""")
                .params(Timestamp.from(clock.instant().plus(Duration.ofHours(settings.getInt(SettingKey.CHECKIN_REPORT_HOURS)))),
                        bookingId).update();
    }

    /** One room type, or two whose prices this term are both set and equal. */
    @Transactional(readOnly = true)
    public boolean samePrice(long termId, long typeA, long typeB) {
        if (typeA == typeB) {
            return true;
        }
        BigDecimal a = termPrice(termId, typeA);
        BigDecimal b = termPrice(termId, typeB);
        return a != null && b != null && a.compareTo(b) == 0;
    }

    /** {@code price} is null when the type has none this term. */
    public record TypeDiff(long roomTypeId, String name, BigDecimal price, BigDecimal diff) {}

    /** Room types with a room of the student's gender, and what moving there today would cost (as {@link #transfer}). */
    @Transactional(readOnly = true)
    public List<TypeDiff> typeDiffs(long bookingId) {
        Locked b = find(bookingId);
        BigDecimal oldPrice = termPrice(b.termId(), roomTypeOfBed(b.bedSpaceId()));
        return jdbc.sql("""
                        SELECT rt.id, rt.name, p.price FROM room_types rt
                        LEFT JOIN term_room_prices p ON p.room_type_id = rt.id AND p.term_id = ?
                        WHERE rt.active AND EXISTS (SELECT 1 FROM rooms r WHERE r.room_type_id = rt.id AND r.status = 'ACTIVE'
                            AND r.gender = (SELECT gender FROM students WHERE id = ?))
                        ORDER BY rt.name, rt.id""")
                .params(b.termId(), b.studentId())
                .query((rs, i) -> new TypeDiff(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("price"),
                        diff(b, oldPrice, rs.getBigDecimal("price"), today())))
                .list();
    }

    // A side with no price this term moves no money (review I3): never a refund or charge of the whole fee.
    private BigDecimal diff(Locked b, BigDecimal oldPrice, BigDecimal newPrice, LocalDate day) {
        if (oldPrice == null || newPrice == null || !settings.getString(SettingKey.ROOM_DIFF_MODE).equals("PRORATA")) {
            return BigDecimal.ZERO;
        }
        return MoneyPolicy.roomDiff(oldPrice, newPrice, b.remaining(day),
                MoneyPolicy.total(b.startDate(), b.endDate()));
    }

    private Bed bed(long bedId, long termId) {
        return jdbc.sql("""
                        SELECT bs.id, r.room_type_id, r.gender, bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND bu.active AS usable,
                               %s AS taken
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE bs.id = :bed""".formatted(AllocationService.BED_TAKEN))
                .param("bed", bedId).param("term", termId).param("now", Timestamp.from(clock.instant())).param("self", -1L)
                .query(Bed.class).optional().orElseThrow(BusinessException::notFound);
    }

    private long roomTypeOfBed(long bedId) {
        return jdbc.sql("SELECT r.room_type_id FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id WHERE bs.id = ?")
                .param(bedId).query(Long.class).single();
    }

    private long roomOf(long bedId) {
        return jdbc.sql("SELECT room_id FROM bed_spaces WHERE id = ?").param(bedId).query(Long.class).single();
    }

    private BigDecimal termPrice(long termId, long roomTypeId) {
        return jdbc.sql("SELECT price FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(termId, roomTypeId)
                .query(BigDecimal.class).optional().orElse(null);
    }

    private static String vnd(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount);
    }

    private static BusinessException bedTaken() {
        return new BusinessException(HttpStatus.CONFLICT, "BED_TAKEN", "Giường đích đã có người trong kỳ này");
    }

    // ---------------------------------------------------------------- helpers

    public Locked lock(long bookingId) {
        // NO KEY UPDATE: excludes every other locker, yet lets rows referencing the booking (a roommate's damage share)
        // be inserted meanwhile, so two leavers of one room cannot deadlock on each other's FK checks (slice 14).
        return locked(bookingId, " FOR NO KEY UPDATE OF bk");
    }

    public Locked find(long bookingId) {
        return locked(bookingId, "");
    }

    private Locked locked(long bookingId, String lock) {
        return jdbc.sql("""
                        SELECT bk.id, bk.student_id, bk.term_id, bk.status, bk.bed_space_id, bk.application_id,
                               t.start_date, t.end_date, t.status AS term_status, %s AS move_in_on
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id %s WHERE bk.id = ?"""
                        .formatted(MOVE_IN_SQL, JOIN_APPLICATION) + lock)
                .param(bookingId).query(Locked.class).optional().orElseThrow(BusinessException::notFound);
    }

    public static void requireStatus(Locked b, String... allowed) {
        if (!List.of(allowed).contains(b.status())) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Không thực hiện được với booking đang ở trạng thái " + b.status());
        }
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }
}
