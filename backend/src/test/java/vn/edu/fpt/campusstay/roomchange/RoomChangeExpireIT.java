package vn.edu.fpt.campusstay.roomchange;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomChangeExpireIT extends RoomChangeTestBase {
    @Autowired RoomChangeExpireJob job;

    @Test
    void expiresUnansweredInvite() throws Exception {
        long a = living("SE200001", room101);
        living("SE200002", room102);
        long id = invite(a, "SE200002");
        Instant due = NOW.plus(Duration.ofDays(3));

        assertThat(job.run(due.minusSeconds(1))).isEmpty();
        assertThat(statusOf(id)).isEqualTo("INVITED");
        assertThat(job.run(due)).contains("Tự đóng 1 đơn đổi phòng");
        assertThat(statusOf(id)).isEqualTo("EXPIRED");
        assertThat(notifications(a)).isEqualTo(1);
        assertThat(job.run(due)).isEmpty();
        assertThat(notifications(a)).isEqualTo(1);
    }

    @Test
    void staleRequestClosesAndFreesStudent() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = acceptedSwap(a, b);
        long noticesB = notifications(b);
        call(manager, "POST", "/admin/bookings/" + bookingOf(a) + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Nút cũ\"}".formatted(freeBed(room102))).andExpect(status().isOk());

        assertThat(job.run(NOW)).isPresent();
        assertThat(statusOf(id)).isEqualTo("CANCELLED");
        assertThat(jdbc.sql("SELECT decision_note FROM room_change_requests WHERE id = ?").param(id).query(String.class).single())
                .isEqualTo("Lượt ở đã thay đổi");
        assertThat(notifications(b)).isEqualTo(noticesB + 1);
        assertThat(lastNotification(a)).contains("DP-000001", "tự hủy");
        sendMove(a, null);
    }

    @Test
    void partnerLeavingClosesTheInvite() throws Exception {
        long a = living("SE200001", room101);
        long b = living("SE200002", room102);
        long id = invite(a, "SE200002");
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(bookingOf(b)).update();
        assertThat(job.run(NOW)).isPresent();
        assertThat(statusOf(id)).isEqualTo("CANCELLED");
        sendMove(a, null);
    }

    @Test
    void approvedRequestIsLeftAlone() throws Exception {
        long a = living("SE200001", room101);
        long id = sendMove(a, null);
        call(manager, "POST", ADMIN + "/" + id + "/approve", "{\"bedSpaceId\":" + freeBed(room102) + ",\"oldRoom\":{\"items\":" + allOk() + "}}").andExpect(status().isOk());
        assertThat(job.run(NOW)).isEmpty();
        assertThat(statusOf(id)).isEqualTo("APPROVED");
    }
}
