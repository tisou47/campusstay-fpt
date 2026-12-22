package vn.edu.fpt.campusstay.announcement;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.announcement.AnnouncementService.AdminView;
import vn.edu.fpt.campusstay.announcement.AnnouncementService.CreateRequest;
import vn.edu.fpt.campusstay.common.PageResult;

/** Bảng tin for the dorm manager (spec 2026-12-22 bang-tin §4.1). */
@RestController
@RequestMapping("/api/v1/admin/announcements")
@PreAuthorize("hasRole('DORM_MANAGER')")
public class AdminAnnouncementController {
    private final AnnouncementService announcements;

    public AdminAnnouncementController(AnnouncementService announcements) {
        this.announcements = announcements;
    }

    @GetMapping
    PageResult<AdminView> list(@RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size) {
        return announcements.list(status, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AdminView create(@Valid @RequestBody CreateRequest body) {
        return announcements.create(body);
    }

    @PostMapping("/{id}/pin")
    AdminView pin(@PathVariable long id) {
        return announcements.pin(id);
    }

    @PostMapping("/{id}/unpin")
    AdminView unpin(@PathVariable long id) {
        return announcements.unpin(id);
    }

    @PostMapping("/{id}/remove")
    AdminView remove(@PathVariable long id) {
        return announcements.remove(id);
    }
}
