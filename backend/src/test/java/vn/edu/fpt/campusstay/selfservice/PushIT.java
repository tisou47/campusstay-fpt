package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PushClient.Result;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 18: which phones get a push, and when. */
class PushIT extends SelfServiceTestBase {

    private static final int WAIT = 3000; // pushes leave on their own thread

    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;

    private long a;
    private long b;

    @BeforeEach
    void students() {
        a = student("SE130001", Gender.MALE);
        b = student("SE130002", Gender.MALE);
        when(pushClient.enabled()).thenReturn(true);
        when(pushClient.send(anyString(), anyString(), anyString())).thenReturn(Result.SENT);
    }

    private void register(long studentId, String phone) throws Exception {
        call(token(studentId), "PUT", "/me/devices", "{\"token\":\"" + phone + "\"}").andExpect(status().isNoContent());
    }

    private List<String> phones(long studentId) {
        return jdbc.sql("SELECT token FROM device_tokens WHERE student_id = ? ORDER BY token").param(studentId)
                .query(String.class).list();
    }

    @Test
    void everyPhoneOfTheStudent_andNobodyElses() throws Exception {
        register(a, "a:1");
        register(a, "a:1"); // each app start sends it again
        register(a, "a:2");
        register(b, "b:1");
        assertThat(phones(a)).containsExactly("a:1", "a:2");

        notifications.notify(a, "Tiêu đề", "Nội dung");

        verify(pushClient, timeout(WAIT)).send("a:1", "Tiêu đề", "Nội dung");
        verify(pushClient, timeout(WAIT)).send("a:2", "Tiêu đề", "Nội dung");
        verify(pushClient, never()).send("b:1", "Tiêu đề", "Nội dung");
    }

    @Test
    void aPhoneBelongsToWhoeverLoggedInLast() throws Exception {
        register(a, "shared");
        register(b, "shared");
        assertThat(phones(a)).isEmpty();
        assertThat(phones(b)).containsExactly("shared");
    }

    @Test
    void aGonePhoneIsForgotten_aFailedOneIsKept_andTheNextStillGetsIt() throws Exception {
        register(a, "a-gone");
        register(a, "b-failed");
        register(a, "c-fine");
        when(pushClient.send("a-gone", "t", "n")).thenReturn(Result.UNREGISTERED);
        when(pushClient.send("b-failed", "t", "n")).thenReturn(Result.FAILED);

        notifications.notify(a, "t", "n");

        verify(pushClient, timeout(WAIT)).send("c-fine", "t", "n");
        assertThat(phones(a)).containsExactly("b-failed", "c-fine");
    }

    @Test
    void rolledBack_noRow_noPush() throws Exception {
        register(a, "a:1");
        tx.executeWithoutResult(s -> {
            notifications.inApp(a, "t", "n");
            s.setRollbackOnly();
        });
        verify(pushClient, after(300).never()).send(anyString(), anyString(), anyString());
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
    }

    @Test
    void aLongText_isCutForThePhone_notInTheList() throws Exception {
        register(a, "a:1");
        String text = "😀".repeat(600);
        notifications.notify(a, "t", text);
        verify(pushClient, timeout(WAIT)).send("a:1", "t", "😀".repeat(500) + "…");
        assertThat(jdbc.sql("SELECT body FROM notifications").query(String.class).single()).isEqualTo(text);
    }

    @Test
    void inApp_sendsNoMail() {
        notifications.inApp(a, "t", "n");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", a)).isEqualTo(1);
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void onlyStudents_andOnlyARealToken() throws Exception {
        call(manager, "PUT", "/me/devices", "{\"token\":\"x\"}").andExpect(status().isForbidden());
        call(null, "PUT", "/me/devices", "{\"token\":\"x\"}").andExpect(status().isUnauthorized());
        for (String bad : List.of("", " ", "có dấu", "\\u0000", "x".repeat(1001))) {
            call(token(a), "PUT", "/me/devices", "{\"token\":\"" + bad + "\"}").andExpect(status().isBadRequest());
        }
        call(token(a), "PUT", "/me/devices", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void theDoorCodeItselfIsNeverPushed() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        register(a, "a:1");
        call(staff, "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"48151623\"}").andExpect(status().is2xxSuccessful());
        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(pushClient, timeout(WAIT)).send(anyString(), anyString(), body.capture());
        assertThat(body.getValue()).contains("DOM_A-101").doesNotContain("48151623");
    }
}
