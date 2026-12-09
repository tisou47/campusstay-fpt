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

/** Monthly utility periods (spec slice 8 §3.1): OPEN → PREVIEWED → ISSUED. */
@Service
public class UtilityPeriodService {

    static final java.time.format.DateTimeFormatter MONTH = java.time.format.DateTimeFormatter.ofPattern("MM/yyyy");

    record Period(long id, LocalDate month, String status, String previewHash) {
        YearMonth yearMonth() {
            return YearMonth.from(month);
        }
    }

    public record RoomRef(long roomId, String buildingCode, String roomNumber) {}

    /** Summary figures come from the last preview; zero before one. */
    public record PeriodView(long id, LocalDate month, String status, BigDecimal elecPrice, BigDecimal waterPrice,
                             Instant previewedAt, Instant issuedAt, BigDecimal totalAmount, long roomsOver,
                             long invoiceCount, List<RoomRef> emptyRoomsWithUsage) {}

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
                        "Tháng " + YearMonth.from(month).format(MONTH) + " đã có kỳ chốt"));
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
        return jdbc.sql("SELECT id, month, status, preview_hash FROM utility_periods WHERE id = ?").param(id)
                .query(Period.class).optional().orElseThrow(BusinessException::notFound);
    }

    /** Readings take a share lock, preview and issue an update lock: issuing never races a reading. */
    Period lock(long id, boolean update) {
        return jdbc.sql("SELECT id, month, status, preview_hash FROM utility_periods WHERE id = ?"
                        + (update ? " FOR UPDATE" : " FOR SHARE")).param(id)
                .query(Period.class).optional().orElseThrow(BusinessException::notFound);
    }

    PeriodView view(long id) {
        record Head(long id, LocalDate month, String status, BigDecimal elecPrice, BigDecimal waterPrice,
                    Timestamp previewedAt, Timestamp issuedAt) {}
        Head h = jdbc.sql("""
                        SELECT id, month, status, elec_price, water_price, previewed_at, issued_at
                        FROM utility_periods WHERE id = ?""").param(id).query(Head.class).single();
        BigDecimal total = jdbc.sql("SELECT coalesce(sum(amount), 0) FROM utility_shares WHERE period_id = ?")
                .param(id).query(BigDecimal.class).single();
        long over = jdbc.sql("SELECT count(*) FROM utility_room_results WHERE period_id = ? AND total_nights > 0 AND total > 0")
                .param(id).query(Long.class).single();
        long invoices = jdbc.sql("""
                        SELECT count(*) FROM (SELECT student_id FROM utility_shares WHERE period_id = ?
                                              GROUP BY student_id HAVING sum(amount) > 0) x""")
                .param(id).query(Long.class).single();
        List<RoomRef> empty = jdbc.sql("""
                        SELECT rr.room_id, bu.code AS building_code, r.room_number FROM utility_room_results rr
                        JOIN rooms r ON r.id = rr.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE rr.period_id = ? AND rr.total_nights = 0 AND (rr.elec_used > 0 OR rr.water_used > 0)
                        ORDER BY bu.code, r.room_number""").param(id).query(RoomRef.class).list();
        return new PeriodView(h.id(), h.month(), h.status(), h.elecPrice(), h.waterPrice(),
                h.previewedAt() == null ? null : h.previewedAt().toInstant(),
                h.issuedAt() == null ? null : h.issuedAt().toInstant(), total, over, invoices, empty);
    }
}
