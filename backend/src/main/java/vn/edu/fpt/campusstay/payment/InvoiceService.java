package vn.edu.fpt.campusstay.payment;

import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.operations.MoneyPolicy;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Invoices (spec slice 4 §3): one multi-line REGISTRATION invoice per application, made in the application's own
 * transaction. Its code doubles as the transfer content; the QR asks for what is still owed.
 */
@Service
public class InvoiceService {

    public record Line(String lineType, String description, BigDecimal amount) {}

    /** How to pay what is still owed; null once nothing is owed or the invoice is cancelled. */
    public record PaymentInfo(String bankBin, String accountNo, String accountName, String content, BigDecimal amount,
                              String qrUrl) {}

    public record TransactionView(long id, String gateway, String gatewayTxId, BigDecimal amount, String content,
                                  Instant receivedAt, Long invoiceId, String invoiceCode, String studentCode,
                                  String fullName, TransactionResult result, String note, BigDecimal refundDue,
                                  BigDecimal refundedAmount, Instant refundedAt, String refundNote, Instant matchedAt, Instant createdAt) {}

    public record InvoiceView(long id, String code, long studentId, String studentCode, String fullName, long termId,
                              String termName, Long applicationId, String kind, BigDecimal amount, BigDecimal paidAmount,
                              BigDecimal remaining, InvoiceStatus status, Instant dueAt, Instant paidAt,
                              Instant createdAt, List<Line> lines, PaymentInfo payment,
                              List<TransactionView> transactions, boolean simulateEnabled, String note,
                              List<UtilityDetail> utility, Report report, boolean canReport) {}

    /** The newest "I have transferred" of an invoice; {@code status}: WAITING, RECEIVED, REJECTED. */
    public record Report(String status, BigDecimal amount, LocalDate transferredOn, String reference, String rejectReason,
                         Instant createdAt, Instant decidedAt) {}

    /** One room of a UTILITY invoice (spec slice 8 §4): the numbers a student needs to check the amount. */
    public record UtilityDetail(String room, BigDecimal elecUsed, BigDecimal elecQuota, BigDecimal elecExcess,
                                BigDecimal elecPrice, BigDecimal waterUsed, BigDecimal waterQuota, BigDecimal waterExcess,
                                BigDecimal waterPrice, BigDecimal roomTotal, long nights, long roomNights,
                                BigDecimal amount) {}

    static final String TX_SELECT = """
            SELECT t.id, t.gateway, t.gateway_tx_id, t.amount, t.content, t.received_at, t.invoice_id,
                   i.code AS invoice_code, s.student_code, s.full_name, t.result, t.note, t.refund_due,
                   t.refunded_amount, t.refunded_at, t.refund_note, t.matched_at, t.created_at
            FROM payment_transactions t
            LEFT JOIN invoices i ON i.id = t.invoice_id
            LEFT JOIN students s ON s.id = i.student_id
            """;

    private static final String SELECT = """
            SELECT i.id, i.code, i.student_id, s.student_code, s.full_name, i.term_id, t.name AS term_name,
                   i.application_id, i.kind, i.amount, i.paid_amount, i.status, i.due_at, i.paid_at, i.created_at, i.note
            FROM invoices i JOIN students s ON s.id = i.student_id JOIN academic_terms t ON t.id = i.term_id
            """;

    /** Money still expected, or a place lost to the deadline in the last week; after three rejections, the office. */
    private static final String CAN_REPORT = """
            SELECT (i.status IN ('UNPAID', 'PARTIALLY_PAID')
                    OR i.status = 'CANCELLED' AND i.paid_amount = 0 AND coalesce(a.status = 'EXPIRED' AND a.expired_at > ?, FALSE))
               AND NOT EXISTS (SELECT 1 FROM payment_reports p WHERE p.invoice_id = i.id AND p.status = 'WAITING')
               AND (SELECT count(*) FROM payment_reports p WHERE p.invoice_id = i.id AND p.status = 'REJECTED') < 3
            FROM invoices i LEFT JOIN room_applications a ON a.id = i.application_id WHERE i.id = ?""";

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final boolean demo;
    private final Clock clock;
    private final AuditService audit;

    public InvoiceService(JdbcClient jdbc, SettingsService settings, Environment env, Clock clock, AuditService audit) {
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.demo = env.matchesProfiles("demo");
    }

    // ---------------------------------------------------------------- called by registration, in its transaction

