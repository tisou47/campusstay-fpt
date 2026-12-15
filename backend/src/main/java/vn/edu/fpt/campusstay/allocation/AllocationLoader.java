package vn.edu.fpt.campusstay.allocation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.allocation.Allocator.Applicant;
import vn.edu.fpt.campusstay.allocation.Allocator.Bed;
import vn.edu.fpt.campusstay.allocation.Allocator.ClusterInput;
import vn.edu.fpt.campusstay.allocation.Allocator.Person;
import vn.edu.fpt.campusstay.allocation.Allocator.Room;
import vn.edu.fpt.campusstay.allocation.Compatibility.Weights;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads what one allocation run needs (spec slice 6 §3) and hashes exactly what it read (§5), so the preview and the
 * commit compare like with like. Survey answers are read but never hashed.
 */
@Component
class AllocationLoader {

    /** One room type × gender. {@code students}/{@code rooms}/{@code beds}: display data for the report. */
    record Cluster(long roomTypeId, String roomTypeCode, String roomTypeName, Gender gender, ClusterInput input,
                   Map<Long, StudentInfo> students, Map<Long, String> roomLabels, Map<Long, String> bedLabels,
                   boolean roomTypeActive) {}

    /** {@code surveyed}: answered at least one active question; null in a preview saved before slice 32. */
    record StudentInfo(String studentCode, String fullName, String cohort, String major, Boolean surveyed) {}

    record Snapshot(List<Cluster> clusters, String hash) {}

    record Scope(long termId, Long roomTypeId, Gender gender) {}

    /**
     * A bed of the term that nobody may take: booked, or held by a renewal (other than {@code :self}). Reused by manual
     * assignment. Expects {@code bs}, {@code :term}, {@code :now}, {@code :self}.
     */
    static final String TAKEN = """
            (EXISTS (SELECT 1 FROM bookings bk WHERE bk.bed_space_id = bs.id AND bk.term_id = :term
                        AND bk.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                        ))
             OR EXISTS (SELECT 1 FROM room_applications ra WHERE ra.renewal_bed_space_id = bs.id AND ra.term_id = :term
                        AND ra.id <> :self AND (ra.status = 'PAID_WAITING_ALLOCATION'
                            OR ra.status = 'PENDING_PAYMENT' AND ra.hold_expires_at > :now)))""";

    private record ClusterKey(long roomTypeId, Gender gender) {}

    private record RoomTypeRow(long id, String code, String name, boolean active) {}

    private record AppRow(long id, long studentId, long roomTypeId, Gender gender, Timestamp paidAt, Timestamp updatedAt,
                          Long groupId, String groupCode, String studentCode, String fullName, String cohort,
                          String major, String lifestyle) {}

    private record BedRow(long bedId, String label, boolean taken, long roomId, long roomTypeId, Gender gender, int floor,
                          String roomNumber, String buildingCode) {}

    private record OccupantRow(long bookingId, long roomId, long studentId, String studentCode, String fullName,
                               String cohort, String major, String lifestyle) {}

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final JsonMapper json;
    private final Clock clock;

    AllocationLoader(JdbcClient jdbc, SettingsService settings, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.json = json;
        this.clock = clock;
    }

    /** Active room types of the scope × its genders, ascending (the quota lock order). */
    List<long[]> buckets(Scope scope) {
        List<long[]> out = new ArrayList<>();
        for (RoomTypeRow t : roomTypes(scope).stream().filter(RoomTypeRow::active).toList()) {
            for (Gender g : genders(scope)) {
                out.add(new long[]{t.id(), g.ordinal()});
            }
        }
        out.sort((a, b) -> Long.compare(a[0] * 2 + a[1], b[0] * 2 + b[1]));
        return out;
    }

