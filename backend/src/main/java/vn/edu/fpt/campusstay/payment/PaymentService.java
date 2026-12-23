package vn.edu.fpt.campusstay.payment;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.registration.ApplicationStatus;
import vn.edu.fpt.campusstay.registration.RegistrationService;
import vn.edu.fpt.campusstay.registration.RegistrationService.LateOutcome;
import vn.edu.fpt.campusstay.registration.RegistrationService.PaymentApp;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static vn.edu.fpt.campusstay.selfservice.CheckoutReviewService.vnd;

/**
 * Money coming in (spec slice 4 §4–6). The webhook, the demo simulator and the accountant's manual match all go
 * through {@link #receive} / {@link #match}, so every path runs the same rules.
 *
 * <p>Locks: the transaction row is claimed by its unique (gateway, gateway_tx_id) insert; then the application row,
 * then the invoice row (the same order as cancelling), then the quota bucket for a late payment in full.
 */
@Service
public class PaymentService {

    private static final Pattern CODE = Pattern.compile("CS\\d{8}", Pattern.CASE_INSENSITIVE);

    private record Invoice(long id, String code, long studentId, Long applicationId, BigDecimal amount, BigDecimal paidAmount,
                           InvoiceStatus status) {}

    private record Outcome(TransactionResult result, BigDecimal refundDue, String note) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final RegistrationService registration;
    private final InvoiceService invoices;
    private final AuditService audit;
    private final NotificationService notifications;

    public PaymentService(JdbcClient jdbc, Clock clock, RegistrationService registration, InvoiceService invoices,
                          AuditService audit, NotificationService notifications) {
        this.notifications = notifications;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.registration = registration;
        this.invoices = invoices;
    }

