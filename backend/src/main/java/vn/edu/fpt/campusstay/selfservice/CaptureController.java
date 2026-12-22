package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.Map;

/** Self-service photos: a capture token first, then one photo with it (spec 4). */
@RestController
@RequestMapping("/api/v1/me")
public class CaptureController {

    public record TokenRequest(@NotNull Long bookingId,
                               @NotNull @Pattern(regexp = "CHECK_IN|CHECK_OUT|MAINTENANCE") String recordKind) {}

    private final CaptureService capture;
    private final SurveyService students;

    public CaptureController(CaptureService capture, SurveyService students) {
        this.capture = capture;
        this.students = students;
    }

    @PostMapping("/capture-tokens")
    @ResponseStatus(HttpStatus.CREATED)
    CaptureService.CaptureToken token(@Valid @RequestBody TokenRequest r) {
        return capture.issue(students.currentStudentId(), r.bookingId(), r.recordKind());
    }

    @PostMapping("/photos")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> photo(@RequestParam("file") MultipartFile file, @RequestParam("token") String token,
                              @RequestParam("sha256") String sha256) {
        return Map.of("id", capture.upload(students.currentStudentId(), file, token, sha256));
    }
}