    /** {@code lockApplications}: take the waiting applications' row locks (commit), so nobody changes them meanwhile. */
    Snapshot load(Scope scope, boolean lockApplications) {
        List<String> lines = new ArrayList<>();
        Map<String, Integer> questions = new TreeMap<>();
        jdbc.sql("SELECT code, weight FROM survey_questions WHERE active").query((rs, i) -> {
            questions.put(rs.getString("code"), rs.getInt("weight"));
            return null;
        }).list();
        questions.forEach((code, w) -> lines.add("question:" + code + ":" + w));
        Weights weights = new Weights(settings.getInt(SettingKey.MATCH_WEIGHT_LIFESTYLE),
                settings.getInt(SettingKey.MATCH_WEIGHT_COHORT), settings.getInt(SettingKey.MATCH_WEIGHT_MAJOR), questions);
        lines.add("weights:" + weights.lifestyle() + ":" + weights.cohort() + ":" + weights.major());

        List<RoomTypeRow> types = roomTypes(scope);
        List<Gender> genders = genders(scope);
        Map<ClusterKey, Building> clusters = new LinkedHashMap<>();
        for (RoomTypeRow t : types) {
            for (Gender g : genders) {
                clusters.put(new ClusterKey(t.id(), g), new Building(t));
            }
        }
        if (types.isEmpty()) {
            return new Snapshot(List.of(), hash(lines));
        }
        String inTypes = String.join(",", types.stream().map(t -> String.valueOf(t.id())).toList());
        String inGenders = String.join(",", genders.stream().map(g -> "'" + g.name() + "'").toList());

        for (AppRow a : jdbc.sql("""
                        SELECT a.id, a.student_id, a.room_type_id, a.gender, a.paid_at, a.updated_at, a.group_id,
                               g.code AS group_code, s.student_code, s.full_name, s.cohort, s.major, s.lifestyle::text AS lifestyle
                        FROM room_applications a JOIN students s ON s.id = a.student_id
                        LEFT JOIN roommate_groups g ON g.id = a.group_id
                        WHERE a.term_id = ? AND a.status = 'PAID_WAITING_ALLOCATION'
                          AND a.room_type_id IN (%s) AND a.gender IN (%s)
                        ORDER BY a.id %s""".formatted(inTypes, inGenders, lockApplications ? "FOR UPDATE OF a" : ""))
                .param(scope.termId()).query(AppRow.class).list()) {
            lines.add("app:" + a.id() + ":PAID_WAITING_ALLOCATION:" + a.updatedAt().toInstant() + ":" + a.groupId());
            Building c = clusters.get(new ClusterKey(a.roomTypeId(), a.gender()));
            Map<String, Integer> answers = answers(a.lifestyle());
            c.students.put(a.studentId(), new StudentInfo(a.studentCode(), a.fullName(), a.cohort(), a.major(),
                    surveyed(answers, questions)));
            c.applicants.add(new Applicant(a.id(), a.paidAt().toInstant(),
                    new Person(a.studentId(), a.cohort(), a.major(), answers), a.groupId(), a.groupCode()));
        }

        Map<Long, Room> rooms = new LinkedHashMap<>();
        Map<Long, ClusterKey> roomCluster = new LinkedHashMap<>();
        Map<Long, int[]> totals = new LinkedHashMap<>();
        Map<Long, List<Bed>> free = new LinkedHashMap<>();
        for (BedRow b : jdbc.sql("""
                        SELECT bs.id AS bed_id, bs.label, %s AS taken, r.id AS room_id, r.room_type_id, r.gender, r.floor,
                               r.room_number, bu.code AS building_code
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND bu.active
                          AND r.room_type_id IN (%s) AND r.gender IN (%s)
                        ORDER BY bs.id %s""".formatted(TAKEN, inTypes, inGenders,
                        // Commit: inventory status changes wait for us (and a pending one is re-checked) until we end.
                        lockApplications ? "FOR SHARE OF bs, r, bu" : ""))
                .param("term", scope.termId()).param("now", Timestamp.from(clock.instant())).param("self", -1L)
                .query(BedRow.class).list()) {
            ClusterKey key = new ClusterKey(b.roomTypeId(), b.gender());
            Building c = clusters.get(key);
            if (!c.type.active()) {
                continue; // nobody is placed into an inactive type's rooms
            }
            roomCluster.put(b.roomId(), key);
            totals.computeIfAbsent(b.roomId(), k -> new int[1])[0]++;
            List<Bed> beds = free.computeIfAbsent(b.roomId(), k -> new ArrayList<>());
            c.roomLabels.put(b.roomId(), b.buildingCode() + "-" + b.roomNumber());
            c.bedLabels.put(b.bedId(), b.buildingCode() + "-" + b.roomNumber() + " / " + b.label());
            rooms.put(b.roomId(), new Room(b.roomId(), b.buildingCode(), b.floor(), b.roomNumber(), 0, beds, new ArrayList<>()));
            if (!b.taken()) {
                beds.add(new Bed(b.bedId(), b.label()));
                lines.add("bed:" + b.bedId());
            }
        }
        if (!rooms.isEmpty()) {
            String inRooms = String.join(",", rooms.keySet().stream().map(String::valueOf).toList());
            for (OccupantRow o : jdbc.sql("""
                            SELECT bk.id AS booking_id, bs.room_id, s.id AS student_id, s.student_code, s.full_name, s.cohort,
                                   s.major, s.lifestyle::text AS lifestyle
                            FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN students s ON s.id = bk.student_id
                            WHERE bk.term_id = ? AND bk.status IN ('ASSIGNED', 'CHECKED_IN') AND bs.room_id IN (%s)
                            ORDER BY bk.id""".formatted(inRooms))
                    .param(scope.termId()).query(OccupantRow.class).list()) {
                lines.add("booking:" + o.bookingId());
                Map<String, Integer> answers = answers(o.lifestyle());
                rooms.get(o.roomId()).occupants().add(new Person(o.studentId(), o.cohort(), o.major(), answers));
                clusters.get(roomCluster.get(o.roomId())).students.put(o.studentId(),
                        new StudentInfo(o.studentCode(), o.fullName(), o.cohort(), o.major(), surveyed(answers, questions)));
            }
        }
        rooms.forEach((id, r) -> clusters.get(roomCluster.get(id)).rooms.add(new Room(r.roomId(), r.buildingCode(),
                r.floor(), r.roomNumber(), totals.get(id)[0], List.copyOf(r.freeBeds()), List.copyOf(r.occupants()))));

        List<Cluster> out = new ArrayList<>();
        clusters.forEach((key, c) -> {
            if (!c.applicants.isEmpty()) {
                out.add(new Cluster(key.roomTypeId(), c.type.code(), c.type.name(), key.gender(),
                        new ClusterInput(c.applicants, c.rooms, weights), c.students, c.roomLabels, c.bedLabels, c.type.active()));
            }
        });
        return new Snapshot(out, hash(lines));
    }