    /** Room fee at today's term price, from the move-in day in round 2 (BR-DK-11); no deposit since lát 23 (BR-TT-03). */
    public long createForApplication(long applicationId, long studentId, long termId, long roomTypeId, Instant dueAt,
                                     Instant now) {
        Map<String, Object> fee = jdbc.sql("""
                        SELECT p.price, rt.name AS room_type_name, t.name AS term_name, t.start_date, t.end_date,
                               (SELECT move_in_on FROM room_applications WHERE id = ?) AS move_in_on
                        FROM term_room_prices p JOIN room_types rt ON rt.id = p.room_type_id
                        JOIN academic_terms t ON t.id = p.term_id
                        WHERE p.term_id = ? AND p.room_type_id = ?""")
                .params(applicationId, termId, roomTypeId).query().singleRow();
        LocalDate moveInOn = fee.get("move_in_on") instanceof Date d ? d.toLocalDate() : null;
        BigDecimal price = MoneyPolicy.priceFrom((BigDecimal) fee.get("price"), ((Date) fee.get("start_date")).toLocalDate(),
                ((Date) fee.get("end_date")).toLocalDate(), moveInOn);
        long id = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, application_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'REGISTRATION', ?, 'UNPAID', ?, ?) RETURNING id""")
                .params(studentId, termId, applicationId, price, Timestamp.from(dueAt), Timestamp.from(now))
                .query(Long.class).single();
        addLine(id, "ROOM_FEE", "Tiền phòng " + fee.get("room_type_name") + " kỳ " + fee.get("term_name")
                + (moveInOn == null ? "" : " từ " + moveInOn.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))), price);
        return id;
    }

    /**
     * The application was cancelled, or its lapsed hold replaced by a new application: its invoice too, paid or not.
     * Returns true when money already paid must go back; all of it does, except a deposit line left on an invoice paid
     * before lát 23: V20 already sent that deposit back as a DEPOSIT refund, so it is kept off the newest transfers.
     */
    public boolean cancelForApplication(long applicationId) {
        return jdbc.sql("""
                        UPDATE invoices SET status = 'CANCELLED' WHERE application_id = ? AND kind = 'REGISTRATION'
                            AND status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID') RETURNING id, paid_amount""")
                .param(applicationId).query((rs, i) -> {
                    boolean paid = rs.getBigDecimal("paid_amount").signum() > 0;
                    if (paid) {
                        jdbc.sql("""
                                        UPDATE payment_transactions t
                                        SET refund_due = t.amount - least(t.amount, greatest(0, d.kept - d.newer))
                                        FROM (SELECT x.id,
                                                     coalesce(sum(x.amount) OVER (ORDER BY x.received_at DESC, x.id DESC
                                                         ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0) AS newer,
                                                     (SELECT coalesce(sum(l.amount), 0) FROM invoice_lines l
                                                      WHERE l.invoice_id = :inv AND l.line_type = 'DEPOSIT') AS kept
                                              FROM payment_transactions x WHERE x.invoice_id = :inv) d
                                        WHERE t.id = d.id""")
                                .param("inv", rs.getLong("id")).update();
                    }
                    return paid;
                }).optional().orElse(false);
    }

    /**
     * A one-line charge on a booking, not on an application (slice 7: DAMAGE, ROOM_DIFF). Paying it in full only makes
     * it PAID: the payment flow sees no application and does nothing more.
     */
    public long createCharge(long studentId, long termId, long bookingId, String kind, String description,
                             BigDecimal amount, Instant dueAt) {
        long id = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, booking_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, ?, ?, ?, 'UNPAID', ?, ?) RETURNING id""")
                .params(studentId, termId, bookingId, kind, amount, Timestamp.from(dueAt), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        addLine(id, kind, description, amount);
        return id;
    }

    /**
     * A student's UTILITY invoice of one term's run (lát 24 spec §5), one line per room. The unique index on
     * (student_id, utility_run_id) keeps it to one per run.
     */
    public long createUtility(long studentId, long termId, long runId, List<Line> lines, Instant dueAt) {
        BigDecimal amount = lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long id = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, utility_run_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'UTILITY', ?, 'UNPAID', ?, ?) RETURNING id""")
                .params(studentId, termId, runId, amount, Timestamp.from(dueAt), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        lines.forEach(l -> addLine(id, l.lineType(), l.description(), l.amount()));
        return id;
    }

    private List<UtilityDetail> utility(long invoiceId) {
        return jdbc.sql("""
                        SELECT bu.code || '-' || r.room_number AS room, rr.elec_used, rr.elec_quota, rr.elec_excess,
                               rr.elec_price, rr.water_used, rr.water_quota, rr.water_excess, rr.water_price,
                               rr.total AS room_total, sum(sh.nights) AS nights, rr.total_nights AS room_nights,
                               sum(sh.amount) AS amount
                        FROM utility_shares sh
                        JOIN utility_room_results rr ON rr.room_id = sh.room_id AND rr.period_id IS NOT DISTINCT FROM sh.period_id
                             AND rr.run_id IS NOT DISTINCT FROM sh.run_id
                        JOIN rooms r ON r.id = sh.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE sh.invoice_id = ?
                        GROUP BY rr.id, r.id, bu.id HAVING sum(sh.amount) > 0
                        ORDER BY bu.code, r.floor, length(r.room_number), r.room_number""")
                .param(invoiceId).query(UtilityDetail.class).list();
    }

    /** Every transfer of the invoice goes back in full; what was already refunded (an overpayment) stays counted. */
    void refundAll(long invoiceId) {
        jdbc.sql("UPDATE payment_transactions SET refund_due = amount WHERE invoice_id = ?")
                .param(invoiceId).update();
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public List<InvoiceView> mine(long studentId) {
        return views("i.student_id = :student", Map.of("student", studentId), true);
    }

    /** Someone else's invoice answers 404. */
    @Transactional(readOnly = true)
    public InvoiceView mine(long studentId, long invoiceId) {
        return views("i.student_id = :student AND i.id = :id", Map.of("student", studentId, "id", invoiceId), true)
                .stream().findFirst().orElseThrow(BusinessException::notFound);
    }

    /**
     * Lát 23 (BR-BT-06): the accountant gives up a debt. Nothing paid → CANCELLED; part paid → the amount drops to what
     * was paid and it is PAID, nothing goes back. No new status: app 1.2.1 knows only four.
     */
    @Transactional
    public InvoiceView writeOff(long invoiceId, String reason) {
        record Cur(String kind, InvoiceStatus status, BigDecimal amount, BigDecimal paidAmount) {}
        Cur c = jdbc.sql("SELECT kind, status, amount, paid_amount FROM invoices WHERE id = ? FOR UPDATE").param(invoiceId)
                .query(Cur.class).optional().orElseThrow(BusinessException::notFound);
        if (!List.of("DAMAGE", "OVERSTAY", "UTILITY", "ROOM_DIFF").contains(c.kind())
                || !List.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIALLY_PAID).contains(c.status())) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Chỉ xóa nợ được hóa đơn bồi thường, ở quá hạn, điện nước hoặc chênh lệch giá chưa trả đủ");
        }
        String why = reason.trim();
        if (why.length() < 20) { // @Size counts the spaces around it
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Lý do xóa nợ cần ít nhất 20 ký tự");
        }
        boolean nothingPaid = c.paidAmount().signum() == 0;
        InvoiceStatus status = nothingPaid ? InvoiceStatus.CANCELLED : InvoiceStatus.PAID;
        BigDecimal amount = nothingPaid ? c.amount() : c.paidAmount();
        jdbc.sql("""
                        UPDATE invoices SET status = ?, amount = ?, paid_at = CASE WHEN ? = 'PAID' THEN ? ELSE paid_at END,
                            note = concat_ws(E'\\n', note, ?) WHERE id = ?""")
                .params(status.name(), amount, status.name(), Timestamp.from(clock.instant()), "Xóa nợ: " + why, invoiceId)
                .update();
        audit.record("INVOICE_WRITE_OFF", AuditTarget.invoice(invoiceId),
                Map.of("status", c.status().name(), "amount", c.amount(), "paidAmount", c.paidAmount()),
                Map.of("status", status.name(), "amount", amount), why);
        return get(invoiceId);
    }

    @Transactional(readOnly = true)
    public InvoiceView get(long invoiceId) {
        return views("i.id = :id", Map.of("id", invoiceId), true).stream().findFirst()
                .orElseThrow(BusinessException::notFound);
    }

    /** {@code q}: invoice code, student code or name. */
    @Transactional(readOnly = true)
    public PageResult<InvoiceView> search(Long termId, InvoiceStatus status, String q, int page, int size) {
        StringBuilder where = new StringBuilder("TRUE");
        Map<String, Object> params = new HashMap<>();
        if (termId != null) {
            where.append(" AND i.term_id = :term");
            params.put("term", termId);
        }
        if (status != null) {
            where.append(" AND i.status = :status");
            params.put("status", status.name());
        }
        if (StringUtils.hasText(q)) {
            where.append(" AND (lower(i.code) LIKE :q OR lower(s.student_code) LIKE :q OR lower(s.full_name) LIKE :q)");
            params.put("q", LikePattern.contains(q));
        }
        long total = jdbc.sql("SELECT count(*) FROM (" + SELECT + " WHERE " + where + ") AS x").params(params)
                .query(Long.class).single();
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 200);
        List<InvoiceView> items = views(where + " ORDER BY i.id DESC LIMIT " + s + " OFFSET " + (long) p * s, params, false);
        return new PageResult<>(items, total, p, s);
    }

    /** Newest first unless {@code where} brings its own ORDER BY. Lines and transactions only with {@code detail}. */
    private List<InvoiceView> views(String where, Map<String, Object> params, boolean detail) {
        String sql = SELECT + " WHERE " + where + (where.contains(" ORDER BY ") ? "" : " ORDER BY i.id DESC");
        List<Row> rows = jdbc.sql(sql).params(params).query(InvoiceService::row).list();
        return rows.stream().map(r -> view(r, detail)).toList();
    }

    private InvoiceView view(Row r, boolean detail) {
        BigDecimal remaining = r.amount().subtract(r.paidAmount()).max(BigDecimal.ZERO);
        PaymentInfo payment = null;
        if ((r.status() == InvoiceStatus.UNPAID || r.status() == InvoiceStatus.PARTIALLY_PAID) && remaining.signum() > 0) {
            String bin = settings.getString(SettingKey.BANK_BIN);
            String account = settings.getString(SettingKey.BANK_ACCOUNT_NO);
            String name = settings.getString(SettingKey.BANK_ACCOUNT_NAME);
            // SePay only hears VietinBank personal-account transfers whose content starts with SEVQR; the code is found anywhere.
            String content = "SEVQR " + r.code();
            String qr = "https://img.vietqr.io/image/" + bin + "-" + account + "-compact2.png?amount="
                    + remaining.toPlainString() + "&addInfo=" + URLEncoder.encode(content, StandardCharsets.UTF_8).replace("+", "%20")
                    + "&accountName=" + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
            payment = new PaymentInfo(bin, account, name, content, remaining, qr);
        }
        List<Line> lines = detail ? jdbc.sql("SELECT line_type, description, amount FROM invoice_lines WHERE invoice_id = ? ORDER BY id")
                .param(r.id()).query(Line.class).list() : List.of();
        List<TransactionView> txs = detail ? jdbc.sql(TX_SELECT + " WHERE t.invoice_id = ? ORDER BY t.id")
                .param(r.id()).query(InvoiceService::transaction).list() : List.of();
        Report report = detail ? jdbc.sql("""
                        SELECT status, amount, transferred_on, reference, reject_reason, created_at, decided_at
                        FROM payment_reports WHERE invoice_id = ? ORDER BY id DESC LIMIT 1""")
                .param(r.id()).query(Report.class).optional().orElse(null) : null;
        boolean canReport = detail && Boolean.TRUE.equals(jdbc.sql(CAN_REPORT)
                .params(Timestamp.from(clock.instant().minus(Duration.ofDays(7))), r.id()).query(Boolean.class).single());
        return new InvoiceView(r.id(), r.code(), r.studentId(), r.studentCode(), r.fullName(), r.termId(), r.termName(),
                r.applicationId(), r.kind(), r.amount(), r.paidAmount(), remaining, r.status(), r.dueAt(), r.paidAt(),
                r.createdAt(), lines, payment, txs, demo, r.note(), detail && "UTILITY".equals(r.kind()) ? utility(r.id()) : List.of(),
                report, canReport);
    }

    private void addLine(long invoiceId, String type, String description, BigDecimal amount) {
        jdbc.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, ?, ?, ?)")
                .params(invoiceId, type, description, amount).update();
    }

    private record Row(long id, String code, long studentId, String studentCode, String fullName, long termId,
                       String termName, Long applicationId, String kind, BigDecimal amount, BigDecimal paidAmount,
                       InvoiceStatus status, Instant dueAt, Instant paidAt, Instant createdAt, String note) {}

    private static Row row(ResultSet rs, int i) throws SQLException {
        return new Row(rs.getLong("id"), rs.getString("code"), rs.getLong("student_id"), rs.getString("student_code"),
                rs.getString("full_name"), rs.getLong("term_id"), rs.getString("term_name"),
                (Long) rs.getObject("application_id"), rs.getString("kind"), rs.getBigDecimal("amount"),
                rs.getBigDecimal("paid_amount"), InvoiceStatus.valueOf(rs.getString("status")),
                instant(rs, "due_at"), instant(rs, "paid_at"), instant(rs, "created_at"), rs.getString("note"));
    }

    static TransactionView transaction(ResultSet rs, int i) throws SQLException {
        return new TransactionView(rs.getLong("id"), rs.getString("gateway"), rs.getString("gateway_tx_id"),
                rs.getBigDecimal("amount"), rs.getString("content"), instant(rs, "received_at"),
                (Long) rs.getObject("invoice_id"), rs.getString("invoice_code"), rs.getString("student_code"),
                rs.getString("full_name"), TransactionResult.valueOf(rs.getString("result")), rs.getString("note"),
                rs.getBigDecimal("refund_due"), rs.getBigDecimal("refunded_amount"), instant(rs, "refunded_at"),
                rs.getString("refund_note"), instant(rs, "matched_at"), instant(rs, "created_at"));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }
}
