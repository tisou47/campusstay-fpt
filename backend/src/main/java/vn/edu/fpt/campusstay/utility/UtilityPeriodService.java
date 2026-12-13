package vn.edu.fpt.campusstay.utility;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/**
 * Monthly reading periods (spec slice 8 §3.1, lát 24): a month is OPEN for readings until it is locked. ISSUED only
 * marks months issued the old monthly way, before lát 24.
 */
@Service
public class UtilityPeriodService {

    static final java.time.format.DateTimeFormatter MONTH = java.time.format.DateTimeFormatter.ofPattern("MM/yyyy");

    record Period(long id, LocalDate month, String status) {
        YearMonth yearMonth() {
            return YearMonth.from(month);
        }
    }

    public record RoomRef(long roomId, String buildingCode, String roomNumber) {}

    /** {@code termName}: the term the month belongs to (lát 24 spec §4.1), null for none. */
    public record PeriodView(long id, LocalDate month, String status, String termName, boolean locked) {}

    record TermRow(long id, String name, LocalDate startDate, LocalDate endDate) {}

    private final JdbcClient jdbc;
    private final Clock clock;

    public UtilityPeriodService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public PeriodView create(LocalDate anyDay) {
        LocalDate month = anyDay.withDayOfMonth(1);
        if (LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE).isBefore(month.plusMonths(1))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MONTH_NOT_ENDED",
                    "Tháng " + YearMonth.from(month).format(MONTH) + " chưa kết thúc, chưa chốt được");
        }
        Long id = jdbc.sql("""
                        INSERT INTO utility_periods (month, status, created_by, created_at) VALUES (?, 'OPEN', ?, ?)
                        ON CONFLICT (month) DO NOTHING RETURNING id""")
                .params(month, CurrentUser.id(), Timestamp.from(clock.instant())).query(Long.class).optional()
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "PERIOD_EXISTS",
                        "Tháng " + YearMonth.from(month).format(MONTH) + " đã được mở"));
        return view(id);
    }

    @Transactional(readOnly = true)
    public List<PeriodView> list() {
        return jdbc.sql("SELECT id FROM utility_periods ORDER BY month DESC").query(Long.class).list().stream()
                .map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public PeriodView get(long id) {
        find(id);
        return view(id);
    }

    Period find(long id) {
        return jdbc.sql("SELECT id, month, status FROM utility_periods WHERE id = ?").param(id)
                .query(Period.class).optional().orElseThrow(BusinessException::notFound);
    }

    /** Readings take a share lock, preview and issue an update lock: issuing never races a reading. */
    Period lock(long id, boolean update) {
        return jdbc.sql("SELECT id, month, status FROM utility_periods WHERE id = ?"
                        + (update ? " FOR UPDATE" : " FOR SHARE")).param(id)
                .query(Period.class).optional().orElseThrow(BusinessException::notFound);
    }

    /** The months' periods that exist, locked FOR UPDATE in month order. */
    void lockMonths(List<YearMonth> months) {
        jdbc.sql("SELECT id FROM utility_periods WHERE month IN (:months) ORDER BY month FOR UPDATE")
                .param("months", months.stream().map(m -> m.atDay(1)).toList()).query(Long.class).list();
    }

    List<TermRow> terms() {
        return jdbc.sql("SELECT id, name, start_date, end_date FROM academic_terms ORDER BY start_date")
                .query(TermRow.class).list();
    }

    static List<TermMonths.Span> spans(List<TermRow> terms) {
        return terms.stream().map(t -> new TermMonths.Span(t.id(), t.startDate(), t.endDate())).toList();
    }

    Optional<TermRow> termOf(YearMonth month) {
        List<TermRow> terms = terms();
        return TermMonths.termOf(month, spans(terms)).flatMap(id -> terms.stream().filter(t -> t.id() == id).findFirst());
    }

    /**
     * Why the month's readings can no longer change (plan ruling 4), empty while they can: the month was issued the old
     * monthly way, or its term's run is issued.
     */
    Optional<String> lockedBy(Period p) {
        if (p.status().equals("ISSUED")) {
            return Optional.of("Tháng " + p.yearMonth().format(MONTH) + " đã phát hành, không sửa chỉ số được");
        }
        return termOf(p.yearMonth()).filter(t -> jdbc.sql("SELECT EXISTS (SELECT 1 FROM utility_runs WHERE term_id = ? AND status = 'ISSUED')")
                        .param(t.id()).query(Boolean.class).single())
                .map(t -> "Điện nước kỳ " + t.name() + " đã phát hành, không sửa chỉ số tháng "
                        + p.yearMonth().format(MONTH) + " được");
    }

    PeriodView view(long id) {
        Period p = find(id);
        return new PeriodView(p.id(), p.month(), p.status(), termOf(p.yearMonth()).map(TermRow::name).orElse(null),
                lockedBy(p).isPresent());
    }
}
