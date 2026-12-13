package vn.edu.fpt.campusstay.credit;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

/** Lát 25 §4.2: staff, manager and accountant see; only the dorm manager records and cancels; a student sees their own. */
@RestController
public class CreditController {

    private final CreditService credit;
    private final SurveyService students;

    public CreditController(CreditService credit, SurveyService students) {
        this.credit = credit;
        this.students = students;
    }

    @GetMapping("/api/v1/admin/students/{id}/credit")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')")
    CreditService.CreditView get(@PathVariable long id) {
        return credit.view(id);
    }

    @PostMapping("/api/v1/admin/students/{id}/violations")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    CreditService.CreditView record(@PathVariable long id, @Valid @RequestBody CreditService.RecordRequest request) {
        return credit.record(id, request);
    }

    @PostMapping("/api/v1/admin/students/{id}/violations/{violationId}/cancel")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    CreditService.CreditView cancel(@PathVariable long id, @PathVariable long violationId,
                                    @Valid @RequestBody CreditService.CancelRequest request) {
        return credit.cancel(id, violationId, request.reason());
    }

    @GetMapping("/api/v1/me/credit")
    CreditService.CreditView mine() {
        return credit.view(students.currentStudentId());
    }
}
