package vn.edu.fpt.campusstay.roomchange;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.AdminDetail;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.ApproveInput;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.RejectInput;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.RequestView;

/** Đơn đổi phòng for the dorm manager (spec 2026-12-22 doi-phong §4.1). */
@RestController
@RequestMapping("/api/v1/admin/room-changes")
@PreAuthorize("hasRole('DORM_MANAGER')")
public class AdminRoomChangeController {
    private final RoomChangeService changes;

    public AdminRoomChangeController(RoomChangeService changes) {
        this.changes = changes;
    }

    @GetMapping
    PageResult<RequestView> list(@RequestParam(required = false) Long buildingId,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) String kind,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return changes.list(buildingId, status, kind, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/{id}")
    AdminDetail get(@PathVariable long id) {
        return changes.get(id);
    }

    @PostMapping("/{id}/approve")
    AdminDetail approve(@PathVariable long id, @Valid @RequestBody ApproveInput body) {
        return changes.approve(id, body);
    }

    @PostMapping("/{id}/reject")
    AdminDetail reject(@PathVariable long id, @Valid @RequestBody RejectInput body) {
        return changes.reject(id, body.note());
    }
}
