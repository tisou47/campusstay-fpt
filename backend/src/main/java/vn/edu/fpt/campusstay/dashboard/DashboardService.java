package vn.edu.fpt.campusstay.dashboard;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditCheckService;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.CsvCells;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.operations.LateCheckInService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.registration.ApplicationStatus;
import vn.edu.fpt.campusstay.registration.QuotaService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;
import vn.edu.fpt.campusstay.selfservice.StaffTaskService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Dashboard numbers (spec slice 9 §3), computed on each call from the live tables (§10.1), in business time. The
 * counts that a screen of slices 6–8 also shows come from that screen's own service, so the two never disagree.
 */
@Service
public class DashboardService {

    public record TermRef(long id, String name, String status) {}

    /** {@code rate}: (checked in + assigned) / usable beds, in percent with one decimal; 0 without usable beds. */
    public record Bucket(String key, String label, String gender, long usableBeds, long checkedIn, long assigned, long vacant,
                         long maintenanceBeds, long staffOnlyBeds, double rate) {}

    public record Occupancy(TermRef term, Bucket total, List<Bucket> buildings, List<Bucket> roomTypes) {}

    public record Applications(TermRef term, Map<String, Long> byStatus, List<QuotaService.QuotaRow> quota) {}

    public record TodoItem(String key, String label, long count, String link) {}

    private record BedRow(String buildingCode, String buildingName, String roomTypeCode, String roomTypeName, String gender,
                          long usable, long checkedIn, long assigned, long maintenance, long staffOnly) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final QuotaService quota;
    private final StayService stays;
    private final LateCheckInService late;
    private final SettingsService settings;
    private final StaffTaskService tasks;
    private final AuditCheckService auditChecks;
    private final vn.edu.fpt.campusstay.utility.UtilityRunService utilityRuns;

    public DashboardService(JdbcClient jdbc, Clock clock, QuotaService quota, StayService stays, LateCheckInService late, SettingsService settings,
                            StaffTaskService tasks, AuditCheckService auditChecks,
                            vn.edu.fpt.campusstay.utility.UtilityRunService utilityRuns) {
        this.utilityRuns = utilityRuns;
        this.auditChecks = auditChecks;
        this.tasks = tasks;
        this.jdbc = jdbc;
        this.clock = clock;
        this.quota = quota;
        this.stays = stays;
        this.late = late;
        this.settings = settings;
    }

    /** The given term (404 when unknown), else the ACTIVE one, else the OPEN term starting soonest (plan ruling 10). */
    Optional<TermRef> term(Long termId) {
        if (termId != null) {
            return Optional.of(jdbc.sql("SELECT id, name, status FROM academic_terms WHERE id = ?").param(termId)
                    .query(TermRef.class).optional().orElseThrow(BusinessException::notFound));
        }
        return jdbc.sql("""
                        SELECT id, name, status FROM academic_terms WHERE status IN ('ACTIVE', 'OPEN')
                        ORDER BY status = 'ACTIVE' DESC, CASE WHEN status = 'ACTIVE' THEN start_date END DESC, start_date
                        LIMIT 1""")
                .query(TermRef.class).optional();
    }

    // ---------------------------------------------------------------- §3.1 occupancy

