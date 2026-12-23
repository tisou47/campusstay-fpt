package vn.edu.fpt.campusstay.maintenance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestDetail;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestView;

import java.util.List;

/** Phiếu sửa chữa for the dorm staff (spec 2026-12-22 §4.1); roles are checked in {@link MaintenanceService}. */
@RestController
@RequestMapping("/api/v1/admin/maintenance-requests")
public class AdminMaintenanceController {
    public record AssignInput(@NotNull Long assigneeId) {}
    public record NoteInput(@NotBlank @Size(max = 2000) String note) {}
    public record ReasonInput(@NotBlank @Size(max = 2000) String reason) {}

    private final MaintenanceService maintenance;

    public AdminMaintenanceController(MaintenanceService maintenance) {
        this.maintenance = maintenance;
    }

    @GetMapping
    PageResult<RequestView> list(@RequestParam(required = false) Long buildingId,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) String category,
                                 @RequestParam(required = false) String urgency,
                                 @RequestParam(defaultValue = "false") boolean mine,
                                 @RequestParam(defaultValue = "false") boolean myBuildings,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return maintenance.list(buildingId, status, category, urgency, mine, myBuildings, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/assignees")
    List<MaintenanceService.Assignee> assignees() {
        return maintenance.assignees();
    }

    @GetMapping("/{id}")
    RequestDetail get(@PathVariable long id) {
        return maintenance.getForStaff(id);
    }

    @PostMapping("/{id}/take")
    RequestDetail take(@PathVariable long id) {
        return maintenance.take(id);
    }

    @PostMapping("/{id}/assign")
    RequestDetail assign(@PathVariable long id, @Valid @RequestBody AssignInput body) {
        return maintenance.assign(id, body.assigneeId());
    }

    @PostMapping("/{id}/notes")
    RequestDetail note(@PathVariable long id, @Valid @RequestBody NoteInput body) {
        return maintenance.note(id, body.note());
    }

    @PostMapping("/{id}/resolve")
    RequestDetail resolve(@PathVariable long id, @Valid @RequestBody NoteInput body) {
        return maintenance.resolve(id, body.note());
    }

    @PostMapping("/{id}/confirm-damage")
    RequestDetail confirmDamage(@PathVariable long id) {
        return maintenance.confirmDamage(id);
    }

    @PostMapping("/{id}/not-damaged")
    RequestDetail notDamaged(@PathVariable long id, @Valid @RequestBody ReasonInput body) {
        return maintenance.notDamaged(id, body.reason());
    }

    @PostMapping("/{id}/cancel")
    RequestDetail cancel(@PathVariable long id, @Valid @RequestBody ReasonInput body) {
        return maintenance.cancelByManager(id, body.reason());
    }
}
