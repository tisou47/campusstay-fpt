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

/** Reads what a term's utility run needs (lát 24 spec §4): usage of its months, nights in its months, quotas. */
@Component
class UtilityLoader {

    /** A stay touching the range. {@code checkOut}: the effective check-out, null while still living there. */
    record StayRow(long bookingId, long studentId, long roomId, long termId, LocalDate checkIn, LocalDate checkOut) {}

    /** A room with nights in a month of the run and no reading for that month. */
    record Missing(long roomId, String buildingCode, String roomNumber, LocalDate month) {}

    /** Every room to split, rooms lacking a reading, the days of the run's months, and the hash of all of it. */
    record Inputs(SortedMap<Long, UtilitySplit.Room> rooms, List<Missing> missing, int days, String hash) {}

    private record Reading(LocalDate month, long roomId, BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev,
                           BigDecimal waterCurr) {}

    private record Quota(long roomId, BigDecimal elec, BigDecimal water) {}

    private final JdbcClient jdbc;

    UtilityLoader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stays that were ever checked in and overlap [from, to) (slice 8 ruling 4). A same-bed rollover runs on until its
     * successor's check-in, so a renewer's nights never break between terms (ruling 3); a check-out by hand before
     * the term's end stops the nights there.
     */
    List<StayRow> stays(LocalDate from, LocalDate to) {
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
                              AND b.check_in_date < :to) x
                        WHERE check_out IS NULL OR check_out > :from
                        ORDER BY room_id, booking_id""")
                .param("from", from).param("to", to)
                .query(StayRow.class).list();
    }

    /** Room id → nights in the month, rooms with none left out. */
    Map<Long, Long> nightsByRoom(YearMonth month) {
        Map<Long, Long> out = new HashMap<>();
        for (StayRow s : stays(month.atDay(1), month.plusMonths(1).atDay(1))) {
            long n = UtilitySplit.nights(s.checkIn(), s.checkOut(), month);
            if (n > 0) {
                out.merge(s.roomId(), n, Long::sum);
            }
        }
        return out;
    }

    /**
     * Usage is the sum of the months' readings (curr − prev); nights the sum over the same months, so both cover one
     * span (spec §4.1). The hash covers everything the split reads (spec §5.4).
     */
    Inputs load(UtilityRunService.Run run, BigDecimal elecPrice, BigDecimal waterPrice, UtilitySplit.Mode mode) {
        List<YearMonth> months = run.months();
        StringBuilder canon = new StringBuilder("T|" + run.termId() + "|" + months + "|" + elecPrice.toPlainString() + "|"
                + waterPrice.toPlainString() + "|" + mode + "\n");
        SortedMap<Long, Map<Long, UtilitySplit.Stay>> staysByRoom = new TreeMap<>();
        Map<YearMonth, Map<Long, Long>> nightsByMonth = new HashMap<>();
        if (!months.isEmpty()) {
            List<StayRow> rows = stays(months.getFirst().atDay(1), months.getLast().plusMonths(1).atDay(1));
            for (YearMonth m : months) {
                Map<Long, Long> byRoom = new HashMap<>();
                for (StayRow s : rows) {
                    long n = UtilitySplit.nights(s.checkIn(), s.checkOut(), m);
                    if (n > 0) {
                        byRoom.merge(s.roomId(), n, Long::sum);
                        staysByRoom.computeIfAbsent(s.roomId(), k -> new TreeMap<>()).merge(s.bookingId(),
                                new UtilitySplit.Stay(s.bookingId(), s.studentId(), n),
                                (x, y) -> new UtilitySplit.Stay(x.bookingId(), x.studentId(), x.nights() + y.nights()));
                    }
                }
                nightsByMonth.put(m, byRoom);
            }
            for (StayRow s : rows) {
                canon.append("S|").append(s.bookingId()).append('|').append(s.studentId()).append('|').append(s.roomId())
                        .append('|').append(s.checkIn()).append('|').append(s.checkOut()).append('\n');
            }
        }
        List<Reading> readings = months.isEmpty() ? List.of() : jdbc.sql("""
                        SELECT up.month, m.room_id, m.elec_prev, m.elec_curr, m.water_prev, m.water_curr
                        FROM meter_readings m JOIN utility_periods up ON up.id = m.period_id
                        WHERE up.month IN (:months) ORDER BY up.month, m.room_id""")
                .param("months", months.stream().map(m -> m.atDay(1)).toList()).query(Reading.class).list();
        Map<Long, BigDecimal[]> used = new TreeMap<>();
        Map<YearMonth, java.util.Set<Long>> readRooms = new HashMap<>();
        for (Reading r : readings) {
            canon.append("R|").append(r.month()).append('|').append(r.roomId()).append('|').append(plain(r.elecPrev()))
                    .append('|').append(plain(r.elecCurr())).append('|').append(plain(r.waterPrev())).append('|')
                    .append(plain(r.waterCurr())).append('\n');
            BigDecimal[] u = used.computeIfAbsent(r.roomId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            u[0] = u[0].add(r.elecCurr().subtract(r.elecPrev()));
            u[1] = u[1].add(r.waterCurr().subtract(r.waterPrev()));
            readRooms.computeIfAbsent(YearMonth.from(r.month()), k -> new java.util.HashSet<>()).add(r.roomId());
        }
        Map<Long, Quota> quotas = new HashMap<>();
        if (!used.isEmpty()) {
            jdbc.sql("""
                            SELECT r.id AS room_id, rt.elec_quota_kwh_per_room_term AS elec, rt.water_quota_m3_per_room_term AS water
                            FROM rooms r JOIN room_types rt ON rt.id = r.room_type_id WHERE r.id IN (:ids) ORDER BY r.id""")
                    .param("ids", used.keySet()).query(Quota.class).list().forEach(q -> {
                        quotas.put(q.roomId(), q);
                        canon.append("Q|").append(q.roomId()).append('|').append(plain(q.elec())).append('|')
                                .append(plain(q.water())).append('\n');
                    });
        }
        SortedMap<Long, UtilitySplit.Room> rooms = new TreeMap<>();
        used.forEach((roomId, u) -> rooms.put(roomId, new UtilitySplit.Room(u[0], u[1], quotas.get(roomId).elec(),
                quotas.get(roomId).water(), elecPrice, waterPrice,
                new ArrayList<>(staysByRoom.getOrDefault(roomId, Map.of()).values()))));
        List<Missing> missing = new ArrayList<>();
        for (YearMonth m : months) {
            List<Long> lacking = nightsByMonth.get(m).keySet().stream()
                    .filter(id -> !readRooms.getOrDefault(m, java.util.Set.of()).contains(id)).toList();
            if (!lacking.isEmpty()) {
                missing.addAll(jdbc.sql("""
                                SELECT r.id AS room_id, bu.code AS building_code, r.room_number, CAST(:month AS date) AS month
                                FROM rooms r JOIN buildings bu ON bu.id = r.building_id WHERE r.id IN (:ids)
                                ORDER BY bu.code, r.floor, length(r.room_number), r.room_number""")
                        .param("month", m.atDay(1)).param("ids", lacking).query(Missing.class).list());
            }
        }
        int days = months.stream().mapToInt(YearMonth::lengthOfMonth).sum();
        return new Inputs(rooms, missing, days, sha256(canon.toString()));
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