    @Transactional(readOnly = true)
    public Occupancy occupancy(Long termId) {
        Optional<TermRef> term = term(termId);
        // Usable = QuotaService's beds (ACTIVE bed, ACTIVE room, active building) of an active room type (plan ruling 5).
        List<BedRow> rows = jdbc.sql("""
                        SELECT bu.code AS building_code, bu.name AS building_name, rt.code AS room_type_code,
                               rt.name AS room_type_name, r.gender,
                               count(*) FILTER (WHERE bs.status = 'ACTIVE') AS usable,
                               count(*) FILTER (WHERE bs.status = 'ACTIVE' AND bk.status IN (""" + BookingStatuses.STAYING_SQL + """
                               )) AS checked_in,
                               count(*) FILTER (WHERE bs.status = 'ACTIVE' AND bk.status = 'ASSIGNED') AS assigned,
                               count(*) FILTER (WHERE bs.status = 'MAINTENANCE') AS maintenance,
                               count(*) FILTER (WHERE bs.status = 'STAFF_ONLY') AS staff_only
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        JOIN room_types rt ON rt.id = r.room_type_id
                        LEFT JOIN bookings bk ON bk.bed_space_id = bs.id AND bk.term_id = :term
                             AND bk.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                             )
                        WHERE r.status = 'ACTIVE' AND bu.active AND rt.active
                        GROUP BY bu.code, bu.name, rt.code, rt.name, r.gender
                        ORDER BY bu.code, rt.code, r.gender DESC""")
                .param("term", term.map(TermRef::id).orElse(-1L)).query(BedRow.class).list();
        return new Occupancy(term.orElse(null), sum("TOTAL", "Toàn KTX", null, rows),
                group(rows, r -> r.buildingCode(), r -> r.buildingName(), r -> null),
                group(rows, r -> r.roomTypeCode() + "|" + r.gender(), r -> r.roomTypeName(), BedRow::gender));
    }

    private static List<Bucket> group(List<BedRow> rows, Function<BedRow, String> key, Function<BedRow, String> label,
                                      Function<BedRow, String> gender) {
        Map<String, List<BedRow>> groups = new LinkedHashMap<>();
        rows.forEach(r -> groups.computeIfAbsent(key.apply(r), k -> new ArrayList<>()).add(r));
        return groups.entrySet().stream().map(e -> sum(e.getKey(), label.apply(e.getValue().getFirst()),
                gender.apply(e.getValue().getFirst()), e.getValue())).toList();
    }

    private static Bucket sum(String key, String label, String gender, List<BedRow> rows) {
        long usable = rows.stream().mapToLong(BedRow::usable).sum();
        long in = rows.stream().mapToLong(BedRow::checkedIn).sum();
        long assigned = rows.stream().mapToLong(BedRow::assigned).sum();
        double rate = usable == 0 ? 0 : BigDecimal.valueOf(100.0 * (in + assigned) / usable)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();
        return new Bucket(key, label, gender, usable, in, assigned, usable - in - assigned,
                rows.stream().mapToLong(BedRow::maintenance).sum(), rows.stream().mapToLong(BedRow::staffOnly).sum(), rate);
    }

    // ---------------------------------------------------------------- §3.2 applications

    @Transactional(readOnly = true)
    public Applications applications(Long termId) {
        Optional<TermRef> term = term(termId);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (ApplicationStatus s : ApplicationStatus.values()) {
            byStatus.put(s.name(), 0L);
        }
        if (term.isEmpty()) {
            return new Applications(null, byStatus, List.of());
        }
        jdbc.sql("SELECT status, count(*) AS n FROM room_applications WHERE term_id = ? GROUP BY status")
                .param(term.get().id()).query((rs, i) -> byStatus.put(rs.getString("status"), rs.getLong("n"))).list();
        return new Applications(term.get(), byStatus, quota.rows(term.get().id()));
    }

    // ---------------------------------------------------------------- §3.6 to-do

