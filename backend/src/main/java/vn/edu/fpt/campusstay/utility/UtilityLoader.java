package vn.edu.fpt.campusstay.utility;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/** Reads what a utility period needs (spec slice 8 §4). */
@Component
class UtilityLoader {

    /** A stay touching the month. {@code out}: the effective check-out, null while still living there. */
    record StayRow(long bookingId, long studentId, long roomId, long termId, LocalDate checkIn, LocalDate checkOut) {}

    private final JdbcClient jdbc;

    UtilityLoader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stays that were ever checked in and overlap the month (ruling 4). A same-bed rollover runs on until its
     * successor's check-in, so a renewer's nights never break between terms (ruling 3); a check-out by hand before
     * the term's end stops the nights there.
     */
    List<StayRow> stays(YearMonth month) {
        return jdbc.sql("""
                        SELECT booking_id, student_id, room_id, term_id, check_in, check_out FROM (
                            SELECT b.id AS booking_id, b.student_id, bs.room_id, b.term_id, b.check_in_date AS check_in,
                                   CASE WHEN nb.check_in_date > b.check_out_date THEN nb.check_in_date
                                        ELSE b.check_out_date END AS check_out
                            FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id
                            LEFT JOIN bookings nb ON b.status = 'CHECKED_OUT' AND nb.previous_booking_id = b.id
                                 AND nb.bed_space_id = b.bed_space_id AND nb.check_in_date IS NOT NULL
                                 AND b.check_out_date >= (SELECT end_date FROM academic_terms t WHERE t.id = b.term_id)
                            WHERE b.check_in_date IS NOT NULL AND b.status IN (""" + BookingStatuses.STAYING_SQL + """
                            , 'CHECKED_OUT', 'TRANSFERRED')
                              AND b.check_in_date < :next) x
                        WHERE check_out IS NULL OR check_out > :first
                        ORDER BY room_id, booking_id""")
                .param("first", month.atDay(1)).param("next", month.plusMonths(1).atDay(1))
                .query(StayRow.class).list();
    }

    /** Room id → nights in the month, rooms with none left out. */
    Map<Long, Long> nightsByRoom(YearMonth month) {
        Map<Long, Long> out = new HashMap<>();
        for (StayRow s : stays(month)) {
            long n = UtilitySplit.nights(s.checkIn(), s.checkOut(), month);
            if (n > 0) {
                out.merge(s.roomId(), n, Long::sum);
            }
        }
        return out;
    }

    record Reading(long roomId, BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev, BigDecimal waterCurr,
                   BigDecimal elecQuota, BigDecimal waterQuota) {}

    /** Every room to split (with a reading), rooms that need one and lack it, and the hash of all of it (ruling 10). */
    record Inputs(SortedMap<Long, UtilitySplit.Room> rooms, List<UtilityPeriodService.RoomRef> missing,
                  Map<Long, Long> stayTerms, String hash) {}

    Inputs load(UtilityPeriodService.Period p, BigDecimal elecPrice, BigDecimal waterPrice) {
        YearMonth month = p.yearMonth();
        StringBuilder canon = new StringBuilder("P|" + month + "|" + elecPrice.toPlainString() + "|"
                + waterPrice.toPlainString() + "\n");
        SortedMap<Long, List<UtilitySplit.Stay>> staysByRoom = new TreeMap<>();
        Map<Long, Long> stayTerms = new HashMap<>();
        for (StayRow s : stays(month)) {
            long n = UtilitySplit.nights(s.checkIn(), s.checkOut(), month);
            if (n > 0) {
                staysByRoom.computeIfAbsent(s.roomId(), k -> new ArrayList<>())
                        .add(new UtilitySplit.Stay(s.bookingId(), s.studentId(), n));
                stayTerms.put(s.bookingId(), s.termId());
                canon.append("S|").append(s.bookingId()).append('|').append(s.studentId()).append('|').append(s.roomId())
                        .append('|').append(s.checkIn()).append('|').append(s.checkOut()).append('|').append(n).append('\n');
            }
        }
        SortedMap<Long, Reading> readings = new TreeMap<>();
        jdbc.sql("""
                        SELECT m.room_id, m.elec_prev, m.elec_curr, m.water_prev, m.water_curr,
                               rt.elec_quota_kwh_per_bed_month AS elec_quota, rt.water_quota_m3_per_bed_month AS water_quota
                        FROM meter_readings m JOIN rooms r ON r.id = m.room_id JOIN room_types rt ON rt.id = r.room_type_id
                        WHERE m.period_id = ?""")
                .param(p.id()).query(Reading.class).list().forEach(r -> readings.put(r.roomId(), r));
        int days = month.lengthOfMonth();
        SortedMap<Long, UtilitySplit.Room> rooms = new TreeMap<>();
        for (Reading r : readings.values()) {
            canon.append("R|").append(r.roomId()).append('|').append(plain(r.elecPrev())).append('|').append(plain(r.elecCurr()))
                    .append('|').append(plain(r.waterPrev())).append('|').append(plain(r.waterCurr())).append('|')
                    .append(plain(r.elecQuota())).append('|').append(plain(r.waterQuota())).append('\n');
            List<UtilitySplit.Stay> st = staysByRoom.getOrDefault(r.roomId(), List.of());
            BigDecimal n = BigDecimal.valueOf(st.stream().mapToLong(UtilitySplit.Stay::nights).sum());
            rooms.put(r.roomId(), new UtilitySplit.Room(r.elecCurr().subtract(r.elecPrev()), r.waterCurr().subtract(r.waterPrev()),
                    r.elecQuota().multiply(n).divide(BigDecimal.valueOf(days), 2, java.math.RoundingMode.HALF_UP),
                    r.waterQuota().multiply(n).divide(BigDecimal.valueOf(days), 2, java.math.RoundingMode.HALF_UP),
                    elecPrice, waterPrice, st));
        }
        List<Long> lacking = staysByRoom.keySet().stream().filter(id -> !readings.containsKey(id)).toList();
        List<UtilityPeriodService.RoomRef> missing = lacking.isEmpty() ? List.of() : jdbc.sql("""
                        SELECT r.id AS room_id, bu.code AS building_code, r.room_number FROM rooms r
                        JOIN buildings bu ON bu.id = r.building_id WHERE r.id IN (:ids) ORDER BY bu.code, r.room_number""")
                .param("ids", lacking).query(UtilityPeriodService.RoomRef.class).list();
        return new Inputs(rooms, missing, stayTerms, sha256(canon.toString()));
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
