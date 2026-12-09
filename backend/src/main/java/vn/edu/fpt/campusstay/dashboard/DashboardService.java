package vn.edu.fpt.campusstay.dashboard;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.registration.ApplicationStatus;
import vn.edu.fpt.campusstay.registration.QuotaService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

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
    private final SettingsService settings;

    public DashboardService(JdbcClient jdbc, Clock clock, QuotaService quota, StayService stays, SettingsService settings) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.quota = quota;
        this.stays = stays;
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
                               count(*) FILTER (WHERE bs.status = 'ACTIVE' AND bk.status = 'CHECKED_IN') AS checked_in,
                               count(*) FILTER (WHERE bs.status = 'ACTIVE' AND bk.status = 'ASSIGNED') AS assigned,
                               count(*) FILTER (WHERE bs.status = 'MAINTENANCE') AS maintenance,
                               count(*) FILTER (WHERE bs.status = 'STAFF_ONLY') AS staff_only
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        JOIN room_types rt ON rt.id = r.room_type_id
                        LEFT JOIN bookings bk ON bk.bed_space_id = bs.id AND bk.term_id = :term
                             AND bk.status IN ('ASSIGNED', 'CHECKED_IN')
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
                .filter(u -> !today.isBefore(u.booking().startDate().minusDays(early)) && !today.isAfter(u.deadline())).toList();
        LocalDate lastMonth = YearMonth.from(today).minusMonths(1).atDay(1);
        boolean utilityPending = !jdbc.sql("SELECT EXISTS (SELECT 1 FROM utility_periods WHERE month = ? AND status = 'ISSUED')")
                .param(lastMonth).query(Boolean.class).single();
        record Waiting(long termId, long n) {}
        List<Waiting> waiting = jdbc.sql("""
                        SELECT a.term_id, count(*) AS n FROM room_applications a JOIN academic_terms t ON t.id = a.term_id
                        WHERE a.status = 'PAID_WAITING_ALLOCATION' AND t.renewal_close_at < ? GROUP BY a.term_id ORDER BY a.term_id""")
                .param(now).query(Waiting.class).list();
        long overdue = jdbc.sql("SELECT count(*) FROM invoices WHERE status IN ('UNPAID', 'PARTIALLY_PAID') AND due_at < ?")
                .param(now).query(Long.class).single();
        String month = String.format("%02d/%d", lastMonth.getMonthValue(), lastMonth.getYear());
        return List.of(
                new TodoItem("UPCOMING_NO_SHOW", "Sắp no-show (chưa nhận phòng)", upcoming.size(), "/front-desk?tab=no-show"),
                new TodoItem("FORCED_CHECKOUT", "Cần check-out bắt buộc", stays.forcedCheckouts().size(), "/front-desk?tab=forced"),
                new TodoItem("CHECK_IN_TODAY", "Chờ nhận phòng hôm nay", arriving.size(), arriving.isEmpty() ? "/front-desk"
                        : "/terms/" + arriving.getFirst().booking().termId() + "?tab=occupancy"),
                new TodoItem("UTILITY_UNISSUED", "Kỳ chốt điện nước tháng " + month + " chưa phát hành", utilityPending ? 1 : 0,
                        "/utility-periods"),
                new TodoItem("WAITING_ALLOCATION", "Đơn đã trả tiền chờ xếp phòng (đợt gia hạn đã đóng)",
                        waiting.stream().mapToLong(Waiting::n).sum(),
                        waiting.isEmpty() ? "/terms" : "/terms/" + waiting.getFirst().termId() + "?tab=allocation"),
                new TodoItem("OVERDUE_INVOICES", "Hóa đơn quá hạn", overdue, "/debts?overdue=true"));
    }
}
