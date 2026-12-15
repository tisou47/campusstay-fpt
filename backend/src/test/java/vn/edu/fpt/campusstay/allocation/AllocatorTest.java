package vn.edu.fpt.campusstay.allocation;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.allocation.Allocator.Applicant;
import vn.edu.fpt.campusstay.allocation.Allocator.Bed;
import vn.edu.fpt.campusstay.allocation.Allocator.ClusterInput;
import vn.edu.fpt.campusstay.allocation.Allocator.ClusterResult;
import vn.edu.fpt.campusstay.allocation.Allocator.Options;
import vn.edu.fpt.campusstay.allocation.Allocator.Person;
import vn.edu.fpt.campusstay.allocation.Allocator.Placement;
import vn.edu.fpt.campusstay.allocation.Allocator.Room;
import vn.edu.fpt.campusstay.allocation.Compatibility.Weights;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Spec slice 6 §9 tests 1–8: the pure allocator, no Spring, no database. */
class AllocatorTest {

    static final Map<String, Integer> SIX = Map.of("Q1", 1, "Q2", 1, "Q3", 1, "Q4", 1, "Q5", 1, "Q6", 1);
    static final Weights W = new Weights(60, 25, 15, SIX);
    static final Options KEEP = new Options(false);
    static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    // ---------------------------------------------------------------- helpers

