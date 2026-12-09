# Lát 6 — Xếp phòng: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Manager previews a deterministic, explainable allocation of paid applications to beds, commits it safely (stale check + quota locks), hand-assigns exceptions; students see "Phòng của tôi" and get an email.

**Architecture:** New package `vn.edu.fpt.campusstay.allocation`. A pure `Allocator` (no Spring) works on one cluster (room type × gender). `AllocationLoader` reads the cluster inputs from SQL and computes `snapshot_hash` from exactly what it loaded, so preview and commit share one code path. `AllocationService` stores previews in `allocation_batches` (JSONB result), commits with `TransactionTemplate` (quota locks → application row locks → reload/hash → bookings), mails after the transaction.

**Tech Stack:** Spring Boot 4 / Java 21, JdbcClient, Flyway, Jackson 3 (`tools.jackson.databind.json.JsonMapper`), JUnit 5 + AssertJ, Testcontainers PostgreSQL 16, React 19 + antd 6 + TanStack Query.

**Spec:** `docs/superpowers/specs/2026-12-09-lat-6-xep-phong.md` (+ design §6.6, §9.1)

## Global Constraints

- Errors: `ApiError {code, message, details}` via `BusinessException`. Messages Vietnamese, identifiers English.
- Business time only from the injected `Clock`.
- Determinism: every tie breaks by `paid_at` then `student_id`; room order building code → floor → room number; bed order by label (then id).
- `S(u,v)` exactly as design §9.1: lifestyle = 100·(1 − √Σw(u−v)² / √Σw·16) over active questions both answered, else 50; `S = Wl·lifestyle + Wc·[same cohort]·100 + Wm·[same major]·100`, W = setting/100.
- Performance: 2 000 students, 500 rooms × 4 beds in one cluster < 2 s.
- Codes: `TERM_NOT_ALLOCATABLE` 422, `STALE_PREVIEW` 409, `GROUP_TOO_LARGE`, `NO_BED`.
- `/me/room` never returns survey answers or scores.
- Commits as tisou47, no attribution lines.

## Review Focus

1. Two managers commit the same preview at once → exactly one booking set, the other 409 (test 12, real parallel tx).
2. An application cancelled by the manager between preview and commit → commit 409 STALE_PREVIEW, not a booking for a cancelled application (pinned in Task 3: cancel → commit 409).
3. Group whose other members are unpaid/expired → treated as single when only one paid member left (pinned in Task 2 loader test, test 14).
4. Room number ordering "102" vs "1010" and bed "B10" vs "B2" → string order is accepted; stated as a ruling (cost: odd order only with ≥10 beds).
5. Mail server down at commit → commit still succeeds, failure logged (pinned in Task 3: mailSender throws → 200).

---

