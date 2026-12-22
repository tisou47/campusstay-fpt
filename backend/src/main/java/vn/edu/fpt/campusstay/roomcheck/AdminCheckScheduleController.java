package vn.edu.fpt.campusstay.roomcheck;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.ResumeRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.ScheduleRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.ScheduleView;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/check-schedules")
@PreAuthorize("hasRole('DORM_MANAGER')")
public class AdminCheckScheduleController {
    private final CheckScheduleService schedules;

    AdminCheckScheduleController(CheckScheduleService schedules) {
        this.schedules = schedules;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    List<ScheduleView> list() {
        return schedules.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ScheduleView create(@Valid @RequestBody ScheduleRequest body) {
        return schedules.create(body);
    }

    @PutMapping("/{id}")
    ScheduleView update(@PathVariable long id, @Valid @RequestBody ScheduleRequest body) {
        return schedules.update(id, body);
    }

    @PostMapping("/{id}/pause")
    ScheduleView pause(@PathVariable long id) {
        return schedules.pause(id);
    }

    @PostMapping("/{id}/resume")
    ScheduleView resume(@PathVariable long id, @RequestBody ResumeRequest body) {
        return schedules.resume(id, body.startOn());
    }
}
