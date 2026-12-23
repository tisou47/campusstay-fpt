package vn.edu.fpt.campusstay.termination;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;
import vn.edu.fpt.campusstay.roomchange.RoomChangeService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What a student who must leave can no longer do (spec 2026-12-22 cham-dut-giua-ky §4.2 rule 5). */
class TerminationBlocksIT extends OperationsTestBase {
    private static final String ADMIN = "/admin/terminations";
    private static final String CHANGE = "/me/room-changes";

    @Autowired RoomChangeService changes;

    private long leaver;
    private long friend;
    private long stay;
    private long room102;

    @BeforeEach
    void twoRooms() {
        leaver = student("SE180001", Gender.MALE);
        friend = student("SE180002", Gender.MALE);
        stay = booking(leaver, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        room102 = room(r4, "102", Gender.MALE);
        booking(friend, bed(room102, "B1"), fall, "CHECKED_IN");
    }

    private long decide() throws Exception {
        return id(call(manager, "POST", ADMIN, TerminationIT.body(stay, "DISCIPLINE", "Lý do đủ dài rồi", "2026-12-15"))
                .andExpect(status().isCreated()));
    }

    private static void refused(ResultActions r) throws Exception {
        r.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERMINATION_OPEN"));
    }

    private ResultActions send(long from, String kind, String partner) throws Exception {
        return call(token(from), "POST", CHANGE, "{\"kind\":\"%s\",\"reason\":\"Phòng ồn quá\",\"partnerStudentCode\":%s}"
                .formatted(kind, partner == null ? "null" : "\"" + partner + "\""));
    }

    private long sent(ResultActions r) throws Exception {
        return ((Number) read(r.andExpect(status().isCreated()), "$.request.id")).longValue();
    }

    private ResultActions transfer() throws Exception {
        return call(manager, "POST", "/admin/bookings/" + stay + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bed(room102, "B2")));
    }

    @Test
    void registrationAndRenewal() throws Exception {
        decide();
        refused(call(token(leaver), "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}"));
        refused(call(token(leaver), "POST", "/me/applications", "{\"type\":\"RENEWAL\"}"));
    }

    @Test
    void askingForAnotherRoom() throws Exception {
        long id = decide();
        refused(send(leaver, "MOVE", null));
        refused(send(leaver, "SWAP", "SE180002"));
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        sent(send(leaver, "MOVE", null));
    }

    /** The friend is not told why: a decision is between the student and the dorm. */
    @Test
    void invitingAStudentWhoMustLeave() throws Exception {
        decide();
        send(friend, "SWAP", "SE180001").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SWAP_NOT_ALLOWED"));
    }

    @Test
    void acceptingAnInvitation() throws Exception {
        long fromFriend = sent(send(friend, "SWAP", "SE180001"));
        decide();
        refused(call(token(leaver), "POST", CHANGE + "/" + fromFriend + "/accept", null));
    }

    @Test
    void acceptingTheInvitationOfAStudentWhoMustLeave() throws Exception {
        long fromLeaver = sent(send(leaver, "SWAP", "SE180002"));
        decide();
        call(token(friend), "POST", CHANGE + "/" + fromLeaver + "/accept", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SWAP_NOT_ALLOWED"));
    }

    @Test
    void approvingOpenRequests_thenTheJobClosesThem() throws Exception {
        long swap = sent(send(friend, "SWAP", "SE180001"));
        call(token(leaver), "POST", CHANGE + "/" + swap + "/accept", null).andExpect(status().isOk());
        decide();
        refused(call(manager, "POST", "/admin/room-changes/" + swap + "/approve", "{}"));
        assertThat(changes.expire(clock.instant())).isEqualTo(1);
        assertThat(jdbc.sql("SELECT status FROM room_change_requests WHERE id = ?").param(swap).query(String.class).single())
                .isEqualTo("CANCELLED");
        sent(send(friend, "MOVE", null));
        assertThat(changes.expire(clock.instant())).isZero();
    }

    @Test
    void approvingAMove() throws Exception {
        long move = sent(send(leaver, "MOVE", null));
        decide();
        refused(call(manager, "POST", "/admin/room-changes/" + move + "/approve", "{\"bedSpaceId\":" + bed(room102, "B2")
                + ",\"oldRoom\":{\"items\":" + allOk() + "}}"));
    }

    @Test
    void theManagersOwnTransfer() throws Exception {
        long id = decide();
        refused(transfer());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        transfer().andExpect(status().isOk());
    }

    @Test
    void onceGone_theUsualRulesApply() throws Exception {
        decide();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(stay).update();
        jdbc.sql("UPDATE academic_terms SET registration_open_at = ?, registration_close_at = ? WHERE id = ?")
                .params(ts(NOW.minusSeconds(60)), ts(NOW.plusSeconds(3600)), spring).update();
        call(token(leaver), "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}").andExpect(status().isCreated());
    }

    /** The room page asks this before showing the button: it must say why, not fail. */
    @Test
    void roomChangeOptionsSayWhyNot() throws Exception {
        decide();
        call(token(leaver), "GET", CHANGE + "/options", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.canSend").value(false))
                .andExpect(jsonPath("$.blockedReason").value("Sinh viên đang có quyết định phải rời ký túc xá"));
    }
}
