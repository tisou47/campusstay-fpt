package vn.edu.fpt.campusstay.registration;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** Student registration. The student is always the one in the token; another student's application answers 404. */
@RestController
@RequestMapping("/api/v1/me")
public class RegistrationController {

    private final RegistrationService service;
    private final SurveyService me;

    public RegistrationController(RegistrationService service, SurveyService me) {
        this.service = service;
        this.me = me;
    }

    @GetMapping("/registration")
    RegistrationService.RegistrationView registration() {
        return service.registration(me.currentStudentId());
    }

    @GetMapping("/applications")
    List<RegistrationService.ApplicationView> applications() {
        return service.mine(me.currentStudentId());
    }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    RegistrationService.ApplicationView create(@Valid @RequestBody RegistrationService.CreateRequest request) {
        long studentId = me.currentStudentId();
        // Resolved before (outside) the service transaction on purpose: see resolveGroup.
        Long group = service.resolveGroup(studentId, request.type() == ApplicationType.NEW ? request.group() : null);
        return service.create(studentId, request, group);
    }

    @PostMapping("/applications/{id}/cancel")
    RegistrationService.ApplicationView cancel(@PathVariable long id) {
        return service.cancelByStudent(me.currentStudentId(), id);
    }

    @PostMapping("/applications/{id}/group")
    RegistrationService.ApplicationView joinGroup(@PathVariable long id, @RequestBody RegistrationService.GroupRequest request) {
        long studentId = me.currentStudentId();
        return service.joinGroup(studentId, id, request, service.resolveGroup(studentId, request));
    }

    @DeleteMapping("/applications/{id}/group")
    RegistrationService.ApplicationView leaveGroup(@PathVariable long id) {
        return service.leaveGroup(me.currentStudentId(), id);
    }
}