    static Map<String, Integer> answers(int... v) {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < v.length; i++) {
            m.put("Q" + (i + 1), v[i]);
        }
        return m;
    }

    static Person person(long id, Map<String, Integer> answers) {
        return new Person(id, "K18", "SE", answers);
    }

    static Applicant single(long id, int paidMinute, Map<String, Integer> answers) {
        return new Applicant(1000 + id, T0.plusSeconds(60L * paidMinute), person(id, answers), null, null);
    }

    static Applicant member(long id, int paidMinute, long groupId) {
        return new Applicant(1000 + id, T0.plusSeconds(60L * paidMinute), person(id, null), groupId, "G" + groupId);
    }

    /** Room {@code number} in building A floor 1 with {@code free} free beds of {@code total}, plus occupants. */
    static Room room(long id, String number, int total, int free, Person... occupants) {
        List<Bed> beds = new ArrayList<>();
        for (int i = 1; i <= free; i++) {
            beds.add(new Bed(id * 100 + i, "B" + (total - free + i)));
        }
        return new Room(id, "A", 1, number, total, beds, List.of(occupants));
    }

    static Map<Long, Long> roomOf(ClusterResult r) {
        return r.placements().stream().collect(Collectors.toMap(Placement::studentId, Placement::roomId));
    }

    // ---------------------------------------------------------------- 1. compatibility

    // R5: TC-059
    @Test
    void score_identicalIs100_oppositeIs0_missingIs50() {
        Person a = person(1, answers(1, 2, 3, 4, 5, 3));
        Person b = person(2, answers(1, 2, 3, 4, 5, 3));
        assertThat(Compatibility.score(a, b, W).lifestyle()).isEqualTo(100.0);
        assertThat(Compatibility.score(person(1, answers(1, 1, 1, 1, 1, 1)), person(2, answers(5, 5, 5, 5, 5, 5)), W).lifestyle())
                .isEqualTo(0.0);
        assertThat(Compatibility.score(a, person(3, null), W).lifestyle()).isEqualTo(50.0);
        // same cohort and major: 0.6·100 + 25 + 15
        assertThat(Compatibility.score(a, b, W).total()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void score_appliesQuestionAndSettingWeights_byHand() {
        Weights w = new Weights(60, 25, 15, Map.of("A", 2, "B", 1));
        Person u = new Person(1, "K18", "SE", Map.of("A", 1, "B", 5));
        Person v = new Person(2, "K18", "AI", Map.of("A", 3, "B", 5));
        // lifestyle = 100 · (1 − √(2·2²) / √(2·16 + 1·16)) = 100 · (1 − √8/√48)
        double lifestyle = 100 * (1 - Math.sqrt(8) / Math.sqrt(48));
        Compatibility.Pair p = Compatibility.score(u, v, w);
        assertThat(p.lifestyle()).isCloseTo(lifestyle, within(1e-9)).isCloseTo(59.18, within(0.01));
        assertThat(p.sameCohort()).isTrue();
        assertThat(p.sameMajor()).isFalse();
        assertThat(p.total()).isCloseTo(0.6 * lifestyle + 25, within(1e-9));
    }

    @Test
    void score_ignoresInactiveAndUnsharedQuestions() {
        Weights onlyA = new Weights(100, 0, 0, Map.of("A", 1));
        Person u = new Person(1, "K18", "SE", Map.of("A", 3, "OLD", 1));
        Person v = new Person(2, "K19", "AI", Map.of("A", 3, "OLD", 5));
        assertThat(Compatibility.score(u, v, onlyA).total()).isEqualTo(100.0);
        // no question in common → neutral 50
        Person w = new Person(3, "K18", "SE", Map.of("OLD", 2));
        assertThat(Compatibility.score(u, w, onlyA).lifestyle()).isEqualTo(50.0);
    }

    @Test
    void score_missingCohortOrMajor_isNeverTheSame() {
        Compatibility.Pair p = Compatibility.score(new Person(1, null, null, null), new Person(2, null, null, null), W);
        assertThat(p.sameCohort()).isFalse();
        assertThat(p.sameMajor()).isFalse();
        assertThat(p.total()).isEqualTo(30.0);
    }

    // ---------------------------------------------------------------- 2. groups

    @Test
    void group_tooLargeForEveryRoom_isExceptionAndNeverSplit() {
        List<Applicant> apps = new ArrayList<>();
        for (long i = 1; i <= 5; i++) {
            apps.add(member(i, (int) i, 7));
        }
        ClusterResult r = Allocator.allocate(new ClusterInput(apps,
                List.of(room(1, "101", 4, 4), room(2, "102", 4, 4)), W), KEEP);
        assertThat(r.placements()).isEmpty();
        assertThat(r.exceptions()).hasSize(5).allMatch(e -> e.code().equals("GROUP_TOO_LARGE"));
        assertThat(r.report().groupsException()).isEqualTo(1);
    }

    @Test
    void group_split_whenOptionOn_partsFitRooms() {
        List<Applicant> apps = new ArrayList<>();
        for (long i = 1; i <= 5; i++) {
            apps.add(member(i, (int) i, 7));
        }
        ClusterResult r = Allocator.allocate(new ClusterInput(apps,
                List.of(room(1, "101", 4, 4), room(2, "102", 4, 4)), W), new Options(true));
        assertThat(r.placements()).hasSize(5);
        assertThat(r.exceptions()).isEmpty();
        Map<Long, Long> counts = r.placements().stream().collect(Collectors.groupingBy(Placement::roomId, Collectors.counting()));
        assertThat(counts.values()).containsExactlyInAnyOrder(4L, 1L);
        assertThat(r.report().groupsSplit()).isEqualTo(1);
        assertThat(r.placements()).allMatch(p -> p.reason().contains("nhóm bị tách"));
    }

    @Test
    void groups_neverSplit_whenTheyFit() {
        List<Applicant> apps = new ArrayList<>();
        long id = 1;
        for (long g = 1; g <= 3; g++) {
            for (int k = 0; k < 3; k++) {
                apps.add(member(id++, (int) id, g));
            }
        }
        for (int k = 0; k < 5; k++) {
            apps.add(single(id++, 0, null));
        }
        List<Room> rooms = List.of(room(1, "101", 4, 4), room(2, "102", 4, 4), room(3, "103", 4, 4), room(4, "104", 4, 4));
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, rooms, W), KEEP);
        Map<Long, Long> roomOf = roomOf(r);
        for (long g = 1; g <= 3; g++) {
            long group = g;
            assertThat(apps.stream().filter(a -> Long.valueOf(group).equals(a.groupId()))
                    .map(a -> roomOf.get(a.person().studentId())).distinct()).hasSize(1);
        }
        assertThat(r.report().groupsKept()).isEqualTo(3);
        assertThat(r.report().groupsSplit()).isZero();
    }

    // ---------------------------------------------------------------- 3. best-fit

    // R5: TC-060
    @Test
    void bestFit_groupOf3_goesToTheRoomWith3Left() {
        List<Applicant> apps = List.of(member(1, 1, 9), member(2, 2, 9), member(3, 3, 9));
        Room empty4 = room(1, "101", 4, 4);
        Room six3left = room(2, "102", 6, 3, person(50, null), person(51, null), person(52, null));
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, List.of(empty4, six3left), W), KEEP);
        assertThat(r.placements()).extracting(Placement::roomId).containsOnly(2L);
        assertThat(r.placements()).allMatch(p -> p.reason().equals("xếp theo nhóm G9"));
    }

    @Test
    void bestFit_tie_prefersFullyEmptyRoom() {
        List<Applicant> apps = List.of(member(1, 1, 9), member(2, 2, 9));
        Room partly = room(1, "101", 4, 3, person(50, null));
        Room partly2 = room(2, "102", 3, 3); // empty; both rooms keep 1 bed spare
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, List.of(partly, partly2), W), KEEP);
        assertThat(r.placements()).extracting(Placement::roomId).containsOnly(2L);
    }

    @Test
    void roomsOrderedByNumberValue() {
        List<Applicant> apps = List.of(single(1, 1, null), single(2, 2, null), single(3, 3, null));
        Room r1001 = room(1, "1001", 1, 1);
        Room r101 = room(2, "101", 1, 1);
        Room r102 = room(3, "102", 1, 1);
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, List.of(r1001, r101, r102), W), KEEP);
        assertThat(roomOf(r)).containsEntry(1L, 2L).containsEntry(2L, 3L).containsEntry(3L, 1L);
    }

    // ---------------------------------------------------------------- 4. property

    // R5: TC-061
    @Test
    void property_neverOverCapacity_neverTwice_onlyGivenBeds_1000Runs() {
        Random random = new Random(20261209L);
        for (int run = 0; run < 1000; run++) {
            int nRooms = 1 + random.nextInt(12);
            List<Room> rooms = new ArrayList<>();
            Set<Long> freeBeds = new HashSet<>();
            Map<Long, Integer> freeOf = new HashMap<>();
            long occupantId = 100_000;
            for (int k = 1; k <= nRooms; k++) {
                int total = 1 + random.nextInt(8);
                int free = random.nextInt(total + 1);
                List<Person> occ = new ArrayList<>();
                for (int o = 0; o < total - free - random.nextInt(total - free + 1); o++) {
                    occ.add(person(occupantId++, random.nextBoolean() ? null : randomAnswers(random)));
                }
                Room r = room(k, String.valueOf(100 + k), total, free, occ.toArray(Person[]::new));
                rooms.add(r);
                r.freeBeds().forEach(b -> freeBeds.add(b.id()));
                freeOf.put((long) k, free);
            }
            List<Applicant> apps = new ArrayList<>();
            int n = random.nextInt(40);
            for (long s = 1; s <= n; s++) {
                Long group = random.nextInt(3) == 0 ? (long) (1 + random.nextInt(4)) : null;
                apps.add(new Applicant(s, T0.plusSeconds(random.nextInt(1000)),
                        new Person(s, "K" + (17 + random.nextInt(3)), random.nextBoolean() ? "SE" : "AI",
                                random.nextBoolean() ? null : randomAnswers(random)),
                        group, group == null ? null : "G" + group));
            }
            ClusterResult r = Allocator.allocate(new ClusterInput(apps, rooms, W), new Options(random.nextBoolean()));

            assertThat(r.placements().stream().map(Placement::studentId).distinct().count())
                    .as("run %d: placed once", run).isEqualTo(r.placements().size());
            assertThat(r.placements().stream().map(Placement::bedSpaceId).distinct().count())
                    .as("run %d: one per bed", run).isEqualTo(r.placements().size());
            assertThat(r.placements()).as("run %d: only free beds of the cluster", run)
                    .allMatch(p -> freeBeds.contains(p.bedSpaceId()) && p.bedSpaceId() / 100 == p.roomId());
            r.placements().stream().collect(Collectors.groupingBy(Placement::roomId, Collectors.counting()))
                    .forEach((room, c) -> assertThat(c).as("room %d", room).isLessThanOrEqualTo(freeOf.get(room)));
            assertThat(r.placements().size() + r.exceptions().size()).as("run %d: everyone accounted", run).isEqualTo(n);
            Set<Long> placed = r.placements().stream().map(Placement::studentId).collect(Collectors.toSet());
            assertThat(r.exceptions()).noneMatch(e -> placed.contains(e.studentId()));
            int free = freeBeds.size();
            assertThat(r.placements().size()).as("run %d: no bed left empty while someone waits", run)
                    .isEqualTo(r.exceptions().stream().anyMatch(e -> e.code().equals("NO_BED")) ? free : r.placements().size());
        }
    }

    static Map<String, Integer> randomAnswers(Random random) {
        return answers(1 + random.nextInt(5), 1 + random.nextInt(5), 1 + random.nextInt(5),
                1 + random.nextInt(5), 1 + random.nextInt(5), 1 + random.nextInt(5));
    }

    // ---------------------------------------------------------------- 5. occupied rooms

    @Test
    void occupiedRoom_takesTheSingleWithTheBestAverage() {
        Person occupant = person(50, answers(1, 1, 1, 1, 1, 1));
        Room r1 = room(1, "101", 2, 1, occupant);
        List<Applicant> apps = List.of(
                single(1, 1, answers(5, 5, 5, 5, 5, 5)), // pays first, worst match
                single(2, 2, answers(1, 1, 1, 1, 1, 2)), // best match
                single(3, 3, answers(3, 3, 3, 3, 3, 3)));
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, List.of(r1), W), KEEP);
        assertThat(r.placements()).singleElement().satisfies(p -> {
            assertThat(p.studentId()).isEqualTo(2);
            assertThat(p.reason()).startsWith("lấp phòng đang có người, điểm ");
            assertThat(p.pairs()).singleElement().satisfies(pair -> assertThat(pair.otherStudentId()).isEqualTo(50));
        });
        assertThat(r.exceptions()).extracting(Allocator.Unplaced::code).containsOnly("NO_BED");
    }

    // ---------------------------------------------------------------- 6. empty rooms

    @Test
    void emptyRoom_seedIsTheEarliestPayer_thenBestMatch() {
        List<Applicant> apps = List.of(
                single(1, 9, answers(1, 1, 1, 1, 1, 1)),
                single(2, 1, answers(5, 5, 5, 5, 5, 5)), // earliest payer → seed
                single(3, 5, answers(1, 1, 1, 1, 1, 1)),
                single(4, 7, answers(5, 5, 5, 5, 4, 5)));
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, List.of(room(1, "101", 2, 2), room(2, "102", 2, 2)), W), KEEP);
        Map<Long, Long> roomOf = roomOf(r);
        assertThat(roomOf.get(2L)).isEqualTo(1L);
        assertThat(roomOf.get(4L)).isEqualTo(1L);
        assertThat(roomOf.get(3L)).isEqualTo(2L); // seed of room 102 (next earliest)
        assertThat(roomOf.get(1L)).isEqualTo(2L);
        assertThat(r.placements().stream().filter(p -> p.studentId() == 2).findFirst().orElseThrow().reason())
                .isEqualTo("hạt giống phòng trống (trả tiền sớm nhất)");
        assertThat(r.report().avgScore()).isNotNull();
        assertThat(r.report().occupancyRate()).isEqualTo(1.0);
    }

    // ---------------------------------------------------------------- 7. stability

    @Test
    void stable_sameInput_andPermutedInput_giveTheSameResult() {
        Random random = new Random(7);
        List<Applicant> apps = new ArrayList<>();
        for (long s = 1; s <= 60; s++) {
            Long group = s <= 12 ? (s - 1) / 3 + 1 : null;
            apps.add(new Applicant(s, T0.plusSeconds(random.nextInt(5) * 60L), // many equal paid_at
                    person(s, random.nextInt(4) == 0 ? null : randomAnswers(random)), group, group == null ? null : "G" + group));
        }
        List<Room> rooms = new ArrayList<>();
        for (long k = 1; k <= 20; k++) {
            rooms.add(room(k, String.valueOf(100 + k), 4, k % 5 == 0 ? 2 : 4,
                    k % 5 == 0 ? new Person[]{person(900 + k, randomAnswers(random))} : new Person[0]));
        }
        ClusterResult first = Allocator.allocate(new ClusterInput(apps, rooms, W), KEEP);
        ClusterResult again = Allocator.allocate(new ClusterInput(apps, rooms, W), KEEP);
        assertThat(again).isEqualTo(first);
        for (int i = 0; i < 5; i++) {
            List<Applicant> a = new ArrayList<>(apps);
            List<Room> r = new ArrayList<>(rooms);
            Collections.shuffle(a, random);
            Collections.shuffle(r, random);
            ClusterResult shuffled = Allocator.allocate(new ClusterInput(a, r, W), KEEP);
            assertThat(shuffled.placements()).containsExactlyInAnyOrderElementsOf(first.placements());
            assertThat(shuffled.exceptions()).containsExactlyInAnyOrderElementsOf(first.exceptions());
            assertThat(shuffled.report()).isEqualTo(first.report());
        }
    }

    // ---------------------------------------------------------------- 8. performance

    @Test
    void performance_2000Students_500Rooms_under2s() {
        Random random = new Random(42);
        List<Applicant> apps = new ArrayList<>();
        for (long s = 1; s <= 2000; s++) {
            apps.add(new Applicant(s, T0.plusSeconds(random.nextInt(100_000)),
                    new Person(s, "K" + (17 + random.nextInt(4)), "M" + random.nextInt(5),
                            random.nextInt(3) == 0 ? null : randomAnswers(random)), null, null));
        }
        List<Room> rooms = new ArrayList<>();
        for (long k = 1; k <= 500; k++) {
            rooms.add(room(k, String.valueOf(1000 + k), 4, 4));
        }
        Allocator.allocate(new ClusterInput(apps.subList(0, 200), rooms, W), KEEP); // warm-up
        long start = System.nanoTime();
        ClusterResult r = Allocator.allocate(new ClusterInput(apps, rooms, W), KEEP);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertThat(r.placements()).hasSize(2000);
        assertThat(ms).as("allocation took %d ms", ms).isLessThan(2000);
    }
}