    @Transactional(readOnly = true)
    public List<TodoItem> todo() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
        Timestamp now = Timestamp.from(clock.instant());
        List<StayService.UpcomingNoShow> upcoming = stays.upcomingNoShows();
        int early = settings.getInt(SettingKey.CHECKIN_EARLY_DAYS);
        // Bookings that can be checked in today (plan ruling 7): their window opened and the no-show day is not past.
        List<StayService.UpcomingNoShow> arriving = upcoming.stream()
                .filter(u -> !today.isBefore(u.booking().moveInOn().minusDays(early)) && !today.isAfter(u.deadline())).toList();
        List<String> unissued = utilityRuns.unissuedTerms(today);
        record Waiting(long termId, long n) {}
        List<Waiting> waiting = jdbc.sql("""
                        SELECT a.term_id, count(*) AS n FROM room_applications a JOIN academic_terms t ON t.id = a.term_id
                        WHERE a.status = 'PAID_WAITING_ALLOCATION' AND t.renewal_close_at < ? GROUP BY a.term_id ORDER BY a.term_id""")
                .param(now).query(Waiting.class).list();
        long overdue = jdbc.sql("SELECT count(*) FROM invoices i WHERE " + DEBT_INVOICE + " AND i.due_at < ?")
                .param(now).query(Long.class).single();
        long overstaying = jdbc.sql("SELECT count(*) FROM bookings WHERE status = 'OVERSTAY'").query(Long.class).single();
        // Slice 14 spec 5.2: next-term beds whose student cannot move in yet.
        long bedsHeld = jdbc.sql("""
                        SELECT count(*) FROM bookings nb WHERE nb.status = 'ASSIGNED'
                          AND EXISTS (SELECT 1 FROM bookings ob WHERE ob.bed_space_id = nb.bed_space_id AND ob.status = 'OVERSTAY')""")
                .query(Long.class).single();
        List<TodoItem> items = new ArrayList<>();
        // Slice 15 spec 6.3: only for the roles that can open the audit log.
        if ((CurrentUser.hasRole(Role.DORM_MANAGER) || CurrentUser.hasRole(Role.SUPER_ADMIN))
                && auditChecks.latest().filter(c -> !c.passed()).isPresent()) {
            items.add(new TodoItem("AUDIT_BROKEN", "Nhật ký kiểm toán bị sửa", 1, "/audit-log"));
        }
        if (CurrentUser.hasRole(Role.DORM_MANAGER)) {
            items.add(new TodoItem("LATE_CHECKIN", "Đơn xin nhận phòng muộn chờ duyệt", late.pendingCount(), "/front-desk?tab=late"));
            items.add(new TodoItem("ERASURE_REQUEST", "Yêu cầu xóa dữ liệu chờ duyệt",
                    jdbc.sql("SELECT count(*) FROM erasure_requests WHERE status = 'PENDING'").query(Long.class).single(),
                    "/students/erasure-requests"));
        }
        if (CurrentUser.hasRole(Role.ACCOUNTANT) || CurrentUser.hasRole(Role.DORM_MANAGER)) {
            items.add(new TodoItem("PAYMENT_REPORT", "Sinh viên báo đã chuyển khoản, chờ kiểm tra",
                    jdbc.sql("SELECT count(*) FROM payment_reports WHERE status = 'WAITING'").query(Long.class).single(),
                    "/payments?tab=reports"));
            items.add(new TodoItem("RECONCILIATION", "Chỗ lệch đối soát ngân hàng chưa xử lý",
                    jdbc.sql("SELECT count(*) FROM bank_reconciliation_items WHERE status = 'OPEN'").query(Long.class).single(),
                    "/payments?tab=reconciliation"));
        }
        // nhan-vien-theo-khu 5.5: whoever may hold a ticket.
        if (CurrentUser.hasRole(Role.DORM_STAFF) || CurrentUser.hasRole(Role.DORM_MANAGER) || CurrentUser.hasRole(Role.SUPER_ADMIN)) {
            items.add(new TodoItem("MY_TICKETS", "Phiếu sửa chữa giao cho bạn", jdbc.sql("""
                            SELECT count(*) FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')""")
                    .param(CurrentUser.id()).query(Long.class).single(), "/maintenance?mine=true"));
        }
        items.addAll(List.of(
                new TodoItem("UPCOMING_NO_SHOW", "Sắp no-show (chưa nhận phòng)", upcoming.size(), "/front-desk?tab=no-show"),
                new TodoItem("FORCED_CHECKOUT", "Cần check-out bắt buộc", stays.forcedCheckouts().size(), "/front-desk?tab=forced"),
                new TodoItem("CHECK_IN_TODAY", "Chờ nhận phòng hôm nay", arriving.size(), arriving.isEmpty() ? "/front-desk"
                        : "/terms/" + arriving.getFirst().booking().termId() + "?tab=occupancy"),
                new TodoItem("UTILITY_UNISSUED", "Điện nước kỳ " + (unissued.isEmpty() ? "học" : String.join(", ", unissued))
                        + " chưa phát hành", unissued.size(),
                        "/utility-periods"),
                new TodoItem("WAITING_ALLOCATION", "Đơn đã trả tiền chờ xếp phòng (đợt gia hạn đã đóng)",
                        waiting.stream().mapToLong(Waiting::n).sum(),
                        waiting.isEmpty() ? "/terms" : "/terms/" + waiting.getFirst().termId() + "?tab=allocation"),
                new TodoItem("OVERSTAY", "Quá hạn trả phòng", overstaying, "/tasks?type=OVERSTAY_CONTACT"),
                new TodoItem("OVERSTAY_BED", "Giường kỳ sau còn người quá hạn", bedsHeld, "/tasks?type=OVERSTAY_CONTACT"),
                new TodoItem("OVERDUE_INVOICES", "Hóa đơn quá hạn", overdue, "/debts?overdue=true"),
                new TodoItem("STAFF_TASKS_OVERDUE", "Việc quá hạn", tasks.overdueCount(), "/tasks?overdue=true")));
        return items;
    }

    // ---------------------------------------------------------------- §3.3 revenue (BA 7.1: cash received)

    public record MonthAmount(String month, BigDecimal amount) {}

    public record Revenue(TermRef term, BigDecimal total, Map<String, BigDecimal> byKind,
                          List<MonthAmount> months, BigDecimal pendingRefund) {}

    static final List<String> REVENUE_KINDS = List.of("ROOM_FEE", "UTILITY", "DAMAGE", "ROOM_DIFF", "OVERSTAY");
    static final List<String> INVOICE_KINDS = List.of("REGISTRATION", "UTILITY", "DAMAGE", "ROOM_DIFF", "OVERSTAY");

    /**
     * Invoice {@code i} is a debt: money still owed on an open invoice. BA ruling: a registration invoice is owed only
     * once its application is committed (PAID_WAITING_ALLOCATION / ALLOCATED); during the hold (PENDING_PAYMENT, paid
     * short or not at all) or after it lapsed (EXPIRED, LATE_PAYMENT_HOLD, CANCELLED) not paying only loses the hold.
     */
    public static final String DEBT_INVOICE = """
            i.status IN ('UNPAID', 'PARTIALLY_PAID') AND i.amount > i.paid_amount
            AND (i.kind <> 'REGISTRATION' OR EXISTS (SELECT 1 FROM room_applications a WHERE a.id = i.application_id
                                                     AND a.status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')))""";

    private record CashEvent(String kind, long termId, java.time.Instant at, BigDecimal amount) {}

    /**
     * Matched cash by the day it arrived, less whatever of it was decided to go back (refund_due, sent or not: BA 5.4 A,
     * slice 11), less the deposit taken through a registration invoice (held for the student, not revenue), less
     * room-fee / room-difference refunds from the day they were decided. A deposit refund (old or V20) is not taken off:
     * the deposit never counted (BA 14/12/2026). {@code pendingRefund}: the whole "Cần hoàn" queue, money held for
     * students until the accountant sends it.
     */
    @Transactional(readOnly = true)
    public Revenue revenue(Long termId, int months) {
        if (months < 1 || months > 24) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_MONTHS",
                    "Số tháng phải từ 1 đến 24");
        }
        Optional<TermRef> term = term(termId);
        YearMonth current = YearMonth.from(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE));
        YearMonth first = current.minusMonths(months - 1);
        List<CashEvent> events = jdbc.sql("""
                        SELECT kind, term_id, at, amount FROM (
                            SELECT CASE i.kind WHEN 'REGISTRATION' THEN 'ROOM_FEE' ELSE i.kind END AS kind, i.term_id,
                                   t.received_at AS at, t.amount - t.refund_due AS amount
                            FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id
                            UNION ALL
                            SELECT 'ROOM_FEE', i.term_id, d.created_at, -d.amount
                            FROM deposits d JOIN invoices i ON i.id = d.invoice_id
                            WHERE i.status <> 'CANCELLED' -- a cancelled invoice's deposit goes back inside refund_due
                            UNION ALL
                            SELECT f.kind, b.term_id, f.created_at, -f.amount
                            FROM refunds f JOIN bookings b ON b.id = f.booking_id
                            WHERE f.kind IN ('ROOM_FEE', 'ROOM_DIFF')) e
                        WHERE term_id = :term OR at >= :from""")
                .param("term", term.map(TermRef::id).orElse(-1L))
                .param("from", Timestamp.from(first.atDay(1).atStartOfDay(ClockConfig.ZONE).toInstant()))
                .query(CashEvent.class).list();
        Map<String, BigDecimal> byKind = new LinkedHashMap<>();
        REVENUE_KINDS.forEach(k -> byKind.put(k, BigDecimal.ZERO));
        Map<YearMonth, BigDecimal> byMonth = new LinkedHashMap<>();
        for (YearMonth m = first; !m.isAfter(current); m = m.plusMonths(1)) {
            byMonth.put(m, BigDecimal.ZERO);
        }
        for (CashEvent e : events) {
            if (term.isPresent() && e.termId() == term.get().id()) {
                byKind.merge(e.kind(), e.amount(), BigDecimal::add);
            }
            byMonth.computeIfPresent(YearMonth.from(e.at().atZone(ClockConfig.ZONE)), (m, v) -> v.add(e.amount()));
        }
        BigDecimal pendingRefund = jdbc.sql("""
                        SELECT (SELECT coalesce(sum(refund_due - refunded_amount), 0) FROM payment_transactions
                                WHERE refund_due > refunded_amount)
                             + (SELECT coalesce(sum(amount), 0) FROM refunds WHERE refunded_at IS NULL)""")
                .query(BigDecimal.class).single();
        return new Revenue(term.orElse(null), byKind.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add), byKind,
                byMonth.entrySet().stream().map(e -> new MonthAmount(e.getKey().toString(), e.getValue())).toList(),
                pendingRefund);
    }

    // ---------------------------------------------------------------- §3.4 debts

    public record DebtFilter(Long termId, String kind, Boolean overdue, Boolean staying) {}

    public record Debtor(long studentId, String studentCode, String fullName, long invoiceCount, BigDecimal amount,
                         Integer oldestOverdueDays, boolean staying) {}

    public record DebtSummary(BigDecimal total, BigDecimal overdue, BigDecimal notDue, Map<String, BigDecimal> byKind,
                              PageResult<Debtor> debtors) {}

    private record OpenInvoice(long studentId, String studentCode, String fullName, String kind, BigDecimal owed,
                               java.time.Instant dueAt, boolean overdue, boolean staying) {}

    /** UNPAID / PARTIALLY_PAID invoices (amount − paid) that pass the filter, overdue by business time (ruling 6). */
    private List<OpenInvoice> openInvoices(DebtFilter f) {
        if (f.kind() != null && !INVOICE_KINDS.contains(f.kind())) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_KIND",
                    "Loại hóa đơn không hợp lệ");
        }
        return jdbc.sql("""
                        SELECT * FROM (
                            SELECT i.student_id, s.student_code, s.full_name, i.kind, i.amount - i.paid_amount AS owed, i.due_at,
                                   coalesce(i.due_at < :now, FALSE) AS overdue,
                                   EXISTS (SELECT 1 FROM bookings b WHERE b.student_id = i.student_id AND b.status IN (""" + BookingStatuses.STAYING_SQL + """
                                   )) AS staying
                            FROM invoices i JOIN students s ON s.id = i.student_id
                            WHERE""" + " " + DEBT_INVOICE + """

                              AND (CAST(:term AS bigint) IS NULL OR i.term_id = :term)
                              AND (CAST(:kind AS text) IS NULL OR i.kind = :kind)) x
                        WHERE (CAST(:overdue AS boolean) IS NULL OR overdue = :overdue)
                          AND (CAST(:staying AS boolean) IS NULL OR staying = :staying)""")
                .param("now", Timestamp.from(clock.instant())).param("term", f.termId()).param("kind", f.kind())
                .param("overdue", f.overdue()).param("staying", f.staying())
                .query(OpenInvoice.class).list();
    }

    /** One line per student, largest debt first. */
    private List<Debtor> debtors(List<OpenInvoice> open) {
        java.time.Instant now = clock.instant();
        Map<Long, List<OpenInvoice>> byStudent = new LinkedHashMap<>();
        open.forEach(i -> byStudent.computeIfAbsent(i.studentId(), k -> new ArrayList<>()).add(i));
        return byStudent.values().stream().map(list -> {
            OpenInvoice any = list.getFirst();
            Integer days = list.stream().filter(OpenInvoice::overdue).map(OpenInvoice::dueAt).min(java.util.Comparator.naturalOrder())
                    .map(d -> vn.edu.fpt.campusstay.common.OverdueDays.between(d, now)).orElse(null);
            return new Debtor(any.studentId(), any.studentCode(), any.fullName(), list.size(),
                    list.stream().map(OpenInvoice::owed).reduce(BigDecimal.ZERO, BigDecimal::add), days, any.staying());
        }).sorted(java.util.Comparator.comparing(Debtor::amount).reversed().thenComparing(Debtor::studentCode)).toList();
    }

    @Transactional(readOnly = true)
    public DebtSummary debts(DebtFilter f, int page, int size) {
        List<OpenInvoice> open = openInvoices(f);
        Map<String, BigDecimal> byKind = new LinkedHashMap<>();
        INVOICE_KINDS.forEach(k -> byKind.put(k, BigDecimal.ZERO));
        open.forEach(i -> byKind.merge(i.kind(), i.owed(), BigDecimal::add));
        BigDecimal overdue = open.stream().filter(OpenInvoice::overdue).map(OpenInvoice::owed).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = open.stream().map(OpenInvoice::owed).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Debtor> all = debtors(open);
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 200);
        List<Debtor> items = all.stream().skip((long) p * s).limit(s).toList();
        return new DebtSummary(total, overdue, total.subtract(overdue), byKind, new PageResult<>(items, all.size(), p, s));
    }

    /** §3.4: UTF-8 with BOM so Excel reads Vietnamese, CRLF lines, formula guard on every cell. */
    @Transactional(readOnly = true)
    public byte[] debtsCsv(DebtFilter f) {
        StringBuilder out = new StringBuilder("\uFEFF");
        out.append(CsvCells.row(List.of("MSSV", "Họ tên", "Số hóa đơn", "Tổng nợ", "Quá hạn lâu nhất (ngày)", "Tình trạng")))
                .append("\r\n");
        for (Debtor d : debtors(openInvoices(f))) {
            out.append(CsvCells.row(java.util.Arrays.asList(d.studentCode(), d.fullName(), String.valueOf(d.invoiceCount()),
                    d.amount().toPlainString(), d.oldestOverdueDays() == null ? null : String.valueOf(d.oldestOverdueDays()),
                    d.staying() ? "Đang ở" : "Đã rời"))).append("\r\n");
        }
        return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
