package vn.edu.fpt.campusstay.operations;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The student's own inspection records (read only) and refunds; someone else's record answers 404. */
@RestController
@RequestMapping("/api/v1/me")
public class StudentStayController {

    private final InspectionService inspections;
    private final RefundService refunds;
    private final SurveyService students;

    public StudentStayController(InspectionService inspections, RefundService refunds, SurveyService students) {
        this.inspections = inspections;
        this.refunds = refunds;
        this.students = students;
    }

    @GetMapping("/inspections")
    List<InspectionService.RecordView> inspections() {
        return inspections.forStudent(students.currentStudentId());
    }

    @GetMapping("/inspections/{id}")
    InspectionService.RecordView inspection(@PathVariable long id) {
        return inspections.forStudent(students.currentStudentId()).stream().filter(r -> r.id() == id).findFirst()
                .orElseThrow(BusinessException::notFound);
    }

    @GetMapping("/refunds")
    List<RefundService.RefundView> refunds() {
        return refunds.forStudent(students.currentStudentId());
    }
}