    /**
     * Records one incoming transfer and applies it to the invoice its content names. Empty when this gateway already
     * delivered that transaction (a retry): nothing more is done. A second delivery arriving at the same moment waits
     * on the unique index until the first commits, then does nothing. A transfer the accountant already recorded by hand
     * (same bank reference and amount) becomes this one: no money is added. When the amount or the invoice named in the
     * content differs, it stays UNMATCHED with a note: one of the two is wrong and only the accountant can tell. So does
     * one that looks like a transfer recorded by hand under another reference (SePay's may differ from the statement's).
     */
    @Transactional
    public Optional<Long> receive(String gateway, String gatewayTxId, BigDecimal amount, String content,
                                  Instant receivedAt, String rawJson) {
        String reference = rawJson == null ? null : jdbc.sql("SELECT coalesce(upper(replace(CAST(? AS jsonb) ->> 'referenceCode', ' ', '')), '')")
                .param(rawJson).query(String.class).single();
        String clash = null;
        if (StringUtils.hasText(reference)) {
            lockReference(reference);
            Optional<ByHand> byHand = jdbc.sql("""
                            SELECT t.amount, i.code FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id
                            WHERE t.gateway = 'MANUAL' AND t.gateway_tx_id = ?""")
                    .param(reference).query(ByHand.class).optional();
            clash = byHand.map(h -> clash(h, reference, amount, codes(content))).orElse(null);
            if (byHand.isPresent() && clash == null) {
                jdbc.sql("""
                                UPDATE payment_transactions SET gateway = ?, gateway_tx_id = ?, content = ?, received_at = ?,
                                    raw = CAST(? AS jsonb) WHERE gateway = 'MANUAL' AND gateway_tx_id = ?""")
                        .params(gateway, gatewayTxId, content == null ? "" : content, Timestamp.from(receivedAt), rawJson, reference)
                        .update();
                return Optional.empty();
            }
        }
        Optional<Long> id = jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, raw, created_at)
                        VALUES (?, ?, ?, ?, ?, 'UNMATCHED', CAST(? AS jsonb), ?)
                        ON CONFLICT (gateway, gateway_tx_id) DO NOTHING RETURNING id""")
                .params(gateway, gatewayTxId, amount, content == null ? "" : content, Timestamp.from(receivedAt), rawJson,
                        Timestamp.from(clock.instant()))
                .query(Long.class).optional();
        if (id.isEmpty()) {
            return id;
        }
        if (clash != null) {
            note(id.get(), clash);
            return id;
        }
        Set<String> codes = codes(content);
        if (codes.size() != 1) {
            note(id.get(), codes.isEmpty() ? "Nội dung không có mã hóa đơn" : "Nội dung có nhiều mã hóa đơn khác nhau: "
                    + String.join(", ", codes));
            return id;
        }
        String code = codes.iterator().next();
        Optional<Long> invoice = jdbc.sql("SELECT id FROM invoices WHERE code = ?").param(code).query(Long.class).optional();
        if (invoice.isEmpty()) {
            note(id.get(), "Không có hóa đơn mã " + code);
            return id;
        }
        lockReference(code);
        Optional<String> twin = jdbc.sql("""
                        SELECT gateway_tx_id FROM payment_transactions
                        WHERE gateway = 'MANUAL' AND invoice_id = ? AND amount = ?
                          AND abs(CAST(received_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) - CAST(? AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date)) <= 1
                        ORDER BY id LIMIT 1""")
                .params(invoice.get(), amount, Timestamp.from(receivedAt)).query(String.class).optional();
        if (twin.isPresent()) {
            note(id.get(), "Có thể là giao dịch mã " + twin.get() + " kế toán đã ghi tay vào hóa đơn " + code
                    + " (cùng số tiền, lệch không quá 1 ngày), cần kiểm tra");
        } else {
            apply(id.get(), invoice.get());
        }
        return id;
    }

    private record ByHand(BigDecimal amount, String code) {}

    /** Why the transfer SePay sent is not simply the one recorded by hand; null when it is. */
    private static String clash(ByHand byHand, String reference, BigDecimal amount, Set<String> named) {
        String recorded = "Kế toán đã ghi tay giao dịch mã " + reference + " vào hóa đơn " + byHand.code();
        if (byHand.amount().compareTo(amount) != 0) {
            return recorded + " với số tiền khác, cần kiểm tra";
        }
        return named.isEmpty() || named.contains(byHand.code()) ? null
                : recorded + ", nhưng nội dung ghi " + String.join(", ", named) + ", cần kiểm tra";
    }

    /** One bank reference at a time: SePay and the accountant may bring the same transfer at once. Before any row lock. */
    void lockReference(String reference) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended('payment-reference:' || ?, 0))").param(reference)
                .query((rs, i) -> 1).list();
    }

    /** A transfer from the bank statement, applied like any other. The caller holds {@link #lockReference}. */
    @Transactional
    InvoiceService.TransactionView recordByHand(String reference, BigDecimal amount, String content, Timestamp receivedAt,
                                                long invoiceId) {
        if (jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM payment_transactions WHERE gateway = 'MANUAL' AND gateway_tx_id = :ref
                            OR upper(replace(raw ->> 'referenceCode', ' ', '')) = :ref)""")
                .param("ref", reference).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "TRANSACTION_EXISTS", "Giao dịch mã " + reference
                    + " đã có trong hệ thống. Hãy tìm ở thẻ Giao dịch; nếu chưa khớp thì ghép giao dịch đó");
        }
        Timestamp now = Timestamp.from(clock.instant());
        long id = jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, matched_by,
                            matched_at, created_at)
                        VALUES ('MANUAL', ?, ?, ?, ?, 'UNMATCHED', ?, ?, ?) RETURNING id""")
                .params(reference, amount, content, receivedAt, CurrentUser.id(), now, now).query(Long.class).single();
        apply(id, invoiceId);
        return transaction(id);
    }

    /** The accountant attaches an UNMATCHED transaction to an invoice; the same rules then run as for a webhook. */
    @Transactional
    public InvoiceService.TransactionView match(long transactionId, long invoiceId) {
        String result = jdbc.sql("SELECT result FROM payment_transactions WHERE id = ? FOR UPDATE").param(transactionId)
                .query(String.class).optional().orElseThrow(BusinessException::notFound);
        if (!TransactionResult.UNMATCHED.name().equals(result)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_UNMATCHED",
                    "Chỉ ghép tay được giao dịch chưa khớp hóa đơn nào");
        }
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM invoices WHERE id = ?)").param(invoiceId).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn");
        }
        jdbc.sql("UPDATE payment_transactions SET matched_by = ?, matched_at = ? WHERE id = ?")
                .params(CurrentUser.id(), Timestamp.from(clock.instant()), transactionId).update();
        apply(transactionId, invoiceId);
        InvoiceService.TransactionView matched = transaction(transactionId);
        audit.record("TRANSACTION_MATCH", AuditTarget.transaction(transactionId), Map.of("result", result),
                Map.of("invoiceId", invoiceId, "result", matched.result()), null);
        return matched;
    }

    /** Records that the accountant sent money back outside the system. No money moves here. */
    @Transactional
    public InvoiceService.TransactionView markRefunded(long transactionId, LocalDate refundedOn, String reference,
                                                       String note) {
        requireNotFuture(refundedOn, clock);
        Map<String, Object> row = jdbc.sql("""
                        SELECT refund_due - refunded_amount AS owed, refunded_amount > 0 AS again, refund_note
                        FROM payment_transactions WHERE id = ? FOR UPDATE""")
                .param(transactionId).query().listOfRows().stream().findFirst()
                .orElseThrow(BusinessException::notFound);
        BigDecimal owed = (BigDecimal) row.get("owed");
        if (owed.signum() <= 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTHING_TO_REFUND",
                    "Giao dịch này không có khoản nào cần hoàn");
        }
        String extra = note == null || note.isBlank() ? "" : ". " + note.trim();
        // lỗi 63: lần hoàn sau nối vào ghi chú, giữ mã tham chiếu các lần trước
        String text = (Boolean) row.get("again")
                ? (row.get("refund_note") == null ? "" : row.get("refund_note") + ". ")
                  + "Ngày " + refundedOn.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ", " + vnd(owed)
                  + " ₫, mã tham chiếu: " + reference.trim() + extra
                : "Mã tham chiếu: " + reference.trim() + extra;
        jdbc.sql("UPDATE payment_transactions SET refunded_amount = refund_due, refunded_at = ?, refund_note = ?, refunded_by = ? WHERE id = ?")
                .params(Timestamp.from(refundedOn.atStartOfDay(ClockConfig.ZONE).toInstant()), text, CurrentUser.id(),
                        transactionId)
                .update();
        audit.record("TRANSACTION_REFUND_MARKED", AuditTarget.transaction(transactionId), null,
                Map.of("amount", owed, "refundedOn", refundedOn.toString(), "reference", reference.trim()), null);
        jdbc.sql("SELECT i.student_id FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id WHERE t.id = ?")
                .param(transactionId).query(Long.class).optional()
                .ifPresent(student -> notifications.refunded(student, owed, refundedOn));
        return transaction(transactionId);
    }

    /** Lỗi 25: ngày hoàn so với hôm nay theo đồng hồ nghiệp vụ. */
    public static void requireNotFuture(LocalDate refundedOn, Clock clock) {
        if (refundedOn.isAfter(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "REFUND_DATE_IN_FUTURE",
                    "Ngày hoàn không được sau hôm nay");
        }
    }

    /** Newest first. {@code refundPending}: part of refund_due not yet refunded. */
    @Transactional(readOnly = true)
    public PageResult<InvoiceService.TransactionView> search(TransactionResult result, LocalDate from, LocalDate to,
                                                            BigDecimal minAmount, BigDecimal maxAmount, String q,
                                                            boolean refundPending, int page, int size) {
        StringBuilder where = new StringBuilder("TRUE");
        Map<String, Object> params = new HashMap<>();
        if (result != null) {
            where.append(" AND t.result = :result");
            params.put("result", result.name());
        }
        if (from != null) {
            where.append(" AND t.received_at >= :from");
            params.put("from", Timestamp.from(from.atStartOfDay(ClockConfig.ZONE).toInstant()));
        }
        if (to != null) {
            where.append(" AND t.received_at < :to");
            params.put("to", Timestamp.from(to.plusDays(1).atStartOfDay(ClockConfig.ZONE).toInstant()));
        }
        if (minAmount != null) {
            where.append(" AND t.amount >= :min");
            params.put("min", minAmount);
        }
        if (maxAmount != null) {
            where.append(" AND t.amount <= :max");
            params.put("max", maxAmount);
        }
        if (StringUtils.hasText(q)) {
            where.append(" AND (lower(t.content) LIKE :q OR lower(i.code) LIKE :q OR lower(s.student_code) LIKE :q"
                    + " OR lower(s.full_name) LIKE :q"
                    + " OR lower(t.gateway_tx_id) LIKE :q OR lower(t.raw ->> 'referenceCode') LIKE :q)");
            params.put("q", LikePattern.contains(q));
        }
        if (refundPending) {
            where.append(" AND t.refund_due > t.refunded_amount");
        }
        long total = jdbc.sql("SELECT count(*) FROM (" + InvoiceService.TX_SELECT + " WHERE " + where + ") AS x")
                .params(params).query(Long.class).single();
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 200);
        List<InvoiceService.TransactionView> items = jdbc.sql(InvoiceService.TX_SELECT + " WHERE " + where
                        + " ORDER BY t.id DESC LIMIT " + s + " OFFSET " + (long) p * s)
                .params(params).query(InvoiceService::transaction).list();
        return new PageResult<>(items, total, p, s);
    }

    InvoiceService.TransactionView transaction(long id) {
        return jdbc.sql(InvoiceService.TX_SELECT + " WHERE t.id = ?").param(id).query(InvoiceService::transaction).single();
    }

    /** Distinct invoice codes in the content, upper-cased. Banks add text around it, so it may be anywhere. */
    static Set<String> codes(String content) {
        Set<String> codes = new TreeSet<>();
        Matcher m = CODE.matcher(content == null ? "" : content);
        while (m.find()) {
            codes.add(m.group().toUpperCase(Locale.ROOT));
        }
        return codes;
    }

    // ---------------------------------------------------------------- spec §5

    private void apply(long transactionId, long invoiceId) {
        Long applicationId = jdbc.sql("SELECT application_id FROM invoices WHERE id = ?").param(invoiceId)
                .query().singleRow().get("application_id") instanceof Number n ? n.longValue() : null; // null: a slice-7 charge
        PaymentApp app = applicationId == null ? null : registration.lockForPayment(applicationId);
        Invoice inv = jdbc.sql("""
                        SELECT id, code, student_id, application_id, amount, paid_amount, status FROM invoices WHERE id = ? FOR UPDATE""")
                .param(invoiceId).query(Invoice.class).single();
        BigDecimal amount = jdbc.sql("SELECT amount FROM payment_transactions WHERE id = ?").param(transactionId)
                .query(BigDecimal.class).single();
        Instant now = clock.instant();
        BigDecimal paid = inv.paidAmount().add(amount);
        InvoiceStatus status = inv.status();
        Outcome outcome;
        // Cancelled by the expiry job before any money came, now paid in full at once: a late payment (slice 4 §5).
        // Short of that it stays cancelled and the money goes back, so nothing is left stuck on a dead invoice.
        boolean lapsedUnpaid = inv.status() == InvoiceStatus.CANCELLED && app != null
                && app.status() == ApplicationStatus.EXPIRED && inv.paidAmount().signum() == 0
                && amount.compareTo(inv.amount()) >= 0;
        if (inv.status() == InvoiceStatus.PAID) {
            outcome = new Outcome(TransactionResult.OVERPAID, amount, "Hóa đơn đã thanh toán đủ trước đó");
        } else if (!lapsedUnpaid && (inv.status() == InvoiceStatus.CANCELLED
                || app != null && app.status() == ApplicationStatus.CANCELLED)) {
            outcome = new Outcome(TransactionResult.LATE, amount, "Đơn đã bị hủy, hoàn lại toàn bộ");
        } else if (app == null || !app.late(now)) {
            if (paid.compareTo(inv.amount()) < 0) {
                status = InvoiceStatus.PARTIALLY_PAID;
                outcome = new Outcome(TransactionResult.UNDERPAID, BigDecimal.ZERO, null);
            } else {
                status = InvoiceStatus.PAID;
                if (app != null) {
                    registration.markPaid(app.id());
                }
                BigDecimal excess = paid.subtract(inv.amount());
                outcome = new Outcome(excess.signum() > 0 ? TransactionResult.OVERPAID : TransactionResult.MATCHED,
                        excess, null);
            }
        } else if (paid.compareTo(inv.amount()) < 0) {
            // Late and still short: kept, waiting for the rest.
            status = InvoiceStatus.PARTIALLY_PAID;
            outcome = new Outcome(TransactionResult.LATE, BigDecimal.ZERO, "Trả sau hạn giữ chỗ, chưa đủ");
        } else {
            status = InvoiceStatus.PAID;
            LateOutcome late = registration.settleLate(app.id());
            if (late == LateOutcome.RESTORED) {
                outcome = new Outcome(TransactionResult.LATE, paid.subtract(inv.amount()),
                        "Trả sau hạn giữ chỗ, còn suất nên đơn được khôi phục");
            } else {
                // Every đồng goes back: the invoice bought nothing, so it is cancelled, not paid (BA 5.1 A, slice 11).
                status = InvoiceStatus.CANCELLED;
                invoices.refundAll(inv.id());
                outcome = new Outcome(TransactionResult.LATE, amount, late == LateOutcome.HOLD
                        ? "Trả sau hạn giữ chỗ nhưng đã hết suất, hoàn lại toàn bộ"
                        : "Trả sau hạn giữ chỗ nhưng sinh viên đã có đơn khác trong kỳ, hoàn lại toàn bộ");
            }
        }
        jdbc.sql("UPDATE invoices SET paid_amount = ?, status = ?, paid_at = CASE WHEN ? THEN coalesce(paid_at, ?) END WHERE id = ?")
                .params(paid, status.name(), status == InvoiceStatus.PAID, Timestamp.from(now), inv.id()).update();
        jdbc.sql("UPDATE payment_transactions SET invoice_id = ?, result = ?, refund_due = ?, note = ? WHERE id = ?")
                .params(inv.id(), outcome.result().name(), outcome.refundDue(), outcome.note(), transactionId).update();
        // The money the student reported is here, even when short: what is left can be reported again.
        jdbc.sql("UPDATE payment_reports SET status = 'RECEIVED', decided_at = ? WHERE invoice_id = ? AND status = 'WAITING'")
                .params(Timestamp.from(now), inv.id()).update();
        tell(inv, amount, paid, status, outcome);
    }

    /** Slice 18, BA 7.1 A: what became of this transfer. */
    private void tell(Invoice inv, BigDecimal amount, BigDecimal paid, InvoiceStatus status, Outcome outcome) {
        if (status == InvoiceStatus.PAID && inv.status() != InvoiceStatus.PAID) {
            notifications.inApp(inv.studentId(), "Đã nhận đủ tiền", "Hóa đơn " + inv.code() + " đã thanh toán đủ "
                    + vnd(inv.amount()) + " ₫." + (outcome.refundDue().signum() > 0
                    ? " Khoản thừa " + vnd(outcome.refundDue()) + " ₫ sẽ được hoàn lại." : ""));
        } else if (outcome.refundDue().signum() == 0) { // kept, waiting for the rest
            notifications.inApp(inv.studentId(), "Chuyển khoản còn thiếu", "Đã nhận " + vnd(amount) + " ₫ cho hóa đơn "
                    + inv.code() + ", còn thiếu " + vnd(inv.amount().subtract(paid)) + " ₫.");
        } else {
            notifications.inApp(inv.studentId(), "Khoản chuyển sẽ được hoàn lại", "Đã nhận " + vnd(amount)
                    + " ₫ cho hóa đơn " + inv.code() + ". " + outcome.note() + ".");
        }
    }

    private void note(long transactionId, String note) {
        jdbc.sql("UPDATE payment_transactions SET note = ? WHERE id = ?").params(note, transactionId).update();
    }
}
