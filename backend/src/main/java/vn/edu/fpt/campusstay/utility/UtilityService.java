package vn.edu.fpt.campusstay.utility;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Preview and issue of a utility period (spec slice 8 §5). */
@Service
public class UtilityService {

    public record RoomResultView(long roomId, String buildingCode, String roomNumber, int days, long totalNights,
                                 BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuota, BigDecimal waterQuota,
                                 BigDecimal elecExcess, BigDecimal waterExcess, BigDecimal elecPrice,
                                 BigDecimal waterPrice, BigDecimal elecAmount, BigDecimal waterAmount, BigDecimal total) {}

    public record ShareView(long bookingId, long studentId, String studentCode, String fullName, long nights,
                            BigDecimal amount, Long invoiceId) {}

    private final JdbcClient jdbc;
    private final JdbcTemplate batch;
    private final Clock clock;
    private final SettingsService settings;
    private final UtilityPeriodService periods;
    private final UtilityLoader loader;

    public UtilityService(JdbcClient jdbc, JdbcTemplate batch, Clock clock, SettingsService settings,
                          UtilityPeriodService periods, UtilityLoader loader) {
        this.jdbc = jdbc;
        this.batch = batch;
        this.clock = clock;
        this.settings = settings;
        this.periods = periods;
        this.loader = loader;
    }

    /** Runs the split at today's prices and replaces the previous preview. */
    @Transactional
    public UtilityPeriodService.PeriodView preview(long periodId) {
        UtilityPeriodService.Period p = periods.lock(periodId, true);
        notIssued(p);
        UtilityLoader.Inputs in = inputs(p);
        jdbc.sql("DELETE FROM utility_shares WHERE period_id = ?").param(p.id()).update();
        jdbc.sql("DELETE FROM utility_room_results WHERE period_id = ?").param(p.id()).update();
        List<Object[]> results = new ArrayList<>();
        List<Object[]> shares = new ArrayList<>();
        for (Map.Entry<Long, UtilitySplit.Room> e : in.rooms().entrySet()) {
            UtilitySplit.Room room = e.getValue();
            UtilitySplit.Result r = UtilitySplit.split(room);
            results.add(new Object[]{p.id(), e.getKey(), room.days(), r.totalNights(), room.elecUsed(), room.waterUsed(),
                    r.elecQuota(), r.waterQuota(), r.elecExcess(), r.waterExcess(), room.elecPrice(), room.waterPrice(),
                    r.elecAmount(), r.waterAmount(), r.total()});
            for (UtilitySplit.Share s : r.shares()) {
                shares.add(new Object[]{p.id(), e.getKey(), s.bookingId(), s.studentId(), s.nights(), s.amount()});
            }
        }
        batch.batchUpdate("""
                INSERT INTO utility_room_results (period_id, room_id, days, total_nights, elec_used, water_used, elec_quota,
                    water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", results);
        batch.batchUpdate("""
                INSERT INTO utility_shares (period_id, room_id, booking_id, student_id, nights, amount)
                VALUES (?, ?, ?, ?, ?, ?)""", shares);
        jdbc.sql("UPDATE utility_periods SET status = 'PREVIEWED', preview_hash = ?, previewed_at = ? WHERE id = ?")
                .params(in.hash(), Timestamp.from(clock.instant()), p.id()).update();
        return periods.view(p.id());
    }

    @Transactional(readOnly = true)
    public List<RoomResultView> rooms(long periodId) {
        periods.find(periodId);
        return jdbc.sql("""
                        SELECT rr.room_id, bu.code AS building_code, r.room_number, rr.days, rr.total_nights, rr.elec_used,
                               rr.water_used, rr.elec_quota, rr.water_quota, rr.elec_excess, rr.water_excess, rr.elec_price,
                               rr.water_price, rr.elec_amount, rr.water_amount, rr.total
                        FROM utility_room_results rr JOIN rooms r ON r.id = rr.room_id
                        JOIN buildings bu ON bu.id = r.building_id
                        WHERE rr.period_id = ? ORDER BY bu.code, r.floor, r.room_number""")
                .param(periodId).query(RoomResultView.class).list();
    }

    @Transactional(readOnly = true)
    public List<ShareView> shares(long periodId, long roomId) {
        periods.find(periodId);
        return jdbc.sql("""
                        SELECT sh.booking_id, sh.student_id, s.student_code, s.full_name, sh.nights, sh.amount, sh.invoice_id
                        FROM utility_shares sh JOIN students s ON s.id = sh.student_id
                        WHERE sh.period_id = ? AND sh.room_id = ? ORDER BY sh.booking_id""")
                .params(periodId, roomId).query(ShareView.class).list();
    }

    // ---------------------------------------------------------------- shared

    private UtilityLoader.Inputs inputs(UtilityPeriodService.Period p) {
        UtilityLoader.Inputs in = loader.load(p, settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH),
                settings.getMoney(SettingKey.WATER_PRICE_PER_M3));
        if (!in.missing().isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_READINGS",
                    "Còn " + in.missing().size() + " phòng có người ở chưa nhập chỉ số", Map.of("rooms", in.missing()));
        }
        return in;
    }

    private static void notIssued(UtilityPeriodService.Period p) {
        if (p.status().equals("ISSUED")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_ISSUED", "Kỳ chốt này đã phát hành");
        }
    }
}
