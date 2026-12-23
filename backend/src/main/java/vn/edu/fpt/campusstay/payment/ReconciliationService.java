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
import vn.edu.fpt.campusstay.payment.StatementMatcher.Difference;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Kind;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Recorded;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The bank statement against the transfers recorded here (spec 2026-12-23 doi-soat-ngan-hang). It only points at the
 * differences: money changes when the accountant records a missing transfer, through {@link PaymentService}.
 *
 * <p>Locks: item → bank reference → application → invoice.
 */
@Service
public class ReconciliationService {

    /**
     * {@code firstDay}, {@code lastDay}: the days of money in found in the file, null when there was none.
     * {@code ownMatched}: matched transfers that whoever compared had recorded by hand.
     */
    public record Run(long id, LocalDate fromDay, LocalDate toDay, String fileName, LocalDate firstDay, LocalDate lastDay,
                      int matched, int ownMatched, int outgoing, int outside, long missing, long notInBank, long amountDiffers, long open,
                      String createdBy, Instant createdAt) {}

    /** {@code own}: the reader recorded this transfer by hand, so someone else closes it. */
    public record Item(long id, String kind, String status, LocalDate day, LocalDate bankDay, String bankReference,
                       BigDecimal bankAmount, String bankContent, InvoiceService.TransactionView transaction, String recordedBy,
                       boolean own, Long suggestedInvoiceId, String suggestedInvoiceCode, String note, String decidedBy,
                       Instant decidedAt) {}

    public record Detail(Run run, List<Item> items) {}

    private record ItemRow(long id, String kind, String status, LocalDate day, LocalDate bankDay, String bankReference,
                           BigDecimal bankAmount, String bankContent, Long transactionId, String recordedBy, boolean own,
                           String note, String decidedBy, Instant decidedAt) {}

    private record RecordedRow(long id, LocalDate day, String reference, BigDecimal amount, String content) {}

    private record InvoiceRef(long id, String code) {}

    /** What makes a difference the same one in a later comparison. */
    private record Key(String kind, Long transactionId, LocalDate day, String reference, BigDecimal amount, String content) {}

    private record Closed(String kind, Long transactionId, LocalDate bankDay, String bankReference, BigDecimal bankAmount,
                          String bankContent, String note, long decidedBy, Instant decidedAt) {

        Key key() {
            return new Key(kind, transactionId, bankDay, bankReference, bankAmount, bankContent);
        }
    }

    private static final int MAX_DAYS = 366;

    private static final String RUN = """
            SELECT r.id, r.from_day, r.to_day, r.file_name, r.first_day, r.last_day, r.matched, r.own_matched, r.outgoing, r.outside,
                   count(i.id) FILTER (WHERE i.kind = 'MISSING') AS missing,
                   count(i.id) FILTER (WHERE i.kind = 'NOT_IN_BANK') AS not_in_bank,
                   count(i.id) FILTER (WHERE i.kind = 'AMOUNT_DIFFERS') AS amount_differs,
                   count(i.id) FILTER (WHERE i.status = 'OPEN') AS open, u.email AS created_by, r.created_at
            FROM bank_reconciliations r JOIN users u ON u.id = r.created_by
            LEFT JOIN bank_reconciliation_items i ON i.reconciliation_id = r.id
            """;

    // matched_by of a MANUAL transfer is who typed it in; once SePay confirms it, the gateway is no longer MANUAL.
    private static final String ITEM = """
            SELECT i.id, i.kind, i.status, i.day, i.bank_day, i.bank_reference, i.bank_amount, i.bank_content, i.transaction_id,
                   m.email AS recorded_by, i.kind <> 'MISSING' AND coalesce(m.id = :me, FALSE) AS own, i.note,
                   d.email AS decided_by, i.decided_at
            FROM bank_reconciliation_items i
            LEFT JOIN payment_transactions t ON t.id = i.transaction_id
            LEFT JOIN users m ON m.id = t.matched_by AND t.gateway = 'MANUAL'
            LEFT JOIN users d ON d.id = i.decided_by
            """;

    private final JdbcClient jdbc;
    private final Clock clock;
    private final PaymentService payments;
    private final AuditService audit;

