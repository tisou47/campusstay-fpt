package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;
import java.util.UUID;

/** The student's own check-in and records (slice 13 spec 5). */
@RestController
@RequestMapping("/api/v1/me/bookings/{id}")
public class SelfStayController {

    /** {@code kind}: only CHECK_IN here; the check-out record goes with the check-out itself. */
    public record RecordRequest(@NotNull @Pattern(regexp = "CHECK_IN") String kind,
                                @NotNull List<InspectionService.@Valid @NotNull StudentItemInput> items,
                                List<UUID> overviewPhotoIds, @Size(max = 1000) String note) {

        InspectionService.StudentRecordInput record() {
            return new InspectionService.StudentRecordInput(items, overviewPhotoIds, note);
        }
    }

    private final SelfStayService self;
    private final SurveyService students;

    public SelfStayController(SelfStayService self, SurveyService students) {
        this.self = self;
        this.students = students;
    }

    @PostMapping("/check-in")
    StayService.BookingView checkIn(@PathVariable long id) {
        return self.checkIn(students.currentStudentId(), id);
    }

    @PostMapping("/inspections")
    @ResponseStatus(HttpStatus.CREATED)
    InspectionService.RecordView submit(@PathVariable long id, @Valid @RequestBody RecordRequest r) {
        return self.submitCheckIn(students.currentStudentId(), id, r.record());
    }

    @GetMapping("/inspections")
    List<InspectionService.RecordView> records(@PathVariable long id) {
        return self.records(students.currentStudentId(), id);
    }
}
