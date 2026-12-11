package vn.edu.fpt.campusstay.selfservice;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

/** Door codes: dorm staff set them, any staff sees whether one is set, a CHECKED_IN student reads their own. */
@RestController
public class DoorCodeController {

    public record DoorCodeRequest(String code) {}

    private final DoorCodeService doorCodes;
    private final SurveyService students;

    public DoorCodeController(DoorCodeService doorCodes, SurveyService students) {
        this.doorCodes = doorCodes;
        this.students = students;
    }

    @PutMapping("/api/v1/admin/rooms/{id}/door-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    void set(@PathVariable long id, @RequestBody DoorCodeRequest r) {
        doorCodes.set(id, r.code());
    }

    @GetMapping("/api/v1/admin/rooms/{id}/door-code")
    DoorCodeService.DoorCodeStatus status(@PathVariable long id) {
        return doorCodes.status(id);
    }

    @GetMapping("/api/v1/me/door-code")
    DoorCodeService.DoorCodeView mine() {
        return doorCodes.forStudent(students.currentStudentId());
    }
}
