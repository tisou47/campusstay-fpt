package vn.edu.fpt.campusstay.roomchange;

import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.InstantJob;

import java.time.Instant;
import java.util.Optional;

/** Spec 2026-12-22 doi-phong §4.3 rule 9: unanswered invitations, and open requests whose stay ended or moved, close. */
@Component
class RoomChangeExpireJob implements InstantJob {
    private final RoomChangeService changes;

    RoomChangeExpireJob(RoomChangeService changes) {
        this.changes = changes;
    }

    @Override
    public String name() {
        return "ROOM_CHANGE_EXPIRE";
    }

    @Override
    public Optional<String> run(Instant now) {
        int closed = changes.expire(now);
        return closed == 0 ? Optional.empty() : Optional.of("Tự đóng " + closed + " đơn đổi phòng");
    }
}