### Task 1: Compatibility score + Allocator (pure)

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/allocation/Allocator.java` (records + algorithm), `.../allocation/Compatibility.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/allocation/AllocatorTest.java`

**Interfaces (Produces):**
- `Compatibility.Weights(double lifestyle, double cohort, double major, Map<String,Integer> questions)` — percent 0–100 for W; `questions` = active question code → weight.
- `Compatibility.Pair score(Person a, Person b, Weights w)` → `Pair(long otherStudentId, double total, double lifestyle, boolean sameCohort, boolean sameMajor)` (`otherStudentId` = b).
- `Allocator.Person(long studentId, String cohort, String major, Map<String,Integer> answers)` (answers null = not done).
- `Allocator.Applicant(long applicationId, Instant paidAt, Person person, Long groupId, String groupCode)`
- `Allocator.Bed(long id, String label)`; `Allocator.Room(long roomId, String buildingCode, int floor, String roomNumber, int totalBeds, List<Bed> freeBeds, List<Person> occupants)`
- `Allocator.Options(boolean splitOversizedGroups)`; `Allocator.ClusterInput(List<Applicant> applicants, List<Room> rooms, Weights weights)`
- `Allocator.Placement(long applicationId, long studentId, long bedSpaceId, long roomId, Double score, String reason, List<Pair> pairs)` — score = avg S with final roommates (null if alone).
- `Allocator.Unplaced(long applicationId, long studentId, String code, String message)`
- `Allocator.RoomOutcome(long roomId, List<Long> occupantIds, List<Long> newcomerIds, Double avgScore)` (rooms with ≥1 newcomer)
- `Allocator.Report(int freeBedsBefore, int toPlace, int placed, double occupancyRate, Double avgScore, int partialRooms, int groupsKept, int groupsSplit, int groupsException)`
- `Allocator.ClusterResult(List<Placement> placements, List<Unplaced> exceptions, List<RoomOutcome> rooms, Report report)`
- `static ClusterResult Allocator.allocate(ClusterInput in, Options o)`

Algorithm: sort applicants (paidAt, studentId); groups = applicants sharing groupId with ≥2 members, else single. Step 1 groups by size desc, earliest member paidAt, min studentId; best-fit = min(free−N), then fully empty room, then room order; members onto beds in order. No fit: default → all `GROUP_TOO_LARGE`; split → repeat part = min(left, max free) best-fit, `NO_BED` if no free bed; reason "xếp theo nhóm X (nhóm bị tách)". Step 2 occupied rooms in order, each free bed gets the single with the best average S (incremental sum per room: O(N) per pick). Step 3 empty rooms: seed = earliest paid, then best average. Step 4 leftovers `NO_BED`. Reasons: `xếp theo nhóm ABC123`, `lấp phòng đang có người, điểm 82 với phòng`, `hạt giống phòng trống (trả tiền sớm nhất)`, `ghép vào phòng mới, điểm 75 với phòng`. Scores rounded to 1 decimal in output.

- [ ] Step 1: tests 1–8 of spec §9 (identical → 100, opposite → 0, missing survey → 50, hand example `w={A:2,B:1}`, u={A:1,B:5}, v={A:3,B:5}` → lifestyle = 100·(1−√8/√48) ≈ 59.18, S with 60/25/15 same cohort, other major = 0.6·59.18+25 = 60.51; inactive question ignored; group never split; GROUP_TOO_LARGE; split; best-fit 3 → room with 3 left; property 1000 seeded runs; occupied fill best; seed earliest paid; stable/permutation; 2 000 × 500 < 2 s).
- [ ] Step 2: run `./mvnw -q test -Dtest=AllocatorTest` → compile FAIL.
- [ ] Step 3: implement.
- [ ] Step 4: run → PASS. Commit `feat(allocation): thuật toán xếp phòng thuần`.

### Task 2: Schema, loader, preview API

