package vn.edu.fpt.campusstay.allocation;

import vn.edu.fpt.campusstay.allocation.Compatibility.Pair;
import vn.edu.fpt.campusstay.allocation.Compatibility.Weights;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Room allocation for one cluster (room type × gender), spec slice 6 §4. A pure function: the same input always gives
 * the same result, whatever order the lists come in. Ties break by paid_at, then student id; rooms go building → floor
 * → room number, beds by label.
 */
public final class Allocator {

    private Allocator() {}

    /** {@code answers}: question code → 1..5, null when the survey was never done. */
    public record Person(long studentId, String cohort, String major, Map<String, Integer> answers) {}

    public record Applicant(long applicationId, Instant paidAt, Person person, Long groupId, String groupCode) {}

    public record Bed(long id, String label) {}

    /** {@code totalBeds}: active beds of the room; {@code occupants}: students already booked in it this term. */
    public record Room(long roomId, String buildingCode, int floor, String roomNumber, int totalBeds, List<Bed> freeBeds,
                       List<Person> occupants) {}

    public record Options(boolean splitOversizedGroups) {}

    public record ClusterInput(List<Applicant> applicants, List<Room> rooms, Weights weights) {}

    /** {@code score}: average S with the final roommates, null when alone; {@code pairs}: one per roommate. */
    public record Placement(long applicationId, long studentId, long bedSpaceId, long roomId, Double score, String reason,
                            List<Pair> pairs) {}

    public record Unplaced(long applicationId, long studentId, String code, String message) {}

    /** A room that received at least one newcomer. {@code avgScore}: over every pair in the room, null if alone. */
    public record RoomOutcome(long roomId, List<Long> occupantIds, List<Long> newcomerIds, Double avgScore) {}

    public record Report(int freeBedsBefore, int toPlace, int placed, double occupancyRate, Double avgScore,
                         int partialRooms, int groupsKept, int groupsSplit, int groupsException) {}

    public record ClusterResult(List<Placement> placements, List<Unplaced> exceptions, List<RoomOutcome> rooms, Report report) {}

    public static final String GROUP_TOO_LARGE = "GROUP_TOO_LARGE";
    public static final String NO_BED = "NO_BED";
    public static final String ROOM_TYPE_INACTIVE = "ROOM_TYPE_INACTIVE";

    private static final Comparator<Applicant> PAID_ORDER =
            Comparator.comparing(Applicant::paidAt).thenComparingLong(a -> a.person().studentId());

    // ---------------------------------------------------------------- run state

    /** A student in a room or waiting: answers as an array in one question order, for the hot loop. */
    private record Node(Applicant app, Person person, int[] answers) {}

    private static final class RoomState {
        final Room room;
        final List<Bed> free;
        final List<Node> members = new ArrayList<>();
        final List<Long> newcomers = new ArrayList<>();

        RoomState(Room room, List<Node> occupants) {
            this.room = room;
            this.free = new ArrayList<>(room.freeBeds());
            this.free.sort(Comparator.comparing(Bed::label).thenComparingLong(Bed::id));
            this.members.addAll(occupants);
        }
    }

    private record Seat(Node node, long bedId, RoomState room, String reason) {}

    private static final class Run {
        final Weights w;
        final String[] codes;
        final int[] weights;
        final List<Seat> seats = new ArrayList<>();
        final List<Unplaced> exceptions = new ArrayList<>();

        Run(Weights w) {
            this.w = w;
            this.codes = w.questions().keySet().stream().sorted().toArray(String[]::new);
            this.weights = new int[codes.length];
            for (int i = 0; i < codes.length; i++) {
                weights[i] = w.questions().get(codes[i]);
            }
        }

        Node node(Applicant app, Person p) {
            int[] v = null;
            if (p.answers() != null) {
                v = new int[codes.length];
                for (int i = 0; i < codes.length; i++) {
                    Integer a = p.answers().get(codes[i]);
                    v[i] = a == null ? 0 : a;
                }
            }
            return new Node(app, p, v);
        }

        double s(Node a, Node b) {
            return Compatibility.total(a.answers(), b.answers(), weights, a.person().cohort(), b.person().cohort(),
                    a.person().major(), b.person().major(), w);
        }

