package vn.edu.fpt.campusstay.utility;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.student.ImportReport;
import vn.edu.fpt.campusstay.student.SimpleCsv;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Meter readings (spec slice 8 §3.2): one row per room and period, {@code prev} auto-filled from the room's previous
 * reading and changeable only with a meter replacement (plan rulings 5–8).
 */
@Service
public class ReadingService {

    static final BigDecimal ANOMALY_FACTOR = BigDecimal.valueOf(5);
    private static final long MAX_BYTES = 2L * 1024 * 1024;

    public record ReadingInput(@PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal elecPrev,
                               @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal elecCurr,
                               @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal waterPrev,
                               @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal waterCurr,
                               Boolean meterReplaced, @Size(max = 500) String note) {

        boolean replaced() {
            return Boolean.TRUE.equals(meterReplaced);
        }
    }

    /**
     * A room of the readings screen. {@code auto*Prev}: the room's previous reading (null on its first month);
     * {@code avg*}: mean usage of up to 3 earlier readings (null without any); reading fields null until entered.
     */
    public record ReadingRow(long roomId, String buildingCode, String roomNumber, boolean required, long nights,
                             BigDecimal autoElecPrev, BigDecimal autoWaterPrev, BigDecimal avgElec, BigDecimal avgWater,
                             BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev, BigDecimal waterCurr,
                             boolean meterReplaced, String note, List<String> warnings) {}

    public record CsvReport(int total, int saved, List<ImportReport.Issue> errors, List<ImportReport.Issue> warnings) {}

    private record History(BigDecimal autoElec, BigDecimal autoWater, BigDecimal avgElec, BigDecimal avgWater) {
        static final History NONE = new History(null, null, null, null);
    }

    /** A reading that passed every rule, prev filled in. */
    private record Resolved(BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev, BigDecimal waterCurr,
                            boolean replaced, String note, List<String> warnings) {}

    private record RoomHead(long id, long buildingId, String buildingCode, String roomNumber) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final UtilityPeriodService periods;
    private final UtilityLoader loader;

