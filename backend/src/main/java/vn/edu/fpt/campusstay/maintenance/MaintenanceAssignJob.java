package vn.edu.fpt.campusstay.maintenance;

import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.InstantJob;

import java.time.Instant;
import java.util.Optional;

/** Spec nhan-vien-theo-khu 5.3: every minute, waiting tickets go to whoever is on duty in their building. */
@Component
class MaintenanceAssignJob implements InstantJob {
    private final TicketQueue queue;

    MaintenanceAssignJob(TicketQueue queue) {
        this.queue = queue;
    }

    @Override
    public String name() {
        return "MAINTENANCE_AUTO_ASSIGN";
    }

    @Override
    public Optional<String> run(Instant now) {
        int assigned = queue.assignWaiting(now);
        return assigned == 0 ? Optional.empty() : Optional.of("Tự giao " + assigned + " phiếu sửa chữa theo ca trực");
    }
}
