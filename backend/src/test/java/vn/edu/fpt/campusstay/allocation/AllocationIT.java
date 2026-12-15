package vn.edu.fpt.campusstay.allocation;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 6 §9 tests 9–17 on a real PostgreSQL. */
class AllocationIT extends AllocationTestBase {

    static final String QUIET = "{\"SLEEP_TIME\":1,\"WAKE_TIME\":1,\"CLEANLINESS\":5,\"NOISE\":1,\"GUESTS\":1,\"STUDY_IN_ROOM\":5}";

    // ---------------------------------------------------------------- 9. preview writes nothing else

    // R5: TC-192
    @Test
    void preview_writesOnlyTheBatch() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long a1 = paidApp(student("SE180001", Gender.MALE, QUIET), r4);
        long a2 = paidApp(student("SE180002", Gender.MALE), r4);

        preview(manager, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PREVIEW"))
                .andExpect(jsonPath("$.bookingCount").value(2))
                .andExpect(jsonPath("$.result.clusters[0].report.toPlace").value(2))
                .andExpect(jsonPath("$.result.clusters[0].report.placed").value(2))
                .andExpect(jsonPath("$.result.clusters[0].rooms[0].roomId").value(room))
                .andExpect(jsonPath("$.result.clusters[0].rooms[0].label").value("DOM_A-101"))
                .andExpect(jsonPath("$.result.clusters[0].placements[0].reason").value("hạt giống phòng trống (trả tiền sớm nhất)"))
                .andExpect(jsonPath("$.result.clusters[0].placements[1].pairs[0].lifestyle").value(50.0));

        assertThat(count("SELECT count(*) FROM bookings")).isZero();
        assertThat(appStatus(a1)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(appStatus(a2)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(count("SELECT count(*) FROM allocation_batches WHERE status = 'PREVIEW'")).isEqualTo(1);
    }

    @Test
    void paidApplicationOfInactiveRoomType_isException() throws Exception {
        room(r4, "101", Gender.MALE);
        long app = paidApp(student("SE180001", Gender.MALE), r4);
        jdbc.sql("UPDATE room_types SET active = FALSE WHERE id = ?").param(r4).update();

        preview(manager, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.result.clusters[0].roomTypeCode").value("R4"))
                .andExpect(jsonPath("$.result.clusters[0].report.toPlace").value(1))
                .andExpect(jsonPath("$.result.clusters[0].report.placed").value(0))
                .andExpect(jsonPath("$.result.clusters[0].exceptions[0].applicationId").value(app))
                .andExpect(jsonPath("$.result.clusters[0].exceptions[0].code").value("ROOM_TYPE_INACTIVE"))
                .andExpect(jsonPath("$.result.clusters[0].exceptions[0].message").value(org.hamcrest.Matchers.containsString("R4")));
    }

    // ---------------------------------------------------------------- 10. commit

    // R5: TC-160
    @Test
    void commit_createsBookings_allocates_andMailsEachStudent() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long s1 = student("SE180001", Gender.MALE);
        long s2 = student("SE180002", Gender.MALE);
        long a1 = paidApp(s1, r4);
        long a2 = paidApp(s2, r4);
        long batch = previewId();

        commit(batch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMMITTED"))
                .andExpect(jsonPath("$.committedAt").isNotEmpty());

        assertThat(count("SELECT count(*) FROM bookings WHERE status = 'ASSIGNED' AND term_id = ? AND bed_space_id IN "
                + "(SELECT id FROM bed_spaces WHERE room_id = ?)", spring, room)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM bookings WHERE application_id IN (?, ?)", a1, a2)).isEqualTo(2);
        assertThat(appStatus(a1)).isEqualTo("ALLOCATED");
        assertThat(appStatus(a2)).isEqualTo("ALLOCATED");
        assertThat(batchStatus(batch)).isEqualTo("COMMITTED");

        ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(mails.capture());
        SimpleMailMessage toS1 = mails.getAllValues().stream()
                .filter(m -> m.getTo()[0].equals("se180001@fpt.edu.vn")).findFirst().orElseThrow();
        assertThat(toS1.getSubject()).contains("Kết quả xếp phòng");
        assertThat(toS1.getText()).contains("Tòa A").contains("101").contains("B1").contains("Sinh viên SE180002");
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ? AND title LIKE 'Kết quả xếp phòng%'").param(s1)
                .query(String.class).single()).contains("Tòa A", "101", "B1");
        assertThat(count("SELECT count(*) FROM notifications")).isEqualTo(2);
    }

    @Test
    void commit_mailFailure_isLoggedNotRolledBack() throws Exception {
        room(r4, "101", Gender.MALE);
        long a1 = paidApp(student("SE180001", Gender.MALE), r4);
        long batch = previewId();
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));

        commit(batch).andExpect(status().isOk());
        assertThat(appStatus(a1)).isEqualTo("ALLOCATED");
    }

    // ---------------------------------------------------------------- renewal window (BA ruling on PR #6)

    // R5: TC-062
    @Test
    void previewAndCommit_whileRenewalWindowIsOpen_are422() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long a1 = paidApp(student("SE180001", Gender.MALE), r4);
        long batch = previewId(); // no window set yet
        renewalWindow(NOW.minus(DAY), NOW.plus(DAY));

        preview(manager, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_WINDOW_OPEN"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Chưa thể xếp phòng: đợt gia hạn chưa đóng (đóng lúc ")));
        commit(batch).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_WINDOW_OPEN"));
        assertThat(appStatus(a1)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(batchStatus(batch)).isEqualTo("PREVIEW");
        // Manual assign stays allowed: a deliberate pick of one free bed.
        postAs(manager, "/admin/applications/" + a1 + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isOk());
        assertThat(appStatus(a1)).isEqualTo("ALLOCATED");
    }

    // R5: TC-193
    @Test
    void previewAndCommit_afterRenewalWindowClosed_work() throws Exception {
        room(r4, "101", Gender.MALE);
        long a1 = paidApp(student("SE180001", Gender.MALE), r4);
        renewalWindow(NOW.minus(DAY.multipliedBy(2)), NOW);

        commit(previewId()).andExpect(status().isOk());
        assertThat(appStatus(a1)).isEqualTo("ALLOCATED");
    }

    private void renewalWindow(java.time.Instant open, java.time.Instant close) {
        jdbc.sql("UPDATE academic_terms SET renewal_open_at = ?, renewal_close_at = ? WHERE id = ?")
                .params(java.sql.Timestamp.from(open), java.sql.Timestamp.from(close), spring).update();
    }

    // ---------------------------------------------------------------- 11. stale preview

    // R5: TC-196
    @Test
    void stale_whenAnotherApplicationGetsPaid() throws Exception {
        room(r4, "101", Gender.MALE);
        paidApp(student("SE180001", Gender.MALE), r4);
        long late = app(student("SE180002", Gender.MALE), r4, "PENDING_PAYMENT", null);
        long batch = previewId();
        jdbc.sql("UPDATE room_applications SET status = 'PAID_WAITING_ALLOCATION', paid_at = now(), updated_at = now() WHERE id = ?")
                .param(late).update();

        commit(batch).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"))
                .andExpect(jsonPath("$.message").value("Dữ liệu đã thay đổi kể từ lúc xem trước, hãy chạy lại"));
        assertThat(count("SELECT count(*) FROM bookings")).isZero();
        assertThat(batchStatus(batch)).isEqualTo("STALE");
    }

    // R5: TC-194
    @Test
    void stale_whenABedGoesToMaintenance() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        paidApp(student("SE180001", Gender.MALE), r4);
        long batch = previewId();
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(room, "B4")).update();

        commit(batch).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
        assertThat(count("SELECT count(*) FROM bookings")).isZero();
        assertThat(batchStatus(batch)).isEqualTo("STALE");
    }

    @Test
    void stale_whenTheManagerCancelsAnApplication() throws Exception {
        room(r4, "101", Gender.MALE);
        paidApp(student("SE180001", Gender.MALE), r4);
        long a2 = paidApp(student("SE180002", Gender.MALE), r4);
        long batch = previewId();
        postAs(manager, "/admin/applications/" + a2 + "/cancel", "{\"reason\":\"Thôi học\"}").andExpect(status().isOk());

        commit(batch).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
        assertThat(count("SELECT count(*) FROM bookings")).isZero();
    }

    @Test
    void notStale_whenAStudentEditsTheSurvey() throws Exception {
        room(r4, "101", Gender.MALE);
        long s1 = student("SE180001", Gender.MALE, QUIET);
        long a1 = paidApp(s1, r4);
        long batch = previewId();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(API + "/me/survey")
                        .header("Authorization", token(s1)).contentType("application/json")
                        .content("{\"answers\":" + QUIET.replace("\"SLEEP_TIME\":1", "\"SLEEP_TIME\":5") + "}"))
                .andExpect(status().isOk());

        commit(batch).andExpect(status().isOk());
        assertThat(appStatus(a1)).isEqualTo("ALLOCATED");
    }

    // ---------------------------------------------------------------- 12. concurrent commit

    // R5: TC-197
    @Test
    void concurrentCommits_onlyOneWins_noDuplicateBookings() throws Exception {
        room(r4, "101", Gender.MALE);
        room(r4, "102", Gender.MALE);
        for (int i = 1; i <= 6; i++) {
            paidApp(student("SE18000" + i, Gender.MALE), r4);
        }
        long batch = previewId();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> commit = () -> {
                start.await();
                return commit(batch).andReturn().getResponse().getStatus();
            };
            List<Future<Integer>> results = new ArrayList<>(List.of(pool.submit(commit), pool.submit(commit)));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : results) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("SELECT count(*) FROM bookings")).isEqualTo(6);
        assertThat(count("SELECT count(DISTINCT student_id) FROM bookings")).isEqualTo(6);
        assertThat(batchStatus(batch)).isEqualTo("COMMITTED");
    }

    // ---------------------------------------------------------------- 13. one live preview per term

    // R5: TC-195
    @Test
    void newPreview_discardsTheOldOne_andADiscardedBatchCannotCommit() throws Exception {
        room(r4, "101", Gender.MALE);
        paidApp(student("SE180001", Gender.MALE), r4);
        long first = previewId();
        long second = previewId();

        assertThat(batchStatus(first)).isEqualTo("DISCARDED");
        assertThat(batchStatus(second)).isEqualTo("PREVIEW");
        commit(first).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BATCH_NOT_PREVIEW"));
        postAs(manager, "/admin/allocation-batches/" + second + "/discard", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCARDED"));
        getAs(manager, "/admin/terms/" + spring + "/allocation-batches")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].result").doesNotExist());
    }

    // ---------------------------------------------------------------- 14. inputs

    @Test
    void inputs_skipHeldAndBookedBeds_countOccupants_dropUnpaidMembers_placeBrokenRenewals() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        // B1 booked by an occupant, B2 held by a renewal still waiting for payment.
        long occupant = student("SE170001", Gender.MALE, QUIET);
        booking(occupant, bed(room, "B1"), "ASSIGNED");
        app(student("SE170002", Gender.MALE), r4, "PENDING_PAYMENT", bed(room, "B2"));
        // A renewal whose old bed (another room, now under maintenance) broke at payment time.
        long other = room(r4, "109", Gender.MALE);
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(other).update();
        long renewal = app(student("SE170003", Gender.MALE), r4, "PAID_WAITING_ALLOCATION", bed(other, "B1"));
        // A group of two where only one member paid.
        long paidMember = paidApp(student("SE180001", Gender.MALE, QUIET), r4);
        long unpaidMember = app(student("SE180002", Gender.MALE), r4, "PENDING_PAYMENT", null);
        group("GRP2AB", paidMember, unpaidMember);

        var r = preview(manager, null).andExpect(status().isCreated());
        List<Integer> beds = read(r, "$.result.clusters[0].placements[*].bedSpaceId");
        assertThat(beds).containsExactlyInAnyOrder((int) bed(room, "B3"), (int) bed(room, "B4"));
        List<Integer> apps = read(r, "$.result.clusters[0].placements[*].applicationId");
        assertThat(apps).containsExactlyInAnyOrder((int) renewal, (int) paidMember);
        List<String> reasons = read(r, "$.result.clusters[0].placements[*].reason");
        assertThat(reasons).allMatch(s -> s.startsWith("lấp phòng đang có người"));
        List<Integer> others = read(r, "$.result.clusters[0].placements[?(@.applicationId == " + paidMember + ")].pairs[*].otherStudentId");
        assertThat(others).contains((int) occupant);
        r.andExpect(jsonPath("$.result.clusters[0].report.freeBedsBefore").value(2))
                .andExpect(jsonPath("$.result.clusters[0].rooms[0].occupantIds[0]").value(occupant));
    }

    // ---------------------------------------------------------------- 15. manual assignment

    // R5: TC-166
    @Test
    void manualAssign_rightCluster_booksAndStalesPreviews_wrongBedIsRejected() throws Exception {
        long r6 = roomType("R6", 6);
        long room = room(r6, "201", Gender.MALE);
        long female = room(r6, "202", Gender.FEMALE);
        long[] members = new long[7];
        for (int i = 0; i < 7; i++) {
            members[i] = paidApp(student("SE18100" + i, Gender.MALE), r6);
        }
        group("GRP7AB", members);
        long batch = id(preview(manager, null)
                .andExpect(jsonPath("$.result.clusters[0].exceptions.length()").value(7))
                .andExpect(jsonPath("$.result.clusters[0].exceptions[0].code").value("GROUP_TOO_LARGE"))
                .andExpect(jsonPath("$.result.clusters[0].report.groupsException").value(1)));

        getAs(manager, "/admin/applications/" + members[0] + "/assignable-beds").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].label").value("DOM_A-201 / B1"));
        postAs(manager, "/admin/applications/" + members[0] + "/assign", "{\"bedSpaceId\":" + bed(female, "B1") + "}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BED_WRONG_CLUSTER"));
        postAs(manager, "/admin/applications/" + members[0] + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ALLOCATED"));
        postAs(manager, "/admin/applications/" + members[1] + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BED_NOT_AVAILABLE"));
        postAs(manager, "/admin/applications/" + members[0] + "/assign", "{\"bedSpaceId\":" + bed(room, "B2") + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));

        assertThat(appStatus(members[0])).isEqualTo("ALLOCATED");
        assertThat(count("SELECT count(*) FROM bookings WHERE application_id = ? AND status = 'ASSIGNED'", members[0])).isEqualTo(1);
        assertThat(batchStatus(batch)).isEqualTo("STALE");
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    // R5: TC-164
    @Test
    void manualAssign_unpaidApplication_isRejected_noBooking() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long unpaid = app(student("SE180001", Gender.MALE), r4, "PENDING_PAYMENT", null);
        postAs(manager, "/admin/applications/" + unpaid + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(appStatus(unpaid)).isEqualTo("PENDING_PAYMENT");
        assertThat(count("SELECT count(*) FROM bookings WHERE application_id = ?", unpaid)).isZero();
    }

    // ---------------------------------------------------------------- 16. permissions

    // R5: TC-063
    @Test
    void permissions_staffCannotPreview_studentSeesOnlyOwnRoom_withoutSurveyOrScore() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long s1 = student("SE180001", Gender.MALE, QUIET);
        long s2 = student("SE180002", Gender.MALE, QUIET);
        long s3 = student("SE180003", Gender.MALE);
        paidApp(s1, r4);
        paidApp(s2, r4);
        long waiting = paidApp(s3, r4);
        jdbc.sql("UPDATE room_applications SET room_type_id = ? WHERE id = ?").params(roomType("R2", 2), waiting).update();

        preview(bearer(Role.DORM_STAFF), null).andExpect(status().isForbidden());
        long batch = previewId();
        getAs(bearer(Role.DORM_STAFF), "/admin/allocation-batches/" + batch).andExpect(status().isOk());
        postAs(bearer(Role.DORM_STAFF), "/admin/allocation-batches/" + batch + "/commit", null).andExpect(status().isForbidden());
        commit(batch).andExpect(status().isOk());

        getAs(token(s1), "/me/room?termId=" + spring).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALLOCATED"))
                .andExpect(jsonPath("$.buildingName").value("Tòa A"))
                .andExpect(jsonPath("$.roomNumber").value("101"))
                .andExpect(jsonPath("$.bedLabel").value("B1"))
                .andExpect(jsonPath("$.roommates.length()").value(1))
                .andExpect(jsonPath("$.roommates[0].studentCode").value("SE180002"))
                .andExpect(jsonPath("$.roommates[0].cohort").value("K18"))
                .andExpect(jsonPath("$.roommates[0].major").value("SE"))
                .andExpect(content().string(not(containsString("lifestyle"))))
                .andExpect(content().string(not(containsString("SLEEP_TIME"))))
                .andExpect(content().string(not(containsString("score"))));
        getAs(token(s3), "/me/room").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.roommates").isEmpty());
        getAs(token(s1), "/admin/allocation-batches/" + batch).andExpect(status().isForbidden());
        getAs(manager, "/me/room").andExpect(status().isForbidden());
        assertThat(room).isPositive();
    }

    // ---------------------------------------------------------------- 17. term status

    @Test
    void termNotOpenOrActive_isNotAllocatable() throws Exception {
        room(r4, "101", Gender.MALE);
        paidApp(student("SE180001", Gender.MALE), r4);
        for (String status : List.of("DRAFT", "CLOSED")) {
            jdbc.sql("UPDATE academic_terms SET status = ? WHERE id = ?").params(status, spring).update();
            preview(manager, null).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("TERM_NOT_ALLOCATABLE"));
        }
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        preview(manager, null).andExpect(status().isCreated());
    }

    @Test
    void splitOption_placesAnOversizedGroupInParts() throws Exception {
        room(r4, "101", Gender.MALE);
        room(r4, "102", Gender.MALE);
        long[] members = new long[5];
        for (int i = 0; i < 5; i++) {
            members[i] = paidApp(student("SE18100" + i, Gender.MALE), r4);
        }
        group("GRP5AB", members);
        preview(manager, "{\"splitOversizedGroups\":true}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.options.splitOversizedGroups").value(true))
                .andExpect(jsonPath("$.result.clusters[0].report.placed").value(5))
                .andExpect(jsonPath("$.result.clusters[0].report.groupsSplit").value(1));
    }
}
