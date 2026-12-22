package vn.edu.fpt.campusstay.familyday;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Clears who the guests were GUEST_KEEP_DAYS after the family day; the rows stay for the figures (spec 5.6). */
@Component
class GuestPurgeJob implements DailyJob {

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final AuditService audit;

    GuestPurgeJob(JdbcClient jdbc, SettingsService settings, AuditService audit) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.audit = audit;
    }

    @Override
    public String name() {
        return "GUEST_PURGE";
    }

    @Override
    public List<String> run(LocalDate day) {
        Map<Long, Integer> perDay = new TreeMap<>();
        jdbc.sql("""
                        UPDATE family_day_guests g SET full_name = NULL, relationship = NULL, birth_year = NULL
                        FROM family_day_registrations r JOIN family_days d ON d.id = r.family_day_id
                        WHERE r.id = g.registration_id AND g.full_name IS NOT NULL AND d.held_on <= ?
                        RETURNING d.id""")
                .param(day.minusDays(settings.getInt(SettingKey.GUEST_KEEP_DAYS))).query(Long.class).list()
                .forEach(id -> perDay.merge(id, 1, Integer::sum));
        perDay.forEach((id, guests) -> audit.record("GUEST_PURGE", AuditTarget.familyDay(id), null, Map.of("guests", guests), null));
        return perDay.isEmpty() ? List.of() : List.of("Xóa tên " + perDay.values().stream().mapToInt(Integer::intValue).sum() + " người thân quá hạn giữ");
    }
}
