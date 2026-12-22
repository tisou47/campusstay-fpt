package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
import vn.edu.fpt.campusstay.student.SurveyService;

import java.time.LocalDate;
import java.util.List;

/** Late check-in requests: the student's own, or written down by the front desk; only the dorm manager decides. */
@RestController
@RequestMapping("/api/v1")
public class LateCheckInController {

    public record RequestInput(@NotNull Long bookingId, @NotNull @Size(min = 10, max = 500) String reason,
                               @NotNull LocalDate requestedOn) {

        public RequestInput {
            reason = reason == null ? null : reason.strip();
        }
    }

    public record ApproveInput(@NotNull LocalDate until) {}

    public record RejectInput(@NotNull @Size(min = 10, max = 500) String note) {

        public RejectInput {
            note = note == null ? null : note.strip();
        }
    }

    private final LateCheckInService late;
    private final SurveyService students;

    public LateCheckInController(LateCheckInService late, SurveyService students) {
        this.late = late;
        this.students = students;
    }

    @PostMapping("/me/late-checkin")
    @ResponseStatus(HttpStatus.CREATED)
    LateCheckInService.LateCheckIn requestOwn(@Valid @RequestBody RequestInput body) {
        return late.request(students.currentStudentId(), body);
    }

    @PostMapping("/admin/late-checkins")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    LateCheckInService.LateCheckIn requestFor(@Valid @RequestBody RequestInput body) {
        return late.request(null, body);
    }

    @GetMapping("/admin/late-checkins")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    List<LateCheckInService.RequestView> list(@RequestParam(defaultValue = "PENDING") @Pattern(regexp = "PENDING|DECIDED") String status) {
        return late.list(status.equals("PENDING"));
    }

    @PostMapping("/admin/late-checkins/{id}/approve")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@PathVariable long id, @Valid @RequestBody ApproveInput body) {
        late.approve(id, body.until());
    }

    @PostMapping("/admin/late-checkins/{id}/reject")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@PathVariable long id, @Valid @RequestBody RejectInput body) {
        late.reject(id, body.note());
    }
}
