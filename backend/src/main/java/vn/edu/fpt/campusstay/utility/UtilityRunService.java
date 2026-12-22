package vn.edu.fpt.campusstay.utility;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** The utility run of a term (lát 24 spec §5): OPEN → PREVIEWED → ISSUED, once the term's last month has ended. */
@Service
public class UtilityRunService {

    record Run(long id, long termId, String termName, List<YearMonth> months, String status, String previewHash) {}

    /** Summary figures come from the last preview; zero before one. {@code months}: the 1st of each month of the term. */
    public record RunView(long id, long termId, String termName, List<LocalDate> months, String status, String splitMode,
                          BigDecimal elecPrice, BigDecimal waterPrice, Instant previewedAt, Instant issuedAt,
                          BigDecimal totalAmount, long roomsOver, long invoiceCount,
                          List<UtilityPeriodService.RoomRef> emptyRoomsWithUsage) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final UtilityPeriodService periods;

    public UtilityRunService(JdbcClient jdbc, Clock clock, UtilityPeriodService periods) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.periods = periods;
    }

    @Transactional
    public RunView create(long termId) {
        UtilityPeriodService.TermRow term = periods.terms().stream().filter(t -> t.id() == termId).findFirst()
                .orElseThrow(BusinessException::notFound);
        List<YearMonth> months = months(termId);
        if (months.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_HAS_NO_MONTH",
                    "Kỳ " + term.name() + " không có tháng nào để tính điện nước");
        }
        YearMonth last = months.getLast();
        if (today().isBefore(last.plusMonths(1).atDay(1))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_ENDED",
                    "Tháng cuối của kỳ " + term.name() + " (" + last.format(UtilityPeriodService.MONTH)
                            + ") chưa kết thúc, chưa tính điện nước được");
        }
        Long id = jdbc.sql("""
                        INSERT INTO utility_runs (term_id, status, created_by, created_at) VALUES (?, 'OPEN', ?, ?)
                        ON CONFLICT (term_id) DO NOTHING RETURNING id""")
                .params(termId, CurrentUser.id(), Timestamp.from(clock.instant())).query(Long.class).optional()
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "RUN_EXISTS",
                        "Kỳ " + term.name() + " đã có đợt tính điện nước"));
        return view(id);
    }

    @Transactional(readOnly = true)
    public List<RunView> list() {
        return jdbc.sql("""
                        SELECT r.id FROM utility_runs r JOIN academic_terms t ON t.id = r.term_id ORDER BY t.start_date DESC""")
                .query(Long.class).list().stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public RunView get(long id) {
        find(id);
        return view(id);
    }

    /** The term's months (spec §4.1). */
    List<YearMonth> months(long termId) {
        List<UtilityPeriodService.TermRow> terms = periods.terms();
        UtilityPeriodService.TermRow t = terms.stream().filter(x -> x.id() == termId).findFirst().orElseThrow();
        return TermMonths.of(new TermMonths.Span(t.id(), t.startDate(), t.endDate()), UtilityPeriodService.spans(terms));
    }

    Run find(long id) {
        return row(id, "");
    }

    /** The run row FOR UPDATE, then its months' periods in month order (plan ruling 5). */
    Run lock(long id) {
        Run run = row(id, " FOR UPDATE OF r");
        if (!run.months().isEmpty()) {
            periods.lockMonths(run.months());
        }
        return run;
    }

    private Run row(long id, String lock) {
        record Head(long id, long termId, String termName, String status, String previewHash) {}
        Head h = jdbc.sql("""
                        SELECT r.id, r.term_id, t.name AS term_name, r.status, r.preview_hash
                        FROM utility_runs r JOIN academic_terms t ON t.id = r.term_id WHERE r.id = ?""" + lock)
                .param(id).query(Head.class).optional().orElseThrow(BusinessException::notFound);
        return new Run(h.id(), h.termId(), h.termName(), months(h.termId()), h.status(), h.previewHash());
    }

    /**
     * Terms whose last month has ended, that someone ever lived in, and that have no issued run (plan ruling 6), by
     * start date.
     */
    @Transactional(readOnly = true)
    public List<String> unissuedTerms(LocalDate today) {
        return jdbc.sql("""
                        SELECT t.id FROM academic_terms t
                        WHERE EXISTS (SELECT 1 FROM bookings b WHERE b.term_id = t.id AND b.check_in_date IS NOT NULL)
                          AND NOT EXISTS (SELECT 1 FROM utility_runs r WHERE r.term_id = t.id AND r.status = 'ISSUED')
                        ORDER BY t.start_date""").query(Long.class).list().stream()
                .filter(id -> {
                    List<YearMonth> m = months(id);
                    return !m.isEmpty() && !today.isBefore(m.getLast().plusMonths(1).atDay(1));
                })
                .map(id -> jdbc.sql("SELECT name FROM academic_terms WHERE id = ?").param(id).query(String.class).single())
                .toList();
    }

    /** The student left a bed in a term whose electricity and water is not billed yet; a term without months never is. */
    @Transactional(readOnly = true)
    public boolean owesRun(long studentId) {
        return jdbc.sql("""
                        SELECT DISTINCT b.term_id FROM bookings b
                        WHERE b.student_id = ? AND b.check_in_date IS NOT NULL AND b.status IN ('CHECKED_OUT', 'TRANSFERRED')
                          AND NOT EXISTS (SELECT 1 FROM utility_runs r WHERE r.term_id = b.term_id AND r.status = 'ISSUED')""")
                .param(studentId).query(Long.class).list().stream().anyMatch(id -> !months(id).isEmpty());
    }

    RunView view(long id) {
        record Head(long id, long termId, String termName, String status, String splitMode, BigDecimal elecPrice,
                    BigDecimal waterPrice, Timestamp previewedAt, Timestamp issuedAt) {}
        Head h = jdbc.sql("""
                        SELECT r.id, r.term_id, t.name AS term_name, r.status, r.split_mode, r.elec_price, r.water_price,
                               r.previewed_at, r.issued_at
                        FROM utility_runs r JOIN academic_terms t ON t.id = r.term_id WHERE r.id = ?""")
                .param(id).query(Head.class).single();
        BigDecimal total = jdbc.sql("SELECT coalesce(sum(amount), 0) FROM utility_shares WHERE run_id = ?")
                .param(id).query(BigDecimal.class).single();
        long over = jdbc.sql("SELECT count(*) FROM utility_room_results WHERE run_id = ? AND total_nights > 0 AND total > 0")
                .param(id).query(Long.class).single();
        long invoices = jdbc.sql("""
                        SELECT count(*) FROM (SELECT student_id FROM utility_shares WHERE run_id = ?
                                              GROUP BY student_id HAVING sum(amount) > 0) x""")
                .param(id).query(Long.class).single();
        List<UtilityPeriodService.RoomRef> empty = jdbc.sql("""
                        SELECT rr.room_id, bu.code AS building_code, r.room_number FROM utility_room_results rr
                        JOIN rooms r ON r.id = rr.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE rr.run_id = ? AND rr.total_nights = 0 AND (rr.elec_used > 0 OR rr.water_used > 0)
                        ORDER BY bu.code, length(r.room_number), r.room_number""").param(id).query(UtilityPeriodService.RoomRef.class).list();
        return new RunView(h.id(), h.termId(), h.termName(), months(h.termId()).stream().map(m -> m.atDay(1)).toList(),
                h.status(), h.splitMode(), h.elecPrice(), h.waterPrice(),
                h.previewedAt() == null ? null : h.previewedAt().toInstant(),
                h.issuedAt() == null ? null : h.issuedAt().toInstant(), total, over, invoices, empty);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }
}
