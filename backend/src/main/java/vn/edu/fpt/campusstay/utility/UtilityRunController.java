package vn.edu.fpt.campusstay.utility;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Utility runs of a term (lát 24 spec §5). Any staff member reads; writes are narrowed per method. */
@RestController
@RequestMapping("/api/v1/admin/utility-runs")
public class UtilityRunController {

    public record CreateRequest(@NotNull Long termId) {}

    private final UtilityRunService runs;
    private final UtilityService utility;

    public UtilityRunController(UtilityRunService runs, UtilityService utility) {
        this.runs = runs;
        this.utility = utility;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    UtilityRunService.RunView create(@Valid @RequestBody CreateRequest r) {
        return runs.create(r.termId());
    }

    @GetMapping
    List<UtilityRunService.RunView> list() {
        return runs.list();
    }

    @GetMapping("/{id}")
    UtilityRunService.RunView get(@PathVariable long id) {
        return runs.get(id);
    }

    @PostMapping("/{id}/preview")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    UtilityRunService.RunView preview(@PathVariable long id) {
        return utility.preview(id);
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    UtilityRunService.RunView issue(@PathVariable long id) {
        return utility.issue(id);
    }

    @GetMapping("/{id}/rooms")
    List<UtilityService.RoomResultView> rooms(@PathVariable long id) {
        return utility.rooms(id);
    }

    @GetMapping("/{id}/shares")
    List<UtilityService.ShareView> shares(@PathVariable long id, @RequestParam long roomId) {
        return utility.shares(id, roomId);
    }
}
