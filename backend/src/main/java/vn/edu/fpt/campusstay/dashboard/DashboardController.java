package vn.edu.fpt.campusstay.dashboard;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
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

    @GetMapping("/revenue")
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    DashboardService.Revenue revenue(@RequestParam(required = false) Long termId, @RequestParam(defaultValue = "6") int months) {
        return dashboard.revenue(termId, months);
    }

    @GetMapping("/debts")
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    DashboardService.DebtSummary debts(@RequestParam(required = false) Long termId, @RequestParam(required = false) String kind,
                                       @RequestParam(required = false) Boolean overdue,
                                       @RequestParam(required = false) Boolean staying,
                                       @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return dashboard.debts(new DashboardService.DebtFilter(termId, kind, overdue, staying), page, size);
    }

    @GetMapping("/debts.csv")
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    ResponseEntity<byte[]> debtsCsv(@RequestParam(required = false) Long termId, @RequestParam(required = false) String kind,
                                    @RequestParam(required = false) Boolean overdue,
                                    @RequestParam(required = false) Boolean staying) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cong-no.csv\"")
                .body(dashboard.debtsCsv(new DashboardService.DebtFilter(termId, kind, overdue, staying)));
    }
}
