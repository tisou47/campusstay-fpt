package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentMaintenanceIT extends MaintenanceTestBase {

    @Test
    void createsOpenTicketForOwnRoom() throws Exception {
        long a = livingStudent("SE180001", room101);
        List<String> photos = photos(a, bookingOf(a), "MAINTENANCE", 2);

        call(token(a), "POST", ME, body("PLUMBING", "URGENT", photos))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.request.code").value("SC-000001"))
                .andExpect(jsonPath("$.request.status").value("OPEN"))
                .andExpect(jsonPath("$.request.roomLabel").value("DOM_A-101"))
                .andExpect(jsonPath("$.request.urgency").value("URGENT"))
                .andExpect(jsonPath("$.staffMayEnter").value(true))
                .andExpect(jsonPath("$.photoIds", hasSize(2)))
                .andExpect(jsonPath("$.events[0].kind").value("CREATED"))
                .andExpect(jsonPath("$.actions", contains("CANCEL")));
        assertThat(count("SELECT count(*) FROM audit_log WHERE target_type = 'MAINTENANCE' AND action = 'MAINTENANCE_CREATED'"))
                .isEqualTo(1);
    }

    @Test
    void rejectsStudentNotLiving() throws Exception {
        long waiting = student("SE180002", Gender.MALE);
        booking(waiting, freeBed(room101), fall, "ASSIGNED");
        call(token(waiting), "POST", ME, body("OTHER", "NORMAL", List.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_LIVING"));

        long left = student("SE180003", Gender.MALE);
        booking(left, freeBed(room101), fall, "CHECKED_OUT");
        call(token(left), "POST", ME, body("OTHER", "NORMAL", List.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_LIVING"));
    }

    @Test
    void overstayStudentCanReport() throws Exception {
        long s = student("SE180004", Gender.MALE);
        booking(s, freeBed(room101), fall, "OVERSTAY");
        call(token(s), "POST", ME, body("ELECTRICAL", "NORMAL", List.of())).andExpect(status().isCreated());
    }

    @Test
    void rejectsBadInput() throws Exception {
        long a = livingStudent("SE180005", room101);
        String t = token(a);
        call(t, "POST", ME, body("PLUMBING", "NORMAL", List.of()).replace("Vòi rò nước", ""))
                .andExpect(status().isBadRequest());
        call(t, "POST", ME, body("PLUMBING", "NORMAL", List.of()).replace("Vòi rò nước", "x".repeat(2001)))
                .andExpect(status().isBadRequest());
        call(t, "POST", ME, body("GAS", "NORMAL", List.of())).andExpect(status().isBadRequest());
        call(t, "POST", ME, body("PLUMBING", "LOW", List.of())).andExpect(status().isBadRequest());
        call(t, "POST", ME, body("PLUMBING", "NORMAL", photos(a, bookingOf(a), "MAINTENANCE", 6)))
                .andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isZero();
    }

    @Test
    void rejectsPhotoOfOtherKind() throws Exception {
        long a = livingStudent("SE180006", room101);
        String checkInPhoto = photo(a, bookingOf(a), "CHECK_IN");
        call(token(a), "POST", ME, body("PLUMBING", "NORMAL", List.of(checkInPhoto)))
                .andExpect(status().is4xxClientError());
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isZero();
    }

    @Test
    void photoCannotSitOnTwoTickets() throws Exception {
        long a = livingStudent("SE180016", room101);
        List<String> p = photos(a, bookingOf(a), "MAINTENANCE", 1);
        newRequest(a, body("PLUMBING", "NORMAL", p));
        call(token(a), "POST", ME, body("OTHER", "NORMAL", p)).andExpect(status().is4xxClientError());
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isEqualTo(1);
    }

    @Test
    void roommateSeesTicketAndPhotosButCannotCancel() throws Exception {
        long a = livingStudent("SE180007", room101);
        long b = livingStudent("SE180008", room101);
        List<String> p = photos(a, bookingOf(a), "MAINTENANCE", 1);
        long id = newRequest(a, body("PLUMBING", "NORMAL", p));

        call(token(b), "GET", ME, null).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        call(token(b), "GET", ME + "/" + id, null).andExpect(status().isOk()).andExpect(jsonPath("$.actions", empty()));
        call(token(b), "GET", "/files/" + p.getFirst(), null).andExpect(status().isOk());
        call(token(b), "POST", ME + "/" + id + "/cancel", null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_REPORTER"));
    }

    @Test
    void otherRoomGets404() throws Exception {
        long a = livingStudent("SE180009", room101);
        long c = livingStudent("SE180010", room102);
        List<String> p = photos(a, bookingOf(a), "MAINTENANCE", 1);
        long id = newRequest(a, body("PLUMBING", "NORMAL", p));

        call(token(c), "GET", ME + "/" + id, null).andExpect(status().isNotFound());
        call(token(c), "GET", ME, null).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        call(token(c), "GET", "/files/" + p.getFirst(), null).andExpect(status().isNotFound());
    }

    @Test
    void transferredStudentSeesOwnOldTicketReadOnly() throws Exception {
        long a = livingStudent("SE180011", room101);
        long b = livingStudent("SE180012", room101);
        long mine = newRequest(a);
        long theirs = newRequest(b);
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED' WHERE student_id = ?").param(a).update();
        booking(a, freeBed(room102), fall, "CHECKED_IN");

        call(token(a), "GET", ME, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(mine));
        call(token(a), "GET", ME + "/" + mine, null).andExpect(status().isOk()).andExpect(jsonPath("$.actions", empty()));
        call(token(a), "GET", ME + "/" + theirs, null).andExpect(status().isNotFound());
        call(token(a), "POST", ME + "/" + mine + "/cancel", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_LIVING"));
    }

    @Test
    void cancelOnlyWhileOpen() throws Exception {
        long a = livingStudent("SE180013", room101);
        long id = newRequest(a);
        call(token(a), "POST", ME + "/" + id + "/cancel", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CANCELLED"))
                .andExpect(jsonPath("$.events[1].kind").value("CANCELLED"));

        long other = newRequest(a);
        jdbc.sql("UPDATE maintenance_requests SET status = 'IN_PROGRESS' WHERE id = ?").param(other).update();
        call(token(a), "POST", ME + "/" + other + "/cancel", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }
}