    public ReadingService(JdbcClient jdbc, Clock clock, UtilityPeriodService periods, UtilityLoader loader) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.periods = periods;
        this.loader = loader;
    }

    /** Every ACTIVE room of the building, plus inactive ones with a reading or nights, by floor and number. */
    @Transactional(readOnly = true)
    public List<ReadingRow> list(long periodId, long buildingId) {
        return rows(periods.find(periodId), buildingId, null);
    }

    @Transactional
    public ReadingRow save(long periodId, long roomId, ReadingInput input) {
        UtilityPeriodService.Period p = writable(periodId);
        RoomHead room = jdbc.sql("""
                        SELECT r.id, r.building_id, bu.code AS building_code, r.room_number
                        FROM rooms r JOIN buildings bu ON bu.id = r.building_id WHERE r.id = ?""")
                .param(roomId).query(RoomHead.class).optional().orElseThrow(BusinessException::notFound);
        History h = history(p, room.buildingId(), roomId).getOrDefault(roomId, History.NONE);
        Resolved r = resolve(input, h);
        Next next = next(p, roomId, r);
        if (next != null) {
            next.check();
        }
        write(p.id(), roomId, r, next);
        return rows(p, room.buildingId(), roomId).getFirst();
    }

    /** All-or-nothing (spec §3.2): any row error and nothing is written. Rows are numbered as in the file. */
    @Transactional
    public CsvReport importCsv(long periodId, MultipartFile file) {
        UtilityPeriodService.Period p = writable(periodId);
        // Later months share-locked in month order up front, as preview and issue lock them: rows come in file order.
        jdbc.sql("SELECT id FROM utility_periods WHERE month > ? ORDER BY month FOR SHARE").param(p.month()).query(Long.class).list();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "EMPTY_FILE", "File trống");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "FILE_TOO_LARGE", "File tối đa 2 MB");
        }
        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8).replace("﻿", "");
        } catch (IOException e) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "UNREADABLE_FILE", "Không đọc được file");
        }
        List<List<String>> table = SimpleCsv.parse(text);
        if (table.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "EMPTY_FILE", "File trống");
        }
        Map<String, Integer> col = new HashMap<>();
        for (int c = 0; c < table.getFirst().size(); c++) {
            col.put(table.getFirst().get(c).trim().toLowerCase(Locale.ROOT), c);
        }
        for (String required : List.of("building_code", "room_number", "elec_curr", "water_curr")) {
            if (!col.containsKey(required)) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "BAD_HEADER",
                        "Thiếu cột " + required + ". Các cột: building_code, room_number, elec_curr, water_curr"
                                + " (tùy chọn: elec_prev, water_prev, meter_replaced, note)");
            }
        }
        Map<String, Long> roomIds = new HashMap<>();
        jdbc.sql("SELECT upper(bu.code) AS b, upper(r.room_number) AS r, r.id FROM rooms r JOIN buildings bu ON bu.id = r.building_id")
                .query((rs, i) -> roomIds.put(rs.getString("b") + "|" + rs.getString("r"), rs.getLong("id"))).list();
        Map<Long, History> histories = history(p, null, null);

        List<ImportReport.Issue> errors = new ArrayList<>();
        List<ImportReport.Issue> warnings = new ArrayList<>();
        Map<Long, Checked> valid = new java.util.LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        int total = 0;
        for (int i = 1; i < table.size(); i++) {
            List<String> cells = table.get(i);
            int row = i + 1;
            if (cells.stream().allMatch(s -> s.isBlank())) {
                continue;
            }
            total++;
            java.util.function.Function<String, String> cell = name -> {
                Integer c = col.get(name);
                return c == null || c >= cells.size() ? "" : cells.get(c).trim();
            };
            int before = errors.size();
            String building = cell.apply("building_code");
            String number = cell.apply("room_number");
            Long roomId = roomIds.get(building.toUpperCase(Locale.ROOT) + "|" + number.toUpperCase(Locale.ROOT));
            if (roomId == null) {
                errors.add(new ImportReport.Issue(row, "room_number", building + "-" + number, "Không có phòng " + building + "-" + number));
            } else if (!seen.add(roomId)) {
                errors.add(new ImportReport.Issue(row, "room_number", building + "-" + number, "Phòng bị lặp trong file"));
            }
            BigDecimal elecCurr = number(errors, row, "elec_curr", cell.apply("elec_curr"), true);
            BigDecimal waterCurr = number(errors, row, "water_curr", cell.apply("water_curr"), true);
            BigDecimal elecPrev = number(errors, row, "elec_prev", cell.apply("elec_prev"), false);
            BigDecimal waterPrev = number(errors, row, "water_prev", cell.apply("water_prev"), false);
            String replacedText = cell.apply("meter_replaced").toLowerCase(Locale.ROOT);
            boolean replaced = Set.of("true", "1", "x", "có", "co", "yes").contains(replacedText);
            if (!replacedText.isEmpty() && !replaced && !Set.of("false", "0", "không", "khong", "no").contains(replacedText)) {
                errors.add(new ImportReport.Issue(row, "meter_replaced", replacedText, "Chỉ nhận true/false"));
            }
            if (errors.size() > before) {
                continue;
            }
            try {
                Resolved r = resolve(new ReadingInput(elecPrev, elecCurr, waterPrev, waterCurr, replaced,
                        cell.apply("note")), histories.getOrDefault(roomId, History.NONE));
                Next next = next(p, roomId, r);
                if (next != null) {
                    next.check();
                }
                valid.put(roomId, new Checked(r, next));
                r.warnings().forEach(w -> warnings.add(new ImportReport.Issue(row, "", building + "-" + number, w)));
            } catch (BusinessException e) {
                errors.add(new ImportReport.Issue(row, "", building + "-" + number, e.getMessage()));
            }
        }
        if (!errors.isEmpty()) {
            return new CsvReport(total, 0, errors, warnings);
        }
        valid.forEach((roomId, c) -> write(p.id(), roomId, c.reading(), c.next()));
        return new CsvReport(total, valid.size(), errors, warnings);
    }

    // ---------------------------------------------------------------- rules

    /** The month, share-locked: preview and issue lock it FOR UPDATE. Locked months (plan ruling 4) refuse. */
    private UtilityPeriodService.Period writable(long periodId) {
        UtilityPeriodService.Period p = periods.lock(periodId, false);
        periods.lockedBy(p).ifPresent(why -> {
            throw new BusinessException(HttpStatus.CONFLICT, "PERIOD_ISSUED", why);
        });
        return p;
    }

    /**
     * The room's next reading, whose prev was copied from this month's curr (lát 24 spec §3, lỗi 45); null when there
     * is none, it marks a meter replacement, or it already starts at the new curr.
     */
    private Next next(UtilityPeriodService.Period p, long roomId, Resolved r) {
        record Row(long id, long periodId, LocalDate month, BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev,
                   BigDecimal waterCurr, boolean meterReplaced) {}
        Row n = jdbc.sql("""
                        SELECT m.id, up.id AS period_id, up.month, m.elec_prev, m.elec_curr, m.water_prev, m.water_curr,
                               m.meter_replaced
                        FROM meter_readings m JOIN utility_periods up ON up.id = m.period_id
                        WHERE m.room_id = ? AND up.month > ? ORDER BY up.month LIMIT 1""")
                .params(roomId, p.month()).query(Row.class).optional().orElse(null);
        if (n == null || n.meterReplaced()
                || (n.elecPrev().compareTo(r.elecCurr()) == 0 && n.waterPrev().compareTo(r.waterCurr()) == 0)) {
            return null;
        }
        return new Next(n.id(), YearMonth.from(n.month()), r.elecCurr(), n.elecCurr(), r.waterCurr(), n.waterCurr(),
                periods.lockedBy(periods.lock(n.periodId(), false)).orElse(null));
    }

    /** The next reading with its prev moved to {@code elecPrev}/{@code waterPrev}; {@code lockedBy}: why it can't move. */
    private record Next(long id, YearMonth month, BigDecimal elecPrev, BigDecimal elecCurr, BigDecimal waterPrev,
                        BigDecimal waterCurr, String lockedBy) {

        void check() {
            if (lockedBy != null) {
                throw new BusinessException(HttpStatus.CONFLICT, "PERIOD_ISSUED", lockedBy);
            }
            String m = month.format(UtilityPeriodService.MONTH);
            if (elecCurr.compareTo(elecPrev) < 0) {
                throw decreased(m, elecCurr, "kWh");
            }
            if (waterCurr.compareTo(waterPrev) < 0) {
                throw decreased(m, waterCurr, "m³");
            }
        }

        private static BusinessException decreased(String month, BigDecimal curr, String unit) {
            return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "READING_DECREASED",
                    "Chỉ số cuối mới lớn hơn chỉ số cuối tháng " + month + " (" + curr.stripTrailingZeros().toPlainString()
                            + " " + unit + ")");
        }
    }

    private record Checked(Resolved reading, Next next) {}


    private static Resolved resolve(ReadingInput in, History h) {
        String note = in.note() == null || in.note().isBlank() ? null : in.note().trim();
        if (in.replaced() && note == null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTE_REQUIRED",
                    "Thay công tơ thì phải ghi lý do");
        }
        BigDecimal elecPrev = prev(in.elecPrev(), h.autoElec(), in.replaced(), "điện");
        BigDecimal waterPrev = prev(in.waterPrev(), h.autoWater(), in.replaced(), "nước");
        if (in.elecCurr().compareTo(elecPrev) < 0 || in.waterCurr().compareTo(waterPrev) < 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "READING_DECREASED",
                    "Chỉ số cuối không được nhỏ hơn chỉ số đầu");
        }
        List<String> warnings = new ArrayList<>();
        anomaly(warnings, "điện", "kWh", in.elecCurr().subtract(elecPrev), h.avgElec());
        anomaly(warnings, "nước", "m³", in.waterCurr().subtract(waterPrev), h.avgWater());
        return new Resolved(elecPrev, in.elecCurr(), waterPrev, in.waterCurr(), in.replaced(), note, warnings);
    }

    private static BigDecimal prev(BigDecimal given, BigDecimal auto, boolean replaced, String what) {
        if (auto == null) {
            if (given == null) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PREV_REQUIRED",
                        "Phòng chưa có chỉ số tháng trước: nhập chỉ số đầu " + what);
            }
            return given;
        }
        if (given != null && given.compareTo(auto) != 0) {
            if (!replaced) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PREV_LOCKED",
                        "Chỉ số đầu " + what + " lấy từ tháng trước (" + auto.stripTrailingZeros().toPlainString()
                                + "); chỉ sửa được khi đánh dấu thay công tơ");
            }
            return given;
        }
        return auto;
    }

    private static void anomaly(List<String> warnings, String what, String unit, BigDecimal used, BigDecimal avg) {
        if (avg != null && avg.signum() > 0 && used.compareTo(avg.multiply(ANOMALY_FACTOR)) > 0) {
            warnings.add("Mức dùng " + what + " bất thường: " + used.stripTrailingZeros().toPlainString() + " " + unit
                    + ", hơn 5 lần trung bình 3 tháng trước (" + avg.setScale(1, RoundingMode.HALF_UP).toPlainString()
                    + " " + unit + ")");
        }
    }

    private static BigDecimal number(List<ImportReport.Issue> errors, int row, String column, String text, boolean required) {
        if (text.isEmpty()) {
            if (required) {
                errors.add(new ImportReport.Issue(row, column, text, "Thiếu " + column));
            }
            return null;
        }
        try {
            BigDecimal v = new BigDecimal(text.replace(" ", ""));
            if (v.signum() < 0 || v.scale() > 2 || v.precision() - v.scale() > 10) {
                errors.add(new ImportReport.Issue(row, column, text, "Phải là số không âm, tối đa 2 chữ số thập phân"));
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            errors.add(new ImportReport.Issue(row, column, text, "Không phải số"));
            return null;
        }
    }

    // ---------------------------------------------------------------- data

    private void write(long periodId, long roomId, Resolved r, Next next) {
        if (next != null) {
            jdbc.sql("UPDATE meter_readings SET elec_prev = ?, water_prev = ? WHERE id = ?")
                    .params(next.elecPrev(), next.waterPrev(), next.id()).update();
        }
        jdbc.sql("""
                        INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr,
                                                    meter_replaced, note, entered_by, entered_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (period_id, room_id) DO UPDATE SET elec_prev = EXCLUDED.elec_prev,
                            elec_curr = EXCLUDED.elec_curr, water_prev = EXCLUDED.water_prev,
                            water_curr = EXCLUDED.water_curr, meter_replaced = EXCLUDED.meter_replaced,
                            note = EXCLUDED.note, entered_by = EXCLUDED.entered_by, entered_at = EXCLUDED.entered_at""")
                .params(periodId, roomId, r.elecPrev(), r.elecCurr(), r.waterPrev(), r.waterCurr(), r.replaced(),
                        r.note(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .update();
    }

    /** Last reading and mean usage of up to 3 readings before the period, per room (optionally one building/room). */
    private Map<Long, History> history(UtilityPeriodService.Period p, Long buildingId, Long roomId) {
        Map<Long, History> out = new HashMap<>();
        jdbc.sql("""
                        SELECT room_id, max(CASE WHEN rn = 1 THEN elec_curr END) AS auto_elec,
                               max(CASE WHEN rn = 1 THEN water_curr END) AS auto_water,
                               avg(elec_curr - elec_prev) AS avg_elec, avg(water_curr - water_prev) AS avg_water
                        FROM (SELECT m.*, row_number() OVER (PARTITION BY m.room_id ORDER BY up.month DESC) AS rn
                              FROM meter_readings m JOIN utility_periods up ON up.id = m.period_id
                              JOIN rooms r ON r.id = m.room_id
                              WHERE up.month < :month AND (CAST(:building AS bigint) IS NULL OR r.building_id = :building)
                                AND (CAST(:room AS bigint) IS NULL OR m.room_id = :room)) x
                        WHERE rn <= 3 GROUP BY room_id""")
                .param("month", p.month()).param("building", buildingId).param("room", roomId)
                .query((rs, i) -> out.put(rs.getLong("room_id"), new History(rs.getBigDecimal("auto_elec"),
                        rs.getBigDecimal("auto_water"), rs.getBigDecimal("avg_elec"), rs.getBigDecimal("avg_water"))))
                .list();
        return out;
    }

    /** An inactive room with nights still needs its reading (lỗi 44); -1 keeps IN () valid. */
    private static List<Long> withNights(Map<Long, Long> nights) {
        List<Long> ids = new ArrayList<>(nights.keySet());
        ids.add(-1L);
        return ids;
    }

    private List<ReadingRow> rows(UtilityPeriodService.Period p, long buildingId, Long roomId) {
        Map<Long, Long> nights = loader.nightsByRoom(p.yearMonth());
        Map<Long, History> histories = history(p, buildingId, roomId);
        return jdbc.sql("""
                        SELECT r.id, bu.code, r.room_number, m.elec_prev, m.elec_curr, m.water_prev, m.water_curr,
                               coalesce(m.meter_replaced, FALSE) AS meter_replaced, m.note
                        FROM rooms r JOIN buildings bu ON bu.id = r.building_id
                        LEFT JOIN meter_readings m ON m.room_id = r.id AND m.period_id = :period
                        WHERE r.building_id = :building AND (CAST(:room AS bigint) IS NULL OR r.id = :room)
                          AND (r.status = 'ACTIVE' OR m.id IS NOT NULL OR r.id IN (:withNights))
                        ORDER BY r.floor, length(r.room_number), r.room_number""")
                .param("period", p.id()).param("building", buildingId).param("room", roomId)
                .param("withNights", withNights(nights))
                .query((rs, i) -> {
                    long id = rs.getLong("id");
                    History h = histories.getOrDefault(id, History.NONE);
                    BigDecimal elecCurr = rs.getBigDecimal("elec_curr");
                    List<String> warnings = new ArrayList<>();
                    if (elecCurr != null) {
                        anomaly(warnings, "điện", "kWh", elecCurr.subtract(rs.getBigDecimal("elec_prev")), h.avgElec());
                        anomaly(warnings, "nước", "m³", rs.getBigDecimal("water_curr").subtract(rs.getBigDecimal("water_prev")),
                                h.avgWater());
                    }
                    long n = nights.getOrDefault(id, 0L);
                    return new ReadingRow(id, rs.getString("code"), rs.getString("room_number"), n > 0, n, h.autoElec(),
                            h.autoWater(), h.avgElec(), h.avgWater(), rs.getBigDecimal("elec_prev"), elecCurr,
                            rs.getBigDecimal("water_prev"), rs.getBigDecimal("water_curr"),
                            rs.getBoolean("meter_replaced"), rs.getString("note"), warnings);
                }).list();
    }
}
