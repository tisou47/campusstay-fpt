package vn.edu.fpt.campusstay.roomcheck;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RoomForm;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunDetail;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunStatus;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunView;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.SaveRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.SubmitRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Submitted;

@RestController
@RequestMapping("/api/v1/admin/check-runs")
@PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
public class AdminCheckRunController {
    private final CheckRunService runs;

    AdminCheckRunController(CheckRunService runs) {
        this.runs = runs;
    }

    @GetMapping
    PageResult<RunView> list(@RequestParam(required = false) Long buildingId, @RequestParam(required = false) RunStatus status,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return runs.list(buildingId, status, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/{id}")
    RunDetail get(@PathVariable long id) {
        return runs.get(id);
    }

    @GetMapping("/{id}/rooms/{roomId}")
    RoomForm room(@PathVariable long id, @PathVariable long roomId) {
        return runs.room(id, roomId);
    }

    @PutMapping("/{id}/rooms/{roomId}")
    RoomForm save(@PathVariable long id, @PathVariable long roomId, @Valid @RequestBody SaveRequest body) {
        return runs.save(id, roomId, body);
    }

    @PostMapping("/{id}/rooms/{roomId}/unreachable")
    RoomForm unreachable(@PathVariable long id, @PathVariable long roomId) {
        return runs.unreachable(id, roomId);
    }

    @PostMapping("/{id}/submit")
    Submitted submit(@PathVariable long id, @RequestBody SubmitRequest body) {
        return runs.submit(id, body.confirmed());
    }
}
