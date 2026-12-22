package vn.edu.fpt.campusstay.maintenance;

import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.InstantJob;

import java.time.Instant;
import java.util.Optional;

/** Spec 2026-12-22 §4.2: a fixed ticket nobody confirmed closes once MAINTENANCE_CONFIRM_DAYS have passed. */
@Component
class MaintenanceAutoCloseJob implements InstantJob {
    private final MaintenanceService maintenance;

    MaintenanceAutoCloseJob(MaintenanceService maintenance) {
        this.maintenance = maintenance;
    }

    @Override
    public String name() {
        return "MAINTENANCE_AUTO_CLOSE";
    }

    @Override
    public Optional<String> run(Instant now) {
        int closed = maintenance.autoClose(now);
        return closed == 0 ? Optional.empty() : Optional.of("Tự đóng " + closed + " phiếu sửa chữa quá hạn xác nhận");
    }
}