        void seat(Node n, RoomState r, String reason) {
            Bed bed = r.free.removeFirst();
            r.members.add(n);
            r.newcomers.add(n.person().studentId());
            seats.add(new Seat(n, bed.id(), r, reason));
        }

        void except(Node n, String code, String message) {
            exceptions.add(new Unplaced(n.app().applicationId(), n.person().studentId(), code, message));
        }
    }

    // ---------------------------------------------------------------- algorithm

    public static ClusterResult allocate(ClusterInput in, Options options) {
        Run run = new Run(in.weights());
        List<Applicant> apps = new ArrayList<>(in.applicants());
        apps.sort(PAID_ORDER);
        List<RoomState> rooms = in.rooms().stream()
                .sorted(Comparator.comparing(Room::buildingCode).thenComparingInt(Room::floor)
                        .thenComparingInt(r -> r.roomNumber().length()).thenComparing(Room::roomNumber)
                        .thenComparingLong(Room::roomId))
                .map(r -> new RoomState(r, r.occupants().stream().map(p -> run.node(null, p)).toList()))
                .toList();
        int freeBefore = rooms.stream().mapToInt(r -> r.free.size()).sum();

        Map<Long, List<Node>> byGroup = new LinkedHashMap<>(); // first member = earliest payer
        List<Node> singles = new ArrayList<>();
        for (Applicant a : apps) {
            Node n = run.node(a, a.person());
            if (a.groupId() == null) {
                singles.add(n);
            } else {
                byGroup.computeIfAbsent(a.groupId(), k -> new ArrayList<>()).add(n);
            }
        }
        List<List<Node>> groups = new ArrayList<>();
        for (List<Node> g : byGroup.values()) {
            if (g.size() == 1) {
                singles.add(g.getFirst());
            } else {
                groups.add(g);
            }
        }
        singles.sort(Comparator.comparing(Node::app, PAID_ORDER));
        groups.sort(Comparator.<List<Node>>comparingInt(List::size).reversed()
                .thenComparing(g -> g.getFirst().app(), PAID_ORDER));

        // Step 1 — groups, best-fit, never split unless allowed.
        int kept = 0;
        int split = 0;
        int failed = 0;
        for (List<Node> g : groups) {
            String code = g.getFirst().app().groupCode();
            RoomState fit = bestFit(rooms, g.size());
            if (fit != null) {
                g.forEach(n -> run.seat(n, fit, "xếp theo nhóm " + code));
                kept++;
            } else if (!options.splitOversizedGroups()) {
                g.forEach(n -> run.except(n, GROUP_TOO_LARGE, "Nhóm " + code + " có " + g.size()
                        + " người, không phòng nào còn đủ chỗ cho cả nhóm"));
                failed++;
            } else {
                split++;
                int next = 0;
                while (next < g.size()) {
                    int max = rooms.stream().mapToInt(r -> r.free.size()).max().orElse(0);
                    if (max == 0) {
                        g.subList(next, g.size()).forEach(n -> run.except(n, NO_BED, "Hết giường trống"));
                        break;
                    }
                    int part = Math.min(g.size() - next, max);
                    RoomState r = bestFit(rooms, part);
                    for (Node n : g.subList(next, next + part)) {
                        run.seat(n, r, "xếp theo nhóm " + code + " (nhóm bị tách)");
                    }
                    next += part;
                }
            }
        }

        boolean[] taken = new boolean[singles.size()];
        // Step 2 — rooms that already have someone.
        for (RoomState r : rooms) {
            if (!r.members.isEmpty() && !r.free.isEmpty()) {
                fill(run, r, singles, taken, "lấp phòng đang có người");
            }
        }
        // Step 3 — empty rooms: earliest payer as seed, then best average; one room full before the next.
        for (RoomState r : rooms) {
            if (r.members.isEmpty() && !r.free.isEmpty()) {
                int seed = firstFree(taken);
                if (seed < 0) {
                    break;
                }
                taken[seed] = true;
                run.seat(singles.get(seed), r, "hạt giống phòng trống (trả tiền sớm nhất)");
                fill(run, r, singles, taken, "ghép vào phòng mới");
            }
        }
        // Step 4 — no bed left.
        for (int i = 0; i < singles.size(); i++) {
            if (!taken[i]) {
                run.except(singles.get(i), NO_BED, "Hết giường trống");
            }
        }
        return result(run, rooms, apps.size(), freeBefore, kept, split, failed);
    }