    public ReconciliationService(JdbcClient jdbc, Clock clock, PaymentService payments, AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.payments = payments;
        this.audit = audit;
    }

    @Transactional
    public Detail compare(String fileName, byte[] file, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || to.isAfter(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE))
                || !to.isBefore(from.plusDays(MAX_DAYS))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_RANGE",
                    "Khoảng ngày phải từ trước tới sau, không quá hôm nay và không dài quá " + MAX_DAYS + " ngày");
        }
        BankStatement statement = BankStatement.read(fileName, file);
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended('bank-reconciliation', 0))").query((rs, i) -> 1).list();
        // Before reading the transfers: waits for a recording under way, whose transfer is then seen below.
        jdbc.sql("UPDATE bank_reconciliation_items SET status = 'REPLACED' WHERE status = 'OPEN' AND day BETWEEN ? AND ?")
                .params(from, to).update();
        StatementMatcher.Result result = StatementMatcher.match(statement.lines(), recorded(statement, from, to), from, to);

        List<LocalDate> days = statement.lines().stream().map(BankStatement.Line::day).sorted().toList();
        String name = fileName.length() > 200 ? fileName.substring(fileName.length() - 200) : fileName;
        int own = jdbc.sql("SELECT count(*) FROM payment_transactions WHERE id = ANY (?) AND gateway = 'MANUAL' AND matched_by = ?")
                .params(result.matched().toArray(Long[]::new), CurrentUser.id()).query(Integer.class).single();
        long id = jdbc.sql("""
                        INSERT INTO bank_reconciliations (from_day, to_day, file_name, first_day, last_day, matched, own_matched,
                            outgoing, outside, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(from, to, name, days.isEmpty() ? null : days.getFirst(), days.isEmpty() ? null : days.getLast(),
                        result.matched().size(), own, statement.outgoing(), result.outside(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        save(id, result.differences(), from, to);
        Run run = run(id);
        audit.record("RECONCILIATION_UPLOAD", AuditTarget.reconciliation(id), null, run, null);
        return new Detail(run, items(id));
    }

    /** Those of the range, a day more on each side, and any the statement names by reference whatever their day. */
    private List<Recorded> recorded(BankStatement statement, LocalDate from, LocalDate to) {
        String[] references = statement.lines().stream().map(BankStatement.Line::reference).filter(Objects::nonNull)
                .distinct().toArray(String[]::new);
        return jdbc.sql("""
                        SELECT t.id, CAST(t.received_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) AS day, t.amount, t.content,
                               CASE WHEN t.gateway = 'MANUAL' THEN t.gateway_tx_id
                                    ELSE nullif(upper(replace(t.raw ->> 'referenceCode', ' ', '')), '') END AS reference
                        FROM payment_transactions t
                        WHERE t.received_at >= :from AND t.received_at < :to
                           OR t.gateway = 'MANUAL' AND t.gateway_tx_id = ANY (:refs)
                           OR upper(replace(t.raw ->> 'referenceCode', ' ', '')) = ANY (:refs)
                        ORDER BY t.id""")
                .param("from", dayStart(from.minusDays(1))).param("to", dayStart(to.plusDays(2))).param("refs", references)
                .query(RecordedRow.class).list().stream()
                .map(r -> new Recorded(r.id(), r.day(), r.reference(), r.amount(), PaymentService.codes(r.content()))).toList();
    }

    /** A difference someone already explained stays closed, unless two of this comparison look the same. */
    private void save(long id, List<Difference> differences, LocalDate from, LocalDate to) {
        // A pair may straddle midnight at the edge of the range: another range then holds it under its other day.
        Long[] pairs = differences.stream().filter(d -> d.line() != null && d.recorded() != null).map(d -> d.recorded().id())
                .toArray(Long[]::new);
        jdbc.sql("UPDATE bank_reconciliation_items SET status = 'REPLACED' WHERE status = 'OPEN' AND transaction_id = ANY (?)")
                .param(pairs).update();
        Map<Key, Closed> closed = jdbc.sql("""
                        SELECT kind, transaction_id, bank_day, bank_reference, bank_amount, bank_content, note, decided_by, decided_at
                        FROM bank_reconciliation_items WHERE status = 'CLOSED' AND (day BETWEEN ? AND ? OR transaction_id = ANY (?)) ORDER BY id""")
                .params(from, to, pairs).query(Closed.class).list().stream()
                .collect(Collectors.toMap(Closed::key, Function.identity(), (a, b) -> b));
        Map<Key, Long> alike = differences.stream().collect(Collectors.groupingBy(ReconciliationService::key, Collectors.counting()));
        for (Difference d : differences) {
            Key key = key(d);
            Closed before = alike.get(key) == 1 ? closed.get(key) : null;
            LocalDate day = d.line() == null || d.line().day().isBefore(from) || d.line().day().isAfter(to)
                    ? d.recorded().day() : d.line().day();
            jdbc.sql("""
                            INSERT INTO bank_reconciliation_items (reconciliation_id, kind, status, day, bank_day, bank_reference,
                                bank_amount, bank_content, transaction_id, note, decided_by, decided_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(id, key.kind(), before == null ? "OPEN" : "CLOSED", day, key.day(), key.reference(), key.amount(),
                            key.content(), key.transactionId(), before == null ? null : before.note(),
                            before == null ? null : before.decidedBy(), before == null ? null : Timestamp.from(before.decidedAt()))
                    .update();
        }
    }

    private static Key key(Difference d) {
        BankStatement.Line l = d.line();
        Long tx = d.recorded() == null ? null : d.recorded().id();
        return l == null ? new Key(d.kind().name(), tx, null, null, null, null)
                : new Key(d.kind().name(), tx, l.day(), l.reference(), l.amount(), l.content());
    }

    @Transactional(readOnly = true)
    public List<Run> list() {
        // shortcut: the latest 100, page it when someone needs older ones
        return jdbc.sql(RUN + " GROUP BY r.id, u.email ORDER BY r.id DESC LIMIT 100").query(Run.class).list();
    }

    @Transactional(readOnly = true)
    public Detail get(long id) {
        return new Detail(run(id), items(id));
    }

    /** A transfer on the statement that never reached the system, applied to its invoice like any other. */
    @Transactional
    public Item record(long itemId, long invoiceId) {
        ItemRow item = lockOpen(itemId);
        if (!item.kind().equals(Kind.MISSING.name())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_MISSING", "Khoản này đã có trong hệ thống");
        }
        if (item.bankReference() == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_REFERENCE",
                    "Dòng sao kê không có mã giao dịch nên không ghi vào hóa đơn được");
        }
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM invoices WHERE id = ?)").param(invoiceId).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn");
        }
        payments.lockReference(item.bankReference());
        payments.lockReference(jdbc.sql("SELECT code FROM invoices WHERE id = ?").param(invoiceId).query(String.class).single());
        // SePay may have brought it since the comparison, under another reference.
        if (jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM payment_transactions t
                            JOIN bank_reconciliation_items i ON i.id = ? JOIN bank_reconciliations r ON r.id = i.reconciliation_id
                            WHERE t.gateway <> 'MANUAL' AND t.invoice_id = ? AND t.amount = i.bank_amount AND t.created_at > r.created_at
                              AND abs(CAST(t.received_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) - i.bank_day) <= 1)""")
                .params(itemId, invoiceId).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "COMPARE_AGAIN",
                    "Sau lần đối soát này hệ thống vừa nhận một khoản cùng số tiền cho hóa đơn này. Hãy đối soát lại");
        }
        InvoiceService.TransactionView tx = payments.recordByHand(item.bankReference(), item.bankAmount(), item.bankContent(),
                dayStart(item.bankDay()), invoiceId);
        jdbc.sql("UPDATE bank_reconciliation_items SET status = 'RECORDED', transaction_id = ?, decided_by = ?, decided_at = ? WHERE id = ?")
                .params(tx.id(), CurrentUser.id(), Timestamp.from(clock.instant()), itemId).update();
        audit.record("TRANSACTION_RECORD", AuditTarget.transaction(tx.id()), null, Map.of("invoiceId", invoiceId,
                "amount", tx.amount(), "reference", item.bankReference(), "receivedOn", item.bankDay().toString(),
                "result", tx.result(), "reconciliationItemId", itemId), null);
        return item(itemId);
    }

    @Transactional
    public Item close(long itemId, String note) {
        ItemRow item = lockOpen(itemId);
        if (item.own()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "OWN_RECORD",
                    "Bạn đã ghi tay giao dịch này nên người khác phải kiểm tra và đóng");
        }
        jdbc.sql("UPDATE bank_reconciliation_items SET status = 'CLOSED', note = ?, decided_by = ?, decided_at = ? WHERE id = ?")
                .params(note, CurrentUser.id(), Timestamp.from(clock.instant()), itemId).update();
        Map<String, Object> what = new HashMap<>();
        what.put("itemId", itemId);
        what.put("kind", item.kind());
        what.put("bankReference", item.bankReference());
        what.put("bankAmount", item.bankAmount());
        what.put("transactionId", item.transactionId());
        long run = jdbc.sql("SELECT reconciliation_id FROM bank_reconciliation_items WHERE id = ?").param(itemId).query(Long.class).single();
        audit.record("RECONCILIATION_CLOSE", AuditTarget.reconciliation(run), null, what, note);
        return item(itemId);
    }

    // ---------------------------------------------------------------- helpers

    private ItemRow lockOpen(long itemId) {
        String status = jdbc.sql("SELECT status FROM bank_reconciliation_items WHERE id = ? FOR UPDATE").param(itemId)
                .query(String.class).optional().orElseThrow(BusinessException::notFound);
        if (!status.equals("OPEN")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_DECIDED", status.equals("REPLACED")
                    ? "Đã có lần đối soát mới hơn cho ngày này. Hãy xem ở lần mới nhất" : "Chỗ lệch này đã được xử lý");
        }
        return jdbc.sql(ITEM + " WHERE i.id = :id").param("me", CurrentUser.id()).param("id", itemId).query(ItemRow.class).single();
    }

    private Run run(long id) {
        return jdbc.sql(RUN + " WHERE r.id = ? GROUP BY r.id, u.email").param(id).query(Run.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    private List<Item> items(long run) {
        return views(jdbc.sql(ITEM + " WHERE i.reconciliation_id = :run ORDER BY i.id").param("me", CurrentUser.id())
                .param("run", run).query(ItemRow.class).list());
    }

    private Item item(long id) {
        return views(jdbc.sql(ITEM + " WHERE i.id = :id").param("me", CurrentUser.id()).param("id", id).query(ItemRow.class).list()).getFirst();
    }

    private List<Item> views(List<ItemRow> rows) {
        Map<Long, InvoiceService.TransactionView> transactions = jdbc.sql(InvoiceService.TX_SELECT + " WHERE t.id = ANY (?)")
                .param(rows.stream().map(ItemRow::transactionId).filter(Objects::nonNull).toArray(Long[]::new))
                .query(InvoiceService::transaction).list().stream()
                .collect(Collectors.toMap(InvoiceService.TransactionView::id, Function.identity()));
        Map<String, Long> invoices = jdbc.sql("SELECT id, code FROM invoices WHERE code = ANY (?)")
                .param(rows.stream().map(ReconciliationService::named).filter(Objects::nonNull).distinct().toArray(String[]::new))
                .query(InvoiceRef.class).list().stream().collect(Collectors.toMap(InvoiceRef::code, InvoiceRef::id));
        return rows.stream().map(r -> {
            Long suggested = invoices.get(named(r));
            return new Item(r.id(), r.kind(), r.status(), r.day(), r.bankDay(), r.bankReference(), r.bankAmount(), r.bankContent(),
                    transactions.get(r.transactionId()), r.recordedBy(), r.own(), suggested, suggested == null ? null : named(r),
                    r.note(), r.decidedBy(), r.decidedAt());
        }).toList();
    }

    /** The one invoice code an open missing transfer names. */
    private static String named(ItemRow r) {
        Set<String> codes = r.kind().equals(Kind.MISSING.name()) && r.status().equals("OPEN")
                ? PaymentService.codes(r.bankContent()) : Set.of();
        return codes.size() == 1 ? codes.iterator().next() : null;
    }

    private static Timestamp dayStart(LocalDate day) {
        return Timestamp.from(day.atStartOfDay(ClockConfig.ZONE).toInstant());
    }
}