**Files:**
- Create: `backend/src/main/resources/db/migration/V7__allocation.sql`, `.../allocation/AllocationLoader.java`, `.../allocation/AllocationService.java`, `.../allocation/AllocationController.java`
- Modify: `registration/QuotaService.java` (`lock` → public)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/allocation/AllocationTestBase.java`, `AllocationIT.java`

`allocation_batches(id, term_id, room_type_id null, gender null, options jsonb, status PREVIEW|COMMITTED|DISCARDED|STALE, snapshot_hash, result jsonb, created_by → users, created_at, committed_by, committed_at)`, index (term_id, status).

**Interfaces:**
- `AllocationLoader.Snapshot load(long termId, Long roomTypeId, Gender gender, boolean lockApplications)` → `Snapshot(List<Cluster> clusters, String hash)`; `Cluster(long roomTypeId, String roomTypeCode, Gender gender, ClusterInput input, Map<Long, Info> students, Map<Long, RoomInfo> rooms)`. Scope = active room types matching filter × matching genders; clusters with no applicant are hashed but not run. Hash = SHA-256 over sorted lines: apps (id, status, updated_at, group_id), free bed ids, active booking ids, MATCH_WEIGHT_*, active questions (code, weight). With `lockApplications` the app query takes `FOR UPDATE` ordered by id.
- `AllocationService.preview(termId, PreviewRequest(roomTypeId, gender, splitOversizedGroups), userId) → BatchView` — term OPEN/ACTIVE else 422; old PREVIEW of term → DISCARDED.
- `GET /api/v1/admin/terms/{id}/allocation-batches` (list without result), `GET /api/v1/admin/allocation-batches/{id}`, `POST /api/v1/admin/terms/{id}/allocation-batches` (DORM_MANAGER).

- [ ] Tests 9, 13 (first half), 14, 16 (staff 403), 17. Run FAIL → implement → PASS. Commit.

### Task 3: Commit, discard, manual assign, mail

**Files:** Modify `AllocationService`, `AllocationController`; create `.../allocation/AllocationMailer.java`; test `AllocationCommitIT.java`.

- `commit(batchId, userId)`: TransactionTemplate { lock batch row; status ≠ PREVIEW → 409 `BATCH_NOT_PREVIEW`; quota locks ascending (roomTypeId·2+gender.ordinal); `load(..., true)`; hash ≠ → set STALE, return stale signal (tx commits only that update) → 409 `STALE_PREVIEW`; insert bookings ASSIGNED, apps → ALLOCATED where status = PAID_WAITING_ALLOCATION; batch COMMITTED }. `DataIntegrityViolationException` → mark STALE in a new tx, 409 `STALE_PREVIEW`. After tx: mail each placed application.
- `discard(batchId)`: PREVIEW → DISCARDED else 409.
- `assign(applicationId, bedSpaceId, userId)`: term allocatable; quota lock; lock app; PAID_WAITING_ALLOCATION else 409 `INVALID_STATE`; bed in another room type/gender → 422 `BED_WRONG_CLUSTER`; bed not free → 409 `BED_NOT_AVAILABLE`; booking + ALLOCATED; term PREVIEW → STALE; mail.
- `assignableBeds(applicationId)` → `[ {bedSpaceId, label, roomLabel, roomId, freeBeds, occupants} ]`.
- Mailer: subject "Kết quả xếp phòng CampusStay — kỳ X", body building name, room, bed, roommates' names; MailException logged.

- [ ] Tests 10, 11 (new paid app; bed → MAINTENANCE; survey edit does NOT stale; manager cancel → stale), 12 (two threads, latch, mvc), 13 second half, 15, mail failure → still 200. FAIL → implement → PASS. Commit.

### Task 4: Student "Phòng của tôi"

- `GET /api/v1/me/room?termId=` in `AllocationController`-sibling `MyRoomController` → `MyRoom(termId, termName, status ALLOCATED|WAITING|NONE, buildingName, roomNumber, bedLabel, roommates[{fullName, studentCode, cohort, major}])`. termId default: the term of the student's latest active application (else latest booking).
- [ ] Test 16 (student sees own room, roommates, no `lifestyle`/score keys; another student's data not reachable). Commit.

### Task 5: Demo seed

- `R__demo_data.sql`: 40 simulated students sv061..sv100 (i odd male), 2/3 with survey (i % 3 ≠ 0), SPRING_2027 NEW applications PAID_WAITING_ALLOCATION, invoice PAID (ROOM_FEE + DEPOSIT lines), deposit HELD. Groups: male R8_FAN ×7 (61..73 odd, code `GRP7MX`), male R4_AC ×3 (75,77,79 `GRP3MX`), female R6_AC ×4 (62..68 `GRP4FX`), female R4_AC ×2 (70,72 `GRP2FX`). Lock beds B7/B8 of male R8 rooms (MAINTENANCE, note "Giả lập: khóa để demo nhóm quá lớn") so no male R8 room has 7 free beds.
- Update `DemoSeedIT` counts; add assertion: preview of SPRING_2027 has a GROUP_TOO_LARGE exception for 7 students.
- README: one paragraph on the demo allocation.

### Task 6: Frontend

- `api/types.ts`: batch, cluster, placement, room outcome, my room types.
- `pages/AllocationTab.tsx` (term detail tab "Xếp phòng"): filters + switch + "Xem trước"; cluster cards (Statistic); room list (newcomer rooms highlighted, avg score) → Drawer with members (reason) + pair table; exceptions table with "Xếp tay" → modal with assignable beds; "Xác nhận xếp phòng" Modal.confirm with booking count; STALE → Alert + "Chạy lại"; history table.
- `pages/student/MyRoomPage.tsx` + nav "Phòng của tôi" + route.
- `npm test && npm run build` pass.
