package vn.edu.fpt.campusstay.roomcheck;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checking rooms against the register and handing in the result (spec 2026-12-23-kiem-tra-phong §4.3–4.5). */
class CheckRunIT extends CheckTestBase {

    long room101;
    long room102;
    long a;
    long run;

    /** A weekly schedule's first run, open since 10/12, over two rooms; {@code a} lives in 101/B1. */
    @BeforeEach
    void anOpenRun() throws Exception {
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        a = livingIn("SE420001", room101, "B1");
        schedule("ALL", "WEEKLY", "2026-12-10", 3);
        tickAfter(1);
        run = lastRun();
    }

    String path(long runId, long roomId) {
        return RUNS + "/" + runId + "/rooms/" + roomId;
    }

    /** What the form shows now, with these findings ({@code asset id → condition}) and a note on each. */
    String findings(long roomId, Map<Long, String> found) throws Exception {
        return seen(roomId, edit(read(call(staff, "GET", path(run, roomId), null).andExpect(status().isOk()), "$.lines"), found,
                "Hỏng khi kiểm tra", List.of()));
    }

    /** The same body from someone who has the room's last save on screen. */
    String seen(long roomId, String body) throws Exception {
        String at = read(call(staff, "GET", path(run, roomId), null), "$.room.checkedAt");
        return at == null ? body : body.replaceFirst("\\{", "{\"checkedAt\":\"" + at + "\",");
    }

    static String edit(List<Map<String, Object>> lines, Map<Long, String> found, String note, List<String> photoIds) {
        String items = lines.stream().map(l -> {
            long id = ((Number) l.get("assetId")).longValue();
            String to = found.getOrDefault(id, (String) l.get("before"));
            return "{\"assetId\":%d,\"before\":\"%s\",\"condition\":\"%s\"%s}".formatted(id, l.get("before"), to,
                    note != null && found.containsKey(id) ? ",\"note\":\"" + note + "\"" : "");
        }).collect(Collectors.joining(","));
        return "{\"items\":[%s],\"photoIds\":%s}".formatted(items,
                photoIds.stream().map(p -> "\"" + p + "\"").collect(Collectors.joining(",", "[", "]")));
    }

    ResultActions save(long roomId, String body) throws Exception {
        return call(staff, "PUT", path(run, roomId), body);
    }

    void saveAsIs(long runId, long roomId) throws Exception {
        List<Map<String, Object>> lines = read(call(staff, "GET", path(runId, roomId), null), "$.lines");
        call(staff, "PUT", path(runId, roomId), edit(lines, Map.of(), null, List.of())).andExpect(status().isOk());
    }

    ResultActions submit(long runId, boolean confirmed) throws Exception {
        return call(staff, "POST", RUNS + "/" + runId + "/submit", "{\"confirmed\":" + confirmed + "}");
    }

    String condition(long asset) {
        return jdbc.sql("SELECT condition FROM room_assets WHERE id = ?").param(asset).query(String.class).single();
    }

    void set(long asset, String condition) {
        jdbc.sql("UPDATE room_assets SET condition = ? WHERE id = ?").params(condition, asset).update();
    }

    long tickets(long asset) {
        return count("SELECT count(*) FROM maintenance_requests WHERE asset_id = ?", asset);
    }

    // ---------------------------------------------------------------- saving a room

