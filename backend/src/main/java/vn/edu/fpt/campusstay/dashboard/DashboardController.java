package vn.edu.fpt.campusstay.dashboard;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** "Tổng quan" (spec slice 9 §8): one endpoint per part, each with the roles of §3.7. */
@RestController
@RequestMapping("/api/v1/dashboard")
class DashboardController {

    private final DashboardService dashboard;

    DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/occupancy")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')")
    DashboardService.Occupancy occupancy(@RequestParam(required = false) Long termId) {
        return dashboard.occupancy(termId);
    }

    @GetMapping("/applications")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')")
    DashboardService.Applications applications(@RequestParam(required = false) Long termId) {
        return dashboard.applications(termId);
    }

    @GetMapping("/todo")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')")
    List<DashboardService.TodoItem> todo() {
        return dashboard.todo();
    }
}
