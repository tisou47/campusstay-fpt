package vn.edu.fpt.campusstay.maintenance;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.CreateRequest;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestDetail;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestView;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** Phiếu sửa chữa of the signed-in student (spec 2026-12-22 §4.1). */
@RestController
@RequestMapping("/api/v1/me/maintenance-requests")
public class StudentMaintenanceController {
    private final MaintenanceService maintenance;
    private final SurveyService students;

    public StudentMaintenanceController(MaintenanceService maintenance, SurveyService students) {
        this.maintenance = maintenance;
        this.students = students;
    }

    @GetMapping
    List<RequestView> list() {
        return maintenance.listForStudent(students.currentStudentId());
    }

    @GetMapping("/{id}")
    RequestDetail get(@PathVariable long id) {
        return maintenance.getForStudent(students.currentStudentId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RequestDetail create(@Valid @RequestBody CreateRequest body) {
        return maintenance.create(students.currentStudentId(), body);
    }

    @PostMapping("/{id}/cancel")
    RequestDetail cancel(@PathVariable long id) {
        return maintenance.cancelByStudent(students.currentStudentId(), id);
    }

    @PostMapping("/{id}/confirm")
    RequestDetail confirm(@PathVariable long id) {
        return maintenance.confirm(students.currentStudentId(), id);
    }

    @PostMapping("/{id}/reopen")
    RequestDetail reopen(@PathVariable long id, @Valid @RequestBody AdminMaintenanceController.ReasonInput body) {
        return maintenance.reopen(students.currentStudentId(), id, body.reason());
    }
}
