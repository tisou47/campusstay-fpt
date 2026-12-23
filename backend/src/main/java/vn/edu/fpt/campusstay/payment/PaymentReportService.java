package vn.edu.fpt.campusstay.payment;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.registration.ApplicationStatus;
import vn.edu.fpt.campusstay.registration.RegistrationService;
import vn.edu.fpt.campusstay.registration.RegistrationService.PaymentApp;
import vn.edu.fpt.campusstay.selfservice.NotificationService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static vn.edu.fpt.campusstay.selfservice.CheckoutReviewService.vnd;

/**
 * The student says a transfer left their account (spec 2026-12-23 bao-da-chuyen-khoan). A report never pays anything:
 * only a transaction attached to the invoice does, and {@link PaymentService} closes the report then.
 *
 * <p>Locks: bank reference → application → invoice → report, the order of a payment.
 */
@Service
public class PaymentReportService {

    /** {@code holdExpiresAt}: while the application still waits for money. {@code suggestions}: only while waiting. */
    public record ReportView(long id, long invoiceId, String invoiceCode, String studentCode, String fullName,
                             BigDecimal remaining, BigDecimal amount, LocalDate transferredOn, String reference,
                             String status, Instant holdExpiresAt, String rejectReason, Instant createdAt,
                             Instant decidedAt, List<InvoiceService.TransactionView> suggestions) {}

    private record Row(long id, long invoiceId, String invoiceCode, String studentCode, String fullName,
                       BigDecimal remaining, BigDecimal amount, LocalDate transferredOn, String reference, String status,
                       Instant holdExpiresAt, String rejectReason, Instant createdAt, Instant decidedAt) {}

    private record Report(long id, long invoiceId, String invoiceCode, long studentId, BigDecimal amount, String status,
                          Instant previousHold) {}

    /** {@code app}: null for an invoice without an application; the application and the invoice stay locked. */
    private record Locked(Report report, PaymentApp app) {}

