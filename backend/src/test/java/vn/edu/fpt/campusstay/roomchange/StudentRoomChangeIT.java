package vn.edu.fpt.campusstay.roomchange;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentRoomChangeIT extends RoomChangeTestBase {

    @Test
    void sendsMoveRequest() throws Exception {
        long a = living("SE200001", room101);
        call(token(a), "POST", ME, move(r2)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.request.code").value("DP-000001"))
                .andExpect(jsonPath("$.request.kind").value("MOVE"))
                .andExpect(jsonPath("$.request.status").value("PENDING"))
                .andExpect(jsonPath("$.request.bedLabel").value("DOM_A-101 / B1"))
                .andExpect(jsonPath("$.request.wantedRoomTypeId").value(r2))
                .andExpect(jsonPath("$.incoming").value(false))
                .andExpect(jsonPath("$.actions", contains("CANCEL")));
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'ROOM_CHANGE_SENT' AND target_type = 'ROOM_CHANGE'")).isEqualTo(1);
        call(token(a), "GET", ME, null).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void blocksIneligibleSender() throws Exception {
        long waiting = student("SE200001", Gender.MALE);
        booking(waiting, freeBed(room101), fall, "ASSIGNED");
        blocked(waiting, "NOT_LIVING");
        long over = student("SE200002", Gender.MALE);
        booking(over, freeBed(room101), fall, "OVERSTAY");
        blocked(over, "NOT_LIVING");

        long debtor = living("SE200003", room101);
        unpaid(debtor, Duration.ofDays(1));
        call(token(debtor), "GET", ME + "/options", null).andExpect(jsonPath("$.canSend").value(true));
        unpaid(debtor, Duration.ofDays(-1));
        blocked(debtor, "OVERDUE_INVOICE");

        long busy = living("SE200004", room102);
        sendMove(busy, null);
        blocked(busy, "ALREADY_OPEN");
        assertThat(count("SELECT count(*) FROM room_change_requests")).isEqualTo(1);
    }

    @Test
    void renewalBlocksOnlyWhileAlive() throws Exception {
        long a = living("SE200001", room101);
        for (String s : List.of("PENDING_PAYMENT", "PAID_WAITING_ALLOCATION", "ALLOCATED")) {
            renewal(a, s);
            blocked(a, "RENEWED");
            jdbc.sql("DELETE FROM room_applications").update();
        }
        renewal(a, "CANCELLED");
        renewal(a, "EXPIRED");
        renewal(a, "LATE_PAYMENT_HOLD"); // refunded in full, no longer active (BR-DK-02)
        sendMove(a, null);
    }

    @Test
    void rejectsBadInput() throws Exception {
        String t = token(living("SE200001", room101));
        call(t, "POST", ME, move(null).replace("Phòng ồn", " ")).andExpect(status().isBadRequest());
        call(t, "POST", ME, move(null).replace("Phòng ồn", "x".repeat(501))).andExpect(status().isBadRequest());
        call(t, "POST", ME, move(null).replace("MOVE", "JUMP")).andExpect(status().isBadRequest());
        call(t, "POST", ME, swap(" ")).andExpect(status().isBadRequest());
        call(t, "POST", ME, move(999_999L)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ROOM_TYPE_UNAVAILABLE"));
        assertThat(count("SELECT count(*) FROM room_change_requests")).isZero();
    }

    @Test
    void optionsShowDifference() throws Exception {
        long a = living("SE200001", room101);
        ResultActions r = call(token(a), "GET", ME + "/options", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.canSend").value(true)).andExpect(jsonPath("$.roomTypes", hasSize(2)));
        List<Number> same = read(r, "$.roomTypes[?(@.roomTypeId == " + r4 + ")].diff");
        List<Number> pricier = read(r, "$.roomTypes[?(@.roomTypeId == " + r2 + ")].diff");
        assertThat(same.getFirst().longValue()).isZero();
        assertThat(pricier.getFirst().longValue()).isPositive();
    }

    @Test
    void swapInviteErrorsAreIdentical() throws Exception {
        long a = living("SE200001", room101);
        booking(student("SE200002", Gender.MALE), freeBed(room102), fall, "ASSIGNED");
        booking(student("SE200003", Gender.MALE), freeBed(room102), spring, "CHECKED_IN");
        living("SE200004", room101);
        living("SE200005", room201);
        booking(student("SE200006", Gender.FEMALE), freeBed(room(r4, "301", Gender.FEMALE)), fall, "CHECKED_IN");
        renewal(living("SE200007", room102), "ALLOCATED");
        for (String code : List.of("SE999999", "SE200001", "SE200002", "SE200003", "SE200004", "SE200005", "SE200006", "SE200007")) {
            call(token(a), "POST", ME, swap(code)).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("SWAP_NOT_ALLOWED"))
                    .andExpect(jsonPath("$.message").value("Không gửi được lời mời hoán đổi cho MSSV này"));
        }
    }

    @Test
    void inviteAndAccept() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = invite(a, " se200002 ");
        assertThat(jdbc.sql("SELECT respond_by FROM room_change_requests WHERE id = ?").param(id).query(java.sql.Timestamp.class).single())
                .isEqualTo(now(Duration.ofDays(3)));
        assertThat(notifications(b)).isEqualTo(1);
        call(token(b), "GET", ME, null).andExpect(jsonPath("$[0].incoming").value(true))
                .andExpect(jsonPath("$[0].request.studentName").value("Sinh viên SE200001"))
                .andExpect(jsonPath("$[0].actions", contains("ACCEPT", "DECLINE")));
        call(token(a), "GET", ME, null).andExpect(jsonPath("$[0].request.partnerCode").value("SE200002"))
                .andExpect(jsonPath("$[0].request.partnerName").doesNotExist())
                .andExpect(jsonPath("$[0].request.partnerBedLabel").doesNotExist())
                .andExpect(jsonPath("$[0].actions", contains("CANCEL")));

        call(token(b), "POST", path(id, "accept"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("PENDING")).andExpect(jsonPath("$.actions", contains("CANCEL")));
        assertThat(notifications(a)).isEqualTo(1);
        call(token(a), "GET", ME, null).andExpect(jsonPath("$[0].request.partnerName").value("Sinh viên SE200002"))
                .andExpect(jsonPath("$[0].request.partnerBedLabel").value("DOM_A-102 / B1"));
    }

    @Test
    void acceptRechecksPartner() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = invite(a, "SE200002");

        unpaid(b, Duration.ofDays(-1));
        refused(b, id, "OVERDUE_INVOICE");
        jdbc.sql("DELETE FROM invoices").update();
        long own = sendMove(b, null);
        refused(b, id, "ALREADY_OPEN");
        call(token(b), "POST", path(own, "cancel"), null).andExpect(status().isOk());
        renewal(b, "PENDING_PAYMENT");
        refused(b, id, "RENEWED");
        jdbc.sql("DELETE FROM room_applications").update();
        clock.set(clock.instant().plus(Duration.ofDays(3)));
        refused(b, id, "REQUEST_CLOSED");
    }

    @Test
    void acceptRechecksThePair() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = invite(a, "SE200002");
        renewal(a, "ALLOCATED");
        call(token(b), "POST", path(id, "accept"), null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SWAP_NOT_ALLOWED"));
        jdbc.sql("DELETE FROM room_applications").update();
        jdbc.sql("UPDATE bookings SET bed_space_id = ? WHERE id = ?").params(freeBed(room102), bookingOf(a)).update();
        call(token(b), "POST", path(id, "accept"), null).andExpect(status().isUnprocessableContent());
        assertThat(statusOf(id)).isEqualTo("INVITED");
    }

    @Test
    void declineAndCancel() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        String outsider = token(living("SE200003", room102));

        long first = invite(a, "SE200002");
        for (String action : List.of("accept", "decline", "cancel")) {
            call(outsider, "POST", path(first, action), null).andExpect(status().isNotFound());
        }
        call(token(a), "POST", path(first, "accept"), null).andExpect(status().isNotFound());
        call(token(b), "POST", path(first, "decline"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("DECLINED"));
        assertThat(notifications(a)).isEqualTo(1);
        call(token(a), "POST", path(first, "cancel"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_CLOSED"));

        call(token(a), "POST", path(invite(a, "SE200002"), "cancel"), null).andExpect(status().isOk());
        long bySender = acceptedSwap(a, b);
        long before = notifications(b);
        call(token(a), "POST", path(bySender, "cancel"), null).andExpect(status().isOk());
        assertThat(notifications(b)).isEqualTo(before + 1);
        long byPartner = acceptedSwap(a, b);
        before = notifications(a);
        call(token(b), "POST", path(byPartner, "cancel"), null).andExpect(status().isOk());
        assertThat(statusOf(byPartner)).isEqualTo("CANCELLED");
        assertThat(notifications(a)).isEqualTo(before + 1);
    }

    @Test
    void invitationsAreLimitedPerDay() throws Exception {
        long a = living("SE200001", room101);
        living("SE200002", room102);
        for (int i = 0; i < 5; i++) {
            call(token(a), "POST", path(invite(a, "SE200002"), "cancel"), null).andExpect(status().isOk());
        }
        for (String code : List.of("SE200002", "SE999999")) {
            call(token(a), "POST", ME, swap(code)).andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        }
        call(token(a), "POST", path(sendMove(a, null), "cancel"), null).andExpect(status().isOk());
        clock.set(clock.instant().plus(Duration.ofDays(1)));
        invite(a, "SE200002");
    }

    @Test
    void concurrentAcceptsOnlyOneWins() throws Exception {
        long p = living("SE200009", room102);
        long one = invite(living("SE200001", room101), "SE200009");
        long two = invite(living("SE200002", room101), "SE200009");
        onlyOneWins(p, () -> List.of(post(p, path(one, "accept"), null), post(p, path(two, "accept"), null)));
    }

    @Test
    void sendWhileAcceptingOnlyOneWins() throws Exception {
        long p = living("SE200009", room102);
        long one = invite(living("SE200001", room101), "SE200009");
        onlyOneWins(p, () -> List.of(post(p, path(one, "accept"), null), post(p, ME, move(null))));
    }

    /** Both requests wait on the student row, then one succeeds and the other is told a request is already open. */
    private void onlyOneWins(long student, Supplier<List<CompletableFuture<String>>> requests) throws Exception {
        List<CompletableFuture<String>> both = tx.execute(s -> {
            jdbc.sql("SELECT id FROM students WHERE id = ? FOR UPDATE").param(student).query(Long.class).single();
            List<CompletableFuture<String>> f = requests.get();
            sleep(700);
            return f;
        });
        assertThat(List.of(both.get(0).get(20, TimeUnit.SECONDS), both.get(1).get(20, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder("OK", "ALREADY_OPEN");
        assertThat(count("SELECT count(*) FROM room_change_requests WHERE status = 'PENDING'")).isEqualTo(1);
    }

    private CompletableFuture<String> post(long student, String path, String body) {
        String t = token(student);
        return CompletableFuture.supplyAsync(() -> {
            try {
                ResultActions r = call(t, "POST", path, body);
                return r.andReturn().getResponse().getStatus() < 300 ? "OK" : read(r, "$.code");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Sending fails with {@code code}, and the options say so beforehand in the same words. */
    private void blocked(long studentId, String code) throws Exception {
        String message = read(call(token(studentId), "POST", ME, move(null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code)), "$.message");
        call(token(studentId), "GET", ME + "/options", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.canSend").value(false)).andExpect(jsonPath("$.blockedReason").value(message));
    }

    private void refused(long studentId, long id, String code) throws Exception {
        call(token(studentId), "POST", path(id, "accept"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code));
        assertThat(statusOf(id)).isEqualTo("INVITED");
    }
}