    /** Mutable collector for one cluster while reading. */
    private static final class Building {
        final RoomTypeRow type;
        final List<Applicant> applicants = new ArrayList<>();
        final List<Room> rooms = new ArrayList<>();
        final Map<Long, StudentInfo> students = new TreeMap<>();
        final Map<Long, String> roomLabels = new TreeMap<>();
        final Map<Long, String> bedLabels = new TreeMap<>();

        Building(RoomTypeRow type) {
            this.type = type;
        }
    }

    private List<RoomTypeRow> roomTypes(Scope scope) {
        // Inactive types too: their paid applications must surface as exceptions (lát 26 dòng 35).
        return jdbc.sql("SELECT id, code, name, active FROM room_types WHERE TRUE" + (scope.roomTypeId() == null ? "" : " AND id = ?")
                        + " ORDER BY id")
                .params(scope.roomTypeId() == null ? List.of() : List.of(scope.roomTypeId()))
                .query(RoomTypeRow.class).list();
    }

    private static List<Gender> genders(Scope scope) {
        return scope.gender() == null ? List.of(Gender.values()) : List.of(scope.gender());
    }

    private static boolean surveyed(Map<String, Integer> answers, Map<String, Integer> questions) {
        return answers != null && answers.keySet().stream().anyMatch(questions::containsKey);
    }

    Map<String, Integer> answers(String lifestyle) {
        return lifestyle == null ? null : json.readValue(lifestyle, new TypeReference<Map<String, Integer>>() {});
    }

    private static String hash(List<String> lines) {
        List<String> sorted = new ArrayList<>(lines);
        sorted.sort(null);
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (String line : sorted) {
                sha.update(line.getBytes(StandardCharsets.UTF_8));
                sha.update((byte) '\n');
            }
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