    private static final Duration LEFT_AFTER_REJECTION = Duration.ofHours(2);
    private static final int SUGGESTION_DAYS = 3;
    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ClockConfig.ZONE);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final InvoiceService invoices;
    private final PaymentService payments;
    private final RegistrationService registration;
    private final NotificationService notifications;
    private final AuditService audit;

    public PaymentReportService(JdbcClient jdbc, Clock clock, SettingsService settings, InvoiceService invoices,
                                PaymentService payments, RegistrationService registration,
                                NotificationService notifications, AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.invoices = invoices;
        this.payments = payments;
        this.registration = registration;
        this.notifications = notifications;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- the student

    /** The first report of an invoice keeps the place at least PAYMENT_REPORT_HOLD_HOURS more; later ones add nothing. */
    @Transactional
    public InvoiceService.InvoiceView report(long studentId, long invoiceId, BigDecimal amount, LocalDate transferredOn,
                                             String reference) {
        requireRecent(transferredOn, "Ngày chuyển không được sau hôm nay");
        PaymentApp app = lock(invoiceId, studentId);
        InvoiceService.InvoiceView invoice = invoices.mine(studentId, invoiceId);
        if (!invoice.canReport()) {
            throw refusal(invoice);
        }
        Instant now = clock.instant();
        Instant extended = now.plus(Duration.ofHours(settings.getInt(SettingKey.PAYMENT_REPORT_HOLD_HOURS)));
        boolean extend = invoice.report() == null && holding(app, now) && extended.isAfter(app.holdExpiresAt());
        jdbc.sql("""
                        INSERT INTO payment_reports (invoice_id, student_id, amount, transferred_on, reference, previous_hold, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""")
                .params(invoiceId, studentId, amount, transferredOn, reference == null || reference.isBlank() ? null : code(reference),
                        extend ? Timestamp.from(app.holdExpiresAt()) : null, Timestamp.from(now)).update();
        if (extend) {
            registration.moveHold(app.id(), extended);
        }
        return invoices.mine(studentId, invoiceId);
    }

    private static BusinessException refusal(InvoiceService.InvoiceView invoice) {
        String last = invoice.report() == null ? null : invoice.report().status();
        if ("WAITING".equals(last)) {
            return new BusinessException(HttpStatus.CONFLICT, "REPORT_WAITING",
                    "Bạn đã báo cho hóa đơn này, quản lý KTX đang kiểm tra");
        }
        if ("REJECTED".equals(last) && invoice.payment() != null) {
            return new BusinessException(HttpStatus.CONFLICT, "CONTACT_OFFICE",
                    "Quản lý KTX đã nhiều lần không thấy khoản này. Hãy mang biên lai tới văn phòng KTX");
        }
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_PAYABLE", "Hóa đơn này không còn chờ thanh toán");
    }

    // ---------------------------------------------------------------- the manager

    /** Waiting ones oldest first, each with the unmatched transfers it may be; decided ones newest first. */
    @Transactional(readOnly = true)
    public List<ReportView> list(boolean waiting) {
        // shortcut: at most 200 rows and one query for suggestions per row, page it when that many reports wait
        return jdbc.sql("""
                        SELECT p.id, p.invoice_id, i.code AS invoice_code, s.student_code, s.full_name,
                               greatest(i.amount - i.paid_amount, 0) AS remaining, p.amount, p.transferred_on, p.reference,
                               p.status, CASE WHEN a.status = 'PENDING_PAYMENT' THEN a.hold_expires_at END AS hold_expires_at,
                               p.reject_reason, p.created_at, p.decided_at
                        FROM payment_reports p JOIN invoices i ON i.id = p.invoice_id JOIN students s ON s.id = p.student_id
                        LEFT JOIN room_applications a ON a.id = i.application_id
                        WHERE (p.status = 'WAITING') = ? ORDER BY\s""" + (waiting ? "p.id" : "p.decided_at DESC, p.id DESC") + " LIMIT 200")
                .param(waiting).query(Row.class).list().stream()
                .map(r -> new ReportView(r.id(), r.invoiceId(), r.invoiceCode(), r.studentCode(), r.fullName(), r.remaining(),
                        r.amount(), r.transferredOn(), r.reference(), r.status(), r.holdExpiresAt(), r.rejectReason(),
                        r.createdAt(), r.decidedAt(), waiting ? suggestions(r) : List.of())).toList();
    }

    private List<InvoiceService.TransactionView> suggestions(Row r) {
        return jdbc.sql(InvoiceService.TX_SELECT + """
                         WHERE t.result = 'UNMATCHED' AND (upper(replace(t.raw ->> 'referenceCode', ' ', '')) = :ref
                            OR t.amount = :amount AND t.received_at >= :from AND t.received_at < :to)
                        ORDER BY coalesce(upper(replace(t.raw ->> 'referenceCode', ' ', '')) = :ref, FALSE) DESC, t.id DESC LIMIT 5""")
                .param("ref", r.reference(), java.sql.Types.VARCHAR).param("amount", r.amount())
                .param("from", dayStart(r.transferredOn().minusDays(SUGGESTION_DAYS)))
                .param("to", dayStart(r.transferredOn().plusDays(SUGGESTION_DAYS + 1)))
                .query(InvoiceService::transaction).list();
    }

    /** A transfer the manager sees on the bank statement but SePay never sent. */
    @Transactional
    public InvoiceService.TransactionView record(long id, String reference, BigDecimal amount, LocalDate receivedOn) {
        requireRecent(receivedOn, "Ngày nhận không được sau hôm nay");
        String code = code(reference);
        payments.lockReference(code);
        Report r = lockWaiting(id).report();
        InvoiceService.TransactionView tx = payments.recordByHand(code, amount, "Ghi tay từ sao kê: " + r.invoiceCode(),
                dayStart(receivedOn), r.invoiceId());
        audit.record("TRANSACTION_RECORD", AuditTarget.transaction(tx.id()), null, Map.of("invoiceId", r.invoiceId(),
                "amount", amount, "reference", code, "receivedOn", receivedOn.toString(), "result", tx.result()), null);
        return tx;
    }

    /** The place goes back to its old deadline, but never less than two hours from now. */
    @Transactional
    public void reject(long id, String reason) {
        Locked l = lockWaiting(id);
        Report r = l.report();
        Instant now = clock.instant();
        jdbc.sql("UPDATE payment_reports SET status = 'REJECTED', reject_reason = ?, decided_by = ?, decided_at = ? WHERE id = ?")
                .params(reason, CurrentUser.id(), Timestamp.from(now), id).update();
        String kept = "";
        if (holding(l.app(), now)) {
            Instant until = l.app().holdExpiresAt();
            if (r.previousHold() != null) {
                Instant least = now.plus(LEFT_AFTER_REJECTION);
                Instant back = r.previousHold().isAfter(least) ? r.previousHold() : least;
                until = back.isBefore(until) ? back : until;
                registration.moveHold(l.app().id(), until);
            }
            kept = " Suất phòng của bạn được giữ tới " + AT.format(until) + ".";
        }
        notifications.notify(r.studentId(), "Quản lý KTX chưa thấy khoản bạn báo", "Chưa thấy khoản " + vnd(r.amount())
                + " ₫ cho hóa đơn " + r.invoiceCode() + "." + kept + " Lý do: " + reason);
        audit.record("PAYMENT_REPORT_REJECT", AuditTarget.paymentReport(id), null,
                Map.of("invoiceId", r.invoiceId(), "amount", r.amount()), reason);
    }

    // ---------------------------------------------------------------- helpers

    private Locked lockWaiting(long id) {
        Report found = find(id);
        PaymentApp app = lock(found.invoiceId(), found.studentId());
        Report r = find(id); // again under the invoice's lock: money may have closed it
        if (!r.status().equals("WAITING")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "Báo cáo này đã được xử lý");
        }
        return new Locked(r, app);
    }

    private Report find(long id) {
        return jdbc.sql("""
                        SELECT p.id, p.invoice_id, i.code AS invoice_code, p.student_id, p.amount, p.status, p.previous_hold
                        FROM payment_reports p JOIN invoices i ON i.id = p.invoice_id WHERE p.id = ?""")
                .param(id).query(Report.class).optional().orElseThrow(BusinessException::notFound);
    }

    /** Someone else's invoice answers 404. Null: an invoice without an application. */
    private PaymentApp lock(long invoiceId, long studentId) {
        Object applicationId = jdbc.sql("SELECT application_id FROM invoices WHERE id = ? AND student_id = ?")
                .params(invoiceId, studentId).query().listOfRows().stream().findFirst()
                .orElseThrow(BusinessException::notFound).get("application_id");
        PaymentApp app = applicationId instanceof Number n ? registration.lockForPayment(n.longValue()) : null;
        jdbc.sql("SELECT id FROM invoices WHERE id = ? FOR UPDATE").param(invoiceId).query(Long.class).single();
        return app;
    }

    private static boolean holding(PaymentApp app, Instant now) {
        return app != null && app.status() == ApplicationStatus.PENDING_PAYMENT && app.holdExpiresAt().isAfter(now);
    }

    private void requireRecent(LocalDate day, String message) {
        if (day.isAfter(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DATE", message);
        }
        if (day.isBefore(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE).minusYears(1))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DATE", "Ngày này đã quá một năm, hãy kiểm tra lại");
        }
    }

    private static Timestamp dayStart(LocalDate day) {
        return Timestamp.from(day.atStartOfDay(ClockConfig.ZONE).toInstant());
    }

    /** Bank statements print the code in groups; SePay sends it without spaces. */
    private static String code(String reference) {
        return reference.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