    /** Fewest beds left over, then a fully empty room, then room order. */
    private static RoomState bestFit(List<RoomState> rooms, int n) {
        RoomState best = null;
        for (RoomState r : rooms) {
            if (r.free.size() < n) {
                continue;
            }
            if (best == null || r.free.size() < best.free.size()
                    || r.free.size() == best.free.size() && r.members.isEmpty() && !best.members.isEmpty()) {
                best = r;
            }
        }
        return best;
    }

    /** Each free bed takes the waiting single with the best average S with the room (sums kept incrementally). */
    private static void fill(Run run, RoomState r, List<Node> singles, boolean[] taken, String reason) {
        double[] sums = new double[singles.size()];
        for (int i = 0; i < singles.size(); i++) {
            if (!taken[i]) {
                for (Node m : r.members) {
                    sums[i] += run.s(singles.get(i), m);
                }
            }
        }
        while (!r.free.isEmpty()) {
            int best = -1;
            for (int i = 0; i < singles.size(); i++) {
                if (!taken[i] && (best < 0 || sums[i] > sums[best])) {
                    best = i;
                }
            }
            if (best < 0) {
                return;
            }
            taken[best] = true;
            Node chosen = singles.get(best);
            long avg = Math.round(sums[best] / r.members.size());
            run.seat(chosen, r, reason + ", điểm " + avg + " với phòng");
            for (int i = 0; i < singles.size(); i++) {
                if (!taken[i]) {
                    sums[i] += run.s(singles.get(i), chosen);
                }
            }
        }
    }

    private static int firstFree(boolean[] taken) {
        for (int i = 0; i < taken.length; i++) {
            if (!taken[i]) {
                return i;
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------- output

    private static ClusterResult result(Run run, List<RoomState> rooms, int toPlace, int freeBefore, int kept, int split, int failed) {
        Map<Long, Double> roomAvg = new HashMap<>();
        double pairSum = 0;
        int pairCount = 0;
        int occupied = 0;
        int total = 0;
        int partial = 0;
        List<RoomOutcome> outcomes = new ArrayList<>();
        for (RoomState r : rooms) {
            occupied += r.members.size();
            total += r.room.totalBeds();
            if (!r.free.isEmpty() && !r.members.isEmpty()) {
                partial++;
            }
            double sum = 0;
            int count = 0;
            for (int i = 0; i < r.members.size(); i++) {
                for (int j = i + 1; j < r.members.size(); j++) {
                    sum += run.s(r.members.get(i), r.members.get(j));
                    count++;
                }
            }
            pairSum += sum;
            pairCount += count;
            Double avg = count == 0 ? null : round(sum / count);
            roomAvg.put(r.room.roomId(), avg);
            if (!r.newcomers.isEmpty()) {
                List<Long> occupants = r.room.occupants().stream().map(Person::studentId).toList();
                outcomes.add(new RoomOutcome(r.room.roomId(), occupants, List.copyOf(r.newcomers), avg));
            }
        }
        List<Placement> placements = new ArrayList<>();
        for (Seat seat : run.seats) {
            List<Pair> pairs = new ArrayList<>();
            double sum = 0;
            for (Node m : seat.room().members) {
                if (m != seat.node()) {
                    Pair p = Compatibility.score(seat.node().person(), m.person(), run.w);
                    sum += p.total();
                    pairs.add(new Pair(p.otherStudentId(), round(p.total()), round(p.lifestyle()), p.sameCohort(), p.sameMajor()));
                }
            }
            placements.add(new Placement(seat.node().app().applicationId(), seat.node().person().studentId(), seat.bedId(),
                    seat.room().room.roomId(), pairs.isEmpty() ? null : round(sum / pairs.size()), seat.reason(), pairs));
        }
        Report report = new Report(freeBefore, toPlace, placements.size(),
                total == 0 ? 0 : Math.round(10_000.0 * occupied / total) / 10_000.0,
                pairCount == 0 ? null : round(pairSum / pairCount), partial, kept, split, failed);
        return new ClusterResult(placements, run.exceptions, outcomes, report);
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
