package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 3, design §11: door codes. */
class DoorCodeIT extends SelfServiceTestBase {

    @Autowired StaffTaskService tasks;
    @Autowired TransactionTemplate tx;

    long room;
    long staying;
    long assigned;

    void setUp() {
        room = room(r4, "101", Gender.MALE);
        staying = student("SE130001", Gender.MALE);
        booking(staying, bed(room, "B1"), fall, "CHECKED_IN");
        assigned = student("SE130002", Gender.MALE);
        booking(assigned, bed(room, "B2"), fall, "ASSIGNED");
    }

    void setCode(long roomId, String code) throws Exception {
        call(staff, "PUT", "/admin/rooms/" + roomId + "/door-code", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isNoContent());
    }

    @Test
    void staffSetsCode() throws Exception {
        setUp();
        setCode(room, "4821");
        String stored = jdbc.sql("SELECT door_code_enc FROM rooms WHERE id = ?").param(room).query(String.class).single();
        assertThat(stored).isNotEqualTo("4821").doesNotContain("4821");
        String audit = jdbc.sql("""
                        SELECT coalesce(before_state::text, '') || coalesce(after_state::text, '') || coalesce(reason, '')
                        FROM audit_log WHERE action = 'DOOR_CODE_SET'""").query(String.class).single();
        assertThat(audit).doesNotContain("4821");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", staying)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", assigned)).isZero();
        assertThat(jdbc.sql("SELECT body FROM notifications").query(String.class).single()).doesNotContain("4821");
        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(sent.capture());
        assertThat(sent.getValue().getTo()).containsExactly("se130001@fpt.edu.vn");
        assertThat(sent.getValue().getText()).doesNotContain("4821");
        call(manager, "GET", "/admin/rooms/" + room + "/door-code", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.hasCode").value(true)).andExpect(jsonPath("$.code").doesNotExist());
    }

    // R5: TC-132
    @Test
    void invalidCode() throws Exception {
        setUp();
        for (String bad : List.of("12a4", "123", "123456789")) {
            call(staff, "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"" + bad + "\"}")
                    .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_DOOR_CODE"));
        }
        call(bearer(Role.SUPER_ADMIN), "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"1234\"}").andExpect(status().isForbidden());
    }

    @Test
    void studentSeesCode() throws Exception {
        setUp();
        call(token(staying), "GET", "/me/door-code", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.message").value("Liên hệ nhân viên để nhận mã"));
        setCode(room, "4821");
        call(token(staying), "GET", "/me/door-code", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("4821"));
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'DOOR_CODE_VIEW'")).isEqualTo(2);
    }

    // R5: TC-180
    @ParameterizedTest
    @ValueSource(strings = {"ASSIGNED", "CHECKOUT_PENDING", "CHECKOUT_REVIEW", "CHECKED_OUT"})
    void hiddenUnlessCheckedIn(String bookingStatus) throws Exception {
        setUp();
        setCode(room, "4821");
        jdbc.sql("UPDATE bookings SET status = ? WHERE student_id = ?").params(bookingStatus, staying).update();
        call(token(staying), "GET", "/me/door-code", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DOOR_CODE_HIDDEN"));
    }

    @Test
    void otherRoomNeverShown() throws Exception {
        setUp();
        long room102 = room(r4, "102", Gender.MALE);
        setCode(room, "1111");
        setCode(room102, "2222");
        call(token(staying), "GET", "/me/door-code", null).andExpect(jsonPath("$.code").value("1111"));
        call(token(assigned), "GET", "/me/door-code", null).andExpect(status().isForbidden());
    }

    @Test
    void changeClosesTasks() throws Exception {
        setUp();
        tx.executeWithoutResult(s -> tasks.openDoorCode(room, null));
        setCode(room, "4821");
        assertThat(jdbc.sql("SELECT status FROM staff_tasks").query(String.class).single()).isEqualTo("DONE");
    }
}
