package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

/** The app sends its FCM token after a login and at every start (slice 18). */
@RestController
@RequestMapping("/api/v1/me/devices")
public class DeviceController {

    record DeviceInput(@NotNull @Pattern(regexp = "[\\x21-\\x7E]{1,1000}") String token) {}

    private final DeviceService devices;
    private final SurveyService students;

    public DeviceController(DeviceService devices, SurveyService students) {
        this.devices = devices;
        this.students = students;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(@Valid @RequestBody DeviceInput in) {
        devices.register(students.currentStudentId(), in.token());
    }
}
