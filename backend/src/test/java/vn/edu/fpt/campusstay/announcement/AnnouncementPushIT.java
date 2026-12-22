package vn.edu.fpt.campusstay.announcement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PushClient.Result;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Which phones a new post reaches (spec 2026-12-22 bang-tin §4.2 rule 9). */
class AnnouncementPushIT extends OperationsTestBase {
    private static final int WAIT = 3000; // pushes leave on their own thread
    private static final int QUIET = 300;

    private long roomA;
    private long inA;
    private long outside;

    @BeforeEach
    void phones() throws Exception {
        roomA = room(r4, "101", Gender.MALE);
        inA = student("SE180001", Gender.MALE);
        booking(inA, bed(roomA, "B2"), fall, "TRANSFERRED");
        booking(inA, bed(roomA, "B1"), fall, "CHECKED_IN");
        booking(inA, bed(roomA, "B1"), spring, "ASSIGNED");
        outside = student("SE180002", Gender.MALE);
        register(inA, "in:1");
        register(inA, "in:2");
        register(outside, "out:1");
        when(pushClient.enabled()).thenReturn(true);
        when(pushClient.send(anyString(), anyString(), anyString())).thenReturn(Result.SENT);
    }

    private void register(long studentId, String phone) throws Exception {
        call(token(studentId), "PUT", "/me/devices", "{\"token\":\"" + phone + "\"}").andExpect(status().isNoContent());
    }

    private org.springframework.test.web.servlet.ResultActions post(String audience, String more) throws Exception {
        return call(manager, "POST", "/admin/announcements", "{\"category\":\"OPERATIONS\",\"audience\":\"" + audience
                + "\",\"title\":\"Cúp nước\",\"body\":\"Sáng thứ Bảy\"" + more + "}");
    }

    @Test
    void eachPhoneOnce() throws Exception {
        post("BUILDINGS", ",\"buildingIds\":[" + buildingA + "]").andExpect(status().isCreated());

        verify(pushClient, timeout(WAIT)).send("in:1", "Cúp nước", "Sáng thứ Bảy");
        verify(pushClient, timeout(WAIT)).send("in:2", "Cúp nước", "Sáng thứ Bảy");
        verify(pushClient, after(QUIET).times(2)).send(anyString(), anyString(), anyString());
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
    }

    @Test
    void lockedAccountIsSkipped() throws Exception {
        jdbc.sql("UPDATE users SET enabled = FALSE WHERE student_id = ?").param(inA).update();
        post("ALL", "").andExpect(status().isCreated());
        verify(pushClient, timeout(WAIT)).send("out:1", "Cúp nước", "Sáng thứ Bảy");
        verify(pushClient, after(QUIET).times(1)).send(anyString(), anyString(), anyString());
    }

    @Test
    void failedPostPushesNothing() throws Exception {
        post("ALL", ",\"expiresOn\":\"2026-12-08\"").andExpect(status().is(HttpStatus.UNPROCESSABLE_CONTENT.value()));
        verify(pushClient, after(QUIET).never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void pinAndRemovePushNothing() throws Exception {
        long a = id(post("ALL", ""));
        verify(pushClient, timeout(WAIT).times(3)).send(anyString(), eq("Cúp nước"), anyString());
        for (String action : new String[] {"pin", "unpin", "remove"}) {
            call(manager, "POST", "/admin/announcements/" + a + "/" + action, null).andExpect(status().isOk());
        }
        verify(pushClient, after(QUIET).times(3)).send(anyString(), anyString(), anyString());
    }
}
