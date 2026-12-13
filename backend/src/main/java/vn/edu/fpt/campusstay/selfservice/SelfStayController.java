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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The student's own check-in, records, check-out and settlement (slice 13 spec 5, 6). */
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
    private final DisputeService disputes;

    public SelfStayController(SelfStayService self, SurveyService students, DisputeService disputes) {
        this.disputes = disputes;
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

    @PostMapping("/check-out")
    StayService.BookingView checkOut(@PathVariable long id, @Valid @RequestBody InspectionService.StudentRecordInput r) {
        return self.checkOut(students.currentStudentId(), id, r);
    }

    @GetMapping("/refund-progress")
    SelfStayService.RefundProgress refundProgress(@PathVariable long id) {
        return self.refundProgress(students.currentStudentId(), id);
    }

    @GetMapping("/settlement")
    CheckoutReviewService.StudentSettlement settlement(@PathVariable long id) {
        return self.settlement(students.currentStudentId(), id);
    }

    /** Lát 23, lỗi 58: {@code reviewedAt} là lần duyệt bảng kê sinh viên đã xem; app 1.2.1 không gửi body. */
    record AcceptInput(Instant reviewedAt) {}

    @PostMapping("/settlement/accept")
    StayService.Settlement accept(@PathVariable long id, @RequestBody(required = false) AcceptInput in) {
        return self.accept(students.currentStudentId(), id, in == null ? null : in.reviewedAt());
    }

    /** Slice 14 spec 4.1: the leaver, or a roommate charged a share (through their own booking), disputes. */
    @PostMapping("/settlement/dispute")
    @ResponseStatus(HttpStatus.CREATED)
    List<DisputeService.DisputeView> dispute(@PathVariable long id, @Valid @RequestBody DisputeService.DisputeInput in) {
        return disputes.dispute(students.currentStudentId(), id, in.reason());
    }
}