    @Test
    void theFormFollowsTheRegister() throws Exception {
        set(asset(room101, null, "CURTAIN"), "MISSING");
        call(staff, "GET", path(run, room101), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", hasSize(4 * 4 + 13))).andExpect(jsonPath("$.room.status").value("PENDING"))
                .andExpect(jsonPath("$.lines[?(@.itemName == 'Rèm')].before").value("MISSING"))
                .andExpect(jsonPath("$.lines[?(@.itemName == 'Rèm')].condition").value("MISSING"));
        call(staff, "GET", path(run, 9999), null).andExpect(status().isNotFound());
        call(staff, "GET", path(9999, room101), null).andExpect(status().isNotFound());
    }

    @Test
    void savingTellsTheRegister() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        long curtain = asset(room101, null, "CURTAIN");
        save(room101, findings(room101, Map.of(desk, "DAMAGED", curtain, "MISSING"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.room.status").value("DONE")).andExpect(jsonPath("$.room.broken").value(2))
                .andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].requestCode").isNotEmpty());
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        assertThat(condition(curtain)).isEqualTo("MISSING");
        assertThat(jdbc.sql("SELECT source || ' ' || source_id || ' ' || note FROM room_asset_events").query(String.class).list())
                .containsExactlyInAnyOrder("CHECK " + run + " Hỏng khi kiểm tra", "CHECK " + run + " Hỏng khi kiểm tra");
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isEqualTo(2);
        call(staff, "GET", RUNS + "/" + run, null).andExpect(jsonPath("$.run.done").value(1)).andExpect(jsonPath("$.run.rooms").value(2))
                .andExpect(jsonPath("$.run.broken").value(2)).andExpect(jsonPath("$.rooms[0].roomLabel").value("DOM_A-101"))
                .andExpect(jsonPath("$.rooms[0].checkedBy").isNotEmpty()).andExpect(jsonPath("$.rooms[1].status").value("PENDING"));
    }

    @Test
    void alreadyBrokenGetsATicketToo_openTicketIsKept() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        long bed = asset(room101, "B1", "BED");
        set(desk, "DAMAGED");
        set(bed, "DAMAGED");
        call(token(a), "POST", "/me/maintenance-requests", """
                {"category":"FURNITURE","description":"Giường kêu","urgency":"NORMAL","staffMayEnter":true,"assetId":%d}""".formatted(bed))
                .andExpect(status().isCreated());
        save(room101, findings(room101, Map.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[?(@.assetId == " + bed + ")].requestId").isNotEmpty());
        assertThat(tickets(desk)).isEqualTo(1);
        assertThat(tickets(bed)).isEqualTo(1);
    }

    @Test
    void foundFixedGoesBackToOk() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        set(desk, "DAMAGED");
        save(room101, findings(room101, Map.of(desk, "OK"))).andExpect(status().isOk());
        assertThat(condition(desk)).isEqualTo("OK");
        assertThat(tickets(desk)).isZero();
    }

    @Test
    void savingAgainOpensNoSecondTicket_andKeepsWhatWasBefore() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        save(room101, findings(room101, Map.of(desk, "DAMAGED"))).andExpect(status().isOk());
        call(staff, "GET", path(run, room101), null)
                .andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].before").value("DAMAGED"))
                .andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].note").value("Hỏng khi kiểm tra"));
        save(room101, findings(room101, Map.of())).andExpect(status().isOk());
        assertThat(tickets(desk)).isEqualTo(1);
        submit(run, true).andExpect(status().isOk());
        call(staff, "GET", path(run, room101), null)
                .andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].before").value("OK"))
                .andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].condition").value("DAMAGED"));
    }

    @Test
    void twoStaffSaveTheSameRoom() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        String body = findings(room101, Map.of(desk, "DAMAGED"));
        List<CompletableFuture<Integer>> both = List.of(1, 2).stream().map(i -> CompletableFuture.supplyAsync(() -> {
            try {
                return save(room101, body).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        assertThat(both.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(200, 409);
        assertThat(tickets(desk)).isEqualTo(1);
    }

    /** Nothing in the register differs, yet a form loaded before a colleague's save must not wipe their photos and note. */
    @Test
    void savedMeanwhileByAColleague() throws Exception {
        String late = findings(room101, Map.of());
        String first = edit(read(call(staff, "GET", path(run, room101), null), "$.lines"), Map.of(), null, List.of(staffPhoto()));
        save(room101, first.replaceFirst("\\{", "{\"note\":\"Tường ẩm\",")).andExpect(status().isOk());
        save(room101, late).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROOM_CHANGED"));
        call(staff, "GET", path(run, room101), null).andExpect(jsonPath("$.note").value("Tường ẩm")).andExpect(jsonPath("$.photoIds", hasSize(1)));
        save(room101, findings(room101, Map.of())).andExpect(status().isOk());
    }

    /** Marked as fixed, then found still broken: the same ticket goes back to work instead of closing by itself. */
    @Test
    void ticketWaitingForTheStudentIsReopened() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        call(token(a), "POST", "/me/maintenance-requests", """
                {"category":"FURNITURE","description":"Bàn gãy","urgency":"NORMAL","staffMayEnter":true,"assetId":%d}""".formatted(desk))
                .andExpect(status().isCreated());
        long ticket = count("SELECT max(id) FROM maintenance_requests");
        call(manager, "POST", "/admin/maintenance-requests/" + ticket + "/take", null).andExpect(status().isOk());
        call(manager, "POST", "/admin/maintenance-requests/" + ticket + "/resolve", "{\"note\":\"Đã sửa\"}").andExpect(status().isOk());
        save(room101, findings(room101, Map.of(desk, "DAMAGED"))).andExpect(status().isOk());
        assertThat(tickets(desk)).isEqualTo(1);
        assertThat(jdbc.sql("SELECT status || ' ' || (confirm_by IS NULL AND resolved_at IS NULL) FROM maintenance_requests WHERE id = ?")
                .param(ticket).query(String.class).single()).isEqualTo("IN_PROGRESS true");
        assertThat(jdbc.sql("SELECT note FROM maintenance_request_events WHERE request_id = ? AND kind = 'REOPENED'").param(ticket)
                .query(String.class).list()).containsExactly("KP-%06d: Hỏng khi kiểm tra".formatted(run));
        tickAfter(5);
        assertThat(jdbc.sql("SELECT status FROM maintenance_requests WHERE id = ?").param(ticket).query(String.class).single())
                .isEqualTo("IN_PROGRESS");
    }

    @Test
    void registerChangedMeanwhile() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        long bed = asset(room101, "B1", "BED");
        String condition = findings(room101, Map.of(desk, "DAMAGED"));
        set(bed, "DAMAGED");
        String added = findings(room101, Map.of(desk, "DAMAGED"));
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(asset(room101, "B2", "BED")).update();
        String removed = findings(room101, Map.of(desk, "DAMAGED"));
        jdbc.sql("UPDATE room_assets SET removed_at = NULL WHERE removed_at IS NOT NULL").update();
        for (String stale : List.of(condition, removed, "{\"items\":[]}")) {
            save(room101, stale).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSETS_CHANGED"));
        }
        assertThat(condition(desk)).isEqualTo("OK");
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isZero();
        assertThat(count("SELECT count(*) FROM check_run_rooms WHERE status <> 'PENDING'")).isZero();
        save(room101, added).andExpect(status().isOk());
    }

    @Test
    void noteRequiredForNewDamage() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        List<Map<String, Object>> lines = read(call(staff, "GET", path(run, room101), null), "$.lines");
        for (String note : new String[] {null, "  "}) {
            save(room101, edit(lines, Map.of(desk, "DAMAGED"), note, List.of())).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("NOTE_REQUIRED")).andExpect(jsonPath("$.details.assetId").value(desk));
        }
        save(room101, edit(lines, Map.of(desk, "DAMAGED"), "x".repeat(501), List.of())).andExpect(status().isBadRequest());
        assertThat(condition(desk)).isEqualTo("OK");
    }

    String staffPhoto() throws Exception {
        return read(mvc.perform(multipart(API + "/admin/files").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", jpeg(1)))
                .header("Authorization", staff)).andExpect(status().is2xxSuccessful()), "$.id");
    }

    @Test
    void photos() throws Exception {
        List<Map<String, Object>> lines = read(call(staff, "GET", path(run, room101), null), "$.lines");
        List<String> eleven = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add(staffPhoto());
        }
        save(room101, edit(lines, Map.of(), null, eleven)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TOO_MANY_PHOTOS"));
        List<String> two = eleven.subList(0, 2);
        save(room101, edit(lines, Map.of(), null, two)).andExpect(status().isOk()).andExpect(jsonPath("$.photoIds", hasSize(2)));
        save(room101, seen(room101, edit(lines, Map.of(), null, List.of(two.get(0), eleven.get(5))))).andExpect(status().isOk());
        call(staff, "GET", path(run, room101), null).andExpect(jsonPath("$.photoIds", hasSize(2)));
        List<Map<String, Object>> other = read(call(staff, "GET", path(run, room102), null), "$.lines");
        save(room102, edit(other, Map.of(), null, List.of(two.get(0)))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        String onRecord = eleven.get(9);
        jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, photo_paths, created_at)
                        SELECT id, 'CHECK_IN', '[]', ARRAY[CAST(? AS text)], now() FROM bookings WHERE student_id = ?""").params(onRecord, a).update();
        save(room102, edit(other, Map.of(), null, List.of(onRecord))).andExpect(status().isUnprocessableContent());
        call(token(a), "GET", "/files/" + two.get(0), null).andExpect(status().isNotFound());
    }

    @Test
    void unreachableThenDone() throws Exception {
        call(staff, "POST", path(run, room101) + "/unreachable", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.room.status").value("UNREACHABLE"));
        save(room101, findings(room101, Map.of())).andExpect(status().isOk()).andExpect(jsonPath("$.room.status").value("DONE"));
        call(staff, "POST", path(run, room101) + "/unreachable", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    /** The student leaves and the room is closed while the run is open: it is still checked and handed in. */
    @Test
    void roomEmptiesDuringTheRun() throws Exception {
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT'").update();
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(room101).update();
        saveAsIs(run, room101);
        submit(run, true).andExpect(status().isOk()).andExpect(jsonPath("$.followUpId").isNotEmpty());
    }

    // ---------------------------------------------------------------- handing in

    @Test
    void submitAsksFirst() throws Exception {
        long c = livingIn("SE420002", room102, "B1");
        saveAsIs(run, room101);
        call(staff, "POST", path(run, room102) + "/unreachable", null).andExpect(status().isOk());
        long before = notices(a);
        submit(run, false).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROOMS_LEFT"))
                .andExpect(jsonPath("$.details.pending").value(0)).andExpect(jsonPath("$.details.unreachable").value(1));
        long followUp = ((Number) read(submit(run, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("SUBMITTED")), "$.followUpId")).longValue();
        assertThat(roomsOf(followUp)).containsExactly("102");
        call(staff, "GET", RUNS + "/" + followUp, null).andExpect(jsonPath("$.run.startsOn").value("2026-12-10"))
                .andExpect(jsonPath("$.run.dueOn").value("2026-12-12")).andExpect(jsonPath("$.run.status").value("OPEN"))
                .andExpect(jsonPath("$.run.followUpOfCode").value("KP-%06d".formatted(run)));
        assertThat(notices(c)).isEqualTo(1);
        assertThat(notices(a)).isEqualTo(before);
    }

    @Test
    void everythingChecked_noFollowUp() throws Exception {
        saveAsIs(run, room101);
        saveAsIs(run, room102);
        submit(run, false).andExpect(status().isOk()).andExpect(jsonPath("$.followUpId").isEmpty());
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(1);
    }

    @Test
    void followUpHasNoFollowUp() throws Exception {
        long followUp = ((Number) read(submit(run, true), "$.followUpId")).longValue();
        submit(followUp, false).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROOMS_LEFT"));
        submit(followUp, true).andExpect(status().isOk()).andExpect(jsonPath("$.followUpId").isEmpty());
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(2);
    }

    @Test
    void submittedIsReadOnly() throws Exception {
        long desk = asset(room101, "B1", "DESK");
        save(room101, findings(room101, Map.of(desk, "DAMAGED"))).andExpect(status().isOk());
        String body = findings(room101, Map.of());
        submit(run, true).andExpect(status().isOk());
        save(room101, body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RUN_SUBMITTED"));
        call(staff, "POST", path(run, room102) + "/unreachable", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_SUBMITTED"));
        submit(run, true).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RUN_SUBMITTED"));
        set(desk, "OK");
        call(staff, "GET", path(run, room101), null).andExpect(jsonPath("$.lines[?(@.assetId == " + desk + ")].condition").value("DAMAGED"));
        call(staff, "GET", path(run, room102), null).andExpect(jsonPath("$.lines", hasSize(0)));
    }

    @Test
    void scheduleRunsAgainWhileTheFollowUpIsOpen() throws Exception {
        submit(run, true).andExpect(status().isOk());
        assertThat(tickAfter(8)).anyMatch(s -> s.startsWith("Mở đợt kiểm"));
        assertThat(count("SELECT count(*) FROM check_runs WHERE status = 'OPEN'")).isEqualTo(2);
    }

    // ---------------------------------------------------------------- reading

    @Test
    void listed() throws Exception {
        submit(run, true);
        tickAfter(5);
        call(staff, "GET", RUNS, null).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].status").value("OPEN")).andExpect(jsonPath("$.items[0].overdue").value(true))
                .andExpect(jsonPath("$.items[1].overdue").value(false)).andExpect(jsonPath("$.items[1].scheduleName").value("Kiểm tra tòa A"));
        call(staff, "GET", RUNS + "?status=SUBMITTED&buildingId=" + buildingA, null).andExpect(jsonPath("$.total").value(1));
        call(staff, "GET", RUNS + "?buildingId=999", null).andExpect(jsonPath("$.total").value(0));
        call(staff, "GET", RUNS + "?status=NOPE", null).andExpect(status().isBadRequest());
    }

    @Test
    void roles() throws Exception {
        for (String who : new String[] {bearer(Role.SUPER_ADMIN), token(a)}) {
            call(who, "GET", RUNS, null).andExpect(status().isForbidden());
            call(who, "GET", RUNS + "/" + run, null).andExpect(status().isForbidden());
            call(who, "GET", path(run, room101), null).andExpect(status().isForbidden());
            call(who, "PUT", path(run, room101), "{\"items\":[]}").andExpect(status().isForbidden());
            call(who, "POST", path(run, room101) + "/unreachable", null).andExpect(status().isForbidden());
            call(who, "POST", RUNS + "/" + run + "/submit", "{\"confirmed\":true}").andExpect(status().isForbidden());
        }
        call(manager, "GET", RUNS, null).andExpect(status().isOk());
    }

    @Test
    void auditRows() throws Exception {
        saveAsIs(run, room101);
        submit(run, true);
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE action LIKE 'CHECK_R%' ORDER BY id").query(String.class).list())
                .containsExactly("CHECK_ROOM_SAVE", "CHECK_RUN_SUBMIT");
    }

    // ---------------------------------------------------------------- money stays at check-out (§4.5)

    long bookingOf(long student) {
        return count("SELECT id FROM bookings WHERE student_id = ?", student);
    }

    /** What leaving now would cost with the desk broken, or with everything fine. */
    void leavingCosts(long student, boolean deskBroken, int amount) throws Exception {
        String body = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}"
                .formatted(items(deskBroken ? Map.of("DESK", "DAMAGED") : Map.of()));
        String path = "/admin/bookings/" + bookingOf(student) + "/check-out";
        call(staff, "POST", path + "/preview", body).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(amount));
        call(staff, "POST", path, body).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(amount));
    }

    void deskFoundBroken(String bed) throws Exception {
        save(room101, findings(room101, Map.of(asset(room101, bed, "DESK"), "DAMAGED"))).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
        assertThat(count("SELECT count(*) FROM damage_charges")).isZero();
    }

    @Test
    void stillBrokenAtCheckOut_isPaidThen() throws Exception {
        heldDeposit(a);
        checkInRecord(bookingOf(a));
        deskFoundBroken("B1");
        leavingCosts(a, true, 600_000);
    }

    @Test
    void repairedBeforeCheckOut_isFree() throws Exception {
        heldDeposit(a);
        checkInRecord(bookingOf(a));
        deskFoundBroken("B1");
        long ticket = count("SELECT max(id) FROM maintenance_requests");
        call(manager, "POST", "/admin/maintenance-requests/" + ticket + "/take", null).andExpect(status().isOk());
        call(manager, "POST", "/admin/maintenance-requests/" + ticket + "/resolve", "{\"note\":\"Đã thay mặt bàn\"}").andExpect(status().isOk());
        leavingCosts(a, false, 0);
    }

    /** Found while the check-in record is still due: the record closes from the register, so the student never pays. */
    @Test
    void foundBeforeTheCheckInRecord_isFree() throws Exception {
        long b = student("SE420009", Gender.MALE);
        heldDeposit(b);
        long booking = booking(b, bed(room101, "B2"), fall, "ASSIGNED");
        call(token(b), "POST", "/me/bookings/" + booking + "/check-in", null).andExpect(status().isOk());
        deskFoundBroken("B2");
        tickAfter(3);
        assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ? AND auto_accepted", booking)).isEqualTo(1);
        leavingCosts(b, true, 0);
    }
}
